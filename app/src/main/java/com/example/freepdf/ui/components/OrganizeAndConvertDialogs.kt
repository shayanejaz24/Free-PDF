package com.example.freepdf.ui.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.freepdf.data.MergeSourceSpec
import com.example.freepdf.model.CompressionPreset
import com.example.freepdf.model.ExportImageFormat
import com.example.freepdf.model.OfficeExportFormat
import com.example.freepdf.model.PdfDocumentTab
import com.example.freepdf.model.SplitMode
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

private data class MergeUiItem(
    val uid: String = UUID.randomUUID().toString(),
    val title: String,
    val subtitle: String,
    val spec: MergeSourceSpec
)

@Composable
fun MergePdfsDialog(
    openTabs: List<PdfDocumentTab>,
    activeTabId: String?,
    resolveDisplayName: (Uri) -> String,
    onMerge: (List<MergeSourceSpec>, String) -> Unit,
    onDismiss: () -> Unit
) {
    val mergeItems = remember {
        mutableStateListOf<MergeUiItem>().apply {
            val active = openTabs.firstOrNull { it.id == activeTabId }
            if (active != null) {
                add(
                    MergeUiItem(
                        title = active.displayName,
                        subtitle = "${active.pageCount} pages · Active tab",
                        spec = MergeSourceSpec.OpenTab(active)
                    )
                )
            }
        }
    }
    var outputName by remember { mutableStateOf("Merged_Document.pdf") }

    val addFilesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        uris.forEach { uri ->
            val name = resolveDisplayName(uri)
            mergeItems.add(
                MergeUiItem(
                    title = name,
                    subtitle = "Device PDF",
                    spec = MergeSourceSpec.ExternalUri(uri, name)
                )
            )
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Merge Multiple PDFs") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = outputName,
                    onValueChange = { outputName = it },
                    label = { Text("Merged file name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { addFilesLauncher.launch(arrayOf("application/pdf")) },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("merge_add_device_pdfs")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Add Device PDFs")
                    }
                }

                if (openTabs.isNotEmpty()) {
                    Text(
                        text = "Quick-add open tabs:",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    openTabs.forEach { tab ->
                        OutlinedButton(
                            onClick = {
                                mergeItems.add(
                                    MergeUiItem(
                                        title = tab.displayName,
                                        subtitle = "${tab.pageCount} pages · Open tab",
                                        spec = MergeSourceSpec.OpenTab(tab)
                                    )
                                )
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(44.dp)
                        ) {
                            Text(
                                text = "+ ${tab.displayName} (${tab.pageCount}p)",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                HorizontalDivider()

                Text(
                    text = "Merge Order (${mergeItems.size} selected)",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )

                if (mergeItems.isEmpty()) {
                    Text(
                        text = "Add at least 2 PDF files above.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    mergeItems.forEachIndexed { idx, item ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${idx + 1}. ${item.title}",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = item.subtitle,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        if (idx > 0) {
                                            val moved = mergeItems.removeAt(idx)
                                            mergeItems.add(idx - 1, moved)
                                        }
                                    },
                                    enabled = idx > 0
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ArrowUpward,
                                        contentDescription = "Move up",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        if (idx < mergeItems.lastIndex) {
                                            val moved = mergeItems.removeAt(idx)
                                            mergeItems.add(idx + 1, moved)
                                        }
                                    },
                                    enabled = idx < mergeItems.lastIndex
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ArrowDownward,
                                        contentDescription = "Move down",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                IconButton(onClick = { mergeItems.removeAt(idx) }) {
                                    Icon(
                                        imageVector = Icons.Outlined.DeleteOutline,
                                        contentDescription = "Remove from merge",
                                        modifier = Modifier.size(18.dp),
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onMerge(mergeItems.map { it.spec }, outputName) },
                enabled = mergeItems.size >= 2,
                modifier = Modifier.testTag("merge_confirm_button")
            ) {
                Text("Merge (${mergeItems.size})")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SplitPdfDialog(
    pageCount: Int,
    hasBookmarks: Boolean,
    onSplit: (mode: SplitMode, rangeSpec: String, everyN: Int, maxSizeKb: Int, openAsTabs: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var mode by remember { mutableStateOf(SplitMode.RANGES) }
    var rangeSpec by remember(pageCount) {
        mutableStateOf(
            if (pageCount >= 2) "1-${max(1, pageCount / 2)}, ${max(1, pageCount / 2) + 1}-$pageCount" else "1"
        )
    }
    var everyNText by remember { mutableStateOf("2") }
    var maxKbText by remember { mutableStateOf("500") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Split PDF ($pageCount pages)") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SplitMode.entries.forEach { m ->
                        FilterChip(
                            selected = mode == m,
                            onClick = { mode = m },
                            label = { Text(m.label) }
                        )
                    }
                }

                when (mode) {
                    SplitMode.RANGES -> {
                        OutlinedTextField(
                            value = rangeSpec,
                            onValueChange = { rangeSpec = it },
                            label = { Text("Page ranges (comma-separated)") },
                            supportingText = { Text("Example: 1-3, 4-6, 8") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    SplitMode.EVERY_N_PAGES -> {
                        OutlinedTextField(
                            value = everyNText,
                            onValueChange = { everyNText = it.filter { ch -> ch.isDigit() } },
                            label = { Text("Pages per split file") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    SplitMode.MAX_SIZE -> {
                        OutlinedTextField(
                            value = maxKbText,
                            onValueChange = { maxKbText = it.filter { ch -> ch.isDigit() } },
                            label = { Text("Target max size per part (KB)") },
                            supportingText = { Text("Minimum 16 KB; single oversized pages remain 1 file") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    SplitMode.BOOKMARKS -> {
                        Text(
                            text = if (hasBookmarks) {
                                "Splits at every top-level document bookmark."
                            } else {
                                "No PDF outline bookmarks found—each page will be split into its own PDF."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        onSplit(
                            mode,
                            rangeSpec,
                            everyNText.toIntOrNull() ?: 2,
                            maxKbText.toIntOrNull() ?: 500,
                            false
                        )
                    },
                    modifier = Modifier.testTag("split_export_zip_button")
                ) {
                    Text("Export ZIP")
                }
                Button(
                    onClick = {
                        onSplit(
                            mode,
                            rangeSpec,
                            everyNText.toIntOrNull() ?: 2,
                            maxKbText.toIntOrNull() ?: 500,
                            true
                        )
                    },
                    modifier = Modifier.testTag("split_open_tabs_button")
                ) {
                    Text("Open as Tabs")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun CompressPdfDialog(
    currentFileSizeBytes: Long,
    onCompress: (CompressionPreset) -> Unit,
    onDismiss: () -> Unit
) {
    var selected by remember { mutableStateOf(CompressionPreset.MEDIUM) }
    val sizeKb = max(1L, currentFileSizeBytes / 1024L)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Compress PDF") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Current working file: ${sizeKb} KB. Downsamples embedded images and strips redundant metadata.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                CompressionPreset.entries.forEach { preset ->
                    val isSel = selected == preset
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isSel) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                width = 1.dp,
                                color = if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                                shape = RoundedCornerShape(12.dp)
                            )
                            .clickable { selected = preset }
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = isSel, onClick = { selected = preset })
                            Spacer(modifier = Modifier.width(6.dp))
                            Column {
                                Text(
                                    text = preset.label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = preset.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onCompress(selected) },
                modifier = Modifier.testTag("compress_confirm_button")
            ) {
                Text("Compress")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun PdfToImagesDialog(
    pageCount: Int,
    onExportImagesZip: (ExportImageFormat, Int) -> Unit,
    onDismiss: () -> Unit
) {
    var format by remember { mutableStateOf(ExportImageFormat.PNG) }
    var widthPx by remember { mutableFloatStateOf(1400f) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Export PDF to Images ($pageCount pages)") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Image Format", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ExportImageFormat.entries.forEach { fmt ->
                        FilterChip(
                            selected = format == fmt,
                            onClick = { format = fmt },
                            label = { Text(fmt.label) }
                        )
                    }
                }
                Text(
                    text = "Page Width: ${widthPx.roundToInt()} px",
                    style = MaterialTheme.typography.labelLarge
                )
                Slider(
                    value = widthPx,
                    onValueChange = { widthPx = it },
                    valueRange = 800f..2200f
                )
                Text(
                    text = "All rendered pages will be packaged into a single .zip file saved directly on your device.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onExportImagesZip(format, widthPx.roundToInt()) },
                modifier = Modifier.testTag("export_images_zip_button")
            ) {
                Text("Save ZIP")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun PdfToOfficeDialog(
    onExportOffice: (OfficeExportFormat) -> Unit,
    onDismiss: () -> Unit
) {
    var selected by remember { mutableStateOf(OfficeExportFormat.WORD) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Convert PDF to Office (On-Device)") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OfficeExportFormat.entries.forEach { fmt ->
                    val isSel = selected == fmt
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isSel) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                width = 1.dp,
                                color = if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                                shape = RoundedCornerShape(12.dp)
                            )
                            .clickable { selected = fmt }
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = isSel, onClick = { selected = fmt })
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = fmt.label,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
                Text(
                    text = "Best-effort local extraction: preserves reading order paragraphs (.docx), coordinate-clustered rows (.xlsx), and per-page slides (.pptx). Complex graphics or scanned pages require OCR (Phase 5).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onExportOffice(selected) },
                modifier = Modifier.testTag("export_office_confirm_button")
            ) {
                Text("Export ${selected.ext.uppercase()}")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun PdfToTextPreviewDialog(
    extractedText: String,
    onSaveTextFile: () -> Unit,
    onDismiss: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var copiedNotice by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Extracted Plain Text") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 120.dp, max = 320.dp)
                ) {
                    SelectionContainer {
                        Text(
                            text = extractedText,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier
                                .verticalScroll(rememberScrollState())
                                .padding(12.dp)
                        )
                    }
                }
                if (copiedNotice) {
                    Text(
                        text = "Copied to clipboard",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        clipboard.setText(AnnotatedString(extractedText))
                        copiedNotice = true
                    },
                    modifier = Modifier.testTag("pdf_text_copy_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ContentCopy,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Copy")
                }
                Button(
                    onClick = onSaveTextFile,
                    modifier = Modifier.testTag("pdf_text_save_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Save .txt")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}
