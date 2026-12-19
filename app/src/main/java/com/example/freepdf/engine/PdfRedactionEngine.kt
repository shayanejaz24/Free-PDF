package com.example.freepdf.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import com.example.freepdf.model.NormalizedRect
import com.example.freepdf.model.RedactionMark
import com.tom_roush.pdfbox.contentstream.PDFStreamEngine
import com.tom_roush.pdfbox.contentstream.operator.Operator
import com.tom_roush.pdfbox.contentstream.operator.state.Concatenate
import com.tom_roush.pdfbox.contentstream.operator.state.Restore
import com.tom_roush.pdfbox.contentstream.operator.state.Save
import com.tom_roush.pdfbox.contentstream.operator.state.SetGraphicsStateParameters
import com.tom_roush.pdfbox.contentstream.operator.state.SetMatrix
import com.tom_roush.pdfbox.contentstream.operator.text.BeginText
import com.tom_roush.pdfbox.contentstream.operator.text.EndText
import com.tom_roush.pdfbox.contentstream.operator.text.MoveText
import com.tom_roush.pdfbox.contentstream.operator.text.MoveTextSetLeading
import com.tom_roush.pdfbox.contentstream.operator.text.NextLine
import com.tom_roush.pdfbox.contentstream.operator.text.SetCharSpacing
import com.tom_roush.pdfbox.contentstream.operator.text.SetFontAndSize
import com.tom_roush.pdfbox.contentstream.operator.text.SetTextHorizontalScaling
import com.tom_roush.pdfbox.contentstream.operator.text.SetTextLeading
import com.tom_roush.pdfbox.contentstream.operator.text.SetTextRenderingMode
import com.tom_roush.pdfbox.contentstream.operator.text.SetTextRise
import com.tom_roush.pdfbox.contentstream.operator.text.SetWordSpacing
import com.tom_roush.pdfbox.contentstream.operator.text.ShowText
import com.tom_roush.pdfbox.contentstream.operator.text.ShowTextAdjusted
import com.tom_roush.pdfbox.contentstream.operator.text.ShowTextLine
import com.tom_roush.pdfbox.contentstream.operator.text.ShowTextLineAndSpace
import com.tom_roush.pdfbox.cos.COSArray
import com.tom_roush.pdfbox.cos.COSBase
import com.tom_roush.pdfbox.cos.COSFloat
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.cos.COSString
import com.tom_roush.pdfbox.pdfwriter.ContentStreamWriter
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.common.PDStream
import com.tom_roush.pdfbox.pdmodel.font.PDFont
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import com.tom_roush.pdfbox.util.Matrix
import com.tom_roush.pdfbox.util.Vector
import java.io.ByteArrayInputStream
import java.io.File
import kotlin.math.max
import kotlin.math.min

data class RedactionResult(
    val redactedRegionsCount: Int,
    val removedGlyphsCount: Int,
    val redactedImagesCount: Int,
    val removedAnnotationsCount: Int
)

/**
 * True, permanent on-device PDF redaction engine.
 * Strips intersecting text glyphs from PDF content streams (preserving exact layout offsets
 * of surrounding unredacted text), blacks out pixels in intersecting embedded image XObjects,
 * removes overlapping annotations/links/widgets, and burns permanent black boxes.
 */
object PdfRedactionEngine {

