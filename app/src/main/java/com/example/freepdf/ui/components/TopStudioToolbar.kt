package com.example.freepdf.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.outlined.Approval
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.BrandingWatermark
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Crop
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Draw
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.FindReplace
import androidx.compose.material.icons.outlined.FormatColorFill
import androidx.compose.material.icons.outlined.FormatUnderlined
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.NoteAdd
import androidx.compose.material.icons.outlined.PhotoSizeSelectLarge
import androidx.compose.material.icons.outlined.RadioButtonChecked
import androidx.compose.material.icons.outlined.Rectangle
import androidx.compose.material.icons.outlined.StickyNote2
import androidx.compose.material.icons.outlined.StrikethroughS
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.TextSnippet
import androidx.compose.material.icons.outlined.ViewHeadline
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDropDownCircle
import androidx.compose.material.icons.rounded.BorderColor
import androidx.compose.material.icons.rounded.CallMerge
import androidx.compose.material.icons.rounded.CallSplit
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Collections
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.FitScreen
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.HorizontalRule
import androidx.compose.material.icons.rounded.InvertColors
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.LayersClear
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MenuOpen
import androidx.compose.material.icons.rounded.NearMe
import androidx.compose.material.icons.rounded.NorthEast
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Title
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material.icons.rounded.ViewCarousel
import androidx.compose.material.icons.rounded.WidthFull
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.CompareArrows
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SaveAs
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material.icons.rounded.ZoomOut
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.freepdf.model.AnnotationTool
import com.example.freepdf.model.PdfDocumentTab
import com.example.freepdf.model.ScrollMode
import com.example.freepdf.model.ThemeMode
import com.example.freepdf.model.ToolWorkspaceTab
import com.example.freepdf.model.ZoomMode
import com.example.freepdf.ui.WorkspaceUiState
import kotlin.math.roundToInt

