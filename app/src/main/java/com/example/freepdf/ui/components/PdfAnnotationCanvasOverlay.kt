package com.example.freepdf.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.freepdf.engine.PdfEngine
import com.example.freepdf.model.AnnotationTool
import com.example.freepdf.model.BackgroundConfig
import com.example.freepdf.model.FormFieldType
import com.example.freepdf.model.HeaderFooterConfig
import com.example.freepdf.model.MarkupKind
import com.example.freepdf.model.NormalizedPoint
import com.example.freepdf.model.NormalizedRect
import com.example.freepdf.model.PdfAnnotation
import com.example.freepdf.model.PdfEmbeddedImageItem
import com.example.freepdf.model.PdfFormFieldItem
import com.example.freepdf.model.PdfLinkItem
import com.example.freepdf.model.PdfTextBlockEdit
import com.example.freepdf.model.PdfTextWord
import com.example.freepdf.model.RedactionMark
import com.example.freepdf.model.ShapeKind
import com.example.freepdf.model.WatermarkConfig
import com.example.freepdf.ui.components.PdfCanvasHandleGeometry.drawCornerHandles
import com.example.freepdf.ui.components.PdfCanvasHandleGeometry.drawEndpointHandles
import com.example.freepdf.ui.components.PdfCanvasHandleGeometry.hitTestSelectedHandles
import com.example.freepdf.ui.components.PdfCanvasHandleGeometry.resizeVisualRect
import com.example.freepdf.ui.components.PdfCanvasHandleGeometry.rotateNormalizedPoint
import com.example.freepdf.ui.components.PdfCanvasHandleGeometry.screenDeltaToBase
import com.example.freepdf.ui.components.PdfCanvasHandleGeometry.screenToBaseNormalized
import com.example.freepdf.ui.components.PdfCanvasHandleGeometry.shiftBaseRect
import com.example.freepdf.ui.components.PdfCanvasHandleGeometry.targetBounds
import com.example.freepdf.ui.components.PdfContentOverlayRenderer.drawEmbeddedImageEdits
import com.example.freepdf.ui.components.PdfContentOverlayRenderer.drawHeaderFooterPreview
import com.example.freepdf.ui.components.PdfContentOverlayRenderer.drawLinksOverlay
import com.example.freepdf.ui.components.PdfContentOverlayRenderer.drawPageBackground
import com.example.freepdf.ui.components.PdfContentOverlayRenderer.drawTextBlockEdits
import com.example.freepdf.ui.components.PdfContentOverlayRenderer.drawWatermarkPreview
import java.util.UUID
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun PdfAnnotationCanvasOverlay(
    pageIndex: Int,
    totalPageCount: Int,
    extraRotationCw: Int,
    renderedPageBitmap: Bitmap?,
    activeTool: AnnotationTool,
    activeColorArgb: Long,
    activeStrokeWidthPt: Float,
    annotations: List<PdfAnnotation>,
    formFields: List<PdfFormFieldItem>,
    textBlockEdits: List<PdfTextBlockEdit>,
    embeddedImages: List<PdfEmbeddedImageItem>,
    headerFooter: HeaderFooterConfig,
    watermark: WatermarkConfig,
    background: BackgroundConfig,
    links: List<PdfLinkItem>,
    redactionMarks: List<RedactionMark> = emptyList(),
    selectedAnnotationId: String?,
    selectedTextEditId: String?,
    selectedEmbeddedImageId: String?,
    selectedLinkId: String?,
    selectedRedactionId: String? = null,
    textSelectMode: Boolean,
    pageWords: List<PdfTextWord>?,
    onAddAnnotation: (PdfAnnotation) -> Unit,
    onAddRedactionMark: (RedactionMark) -> Unit = {},
    onSelectAnnotation: (PdfAnnotation?) -> Unit,
    onSelectRedactionMark: (RedactionMark?) -> Unit = {},
    onSelectTextEdit: (PdfTextBlockEdit) -> Unit,
    onSelectEmbeddedImage: (PdfEmbeddedImageItem?) -> Unit,
    onUpdateImageItemBounds: (PdfAnnotation.ImageItem, NormalizedRect) -> Unit,
    onUpdateEmbeddedImageBounds: (PdfEmbeddedImageItem, NormalizedRect) -> Unit,
    onUpdateTextBoxBounds: (PdfAnnotation.TextBox, NormalizedRect) -> Unit = { _, _ -> },
    onUpdateStampBounds: (PdfAnnotation.Stamp, NormalizedRect) -> Unit = { _, _ -> },
    onUpdateShapeEndpoints: (PdfAnnotation.Shape, NormalizedPoint, NormalizedPoint) -> Unit = { _, _, _ -> },
    onUpdateTextEditBounds: (PdfTextBlockEdit, NormalizedRect) -> Unit = { _, _ -> },
    onUpdateRedactionBounds: (RedactionMark, NormalizedRect) -> Unit = { _, _ -> },
    onStartAddLinkBounds: (Int, NormalizedRect) -> Unit,
    onTapLink: (PdfLinkItem) -> Unit,
    onTapPlaceTool: (pageIndex: Int, normX: Float, normY: Float) -> Unit,
    onTapFormField: (PdfFormFieldItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val handleHitRadiusPx = with(density) { 26.dp.toPx() }

    var liveInkPoints by remember(pageIndex, activeTool) { mutableStateOf<List<NormalizedPoint>>(emptyList()) }
    var liveInkPressures by remember(pageIndex, activeTool) { mutableStateOf<List<Float>>(emptyList()) }
    var liveDragStart by remember(pageIndex, activeTool) { mutableStateOf<NormalizedPoint?>(null) }
    var liveDragEnd by remember(pageIndex, activeTool) { mutableStateOf<NormalizedPoint?>(null) }
    var previewRectOverride by remember(pageIndex, activeTool) { mutableStateOf<Pair<String, NormalizedRect>?>(null) }
    var previewShapeOverride by remember(pageIndex, activeTool) {
        mutableStateOf<Triple<String, NormalizedPoint, NormalizedPoint>?>(null)
    }

    val imageBitmaps = remember(annotations) {
        val map = mutableMapOf<String, Bitmap>()
        for (ann in annotations) {
            if (ann is PdfAnnotation.ImageItem) {
                BitmapFactory.decodeFile(ann.imagePath)?.let { map[ann.id] = it }
            }
        }
        map
    }

    val selectedTarget: ManipulableTarget? = remember(
        selectedAnnotationId,
        selectedEmbeddedImageId,
        selectedTextEditId,
        selectedRedactionId,
        annotations,
        embeddedImages,
        textBlockEdits,
        redactionMarks
    ) {
        when {
            selectedRedactionId != null -> redactionMarks.firstOrNull { it.id == selectedRedactionId }
                ?.let { ManipulableTarget.Redaction(it) }
            selectedEmbeddedImageId != null -> embeddedImages.firstOrNull { it.id == selectedEmbeddedImageId && !it.deleted }
                ?.let { ManipulableTarget.EmbImage(it) }
            selectedTextEditId != null -> textBlockEdits.firstOrNull { it.id == selectedTextEditId }
                ?.let { ManipulableTarget.TextEdit(it) }
            selectedAnnotationId != null -> when (val ann = annotations.firstOrNull { it.id == selectedAnnotationId }) {
                is PdfAnnotation.ImageItem -> ManipulableTarget.AnnImage(ann)
                is PdfAnnotation.TextBox -> ManipulableTarget.AnnTextBox(ann)
                is PdfAnnotation.Stamp -> ManipulableTarget.AnnStamp(ann)
                is PdfAnnotation.Shape -> ManipulableTarget.AnnShape(ann)
                else -> null
            }
            else -> null
        }
    }

    val isShapeOrMarkupDragTool = activeTool in setOf(
        AnnotationTool.RECTANGLE,
        AnnotationTool.ELLIPSE,
        AnnotationTool.LINE,
        AnnotationTool.ARROW,
        AnnotationTool.HIGHLIGHT,
        AnnotationTool.UNDERLINE,
        AnnotationTool.STRIKETHROUGH,
        AnnotationTool.ADD_LINK,
        AnnotationTool.REDACT
    )

    val isTapPlaceTool = activeTool in setOf(
        AnnotationTool.TEXT_BOX,
        AnnotationTool.STICKY_NOTE,
        AnnotationTool.STAMP,
        AnnotationTool.IMAGE,
        AnnotationTool.SIGNATURE,
        AnnotationTool.EDIT_TEXT,
        AnnotationTool.ADD_TEXT,
        AnnotationTool.FORM_TEXT,
        AnnotationTool.FORM_CHECKBOX,
        AnnotationTool.FORM_RADIO,
        AnnotationTool.FORM_DROPDOWN
    )

    val hasInteractiveItemsInPointerMode = !textSelectMode && (
        annotations.isNotEmpty() ||
            formFields.isNotEmpty() ||
            textBlockEdits.isNotEmpty() ||
            embeddedImages.any { !it.deleted } ||
            links.any { !it.deleted } ||
            redactionMarks.isNotEmpty()
        )

    fun commitTargetBounds(target: ManipulableTarget, bounds: NormalizedRect) {
        when (target) {
            is ManipulableTarget.AnnImage -> onUpdateImageItemBounds(target.item, bounds)
            is ManipulableTarget.EmbImage -> onUpdateEmbeddedImageBounds(target.item, bounds)
            is ManipulableTarget.AnnTextBox -> onUpdateTextBoxBounds(target.item, bounds)
            is ManipulableTarget.AnnStamp -> onUpdateStampBounds(target.item, bounds)
            is ManipulableTarget.TextEdit -> onUpdateTextEditBounds(target.item, bounds)
            is ManipulableTarget.Redaction -> onUpdateRedactionBounds(target.item, bounds)
            is ManipulableTarget.AnnShape -> {
                onUpdateShapeEndpoints(
                    target.item,
                    NormalizedPoint(bounds.left, bounds.top),
                    NormalizedPoint(bounds.right, bounds.bottom)
                )
            }
        }
    }

    fun dispatchTapSelection(basePt: NormalizedPoint) {
        if (activeTool == AnnotationTool.EDIT_IMAGE) {
            val hitAnnImg = annotations.filterIsInstance<PdfAnnotation.ImageItem>()
                .lastOrNull { pointInRect(basePt, it.bounds, pad = 0.02f) }
            if (hitAnnImg != null) {
                onSelectAnnotation(hitAnnImg)
                return
            }
            val hitEmb = embeddedImages.lastOrNull {
                !it.deleted && pointInRect(basePt, it.currentBounds, pad = 0.02f)
            }
            onSelectEmbeddedImage(hitEmb)
            return
        }

        val hitRedact = redactionMarks.lastOrNull { pointInRect(basePt, it.bounds, pad = 0.015f) }
        if (hitRedact != null) {
            onSelectRedactionMark(hitRedact)
            return
        }
        val hitLink = links.lastOrNull { !it.deleted && pointInRect(basePt, it.bounds, pad = 0.015f) }
        if (hitLink != null) {
            onTapLink(hitLink)
            return
        }
        val hitTextEdit = textBlockEdits.lastOrNull { pointInRect(basePt, it.currentBounds, pad = 0.015f) }
        if (hitTextEdit != null) {
            onSelectTextEdit(hitTextEdit)
            return
        }
        val hitField = formFields.lastOrNull { pointInRect(basePt, it.bounds, pad = 0.015f) }
        if (hitField != null) {
            onTapFormField(hitField)
            return
        }
        val hitAnn = annotations.lastOrNull { hitTestAnnotation(it, basePt) }
        if (hitAnn != null) {
            onSelectAnnotation(hitAnn)
            return
        }
        val hitEmb = embeddedImages.lastOrNull { !it.deleted && pointInRect(basePt, it.currentBounds, pad = 0.01f) }
        onSelectEmbeddedImage(hitEmb)
    }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .then(
                when {
                    activeTool == AnnotationTool.INK -> {
                        Modifier.pointerInput(pageIndex, activeTool, activeColorArgb, activeStrokeWidthPt, extraRotationCw) {
                            fun readPressure(change: PointerInputChange): Float {
                                return if (change.type == PointerType.Stylus && change.pressure > 0f) {
                                    change.pressure.coerceIn(0.15f, 1.0f)
                                } else {
                                    0.55f
                                }
                            }
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                val pointerId = down.id
                                val stylusOnly = down.type == PointerType.Stylus
                                val w = max(1f, size.width.toFloat())
                                val h = max(1f, size.height.toFloat())
                                down.consume()

                                val pts = mutableListOf(
                                    screenToBaseNormalized(
                                        (down.position.x / w).coerceIn(0f, 1f),
                                        (down.position.y / h).coerceIn(0f, 1f),
                                        extraRotationCw
                                    )
                                )
                                val prs = mutableListOf(readPressure(down))
                                liveInkPoints = pts.toList()
                                liveInkPressures = prs.toList()

                                while (true) {
                                    val event = awaitPointerEvent()
                                    // Automatic palm rejection when drawing with stylus
                                    val change = event.changes.firstOrNull { ch ->
                                        ch.id == pointerId && (!stylusOnly || ch.type != PointerType.Touch)
                                    } ?: break
                                    if (!change.pressed) {
                                        change.consume()
                                        break
                                    }
                                    change.consume()
                                    pts.add(
                                        screenToBaseNormalized(
                                            (change.position.x / w).coerceIn(0f, 1f),
                                            (change.position.y / h).coerceIn(0f, 1f),
                                            extraRotationCw
                                        )
                                    )
                                    prs.add(readPressure(change))
                                    liveInkPoints = pts.toList()
                                    liveInkPressures = prs.toList()
                                }

                                if (pts.size >= 2) {
                                    onAddAnnotation(
                                        PdfAnnotation.Ink(
                                            id = UUID.randomUUID().toString(),
                                            pageIndex = pageIndex,
                                            strokes = listOf(pts.toList()),
                                            colorArgb = activeColorArgb,
                                            strokeWidthPt = activeStrokeWidthPt,
                                            strokePressures = listOf(prs.toList())
                                        )
                                    )
                                }
                                liveInkPoints = emptyList()
                                liveInkPressures = emptyList()
                            }
                        }
                    }

                    isShapeOrMarkupDragTool -> {
                        Modifier.pointerInput(pageIndex, activeTool, activeColorArgb, activeStrokeWidthPt, extraRotationCw, pageWords) {
                            detectDragGestures(
                                onDragStart = { start ->
                                    val pt = screenToBaseNormalized(
                                        start.x / max(1f, size.width.toFloat()),
                                        start.y / max(1f, size.height.toFloat()),
                                        extraRotationCw
                                    )
                                    liveDragStart = pt
                                    liveDragEnd = pt
                                },
                                onDrag = { change, _ ->
                                    change.consume()
                                    val pt = screenToBaseNormalized(
                                        change.position.x / max(1f, size.width.toFloat()),
                                        change.position.y / max(1f, size.height.toFloat()),
                                        extraRotationCw
                                    )
                                    liveDragEnd = pt
                                },
                                onDragEnd = {
                                    val s = liveDragStart
                                    val e = liveDragEnd
                                    if (s != null && e != null) {
                                        val dx = abs(e.x - s.x)
                                        val dy = abs(e.y - s.y)
                                        if (activeTool == AnnotationTool.ADD_LINK) {
                                            val linkRect = if (dx > 0.02f || dy > 0.015f) {
                                                NormalizedRect(
                                                    left = min(s.x, e.x),
                                                    top = min(s.y, e.y),
                                                    right = max(max(s.x, e.x), min(s.x, e.x) + 0.08f),
                                                    bottom = max(max(s.y, e.y), min(s.y, e.y) + 0.035f)
                                                )
                                            } else {
                                                NormalizedRect(
                                                    left = (s.x - 0.12f).coerceIn(0.02f, 0.74f),
                                                    top = (s.y - 0.02f).coerceIn(0.02f, 0.92f),
                                                    right = (s.x + 0.12f).coerceIn(0.14f, 0.98f),
                                                    bottom = (s.y + 0.02f).coerceIn(0.06f, 0.98f)
                                                )
                                            }
                                            onStartAddLinkBounds(pageIndex, linkRect)
                                        } else if (dx > 0.01f || dy > 0.01f) {
                                            when (activeTool) {
                                                AnnotationTool.RECTANGLE,
                                                AnnotationTool.ELLIPSE,
                                                AnnotationTool.LINE,
                                                AnnotationTool.ARROW -> {
                                                    val kind = when (activeTool) {
                                                        AnnotationTool.RECTANGLE -> ShapeKind.RECTANGLE
                                                        AnnotationTool.ELLIPSE -> ShapeKind.ELLIPSE
                                                        AnnotationTool.LINE -> ShapeKind.LINE
                                                        else -> ShapeKind.ARROW
                                                    }
                                                    onAddAnnotation(
                                                        PdfAnnotation.Shape(
                                                            id = UUID.randomUUID().toString(),
                                                            pageIndex = pageIndex,
                                                            shapeKind = kind,
                                                            start = s,
                                                            end = e,
                                                            colorArgb = activeColorArgb,
                                                            strokeWidthPt = activeStrokeWidthPt
                                                        )
                                                    )
                                                }
                                                AnnotationTool.HIGHLIGHT,
                                                AnnotationTool.UNDERLINE,
                                                AnnotationTool.STRIKETHROUGH -> {
                                                    val dragRect = NormalizedRect(
                                                        left = min(s.x, e.x),
                                                        top = min(s.y, e.y),
                                                        right = max(s.x, e.x),
                                                        bottom = max(s.y, e.y)
                                                    )
                                                    val intersecting = pageWords.orEmpty().filter { w ->
                                                        rectsIntersect(w.bounds, dragRect)
                                                    }.map { it.bounds }
                                                    val rects = if (intersecting.isNotEmpty()) {
                                                        intersecting
                                                    } else {
                                                        listOf(
                                                            NormalizedRect(
                                                                dragRect.left,
                                                                dragRect.top,
                                                                max(dragRect.right, dragRect.left + 0.03f),
                                                                max(dragRect.bottom, dragRect.top + 0.02f)
                                                            )
                                                        )
                                                    }
                                                    val kind = when (activeTool) {
                                                        AnnotationTool.HIGHLIGHT -> MarkupKind.HIGHLIGHT
                                                        AnnotationTool.UNDERLINE -> MarkupKind.UNDERLINE
                                                        else -> MarkupKind.STRIKETHROUGH
                                                    }
                                                    onAddAnnotation(
                                                        PdfAnnotation.TextMarkup(
                                                            id = UUID.randomUUID().toString(),
                                                            pageIndex = pageIndex,
                                                            kind = kind,
                                                            rects = rects,
                                                            colorArgb = activeColorArgb
                                                        )
                                                    )
                                                }
                                                AnnotationTool.REDACT -> {
                                                    val dragRect = NormalizedRect(
                                                        left = min(s.x, e.x).coerceIn(0f, 0.98f),
                                                        top = min(s.y, e.y).coerceIn(0f, 0.98f),
                                                        right = max(max(s.x, e.x), min(s.x, e.x) + 0.03f).coerceIn(0.02f, 1f),
                                                        bottom = max(max(s.y, e.y), min(s.y, e.y) + 0.02f).coerceIn(0.02f, 1f)
                                                    )
                                                    onAddRedactionMark(
                                                        RedactionMark(
                                                            id = UUID.randomUUID().toString(),
                                                            pageIndex = pageIndex,
                                                            bounds = dragRect
                                                        )
                                                    )
                                                }
                                                else -> {}
                                            }
                                        }
                                    }
                                    liveDragStart = null
                                    liveDragEnd = null
                                },
                                onDragCancel = {
                                    liveDragStart = null
                                    liveDragEnd = null
                                }
                            )
                        }
                    }

                    isTapPlaceTool -> {
                        Modifier.pointerInput(pageIndex, activeTool, extraRotationCw) {
                            detectTapGestures { offset ->
                                val basePt = screenToBaseNormalized(
                                    (offset.x / max(1f, size.width.toFloat())).coerceIn(0f, 1f),
                                    (offset.y / max(1f, size.height.toFloat())).coerceIn(0f, 1f),
                                    extraRotationCw
                                )
                                onTapPlaceTool(pageIndex, basePt.x, basePt.y)
                            }
                        }
                    }

                    activeTool == AnnotationTool.EDIT_IMAGE || hasInteractiveItemsInPointerMode -> {
                        Modifier.pointerInput(
                            pageIndex,
                            activeTool,
                            selectedTarget,
                            annotations,
                            formFields,
                            textBlockEdits,
                            embeddedImages,
                            links,
                            redactionMarks,
                            extraRotationCw
                        ) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                val pointerId = down.id
                                val w = max(1f, size.width.toFloat())
                                val h = max(1f, size.height.toFloat())
                                val startScreenNorm = NormalizedPoint(
                                    (down.position.x / w).coerceIn(0f, 1f),
                                    (down.position.y / h).coerceIn(0f, 1f)
                                )
                                val baseStart = screenToBaseNormalized(startScreenNorm.x, startScreenNorm.y, extraRotationCw)

                                // 1. Priority: Hit corner/endpoint resize handle on selected target
                                val handleOnSelected = selectedTarget?.let { target ->
                                    hitTestSelectedHandles(
                                        screenPx = down.position,
                                        widthPx = w,
                                        heightPx = h,
                                        hitRadiusPx = handleHitRadiusPx,
                                        extraRotationCw = extraRotationCw,
                                        selectedTarget = target
                                    )
                                }

                                // 2. Determine potential body-drag target
                                val bodyTarget: ManipulableTarget? = when {
                                    handleOnSelected != null -> selectedTarget
                                    activeTool == AnnotationTool.EDIT_IMAGE -> {
                                        val annImg = annotations.filterIsInstance<PdfAnnotation.ImageItem>()
                                            .lastOrNull { pointInRect(baseStart, it.bounds, pad = 0.02f) }
                                        when {
                                            annImg != null -> ManipulableTarget.AnnImage(annImg)
                                            else -> embeddedImages.lastOrNull {
                                                !it.deleted && pointInRect(baseStart, it.currentBounds, pad = 0.02f)
                                            }?.let { ManipulableTarget.EmbImage(it) }
                                        }
                                    }
                                    selectedTarget != null -> {
                                        val b = targetBounds(selectedTarget)
                                        if (b != null && pointInRect(baseStart, b, pad = 0.025f)) selectedTarget else null
                                    }
                                    else -> null
                                }

                                val activeHandle = handleOnSelected ?: if (bodyTarget != null) HandleKind.BODY else null
                                if (handleOnSelected != null || activeTool == AnnotationTool.EDIT_IMAGE) {
                                    down.consume()
                                }

                                var movedPastSlop = false
                                var abortedMultiPointer = false
                                var lastChange: PointerInputChange = down

                                while (true) {
                                    val event = awaitPointerEvent()
                                    if (event.changes.count { it.pressed } > 1) {
                                        abortedMultiPointer = true
                                        break
                                    }
                                    val ch = event.changes.firstOrNull { it.id == pointerId } ?: break
                                    lastChange = ch
                                    if (!ch.pressed) {
                                        if (movedPastSlop || handleOnSelected != null) ch.consume()
                                        break
                                    }
                                    val distPx = hypot(ch.position.x - down.position.x, ch.position.y - down.position.y)
                                    if (!movedPastSlop && distPx > viewConfiguration.touchSlop) {
                                        movedPastSlop = true
                                        if (bodyTarget == null) {
                                            // Allow parent LazyColumn / HorizontalPager scroll cleanly
                                            break
                                        }
                                    }

                                    if (movedPastSlop && bodyTarget != null && activeHandle != null) {
                                        ch.consume()
                                        val curScreenNorm = NormalizedPoint(
                                            (ch.position.x / w).coerceIn(0f, 1f),
                                            (ch.position.y / h).coerceIn(0f, 1f)
                                        )
                                        val curBase = screenToBaseNormalized(curScreenNorm.x, curScreenNorm.y, extraRotationCw)
                                        if (bodyTarget is ManipulableTarget.AnnShape &&
                                            (activeHandle == HandleKind.START || activeHandle == HandleKind.END)
                                        ) {
                                            val newStart = if (activeHandle == HandleKind.START) curBase else bodyTarget.item.start
                                            val newEnd = if (activeHandle == HandleKind.END) curBase else bodyTarget.item.end
                                            previewShapeOverride = Triple(bodyTarget.item.id, newStart, newEnd)
                                        } else if (bodyTarget is ManipulableTarget.AnnShape && activeHandle == HandleKind.BODY) {
                                            val deltaBase = screenDeltaToBase(
                                                (ch.position.x - down.position.x) / w,
                                                (ch.position.y - down.position.y) / h,
                                                extraRotationCw
                                            )
                                            val newStart = NormalizedPoint(
                                                (bodyTarget.item.start.x + deltaBase.x).coerceIn(0f, 1f),
                                                (bodyTarget.item.start.y + deltaBase.y).coerceIn(0f, 1f)
                                            )
                                            val newEnd = NormalizedPoint(
                                                (bodyTarget.item.end.x + deltaBase.x).coerceIn(0f, 1f),
                                                (bodyTarget.item.end.y + deltaBase.y).coerceIn(0f, 1f)
                                            )
                                            previewShapeOverride = Triple(bodyTarget.item.id, newStart, newEnd)
                                        } else {
                                            val origBounds = targetBounds(bodyTarget)
                                            if (origBounds != null) {
                                                val nextBounds = if (activeHandle == HandleKind.BODY) {
                                                    val deltaBase = screenDeltaToBase(
                                                        (ch.position.x - down.position.x) / w,
                                                        (ch.position.y - down.position.y) / h,
                                                        extraRotationCw
                                                    )
                                                    shiftBaseRect(origBounds, deltaBase)
                                                } else {
                                                    resizeVisualRect(origBounds, activeHandle, curScreenNorm, extraRotationCw)
                                                }
                                                previewRectOverride = bodyTarget.itemId to nextBounds
                                            }
                                        }
                                    }
                                }

                                val rectResult = previewRectOverride
                                val shapeResult = previewShapeOverride
                                previewRectOverride = null
                                previewShapeOverride = null

                                if (!abortedMultiPointer && movedPastSlop && bodyTarget != null) {
                                    when {
                                        shapeResult != null && bodyTarget is ManipulableTarget.AnnShape -> {
                                            onUpdateShapeEndpoints(bodyTarget.item, shapeResult.second, shapeResult.third)
                                        }
                                        rectResult != null && rectResult.first == bodyTarget.itemId -> {
                                            commitTargetBounds(bodyTarget, rectResult.second)
                                        }
                                    }
                                } else if (!abortedMultiPointer && !movedPastSlop && !lastChange.isConsumed && handleOnSelected == null) {
                                    dispatchTapSelection(baseStart)
                                }
                            }
                        }
                    }

                    else -> Modifier
                }
            )
    ) {
        // 0. Phase 3 Page Background Tint
        drawPageBackground(background)

        // 0b. Phase 3 Embedded Image Reposition/Resize/Delete Preview
        val previewEmbedded = embeddedImages.map { emb ->
            val ov = previewRectOverride
            if (ov != null && ov.first == emb.id) emb.copy(currentBounds = ov.second) else emb
        }
        drawEmbeddedImageEdits(
            items = previewEmbedded,
            renderedPageBitmap = renderedPageBitmap,
            extraRotationCw = extraRotationCw,
            selectedId = selectedEmbeddedImageId,
            showAllImageFrames = activeTool == AnnotationTool.EDIT_IMAGE
        )

        // 0c. Phase 3 Text Block Edits & Added Text
        val previewTextEdits = textBlockEdits.map { edit ->
            val ov = previewRectOverride
            if (ov != null && ov.first == edit.id) edit.copy(currentBounds = ov.second) else edit
        }
        drawTextBlockEdits(
            edits = previewTextEdits,
            extraRotationCw = extraRotationCw,
            selectedId = selectedTextEditId,
            textMeasurer = textMeasurer
        )

        // 0d. Phase 3 Headers, Footers, Page Numbers, Bates & Watermark
        drawHeaderFooterPreview(pageIndex, totalPageCount, headerFooter, textMeasurer)
        drawWatermarkPreview(watermark, textMeasurer)

        // 0e. Phase 3 Links
        drawLinksOverlay(
            links = links,
            extraRotationCw = extraRotationCw,
            selectedLinkId = selectedLinkId,
            showLinkBadges = activeTool == AnnotationTool.ADD_LINK
        )

        // 1. Draw Form Fields
        for (field in formFields) {
            val r = PdfEngine.rotateNormalizedRect(field.bounds, extraRotationCw)
            val left = r.left * size.width
            val top = r.top * size.height
            val w = max(14f, (r.right - r.left) * size.width)
            val h = max(14f, (r.bottom - r.top) * size.height)

            drawRoundRect(
                color = Color(0x222563EB),
                topLeft = Offset(left, top),
                size = Size(w, h),
                cornerRadius = CornerRadius(4f, 4f)
            )
            drawRoundRect(
                color = Color(0xAA2563EB),
                topLeft = Offset(left, top),
                size = Size(w, h),
                cornerRadius = CornerRadius(4f, 4f),
                style = Stroke(width = 2f)
            )

            when (field.type) {
                FormFieldType.CHECKBOX -> {
                    if (field.checked) {
                        drawLine(
                            color = Color(0xFF1D4ED8),
                            start = Offset(left + w * 0.22f, top + h * 0.52f),
                            end = Offset(left + w * 0.44f, top + h * 0.76f),
                            strokeWidth = 3f,
                            cap = StrokeCap.Round
                        )
                        drawLine(
                            color = Color(0xFF1D4ED8),
                            start = Offset(left + w * 0.44f, top + h * 0.76f),
                            end = Offset(left + w * 0.8f, top + h * 0.26f),
                            strokeWidth = 3f,
                            cap = StrokeCap.Round
                        )
                    }
                }
                FormFieldType.RADIO -> {
                    if (field.checked) {
                        drawCircle(
                            color = Color(0xFF1D4ED8),
                            radius = min(w, h) * 0.28f,
                            center = Offset(left + w / 2f, top + h / 2f)
                        )
                    }
                }
                FormFieldType.TEXT, FormFieldType.DROPDOWN -> {
                    val label = field.value.ifEmpty {
                        if (field.type == FormFieldType.DROPDOWN) "▼ Select" else field.name
                    }
                    val textColor = if (field.value.isNotEmpty()) Color(0xFF0F172A) else Color(0xFF64748B)
                    drawText(
                        textMeasurer = textMeasurer,
                        text = label.take(36),
                        topLeft = Offset(left + 6f, top + max(2f, (h - 14f) / 2f)),
                        style = TextStyle(color = textColor, fontSize = 11.sp)
                    )
                }
            }
        }

        // 2. Draw Committed Annotations (with live handle/drag preview)
        for (rawAnn in annotations) {
            val rectOv = previewRectOverride
            val shapeOv = previewShapeOverride
            val ann = when {
                rectOv != null && rawAnn.id == rectOv.first -> when (rawAnn) {
                    is PdfAnnotation.ImageItem -> rawAnn.copy(bounds = rectOv.second)
                    is PdfAnnotation.TextBox -> rawAnn.copy(bounds = rectOv.second)
                    is PdfAnnotation.Stamp -> rawAnn.copy(bounds = rectOv.second)
                    is PdfAnnotation.Shape -> rawAnn.copy(
                        start = NormalizedPoint(rectOv.second.left, rectOv.second.top),
                        end = NormalizedPoint(rectOv.second.right, rectOv.second.bottom)
                    )
                    else -> rawAnn
                }
                shapeOv != null && rawAnn.id == shapeOv.first && rawAnn is PdfAnnotation.Shape -> {
                    rawAnn.copy(start = shapeOv.second, end = shapeOv.third)
                }
                else -> rawAnn
            }
            drawAnnotation(
                ann = ann,
                extraRotationCw = extraRotationCw,
                isSelected = ann.id == selectedAnnotationId,
                imageBitmap = imageBitmaps[ann.id],
                textMeasurer = textMeasurer
            )
        }

        // 2b. Draw Pending Redaction Marks
        for (rawMark in redactionMarks) {
            val rectOv = previewRectOverride
            val mark = if (rectOv != null && rawMark.id == rectOv.first) {
                rawMark.copy(bounds = rectOv.second)
            } else {
                rawMark
            }
            val r = PdfEngine.rotateNormalizedRect(mark.bounds, extraRotationCw)
            val left = r.left * size.width
            val top = r.top * size.height
            val w = max(14f, (r.right - r.left) * size.width)
            val h = max(10f, (r.bottom - r.top) * size.height)
            drawRect(
                color = Color(0xCC0F172A),
                topLeft = Offset(left, top),
                size = Size(w, h)
            )
            val strokeColor = if (mark.id == selectedRedactionId) Color(0xFFFACC15) else Color(0xFFDC2626)
            drawRect(
                color = strokeColor,
                topLeft = Offset(left, top),
                size = Size(w, h),
                style = Stroke(width = if (mark.id == selectedRedactionId) 3.5f else 2.5f)
            )
            if (w >= 48f && h >= 16f) {
                drawText(
                    textMeasurer = textMeasurer,
                    text = "REDACT",
                    topLeft = Offset(left + 4f, top + max(1f, (h - 12f) / 2f)),
                    style = TextStyle(color = Color(0xFFFCA5A5), fontSize = 8.sp, fontWeight = FontWeight.Bold)
                )
            }
            if (mark.id == selectedRedactionId) {
                drawCornerHandles(mark.bounds, extraRotationCw, borderColor = Color(0xFFFACC15))
            }
        }

        // 2c. Draw Tactile Corner Resize Handles for selected non-redaction items
        if (selectedEmbeddedImageId != null) {
            previewEmbedded.firstOrNull { it.id == selectedEmbeddedImageId && !it.deleted }?.let { emb ->
                drawCornerHandles(emb.currentBounds, extraRotationCw)
            }
        }
        if (selectedTextEditId != null) {
            previewTextEdits.firstOrNull { it.id == selectedTextEditId }?.let { edit ->
                drawCornerHandles(edit.currentBounds, extraRotationCw)
            }
        }

        // 3. Draw Live Previews
        if (liveInkPoints.size >= 2) {
            drawInkStrokes(
                strokes = listOf(liveInkPoints),
                strokePressures = listOf(liveInkPressures),
                extraRotationCw = extraRotationCw,
                color = Color(activeColorArgb),
                strokeWidth = activeStrokeWidthPt * 1.4f
            )
        }
        val s = liveDragStart
        val e = liveDragEnd
        if (s != null && e != null) {
            when (activeTool) {
                AnnotationTool.RECTANGLE,
                AnnotationTool.ELLIPSE,
                AnnotationTool.LINE,
                AnnotationTool.ARROW -> {
                    val kind = when (activeTool) {
                        AnnotationTool.RECTANGLE -> ShapeKind.RECTANGLE
                        AnnotationTool.ELLIPSE -> ShapeKind.ELLIPSE
                        AnnotationTool.LINE -> ShapeKind.LINE
                        else -> ShapeKind.ARROW
                    }
                    drawShapeAnnotation(
                        PdfAnnotation.Shape("preview", pageIndex, kind, s, e, activeColorArgb, activeStrokeWidthPt),
                        extraRotationCw
                    )
                }
                AnnotationTool.HIGHLIGHT,
                AnnotationTool.UNDERLINE,
                AnnotationTool.STRIKETHROUGH -> {
                    val r = PdfEngine.rotateNormalizedRect(
                        NormalizedRect(min(s.x, e.x), min(s.y, e.y), max(s.x, e.x), max(s.y, e.y)),
                        extraRotationCw
                    )
                    drawRect(
                        color = Color(activeColorArgb).copy(alpha = 0.25f),
                        topLeft = Offset(r.left * size.width, r.top * size.height),
                        size = Size((r.right - r.left) * size.width, (r.bottom - r.top) * size.height)
                    )
                }
                AnnotationTool.ADD_LINK -> {
                    val r = PdfEngine.rotateNormalizedRect(
                        NormalizedRect(min(s.x, e.x), min(s.y, e.y), max(s.x, e.x), max(s.y, e.y)),
                        extraRotationCw
                    )
                    drawRect(
                        color = Color(0x330D9488),
                        topLeft = Offset(r.left * size.width, r.top * size.height),
                        size = Size((r.right - r.left) * size.width, (r.bottom - r.top) * size.height)
                    )
                    drawRect(
                        color = Color(0xFF0D9488),
                        topLeft = Offset(r.left * size.width, r.top * size.height),
                        size = Size((r.right - r.left) * size.width, (r.bottom - r.top) * size.height),
                        style = Stroke(width = 2.5f)
                    )
                }
                AnnotationTool.REDACT -> {
                    val r = PdfEngine.rotateNormalizedRect(
                        NormalizedRect(min(s.x, e.x), min(s.y, e.y), max(s.x, e.x), max(s.y, e.y)),
                        extraRotationCw
                    )
                    drawRect(
                        color = Color(0xB00F172A),
                        topLeft = Offset(r.left * size.width, r.top * size.height),
                        size = Size((r.right - r.left) * size.width, (r.bottom - r.top) * size.height)
                    )
                    drawRect(
                        color = Color(0xFFDC2626),
                        topLeft = Offset(r.left * size.width, r.top * size.height),
                        size = Size((r.right - r.left) * size.width, (r.bottom - r.top) * size.height),
                        style = Stroke(width = 3f)
                    )
                }
                else -> {}
            }
        }
    }
}

