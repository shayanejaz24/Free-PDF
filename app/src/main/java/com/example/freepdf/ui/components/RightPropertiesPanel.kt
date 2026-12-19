package com.example.freepdf.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.RotateLeft
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.freepdf.model.PdfDocumentTab
import com.example.freepdf.model.ScrollMode
import com.example.freepdf.model.ZoomMode
import kotlin.math.roundToInt

@Composable
fun RightPropertiesPanel(
    tab: PdfDocumentTab,
    nightInkMode: Boolean,
    onRotateCurrentPage: (Int) -> Unit,
    onRotateAllPages: (Int) -> Unit,
    onSetZoomMode: (ZoomMode) -> Unit,
    onSetScrollMode: (ScrollMode) -> Unit,
    onToggleNightInk: () -> Unit,
    onSelectAllPageText: () -> Unit,
    onOpenShortcuts: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .width(276.dp)
            .fillMaxHeight(),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Properties & View",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.testTag("close_properties_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close properties",
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // Local Auto-Save Guarantee Card
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Column {
                        Text(
                            text = if (tab.isDirty) "Unsaved edits · Auto-saved locally" else "Session synced locally",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Text(
                            text = "Files stay 100% on your device.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))

            // Page & View Layout Controls
            Text(
                text = "PAGE DISPLAY",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = tab.zoomMode == ZoomMode.FIT_WIDTH,
                    onClick = { onSetZoomMode(ZoomMode.FIT_WIDTH) },
                    label = { Text("Fit Width") },
                    modifier = Modifier.testTag("prop_fit_width_chip")
                )
                FilterChip(
                    selected = tab.zoomMode == ZoomMode.FIT_PAGE,
                    onClick = { onSetZoomMode(ZoomMode.FIT_PAGE) },
                    label = { Text("Fit Page") },
                    modifier = Modifier.testTag("prop_fit_page_chip")
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = tab.scrollMode == ScrollMode.CONTINUOUS,
                    onClick = { onSetScrollMode(ScrollMode.CONTINUOUS) },
                    label = { Text("Continuous") },
                    modifier = Modifier.testTag("prop_scroll_continuous_chip")
                )
                FilterChip(
                    selected = tab.scrollMode == ScrollMode.SINGLE_PAGE,
                    onClick = { onSetScrollMode(ScrollMode.SINGLE_PAGE) },
                    label = { Text("Single") },
                    modifier = Modifier.testTag("prop_scroll_single_chip")
                )
            }

            FilterChip(
                selected = nightInkMode,
                onClick = onToggleNightInk,
                label = { Text("Invert Page Colors (Night Reading)") },
                modifier = Modifier.testTag("prop_night_ink_chip")
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))

            // Rotation Tools
            Text(
                text = "ROTATION (UNDOABLE)",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { onRotateCurrentPage(-90) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("prop_rotate_ccw_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.RotateLeft,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Page -90°")
                }
                OutlinedButton(
                    onClick = { onRotateCurrentPage(90) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("prop_rotate_cw_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.RotateRight,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Page +90°")
                }
            }
            OutlinedButton(
                onClick = { onRotateAllPages(90) },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("prop_rotate_all_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.RotateRight,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Rotate All Pages +90°")
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))

            // Document Details
            Text(
                text = "DOCUMENT METADATA",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            val currentDim = tab.effectiveSizeForPage(tab.currentPage)
            val widthIn = "%.2f".format(currentDim.widthPt / 72f)
            val heightIn = "%.2f".format(currentDim.heightPt / 72f)
            val sizeKb = (tab.fileSizeBytes / 1024.0).roundToInt()
            val sizeLabel = if (sizeKb >= 1024) "%.2f MB".format(sizeKb / 1024.0) else "$sizeKb KB"

            MetadataRow("File", tab.displayName)
            MetadataRow("Size", sizeLabel)
            MetadataRow("Pages", "${tab.pageCount}")
            MetadataRow("Page ${tab.currentPage + 1}", "${currentDim.widthPt.roundToInt()} × ${currentDim.heightPt.roundToInt()} pt ($widthIn × $heightIn in)")
            MetadataRow("PDF Ver", tab.metadata.pdfVersion)
            if (tab.metadata.title.isNotBlank()) MetadataRow("Title", tab.metadata.title)
            if (tab.metadata.author.isNotBlank()) MetadataRow("Author", tab.metadata.author)
            if (tab.metadata.creator.isNotBlank()) MetadataRow("Creator", tab.metadata.creator)

            Spacer(modifier = Modifier.height(4.dp))

            OutlinedButton(
                onClick = onSelectAllPageText,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("prop_select_page_text_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.SelectAll,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Select Text on Current Page")
            }

            OutlinedButton(
                onClick = onOpenShortcuts,
                colors = ButtonDefaults.outlinedButtonColors(),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("prop_shortcuts_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Keyboard,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Keyboard Shortcuts")
            }
        }
    }
}

@Composable
private fun MetadataRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(74.dp)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
    }
}
