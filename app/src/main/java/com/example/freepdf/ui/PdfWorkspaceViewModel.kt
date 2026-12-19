package com.example.freepdf.ui

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.freepdf.ai.PdfAiAssistantService
import com.example.freepdf.data.MergeSourceSpec
import com.example.freepdf.data.Phase5SecurityRepository
import com.example.freepdf.data.SessionRepository
import com.example.freepdf.engine.CertificateAliasInfo
import com.example.freepdf.engine.DigitalSignRequest
import com.example.freepdf.engine.PagePlanEntry
import com.example.freepdf.engine.PdfBitmapRenderer
import com.example.freepdf.engine.PdfContentEditEngine
import com.example.freepdf.engine.PdfEngine
import com.example.freepdf.engine.PdfPasswordRequiredException
import com.example.freepdf.engine.PixelDiffResult
import com.example.freepdf.engine.UndoRedoEngine
import com.example.freepdf.model.AiChatMessage
import com.example.freepdf.model.AnnotationTool
import com.example.freepdf.model.BackgroundConfig
import com.example.freepdf.model.CompressionPreset
import com.example.freepdf.model.EncryptionKeyLength
import com.example.freepdf.model.ExportImageFormat
import com.example.freepdf.model.FormFieldType
import com.example.freepdf.model.HeaderFooterConfig
import com.example.freepdf.model.LinkTarget
import com.example.freepdf.model.NormalizedPoint
import com.example.freepdf.model.NormalizedRect
import com.example.freepdf.model.OcrScriptLanguage
import com.example.freepdf.model.OfficeExportFormat
import com.example.freepdf.model.PdfAnnotation
import com.example.freepdf.model.PdfBookmarkNode
import com.example.freepdf.model.PdfComparisonReport
import com.example.freepdf.model.PdfDocumentTab
import com.example.freepdf.model.PdfEditAction
import com.example.freepdf.model.PdfEmbeddedImageItem
import com.example.freepdf.model.PdfFontFamily
import com.example.freepdf.model.PdfFormFieldItem
import com.example.freepdf.model.PdfLinkItem
import com.example.freepdf.model.PdfPermissionsConfig
import com.example.freepdf.model.PdfSecurityInspection
import com.example.freepdf.model.PdfTextBlockEdit
import com.example.freepdf.model.PdfTextWord
import com.example.freepdf.model.RedactionMark
import com.example.freepdf.model.SanitizeOptions
import com.example.freepdf.model.SavedCertVaultEntry
import com.example.freepdf.model.SavedSignature
import com.example.freepdf.model.ScanFilterMode
import com.example.freepdf.model.ScrollMode
import com.example.freepdf.model.SearchMatch
import com.example.freepdf.model.SidebarTab
import com.example.freepdf.model.SplitMode
import com.example.freepdf.model.TextSelectionState
import com.example.freepdf.model.ThemeMode
import com.example.freepdf.model.ToolWorkspaceTab
import com.example.freepdf.model.WatermarkConfig
import com.example.freepdf.model.ZoomMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import kotlin.math.max
import kotlin.math.min

data class PageJumpRequest(
    val pageIndex: Int,
    val token: Long = System.nanoTime()
)

data class OpenUrlEvent(
    val url: String,
    val token: Long = System.nanoTime()
)

data class SharePdfEvent(
    val uri: Uri,
    val displayName: String,
    val token: Long = System.nanoTime()
)

data class PendingUnlockPdf(
    val encryptedTempFile: File,
    val displayName: String,
    val errorHint: String? = null
)

data class PendingEncryptedExport(
    val userPassword: String,
    val ownerPassword: String,
    val keyLength: EncryptionKeyLength,
    val permissions: PdfPermissionsConfig
)

data class WorkspaceUiState(
    val tabs: List<PdfDocumentTab> = emptyList(),
    val activeTabId: String? = null,
    val isRestoringSession: Boolean = true,
    val isBusy: Boolean = false,
    val busyLabel: String = "",
    val activeToolTab: ToolWorkspaceTab = ToolWorkspaceTab.VIEW,
    val activeTool: AnnotationTool = AnnotationTool.NONE,
    val activeColorArgb: Long = 0xFFFACC15L,
    val activeStrokeWidthPt: Float = 2.5f,
    val selectedStampLabel: String = "APPROVED",
    val pendingImagePath: String? = null,
    val pendingIsSignature: Boolean = false,
    val selectedAnnotationId: String? = null,
    val selectedTextEditId: String? = null,
    val selectedEmbeddedImageId: String? = null,
    val selectedLinkId: String? = null,
    val selectedRedactionId: String? = null,
    val savedSignatures: List<SavedSignature> = emptyList(),
    val sidebarOpen: Boolean = false,
    val sidebarTab: SidebarTab = SidebarTab.THUMBNAILS,
    val propertiesOpen: Boolean = false,
    val searchBarOpen: Boolean = false,
    val searchQuery: String = "",
    val isSearching: Boolean = false,
    val searchMatches: List<SearchMatch> = emptyList(),
    val activeMatchIndex: Int = 0,
    val textSelectMode: Boolean = false,
    val textSelection: TextSelectionState = TextSelectionState(),
    val pageWordsMap: Map<String, List<PdfTextWord>> = emptyMap(),
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val nightInkMode: Boolean = false,
    val pageJumpRequest: PageJumpRequest? = null,
    val openUrlEvent: OpenUrlEvent? = null,
    val snackbarMessage: String? = null,
    val errorMessage: String? = null,
    val showShortcutsDialog: Boolean = false,
    val showRoadmapDialog: Boolean = false,
    val showSignatureDialog: Boolean = false,
    val showStampDialog: Boolean = false,
    val showHeaderFooterDialog: Boolean = false,
    val showWatermarkDialog: Boolean = false,
    val showBackgroundDialog: Boolean = false,
    val showCropDialog: Boolean = false,
    val showPageManagerDialog: Boolean = false,
    val showMergeDialog: Boolean = false,
    val showSplitDialog: Boolean = false,
    val showCompressDialog: Boolean = false,
    val showPdfToImagesDialog: Boolean = false,
    val showPdfToOfficeDialog: Boolean = false,
    val showPdfToTextDialog: Boolean = false,
    val showCameraScanDialog: Boolean = false,
    val extractedTextPreview: String? = null,
    val pendingPdfToImagesRequest: Pair<ExportImageFormat, Int>? = null,
    val pendingOfficeExportFormat: OfficeExportFormat? = null,
    val pendingSplitZipFiles: List<File>? = null,
    val pendingTextBoxPlacement: Pair<Int, NormalizedPoint>? = null,
    val editingTextBox: PdfAnnotation.TextBox? = null,
    val pendingStickyPlacement: Pair<Int, NormalizedPoint>? = null,
    val editingStickyNote: PdfAnnotation.StickyNote? = null,
    val editingFormField: PdfFormFieldItem? = null,
    val pendingNewFormField: Triple<Int, NormalizedPoint, FormFieldType>? = null,
    val editingTextBlock: PdfTextBlockEdit? = null,
    val pendingNewTextPlacement: Pair<Int, NormalizedPoint>? = null,
    val pendingNewLinkBounds: Pair<Int, NormalizedRect>? = null,
    val editingLink: PdfLinkItem? = null,
    // Phase 5: Security & Advanced
    val pendingUnlockRequest: PendingUnlockPdf? = null,
    val showUnlockActiveTabDialog: Boolean = false,
    val unlockActiveTabError: String? = null,
    val showProtectDialog: Boolean = false,
    val showSanitizeDialog: Boolean = false,
    val securityInspection: PdfSecurityInspection? = null,
    val showOcrDialog: Boolean = false,
    val showCompareDialog: Boolean = false,
    val comparisonReport: PdfComparisonReport? = null,
    val showDigitalSignDialog: Boolean = false,
    val activePkcs12Cert: Pair<File, CertificateAliasInfo>? = null,
    val savedCertsVault: List<SavedCertVaultEntry> = emptyList(),
    val vaultUnlockedPassword: String? = null,
    val pendingP12ImportPassword: String = "",
    val showInsertImageChoiceDialog: Boolean = false,
    val pendingSharePdfEvent: SharePdfEvent? = null,
    val aiSidebarOpen: Boolean = false,
    val aiMessagesByTab: Map<String, List<AiChatMessage>> = emptyMap(),
    val isAiGenerating: Boolean = false,
    val aiErrorMessage: String? = null,
    val pendingEncryptedExportSpec: PendingEncryptedExport? = null
) {
    val activeTab: PdfDocumentTab?
        get() = tabs.firstOrNull { it.id == activeTabId }

    val selectedAnnotation: PdfAnnotation?
        get() = activeTab?.annotations?.firstOrNull { it.id == selectedAnnotationId }

    val selectedTextEdit: PdfTextBlockEdit?
        get() = activeTab?.textBlockEdits?.firstOrNull { it.id == selectedTextEditId }

    val selectedEmbeddedImage: PdfEmbeddedImageItem?
        get() = activeTab?.embeddedImages?.firstOrNull { it.id == selectedEmbeddedImageId && !it.deleted }

    val selectedLink: PdfLinkItem?
        get() = activeTab?.links?.firstOrNull { it.id == selectedLinkId && !it.deleted }

    val selectedRedaction: RedactionMark?
        get() = activeTab?.redactionMarks?.firstOrNull { it.id == selectedRedactionId }

    val activeAiMessages: List<AiChatMessage>
        get() = activeTabId?.let { aiMessagesByTab[it] }.orEmpty()

    val hasAnySelection: Boolean
        get() = selectedAnnotationId != null ||
            selectedTextEditId != null ||
            selectedEmbeddedImageId != null ||
            selectedLinkId != null ||
            selectedRedactionId != null
}

class PdfWorkspaceViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = SessionRepository(application)
    private val phase5Repo = Phase5SecurityRepository(application)
    private val aiService = PdfAiAssistantService()
    val bitmapRenderer = PdfBitmapRenderer()

    private val _uiState = MutableStateFlow(WorkspaceUiState())
    val uiState: StateFlow<WorkspaceUiState> = _uiState.asStateFlow()

    private var searchJob: Job? = null
    private var sessionSaveJob: Job? = null
    private var aiStreamJob: Job? = null

    init {
        PdfEngine.ensureInitialized(application)
        viewModelScope.launch {
            repository.preferencesFlow.collect { prefs ->
                _uiState.update {
                    it.copy(themeMode = prefs.themeMode, nightInkMode = prefs.nightInkMode)
                }
            }
        }
        viewModelScope.launch {
            val (restoredTabs, activeId) = repository.restoreSession()
            val sigs = repository.loadSavedSignatures()
            val vaultCerts = phase5Repo.listSavedCerts()
            _uiState.update {
                val mergedTabs = (restoredTabs + it.tabs).distinctBy { tab -> tab.id }
                it.copy(
                    tabs = mergedTabs,
                    activeTabId = it.activeTabId ?: activeId ?: mergedTabs.firstOrNull()?.id,
                    savedSignatures = sigs,
                    savedCertsVault = vaultCerts,
                    isRestoringSession = false
                )
            }
        }
    }

    fun openUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, busyLabel = "Opening PDF…", errorMessage = null) }
            var lastOpenedTab: PdfDocumentTab? = null
            val newTabs = mutableListOf<PdfDocumentTab>()
            var lastError: String? = null
            var passwordPrompt: PendingUnlockPdf? = null

            for (uri in uris) {
                repository.importUriToWorkspace(uri)
                    .onSuccess { tab ->
                        newTabs.add(tab)
                        lastOpenedTab = tab
                    }
                    .onFailure { err ->
                        if (err is PdfPasswordRequiredException) {
                            passwordPrompt = PendingUnlockPdf(
                                encryptedTempFile = err.encryptedTempFile,
                                displayName = err.displayName
                            )
                        } else {
                            lastError = err.localizedMessage ?: "Failed to open PDF file."
                        }
                    }
            }

            if (newTabs.isNotEmpty()) {
                _uiState.update { state ->
                    state.copy(
                        tabs = state.tabs + newTabs,
                        activeTabId = lastOpenedTab?.id ?: state.activeTabId,
                        isBusy = false,
                        busyLabel = "",
                        searchMatches = emptyList(),
                        textSelection = TextSelectionState(),
                        selectedAnnotationId = null,
                        selectedTextEditId = null,
                        selectedEmbeddedImageId = null,
                        selectedLinkId = null,
                        selectedRedactionId = null,
                        pendingUnlockRequest = passwordPrompt ?: state.pendingUnlockRequest,
                        errorMessage = lastError
                    )
                }
                scheduleSessionSave()
            } else {
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        busyLabel = "",
                        pendingUnlockRequest = passwordPrompt ?: it.pendingUnlockRequest,
                        errorMessage = if (passwordPrompt != null) null else (lastError ?: "Could not open PDF.")
                    )
                }
            }
        }
    }

    fun openSampleDocument() {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, busyLabel = "Creating sample PDF…", errorMessage = null) }
            repository.createSampleWorkspaceTab()
                .onSuccess { tab ->
                    _uiState.update { state ->
                        state.copy(
                            tabs = state.tabs + tab,
                            activeTabId = tab.id,
                            isBusy = false,
                            busyLabel = "",
                            searchMatches = emptyList(),
                            textSelection = TextSelectionState(),
                            selectedAnnotationId = null,
                            selectedTextEditId = null,
                            selectedEmbeddedImageId = null,
                            selectedLinkId = null
                        )
                    }
                    scheduleSessionSave()
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            busyLabel = "",
                            errorMessage = err.localizedMessage ?: "Unable to create sample PDF."
                        )
                    }
                }
        }
    }

    fun selectTab(tabId: String) {
        if (_uiState.value.activeTabId == tabId) return
        _uiState.update {
            it.copy(
                activeTabId = tabId,
                searchMatches = emptyList(),
                activeMatchIndex = 0,
                textSelection = TextSelectionState(),
                selectedAnnotationId = null,
                selectedTextEditId = null,
                selectedEmbeddedImageId = null,
                selectedLinkId = null,
                selectedRedactionId = null,
                aiErrorMessage = null
            )
        }
        val query = _uiState.value.searchQuery
        if (_uiState.value.searchBarOpen && query.isNotBlank()) {
            performSearch(query)
        }
        scheduleSessionSave()
    }

    fun closeTab(tabId: String) {
        val current = _uiState.value
        val target = current.tabs.firstOrNull { it.id == tabId } ?: return
        val remaining = current.tabs.filterNot { it.id == tabId }
        val nextActive = if (current.activeTabId == tabId) remaining.lastOrNull()?.id else current.activeTabId
        if (current.activeTabId == tabId && current.isAiGenerating) {
            aiStreamJob?.cancel()
        }
        bitmapRenderer.evictTab(tabId)
        repository.deleteWorkingFile(target)
        _uiState.update {
            it.copy(
                tabs = remaining,
                activeTabId = nextActive,
                searchMatches = emptyList(),
                textSelection = TextSelectionState(),
                selectedAnnotationId = null,
                selectedTextEditId = null,
                selectedEmbeddedImageId = null,
                selectedLinkId = null,
                selectedRedactionId = null,
                isAiGenerating = if (current.activeTabId == tabId) false else it.isAiGenerating,
                aiMessagesByTab = it.aiMessagesByTab - tabId,
                pageWordsMap = it.pageWordsMap.filterKeys { key -> !key.startsWith("${tabId}_") }
            )
        }
        scheduleSessionSave()
    }

    fun exportActiveTab(destinationUri: Uri) {
        val tab = _uiState.value.activeTab ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, busyLabel = "Saving PDF…", errorMessage = null) }
            repository.exportTabToUri(tab, destinationUri)
                .onSuccess {
                    updateActiveTab { it.copy(isDirty = false) }
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            busyLabel = "",
                            snackbarMessage = "Saved ${tab.displayName} locally"
                        )
                    }
                    scheduleSessionSave()
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            busyLabel = "",
                            errorMessage = err.localizedMessage ?: "Failed to export PDF."
                        )
                    }
                }
        }
    }

    fun saveActiveTabInPlace() {
        val tab = _uiState.value.activeTab ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, busyLabel = "Saving changes to original PDF…", errorMessage = null) }
            repository.saveTabInPlace(tab)
                .onSuccess {
                    updateActiveTab { it.copy(isDirty = false) }
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            busyLabel = "",
                            snackbarMessage = "Saved changes to ${tab.displayName}"
                        )
                    }
                    scheduleSessionSave()
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            busyLabel = "",
                            errorMessage = err.localizedMessage ?: "Could not overwrite original file. Try Save to Downloads or Export As."
                        )
                    }
                }
        }
    }

    fun saveActiveTabToDownloads(fallbackToSaf: () -> Unit) {
        val tab = _uiState.value.activeTab ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, busyLabel = "Saving to Downloads/FreePDF…", errorMessage = null) }
            repository.saveTabToDownloads(tab)
                .onSuccess { savedName ->
                    updateActiveTab { it.copy(isDirty = false) }
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            busyLabel = "",
                            snackbarMessage = "Saved Downloads/FreePDF/$savedName"
                        )
                    }
                    scheduleSessionSave()
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isBusy = false, busyLabel = "") }
                    if (err is UnsupportedOperationException) {
                        fallbackToSaf()
                    } else {
                        _uiState.update {
                            it.copy(errorMessage = err.localizedMessage ?: "Failed to save to Downloads.")
                        }
                    }
                }
        }
    }

    fun shareActiveTab() {
        val tab = _uiState.value.activeTab ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, busyLabel = "Preparing PDF to share…", errorMessage = null) }
            repository.prepareShareablePdfUri(tab)
                .onSuccess { shareUri ->
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            busyLabel = "",
                            pendingSharePdfEvent = SharePdfEvent(shareUri, tab.displayName)
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            busyLabel = "",
                            errorMessage = err.localizedMessage ?: "Unable to prepare PDF for sharing."
                        )
                    }
                }
        }
    }

    fun consumePendingSharePdfEvent() {
        _uiState.update { it.copy(pendingSharePdfEvent = null) }
    }

    fun setToolWorkspaceTab(tab: ToolWorkspaceTab) {
        _uiState.update {
            it.copy(
                activeToolTab = tab,
                activeTool = AnnotationTool.NONE,
                textSelectMode = if (tab != ToolWorkspaceTab.VIEW) false else it.textSelectMode,
                selectedAnnotationId = null,
                selectedTextEditId = null,
                selectedEmbeddedImageId = null,
                selectedLinkId = null,
                selectedRedactionId = null
            )
        }
    }

    fun selectAnnotationTool(tool: AnnotationTool) {
        val defaultColor = when (tool) {
            AnnotationTool.HIGHLIGHT -> 0xFFFACC15L
            AnnotationTool.UNDERLINE -> 0xFF2563EBL
            AnnotationTool.STRIKETHROUGH -> 0xFFE11D48L
            AnnotationTool.INK, AnnotationTool.STAMP -> 0xFFE11D48L
            AnnotationTool.RECTANGLE, AnnotationTool.ELLIPSE, AnnotationTool.LINE, AnnotationTool.ARROW -> 0xFF2563EBL
            AnnotationTool.TEXT_BOX, AnnotationTool.EDIT_TEXT, AnnotationTool.ADD_TEXT -> 0xFF0F172AL
            AnnotationTool.STICKY_NOTE -> 0xFFF59E0BL
            AnnotationTool.REDACT -> 0xFF0F172AL
            else -> _uiState.value.activeColorArgb
        }
        _uiState.update {
            it.copy(
                activeTool = if (it.activeTool == tool && tool != AnnotationTool.IMAGE && tool != AnnotationTool.SIGNATURE) {
                    AnnotationTool.NONE
                } else {
                    tool
                },
                activeColorArgb = defaultColor,
                selectedAnnotationId = null,
                selectedTextEditId = null,
                selectedEmbeddedImageId = null,
                selectedLinkId = null,
                selectedRedactionId = null,
                textSelectMode = false
            )
        }
    }

    fun setActiveColor(argb: Long) {
        _uiState.update { it.copy(activeColorArgb = argb) }
    }

    fun cycleStrokeWidth() {
        val next = when (_uiState.value.activeStrokeWidthPt) {
            2.5f -> 4.5f
            4.5f -> 7.0f
            else -> 2.5f
        }
        _uiState.update { it.copy(activeStrokeWidthPt = next) }
    }

    fun openStampDialog() {
        _uiState.update { it.copy(showStampDialog = true) }
    }

    fun dismissStampDialog() {
        _uiState.update { it.copy(showStampDialog = false) }
    }

    fun selectStampPreset(label: String) {
        _uiState.update {
            it.copy(
                selectedStampLabel = label,
                activeTool = AnnotationTool.STAMP,
                activeColorArgb = 0xFFD92D46L,
                showStampDialog = false,
                snackbarMessage = "Tap any page to place '$label' stamp"
            )
        }
    }

    fun openSignatureDialog() {
        _uiState.update { it.copy(showSignatureDialog = true) }
    }

    fun dismissSignatureDialog() {
        _uiState.update { it.copy(showSignatureDialog = false) }
    }

    fun openInsertImageChoiceDialog() {
        _uiState.update { it.copy(showInsertImageChoiceDialog = true) }
    }

    fun dismissInsertImageChoiceDialog() {
        _uiState.update { it.copy(showInsertImageChoiceDialog = false) }
    }

    fun createInsertImageTempUri(): Uri = repository.createInsertImageTempUri()

    fun importCapturedPhotoForPlacement(uri: Uri) {
        importPickedImageForPlacement(uri, asSignature = false)
    }

    fun importPickedImageForPlacement(uri: Uri, asSignature: Boolean) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, busyLabel = "Importing image…") }
            repository.importImageUriToLocal(uri)
                .onSuccess { path ->
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            busyLabel = "",
                            pendingImagePath = path,
                            pendingIsSignature = asSignature,
                            showSignatureDialog = false,
                            activeTool = if (asSignature) AnnotationTool.SIGNATURE else AnnotationTool.IMAGE,
                            snackbarMessage = if (asSignature) "Tap page to place signature" else "Tap page to place image"
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            busyLabel = "",
                            errorMessage = err.localizedMessage ?: "Failed to import image."
                        )
                    }
                }
        }
    }

    fun saveAndPrepareSignaturePlacement(name: String, bitmap: Bitmap) {
        viewModelScope.launch {
            repository.saveBitmapAsSignature(name, bitmap)
                .onSuccess { saved ->
                    val updatedList = repository.loadSavedSignatures()
                    _uiState.update {
                        it.copy(
                            savedSignatures = updatedList,
                            pendingImagePath = saved.imagePath,
                            pendingIsSignature = true,
                            showSignatureDialog = false,
                            activeTool = AnnotationTool.SIGNATURE,
                            snackbarMessage = "Tap page to place signature"
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(errorMessage = err.localizedMessage ?: "Could not save signature.") }
                }
        }
    }

    fun selectSavedSignature(sig: SavedSignature) {
        _uiState.update {
            it.copy(
                pendingImagePath = sig.imagePath,
                pendingIsSignature = true,
                showSignatureDialog = false,
                activeTool = AnnotationTool.SIGNATURE,
                snackbarMessage = "Tap page to place signature"
            )
        }
    }

    fun deleteSavedSignature(sigId: String) {
        viewModelScope.launch {
            val remaining = repository.deleteSavedSignature(sigId)
            _uiState.update { it.copy(savedSignatures = remaining) }
        }
    }

    fun addAnnotation(annotation: PdfAnnotation) {
        updateActiveTab { UndoRedoEngine.executeAction(it, PdfEditAction.AddAnnotation(annotation)) }
        _uiState.update {
            it.copy(
                selectedAnnotationId = annotation.id,
                selectedTextEditId = null,
                selectedEmbeddedImageId = null,
                selectedLinkId = null
            )
        }
        scheduleSessionSave()
    }

    fun selectAnnotation(annotation: PdfAnnotation?) {
        if (annotation is PdfAnnotation.StickyNote) {
            _uiState.update {
                it.copy(
                    selectedAnnotationId = annotation.id,
                    selectedTextEditId = null,
                    selectedEmbeddedImageId = null,
                    selectedLinkId = null,
                    editingStickyNote = annotation
                )
            }
        } else if (annotation is PdfAnnotation.TextBox) {
            _uiState.update {
                it.copy(
                    selectedAnnotationId = annotation.id,
                    selectedTextEditId = null,
                    selectedEmbeddedImageId = null,
                    selectedLinkId = null,
                    editingTextBox = annotation
                )
            }
        } else {
            _uiState.update {
                it.copy(
                    selectedAnnotationId = annotation?.id,
                    selectedTextEditId = null,
                    selectedEmbeddedImageId = null,
                    selectedLinkId = null
                )
            }
        }
    }

    fun selectTextBlockEdit(edit: PdfTextBlockEdit) {
        _uiState.update {
            it.copy(
                selectedAnnotationId = null,
                selectedTextEditId = edit.id,
                selectedEmbeddedImageId = null,
                selectedLinkId = null,
                editingTextBlock = edit
            )
        }
    }

    fun selectEmbeddedImage(img: PdfEmbeddedImageItem?) {
        _uiState.update {
            it.copy(
                selectedAnnotationId = null,
                selectedTextEditId = null,
                selectedEmbeddedImageId = img?.id,
                selectedLinkId = null
            )
        }
    }

    fun updateImageItemBounds(item: PdfAnnotation.ImageItem, newBounds: NormalizedRect) {
        val clamped = clampBounds(newBounds)
        if (clamped == item.bounds) return
        val updated = item.copy(bounds = clamped)
        updateActiveTab { UndoRedoEngine.executeAction(it, PdfEditAction.UpdateAnnotation(item, updated)) }
        _uiState.update {
            it.copy(
                selectedAnnotationId = updated.id,
                selectedTextEditId = null,
                selectedEmbeddedImageId = null,
                selectedLinkId = null
            )
        }
        scheduleSessionSave()
    }

    fun updateEmbeddedImageBounds(item: PdfEmbeddedImageItem, newBounds: NormalizedRect) {
        val clamped = clampBounds(newBounds)
        if (clamped == item.currentBounds) return
        val updated = item.copy(currentBounds = clamped)
        updateActiveTab { UndoRedoEngine.executeAction(it, PdfEditAction.UpdateEmbeddedImage(item, updated)) }
        _uiState.update {
            it.copy(
                selectedAnnotationId = null,
                selectedTextEditId = null,
                selectedEmbeddedImageId = updated.id,
                selectedLinkId = null,
                selectedRedactionId = null
            )
        }
        scheduleSessionSave()
    }

    fun updateTextBoxBounds(item: PdfAnnotation.TextBox, newBounds: NormalizedRect) {
        val clamped = clampBounds(newBounds)
        if (clamped == item.bounds) return
        val updated = item.copy(bounds = clamped)
        updateActiveTab { UndoRedoEngine.executeAction(it, PdfEditAction.UpdateAnnotation(item, updated)) }
        _uiState.update {
            it.copy(
                selectedAnnotationId = updated.id,
                selectedTextEditId = null,
                selectedEmbeddedImageId = null,
                selectedLinkId = null,
                selectedRedactionId = null
            )
        }
        scheduleSessionSave()
    }

    fun updateStampBounds(item: PdfAnnotation.Stamp, newBounds: NormalizedRect) {
        val clamped = clampBounds(newBounds)
        if (clamped == item.bounds) return
        val updated = item.copy(bounds = clamped)
        updateActiveTab { UndoRedoEngine.executeAction(it, PdfEditAction.UpdateAnnotation(item, updated)) }
        _uiState.update {
            it.copy(
                selectedAnnotationId = updated.id,
                selectedTextEditId = null,
                selectedEmbeddedImageId = null,
                selectedLinkId = null,
                selectedRedactionId = null
            )
        }
        scheduleSessionSave()
    }

    fun updateShapeEndpoints(item: PdfAnnotation.Shape, newStart: NormalizedPoint, newEnd: NormalizedPoint) {
        val s = NormalizedPoint(newStart.x.coerceIn(0f, 1f), newStart.y.coerceIn(0f, 1f))
        val e = NormalizedPoint(newEnd.x.coerceIn(0f, 1f), newEnd.y.coerceIn(0f, 1f))
        if (s == item.start && e == item.end) return
        val updated = item.copy(start = s, end = e)
        updateActiveTab { UndoRedoEngine.executeAction(it, PdfEditAction.UpdateAnnotation(item, updated)) }
        _uiState.update {
            it.copy(
                selectedAnnotationId = updated.id,
                selectedTextEditId = null,
                selectedEmbeddedImageId = null,
                selectedLinkId = null,
                selectedRedactionId = null
            )
        }
        scheduleSessionSave()
    }

    fun updateTextEditBounds(item: PdfTextBlockEdit, newBounds: NormalizedRect) {
        val clamped = clampBounds(newBounds)
        if (clamped == item.currentBounds) return
        val updated = item.copy(currentBounds = clamped)
        updateActiveTab { UndoRedoEngine.executeAction(it, PdfEditAction.UpdateTextEdit(item, updated)) }
        _uiState.update {
            it.copy(
                selectedAnnotationId = null,
                selectedTextEditId = updated.id,
                selectedEmbeddedImageId = null,
                selectedLinkId = null,
                selectedRedactionId = null
            )
        }
        scheduleSessionSave()
    }

    fun updateRedactionBounds(item: RedactionMark, newBounds: NormalizedRect) {
        val clamped = clampBounds(newBounds)
        if (clamped == item.bounds) return
        val updated = item.copy(bounds = clamped)
        updateActiveTab { UndoRedoEngine.executeAction(it, PdfEditAction.UpdateRedactionMark(item, updated)) }
        _uiState.update {
            it.copy(
                selectedAnnotationId = null,
                selectedTextEditId = null,
                selectedEmbeddedImageId = null,
                selectedLinkId = null,
                selectedRedactionId = updated.id
            )
        }
        scheduleSessionSave()
    }

    fun clearSelectedAnnotation() {
        _uiState.update {
            it.copy(
                selectedAnnotationId = null,
                selectedTextEditId = null,
                selectedEmbeddedImageId = null,
                selectedLinkId = null,
                selectedRedactionId = null
            )
        }
    }

    fun deleteSelectedAnnotation() {
        val state = _uiState.value
        val ann = state.selectedAnnotation
        val txt = state.selectedTextEdit
        val emb = state.selectedEmbeddedImage
        val link = state.selectedLink
        val redaction = state.selectedRedaction

        when {
            ann != null -> {
                updateActiveTab { UndoRedoEngine.executeAction(it, PdfEditAction.RemoveAnnotation(ann)) }
            }
            txt != null -> {
                updateActiveTab { UndoRedoEngine.executeAction(it, PdfEditAction.RemoveTextEdit(txt)) }
            }
            emb != null -> {
                val updated = emb.copy(deleted = true)
                updateActiveTab { UndoRedoEngine.executeAction(it, PdfEditAction.UpdateEmbeddedImage(emb, updated)) }
            }
            link != null -> {
                if (link.isCustomCreated) {
                    updateActiveTab { UndoRedoEngine.executeAction(it, PdfEditAction.RemoveLink(link)) }
                } else {
                    updateActiveTab {
                        UndoRedoEngine.executeAction(it, PdfEditAction.UpdateLink(link, link.copy(deleted = true)))
                    }
                }
            }
            redaction != null -> {
                updateActiveTab { UndoRedoEngine.executeAction(it, PdfEditAction.RemoveRedactionMark(redaction)) }
            }
            else -> return
        }
        clearSelectedAnnotation()
        scheduleSessionSave()
    }

    fun moveSelectedItem(dx: Float, dy: Float) {
        val state = _uiState.value
        val redaction = state.selectedRedaction
        if (redaction != null) {
            updateRedactionBounds(redaction, shiftBounds(redaction.bounds, dx, dy))
            return
        }
        val emb = state.selectedEmbeddedImage
        if (emb != null) {
            updateEmbeddedImageBounds(emb, shiftBounds(emb.currentBounds, dx, dy))
            return
        }
        val txt = state.selectedTextEdit
        if (txt != null) {
            val updated = txt.copy(currentBounds = shiftBounds(txt.currentBounds, dx, dy))
            updateActiveTab { UndoRedoEngine.executeAction(it, PdfEditAction.UpdateTextEdit(txt, updated)) }
            scheduleSessionSave()
            return
        }
        val ann = state.selectedAnnotation ?: return
        val updated: PdfAnnotation = when (ann) {
            is PdfAnnotation.ImageItem -> ann.copy(bounds = shiftBounds(ann.bounds, dx, dy))
            is PdfAnnotation.Stamp -> ann.copy(bounds = shiftBounds(ann.bounds, dx, dy))
            is PdfAnnotation.TextBox -> ann.copy(bounds = shiftBounds(ann.bounds, dx, dy))
            is PdfAnnotation.Shape -> ann.copy(
                start = NormalizedPoint((ann.start.x + dx).coerceIn(0f, 1f), (ann.start.y + dy).coerceIn(0f, 1f)),
                end = NormalizedPoint((ann.end.x + dx).coerceIn(0f, 1f), (ann.end.y + dy).coerceIn(0f, 1f))
            )
            else -> return
        }
        updateActiveTab { UndoRedoEngine.executeAction(it, PdfEditAction.UpdateAnnotation(ann, updated)) }
        scheduleSessionSave()
    }

    fun resizeSelectedAnnotation(scaleFactor: Float) {
        val state = _uiState.value
        val redaction = state.selectedRedaction
        if (redaction != null) {
            updateRedactionBounds(redaction, scaleBounds(redaction.bounds, scaleFactor))
            return
        }
        val emb = state.selectedEmbeddedImage
        if (emb != null) {
            updateEmbeddedImageBounds(emb, scaleBounds(emb.currentBounds, scaleFactor))
            return
        }
        val txt = state.selectedTextEdit
        if (txt != null) {
            val updated = txt.copy(
                currentBounds = scaleBounds(txt.currentBounds, scaleFactor),
                fontSizePt = (txt.fontSizePt * scaleFactor).coerceIn(7f, 48f)
            )
            updateActiveTab { UndoRedoEngine.executeAction(it, PdfEditAction.UpdateTextEdit(txt, updated)) }
            scheduleSessionSave()
            return
        }
        val ann = state.selectedAnnotation ?: return
        val updated: PdfAnnotation = when (ann) {
            is PdfAnnotation.ImageItem -> ann.copy(bounds = scaleBounds(ann.bounds, scaleFactor))
            is PdfAnnotation.Stamp -> ann.copy(bounds = scaleBounds(ann.bounds, scaleFactor))
            is PdfAnnotation.TextBox -> ann.copy(
                bounds = scaleBounds(ann.bounds, scaleFactor),
                fontSizePt = (ann.fontSizePt * scaleFactor).coerceIn(8f, 40f)
            )
            else -> return
        }
        updateActiveTab { UndoRedoEngine.executeAction(it, PdfEditAction.UpdateAnnotation(ann, updated)) }
        scheduleSessionSave()
    }

    private fun shiftBounds(b: NormalizedRect, dx: Float, dy: Float): NormalizedRect {
        val w = b.right - b.left
        val h = b.bottom - b.top
        val newL = (b.left + dx).coerceIn(0f, max(0f, 1f - w))
        val newT = (b.top + dy).coerceIn(0f, max(0f, 1f - h))
        return NormalizedRect(newL, newT, (newL + w).coerceAtMost(1f), (newT + h).coerceAtMost(1f))
    }

    private fun clampBounds(b: NormalizedRect): NormalizedRect {
        val w = (b.right - b.left).coerceIn(0.03f, 0.98f)
        val h = (b.bottom - b.top).coerceIn(0.02f, 0.98f)
        val l = b.left.coerceIn(0f, 1f - w)
        val t = b.top.coerceIn(0f, 1f - h)
        return NormalizedRect(l, t, l + w, t + h)
    }

    private fun scaleBounds(b: NormalizedRect, factor: Float): NormalizedRect {
        val cx = (b.left + b.right) / 2f
        val cy = (b.top + b.bottom) / 2f
        val halfW = ((b.right - b.left) / 2f * factor).coerceIn(0.04f, 0.48f)
        val halfH = ((b.bottom - b.top) / 2f * factor).coerceIn(0.02f, 0.45f)
        return NormalizedRect(
            left = (cx - halfW).coerceIn(0f, 0.96f),
            top = (cy - halfH).coerceIn(0f, 0.96f),
            right = (cx + halfW).coerceIn(0.04f, 1f),
            bottom = (cy + halfH).coerceIn(0.04f, 1f)
        )
    }

    fun handlePagePlacementTap(pageIndex: Int, normX: Float, normY: Float) {
        val state = _uiState.value
        val pt = NormalizedPoint(normX, normY)
        when (state.activeTool) {
            AnnotationTool.EDIT_TEXT -> tapToEditExistingTextAt(pageIndex, normX, normY)
            AnnotationTool.ADD_TEXT -> {
                _uiState.update { it.copy(pendingNewTextPlacement = pageIndex to pt) }
            }
            AnnotationTool.TEXT_BOX -> {
                _uiState.update { it.copy(pendingTextBoxPlacement = pageIndex to pt) }
            }
            AnnotationTool.STICKY_NOTE -> {
                _uiState.update { it.copy(pendingStickyPlacement = pageIndex to pt) }
            }
            AnnotationTool.STAMP -> {
                val bounds = centeredBounds(normX, normY, 0.28f, 0.065f)
                val stamp = PdfAnnotation.Stamp(
                    id = UUID.randomUUID().toString(),
                    pageIndex = pageIndex,
                    bounds = bounds,
                    label = state.selectedStampLabel,
                    colorArgb = state.activeColorArgb
                )
                addAnnotation(stamp)
                _uiState.update { it.copy(activeTool = AnnotationTool.NONE) }
            }
            AnnotationTool.IMAGE, AnnotationTool.SIGNATURE -> {
                val path = state.pendingImagePath
                if (path == null) {
                    if (state.activeTool == AnnotationTool.SIGNATURE) openSignatureDialog()
                    return
                }
                val isSig = state.pendingIsSignature || state.activeTool == AnnotationTool.SIGNATURE
                val bounds = centeredBounds(normX, normY, if (isSig) 0.28f else 0.34f, if (isSig) 0.09f else 0.22f)
                val imgAnn = PdfAnnotation.ImageItem(
                    id = UUID.randomUUID().toString(),
                    pageIndex = pageIndex,
                    bounds = bounds,
                    imagePath = path,
                    isSignature = isSig
                )
                addAnnotation(imgAnn)
                _uiState.update {
                    it.copy(
                        pendingImagePath = null,
                        activeTool = AnnotationTool.NONE
                    )
                }
            }
            AnnotationTool.FORM_TEXT -> {
                _uiState.update { it.copy(pendingNewFormField = Triple(pageIndex, pt, FormFieldType.TEXT)) }
            }
            AnnotationTool.FORM_CHECKBOX -> {
                val field = PdfFormFieldItem(
                    id = UUID.randomUUID().toString(),
                    name = "CheckBox",
                    pageIndex = pageIndex,
                    type = FormFieldType.CHECKBOX,
                    bounds = centeredBounds(normX, normY, 0.045f, 0.035f),
                    checked = false,
                    isCustomCreated = true
                )
                updateActiveTab { UndoRedoEngine.executeAction(it, PdfEditAction.AddFormField(field)) }
                _uiState.update { it.copy(activeTool = AnnotationTool.NONE, snackbarMessage = "Added checkbox field") }
                scheduleSessionSave()
            }
            AnnotationTool.FORM_RADIO -> {
                _uiState.update { it.copy(pendingNewFormField = Triple(pageIndex, pt, FormFieldType.RADIO)) }
            }
            AnnotationTool.FORM_DROPDOWN -> {
                _uiState.update { it.copy(pendingNewFormField = Triple(pageIndex, pt, FormFieldType.DROPDOWN)) }
            }
            else -> {}
        }
    }

    private fun tapToEditExistingTextAt(pageIndex: Int, normX: Float, normY: Float) {
        val tab = _uiState.value.activeTab ?: return
        val existingEdit = tab.textBlockEdits.lastOrNull { edit ->
            edit.pageIndex == pageIndex &&
                normX >= edit.currentBounds.left - 0.015f &&
                normX <= edit.currentBounds.right + 0.015f &&
                normY >= edit.currentBounds.top - 0.015f &&
                normY <= edit.currentBounds.bottom + 0.015f
        }
        if (existingEdit != null) {
            selectTextBlockEdit(existingEdit)
            return
        }

        val key = "${tab.id}_$pageIndex"
        viewModelScope.launch {
            var words = _uiState.value.pageWordsMap[key]
            if (words == null) {
                words = withContext(Dispatchers.IO) {
                    runCatching { PdfEngine.extractPageWords(File(tab.workingFilePath), pageIndex) }
                        .getOrDefault(emptyList())
                }
                _uiState.update { it.copy(pageWordsMap = it.pageWordsMap + (key to words)) }
            }
            if (words.isEmpty()) {
                _uiState.update {
                    it.copy(snackbarMessage = "No editable PDF text layer on page ${pageIndex + 1}; use Add Text instead")
                }
                return@launch
            }
            val pageHeight = tab.pageSizes.getOrNull(pageIndex)?.heightPt ?: 792f
            val lineBlocks = PdfContentEditEngine.groupWordsIntoLineBlocks(words, pageHeight)
            val hitBlock = lineBlocks.firstOrNull { line ->
                normX >= line.bounds.left - 0.02f &&
                    normX <= line.bounds.right + 0.02f &&
                    normY >= line.bounds.top - 0.018f &&
                    normY <= line.bounds.bottom + 0.018f
            }
            if (hitBlock == null) {
                _uiState.update {
                    it.copy(snackbarMessage = "Tap directly on a line of text to edit it, or switch to Add Text")
                }
                return@launch
            }
            val draft = PdfTextBlockEdit(
                id = UUID.randomUUID().toString(),
                pageIndex = pageIndex,
                originalBounds = hitBlock.bounds,
                currentBounds = hitBlock.bounds,
                originalText = hitBlock.text,
                newText = hitBlock.text,
                fontFamily = PdfFontFamily.HELVETICA,
                fontSizePt = hitBlock.estimatedFontSizePt,
                colorArgb = 0xFF0F172AL,
                isNewText = false
            )
            _uiState.update { it.copy(editingTextBlock = draft) }
        }
    }

    fun saveTextBlockDialog(
        newText: String,
        fontFamily: PdfFontFamily,
        fontSizePt: Float,
        colorArgb: Long
    ) {
        val state = _uiState.value
        val tab = state.activeTab ?: return
        val editing = state.editingTextBlock
        if (editing != null) {
            val isCommitted = tab.textBlockEdits.any { it.id == editing.id }
            val updated = editing.copy(
                newText = newText,
                fontFamily = fontFamily,
                fontSizePt = fontSizePt,
                colorArgb = colorArgb
            )
            if (isCommitted) {
                updateActiveTab { UndoRedoEngine.executeAction(it, PdfEditAction.UpdateTextEdit(editing, updated)) }
            } else {
                updateActiveTab { UndoRedoEngine.executeAction(it, PdfEditAction.AddTextEdit(updated)) }
            }
            _uiState.update {
                it.copy(
                    editingTextBlock = null,
                    selectedTextEditId = updated.id
                )
            }
            scheduleSessionSave()
            return
        }

        val pending = state.pendingNewTextPlacement ?: return
        val bounds = centeredBounds(pending.second.x, pending.second.y, 0.36f, 0.06f)
        val created = PdfTextBlockEdit(
            id = UUID.randomUUID().toString(),
            pageIndex = pending.first,
            originalBounds = bounds,
            currentBounds = bounds,
            originalText = "",
            newText = newText,
            fontFamily = fontFamily,
            fontSizePt = fontSizePt,
            colorArgb = colorArgb,
            isNewText = true
        )
        updateActiveTab { UndoRedoEngine.executeAction(it, PdfEditAction.AddTextEdit(created)) }
        _uiState.update {
            it.copy(
                pendingNewTextPlacement = null,
                selectedTextEditId = created.id,
                activeTool = AnnotationTool.NONE
            )
        }
        scheduleSessionSave()
    }

    fun deleteEditingTextBlock() {
        val editing = _uiState.value.editingTextBlock ?: return
        updateActiveTab { UndoRedoEngine.executeAction(it, PdfEditAction.RemoveTextEdit(editing)) }
        _uiState.update { it.copy(editingTextBlock = null, selectedTextEditId = null) }
        scheduleSessionSave()
    }

    fun dismissTextBlockDialog() {
        _uiState.update { it.copy(editingTextBlock = null, pendingNewTextPlacement = null) }
    }

    fun openHeaderFooterDialog() {
        _uiState.update { it.copy(showHeaderFooterDialog = true) }
    }

    fun dismissHeaderFooterDialog() {
        _uiState.update { it.copy(showHeaderFooterDialog = false) }
    }

    fun applyHeaderFooter(config: HeaderFooterConfig) {
        val tab = _uiState.value.activeTab ?: return
        updateActiveTab { UndoRedoEngine.executeAction(it, PdfEditAction.SetHeaderFooter(tab.headerFooter, config)) }
        _uiState.update {
            it.copy(
                showHeaderFooterDialog = false,
                snackbarMessage = if (config.hasAnyContent) "Updated headers, footers & Bates numbering" else "Cleared headers & footers"
            )
        }
        scheduleSessionSave()
    }

    fun openWatermarkDialog() {
        _uiState.update { it.copy(showWatermarkDialog = true) }
    }

    fun dismissWatermarkDialog() {
        _uiState.update { it.copy(showWatermarkDialog = false) }
    }

    fun applyWatermark(config: WatermarkConfig) {
        val tab = _uiState.value.activeTab ?: return
        updateActiveTab { UndoRedoEngine.executeAction(it, PdfEditAction.SetWatermark(tab.watermark, config)) }
        _uiState.update {
            it.copy(
                showWatermarkDialog = false,
                snackbarMessage = if (config.enabled) "Applied watermark '${config.text}'" else "Watermark removed"
            )
        }
        scheduleSessionSave()
    }

    fun openBackgroundDialog() {
        _uiState.update { it.copy(showBackgroundDialog = true) }
    }

    fun dismissBackgroundDialog() {
        _uiState.update { it.copy(showBackgroundDialog = false) }
    }

    fun applyBackground(config: BackgroundConfig) {
        val tab = _uiState.value.activeTab ?: return
        updateActiveTab { UndoRedoEngine.executeAction(it, PdfEditAction.SetBackground(tab.background, config)) }
        _uiState.update {
            it.copy(
                showBackgroundDialog = false,
                snackbarMessage = if (config.enabled) "Applied page background tint" else "Background removed"
            )
        }
        scheduleSessionSave()
    }

    fun openCropDialog() {
        _uiState.update { it.copy(showCropDialog = true) }
    }

    fun dismissCropDialog() {
        _uiState.update { it.copy(showCropDialog = false) }
    }

    fun insertBlankPageAfterCurrent() {
        val tab = _uiState.value.activeTab ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, busyLabel = "Inserting blank page…") }
            repository.insertBlankPageSnapshot(tab, tab.currentPage)
                .onSuccess { snapshotAction ->
                    bitmapRenderer.evictTab(tab.id)
                    updateActiveTab { UndoRedoEngine.executeAction(it, snapshotAction) }
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            busyLabel = "",
                            pageWordsMap = it.pageWordsMap.filterKeys { k -> !k.startsWith("${tab.id}_") },
                            pageJumpRequest = PageJumpRequest(snapshotAction.newCurrentPage),
                            snackbarMessage = "Inserted blank page after page ${tab.currentPage + 1}"
                        )
                    }
                    scheduleSessionSave()
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(isBusy = false, busyLabel = "", errorMessage = err.localizedMessage ?: "Insert failed.")
                    }
                }
        }
    }

    fun deleteCurrentPage() {
        val tab = _uiState.value.activeTab ?: return
        if (tab.pageCount <= 1) {
            showTransientMessage("Cannot delete the last remaining page")
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, busyLabel = "Deleting page…") }
            repository.deletePageSnapshot(tab, tab.currentPage)
                .onSuccess { snapshotAction ->
                    bitmapRenderer.evictTab(tab.id)
                    updateActiveTab { UndoRedoEngine.executeAction(it, snapshotAction) }
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            busyLabel = "",
                            pageWordsMap = it.pageWordsMap.filterKeys { k -> !k.startsWith("${tab.id}_") },
                            pageJumpRequest = PageJumpRequest(snapshotAction.newCurrentPage),
                            snackbarMessage = "Deleted page ${tab.currentPage + 1}"
                        )
                    }
                    scheduleSessionSave()
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(isBusy = false, busyLabel = "", errorMessage = err.localizedMessage ?: "Delete failed.")
                    }
                }
        }
    }

    fun replaceCurrentPageFromUri(uri: Uri) {
        val tab = _uiState.value.activeTab ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, busyLabel = "Replacing page…") }
            repository.replacePageSnapshot(tab, tab.currentPage, uri)
                .onSuccess { snapshotAction ->
                    bitmapRenderer.evictTab(tab.id)
                    updateActiveTab { UndoRedoEngine.executeAction(it, snapshotAction) }
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            busyLabel = "",
                            pageWordsMap = it.pageWordsMap.filterKeys { k -> !k.startsWith("${tab.id}_") },
                            snackbarMessage = "Replaced page ${tab.currentPage + 1}"
                        )
                    }
                    scheduleSessionSave()
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(isBusy = false, busyLabel = "", errorMessage = err.localizedMessage ?: "Replace failed.")
                    }
                }
        }
    }

    fun cropPages(
        applyToAll: Boolean,
        leftInset: Float,
        topInset: Float,
        rightInset: Float,
        bottomInset: Float
    ) {
        val tab = _uiState.value.activeTab ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, busyLabel = "Cropping pages…", showCropDialog = false) }
            repository.cropPagesSnapshot(
                tab = tab,
                pageIndexOrNull = if (applyToAll) null else tab.currentPage,
                leftInset = leftInset,
                topInset = topInset,
                rightInset = rightInset,
                bottomInset = bottomInset
            ).onSuccess { snapshotAction ->
                bitmapRenderer.evictTab(tab.id)
                updateActiveTab { UndoRedoEngine.executeAction(it, snapshotAction) }
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        busyLabel = "",
                        pageWordsMap = it.pageWordsMap.filterKeys { k -> !k.startsWith("${tab.id}_") },
                        snackbarMessage = if (applyToAll) "Cropped all pages" else "Cropped page ${tab.currentPage + 1}"
                    )
                }
                scheduleSessionSave()
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isBusy = false, busyLabel = "", errorMessage = err.localizedMessage ?: "Crop failed.")
                }
            }
        }
    }

    fun startAddLinkWithBounds(pageIndex: Int, bounds: NormalizedRect) {
        _uiState.update {
            it.copy(
                pendingNewLinkBounds = pageIndex to clampBounds(bounds),
                editingLink = null
            )
        }
    }

    fun onTapExistingLink(link: PdfLinkItem, followInViewMode: Boolean) {
        if (followInViewMode) {
            when (val target = link.target) {
                is LinkTarget.ExternalUrl -> {
                    _uiState.update { it.copy(openUrlEvent = OpenUrlEvent(target.url)) }
                }
                is LinkTarget.InternalPage -> {
                    setCurrentPage(target.targetPageIndex, requestScroll = true)
                }
            }
        } else {
            _uiState.update {
                it.copy(
                    selectedAnnotationId = null,
                    selectedTextEditId = null,
                    selectedEmbeddedImageId = null,
                    selectedLinkId = link.id,
                    editingLink = link
                )
            }
        }
    }

    fun consumeOpenUrlEvent() {
        _uiState.update { it.copy(openUrlEvent = null) }
    }

    fun saveLinkDialog(label: String, target: LinkTarget) {
        val state = _uiState.value
        val editing = state.editingLink
        if (editing != null) {
            val updated = editing.copy(label = label, target = target)
            updateActiveTab { UndoRedoEngine.executeAction(it, PdfEditAction.UpdateLink(editing, updated)) }
            _uiState.update { it.copy(editingLink = null, selectedLinkId = updated.id) }
            scheduleSessionSave()
            return
        }
        val pending = state.pendingNewLinkBounds ?: return
        val newLink = PdfLinkItem(
            id = UUID.randomUUID().toString(),
            pageIndex = pending.first,
            bounds = pending.second,
            label = label,
            target = target,
            isCustomCreated = true
        )
        updateActiveTab { UndoRedoEngine.executeAction(it, PdfEditAction.AddLink(newLink)) }
        _uiState.update {
            it.copy(
                pendingNewLinkBounds = null,
                selectedLinkId = newLink.id,
                activeTool = AnnotationTool.NONE,
                snackbarMessage = "Added link"
            )
        }
        scheduleSessionSave()
    }

    fun deleteEditingLink() {
        val link = _uiState.value.editingLink ?: return
        if (link.isCustomCreated) {
            updateActiveTab { UndoRedoEngine.executeAction(it, PdfEditAction.RemoveLink(link)) }
        } else {
            updateActiveTab { UndoRedoEngine.executeAction(it, PdfEditAction.UpdateLink(link, link.copy(deleted = true))) }
        }
        _uiState.update { it.copy(editingLink = null, selectedLinkId = null) }
        scheduleSessionSave()
    }

    fun dismissLinkDialog() {
        _uiState.update { it.copy(editingLink = null, pendingNewLinkBounds = null) }
    }

    fun saveTextBoxDialog(text: String, fontSizePt: Float) {
        val state = _uiState.value
        val editing = state.editingTextBox
        if (editing != null) {
            val updated = editing.copy(text = text, fontSizePt = fontSizePt, colorArgb = state.activeColorArgb)
            updateActiveTab { UndoRedoEngine.executeAction(it, PdfEditAction.UpdateAnnotation(editing, updated)) }
            _uiState.update { it.copy(editingTextBox = null) }
            scheduleSessionSave()
            return
        }
        val pending = state.pendingTextBoxPlacement ?: return
        val bounds = centeredBounds(pending.second.x, pending.second.y, 0.34f, 0.08f)
        val ann = PdfAnnotation.TextBox(
            id = UUID.randomUUID().toString(),
            pageIndex = pending.first,
            bounds = bounds,
            text = text,
            colorArgb = state.activeColorArgb,
            fontSizePt = fontSizePt
        )
        addAnnotation(ann)
        _uiState.update { it.copy(pendingTextBoxPlacement = null, activeTool = AnnotationTool.NONE) }
    }

    fun deleteEditingTextBox() {
        val editing = _uiState.value.editingTextBox ?: return
        updateActiveTab { UndoRedoEngine.executeAction(it, PdfEditAction.RemoveAnnotation(editing)) }
        _uiState.update { it.copy(editingTextBox = null, selectedAnnotationId = null) }
        scheduleSessionSave()
    }

    fun dismissTextBoxDialog() {
        _uiState.update { it.copy(pendingTextBoxPlacement = null, editingTextBox = null) }
    }

    fun saveStickyNoteDialog(comment: String) {
        val state = _uiState.value
        val editing = state.editingStickyNote
        if (editing != null) {
            val updated = editing.copy(comment = comment)
            updateActiveTab { UndoRedoEngine.executeAction(it, PdfEditAction.UpdateAnnotation(editing, updated)) }
            _uiState.update { it.copy(editingStickyNote = null) }
            scheduleSessionSave()
            return
        }
        val pending = state.pendingStickyPlacement ?: return
        val ann = PdfAnnotation.StickyNote(
            id = UUID.randomUUID().toString(),
            pageIndex = pending.first,
            position = pending.second,
            comment = comment,
            colorArgb = state.activeColorArgb
        )
        addAnnotation(ann)
        _uiState.update { it.copy(pendingStickyPlacement = null, activeTool = AnnotationTool.NONE) }
    }

    fun deleteEditingStickyNote() {
        val editing = _uiState.value.editingStickyNote ?: return
        updateActiveTab { UndoRedoEngine.executeAction(it, PdfEditAction.RemoveAnnotation(editing)) }
        _uiState.update { it.copy(editingStickyNote = null, selectedAnnotationId = null) }
        scheduleSessionSave()
    }

    fun dismissStickyNoteDialog() {
        _uiState.update { it.copy(pendingStickyPlacement = null, editingStickyNote = null) }
    }

    fun onTapFormField(field: PdfFormFieldItem) {
        when (field.type) {
            FormFieldType.CHECKBOX, FormFieldType.RADIO -> {
                val action = PdfEditAction.UpdateFormFieldValue(
                    fieldId = field.id,
                    previousValue = field.value,
                    previousChecked = field.checked,
                    newValue = if (!field.checked) (field.options.firstOrNull() ?: "Yes") else "",
                    newChecked = !field.checked
                )
                updateActiveTab { UndoRedoEngine.executeAction(it, action) }
                scheduleSessionSave()
            }
            FormFieldType.TEXT, FormFieldType.DROPDOWN -> {
                _uiState.update { it.copy(editingFormField = field) }
            }
        }
    }

    fun applyFormFieldFill(newValue: String) {
        val field = _uiState.value.editingFormField ?: return
        val action = PdfEditAction.UpdateFormFieldValue(
            fieldId = field.id,
            previousValue = field.value,
            previousChecked = field.checked,
            newValue = newValue,
            newChecked = field.checked
        )
        updateActiveTab { UndoRedoEngine.executeAction(it, action) }
        _uiState.update { it.copy(editingFormField = null) }
        scheduleSessionSave()
    }

    fun dismissFormFieldFillDialog() {
        _uiState.update { it.copy(editingFormField = null) }
    }

    fun createPendingFormField(name: String, options: List<String>) {
        val pending = _uiState.value.pendingNewFormField ?: return
        val (pageIndex, pt, type) = pending
        val (w, h) = when (type) {
            FormFieldType.CHECKBOX, FormFieldType.RADIO -> 0.045f to 0.035f
            FormFieldType.DROPDOWN -> 0.28f to 0.045f
            FormFieldType.TEXT -> 0.32f to 0.045f
        }
        val field = PdfFormFieldItem(
            id = UUID.randomUUID().toString(),
            name = name,
            pageIndex = pageIndex,
            type = type,
            bounds = centeredBounds(pt.x, pt.y, w, h),
            value = "",
            checked = false,
            options = options,
            isCustomCreated = true
        )
        updateActiveTab { UndoRedoEngine.executeAction(it, PdfEditAction.AddFormField(field)) }
        _uiState.update {
            it.copy(
                pendingNewFormField = null,
                activeTool = AnnotationTool.NONE,
                snackbarMessage = "Added ${type.name.lowercase()} field '$name'"
            )
        }
        scheduleSessionSave()
    }

    fun dismissNewFormFieldDialog() {
        _uiState.update { it.copy(pendingNewFormField = null) }
    }

    fun toggleFlattenForms() {
        val tab = _uiState.value.activeTab ?: return
        val next = !tab.flattenFormsOnExport
        updateActiveTab { UndoRedoEngine.executeAction(it, PdfEditAction.SetFlattenForms(tab.flattenFormsOnExport, next)) }
        _uiState.update {
            it.copy(
                snackbarMessage = if (next) "Forms will be flattened on export" else "Forms will remain editable on export"
            )
        }
        scheduleSessionSave()
    }

    private fun centeredBounds(cx: Float, cy: Float, width: Float, height: Float): NormalizedRect {
        val left = (cx - width / 2f).coerceIn(0.02f, 1f - width - 0.02f)
        val top = (cy - height / 2f).coerceIn(0.02f, 1f - height - 0.02f)
        return NormalizedRect(left, top, (left + width).coerceAtMost(0.98f), (top + height).coerceAtMost(0.98f))
    }

    fun setCurrentPage(pageIndex: Int, requestScroll: Boolean = false) {
        val tab = _uiState.value.activeTab ?: return
        val clamped = pageIndex.coerceIn(0, (tab.pageCount - 1).coerceAtLeast(0))
        if (tab.currentPage != clamped) {
            updateActiveTab { it.copy(currentPage = clamped) }
            scheduleSessionSave()
        }
        if (requestScroll) {
            _uiState.update { it.copy(pageJumpRequest = PageJumpRequest(clamped)) }
        }
    }

    fun nextPage() {
        val tab = _uiState.value.activeTab ?: return
        if (tab.currentPage < tab.pageCount - 1) {
            setCurrentPage(tab.currentPage + 1, requestScroll = true)
        }
    }

    fun previousPage() {
        val tab = _uiState.value.activeTab ?: return
        if (tab.currentPage > 0) {
            setCurrentPage(tab.currentPage - 1, requestScroll = true)
        }
    }

    fun setZoom(scale: Float) {
        val clamped = scale.coerceIn(0.4f, 4.0f)
        updateActiveTab { it.copy(zoomScale = clamped, zoomMode = ZoomMode.CUSTOM) }
        scheduleSessionSave()
    }

    fun zoomIn() {
        val current = _uiState.value.activeTab?.zoomScale ?: 1.0f
        setZoom(current + 0.25f)
    }

    fun zoomOut() {
        val current = _uiState.value.activeTab?.zoomScale ?: 1.0f
        setZoom(current - 0.25f)
    }

    fun resetZoom() {
        updateActiveTab { it.copy(zoomScale = 1.0f, zoomMode = ZoomMode.FIT_WIDTH) }
        scheduleSessionSave()
    }

    fun setZoomMode(mode: ZoomMode) {
        updateActiveTab {
            it.copy(
                zoomMode = mode,
                zoomScale = if (mode == ZoomMode.CUSTOM) it.zoomScale else 1.0f
            )
        }
        scheduleSessionSave()
    }

    fun setScrollMode(mode: ScrollMode) {
        updateActiveTab { it.copy(scrollMode = mode) }
        scheduleSessionSave()
    }

    fun rotateCurrentPage(deltaDegrees: Int) {
        val tab = _uiState.value.activeTab ?: return
        val pageIdx = tab.currentPage
        val prev = tab.extraRotationForPage(pageIdx)
        val next = PdfEngine.normalizeRotation(prev + deltaDegrees)
        val action = PdfEditAction.RotatePage(pageIdx, prev, next)
        updateActiveTab { UndoRedoEngine.executeAction(it, action) }
        scheduleSessionSave()
    }

    fun rotateAllPages(deltaDegrees: Int) {
        val tab = _uiState.value.activeTab ?: return
        val prevMap = tab.pageRotations
        val nextMap = mutableMapOf<Int, Int>()
        for (i in 0 until tab.pageCount) {
            val updated = PdfEngine.normalizeRotation((prevMap[i] ?: 0) + deltaDegrees)
            if (updated != 0) nextMap[i] = updated
        }
        val action = PdfEditAction.RotateAllPages(prevMap, nextMap)
        updateActiveTab { UndoRedoEngine.executeAction(it, action) }
        scheduleSessionSave()
    }

    fun addBookmarkOnCurrentPage(customTitle: String = "") {
        val tab = _uiState.value.activeTab ?: return
        val pageIdx = tab.currentPage
        val title = customTitle.trim().ifEmpty { "Bookmark · Page ${pageIdx + 1}" }
        val node = PdfBookmarkNode(
            id = UUID.randomUUID().toString(),
            title = title,
            pageIndex = pageIdx,
            level = 0,
            isUserAdded = true
        )
        updateActiveTab { UndoRedoEngine.executeAction(it, PdfEditAction.AddBookmark(node)) }
        _uiState.update { it.copy(snackbarMessage = "Added bookmark on page ${pageIdx + 1}") }
        scheduleSessionSave()
    }

    fun removeUserBookmark(bookmark: PdfBookmarkNode) {
        updateActiveTab { UndoRedoEngine.executeAction(it, PdfEditAction.RemoveBookmark(bookmark)) }
        scheduleSessionSave()
    }

    fun undo() {
        val tab = _uiState.value.activeTab ?: return
        val action = tab.undoStack.lastOrNull() ?: return
        if (action is PdfEditAction.ReplaceWorkingFileSnapshot) {
            bitmapRenderer.evictTab(tab.id)
        }
        updateActiveTab { UndoRedoEngine.undo(it) }
        _uiState.update { state ->
            state.copy(
                snackbarMessage = "Undid: ${action.label}",
                selectedAnnotationId = null,
                selectedTextEditId = null,
                selectedEmbeddedImageId = null,
                selectedLinkId = null,
                selectedRedactionId = null,
                pageWordsMap = if (action is PdfEditAction.ReplaceWorkingFileSnapshot) {
                    state.pageWordsMap.filterKeys { k -> !k.startsWith("${tab.id}_") }
                } else {
                    state.pageWordsMap
                }
            )
        }
        scheduleSessionSave()
    }

    fun redo() {
        val tab = _uiState.value.activeTab ?: return
        val action = tab.redoStack.lastOrNull() ?: return
        if (action is PdfEditAction.ReplaceWorkingFileSnapshot) {
            bitmapRenderer.evictTab(tab.id)
        }
        updateActiveTab { UndoRedoEngine.redo(it) }
        _uiState.update { state ->
            state.copy(
                snackbarMessage = "Redid: ${action.label}",
                selectedAnnotationId = null,
                selectedTextEditId = null,
                selectedEmbeddedImageId = null,
                selectedLinkId = null,
                selectedRedactionId = null,
                pageWordsMap = if (action is PdfEditAction.ReplaceWorkingFileSnapshot) {
                    state.pageWordsMap.filterKeys { k -> !k.startsWith("${tab.id}_") }
                } else {
                    state.pageWordsMap
                }
            )
        }
        scheduleSessionSave()
    }

    fun toggleSidebar(tab: SidebarTab? = null) {
        _uiState.update { state ->
            if (tab != null && state.sidebarOpen && state.sidebarTab == tab) {
                state.copy(sidebarOpen = false)
            } else if (tab != null) {
                state.copy(sidebarOpen = true, sidebarTab = tab)
            } else {
                state.copy(sidebarOpen = !state.sidebarOpen)
            }
        }
    }

    fun setSidebarTab(tab: SidebarTab) {
        _uiState.update { it.copy(sidebarTab = tab, sidebarOpen = true) }
    }

    fun setSidebarOpen(open: Boolean) {
        _uiState.update { it.copy(sidebarOpen = open) }
    }

    fun togglePropertiesPanel() {
        _uiState.update { it.copy(propertiesOpen = !it.propertiesOpen) }
    }

    fun setPropertiesOpen(open: Boolean) {
        _uiState.update { it.copy(propertiesOpen = open) }
    }

    fun toggleSearchBar(forceOpen: Boolean? = null) {
        _uiState.update { state ->
            val open = forceOpen ?: !state.searchBarOpen
            if (!open) {
                searchJob?.cancel()
                state.copy(
                    searchBarOpen = false,
                    searchMatches = emptyList(),
                    activeMatchIndex = 0,
                    isSearching = false
                )
            } else {
                state.copy(searchBarOpen = true)
            }
        }
    }

    fun onSearchQueryChange(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
        performSearch(query)
    }

    private fun performSearch(query: String) {
        searchJob?.cancel()
        val tab = _uiState.value.activeTab
        if (tab == null || query.trim().length < 2) {
            _uiState.update { it.copy(searchMatches = emptyList(), activeMatchIndex = 0, isSearching = false) }
            return
        }
        searchJob = viewModelScope.launch {
            delay(250)
            _uiState.update { it.copy(isSearching = true) }
            val matches = withContext(Dispatchers.IO) {
                runCatching { PdfEngine.searchDocument(File(tab.workingFilePath), query) }
                    .getOrDefault(emptyList())
            }
            _uiState.update { state ->
                if (state.activeTabId != tab.id) return@update state
                val firstPage = matches.firstOrNull()?.pageIndex
                state.copy(
                    isSearching = false,
                    searchMatches = matches,
                    activeMatchIndex = 0,
                    pageJumpRequest = firstPage?.let { PageJumpRequest(it) } ?: state.pageJumpRequest
                )
            }
        }
    }

    fun nextSearchMatch() {
        val matches = _uiState.value.searchMatches
        if (matches.isEmpty()) return
        val nextIdx = (_uiState.value.activeMatchIndex + 1) % matches.size
        val targetPage = matches[nextIdx].pageIndex
        _uiState.update {
            it.copy(activeMatchIndex = nextIdx, pageJumpRequest = PageJumpRequest(targetPage))
        }
    }

    fun prevSearchMatch() {
        val matches = _uiState.value.searchMatches
        if (matches.isEmpty()) return
        val prevIdx = (_uiState.value.activeMatchIndex - 1 + matches.size) % matches.size
        val targetPage = matches[prevIdx].pageIndex
        _uiState.update {
            it.copy(activeMatchIndex = prevIdx, pageJumpRequest = PageJumpRequest(targetPage))
        }
    }

    fun toggleTextSelectMode() {
        _uiState.update { state ->
            val next = !state.textSelectMode
            state.copy(
                activeToolTab = ToolWorkspaceTab.VIEW,
                activeTool = AnnotationTool.NONE,
                textSelectMode = next,
                textSelection = if (!next) TextSelectionState() else state.textSelection
            )
        }
    }

    fun ensurePageWordsLoaded(tabId: String, filePath: String, pageIndex: Int) {
        val key = "${tabId}_$pageIndex"
        if (_uiState.value.pageWordsMap.containsKey(key)) return
        viewModelScope.launch {
            val words = withContext(Dispatchers.IO) {
                runCatching { PdfEngine.extractPageWords(File(filePath), pageIndex) }
                    .getOrDefault(emptyList())
            }
            _uiState.update { state ->
                if (state.tabs.none { it.id == tabId }) return@update state
                state.copy(pageWordsMap = state.pageWordsMap + (key to words))
            }
        }
    }

    fun selectWordAtNormalizedPoint(pageIndex: Int, normX: Float, normY: Float) {
        val tab = _uiState.value.activeTab ?: return
        val key = "${tab.id}_$pageIndex"
        viewModelScope.launch {
            var words = _uiState.value.pageWordsMap[key]
            if (words == null) {
                words = withContext(Dispatchers.IO) {
                    runCatching { PdfEngine.extractPageWords(File(tab.workingFilePath), pageIndex) }
                        .getOrDefault(emptyList())
                }
                _uiState.update { it.copy(pageWordsMap = it.pageWordsMap + (key to words)) }
            }
            if (words.isEmpty()) {
                _uiState.update { it.copy(snackbarMessage = "No selectable text found on page ${pageIndex + 1}") }
                return@launch
            }

            val extraRot = tab.extraRotationForPage(pageIndex)
            val hitIndex = words.indexOfFirst { w ->
                val r = PdfEngine.rotateNormalizedRect(w.bounds, extraRot)
                normX >= r.left - 0.015f && normX <= r.right + 0.015f &&
                    normY >= r.top - 0.015f && normY <= r.bottom + 0.015f
            }
            if (hitIndex < 0) return@launch

            _uiState.update { state ->
                val currentSel = state.textSelection
                val newIndices = if (currentSel.pageIndex == pageIndex && currentSel.selectedWordIndices.isNotEmpty()) {
                    val anchor = currentSel.selectedWordIndices.min()
                    (min(anchor, hitIndex)..max(anchor, hitIndex)).toSet()
                } else {
                    setOf(hitIndex)
                }
                val text = newIndices.sorted().joinToString(" ") { words[it].text }
                state.copy(
                    textSelectMode = true,
                    textSelection = TextSelectionState(pageIndex, newIndices, text)
                )
            }
        }
    }

    fun selectWordSpan(pageIndex: Int, startWordIndex: Int, endWordIndex: Int) {
        val tab = _uiState.value.activeTab ?: return
        val key = "${tab.id}_$pageIndex"
        val words = _uiState.value.pageWordsMap[key] ?: return
        if (words.isEmpty()) return
        val lo = min(startWordIndex, endWordIndex).coerceIn(0, words.lastIndex)
        val hi = max(startWordIndex, endWordIndex).coerceIn(0, words.lastIndex)
        val spanIndices = (lo..hi).toSet()
        val text = spanIndices.sorted().joinToString(" ") { words[it].text }
        _uiState.update {
            it.copy(
                textSelectMode = true,
                textSelection = TextSelectionState(pageIndex, spanIndices, text)
            )
        }
    }

    fun selectAllTextOnCurrentPage() {
        val tab = _uiState.value.activeTab ?: return
        val pageIdx = tab.currentPage
        val key = "${tab.id}_$pageIdx"
        viewModelScope.launch {
            var words = _uiState.value.pageWordsMap[key]
            if (words == null) {
                words = withContext(Dispatchers.IO) {
                    runCatching { PdfEngine.extractPageWords(File(tab.workingFilePath), pageIdx) }
                        .getOrDefault(emptyList())
                }
                _uiState.update { it.copy(pageWordsMap = it.pageWordsMap + (key to words)) }
            }
            if (words.isEmpty()) {
                _uiState.update { it.copy(snackbarMessage = "No extractable text on page ${pageIdx + 1}") }
                return@launch
            }
            _uiState.update {
                it.copy(
                    textSelectMode = true,
                    textSelection = TextSelectionState(pageIdx, words.indices.toSet(), words.joinToString(" ") { w -> w.text })
                )
            }
        }
    }

    fun clearTextSelection() {
        _uiState.update { it.copy(textSelection = TextSelectionState()) }
    }

    fun cycleThemeMode() {
        val next = when (_uiState.value.themeMode) {
            ThemeMode.SYSTEM -> ThemeMode.LIGHT
            ThemeMode.LIGHT -> ThemeMode.DARK
            ThemeMode.DARK -> ThemeMode.SYSTEM
        }
        viewModelScope.launch { repository.setThemeMode(next) }
    }

    fun toggleNightInkMode() {
        val next = !_uiState.value.nightInkMode
        viewModelScope.launch { repository.setNightInkMode(next) }
    }

    fun setShowShortcutsDialog(show: Boolean) {
        _uiState.update { it.copy(showShortcutsDialog = show) }
    }

    fun setShowRoadmapDialog(show: Boolean) {
        _uiState.update { it.copy(showRoadmapDialog = show) }
    }

    fun dismissSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    fun dismissError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun showTransientMessage(msg: String) {
        _uiState.update { it.copy(snackbarMessage = msg) }
    }

    // --- Phase 4: Organize & Convert ---

    fun openPageManagerDialog() {
        if (_uiState.value.activeTab == null) return
        _uiState.update { it.copy(showPageManagerDialog = true) }
    }

    fun dismissPageManagerDialog() {
        _uiState.update { it.copy(showPageManagerDialog = false) }
    }

    fun applyPageManagerPlan(pagePlan: List<PagePlanEntry>) {
        val tab = _uiState.value.activeTab ?: return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isBusy = true,
                    busyLabel = "Rebuilding organized PDF…",
                    showPageManagerDialog = false
                )
            }
            repository.applyPageManagerSnapshot(tab, pagePlan)
                .onSuccess { snapshotAction ->
                    bitmapRenderer.evictTab(tab.id)
                    updateActiveTab { UndoRedoEngine.executeAction(it, snapshotAction) }
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            busyLabel = "",
                            pageWordsMap = it.pageWordsMap.filterKeys { k -> !k.startsWith("${tab.id}_") },
                            pageJumpRequest = PageJumpRequest(snapshotAction.newCurrentPage),
                            snackbarMessage = "Updated page order (${snapshotAction.newPageCount} pages)"
                        )
                    }
                    scheduleSessionSave()
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            busyLabel = "",
                            errorMessage = err.localizedMessage ?: "Failed to organize pages."
                        )
                    }
                }
        }
    }

    fun duplicateCurrentPage() {
        val tab = _uiState.value.activeTab ?: return
        val cur = tab.currentPage
        val plan = buildList {
            for (i in 0 until tab.pageCount) {
                add(PagePlanEntry(sourcePageIndex = i))
                if (i == cur) add(PagePlanEntry(sourcePageIndex = i))
            }
        }
        applyPageManagerPlan(plan)
    }

    fun extractCurrentPageToNewTab() {
        val tab = _uiState.value.activeTab ?: return
        extractPagesToNewTab(listOf(tab.currentPage))
    }

    fun extractPagesToNewTab(indices: List<Int>) {
        val tab = _uiState.value.activeTab ?: return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isBusy = true,
                    busyLabel = "Extracting pages…",
                    showPageManagerDialog = false
                )
            }
            repository.extractPagesAsNewTab(tab, indices)
                .onSuccess { newTab ->
                    _uiState.update {
                        it.copy(
                            tabs = it.tabs + newTab,
                            activeTabId = newTab.id,
                            isBusy = false,
                            busyLabel = "",
                            snackbarMessage = "Extracted ${newTab.pageCount} page(s) to ${newTab.displayName}"
                        )
                    }
                    scheduleSessionSave()
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            busyLabel = "",
                            errorMessage = err.localizedMessage ?: "Failed to extract pages."
                        )
                    }
                }
        }
    }

    fun openMergeDialog() {
        _uiState.update { it.copy(showMergeDialog = true) }
    }

    fun dismissMergeDialog() {
        _uiState.update { it.copy(showMergeDialog = false) }
    }

    fun resolveUriDisplayName(uri: Uri): String =
        repository.resolveUriDisplayName(uri)

    fun mergePdfsToNewTab(sources: List<MergeSourceSpec>, outputName: String) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isBusy = true,
                    busyLabel = "Merging ${sources.size} PDFs…",
                    showMergeDialog = false
                )
            }
            repository.mergeSourcesToNewTab(sources, outputName)
                .onSuccess { mergedTab ->
                    _uiState.update {
                        it.copy(
                            tabs = it.tabs + mergedTab,
                            activeTabId = mergedTab.id,
                            isBusy = false,
                            busyLabel = "",
                            snackbarMessage = "Merged ${sources.size} PDFs (${mergedTab.pageCount} pages)"
                        )
                    }
                    scheduleSessionSave()
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            busyLabel = "",
                            errorMessage = err.localizedMessage ?: "Failed to merge PDFs."
                        )
                    }
                }
        }
    }

    fun openSplitDialog() {
        if (_uiState.value.activeTab == null) return
        _uiState.update { it.copy(showSplitDialog = true) }
    }

    fun dismissSplitDialog() {
        _uiState.update { it.copy(showSplitDialog = false) }
    }

    fun runSplitPdf(
        mode: SplitMode,
        rangeSpec: String,
        everyN: Int,
        maxSizeKb: Int,
        openAsTabs: Boolean
    ) {
        val tab = _uiState.value.activeTab ?: return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isBusy = true,
                    busyLabel = "Splitting PDF…",
                    showSplitDialog = false
                )
            }
            repository.splitTabToTempPdfs(tab, mode, rangeSpec, everyN, maxSizeKb)
                .onSuccess { splitFiles ->
                    if (openAsTabs) {
                        repository.openFilesAsTabs(splitFiles)
                            .onSuccess { newTabs ->
                                splitFiles.firstOrNull()?.parentFile?.deleteRecursively()
                                _uiState.update {
                                    it.copy(
                                        tabs = it.tabs + newTabs,
                                        activeTabId = newTabs.firstOrNull()?.id ?: it.activeTabId,
                                        isBusy = false,
                                        busyLabel = "",
                                        snackbarMessage = "Split into ${newTabs.size} PDF tab(s)"
                                    )
                                }
                                scheduleSessionSave()
                            }
                            .onFailure { err ->
                                _uiState.update {
                                    it.copy(
                                        isBusy = false,
                                        busyLabel = "",
                                        errorMessage = err.localizedMessage ?: "Failed to open split parts."
                                    )
                                }
                            }
                    } else {
                        _uiState.update {
                            it.copy(
                                isBusy = false,
                                busyLabel = "",
                                pendingSplitZipFiles = splitFiles
                            )
                        }
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            busyLabel = "",
                            errorMessage = err.localizedMessage ?: "Split failed."
                        )
                    }
                }
        }
    }

    fun completeSplitZipExport(destinationUri: Uri) {
        val files = _uiState.value.pendingSplitZipFiles ?: return
        _uiState.update { it.copy(pendingSplitZipFiles = null, isBusy = true, busyLabel = "Packaging ZIP…") }
        viewModelScope.launch {
            repository.packageFilesAsZip(files, destinationUri)
                .onSuccess {
                    val count = files.size
                    files.firstOrNull()?.parentFile?.deleteRecursively()
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            busyLabel = "",
                            snackbarMessage = "Saved $count split PDF(s) as ZIP"
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            busyLabel = "",
                            errorMessage = err.localizedMessage ?: "ZIP export failed."
                        )
                    }
                }
        }
    }

    fun clearPendingSplitZip() {
        val files = _uiState.value.pendingSplitZipFiles
        files?.firstOrNull()?.parentFile?.deleteRecursively()
        _uiState.update { it.copy(pendingSplitZipFiles = null) }
    }

    fun openCompressDialog() {
        if (_uiState.value.activeTab == null) return
        _uiState.update { it.copy(showCompressDialog = true) }
    }

    fun dismissCompressDialog() {
        _uiState.update { it.copy(showCompressDialog = false) }
    }

    fun compressActiveTab(preset: CompressionPreset) {
        val tab = _uiState.value.activeTab ?: return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isBusy = true,
                    busyLabel = "Compressing (${preset.label})…",
                    showCompressDialog = false
                )
            }
            repository.compressTabSnapshot(tab, preset)
                .onSuccess { (snapshotAction, result) ->
                    bitmapRenderer.evictTab(tab.id)
                    updateActiveTab { UndoRedoEngine.executeAction(it, snapshotAction) }
                    val beforeKb = (result.originalBytes / 1024L).coerceAtLeast(1L)
                    val afterKb = (result.compressedBytes / 1024L).coerceAtLeast(1L)
                    val savedPct = if (result.originalBytes > 0L) {
                        (((result.originalBytes - result.compressedBytes).toDouble() / result.originalBytes.toDouble()) * 100.0)
                            .toInt()
                            .coerceIn(-99, 99)
                    } else 0
                    val msg = if (savedPct > 0) {
                        "Compressed ${beforeKb}KB → ${afterKb}KB (-$savedPct%)"
                    } else {
                        "Optimized PDF (${afterKb}KB, ${result.recompressedImages} images re-encoded)"
                    }
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            busyLabel = "",
                            pageWordsMap = it.pageWordsMap.filterKeys { k -> !k.startsWith("${tab.id}_") },
                            snackbarMessage = msg
                        )
                    }
                    scheduleSessionSave()
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            busyLabel = "",
                            errorMessage = err.localizedMessage ?: "Compression failed."
                        )
                    }
                }
        }
    }

    fun openPdfToImagesDialog() {
        if (_uiState.value.activeTab == null) return
        _uiState.update { it.copy(showPdfToImagesDialog = true) }
    }

    fun dismissPdfToImagesDialog() {
        _uiState.update { it.copy(showPdfToImagesDialog = false) }
    }

    fun requestPdfToImagesZip(format: ExportImageFormat, widthPx: Int) {
        _uiState.update {
            it.copy(
                showPdfToImagesDialog = false,
                pendingPdfToImagesRequest = format to widthPx
            )
        }
    }

    fun completePdfToImagesZipExport(destinationUri: Uri) {
        val tab = _uiState.value.activeTab ?: return
        val req = _uiState.value.pendingPdfToImagesRequest ?: return
        _uiState.update {
            it.copy(
                pendingPdfToImagesRequest = null,
                isBusy = true,
                busyLabel = "Rendering pages to ${req.first.ext.uppercase()}…"
            )
        }
        viewModelScope.launch {
            repository.exportPdfToImagesZip(tab, req.first, req.second, destinationUri)
                .onSuccess { count ->
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            busyLabel = "",
                            snackbarMessage = "Exported $count page image(s) in ZIP"
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            busyLabel = "",
                            errorMessage = err.localizedMessage ?: "Image export failed."
                        )
                    }
                }
        }
    }

    fun clearPendingPdfToImages() {
        _uiState.update { it.copy(pendingPdfToImagesRequest = null) }
    }

    fun openPdfToTextPreview() {
        val tab = _uiState.value.activeTab ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, busyLabel = "Extracting text…") }
            repository.extractTextForTab(tab)
                .onSuccess { text ->
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            busyLabel = "",
                            extractedTextPreview = text.ifBlank { "(No extractable text found in this PDF)" },
                            showPdfToTextDialog = true
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            busyLabel = "",
                            errorMessage = err.localizedMessage ?: "Text extraction failed."
                        )
                    }
                }
        }
    }

    fun dismissPdfToTextDialog() {
        _uiState.update { it.copy(showPdfToTextDialog = false, extractedTextPreview = null) }
    }

    fun saveExtractedTextToUri(destinationUri: Uri) {
        val text = _uiState.value.extractedTextPreview ?: return
        viewModelScope.launch {
            repository.saveTextToUri(text, destinationUri)
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            showPdfToTextDialog = false,
                            extractedTextPreview = null,
                            snackbarMessage = "Saved extracted .txt locally"
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(errorMessage = err.localizedMessage ?: "Could not save text file.") }
                }
        }
    }

    fun openPdfToOfficeDialog() {
        if (_uiState.value.activeTab == null) return
        _uiState.update { it.copy(showPdfToOfficeDialog = true) }
    }

    fun dismissPdfToOfficeDialog() {
        _uiState.update { it.copy(showPdfToOfficeDialog = false) }
    }

    fun requestOfficeExport(format: OfficeExportFormat) {
        _uiState.update {
            it.copy(
                showPdfToOfficeDialog = false,
                pendingOfficeExportFormat = format
            )
        }
    }

    fun completeOfficeExport(destinationUri: Uri) {
        val tab = _uiState.value.activeTab ?: return
        val format = _uiState.value.pendingOfficeExportFormat ?: return
        _uiState.update {
            it.copy(
                pendingOfficeExportFormat = null,
                isBusy = true,
                busyLabel = "Exporting ${format.label}…"
            )
        }
        viewModelScope.launch {
            repository.exportOfficeFormat(tab, format, destinationUri)
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            busyLabel = "",
                            snackbarMessage = "Exported ${format.label}"
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            busyLabel = "",
                            errorMessage = err.localizedMessage ?: "Office export failed."
                        )
                    }
                }
        }
    }

    fun clearPendingOfficeExport() {
        _uiState.update { it.copy(pendingOfficeExportFormat = null) }
    }

    fun importMultipleImagesToPdf(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, busyLabel = "Converting ${uris.size} image(s) to PDF…") }
            repository.importMultipleImagesToNewTab(uris)
                .onSuccess { newTab ->
                    _uiState.update {
                        it.copy(
                            tabs = it.tabs + newTab,
                            activeTabId = newTab.id,
                            isBusy = false,
                            busyLabel = "",
                            snackbarMessage = "Created ${newTab.pageCount}-page PDF from images"
                        )
                    }
                    scheduleSessionSave()
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            busyLabel = "",
                            errorMessage = err.localizedMessage ?: "Images to PDF failed."
                        )
                    }
                }
        }
    }

    fun convertDocumentUriToPdf(uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, busyLabel = "Converting document to PDF…") }
            repository.convertUriDocumentToNewTab(uri)
                .onSuccess { newTab ->
                    _uiState.update {
                        it.copy(
                            tabs = it.tabs + newTab,
                            activeTabId = newTab.id,
                            isBusy = false,
                            busyLabel = "",
                            snackbarMessage = "Converted to ${newTab.displayName}"
                        )
                    }
                    scheduleSessionSave()
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            busyLabel = "",
                            errorMessage = err.localizedMessage ?: "Document conversion failed."
                        )
                    }
                }
        }
    }

    fun openCameraScanDialog() {
        _uiState.update { it.copy(showCameraScanDialog = true) }
    }

    fun dismissCameraScanDialog() {
        _uiState.update { it.copy(showCameraScanDialog = false) }
    }

    fun createScanTempFile(): File = repository.createScanTempFile()

    fun createPdfFromScans(
        scanFiles: List<File>,
        filterMode: ScanFilterMode,
        title: String
    ) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isBusy = true,
                    busyLabel = "Building scanned PDF…",
                    showCameraScanDialog = false
                )
            }
            val finalTitle = title.trim().ifEmpty { "Scanned_Document.pdf" }
                .let { if (it.endsWith(".pdf", ignoreCase = true)) it else "$it.pdf" }
            repository.importScanFilesToNewTab(scanFiles, filterMode, finalTitle)
                .onSuccess { newTab ->
                    _uiState.update {
                        it.copy(
                            tabs = it.tabs + newTab,
                            activeTabId = newTab.id,
                            isBusy = false,
                            busyLabel = "",
                            snackbarMessage = "Created ${newTab.pageCount}-page scanned PDF"
                        )
                    }
                    scheduleSessionSave()
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            busyLabel = "",
                            errorMessage = err.localizedMessage ?: "Scan to PDF failed."
                        )
                    }
                }
        }
    }

    // --- Phase 5: Security, Redaction, OCR, Compare, Digital Signatures & Optional AI ---

    fun submitUnlockPendingPdf(password: String) {
        val pending = _uiState.value.pendingUnlockRequest ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, busyLabel = "Unlocking encrypted PDF…") }
            phase5Repo.unlockEncryptedFileToTab(
                encryptedFile = pending.encryptedTempFile,
                displayName = pending.displayName,
                password = password
            ).onSuccess { unlockedTab ->
                _uiState.update {
                    it.copy(
                        tabs = it.tabs + unlockedTab,
                        activeTabId = unlockedTab.id,
                        pendingUnlockRequest = null,
                        isBusy = false,
                        busyLabel = "",
                        snackbarMessage = "Unlocked ${unlockedTab.displayName}"
                    )
                }
                scheduleSessionSave()
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        busyLabel = "",
                        pendingUnlockRequest = pending.copy(
                            errorHint = err.localizedMessage ?: "Incorrect password."
                        )
                    )
                }
            }
        }
    }

    fun dismissUnlockPendingPdf() {
        val pending = _uiState.value.pendingUnlockRequest
        pending?.encryptedTempFile?.delete()
        _uiState.update { it.copy(pendingUnlockRequest = null) }
    }

    fun openUnlockActiveTabDialog() {
        if (_uiState.value.activeTab == null) return
        _uiState.update { it.copy(showUnlockActiveTabDialog = true, unlockActiveTabError = null) }
    }

    fun dismissUnlockActiveTabDialog() {
        _uiState.update { it.copy(showUnlockActiveTabDialog = false, unlockActiveTabError = null) }
    }

    fun unlockAndRemoveActiveTabEncryption(password: String) {
        val tab = _uiState.value.activeTab ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, busyLabel = "Removing PDF security…") }
            phase5Repo.removeEncryptionSnapshot(tab, password)
                .onSuccess { snapshot ->
                    bitmapRenderer.evictTab(tab.id)
                    updateActiveTab { UndoRedoEngine.executeAction(it, snapshot) }
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            busyLabel = "",
                            showUnlockActiveTabDialog = false,
                            unlockActiveTabError = null,
                            snackbarMessage = "Encryption removed from working copy"
                        )
                    }
                    scheduleSessionSave()
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            busyLabel = "",
                            unlockActiveTabError = err.localizedMessage ?: "Incorrect password or document is not encrypted."
                        )
                    }
                }
        }
    }

    fun openProtectDialog() {
        val tab = _uiState.value.activeTab ?: return
        _uiState.update { it.copy(showProtectDialog = true) }
        viewModelScope.launch {
            phase5Repo.inspectTabSecurity(tab).onSuccess { inspection ->
                _uiState.update { it.copy(securityInspection = inspection) }
            }
        }
    }

    fun dismissProtectDialog() {
        _uiState.update { it.copy(showProtectDialog = false) }
    }

    fun requestEncryptedExport(
        userPassword: String,
        ownerPassword: String,
        keyLength: EncryptionKeyLength,
        permissions: PdfPermissionsConfig
    ) {
        _uiState.update {
            it.copy(
                showProtectDialog = false,
                pendingEncryptedExportSpec = PendingEncryptedExport(
                    userPassword = userPassword,
                    ownerPassword = ownerPassword,
                    keyLength = keyLength,
                    permissions = permissions
                )
            )
        }
    }

    fun completeEncryptedExport(destinationUri: Uri) {
        val tab = _uiState.value.activeTab ?: return
        val spec = _uiState.value.pendingEncryptedExportSpec ?: return
        _uiState.update {
            it.copy(
                pendingEncryptedExportSpec = null,
                isBusy = true,
                busyLabel = "Encrypting PDF (${spec.keyLength.label})…"
            )
        }
        viewModelScope.launch {
            phase5Repo.exportEncryptedTab(
                tab = tab,
                destinationUri = destinationUri,
                userPassword = spec.userPassword,
                ownerPassword = spec.ownerPassword,
                keyLength = spec.keyLength,
                permissions = spec.permissions
            ).onSuccess {
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        busyLabel = "",
                        snackbarMessage = "Exported ${spec.keyLength.label} encrypted PDF"
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        busyLabel = "",
                        errorMessage = err.localizedMessage ?: "Failed to encrypt PDF."
                    )
                }
            }
        }
    }

    fun clearPendingEncryptedExport() {
        _uiState.update { it.copy(pendingEncryptedExportSpec = null) }
    }

    fun addRedactionMark(mark: RedactionMark) {
        updateActiveTab { UndoRedoEngine.executeAction(it, PdfEditAction.AddRedactionMark(mark)) }
        _uiState.update {
            it.copy(
                selectedAnnotationId = null,
                selectedTextEditId = null,
                selectedEmbeddedImageId = null,
                selectedLinkId = null,
                selectedRedactionId = mark.id
            )
        }
        scheduleSessionSave()
    }

    fun selectRedactionMark(mark: RedactionMark?) {
        _uiState.update {
            it.copy(
                selectedAnnotationId = null,
                selectedTextEditId = null,
                selectedEmbeddedImageId = null,
                selectedLinkId = null,
                selectedRedactionId = mark?.id
            )
        }
    }

    fun applyPendingRedactions() {
        val tab = _uiState.value.activeTab ?: return
        if (tab.redactionMarks.isEmpty()) {
            showTransientMessage("Draw at least one redaction box first")
            return
        }
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isBusy = true,
                    busyLabel = "Permanently redacting text & images…"
                )
            }
            phase5Repo.applyRedactionsSnapshot(tab)
                .onSuccess { (snapshot, result) ->
                    bitmapRenderer.evictTab(tab.id)
                    updateActiveTab { UndoRedoEngine.executeAction(it, snapshot) }
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            busyLabel = "",
                            selectedRedactionId = null,
                            activeTool = AnnotationTool.NONE,
                            pageWordsMap = it.pageWordsMap.filterKeys { k -> !k.startsWith("${tab.id}_") },
                            snackbarMessage = "Redacted ${result.redactedRegionsCount} region(s): removed ${result.removedGlyphsCount} glyphs, ${result.redactedImagesCount} images"
                        )
                    }
                    scheduleSessionSave()
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            busyLabel = "",
                            errorMessage = err.localizedMessage ?: "Redaction failed."
                        )
                    }
                }
        }
    }

    fun openSanitizeDialog() {
        val tab = _uiState.value.activeTab ?: return
        _uiState.update { it.copy(showSanitizeDialog = true) }
        viewModelScope.launch {
            phase5Repo.inspectTabSecurity(tab).onSuccess { inspection ->
                _uiState.update { it.copy(securityInspection = inspection) }
            }
        }
    }

    fun dismissSanitizeDialog() {
        _uiState.update { it.copy(showSanitizeDialog = false) }
    }

    fun sanitizeActiveTab(options: SanitizeOptions) {
        val tab = _uiState.value.activeTab ?: return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    showSanitizeDialog = false,
                    isBusy = true,
                    busyLabel = "Sanitizing document & stripping metadata…"
                )
            }
            phase5Repo.sanitizeTabSnapshot(tab, options)
                .onSuccess { snapshot ->
                    bitmapRenderer.evictTab(tab.id)
                    updateActiveTab { UndoRedoEngine.executeAction(it, snapshot) }
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            busyLabel = "",
                            snackbarMessage = "Sanitized PDF and stripped selected metadata"
                        )
                    }
                    scheduleSessionSave()
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            busyLabel = "",
                            errorMessage = err.localizedMessage ?: "Sanitization failed."
                        )
                    }
                }
        }
    }

    fun openOcrDialog() {
        if (_uiState.value.activeTab == null) return
        _uiState.update { it.copy(showOcrDialog = true) }
    }

    fun dismissOcrDialog() {
        _uiState.update { it.copy(showOcrDialog = false) }
    }

    fun runOcrOnActiveTab(language: OcrScriptLanguage, currentPageOnly: Boolean) {
        val tab = _uiState.value.activeTab ?: return
        val pages = if (currentPageOnly) listOf(tab.currentPage) else null
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    showOcrDialog = false,
                    isBusy = true,
                    busyLabel = "Running ${language.shortCode} OCR locally…"
                )
            }
            phase5Repo.runOcrSnapshot(
                tab = tab,
                language = language,
                pageIndices = pages,
                onProgress = { done, total ->
                    _uiState.update {
                        it.copy(busyLabel = "OCR (${language.shortCode}): page $done of $total…")
                    }
                }
            ).onSuccess { (snapshot, ocrRes) ->
                bitmapRenderer.evictTab(tab.id)
                updateActiveTab { UndoRedoEngine.executeAction(it, snapshot) }
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        busyLabel = "",
                        pageWordsMap = it.pageWordsMap.filterKeys { k -> !k.startsWith("${tab.id}_") },
                        snackbarMessage = "OCR complete: ${ocrRes.recognizedWordsCount} words embedded across ${ocrRes.pagesProcessed} page(s)"
                    )
                }
                scheduleSessionSave()
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        busyLabel = "",
                        errorMessage = err.localizedMessage ?: "OCR failed."
                    )
                }
            }
        }
    }

    fun openCompareDialog() {
        if (_uiState.value.activeTab == null) return
        _uiState.update { it.copy(showCompareDialog = true, comparisonReport = null) }
    }

    fun dismissCompareDialog() {
        _uiState.update { it.copy(showCompareDialog = false, comparisonReport = null) }
    }

    fun clearComparisonReport() {
        _uiState.update { it.copy(comparisonReport = null) }
    }

    fun compareWithOpenTab(otherTab: PdfDocumentTab) {
        val active = _uiState.value.activeTab ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, busyLabel = "Comparing PDFs…") }
            phase5Repo.compareTabsOrUri(
                leftTab = active,
                rightTab = otherTab,
                rightUri = null,
                rightDisplayName = otherTab.displayName
            ).onSuccess { report ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        busyLabel = "",
                        comparisonReport = report
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        busyLabel = "",
                        errorMessage = err.localizedMessage ?: "Comparison failed."
                    )
                }
            }
        }
    }

    fun compareWithUri(uri: Uri) {
        val active = _uiState.value.activeTab ?: return
        val name = repository.resolveUriDisplayName(uri)
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, busyLabel = "Comparing against $name…") }
            phase5Repo.compareTabsOrUri(
                leftTab = active,
                rightTab = null,
                rightUri = uri,
                rightDisplayName = name
            ).onSuccess { report ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        busyLabel = "",
                        comparisonReport = report
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        busyLabel = "",
                        errorMessage = err.localizedMessage ?: "Comparison failed."
                    )
                }
            }
        }
    }

    suspend fun computeComparisonPixelDiff(
        leftPath: String,
        rightPath: String,
        pageIndex: Int
    ): PixelDiffResult? = phase5Repo.computePagePixelDiff(leftPath, rightPath, pageIndex)

    fun openDigitalSignDialog() {
        val tab = _uiState.value.activeTab ?: return
        _uiState.update { it.copy(showDigitalSignDialog = true) }
        viewModelScope.launch {
            phase5Repo.inspectTabSecurity(tab).onSuccess { inspection ->
                _uiState.update { it.copy(securityInspection = inspection) }
            }
            val vaultEntries = phase5Repo.listSavedCerts()
            _uiState.update { it.copy(savedCertsVault = vaultEntries) }
        }
    }

    fun dismissDigitalSignDialog() {
        _uiState.update { it.copy(showDigitalSignDialog = false) }
    }

    fun setPendingP12ImportPassword(password: String) {
        _uiState.update { it.copy(pendingP12ImportPassword = password) }
    }

    fun selectVaultCert(entry: SavedCertVaultEntry) {
        viewModelScope.launch {
            phase5Repo.unlockVaultCert(entry)
                .onSuccess { (file, info, unlockedPwd) ->
                    _uiState.update {
                        it.copy(
                            activePkcs12Cert = file to info,
                            vaultUnlockedPassword = unlockedPwd,
                            snackbarMessage = "Unlocked vault cert: ${entry.displayLabel}"
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(errorMessage = err.localizedMessage ?: "Could not unlock certificate from Keystore vault.")
                    }
                }
        }
    }

    fun deleteVaultCert(entryId: String) {
        viewModelScope.launch {
            val remaining = phase5Repo.deleteVaultCert(entryId)
            _uiState.update {
                val activeRemoved = it.activePkcs12Cert != null && remaining.none { e -> e.p12Path == it.activePkcs12Cert.first.absolutePath }
                it.copy(
                    savedCertsVault = remaining,
                    activePkcs12Cert = if (activeRemoved) null else it.activePkcs12Cert,
                    vaultUnlockedPassword = if (activeRemoved) null else it.vaultUnlockedPassword
                )
            }
        }
    }

    fun generateSelfSignedCertificate(commonName: String, organization: String, password: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, busyLabel = "Generating RSA-2048 certificate…") }
            phase5Repo.generateSelfSignedCert(commonName, organization, password)
                .onSuccess { certPair ->
                    val vaultEntries = phase5Repo.listSavedCerts()
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            busyLabel = "",
                            activePkcs12Cert = certPair,
                            vaultUnlockedPassword = password,
                            savedCertsVault = vaultEntries,
                            snackbarMessage = "Created PKCS#12 cert (${certPair.second.alias})"
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            busyLabel = "",
                            errorMessage = err.localizedMessage ?: "Certificate generation failed."
                        )
                    }
                }
        }
    }

    fun importPkcs12Uri(uri: Uri) {
        val password = _uiState.value.pendingP12ImportPassword
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, busyLabel = "Unlocking PKCS#12 certificate…") }
            phase5Repo.importPkcs12Uri(uri, password)
                .onSuccess { certPair ->
                    val vaultEntries = phase5Repo.listSavedCerts()
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            busyLabel = "",
                            activePkcs12Cert = certPair,
                            vaultUnlockedPassword = password,
                            savedCertsVault = vaultEntries,
                            snackbarMessage = "Loaded cert: ${certPair.second.subjectDn}"
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            busyLabel = "",
                            errorMessage = err.localizedMessage ?: "Could not open .p12/.pfx keystore (check password)."
                        )
                    }
                }
        }
    }

    fun signActiveTab(
        keystorePassword: String,
        signerName: String,
        reason: String,
        location: String,
        placeVisibleStamp: Boolean,
        tsaUrl: String? = null
    ) {
        val tab = _uiState.value.activeTab ?: return
        val cert = _uiState.value.activePkcs12Cert ?: return
        val request = DigitalSignRequest(
            pkcs12File = cert.first,
            keystorePassword = keystorePassword,
            alias = cert.second.alias,
            signerDisplayName = signerName,
            reason = reason,
            location = location,
            placeVisibleStamp = placeVisibleStamp,
            visiblePageIndex = tab.currentPage,
            tsaUrl = tsaUrl
        )
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    showDigitalSignDialog = false,
                    isBusy = true,
                    busyLabel = if (!tsaUrl.isNullOrBlank()) {
                        "Signing & requesting RFC 3161 timestamp…"
                    } else {
                        "Cryptographically signing PDF…"
                    }
                )
            }
            phase5Repo.signTabSnapshot(tab, request)
                .onSuccess { (snapshot, sigInfo) ->
                    bitmapRenderer.evictTab(tab.id)
                    updateActiveTab { UndoRedoEngine.executeAction(it, snapshot) }
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            busyLabel = "",
                            snackbarMessage = "Signed PDF by ${sigInfo.signerName}"
                        )
                    }
                    scheduleSessionSave()
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            busyLabel = "",
                            errorMessage = err.localizedMessage ?: "Digital signing failed."
                        )
                    }
                }
        }
    }

    fun toggleAiSidebar() {
        _uiState.update { it.copy(aiSidebarOpen = !it.aiSidebarOpen) }
    }

    fun setAiSidebarOpen(open: Boolean) {
        _uiState.update { it.copy(aiSidebarOpen = open) }
    }

    fun clearAiChatForActiveTab() {
        val tabId = _uiState.value.activeTabId ?: return
        aiStreamJob?.cancel()
        _uiState.update {
            it.copy(
                aiMessagesByTab = it.aiMessagesByTab - tabId,
                isAiGenerating = false,
                aiErrorMessage = null
            )
        }
    }

    fun askAiAssistant(prompt: String) {
        val tab = _uiState.value.activeTab ?: return
        val cleanPrompt = prompt.trim()
        if (cleanPrompt.isEmpty() || _uiState.value.isAiGenerating) return

        val userMsg = AiChatMessage(
            id = UUID.randomUUID().toString(),
            isUser = true,
            text = cleanPrompt
        )
        val assistantMsgId = UUID.randomUUID().toString()
        val assistantPlaceholder = AiChatMessage(
            id = assistantMsgId,
            isUser = false,
            text = "",
            isStreaming = true
        )

        _uiState.update { state ->
            val currentList = state.aiMessagesByTab[tab.id].orEmpty()
            state.copy(
                aiMessagesByTab = state.aiMessagesByTab + (tab.id to (currentList + userMsg + assistantPlaceholder)),
                isAiGenerating = true,
                aiErrorMessage = null
            )
        }

        aiStreamJob?.cancel()
        aiStreamJob = viewModelScope.launch {
            try {
                val excerpts = withContext(Dispatchers.IO) {
                    PdfAiAssistantService.extractDocumentContext(
                        file = File(tab.workingFilePath),
                        currentPageIndex = tab.currentPage
                    )
                }
                val finalAnswer = aiService.streamAnswer(
                    documentTitle = tab.displayName,
                    extractedDocumentText = excerpts,
                    currentPageNumber = tab.currentPage + 1,
                    question = cleanPrompt,
                    onPartialText = { partial ->
                        updateAiAssistantMessage(tab.id, assistantMsgId, partial, isStreaming = true)
                    }
                )
                updateAiAssistantMessage(tab.id, assistantMsgId, finalAnswer, isStreaming = false)
                _uiState.update { it.copy(isAiGenerating = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { state ->
                    val list = state.aiMessagesByTab[tab.id].orEmpty()
                        .filterNot { it.id == assistantMsgId && it.text.isBlank() }
                        .map { if (it.id == assistantMsgId) it.copy(isStreaming = false) else it }
                    state.copy(
                        aiMessagesByTab = state.aiMessagesByTab + (tab.id to list),
                        isAiGenerating = false,
                        aiErrorMessage = e.localizedMessage ?: "AI request failed. Please check network and Firebase App Check configuration."
                    )
                }
            }
        }
    }

    private fun updateAiAssistantMessage(
        tabId: String,
        msgId: String,
        text: String,
        isStreaming: Boolean
    ) {
        _uiState.update { state ->
            val list = state.aiMessagesByTab[tabId].orEmpty().map { msg ->
                if (msg.id == msgId) msg.copy(text = text, isStreaming = isStreaming) else msg
            }
            state.copy(aiMessagesByTab = state.aiMessagesByTab + (tabId to list))
        }
    }

    private fun updateActiveTab(transform: (PdfDocumentTab) -> PdfDocumentTab) {
        _uiState.update { state ->
            val activeId = state.activeTabId ?: return@update state
            state.copy(
                tabs = state.tabs.map { tab ->
                    if (tab.id == activeId) transform(tab) else tab
                }
            )
        }
    }

    private fun scheduleSessionSave() {
        sessionSaveJob?.cancel()
        sessionSaveJob = viewModelScope.launch {
            delay(300)
            val state = _uiState.value
            repository.saveSession(state.tabs, state.activeTabId)
        }
    }

    override fun onCleared() {
        super.onCleared()
        aiStreamJob?.cancel()
        bitmapRenderer.closeAll()
    }
}
