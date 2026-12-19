package com.example.freepdf.engine

import android.content.Context
import com.example.freepdf.model.BackgroundConfig
import com.example.freepdf.model.HeaderFooterConfig
import com.example.freepdf.model.NormalizedRect
import com.example.freepdf.model.PageDimension
import com.example.freepdf.model.PdfAnnotation
import com.example.freepdf.model.PdfBookmarkNode
import com.example.freepdf.model.PdfEmbeddedImageItem
import com.example.freepdf.model.PdfFormFieldItem
import com.example.freepdf.model.PdfLinkItem
import com.example.freepdf.model.PdfMetadata
import com.example.freepdf.model.PdfTextBlockEdit
import com.example.freepdf.model.PdfTextWord
import com.example.freepdf.model.SearchMatch
import com.example.freepdf.model.WatermarkConfig
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.cos.COSDictionary
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.PDResources
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.color.PDColor
import com.tom_roush.pdfbox.pdmodel.graphics.color.PDDeviceRGB
import com.tom_roush.pdfbox.pdmodel.interactive.action.PDActionGoTo
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationWidget
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAppearanceCharacteristicsDictionary
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.destination.PDPageDestination
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDDocumentOutline
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDAcroForm
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDCheckBox
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDTextField
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import java.io.File
import java.io.OutputStream
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.max
import kotlin.math.min

data class PdfParsedInfo(
    val pageCount: Int,
    val pageSizes: List<PageDimension>,
    val outline: List<PdfBookmarkNode>,
    val formFields: List<PdfFormFieldItem>,
    val embeddedImages: List<PdfEmbeddedImageItem> = emptyList(),
    val links: List<PdfLinkItem> = emptyList(),
    val metadata: PdfMetadata
)

/**
 * Pure on-device PDF parsing, text/coordinate extraction, search, sample generation,
 * and lossless save engine built on Apache PDFBox-Android.
 */
object PdfEngine {

    private val initialized = AtomicBoolean(false)

    fun ensureInitialized(context: Context) {
        PdfFontProvider.init(context.applicationContext)
        if (initialized.compareAndSet(false, true)) {
            PDFBoxResourceLoader.init(context.applicationContext)
        }
    }

    fun normalizeRotation(degrees: Int): Int {
        val mod = degrees % 360
        return if (mod < 0) mod + 360 else mod
    }

    fun loadDocumentInfo(file: File): PdfParsedInfo {
        PDDocument.load(file).use { doc ->
            val pageCount = doc.numberOfPages
            val pageSizes = ArrayList<PageDimension>(pageCount)
            for (i in 0 until pageCount) {
                val page = doc.getPage(i)
                val box = page.cropBox ?: page.mediaBox ?: PDRectangle.LETTER
                val rot = normalizeRotation(page.rotation)
                val dim = if (rot == 90 || rot == 270) {
                    PageDimension(box.height, box.width)
                } else {
                    PageDimension(box.width, box.height)
                }
                pageSizes.add(dim)
            }

            val info = doc.documentInformation
            val metadata = PdfMetadata(
                title = info?.title?.trim().orEmpty(),
                author = info?.author?.trim().orEmpty(),
                subject = info?.subject?.trim().orEmpty(),
                creator = info?.creator?.trim().orEmpty(),
                producer = info?.producer?.trim().orEmpty(),
                pdfVersion = doc.version.toString()
            )

            val outline = extractOutline(doc)
            val formFields = PdfAnnotationEngine.extractFormFields(doc)
            val embeddedImages = PdfContentEditEngine.extractEmbeddedImages(doc)
            val links = PdfContentEditEngine.extractLinks(doc)
            return PdfParsedInfo(
                pageCount = pageCount,
                pageSizes = pageSizes,
                outline = outline,
                formFields = formFields,
                embeddedImages = embeddedImages,
                links = links,
                metadata = metadata
            )
        }
    }

