package com.example.freepdf.ui

import android.Manifest
import android.content.ClipDescription
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.draganddrop.dragAndDropTarget
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.DragAndDropTarget
import androidx.compose.ui.draganddrop.mimeTypes
import androidx.compose.ui.draganddrop.toAndroidDragEvent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.freepdf.model.AnnotationTool
import com.example.freepdf.model.OfficeExportFormat
import com.example.freepdf.model.PdfFontFamily
import com.example.freepdf.model.ScrollMode
import com.example.freepdf.model.ThemeMode
import com.example.freepdf.model.ToolWorkspaceTab
import com.example.freepdf.model.ZoomMode
import com.example.freepdf.ui.components.BackgroundDialog
import com.example.freepdf.ui.components.CameraScanDialog
import com.example.freepdf.ui.components.CompressPdfDialog
import com.example.freepdf.ui.components.CropPagesDialog
import com.example.freepdf.ui.components.DigitalSignatureDialog
import com.example.freepdf.ui.components.EmptyWorkspaceScreen
import com.example.freepdf.ui.components.FormFieldFillDialog
import com.example.freepdf.ui.components.HeaderFooterBatesDialog
import com.example.freepdf.ui.components.LeftNavigationSidebar
import com.example.freepdf.ui.components.LinkEditorDialog
import com.example.freepdf.ui.components.MergePdfsDialog
import com.example.freepdf.ui.components.NewFormFieldDialog
import com.example.freepdf.ui.components.OcrDialog
import com.example.freepdf.ui.components.OptionalAiSidebar
import com.example.freepdf.ui.components.PageManagerDialog
import com.example.freepdf.ui.components.PdfCanvasViewport
import com.example.freepdf.ui.components.PdfCompareDialog
import com.example.freepdf.ui.components.PdfToImagesDialog
import com.example.freepdf.ui.components.PdfToOfficeDialog
import com.example.freepdf.ui.components.PdfToTextPreviewDialog
import com.example.freepdf.ui.components.ProtectAndPermissionsDialog
import com.example.freepdf.ui.components.RightPropertiesPanel
import com.example.freepdf.ui.components.RoadmapAndInfoDialog
import com.example.freepdf.ui.components.SanitizeMetadataDialog
import com.example.freepdf.ui.components.ShortcutsDialog
import com.example.freepdf.ui.components.SignatureDialog
import com.example.freepdf.ui.components.SplitPdfDialog
import com.example.freepdf.ui.components.StampPickerDialog
import com.example.freepdf.ui.components.StickyNoteEditorDialog
import com.example.freepdf.ui.components.TextBlockEditorDialog
import com.example.freepdf.ui.components.TextBoxEditorDialog
import com.example.freepdf.ui.components.TopStudioToolbar
import com.example.freepdf.ui.components.UnlockPdfPasswordDialog
import com.example.freepdf.ui.components.WatermarkDialog
import com.example.ui.theme.FreePdfTheme

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun FreePdfWorkspaceScreen(
    viewModel: PdfWorkspaceViewModel
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val darkTheme = when (state.themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
    }

    FreePdfTheme(darkTheme = darkTheme) {
        val context = LocalContext.current
        val clipboardManager = LocalClipboardManager.current
        val uriHandler = LocalUriHandler.current
        val snackbarHostState = remember { SnackbarHostState() }
        val focusRequester = remember { FocusRequester() }
        var isDropActive by remember { mutableStateOf(false) }
        var pendingCameraImageUri by remember { mutableStateOf<Uri?>(null) }

        val openPdfLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenMultipleDocuments()
        ) { uris ->
            if (uris.isNotEmpty()) viewModel.openUris(uris)
        }

        val replacePageLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenDocument()
        ) { uri ->
            if (uri != null) viewModel.replaceCurrentPageFromUri(uri)
        }

        val exportPdfLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.CreateDocument("application/pdf")
        ) { uri ->
            if (uri != null) viewModel.exportActiveTab(uri)
        }

        val pickInsertImageLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.PickVisualMedia()
        ) { uri ->
            if (uri != null) viewModel.importPickedImageForPlacement(uri, asSignature = false)
        }

        val takePhotoForInsertLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.TakePicture()
        ) { success ->
            val uri = pendingCameraImageUri
            pendingCameraImageUri = null
            if (success && uri != null) {
                viewModel.importCapturedPhotoForPlacement(uri)
            }
        }

        val cameraPermissionForInsertLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestPermission()
        ) { granted ->
            if (granted) {
                val uri = viewModel.createInsertImageTempUri()
                pendingCameraImageUri = uri
                takePhotoForInsertLauncher.launch(uri)
            } else {
                viewModel.showTransientMessage("Camera permission is required to capture an image.")
            }
        }

        val pickSignatureImageLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.PickVisualMedia()
        ) { uri ->
            if (uri != null) viewModel.importPickedImageForPlacement(uri, asSignature = true)
        }

        val pickMultipleImagesForPdfLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 50)
        ) { uris ->
            if (uris.isNotEmpty()) viewModel.importMultipleImagesToPdf(uris)
        }

        val pickDocumentToConvertLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenDocument()
        ) { uri ->
            if (uri != null) viewModel.convertDocumentUriToPdf(uri)
        }

        val exportSplitZipLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.CreateDocument("application/zip")
        ) { uri ->
            if (uri != null) viewModel.completeSplitZipExport(uri) else viewModel.clearPendingSplitZip()
        }

        val exportImagesZipLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.CreateDocument("application/zip")
        ) { uri ->
            if (uri != null) viewModel.completePdfToImagesZipExport(uri) else viewModel.clearPendingPdfToImages()
        }

        val exportTextFileLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.CreateDocument("text/plain")
        ) { uri ->
            if (uri != null) viewModel.saveExtractedTextToUri(uri)
        }

        val exportDocxLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.CreateDocument(OfficeExportFormat.WORD.mimeType)
        ) { uri ->
            if (uri != null) viewModel.completeOfficeExport(uri) else viewModel.clearPendingOfficeExport()
        }

        val exportXlsxLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.CreateDocument(OfficeExportFormat.EXCEL.mimeType)
        ) { uri ->
            if (uri != null) viewModel.completeOfficeExport(uri) else viewModel.clearPendingOfficeExport()
        }

        val exportPptxLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.CreateDocument(OfficeExportFormat.POWERPOINT.mimeType)
        ) { uri ->
            if (uri != null) viewModel.completeOfficeExport(uri) else viewModel.clearPendingOfficeExport()
        }

        val exportProtectedPdfLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.CreateDocument("application/pdf")
        ) { uri ->
            if (uri != null) viewModel.completeEncryptedExport(uri) else viewModel.clearPendingEncryptedExport()
        }

        val pickPkcs12CertLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenDocument()
        ) { uri ->
            if (uri != null) viewModel.importPkcs12Uri(uri)
        }

        LaunchedEffect(state.pendingSplitZipFiles) {
            if (state.pendingSplitZipFiles != null) {
                val base = state.activeTab?.displayName?.substringBeforeLast('.', "Split") ?: "Split"
                exportSplitZipLauncher.launch("${base}_split.zip")
            }
        }

        LaunchedEffect(state.pendingPdfToImagesRequest) {
            if (state.pendingPdfToImagesRequest != null) {
                val base = state.activeTab?.displayName?.substringBeforeLast('.', "Pages") ?: "Pages"
                exportImagesZipLauncher.launch("${base}_images.zip")
            }
        }

        LaunchedEffect(state.pendingOfficeExportFormat) {
            val fmt = state.pendingOfficeExportFormat ?: return@LaunchedEffect
            val base = state.activeTab?.displayName?.substringBeforeLast('.', "Document") ?: "Document"
            val targetName = "$base.${fmt.ext}"
            when (fmt) {
                OfficeExportFormat.WORD -> exportDocxLauncher.launch(targetName)
                OfficeExportFormat.EXCEL -> exportXlsxLauncher.launch(targetName)
                OfficeExportFormat.POWERPOINT -> exportPptxLauncher.launch(targetName)
            }
        }

        LaunchedEffect(state.pendingEncryptedExportSpec) {
            if (state.pendingEncryptedExportSpec != null) {
                val base = state.activeTab?.displayName?.substringBeforeLast('.', "Protected") ?: "Protected"
                exportProtectedPdfLauncher.launch("${base}_protected.pdf")
            }
        }

        LaunchedEffect(state.snackbarMessage) {
            val msg = state.snackbarMessage ?: return@LaunchedEffect
            snackbarHostState.showSnackbar(msg)
            viewModel.dismissSnackbar()
        }

        LaunchedEffect(state.openUrlEvent?.token) {
            val ev = state.openUrlEvent ?: return@LaunchedEffect
            runCatching { uriHandler.openUri(ev.url) }
                .onFailure { viewModel.showTransientMessage("Invalid or unsupported link: ${ev.url}") }
            viewModel.consumeOpenUrlEvent()
        }

        val shareChooserTitle = stringResource(R.string.share_pdf_chooser)
        LaunchedEffect(state.pendingSharePdfEvent?.token) {
            val ev = state.pendingSharePdfEvent ?: return@LaunchedEffect
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                putExtra(Intent.EXTRA_STREAM, ev.uri)
                putExtra(Intent.EXTRA_SUBJECT, ev.displayName)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            runCatching {
                context.startActivity(Intent.createChooser(shareIntent, shareChooserTitle))
            }.onFailure {
                viewModel.showTransientMessage("No share target app available for PDFs.")
            }
            viewModel.consumePendingSharePdfEvent()
        }

        val launchOpenPicker = {
            openPdfLauncher.launch(arrayOf("application/pdf"))
        }

        val launchImagesToPdfPicker = {
            pickMultipleImagesForPdfLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
        }

        val launchDocToPdfPicker = {
            pickDocumentToConvertLauncher.launch(
                arrayOf(
                    "text/html",
                    "text/plain",
                    "text/csv",
                    "text/*",
                    "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
                )
            )
        }

        val launchExportPicker = {
            val suggestedName = state.activeTab?.displayName?.let { name ->
                if (name.endsWith(".pdf", ignoreCase = true)) name else "$name.pdf"
            } ?: "FreePDF_Export.pdf"
            exportPdfLauncher.launch(suggestedName)
        }

        val dropTarget = remember {
            object : DragAndDropTarget {
                override fun onStarted(event: DragAndDropEvent) { isDropActive = true }
                override fun onEnded(event: DragAndDropEvent) { isDropActive = false }
                override fun onDrop(event: DragAndDropEvent): Boolean {
                    isDropActive = false
                    val clip = event.toAndroidDragEvent().clipData ?: return false
                    val uris = mutableListOf<Uri>()
                    for (i in 0 until clip.itemCount) {
                        clip.getItemAt(i).uri?.let { uris.add(it) }
                    }
                    if (uris.isNotEmpty()) {
                        viewModel.openUris(uris)
                        return true
                    }
                    return false
                }
            }
        }

        Scaffold(
            modifier = Modifier
                .fillMaxSize()
                .focusRequester(focusRequester)
                .onPreviewKeyEvent { keyEvent ->
                    if (keyEvent.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    val ctrl = keyEvent.isCtrlPressed
                    val shift = keyEvent.isShiftPressed
                    when {
                        ctrl && keyEvent.key == Key.O -> { launchOpenPicker(); true }
                        ctrl && keyEvent.key == Key.S && state.activeTab != null -> { launchExportPicker(); true }
                        ctrl && keyEvent.key == Key.F && state.activeTab != null -> { viewModel.toggleSearchBar(true); true }
                        ctrl && shift && keyEvent.key == Key.Z -> { viewModel.redo(); true }
                        ctrl && keyEvent.key == Key.Z -> { viewModel.undo(); true }
                        ctrl && keyEvent.key == Key.Y -> { viewModel.redo(); true }
                        ctrl && (keyEvent.key == Key.Equals || keyEvent.key == Key.NumPadAdd) -> { viewModel.zoomIn(); true }
                        ctrl && (keyEvent.key == Key.Minus || keyEvent.key == Key.NumPadSubtract) -> { viewModel.zoomOut(); true }
                        ctrl && keyEvent.key == Key.Zero -> { viewModel.resetZoom(); true }
                        keyEvent.key == Key.DirectionRight || keyEvent.key == Key.PageDown -> { viewModel.nextPage(); true }
                        keyEvent.key == Key.DirectionLeft || keyEvent.key == Key.PageUp -> { viewModel.previousPage(); true }
                        keyEvent.key == Key.Escape -> {
                            when {
                                state.searchBarOpen -> viewModel.toggleSearchBar(false)
                                state.hasAnySelection -> viewModel.clearSelectedAnnotation()
                                state.activeTool != AnnotationTool.NONE -> viewModel.selectAnnotationTool(AnnotationTool.NONE)
                                state.textSelection.selectedText.isNotEmpty() -> viewModel.clearTextSelection()
                                state.aiSidebarOpen -> viewModel.setAiSidebarOpen(false)
                                state.propertiesOpen -> viewModel.setPropertiesOpen(false)
                                state.sidebarOpen -> viewModel.setSidebarOpen(false)
                            }
                            true
                        }
                        else -> false
                    }
                }
                .dragAndDropTarget(
                    shouldStartDragAndDrop = { event ->
                        event.mimeTypes().any {
                            it == "application/pdf" ||
                                it == ClipDescription.MIMETYPE_TEXT_URILIST ||
                                it.startsWith("application/")
                        }
                    },
                    target = dropTarget
                ),
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            containerColor = MaterialTheme.colorScheme.background
        ) { _ ->
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val isCompact = maxWidth < 600.dp
                val isExpanded = maxWidth >= 840.dp
                val activeTab = state.activeTab

                BackHandler(
                    enabled = state.searchBarOpen ||
                        state.hasAnySelection ||
                        state.activeTool != AnnotationTool.NONE ||
                        state.textSelection.selectedText.isNotEmpty() ||
                        (!isExpanded && state.aiSidebarOpen) ||
                        (!isExpanded && state.sidebarOpen) ||
                        (!isExpanded && state.propertiesOpen)
                ) {
                    when {
                        state.searchBarOpen -> viewModel.toggleSearchBar(false)
                        state.hasAnySelection -> viewModel.clearSelectedAnnotation()
                        state.activeTool != AnnotationTool.NONE -> viewModel.selectAnnotationTool(AnnotationTool.NONE)
                        state.textSelection.selectedText.isNotEmpty() -> viewModel.clearTextSelection()
                        !isExpanded && state.aiSidebarOpen -> viewModel.setAiSidebarOpen(false)
                        !isExpanded && state.propertiesOpen -> viewModel.setPropertiesOpen(false)
                        !isExpanded && state.sidebarOpen -> viewModel.setSidebarOpen(false)
                    }
                }

                Column(modifier = Modifier.fillMaxSize()) {
                    TopStudioToolbar(
                        state = state,
                        isCompact = isCompact,
                        onOpenPdfClick = launchOpenPicker,
                        onSaveOriginal = viewModel::saveActiveTabInPlace,
                        onSaveToDownloads = { viewModel.saveActiveTabToDownloads(fallbackToSaf = launchExportPicker) },
                        onSharePdf = viewModel::shareActiveTab,
                        onSavePdfClick = launchExportPicker,
                        onSelectTab = viewModel::selectTab,
                        onCloseTab = viewModel::closeTab,
                        onToggleSidebar = { viewModel.toggleSidebar() },
                        onToggleProperties = viewModel::togglePropertiesPanel,
                        onUndo = viewModel::undo,
                        onRedo = viewModel::redo,
                        onToggleSearch = { viewModel.toggleSearchBar() },
                        onSearchQueryChange = viewModel::onSearchQueryChange,
                        onPrevMatch = viewModel::prevSearchMatch,
                        onNextMatch = viewModel::nextSearchMatch,
                        onZoomIn = viewModel::zoomIn,
                        onZoomOut = viewModel::zoomOut,
                        onResetZoom = viewModel::resetZoom,
                        onToggleFitMode = {
                            val nextMode = if (activeTab?.zoomMode == ZoomMode.FIT_PAGE) ZoomMode.FIT_WIDTH else ZoomMode.FIT_PAGE
                            viewModel.setZoomMode(nextMode)
                        },
                        onToggleScrollMode = {
                            val nextMode = if (activeTab?.scrollMode == ScrollMode.CONTINUOUS) ScrollMode.SINGLE_PAGE else ScrollMode.CONTINUOUS
                            viewModel.setScrollMode(nextMode)
                        },
                        onRotateCw = { viewModel.rotateCurrentPage(90) },
                        onToggleTextSelect = viewModel::toggleTextSelectMode,
                        onAddBookmark = { viewModel.addBookmarkOnCurrentPage() },
                        onCycleTheme = viewModel::cycleThemeMode,
                        onToggleNightInk = viewModel::toggleNightInkMode,
                        onOpenShortcuts = { viewModel.setShowShortcutsDialog(true) },
                        onOpenRoadmap = { viewModel.setShowRoadmapDialog(true) },
                        onSelectToolWorkspaceTab = viewModel::setToolWorkspaceTab,
                        onSelectAnnotationTool = viewModel::selectAnnotationTool,
                        onSelectColor = viewModel::setActiveColor,
                        onCycleStrokeWidth = viewModel::cycleStrokeWidth,
                        onOpenStampPicker = viewModel::openStampDialog,
                        onPickImageToInsert = viewModel::openInsertImageChoiceDialog,
                        onOpenSignatureDialog = viewModel::openSignatureDialog,
                        onToggleFlattenForms = viewModel::toggleFlattenForms,
                        onInsertBlankPage = viewModel::insertBlankPageAfterCurrent,
                        onDeleteCurrentPage = viewModel::deleteCurrentPage,
                        onReplaceCurrentPage = { replacePageLauncher.launch(arrayOf("application/pdf")) },
                        onOpenCropDialog = viewModel::openCropDialog,
                        onOpenHeaderFooterDialog = viewModel::openHeaderFooterDialog,
                        onOpenWatermarkDialog = viewModel::openWatermarkDialog,
                        onOpenBackgroundDialog = viewModel::openBackgroundDialog,
                        onOpenPageManager = viewModel::openPageManagerDialog,
                        onOpenMergeDialog = viewModel::openMergeDialog,
                        onOpenSplitDialog = viewModel::openSplitDialog,
                        onOpenCompressDialog = viewModel::openCompressDialog,
                        onDuplicateCurrentPage = viewModel::duplicateCurrentPage,
                        onExtractCurrentPage = viewModel::extractCurrentPageToNewTab,
                        onOpenCameraScan = viewModel::openCameraScanDialog,
                        onImagesToPdf = launchImagesToPdfPicker,
                        onDocToPdf = launchDocToPdfPicker,
                        onPdfToImages = viewModel::openPdfToImagesDialog,
                        onPdfToText = viewModel::openPdfToTextPreview,
                        onPdfToOffice = viewModel::openPdfToOfficeDialog,
                        onApplyRedactions = viewModel::applyPendingRedactions,
                        onOpenProtectDialog = viewModel::openProtectDialog,
                        onOpenUnlockActiveTabDialog = viewModel::openUnlockActiveTabDialog,
                        onOpenSanitizeDialog = viewModel::openSanitizeDialog,
                        onOpenOcrDialog = viewModel::openOcrDialog,
                        onOpenCompareDialog = viewModel::openCompareDialog,
                        onOpenDigitalSignDialog = viewModel::openDigitalSignDialog,
                        onToggleAiSidebar = viewModel::toggleAiSidebar
                    )

                    if (activeTab == null) {
                        if (state.isRestoringSession) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                            }
                        } else {
                            EmptyWorkspaceScreen(
                                isDropTargetActive = isDropActive,
                                onOpenPdfClick = launchOpenPicker,
                                onOpenSampleClick = viewModel::openSampleDocument,
                                onScanToPdfClick = viewModel::openCameraScanDialog,
                                onImagesToPdfClick = launchImagesToPdfPicker,
                                onMergePdfsClick = viewModel::openMergeDialog,
                                onDocToPdfClick = launchDocToPdfPicker
                            )
                        }
                    } else {
                        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                            Row(modifier = Modifier.fillMaxSize()) {
                                if (!isCompact && state.sidebarOpen) {
                                    LeftNavigationSidebar(
                                        tab = activeTab,
                                        sidebarTab = state.sidebarTab,
                                        nightInkMode = state.nightInkMode,
                                        bitmapRenderer = viewModel.bitmapRenderer,
                                        onSelectSidebarTab = viewModel::setSidebarTab,
                                        onSelectPage = { idx -> viewModel.setCurrentPage(idx, requestScroll = true) },
                                        onAddBookmark = { viewModel.addBookmarkOnCurrentPage() },
                                        onRemoveUserBookmark = viewModel::removeUserBookmark,
                                        onCloseSidebar = { viewModel.setSidebarOpen(false) }
                                    )
                                    VerticalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                                }

                                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                                    PdfCanvasViewport(
                                        tab = activeTab,
                                        nightInkMode = state.nightInkMode,
                                        textSelectMode = state.textSelectMode,
                                        textSelection = state.textSelection,
                                        pageWordsMap = state.pageWordsMap,
                                        searchMatches = state.searchMatches,
                                        activeMatchIndex = state.activeMatchIndex,
                                        pageJumpRequest = state.pageJumpRequest,
                                        activeTool = state.activeTool,
                                        activeColorArgb = state.activeColorArgb,
                                        activeStrokeWidthPt = state.activeStrokeWidthPt,
                                        selectedAnnotation = state.selectedAnnotation,
                                        selectedTextEdit = state.selectedTextEdit,
                                        selectedEmbeddedImage = state.selectedEmbeddedImage,
                                        selectedLink = state.selectedLink,
                                        selectedRedaction = state.selectedRedaction,
                                        bitmapRenderer = viewModel.bitmapRenderer,
                                        onVisiblePageChanged = { idx -> viewModel.setCurrentPage(idx, requestScroll = false) },
                                        onPrevPage = viewModel::previousPage,
                                        onNextPage = viewModel::nextPage,
                                        onZoomChange = viewModel::setZoom,
                                        onWordTapAt = viewModel::selectWordAtNormalizedPoint,
                                        onEnsureWordsLoaded = viewModel::ensurePageWordsLoaded,
                                        onCopySelectedText = { text ->
                                            clipboardManager.setText(AnnotatedString(text))
                                            viewModel.showTransientMessage("Copied ${text.length} characters")
                                            viewModel.clearTextSelection()
                                        },
                                        onSelectAllPageText = viewModel::selectAllTextOnCurrentPage,
                                        onClearTextSelection = viewModel::clearTextSelection,
                                        onAddAnnotation = viewModel::addAnnotation,
                                        onAddRedactionMark = viewModel::addRedactionMark,
                                        onSelectAnnotation = viewModel::selectAnnotation,
                                        onSelectRedactionMark = viewModel::selectRedactionMark,
                                        onSelectTextEdit = viewModel::selectTextBlockEdit,
                                        onSelectEmbeddedImage = viewModel::selectEmbeddedImage,
                                        onUpdateImageItemBounds = viewModel::updateImageItemBounds,
                                        onUpdateEmbeddedImageBounds = viewModel::updateEmbeddedImageBounds,
                                        onUpdateTextBoxBounds = viewModel::updateTextBoxBounds,
                                        onUpdateStampBounds = viewModel::updateStampBounds,
                                        onUpdateShapeEndpoints = viewModel::updateShapeEndpoints,
                                        onUpdateTextEditBounds = viewModel::updateTextEditBounds,
                                        onUpdateRedactionBounds = viewModel::updateRedactionBounds,
                                        onSelectWordSpan = viewModel::selectWordSpan,
                                        onStartAddLinkBounds = viewModel::startAddLinkWithBounds,
                                        onTapLink = { link ->
                                            viewModel.onTapExistingLink(
                                                link = link,
                                                followInViewMode = state.activeToolTab != ToolWorkspaceTab.EDIT
                                            )
                                        },
                                        onTapPlaceTool = viewModel::handlePagePlacementTap,
                                        onTapFormField = viewModel::onTapFormField,
                                        onMoveSelectedItem = viewModel::moveSelectedItem,
                                        onResizeSelectedAnnotation = viewModel::resizeSelectedAnnotation,
                                        onDeleteSelectedAnnotation = viewModel::deleteSelectedAnnotation,
                                        onClearSelectedAnnotation = viewModel::clearSelectedAnnotation
                                    )
                                }

                                if (isExpanded && state.propertiesOpen) {
                                    VerticalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                                    RightPropertiesPanel(
                                        tab = activeTab,
                                        nightInkMode = state.nightInkMode,
                                        onRotateCurrentPage = viewModel::rotateCurrentPage,
                                        onRotateAllPages = viewModel::rotateAllPages,
                                        onSetZoomMode = viewModel::setZoomMode,
                                        onSetScrollMode = viewModel::setScrollMode,
                                        onToggleNightInk = viewModel::toggleNightInkMode,
                                        onSelectAllPageText = viewModel::selectAllTextOnCurrentPage,
                                        onOpenShortcuts = { viewModel.setShowShortcutsDialog(true) },
                                        onClose = { viewModel.setPropertiesOpen(false) }
                                    )
                                }

                                if (isExpanded && state.aiSidebarOpen) {
                                    VerticalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                                    OptionalAiSidebar(
                                        tab = activeTab,
                                        messages = state.activeAiMessages,
                                        isGenerating = state.isAiGenerating,
                                        errorMessage = state.aiErrorMessage,
                                        onAskPrompt = viewModel::askAiAssistant,
                                        onClearChat = viewModel::clearAiChatForActiveTab,
                                        onClose = { viewModel.setAiSidebarOpen(false) }
                                    )
                                }
                            }

                            if (isCompact) {
                                androidx.compose.animation.AnimatedVisibility(
                                    visible = state.sidebarOpen,
                                    modifier = Modifier.align(Alignment.CenterStart)
                                ) {
                                    Row(modifier = Modifier.fillMaxHeight()) {
                                        LeftNavigationSidebar(
                                            tab = activeTab,
                                            sidebarTab = state.sidebarTab,
                                            nightInkMode = state.nightInkMode,
                                            bitmapRenderer = viewModel.bitmapRenderer,
                                            onSelectSidebarTab = viewModel::setSidebarTab,
                                            onSelectPage = { idx ->
                                                viewModel.setCurrentPage(idx, requestScroll = true)
                                                viewModel.setSidebarOpen(false)
                                            },
                                            onAddBookmark = { viewModel.addBookmarkOnCurrentPage() },
                                            onRemoveUserBookmark = viewModel::removeUserBookmark,
                                            onCloseSidebar = { viewModel.setSidebarOpen(false) }
                                        )
                                        VerticalDivider(color = MaterialTheme.colorScheme.outline)
                                    }
                                }
                            }
                        }

                        if (!isExpanded && state.propertiesOpen) {
                            ModalBottomSheet(
                                onDismissRequest = { viewModel.setPropertiesOpen(false) },
                                containerColor = MaterialTheme.colorScheme.surface
                            ) {
                                RightPropertiesPanel(
                                    tab = activeTab,
                                    nightInkMode = state.nightInkMode,
                                    onRotateCurrentPage = viewModel::rotateCurrentPage,
                                    onRotateAllPages = viewModel::rotateAllPages,
                                    onSetZoomMode = viewModel::setZoomMode,
                                    onSetScrollMode = viewModel::setScrollMode,
                                    onToggleNightInk = viewModel::toggleNightInkMode,
                                    onSelectAllPageText = {
                                        viewModel.selectAllTextOnCurrentPage()
                                        viewModel.setPropertiesOpen(false)
                                    },
                                    onOpenShortcuts = { viewModel.setShowShortcutsDialog(true) },
                                    onClose = { viewModel.setPropertiesOpen(false) },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }

                        if (!isExpanded && state.aiSidebarOpen) {
                            ModalBottomSheet(
                                onDismissRequest = { viewModel.setAiSidebarOpen(false) },
                                containerColor = MaterialTheme.colorScheme.surface
                            ) {
                                OptionalAiSidebar(
                                    tab = activeTab,
                                    messages = state.activeAiMessages,
                                    isGenerating = state.isAiGenerating,
                                    errorMessage = state.aiErrorMessage,
                                    onAskPrompt = viewModel::askAiAssistant,
                                    onClearChat = viewModel::clearAiChatForActiveTab,
                                    onClose = { viewModel.setAiSidebarOpen(false) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .fillMaxHeight(0.75f)
                                )
                            }
                        }
                    }
                }

                if (state.isBusy) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.35f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            shadowElevation = 6.dp
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(32.dp),
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = state.busyLabel.ifEmpty { "Processing locally…" },
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                    }
                }

                if (state.errorMessage != null) {
                    AlertDialog(
                        onDismissRequest = viewModel::dismissError,
                        title = { Text("PDF Operation Error") },
                        text = { Text(state.errorMessage.orEmpty()) },
                        confirmButton = {
                            TextButton(onClick = viewModel::dismissError) { Text("OK") }
                        }
                    )
                }

                if (state.showShortcutsDialog) {
                    ShortcutsDialog(onDismiss = { viewModel.setShowShortcutsDialog(false) })
                }

                if (state.showRoadmapDialog) {
                    RoadmapAndInfoDialog(onDismiss = { viewModel.setShowRoadmapDialog(false) })
                }

                if (state.showStampDialog) {
                    StampPickerDialog(
                        selectedStamp = state.selectedStampLabel,
                        onSelectStamp = viewModel::selectStampPreset,
                        onDismiss = viewModel::dismissStampDialog
                    )
                }

                if (state.showSignatureDialog) {
                    SignatureDialog(
                        savedSignatures = state.savedSignatures,
                        onPickUploadImage = {
                            pickSignatureImageLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        onSaveAndPlaceBitmap = viewModel::saveAndPrepareSignaturePlacement,
                        onSelectSavedSignature = viewModel::selectSavedSignature,
                        onDeleteSavedSignature = viewModel::deleteSavedSignature,
                        onDismiss = viewModel::dismissSignatureDialog
                    )
                }

                if (state.pendingTextBoxPlacement != null || state.editingTextBox != null) {
                    val editing = state.editingTextBox
                    TextBoxEditorDialog(
                        initialText = editing?.text.orEmpty(),
                        initialFontSize = editing?.fontSizePt ?: 14f,
                        isEditing = editing != null,
                        onSave = viewModel::saveTextBoxDialog,
                        onDelete = if (editing != null) viewModel::deleteEditingTextBox else null,
                        onDismiss = viewModel::dismissTextBoxDialog
                    )
                }

                if (state.pendingStickyPlacement != null || state.editingStickyNote != null) {
                    val editing = state.editingStickyNote
                    StickyNoteEditorDialog(
                        initialComment = editing?.comment.orEmpty(),
                        isEditing = editing != null,
                        onSave = viewModel::saveStickyNoteDialog,
                        onDelete = if (editing != null) viewModel::deleteEditingStickyNote else null,
                        onDismiss = viewModel::dismissStickyNoteDialog
                    )
                }

                state.editingFormField?.let { field ->
                    FormFieldFillDialog(
                        field = field,
                        onSaveTextOrDropdown = viewModel::applyFormFieldFill,
                        onDismiss = viewModel::dismissFormFieldFillDialog
                    )
                }

                state.pendingNewFormField?.let { (_, _, fieldType) ->
                    NewFormFieldDialog(
                        fieldType = fieldType,
                        onCreate = viewModel::createPendingFormField,
                        onDismiss = viewModel::dismissNewFormFieldDialog
                    )
                }

                if (state.editingTextBlock != null || state.pendingNewTextPlacement != null) {
                    val editing = state.editingTextBlock
                    val isCommitted = editing != null &&
                        activeTab?.textBlockEdits?.any { it.id == editing.id } == true
                    TextBlockEditorDialog(
                        initialText = editing?.newText.orEmpty(),
                        initialFontFamily = editing?.fontFamily ?: PdfFontFamily.HELVETICA,
                        initialFontSizePt = editing?.fontSizePt ?: 12f,
                        initialColorArgb = editing?.colorArgb ?: 0xFF0F172AL,
                        isNewText = editing?.isNewText ?: true,
                        isAlreadyCommitted = isCommitted,
                        onSave = viewModel::saveTextBlockDialog,
                        onDelete = if (isCommitted) viewModel::deleteEditingTextBlock else null,
                        onDismiss = viewModel::dismissTextBlockDialog
                    )
                }

                if (state.showHeaderFooterDialog && activeTab != null) {
                    HeaderFooterBatesDialog(
                        initialConfig = activeTab.headerFooter,
                        onApply = viewModel::applyHeaderFooter,
                        onDismiss = viewModel::dismissHeaderFooterDialog
                    )
                }

                if (state.showWatermarkDialog && activeTab != null) {
                    WatermarkDialog(
                        initialConfig = activeTab.watermark,
                        onApply = viewModel::applyWatermark,
                        onDismiss = viewModel::dismissWatermarkDialog
                    )
                }

                if (state.showBackgroundDialog && activeTab != null) {
                    BackgroundDialog(
                        initialConfig = activeTab.background,
                        onApply = viewModel::applyBackground,
                        onDismiss = viewModel::dismissBackgroundDialog
                    )
                }

                if (state.showCropDialog && activeTab != null) {
                    CropPagesDialog(
                        currentPageNumber = activeTab.currentPage + 1,
                        pageCount = activeTab.pageCount,
                        onApplyCrop = viewModel::cropPages,
                        onDismiss = viewModel::dismissCropDialog
                    )
                }

                if ((state.editingLink != null || state.pendingNewLinkBounds != null) && activeTab != null) {
                    val editing = state.editingLink
                    LinkEditorDialog(
                        initialLink = editing,
                        pageCount = activeTab.pageCount,
                        onSave = viewModel::saveLinkDialog,
                        onFollowLink = if (editing != null) {
                            { link ->
                                viewModel.dismissLinkDialog()
                                viewModel.onTapExistingLink(link, followInViewMode = true)
                            }
                        } else null,
                        onDelete = if (editing != null) viewModel::deleteEditingLink else null,
                        onDismiss = viewModel::dismissLinkDialog
                    )
                }

                if (state.showPageManagerDialog && activeTab != null) {
                    PageManagerDialog(
                        tab = activeTab,
                        nightInkMode = state.nightInkMode,
                        bitmapRenderer = viewModel.bitmapRenderer,
                        onApplyPlan = viewModel::applyPageManagerPlan,
                        onExtractSelected = viewModel::extractPagesToNewTab,
                        onDismiss = viewModel::dismissPageManagerDialog
                    )
                }

                if (state.showMergeDialog) {
                    MergePdfsDialog(
                        openTabs = state.tabs,
                        activeTabId = state.activeTabId,
                        resolveDisplayName = viewModel::resolveUriDisplayName,
                        onMerge = viewModel::mergePdfsToNewTab,
                        onDismiss = viewModel::dismissMergeDialog
                    )
                }

                if (state.showSplitDialog && activeTab != null) {
                    val hasOutline = (activeTab.outline + activeTab.userBookmarks).isNotEmpty()
                    SplitPdfDialog(
                        pageCount = activeTab.pageCount,
                        hasBookmarks = hasOutline,
                        onSplit = viewModel::runSplitPdf,
                        onDismiss = viewModel::dismissSplitDialog
                    )
                }

                if (state.showCompressDialog && activeTab != null) {
                    CompressPdfDialog(
                        currentFileSizeBytes = activeTab.fileSizeBytes,
                        onCompress = viewModel::compressActiveTab,
                        onDismiss = viewModel::dismissCompressDialog
                    )
                }

                if (state.showPdfToImagesDialog && activeTab != null) {
                    PdfToImagesDialog(
                        pageCount = activeTab.pageCount,
                        onExportImagesZip = viewModel::requestPdfToImagesZip,
                        onDismiss = viewModel::dismissPdfToImagesDialog
                    )
                }

                if (state.showPdfToOfficeDialog && activeTab != null) {
                    PdfToOfficeDialog(
                        onExportOffice = viewModel::requestOfficeExport,
                        onDismiss = viewModel::dismissPdfToOfficeDialog
                    )
                }

                if (state.showPdfToTextDialog && state.extractedTextPreview != null) {
                    val base = activeTab?.displayName?.substringBeforeLast('.', "Extracted") ?: "Extracted"
                    PdfToTextPreviewDialog(
                        extractedText = state.extractedTextPreview.orEmpty(),
                        onSaveTextFile = { exportTextFileLauncher.launch("$base.txt") },
                        onDismiss = viewModel::dismissPdfToTextDialog
                    )
                }

                if (state.showCameraScanDialog) {
                    CameraScanDialog(
                        createTempScanFile = viewModel::createScanTempFile,
                        onCreatePdf = viewModel::createPdfFromScans,
                        onDismiss = viewModel::dismissCameraScanDialog
                    )
                }

                // Phase 5 Dialogs
                state.pendingUnlockRequest?.let { pending ->
                    UnlockPdfPasswordDialog(
                        displayName = pending.displayName,
                        isRemovingEncryptionOnActiveTab = false,
                        errorHint = pending.errorHint,
                        onUnlock = viewModel::submitUnlockPendingPdf,
                        onDismiss = viewModel::dismissUnlockPendingPdf
                    )
                }

                if (state.showUnlockActiveTabDialog && activeTab != null) {
                    UnlockPdfPasswordDialog(
                        displayName = activeTab.displayName,
                        isRemovingEncryptionOnActiveTab = true,
                        errorHint = state.unlockActiveTabError,
                        onUnlock = viewModel::unlockAndRemoveActiveTabEncryption,
                        onDismiss = viewModel::dismissUnlockActiveTabDialog
                    )
                }

                if (state.showProtectDialog && activeTab != null) {
                    ProtectAndPermissionsDialog(
                        displayName = activeTab.displayName,
                        inspection = state.securityInspection,
                        onExportProtected = viewModel::requestEncryptedExport,
                        onOpenUnlockActiveTab = viewModel::openUnlockActiveTabDialog,
                        onDismiss = viewModel::dismissProtectDialog
                    )
                }

                if (state.showSanitizeDialog && activeTab != null) {
                    SanitizeMetadataDialog(
                        displayName = activeTab.displayName,
                        inspection = state.securityInspection,
                        onSanitize = viewModel::sanitizeActiveTab,
                        onDismiss = viewModel::dismissSanitizeDialog
                    )
                }

                if (state.showOcrDialog && activeTab != null) {
                    OcrDialog(
                        currentPageNumber = activeTab.currentPage + 1,
                        pageCount = activeTab.pageCount,
                        onRunOcr = viewModel::runOcrOnActiveTab,
                        onDismiss = viewModel::dismissOcrDialog
                    )
                }

                if (state.showInsertImageChoiceDialog) {
                    AlertDialog(
                        onDismissRequest = viewModel::dismissInsertImageChoiceDialog,
                        icon = {
                            Icon(
                                imageVector = Icons.Outlined.Image,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        },
                        title = { Text(stringResource(R.string.action_add_image)) },
                        text = {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(
                                    text = "Choose an existing photo from your device or take a new photo, then tap any PDF page to place and resize it.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Button(
                                    onClick = {
                                        viewModel.dismissInsertImageChoiceDialog()
                                        pickInsertImageLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("insert_image_gallery_btn")
                                ) {
                                    Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(stringResource(R.string.action_choose_photo))
                                }
                                OutlinedButton(
                                    onClick = {
                                        viewModel.dismissInsertImageChoiceDialog()
                                        val hasCam = ContextCompat.checkSelfPermission(
                                            context,
                                            Manifest.permission.CAMERA
                                        ) == PackageManager.PERMISSION_GRANTED
                                        if (hasCam) {
                                            val uri = viewModel.createInsertImageTempUri()
                                            pendingCameraImageUri = uri
                                            takePhotoForInsertLauncher.launch(uri)
                                        } else {
                                            cameraPermissionForInsertLauncher.launch(Manifest.permission.CAMERA)
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("insert_image_camera_btn")
                                ) {
                                    Icon(Icons.Rounded.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(stringResource(R.string.action_take_photo))
                                }
                            }
                        },
                        confirmButton = {},
                        dismissButton = {
                            TextButton(onClick = viewModel::dismissInsertImageChoiceDialog) {
                                Text("Cancel")
                            }
                        },
                        modifier = Modifier.testTag("insert_image_dialog")
                    )
                }

                if (state.showCompareDialog && activeTab != null) {
                    PdfCompareDialog(
                        activeTab = activeTab,
                        openTabs = state.tabs,
                        report = state.comparisonReport,
                        nightInkMode = state.nightInkMode,
                        onComputePixelDiff = viewModel::computeComparisonPixelDiff,
                        onCompareWithTab = viewModel::compareWithOpenTab,
                        onCompareWithUri = viewModel::compareWithUri,
                        onClearReport = viewModel::clearComparisonReport,
                        onDismiss = viewModel::dismissCompareDialog
                    )
                }

                if (state.showDigitalSignDialog && activeTab != null) {
                    DigitalSignatureDialog(
                        currentPageNumber = activeTab.currentPage + 1,
                        inspection = state.securityInspection,
                        activeCert = state.activePkcs12Cert,
                        savedVaultCerts = state.savedCertsVault,
                        vaultUnlockedPassword = state.vaultUnlockedPassword,
                        onSelectVaultCert = viewModel::selectVaultCert,
                        onDeleteVaultCert = viewModel::deleteVaultCert,
                        onGenerateSelfSignedCert = viewModel::generateSelfSignedCertificate,
                        onPickPkcs12Cert = { pwd ->
                            viewModel.setPendingP12ImportPassword(pwd)
                            pickPkcs12CertLauncher.launch(
                                arrayOf(
                                    "application/x-pkcs12",
                                    "application/octet-stream",
                                    "*/*"
                                )
                            )
                        },
                        onSignPdf = viewModel::signActiveTab,
                        onDismiss = viewModel::dismissDigitalSignDialog
                    )
                }
            }
        }
    }
}
