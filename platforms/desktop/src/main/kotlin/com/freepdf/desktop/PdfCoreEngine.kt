package com.freepdf.desktop

import org.apache.pdfbox.Loader
import org.apache.pdfbox.multipdf.PDFMergerUtility
import org.apache.pdfbox.multipdf.Splitter
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.PDDocumentInformation
import org.apache.pdfbox.pdmodel.PDPage
import org.apache.pdfbox.pdmodel.PDPageContentStream
import org.apache.pdfbox.pdmodel.common.PDRectangle
import org.apache.pdfbox.pdmodel.encryption.AccessPermission
import org.apache.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import org.apache.pdfbox.pdmodel.font.PDType1Font
import org.apache.pdfbox.pdmodel.font.Standard14Fonts
import org.apache.pdfbox.pdmodel.graphics.image.JPEGFactory
import org.apache.pdfbox.pdmodel.graphics.image.LosslessFactory
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject
import org.apache.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.outline.PDDocumentOutline
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem
import org.apache.pdfbox.rendering.ImageType
import org.apache.pdfbox.rendering.PDFRenderer
import org.apache.pdfbox.text.PDFTextStripper
import org.apache.pdfbox.util.Matrix
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

object PdfCoreEngine {

    private fun loadDoc(bytes: ByteArray, password: String = ""): PDDocument {
        return if (password.isNotEmpty()) {
            Loader.loadPDF(bytes, password)
        } else {
            Loader.loadPDF(bytes)
        }
    }

    private fun saveBytes(doc: PDDocument): ByteArray {
        val out = ByteArrayOutputStream()
        doc.save(out)
        return out.toByteArray()
    }

    fun getPageCount(bytes: ByteArray, password: String = ""): Int {
        loadDoc(bytes, password).use { return it.numberOfPages }
    }

    fun isPasswordRequired(file: File): Boolean {
        return try {
            Loader.loadPDF(file).use { false }
        } catch (e: Exception) {
            e.message?.contains("password", ignoreCase = true) == true ||
                e.javaClass.simpleName.contains("InvalidPassword")
        }
    }

    fun renderPage(
        bytes: ByteArray,
        pageIndex: Int,
        scale: Float = 1.25f,
        invertColors: Boolean = false,
        password: String = ""
    ): BufferedImage? {
        return runCatching {
            loadDoc(bytes, password).use { doc ->
                if (pageIndex !in 0 until doc.numberOfPages) return null
                val img = PDFRenderer(doc).renderImage(pageIndex, scale.coerceIn(0.3f, 3.5f), ImageType.RGB)
                if (invertColors) invertImage(img) else img
            }
        }.getOrNull()
    }

    private fun invertImage(src: BufferedImage): BufferedImage {
        val out = BufferedImage(src.width, src.height, BufferedImage.TYPE_INT_RGB)
        for (y in 0 until src.height) {
            for (x in 0 until src.width) {
                val rgb = src.getRGB(x, y)
                val r = 255 - ((rgb shr 16) and 0xFF)
                val g = 255 - ((rgb shr 8) and 0xFF)
                val b = 255 - (rgb and 0xFF)
                out.setRGB(x, y, (r shl 16) or (g shl 8) or b)
            }
        }
        return out
    }

    fun extractBookmarks(bytes: ByteArray, password: String = ""): List<BookmarkEntry> {
        return runCatching {
            loadDoc(bytes, password).use { doc ->
                val result = mutableListOf<BookmarkEntry>()
                val outline = doc.documentCatalog.documentOutline ?: return emptyList()
                fun walk(item: PDOutlineItem?, level: Int) {
                    var current = item
                    while (current != null) {
                        val destPage = runCatching { current.findDestinationPage(doc) }.getOrNull()
                        val idx = if (destPage != null) doc.pages.indexOf(destPage) else 0
                        if (idx >= 0) {
                            result += BookmarkEntry(current.title ?: "Untitled", idx, level)
                        }
                        walk(current.firstChild, level + 1)
                        current = current.nextSibling
                    }
                }
                walk(outline.firstChild, 0)
                result
            }
        }.getOrDefault(emptyList())
    }

