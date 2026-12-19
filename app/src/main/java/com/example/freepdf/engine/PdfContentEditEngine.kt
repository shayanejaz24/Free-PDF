package com.example.freepdf.engine

import com.example.freepdf.model.BackgroundConfig
import com.example.freepdf.model.HeaderFooterConfig
import com.example.freepdf.model.LinkTarget
import com.example.freepdf.model.NormalizedRect
import com.example.freepdf.model.PdfEmbeddedImageItem
import com.example.freepdf.model.PdfFontFamily
import com.example.freepdf.model.PdfLinkItem
import com.example.freepdf.model.PdfTextBlockEdit
import com.example.freepdf.model.PdfTextWord
import com.example.freepdf.model.WatermarkConfig
import com.tom_roush.pdfbox.contentstream.PDFStreamEngine
import com.tom_roush.pdfbox.contentstream.operator.DrawObject
import com.tom_roush.pdfbox.contentstream.operator.Operator
import com.tom_roush.pdfbox.contentstream.operator.state.Concatenate
import com.tom_roush.pdfbox.contentstream.operator.state.Restore
import com.tom_roush.pdfbox.contentstream.operator.state.Save
import com.tom_roush.pdfbox.contentstream.operator.state.SetGraphicsStateParameters
import com.tom_roush.pdfbox.contentstream.operator.state.SetMatrix
import com.tom_roush.pdfbox.cos.COSBase
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import com.tom_roush.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState
import com.tom_roush.pdfbox.pdmodel.interactive.action.PDActionGoTo
import com.tom_roush.pdfbox.pdmodel.interactive.action.PDActionURI
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationLink
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDBorderStyleDictionary
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.destination.PDPageDestination
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.destination.PDPageXYZDestination
import com.tom_roush.pdfbox.util.Matrix
import java.io.File
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

data class PdfTextLineBlock(
    val text: String,
    val bounds: NormalizedRect,
    val estimatedFontSizePt: Float
)

/**
 * Handles Phase 3 PDF content operations using Apache PDFBox-Android:
 * - Line-block grouping for existing text editing
 * - Embedded image detection and repositioning/deletion
 * - Structural page insertion, deletion, replacement, and cropping
 * - Headers, footers, page numbers, Bates numbering, watermarks, backgrounds
 * - Hyperlinks (external URI & internal page jumps)
 */
object PdfContentEditEngine {

    fun groupWordsIntoLineBlocks(
        words: List<PdfTextWord>,
        pageHeightPt: Float
    ): List<PdfTextLineBlock> {
        if (words.isEmpty()) return emptyList()
        val sorted = words.sortedWith(compareBy<PdfTextWord> { (it.bounds.top + it.bounds.bottom) / 2f }.thenBy { it.bounds.left })
        val lines = mutableListOf<MutableList<PdfTextWord>>()

        for (word in sorted) {
            val midY = (word.bounds.top + word.bounds.bottom) / 2f
            val wordH = max(0.008f, word.bounds.bottom - word.bounds.top)
            val matchingLine = lines.lastOrNull { line ->
                val refMidY = line.map { (it.bounds.top + it.bounds.bottom) / 2f }.average().toFloat()
                val refH = max(0.008f, line.map { it.bounds.bottom - it.bounds.top }.average().toFloat())
                abs(midY - refMidY) <= max(0.014f, max(wordH, refH) * 0.65f)
            }
            if (matchingLine != null) {
                matchingLine.add(word)
            } else {
                lines.add(mutableListOf(word))
            }
        }

        return lines.map { lineWords ->
            val ordered = lineWords.sortedBy { it.bounds.left }
            val minL = ordered.minOf { it.bounds.left }
            val minT = ordered.minOf { it.bounds.top }
            val maxR = ordered.maxOf { it.bounds.right }
            val maxB = ordered.maxOf { it.bounds.bottom }
            val avgNormH = ordered.map { it.bounds.bottom - it.bounds.top }.average().toFloat()
            val estPt = (avgNormH * pageHeightPt * 0.95f).coerceIn(7f, 48f)
            PdfTextLineBlock(
                text = ordered.joinToString(" ") { it.text },
                bounds = NormalizedRect(minL, minT, maxR, maxB),
                estimatedFontSizePt = estPt
            )
        }
    }