@Composable
fun TopStudioToolbar(
    state: WorkspaceUiState,
    isCompact: Boolean,
    onOpenPdfClick: () -> Unit,
    onSaveOriginal: () -> Unit = {},
    onSaveToDownloads: () -> Unit = {},
    onSharePdf: () -> Unit = {},
    onSavePdfClick: () -> Unit,
    onSelectTab: (String) -> Unit,
    onCloseTab: (String) -> Unit,
    onToggleSidebar: () -> Unit,
    onToggleProperties: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onToggleSearch: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onPrevMatch: () -> Unit,
    onNextMatch: () -> Unit,
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
    onResetZoom: () -> Unit,
    onToggleFitMode: () -> Unit,
    onToggleScrollMode: () -> Unit,
    onRotateCw: () -> Unit,
    onToggleTextSelect: () -> Unit,
    onAddBookmark: () -> Unit,
    onCycleTheme: () -> Unit,
    onToggleNightInk: () -> Unit,
    onOpenShortcuts: () -> Unit,
    onOpenRoadmap: () -> Unit,
    onSelectToolWorkspaceTab: (ToolWorkspaceTab) -> Unit,
    onSelectAnnotationTool: (AnnotationTool) -> Unit,
    onSelectColor: (Long) -> Unit,
    onCycleStrokeWidth: () -> Unit,
    onOpenStampPicker: () -> Unit,
    onPickImageToInsert: () -> Unit,
    onOpenSignatureDialog: () -> Unit,
    onToggleFlattenForms: () -> Unit,
    onInsertBlankPage: () -> Unit,
    onDeleteCurrentPage: () -> Unit,
    onReplaceCurrentPage: () -> Unit,
    onOpenCropDialog: () -> Unit,
    onOpenHeaderFooterDialog: () -> Unit,
    onOpenWatermarkDialog: () -> Unit,
    onOpenBackgroundDialog: () -> Unit,
    onOpenPageManager: () -> Unit,
    onOpenMergeDialog: () -> Unit,
    onOpenSplitDialog: () -> Unit,
    onOpenCompressDialog: () -> Unit,
    onDuplicateCurrentPage: () -> Unit,
    onExtractCurrentPage: () -> Unit,
    onOpenCameraScan: () -> Unit,
    onImagesToPdf: () -> Unit,
    onDocToPdf: () -> Unit,
    onPdfToImages: () -> Unit,
    onPdfToText: () -> Unit,
    onPdfToOffice: () -> Unit,
    onApplyRedactions: () -> Unit,
    onOpenProtectDialog: () -> Unit,
    onOpenUnlockActiveTabDialog: () -> Unit,
    onOpenSanitizeDialog: () -> Unit,
    onOpenOcrDialog: () -> Unit,
    onOpenCompareDialog: () -> Unit,
    onOpenDigitalSignDialog: () -> Unit,
    onToggleAiSidebar: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeTab = state.activeTab

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
        ) {
            // Row 1: Brand Bar + Acrobat Tool Workspace Tabs (View / Annotate / Forms)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(MaterialTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "P",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (!isCompact) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Lock,
                                    contentDescription = null,
                                    modifier = Modifier.size(12.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = stringResource(R.string.privacy_badge),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Surface(
                        onClick = onOpenRoadmap,
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("phase_roadmap_chip")
                    ) {
                        Text(
                            text = "Phase 5",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                    if (!isCompact) {
                        IconButton(
                            onClick = onOpenShortcuts,
                            modifier = Modifier.testTag("shortcuts_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Keyboard,
                                contentDescription = "Keyboard shortcuts",
                                modifier = Modifier.size(20.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(
                        onClick = onCycleTheme,
                        modifier = Modifier.testTag("theme_mode_button")
                    ) {
                        val icon = when (state.themeMode) {
                            ThemeMode.DARK -> Icons.Outlined.DarkMode
                            ThemeMode.LIGHT, ThemeMode.SYSTEM -> Icons.Outlined.LightMode
                        }
                        Icon(
                            imageVector = icon,
                            contentDescription = stringResource(R.string.action_dark_mode),
                            modifier = Modifier.size(20.dp),
                            tint = if (state.themeMode == ThemeMode.DARK) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }
            }

            // Row 2: Document Tabs Strip
            if (state.tabs.isNotEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                DocumentTabStrip(
                    tabs = state.tabs,
                    activeTabId = state.activeTabId,
                    onSelectTab = onSelectTab,
                    onCloseTab = onCloseTab,
                    onNewTabClick = onOpenPdfClick
                )
            }

            // Row 3: Tool Category Switcher + Primary Quick Actions
            if (activeTab != null) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        WorkspaceCategoryPill(
                            label = "View",
                            selected = state.activeToolTab == ToolWorkspaceTab.VIEW,
                            testTag = "tool_tab_view",
                            onClick = { onSelectToolWorkspaceTab(ToolWorkspaceTab.VIEW) }
                        )
                        WorkspaceCategoryPill(
                            label = "Annotate",
                            selected = state.activeToolTab == ToolWorkspaceTab.ANNOTATE,
                            testTag = "tool_tab_annotate",
                            onClick = { onSelectToolWorkspaceTab(ToolWorkspaceTab.ANNOTATE) }
                        )
                        WorkspaceCategoryPill(
                            label = "Edit",
                            selected = state.activeToolTab == ToolWorkspaceTab.EDIT,
                            testTag = "tool_tab_edit",
                            onClick = { onSelectToolWorkspaceTab(ToolWorkspaceTab.EDIT) }
                        )
                        WorkspaceCategoryPill(
                            label = "Organize",
                            selected = state.activeToolTab == ToolWorkspaceTab.ORGANIZE,
                            testTag = "tool_tab_organize",
                            onClick = { onSelectToolWorkspaceTab(ToolWorkspaceTab.ORGANIZE) }
                        )
                        WorkspaceCategoryPill(
                            label = "Convert",
                            selected = state.activeToolTab == ToolWorkspaceTab.CONVERT,
                            testTag = "tool_tab_convert",
                            onClick = { onSelectToolWorkspaceTab(ToolWorkspaceTab.CONVERT) }
                        )
                        WorkspaceCategoryPill(
                            label = "Forms",
                            selected = state.activeToolTab == ToolWorkspaceTab.FORMS,
                            testTag = "tool_tab_forms",
                            onClick = { onSelectToolWorkspaceTab(ToolWorkspaceTab.FORMS) }
                        )
                        WorkspaceCategoryPill(
                            label = "Protect",
                            selected = state.activeToolTab == ToolWorkspaceTab.PROTECT,
                            testTag = "tool_tab_protect",
                            onClick = { onSelectToolWorkspaceTab(ToolWorkspaceTab.PROTECT) }
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ToolbarIconButton(
                            icon = Icons.AutoMirrored.Rounded.Undo,
                            contentDescription = stringResource(R.string.action_undo),
                            enabled = activeTab.canUndo,
                            testTag = "undo_button",
                            onClick = onUndo
                        )
                        ToolbarIconButton(
                            icon = Icons.AutoMirrored.Rounded.Redo,
                            contentDescription = stringResource(R.string.action_redo),
                            enabled = activeTab.canRedo,
                            testTag = "redo_button",
                            onClick = onRedo
                        )
                        var showSaveMenu by remember { mutableStateOf(false) }
                        Box {
                            ToolbarIconButton(
                                icon = Icons.Rounded.Download,
                                contentDescription = stringResource(R.string.action_save_pdf),
                                testTag = "save_pdf_button",
                                onClick = { showSaveMenu = true }
                            )
                            DropdownMenu(
                                expanded = showSaveMenu,
                                onDismissRequest = { showSaveMenu = false },
                                modifier = Modifier.testTag("save_export_menu")
                            ) {
                                if (activeTab.hasPersistableWriteAccess && activeTab.sourceUriString != null) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.action_save_original)) },
                                        leadingIcon = {
                                            Icon(Icons.Rounded.Download, contentDescription = null)
                                        },
                                        onClick = {
                                            showSaveMenu = false
                                            onSaveOriginal()
                                        },
                                        modifier = Modifier.testTag("save_menu_overwrite")
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.action_save_downloads)) },
                                    leadingIcon = {
                                        Icon(Icons.Rounded.Download, contentDescription = null)
                                    },
                                    onClick = {
                                        showSaveMenu = false
                                        onSaveToDownloads()
                                    },
                                    modifier = Modifier.testTag("save_menu_downloads")
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.action_share_pdf)) },
                                    leadingIcon = {
                                        Icon(Icons.Rounded.Share, contentDescription = null)
                                    },
                                    onClick = {
                                        showSaveMenu = false
                                        onSharePdf()
                                    },
                                    modifier = Modifier.testTag("save_menu_share")
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.action_export_as)) },
                                    leadingIcon = {
                                        Icon(Icons.Rounded.SaveAs, contentDescription = null)
                                    },
                                    onClick = {
                                        showSaveMenu = false
                                        onSavePdfClick()
                                    },
                                    modifier = Modifier.testTag("save_menu_export_as")
                                )
                            }
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))

                // Row 4: Contextual Tool Strip for active category
                when (state.activeToolTab) {
                    ToolWorkspaceTab.VIEW -> ViewToolStrip(
                        state = state,
                        activeTab = activeTab,
                        onToggleSidebar = onToggleSidebar,
                        onOpenPdfClick = onOpenPdfClick,
                        onToggleSearch = onToggleSearch,
                        onToggleTextSelect = onToggleTextSelect,
                        onAddBookmark = onAddBookmark,
                        onZoomOut = onZoomOut,
                        onResetZoom = onResetZoom,
                        onZoomIn = onZoomIn,
                        onToggleFitMode = onToggleFitMode,
                        onRotateCw = onRotateCw,
                        onToggleScrollMode = onToggleScrollMode,
                        onToggleNightInk = onToggleNightInk,
                        onToggleProperties = onToggleProperties
                    )
                    ToolWorkspaceTab.ANNOTATE -> AnnotateToolStrip(
                        state = state,
                        onSelectTool = onSelectAnnotationTool,
                        onSelectColor = onSelectColor,
                        onCycleStrokeWidth = onCycleStrokeWidth,
                        onOpenStampPicker = onOpenStampPicker,
                        onPickImageToInsert = onPickImageToInsert,
                        onOpenSignatureDialog = onOpenSignatureDialog
                    )
                    ToolWorkspaceTab.EDIT -> EditToolStrip(
                        state = state,
                        activeTab = activeTab,
                        onSelectTool = onSelectAnnotationTool,
                        onPickImageToInsert = onPickImageToInsert,
                        onInsertBlankPage = onInsertBlankPage,
                        onDeleteCurrentPage = onDeleteCurrentPage,
                        onReplaceCurrentPage = onReplaceCurrentPage,
                        onOpenCropDialog = onOpenCropDialog,
                        onOpenHeaderFooterDialog = onOpenHeaderFooterDialog,
                        onOpenWatermarkDialog = onOpenWatermarkDialog,
                        onOpenBackgroundDialog = onOpenBackgroundDialog
                    )
                    ToolWorkspaceTab.ORGANIZE -> OrganizeToolStrip(
                        onOpenPageManager = onOpenPageManager,
                        onOpenMergeDialog = onOpenMergeDialog,
                        onOpenSplitDialog = onOpenSplitDialog,
                        onOpenCompressDialog = onOpenCompressDialog,
                        onDuplicateCurrentPage = onDuplicateCurrentPage,
                        onExtractCurrentPage = onExtractCurrentPage
                    )
                    ToolWorkspaceTab.CONVERT -> ConvertToolStrip(
                        onOpenCameraScan = onOpenCameraScan,
                        onImagesToPdf = onImagesToPdf,
                        onDocToPdf = onDocToPdf,
                        onPdfToImages = onPdfToImages,
                        onPdfToText = onPdfToText,
                        onPdfToOffice = onPdfToOffice
                    )
                    ToolWorkspaceTab.FORMS -> FormsToolStrip(
                        state = state,
                        activeTab = activeTab,
                        onSelectTool = onSelectAnnotationTool,
                        onToggleFlattenForms = onToggleFlattenForms
                    )
                    ToolWorkspaceTab.PROTECT -> ProtectToolStrip(
                        state = state,
                        activeTab = activeTab,
                        onSelectTool = onSelectAnnotationTool,
                        onApplyRedactions = onApplyRedactions,
                        onOpenProtectDialog = onOpenProtectDialog,
                        onOpenUnlockActiveTabDialog = onOpenUnlockActiveTabDialog,
                        onOpenSanitizeDialog = onOpenSanitizeDialog,
                        onOpenOcrDialog = onOpenOcrDialog,
                        onOpenCompareDialog = onOpenCompareDialog,
                        onOpenDigitalSignDialog = onOpenDigitalSignDialog,
                        onToggleAiSidebar = onToggleAiSidebar
                    )
                }
            }

            // Row 5: Expandable Search Bar
            AnimatedVisibility(visible = state.searchBarOpen && activeTab != null) {
                SearchBarRow(
                    query = state.searchQuery,
                    isSearching = state.isSearching,
                    matchCount = state.searchMatches.size,
                    activeIndex = state.activeMatchIndex,
                    onQueryChange = onSearchQueryChange,
                    onPrevMatch = onPrevMatch,
                    onNextMatch = onNextMatch,
                    onClose = onToggleSearch
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
        }
    }
}

