package com.example.freepdf.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.freepdf.engine.PdfBitmapRenderer
import com.example.freepdf.model.PdfBookmarkNode
import com.example.freepdf.model.PdfDocumentTab
import com.example.freepdf.model.SidebarTab
import java.io.File

@Composable
fun LeftNavigationSidebar(
    tab: PdfDocumentTab,
    sidebarTab: SidebarTab,
    nightInkMode: Boolean,
    bitmapRenderer: PdfBitmapRenderer,
    onSelectSidebarTab: (SidebarTab) -> Unit,
    onSelectPage: (Int) -> Unit,
    onAddBookmark: () -> Unit,
    onRemoveUserBookmark: (PdfBookmarkNode) -> Unit,
    onCloseSidebar: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .width(248.dp)
            .fillMaxHeight(),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Navigation",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                IconButton(
                    onClick = onCloseSidebar,
                    modifier = Modifier.testTag("close_sidebar_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close sidebar",
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            TabRow(
                selectedTabIndex = sidebarTab.ordinal,
                containerColor = MaterialTheme.colorScheme.surface
            ) {
                Tab(
                    selected = sidebarTab == SidebarTab.THUMBNAILS,
                    onClick = { onSelectSidebarTab(SidebarTab.THUMBNAILS) },
                    modifier = Modifier.testTag("sidebar_tab_thumbnails"),
                    text = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.GridView,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = stringResource(R.string.sidebar_thumbnails),
                                maxLines = 1
                            )
                        }
                    }
                )
                Tab(
                    selected = sidebarTab == SidebarTab.BOOKMARKS,
                    onClick = { onSelectSidebarTab(SidebarTab.BOOKMARKS) },
                    modifier = Modifier.testTag("sidebar_tab_bookmarks"),
                    text = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.BookmarkBorder,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = stringResource(R.string.sidebar_bookmarks),
                                maxLines = 1
                            )
                        }
                    }
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))

            when (sidebarTab) {
                SidebarTab.THUMBNAILS -> {
                    ThumbnailList(
                        tab = tab,
                        nightInkMode = nightInkMode,
                        bitmapRenderer = bitmapRenderer,
                        onSelectPage = onSelectPage
                    )
                }
                SidebarTab.BOOKMARKS -> {
                    BookmarksList(
                        tab = tab,
                        onSelectPage = onSelectPage,
                        onAddBookmark = onAddBookmark,
                        onRemoveUserBookmark = onRemoveUserBookmark
                    )
                }
            }
        }
    }
}

@Composable
private fun ThumbnailList(
    tab: PdfDocumentTab,
    nightInkMode: Boolean,
    bitmapRenderer: PdfBitmapRenderer,
    onSelectPage: (Int) -> Unit
) {
    val listState = rememberLazyListState()

    LaunchedEffect(tab.currentPage) {
        val visible = listState.layoutInfo.visibleItemsInfo.map { it.index }
        if (tab.currentPage !in visible) {
            listState.animateScrollToItem(tab.currentPage)
        }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .testTag("thumbnails_list"),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(tab.pageCount, key = { "${tab.id}_thumb_$it" }) { pageIndex ->
            val isSelected = pageIndex == tab.currentPage
            val pageSize = tab.effectiveSizeForPage(pageIndex)
            val ratio = (pageSize.widthPt / pageSize.heightPt).coerceIn(0.45f, 2.2f)
            val extraRot = tab.extraRotationForPage(pageIndex)

            var thumbBitmap by remember(tab.id, tab.workingFilePath, pageIndex, extraRot, nightInkMode) {
                mutableStateOf<Bitmap?>(null)
            }

            LaunchedEffect(tab.id, tab.workingFilePath, pageIndex, extraRot, nightInkMode) {
                thumbBitmap = bitmapRenderer.renderPage(
                    tabId = tab.id,
                    file = File(tab.workingFilePath),
                    pageIndex = pageIndex,
                    targetWidthPx = 220,
                    extraRotationCw = extraRot,
                    nightInk = nightInkMode
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                        else MaterialTheme.colorScheme.surfaceVariant
                    )
                    .border(
                        width = if (isSelected) 2.dp else 1.dp,
                        color = if (isSelected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                        shape = RoundedCornerShape(10.dp)
                    )
                    .clickable { onSelectPage(pageIndex) }
                    .padding(10.dp)
                    .testTag("thumbnail_item_$pageIndex"),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.75f)
                        .aspectRatio(ratio)
                        .clip(RoundedCornerShape(4.dp))
                        .background(MaterialTheme.colorScheme.surface),
                    contentAlignment = Alignment.Center
                ) {
                    val bmp = thumbBitmap
                    if (bmp != null && !bmp.isRecycled) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Page ${pageIndex + 1} thumbnail",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Text(
                            text = "${pageIndex + 1}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Page ${pageIndex + 1}",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isSelected) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                )
            }
        }
    }
}

@Composable
private fun BookmarksList(
    tab: PdfDocumentTab,
    onSelectPage: (Int) -> Unit,
    onAddBookmark: () -> Unit,
    onRemoveUserBookmark: (PdfBookmarkNode) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp)
        ) {
            OutlinedButton(
                onClick = onAddBookmark,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("sidebar_add_bookmark_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Bookmark Page ${tab.currentPage + 1}")
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))

        val allBookmarks = remember(tab.userBookmarks, tab.outline) {
            tab.userBookmarks + tab.outline
        }

        if (allBookmarks.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(20.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.BookmarkBorder,
                        contentDescription = null,
                        modifier = Modifier.size(32.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "No outline bookmarks in this PDF yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("bookmarks_list"),
                contentPadding = PaddingValues(vertical = 8.dp)
            ) {
                items(allBookmarks, key = { it.id }) { bm ->
                    val isCurrent = bm.pageIndex == tab.currentPage
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectPage(bm.pageIndex) }
                            .background(
                                if (isCurrent) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                                else MaterialTheme.colorScheme.surface
                            )
                            .padding(
                                start = (12 + (bm.level.coerceAtMost(4) * 12)).dp,
                                end = 8.dp,
                                top = 8.dp,
                                bottom = 8.dp
                            )
                            .testTag("bookmark_item_${bm.pageIndex}"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (bm.isUserAdded) Icons.Rounded.Bookmark else Icons.Outlined.BookmarkBorder,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = if (bm.isUserAdded) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = bm.title,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "p. ${bm.pageIndex + 1}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (bm.isUserAdded) {
                            IconButton(
                                onClick = { onRemoveUserBookmark(bm) },
                                modifier = Modifier.testTag("remove_bookmark_${bm.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = "Remove bookmark",
                                    modifier = Modifier.size(18.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