    private fun extractOutline(doc: PDDocument): List<PdfBookmarkNode> {
        val root = doc.documentCatalog?.documentOutline ?: return emptyList()
        val result = mutableListOf<PdfBookmarkNode>()
        var current: PDOutlineItem? = root.firstChild
        while (current != null) {
            collectOutlineItem(doc, current, level = 0, out = result)
            current = current.nextSibling
        }
        return result
    }

    private fun collectOutlineItem(
        doc: PDDocument,
        item: PDOutlineItem,
        level: Int,
        out: MutableList<PdfBookmarkNode>
    ) {
        val pageIndex = resolveOutlinePageIndex(doc, item)
        val title = item.title?.trim().orEmpty().ifEmpty { "Section (p. ${pageIndex + 1})" }
        out.add(
            PdfBookmarkNode(
                id = UUID.randomUUID().toString(),
                title = title,
                pageIndex = pageIndex,
                level = level,
                isUserAdded = false
            )
        )
        var child = item.firstChild
        while (child != null && out.size < 2000) {
            collectOutlineItem(doc, child, level + 1, out)
            child = child.nextSibling
        }
    }

    private fun resolveOutlinePageIndex(doc: PDDocument, item: PDOutlineItem): Int {
        return try {
            val dest = item.destination
            val pageDest: PDPageDestination? = when {
                dest is PDPageDestination -> dest
                item.action is PDActionGoTo -> (item.action as PDActionGoTo).destination as? PDPageDestination
                else -> null
            }
            val targetPage = pageDest?.page ?: item.findDestinationPage(doc)
            val idx = if (targetPage != null) doc.pages.indexOf(targetPage) else 0
            idx.coerceIn(0, max(0, doc.numberOfPages - 1))
        } catch (_: Exception) {
            0
        }
    }

    /**
     * Extracts individual words and their normalized [0..1] bounding boxes on a single page.
     * Coordinates are transformed into visual top-left space matching Android PdfRenderer output.
     */
    fun extractPageWords(file: File, pageIndex: Int): List<PdfTextWord> {
        PDDocument.load(file).use { doc ->
            if (pageIndex !in 0 until doc.numberOfPages) return emptyList()
            return extractWordsFromPage(doc, pageIndex)
        }
    }

    private fun extractWordsFromPage(doc: PDDocument, pageIndex: Int): List<PdfTextWord> {
        val page = doc.getPage(pageIndex)
        val box = page.cropBox ?: page.mediaBox ?: PDRectangle.LETTER
        val rot = normalizeRotation(page.rotation)
        val visualWidth = if (rot == 90 || rot == 270) box.height else box.width
        val visualHeight = if (rot == 90 || rot == 270) box.width else box.height
        if (visualWidth <= 0f || visualHeight <= 0f) return emptyList()

        val collectedWords = mutableListOf<PdfTextWord>()

        val stripper = object : PDFTextStripper() {
            override fun writeString(text: String?, textPositions: MutableList<TextPosition>?) {
                if (textPositions.isNullOrEmpty()) return
                val currentWord = StringBuilder()
                var minX = Float.MAX_VALUE
                var minY = Float.MAX_VALUE
                var maxX = Float.MIN_VALUE
                var maxY = Float.MIN_VALUE

                fun flushWord() {
                    val wordText = currentWord.toString().trim()
                    if (wordText.isNotEmpty() && minX < maxX && minY < maxY) {
                        val rect = NormalizedRect(
                            left = (minX / visualWidth).coerceIn(0f, 1f),
                            top = (minY / visualHeight).coerceIn(0f, 1f),
                            right = (maxX / visualWidth).coerceIn(0f, 1f),
                            bottom = (maxY / visualHeight).coerceIn(0f, 1f)
                        )
                        collectedWords.add(PdfTextWord(wordText, rect))
                    }
                    currentWord.clear()
                    minX = Float.MAX_VALUE
                    minY = Float.MAX_VALUE
                    maxX = Float.MIN_VALUE
                    maxY = Float.MIN_VALUE
                }

                for (pos in textPositions) {
                    val ch = pos.unicode ?: ""
                    if (ch.isBlank()) {
                        flushWord()
                    } else {
                        currentWord.append(ch)
                        val x = pos.xDirAdj
                        val yTop = pos.yDirAdj - pos.heightDir
                        val w = max(pos.widthDirAdj, 2f)
                        val h = max(pos.heightDir, 6f)
                        minX = min(minX, x)
                        minY = min(minY, yTop)
                        maxX = max(maxX, x + w)
                        maxY = max(maxY, yTop + h)
                    }
                }
                flushWord()
            }
        }
        stripper.sortByPosition = true
        stripper.startPage = pageIndex + 1
        stripper.endPage = pageIndex + 1
        stripper.getText(doc)
        return collectedWords
    }