@Composable
private fun WorkspaceCategoryPill(
    label: String,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .border(
                width = 1.dp,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                shape = RoundedCornerShape(10.dp)
            )
            .testTag(testTag)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun ViewToolStrip(
    state: WorkspaceUiState,
    activeTab: PdfDocumentTab,
    onToggleSidebar: () -> Unit,
    onOpenPdfClick: () -> Unit,
    onToggleSearch: () -> Unit,
    onToggleTextSelect: () -> Unit,
    onAddBookmark: () -> Unit,
    onZoomOut: () -> Unit,
    onResetZoom: () -> Unit,
    onZoomIn: () -> Unit,
    onToggleFitMode: () -> Unit,
    onRotateCw: () -> Unit,
    onToggleScrollMode: () -> Unit,
    onToggleNightInk: () -> Unit,
    onToggleProperties: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 6.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        ToolbarIconButton(
            icon = Icons.Rounded.MenuOpen,
            contentDescription = stringResource(R.string.action_toggle_sidebar),
            active = state.sidebarOpen,
            testTag = "toggle_sidebar_button",
            onClick = onToggleSidebar
        )
        ToolbarIconButton(
            icon = Icons.Rounded.FolderOpen,
            contentDescription = stringResource(R.string.action_open_pdf),
            testTag = "open_pdf_toolbar_button",
            onClick = onOpenPdfClick
        )
        ToolbarDivider()
        ToolbarIconButton(
            icon = Icons.Rounded.Search,
            contentDescription = stringResource(R.string.action_search),
            active = state.searchBarOpen,
            testTag = "search_toggle_button",
            onClick = onToggleSearch
        )
        ToolbarIconButton(
            icon = Icons.Rounded.TextFields,
            contentDescription = "Select text to copy",
            active = state.textSelectMode,
            testTag = "text_select_toggle_button",
            onClick = onToggleTextSelect
        )
        ToolbarIconButton(
            icon = Icons.Outlined.BookmarkAdd,
            contentDescription = stringResource(R.string.action_add_bookmark),
            testTag = "add_bookmark_button",
            onClick = onAddBookmark
        )
        ToolbarDivider()
        ToolbarIconButton(
            icon = Icons.Rounded.ZoomOut,
            contentDescription = stringResource(R.string.action_zoom_out),
            testTag = "zoom_out_button",
            onClick = onZoomOut
        )
        Surface(
            onClick = onResetZoom,
            shape = RoundedCornerShape(8.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("zoom_reset_pill")
        ) {
            val zoomLabel = when (activeTab.zoomMode) {
                ZoomMode.FIT_WIDTH -> "Fit W"
                ZoomMode.FIT_PAGE -> "Fit P"
                ZoomMode.CUSTOM -> "${(activeTab.zoomScale * 100).roundToInt()}%"
            }
            Text(
                text = zoomLabel,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
            )
        }
        ToolbarIconButton(
            icon = Icons.Rounded.ZoomIn,
            contentDescription = stringResource(R.string.action_zoom_in),
            testTag = "zoom_in_button",
            onClick = onZoomIn
        )
        ToolbarIconButton(
            icon = if (activeTab.zoomMode == ZoomMode.FIT_PAGE) Icons.Rounded.WidthFull else Icons.Rounded.FitScreen,
            contentDescription = if (activeTab.zoomMode == ZoomMode.FIT_PAGE) {
                stringResource(R.string.action_fit_width)
            } else {
                stringResource(R.string.action_fit_page)
            },
            active = activeTab.zoomMode != ZoomMode.CUSTOM,
            testTag = "fit_mode_button",
            onClick = onToggleFitMode
        )
        ToolbarDivider()
        ToolbarIconButton(
            icon = Icons.Rounded.RotateRight,
            contentDescription = stringResource(R.string.action_rotate_cw),
            testTag = "rotate_cw_button",
            onClick = onRotateCw
        )
        ToolbarIconButton(
            icon = if (activeTab.scrollMode == ScrollMode.CONTINUOUS) Icons.Rounded.ViewAgenda else Icons.Rounded.ViewCarousel,
            contentDescription = if (activeTab.scrollMode == ScrollMode.CONTINUOUS) {
                stringResource(R.string.action_scroll_single)
            } else {
                stringResource(R.string.action_scroll_continuous)
            },
            active = activeTab.scrollMode == ScrollMode.SINGLE_PAGE,
            testTag = "scroll_mode_button",
            onClick = onToggleScrollMode
        )
        ToolbarIconButton(
            icon = Icons.Rounded.InvertColors,
            contentDescription = stringResource(R.string.action_night_ink),
            active = state.nightInkMode,
            testTag = "night_ink_button",
            onClick = onToggleNightInk
        )
        ToolbarIconButton(
            icon = Icons.Outlined.Info,
            contentDescription = stringResource(R.string.action_toggle_properties),
            active = state.propertiesOpen,
            testTag = "properties_toggle_button",
            onClick = onToggleProperties
        )
    }
}

@Composable
private fun AnnotateToolStrip(
    state: WorkspaceUiState,
    onSelectTool: (AnnotationTool) -> Unit,
    onSelectColor: (Long) -> Unit,
    onCycleStrokeWidth: () -> Unit,
    onOpenStampPicker: () -> Unit,
    onPickImageToInsert: () -> Unit,
    onOpenSignatureDialog: () -> Unit
) {
    val swatches = listOf(0xFFFACC15L, 0xFFE11D48L, 0xFF2563EBL, 0xFF16A34AL, 0xFF0F172AL)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 6.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        ToolbarIconButton(
            icon = Icons.Rounded.NearMe,
            contentDescription = "Select / Pan",
            active = state.activeTool == AnnotationTool.NONE,
            testTag = "tool_pointer",
            onClick = { onSelectTool(AnnotationTool.NONE) }
        )
        ToolbarIconButton(
            icon = Icons.Rounded.BorderColor,
            contentDescription = "Highlight",
            active = state.activeTool == AnnotationTool.HIGHLIGHT,
            testTag = "tool_highlight",
            onClick = { onSelectTool(AnnotationTool.HIGHLIGHT) }
        )
        ToolbarIconButton(
            icon = Icons.Outlined.FormatUnderlined,
            contentDescription = "Underline",
            active = state.activeTool == AnnotationTool.UNDERLINE,
            testTag = "tool_underline",
            onClick = { onSelectTool(AnnotationTool.UNDERLINE) }
        )
        ToolbarIconButton(
            icon = Icons.Outlined.StrikethroughS,
            contentDescription = "Strikethrough",
            active = state.activeTool == AnnotationTool.STRIKETHROUGH,
            testTag = "tool_strikethrough",
            onClick = { onSelectTool(AnnotationTool.STRIKETHROUGH) }
        )
        ToolbarDivider()
        ToolbarIconButton(
            icon = Icons.Outlined.Draw,
            contentDescription = "Freehand ink",
            active = state.activeTool == AnnotationTool.INK,
            testTag = "tool_ink",
            onClick = { onSelectTool(AnnotationTool.INK) }
        )
        ToolbarIconButton(
            icon = Icons.Outlined.Rectangle,
            contentDescription = "Rectangle",
            active = state.activeTool == AnnotationTool.RECTANGLE,
            testTag = "tool_rect",
            onClick = { onSelectTool(AnnotationTool.RECTANGLE) }
        )
        ToolbarIconButton(
            icon = Icons.Outlined.Circle,
            contentDescription = "Ellipse",
            active = state.activeTool == AnnotationTool.ELLIPSE,
            testTag = "tool_ellipse",
            onClick = { onSelectTool(AnnotationTool.ELLIPSE) }
        )
        ToolbarIconButton(
            icon = Icons.Rounded.HorizontalRule,
            contentDescription = "Line",
            active = state.activeTool == AnnotationTool.LINE,
            testTag = "tool_line",
            onClick = { onSelectTool(AnnotationTool.LINE) }
        )
        ToolbarIconButton(
            icon = Icons.Rounded.NorthEast,
            contentDescription = "Arrow",
            active = state.activeTool == AnnotationTool.ARROW,
            testTag = "tool_arrow",
            onClick = { onSelectTool(AnnotationTool.ARROW) }
        )
        ToolbarDivider()
        ToolbarIconButton(
            icon = Icons.Rounded.Title,
            contentDescription = "Text Box",
            active = state.activeTool == AnnotationTool.TEXT_BOX,
            testTag = "tool_textbox",
            onClick = { onSelectTool(AnnotationTool.TEXT_BOX) }
        )
        ToolbarIconButton(
            icon = Icons.Outlined.StickyNote2,
            contentDescription = "Sticky Note",
            active = state.activeTool == AnnotationTool.STICKY_NOTE,
            testTag = "tool_sticky_note",
            onClick = { onSelectTool(AnnotationTool.STICKY_NOTE) }
        )
        ToolbarIconButton(
            icon = Icons.Outlined.Approval,
            contentDescription = "Stamp",
            active = state.activeTool == AnnotationTool.STAMP,
            testTag = "tool_stamp",
            onClick = onOpenStampPicker
        )
        ToolbarIconButton(
            icon = Icons.Outlined.Image,
            contentDescription = "Insert Image",
            active = state.activeTool == AnnotationTool.IMAGE,
            testTag = "tool_image",
            onClick = onPickImageToInsert
        )
        ToolbarIconButton(
            icon = Icons.Rounded.EditNote,
            contentDescription = "Local E-Signature",
            active = state.activeTool == AnnotationTool.SIGNATURE,
            testTag = "tool_signature",
            onClick = onOpenSignatureDialog
        )
        ToolbarDivider()

        // Color swatches
        swatches.forEach { argb ->
            val selected = state.activeColorArgb == argb
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clickable { onSelectColor(argb) }
                    .padding(6.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(Color(argb))
                        .border(
                            width = if (selected) 2.5.dp else 1.dp,
                            color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline,
                            shape = CircleShape
                        )
                )
            }
        }

        Surface(
            onClick = onCycleStrokeWidth,
            shape = RoundedCornerShape(8.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("stroke_width_pill")
        ) {
            Text(
                text = "${state.activeStrokeWidthPt}pt",
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
            )
        }
    }
}