    fun extractEmbeddedImages(doc: PDDocument): List<PdfEmbeddedImageItem> {
        val result = mutableListOf<PdfEmbeddedImageItem>()
        for (pageIdx in 0 until doc.numberOfPages) {
            val page = doc.getPage(pageIdx)
            val box = page.cropBox ?: page.mediaBox ?: PDRectangle.LETTER
            val collected = collectPageImagesWithBounds(page, box)
            collected.forEachIndexed { imgIdx, (_, bounds) ->
                result.add(
                    PdfEmbeddedImageItem(
                        id = "emb_${pageIdx}_$imgIdx",
                        pageIndex = pageIdx,
                        originalBounds = bounds,
                        currentBounds = bounds,
                        deleted = false
                    )
                )
            }
        }
        return result
    }

    fun extractPageImageXObjects(page: PDPage): List<PDImageXObject> {
        val box = page.cropBox ?: page.mediaBox ?: PDRectangle.LETTER
        return collectPageImagesWithBounds(page, box).map { it.first }
    }

    private fun collectPageImagesWithBounds(
        page: PDPage,
        pageBox: PDRectangle
    ): List<Pair<PDImageXObject, NormalizedRect>> {
        val found = mutableListOf<Pair<PDImageXObject, NormalizedRect>>()
        val engine = object : PDFStreamEngine() {
            init {
                addOperator(Concatenate())
                addOperator(DrawObject())
                addOperator(SetGraphicsStateParameters())
                addOperator(Save())
                addOperator(Restore())
                addOperator(SetMatrix())
            }

            override fun processOperator(operator: Operator, operands: MutableList<COSBase>) {
                if (operator.name == "Do" && operands.isNotEmpty()) {
                    val objectName = operands[0] as? COSName
                    val xobject = if (objectName != null) resources?.getXObject(objectName) else null
                    if (xobject is PDImageXObject) {
                        val ctm = graphicsState.currentTransformationMatrix
                        val rect = unitSquareToPdfRect(ctm)
                        val norm = PdfAnnotationEngine.pdfRectToNormalized(rect, pageBox)
                        val w = norm.right - norm.left
                        val h = norm.bottom - norm.top
                        if (w > 0.01f && h > 0.01f) {
                            found.add(xobject to norm)
                        }
                    }
                }
                super.processOperator(operator, operands)
            }
        }
        runCatching { engine.processPage(page) }
        return found
    }

    private fun unitSquareToPdfRect(ctm: Matrix): PDRectangle {
        val m00 = ctm.getValue(0, 0)
        val m01 = ctm.getValue(0, 1)
        val m10 = ctm.getValue(1, 0)
        val m11 = ctm.getValue(1, 1)
        val m20 = ctm.getValue(2, 0)
        val m21 = ctm.getValue(2, 1)

        val x0 = m20
        val y0 = m21
        val x1 = m00 + m20
        val y1 = m01 + m21
        val x2 = m10 + m20
        val y2 = m11 + m21
        val x3 = m00 + m10 + m20
        val y3 = m01 + m11 + m21

        val minX = minOf(x0, x1, x2, x3)
        val minY = minOf(y0, y1, y2, y3)
        val maxX = maxOf(x0, x1, x2, x3)
        val maxY = maxOf(y0, y1, y2, y3)
        return PDRectangle(minX, minY, max(1f, maxX - minX), max(1f, maxY - minY))
    }

