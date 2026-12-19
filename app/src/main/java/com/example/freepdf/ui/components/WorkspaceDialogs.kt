package com.example.freepdf.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.rounded.CallMerge
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Collections
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EmptyWorkspaceScreen(
    isDropTargetActive: Boolean,
    onOpenPdfClick: () -> Unit,
    onOpenSampleClick: () -> Unit,
    onScanToPdfClick: () -> Unit,
    onImagesToPdfClick: () -> Unit,
    onMergePdfsClick: () -> Unit,
    onDocToPdfClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bgBrush = Brush.verticalGradient(
        colors = listOf(
            MaterialTheme.colorScheme.background,
            MaterialTheme.colorScheme.surfaceVariant
        )
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(bgBrush)
            .navigationBarsPadding()
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            shadowElevation = 4.dp,
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .border(
                    width = if (isDropTargetActive) 2.5.dp else 1.dp,
                    color = if (isDropTargetActive) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                    shape = RoundedCornerShape(24.dp)
                )
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_empty_workspace),
                    contentDescription = "FreePDF workspace illustration",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(176.dp)
                        .clip(RoundedCornerShape(16.dp))
                )

                Text(
                    text = stringResource(R.string.empty_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = stringResource(R.string.empty_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FeatureBadge(Icons.Rounded.Lock, "100% On-Device")
                    FeatureBadge(Icons.Rounded.Speed, "500+ Page Ready")
                    FeatureBadge(Icons.Outlined.AutoAwesome, "MIT Open Source")
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Button(
                        onClick = onOpenPdfClick,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("empty_open_pdf_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.FolderOpen,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.action_open_pdf))
                    }

                    OutlinedButton(
                        onClick = onOpenSampleClick,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("empty_open_sample_button")
                    ) {
                        Text(stringResource(R.string.action_open_sample))
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onScanToPdfClick,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("empty_scan_pdf_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CameraAlt,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Scan to PDF")
                    }
                    OutlinedButton(
                        onClick = onImagesToPdfClick,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("empty_images_to_pdf_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Collections,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Images → PDF")
                    }
                    OutlinedButton(
                        onClick = onMergePdfsClick,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("empty_merge_pdfs_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CallMerge,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Merge PDFs")
                    }
                    OutlinedButton(
                        onClick = onDocToPdfClick,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("empty_doc_to_pdf_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Description,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Doc / HTML → PDF")
                    }
                }

                Text(
                    text = stringResource(R.string.empty_drop_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
private fun FeatureBadge(icon: ImageVector, label: String) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(14.dp),
                tint = MaterialTheme.colorScheme.primary
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
        }
    }
}

@Composable
fun ShortcutsDialog(onDismiss: () -> Unit) {
    val shortcuts = listOf(
        "Ctrl + O" to "Open PDF file(s)",
        "Ctrl + S" to "Download / export edited PDF",
        "Ctrl + F" to "Toggle search bar",
        "Ctrl + Z" to "Undo last edit",
        "Ctrl + Y / Ctrl+Shift+Z" to "Redo edit",
        "Ctrl + = / Ctrl + -" to "Zoom in / Zoom out",
        "Ctrl + 0" to "Reset zoom (Fit Width)",
        "Left / PageUp" to "Previous page",
        "Right / PageDown" to "Next page",
        "Escape" to "Close search or clear selection"
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Keyboard Shortcuts") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                shortcuts.forEach { (keys, desc) ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = desc,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer
                        ) {
                            Text(
                                text = keys,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Done") }
        }
    )
}

@Composable
fun RoadmapAndInfoDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("FreePDF · Phases 1–5 Complete") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Complete On-Device PDF Suite",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    text = "• Phase 1 (View): Multi-tab workspace, lazy 500+ page rendering, drag-and-drop, thumbnails & outline, search highlights, text copy, dark/night-ink mode, undo/redo & export.\n" +
                        "• Phase 2 (Annotate & Forms): Highlight, underline, strikethrough, sticky notes, ink, shapes, text boxes, stamps, image insert, local e-signatures, and AcroForm fill/create/flatten.\n" +
                        "• Phase 3 (Edit): Edit existing text blocks, add styled text, move/resize/delete images, insert/delete/replace/crop pages, headers/footers/Bates numbering, watermarks, backgrounds, and links.\n" +
                        "• Phase 4 (Organize & Convert): Drag-to-reorder Page Manager, Merge, Split, Compress, PDF↔Images, PDF→TXT/DOCX/XLSX/PPTX, HTML/DOCX/XLSX/CSV→PDF, and CameraX Scan to PDF.\n" +
                        "• Phase 5 (Security & Advanced): AES-256/128 password protection & permissions, permanent content redaction, metadata & JS sanitization, multi-language ML Kit OCR, side-by-side PDF compare, PKCS#12 digital signatures, and optional AI sidebar.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                HorizontalDivider()

                Text(
                    text = "Known Limitations",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "• PDF ↔ Word/Excel/PowerPoint conversion is best-effort on-device (extracts paragraphs, coordinate-clustered rows, and slides); intricate vector styling or macros are simplified.\n" +
                        "• Embedded OCR invisible text layers use system TTF fonts when available, falling back to Helvetica ASCII on devices lacking standalone CJK .ttf font files.\n" +
                        "• Self-signed PKCS#12 certificates created on-device provide cryptographic tamper evidence but are not issued by an external commercial Certificate Authority.\n" +
                        "• Side-by-side PDF comparison performs page-by-page LCS diff on extracted text plus visual previews; vector-only shape changes without text must be inspected visually.\n" +
                        "• Optional AI Assistant sends extracted text excerpts only when you open the sidebar and tap an AI action; all other PDF operations never leave your device.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}