    fun addBookmark(bytes: ByteArray, title: String, pageIndex: Int, password: String = ""): ByteArray {
        loadDoc(bytes, password).use { doc ->
            val outline = doc.documentCatalog.documentOutline ?: PDDocumentOutline().also {
                doc.documentCatalog.documentOutline = it
            }
            val item = PDOutlineItem().apply {
                this.title = title.ifBlank { "Page ${pageIndex + 1}" }
                if (pageIndex in 0 until doc.numberOfPages) {
                    setDestination(doc.getPage(pageIndex))
                }
            }
            outline.addLast(item)
            return saveBytes(doc)
        }
    }

    fun searchText(bytes: ByteArray, query: String, password: String = ""): List<SearchHit> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return emptyList()
        val hits = mutableListOf<SearchHit>()
        runCatching {
            loadDoc(bytes, password).use { doc ->
                val stripper = PDFTextStripper()
                for (i in 0 until doc.numberOfPages) {
                    stripper.startPage = i + 1
                    stripper.endPage = i + 1
                    val text = stripper.getText(doc)
                    val idx = text.indexOf(trimmed, ignoreCase = true)
                    if (idx >= 0) {
                        val start = (idx - 32).coerceAtLeast(0)
                        val end = (idx + trimmed.length + 48).coerceAtMost(text.length)
                        val snippet = text.substring(start, end).replace(Regex("\\s+"), " ").trim()
                        hits += SearchHit(i, snippet)
                    }
                }
            }
        }
        return hits
    }

    private fun safePdfText(input: String): String {
        return input.map { if (it.code in 32..126 || it.code in 160..255) it else ' ' }.joinToString("")
    }

    private fun argbToColor(argb: Long): Color {
        val v = argb.toInt()
        return Color((v shr 16) and 0xFF, (v shr 8) and 0xFF, v and 0xFF)
    }

    fun burnAnnotations(
        bytes: ByteArray,
        annotations: List<DesktopAnnotation>,
        password: String = ""
    ): ByteArray {
        if (annotations.isEmpty()) return bytes
        loadDoc(bytes, password).use { doc ->
            val font = PDType1Font(Standard14Fonts.FontName.HELVETICA)
            val fontBold = PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD)

            val grouped = annotations.groupBy { it.pageIndex }
            for ((pageIdx, list) in grouped) {
                if (pageIdx !in 0 until doc.numberOfPages) continue
                val page = doc.getPage(pageIdx)
                val box = page.cropBox ?: page.mediaBox
                val pw = box.width
                val ph = box.height
                val ox = box.lowerLeftX
                val oy = box.lowerLeftY

                PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
                    for (ann in list) {
                        val color = argbToColor(ann.colorArgb)
                        when (ann.tool) {
                            DesktopTool.HIGHLIGHT -> {
                                val r = ann.rect ?: continue
                                cs.saveGraphicsState()
                                val gs = PDExtendedGraphicsState().apply { nonStrokingAlphaConstant = 0.35f }
                                cs.setGraphicsStateParameters(gs)
                                cs.setNonStrokingColor(color)
                                val x = ox + r.left * pw
                                val y = oy + (1f - r.bottom) * ph
                                cs.addRect(x, y, r.width * pw, r.height * ph)
                                cs.fill()
                                cs.restoreGraphicsState()
                            }
                            DesktopTool.REDACT -> {
                                val r = ann.rect ?: continue
                                cs.saveGraphicsState()
                                cs.setNonStrokingColor(Color.BLACK)
                                val x = ox + r.left * pw
                                val y = oy + (1f - r.bottom) * ph
                                cs.addRect(x, y, r.width * pw, r.height * ph)
                                cs.fill()
                                cs.restoreGraphicsState()
                            }
                            DesktopTool.INK -> {
                                if (ann.points.size < 2) continue
                                cs.saveGraphicsState()
                                cs.setStrokingColor(color)
                                cs.setLineWidth(ann.strokeWidth)
                                cs.setLineCapStyle(1)
                                cs.setLineJoinStyle(1)
                                val p0 = ann.points.first()
                                cs.moveTo(ox + p0.x * pw, oy + (1f - p0.y) * ph)
                                for (pt in ann.points.drop(1)) {
                                    cs.lineTo(ox + pt.x * pw, oy + (1f - pt.y) * ph)
                                }
                                cs.stroke()
                                cs.restoreGraphicsState()
                            }
                            DesktopTool.RECTANGLE -> {
                                val r = ann.rect ?: continue
                                cs.saveGraphicsState()
                                cs.setStrokingColor(color)
                                cs.setLineWidth(ann.strokeWidth)
                                val x = ox + r.left * pw
                                val y = oy + (1f - r.bottom) * ph
                                cs.addRect(x, y, r.width * pw, r.height * ph)
                                cs.stroke()
                                cs.restoreGraphicsState()
                            }
                            DesktopTool.ELLIPSE -> {
                                val r = ann.rect ?: continue
                                cs.saveGraphicsState()
                                cs.setStrokingColor(color)
                                cs.setLineWidth(ann.strokeWidth)
                                val cx = ox + ((r.left + r.right) / 2f) * pw
                                val cy = oy + (1f - (r.top + r.bottom) / 2f) * ph
                                val rx = (r.width * pw) / 2f
                                val ry = (r.height * ph) / 2f
                                val k = 0.55228475f
                                cs.moveTo(cx + rx, cy)
                                cs.curveTo(cx + rx, cy + k * ry, cx + k * rx, cy + ry, cx, cy + ry)
                                cs.curveTo(cx - k * rx, cy + ry, cx - rx, cy + k * ry, cx - rx, cy)
                                cs.curveTo(cx - rx, cy - k * ry, cx - k * rx, cy - ry, cx, cy - ry)
                                cs.curveTo(cx + k * rx, cy - ry, cx + rx, cy - k * ry, cx + rx, cy)
                                cs.stroke()
                                cs.restoreGraphicsState()
                            }
                            DesktopTool.LINE, DesktopTool.ARROW -> {
                                if (ann.points.size < 2) continue
                                val a = ann.points.first()
                                val b = ann.points.last()
                                val x1 = ox + a.x * pw
                                val y1 = oy + (1f - a.y) * ph
                                val x2 = ox + b.x * pw
                                val y2 = oy + (1f - b.y) * ph
                                cs.saveGraphicsState()
                                cs.setStrokingColor(color)
                                cs.setLineWidth(ann.strokeWidth)
                                cs.moveTo(x1, y1)
                                cs.lineTo(x2, y2)
                                cs.stroke()
                                if (ann.tool == DesktopTool.ARROW) {
                                    val angle = atan2((y2 - y1).toDouble(), (x2 - x1).toDouble())
                                    val headLen = 10.0 + ann.strokeWidth * 1.5
                                    val a1 = angle + Math.toRadians(150.0)
                                    val a2 = angle - Math.toRadians(150.0)
                                    cs.moveTo(x2, y2)
                                    cs.lineTo((x2 + headLen * cos(a1)).toFloat(), (y2 + headLen * sin(a1)).toFloat())
                                    cs.moveTo(x2, y2)
                                    cs.lineTo((x2 + headLen * cos(a2)).toFloat(), (y2 + headLen * sin(a2)).toFloat())
                                    cs.stroke()
                                }
                                cs.restoreGraphicsState()
                            }
                            DesktopTool.TEXT_BOX -> {
                                val r = ann.rect ?: continue
                                val x = ox + r.left * pw
                                val y = oy + (1f - r.top) * ph - ann.fontSize
                                cs.saveGraphicsState()
                                cs.beginText()
                                cs.setFont(font, ann.fontSize)
                                cs.setNonStrokingColor(color)
                                cs.newLineAtOffset(x, y)
                                val lines = safePdfText(ann.text).split("\n")
                                for ((idx, line) in lines.withIndex()) {
                                    if (idx > 0) cs.newLineAtOffset(0f, -(ann.fontSize * 1.25f))
                                    cs.showText(line)
                                }
                                cs.endText()
                                cs.restoreGraphicsState()
                            }
                            DesktopTool.STICKY_NOTE -> {
                                val r = ann.rect ?: continue
                                val x = ox + r.left * pw
                                val y = oy + (1f - r.top) * ph - 22f
                                cs.saveGraphicsState()
                                cs.setNonStrokingColor(Color(254, 240, 138))
                                cs.addRect(x, y - 24f, 150f, 46f)
                                cs.fill()
                                cs.setStrokingColor(Color(202, 138, 4))
                                cs.addRect(x, y - 24f, 150f, 46f)
                                cs.stroke()
                                cs.beginText()
                                cs.setFont(font, 9f)
                                cs.setNonStrokingColor(Color(66, 32, 6))
                                cs.newLineAtOffset(x + 6f, y + 8f)
                                cs.showText(safePdfText(ann.text.take(36)))
                                cs.endText()
                                cs.restoreGraphicsState()
                            }
                            DesktopTool.STAMP -> {
                                val r = ann.rect ?: continue
                                val x = ox + r.left * pw
                                val y = oy + (1f - r.top) * ph - 28f
                                val label = safePdfText(ann.text.ifBlank { "APPROVED" })
                                val w = (label.length * 10.5f + 24f).coerceAtLeast(100f)
                                cs.saveGraphicsState()
                                cs.setStrokingColor(color)
                                cs.setLineWidth(2.5f)
                                cs.addRect(x, y, w, 30f)
                                cs.stroke()
                                cs.beginText()
                                cs.setFont(fontBold, 14f)
                                cs.setNonStrokingColor(color)
                                cs.newLineAtOffset(x + 12f, y + 9f)
                                cs.showText(label)
                                cs.endText()
                                cs.restoreGraphicsState()
                            }
                            DesktopTool.SELECT -> {
                                val path = ann.imagePath
                                val r = ann.rect
                                if (path != null && r != null) {
                                    val imgFile = File(path)
                                    if (imgFile.exists()) {
                                        val pdImg = PDImageXObject.createFromFileByContent(imgFile, doc)
                                        val x = ox + r.left * pw
                                        val y = oy + (1f - r.bottom) * ph
                                        cs.drawImage(pdImg, x, y, r.width * pw, r.height * ph)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            return saveBytes(doc)
        }
    }

    fun addWatermark(bytes: ByteArray, text: String, opacity: Float = 0.22f, password: String = ""): ByteArray {
        val clean = safePdfText(text.ifBlank { "CONFIDENTIAL" })
        loadDoc(bytes, password).use { doc ->
            val font = PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD)
            for (page in doc.pages) {
                val box = page.cropBox ?: page.mediaBox
                PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
                    cs.saveGraphicsState()
                    val gs = PDExtendedGraphicsState().apply { nonStrokingAlphaConstant = opacity.coerceIn(0.05f, 0.9f) }
                    cs.setGraphicsStateParameters(gs)
                    cs.setNonStrokingColor(Color(100, 116, 139))
                    cs.beginText()
                    cs.setFont(font, 52f)
                    val cx = box.lowerLeftX + box.width * 0.22f
                    val cy = box.lowerLeftY + box.height * 0.35f
                    cs.setTextMatrix(Matrix.getRotateInstance(Math.toRadians(40.0), cx, cy))
                    cs.showText(clean)
                    cs.endText()
                    cs.restoreGraphicsState()
                }
            }
            return saveBytes(doc)
        }
    }

    fun addHeaderFooter(
        bytes: ByteArray,
        headerText: String,
        footerText: String,
        includePageNumbers: Boolean,
        batesPrefix: String = "",
        batesStart: Int = 1,
        password: String = ""
    ): ByteArray {
        loadDoc(bytes, password).use { doc ->
            val font = PDType1Font(Standard14Fonts.FontName.HELVETICA)
            val total = doc.numberOfPages
            for (i in 0 until total) {
                val page = doc.getPage(i)
                val box = page.cropBox ?: page.mediaBox
                PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
                    cs.setNonStrokingColor(Color(71, 85, 105))
                    if (headerText.isNotBlank()) {
                        cs.beginText()
                        cs.setFont(font, 9f)
                        cs.newLineAtOffset(box.lowerLeftX + 28f, box.upperRightY - 22f)
                        cs.showText(safePdfText(headerText))
                        cs.endText()
                    }
                    if (footerText.isNotBlank()) {
                        cs.beginText()
                        cs.setFont(font, 9f)
                        cs.newLineAtOffset(box.lowerLeftX + 28f, box.lowerLeftY + 14f)
                        cs.showText(safePdfText(footerText))
                        cs.endText()
                    }
                    if (includePageNumbers) {
                        val label = "Page ${i + 1} of $total"
                        cs.beginText()
                        cs.setFont(font, 9f)
                        cs.newLineAtOffset(box.lowerLeftX + box.width * 0.45f, box.lowerLeftY + 14f)
                        cs.showText(label)
                        cs.endText()
                    }
                    if (batesPrefix.isNotBlank()) {
                        val bates = safePdfText(batesPrefix) + String.format("%06d", batesStart + i)
                        cs.beginText()
                        cs.setFont(font, 9f)
                        cs.newLineAtOffset(box.upperRightX - 115f, box.lowerLeftY + 14f)
                        cs.showText(bates)
                        cs.endText()
                    }
                }
            }
            return saveBytes(doc)
        }
    }

    fun cropMargins(bytes: ByteArray, marginPt: Float, applyAll: Boolean, pageIndex: Int, password: String = ""): ByteArray {
        loadDoc(bytes, password).use { doc ->
            val targets = if (applyAll) (0 until doc.numberOfPages).toList() else listOf(pageIndex)
            for (i in targets) {
                if (i !in 0 until doc.numberOfPages) continue
                val page = doc.getPage(i)
                val b = page.cropBox ?: page.mediaBox
                val m = marginPt.coerceIn(0f, min(b.width, b.height) * 0.25f)
                page.cropBox = PDRectangle(b.lowerLeftX + m, b.lowerLeftY + m, b.width - 2 * m, b.height - 2 * m)
            }
            return saveBytes(doc)
        }
    }

    fun insertBlankPage(bytes: ByteArray, afterIndex: Int, password: String = ""): ByteArray {
        loadDoc(bytes, password).use { doc ->
            val refBox = if (doc.numberOfPages > 0) doc.getPage(afterIndex.coerceIn(0, doc.numberOfPages - 1)).mediaBox else PDRectangle.LETTER
            val blank = PDPage(refBox)
            if (afterIndex + 1 >= doc.numberOfPages) {
                doc.addPage(blank)
            } else {
                doc.pages.insertBefore(blank, doc.getPage(afterIndex + 1))
            }
            return saveBytes(doc)
        }
    }

    fun rotatePage(bytes: ByteArray, pageIndex: Int, deltaDeg: Int, allPages: Boolean = false, password: String = ""): ByteArray {
        loadDoc(bytes, password).use { doc ->
            val targets = if (allPages) (0 until doc.numberOfPages).toList() else listOf(pageIndex)
            for (i in targets) {
                if (i !in 0 until doc.numberOfPages) continue
                val p = doc.getPage(i)
                p.rotation = ((p.rotation + deltaDeg) % 360 + 360) % 360
            }
            return saveBytes(doc)
        }
    }

    fun duplicatePage(bytes: ByteArray, pageIndex: Int, password: String = ""): ByteArray {
        loadDoc(bytes, password).use { doc ->
            if (pageIndex !in 0 until doc.numberOfPages) return bytes
            val original = doc.getPage(pageIndex)
            val imported = doc.importPage(original)
            doc.pages.remove(imported)
            if (pageIndex + 1 >= doc.numberOfPages) {
                doc.addPage(imported)
            } else {
                doc.pages.insertBefore(imported, doc.getPage(pageIndex + 1))
            }
            return saveBytes(doc)
        }
    }

    fun deletePage(bytes: ByteArray, pageIndex: Int, password: String = ""): ByteArray {
        loadDoc(bytes, password).use { doc ->
            if (doc.numberOfPages <= 1 || pageIndex !in 0 until doc.numberOfPages) return bytes
            doc.removePage(pageIndex)
            return saveBytes(doc)
        }
    }

    fun movePage(bytes: ByteArray, fromIndex: Int, toIndex: Int, password: String = ""): ByteArray {
        loadDoc(bytes, password).use { doc ->
            if (fromIndex !in 0 until doc.numberOfPages || toIndex !in 0 until doc.numberOfPages || fromIndex == toIndex) return bytes
            val pages = (0 until doc.numberOfPages).map { doc.getPage(it) }.toMutableList()
            val moved = pages.removeAt(fromIndex)
            pages.add(toIndex, moved)
            while (doc.numberOfPages > 0) doc.removePage(0)
            for (p in pages) doc.addPage(p)
            return saveBytes(doc)
        }
    }

    fun extractPage(bytes: ByteArray, pageIndex: Int, outputFile: File, password: String = "") {
        loadDoc(bytes, password).use { src ->
            if (pageIndex !in 0 until src.numberOfPages) return
            PDDocument().use { dst ->
                dst.importPage(src.getPage(pageIndex))
                dst.save(outputFile)
            }
        }
    }

    fun mergePdfs(files: List<File>, outputFile: File) {
        val merger = PDFMergerUtility()
        merger.destinationFileName = outputFile.absolutePath
        for (f in files) merger.addSource(f)
        merger.mergeDocuments(null)
    }

    fun splitEveryN(bytes: ByteArray, n: Int, outDir: File, baseName: String, password: String = ""): Int {
        outDir.mkdirs()
        loadDoc(bytes, password).use { doc ->
            val splitter = Splitter().apply { setSplitAtPage(n.coerceAtLeast(1)) }
            val parts = splitter.split(doc)
            var count = 0
            for (part in parts) {
                count++
                part.use { it.save(File(outDir, "${baseName}_part_${count}.pdf")) }
            }
            return count
        }
    }

    fun compressPdf(bytes: ByteArray, level: CompressionLevel, password: String = ""): ByteArray {
        loadDoc(bytes, password).use { src ->
            val renderer = PDFRenderer(src)
            PDDocument().use { dst ->
                for (i in 0 until src.numberOfPages) {
                    val img = renderer.renderImageWithDPI(i, level.dpi, ImageType.RGB)
                    val box = src.getPage(i).cropBox ?: src.getPage(i).mediaBox
                    val page = PDPage(box)
                    dst.addPage(page)
                    val pdImg = JPEGFactory.createFromImage(dst, img, level.quality)
                    PDPageContentStream(dst, page).use { cs ->
                        cs.drawImage(pdImg, 0f, 0f, box.width, box.height)
                    }
                }
                return saveBytes(dst)
            }
        }
    }

    fun exportPagesToImages(bytes: ByteArray, outDir: File, baseName: String, format: String, dpi: Float = 150f, password: String = ""): Int {
        outDir.mkdirs()
        val ext = if (format.equals("jpg", true)) "jpg" else "png"
        loadDoc(bytes, password).use { doc ->
            val renderer = PDFRenderer(doc)
            for (i in 0 until doc.numberOfPages) {
                val img = renderer.renderImageWithDPI(i, dpi, ImageType.RGB)
                ImageIO.write(img, ext, File(outDir, "${baseName}_page_${i + 1}.$ext"))
            }
            return doc.numberOfPages
        }
    }

    fun imagesToPdf(files: List<File>, outputFile: File) {
        PDDocument().use { doc ->
            for (file in files) {
                val img = ImageIO.read(file) ?: continue
                val page = PDPage(PDRectangle(img.width.toFloat(), img.height.toFloat()))
                doc.addPage(page)
                val pdImg = LosslessFactory.createFromImage(doc, img)
                PDPageContentStream(doc, page).use { cs ->
                    cs.drawImage(pdImg, 0f, 0f, page.mediaBox.width, page.mediaBox.height)
                }
            }
            doc.save(outputFile)
        }
    }

    fun exportToText(bytes: ByteArray, outputFile: File, password: String = "") {
        loadDoc(bytes, password).use { doc ->
            val text = PDFTextStripper().getText(doc)
            outputFile.writeText(text, Charsets.UTF_8)
        }
    }

    fun textFileToPdf(inputFile: File, outputFile: File) {
        val lines = inputFile.readLines(Charsets.UTF_8)
        PDDocument().use { doc ->
            val font = PDType1Font(Standard14Fonts.FontName.HELVETICA)
            val fontSize = 10.5f
            val lineHeight = 14f
            val margin = 48f
            val pageRect = PDRectangle.LETTER
            val maxLines = ((pageRect.height - 2 * margin) / lineHeight).toInt().coerceAtLeast(1)

            var idx = 0
            while (idx < lines.size || idx == 0) {
                val page = PDPage(pageRect)
                doc.addPage(page)
                PDPageContentStream(doc, page).use { cs ->
                    cs.beginText()
                    cs.setFont(font, fontSize)
                    cs.newLineAtOffset(margin, pageRect.height - margin)
                    var count = 0
                    while (idx < lines.size && count < maxLines) {
                        val cleaned = safePdfText(lines[idx]).take(105)
                        cs.showText(cleaned)
                        cs.newLineAtOffset(0f, -lineHeight)
                        idx++
                        count++
                    }
                    cs.endText()
                }
                if (lines.isEmpty()) break
            }
            doc.save(outputFile)
        }
    }

    fun inspectSecurity(bytes: ByteArray, password: String = ""): SecuritySummary {
        return runCatching {
            loadDoc(bytes, password).use { doc ->
                val info = doc.documentInformation
                val keys = info.metadataKeys.count { !info.getCustomMetadataValue(it).isNullOrBlank() }
                val annCount = doc.pages.sumOf { runCatching { it.annotations.size }.getOrDefault(0) }
                val bmCount = extractBookmarks(bytes, password).size
                val sigs = runCatching {
                    doc.signatureDictionaries.map { sig ->
                        SignatureSummary(
                            fieldName = sig.name ?: "Signature",
                            signerName = sig.name ?: "Unknown",
                            reason = sig.reason ?: "",
                            location = sig.location ?: "",
                            subFilter = sig.subFilter ?: ""
                        )
                    }
                }.getOrDefault(emptyList())

                SecuritySummary(
                    isEncrypted = doc.isEncrypted,
                    metadataCount = keys,
                    hasXmp = doc.documentCatalog.metadata != null,
                    hasOpenAction = runCatching { doc.documentCatalog.openAction != null }.getOrDefault(false),
                    annotationCount = annCount,
                    bookmarkCount = bmCount,
                    signatures = sigs
                )
            }
        }.getOrDefault(SecuritySummary())
    }

    fun protectPdf(
        bytes: ByteArray,
        userPassword: String,
        ownerPassword: String,
        perms: PermissionsConfig,
        outputFile: File,
        currentPassword: String = ""
    ) {
        loadDoc(bytes, currentPassword).use { doc ->
            val ap = AccessPermission().apply {
                setCanPrint(perms.canPrint)
                setCanModify(perms.canModify)
                setCanExtractContent(perms.canCopy)
                setCanModifyAnnotations(perms.canAnnotate)
                setCanFillInForm(perms.canFillForms)
                setCanAssembleDocument(perms.canAssemble)
            }
            val spp = StandardProtectionPolicy(ownerPassword.ifBlank { userPassword }, userPassword, ap).apply {
                encryptionKeyLength = if (perms.useAes256) 256 else 128
            }
            doc.protect(spp)
            doc.save(outputFile)
        }
    }

    fun unlockPdf(bytes: ByteArray, password: String): ByteArray {
        loadDoc(bytes, password).use { doc ->
            doc.setAllSecurityToBeRemoved(true)
            return saveBytes(doc)
        }
    }

    fun sanitizePdf(bytes: ByteArray, config: SanitizeConfig, password: String = ""): ByteArray {
        loadDoc(bytes, password).use { doc ->
            if (config.removeInfo) {
                doc.documentInformation = PDDocumentInformation()
            }
            if (config.removeXmp) {
                doc.documentCatalog.metadata = null
            }
            if (config.removeActions) {
                doc.documentCatalog.openAction = null
                doc.documentCatalog.names = null
            }
            if (config.removeBookmarks) {
                doc.documentCatalog.documentOutline = null
            }
            if (config.removeAnnotations) {
                for (page in doc.pages) {
                    page.annotations = emptyList()
                }
            }
            return saveBytes(doc)
        }
    }

    fun comparePages(bytesA: ByteArray, bytesB: ByteArray, pageIndex: Int): DiffResult {
        val imgA = renderPage(bytesA, pageIndex, 1.0f)
        val imgB = renderPage(bytesB, pageIndex, 1.0f)
        var diffImg: BufferedImage? = null
        var changedPct = 0.0

        if (imgA != null && imgB != null) {
            val w = max(imgA.width, imgB.width)
            val h = max(imgA.height, imgB.height)
            val out = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB)
            var changed = 0L
            for (y in 0 until h) {
                for (x in 0 until w) {
                    val cA = if (x < imgA.width && y < imgA.height) imgA.getRGB(x, y) else 0xFFFFFF
                    val cB = if (x < imgB.width && y < imgB.height) imgB.getRGB(x, y) else 0xFFFFFF
                    val dr = abs(((cA shr 16) and 0xFF) - ((cB shr 16) and 0xFF))
                    val dg = abs(((cA shr 8) and 0xFF) - ((cB shr 8) and 0xFF))
                    val db = abs((cA and 0xFF) - (cB and 0xFF))
                    if (dr + dg + db > 28) {
                        changed++
                        out.setRGB(x, y, 0xEF4444)
                    } else {
                        out.setRGB(x, y, cB)
                    }
                }
            }
            changedPct = (changed.toDouble() / (w.toDouble() * h.toDouble())) * 100.0
            diffImg = out
        }

        val linesA = runCatching {
            loadDoc(bytesA).use { d ->
                if (pageIndex >= d.numberOfPages) emptyList()
                else PDFTextStripper().apply { startPage = pageIndex + 1; endPage = pageIndex + 1 }
                    .getText(d).lines().map { it.trim() }.filter { it.isNotEmpty() }
            }
        }.getOrDefault(emptyList())

        val linesB = runCatching {
            loadDoc(bytesB).use { d ->
                if (pageIndex >= d.numberOfPages) emptyList()
                else PDFTextStripper().apply { startPage = pageIndex + 1; endPage = pageIndex + 1 }
                    .getText(d).lines().map { it.trim() }.filter { it.isNotEmpty() }
            }
        }.getOrDefault(emptyList())

        val setA = linesA.toSet()
        val setB = linesB.toSet()
        val diffs = mutableListOf<Pair<Char, String>>()
        for (l in linesA) {
            if (l !in setB) diffs += ('-' to l)
        }
        for (l in linesB) {
            if (l !in setA) diffs += ('+' to l)
        }

        return DiffResult(pageIndex, diffImg, changedPct, diffs.take(120))
    }
}
