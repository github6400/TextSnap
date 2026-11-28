package com.textsnap.app.ui.scanner

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.view.MotionEvent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BurstMode
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.isGranted
import com.google.accompanist.permissions.rememberPermissionState
import com.google.accompanist.permissions.shouldShowRationale
import com.textsnap.app.ocr.ImageUtils
import java.util.concurrent.Executors

@OptIn(ExperimentalPermissionsApi::class)
@Composable
fun ScannerScreen(
    onBack: () -> Unit,
    onImageCaptured: (String) -> Unit,
    onBatchSavedToNote: (Long) -> Unit,
    viewModel: ScannerViewModel = hiltViewModel()
) {
    val cameraPermissionState =
        rememberPermissionState(Manifest.permission.CAMERA)

    LaunchedEffect(Unit) {
        if (!cameraPermissionState.status.isGranted) {
            cameraPermissionState.launchPermissionRequest()
        }
    }

    if (cameraPermissionState.status.isGranted) {
        CameraCaptureContent(
            onBack = onBack,
            onImageCaptured = onImageCaptured,
            onBatchSavedToNote = onBatchSavedToNote,
            viewModel = viewModel
        )
    } else {
        CameraPermissionFallback(
            shouldShowRationale =
                cameraPermissionState.status.shouldShowRationale,
            onRequestPermission = {
                cameraPermissionState.launchPermissionRequest()
            },
            onBack = onBack
        )
    }
}

