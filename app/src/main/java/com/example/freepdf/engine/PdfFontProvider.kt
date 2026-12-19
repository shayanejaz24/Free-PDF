package com.example.freepdf.engine

import android.content.Context
import androidx.annotation.FontRes
import com.example.R
import com.example.freepdf.model.OcrScriptLanguage
import com.example.freepdf.model.PdfFontFamily
import com.tom_roush.fontbox.ttf.TrueTypeCollection
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.font.PDFont
import com.tom_roush.pdfbox.pdmodel.font.PDType0Font
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import java.io.File
import java.util.WeakHashMap

private enum class ScriptKind {
    UNICODE_LATIN,
    DEVANAGARI,
    JAPANESE,
    KOREAN,
    CHINESE
}

/**
 * Provides subsetted TrueType Unicode & CJK fonts (`PDType0Font`) bundled in `res/font/`
 * plus system/TTC TrueType fallback (e.g., `/system/fonts/NotoSansCJK-Regular.ttc` and
 * `/system/fonts/NotoSansDevanagari*.ttf`), with automatic glyph-coverage verification and
 * per-PDDocument caching so exported PDFs stay compact while faithfully rendering Unicode,
 * Devanagari, Japanese, Korean, and Chinese text.
 */
object PdfFontProvider {

    @Volatile
    private var appContext: Context? = null

    private val documentFontCache = WeakHashMap<PDDocument, MutableMap<String, PDType0Font>>()

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    /**
     * Resolves the best [PDFont] for [text].
     * - Pure WinAnsi ASCII / Latin-1 text uses standard Type1 fonts when a standard family fits.
     * - Extended Unicode, Devanagari, Japanese, Korean, or Chinese text loads the corresponding
     *   subsetted TrueType / TrueTypeCollection `Noto Sans` font (`embedSubset = true`).
     */
    fun resolveFontForText(
        doc: PDDocument,
        text: String,
        preferredFamily: PdfFontFamily = PdfFontFamily.HELVETICA,
        bold: Boolean = false
    ): PDFont {
        val script = detectScriptForText(text)
            ?: return standardType1(preferredFamily, bold)
        return resolveScriptFont(doc, script, sampleText = text)
            ?: standardType1(preferredFamily, bold)
    }

    fun resolveOcrFont(doc: PDDocument, language: OcrScriptLanguage): PDFont {
        val (script, sample) = when (language) {
            OcrScriptLanguage.DEVANAGARI -> ScriptKind.DEVANAGARI to "\u0915"
            OcrScriptLanguage.CHINESE -> ScriptKind.CHINESE to "\u4E2D"
            OcrScriptLanguage.JAPANESE -> ScriptKind.JAPANESE to "\u3042"
            OcrScriptLanguage.KOREAN -> ScriptKind.KOREAN to "\uAC00"
            OcrScriptLanguage.LATIN -> ScriptKind.UNICODE_LATIN to "\u20AC"
        }
        return resolveScriptFont(doc, script, sampleText = sample)
            ?: PDType1Font.HELVETICA
    }

    fun filterEncodableText(font: PDFont, raw: String): String {
        if (raw.isEmpty()) return ""
        val sb = StringBuilder(raw.length)
        var i = 0
        while (i < raw.length) {
            val cp = raw.codePointAt(i)
            val charCount = Character.charCount(cp)
            val token = raw.substring(i, i + charCount)
            when {
                token == "\n" || token == "\r" || token == "\t" -> sb.append(token)
                canEncode(font, token) -> sb.append(token)
                font is PDType1Font && cp in 32..255 -> sb.append(token)
                else -> if (cp !in 0..31) sb.append(' ')
            }
            i += charCount
        }
        return sb.toString()
    }

    private fun standardType1(preferredFamily: PdfFontFamily, bold: Boolean): PDType1Font {
        return when (preferredFamily) {
            PdfFontFamily.HELVETICA -> if (bold) PDType1Font.HELVETICA_BOLD else PDType1Font.HELVETICA
            PdfFontFamily.TIMES_ROMAN -> if (bold) PDType1Font.TIMES_BOLD else PDType1Font.TIMES_ROMAN
            PdfFontFamily.COURIER -> if (bold) PDType1Font.COURIER_BOLD else PDType1Font.COURIER
        }
    }

