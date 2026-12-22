package com.freepdf.desktop

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import javax.imageio.ImageIO
import javax.swing.JFileChooser
import javax.swing.filechooser.FileNameExtensionFilter
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

private val LightStudioScheme = lightColorScheme(
    primary = Color(0xFF2563EB),
    onPrimary = Color.White,
    secondary = Color(0xFF475569),
    background = Color(0xFFF1F5F9),
    surface = Color.White,
    surfaceVariant = Color(0xFFE2E8F0)
)

private val DarkStudioScheme = darkColorScheme(
    primary = Color(0xFF3B82F6),
    onPrimary = Color.White,
    secondary = Color(0xFF94A3B8),
    background = Color(0xFF0F172A),
    surface = Color(0xFF1E293B),
    surfaceVariant = Color(0xFF334155)
)

private val PaletteSwatches = listOf(
    0xFFFACC15L to "Yellow",
    0xFF2563EBL to "Blue",
    0xFFDC2626L to "Red",
    0xFF16A34AL to "Green",
    0xFF9333EAL to "Purple",
    0xFF111827L to "Black"
)

private val StampPresets = listOf("APPROVED", "CONFIDENTIAL", "DRAFT", "REVIEWED", "URGENT", "FINAL")

fun main() = application {
    var darkMode by remember { mutableStateOf(false) }
    Window(
        onCloseRequest = ::exitApplication,
        title = "FreePDF Studio — Desktop",
        state = rememberWindowState(width = 1360.dp, height = 860.dp)
    ) {
        MaterialTheme(colorScheme = if (darkMode) DarkStudioScheme else LightStudioScheme) {
            FreePdfStudioApp(
                darkMode = darkMode,
                onToggleDarkMode = { darkMode = !darkMode }
            )
        }
    }
}

private fun pickOpenFile(desc: String, vararg exts: String, multi: Boolean = false): List<File> {
    val chooser = JFileChooser().apply {
        isMultiSelectionEnabled = multi
        fileFilter = FileNameExtensionFilter(desc, *exts)
    }
    return if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) {
        if (multi) chooser.selectedFiles.toList() else listOfNotNull(chooser.selectedFile)
    } else emptyList()
}

private fun pickSaveFile(defaultName: String, desc: String, ext: String): File? {
    val chooser = JFileChooser().apply {
        selectedFile = File(defaultName)
        fileFilter = FileNameExtensionFilter(desc, ext)
    }
    return if (chooser.showSaveDialog(null) == JFileChooser.APPROVE_OPTION) {
        val f = chooser.selectedFile
        if (f.name.endsWith(".$ext", ignoreCase = true)) f else File(f.parentFile, "${f.name}.$ext")
    } else null
}

private fun pickDirectory(title: String): File? {
    val chooser = JFileChooser().apply {
        dialogTitle = title
        fileSelectionMode = JFileChooser.DIRECTORIES_ONLY
    }
    return if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) chooser.selectedFile else null
}

