package com.example.freepdf.engine

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.example.freepdf.model.DiffKind
import com.example.freepdf.model.DiffLine
import com.example.freepdf.model.NormalizedRect
import com.example.freepdf.model.OcrScriptLanguage
import com.example.freepdf.model.PageDiffSummary
import com.example.freepdf.model.PdfComparisonReport
import com.google.android.gms.tasks.Task
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import com.google.mlkit.vision.text.devanagari.DevanagariTextRecognizerOptions
import com.google.mlkit.vision.text.japanese.JapaneseTextRecognizerOptions
import com.google.mlkit.vision.text.korean.KoreanTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDFont
import com.tom_roush.pdfbox.pdmodel.graphics.state.RenderingMode
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class OcrRunResult(
    val pagesProcessed: Int,
    val recognizedWordsCount: Int,
    val recognizedLinesCount: Int
)

data class PixelDiffResult(
    val diffBitmap: Bitmap,
    val visualDiffPercent: Float,
    val changedPixels: Int,
    val totalPixels: Int
)

/**
 * On-device Multi-Language OCR (ML Kit Text Recognition v2 bundled models) and
 * Page-by-Page PDF Comparison (LCS Line Diff) Engine.
 */
object PdfOcrAndCompareEngine {

    suspend fun runOcrToSearchablePdf(
        sourceFile: File,
        targetFile: File,
        language: OcrScriptLanguage,
        pageIndices: List<Int>? = null,
        onProgress: (done: Int, total: Int) -> Unit = { _, _ -> }
    ): OcrRunResult {
        val recognizer = createRecognizer(language)
        val pfd = ParcelFileDescriptor.open(sourceFile, ParcelFileDescriptor.MODE_READ_ONLY)
        val renderer = PdfRenderer(pfd)

        var totalWords = 0
        var totalLines = 0
        var processedPages = 0

        try {
            PDDocument.load(sourceFile).use { doc ->
                val indicesToRun = (pageIndices ?: (0 until doc.numberOfPages).toList())
                    .filter { it in 0 until doc.numberOfPages && it < renderer.pageCount }
                    .distinct()
                    .sorted()

                val ocrFont = resolveOcrFont(doc, language)
                val totalCount = indicesToRun.size.coerceAtLeast(1)

                indicesToRun.forEachIndexed { stepIdx, pageIdx ->
                    val page = doc.getPage(pageIdx)
                    val box = page.cropBox ?: page.mediaBox ?: PDRectangle.LETTER
                    val rot = PdfEngine.normalizeRotation(page.rotation)

                    val bmp = renderer.openPage(pageIdx).use { rPage ->
                        val targetW = 1440
                        val ratio = rPage.height.toFloat() / max(1, rPage.width).toFloat()
                        val targetH = max(1, (targetW * ratio).roundToInt())
                        Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888).also {
                            it.eraseColor(Color.WHITE)
                            rPage.render(it, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                        }
                    }

                    val recognized = try {
                        recognizer.process(InputImage.fromBitmap(bmp, 0)).awaitResult()
                    } finally {
                        bmp.recycle()
                    }

                    val bw = max(1f, bmp.width.toFloat())
                    val bh = max(1f, bmp.height.toFloat())

                    val recognizedElements = mutableListOf<Pair<String, NormalizedRect>>()
                    for (block in recognized.textBlocks) {
                        for (line in block.lines) {
                            totalLines++
                            val elements = line.elements
                            if (elements.isNotEmpty()) {
                                for (el in elements) {
                                    val boxPx = el.boundingBox ?: continue
                                    val text = el.text.trim()
                                    if (text.isEmpty()) continue
                                    recognizedElements.add(
                                        text to NormalizedRect(
                                            left = (boxPx.left / bw).coerceIn(0f, 1f),
                                            top = (boxPx.top / bh).coerceIn(0f, 1f),
                                            right = (boxPx.right / bw).coerceIn(0f, 1f),
                                            bottom = (boxPx.bottom / bh).coerceIn(0f, 1f)
                                        )
                                    )
                                }
                            } else {
                                val boxPx = line.boundingBox ?: continue
                                val text = line.text.trim()
                                if (text.isNotEmpty()) {
                                    recognizedElements.add(
                                        text to NormalizedRect(
                                            left = (boxPx.left / bw).coerceIn(0f, 1f),
                                            top = (boxPx.top / bh).coerceIn(0f, 1f),
                                            right = (boxPx.right / bw).coerceIn(0f, 1f),
                                            bottom = (boxPx.bottom / bh).coerceIn(0f, 1f)
                                        )
                                    )
                                }
                            }
                        }
                    }

                    if (recognizedElements.isNotEmpty()) {
                        PDPageContentStream(
                            doc,
                            page,
                            PDPageContentStream.AppendMode.APPEND,
                            true,
                            true
                        ).use { cs ->
                            cs.setRenderingMode(RenderingMode.NEITHER)
                            for ((wordText, norm) in recognizedElements) {
                                val encodable = filterEncodableText(ocrFont, wordText)
                                if (encodable.isBlank()) continue
                                val pdfRect = PdfRedactionEngine.visualNormalizedToPdfRect(norm, box, rot)
                                val estPt = (pdfRect.height * 0.85f).coerceIn(6f, 48f)
                                val rawWidthPt = runCatching {
                                    (ocrFont.getStringWidth(encodable) / 1000f) * estPt
                                }.getOrDefault(pdfRect.width)
                                val hScalePct = if (rawWidthPt > 1f) {
                                    ((pdfRect.width / rawWidthPt) * 100f).coerceIn(30f, 220f)
                                } else {
                                    100f
                                }

                                cs.beginText()
                                cs.setFont(ocrFont, estPt)
                                cs.setHorizontalScaling(hScalePct)
                                cs.newLineAtOffset(pdfRect.lowerLeftX, pdfRect.lowerLeftY + pdfRect.height * 0.14f)
                                runCatching {
                                    cs.showText(encodable)
                                    totalWords++
                                }
                                cs.endText()
                            }
                        }
                    }

                    processedPages++
                    onProgress(stepIdx + 1, totalCount)
                }

                targetFile.parentFile?.mkdirs()
                doc.save(targetFile)
            }
        } finally {
            runCatching { recognizer.close() }
            runCatching { renderer.close() }
            runCatching { pfd.close() }
        }

        return OcrRunResult(
            pagesProcessed = processedPages,
            recognizedWordsCount = totalWords,
            recognizedLinesCount = totalLines
        )
    }