    fun applyPermanentRedactions(
        sourceFile: File,
        targetFile: File,
        marks: List<RedactionMark>
    ): RedactionResult {
        if (marks.isEmpty()) {
            sourceFile.copyTo(targetFile, overwrite = true)
            return RedactionResult(0, 0, 0, 0)
        }

        val marksByPage = marks.groupBy { it.pageIndex }
        var totalRemovedGlyphs = 0
        var totalRedactedImages = 0
        var totalRemovedAnnotations = 0

        PDDocument.load(sourceFile).use { doc ->
            for ((pageIndex, pageMarks) in marksByPage) {
                if (pageIndex !in 0 until doc.numberOfPages || pageMarks.isEmpty()) continue
                val page = doc.getPage(pageIndex)
                val box = page.cropBox ?: page.mediaBox ?: PDRectangle.LETTER
                val rot = PdfEngine.normalizeRotation(page.rotation)
                val pdfRects = pageMarks.map { visualNormalizedToPdfRect(it.bounds, box, rot) }

                // 1. Remove any annotations/links/widgets intersecting redaction boxes
                val existingAnns = page.annotations
                if (existingAnns.isNotEmpty()) {
                    val toRemove = existingAnns.filter { ann ->
                        val r = ann.rectangle ?: return@filter false
                        pdfRects.any { redactRect -> rectsOverlap(r, redactRect, padPt = 1.5f) }
                    }
                    if (toRemove.isNotEmpty()) {
                        existingAnns.removeAll(toRemove)
                        totalRemovedAnnotations += toRemove.size
                    }
                }

                // 2. Scrub text glyphs and detect intersecting embedded images from page stream
                val streamRewriter = RedactingStreamRewriter(
                    redactRects = pdfRects,
                    onImageHit = { xObjName, imgRect ->
                        val xObj = page.resources?.getXObject(xObjName)
                        if (xObj is PDImageXObject) {
                            val updated = redactImageXObjectPixels(doc, xObj, imgRect, pdfRects)
                            if (updated != null) {
                                page.resources.put(xObjName, updated)
                                totalRedactedImages++
                            }
                        }
                    }
                )
                streamRewriter.processPage(page)
                totalRemovedGlyphs += streamRewriter.removedGlyphCount

                if (streamRewriter.removedGlyphCount > 0) {
                    val newStream = PDStream(doc)
                    newStream.createOutputStream(COSName.FLATE_DECODE).use { out ->
                        ContentStreamWriter(out).writeTokens(streamRewriter.outputTokens)
                    }
                    page.setContents(newStream)
                }

                // 3. Burn permanent opaque black redaction boxes over redacted areas
                PDPageContentStream(
                    doc,
                    page,
                    PDPageContentStream.AppendMode.APPEND,
                    true,
                    true
                ).use { cs ->
                    cs.setNonStrokingColor(0, 0, 0)
                    for (r in pdfRects) {
                        cs.addRect(r.lowerLeftX, r.lowerLeftY, r.width, r.height)
                        cs.fill()
                    }
                }
            }

            targetFile.parentFile?.mkdirs()
            doc.save(targetFile)
        }

        return RedactionResult(
            redactedRegionsCount = marks.size,
            removedGlyphsCount = totalRemovedGlyphs,
            redactedImagesCount = totalRedactedImages,
            removedAnnotationsCount = totalRemovedAnnotations
        )
    }

    /**
     * Maps a NormalizedRect in viewer visual top-left space (after page.rotation) to raw PDF
     * user-space PDRectangle matching pageBox and content-stream coordinates.
     */
    fun visualNormalizedToPdfRect(
        norm: NormalizedRect,
        box: PDRectangle,
        pageRotationCw: Int
    ): PDRectangle {
        val rot = PdfEngine.normalizeRotation(pageRotationCw)
        val p1 = visualNormPointToPdf(norm.left, norm.top, box, rot)
        val p2 = visualNormPointToPdf(norm.right, norm.bottom, box, rot)
        val minX = min(p1.first, p2.first)
        val maxX = max(p1.first, p2.first)
        val minY = min(p1.second, p2.second)
        val maxY = max(p1.second, p2.second)
        return PDRectangle(minX, minY, max(2f, maxX - minX), max(2f, maxY - minY))
    }

    private fun visualNormPointToPdf(
        vx: Float,
        vy: Float,
        box: PDRectangle,
        rot: Int
    ): Pair<Float, Float> {
        return when (rot) {
            90 -> (box.lowerLeftX + vy * box.width) to (box.lowerLeftY + vx * box.height)
            180 -> (box.lowerLeftX + (1f - vx) * box.width) to (box.lowerLeftY + vy * box.height)
            270 -> (box.lowerLeftX + (1f - vy) * box.width) to (box.lowerLeftY + (1f - vx) * box.height)
            else -> (box.lowerLeftX + vx * box.width) to (box.lowerLeftY + (1f - vy) * box.height)
        }
    }