    /**
     * Searches all pages in [file] for [query] (case-insensitive) and returns matches with
     * bounding rectangles and surrounding text snippets.
     */
    fun searchDocument(file: File, query: String): List<SearchMatch> {
        val cleanQuery = query.trim()
        if (cleanQuery.isEmpty()) return emptyList()
        val queryLower = cleanQuery.lowercase()
        val matches = mutableListOf<SearchMatch>()

        PDDocument.load(file).use { doc ->
            for (pageIndex in 0 until doc.numberOfPages) {
                val words = extractWordsFromPage(doc, pageIndex)
                if (words.isEmpty()) continue
                matches.addAll(findMatchesInWords(pageIndex, words, queryLower))
            }
        }
        return matches
    }

    /**
     * Pure matching helper (also directly unit-testable without PDF I/O).
     */
    fun findMatchesInWords(
        pageIndex: Int,
        words: List<PdfTextWord>,
        queryLower: String
    ): List<SearchMatch> {
        if (words.isEmpty() || queryLower.isEmpty()) return emptyList()
        val joinedBuilder = StringBuilder()
        val wordRanges = ArrayList<IntRange>(words.size)
        for ((index, word) in words.withIndex()) {
            if (index > 0) joinedBuilder.append(' ')
            val start = joinedBuilder.length
            joinedBuilder.append(word.text)
            val end = joinedBuilder.length
            wordRanges.add(start until end)
        }
        val fullText = joinedBuilder.toString()
        val fullLower = fullText.lowercase()
        val results = mutableListOf<SearchMatch>()
        var searchFrom = 0
        while (searchFrom < fullLower.length) {
            val foundIdx = fullLower.indexOf(queryLower, searchFrom)
            if (foundIdx < 0) break
            val foundEnd = foundIdx + queryLower.length

            val hitRects = mutableListOf<NormalizedRect>()
            for ((wIdx, range) in wordRanges.withIndex()) {
                if (range.first < foundEnd && range.last >= foundIdx) {
                    hitRects.add(words[wIdx].bounds)
                }
            }

            if (hitRects.isNotEmpty()) {
                val snippetStart = max(0, foundIdx - 24)
                val snippetEnd = min(fullText.length, foundEnd + 36)
                val prefix = if (snippetStart > 0) "…" else ""
                val suffix = if (snippetEnd < fullText.length) "…" else ""
                val snippet = prefix + fullText.substring(snippetStart, snippetEnd).trim() + suffix
                results.add(
                    SearchMatch(
                        id = "${pageIndex}_${foundIdx}",
                        pageIndex = pageIndex,
                        snippet = snippet,
                        rects = mergeLineRects(hitRects)
                    )
                )
            }
            searchFrom = foundEnd
        }
        return results
    }

    private fun mergeLineRects(rects: List<NormalizedRect>): List<NormalizedRect> {
        if (rects.size <= 1) return rects
        val merged = mutableListOf<NormalizedRect>()
        var current = rects.first()
        for (i in 1 until rects.size) {
            val next = rects[i]
            val sameLine = kotlin.math.abs(current.top - next.top) < 0.025f
            if (sameLine) {
                current = NormalizedRect(
                    left = min(current.left, next.left),
                    top = min(current.top, next.top),
                    right = max(current.right, next.right),
                    bottom = max(current.bottom, next.bottom)
                )
            } else {
                merged.add(current)
                current = next
            }
        }
        merged.add(current)
        return merged
    }

