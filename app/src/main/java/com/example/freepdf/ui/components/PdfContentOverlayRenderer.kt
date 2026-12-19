package com.example.freepdf.ui.components

import android.graphics.Bitmap
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.sp
import com.example.freepdf.engine.PdfEngine
import com.example.freepdf.model.BackgroundConfig
import com.example.freepdf.model.HeaderFooterConfig
import com.example.freepdf.model.LinkTarget
import com.example.freepdf.model.PdfEmbeddedImageItem
import com.example.freepdf.model.PdfFontFamily
import com.example.freepdf.model.PdfLinkItem
import com.example.freepdf.model.PdfTextBlockEdit
import com.example.freepdf.model.WatermarkConfig
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Modular DrawScope renderers for Phase 3 content edits overlaid live on top of each page.
 */
object PdfContentOverlayRenderer {

    fun DrawScope.drawPageBackground(background: BackgroundConfig) {
        if (!background.enabled) return
        drawRect(
            color = Color(background.colorArgb).copy(alpha = background.opacity.coerceIn(0.05f, 0.85f)),
            topLeft = Offset.Zero,
            size = size
        )
    }

    fun DrawScope.drawEmbeddedImageEdits(
        items: List<PdfEmbeddedImageItem>,
        renderedPageBitmap: Bitmap?,
        extraRotationCw: Int,
        selectedId: String?,
        showAllImageFrames: Boolean
    ) {
        for (item in items) {
            val isMovedOrResized = item.currentBounds != item.originalBounds
            if (item.deleted || isMovedOrResized) {
                val origR = PdfEngine.rotateNormalizedRect(item.originalBounds, extraRotationCw)
                drawRect(
                    color = Color.White,
                    topLeft = Offset(origR.left * size.width - 1f, origR.top * size.height - 1f),
                    size = Size(
                        max(4f, (origR.right - origR.left) * size.width + 2f),
                        max(4f, (origR.bottom - origR.top) * size.height + 2f)
                    )
                )
            }
            if (!item.deleted && isMovedOrResized && renderedPageBitmap != null && !renderedPageBitmap.isRecycled) {
                val origR = PdfEngine.rotateNormalizedRect(item.originalBounds, extraRotationCw)
                val currR = PdfEngine.rotateNormalizedRect(item.currentBounds, extraRotationCw)
                val srcX = (origR.left * renderedPageBitmap.width).roundToInt().coerceIn(0, max(0, renderedPageBitmap.width - 2))
                val srcY = (origR.top * renderedPageBitmap.height).roundToInt().coerceIn(0, max(0, renderedPageBitmap.height - 2))
                val srcW = ((origR.right - origR.left) * renderedPageBitmap.width).roundToInt().coerceIn(1, renderedPageBitmap.width - srcX)
                val srcH = ((origR.bottom - origR.top) * renderedPageBitmap.height).roundToInt().coerceIn(1, renderedPageBitmap.height - srcY)
                drawImage(
                    image = renderedPageBitmap.asImageBitmap(),
                    srcOffset = IntOffset(srcX, srcY),
                    srcSize = IntSize(srcW, srcH),
                    dstOffset = IntOffset((currR.left * size.width).roundToInt(), (currR.top * size.height).roundToInt()),
                    dstSize = IntSize(
                        max(12, ((currR.right - currR.left) * size.width).roundToInt()),
                        max(12, ((currR.bottom - currR.top) * size.height).roundToInt())
                    )
                )
            }
            if (!item.deleted && (showAllImageFrames || item.id == selectedId)) {
                val r = PdfEngine.rotateNormalizedRect(item.currentBounds, extraRotationCw)
                val selected = item.id == selectedId
                drawRect(
                    color = if (selected) Color(0xFF2563EB) else Color(0x880284C7),
                    topLeft = Offset(r.left * size.width, r.top * size.height),
                    size = Size(
                        max(16f, (r.right - r.left) * size.width),
                        max(16f, (r.bottom - r.top) * size.height)
                    ),
                    style = Stroke(
                        width = if (selected) 3f else 1.8f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
                    )
                )
            }
        }
    }

    fun DrawScope.drawTextBlockEdits(
        edits: List<PdfTextBlockEdit>,
        extraRotationCw: Int,
        selectedId: String?,
        textMeasurer: TextMeasurer
    ) {
        for (edit in edits) {
            if (!edit.isNewText) {
                val origR = PdfEngine.rotateNormalizedRect(edit.originalBounds, extraRotationCw)
                drawRect(
                    color = Color.White,
                    topLeft = Offset(origR.left * size.width - 2f, origR.top * size.height - 2f),
                    size = Size(
                        max(12f, (origR.right - origR.left) * size.width + 4f),
                        max(10f, (origR.bottom - origR.top) * size.height + 4f)
                    )
                )
            }
            val currR = PdfEngine.rotateNormalizedRect(edit.currentBounds, extraRotationCw)
            val left = currR.left * size.width
            val top = currR.top * size.height
            val w = max(28f, (currR.right - currR.left) * size.width)
            val h = max(18f, (currR.bottom - currR.top) * size.height)

            if (edit.id == selectedId) {
                drawRect(
                    color = Color(0xFF2563EB),
                    topLeft = Offset(left - 2f, top - 2f),
                    size = Size(w + 4f, h + 4f),
                    style = Stroke(width = 2.5f)
                )
            }
            if (edit.newText.isNotBlank()) {
                val family = when (edit.fontFamily) {
                    PdfFontFamily.HELVETICA -> FontFamily.SansSerif
                    PdfFontFamily.TIMES_ROMAN -> FontFamily.Serif
                    PdfFontFamily.COURIER -> FontFamily.Monospace
                }
                drawText(
                    textMeasurer = textMeasurer,
                    text = edit.newText,
                    topLeft = Offset(left, top),
                    style = TextStyle(
                        color = Color(edit.colorArgb),
                        fontFamily = family,
                        fontSize = (edit.fontSizePt * 0.85f).sp
                    )
                )
            }
        }
    }