@Composable
private fun FormsToolStrip(
    state: WorkspaceUiState,
    activeTab: PdfDocumentTab,
    onSelectTool: (AnnotationTool) -> Unit,
    onToggleFlattenForms: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        FormToolChip(
            icon = Icons.Rounded.TouchApp,
            label = "Fill Fields",
            selected = state.activeTool == AnnotationTool.NONE,
            testTag = "form_fill_mode_chip",
            onClick = { onSelectTool(AnnotationTool.NONE) }
        )
        FormToolChip(
            icon = Icons.Outlined.TextFields,
            label = "+ Text",
            selected = state.activeTool == AnnotationTool.FORM_TEXT,
            testTag = "form_add_text_chip",
            onClick = { onSelectTool(AnnotationTool.FORM_TEXT) }
        )
        FormToolChip(
            icon = Icons.Outlined.CheckBox,
            label = "+ Checkbox",
            selected = state.activeTool == AnnotationTool.FORM_CHECKBOX,
            testTag = "form_add_checkbox_chip",
            onClick = { onSelectTool(AnnotationTool.FORM_CHECKBOX) }
        )
        FormToolChip(
            icon = Icons.Outlined.RadioButtonChecked,
            label = "+ Radio",
            selected = state.activeTool == AnnotationTool.FORM_RADIO,
            testTag = "form_add_radio_chip",
            onClick = { onSelectTool(AnnotationTool.FORM_RADIO) }
        )
        FormToolChip(
            icon = Icons.Rounded.ArrowDropDownCircle,
            label = "+ Dropdown",
            selected = state.activeTool == AnnotationTool.FORM_DROPDOWN,
            testTag = "form_add_dropdown_chip",
            onClick = { onSelectTool(AnnotationTool.FORM_DROPDOWN) }
        )
        ToolbarDivider()
        FormToolChip(
            icon = Icons.Rounded.LayersClear,
            label = if (activeTab.flattenFormsOnExport) "Flatten: ON" else "Flatten: OFF",
            selected = activeTab.flattenFormsOnExport,
            testTag = "form_flatten_toggle_chip",
            onClick = onToggleFlattenForms
        )
    }
}