private fun DrawScope.drawAnnotation(
    ann: PdfAnnotation,
    extraRotationCw: Int,
    isSelected: Boolean,
    imageBitmap: Bitmap?,
    textMeasurer: TextMeasurer
) {
    when (ann) {
        is PdfAnnotation.TextMarkup -> {
            val baseColor = Color(ann.colorArgb)
            for (raw in ann.rects) {
                val r = PdfEngine.rotateNormalizedRect(raw, extraRotationCw)
                val left = r.left * size.width
                val top = r.top * size.height
                val w = max(6f, (r.right - r.left) * size.width)
                val h = max(4f, (r.bottom - r.top) * size.height)
                when (ann.kind) {
                    MarkupKind.HIGHLIGHT -> {
                        drawRect(
                            color = baseColor.copy(alpha = 0.38f),
                            topLeft = Offset(left, top),
                            size = Size(w, h)
                        )
                    }
                    MarkupKind.UNDERLINE -> {
                        drawLine(
                            color = baseColor,
                            start = Offset(left, top + h),
                            end = Offset(left + w, top + h),
                            strokeWidth = 3f
                        )
                    }
                    MarkupKind.STRIKETHROUGH -> {
                        drawLine(
                            color = baseColor,
                            start = Offset(left, top + h / 2f),
                            end = Offset(left + w, top + h / 2f),
                            strokeWidth = 3f
                        )
                    }
                }
            }
        }
        is PdfAnnotation.Ink -> {
            drawInkStrokes(
                strokes = ann.strokes,
                strokePressures = ann.strokePressures,
                extraRotationCw = extraRotationCw,
                color = Color(ann.colorArgb),
                strokeWidth = ann.strokeWidthPt * 1.4f
            )
        }
        is PdfAnnotation.Shape -> drawShapeAnnotation(ann, extraRotationCw)
        is PdfAnnotation.TextBox -> {
            val r = PdfEngine.rotateNormalizedRect(ann.bounds, extraRotationCw)
            val left = r.left * size.width
            val top = r.top * size.height
            val w = max(40f, (r.right - r.left) * size.width)
            val h = max(24f, (r.bottom - r.top) * size.height)
            if (isSelected) {
                drawRect(
                    color = Color(0xFF2563EB),
                    topLeft = Offset(left - 2f, top - 2f),
                    size = Size(w + 4f, h + 4f),
                    style = Stroke(width = 2.5f)
                )
            }
            drawText(
                textMeasurer = textMeasurer,
                text = ann.text,
                topLeft = Offset(left + 4f, top + 2f),
                style = TextStyle(
                    color = Color(ann.colorArgb),
                    fontSize = (ann.fontSizePt * 0.9f).sp
                )
            )
        }
        is PdfAnnotation.StickyNote -> {
            val p = rotateNormalizedPoint(ann.position, extraRotationCw)
            val cx = p.x * size.width
            val cy = p.y * size.height
            drawRoundRect(
                color = Color(ann.colorArgb),
                topLeft = Offset(cx - 14f, cy - 14f),
                size = Size(28f, 28f),
                cornerRadius = CornerRadius(6f, 6f)
            )
            drawRoundRect(
                color = Color(0xFF78350F),
                topLeft = Offset(cx - 14f, cy - 14f),
                size = Size(28f, 28f),
                cornerRadius = CornerRadius(6f, 6f),
                style = Stroke(width = 2f)
            )
            drawText(
                textMeasurer = textMeasurer,
                text = "N",
                topLeft = Offset(cx - 5f, cy - 8f),
                style = TextStyle(color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            )
        }
        is PdfAnnotation.Stamp -> {
            val r = PdfEngine.rotateNormalizedRect(ann.bounds, extraRotationCw)
            val left = r.left * size.width
            val top = r.top * size.height
            val w = max(64f, (r.right - r.left) * size.width)
            val h = max(26f, (r.bottom - r.top) * size.height)
            val color = Color(ann.colorArgb)
            drawRoundRect(
                color = color.copy(alpha = 0.08f),
                topLeft = Offset(left, top),
                size = Size(w, h),
                cornerRadius = CornerRadius(6f, 6f)
            )
            drawRoundRect(
                color = color,
                topLeft = Offset(left, top),
                size = Size(w, h),
                cornerRadius = CornerRadius(6f, 6f),
                style = Stroke(width = 3.5f)
            )
            drawText(
                textMeasurer = textMeasurer,
                text = ann.label.uppercase(),
                topLeft = Offset(left + 10f, top + max(3f, (h - 16f) / 2f)),
                style = TextStyle(color = color, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            )
        }
        is PdfAnnotation.ImageItem -> {
            val r = PdfEngine.rotateNormalizedRect(ann.bounds, extraRotationCw)
            val left = r.left * size.width
            val top = r.top * size.height
            val w = max(20f, (r.right - r.left) * size.width)
            val h = max(20f, (r.bottom - r.top) * size.height)
            if (imageBitmap != null && !imageBitmap.isRecycled) {
                drawImage(
                    image = imageBitmap.asImageBitmap(),
                    dstOffset = IntOffset(left.roundToInt(), top.roundToInt()),
                    dstSize = IntSize(w.roundToInt(), h.roundToInt())
                )
            }
        }
    }

    if (isSelected) {
        if (ann is PdfAnnotation.Shape && (ann.shapeKind == ShapeKind.LINE || ann.shapeKind == ShapeKind.ARROW)) {
            drawEndpointHandles(ann.start, ann.end, extraRotationCw)
        } else {
            val selRect = annotationBounds(ann)
            if (selRect != null) {
                val rotRect = PdfEngine.rotateNormalizedRect(selRect, extraRotationCw)
                drawRect(
                    color = Color(0xFF2563EB),
                    topLeft = Offset(rotRect.left * size.width - 4f, rotRect.top * size.height - 4f),
                    size = Size(
                        max(24f, (rotRect.right - rotRect.left) * size.width + 8f),
                        max(24f, (rotRect.bottom - rotRect.top) * size.height + 8f)
                    ),
                    style = Stroke(
                        width = 2.5f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 6f), 0f)
                    )
                )
                if (ann is PdfAnnotation.ImageItem ||
                    ann is PdfAnnotation.TextBox ||
                    ann is PdfAnnotation.Stamp ||
                    ann is PdfAnnotation.Shape
                ) {
                    drawCornerHandles(selRect, extraRotationCw)
                }
            }
        }
    }
}