@Composable
private fun FreePdfStudioApp(darkMode: Boolean, onToggleDarkMode: () -> Unit) {
    val scope = rememberCoroutineScope()
    var tabs by remember { mutableStateOf<List<WorkspaceTab>>(emptyList()) }
    var activeTabId by remember { mutableStateOf<String?>(null) }
    var activeToolTab by remember { mutableStateOf(ToolTab.VIEW) }
    var activeTool by remember { mutableStateOf(DesktopTool.SELECT) }
    var activeColor by remember { mutableStateOf(0xFF2563EBL) }
    var strokeWidth by remember { mutableStateOf(2.5f) }
    var activeStamp by remember { mutableStateOf("APPROVED") }
    var sidebarOpen by remember { mutableStateOf(true) }
    var sidebarMode by remember { mutableStateOf(SidebarMode.THUMBNAILS) }
    var nightInk by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf("Ready — open a PDF to start editing.") }
    var busy by remember { mutableStateOf(false) }

    // Dialog states
    var pendingPasswordFile by remember { mutableStateOf<File?>(null) }
    var passwordInput by remember { mutableStateOf("") }
    var textPromptState by remember { mutableStateOf<Pair<DesktopTool, NPoint>?>(null) }
    var textPromptValue by remember { mutableStateOf("") }
    var showEncryptDialog by remember { mutableStateOf(false) }
    var showWatermarkDialog by remember { mutableStateOf(false) }
    var showHeaderFooterDialog by remember { mutableStateOf(false) }
    var showSanitizeDialog by remember { mutableStateOf(false) }
    var diffResult by remember { mutableStateOf<DiffResult?>(null) }
    var diffCompareFile by remember { mutableStateOf<File?>(null) }
    var diffCompareName by remember { mutableStateOf("") }

    val activeTab = tabs.firstOrNull { it.id == activeTabId }

    fun updateActiveTab(transform: (WorkspaceTab) -> WorkspaceTab) {
        val id = activeTabId ?: return
        tabs = tabs.map { if (it.id == id) transform(it) else it }
    }

    fun pushBytesMutation(label: String, mutate: (WorkspaceTab) -> ByteArray) {
        val tab = activeTab ?: return
        busy = true
        scope.launch {
            val result = withContext(Dispatchers.IO) { runCatching { mutate(tab) } }
            busy = false
            result.onSuccess { newBytes ->
                val newCount = runCatching { PdfCoreEngine.getPageCount(newBytes, tab.password) }.getOrDefault(tab.pageCount)
                val newBookmarks = PdfCoreEngine.extractBookmarks(newBytes, tab.password)
                updateActiveTab {
                    it.copy(
                        undoStack = (it.undoStack + it.workingBytes).takeLast(20),
                        redoStack = emptyList(),
                        workingBytes = newBytes,
                        pageCount = newCount,
                        currentPage = it.currentPage.coerceIn(0, (newCount - 1).coerceAtLeast(0)),
                        bookmarks = newBookmarks,
                        isDirty = true
                    )
                }
                statusMessage = label
            }.onFailure { err ->
                statusMessage = "Error: ${err.message}"
            }
        }
    }

    fun openFile(file: File, password: String = "") {
        busy = true
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val bytes = file.readBytes()
                    val count = PdfCoreEngine.getPageCount(bytes, password)
                    val bookmarks = PdfCoreEngine.extractBookmarks(bytes, password)
                    WorkspaceTab(
                        title = file.name,
                        sourceFile = file,
                        workingBytes = bytes,
                        pageCount = count,
                        password = password,
                        bookmarks = bookmarks
                    )
                }
            }
            busy = false
            result.onSuccess { tab ->
                tabs = tabs + tab
                activeTabId = tab.id
                statusMessage = "Opened ${file.name} (${tab.pageCount} pages)"
            }.onFailure { err ->
                if (password.isEmpty() && (err.message?.contains("password", true) == true || err.javaClass.simpleName.contains("InvalidPassword"))) {
                    pendingPasswordFile = file
                    passwordInput = ""
                } else {
                    statusMessage = "Failed to open ${file.name}: ${err.message}"
                }
            }
        }
    }

    fun saveActiveTab(saveAs: Boolean) {
        val tab = activeTab ?: return
        val target = if (saveAs || tab.sourceFile == null) {
            pickSaveFile(tab.title, "PDF Document (*.pdf)", "pdf") ?: return
        } else tab.sourceFile

        busy = true
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    val outBytes = if (tab.annotations.isNotEmpty()) {
                        PdfCoreEngine.burnAnnotations(tab.workingBytes, tab.annotations, tab.password)
                    } else tab.workingBytes
                    target.writeBytes(outBytes)
                    outBytes
                }
            }
            busy = false
            res.onSuccess { savedBytes ->
                updateActiveTab {
                    it.copy(
                        sourceFile = target,
                        title = target.name,
                        workingBytes = savedBytes,
                        annotations = emptyList(),
                        isDirty = false
                    )
                }
                statusMessage = "Saved to ${target.name}"
            }.onFailure { err ->
                statusMessage = "Save failed: ${err.message}"
            }
        }
    }

    fun performUndo() {
        val tab = activeTab ?: return
        if (tab.annotations.isNotEmpty()) {
            updateActiveTab { it.copy(annotations = it.annotations.dropLast(1)) }
            statusMessage = "Undid last annotation"
            return
        }
        val prev = tab.undoStack.lastOrNull() ?: return
        val count = runCatching { PdfCoreEngine.getPageCount(prev, tab.password) }.getOrDefault(tab.pageCount)
        updateActiveTab {
            it.copy(
                redoStack = it.redoStack + it.workingBytes,
                undoStack = it.undoStack.dropLast(1),
                workingBytes = prev,
                pageCount = count,
                currentPage = it.currentPage.coerceIn(0, (count - 1).coerceAtLeast(0)),
                isDirty = true
            )
        }
        statusMessage = "Undid document change"
    }

    fun performRedo() {
        val tab = activeTab ?: return
        val next = tab.redoStack.lastOrNull() ?: return
        val count = runCatching { PdfCoreEngine.getPageCount(next, tab.password) }.getOrDefault(tab.pageCount)
        updateActiveTab {
            it.copy(
                undoStack = it.undoStack + it.workingBytes,
                redoStack = it.redoStack.dropLast(1),
                workingBytes = next,
                pageCount = count,
                currentPage = it.currentPage.coerceIn(0, (count - 1).coerceAtLeast(0)),
                isDirty = true
            )
        }
        statusMessage = "Redid document change"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when {
                    event.isCtrlPressed && event.key == Key.O -> {
                        pickOpenFile("PDF Documents (*.pdf)", "pdf").firstOrNull()?.let { openFile(it) }
                        true
                    }
                    event.isCtrlPressed && event.key == Key.S -> {
                        saveActiveTab(false)
                        true
                    }
                    event.isCtrlPressed && event.key == Key.Z -> {
                        performUndo()
                        true
                    }
                    event.isCtrlPressed && event.key == Key.Y -> {
                        performRedo()
                        true
                    }
                    event.isCtrlPressed && (event.key == Key.Equals || event.key == Key.NumPadAdd) -> {
                        updateActiveTab { it.copy(zoom = (it.zoom + 0.2f).coerceAtMost(3.2f)) }
                        true
                    }
                    event.isCtrlPressed && (event.key == Key.Minus || event.key == Key.NumPadSubtract) -> {
                        updateActiveTab { it.copy(zoom = (it.zoom - 0.2f).coerceAtLeast(0.45f)) }
                        true
                    }
                    event.key == Key.DirectionLeft && activeTab != null -> {
                        updateActiveTab { it.copy(currentPage = (it.currentPage - 1).coerceAtLeast(0)) }
                        true
                    }
                    event.key == Key.DirectionRight && activeTab != null -> {
                        updateActiveTab { it.copy(currentPage = (it.currentPage + 1).coerceAtMost((it.pageCount - 1).coerceAtLeast(0))) }
                        true
                    }
                    else -> false
                }
            }
    ) {
        // 1. MULTI-TAB BAR
        Surface(color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp).horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    "FreePDF Studio",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 8.dp)
                )
                tabs.forEach { tab ->
                    val selected = tab.id == activeTabId
                    Surface(
                        color = if (selected) MaterialTheme.colorScheme.surface else Color.Transparent,
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier.clickable { activeTabId = tab.id }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Text(
                                (if (tab.isDirty || tab.annotations.isNotEmpty()) "• " else "") + tab.title,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = 180.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Icon(
                                Icons.Default.Close,
                                contentDescription = "Close tab",
                                modifier = Modifier.size(14.dp).clickable {
                                    tabs = tabs.filterNot { it.id == tab.id }
                                    if (activeTabId == tab.id) activeTabId = tabs.lastOrNull()?.id
                                }
                            )
                        }
                    }
                }
                IconButton(
                    onClick = { pickOpenFile("PDF Documents (*.pdf)", "pdf", multi = true).forEach { openFile(it) } },
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Open PDF", modifier = Modifier.size(18.dp))
                }
            }
        }

        // 2. TOP STUDIO TOOLBAR
        Surface(tonalElevation = 2.dp, shadowElevation = 1.dp, modifier = Modifier.fillMaxWidth()) {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IconButton(onClick = { sidebarOpen = !sidebarOpen }, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Default.Menu, contentDescription = "Toggle sidebar")
                    }
                    Button(
                        onClick = { pickOpenFile("PDF Documents (*.pdf)", "pdf", multi = true).forEach { openFile(it) } },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Open")
                    }
                    OutlinedButton(
                        enabled = activeTab != null,
                        onClick = { saveActiveTab(false) },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Save")
                    }
                    OutlinedButton(
                        enabled = activeTab != null,
                        onClick = { saveActiveTab(true) },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    ) { Text("Save As") }

                    IconButton(
                        enabled = activeTab != null && (activeTab.undoStack.isNotEmpty() || activeTab.annotations.isNotEmpty()),
                        onClick = ::performUndo,
                        modifier = Modifier.size(34.dp)
                    ) { Icon(Icons.Default.Undo, contentDescription = "Undo") }
                    IconButton(
                        enabled = activeTab != null && activeTab.redoStack.isNotEmpty(),
                        onClick = ::performRedo,
                        modifier = Modifier.size(34.dp)
                    ) { Icon(Icons.Default.Redo, contentDescription = "Redo") }

                    VerticalDivider(modifier = Modifier.height(24.dp))

                    ToolTab.entries.forEach { t ->
                        val isSel = activeToolTab == t
                        FilterChip(
                            selected = isSel,
                            onClick = {
                                activeToolTab = t
                                if (t != ToolTab.ANNOTATE && t != ToolTab.PROTECT) activeTool = DesktopTool.SELECT
                            },
                            label = { Text(t.label, fontSize = 12.sp) }
                        )
                    }

                    Spacer(Modifier.weight(1f))

                    if (activeTab != null) {
                        IconButton(onClick = { updateActiveTab { it.copy(zoom = (it.zoom - 0.2f).coerceAtLeast(0.45f)) } }, modifier = Modifier.size(30.dp)) {
                            Icon(Icons.Default.ZoomOut, contentDescription = "Zoom out", modifier = Modifier.size(18.dp))
                        }
                        Text("${(activeTab.zoom * 100).toInt()}%", style = MaterialTheme.typography.bodySmall)
                        IconButton(onClick = { updateActiveTab { it.copy(zoom = (it.zoom + 0.2f).coerceAtMost(3.2f)) } }, modifier = Modifier.size(30.dp)) {
                            Icon(Icons.Default.ZoomIn, contentDescription = "Zoom in", modifier = Modifier.size(18.dp))
                        }
                    }
                    IconButton(onClick = { nightInk = !nightInk }, modifier = Modifier.size(32.dp)) {
                        Icon(
                            if (nightInk) Icons.Default.InvertColors else Icons.Default.InvertColorsOff,
                            contentDescription = "Night-ink invert"
                        )
                    }
                    IconButton(onClick = onToggleDarkMode, modifier = Modifier.size(32.dp)) {
                        Icon(
                            if (darkMode) Icons.Default.LightMode else Icons.Default.DarkMode,
                            contentDescription = "Toggle dark mode"
                        )
                    }
                }
                if (busy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth().height(2.dp))
            }
        }

        // 3. THREE-PANE WORKSPACE
        Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
            // LEFT SIDEBAR (Thumbnails / Bookmarks)
            if (sidebarOpen && activeTab != null) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.width(200.dp).fillMaxHeight().border(0.5.dp, MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column {
                        Row(modifier = Modifier.fillMaxWidth().padding(6.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            FilterChip(
                                selected = sidebarMode == SidebarMode.THUMBNAILS,
                                onClick = { sidebarMode = SidebarMode.THUMBNAILS },
                                label = { Text("Pages", fontSize = 11.sp) },
                                modifier = Modifier.weight(1f)
                            )
                            FilterChip(
                                selected = sidebarMode == SidebarMode.BOOKMARKS,
                                onClick = { sidebarMode = SidebarMode.BOOKMARKS },
                                label = { Text("Marks", fontSize = 11.sp) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (sidebarMode == SidebarMode.THUMBNAILS) {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(activeTab.pageCount) { pageIdx ->
                                    val thumb by produceState<androidx.compose.ui.graphics.ImageBitmap?>(
                                        null, activeTab.workingBytes, pageIdx, nightInk
                                    ) {
                                        value = withContext(Dispatchers.IO) {
                                            PdfCoreEngine.renderPage(activeTab.workingBytes, pageIdx, 0.28f, nightInk, activeTab.password)
                                                ?.toComposeImageBitmap()
                                        }
                                    }
                                    val isCurrent = pageIdx == activeTab.currentPage
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(6.dp))
                                            .border(if (isCurrent) 2.dp else 1.dp, if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(6.dp))
                                            .clickable { updateActiveTab { it.copy(currentPage = pageIdx) } }
                                            .padding(6.dp)
                                    ) {
                                        if (thumb != null) {
                                            Image(bitmap = thumb!!, contentDescription = "Page ${pageIdx + 1}", modifier = Modifier.fillMaxWidth().heightIn(max = 180.dp), contentScale = ContentScale.Fit)
                                        } else {
                                            Box(Modifier.height(100.dp).fillMaxWidth(), contentAlignment = Alignment.Center) {
                                                Text("${pageIdx + 1}", style = MaterialTheme.typography.bodySmall)
                                            }
                                        }
                                        Text("${pageIdx + 1}", style = MaterialTheme.typography.labelSmall, fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal)
                                    }
                                }
                            }
                        } else {
                            Column(modifier = Modifier.fillMaxSize().padding(8.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        pushBytesMutation("Added bookmark for page ${activeTab.currentPage + 1}") { tab ->
                                            PdfCoreEngine.addBookmark(tab.workingBytes, "Page ${tab.currentPage + 1}", tab.currentPage, tab.password)
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Default.BookmarkAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Bookmark Page", fontSize = 11.sp)
                                }
                                Spacer(Modifier.height(8.dp))
                                LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    itemsIndexed(activeTab.bookmarks) { _, bm ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(4.dp))
                                                .clickable { updateActiveTab { it.copy(currentPage = bm.pageIndex.coerceIn(0, activeTab.pageCount - 1)) } }
                                                .padding(start = (6 + bm.level * 10).dp, top = 6.dp, bottom = 6.dp, end = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(bm.title, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                            Text("p.${bm.pageIndex + 1}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // CENTER PDF CANVAS
            Box(modifier = Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                if (activeTab == null) {
                    WelcomeEmptyState(
                        onOpen = { pickOpenFile("PDF Documents (*.pdf)", "pdf", multi = true).forEach { openFile(it) } },
                        onMerge = {
                            val files = pickOpenFile("Select PDFs to Merge", "pdf", multi = true)
                            if (files.size >= 2) {
                                val out = pickSaveFile("merged.pdf", "PDF Document (*.pdf)", "pdf")
                                if (out != null) {
                                    busy = true
                                    scope.launch {
                                        val res = withContext(Dispatchers.IO) { runCatching { PdfCoreEngine.mergePdfs(files, out) } }
                                        busy = false
                                        res.onSuccess { openFile(out); statusMessage = "Merged ${files.size} PDFs" }
                                            .onFailure { statusMessage = "Merge failed: ${it.message}" }
                                    }
                                }
                            }
                        },
                        onImagesToPdf = {
                            val imgs = pickOpenFile("Select Images", "png", "jpg", "jpeg", "bmp", multi = true)
                            if (imgs.isNotEmpty()) {
                                val out = pickSaveFile("images.pdf", "PDF Document (*.pdf)", "pdf")
                                if (out != null) {
                                    busy = true
                                    scope.launch {
                                        val res = withContext(Dispatchers.IO) { runCatching { PdfCoreEngine.imagesToPdf(imgs, out) } }
                                        busy = false
                                        res.onSuccess { openFile(out); statusMessage = "Created PDF from ${imgs.size} images" }
                                            .onFailure { statusMessage = "Convert failed: ${it.message}" }
                                    }
                                }
                            }
                        }
                    )
                } else {
                    val pageBitmap by produceState<androidx.compose.ui.graphics.ImageBitmap?>(
                        null, activeTab.workingBytes, activeTab.currentPage, activeTab.zoom, nightInk
                    ) {
                        value = withContext(Dispatchers.IO) {
                            PdfCoreEngine.renderPage(activeTab.workingBytes, activeTab.currentPage, activeTab.zoom, nightInk, activeTab.password)
                                ?.toComposeImageBitmap()
                        }
                    }

                    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
                    var dragPoints by remember { mutableStateOf<List<NPoint>>(emptyList()) }
                    var dragStart by remember { mutableStateOf<NPoint?>(null) }
                    var dragEnd by remember { mutableStateOf<NPoint?>(null) }

                    Column(modifier = Modifier.fillMaxSize()) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                                .horizontalScroll(rememberScrollState())
                                .padding(24.dp),
                            contentAlignment = Alignment.TopCenter
                        ) {
                            if (pageBitmap != null) {
                                Surface(shadowElevation = 8.dp) {
                                    Box(
                                        modifier = Modifier
                                            .onSizeChanged { canvasSize = it }
                                            .pointerInput(activeTab.id, activeTab.currentPage, activeTool, activeColor, strokeWidth, activeStamp) {
                                                detectTapGestures { offset ->
                                                    if (canvasSize.width <= 0 || canvasSize.height <= 0) return@detectTapGestures
                                                    val nx = (offset.x / canvasSize.width).coerceIn(0f, 1f)
                                                    val ny = (offset.y / canvasSize.height).coerceIn(0f, 1f)
                                                    when (activeTool) {
                                                        DesktopTool.TEXT_BOX, DesktopTool.STICKY_NOTE -> {
                                                            textPromptValue = ""
                                                            textPromptState = activeTool to NPoint(nx, ny)
                                                        }
                                                        DesktopTool.STAMP -> {
                                                            val ann = DesktopAnnotation(
                                                                pageIndex = activeTab.currentPage,
                                                                tool = DesktopTool.STAMP,
                                                                colorArgb = activeColor,
                                                                rect = NRect(nx, ny, (nx + 0.22f).coerceAtMost(1f), (ny + 0.06f).coerceAtMost(1f)),
                                                                text = activeStamp
                                                            )
                                                            updateActiveTab { it.copy(annotations = it.annotations + ann, isDirty = true) }
                                                            statusMessage = "Placed $activeStamp stamp"
                                                        }
                                                        else -> {}
                                                    }
                                                }
                                            }
                                            .pointerInput(activeTab.id, activeTab.currentPage, activeTool, activeColor, strokeWidth) {
                                                if (activeTool == DesktopTool.SELECT || activeTool == DesktopTool.TEXT_BOX || activeTool == DesktopTool.STICKY_NOTE || activeTool == DesktopTool.STAMP) return@pointerInput
                                                detectDragGestures(
                                                    onDragStart = { pos ->
                                                        if (canvasSize.width <= 0 || canvasSize.height <= 0) return@detectDragGestures
                                                        val p = NPoint((pos.x / canvasSize.width).coerceIn(0f, 1f), (pos.y / canvasSize.height).coerceIn(0f, 1f))
                                                        dragStart = p
                                                        dragEnd = p
                                                        dragPoints = listOf(p)
                                                    },
                                                    onDrag = { change, _ ->
                                                        change.consume()
                                                        if (canvasSize.width <= 0 || canvasSize.height <= 0) return@detectDragGestures
                                                        val p = NPoint((change.position.x / canvasSize.width).coerceIn(0f, 1f), (change.position.y / canvasSize.height).coerceIn(0f, 1f))
                                                        dragEnd = p
                                                        if (activeTool == DesktopTool.INK) dragPoints = dragPoints + p
                                                    },
                                                    onDragEnd = {
                                                        val s = dragStart
                                                        val e = dragEnd
                                                        if (s != null && e != null) {
                                                            val rect = NRect(min(s.x, e.x), min(s.y, e.y), max(s.x, e.x), max(s.y, e.y))
                                                            val ann = when (activeTool) {
                                                                DesktopTool.INK -> DesktopAnnotation(pageIndex = activeTab.currentPage, tool = DesktopTool.INK, colorArgb = activeColor, strokeWidth = strokeWidth, points = dragPoints)
                                                                DesktopTool.LINE, DesktopTool.ARROW -> DesktopAnnotation(pageIndex = activeTab.currentPage, tool = activeTool, colorArgb = activeColor, strokeWidth = strokeWidth, points = listOf(s, e))
                                                                else -> DesktopAnnotation(pageIndex = activeTab.currentPage, tool = activeTool, colorArgb = activeColor, strokeWidth = strokeWidth, rect = rect)
                                                            }
                                                            updateActiveTab { it.copy(annotations = it.annotations + ann, isDirty = true) }
                                                            statusMessage = "Added ${activeTool.label} (click Save to burn into PDF)"
                                                        }
                                                        dragStart = null
                                                        dragEnd = null
                                                        dragPoints = emptyList()
                                                    },
                                                    onDragCancel = {
                                                        dragStart = null
                                                        dragEnd = null
                                                        dragPoints = emptyList()
                                                    }
                                                )
                                            }
                                    ) {
                                        Image(bitmap = pageBitmap!!, contentDescription = "PDF page ${activeTab.currentPage + 1}")
                                        val pageAnns = activeTab.annotations.filter { it.pageIndex == activeTab.currentPage }
                                        Canvas(modifier = Modifier.matchParentSize()) {
                                            val w = size.width
                                            val h = size.height
                                            fun drawAnn(ann: DesktopAnnotation) {
                                                val col = Color(ann.colorArgb.toInt())
                                                when (ann.tool) {
                                                    DesktopTool.HIGHLIGHT -> ann.rect?.let {
                                                        drawRect(col.copy(alpha = 0.35f), Offset(it.left * w, it.top * h), Size(it.width * w, it.height * h))
                                                    }
                                                    DesktopTool.REDACT -> ann.rect?.let {
                                                        drawRect(Color.Black, Offset(it.left * w, it.top * h), Size(it.width * w, it.height * h))
                                                    }
                                                    DesktopTool.RECTANGLE -> ann.rect?.let {
                                                        drawRect(col, Offset(it.left * w, it.top * h), Size(it.width * w, it.height * h), style = Stroke(ann.strokeWidth))
                                                    }
                                                    DesktopTool.ELLIPSE -> ann.rect?.let {
                                                        drawOval(col, Offset(it.left * w, it.top * h), Size(it.width * w, it.height * h), style = Stroke(ann.strokeWidth))
                                                    }
                                                    DesktopTool.INK -> if (ann.points.size > 1) {
                                                        val path = Path().apply {
                                                            moveTo(ann.points.first().x * w, ann.points.first().y * h)
                                                            ann.points.drop(1).forEach { lineTo(it.x * w, it.y * h) }
                                                        }
                                                        drawPath(path, col, style = Stroke(ann.strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round))
                                                    }
                                                    DesktopTool.LINE, DesktopTool.ARROW -> if (ann.points.size >= 2) {
                                                        val a = Offset(ann.points.first().x * w, ann.points.first().y * h)
                                                        val b = Offset(ann.points.last().x * w, ann.points.last().y * h)
                                                        drawLine(col, a, b, strokeWidth = ann.strokeWidth)
                                                        if (ann.tool == DesktopTool.ARROW) {
                                                            val angle = atan2((b.y - a.y).toDouble(), (b.x - a.x).toDouble())
                                                            val len = 12.0 + ann.strokeWidth * 2
                                                            drawLine(col, b, Offset((b.x + len * cos(angle + Math.toRadians(150.0))).toFloat(), (b.y + len * sin(angle + Math.toRadians(150.0))).toFloat()), strokeWidth = ann.strokeWidth)
                                                            drawLine(col, b, Offset((b.x + len * cos(angle - Math.toRadians(150.0))).toFloat(), (b.y + len * sin(angle - Math.toRadians(150.0))).toFloat()), strokeWidth = ann.strokeWidth)
                                                        }
                                                    }
                                                    DesktopTool.STICKY_NOTE -> ann.rect?.let {
                                                        drawRect(Color(0xFFFEF08A), Offset(it.left * w, it.top * h), Size(130f, 38f))
                                                        drawRect(Color(0xFFCA8A04), Offset(it.left * w, it.top * h), Size(130f, 38f), style = Stroke(1.5f))
                                                    }
                                                    DesktopTool.STAMP -> ann.rect?.let {
                                                        drawRect(col, Offset(it.left * w, it.top * h), Size(it.width * w, it.height * h), style = Stroke(2.5f))
                                                    }
                                                    DesktopTool.TEXT_BOX -> ann.rect?.let {
                                                        drawRect(col.copy(alpha = 0.25f), Offset(it.left * w, it.top * h), Size(120f, 24f), style = Stroke(1f))
                                                    }
                                                    DesktopTool.SELECT -> ann.rect?.let {
                                                        drawRect(Color(0xFF2563EB), Offset(it.left * w, it.top * h), Size(it.width * w, it.height * h), style = Stroke(1.5f))
                                                    }
                                                }
                                            }
                                            pageAnns.forEach(::drawAnn)
                                            // Live preview while dragging
                                            val s = dragStart
                                            val e = dragEnd
                                            if (s != null && e != null) {
                                                val previewRect = NRect(min(s.x, e.x), min(s.y, e.y), max(s.x, e.x), max(s.y, e.y))
                                                drawAnn(DesktopAnnotation(pageIndex = activeTab.currentPage, tool = activeTool, colorArgb = activeColor, strokeWidth = strokeWidth, rect = previewRect, points = if (activeTool == DesktopTool.INK) dragPoints else listOf(s, e)))
                                            }
                                        }
                                    }
                                }
                            } else {
                                CircularProgressIndicator(modifier = Modifier.padding(top = 120.dp))
                            }
                        }

                        // BOTTOM PAGE BAR
                        Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp, modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                IconButton(
                                    enabled = activeTab.currentPage > 0,
                                    onClick = { updateActiveTab { it.copy(currentPage = it.currentPage - 1) } },
                                    modifier = Modifier.size(28.dp)
                                ) { Icon(Icons.Default.ChevronLeft, contentDescription = "Previous page") }
                                Text("Page ${activeTab.currentPage + 1} / ${activeTab.pageCount}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                                IconButton(
                                    enabled = activeTab.currentPage < activeTab.pageCount - 1,
                                    onClick = { updateActiveTab { it.copy(currentPage = it.currentPage + 1) } },
                                    modifier = Modifier.size(28.dp)
                                ) { Icon(Icons.Default.ChevronRight, contentDescription = "Next page") }
                                VerticalDivider(modifier = Modifier.height(18.dp))
                                Text(statusMessage, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                if (activeTab.annotations.isNotEmpty()) {
                                    Text("${activeTab.annotations.size} unsaved mark(s)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                }
            }

            // RIGHT PROPERTIES / TOOLS PANEL
            if (activeTab != null) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.width(275.dp).fillMaxHeight().border(0.5.dp, MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    RightToolPanel(
                        tab = activeTab,
                        toolTab = activeToolTab,
                        activeTool = activeTool,
                        onSelectTool = { activeTool = it },
                        activeColor = activeColor,
                        onSelectColor = { activeColor = it },
                        strokeWidth = strokeWidth,
                        onStrokeWidthChange = { strokeWidth = it },
                        activeStamp = activeStamp,
                        onSelectStamp = { activeStamp = it },
                        onSearch = { query ->
                            busy = true
                            scope.launch {
                                val hits = withContext(Dispatchers.IO) { PdfCoreEngine.searchText(activeTab.workingBytes, query, activeTab.password) }
                                busy = false
                                updateActiveTab {
                                    it.copy(
                                        searchQuery = query,
                                        searchHits = hits,
                                        currentHitIndex = if (hits.isNotEmpty()) 0 else -1,
                                        currentPage = hits.firstOrNull()?.pageIndex ?: it.currentPage
                                    )
                                }
                                statusMessage = "Found ${hits.size} page(s) matching \"$query\""
                            }
                        },
                        onNextHit = {
                            if (activeTab.searchHits.isNotEmpty()) {
                                val next = (activeTab.currentHitIndex + 1) % activeTab.searchHits.size
                                updateActiveTab { it.copy(currentHitIndex = next, currentPage = it.searchHits[next].pageIndex) }
                            }
                        },
                        onPrevHit = {
                            if (activeTab.searchHits.isNotEmpty()) {
                                val prev = (activeTab.currentHitIndex - 1 + activeTab.searchHits.size) % activeTab.searchHits.size
                                updateActiveTab { it.copy(currentHitIndex = prev, currentPage = it.searchHits[prev].pageIndex) }
                            }
                        },
                        onBurnAnnotations = {
                            if (activeTab.annotations.isNotEmpty()) {
                                pushBytesMutation("Applied ${activeTab.annotations.size} annotation(s) to PDF") { tab ->
                                    PdfCoreEngine.burnAnnotations(tab.workingBytes, tab.annotations, tab.password)
                                }
                                updateActiveTab { it.copy(annotations = emptyList()) }
                            }
                        },
                        onDeleteAnnotation = { annId ->
                            updateActiveTab { it.copy(annotations = it.annotations.filterNot { a -> a.id == annId }) }
                        },
                        onAddImage = {
                            val img = pickOpenFile("Image Files", "png", "jpg", "jpeg", "bmp").firstOrNull()
                            if (img != null) {
                                val ann = DesktopAnnotation(
                                    pageIndex = activeTab.currentPage,
                                    tool = DesktopTool.SELECT,
                                    rect = NRect(0.25f, 0.25f, 0.65f, 0.55f),
                                    imagePath = img.absolutePath,
                                    text = img.name
                                )
                                updateActiveTab { it.copy(annotations = it.annotations + ann, isDirty = true) }
                                statusMessage = "Added image ${img.name} (click Apply / Save to embed)"
                            }
                        },
                        onOpenWatermark = { showWatermarkDialog = true },
                        onOpenHeaderFooter = { showHeaderFooterDialog = true },
                        onCropMargins = { marginPt, all ->
                            pushBytesMutation("Cropped ${marginPt.toInt()}pt margins") { tab ->
                                PdfCoreEngine.cropMargins(tab.workingBytes, marginPt, all, tab.currentPage, tab.password)
                            }
                        },
                        onInsertBlank = {
                            pushBytesMutation("Inserted blank page after page ${activeTab.currentPage + 1}") { tab ->
                                PdfCoreEngine.insertBlankPage(tab.workingBytes, tab.currentPage, tab.password)
                            }
                        },
                        onRotate = { deg, all ->
                            pushBytesMutation(if (all) "Rotated all pages" else "Rotated page ${activeTab.currentPage + 1}") { tab ->
                                PdfCoreEngine.rotatePage(tab.workingBytes, tab.currentPage, deg, all, tab.password)
                            }
                        },
                        onDuplicate = {
                            pushBytesMutation("Duplicated page ${activeTab.currentPage + 1}") { tab ->
                                PdfCoreEngine.duplicatePage(tab.workingBytes, tab.currentPage, tab.password)
                            }
                        },
                        onDeletePage = {
                            pushBytesMutation("Deleted page ${activeTab.currentPage + 1}") { tab ->
                                PdfCoreEngine.deletePage(tab.workingBytes, tab.currentPage, tab.password)
                            }
                        },
                        onMovePage = { delta ->
                            val target = (activeTab.currentPage + delta).coerceIn(0, activeTab.pageCount - 1)
                            if (target != activeTab.currentPage) {
                                pushBytesMutation("Moved page to position ${target + 1}") { tab ->
                                    PdfCoreEngine.movePage(tab.workingBytes, tab.currentPage, target, tab.password)
                                }
                                updateActiveTab { it.copy(currentPage = target) }
                            }
                        },
                        onExtractPage = {
                            val out = pickSaveFile("page_${activeTab.currentPage + 1}.pdf", "PDF Document (*.pdf)", "pdf")
                            if (out != null) {
                                busy = true
                                scope.launch {
                                    val res = withContext(Dispatchers.IO) { runCatching { PdfCoreEngine.extractPage(activeTab.workingBytes, activeTab.currentPage, out, activeTab.password) } }
                                    busy = false
                                    res.onSuccess { statusMessage = "Extracted page ${activeTab.currentPage + 1} to ${out.name}" }
                                        .onFailure { statusMessage = "Extract failed: ${it.message}" }
                                }
                            }
                        },
                        onMerge = {
                            val files = pickOpenFile("Select PDFs to Merge", "pdf", multi = true)
                            if (files.size >= 2) {
                                val out = pickSaveFile("merged.pdf", "PDF Document (*.pdf)", "pdf")
                                if (out != null) {
                                    busy = true
                                    scope.launch {
                                        val res = withContext(Dispatchers.IO) { runCatching { PdfCoreEngine.mergePdfs(files, out) } }
                                        busy = false
                                        res.onSuccess { openFile(out); statusMessage = "Merged ${files.size} PDFs" }
                                            .onFailure { statusMessage = "Merge failed: ${it.message}" }
                                    }
                                }
                            }
                        },
                        onSplit = { everyN ->
                            val dir = pickDirectory("Select output folder for split PDFs")
                            if (dir != null) {
                                busy = true
                                scope.launch {
                                    val res = withContext(Dispatchers.IO) {
                                        runCatching { PdfCoreEngine.splitEveryN(activeTab.workingBytes, everyN, dir, activeTab.title.removeSuffix(".pdf"), activeTab.password) }
                                    }
                                    busy = false
                                    res.onSuccess { n -> statusMessage = "Split into $n PDF file(s) in ${dir.name}" }
                                        .onFailure { statusMessage = "Split failed: ${it.message}" }
                                }
                            }
                        },
                        onCompress = { level ->
                            val before = activeTab.workingBytes.size
                            pushBytesMutation("Compressing (${level.label})...") { tab ->
                                val out = PdfCoreEngine.compressPdf(tab.workingBytes, level, tab.password)
                                statusMessage = "Compressed ${before / 1024} KB → ${out.size / 1024} KB"
                                out
                            }
                        },
                        onExportImages = { fmt ->
                            val dir = pickDirectory("Select folder for exported $fmt images")
                            if (dir != null) {
                                busy = true
                                scope.launch {
                                    val res = withContext(Dispatchers.IO) {
                                        runCatching { PdfCoreEngine.exportPagesToImages(activeTab.workingBytes, dir, activeTab.title.removeSuffix(".pdf"), fmt, 150f, activeTab.password) }
                                    }
                                    busy = false
                                    res.onSuccess { n -> statusMessage = "Exported $n $fmt image(s) to ${dir.name}" }
                                        .onFailure { statusMessage = "Export failed: ${it.message}" }
                                }
                            }
                        },
                        onImagesToPdf = {
                            val imgs = pickOpenFile("Select Images", "png", "jpg", "jpeg", "bmp", multi = true)
                            if (imgs.isNotEmpty()) {
                                val out = pickSaveFile("images.pdf", "PDF Document (*.pdf)", "pdf")
                                if (out != null) {
                                    busy = true
                                    scope.launch {
                                        val res = withContext(Dispatchers.IO) { runCatching { PdfCoreEngine.imagesToPdf(imgs, out) } }
                                        busy = false
                                        res.onSuccess { openFile(out); statusMessage = "Created PDF from ${imgs.size} image(s)" }
                                            .onFailure { statusMessage = "Images→PDF failed: ${it.message}" }
                                    }
                                }
                            }
                        },
                        onExportText = {
                            val out = pickSaveFile(activeTab.title.removeSuffix(".pdf") + ".txt", "Text File (*.txt)", "txt")
                            if (out != null) {
                                busy = true
                                scope.launch {
                                    val res = withContext(Dispatchers.IO) { runCatching { PdfCoreEngine.exportToText(activeTab.workingBytes, out, activeTab.password) } }
                                    busy = false
                                    res.onSuccess { statusMessage = "Exported text to ${out.name}" }
                                        .onFailure { statusMessage = "Text export failed: ${it.message}" }
                                }
                            }
                        },
                        onTextToPdf = {
                            val txt = pickOpenFile("Text / CSV File", "txt", "csv").firstOrNull()
                            if (txt != null) {
                                val out = pickSaveFile(txt.nameWithoutExtension + ".pdf", "PDF Document (*.pdf)", "pdf")
                                if (out != null) {
                                    busy = true
                                    scope.launch {
                                        val res = withContext(Dispatchers.IO) { runCatching { PdfCoreEngine.textFileToPdf(txt, out) } }
                                        busy = false
                                        res.onSuccess { openFile(out); statusMessage = "Converted ${txt.name} to PDF" }
                                            .onFailure { statusMessage = "TXT→PDF failed: ${it.message}" }
                                    }
                                }
                            }
                        },
                        onOpenEncrypt = { showEncryptDialog = true },
                        onUnlock = {
                            pushBytesMutation("Removed PDF encryption") { tab ->
                                PdfCoreEngine.unlockPdf(tab.workingBytes, tab.password)
                            }
                        },
                        onOpenSanitize = { showSanitizeDialog = true },
                        onComparePdf = {
                            val other = pickOpenFile("Select PDF to Compare Against", "pdf").firstOrNull()
                            if (other != null) {
                                diffCompareFile = other
                                diffCompareName = other.name
                                busy = true
                                scope.launch {
                                    val res = withContext(Dispatchers.IO) {
                                        runCatching { PdfCoreEngine.comparePages(activeTab.workingBytes, other.readBytes(), activeTab.currentPage) }
                                    }
                                    busy = false
                                    res.onSuccess { diffResult = it }
                                        .onFailure { statusMessage = "Compare failed: ${it.message}" }
                                }
                            }
                        }
                    )
                }
            }
        }
    }

    // DIALOGS
    if (pendingPasswordFile != null) {
        AlertDialog(
            onDismissRequest = { pendingPasswordFile = null },
            title = { Text("Password Required") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Enter password to open ${pendingPasswordFile?.name}")
                    OutlinedTextField(
                        value = passwordInput,
                        onValueChange = { passwordInput = it },
                        label = { Text("Password") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val f = pendingPasswordFile
                    val p = passwordInput
                    pendingPasswordFile = null
                    if (f != null) openFile(f, p)
                }) { Text("Unlock") }
            },
            dismissButton = {
                TextButton(onClick = { pendingPasswordFile = null }) { Text("Cancel") }
            }
        )
    }

    if (textPromptState != null && activeTab != null) {
        val (tool, pt) = textPromptState!!
        AlertDialog(
            onDismissRequest = { textPromptState = null },
            title = { Text(if (tool == DesktopTool.STICKY_NOTE) "Add Sticky Note" else "Add Text Box") },
            text = {
                OutlinedTextField(
                    value = textPromptValue,
                    onValueChange = { textPromptValue = it },
                    label = { Text("Content") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    if (textPromptValue.isNotBlank()) {
                        val ann = DesktopAnnotation(
                            pageIndex = activeTab.currentPage,
                            tool = tool,
                            colorArgb = activeColor,
                            rect = NRect(pt.x, pt.y, (pt.x + 0.25f).coerceAtMost(1f), (pt.y + 0.08f).coerceAtMost(1f)),
                            text = textPromptValue
                        )
                        updateActiveTab { it.copy(annotations = it.annotations + ann, isDirty = true) }
                        statusMessage = "Added ${tool.label}"
                    }
                    textPromptState = null
                }) { Text("Add") }
            },
            dismissButton = { TextButton(onClick = { textPromptState = null }) { Text("Cancel") } }
        )
    }

    if (showWatermarkDialog && activeTab != null) {
        var wmText by remember { mutableStateOf("CONFIDENTIAL") }
        AlertDialog(
            onDismissRequest = { showWatermarkDialog = false },
            title = { Text("Add Watermark") },
            text = { OutlinedTextField(value = wmText, onValueChange = { wmText = it }, label = { Text("Watermark text") }, singleLine = true) },
            confirmButton = {
                Button(onClick = {
                    showWatermarkDialog = false
                    pushBytesMutation("Applied watermark \"$wmText\"") { tab ->
                        PdfCoreEngine.addWatermark(tab.workingBytes, wmText, 0.22f, tab.password)
                    }
                }) { Text("Apply") }
            },
            dismissButton = { TextButton(onClick = { showWatermarkDialog = false }) { Text("Cancel") } }
        )
    }

    if (showHeaderFooterDialog && activeTab != null) {
        var header by remember { mutableStateOf("") }
        var footer by remember { mutableStateOf("") }
        var pageNums by remember { mutableStateOf(true) }
        var batesPrefix by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showHeaderFooterDialog = false },
            title = { Text("Headers, Footers & Bates") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = header, onValueChange = { header = it }, label = { Text("Header text") }, singleLine = true)
                    OutlinedTextField(value = footer, onValueChange = { footer = it }, label = { Text("Footer text") }, singleLine = true)
                    OutlinedTextField(value = batesPrefix, onValueChange = { batesPrefix = it }, label = { Text("Bates prefix (optional, e.g. EX-)") }, singleLine = true)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = pageNums, onCheckedChange = { pageNums = it })
                        Text("Include \"Page X of Y\"")
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    showHeaderFooterDialog = false
                    pushBytesMutation("Applied header/footer/numbering") { tab ->
                        PdfCoreEngine.addHeaderFooter(tab.workingBytes, header, footer, pageNums, batesPrefix, 1, tab.password)
                    }
                }) { Text("Apply") }
            },
            dismissButton = { TextButton(onClick = { showHeaderFooterDialog = false }) { Text("Cancel") } }
        )
    }

    if (showEncryptDialog && activeTab != null) {
        var userPwd by remember { mutableStateOf("") }
        var ownerPwd by remember { mutableStateOf("") }
        var useAes256 by remember { mutableStateOf(true) }
        var canPrint by remember { mutableStateOf(true) }
        var canCopy by remember { mutableStateOf(false) }
        var canModify by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { showEncryptDialog = false },
            title = { Text("Password Protect PDF") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = userPwd, onValueChange = { userPwd = it }, label = { Text("User Password (to open)") }, visualTransformation = PasswordVisualTransformation(), singleLine = true)
                    OutlinedTextField(value = ownerPwd, onValueChange = { ownerPwd = it }, label = { Text("Owner Password (optional)") }, visualTransformation = PasswordVisualTransformation(), singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = useAes256, onClick = { useAes256 = true }, label = { Text("AES-256") })
                        FilterChip(selected = !useAes256, onClick = { useAes256 = false }, label = { Text("AES-128") })
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(canPrint, { canPrint = it }); Text("Allow Print") }
                    Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(canCopy, { canCopy = it }); Text("Allow Copy") }
                    Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(canModify, { canModify = it }); Text("Allow Modify") }
                }
            },
            confirmButton = {
                Button(
                    enabled = userPwd.isNotBlank(),
                    onClick = {
                        showEncryptDialog = false
                        val out = pickSaveFile(activeTab.title.removeSuffix(".pdf") + "_protected.pdf", "PDF Document (*.pdf)", "pdf")
                        if (out != null) {
                            busy = true
                            scope.launch {
                                val res = withContext(Dispatchers.IO) {
                                    runCatching {
                                        PdfCoreEngine.protectPdf(
                                            activeTab.workingBytes, userPwd, ownerPwd,
                                            PermissionsConfig(canPrint = canPrint, canCopy = canCopy, canModify = canModify, useAes256 = useAes256),
                                            out, activeTab.password
                                        )
                                    }
                                }
                                busy = false
                                res.onSuccess { statusMessage = "Saved encrypted PDF to ${out.name}" }
                                    .onFailure { statusMessage = "Encryption failed: ${it.message}" }
                            }
                        }
                    }
                ) { Text("Save Protected") }
            },
            dismissButton = { TextButton(onClick = { showEncryptDialog = false }) { Text("Cancel") } }
        )
    }

    if (showSanitizeDialog && activeTab != null) {
        var rmInfo by remember { mutableStateOf(true) }
        var rmXmp by remember { mutableStateOf(true) }
        var rmAct by remember { mutableStateOf(true) }
        var rmAnn by remember { mutableStateOf(false) }
        var rmBm by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { showSanitizeDialog = false },
            title = { Text("Sanitize Metadata & Hidden Data") },
            text = {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(rmInfo, { rmInfo = it }); Text("Document Info (Author, Title...)") }
                    Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(rmXmp, { rmXmp = it }); Text("XMP Metadata Stream") }
                    Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(rmAct, { rmAct = it }); Text("Open Actions / Names / JS") }
                    Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(rmAnn, { rmAnn = it }); Text("Annotations") }
                    Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(rmBm, { rmBm = it }); Text("Bookmarks / Outline") }
                }
            },
            confirmButton = {
                Button(onClick = {
                    showSanitizeDialog = false
                    pushBytesMutation("Sanitized document metadata") { tab ->
                        PdfCoreEngine.sanitizePdf(tab.workingBytes, SanitizeConfig(rmInfo, rmXmp, rmAct, rmAnn, rmBm), tab.password)
                    }
                }) { Text("Sanitize") }
            },
            dismissButton = { TextButton(onClick = { showSanitizeDialog = false }) { Text("Cancel") } }
        )
    }

    if (diffResult != null) {
        val dr = diffResult!!
        Dialog(onDismissRequest = { diffResult = null }) {
            Surface(shape = RoundedCornerShape(12.dp), modifier = Modifier.width(860.dp).height(640.dp)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Compare PDFs — Page ${dr.pageIndex + 1} vs $diffCompareName",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        Surface(color = Color(0xFFFEE2E2), shape = RoundedCornerShape(6.dp)) {
                            Text(
                                String.format("%.2f%% pixels changed", dr.changedPercent),
                                color = Color(0xFF991B1B),
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        IconButton(onClick = { diffResult = null }) { Icon(Icons.Default.Close, contentDescription = "Close") }
                    }
                    Row(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(modifier = Modifier.weight(1f).fillMaxHeight().border(1.dp, MaterialTheme.colorScheme.surfaceVariant).verticalScroll(rememberScrollState()), contentAlignment = Alignment.TopCenter) {
                            dr.diffImage?.let {
                                Image(bitmap = it.toComposeImageBitmap(), contentDescription = "Pixel diff", modifier = Modifier.fillMaxWidth(), contentScale = ContentScale.Fit)
                            }
                        }
                        LazyColumn(modifier = Modifier.weight(1f).fillMaxHeight().border(1.dp, MaterialTheme.colorScheme.surfaceVariant).padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            if (dr.diffLines.isEmpty()) {
                                item { Text("No text differences on this page.", style = MaterialTheme.typography.bodySmall) }
                            } else {
                                itemsIndexed(dr.diffLines) { _, (sign, line) ->
                                    val bg = if (sign == '+') Color(0xFFDCFCE7) else Color(0xFFFEE2E2)
                                    val fg = if (sign == '+') Color(0xFF166534) else Color(0xFF991B1B)
                                    Text(
                                        "$sign $line",
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 11.sp,
                                        color = fg,
                                        modifier = Modifier.fillMaxWidth().background(bg).padding(horizontal = 4.dp, vertical = 1.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WelcomeEmptyState(onOpen: () -> Unit, onMerge: () -> Unit, onImagesToPdf: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.padding(32.dp)) {
        Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(72.dp), tint = MaterialTheme.colorScheme.primary)
        Text("FreePDF Studio", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
        Text(
            "100% local, privacy-first PDF viewer, annotator, editor, organizer, converter & security toolkit.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.secondary
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 8.dp)) {
            Button(onClick = onOpen) {
                Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Open PDF")
            }
            OutlinedButton(onClick = onMerge) {
                Icon(Icons.Default.MergeType, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Merge PDFs")
            }
            OutlinedButton(onClick = onImagesToPdf) {
                Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Images → PDF")
            }
        }
    }
}

@Composable
private fun RightToolPanel(
    tab: WorkspaceTab,
    toolTab: ToolTab,
    activeTool: DesktopTool,
    onSelectTool: (DesktopTool) -> Unit,
    activeColor: Long,
    onSelectColor: (Long) -> Unit,
    strokeWidth: Float,
    onStrokeWidthChange: (Float) -> Unit,
    activeStamp: String,
    onSelectStamp: (String) -> Unit,
    onSearch: (String) -> Unit,
    onNextHit: () -> Unit,
    onPrevHit: () -> Unit,
    onBurnAnnotations: () -> Unit,
    onDeleteAnnotation: (String) -> Unit,
    onAddImage: () -> Unit,
    onOpenWatermark: () -> Unit,
    onOpenHeaderFooter: () -> Unit,
    onCropMargins: (Float, Boolean) -> Unit,
    onInsertBlank: () -> Unit,
    onRotate: (Int, Boolean) -> Unit,
    onDuplicate: () -> Unit,
    onDeletePage: () -> Unit,
    onMovePage: (Int) -> Unit,
    onExtractPage: () -> Unit,
    onMerge: () -> Unit,
    onSplit: (Int) -> Unit,
    onCompress: (CompressionLevel) -> Unit,
    onExportImages: (String) -> Unit,
    onImagesToPdf: () -> Unit,
    onExportText: () -> Unit,
    onTextToPdf: () -> Unit,
    onOpenEncrypt: () -> Unit,
    onUnlock: () -> Unit,
    onOpenSanitize: () -> Unit,
    onComparePdf: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(toolTab.label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        HorizontalDivider()

        when (toolTab) {
            ToolTab.VIEW -> {
                var query by remember(tab.id) { mutableStateOf(tab.searchQuery) }
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text("Search text") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(onClick = { onSearch(query) }, modifier = Modifier.weight(1f)) { Text("Find") }
                    OutlinedButton(onClick = onPrevHit, enabled = tab.searchHits.isNotEmpty()) { Text("↑") }
                    OutlinedButton(onClick = onNextHit, enabled = tab.searchHits.isNotEmpty()) { Text("↓") }
                }
                if (tab.searchHits.isNotEmpty()) {
                    Text("${tab.currentHitIndex + 1} / ${tab.searchHits.size} page match(es)", style = MaterialTheme.typography.labelSmall)
                    tab.searchHits.take(6).forEach { hit ->
                        Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(6.dp), modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(6.dp)) {
                                Text("Page ${hit.pageIndex + 1}", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                Text(hit.snippet, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
                HorizontalDivider()
                Text("Document Info", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                Text("File: ${tab.title}", style = MaterialTheme.typography.bodySmall)
                Text("Pages: ${tab.pageCount}", style = MaterialTheme.typography.bodySmall)
                Text("Size: ${tab.workingBytes.size / 1024} KB", style = MaterialTheme.typography.bodySmall)
                Text("Bookmarks: ${tab.bookmarks.size}", style = MaterialTheme.typography.bodySmall)
            }

            ToolTab.ANNOTATE -> {
                Text("Drawing & Markup Tools", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                val tools = listOf(
                    DesktopTool.SELECT, DesktopTool.HIGHLIGHT, DesktopTool.INK,
                    DesktopTool.RECTANGLE, DesktopTool.ELLIPSE, DesktopTool.LINE,
                    DesktopTool.ARROW, DesktopTool.TEXT_BOX, DesktopTool.STICKY_NOTE, DesktopTool.STAMP
                )
                tools.chunked(2).forEach { rowTools ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        rowTools.forEach { t ->
                            FilterChip(
                                selected = activeTool == t,
                                onClick = { onSelectTool(t) },
                                label = { Text(t.label, fontSize = 11.sp) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
                OutlinedButton(onClick = onAddImage, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Place Image")
                }
                Text("Color", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PaletteSwatches.forEach { (argb, _) ->
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(Color(argb.toInt()))
                                .border(if (activeColor == argb) 3.dp else 1.dp, if (activeColor == argb) MaterialTheme.colorScheme.primary else Color.Gray, CircleShape)
                                .clickable { onSelectColor(argb) }
                        )
                    }
                }
                Text("Stroke Width: ${String.format("%.1f", strokeWidth)} pt", style = MaterialTheme.typography.labelMedium)
                Slider(value = strokeWidth, onValueChange = onStrokeWidthChange, valueRange = 1f..8f)

                if (activeTool == DesktopTool.STAMP) {
                    Text("Stamp Preset", style = MaterialTheme.typography.labelMedium)
                    StampPresets.chunked(2).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                            row.forEach { s ->
                                FilterChip(selected = activeStamp == s, onClick = { onSelectStamp(s) }, label = { Text(s, fontSize = 10.sp) }, modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }

                Button(enabled = tab.annotations.isNotEmpty(), onClick = onBurnAnnotations, modifier = Modifier.fillMaxWidth()) {
                    Text("Apply Marks (${tab.annotations.size})")
                }
                tab.annotations.filter { it.pageIndex == tab.currentPage }.forEach { ann ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text(ann.tool.label + if (ann.text.isNotBlank()) ": ${ann.text.take(14)}" else "", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        IconButton(onClick = { onDeleteAnnotation(ann.id) }, modifier = Modifier.size(24.dp)) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete", modifier = Modifier.size(14.dp))
                        }
                    }
                }
            }

            ToolTab.EDIT -> {
                Button(onClick = { onSelectTool(DesktopTool.TEXT_BOX) }, modifier = Modifier.fillMaxWidth()) { Text("Add Text Box") }
                OutlinedButton(onClick = onAddImage, modifier = Modifier.fillMaxWidth()) { Text("Insert Image") }
                OutlinedButton(onClick = onInsertBlank, modifier = Modifier.fillMaxWidth()) { Text("Insert Blank Page") }
                OutlinedButton(onClick = onOpenWatermark, modifier = Modifier.fillMaxWidth()) { Text("Add Watermark") }
                OutlinedButton(onClick = onOpenHeaderFooter, modifier = Modifier.fillMaxWidth()) { Text("Headers, Footers & Bates") }
                HorizontalDivider()
                var cropPt by remember { mutableStateOf(24f) }
                Text("Crop Margins: ${cropPt.toInt()} pt", style = MaterialTheme.typography.labelMedium)
                Slider(value = cropPt, onValueChange = { cropPt = it }, valueRange = 8f..72f)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(onClick = { onCropMargins(cropPt, false) }, modifier = Modifier.weight(1f)) { Text("This Page", fontSize = 11.sp) }
                    OutlinedButton(onClick = { onCropMargins(cropPt, true) }, modifier = Modifier.weight(1f)) { Text("All Pages", fontSize = 11.sp) }
                }
            }

            ToolTab.ORGANIZE -> {
                Text("Current Page (${tab.currentPage + 1})", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(onClick = { onRotate(-90, false) }, modifier = Modifier.weight(1f)) { Text("↺ 90°") }
                    OutlinedButton(onClick = { onRotate(90, false) }, modifier = Modifier.weight(1f)) { Text("↻ 90°") }
                }
                OutlinedButton(onClick = { onRotate(90, true) }, modifier = Modifier.fillMaxWidth()) { Text("Rotate All Pages ↻ 90°") }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(onClick = { onMovePage(-1) }, enabled = tab.currentPage > 0, modifier = Modifier.weight(1f)) { Text("Move ↑") }
                    OutlinedButton(onClick = { onMovePage(1) }, enabled = tab.currentPage < tab.pageCount - 1, modifier = Modifier.weight(1f)) { Text("Move ↓") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(onClick = onDuplicate, modifier = Modifier.weight(1f)) { Text("Duplicate", fontSize = 11.sp) }
                    OutlinedButton(onClick = onDeletePage, enabled = tab.pageCount > 1, modifier = Modifier.weight(1f)) { Text("Delete", fontSize = 11.sp) }
                }
                OutlinedButton(onClick = onExtractPage, modifier = Modifier.fillMaxWidth()) { Text("Extract Page to PDF") }
                HorizontalDivider()
                Button(onClick = onMerge, modifier = Modifier.fillMaxWidth()) { Text("Merge Multiple PDFs") }
                var splitN by remember { mutableStateOf("1") }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(value = splitN, onValueChange = { splitN = it.filter(Char::isDigit) }, label = { Text("Every N") }, singleLine = true, modifier = Modifier.weight(1f))
                    Button(onClick = { onSplit(splitN.toIntOrNull()?.coerceAtLeast(1) ?: 1) }) { Text("Split") }
                }
                HorizontalDivider()
                Text("Compress PDF", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                CompressionLevel.entries.forEach { lvl ->
                    OutlinedButton(onClick = { onCompress(lvl) }, modifier = Modifier.fillMaxWidth()) { Text(lvl.label) }
                }
            }

            ToolTab.CONVERT -> {
                Text("Export From PDF", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                Button(onClick = { onExportImages("png") }, modifier = Modifier.fillMaxWidth()) { Text("PDF → PNG Images") }
                OutlinedButton(onClick = { onExportImages("jpg") }, modifier = Modifier.fillMaxWidth()) { Text("PDF → JPG Images") }
                OutlinedButton(onClick = onExportText, modifier = Modifier.fillMaxWidth()) { Text("PDF → Plain Text (.txt)") }
                HorizontalDivider()
                Text("Convert To PDF", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                Button(onClick = onImagesToPdf, modifier = Modifier.fillMaxWidth()) { Text("Images → PDF") }
                OutlinedButton(onClick = onTextToPdf, modifier = Modifier.fillMaxWidth()) { Text("TXT / CSV → PDF") }
            }

            ToolTab.PROTECT -> {
                val sec by remember(tab.workingBytes) { mutableStateOf(PdfCoreEngine.inspectSecurity(tab.workingBytes, tab.password)) }
                Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("Security Status", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                        Text("Encrypted: ${if (sec.isEncrypted) "Yes" else "No"}", style = MaterialTheme.typography.bodySmall)
                        Text("Metadata keys: ${sec.metadataCount}", style = MaterialTheme.typography.bodySmall)
                        Text("XMP stream: ${if (sec.hasXmp) "Present" else "None"}", style = MaterialTheme.typography.bodySmall)
                        Text("Signatures: ${sec.signatures.size}", style = MaterialTheme.typography.bodySmall)
                        sec.signatures.forEach { sig ->
                            Text("• ${sig.signerName} (${sig.subFilter})", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
                Button(onClick = onOpenEncrypt, modifier = Modifier.fillMaxWidth()) { Text("Password Protect (AES)") }
                if (tab.password.isNotEmpty() || sec.isEncrypted) {
                    OutlinedButton(onClick = onUnlock, modifier = Modifier.fillMaxWidth()) { Text("Unlock / Remove Password") }
                }
                HorizontalDivider()
                Text("Redaction", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                FilterChip(
                    selected = activeTool == DesktopTool.REDACT,
                    onClick = { onSelectTool(if (activeTool == DesktopTool.REDACT) DesktopTool.SELECT else DesktopTool.REDACT) },
                    label = { Text("Draw Redaction Box") },
                    modifier = Modifier.fillMaxWidth()
                )
                val redactCount = tab.annotations.count { it.tool == DesktopTool.REDACT }
                Button(enabled = redactCount > 0, onClick = onBurnAnnotations, modifier = Modifier.fillMaxWidth()) {
                    Text("Apply Redactions ($redactCount)")
                }
                HorizontalDivider()
                OutlinedButton(onClick = onOpenSanitize, modifier = Modifier.fillMaxWidth()) { Text("Sanitize Metadata") }
                OutlinedButton(onClick = onComparePdf, modifier = Modifier.fillMaxWidth()) { Text("Compare Two PDFs (Diff)") }
            }
        }
    }
}