@Composable
private fun EditToolStrip(
    state: WorkspaceUiState,
    activeTab: PdfDocumentTab,
    onSelectTool: (AnnotationTool) -> Unit,
    onPickImageToInsert: () -> Unit,
    onInsertBlankPage: () -> Unit,
    onDeleteCurrentPage: () -> Unit,
    onReplaceCurrentPage: () -> Unit,
    onOpenCropDialog: () -> Unit,
    onOpenHeaderFooterDialog: () -> Unit,
    onOpenWatermarkDialog: () -> Unit,
    onOpenBackgroundDialog: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        FormToolChip(
            icon = Icons.Rounded.NearMe,
            label = "Interact",
            selected = state.activeTool == AnnotationTool.NONE,
            testTag = "edit_tool_pointer",
            onClick = { onSelectTool(AnnotationTool.NONE) }
        )
        FormToolChip(
            icon = Icons.Outlined.Image,
            label = stringResource(R.string.action_add_image),
            selected = state.activeTool == AnnotationTool.IMAGE,
            testTag = "edit_tool_add_image",
            onClick = onPickImageToInsert
        )
        FormToolChip(
            icon = Icons.Outlined.Edit,
            label = "Edit Text",
            selected = state.activeTool == AnnotationTool.EDIT_TEXT,
            testTag = "edit_tool_edit_text",
            onClick = { onSelectTool(AnnotationTool.EDIT_TEXT) }
        )
        FormToolChip(
            icon = Icons.Rounded.Title,
            label = "Add Text",
            selected = state.activeTool == AnnotationTool.ADD_TEXT,
            testTag = "edit_tool_add_text",
            onClick = { onSelectTool(AnnotationTool.ADD_TEXT) }
        )
        FormToolChip(
            icon = Icons.Outlined.PhotoSizeSelectLarge,
            label = "Edit Image",
            selected = state.activeTool == AnnotationTool.EDIT_IMAGE,
            testTag = "edit_tool_edit_image",
            onClick = { onSelectTool(AnnotationTool.EDIT_IMAGE) }
        )
        FormToolChip(
            icon = Icons.Rounded.Link,
            label = "Add Link",
            selected = state.activeTool == AnnotationTool.ADD_LINK,
            testTag = "edit_tool_add_link",
            onClick = { onSelectTool(AnnotationTool.ADD_LINK) }
        )
        ToolbarDivider()
        FormToolChip(
            icon = Icons.Outlined.NoteAdd,
            label = "+ Page",
            selected = false,
            testTag = "edit_insert_page",
            onClick = onInsertBlankPage
        )
        FormToolChip(
            icon = Icons.Outlined.DeleteSweep,
            label = "Del Page",
            selected = false,
            enabled = activeTab.pageCount > 1,
            testTag = "edit_delete_page",
            onClick = onDeleteCurrentPage
        )
        FormToolChip(
            icon = Icons.Outlined.FindReplace,
            label = "Replace",
            selected = false,
            testTag = "edit_replace_page",
            onClick = onReplaceCurrentPage
        )
        FormToolChip(
            icon = Icons.Outlined.Crop,
            label = "Crop",
            selected = false,
            testTag = "edit_crop_pages",
            onClick = onOpenCropDialog
        )
        ToolbarDivider()
        FormToolChip(
            icon = Icons.Outlined.ViewHeadline,
            label = "Header / Bates",
            selected = activeTab.headerFooter.hasAnyContent,
            testTag = "edit_header_footer",
            onClick = onOpenHeaderFooterDialog
        )
        FormToolChip(
            icon = Icons.Outlined.BrandingWatermark,
            label = "Watermark",
            selected = activeTab.watermark.enabled,
            testTag = "edit_watermark",
            onClick = onOpenWatermarkDialog
        )
        FormToolChip(
            icon = Icons.Outlined.FormatColorFill,
            label = "Background",
            selected = activeTab.background.enabled,
            testTag = "edit_background",
            onClick = onOpenBackgroundDialog
        )
    }
}