    private fun redactImageXObjectPixels(
        doc: PDDocument,
        xObj: PDImageXObject,
        imgPdfRect: PDRectangle,
        redactRects: List<PDRectangle>
    ): PDImageXObject? {
        val bmp = runCatching { xObj.image }.getOrNull() ?: return null
        return try {
            val mutable = bmp.copy(Bitmap.Config.ARGB_8888, true) ?: return null
            val canvas = Canvas(mutable)
            val paint = Paint().apply {
                color = Color.BLACK
                style = Paint.Style.FILL
            }
            val iw = max(1f, imgPdfRect.width)
            val ih = max(1f, imgPdfRect.height)
            var touched = false
            for (r in redactRects) {
                if (!rectsOverlap(imgPdfRect, r, padPt = 0f)) continue
                val ox0 = max(imgPdfRect.lowerLeftX, r.lowerLeftX)
                val ox1 = min(imgPdfRect.upperRightX, r.upperRightX)
                val oy0 = max(imgPdfRect.lowerLeftY, r.lowerLeftY)
                val oy1 = min(imgPdfRect.upperRightY, r.upperRightY)
                if (ox1 > ox0 && oy1 > oy0) {
                    val leftPx = ((ox0 - imgPdfRect.lowerLeftX) / iw) * mutable.width
                    val rightPx = ((ox1 - imgPdfRect.lowerLeftX) / iw) * mutable.width
                    val topPx = (1f - (oy1 - imgPdfRect.lowerLeftY) / ih) * mutable.height
                    val bottomPx = (1f - (oy0 - imgPdfRect.lowerLeftY) / ih) * mutable.height
                    canvas.drawRect(leftPx, topPx, rightPx, bottomPx, paint)
                    touched = true
                }
            }
            if (!touched) {
                mutable.recycle()
                null
            } else {
                val out = LosslessFactory.createFromImage(doc, mutable)
                mutable.recycle()
                out
            }
        } finally {
            bmp.recycle()
        }
    }

    private fun rectsOverlap(a: PDRectangle, b: PDRectangle, padPt: Float): Boolean {
        return a.lowerLeftX <= b.upperRightX + padPt &&
            a.upperRightX >= b.lowerLeftX - padPt &&
            a.lowerLeftY <= b.upperRightY + padPt &&
            a.upperRightY >= b.lowerLeftY - padPt
    }

    private data class RecordedGlyph(
        val shouldRedact: Boolean,
        val fontWidthThousandths: Float
    )