private fun DrawScope.drawInkStrokes(
    strokes: List<List<NormalizedPoint>>,
    strokePressures: List<List<Float>>,
    extraRotationCw: Int,
    color: Color,
    strokeWidth: Float
) {
    strokes.forEachIndexed { idx, stroke ->
        if (stroke.size < 2) return@forEachIndexed
        val pressures = strokePressures.getOrNull(idx)
        if (pressures != null && pressures.size == stroke.size) {
            for (i in 0 until stroke.size - 1) {
                val p0 = rotateNormalizedPoint(stroke[i], extraRotationCw)
                val p1 = rotateNormalizedPoint(stroke[i + 1], extraRotationCw)
                val avgP = ((pressures[i] + pressures[i + 1]) * 0.5f).coerceIn(0.15f, 1.25f)
                val w = (strokeWidth * (0.45f + 0.95f * avgP)).coerceIn(1.5f, 36f)
                drawLine(
                    color = color,
                    start = Offset(p0.x * size.width, p0.y * size.height),
                    end = Offset(p1.x * size.width, p1.y * size.height),
                    strokeWidth = w,
                    cap = StrokeCap.Round
                )
            }
        } else {
            val path = Path()
            val first = rotateNormalizedPoint(stroke.first(), extraRotationCw)
            path.moveTo(first.x * size.width, first.y * size.height)
            for (i in 1 until stroke.size) {
                val pt = rotateNormalizedPoint(stroke[i], extraRotationCw)
                path.lineTo(pt.x * size.width, pt.y * size.height)
            }
            drawPath(
                path = path,
                color = color,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }
    }
}

private fun DrawScope.drawShapeAnnotation(ann: PdfAnnotation.Shape, extraRotationCw: Int) {
    val s = rotateNormalizedPoint(ann.start, extraRotationCw)
    val e = rotateNormalizedPoint(ann.end, extraRotationCw)
    val x1 = s.x * size.width
    val y1 = s.y * size.height
    val x2 = e.x * size.width
    val y2 = e.y * size.height
    val color = Color(ann.colorArgb)
    val strokeW = ann.strokeWidthPt * 1.4f

    when (ann.shapeKind) {
        ShapeKind.RECTANGLE -> {
            drawRect(
                color = color,
                topLeft = Offset(min(x1, x2), min(y1, y2)),
                size = Size(max(4f, abs(x2 - x1)), max(4f, abs(y2 - y1))),
                style = Stroke(width = strokeW)
            )
        }
        ShapeKind.ELLIPSE -> {
            drawOval(
                color = color,
                topLeft = Offset(min(x1, x2), min(y1, y2)),
                size = Size(max(4f, abs(x2 - x1)), max(4f, abs(y2 - y1))),
                style = Stroke(width = strokeW)
            )
        }
        ShapeKind.LINE -> {
            drawLine(color = color, start = Offset(x1, y1), end = Offset(x2, y2), strokeWidth = strokeW, cap = StrokeCap.Round)
        }
        ShapeKind.ARROW -> {
            drawLine(color = color, start = Offset(x1, y1), end = Offset(x2, y2), strokeWidth = strokeW, cap = StrokeCap.Round)
            val angle = atan2((y2 - y1).toDouble(), (x2 - x1).toDouble())
            val headLen = max(14.0, strokeW * 4.0)
            val wing = Math.toRadians(28.0)
            drawLine(
                color = color,
                start = Offset((x2 - headLen * cos(angle - wing)).toFloat(), (y2 - headLen * sin(angle - wing)).toFloat()),
                end = Offset(x2, y2),
                strokeWidth = strokeW,
                cap = StrokeCap.Round
            )
            drawLine(
                color = color,
                start = Offset((x2 - headLen * cos(angle + wing)).toFloat(), (y2 - headLen * sin(angle + wing)).toFloat()),
                end = Offset(x2, y2),
                strokeWidth = strokeW,
                cap = StrokeCap.Round
            )
        }
    }
}

private fun rectsIntersect(a: NormalizedRect, b: NormalizedRect): Boolean {
    return a.left <= b.right && a.right >= b.left && a.top <= b.bottom && a.bottom >= b.top
}

private fun pointInRect(pt: NormalizedPoint, r: NormalizedRect, pad: Float = 0f): Boolean {
    return pt.x >= r.left - pad && pt.x <= r.right + pad && pt.y >= r.top - pad && pt.y <= r.bottom + pad
}

private fun annotationBounds(ann: PdfAnnotation): NormalizedRect? {
    return when (ann) {
        is PdfAnnotation.TextBox -> ann.bounds
        is PdfAnnotation.Stamp -> ann.bounds
        is PdfAnnotation.ImageItem -> ann.bounds
        is PdfAnnotation.StickyNote -> NormalizedRect(
            ann.position.x - 0.03f, ann.position.y - 0.03f,
            ann.position.x + 0.03f, ann.position.y + 0.03f
        )
        is PdfAnnotation.Shape -> NormalizedRect(
            min(ann.start.x, ann.end.x), min(ann.start.y, ann.end.y),
            max(ann.start.x, ann.end.x), max(ann.start.y, ann.end.y)
        )
        is PdfAnnotation.TextMarkup -> ann.rects.firstOrNull()
        is PdfAnnotation.Ink -> {
            val pts = ann.strokes.flatten()
            if (pts.isEmpty()) null else NormalizedRect(
                pts.minOf { it.x }, pts.minOf { it.y },
                pts.maxOf { it.x }, pts.maxOf { it.y }
            )
        }
    }
}

private fun hitTestAnnotation(ann: PdfAnnotation, pt: NormalizedPoint): Boolean {
    val b = annotationBounds(ann) ?: return false
    return pointInRect(pt, b, pad = 0.02f)
}