    fun extractLinks(doc: PDDocument): List<PdfLinkItem> {
        val result = mutableListOf<PdfLinkItem>()
        for (pageIdx in 0 until doc.numberOfPages) {
            val page = doc.getPage(pageIdx)
            val box = page.cropBox ?: page.mediaBox ?: PDRectangle.LETTER
            page.annotations.forEachIndexed { annIdx, ann ->
                if (ann is PDAnnotationLink) {
                    val rect = ann.rectangle ?: return@forEachIndexed
                    val norm = PdfAnnotationEngine.pdfRectToNormalized(rect, box)
                    val target = resolveLinkTarget(doc, ann) ?: return@forEachIndexed
                    val label = ann.contents?.takeIf { it.isNotBlank() } ?: when (target) {
                        is LinkTarget.ExternalUrl -> target.url
                        is LinkTarget.InternalPage -> "Page ${target.targetPageIndex + 1}"
                    }
                    result.add(
                        PdfLinkItem(
                            id = "link_${pageIdx}_$annIdx",
                            pageIndex = pageIdx,
                            bounds = norm,
                            label = label,
                            target = target,
                            isCustomCreated = false,
                            deleted = false
                        )
                    )
                }
            }
        }
        return result
    }

    private fun resolveLinkTarget(doc: PDDocument, link: PDAnnotationLink): LinkTarget? {
        val action = link.action
        if (action is PDActionURI && !action.uri.isNullOrBlank()) {
            return LinkTarget.ExternalUrl(action.uri.trim())
        }
        val dest = when {
            link.destination is PDPageDestination -> link.destination as PDPageDestination
            action is PDActionGoTo && action.destination is PDPageDestination ->
                action.destination as PDPageDestination
            else -> null
        }
        val destPage = dest?.page
        if (destPage != null) {
            val idx = doc.pages.indexOf(destPage)
            if (idx >= 0) return LinkTarget.InternalPage(idx)
        }
        val pageNum = dest?.pageNumber ?: -1
        if (pageNum in 0 until doc.numberOfPages) {
            return LinkTarget.InternalPage(pageNum)
        }
        return null
    }

    fun insertBlankPage(sourceFile: File, targetFile: File, insertAfterIndex: Int) {
        PDDocument.load(sourceFile).use { doc ->
            val refIdx = insertAfterIndex.coerceIn(0, max(0, doc.numberOfPages - 1))
            val refPage = if (doc.numberOfPages > 0) doc.getPage(refIdx) else null
            val refBox = refPage?.cropBox ?: refPage?.mediaBox ?: PDRectangle.LETTER
            val blankPage = PDPage(PDRectangle(refBox.width, refBox.height))
            if (refPage != null) {
                doc.pages.insertAfter(blankPage, refPage)
            } else {
                doc.addPage(blankPage)
            }
            targetFile.parentFile?.mkdirs()
            doc.save(targetFile)
        }
    }

    fun deletePage(sourceFile: File, targetFile: File, pageIndex: Int) {
        PDDocument.load(sourceFile).use { doc ->
            if (doc.numberOfPages <= 1) error("Cannot delete the only remaining page.")
            if (pageIndex !in 0 until doc.numberOfPages) error("Page index out of bounds.")
            doc.removePage(pageIndex)
            targetFile.parentFile?.mkdirs()
            doc.save(targetFile)
        }
    }

    fun replacePageFromPdf(
        sourceFile: File,
        replacementPdfFile: File,
        targetFile: File,
        pageIndex: Int
    ) {
        PDDocument.load(sourceFile).use { doc ->
            if (pageIndex !in 0 until doc.numberOfPages) error("Page index out of bounds.")
            PDDocument.load(replacementPdfFile).use { repDoc ->
                if (repDoc.numberOfPages == 0) error("Replacement PDF has no pages.")
                val oldPage = doc.getPage(pageIndex)
                val imported = doc.importPage(repDoc.getPage(0))
                doc.pages.remove(imported)
                doc.pages.insertBefore(imported, oldPage)
                doc.pages.remove(oldPage)
            }
            targetFile.parentFile?.mkdirs()
            doc.save(targetFile)
        }
    }

