package com.example.freepdf.ui.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.example.freepdf.engine.PdfEngine
import com.example.freepdf.model.NormalizedPoint
import com.example.freepdf.model.NormalizedRect
import com.example.freepdf.model.PdfAnnotation
import com.example.freepdf.model.PdfEmbeddedImageItem
import com.example.freepdf.model.PdfTextBlockEdit
import com.example.freepdf.model.RedactionMark
import com.example.freepdf.model.ShapeKind
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

internal enum class HandleKind {
    TOP_LEFT,
    TOP_RIGHT,
    BOTTOM_LEFT,
    BOTTOM_RIGHT,
    START,
    END,
    BODY
}

internal sealed interface ManipulableTarget {
    val itemId: String

    data class AnnImage(val item: PdfAnnotation.ImageItem) : ManipulableTarget {
        override val itemId: String = item.id
    }

    data class EmbImage(val item: PdfEmbeddedImageItem) : ManipulableTarget {
        override val itemId: String = item.id
    }

    data class AnnTextBox(val item: PdfAnnotation.TextBox) : ManipulableTarget {
        override val itemId: String = item.id
    }

    data class AnnStamp(val item: PdfAnnotation.Stamp) : ManipulableTarget {
        override val itemId: String = item.id
    }

    data class TextEdit(val item: PdfTextBlockEdit) : ManipulableTarget {
        override val itemId: String = item.id
    }

    data class Redaction(val item: RedactionMark) : ManipulableTarget {
        override val itemId: String = item.id
    }

    data class AnnShape(val item: PdfAnnotation.Shape) : ManipulableTarget {
        override val itemId: String = item.id
    }
}

internal object PdfCanvasHandleGeometry {

    fun hitTestSelectedHandles(
        screenPx: Offset,
        widthPx: Float,
        heightPx: Float,
        hitRadiusPx: Float,
        extraRotationCw: Int,
        selectedTarget: ManipulableTarget
    ): HandleKind? {
        if (widthPx <= 1f || heightPx <= 1f) return null
        if (selectedTarget is ManipulableTarget.AnnShape &&
            (selectedTarget.item.shapeKind == ShapeKind.LINE || selectedTarget.item.shapeKind == ShapeKind.ARROW)
        ) {
            val s = rotateNormalizedPoint(selectedTarget.item.start, extraRotationCw)
            val e = rotateNormalizedPoint(selectedTarget.item.end, extraRotationCw)
            val sPx = Offset(s.x * widthPx, s.y * heightPx)
            val ePx = Offset(e.x * widthPx, e.y * heightPx)
            val dStart = hypot(screenPx.x - sPx.x, screenPx.y - sPx.y)
            val dEnd = hypot(screenPx.x - ePx.x, screenPx.y - ePx.y)
            return when {
                dStart <= hitRadiusPx && dStart <= dEnd -> HandleKind.START
                dEnd <= hitRadiusPx -> HandleKind.END
                else -> null
            }
        }

        val baseRect = targetBounds(selectedTarget) ?: return null
        val vis = PdfEngine.rotateNormalizedRect(baseRect, extraRotationCw)
        val corners = listOf(
            HandleKind.TOP_LEFT to Offset(vis.left * widthPx, vis.top * heightPx),
            HandleKind.TOP_RIGHT to Offset(vis.right * widthPx, vis.top * heightPx),
            HandleKind.BOTTOM_LEFT to Offset(vis.left * widthPx, vis.bottom * heightPx),
            HandleKind.BOTTOM_RIGHT to Offset(vis.right * widthPx, vis.bottom * heightPx)
        )
        return corners
            .map { (kind, pos) -> kind to hypot(screenPx.x - pos.x, screenPx.y - pos.y) }
            .filter { (_, dist) -> dist <= hitRadiusPx }
            .minByOrNull { (_, dist) -> dist }
            ?.first
    }

    fun targetBounds(target: ManipulableTarget): NormalizedRect? = when (target) {
        is ManipulableTarget.AnnImage -> target.item.bounds
        is ManipulableTarget.EmbImage -> target.item.currentBounds
        is ManipulableTarget.AnnTextBox -> target.item.bounds
        is ManipulableTarget.AnnStamp -> target.item.bounds
        is ManipulableTarget.TextEdit -> target.item.currentBounds
        is ManipulableTarget.Redaction -> target.item.bounds
        is ManipulableTarget.AnnShape -> NormalizedRect(
            left = min(target.item.start.x, target.item.end.x),
            top = min(target.item.start.y, target.item.end.y),
            right = max(target.item.start.x, target.item.end.x),
            bottom = max(target.item.start.y, target.item.end.y)
        )
    }