@Composable
private fun CameraCaptureContent(
    onBack: () -> Unit,
    onImageCaptured: (String) -> Unit,
    onBatchSavedToNote: (Long) -> Unit,
    viewModel: ScannerViewModel
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var flashEnabled by remember { mutableStateOf(false) }
    var useFrontCamera by remember { mutableStateOf(false) }
    var zoomLinear by remember { mutableFloatStateOf(0f) }
    var isCapturing by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var camera by remember { mutableStateOf<Camera?>(null) }

    val analysisExecutor = remember {
        Executors.newSingleThreadExecutor()
    }

    val imageCapture = remember {
        ImageCapture.Builder()
            .setCaptureMode(
                ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY
            )
            .build()
    }

    val imageAnalysis = remember {
        ImageAnalysis.Builder()
            .setBackpressureStrategy(
                ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST
            )
            .build()
            .also { analysis ->
                analysis.setAnalyzer(analysisExecutor) { proxy ->
                    viewModel.analyzeLiveFrame(proxy)
                }
            }
    }

    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }

    val galleryPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.importGalleryImage(context, uri) { path ->
                onImageCaptured(path)
            }
        }
    }

    DisposableEffect(lifecycleOwner, useFrontCamera) {
        val cameraProviderFuture =
            ProcessCameraProvider.getInstance(context)

        val executor = ContextCompat.getMainExecutor(context)

        cameraProviderFuture.addListener({
            val cameraProvider = cameraProviderFuture.get()

            val preview = Preview.Builder()
                .build()
                .also {
                    it.surfaceProvider = previewView.surfaceProvider
                }

            val selector = if (useFrontCamera) {
                CameraSelector.DEFAULT_FRONT_CAMERA
            } else {
                CameraSelector.DEFAULT_BACK_CAMERA
            }

            try {
                cameraProvider.unbindAll()

                val boundCamera = cameraProvider.bindToLifecycle(
                    lifecycleOwner,
                    selector,
                    preview,
                    imageCapture,
                    imageAnalysis
                )

                camera = boundCamera

                boundCamera.cameraControl.enableTorch(
                    flashEnabled && !useFrontCamera
                )

                boundCamera.cameraControl.setLinearZoom(zoomLinear)

            } catch (e: Exception) {
                errorMessage =
                    "Camera initialization failed: ${e.localizedMessage}"
            }

        }, executor)

        onDispose {
            runCatching {
                cameraProviderFuture.get().unbindAll()
            }
            camera = null
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            analysisExecutor.shutdown()
        }
    }

    LaunchedEffect(flashEnabled, useFrontCamera) {
        camera?.cameraControl?.enableTorch(
            flashEnabled && !useFrontCamera
        )
    }

    LaunchedEffect(zoomLinear) {
        camera?.cameraControl?.setLinearZoom(zoomLinear)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {

        AndroidView(
            factory = {
                previewView.apply {
                    setOnTouchListener { v, event ->
                        if (event.action == MotionEvent.ACTION_UP) {

                            val point =
                                previewView.meteringPointFactory
                                    .createPoint(event.x, event.y)

                            val action =
                                FocusMeteringAction.Builder(point)
                                    .build()

                            camera?.cameraControl
                                ?.startFocusAndMetering(action)

                            v.performClick()
                        }
                        true
                    }
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        ScannerReticleOverlay(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    horizontal = 24.dp,
                    vertical = 140.dp
                )
        )

        // Top Bar Controls

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    top = 44.dp,
                    start = 14.dp,
                    end = 14.dp
                )
        ) {

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {

                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.55f))
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = Color.White
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {

                    FilterChip(
                        selected = uiState.liveTextEnabled,
                        onClick = viewModel::toggleLiveText,
                        label = {
                            Text("Live OCR")
                        },
                        leadingIcon = {
                            Icon(
                                Icons.Default.TextFields,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor =
                                Color.Black.copy(alpha = 0.5f),
                            labelColor = Color.White,
                            iconColor = Color.White,
                            selectedContainerColor =
                                MaterialTheme.colorScheme.primary,
                            selectedLabelColor = Color.White,
                            selectedLeadingIconColor = Color.White
                        )
                    )

                    FilterChip(
                        selected = uiState.isBatchMode,
                        onClick = viewModel::toggleBatchMode,
                        label = {
                            Text(
                                if (uiState.batchImagePaths.isEmpty()) {
                                    "Batch"
                                } else {
                                    "Batch (${uiState.batchImagePaths.size})"
                                }
                            )
                        },
                        leadingIcon = {
                            Icon(
                                Icons.Default.BurstMode,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor =
                                Color.Black.copy(alpha = 0.5f),
                            labelColor = Color.White,
                            iconColor = Color.White,
                            selectedContainerColor =
                                MaterialTheme.colorScheme.secondary,
                            selectedLabelColor = Color.White,
                            selectedLeadingIconColor = Color.White
                        )
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {

                    IconButton(
                        onClick = {
                            flashEnabled = !flashEnabled
                        },
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.55f))
                    ) {
                        Icon(
                            imageVector = if (flashEnabled) {
                                Icons.Default.FlashOn
                            } else {
                                Icons.Default.FlashOff
                            },
                            contentDescription = "Flash",
                            tint = if (flashEnabled) {
                                Color(0xFFFBBF24)
                            } else {
                                Color.White
                            }
                        )
                    }

                    IconButton(
                        onClick = {
                            useFrontCamera = !useFrontCamera
                        },
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.55f))
                    ) {
                        Icon(
                            Icons.Default.Cameraswitch,
                            contentDescription = "Switch Camera",
                            tint = Color.White
                        )
                    }
                }
            }

            // Live Text Detection Overlay Preview

            AnimatedVisibility(
                visible = uiState.liveTextEnabled &&
                    uiState.liveDetectedText.isNotBlank()
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color.Black.copy(alpha = 0.72f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp)
                ) {

                    Row(
                        modifier = Modifier.padding(
                            horizontal = 12.dp,
                            vertical = 10.dp
                        ),
                        verticalAlignment = Alignment.CenterVertically
                    ) {

                        Text(
                            text = uiState.liveDetectedText,
                            color = Color.White,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )

                        Spacer(modifier = Modifier.width(8.dp))

                        Button(
                            onClick = {
                                viewModel.saveLiveTextAsNote(
                                    onBatchSavedToNote
                                )
                            },
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(
                                "Extract",
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                }
            }
        }

        // Error Message

        if (errorMessage != null) {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(24.dp)
            ) {
                Text(
                    text = errorMessage ?: "",
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(16.dp)
                )
            }
        }

        // Bottom Controls: Zoom Slider + Capture Bar

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .background(Color.Black.copy(alpha = 0.6f))
                .padding(
                    horizontal = 24.dp,
                    vertical = 18.dp
                )
        ) {

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {

                Text(
                    "1x",
                    color = Color.White,
                    style = MaterialTheme.typography.labelSmall
                )

                Slider(
                    value = zoomLinear,
                    onValueChange = {
                        zoomLinear = it
                    },
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 8.dp),
                    colors = SliderDefaults.colors(
                        thumbColor = Color(0xFF42A5F5),
                        activeTrackColor = Color(0xFF42A5F5)
                    )
                )

                Text(
                    "Max",
                    color = Color.White,
                    style = MaterialTheme.typography.labelSmall
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {

                // Gallery Picker

                IconButton(
                    onClick = {
                        galleryPicker.launch(
                            PickVisualMediaRequest(
                                ActivityResultContracts.PickVisualMedia.ImageOnly
                            )
                        )
                    },
                    modifier = Modifier
                        .size(52.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.16f))
                ) {
                    Icon(
                        Icons.Default.PhotoLibrary,
                        contentDescription = "Gallery",
                        tint = Color.White
                    )
                }

                // Shutter Button

                Surface(
                    onClick = {
                        if (!isCapturing) {

                            isCapturing = true

                            val outputFile =
                                ImageUtils.createNewScanFile(context)

                            val outputOptions =
                                ImageCapture.OutputFileOptions
                                    .Builder(outputFile)
                                    .build()

                            imageCapture.takePicture(
                                outputOptions,
                                ContextCompat.getMainExecutor(context),

                                object : ImageCapture.OnImageSavedCallback {

                                    override fun onImageSaved(
                                        output: ImageCapture.OutputFileResults
                                    ) {
                                        isCapturing = false

                                        if (uiState.isBatchMode) {
                                            viewModel.addBatchImage(
                                                outputFile.absolutePath
                                            )
                                        } else {
                                            onImageCaptured(
                                                outputFile.absolutePath
                                            )
                                        }
                                    }

                                    override fun onError(
                                        exception: ImageCaptureException
                                    ) {
                                        isCapturing = false

                                        errorMessage =
                                            "Capture failed: ${exception.message}"
                                    }
                                }
                            )
                        }
                    },
                    shape = CircleShape,
                    color = Color.White,
                    modifier = Modifier
                        .size(74.dp)
                        .border(
                            4.dp,
                            Color.White.copy(alpha = 0.45f),
                            CircleShape
                        )
                ) {

                    Box(
                        contentAlignment = Alignment.Center
                    ) {

                        if (isCapturing || uiState.isExtractingBatch) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(32.dp),
                                color = MaterialTheme.colorScheme.primary
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.CameraAlt,
                                contentDescription = "Capture",
                                tint = Color.Black,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                    }
                }

                // Batch Extract Button

                if (
                    uiState.isBatchMode &&
                    uiState.batchImagePaths.isNotEmpty()
                ) {

                    Button(
                        onClick = {
                            viewModel.extractBatchToNote(
                                onBatchSavedToNote
                            )
                        },
                        enabled = !uiState.isExtractingBatch,
                        shape = RoundedCornerShape(14.dp)
                    ) {

                        Icon(
                            Icons.Default.DoneAll,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )

                        Spacer(modifier = Modifier.width(4.dp))

                        Text(
                            "Extract (${uiState.batchImagePaths.size})"
                        )
                    }

                } else {
                    Spacer(modifier = Modifier.size(52.dp))
                }
            }
        }
    }
}