    fun cropPages(
        sourceFile: File,
        targetFile: File,
        pageIndexOrNull: Int?,
        leftInsetFraction: Float,
        topInsetFraction: Float,
        rightInsetFraction: Float,
        bottomInsetFraction: Float
    ) {
        PDDocument.load(sourceFile).use { doc ->
            val indices = if (pageIndexOrNull != null) {
                listOf(pageIndexOrNull.coerceIn(0, max(0, doc.numberOfPages - 1)))
            } else {
                (0 until doc.numberOfPages).toList()
            }
            for (idx in indices) {
                val page = doc.getPage(idx)
                val box = page.cropBox ?: page.mediaBox ?: PDRectangle.LETTER
                val l = leftInsetFraction.coerceIn(0f, 0.4f)
                val t = topInsetFraction.coerceIn(0f, 0.4f)
                val r = rightInsetFraction.coerceIn(0f, 0.4f)
                val b = bottomInsetFraction.coerceIn(0f, 0.4f)

                val newX = box.lowerLeftX + box.width * l
                val newY = box.lowerLeftY + box.height * b
                val newW = max(36f, box.width * (1f - l - r))
                val newH = max(36f, box.height * (1f - t - b))
                val cropped = PDRectangle(newX, newY, newW, newH)
                page.cropBox = cropped
                page.mediaBox = cropped
            }
            targetFile.parentFile?.mkdirs()
            doc.save(targetFile)
        }
    }

