package com.example.freepdf.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CropFree
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.freepdf.engine.ScanCorners
import com.example.freepdf.engine.ScanPerspectiveProcessor
import com.example.freepdf.model.NormalizedPoint
import com.example.freepdf.model.ScanFilterMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.min
import kotlin.math.roundToInt

@Composable
fun CameraScanDialog(
    createTempScanFile: () -> File,
    onCreatePdf: (List<File>, ScanFilterMode, String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var cameraError by remember { mutableStateOf<String?>(null) }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var filterMode by remember { mutableStateOf(ScanFilterMode.ENHANCED) }
    var docTitle by remember { mutableStateOf("Scanned_Document.pdf") }
    var isCapturing by remember { mutableStateOf(false) }
    var pendingCropFile by remember { mutableStateOf<File?>(null) }
    var pendingCropBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var cropCorners by remember { mutableStateOf(ScanCorners()) }
    var isApplyingCrop by remember { mutableStateOf(false) }

    val coroutineScope = rememberCoroutineScope()
    val capturedFiles = remember { mutableStateListOf<File>() }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasPermission = granted
    }

    LaunchedEffect(Unit) {
        if (!hasPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    LaunchedEffect(pendingCropFile) {
        val file = pendingCropFile
        if (file == null) {
            pendingCropBitmap = null
            return@LaunchedEffect
        }
        val (bmp, detected) = withContext(Dispatchers.IO) {
            val loaded = decodeSampledBitmap(file.absolutePath, 1440)
            val corners = if (loaded != null) {
                ScanPerspectiveProcessor.detectDocumentCorners(loaded)
            } else {
                ScanCorners()
            }
            loaded to corners
        }
        pendingCropBitmap = bmp
        cropCorners = detected
    }

    DisposableEffect(Unit) {
        onDispose {
            // Cleanup unused files only if dialog closes without creating PDF;
            // createPdf will consume them synchronously when invoked.
        }
    }

    Dialog(
        onDismissRequest = {
            capturedFiles.forEach { runCatching { it.delete() } }
            pendingCropFile?.let { runCatching { it.delete() } }
            onDismiss()
        },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                // Top Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = {
                                capturedFiles.forEach { runCatching { it.delete() } }
                                pendingCropFile?.let { runCatching { it.delete() } }
                                onDismiss()
                            },
                            modifier = Modifier.testTag("scan_close_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Close scanner",
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Column {
                            Text(
                                text = if (pendingCropFile != null) "Adjust Scan Corners" else "Scan to PDF",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = if (pendingCropFile != null) {
                                    "Drag 4 handles to straighten document edges"
                                } else {
                                    "100% on-device capture · ${capturedFiles.size} page(s)"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Button(
                        onClick = {
                            onCreatePdf(capturedFiles.toList(), filterMode, docTitle)
                        },
                        enabled = capturedFiles.isNotEmpty() && pendingCropFile == null,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("scan_create_pdf_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Create PDF (${capturedFiles.size})")
                    }
                }

                // Camera Viewport Area
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(Color(0xFF0F172A)),
                    contentAlignment = Alignment.Center
                ) {
                    val cropBmp = pendingCropBitmap
                    if (pendingCropFile != null && cropBmp != null) {
                        ScanPerspectiveCropStage(
                            bitmap = cropBmp,
                            corners = cropCorners,
                            onCornersChange = { cropCorners = it },
                            modifier = Modifier.fillMaxSize()
                        )
                    } else if (!hasPermission) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CameraAlt,
                                contentDescription = null,
                                modifier = Modifier.size(48.dp),
                                tint = Color.White
                            )
                            Text(
                                text = "Camera permission is required to scan documents. Captured photos never leave your device.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White,
                                textAlign = TextAlign.Center
                            )
                            Button(
                                onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                                modifier = Modifier.testTag("scan_grant_camera_btn")
                            ) {
                                Text("Grant Camera Access")
                            }
                        }
                    } else if (cameraError != null) {
                        Text(
                            text = "Camera preview unavailable: ${cameraError.orEmpty()}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(24.dp)
                        )
                    } else {
                        AndroidView(
                            factory = { ctx ->
                                val previewView = PreviewView(ctx)
                                val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
                                cameraProviderFuture.addListener(
                                    {
                                        runCatching {
                                            val provider = cameraProviderFuture.get()
                                            val preview = Preview.Builder().build().apply {
                                                surfaceProvider = previewView.surfaceProvider
                                            }
                                            val capture = ImageCapture.Builder()
                                                .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                                                .build()
                                            provider.unbindAll()
                                            provider.bindToLifecycle(
                                                lifecycleOwner,
                                                CameraSelector.DEFAULT_BACK_CAMERA,
                                                preview,
                                                capture
                                            )
                                            imageCapture = capture
                                        }.onFailure { err ->
                                            cameraError = err.localizedMessage ?: "No camera available"
                                        }
                                    },
                                    ContextCompat.getMainExecutor(ctx)
                                )
                                previewView
                            },
                            modifier = Modifier.fillMaxSize()
                        )

                        FloatingActionButton(
                            onClick = {
                                val cap = imageCapture ?: return@FloatingActionButton
                                if (isCapturing) return@FloatingActionButton
                                isCapturing = true
                                val destFile = createTempScanFile()
                                val opts = ImageCapture.OutputFileOptions.Builder(destFile).build()
                                cap.takePicture(
                                    opts,
                                    ContextCompat.getMainExecutor(context),
                                    object : ImageCapture.OnImageSavedCallback {
                                        override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                                            isCapturing = false
                                            pendingCropFile = destFile
                                        }

                                        override fun onError(exception: ImageCaptureException) {
                                            isCapturing = false
                                            cameraError = exception.localizedMessage
                                            destFile.delete()
                                        }
                                    }
                                )
                            },
                            shape = CircleShape,
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 18.dp)
                                .testTag("scan_capture_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CameraAlt,
                                contentDescription = "Capture scanned page",
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }
                }

                // Bottom Controls: Crop Actions (when reviewing a shot) OR Filter + Strip + Output Title
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 2.dp
                ) {
                    val cropTarget = pendingCropFile
                    if (cropTarget != null) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        cropTarget.delete()
                                        pendingCropFile = null
                                    },
                                    enabled = !isApplyingCrop,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("scan_retake_btn")
                                ) {
                                    Text("Retake")
                                }
                                OutlinedButton(
                                    onClick = {
                                        pendingCropBitmap?.let { bmp ->
                                            cropCorners = ScanPerspectiveProcessor.detectDocumentCorners(bmp)
                                        }
                                    },
                                    enabled = !isApplyingCrop,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("scan_auto_detect_btn")
                                ) {
                                    Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Auto")
                                }
                                OutlinedButton(
                                    onClick = {
                                        cropCorners = ScanCorners(
                                            topLeft = NormalizedPoint(0f, 0f),
                                            topRight = NormalizedPoint(1f, 0f),
                                            bottomRight = NormalizedPoint(1f, 1f),
                                            bottomLeft = NormalizedPoint(0f, 1f)
                                        )
                                    },
                                    enabled = !isApplyingCrop,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("scan_keep_full_btn")
                                ) {
                                    Icon(Icons.Rounded.CropFree, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Full")
                                }
                            }
                            Button(
                                onClick = {
                                    if (isApplyingCrop) return@Button
                                    isApplyingCrop = true
                                    coroutineScope.launch {
                                        withContext(Dispatchers.IO) {
                                            val fullBmp = BitmapFactory.decodeFile(cropTarget.absolutePath) ?: pendingCropBitmap
                                            if (fullBmp != null) {
                                                val warped = ScanPerspectiveProcessor.warpAndFilter(
                                                    source = fullBmp,
                                                    corners = cropCorners,
                                                    filterMode = filterMode
                                                )
                                                FileOutputStream(cropTarget).use { out ->
                                                    warped.compress(Bitmap.CompressFormat.JPEG, 92, out)
                                                }
                                                if (warped !== fullBmp) warped.recycle()
                                                if (fullBmp !== pendingCropBitmap) fullBmp.recycle()
                                            }
                                        }
                                        capturedFiles.add(cropTarget)
                                        pendingCropFile = null
                                        isApplyingCrop = false
                                    }
                                },
                                enabled = !isApplyingCrop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("scan_apply_crop_btn")
                            ) {
                                Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (isApplyingCrop) "Perspective Warping…" else "Apply Crop & Keep Page")
                            }
                        }
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ScanFilterMode.entries.forEach { mode ->
                                    FilterChip(
                                        selected = filterMode == mode,
                                        onClick = { filterMode = mode },
                                        label = { Text(mode.label) }
                                    )
                                }
                            }

                            if (capturedFiles.isNotEmpty()) {
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    itemsIndexed(capturedFiles) { idx, file ->
                                        val thumb = remember(file.absolutePath) {
                                            decodeSampledBitmap(file.absolutePath, 160)
                                        }
                                        Box(
                                            modifier = Modifier
                                                .size(width = 64.dp, height = 84.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
                                        ) {
                                            if (thumb != null) {
                                                Image(
                                                    bitmap = thumb.asImageBitmap(),
                                                    contentDescription = "Scan ${idx + 1}",
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                            }
                                            IconButton(
                                                onClick = {
                                                    capturedFiles.removeAt(idx)
                                                    file.delete()
                                                },
                                                modifier = Modifier.align(Alignment.TopEnd)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Close,
                                                    contentDescription = "Remove scan ${idx + 1}",
                                                    modifier = Modifier.size(14.dp),
                                                    tint = Color.White
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = docTitle,
                                onValueChange = { docTitle = it },
                                label = { Text("Output PDF name") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ScanPerspectiveCropStage(
    bitmap: Bitmap,
    corners: ScanCorners,
    onCornersChange: (ScanCorners) -> Unit,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(
        modifier = modifier
            .padding(16.dp)
            .testTag("scan_crop_view"),
        contentAlignment = Alignment.Center
    ) {
        val density = LocalDensity.current
        val maxW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val maxH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        val scale = min(maxW / bitmap.width.toFloat().coerceAtLeast(1f), maxH / bitmap.height.toFloat().coerceAtLeast(1f))
        val dispW = (bitmap.width * scale).coerceAtLeast(1f)
        val dispH = (bitmap.height * scale).coerceAtLeast(1f)
        val dispWDp = with(density) { dispW.toDp() }
        val dispHDp = with(density) { dispH.toDp() }

        Box(
            modifier = Modifier.size(width = dispWDp, height = dispHDp)
        ) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = "Captured document for perspective crop",
                contentScale = ContentScale.FillBounds,
                modifier = Modifier.fillMaxSize()
            )

            Canvas(modifier = Modifier.fillMaxSize()) {
                val tl = Offset(corners.topLeft.x * size.width, corners.topLeft.y * size.height)
                val tr = Offset(corners.topRight.x * size.width, corners.topRight.y * size.height)
                val br = Offset(corners.bottomRight.x * size.width, corners.bottomRight.y * size.height)
                val bl = Offset(corners.bottomLeft.x * size.width, corners.bottomLeft.y * size.height)

                val quadPath = Path().apply {
                    moveTo(tl.x, tl.y)
                    lineTo(tr.x, tr.y)
                    lineTo(br.x, br.y)
                    lineTo(bl.x, bl.y)
                    close()
                }
                drawPath(path = quadPath, color = Color(0xFF2563EB).copy(alpha = 0.14f))
                drawPath(
                    path = quadPath,
                    color = Color(0xFF38BDF8),
                    style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                )
            }

            val handleTouchPx = with(density) { 48.dp.toPx() }
            val cornerSpecs = listOf(
                Triple("scan_crop_handle_tl", corners.topLeft) { pt: NormalizedPoint ->
                    onCornersChange(corners.copy(topLeft = pt))
                },
                Triple("scan_crop_handle_tr", corners.topRight) { pt: NormalizedPoint ->
                    onCornersChange(corners.copy(topRight = pt))
                },
                Triple("scan_crop_handle_br", corners.bottomRight) { pt: NormalizedPoint ->
                    onCornersChange(corners.copy(bottomRight = pt))
                },
                Triple("scan_crop_handle_bl", corners.bottomLeft) { pt: NormalizedPoint ->
                    onCornersChange(corners.copy(bottomLeft = pt))
                }
            )

            cornerSpecs.forEach { (tag, pt, updateCorner) ->
                val cx = pt.x * dispW
                val cy = pt.y * dispH
                Box(
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                (cx - handleTouchPx / 2f).roundToInt(),
                                (cy - handleTouchPx / 2f).roundToInt()
                            )
                        }
                        .minimumInteractiveComponentSize()
                        .size(48.dp)
                        .pointerInput(tag, corners, dispW, dispH) {
                            detectDragGestures { change, dragAmount ->
                                change.consume()
                                val currentPt = when (tag) {
                                    "scan_crop_handle_tl" -> corners.topLeft
                                    "scan_crop_handle_tr" -> corners.topRight
                                    "scan_crop_handle_br" -> corners.bottomRight
                                    else -> corners.bottomLeft
                                }
                                val nx = (currentPt.x + dragAmount.x / dispW).coerceIn(0f, 1f)
                                val ny = (currentPt.y + dragAmount.y / dispH).coerceIn(0f, 1f)
                                updateCorner(NormalizedPoint(nx, ny))
                            }
                        }
                        .testTag(tag),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF38BDF8))
                            .border(2.5.dp, Color.White, CircleShape)
                    )
                }
            }
        }
    }
}

private fun decodeSampledBitmap(path: String, reqSize: Int): Bitmap? {
    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, opts)
    var sample = 1
    while ((opts.outWidth / sample) > reqSize * 2 || (opts.outHeight / sample) > reqSize * 2) {
        sample *= 2
    }
    val finalOpts = BitmapFactory.Options().apply { inSampleSize = sample }
    return runCatching { BitmapFactory.decodeFile(path, finalOpts) }.getOrNull()
}