@Composable
private fun OrganizeToolStrip(
    onOpenPageManager: () -> Unit,
    onOpenMergeDialog: () -> Unit,
    onOpenSplitDialog: () -> Unit,
    onOpenCompressDialog: () -> Unit,
    onDuplicateCurrentPage: () -> Unit,
    onExtractCurrentPage: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        FormToolChip(
            icon = Icons.Rounded.GridView,
            label = "Page Manager",
            selected = false,
            testTag = "org_page_manager",
            onClick = onOpenPageManager
        )
        FormToolChip(
            icon = Icons.Rounded.CallMerge,
            label = "Merge PDFs",
            selected = false,
            testTag = "org_merge",
            onClick = onOpenMergeDialog
        )
        FormToolChip(
            icon = Icons.Rounded.CallSplit,
            label = "Split PDF",
            selected = false,
            testTag = "org_split",
            onClick = onOpenSplitDialog
        )
        FormToolChip(
            icon = Icons.Rounded.Compress,
            label = "Compress",
            selected = false,
            testTag = "org_compress",
            onClick = onOpenCompressDialog
        )
        ToolbarDivider()
        FormToolChip(
            icon = Icons.Outlined.ContentCopy,
            label = "Duplicate Page",
            selected = false,
            testTag = "org_duplicate_page",
            onClick = onDuplicateCurrentPage
        )
        FormToolChip(
            icon = Icons.Outlined.FileUpload,
            label = "Extract Page",
            selected = false,
            testTag = "org_extract_page",
            onClick = onExtractCurrentPage
        )
    }
}

