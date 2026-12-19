package com.example.freepdf.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.freepdf.model.SavedSignature
import kotlin.math.max

private data class PressureStroke(
    val points: List<Offset>,
    val pressures: List<Float>
)

@Composable
fun SignatureDialog(
    savedSignatures: List<SavedSignature>,
    onPickUploadImage: () -> Unit,
    onSaveAndPlaceBitmap: (name: String, bitmap: Bitmap) -> Unit,
    onSelectSavedSignature: (SavedSignature) -> Unit,
    onDeleteSavedSignature: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var typedText by remember { mutableStateOf("") }
    var padSize by remember { mutableStateOf(IntSize(600, 220)) }
    val strokes = remember { mutableStateListOf<PressureStroke>() }
    var activeStroke by remember { mutableStateOf<PressureStroke?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Local E-Signature (No Sign-In)") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (savedSignatures.isNotEmpty()) {
                    Text(
                        text = "Saved on this device (tap to place):",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(savedSignatures, key = { it.id }) { sig ->
                            val bmp = remember(sig.imagePath) {
                                BitmapFactory.decodeFile(sig.imagePath)
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Color.White,
                                modifier = Modifier
                                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp))
                                    .clickable { onSelectSavedSignature(sig) }
                                    .testTag("saved_sig_${sig.id}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (bmp != null) {
                                        Image(
                                            bitmap = bmp.asImageBitmap(),
                                            contentDescription = sig.name,
                                            contentScale = ContentScale.Fit,
                                            modifier = Modifier.size(width = 88.dp, height = 38.dp)
                                        )
                                    }
                                    IconButton(onClick = { onDeleteSavedSignature(sig.id) }) {
                                        Icon(
                                            imageVector = Icons.Outlined.DeleteOutline,
                                            contentDescription = "Delete saved signature",
                                            modifier = Modifier.size(16.dp),
                                            tint = Color(0xFF475569)
                                        )
                                    }
                                }
                            }
                        }
                    }
                    HorizontalDivider()
                }

                TabRow(selectedTabIndex = selectedTab) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        text = { Text("Draw") }
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        text = { Text("Type") }
                    )
                    Tab(
                        selected = selectedTab == 2,
                        onClick = { selectedTab = 2 },
                        text = { Text("Upload") }
                    )
                }

                when (selectedTab) {
                    0 -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(156.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color.White)
                                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
                                .onSizeChanged { padSize = it }
                                .pointerInput(Unit) {
                                    fun readPressure(change: PointerInputChange): Float {
                                        return if (change.type == PointerType.Stylus && change.pressure > 0f) {
                                            change.pressure.coerceIn(0.15f, 1.0f)
                                        } else {
                                            0.55f
                                        }
                                    }
                                    awaitEachGesture {
                                        val down = awaitFirstDown(requireUnconsumed = false)
                                        val activeId = down.id
                                        val stylusOnly = down.type == PointerType.Stylus
                                        val pts = mutableListOf(down.position)
                                        val prs = mutableListOf(readPressure(down))
                                        down.consume()
                                        activeStroke = PressureStroke(pts.toList(), prs.toList())

                                        while (true) {
                                            val event = awaitPointerEvent()
                                            // Reject accidental palm touch while actively drawing with stylus
                                            val change = event.changes.firstOrNull { ch ->
                                                ch.id == activeId && (!stylusOnly || ch.type != PointerType.Touch)
                                            } ?: break
                                            if (!change.pressed) {
                                                change.consume()
                                                break
                                            }
                                            change.consume()
                                            pts.add(change.position)
                                            prs.add(readPressure(change))
                                            activeStroke = PressureStroke(pts.toList(), prs.toList())
                                        }

                                        if (pts.size >= 2) {
                                            strokes.add(PressureStroke(pts.toList(), prs.toList()))
                                        }
                                        activeStroke = null
                                    }
                                }
                                .testTag("signature_draw_pad")
                        ) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val all = strokes + listOfNotNull(activeStroke)
                                for (stroke in all) {
                                    if (stroke.points.size < 2) continue
                                    for (i in 0 until stroke.points.size - 1) {
                                        val p0 = stroke.points[i]
                                        val p1 = stroke.points[i + 1]
                                        val avgP = ((stroke.pressures[i] + stroke.pressures[i + 1]) * 0.5f)
                                            .coerceIn(0.15f, 1.1f)
                                        drawLine(
                                            color = Color(0xFF0F172A),
                                            start = p0,
                                            end = p1,
                                            strokeWidth = 3.2f + avgP * 4.8f,
                                            cap = StrokeCap.Round
                                        )
                                    }
                                }
                            }
                            if (strokes.isEmpty() && activeStroke == null) {
                                Text(
                                    text = "Sign here with finger or stylus (palm rejection on)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFF94A3B8),
                                    modifier = Modifier.align(Alignment.Center)
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            TextButton(onClick = { strokes.clear() }) {
                                Text("Clear")
                            }
                            Button(
                                enabled = strokes.isNotEmpty(),
                                onClick = {
                                    val bmp = renderStrokesToBitmap(
                                        strokes = strokes.toList(),
                                        width = padSize.width.coerceAtLeast(300),
                                        height = padSize.height.coerceAtLeast(120)
                                    )
                                    onSaveAndPlaceBitmap("Drawn Signature", bmp)
                                },
                                modifier = Modifier.testTag("signature_save_drawn_button")
                            ) {
                                Text("Save & Place")
                            }
                        }
                    }

                    1 -> {
                        OutlinedTextField(
                            value = typedText,
                            onValueChange = { typedText = it },
                            label = { Text("Type your name") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("signature_type_input")
                        )
                        Button(
                            enabled = typedText.trim().isNotEmpty(),
                            onClick = {
                                val bmp = renderTypedSignatureToBitmap(typedText.trim())
                                onSaveAndPlaceBitmap(typedText.trim(), bmp)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("signature_save_typed_button")
                        ) {
                            Text("Save & Place Typed Signature")
                        }
                    }

                    2 -> {
                        Text(
                            text = "Choose a signature image from your device using the zero-permission Android Photo Picker.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedButton(
                            onClick = onPickUploadImage,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("signature_upload_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.UploadFile,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Choose Signature Image")
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

private fun renderStrokesToBitmap(
    strokes: List<PressureStroke>,
    width: Int,
    height: Int
): Bitmap {
    val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.rgb(15, 23, 42)
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    for (stroke in strokes) {
        if (stroke.points.size < 2) continue
        for (i in 0 until stroke.points.size - 1) {
            val p0 = stroke.points[i]
            val p1 = stroke.points[i + 1]
            val avgP = ((stroke.pressures[i] + stroke.pressures[i + 1]) * 0.5f).coerceIn(0.15f, 1.1f)
            paint.strokeWidth = max(2.5f, 3.8f + avgP * 5.2f)
            canvas.drawLine(p0.x, p0.y, p1.x, p1.y, paint)
        }
    }
    return bmp
}

private fun renderTypedSignatureToBitmap(name: String): Bitmap {
    val bmp = Bitmap.createBitmap(640, 180, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.rgb(15, 23, 42)
        textSize = 72f
        typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD_ITALIC)
    }
    val textWidth = paint.measureText(name)
    val x = ((bmp.width - textWidth) / 2f).coerceAtLeast(16f)
    canvas.drawText(name, x, 118f, paint)
    return bmp
}