    fun comparePdfs(
        leftFile: File,
        rightFile: File,
        leftTitle: String,
        rightTitle: String
    ): PdfComparisonReport {
        val leftPages = extractNormalizedPageLines(leftFile)
        val rightPages = extractNormalizedPageLines(rightFile)
        val maxPages = max(leftPages.size, rightPages.size)
        val pageDiffs = ArrayList<PageDiffSummary>(maxPages)
        var totalAdditions = 0
        var totalRemovals = 0

        for (p in 0 until maxPages) {
            val lLines = leftPages.getOrElse(p) { emptyList() }
            val rLines = rightPages.getOrElse(p) { emptyList() }
            val diff = computeLineDiff(lLines, rLines)
            val adds = diff.count { it.kind == DiffKind.ADDED }
            val rems = diff.count { it.kind == DiffKind.REMOVED }
            totalAdditions += adds
            totalRemovals += rems
            pageDiffs.add(
                PageDiffSummary(
                    pageIndex = p,
                    diffLines = diff,
                    addedCount = adds,
                    removedCount = rems
                )
            )
        }

        return PdfComparisonReport(
            leftTitle = leftTitle,
            rightTitle = rightTitle,
            leftFilePath = leftFile.absolutePath,
            rightFilePath = rightFile.absolutePath,
            leftPageCount = leftPages.size,
            rightPageCount = rightPages.size,
            pageDiffs = pageDiffs,
            totalAdditions = totalAdditions,
            totalRemovals = totalRemovals
        )
    }