@Composable
private fun ConvertToolStrip(
    onOpenCameraScan: () -> Unit,
    onImagesToPdf: () -> Unit,
    onDocToPdf: () -> Unit,
    onPdfToImages: () -> Unit,
    onPdfToText: () -> Unit,
    onPdfToOffice: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        FormToolChip(
            icon = Icons.Rounded.CameraAlt,
            label = "Scan to PDF",
            selected = false,
            testTag = "conv_scan_pdf",
            onClick = onOpenCameraScan
        )
        FormToolChip(
            icon = Icons.Rounded.Collections,
            label = "Images → PDF",
            selected = false,
            testTag = "conv_images_to_pdf",
            onClick = onImagesToPdf
        )
        FormToolChip(
            icon = Icons.Outlined.Description,
            label = "Doc / HTML → PDF",
            selected = false,
            testTag = "conv_doc_to_pdf",
            onClick = onDocToPdf
        )
        ToolbarDivider()
        FormToolChip(
            icon = Icons.Outlined.Image,
            label = "PDF → Images",
            selected = false,
            testTag = "conv_pdf_to_images",
            onClick = onPdfToImages
        )
        FormToolChip(
            icon = Icons.Outlined.TextSnippet,
            label = "PDF → Text",
            selected = false,
            testTag = "conv_pdf_to_text",
            onClick = onPdfToText
        )
        FormToolChip(
            icon = Icons.Rounded.TableChart,
            label = "PDF → Word/XLS/PPT",
            selected = false,
            testTag = "conv_pdf_to_office",
            onClick = onPdfToOffice
        )
    }
}

@Composable
private fun ProtectToolStrip(
    state: WorkspaceUiState,
    activeTab: PdfDocumentTab,
    onSelectTool: (AnnotationTool) -> Unit,
    onApplyRedactions: () -> Unit,
    onOpenProtectDialog: () -> Unit,
    onOpenUnlockActiveTabDialog: () -> Unit,
    onOpenSanitizeDialog: () -> Unit,
    onOpenOcrDialog: () -> Unit,
    onOpenCompareDialog: () -> Unit,
    onOpenDigitalSignDialog: () -> Unit,
    onToggleAiSidebar: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        FormToolChip(
            icon = Icons.Rounded.NearMe,
            label = "Pointer",
            selected = state.activeTool == AnnotationTool.NONE,
            testTag = "protect_tool_pointer",
            onClick = { onSelectTool(AnnotationTool.NONE) }
        )
        FormToolChip(
            icon = Icons.Rounded.Block,
            label = "Mark Redact",
            selected = state.activeTool == AnnotationTool.REDACT,
            testTag = "tool_redact",
            onClick = { onSelectTool(AnnotationTool.REDACT) }
        )
        FormToolChip(
            icon = Icons.Rounded.Check,
            label = if (activeTab.redactionMarks.isNotEmpty()) {
                "Apply Redact (${activeTab.redactionMarks.size})"
            } else {
                "Apply Redact"
            },
            selected = false,
            enabled = activeTab.redactionMarks.isNotEmpty(),
            testTag = "protect_apply_redactions",
            onClick = onApplyRedactions
        )
        ToolbarDivider()
        FormToolChip(
            icon = Icons.Rounded.Lock,
            label = "Protect (AES)",
            selected = false,
            testTag = "protect_encrypt",
            onClick = onOpenProtectDialog
        )
        FormToolChip(
            icon = Icons.Outlined.LockOpen,
            label = "Unlock PDF",
            selected = false,
            testTag = "protect_unlock",
            onClick = onOpenUnlockActiveTabDialog
        )
        FormToolChip(
            icon = Icons.Outlined.CleaningServices,
            label = "Sanitize",
            selected = false,
            testTag = "protect_sanitize",
            onClick = onOpenSanitizeDialog
        )
        ToolbarDivider()
        FormToolChip(
            icon = Icons.Outlined.DocumentScanner,
            label = "OCR Searchable",
            selected = false,
            testTag = "protect_ocr",
            onClick = onOpenOcrDialog
        )
        FormToolChip(
            icon = Icons.Outlined.CompareArrows,
            label = "Compare PDFs",
            selected = false,
            testTag = "protect_compare",
            onClick = onOpenCompareDialog
        )
        FormToolChip(
            icon = Icons.Outlined.VerifiedUser,
            label = "Sign (.p12)",
            selected = false,
            testTag = "protect_sign",
            onClick = onOpenDigitalSignDialog
        )
        ToolbarDivider()
        FormToolChip(
            icon = Icons.Outlined.AutoAwesome,
            label = if (state.aiSidebarOpen) "AI: ON" else "AI Assistant",
            selected = state.aiSidebarOpen,
            testTag = "protect_ai_sidebar",
            onClick = onToggleAiSidebar
        )
    }
}

