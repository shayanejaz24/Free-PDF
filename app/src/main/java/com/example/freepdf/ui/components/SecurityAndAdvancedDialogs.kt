package com.example.freepdf.ui.components

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.CompareArrows
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.minimumInteractiveComponentSize
import com.example.freepdf.engine.CertificateAliasInfo
import com.example.freepdf.engine.PdfBitmapRenderer
import com.example.freepdf.engine.PixelDiffResult
import com.example.freepdf.model.DiffKind
import com.example.freepdf.model.EncryptionKeyLength
import com.example.freepdf.model.OcrScriptLanguage
import com.example.freepdf.model.PdfComparisonReport
import com.example.freepdf.model.PdfDocumentTab
import com.example.freepdf.model.PdfPermissionsConfig
import com.example.freepdf.model.PdfSecurityInspection
import com.example.freepdf.model.SanitizeOptions
import com.example.freepdf.model.SavedCertVaultEntry
import com.example.freepdf.model.SignatureTrustStatus
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun UnlockPdfPasswordDialog(
    displayName: String,
    isRemovingEncryptionOnActiveTab: Boolean,
    errorHint: String?,
    onUnlock: (password: String) -> Unit,
    onDismiss: () -> Unit
) {
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Outlined.LockOpen,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = if (isRemovingEncryptionOnActiveTab) {
                    "Unlock & Remove Encryption"
                } else {
                    "Password-Protected PDF"
                }
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (isRemovingEncryptionOnActiveTab) {
                        "Enter the User or Owner password for \"$displayName\" to permanently remove encryption from this working copy."
                    } else {
                        "\"$displayName\" is encrypted. Enter its User or Owner password to open it locally."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("PDF Password") },
                    singleLine = true,
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    trailingIcon = {
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(
                                imageVector = if (showPassword) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                contentDescription = if (showPassword) "Hide password" else "Show password"
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("unlock_password_input")
                )

                if (!errorHint.isNullOrBlank()) {
                    Text(
                        text = errorHint,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onUnlock(password) },
                modifier = Modifier.testTag("unlock_confirm_button")
            ) {
                Text(if (isRemovingEncryptionOnActiveTab) "Unlock Tab" else "Open PDF")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun ProtectAndPermissionsDialog(
    displayName: String,
    inspection: PdfSecurityInspection?,
    onExportProtected: (
        userPassword: String,
        ownerPassword: String,
        keyLength: EncryptionKeyLength,
        permissions: PdfPermissionsConfig
    ) -> Unit,
    onOpenUnlockActiveTab: () -> Unit,
    onDismiss: () -> Unit
) {
    var userPassword by remember { mutableStateOf("") }
    var ownerPassword by remember { mutableStateOf("") }
    var showPasswords by remember { mutableStateOf(false) }
    var keyLength by remember { mutableStateOf(EncryptionKeyLength.AES_256) }
    var permissions by remember { mutableStateOf(PdfPermissionsConfig()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Outlined.Lock,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = { Text("Password Protect & Permissions") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (inspection?.isEncrypted == true) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Currently encrypted (${inspection.keyLengthBits}-bit)",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                            OutlinedButton(
                                onClick = {
                                    onDismiss()
                                    onOpenUnlockActiveTab()
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("protect_remove_existing_button")
                            ) {
                                Text("Remove Existing Password / Security")
                            }
                        }
                    }
                }

                Text(
                    text = "Export an encrypted copy of \"$displayName\". Leave User Password empty to allow opening without a prompt while locking permissions with the Owner Password.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                val vis = if (showPasswords) VisualTransformation.None else PasswordVisualTransformation()
                OutlinedTextField(
                    value = userPassword,
                    onValueChange = { userPassword = it },
                    label = { Text("User Password (Open PDF)") },
                    singleLine = true,
                    visualTransformation = vis,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    trailingIcon = {
                        IconButton(onClick = { showPasswords = !showPasswords }) {
                            Icon(
                                imageVector = if (showPasswords) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                contentDescription = "Toggle password visibility"
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("protect_user_password_input")
                )

                OutlinedTextField(
                    value = ownerPassword,
                    onValueChange = { ownerPassword = it },
                    label = { Text("Owner Password (Permissions Lock)") },
                    singleLine = true,
                    visualTransformation = vis,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("protect_owner_password_input")
                )

                HorizontalDivider()

                Text(
                    text = "Encryption Strength",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                EncryptionKeyLength.entries.forEach { option ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { keyLength = option }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = keyLength == option,
                            onClick = { keyLength = option }
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(option.label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Text(option.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }

                HorizontalDivider()

                Text(
                    text = "Document Permissions",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )

                PermissionCheckRow("Allow Printing", permissions.canPrint) {
                    permissions = permissions.copy(canPrint = it)
                }
                PermissionCheckRow("Allow Copying / Text Extraction", permissions.canCopyContent) {
                    permissions = permissions.copy(canCopyContent = it)
                }
                PermissionCheckRow("Allow Modifying Document", permissions.canModify) {
                    permissions = permissions.copy(canModify = it)
                }
                PermissionCheckRow("Allow Annotations & Comments", permissions.canAnnotate) {
                    permissions = permissions.copy(canAnnotate = it)
                }
                PermissionCheckRow("Allow Filling Form Fields", permissions.canFillForms) {
                    permissions = permissions.copy(canFillForms = it)
                }
                PermissionCheckRow("Allow Page Assembly / Reordering", permissions.canAssemble) {
                    permissions = permissions.copy(canAssemble = it)
                }
                PermissionCheckRow("Allow Accessibility Readers", permissions.canExtractAccessibility) {
                    permissions = permissions.copy(canExtractAccessibility = it)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onExportProtected(userPassword, ownerPassword, keyLength, permissions)
                },
                enabled = userPassword.isNotBlank() || ownerPassword.isNotBlank(),
                modifier = Modifier.testTag("protect_export_button")
            ) {
                Text("Export Protected PDF")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun PermissionCheckRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(checked = checked, onCheckedChange = onCheckedChange)
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
fun SanitizeMetadataDialog(
    displayName: String,
    inspection: PdfSecurityInspection?,
    onSanitize: (SanitizeOptions) -> Unit,
    onDismiss: () -> Unit
) {
    var options by remember { mutableStateOf(SanitizeOptions()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Outlined.CleaningServices,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = { Text("Remove Metadata & Sanitize") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Inspect and strip hidden data from \"$displayName\" locally before sharing.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (inspection != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text("Document Inspection", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                            Text(
                                text = "Metadata fields: ${inspection.metadataFieldCount} · XMP stream: ${if (inspection.hasXmpMetadata) "Present" else "None"}",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Text(
                                text = "JS / Open Actions: ${if (inspection.hasJavaScriptOrActions) "Detected" else "None"} · Attachments: ${inspection.attachmentCount}",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Text(
                                text = "Annotations: ${inspection.annotationCount} · Outlines/Bookmarks: ${inspection.bookmarkCount}",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }

                PermissionCheckRow("Strip Author, Title & Info Dictionary", options.removeDocumentInfo) {
                    options = options.copy(removeDocumentInfo = it)
                }
                PermissionCheckRow("Remove XMP Metadata Stream", options.removeXmpMetadata) {
                    options = options.copy(removeXmpMetadata = it)
                }
                PermissionCheckRow("Remove JavaScript & Document Actions", options.removeJavaScriptAndActions) {
                    options = options.copy(removeJavaScriptAndActions = it)
                }
                PermissionCheckRow("Remove Embedded File Attachments", options.removeEmbeddedAttachments) {
                    options = options.copy(removeEmbeddedAttachments = it)
                }
                PermissionCheckRow("Strip Embedded Page Thumbnails", options.removePageThumbnails) {
                    options = options.copy(removePageThumbnails = it)
                }
                PermissionCheckRow("Remove Existing Annotations & Links", options.removeAnnotations) {
                    options = options.copy(removeAnnotations = it)
                }
                PermissionCheckRow("Remove Bookmarks / Outline Tree", options.removeBookmarks) {
                    options = options.copy(removeBookmarks = it)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSanitize(options) },
                modifier = Modifier.testTag("sanitize_confirm_button")
            ) {
                Text("Sanitize PDF")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun OcrDialog(
    currentPageNumber: Int,
    pageCount: Int,
    onRunOcr: (language: OcrScriptLanguage, currentPageOnly: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedLang by remember { mutableStateOf(OcrScriptLanguage.LATIN) }
    var currentPageOnly by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Outlined.DocumentScanner,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = { Text("On-Device OCR (Searchable PDF)") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Runs 100% locally via Google ML Kit bundled models. Recognizes scanned pages and embeds an invisible searchable text layer.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(10.dp)
                    )
                }

                Text(
                    text = "Recognition Script / Language",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                OcrScriptLanguage.entries.forEach { lang ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { selectedLang = lang }
                            .padding(vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = selectedLang == lang,
                            onClick = { selectedLang = lang }
                        )
                        Text(lang.displayName, style = MaterialTheme.typography.bodySmall)
                    }
                }

                HorizontalDivider()

                Text(
                    text = "Page Scope",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { currentPageOnly = false },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(selected = !currentPageOnly, onClick = { currentPageOnly = false })
                    Text("All Pages ($pageCount)", style = MaterialTheme.typography.bodySmall)
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { currentPageOnly = true },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(selected = currentPageOnly, onClick = { currentPageOnly = true })
                    Text("Current Page Only (Page $currentPageNumber)", style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onRunOcr(selectedLang, currentPageOnly) },
                modifier = Modifier.testTag("ocr_run_button")
            ) {
                Text("Run OCR")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PdfCompareDialog(
    activeTab: PdfDocumentTab,
    openTabs: List<PdfDocumentTab>,
    report: PdfComparisonReport?,
    nightInkMode: Boolean,
    onComputePixelDiff: suspend (leftPath: String, rightPath: String, pageIndex: Int) -> PixelDiffResult? = { _, _, _ -> null },
    onCompareWithTab: (PdfDocumentTab) -> Unit,
    onCompareWithUri: (android.net.Uri) -> Unit,
    onClearReport: () -> Unit,
    onDismiss: () -> Unit
) {
    val otherTabs = remember(openTabs, activeTab.id) {
        openTabs.filter { it.id != activeTab.id }
    }
    var selectedPageIdx by remember(report) { mutableIntStateOf(0) }
    var changedOnlyFilter by remember { mutableStateOf(false) }
    var visualPixelDiffMode by remember { mutableStateOf(false) }

    val pickComparePdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onCompareWithUri(uri)
    }

    val previewRenderer = remember { PdfBitmapRenderer() }
    DisposableEffect(Unit) {
        onDispose { previewRenderer.closeAll() }
    }

    var leftPreviewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var rightPreviewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var pixelDiffResult by remember { mutableStateOf<PixelDiffResult?>(null) }

    LaunchedEffect(report, selectedPageIdx, nightInkMode, visualPixelDiffMode) {
        if (report == null) {
            leftPreviewBitmap = null
            rightPreviewBitmap = null
            pixelDiffResult = null
            return@LaunchedEffect
        }
        leftPreviewBitmap = if (selectedPageIdx < report.leftPageCount) {
            previewRenderer.renderPage(
                tabId = "cmp_left_${report.leftFilePath.hashCode()}",
                file = File(report.leftFilePath),
                pageIndex = selectedPageIdx,
                targetWidthPx = 420,
                extraRotationCw = 0,
                nightInk = nightInkMode
            )
        } else {
            null
        }
        rightPreviewBitmap = if (selectedPageIdx < report.rightPageCount) {
            previewRenderer.renderPage(
                tabId = "cmp_right_${report.rightFilePath.hashCode()}",
                file = File(report.rightFilePath),
                pageIndex = selectedPageIdx,
                targetWidthPx = 420,
                extraRotationCw = 0,
                nightInk = nightInkMode
            )
        } else {
            null
        }
        pixelDiffResult = if (visualPixelDiffMode) {
            onComputePixelDiff(report.leftFilePath, report.rightFilePath, selectedPageIdx)
        } else {
            null
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize(0.95f)
                .clip(RoundedCornerShape(20.dp))
                .testTag("pdf_compare_dialog"),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 3.dp
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CompareArrows,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column {
                            Text("Compare Two PDFs", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(
                                text = "Base: ${activeTab.displayName}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (report != null) {
                            OutlinedButton(onClick = onClearReport) {
                                Text("Pick Other PDF")
                            }
                        }
                        TextButton(onClick = onDismiss) {
                            Text("Close")
                        }
                    }
                }

                HorizontalDivider()

                if (report == null) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "Select a second PDF to compare side-by-side against \"${activeTab.displayName}\":",
                            style = MaterialTheme.typography.bodyMedium
                        )

                        Button(
                            onClick = { pickComparePdfLauncher.launch(arrayOf("application/pdf")) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("compare_pick_file_button")
                        ) {
                            Icon(Icons.Outlined.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Browse Device for Comparison PDF")
                        }

                        if (otherTabs.isNotEmpty()) {
                            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                            Text(
                                text = "Or compare with an Open Tab:",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                            otherTabs.forEach { candidate ->
                                OutlinedButton(
                                    onClick = { onCompareWithTab(candidate) },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("${candidate.displayName} (${candidate.pageCount} pages)")
                                }
                            }
                        }
                    }
                } else {
                    // Summary banner + controls
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = "Changed Pages: ${report.changedPagesCount}/${report.pageDiffs.size}",
                                    style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                            Surface(
                                color = Color(0xFFDCFCE7),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = "+${report.totalAdditions} Added",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color(0xFF166534),
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                            Surface(
                                color = Color(0xFFFEE2E2),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = "-${report.totalRemovals} Removed",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color(0xFF991B1B),
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                            FilterChip(
                                selected = !visualPixelDiffMode,
                                onClick = { visualPixelDiffMode = false },
                                label = { Text("Text LCS Diff") },
                                modifier = Modifier.testTag("compare_mode_text_chip")
                            )
                            FilterChip(
                                selected = visualPixelDiffMode,
                                onClick = { visualPixelDiffMode = true },
                                label = { Text("Visual Pixel Diff") },
                                modifier = Modifier.testTag("compare_mode_visual_chip")
                            )
                            if (!visualPixelDiffMode) {
                                FilterChip(
                                    selected = changedOnlyFilter,
                                    onClick = { changedOnlyFilter = !changedOnlyFilter },
                                    label = { Text("Changed Lines Only") }
                                )
                            }
                        }

                        // Page navigation selector
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            OutlinedButton(
                                onClick = { if (selectedPageIdx > 0) selectedPageIdx-- },
                                enabled = selectedPageIdx > 0
                            ) {
                                Text("Prev Page")
                            }
                            val pSummary = report.pageDiffs.getOrNull(selectedPageIdx)
                            Text(
                                text = "Page ${selectedPageIdx + 1} of ${report.pageDiffs.size}" +
                                    if (pSummary?.hasChanges == true) " (Modified)" else " (Identical text)",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                            OutlinedButton(
                                onClick = { if (selectedPageIdx < report.pageDiffs.lastIndex) selectedPageIdx++ },
                                enabled = selectedPageIdx < report.pageDiffs.lastIndex
                            ) {
                                Text("Next Page")
                            }
                        }

                        // Side-by-side rendered preview strip
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            ComparePageThumbnailCard(
                                title = "Left: ${report.leftTitle}",
                                bitmap = leftPreviewBitmap,
                                emptyMessage = "No page ${selectedPageIdx + 1}",
                                modifier = Modifier.weight(1f)
                            )
                            ComparePageThumbnailCard(
                                title = "Right: ${report.rightTitle}",
                                bitmap = rightPreviewBitmap,
                                emptyMessage = "No page ${selectedPageIdx + 1}",
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    HorizontalDivider()

                    if (visualPixelDiffMode) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            val pxDiff = pixelDiffResult
                            if (pxDiff != null) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.secondaryContainer,
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Text(
                                            text = "${String.format(Locale.US, "%.2f", pxDiff.visualDiffPercent)}% pixels changed (${pxDiff.changedPixels})",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                        )
                                    }
                                    Surface(color = Color(0xFFDCFCE7), shape = RoundedCornerShape(8.dp)) {
                                        Text(
                                            text = "Green = Added",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color(0xFF166534),
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                                        )
                                    }
                                    Surface(color = Color(0xFFFEE2E2), shape = RoundedCornerShape(8.dp)) {
                                        Text(
                                            text = "Red = Removed",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color(0xFF991B1B),
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                                        )
                                    }
                                }

                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp))
                                        .background(Color.White),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (!pxDiff.diffBitmap.isRecycled) {
                                        Image(
                                            bitmap = pxDiff.diffBitmap.asImageBitmap(),
                                            contentDescription = "Visual pixel diff overlay for page ${selectedPageIdx + 1}",
                                            contentScale = ContentScale.FillWidth,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                }
                            } else {
                                Text(
                                    text = "Rendering visual pixel diff overlay for Page ${selectedPageIdx + 1}…",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(16.dp)
                                )
                            }
                        }
                    } else {
                        // LCS Line Diff Viewer for selectedPageIdx
                        val pageSummary = report.pageDiffs.getOrNull(selectedPageIdx)
                        val lines = remember(pageSummary, changedOnlyFilter) {
                            val all = pageSummary?.diffLines.orEmpty()
                            if (changedOnlyFilter) all.filter { it.kind != DiffKind.UNCHANGED } else all
                        }

                        LazyColumn(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (lines.isEmpty()) {
                                item {
                                    Text(
                                        text = if (changedOnlyFilter) {
                                            "No text differences on Page ${selectedPageIdx + 1}."
                                        } else {
                                            "No extractable text lines on Page ${selectedPageIdx + 1}."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(12.dp)
                                    )
                                }
                            } else {
                                items(lines) { line ->
                                    val (bg, fg, prefix) = when (line.kind) {
                                        DiffKind.ADDED -> Triple(Color(0xFFDCFCE7), Color(0xFF14532D), "+ ")
                                        DiffKind.REMOVED -> Triple(Color(0xFFFEE2E2), Color(0xFF7F1D1D), "- ")
                                        DiffKind.UNCHANGED -> Triple(
                                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                            MaterialTheme.colorScheme.onSurface,
                                            "  "
                                        )
                                    }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(bg)
                                            .padding(horizontal = 8.dp, vertical = 5.dp),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = "${line.leftLineNumber ?: "-"}:${line.rightLineNumber ?: "-"}",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontFamily = FontFamily.Monospace,
                                            color = fg.copy(alpha = 0.7f),
                                            modifier = Modifier.width(46.dp)
                                        )
                                        Text(
                                            text = prefix + line.text,
                                            style = MaterialTheme.typography.bodySmall,
                                            fontFamily = FontFamily.Monospace,
                                            color = fg,
                                            modifier = Modifier.weight(1f)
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
}

@Composable
private fun ComparePageThumbnailCard(
    title: String,
    bitmap: Bitmap?,
    emptyMessage: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
            .padding(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 150.dp)
                .aspectRatio(0.77f)
                .clip(RoundedCornerShape(6.dp))
                .background(Color.White),
            contentAlignment = Alignment.Center
        ) {
            if (bitmap != null && !bitmap.isRecycled) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = title,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Text(
                    text = emptyMessage,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.DarkGray
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DigitalSignatureDialog(
    currentPageNumber: Int,
    inspection: PdfSecurityInspection?,
    activeCert: Pair<File, CertificateAliasInfo>?,
    savedVaultCerts: List<SavedCertVaultEntry> = emptyList(),
    vaultUnlockedPassword: String? = null,
    onSelectVaultCert: (SavedCertVaultEntry) -> Unit = {},
    onDeleteVaultCert: (String) -> Unit = {},
    onGenerateSelfSignedCert: (commonName: String, organization: String, password: String) -> Unit,
    onPickPkcs12Cert: (passwordPrompt: String) -> Unit,
    onSignPdf: (
        keystorePassword: String,
        signerName: String,
        reason: String,
        location: String,
        placeVisibleStamp: Boolean,
        tsaUrl: String?
    ) -> Unit,
    onDismiss: () -> Unit
) {
    var showCreateSelfSigned by remember { mutableStateOf(false) }
    var certCn by remember { mutableStateOf("FreePDF User") }
    var certOrg by remember { mutableStateOf("On-Device") }
    var keystorePassword by remember(vaultUnlockedPassword) {
        mutableStateOf(vaultUnlockedPassword ?: "freepdf123")
    }
    var signerDisplayName by remember(activeCert) {
        mutableStateOf(
            activeCert?.second?.subjectDn
                ?.substringAfter("CN=")
                ?.substringBefore(",")
                ?.ifBlank { "FreePDF Signer" }
                ?: "FreePDF Signer"
        )
    }
    var reason by remember { mutableStateOf("Approved & Digitally Signed") }
    var location by remember { mutableStateOf("On-Device") }
    var placeVisibleStamp by remember { mutableStateOf(true) }
    var tsaUrl by remember { mutableStateOf("") }

    val dateFormatter = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Outlined.VerifiedUser,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = { Text("Cryptographic Digital Signature") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val existingSigs = inspection?.digitalSignatures.orEmpty()
                if (existingSigs.isNotEmpty()) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Existing Signatures (${existingSigs.size})",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                            existingSigs.forEach { sig ->
                                val (statusIcon, statusTint) = when (sig.trustStatus) {
                                    SignatureTrustStatus.TRUSTED_CA -> Icons.Rounded.Verified to Color(0xFF15803D)
                                    SignatureTrustStatus.VALID_SELF_SIGNED -> Icons.Rounded.CheckCircle to MaterialTheme.colorScheme.primary
                                    SignatureTrustStatus.INVALID_TAMPERED -> Icons.Rounded.WarningAmber to MaterialTheme.colorScheme.error
                                    SignatureTrustStatus.UNVERIFIED -> Icons.Rounded.WarningAmber to Color(0xFFB45309)
                                }
                                Row(
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = statusIcon,
                                        contentDescription = sig.trustStatus.label,
                                        tint = statusTint,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Column {
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(sig.signerName, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                            Surface(
                                                color = statusTint.copy(alpha = 0.14f),
                                                shape = RoundedCornerShape(6.dp)
                                            ) {
                                                Text(
                                                    text = sig.trustStatus.label,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = statusTint,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                            if (sig.hasTimestamp) {
                                                Surface(
                                                    color = MaterialTheme.colorScheme.primaryContainer,
                                                    shape = RoundedCornerShape(6.dp)
                                                ) {
                                                    Text(
                                                        text = "TSA",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                        }
                                        val dt = sig.signDateEpochMs?.let { dateFormatter.format(Date(it)) } ?: "Unknown date"
                                        Text(
                                            text = "${sig.verificationSummary.ifBlank { sig.subFilter }} · $dt",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (savedVaultCerts.isNotEmpty()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Keystore Certificate Vault",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                            savedVaultCerts.forEach { entry ->
                                val isLoaded = activeCert?.first?.absolutePath == entry.p12Path
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    FilterChip(
                                        selected = isLoaded,
                                        onClick = { onSelectVaultCert(entry) },
                                        label = {
                                            Text(
                                                text = entry.displayLabel,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("digisig_vault_cert_${entry.id}")
                                    )
                                    IconButton(
                                        onClick = { onDeleteVaultCert(entry.id) },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = "Delete saved certificate",
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Active Certificate status
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "1. Signing Certificate (PKCS#12 .p12 / .pfx)",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (activeCert != null) {
                            val info = activeCert.second
                            Text(
                                text = "Loaded: ${info.subjectDn}",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "Valid until: ${dateFormatter.format(Date(info.validUntilEpochMs))}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            Text(
                                text = "No PKCS#12 certificate loaded yet. Import your .p12/.pfx file or generate an on-device self-signed RSA-2048 certificate.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        OutlinedTextField(
                            value = keystorePassword,
                            onValueChange = { keystorePassword = it },
                            label = { Text("Certificate / Keystore Password") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("digisig_keystore_password_input")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { onPickPkcs12Cert(keystorePassword) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("digisig_import_p12_button")
                            ) {
                                Icon(Icons.Outlined.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Import .p12")
                            }
                            OutlinedButton(
                                onClick = { showCreateSelfSigned = !showCreateSelfSigned },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("digisig_toggle_self_signed_button")
                            ) {
                                Text(if (showCreateSelfSigned) "Hide Form" else "New Self-Signed")
                            }
                        }

                        if (showCreateSelfSigned) {
                            HorizontalDivider()
                            OutlinedTextField(
                                value = certCn,
                                onValueChange = { certCn = it },
                                label = { Text("Certificate Common Name (CN)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = certOrg,
                                onValueChange = { certOrg = it },
                                label = { Text("Organization (O)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Button(
                                onClick = {
                                    onGenerateSelfSignedCert(certCn, certOrg, keystorePassword)
                                    showCreateSelfSigned = false
                                },
                                enabled = certCn.isNotBlank() && keystorePassword.isNotBlank(),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("digisig_generate_cert_button")
                            ) {
                                Text("Generate RSA-2048 Certificate")
                            }
                        }
                    }
                }

                // Signature Metadata & Stamp
                Text(
                    text = "2. Signature Details",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                OutlinedTextField(
                    value = signerDisplayName,
                    onValueChange = { signerDisplayName = it },
                    label = { Text("Signer Display Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = { Text("Reason") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = location,
                    onValueChange = { location = it },
                    label = { Text("Location") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = tsaUrl,
                    onValueChange = { tsaUrl = it },
                    label = { Text("RFC 3161 TSA URL (optional, HTTPS)") },
                    placeholder = { Text("https://freetsa.org/tsr") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("digisig_tsa_url_input")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Add visible badge on Page $currentPageNumber",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = placeVisibleStamp,
                        onCheckedChange = { placeVisibleStamp = it }
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSignPdf(
                        keystorePassword,
                        signerDisplayName,
                        reason,
                        location,
                        placeVisibleStamp,
                        tsaUrl.trim().ifBlank { null }
                    )
                },
                enabled = activeCert != null && keystorePassword.isNotBlank(),
                modifier = Modifier.testTag("digisig_sign_button")
            ) {
                Text("Sign PDF")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