    /**
     * Renders both pages via PdfRenderer and computes a pixel-by-pixel visual diff overlay:
     * - Unchanged background pixels are softened to light grayscale context
     * - Pixels present/darker on Right (Added) are highlighted emerald (#22C55E)
     * - Pixels present/darker on Left (Removed) are highlighted crimson (#EF4444)
     * - Hue/ink shifts are highlighted violet (#A855F7)
     */
    fun computePagePixelDiffBitmap(
        leftFile: File,
        rightFile: File,
        pageIndex: Int,
        targetWidthPx: Int = 720
    ): PixelDiffResult? {
        if (!leftFile.exists() || !rightFile.exists() || pageIndex < 0) return null

        val leftBmp = renderSinglePageForDiff(leftFile, pageIndex, targetWidthPx)
        val rightBmpRaw = renderSinglePageForDiff(rightFile, pageIndex, targetWidthPx)
        if (leftBmp == null && rightBmpRaw == null) return null

        val width = max(leftBmp?.width ?: 1, rightBmpRaw?.width ?: 1).coerceAtLeast(1)
        val height = max(leftBmp?.height ?: 1, rightBmpRaw?.height ?: 1).coerceAtLeast(1)

        val lAligned = if (leftBmp != null && (leftBmp.width != width || leftBmp.height != height)) {
            Bitmap.createScaledBitmap(leftBmp, width, height, true).also {
                if (it !== leftBmp) leftBmp.recycle()
            }
        } else {
            leftBmp
        }
        val rAligned = if (rightBmpRaw != null && (rightBmpRaw.width != width || rightBmpRaw.height != height)) {
            Bitmap.createScaledBitmap(rightBmpRaw, width, height, true).also {
                if (it !== rightBmpRaw) rightBmpRaw.recycle()
            }
        } else {
            rightBmpRaw
        }

        return try {
            val total = width * height
            val lPixels = IntArray(total)
            val rPixels = IntArray(total)
            if (lAligned != null) {
                lAligned.getPixels(lPixels, 0, width, 0, 0, width, height)
            } else {
                lPixels.fill(Color.WHITE)
            }
            if (rAligned != null) {
                rAligned.getPixels(rPixels, 0, width, 0, 0, width, height)
            } else {
                rPixels.fill(Color.WHITE)
            }

            val outPixels = IntArray(total)
            var changed = 0
            val channelDiffThreshold = 26

            for (i in 0 until total) {
                val lc = lPixels[i]
                val rc = rPixels[i]
                val lr = (lc ushr 16) and 0xFF
                val lg = (lc ushr 8) and 0xFF
                val lb = lc and 0xFF
                val rr = (rc ushr 16) and 0xFF
                val rg = (rc ushr 8) and 0xFF
                val rb = rc and 0xFF

                val dr = kotlin.math.abs(lr - rr)
                val dg = kotlin.math.abs(lg - rg)
                val db = kotlin.math.abs(lb - rb)
                val maxDelta = max(dr, max(dg, db))

                if (maxDelta < channelDiffThreshold) {
                    val lum = (lr * 299 + lg * 587 + lb * 114) / 1000
                    // Fade unchanged ink slightly toward light gray so diff highlights pop cleanly
                    val softened = ((lum * 0.45f) + (255f * 0.55f)).roundToInt().coerceIn(0, 255)
                    outPixels[i] = Color.rgb(softened, softened, softened)
                } else {
                    changed++
                    val lLum = (lr * 299 + lg * 587 + lb * 114) / 1000
                    val rLum = (rr * 299 + rg * 587 + rb * 114) / 1000
                    outPixels[i] = when {
                        rLum + 18 < lLum -> Color.rgb(34, 197, 94)   // Added / darker on Right (#22C55E)
                        lLum + 18 < rLum -> Color.rgb(239, 68, 68)   // Removed / darker on Left (#EF4444)
                        else -> Color.rgb(168, 85, 247)              // Color/tint modification (#A855F7)
                    }
                }
            }

            val diffBitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            diffBitmap.setPixels(outPixels, 0, width, 0, 0, width, height)
            val pct = if (total > 0) (changed.toFloat() / total.toFloat()) * 100f else 0f
            PixelDiffResult(
                diffBitmap = diffBitmap,
                visualDiffPercent = pct,
                changedPixels = changed,
                totalPixels = total
            )
        } finally {
            lAligned?.let { if (!it.isRecycled) it.recycle() }
            rAligned?.let { if (!it.isRecycled) it.recycle() }
        }
    }