@Composable
private fun FormToolChip(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    testTag: String,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(10.dp),
        color = when {
            !enabled -> MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.5f)
            selected -> MaterialTheme.colorScheme.primaryContainer
            else -> MaterialTheme.colorScheme.surfaceContainer
        },
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .border(
                width = 1.dp,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                shape = RoundedCornerShape(10.dp)
            )
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = when {
                    !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f)
                    selected -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = when {
                    !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                    selected -> MaterialTheme.colorScheme.onPrimaryContainer
                    else -> MaterialTheme.colorScheme.onSurface
                }
            )
        }
    }
}

@Composable
private fun DocumentTabStrip(
    tabs: List<PdfDocumentTab>,
    activeTabId: String?,
    onSelectTab: (String) -> Unit,
    onCloseTab: (String) -> Unit,
    onNewTabClick: () -> Unit
) {
    LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        items(tabs, key = { it.id }) { tab ->
            val isActive = tab.id == activeTabId
            val containerColor = if (isActive) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.7f)
            val borderColor = if (isActive) MaterialTheme.colorScheme.primary.copy(alpha = 0.6f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)

            Row(
                modifier = Modifier
                    .widthIn(min = 132.dp, max = 230.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(containerColor)
                    .border(1.dp, borderColor, RoundedCornerShape(10.dp))
                    .clickable { onSelectTab(tab.id) }
                    .padding(start = 10.dp, end = 2.dp)
                    .testTag("pdf_tab_${tab.id}"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Outlined.Description,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = tab.displayName,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (tab.isDirty) {
                    Box(
                        modifier = Modifier
                            .padding(start = 4.dp)
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary)
                    )
                }
                IconButton(
                    onClick = { onCloseTab(tab.id) },
                    modifier = Modifier.testTag("close_tab_${tab.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.action_close_tab),
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        item {
            IconButton(
                onClick = onNewTabClick,
                modifier = Modifier.testTag("new_tab_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = stringResource(R.string.action_open_pdf),
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun SearchBarRow(
    query: String,
    isSearching: Boolean,
    matchCount: Int,
    activeIndex: Int,
    onQueryChange: (String) -> Unit,
    onPrevMatch: () -> Unit,
    onNextMatch: () -> Unit,
    onClose: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .height(42.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp))
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.width(8.dp))
            Box(modifier = Modifier.weight(1f)) {
                if (query.isEmpty()) {
                    Text(
                        text = "Find in document…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("search_input_field")
                )
            }
            if (isSearching) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.primary
                )
            } else if (query.length >= 2) {
                val label = if (matchCount == 0) "0/0" else "${activeIndex + 1}/$matchCount"
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        IconButton(
            onClick = onPrevMatch,
            enabled = matchCount > 0,
            modifier = Modifier.testTag("search_prev_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowUp,
                contentDescription = "Previous match",
                modifier = Modifier.size(22.dp)
            )
        }
        IconButton(
            onClick = onNextMatch,
            enabled = matchCount > 0,
            modifier = Modifier.testTag("search_next_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = "Next match",
                modifier = Modifier.size(22.dp)
            )
        }
        IconButton(
            onClick = onClose,
            modifier = Modifier.testTag("search_close_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "Close search",
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun ToolbarIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    testTag: String,
    enabled: Boolean = true,
    active: Boolean = false
) {
    val bg = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface
    val tint = when {
        !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f)
        active -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.testTag(testTag)
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(bg),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                modifier = Modifier.size(20.dp),
                tint = tint
            )
        }
    }
}

@Composable
private fun ToolbarDivider() {
    Box(
        modifier = Modifier
            .padding(horizontal = 4.dp)
            .width(1.dp)
            .height(22.dp)
            .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
    )
}