    private class RedactingStreamRewriter(
        private val redactRects: List<PDRectangle>,
        private val onImageHit: (COSName, PDRectangle) -> Unit
    ) : PDFStreamEngine() {

        val outputTokens = mutableListOf<Any>()
        var removedGlyphCount = 0
            private set

        private val recordedGlyphs = mutableListOf<RecordedGlyph>()
        private var trackingTextOp = false
        private val handledImageNames = mutableSetOf<String>()

        init {
            addOperator(BeginText())
            addOperator(EndText())
            addOperator(MoveText())
            addOperator(MoveTextSetLeading())
            addOperator(NextLine())
            addOperator(SetCharSpacing())
            addOperator(SetFontAndSize())
            addOperator(SetTextHorizontalScaling())
            addOperator(SetTextLeading())
            addOperator(SetTextRenderingMode())
            addOperator(SetTextRise())
            addOperator(SetWordSpacing())
            addOperator(ShowText())
            addOperator(ShowTextAdjusted())
            addOperator(ShowTextLine())
            addOperator(ShowTextLineAndSpace())
            addOperator(Concatenate())
            addOperator(Restore())
            addOperator(Save())
            addOperator(SetGraphicsStateParameters())
            addOperator(SetMatrix())
        }

        override fun showGlyph(
            textRenderingMatrix: Matrix,
            font: PDFont,
            code: Int,
            unicode: String?,
            displacement: Vector
        ) {
            super.showGlyph(textRenderingMatrix, font, code, unicode, displacement)
            if (!trackingTextOp) return

            val adv = max(0.22f, displacement.x)
            val p0 = textRenderingMatrix.transformPoint(0f, -0.15f)
            val p1 = textRenderingMatrix.transformPoint(adv, 0.72f)
            val p2 = textRenderingMatrix.transformPoint(adv, -0.15f)
            val p3 = textRenderingMatrix.transformPoint(0f, 0.72f)

            val minX = minOf(p0.x, p1.x, p2.x, p3.x)
            val maxX = maxOf(p0.x, p1.x, p2.x, p3.x)
            val minY = minOf(p0.y, p1.y, p2.y, p3.y)
            val maxY = maxOf(p0.y, p1.y, p2.y, p3.y)
            val glyphBox = PDRectangle(minX, minY, max(1f, maxX - minX), max(1f, maxY - minY))
            val hit = redactRects.any { rectsOverlap(glyphBox, it, padPt = 1.0f) }

            val widthThousandths = runCatching { font.getWidth(code) }.getOrDefault(displacement.x * 1000f)
            recordedGlyphs.add(RecordedGlyph(shouldRedact = hit, fontWidthThousandths = widthThousandths))
        }

        override fun processOperator(operator: Operator, operands: MutableList<COSBase>) {
            val opName = operator.name
            if (opName == "Do" && operands.isNotEmpty()) {
                val xName = operands[0] as? COSName
                if (xName != null && handledImageNames.add(xName.name)) {
                    val xObj = resources?.getXObject(xName)
                    if (xObj is PDImageXObject) {
                        val imgRect = unitSquareToPdfRect(graphicsState.currentTransformationMatrix)
                        if (redactRects.any { rectsOverlap(imgRect, it, padPt = 0f) }) {
                            onImageHit(xName, imgRect)
                        }
                    }
                }
                super.processOperator(operator, operands)
                outputTokens.addAll(operands)
                outputTokens.add(operator)
                return
            }

            val isTextShowOp = opName == "Tj" || opName == "TJ" || opName == "'" || opName == "\""
            if (!isTextShowOp) {
                super.processOperator(operator, operands)
                outputTokens.addAll(operands)
                outputTokens.add(operator)
                return
            }

            val activeFont = graphicsState.textState.font
            val fontSize = max(0.1f, graphicsState.textState.fontSize)
            val charSpacingThousandths = graphicsState.textState.characterSpacing * 1000f / fontSize
            recordedGlyphs.clear()
            trackingTextOp = true
            super.processOperator(operator, operands)
            trackingTextOp = false

            val anyRedacted = recordedGlyphs.any { it.shouldRedact }
            if (!anyRedacted || activeFont == null) {
                outputTokens.addAll(operands)
                outputTokens.add(operator)
                return
            }

            // Preserve side effects of '\'' and '\"' before replacing string with filtered TJ
            when (opName) {
                "'" -> {
                    outputTokens.add(Operator.getOperator("T*"))
                }
                "\"" -> {
                    if (operands.size >= 3) {
                        outputTokens.add(operands[0])
                        outputTokens.add(Operator.getOperator("Tw"))
                        outputTokens.add(operands[1])
                        outputTokens.add(Operator.getOperator("Tc"))
                        outputTokens.add(Operator.getOperator("T*"))
                    }
                }
            }

            val newArray = COSArray()
            var glyphCursor = 0

            fun appendFilteredCosString(cosStr: COSString) {
                val rawBytes = cosStr.bytes
                val bais = ByteArrayInputStream(rawBytes)
                val keptBuffer = mutableListOf<Byte>()

                fun flushKept() {
                    if (keptBuffer.isNotEmpty()) {
                        newArray.add(COSString(keptBuffer.toByteArray()))
                        keptBuffer.clear()
                    }
                }

                while (bais.available() > 0) {
                    val startOffset = rawBytes.size - bais.available()
                    runCatching { activeFont.readCode(bais) }
                    val endOffset = rawBytes.size - bais.available()
                    if (endOffset <= startOffset) break

                    val glyph = recordedGlyphs.getOrNull(glyphCursor++)
                    if (glyph?.shouldRedact == true) {
                        flushKept()
                        removedGlyphCount++
                        val totalThousandths = glyph.fontWidthThousandths + charSpacingThousandths
                        newArray.add(COSFloat(-totalThousandths))
                    } else {
                        for (idx in startOffset until endOffset) {
                            keptBuffer.add(rawBytes[idx])
                        }
                    }
                }
                flushKept()
            }

            when (opName) {
                "TJ" -> {
                    val arr = operands.firstOrNull() as? COSArray
                    if (arr != null) {
                        for (elem in arr) {
                            if (elem is COSString) {
                                appendFilteredCosString(elem)
                            } else {
                                newArray.add(elem)
                            }
                        }
                    }
                }
                "\"" -> {
                    val cosStr = operands.getOrNull(2) as? COSString
                    if (cosStr != null) appendFilteredCosString(cosStr)
                }
                else -> {
                    val cosStr = operands.firstOrNull() as? COSString
                    if (cosStr != null) appendFilteredCosString(cosStr)
                }
            }

            if (newArray.size() > 0) {
                outputTokens.add(newArray)
                outputTokens.add(Operator.getOperator("TJ"))
            }
        }

        private fun unitSquareToPdfRect(ctm: Matrix): PDRectangle {
            val m00 = ctm.getValue(0, 0)
            val m01 = ctm.getValue(0, 1)
            val m10 = ctm.getValue(1, 0)
            val m11 = ctm.getValue(1, 1)
            val m20 = ctm.getValue(2, 0)
            val m21 = ctm.getValue(2, 1)
            val minX = minOf(m20, m00 + m20, m10 + m20, m00 + m10 + m20)
            val minY = minOf(m21, m01 + m21, m11 + m21, m01 + m11 + m21)
            val maxX = maxOf(m20, m00 + m20, m10 + m20, m00 + m10 + m20)
            val maxY = maxOf(m21, m01 + m21, m11 + m21, m01 + m11 + m21)
            return PDRectangle(minX, minY, max(1f, maxX - minX), max(1f, maxY - minY))
        }
    }
}