    fun applyContentEdits(
        doc: PDDocument,
        textBlockEdits: List<PdfTextBlockEdit>,
        embeddedImages: List<PdfEmbeddedImageItem>,
        headerFooter: HeaderFooterConfig,
        watermark: WatermarkConfig,
        background: BackgroundConfig,
        links: List<PdfLinkItem>
    ) {
        val totalPages = doc.numberOfPages
        val textByPage = textBlockEdits.groupBy { it.pageIndex }
        val embByPage = embeddedImages.groupBy { it.pageIndex }
        val linksByPage = links.groupBy { it.pageIndex }

        for (pageIdx in 0 until totalPages) {
            val page = doc.getPage(pageIdx)
            val box = page.cropBox ?: page.mediaBox ?: PDRectangle.LETTER

            // 1. Page background tint (prepended under existing content)
            if (background.enabled) {
                PDPageContentStream(
                    doc,
                    page,
                    PDPageContentStream.AppendMode.PREPEND,
                    true,
                    true
                ).use { cs ->
                    val gs = PDExtendedGraphicsState().apply {
                        nonStrokingAlphaConstant = background.opacity.coerceIn(0.05f, 1f)
                    }
                    cs.setGraphicsStateParameters(gs)
                    val (r, g, b) = argbToRgb(background.colorArgb)
                    cs.setNonStrokingColor(r, g, b)
                    cs.addRect(box.lowerLeftX, box.lowerLeftY, box.width, box.height)
                    cs.fill()
                }
            }

            // 2. Embedded image moves/resizes/deletions
            val pageEmbedded = embByPage[pageIdx].orEmpty().filter {
                it.deleted || it.currentBounds != it.originalBounds
            }
            val xObjects = if (pageEmbedded.any { !it.deleted }) extractPageImageXObjects(page) else emptyList()

            val pageTexts = textByPage[pageIdx].orEmpty()
            val hasOverlayStream = pageEmbedded.isNotEmpty() ||
                pageTexts.isNotEmpty() ||
                headerFooter.hasAnyContent ||
                (watermark.enabled && watermark.text.isNotBlank())

            if (hasOverlayStream) {
                PDPageContentStream(
                    doc,
                    page,
                    PDPageContentStream.AppendMode.APPEND,
                    true,
                    true
                ).use { cs ->
                    // 2a. Mask original positions of moved/deleted embedded images
                    for (imgItem in pageEmbedded) {
                        val orig = PdfAnnotationEngine.normalizedToPdfRect(imgItem.originalBounds, box)
                        cs.setNonStrokingColor(255, 255, 255)
                        cs.addRect(orig.lowerLeftX - 1f, orig.lowerLeftY - 1f, orig.width + 2f, orig.height + 2f)
                        cs.fill()
                    }
                    // 2b. Redraw moved/resized embedded images
                    for (imgItem in pageEmbedded) {
                        if (imgItem.deleted) continue
                        val imgIdx = imgItem.id.substringAfterLast('_').toIntOrNull() ?: continue
                        val xObj = xObjects.getOrNull(imgIdx) ?: continue
                        val dest = PdfAnnotationEngine.normalizedToPdfRect(imgItem.currentBounds, box)
                        cs.drawImage(xObj, dest.lowerLeftX, dest.lowerLeftY, dest.width, dest.height)
                    }

                    // 3. Text block edits & added text
                    for (edit in pageTexts) {
                        if (!edit.isNewText) {
                            val orig = PdfAnnotationEngine.normalizedToPdfRect(edit.originalBounds, box)
                            cs.setNonStrokingColor(255, 255, 255)
                            cs.addRect(orig.lowerLeftX - 2f, orig.lowerLeftY - 2f, orig.width + 4f, orig.height + 4f)
                            cs.fill()
                        }
                        if (edit.newText.isNotBlank()) {
                            val font = PdfFontProvider.resolveFontForText(doc, edit.newText, edit.fontFamily)
                            val rect = PdfAnnotationEngine.normalizedToPdfRect(edit.currentBounds, box)
                            val (r, g, b) = argbToRgb(edit.colorArgb)
                            cs.setNonStrokingColor(r, g, b)
                            val lines = edit.newText.split('\n')
                            var cursorY = rect.upperRightY - edit.fontSizePt * 0.9f
                            for (rawLine in lines) {
                                val safeLine = PdfFontProvider.filterEncodableText(font, rawLine)
                                if (safeLine.isNotEmpty()) {
                                    cs.beginText()
                                    cs.setFont(font, edit.fontSizePt)
                                    cs.newLineAtOffset(rect.lowerLeftX, cursorY)
                                    cs.showText(safeLine)
                                    cs.endText()
                                }
                                cursorY -= edit.fontSizePt * 1.25f
                            }
                        }
                    }

                    // 4. Headers, footers, page numbers, and Bates numbering
                    if (headerFooter.hasAnyContent) {
                        drawHeaderFooterOnPage(doc, cs, box, pageIdx, totalPages, headerFooter)
                    }

                    // 5. Translucent angled watermark
                    if (watermark.enabled && watermark.text.isNotBlank()) {
                        drawWatermarkOnPage(doc, cs, box, watermark)
                    }
                }
            }

            // 6. Sync hyperlinks on pages that have tracked links
            if (linksByPage.containsKey(pageIdx)) {
                val activeLinks = linksByPage[pageIdx].orEmpty().filterNot { it.deleted }
                val existingAnns = page.annotations.toMutableList()
                existingAnns.removeAll { it is PDAnnotationLink }
                for (link in activeLinks) {
                    val pdLink = PDAnnotationLink().apply {
                        rectangle = PdfAnnotationEngine.normalizedToPdfRect(link.bounds, box)
                        contents = link.label
                        borderStyle = PDBorderStyleDictionary().apply { width = 0f }
                        when (val t = link.target) {
                            is LinkTarget.ExternalUrl -> {
                                action = PDActionURI().apply { uri = t.url }
                            }
                            is LinkTarget.InternalPage -> {
                                val targetIdx = t.targetPageIndex.coerceIn(0, max(0, totalPages - 1))
                                destination = PDPageXYZDestination().apply {
                                    setPage(doc.getPage(targetIdx))
                                }
                            }
                        }
                    }
                    existingAnns.add(pdLink)
                }
                page.annotations = existingAnns
            }
        }
    }