    private fun renderSinglePageForDiff(file: File, pageIndex: Int, targetWidthPx: Int): Bitmap? {
        return runCatching {
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    if (pageIndex !in 0 until renderer.pageCount) return null
                    renderer.openPage(pageIndex).use { page ->
                        val ratio = page.height.toFloat() / max(1, page.width).toFloat()
                        val w = targetWidthPx.coerceIn(180, 1200)
                        val h = max(1, (w * ratio).roundToInt())
                        Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { bmp ->
                            bmp.eraseColor(Color.WHITE)
                            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        }
                    }
                }
            }
        }.getOrNull()
    }

    fun computeLineDiff(leftLines: List<String>, rightLines: List<String>): List<DiffLine> {
        val n = leftLines.size
        val m = rightLines.size
        if (n == 0 && m == 0) return emptyList()

        // Guard memory on abnormally huge pages (> 1200 lines) with fast line-wise fallback
        if (n * m > 400_000) {
            val out = mutableListOf<DiffLine>()
            val common = min(n, m)
            for (i in 0 until common) {
                if (leftLines[i] == rightLines[i]) {
                    out.add(DiffLine(DiffKind.UNCHANGED, leftLines[i], i + 1, i + 1))
                } else {
                    out.add(DiffLine(DiffKind.REMOVED, leftLines[i], i + 1, null))
                    out.add(DiffLine(DiffKind.ADDED, rightLines[i], null, i + 1))
                }
            }
            for (i in common until n) out.add(DiffLine(DiffKind.REMOVED, leftLines[i], i + 1, null))
            for (j in common until m) out.add(DiffLine(DiffKind.ADDED, rightLines[j], null, j + 1))
            return out
        }

        val dp = Array(n + 1) { IntArray(m + 1) }
        for (i in n - 1 downTo 0) {
            for (j in m - 1 downTo 0) {
                dp[i][j] = if (leftLines[i] == rightLines[j]) {
                    1 + dp[i + 1][j + 1]
                } else {
                    max(dp[i + 1][j], dp[i][j + 1])
                }
            }
        }

        val result = mutableListOf<DiffLine>()
        var i = 0
        var j = 0
        while (i < n && j < m) {
            when {
                leftLines[i] == rightLines[j] -> {
                    result.add(DiffLine(DiffKind.UNCHANGED, leftLines[i], i + 1, j + 1))
                    i++
                    j++
                }
                dp[i + 1][j] >= dp[i][j + 1] -> {
                    result.add(DiffLine(DiffKind.REMOVED, leftLines[i], i + 1, null))
                    i++
                }
                else -> {
                    result.add(DiffLine(DiffKind.ADDED, rightLines[j], null, j + 1))
                    j++
                }
            }
        }
        while (i < n) {
            result.add(DiffLine(DiffKind.REMOVED, leftLines[i], i + 1, null))
            i++
        }
        while (j < m) {
            result.add(DiffLine(DiffKind.ADDED, rightLines[j], null, j + 1))
            j++
        }
        return result
    }

    private fun extractNormalizedPageLines(file: File): List<List<String>> {
        PDDocument.load(file).use { doc ->
            val stripper = PDFTextStripper().apply { sortByPosition = true }
            val result = ArrayList<List<String>>(doc.numberOfPages)
            for (p in 1..doc.numberOfPages) {
                stripper.startPage = p
                stripper.endPage = p
                val text = stripper.getText(doc).orEmpty()
                val lines = text.lines()
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                result.add(lines)
            }
            return result
        }
    }

    private fun createRecognizer(language: OcrScriptLanguage): TextRecognizer {
        return when (language) {
            OcrScriptLanguage.LATIN -> TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            OcrScriptLanguage.CHINESE -> TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build())
            OcrScriptLanguage.DEVANAGARI -> TextRecognition.getClient(DevanagariTextRecognizerOptions.Builder().build())
            OcrScriptLanguage.JAPANESE -> TextRecognition.getClient(JapaneseTextRecognizerOptions.Builder().build())
            OcrScriptLanguage.KOREAN -> TextRecognition.getClient(KoreanTextRecognizerOptions.Builder().build())
        }
    }

    private fun resolveOcrFont(doc: PDDocument, language: OcrScriptLanguage): PDFont =
        PdfFontProvider.resolveOcrFont(doc, language)

    private fun filterEncodableText(font: PDFont, raw: String): String =
        PdfFontProvider.filterEncodableText(font, raw).trim()

    private suspend fun <T> Task<T>.awaitResult(): T = suspendCancellableCoroutine { cont ->
        addOnSuccessListener { result ->
            if (cont.isActive) cont.resume(result)
        }
        addOnFailureListener { exc ->
            if (cont.isActive) cont.resumeWithException(exc)
        }
        addOnCanceledListener {
            if (cont.isActive) cont.cancel()
        }
    }
}