    private fun canEncode(font: PDFont, token: String): Boolean {
        return try {
            font.encode(token)
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun canEncodeScriptChars(font: PDFont, sampleText: String): Boolean {
        var i = 0
        while (i < sampleText.length) {
            val cp = sampleText.codePointAt(i)
            val len = Character.charCount(cp)
            if (cp > 127) {
                val ch = sampleText.substring(i, i + len)
                if (!canEncode(font, ch)) return false
            }
            i += len
        }
        return true
    }

    private fun detectScriptForText(text: String): ScriptKind? {
        var needsUnicodeLatin = false
        var hasDevanagari = false
        var hasHangul = false
        var hasKana = false
        var hasCjkIdeograph = false

        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            i += Character.charCount(cp)
            if (cp == '\n'.code || cp == '\r'.code || cp == '\t'.code) continue
            when {
                cp in 0x0900..0x097F -> hasDevanagari = true
                cp in 0xAC00..0xD7AF || cp in 0x1100..0x11FF || cp in 0x3130..0x318F -> hasHangul = true
                cp in 0x3040..0x30FF || cp in 0x31F0..0x31FF -> hasKana = true
                cp in 0x4E00..0x9FFF || cp in 0x3400..0x4DBF || cp in 0x3000..0x303F -> hasCjkIdeograph = true
                cp !in 32..126 && !isWinAnsiExtended(cp) -> needsUnicodeLatin = true
            }
        }

        return when {
            hasHangul -> ScriptKind.KOREAN
            hasKana -> ScriptKind.JAPANESE
            hasCjkIdeograph -> ScriptKind.CHINESE
            hasDevanagari -> ScriptKind.DEVANAGARI
            needsUnicodeLatin -> ScriptKind.UNICODE_LATIN
            else -> null
        }
    }

    private fun isWinAnsiExtended(cp: Int): Boolean {
        return cp in 0x00A0..0x00FF
    }

    @Synchronized
    private fun resolveScriptFont(
        doc: PDDocument,
        script: ScriptKind,
        sampleText: String
    ): PDType0Font? {
        val docMap = documentFontCache.getOrPut(doc) { HashMap() }
        val cacheKey = "script_${script.name}"
        docMap[cacheKey]?.let { cached ->
            if (canEncodeScriptChars(cached, sampleText)) return cached
        }

        val bundledRes = when (script) {
            ScriptKind.DEVANAGARI -> R.font.noto_sans_devanagari
            ScriptKind.JAPANESE -> R.font.noto_sans_jp
            ScriptKind.KOREAN -> R.font.noto_sans_kr
            ScriptKind.CHINESE -> R.font.noto_sans_sc
            ScriptKind.UNICODE_LATIN -> R.font.noto_sans
        }
        val bundled = loadBundledResFont(doc, docMap, bundledRes)
        if (bundled != null && canEncodeScriptChars(bundled, sampleText)) {
            docMap[cacheKey] = bundled
            return bundled
        }

        // Fallback for scripts whose full glyph tables exceed single webfont subsets (CJK/Devanagari):
        // resolve system TTF or TrueTypeCollection (.ttc) with `embedSubset = true`
        val systemFont = loadSystemFontForScript(doc, docMap, script, sampleText)
        if (systemFont != null) {
            docMap[cacheKey] = systemFont
            return systemFont
        }

        return bundled
    }

    private fun loadBundledResFont(
        doc: PDDocument,
        docMap: MutableMap<String, PDType0Font>,
        @FontRes fontRes: Int
    ): PDType0Font? {
        val resKey = "res_$fontRes"
        docMap[resKey]?.let { return it }

        val ctx = appContext
        if (ctx != null) {
            val loaded = runCatching {
                ctx.resources.openRawResource(fontRes).use { stream ->
                    PDType0Font.load(doc, stream, true)
                }
            }.getOrNull()
            if (loaded != null) {
                docMap[resKey] = loaded
                return loaded
            }
        }

        val diskName = when (fontRes) {
            R.font.noto_sans_devanagari -> "noto_sans_devanagari.ttf"
            R.font.noto_sans_jp -> "noto_sans_jp.ttf"
            R.font.noto_sans_kr -> "noto_sans_kr.ttf"
            R.font.noto_sans_sc -> "noto_sans_sc.ttf"
            else -> "noto_sans.ttf"
        }
        val candidates = listOf(
            File("app/src/main/res/font/$diskName"),
            File("src/main/res/font/$diskName")
        )
        for (file in candidates) {
            if (file.exists() && file.canRead()) {
                val loaded = runCatching {
                    file.inputStream().use { stream ->
                        PDType0Font.load(doc, stream, true)
                    }
                }.getOrNull()
                if (loaded != null) {
                    docMap[resKey] = loaded
                    return loaded
                }
            }
        }
        return null
    }

    private fun loadSystemFontForScript(
        doc: PDDocument,
        docMap: MutableMap<String, PDType0Font>,
        script: ScriptKind,
        sampleText: String
    ): PDType0Font? {
        val fontDirs = listOfNotNull(
            File("/system/fonts"),
            File("/usr/local/share/android-cli/packs").takeIf { it.exists() }
                ?.walkTopDown()
                ?.maxDepth(6)
                ?.firstOrNull { it.isDirectory && it.name == "fonts" },
            File("/usr/share/fonts/truetype/noto")
        ).filter { it.exists() && it.isDirectory }

        val candidateNames: List<String> = when (script) {
            ScriptKind.DEVANAGARI -> listOf(
                "NotoSansDevanagari-Regular.ttf",
                "NotoSansDevanagariUI-Regular.ttf",
                "NotoSansDevanagari-VF.ttf",
                "NotoSansDevanagariUI-VF.ttf"
            )
            ScriptKind.CHINESE,
            ScriptKind.JAPANESE,
            ScriptKind.KOREAN -> listOf(
                "NotoSansCJK-Regular.ttc",
                "NotoSerifCJK-Regular.ttc",
                "DroidSansFallbackFull.ttf",
                "DroidSansFallback.ttf"
            )
            ScriptKind.UNICODE_LATIN -> listOf(
                "NotoSans-Regular.ttf",
                "Roboto-Regular.ttf"
            )
        }

        val ttcFacePreferred: String? = when (script) {
            ScriptKind.JAPANESE -> "NotoSansCJKjp-Regular"
            ScriptKind.KOREAN -> "NotoSansCJKkr-Regular"
            ScriptKind.CHINESE -> "NotoSansCJKsc-Regular"
            else -> null
        }

        for (dir in fontDirs) {
            for (name in candidateNames) {
                val file = File(dir, name)
                if (!file.exists() || !file.canRead()) continue
                val key = "sys_${file.absolutePath}_${ttcFacePreferred.orEmpty()}"
                docMap[key]?.let { cached ->
                    if (canEncodeScriptChars(cached, sampleText)) return cached
                }

                if (file.name.endsWith(".ttc", ignoreCase = true)) {
                    val loaded = runCatching {
                        TrueTypeCollection(file).use { ttc ->
                            val preferred = ttcFacePreferred?.let { runCatching { ttc.getFontByName(it) }.getOrNull() }
                            var chosenFont: PDType0Font? = preferred
                                ?.takeIf { hasTrueTypeGlyphTable(it) }
                                ?.let { ttf ->
                                    runCatching { PDType0Font.load(doc, ttf, true) }.getOrNull()
                                }
                            if (chosenFont == null || !canEncodeScriptChars(chosenFont, sampleText)) {
                                ttc.processAllFonts { ttf ->
                                    if (chosenFont == null && hasTrueTypeGlyphTable(ttf)) {
                                        val cand = runCatching { PDType0Font.load(doc, ttf, true) }.getOrNull()
                                        if (cand != null && canEncodeScriptChars(cand, sampleText)) {
                                            chosenFont = cand
                                        }
                                    }
                                }
                            }
                            chosenFont
                        }
                    }.getOrNull()
                    if (loaded != null) {
                        docMap[key] = loaded
                        return loaded
                    }
                } else {
                    val loaded = runCatching {
                        val parsed = com.tom_roush.fontbox.ttf.TTFParser().parse(file)
                        if (hasTrueTypeGlyphTable(parsed)) {
                            PDType0Font.load(doc, parsed, true)
                        } else {
                            parsed.close()
                            null
                        }
                    }.getOrNull()
                    if (loaded != null && canEncodeScriptChars(loaded, sampleText)) {
                        docMap[key] = loaded
                        return loaded
                    }
                }
            }
        }
        return null
    }

    private fun hasTrueTypeGlyphTable(ttf: com.tom_roush.fontbox.ttf.TrueTypeFont): Boolean {
        if (ttf is com.tom_roush.fontbox.ttf.OpenTypeFont && ttf.isPostScript) return false
        return runCatching { ttf.glyph != null }.getOrDefault(false)
    }
}