    private fun drawHeaderFooterOnPage(
        doc: PDDocument,
        cs: PDPageContentStream,
        box: PDRectangle,
        pageIndex: Int,
        totalPages: Int,
        cfg: HeaderFooterConfig
    ) {
        val size = cfg.fontSizePt.coerceIn(7f, 18f)
        val (r, g, b) = argbToRgb(cfg.colorArgb)
        cs.setNonStrokingColor(r, g, b)

        val marginX = 36f
        val topY = box.upperRightY - 22f
        val bottomY = box.lowerLeftY + 18f

        fun drawAligned(text: String, y: Float, align: Int) {
            if (text.isBlank()) return
            val font = PdfFontProvider.resolveFontForText(doc, text, PdfFontFamily.HELVETICA)
            val clean = PdfFontProvider.filterEncodableText(font, text).trim()
            if (clean.isBlank()) return
            val textWidth = (font.getStringWidth(clean) / 1000f) * size
            val x = when (align) {
                0 -> box.lowerLeftX + marginX
                1 -> box.lowerLeftX + (box.width - textWidth) / 2f
                else -> box.upperRightX - marginX - textWidth
            }
            cs.beginText()
            cs.setFont(font, size)
            cs.newLineAtOffset(x, y)
            cs.showText(clean)
            cs.endText()
        }

        drawAligned(cfg.headerLeft, topY, 0)
        drawAligned(cfg.headerCenter, topY, 1)
        drawAligned(cfg.headerRight, topY, 2)

        val pageNumStr = if (cfg.pageNumberEnabled) "Page ${pageIndex + 1} of $totalPages" else ""
        val batesStr = if (cfg.batesEnabled) {
            val seq = (cfg.batesStartNumber + pageIndex).coerceAtLeast(0)
            val padded = seq.toString().padStart(cfg.batesDigits.coerceIn(3, 10), '0')
            "${cfg.batesPrefix}$padded"
        } else ""

        val resolvedFooterCenter = cfg.footerCenter.ifBlank { pageNumStr }
        val resolvedFooterRight = cfg.footerRight.ifBlank { batesStr }

        drawAligned(cfg.footerLeft, bottomY, 0)
        drawAligned(resolvedFooterCenter, bottomY, 1)
        drawAligned(resolvedFooterRight, bottomY, 2)
    }

    private fun drawWatermarkOnPage(
        doc: PDDocument,
        cs: PDPageContentStream,
        box: PDRectangle,
        watermark: WatermarkConfig
    ) {
        if (watermark.text.isBlank()) return
        val font = PdfFontProvider.resolveFontForText(doc, watermark.text, PdfFontFamily.HELVETICA, bold = true)
        val clean = PdfFontProvider.filterEncodableText(font, watermark.text).trim()
        if (clean.isBlank()) return
        val size = watermark.fontSizePt.coerceIn(16f, 96f)
        val gs = PDExtendedGraphicsState().apply {
            nonStrokingAlphaConstant = watermark.opacity.coerceIn(0.05f, 0.85f)
        }
        cs.setGraphicsStateParameters(gs)
        val (r, g, b) = argbToRgb(watermark.colorArgb)
        cs.setNonStrokingColor(r, g, b)

        val textWidth = (font.getStringWidth(clean) / 1000f) * size
        val cx = box.lowerLeftX + box.width / 2f
        val cy = box.lowerLeftY + box.height / 2f
        val rad = Math.toRadians((-watermark.rotationDeg).toDouble())
        val matrix = Matrix.getRotateInstance(rad, cx, cy)
        matrix.translate(-textWidth / 2f, -size / 3f)

        cs.beginText()
        cs.setFont(font, size)
        cs.setTextMatrix(matrix)
        cs.showText(clean)
        cs.endText()
    }

    private fun argbToRgb(argb: Long): Triple<Int, Int, Int> {
        val r = ((argb shr 16) and 0xFFL).toInt()
        val g = ((argb shr 8) and 0xFFL).toInt()
        val b = (argb and 0xFFL).toInt()
        return Triple(r, g, b)
    }
}