@Composable
private fun ScannerReticleOverlay(
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {

        val cornerLen = 36.dp.toPx()
        val stroke = 3.5.dp.toPx()
        val color = Color(0xFF42A5F5)

        drawLine(
            color,
            Offset(0f, 0f),
            Offset(cornerLen, 0f),
            stroke,
            StrokeCap.Round
        )

        drawLine(
            color,
            Offset(0f, 0f),
            Offset(0f, cornerLen),
            stroke,
            StrokeCap.Round
        )

        drawLine(
            color,
            Offset(size.width - cornerLen, 0f),
            Offset(size.width, 0f),
            stroke,
            StrokeCap.Round
        )

        drawLine(
            color,
            Offset(size.width, 0f),
            Offset(size.width, cornerLen),
            stroke,
            StrokeCap.Round
        )

        drawLine(
            color,
            Offset(0f, size.height),
            Offset(cornerLen, size.height),
            stroke,
            StrokeCap.Round
        )

        drawLine(
            color,
            Offset(0f, size.height - cornerLen),
            Offset(0f, size.height),
            stroke,
            StrokeCap.Round
        )

        drawLine(
            color,
            Offset(size.width - cornerLen, size.height),
            Offset(size.width, size.height),
            stroke,
            StrokeCap.Round
        )

        drawLine(
            color,
            Offset(
                size.width,
                size.height - cornerLen
            ),
            Offset(
                size.width,
                size.height
            ),
            stroke,
            StrokeCap.Round
        )
    }
}

@Composable
private fun CameraPermissionFallback(
    shouldShowRationale: Boolean,
    onRequestPermission: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {

        Icon(
            imageVector = Icons.Default.CameraAlt,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(56.dp)
        )

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            "Camera Access Needed",
            style = MaterialTheme.typography.headlineMedium
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = if (shouldShowRationale) {
                "TextSnap uses your camera to scan Bangla & English documents, tables, and cards offline."
            } else {
                "Enable Camera permission in app settings to scan text."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(24.dp))

        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {

            Button(
                onClick = onBack
            ) {
                Text("Go Back")
            }

            Button(
                onClick = {
                    if (shouldShowRationale) {
                        onRequestPermission()
                    } else {
                        val intent = Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.fromParts(
                                "package",
                                context.packageName,
                                null
                            )
                        )

                        context.startActivity(intent)
                    }
                }
            ) {
                Text(
                    if (shouldShowRationale) {
                        "Grant Permission"
                    } else {
                        "Open Settings"
                    }
                )
            }
        }
    }
}
