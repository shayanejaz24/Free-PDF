package com.example.freepdf.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.freepdf.model.BackgroundConfig
import com.example.freepdf.model.HeaderFooterConfig
import com.example.freepdf.model.LinkTarget
import com.example.freepdf.model.PdfFontFamily
import com.example.freepdf.model.PdfLinkItem
import com.example.freepdf.model.WatermarkConfig
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TextBlockEditorDialog(
    initialText: String,
    initialFontFamily: PdfFontFamily,
    initialFontSizePt: Float,
    initialColorArgb: Long,
    isNewText: Boolean,
    isAlreadyCommitted: Boolean,
    onSave: (text: String, fontFamily: PdfFontFamily, fontSizePt: Float, colorArgb: Long) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit
) {
    var text by remember(initialText) { mutableStateOf(initialText) }
    var fontFamily by remember(initialFontFamily) { mutableStateOf(initialFontFamily) }
    var fontSize by remember(initialFontSizePt) { mutableFloatStateOf(initialFontSizePt.coerceIn(8f, 44f)) }
    var colorArgb by remember(initialColorArgb) { mutableLongStateOf(initialColorArgb) }

    val colorChoices = listOf(0xFF0F172AL, 0xFFDC2626L, 0xFF2563EBL, 0xFF16A34AL, 0xFF7C3AEDL)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                when {
                    isNewText && !isAlreadyCommitted -> "Add Text to Page"
                    isNewText -> "Edit Added Text"
                    else -> "Edit PDF Text Block"
                }
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("Text content") },
                    minLines = 2,
                    maxLines = 5,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("text_block_input")
                )

                Text("Font family", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PdfFontFamily.entries.forEach { family ->
                        FilterChip(
                            selected = fontFamily == family,
                            onClick = { fontFamily = family },
                            label = { Text(family.displayName) }
                        )
                    }
                }

                Text(
                    "Font size: ${fontSize.roundToInt()} pt",
                    style = MaterialTheme.typography.labelMedium
                )
                Slider(
                    value = fontSize,
                    onValueChange = { fontSize = it },
                    valueRange = 8f..42f
                )

                Text("Text color", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    colorChoices.forEach { argb ->
                        val selected = colorArgb == argb
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clickable { colorArgb = argb }
                                .padding(4.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(26.dp)
                                    .clip(CircleShape)
                                    .background(Color(argb))
                                    .border(
                                        width = if (selected) 3.dp else 1.dp,
                                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                        shape = CircleShape
                                    )
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(text, fontFamily, fontSize, colorArgb) },
                enabled = !isNewText || text.isNotBlank(),
                modifier = Modifier.testTag("save_text_block_button")
            ) {
                Text("Apply")
            }
        },
        dismissButton = {
            Row {
                if (onDelete != null) {
                    TextButton(onClick = onDelete) {
                        Text("Delete", color = MaterialTheme.colorScheme.error)
                    }
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        }
    )
}