    /**
     * Rotates a NormalizedRect from base PDF page orientation into an extra clockwise rotation
     * (0, 90, 180, 270) applied in the viewer.
     */
    fun rotateNormalizedRect(rect: NormalizedRect, extraRotationCw: Int): NormalizedRect {
        return when (normalizeRotation(extraRotationCw)) {
            90 -> NormalizedRect(
                left = 1f - rect.bottom,
                top = rect.left,
                right = 1f - rect.top,
                bottom = rect.right
            )
            180 -> NormalizedRect(
                left = 1f - rect.right,
                top = 1f - rect.bottom,
                right = 1f - rect.left,
                bottom = 1f - rect.top
            )
            270 -> NormalizedRect(
                left = rect.top,
                top = 1f - rect.right,
                right = rect.bottom,
                bottom = 1f - rect.left
            )
            else -> rect
        }
    }

    /**
     * Saves a modified PDF to [outputStream] with updated page rotations, user-added bookmarks,
     * Phase 2 annotations/forms, and Phase 3 content edits.
     */
    fun saveEditedPdf(
        sourceFile: File,
        outputStream: OutputStream,
        extraPageRotations: Map<Int, Int>,
        userBookmarks: List<PdfBookmarkNode>,
        annotations: List<PdfAnnotation> = emptyList(),
        formFields: List<PdfFormFieldItem> = emptyList(),
        flattenForms: Boolean = false,
        textBlockEdits: List<PdfTextBlockEdit> = emptyList(),
        embeddedImages: List<PdfEmbeddedImageItem> = emptyList(),
        headerFooter: HeaderFooterConfig = HeaderFooterConfig(),
        watermark: WatermarkConfig = WatermarkConfig(),
        background: BackgroundConfig = BackgroundConfig(),
        links: List<PdfLinkItem> = emptyList()
    ) {
        PDDocument.load(sourceFile).use { doc ->
            val hasContentEdits = textBlockEdits.isNotEmpty() ||
                embeddedImages.any { it.deleted || it.currentBounds != it.originalBounds } ||
                headerFooter.hasAnyContent ||
                (watermark.enabled && watermark.text.isNotBlank()) ||
                background.enabled ||
                links.any { it.isCustomCreated || it.deleted }

            if (hasContentEdits || links.isNotEmpty()) {
                PdfContentEditEngine.applyContentEdits(
                    doc = doc,
                    textBlockEdits = textBlockEdits,
                    embeddedImages = embeddedImages,
                    headerFooter = headerFooter,
                    watermark = watermark,
                    background = background,
                    links = links
                )
            }

            if (annotations.isNotEmpty() || formFields.isNotEmpty()) {
                PdfAnnotationEngine.applyAnnotationsAndForms(
                    doc = doc,
                    annotations = annotations,
                    formFields = formFields,
                    flattenForms = flattenForms
                )
            }

            extraPageRotations.forEach { (pageIndex, extraDeg) ->
                if (pageIndex in 0 until doc.numberOfPages) {
                    val page = doc.getPage(pageIndex)
                    val updated = normalizeRotation(page.rotation + extraDeg)
                    page.rotation = updated
                }
            }

            if (userBookmarks.isNotEmpty()) {
                val catalog = doc.documentCatalog
                val outline = catalog.documentOutline ?: PDDocumentOutline().also {
                    catalog.documentOutline = it
                }
                for (bm in userBookmarks) {
                    if (bm.pageIndex in 0 until doc.numberOfPages) {
                        val item = PDOutlineItem().apply {
                            title = bm.title
                            setDestination(doc.getPage(bm.pageIndex))
                        }
                        outline.addLast(item)
                    }
                }
                outline.openNode()
            }

            doc.save(outputStream)
        }
    }