    fun DrawScope.drawHeaderFooterPreview(
        pageIndex: Int,
        totalPageCount: Int,
        config: HeaderFooterConfig,
        textMeasurer: TextMeasurer
    ) {
        if (!config.hasAnyContent) return
        val style = TextStyle(
            color = Color(config.colorArgb),
            fontSize = (config.fontSizePt * 0.9f).sp
        )
        val marginX = size.width * 0.055f
        val topY = size.height * 0.024f
        val bottomY = size.height * 0.955f

        fun drawSlot(text: String, y: Float, align: Int) {
            if (text.isBlank()) return
            val measured = textMeasurer.measure(text, style = style)
            val x = when (align) {
                0 -> marginX
                1 -> (size.width - measured.size.width) / 2f
                else -> (size.width - marginX - measured.size.width).coerceAtLeast(marginX)
            }
            drawText(textMeasurer = textMeasurer, text = text, topLeft = Offset(x, y), style = style)
        }

        drawSlot(config.headerLeft, topY, 0)
        drawSlot(config.headerCenter, topY, 1)
        drawSlot(config.headerRight, topY, 2)

        val pageNumStr = if (config.pageNumberEnabled) "Page ${pageIndex + 1} of $totalPageCount" else ""
        val batesStr = if (config.batesEnabled) {
            val seq = (config.batesStartNumber + pageIndex).coerceAtLeast(0)
            "${config.batesPrefix}${seq.toString().padStart(config.batesDigits.coerceIn(3, 10), '0')}"
        } else ""

        drawSlot(config.footerLeft, bottomY, 0)
        drawSlot(config.footerCenter.ifBlank { pageNumStr }, bottomY, 1)
        drawSlot(config.footerRight.ifBlank { batesStr }, bottomY, 2)
    }

    fun DrawScope.drawWatermarkPreview(
        watermark: WatermarkConfig,
        textMeasurer: TextMeasurer
    ) {
        if (!watermark.enabled || watermark.text.isBlank()) return
        val style = TextStyle(
            color = Color(watermark.colorArgb).copy(alpha = watermark.opacity.coerceIn(0.05f, 0.85f)),
            fontSize = (watermark.fontSizePt * 0.8f).sp,
            fontWeight = FontWeight.Bold
        )
        val measured = textMeasurer.measure(watermark.text, style = style)
        withTransform({
            rotate(degrees = watermark.rotationDeg, pivot = center)
        }) {
            drawText(
                textMeasurer = textMeasurer,
                text = watermark.text,
                topLeft = Offset(
                    center.x - measured.size.width / 2f,
                    center.y - measured.size.height / 2f
                ),
                style = style
            )
        }
    }

    fun DrawScope.drawLinksOverlay(
        links: List<PdfLinkItem>,
        extraRotationCw: Int,
        selectedLinkId: String?,
        showLinkBadges: Boolean
    ) {
        for (link in links) {
            if (link.deleted) continue
            val r = PdfEngine.rotateNormalizedRect(link.bounds, extraRotationCw)
            val left = r.left * size.width
            val top = r.top * size.height
            val w = max(18f, (r.right - r.left) * size.width)
            val h = max(12f, (r.bottom - r.top) * size.height)
            val isSelected = link.id == selectedLinkId
            val isInternal = link.target is LinkTarget.InternalPage
            val strokeColor = when {
                isSelected -> Color(0xFF2563EB)
                isInternal -> Color(0xAA0284C7)
                else -> Color(0xAA0D9488)
            }
            if (showLinkBadges || link.isCustomCreated || isSelected) {
                drawRect(
                    color = strokeColor.copy(alpha = 0.14f),
                    topLeft = Offset(left, top),
                    size = Size(w, h)
                )
                drawRect(
                    color = strokeColor,
                    topLeft = Offset(left, top),
                    size = Size(w, h),
                    style = Stroke(
                        width = if (isSelected) 2.5f else 1.5f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 4f), 0f)
                    )
                )
            } else {
                drawLine(
                    color = strokeColor.copy(alpha = 0.55f),
                    start = Offset(left, top + h),
                    end = Offset(left + w, top + h),
                    strokeWidth = 1.5f
                )
            }
        }
    }
}
