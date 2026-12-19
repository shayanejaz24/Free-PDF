package com.example.freepdf.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.freepdf.model.FormFieldType
import com.example.freepdf.model.PdfFormFieldItem
import kotlin.math.roundToInt

@Composable
fun TextBoxEditorDialog(
    initialText: String = "",
    initialFontSize: Float = 14f,
    isEditing: Boolean = false,
    onSave: (text: String, fontSizePt: Float) -> Unit,
    onDelete: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    var text by remember(initialText) { mutableStateOf(initialText) }
    var fontSize by remember(initialFontSize) { mutableFloatStateOf(initialFontSize) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isEditing) "Edit Text Box" else "Add Text Box") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("Text content") },
                    minLines = 2,
                    maxLines = 5,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("textbox_dialog_input")
                )
                Text(
                    text = "Font size: ${fontSize.roundToInt()} pt",
                    style = MaterialTheme.typography.labelMedium
                )
                Slider(
                    value = fontSize,
                    onValueChange = { fontSize = it },
                    valueRange = 10f..32f
                )
            }
        },
        confirmButton = {
            Button(
                enabled = text.trim().isNotEmpty(),
                onClick = { onSave(text.trim(), fontSize) },
                modifier = Modifier.testTag("textbox_dialog_save")
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            Row {
                if (onDelete != null) {
                    TextButton(onClick = onDelete) { Text("Delete") }
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        }
    )
}

@Composable
fun StickyNoteEditorDialog(
    initialComment: String = "",
    isEditing: Boolean = false,
    onSave: (String) -> Unit,
    onDelete: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    var comment by remember(initialComment) { mutableStateOf(initialComment) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isEditing) "Sticky Note Comment" else "Add Sticky Note") },
        text = {
            OutlinedTextField(
                value = comment,
                onValueChange = { comment = it },
                label = { Text("Comment") },
                minLines = 3,
                maxLines = 6,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("sticky_note_input")
            )
        },
        confirmButton = {
            Button(
                enabled = comment.trim().isNotEmpty(),
                onClick = { onSave(comment.trim()) },
                modifier = Modifier.testTag("sticky_note_save")
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            Row {
                if (onDelete != null) {
                    TextButton(onClick = onDelete) { Text("Delete") }
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StampPickerDialog(
    selectedStamp: String,
    onSelectStamp: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val presets = listOf("APPROVED", "CONFIDENTIAL", "DRAFT", "REVIEWED", "URGENT", "FINAL")
    var custom by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Choose Stamp") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    presets.forEach { preset ->
                        FilterChip(
                            selected = selectedStamp == preset,
                            onClick = { onSelectStamp(preset) },
                            label = { Text(preset) }
                        )
                    }
                }
                OutlinedTextField(
                    value = custom,
                    onValueChange = { custom = it },
                    label = { Text("Or custom stamp label") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            if (custom.trim().isNotEmpty()) {
                Button(onClick = { onSelectStamp(custom.trim().uppercase()) }) {
                    Text("Use Custom")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun FormFieldFillDialog(
    field: PdfFormFieldItem,
    onSaveTextOrDropdown: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var value by remember(field.id) { mutableStateOf(field.value) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Fill: ${field.name}") },
        text = {
            when (field.type) {
                FormFieldType.DROPDOWN -> {
                    val opts = field.options.ifEmpty { listOf("Option A", "Option B", "Option C") }
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        opts.forEach { option ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { value = option }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    RadioButton(selected = value == option, onClick = { value = option })
                                    Text(text = option, style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                    }
                }
                else -> {
                    OutlinedTextField(
                        value = value,
                        onValueChange = { value = it },
                        label = { Text("Field value") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("form_fill_input")
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSaveTextOrDropdown(value) },
                modifier = Modifier.testTag("form_fill_save")
            ) {
                Text("Apply")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun NewFormFieldDialog(
    fieldType: FormFieldType,
    onCreate: (name: String, options: List<String>) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember(fieldType) {
        mutableStateOf(
            when (fieldType) {
                FormFieldType.TEXT -> "TextField"
                FormFieldType.CHECKBOX -> "CheckBox"
                FormFieldType.RADIO -> "RadioChoice"
                FormFieldType.DROPDOWN -> "DropdownList"
            }
        )
    }
    var optionsCsv by remember { mutableStateOf("Option A, Option B, Option C") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New ${fieldType.name.lowercase().replaceFirstChar { it.uppercase() }} Field") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Field name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (fieldType == FormFieldType.DROPDOWN || fieldType == FormFieldType.RADIO) {
                    OutlinedTextField(
                        value = optionsCsv,
                        onValueChange = { optionsCsv = it },
                        label = { Text("Options (comma-separated)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = name.trim().isNotEmpty(),
                onClick = {
                    val opts = optionsCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                    onCreate(name.trim(), opts)
                }
            ) {
                Text("Place Field")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
