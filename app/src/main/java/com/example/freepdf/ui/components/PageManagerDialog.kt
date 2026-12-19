package com.example.freepdf.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.freepdf.engine.PagePlanEntry
import com.example.freepdf.engine.PdfBitmapRenderer
import com.example.freepdf.engine.PdfEngine
import com.example.freepdf.model.PdfDocumentTab
import java.io.File
import java.util.UUID

private data class ManagedPageItem(
    val uid: String = UUID.randomUUID().toString(),
    val sourcePageIndex: Int,
    val extraRotationCw: Int = 0,
    val selected: Boolean = false
)

@Composable
fun PageManagerDialog(
    tab: PdfDocumentTab,
    nightInkMode: Boolean,
    bitmapRenderer: PdfBitmapRenderer,
    onApplyPlan: (List<PagePlanEntry>) -> Unit,
    onExtractSelected: (List<Int>) -> Unit,
    onDismiss: () -> Unit
) {
    var items by remember(tab.id, tab.workingFilePath, tab.pageCount) {
        mutableStateOf(
            (0 until tab.pageCount).map { idx ->
                ManagedPageItem(sourcePageIndex = idx)
            }
        )
    }
    var draggingUid by remember { mutableStateOf<String?>(null) }
    val itemRects = remember { mutableStateMapOf<String, Rect>() }
    val selectedSourceIndices = items.filter { it.selected }.map { it.sourcePageIndex }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("page_mgr_close_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Close page manager",
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Column {
                            Text(
                                text = "Page Manager",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "${items.size} page(s) · Long-press & drag or use arrows to reorder",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (selectedSourceIndices.isNotEmpty()) {
                            OutlinedButton(
                                onClick = { onExtractSelected(selectedSourceIndices) },
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("page_mgr_extract_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.FileUpload,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Extract (${selectedSourceIndices.size})")
                            }
                        }
                        Button(
                            onClick = {
                                val plan = items.map {
                                    PagePlanEntry(
                                        sourcePageIndex = it.sourcePageIndex,
                                        extraRotationCw = it.extraRotationCw
                                    )
                                }
                                onApplyPlan(plan)
                            },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("page_mgr_apply_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Apply")
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))

                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 156.dp),
                    contentPadding = PaddingValues(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    itemsIndexed(items, key = { _, it -> it.uid }) { idx, item ->
                        val totalRot = PdfEngine.normalizeRotation(
                            tab.extraRotationForPage(item.sourcePageIndex) + item.extraRotationCw
                        )
                        val isDragging = draggingUid == item.uid

                        PageManagerTile(
                            tabId = tab.id,
                            workingFilePath = tab.workingFilePath,
                            displayNumber = idx + 1,
                            sourcePageNumber = item.sourcePageIndex + 1,
                            rotationCw = totalRot,
                            selected = item.selected,
                            isDragging = isDragging,
                            canMoveEarlier = idx > 0,
                            canMoveLater = idx < items.lastIndex,
                            canDelete = items.size > 1,
                            nightInkMode = nightInkMode,
                            bitmapRenderer = bitmapRenderer,
                            onBoundsUpdated = { rect -> itemRects[item.uid] = rect },
                            onDragStart = { draggingUid = item.uid },
                            onDragDelta = { dragOffsetX, dragOffsetY ->
                                val myRect = itemRects[item.uid] ?: return@PageManagerTile
                                val probeX = myRect.center.x + dragOffsetX
                                val probeY = myRect.center.y + dragOffsetY
                                val targetEntry = itemRects.entries.firstOrNull { (k, r) ->
                                    k != item.uid && r.contains(androidx.compose.ui.geometry.Offset(probeX, probeY))
                                }
                                if (targetEntry != null) {
                                    val fromIdx = items.indexOfFirst { it.uid == item.uid }
                                    val toIdx = items.indexOfFirst { it.uid == targetEntry.key }
                                    if (fromIdx >= 0 && toIdx >= 0 && fromIdx != toIdx) {
                                        val mutable = items.toMutableList()
                                        val moved = mutable.removeAt(fromIdx)
                                        mutable.add(toIdx, moved)
                                        items = mutable
                                    }
                                }
                            },
                            onDragEnd = { draggingUid = null },
                            onToggleSelected = {
                                items = items.map {
                                    if (it.uid == item.uid) it.copy(selected = !it.selected) else it
                                }
                            },
                            onMoveEarlier = {
                                if (idx > 0) {
                                    val mutable = items.toMutableList()
                                    val moved = mutable.removeAt(idx)
                                    mutable.add(idx - 1, moved)
                                    items = mutable
                                }
                            },
                            onMoveLater = {
                                if (idx < items.lastIndex) {
                                    val mutable = items.toMutableList()
                                    val moved = mutable.removeAt(idx)
                                    mutable.add(idx + 1, moved)
                                    items = mutable
                                }
                            },
                            onRotateCw = {
                                items = items.map {
                                    if (it.uid == item.uid) {
                                        it.copy(extraRotationCw = PdfEngine.normalizeRotation(it.extraRotationCw + 90))
                                    } else it
                                }
                            },
                            onDuplicate = {
                                val mutable = items.toMutableList()
                                mutable.add(idx + 1, item.copy(uid = UUID.randomUUID().toString(), selected = false))
                                items = mutable
                            },
                            onDelete = {
                                if (items.size > 1) {
                                    items = items.filterNot { it.uid == item.uid }
                                    itemRects.remove(item.uid)
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PageManagerTile(
    tabId: String,
    workingFilePath: String,
    displayNumber: Int,
    sourcePageNumber: Int,
    rotationCw: Int,
    selected: Boolean,
    isDragging: Boolean,
    canMoveEarlier: Boolean,
    canMoveLater: Boolean,
    canDelete: Boolean,
    nightInkMode: Boolean,
    bitmapRenderer: PdfBitmapRenderer,
    onBoundsUpdated: (Rect) -> Unit,
    onDragStart: () -> Unit,
    onDragDelta: (Float, Float) -> Unit,
    onDragEnd: () -> Unit,
    onToggleSelected: () -> Unit,
    onMoveEarlier: () -> Unit,
    onMoveLater: () -> Unit,
    onRotateCw: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit
) {
    var thumbBitmap by remember(tabId, workingFilePath, sourcePageNumber, rotationCw, nightInkMode) {
        mutableStateOf<Bitmap?>(null)
    }
    var dragAccX by remember { mutableStateOf(0f) }
    var dragAccY by remember { mutableStateOf(0f) }

    LaunchedEffect(tabId, workingFilePath, sourcePageNumber, rotationCw, nightInkMode) {
        thumbBitmap = bitmapRenderer.renderPage(
            tabId = tabId,
            file = File(workingFilePath),
            pageIndex = sourcePageNumber - 1,
            targetWidthPx = 280,
            extraRotationCw = rotationCw,
            nightInk = nightInkMode
        )
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
        } else {
            MaterialTheme.colorScheme.surface
        },
        tonalElevation = if (isDragging) 6.dp else 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = if (isDragging || selected) 2.dp else 1.dp,
                color = if (isDragging || selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                shape = RoundedCornerShape(14.dp)
            )
            .onGloballyPositioned { coords ->
                onBoundsUpdated(coords.boundsInWindow())
            }
            .pointerInput(displayNumber) {
                detectDragGesturesAfterLongPress(
                    onDragStart = {
                        dragAccX = 0f
                        dragAccY = 0f
                        onDragStart()
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        dragAccX += dragAmount.x
                        dragAccY += dragAmount.y
                        onDragDelta(dragAccX, dragAccY)
                    },
                    onDragEnd = {
                        dragAccX = 0f
                        dragAccY = 0f
                        onDragEnd()
                    },
                    onDragCancel = {
                        dragAccX = 0f
                        dragAccY = 0f
                        onDragEnd()
                    }
                )
            }
    ) {
        Column(modifier = Modifier.padding(8.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.75f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color.White),
                contentAlignment = Alignment.Center
            ) {
                val bmp = thumbBitmap
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Page $displayNumber preview",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Text(
                        text = "$displayNumber",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.Gray
                    )
                }

                Checkbox(
                    checked = selected,
                    onCheckedChange = { onToggleSelected() },
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .minimumInteractiveComponentSize()
                        .testTag("page_mgr_select_$displayNumber")
                )

                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                ) {
                    Text(
                        text = if (displayNumber == sourcePageNumber) "#$displayNumber" else "#$displayNumber (p.$sourcePageNumber)",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onMoveEarlier,
                    enabled = canMoveEarlier,
                    modifier = Modifier.testTag("page_mgr_left_$displayNumber")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Move page earlier",
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(
                    onClick = onRotateCw,
                    modifier = Modifier.testTag("page_mgr_rotate_$displayNumber")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.RotateRight,
                        contentDescription = "Rotate page clockwise",
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(
                    onClick = onDuplicate,
                    modifier = Modifier.testTag("page_mgr_dup_$displayNumber")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ContentCopy,
                        contentDescription = "Duplicate page",
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(
                    onClick = onDelete,
                    enabled = canDelete,
                    modifier = Modifier.testTag("page_mgr_del_$displayNumber")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = "Delete page",
                        modifier = Modifier.size(18.dp),
                        tint = if (canDelete) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f)
                    )
                }
                IconButton(
                    onClick = onMoveLater,
                    enabled = canMoveLater,
                    modifier = Modifier.testTag("page_mgr_right_$displayNumber")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = "Move page later",
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}