@Composable
fun HeaderFooterBatesDialog(
    initialConfig: HeaderFooterConfig,
    onApply: (HeaderFooterConfig) -> Unit,
    onDismiss: () -> Unit
) {
    var headerLeft by remember { mutableStateOf(initialConfig.headerLeft) }
    var headerCenter by remember { mutableStateOf(initialConfig.headerCenter) }
    var headerRight by remember { mutableStateOf(initialConfig.headerRight) }
    var footerLeft by remember { mutableStateOf(initialConfig.footerLeft) }
    var footerCenter by remember { mutableStateOf(initialConfig.footerCenter) }
    var footerRight by remember { mutableStateOf(initialConfig.footerRight) }
    var pageNumberEnabled by remember { mutableStateOf(initialConfig.pageNumberEnabled) }
    var batesEnabled by remember { mutableStateOf(initialConfig.batesEnabled) }
    var batesPrefix by remember { mutableStateOf(initialConfig.batesPrefix) }
    var batesStartText by remember { mutableStateOf(initialConfig.batesStartNumber.toString()) }
    var batesDigits by remember { mutableIntStateOf(initialConfig.batesDigits) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Headers, Footers & Bates") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Headers", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                OutlinedTextField(
                    value = headerLeft,
                    onValueChange = { headerLeft = it },
                    label = { Text("Header Left") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = headerCenter,
                    onValueChange = { headerCenter = it },
                    label = { Text("Header Center") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = headerRight,
                    onValueChange = { headerRight = it },
                    label = { Text("Header Right") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                HorizontalDivider()
                Text("Footers & Page Numbers", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                OutlinedTextField(
                    value = footerLeft,
                    onValueChange = { footerLeft = it },
                    label = { Text("Footer Left") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = footerCenter,
                    onValueChange = { footerCenter = it },
                    label = { Text("Footer Center (blank = auto page #)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = footerRight,
                    onValueChange = { footerRight = it },
                    label = { Text("Footer Right (blank = Bates #)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Automatic Page X of Y", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = pageNumberEnabled, onCheckedChange = { pageNumberEnabled = it })
                }

                HorizontalDivider()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Bates Numbering", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = batesEnabled, onCheckedChange = { batesEnabled = it })
                }

                if (batesEnabled) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = batesPrefix,
                            onValueChange = { batesPrefix = it },
                            label = { Text("Prefix") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = batesStartText,
                            onValueChange = { batesStartText = it.filter(Char::isDigit) },
                            label = { Text("Start #") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Text("Digits: $batesDigits", style = MaterialTheme.typography.labelMedium)
                    Slider(
                        value = batesDigits.toFloat(),
                        onValueChange = { batesDigits = it.roundToInt().coerceIn(3, 10) },
                        valueRange = 3f..10f
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onApply(
                        initialConfig.copy(
                            headerLeft = headerLeft.trim(),
                            headerCenter = headerCenter.trim(),
                            headerRight = headerRight.trim(),
                            footerLeft = footerLeft.trim(),
                            footerCenter = footerCenter.trim(),
                            footerRight = footerRight.trim(),
                            pageNumberEnabled = pageNumberEnabled,
                            batesEnabled = batesEnabled,
                            batesPrefix = batesPrefix,
                            batesStartNumber = batesStartText.toIntOrNull()?.coerceAtLeast(1) ?: 1,
                            batesDigits = batesDigits
                        )
                    )
                },
                modifier = Modifier.testTag("apply_header_footer_button")
            ) {
                Text("Apply")
            }
        },
        dismissButton = {
            Row {
                if (initialConfig.hasAnyContent) {
                    TextButton(onClick = { onApply(HeaderFooterConfig()) }) {
                        Text("Clear All", color = MaterialTheme.colorScheme.error)
                    }
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        }
    )
}

@Composable
fun WatermarkDialog(
    initialConfig: WatermarkConfig,
    onApply: (WatermarkConfig) -> Unit,
    onDismiss: () -> Unit
) {
    var enabled by remember { mutableStateOf(if (initialConfig.enabled) true else true) }
    var text by remember { mutableStateOf(initialConfig.text) }
    var fontSize by remember { mutableFloatStateOf(initialConfig.fontSizePt) }
    var opacity by remember { mutableFloatStateOf(initialConfig.opacity) }
    var rotation by remember { mutableFloatStateOf(initialConfig.rotationDeg) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Watermark") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Enable Watermark", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = enabled, onCheckedChange = { enabled = it })
                }

                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("Watermark Text") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("watermark_text_input")
                )

                Text("Size: ${fontSize.roundToInt()} pt", style = MaterialTheme.typography.labelMedium)
                Slider(value = fontSize, onValueChange = { fontSize = it }, valueRange = 18f..84f)

                Text("Opacity: ${(opacity * 100).roundToInt()}%", style = MaterialTheme.typography.labelMedium)
                Slider(value = opacity, onValueChange = { opacity = it }, valueRange = 0.08f..0.75f)

                Text("Angle: ${rotation.roundToInt()}°", style = MaterialTheme.typography.labelMedium)
                Slider(value = rotation, onValueChange = { rotation = it }, valueRange = -75f..75f)
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onApply(
                        initialConfig.copy(
                            enabled = enabled && text.isNotBlank(),
                            text = text.trim().ifEmpty { "CONFIDENTIAL" },
                            fontSizePt = fontSize,
                            opacity = opacity,
                            rotationDeg = rotation
                        )
                    )
                },
                modifier = Modifier.testTag("apply_watermark_button")
            ) {
                Text("Apply")
            }
        },
        dismissButton = {
            Row {
                if (initialConfig.enabled) {
                    TextButton(onClick = { onApply(initialConfig.copy(enabled = false)) }) {
                        Text("Remove", color = MaterialTheme.colorScheme.error)
                    }
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        }
    )
}

@Composable
fun BackgroundDialog(
    initialConfig: BackgroundConfig,
    onApply: (BackgroundConfig) -> Unit,
    onDismiss: () -> Unit
) {
    var enabled by remember { mutableStateOf(true) }
    var colorArgb by remember { mutableLongStateOf(initialConfig.colorArgb) }
    var opacity by remember { mutableFloatStateOf(initialConfig.opacity) }

    val presets = listOf(
        0xFFFEF9C3L to "Warm Cream",
        0xFFE0F2FEL to "Sky Paper",
        0xFFDCFCE7L to "Soft Mint",
        0xFFF3E8FFL to "Lavender",
        0xFFF1F5F9L to "Cool Gray"
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Page Background Tint") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Enable Background Tint", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = enabled, onCheckedChange = { enabled = it })
                }

                presets.forEach { (argb, name) ->
                    val selected = colorArgb == argb
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(CircleShape)
                            .clickable { colorArgb = argb }
                            .padding(vertical = 4.dp, horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(Color(argb))
                                .border(
                                    width = if (selected) 2.5.dp else 1.dp,
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                    shape = CircleShape
                                )
                        )
                        Text(
                            text = name,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                        )
                    }
                }

                Text("Tint strength: ${(opacity * 100).roundToInt()}%", style = MaterialTheme.typography.labelMedium)
                Slider(value = opacity, onValueChange = { opacity = it }, valueRange = 0.1f..0.85f)
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onApply(BackgroundConfig(enabled = enabled, colorArgb = colorArgb, opacity = opacity)) },
                modifier = Modifier.testTag("apply_background_button")
            ) {
                Text("Apply")
            }
        },
        dismissButton = {
            Row {
                if (initialConfig.enabled) {
                    TextButton(onClick = { onApply(initialConfig.copy(enabled = false)) }) {
                        Text("Remove", color = MaterialTheme.colorScheme.error)
                    }
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        }
    )
}

@Composable
fun CropPagesDialog(
    currentPageNumber: Int,
    pageCount: Int,
    onApplyCrop: (applyToAll: Boolean, leftInset: Float, topInset: Float, rightInset: Float, bottomInset: Float) -> Unit,
    onDismiss: () -> Unit
) {
    var applyToAll by remember { mutableStateOf(false) }
    var left by remember { mutableFloatStateOf(0.05f) }
    var top by remember { mutableFloatStateOf(0.05f) }
    var right by remember { mutableFloatStateOf(0.05f) }
    var bottom by remember { mutableFloatStateOf(0.05f) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Crop Page Margins") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !applyToAll,
                        onClick = { applyToAll = false },
                        label = { Text("Page $currentPageNumber") }
                    )
                    if (pageCount > 1) {
                        FilterChip(
                            selected = applyToAll,
                            onClick = { applyToAll = true },
                            label = { Text("All $pageCount pages") }
                        )
                    }
                }

                Text("Left margin trim: ${(left * 100).roundToInt()}%", style = MaterialTheme.typography.labelMedium)
                Slider(value = left, onValueChange = { left = it }, valueRange = 0f..0.3f)

                Text("Top margin trim: ${(top * 100).roundToInt()}%", style = MaterialTheme.typography.labelMedium)
                Slider(value = top, onValueChange = { top = it }, valueRange = 0f..0.3f)

                Text("Right margin trim: ${(right * 100).roundToInt()}%", style = MaterialTheme.typography.labelMedium)
                Slider(value = right, onValueChange = { right = it }, valueRange = 0f..0.3f)

                Text("Bottom margin trim: ${(bottom * 100).roundToInt()}%", style = MaterialTheme.typography.labelMedium)
                Slider(value = bottom, onValueChange = { bottom = it }, valueRange = 0f..0.3f)
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onApplyCrop(applyToAll, left, top, right, bottom) },
                modifier = Modifier.testTag("apply_crop_button")
            ) {
                Text("Crop")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun LinkEditorDialog(
    initialLink: PdfLinkItem?,
    pageCount: Int,
    onSave: (label: String, target: LinkTarget) -> Unit,
    onFollowLink: ((PdfLinkItem) -> Unit)?,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit
) {
    val initialIsUrl = initialLink?.target !is LinkTarget.InternalPage
    var isExternalUrl by remember { mutableStateOf(initialIsUrl) }
    var urlText by remember {
        mutableStateOf((initialLink?.target as? LinkTarget.ExternalUrl)?.url ?: "https://")
    }
    var pageInput by remember {
        val initPage = ((initialLink?.target as? LinkTarget.InternalPage)?.targetPageIndex ?: 0) + 1
        mutableStateOf(initPage.toString())
    }
    var labelText by remember { mutableStateOf(initialLink?.label.orEmpty()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initialLink != null) "Edit PDF Link" else "Add PDF Link") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = isExternalUrl,
                        onClick = { isExternalUrl = true },
                        label = { Text("Web URL") }
                    )
                    FilterChip(
                        selected = !isExternalUrl,
                        onClick = { isExternalUrl = false },
                        label = { Text("Internal Page") }
                    )
                }

                if (isExternalUrl) {
                    OutlinedTextField(
                        value = urlText,
                        onValueChange = { urlText = it },
                        label = { Text("Destination URL") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("link_url_input")
                    )
                } else {
                    OutlinedTextField(
                        value = pageInput,
                        onValueChange = { pageInput = it.filter(Char::isDigit) },
                        label = { Text("Target Page (1..$pageCount)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("link_page_input")
                    )
                }

                OutlinedTextField(
                    value = labelText,
                    onValueChange = { labelText = it },
                    label = { Text("Link label (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (initialLink != null && onFollowLink != null) {
                    Spacer(modifier = Modifier.size(2.dp))
                    TextButton(onClick = { onFollowLink(initialLink) }) {
                        Text("Open / Jump to Link Target")
                    }
                }
            }
        },
        confirmButton = {
            val targetPageIdx = (pageInput.toIntOrNull() ?: 1).coerceIn(1, pageCount.coerceAtLeast(1)) - 1
            val valid = if (isExternalUrl) urlText.trim().length >= 4 else pageCount >= 1
            TextButton(
                onClick = {
                    val target = if (isExternalUrl) {
                        val normalizedUrl = urlText.trim().let { u ->
                            if (u.startsWith("http://") || u.startsWith("https://") || u.startsWith("mailto:")) u
                            else "https://$u"
                        }
                        LinkTarget.ExternalUrl(normalizedUrl)
                    } else {
                        LinkTarget.InternalPage(targetPageIdx)
                    }
                    val resolvedLabel = labelText.trim().ifEmpty {
                        when (target) {
                            is LinkTarget.ExternalUrl -> target.url
                            is LinkTarget.InternalPage -> "Page ${target.targetPageIndex + 1}"
                        }
                    }
                    onSave(resolvedLabel, target)
                },
                enabled = valid,
                modifier = Modifier.testTag("save_link_button")
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            Row {
                if (onDelete != null) {
                    TextButton(onClick = onDelete) {
                        Text("Delete", color = MaterialTheme.colorScheme.error)
                    }
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        }
    )
}