    /**
     * Generates a clean, multi-page sample PDF on-device so users can explore all Phases 1–3
     * capabilities without uploading or leaving the app.
     */
    fun createSamplePdf(targetFile: File) {
        PDDocument().use { doc ->
            doc.documentInformation.apply {
                title = "FreePDF Field Guide"
                author = "FreePDF Open Source Project"
                subject = "Privacy-First On-Device PDF Editing"
                creator = "FreePDF Android"
            }

            val outline = PDDocumentOutline()
            doc.documentCatalog.documentOutline = outline

            val sections = listOf(
                Triple(
                    "1. Privacy-First Architecture",
                    "On-Device Processing & Zero Uploads",
                    listOf(
                        "FreePDF processes every PDF directly on your Android device.",
                        "Documents never leave local storage, require no account, and",
                        "never receive watermarks or artificial usage limits.",
                        "",
                        "Core Phase 1 Viewer Capabilities:",
                        "- Multi-tab workspace with automatic local session recovery",
                        "- Hardware-accelerated lazy rendering for 500+ page documents",
                        "- Full-text search with bounding-box match highlights",
                        "- Tap or drag text selection with instant clipboard copy",
                        "- Lossless page rotation with undo/redo and PDF export"
                    )
                ),
                Triple(
                    "2. Navigation & Bookmarks",
                    "Sidebar Thumbnails, Outlines & Search",
                    listOf(
                        "Use the left sidebar to switch between lazy-loaded page",
                        "thumbnails and the document outline tree. You can also pin",
                        "custom bookmarks to any page and export them inside the PDF.",
                        "",
                        "Tip: Try searching for 'privacy', 'bookmarks', or 'rotation'",
                        "in the top search bar to jump directly between highlighted",
                        "matches across all pages of this guide."
                    )
                ),
                Triple(
                    "3. Adaptive Studio Layout",
                    "Built for Phones, Foldables & Tablets",
                    listOf(
                        "On compact phones, sidebars and document properties open in",
                        "focused sheets so the PDF canvas fills your screen. On",
                        "tablets and foldables, FreePDF expands into a desktop-class",
                        "three-pane workspace with persistent thumbnails and inspector.",
                        "",
                        "Keyboard Shortcuts (External Keyboard):",
                        "Ctrl+O: Open PDF       Ctrl+S: Download / Export PDF",
                        "Ctrl+F: Find in PDF    Ctrl+Z / Ctrl+Y: Undo / Redo",
                        "Ctrl+= / Ctrl+-: Zoom  Left / Right: Previous / Next Page"
                    )
                ),
                Triple(
                    "4. Annotate, Edit & Forms Studio",
                    "Phases 1-3 Active - MIT Licensed",
                    listOf(
                        "FreePDF is released under the permissive MIT License.",
                        "",
                        "Try Phase 2 & Phase 3 Tools on This Document:",
                        "- Highlight, underline, ink, shapes, sticky notes & e-signatures",
                        "- Switch to Edit tab to edit any line of text or add new text",
                        "- Insert/delete/replace/crop pages, add headers, Bates & watermarks",
                        "- Add URL or internal page links and fill AcroForm fields below:"
                    )
                )
            )

            sections.forEachIndexed { idx, (chapterTitle, subtitle, lines) ->
                val page = PDPage(PDRectangle.LETTER)
                doc.addPage(page)

                val bookmark = PDOutlineItem().apply {
                    title = chapterTitle
                    setDestination(page)
                }
                outline.addLast(bookmark)

                PDPageContentStream(doc, page).use { cs ->
                    cs.setNonStrokingColor(217, 45, 70)
                    cs.addRect(56f, 728f, 500f, 4f)
                    cs.fill()

                    cs.beginText()
                    cs.setFont(PDType1Font.HELVETICA_BOLD, 10f)
                    cs.setNonStrokingColor(100, 116, 139)
                    cs.newLineAtOffset(56f, 742f)
                    cs.showText("FREEPDF STUDIO  |  PAGE ${idx + 1} OF ${sections.size}")
                    cs.endText()

                    cs.beginText()
                    cs.setFont(PDType1Font.HELVETICA_BOLD, 22f)
                    cs.setNonStrokingColor(15, 23, 42)
                    cs.newLineAtOffset(56f, 692f)
                    cs.showText(chapterTitle)
                    cs.endText()

                    cs.beginText()
                    cs.setFont(PDType1Font.HELVETICA_OBLIQUE, 13f)
                    cs.setNonStrokingColor(217, 45, 70)
                    cs.newLineAtOffset(56f, 668f)
                    cs.showText(subtitle)
                    cs.endText()

                    var y = 626f
                    cs.setNonStrokingColor(30, 41, 59)
                    for (line in lines) {
                        if (line.isNotEmpty()) {
                            cs.beginText()
                            cs.setFont(PDType1Font.HELVETICA, 12f)
                            cs.newLineAtOffset(56f, y)
                            cs.showText(line)
                            cs.endText()
                        }
                        y -= 22f
                    }

                    if (idx == sections.lastIndex) {
                        cs.beginText()
                        cs.setFont(PDType1Font.HELVETICA_BOLD, 11f)
                        cs.newLineAtOffset(56f, 410f)
                        cs.showText("Reviewer Name:")
                        cs.endText()

                        cs.beginText()
                        cs.setFont(PDType1Font.HELVETICA_BOLD, 11f)
                        cs.newLineAtOffset(56f, 362f)
                        cs.showText("Reviewed & Approved:")
                        cs.endText()
                    }

                    cs.beginText()
                    cs.setFont(PDType1Font.COURIER, 9f)
                    cs.setNonStrokingColor(100, 116, 139)
                    cs.newLineAtOffset(56f, 48f)
                    cs.showText("Generated 100% locally on-device by FreePDF (MIT License)")
                    cs.endText()
                }
            }

            val lastPage = doc.getPage(doc.numberOfPages - 1)
            val acroForm = PDAcroForm(doc).apply {
                defaultResources = PDResources().apply {
                    put(COSName.getPDFName("Helv"), PDType1Font.HELVETICA)
                }
                defaultAppearance = "/Helv 11 Tf 0 g"
            }
            doc.documentCatalog.acroForm = acroForm
            val fieldAppearance = PDAppearanceCharacteristicsDictionary(
                COSDictionary()
            ).apply {
                borderColour = PDColor(floatArrayOf(0.35f, 0.42f, 0.55f), PDDeviceRGB.INSTANCE)
                background = PDColor(floatArrayOf(0.96f, 0.98f, 1f), PDDeviceRGB.INSTANCE)
            }

            val nameField = PDTextField(acroForm).apply {
                partialName = "ReviewerName"
                defaultAppearance = "/Helv 11 Tf 0 g"
            }
            val nameWidget = PDAnnotationWidget().apply {
                rectangle = PDRectangle(165f, 400f, 240f, 26f)
                page = lastPage
                appearanceCharacteristics = fieldAppearance
            }
            nameField.widgets = listOf(nameWidget)
            lastPage.annotations.add(nameWidget)
            acroForm.fields.add(nameField)

            val checkField = PDCheckBox(acroForm).apply {
                partialName = "ApprovedCheck"
            }
            val checkWidget = PDAnnotationWidget().apply {
                rectangle = PDRectangle(195f, 355f, 20f, 20f)
                page = lastPage
                appearanceCharacteristics = fieldAppearance
            }
            checkField.widgets = listOf(checkWidget)
            lastPage.annotations.add(checkWidget)
            acroForm.fields.add(checkField)

            outline.openNode()
            targetFile.parentFile?.mkdirs()
            doc.save(targetFile)
        }
    }
}