    fun resizeVisualRect(
        initialBaseRect: NormalizedRect,
        handle: HandleKind,
        currentScreenNorm: NormalizedPoint,
        extraRotationCw: Int
    ): NormalizedRect {
        val vis = PdfEngine.rotateNormalizedRect(initialBaseRect, extraRotationCw)
        val minW = 0.04f
        val minH = 0.025f
        val cx = currentScreenNorm.x.coerceIn(0f, 1f)
        val cy = currentScreenNorm.y.coerceIn(0f, 1f)
        val updatedVis = when (handle) {
            HandleKind.TOP_LEFT -> NormalizedRect(
                left = cx.coerceAtMost(vis.right - minW),
                top = cy.coerceAtMost(vis.bottom - minH),
                right = vis.right,
                bottom = vis.bottom
            )
            HandleKind.TOP_RIGHT -> NormalizedRect(
                left = vis.left,
                top = cy.coerceAtMost(vis.bottom - minH),
                right = cx.coerceAtLeast(vis.left + minW),
                bottom = vis.bottom
            )
            HandleKind.BOTTOM_LEFT -> NormalizedRect(
                left = cx.coerceAtMost(vis.right - minW),
                top = vis.top,
                right = vis.right,
                bottom = cy.coerceAtLeast(vis.top + minH)
            )
            HandleKind.BOTTOM_RIGHT -> NormalizedRect(
                left = vis.left,
                top = vis.top,
                right = cx.coerceAtLeast(vis.left + minW),
                bottom = cy.coerceAtLeast(vis.top + minH)
            )
            else -> vis
        }
        return screenRectToBaseNormalized(updatedVis, extraRotationCw)
    }

    fun shiftBaseRect(initialBaseRect: NormalizedRect, baseDelta: NormalizedPoint): NormalizedRect {
        val w = initialBaseRect.right - initialBaseRect.left
        val h = initialBaseRect.bottom - initialBaseRect.top
        val l = (initialBaseRect.left + baseDelta.x).coerceIn(0f, max(0f, 1f - w))
        val t = (initialBaseRect.top + baseDelta.y).coerceIn(0f, max(0f, 1f - h))
        return NormalizedRect(l, t, (l + w).coerceAtMost(1f), (t + h).coerceAtMost(1f))
    }

    fun screenRectToBaseNormalized(visRect: NormalizedRect, extraRotationCw: Int): NormalizedRect {
        val p1 = screenToBaseNormalized(visRect.left, visRect.top, extraRotationCw)
        val p2 = screenToBaseNormalized(visRect.right, visRect.bottom, extraRotationCw)
        return NormalizedRect(
            left = min(p1.x, p2.x).coerceIn(0f, 1f),
            top = min(p1.y, p2.y).coerceIn(0f, 1f),
            right = max(p1.x, p2.x).coerceIn(0f, 1f),
            bottom = max(p1.y, p2.y).coerceIn(0f, 1f)
        )
    }

    fun rotateNormalizedPoint(pt: NormalizedPoint, extraRotationCw: Int): NormalizedPoint {
        return when (PdfEngine.normalizeRotation(extraRotationCw)) {
            90 -> NormalizedPoint(1f - pt.y, pt.x)
            180 -> NormalizedPoint(1f - pt.x, 1f - pt.y)
            270 -> NormalizedPoint(pt.y, 1f - pt.x)
            else -> pt
        }
    }

    fun screenToBaseNormalized(sx: Float, sy: Float, extraRotationCw: Int): NormalizedPoint {
        return when (PdfEngine.normalizeRotation(extraRotationCw)) {
            90 -> NormalizedPoint(sy, 1f - sx)
            180 -> NormalizedPoint(1f - sx, 1f - sy)
            270 -> NormalizedPoint(1f - sy, sx)
            else -> NormalizedPoint(sx, sy)
        }
    }

    fun screenDeltaToBase(dx: Float, dy: Float, extraRotationCw: Int): NormalizedPoint {
        return when (PdfEngine.normalizeRotation(extraRotationCw)) {
            90 -> NormalizedPoint(dy, -dx)
            180 -> NormalizedPoint(-dx, -dy)
            270 -> NormalizedPoint(-dy, dx)
            else -> NormalizedPoint(dx, dy)
        }
    }

    fun DrawScope.drawCornerHandles(
        baseBounds: NormalizedRect,
        extraRotationCw: Int,
        borderColor: Color = Color(0xFF2563EB)
    ) {
        val vis = PdfEngine.rotateNormalizedRect(baseBounds, extraRotationCw)
        val radius = 7.dp.toPx()
        val ringWidth = 2.5.dp.toPx()
        val pts = listOf(
            Offset(vis.left * size.width, vis.top * size.height),
            Offset(vis.right * size.width, vis.top * size.height),
            Offset(vis.left * size.width, vis.bottom * size.height),
            Offset(vis.right * size.width, vis.bottom * size.height)
        )
        for (center in pts) {
            drawCircle(color = Color.White, radius = radius, center = center)
            drawCircle(color = borderColor, radius = radius, center = center, style = Stroke(width = ringWidth))
        }
    }

    fun DrawScope.drawEndpointHandles(
        start: NormalizedPoint,
        end: NormalizedPoint,
        extraRotationCw: Int,
        borderColor: Color = Color(0xFF2563EB)
    ) {
        val s = rotateNormalizedPoint(start, extraRotationCw)
        val e = rotateNormalizedPoint(end, extraRotationCw)
        val radius = 7.dp.toPx()
        val ringWidth = 2.5.dp.toPx()
        for (pt in listOf(Offset(s.x * size.width, s.y * size.height), Offset(e.x * size.width, e.y * size.height))) {
            drawCircle(color = Color.White, radius = radius, center = pt)
            drawCircle(color = borderColor, radius = radius, center = pt, style = Stroke(width = ringWidth))
        }
    }
}
