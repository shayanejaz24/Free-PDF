package com.example.freepdf.ui.components

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.freepdf.engine.PdfBitmapRenderer
import com.example.freepdf.engine.PdfEngine
import com.example.freepdf.model.AnnotationTool
import com.example.freepdf.model.NormalizedPoint
import com.example.freepdf.model.NormalizedRect
import com.example.freepdf.model.PdfAnnotation
import com.example.freepdf.model.PdfDocumentTab
import com.example.freepdf.model.PdfEmbeddedImageItem
import com.example.freepdf.model.PdfFormFieldItem
import com.example.freepdf.model.PdfLinkItem
import com.example.freepdf.model.PdfTextBlockEdit
import com.example.freepdf.model.PdfTextWord
import com.example.freepdf.model.RedactionMark
import com.example.freepdf.model.ScrollMode
import com.example.freepdf.model.SearchMatch
import com.example.freepdf.model.TextSelectionState
import com.example.freepdf.model.ZoomMode
import com.example.freepdf.ui.PageJumpRequest
import com.example.ui.theme.SearchMatchActive
import com.example.ui.theme.SearchMatchInactive
import com.example.ui.theme.TextSelectionHighlight
import kotlinx.coroutines.flow.distinctUntilChanged
import java.io.File
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

@Composable
fun PdfCanvasViewport(
    tab: PdfDocumentTab,
    nightInkMode: Boolean,
    textSelectMode: Boolean,
    textSelection: TextSelectionState,
    pageWordsMap: Map<String, List<PdfTextWord>>,
    searchMatches: List<SearchMatch>,
    activeMatchIndex: Int,
    pageJumpRequest: PageJumpRequest?,
    activeTool: AnnotationTool,
    activeColorArgb: Long,
    activeStrokeWidthPt: Float,
    selectedAnnotation: PdfAnnotation?,
    selectedTextEdit: PdfTextBlockEdit?,
    selectedEmbeddedImage: PdfEmbeddedImageItem?,
    selectedLink: PdfLinkItem?,
    selectedRedaction: RedactionMark? = null,
    bitmapRenderer: PdfBitmapRenderer,
    onVisiblePageChanged: (Int) -> Unit,
    onPrevPage: () -> Unit,
    onNextPage: () -> Unit,
    onZoomChange: (Float) -> Unit,
    onWordTapAt: (pageIndex: Int, normX: Float, normY: Float) -> Unit,
    onEnsureWordsLoaded: (tabId: String, filePath: String, pageIndex: Int) -> Unit,
    onCopySelectedText: (String) -> Unit,
    onSelectAllPageText: () -> Unit,
    onClearTextSelection: () -> Unit,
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
    onSelectWordSpan: (pageIndex: Int, startWordIndex: Int, endWordIndex: Int) -> Unit = { _, _, _ -> },
    onStartAddLinkBounds: (Int, NormalizedRect) -> Unit,
    onTapLink: (PdfLinkItem) -> Unit,
    onTapPlaceTool: (pageIndex: Int, normX: Float, normY: Float) -> Unit,
    onTapFormField: (PdfFormFieldItem) -> Unit,
    onMoveSelectedItem: (dx: Float, dy: Float) -> Unit,
    onResizeSelectedAnnotation: (Float) -> Unit,
    onDeleteSelectedAnnotation: () -> Unit,
    onClearSelectedAnnotation: () -> Unit,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("pdf_canvas_viewport")
    ) {
        val density = LocalDensity.current
        val availableWidthDp = (maxWidth - 24.dp).coerceAtLeast(180.dp)
        val availableHeightDp = (maxHeight - 24.dp).coerceAtLeast(220.dp)

        var livePinchFactor by remember(tab.id) { mutableFloatStateOf(1f) }
        val transformState = rememberTransformableState { zoomChange, _, _ ->
            livePinchFactor = (livePinchFactor * zoomChange).coerceIn(0.6f, 2.5f)
        }
        LaunchedEffect(transformState.isTransformInProgress) {
            if (!transformState.isTransformInProgress && livePinchFactor != 1f) {
                val baseScale = if (tab.zoomMode == ZoomMode.CUSTOM) tab.zoomScale else 1f
                onZoomChange((baseScale * livePinchFactor).coerceIn(0.4f, 4.0f))
                livePinchFactor = 1f
            }
        }

        val effectiveZoom = (if (tab.zoomMode == ZoomMode.CUSTOM) tab.zoomScale else 1.0f) * livePinchFactor
        val matchesByPage = remember(searchMatches) { searchMatches.groupBy { it.pageIndex } }
        val annotationsByPage = remember(tab.annotations) { tab.annotations.groupBy { it.pageIndex } }
        val formsByPage = remember(tab.formFields) { tab.formFields.groupBy { it.pageIndex } }
        val textEditsByPage = remember(tab.textBlockEdits) { tab.textBlockEdits.groupBy { it.pageIndex } }
        val embeddedImagesByPage = remember(tab.embeddedImages) { tab.embeddedImages.groupBy { it.pageIndex } }
        val linksByPage = remember(tab.links) { tab.links.groupBy { it.pageIndex } }
        val redactionsByPage = remember(tab.redactionMarks) { tab.redactionMarks.groupBy { it.pageIndex } }
        val activeMatchId = searchMatches.getOrNull(activeMatchIndex)?.id

        val isDrawingMode = activeTool in setOf(
            AnnotationTool.INK,
            AnnotationTool.RECTANGLE,
            AnnotationTool.ELLIPSE,
            AnnotationTool.LINE,
            AnnotationTool.ARROW,
            AnnotationTool.HIGHLIGHT,
            AnnotationTool.UNDERLINE,
            AnnotationTool.STRIKETHROUGH,
            AnnotationTool.ADD_LINK,
            AnnotationTool.EDIT_IMAGE,
            AnnotationTool.REDACT
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (!isDrawingMode) Modifier.transformable(state = transformState, lockRotationOnZoomPan = true)
                    else Modifier
                )
        ) {
            when (tab.scrollMode) {
                ScrollMode.CONTINUOUS -> {
                    val listState = rememberLazyListState(initialFirstVisibleItemIndex = tab.currentPage)

                    LaunchedEffect(tab.id, pageJumpRequest?.token) {
                        val req = pageJumpRequest ?: return@LaunchedEffect
                        if (req.pageIndex in 0 until tab.pageCount) {
                            listState.animateScrollToItem(req.pageIndex)
                        }
                    }

                    LaunchedEffect(tab.id, listState) {
                        snapshotFlow { listState.firstVisibleItemIndex }
                            .distinctUntilChanged()
                            .collect { idx -> onVisiblePageChanged(idx) }
                    }

                    val horizontalScrollState = rememberScrollState()
                    val firstDim = tab.effectiveSizeForPage(tab.currentPage)
                    val firstPageWidthDp = computePageDisplayWidthDp(
                        pageWidthPt = firstDim.widthPt,
                        pageHeightPt = firstDim.heightPt,
                        zoomMode = tab.zoomMode,
                        zoomScale = effectiveZoom,
                        availableWidthDp = availableWidthDp,
                        availableHeightDp = availableHeightDp
                    )
                    val needsHScroll = firstPageWidthDp > availableWidthDp + 8.dp

                    LazyColumn(
                        state = listState,
                        userScrollEnabled = !isDrawingMode,
                        modifier = Modifier
                            .fillMaxSize()
                            .then(
                                if (needsHScroll && !isDrawingMode) Modifier.horizontalScroll(horizontalScrollState)
                                else Modifier
                            )
                            .testTag("pdf_continuous_list"),
                        contentPadding = PaddingValues(vertical = 16.dp, horizontal = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        items(tab.pageCount, key = { "${tab.id}_page_$it" }) { pageIndex ->
                            val dim = tab.effectiveSizeForPage(pageIndex)
                            val pageWidthDp = computePageDisplayWidthDp(
                                pageWidthPt = dim.widthPt,
                                pageHeightPt = dim.heightPt,
                                zoomMode = tab.zoomMode,
                                zoomScale = effectiveZoom,
                                availableWidthDp = availableWidthDp,
                                availableHeightDp = availableHeightDp
                            )
                            val pageHeightDp = pageWidthDp * (dim.heightPt / dim.widthPt).coerceIn(0.3f, 3.5f)
                            val targetPx = with(density) { pageWidthDp.toPx().roundToInt() }

                            PdfPageSheet(
                                tab = tab,
                                pageIndex = pageIndex,
                                displayWidthDp = pageWidthDp,
                                displayHeightDp = pageHeightDp,
                                targetRenderWidthPx = targetPx,
                                nightInkMode = nightInkMode,
                                textSelectMode = textSelectMode,
                                pageWords = pageWordsMap["${tab.id}_$pageIndex"],
                                textSelection = textSelection,
                                pageMatches = matchesByPage[pageIndex].orEmpty(),
                                activeMatchId = activeMatchId,
                                activeTool = activeTool,
                                activeColorArgb = activeColorArgb,
                                activeStrokeWidthPt = activeStrokeWidthPt,
                                pageAnnotations = annotationsByPage[pageIndex].orEmpty(),
                                pageFormFields = formsByPage[pageIndex].orEmpty(),
                                pageTextEdits = textEditsByPage[pageIndex].orEmpty(),
                                pageEmbeddedImages = embeddedImagesByPage[pageIndex].orEmpty(),
                                pageLinks = linksByPage[pageIndex].orEmpty(),
                                pageRedactions = redactionsByPage[pageIndex].orEmpty(),
                                selectedAnnotationId = selectedAnnotation?.id,
                                selectedTextEditId = selectedTextEdit?.id,
                                selectedEmbeddedImageId = selectedEmbeddedImage?.id,
                                selectedLinkId = selectedLink?.id,
                                selectedRedactionId = selectedRedaction?.id,
                                bitmapRenderer = bitmapRenderer,
                                onEnsureWordsLoaded = onEnsureWordsLoaded,
                                onWordTapAt = onWordTapAt,
                                onAddAnnotation = onAddAnnotation,
                                onAddRedactionMark = onAddRedactionMark,
                                onSelectAnnotation = onSelectAnnotation,
                                onSelectRedactionMark = onSelectRedactionMark,
                                onSelectTextEdit = onSelectTextEdit,
                                onSelectEmbeddedImage = onSelectEmbeddedImage,
                                onUpdateImageItemBounds = onUpdateImageItemBounds,
                                onUpdateEmbeddedImageBounds = onUpdateEmbeddedImageBounds,
                                onUpdateTextBoxBounds = onUpdateTextBoxBounds,
                                onUpdateStampBounds = onUpdateStampBounds,
                                onUpdateShapeEndpoints = onUpdateShapeEndpoints,
                                onUpdateTextEditBounds = onUpdateTextEditBounds,
                                onUpdateRedactionBounds = onUpdateRedactionBounds,
                                onSelectWordSpan = onSelectWordSpan,
                                onStartAddLinkBounds = onStartAddLinkBounds,
                                onTapLink = onTapLink,
                                onTapPlaceTool = onTapPlaceTool,
                                onTapFormField = onTapFormField
                            )
                        }
                    }
                }

                ScrollMode.SINGLE_PAGE -> {
                    val pagerState = rememberPagerState(
                        initialPage = tab.currentPage.coerceIn(0, (tab.pageCount - 1).coerceAtLeast(0)),
                        pageCount = { tab.pageCount }
                    )

                    LaunchedEffect(tab.id, pageJumpRequest?.token) {
                        val req = pageJumpRequest ?: return@LaunchedEffect
                        if (req.pageIndex in 0 until tab.pageCount && pagerState.currentPage != req.pageIndex) {
                            pagerState.animateScrollToPage(req.pageIndex)
                        }
                    }

                    LaunchedEffect(tab.id, pagerState) {
                        snapshotFlow { pagerState.currentPage }
                            .distinctUntilChanged()
                            .collect { idx -> onVisiblePageChanged(idx) }
                    }

                    HorizontalPager(
                        state = pagerState,
                        userScrollEnabled = !isDrawingMode,
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("pdf_single_pager")
                    ) { pageIndex ->
                        val dim = tab.effectiveSizeForPage(pageIndex)
                        val pageWidthDp = computePageDisplayWidthDp(
                            pageWidthPt = dim.widthPt,
                            pageHeightPt = dim.heightPt,
                            zoomMode = tab.zoomMode,
                            zoomScale = effectiveZoom,
                            availableWidthDp = availableWidthDp,
                            availableHeightDp = availableHeightDp
                        )
                        val pageHeightDp = pageWidthDp * (dim.heightPt / dim.widthPt).coerceIn(0.3f, 3.5f)
                        val targetPx = with(density) { pageWidthDp.toPx().roundToInt() }

                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState(), enabled = !isDrawingMode)
                                .horizontalScroll(rememberScrollState(), enabled = !isDrawingMode)
                                .padding(12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            PdfPageSheet(
                                tab = tab,
                                pageIndex = pageIndex,
                                displayWidthDp = pageWidthDp,
                                displayHeightDp = pageHeightDp,
                                targetRenderWidthPx = targetPx,
                                nightInkMode = nightInkMode,
                                textSelectMode = textSelectMode,
                                pageWords = pageWordsMap["${tab.id}_$pageIndex"],
                                textSelection = textSelection,
                                pageMatches = matchesByPage[pageIndex].orEmpty(),
                                activeMatchId = activeMatchId,
                                activeTool = activeTool,
                                activeColorArgb = activeColorArgb,
                                activeStrokeWidthPt = activeStrokeWidthPt,
                                pageAnnotations = annotationsByPage[pageIndex].orEmpty(),
                                pageFormFields = formsByPage[pageIndex].orEmpty(),
                                pageTextEdits = textEditsByPage[pageIndex].orEmpty(),
                                pageEmbeddedImages = embeddedImagesByPage[pageIndex].orEmpty(),
                                pageLinks = linksByPage[pageIndex].orEmpty(),
                                pageRedactions = redactionsByPage[pageIndex].orEmpty(),
                                selectedAnnotationId = selectedAnnotation?.id,
                                selectedTextEditId = selectedTextEdit?.id,
                                selectedEmbeddedImageId = selectedEmbeddedImage?.id,
                                selectedLinkId = selectedLink?.id,
                                selectedRedactionId = selectedRedaction?.id,
                                bitmapRenderer = bitmapRenderer,
                                onEnsureWordsLoaded = onEnsureWordsLoaded,
                                onWordTapAt = onWordTapAt,
                                onAddAnnotation = onAddAnnotation,
                                onAddRedactionMark = onAddRedactionMark,
                                onSelectAnnotation = onSelectAnnotation,
                                onSelectRedactionMark = onSelectRedactionMark,
                                onSelectTextEdit = onSelectTextEdit,
                                onSelectEmbeddedImage = onSelectEmbeddedImage,
                                onUpdateImageItemBounds = onUpdateImageItemBounds,
                                onUpdateEmbeddedImageBounds = onUpdateEmbeddedImageBounds,
                                onUpdateTextBoxBounds = onUpdateTextBoxBounds,
                                onUpdateStampBounds = onUpdateStampBounds,
                                onUpdateShapeEndpoints = onUpdateShapeEndpoints,
                                onUpdateTextEditBounds = onUpdateTextEditBounds,
                                onUpdateRedactionBounds = onUpdateRedactionBounds,
                                onSelectWordSpan = onSelectWordSpan,
                                onStartAddLinkBounds = onStartAddLinkBounds,
                                onTapLink = onTapLink,
                                onTapPlaceTool = onTapPlaceTool,
                                onTapFormField = onTapFormField
                            )
                        }
                    }
                }
            }

            // Bottom Floating Controls: Selected Item Bar, Text Selection Bar, Page Pill
            val hasSelection = selectedAnnotation != null ||
                selectedTextEdit != null ||
                selectedEmbeddedImage != null ||
                selectedLink != null ||
                selectedRedaction != null
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 14.dp, start = 16.dp, end = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AnimatedVisibility(
                    visible = hasSelection,
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    val isResizable = selectedAnnotation is PdfAnnotation.ImageItem ||
                        selectedAnnotation is PdfAnnotation.Stamp ||
                        selectedAnnotation is PdfAnnotation.TextBox ||
                        selectedEmbeddedImage != null ||
                        selectedTextEdit != null ||
                        selectedRedaction != null
                    val isMovable = isResizable
                    val selLabel = when {
                        selectedRedaction != null -> "Redaction"
                        selectedEmbeddedImage != null -> "Image"
                        selectedTextEdit != null -> "Text"
                        selectedLink != null -> "Link"
                        selectedAnnotation is PdfAnnotation.ImageItem -> "Image"
                        else -> "Selected"
                    }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        shadowElevation = 6.dp,
                        modifier = Modifier
                            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
                            .testTag("selected_annotation_bar")
                    ) {
                        Row(
                            modifier = Modifier
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 8.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = selLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 6.dp)
                            )
                            if (isMovable) {
                                IconButton(
                                    onClick = { onMoveSelectedItem(-0.025f, 0f) },
                                    modifier = Modifier.testTag("nudge_left_button")
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "Move left", modifier = Modifier.size(18.dp))
                                }
                                IconButton(
                                    onClick = { onMoveSelectedItem(0f, -0.025f) },
                                    modifier = Modifier.testTag("nudge_up_button")
                                ) {
                                    Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "Move up", modifier = Modifier.size(18.dp))
                                }
                                IconButton(
                                    onClick = { onMoveSelectedItem(0f, 0.025f) },
                                    modifier = Modifier.testTag("nudge_down_button")
                                ) {
                                    Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Move down", modifier = Modifier.size(18.dp))
                                }
                                IconButton(
                                    onClick = { onMoveSelectedItem(0.025f, 0f) },
                                    modifier = Modifier.testTag("nudge_right_button")
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "Move right", modifier = Modifier.size(18.dp))
                                }
                            }
                            if (isResizable) {
                                IconButton(
                                    onClick = { onResizeSelectedAnnotation(0.85f) },
                                    modifier = Modifier.testTag("resize_smaller_button")
                                ) {
                                    Icon(Icons.Rounded.Remove, contentDescription = "Smaller", modifier = Modifier.size(18.dp))
                                }
                                IconButton(
                                    onClick = { onResizeSelectedAnnotation(1.18f) },
                                    modifier = Modifier.testTag("resize_larger_button")
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = "Larger", modifier = Modifier.size(18.dp))
                                }
                            }
                            IconButton(
                                onClick = onDeleteSelectedAnnotation,
                                modifier = Modifier.testTag("delete_selected_annotation_button")
                            ) {
                                Icon(
                                    Icons.Outlined.DeleteOutline,
                                    contentDescription = "Delete selected item",
                                    modifier = Modifier.size(18.dp),
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                            IconButton(onClick = onClearSelectedAnnotation) {
                                Icon(Icons.Rounded.Close, contentDescription = "Deselect", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }

                AnimatedVisibility(
                    visible = textSelection.selectedText.isNotEmpty() || textSelectMode,
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        shadowElevation = 6.dp,
                        modifier = Modifier
                            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
                            .testTag("text_selection_bar")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            val summaryText = if (textSelection.selectedText.isNotEmpty()) {
                                textSelection.selectedText
                            } else {
                                "Tap words on page to select"
                            }
                            Text(
                                text = summaryText,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .weight(1f, fill = false)
                                    .padding(horizontal = 6.dp)
                            )
                            if (textSelection.selectedText.isNotEmpty()) {
                                TextButton(
                                    onClick = { onCopySelectedText(textSelection.selectedText) },
                                    modifier = Modifier.testTag("copy_selected_text_button")
                                ) {
                                    Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Copy")
                                }
                            }
                            TextButton(
                                onClick = onSelectAllPageText,
                                modifier = Modifier.testTag("select_all_page_button")
                            ) {
                                Icon(Icons.Rounded.SelectAll, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Page")
                            }
                            if (textSelection.selectedText.isNotEmpty()) {
                                IconButton(
                                    onClick = onClearTextSelection,
                                    modifier = Modifier.testTag("clear_selection_button")
                                ) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Clear selection", modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }

                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                    shadowElevation = 4.dp,
                    modifier = Modifier
                        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f), CircleShape)
                        .testTag("floating_page_pill")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onPrevPage,
                            enabled = tab.currentPage > 0,
                            modifier = Modifier.testTag("prev_page_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                                contentDescription = "Previous page",
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Text(
                            text = "${tab.currentPage + 1} / ${tab.pageCount}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 8.dp)
                        )
                        IconButton(
                            onClick = onNextPage,
                            enabled = tab.currentPage < tab.pageCount - 1,
                            modifier = Modifier.testTag("next_page_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = "Next page",
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PdfPageSheet(
    tab: PdfDocumentTab,
    pageIndex: Int,
    displayWidthDp: Dp,
    displayHeightDp: Dp,
    targetRenderWidthPx: Int,
    nightInkMode: Boolean,
    textSelectMode: Boolean,
    pageWords: List<PdfTextWord>?,
    textSelection: TextSelectionState,
    pageMatches: List<SearchMatch>,
    activeMatchId: String?,
    activeTool: AnnotationTool,
    activeColorArgb: Long,
    activeStrokeWidthPt: Float,
    pageAnnotations: List<PdfAnnotation>,
    pageFormFields: List<PdfFormFieldItem>,
    pageTextEdits: List<PdfTextBlockEdit>,
    pageEmbeddedImages: List<PdfEmbeddedImageItem>,
    pageLinks: List<PdfLinkItem>,
    pageRedactions: List<RedactionMark> = emptyList(),
    selectedAnnotationId: String?,
    selectedTextEditId: String?,
    selectedEmbeddedImageId: String?,
    selectedLinkId: String?,
    selectedRedactionId: String? = null,
    bitmapRenderer: PdfBitmapRenderer,
    onEnsureWordsLoaded: (tabId: String, filePath: String, pageIndex: Int) -> Unit,
    onWordTapAt: (pageIndex: Int, normX: Float, normY: Float) -> Unit,
    onAddAnnotation: (PdfAnnotation) -> Unit,
    onAddRedactionMark: (RedactionMark) -> Unit = {},
    onSelectAnnotation: (PdfAnnotation?) -> Unit,
    onSelectRedactionMark: (RedactionMark?) -> Unit = {},
    onSelectTextEdit: (PdfTextBlockEdit) -> Unit,
    onSelectEmbeddedImage: (PdfEmbeddedImageItem?) -> Unit,
    onUpdateImageItemBounds: (PdfAnnotation.ImageItem, NormalizedRect) -> Unit,
    onUpdateEmbeddedImageBounds: (PdfEmbeddedImageItem, NormalizedRect) -> Unit,
    onUpdateTextBoxBounds: (PdfAnnotation.TextBox, NormalizedRect) -> Unit,
    onUpdateStampBounds: (PdfAnnotation.Stamp, NormalizedRect) -> Unit,
    onUpdateShapeEndpoints: (PdfAnnotation.Shape, NormalizedPoint, NormalizedPoint) -> Unit,
    onUpdateTextEditBounds: (PdfTextBlockEdit, NormalizedRect) -> Unit,
    onUpdateRedactionBounds: (RedactionMark, NormalizedRect) -> Unit,
    onSelectWordSpan: (pageIndex: Int, startWordIndex: Int, endWordIndex: Int) -> Unit,
    onStartAddLinkBounds: (Int, NormalizedRect) -> Unit,
    onTapLink: (PdfLinkItem) -> Unit,
    onTapPlaceTool: (pageIndex: Int, normX: Float, normY: Float) -> Unit,
    onTapFormField: (PdfFormFieldItem) -> Unit
) {
    val extraRot = tab.extraRotationForPage(pageIndex)
    var renderedBitmap by remember(tab.id, tab.workingFilePath, pageIndex, targetRenderWidthPx, extraRot, nightInkMode) {
        mutableStateOf<Bitmap?>(null)
    }

    LaunchedEffect(tab.id, tab.workingFilePath, pageIndex, targetRenderWidthPx, extraRot, nightInkMode) {
        renderedBitmap = bitmapRenderer.renderPage(
            tabId = tab.id,
            file = File(tab.workingFilePath),
            pageIndex = pageIndex,
            targetWidthPx = targetRenderWidthPx,
            extraRotationCw = extraRot,
            nightInk = nightInkMode
        )
    }

    val needsWords = textSelectMode || activeTool in setOf(
        AnnotationTool.HIGHLIGHT,
        AnnotationTool.UNDERLINE,
        AnnotationTool.STRIKETHROUGH,
        AnnotationTool.EDIT_TEXT
    )
    LaunchedEffect(tab.id, tab.workingFilePath, pageIndex, needsWords) {
        if (needsWords) {
            onEnsureWordsLoaded(tab.id, tab.workingFilePath, pageIndex)
        }
    }

    val selectedWordRects by remember(pageWords, textSelection, pageIndex, extraRot) {
        derivedStateOf {
            if (textSelection.pageIndex != pageIndex || pageWords == null) emptyList()
            else textSelection.selectedWordIndices.mapNotNull { idx ->
                pageWords.getOrNull(idx)?.bounds?.let { PdfEngine.rotateNormalizedRect(it, extraRot) }
            }
        }
    }

    var sheetSizePx by remember { mutableStateOf(IntSize.Zero) }

    Box(
        modifier = Modifier
            .width(displayWidthDp)
            .height(displayHeightDp)
            .onSizeChanged { sheetSizePx = it }
            .shadow(4.dp, RoundedCornerShape(4.dp))
            .clip(RoundedCornerShape(4.dp))
            .background(if (nightInkMode) Color(0xFF111827) else Color.White)
            .then(
                if (activeTool == AnnotationTool.NONE) {
                    Modifier.pointerInput(tab.id, pageIndex, textSelectMode) {
                        detectTapGestures(
                            onTap = { offset ->
                                if (textSelectMode && size.width > 0 && size.height > 0) {
                                    onWordTapAt(
                                        pageIndex,
                                        (offset.x / size.width).coerceIn(0f, 1f),
                                        (offset.y / size.height).coerceIn(0f, 1f)
                                    )
                                }
                            },
                            onLongPress = { offset ->
                                if (size.width > 0 && size.height > 0) {
                                    onWordTapAt(
                                        pageIndex,
                                        (offset.x / size.width).coerceIn(0f, 1f),
                                        (offset.y / size.height).coerceIn(0f, 1f)
                                    )
                                }
                            }
                        )
                    }
                } else {
                    Modifier
                }
            )
            .testTag("pdf_page_sheet_$pageIndex"),
        contentAlignment = Alignment.Center
    ) {
        val bmp = renderedBitmap
        if (bmp != null && !bmp.isRecycled) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = "PDF Page ${pageIndex + 1}",
                contentScale = ContentScale.FillBounds,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            CircularProgressIndicator(
                modifier = Modifier.size(28.dp),
                strokeWidth = 2.5.dp,
                color = MaterialTheme.colorScheme.primary
            )
        }

        // Overlay Search Highlights and Text Selection Rectangles
        if (pageMatches.isNotEmpty() || selectedWordRects.isNotEmpty()) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                for (match in pageMatches) {
                    val color = if (match.id == activeMatchId) SearchMatchActive else SearchMatchInactive
                    for (rawRect in match.rects) {
                        val r = PdfEngine.rotateNormalizedRect(rawRect, extraRot)
                        drawRect(
                            color = color,
                            topLeft = Offset(r.left * size.width, r.top * size.height),
                            size = Size(
                                (r.right - r.left).coerceAtLeast(0.01f) * size.width,
                                (r.bottom - r.top).coerceAtLeast(0.01f) * size.height
                            )
                        )
                    }
                }
                for (r in selectedWordRects) {
                    drawRect(
                        color = TextSelectionHighlight,
                        topLeft = Offset(r.left * size.width, r.top * size.height),
                        size = Size(
                            (r.right - r.left).coerceAtLeast(0.01f) * size.width,
                            (r.bottom - r.top).coerceAtLeast(0.01f) * size.height
                        )
                    )
                }
            }
        }

        // Phase 2 & Phase 3 Interactive Content, Annotation, Link & AcroForm Overlay
        PdfAnnotationCanvasOverlay(
            pageIndex = pageIndex,
            totalPageCount = tab.pageCount,
            extraRotationCw = extraRot,
            renderedPageBitmap = bmp,
            activeTool = activeTool,
            activeColorArgb = activeColorArgb,
            activeStrokeWidthPt = activeStrokeWidthPt,
            annotations = pageAnnotations,
            formFields = pageFormFields,
            textBlockEdits = pageTextEdits,
            embeddedImages = pageEmbeddedImages,
            headerFooter = tab.headerFooter,
            watermark = tab.watermark,
            background = tab.background,
            links = pageLinks,
            redactionMarks = pageRedactions,
            selectedAnnotationId = selectedAnnotationId,
            selectedTextEditId = selectedTextEditId,
            selectedEmbeddedImageId = selectedEmbeddedImageId,
            selectedLinkId = selectedLinkId,
            selectedRedactionId = selectedRedactionId,
            textSelectMode = textSelectMode,
            pageWords = pageWords,
            onAddAnnotation = onAddAnnotation,
            onAddRedactionMark = onAddRedactionMark,
            onSelectAnnotation = onSelectAnnotation,
            onSelectRedactionMark = onSelectRedactionMark,
            onSelectTextEdit = onSelectTextEdit,
            onSelectEmbeddedImage = onSelectEmbeddedImage,
            onUpdateImageItemBounds = onUpdateImageItemBounds,
            onUpdateEmbeddedImageBounds = onUpdateEmbeddedImageBounds,
            onUpdateTextBoxBounds = onUpdateTextBoxBounds,
            onUpdateStampBounds = onUpdateStampBounds,
            onUpdateShapeEndpoints = onUpdateShapeEndpoints,
            onUpdateTextEditBounds = onUpdateTextEditBounds,
            onUpdateRedactionBounds = onUpdateRedactionBounds,
            onStartAddLinkBounds = onStartAddLinkBounds,
            onTapLink = onTapLink,
            onTapPlaceTool = onTapPlaceTool,
            onTapFormField = onTapFormField
        )

        // Draggable 48.dp tear-drop handles for extending/contracting word selection span
        if (textSelectMode &&
            textSelection.pageIndex == pageIndex &&
            !pageWords.isNullOrEmpty() &&
            textSelection.selectedWordIndices.isNotEmpty() &&
            sheetSizePx.width > 0 &&
            sheetSizePx.height > 0
        ) {
            val minIdx = textSelection.selectedWordIndices.min().coerceIn(0, pageWords.lastIndex)
            val maxIdx = textSelection.selectedWordIndices.max().coerceIn(0, pageWords.lastIndex)
            val startRect = PdfEngine.rotateNormalizedRect(pageWords[minIdx].bounds, extraRot)
            val endRect = PdfEngine.rotateNormalizedRect(pageWords[maxIdx].bounds, extraRot)
            val density = LocalDensity.current
            val handleSizePx = with(density) { 48.dp.toPx() }
            val halfHandlePx = handleSizePx / 2f

            fun nearestWordIndex(normX: Float, normY: Float): Int {
                return pageWords.indices.minByOrNull { idx ->
                    val r = PdfEngine.rotateNormalizedRect(pageWords[idx].bounds, extraRot)
                    val cx = (r.left + r.right) / 2f
                    val cy = (r.top + r.bottom) / 2f
                    hypot(normX - cx, (normY - cy) * 1.6f)
                } ?: minIdx
            }

            // Start tear-drop handle
            val startCenterX = startRect.left * sheetSizePx.width
            val startCenterY = startRect.bottom * sheetSizePx.height
            var liveStartX by remember(minIdx, maxIdx, sheetSizePx) { mutableFloatStateOf(startCenterX) }
            var liveStartY by remember(minIdx, maxIdx, sheetSizePx) { mutableFloatStateOf(startCenterY) }
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .offset {
                        IntOffset(
                            (liveStartX - halfHandlePx).roundToInt(),
                            (liveStartY - halfHandlePx * 0.35f).roundToInt()
                        )
                    }
                    .size(48.dp)
                    .pointerInput(pageIndex, minIdx, maxIdx, sheetSizePx, pageWords) {
                        detectDragGestures(
                            onDrag = { change, dragAmount ->
                                change.consume()
                                liveStartX = (liveStartX + dragAmount.x).coerceIn(0f, sheetSizePx.width.toFloat())
                                liveStartY = (liveStartY + dragAmount.y).coerceIn(0f, sheetSizePx.height.toFloat())
                                val nx = liveStartX / max(1f, sheetSizePx.width.toFloat())
                                val ny = liveStartY / max(1f, sheetSizePx.height.toFloat())
                                val picked = nearestWordIndex(nx, ny)
                                onSelectWordSpan(pageIndex, min(picked, maxIdx), max(picked, maxIdx))
                            }
                        )
                    }
                    .testTag("text_select_start_handle"),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(16.dp)
                        .clip(RoundedCornerShape(topStart = 2.dp, topEnd = 10.dp, bottomStart = 10.dp, bottomEnd = 10.dp))
                        .background(MaterialTheme.colorScheme.primary)
                        .border(1.5.dp, Color.White, RoundedCornerShape(topStart = 2.dp, topEnd = 10.dp, bottomStart = 10.dp, bottomEnd = 10.dp))
                )
            }

            // End tear-drop handle
            val endCenterX = endRect.right * sheetSizePx.width
            val endCenterY = endRect.bottom * sheetSizePx.height
            var liveEndX by remember(minIdx, maxIdx, sheetSizePx) { mutableFloatStateOf(endCenterX) }
            var liveEndY by remember(minIdx, maxIdx, sheetSizePx) { mutableFloatStateOf(endCenterY) }
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .offset {
                        IntOffset(
                            (liveEndX - halfHandlePx).roundToInt(),
                            (liveEndY - halfHandlePx * 0.35f).roundToInt()
                        )
                    }
                    .size(48.dp)
                    .pointerInput(pageIndex, minIdx, maxIdx, sheetSizePx, pageWords) {
                        detectDragGestures(
                            onDrag = { change, dragAmount ->
                                change.consume()
                                liveEndX = (liveEndX + dragAmount.x).coerceIn(0f, sheetSizePx.width.toFloat())
                                liveEndY = (liveEndY + dragAmount.y).coerceIn(0f, sheetSizePx.height.toFloat())
                                val nx = liveEndX / max(1f, sheetSizePx.width.toFloat())
                                val ny = liveEndY / max(1f, sheetSizePx.height.toFloat())
                                val picked = nearestWordIndex(nx, ny)
                                onSelectWordSpan(pageIndex, min(minIdx, picked), max(minIdx, picked))
                            }
                        )
                    }
                    .testTag("text_select_end_handle"),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(16.dp)
                        .clip(RoundedCornerShape(topStart = 10.dp, topEnd = 2.dp, bottomStart = 10.dp, bottomEnd = 10.dp))
                        .background(MaterialTheme.colorScheme.primary)
                        .border(1.5.dp, Color.White, RoundedCornerShape(topStart = 10.dp, topEnd = 2.dp, bottomStart = 10.dp, bottomEnd = 10.dp))
                )
            }
        }
    }
}

private fun computePageDisplayWidthDp(
    pageWidthPt: Float,
    pageHeightPt: Float,
    zoomMode: ZoomMode,
    zoomScale: Float,
    availableWidthDp: Dp,
    availableHeightDp: Dp
): Dp {
    val safeW = pageWidthPt.coerceAtLeast(100f)
    val safeH = pageHeightPt.coerceAtLeast(100f)
    val aspect = safeH / safeW

    return when (zoomMode) {
        ZoomMode.FIT_WIDTH -> (availableWidthDp * zoomScale).coerceAtLeast(180.dp)
        ZoomMode.FIT_PAGE -> {
            val widthFromHeight = availableHeightDp / aspect
            val fit = min(availableWidthDp.value, widthFromHeight.value).dp
            (fit * zoomScale).coerceAtLeast(160.dp)
        }
        ZoomMode.CUSTOM -> (availableWidthDp * zoomScale).coerceAtLeast(160.dp)
    }
}
