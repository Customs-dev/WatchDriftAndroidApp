package com.watchdrift.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.media.MediaActionSound
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.Camera
import androidx.camera.core.CameraInfo
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.draw.clip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.core.content.ContextCompat
import com.watchdrift.R
import com.watchdrift.domain.CaptureMetadata
import com.watchdrift.integration.CaptureFileHelper
import com.watchdrift.integration.ExifHelper
import java.io.File
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

@Composable
fun CaptureScreen(
    lastCaptureMetadata: CaptureMetadata?,
    onCaptureSaved: (CaptureMetadata) -> Unit,
    onCaptureCleared: () -> Unit,
    onNavigateToSend: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val requestPermissionLabel = stringResource(R.string.capture_permission_action)
    val permissionDeniedMessage = stringResource(R.string.capture_permission_message)
    val cameraLoadingMessage = stringResource(R.string.capture_camera_loading)
    val captureErrorPrefix = stringResource(R.string.capture_error_prefix)
    val previewView = remember {
        PreviewView(context).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }
    val imageCapture = remember {
        ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
            .build()
    }
    val cameraExecutor = remember { Executors.newSingleThreadExecutor() }
    val shutterSound = remember { MediaActionSound().also { it.load(MediaActionSound.SHUTTER_CLICK) } }
    var hasPermission by remember {
        mutableStateOf(isCameraPermissionGranted(context))
    }
    var cameraReady by remember { mutableStateOf(false) }
    var isCapturing by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var camera by remember { mutableStateOf<Camera?>(null) }
    var availableCameras by remember { mutableStateOf<List<CameraOption>>(emptyList()) }
    var selectedCameraIndex by remember { mutableStateOf(0) }
    var minZoomRatio by remember { mutableStateOf(1f) }
    var maxZoomRatio by remember { mutableStateOf(1f) }
    var zoomRatio by remember { mutableStateOf(1f) }
    var boundCameraId by remember { mutableStateOf<String?>(null) }
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasPermission = granted
        cameraReady = false
        errorMessage = if (granted) null else permissionDeniedMessage
    }

    DisposableEffect(cameraExecutor) {
        onDispose {
            cameraExecutor.shutdown()
        }
    }

    DisposableEffect(shutterSound) {
        onDispose { shutterSound.release() }
    }

    DisposableEffect(hasPermission, lifecycleOwner, previewView, imageCapture, selectedCameraIndex) {
        if (!hasPermission) {
            onDispose { }
        } else {
            val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
            val mainExecutor = ContextCompat.getMainExecutor(context)
            val bindCameraRunnable = Runnable {
                runCatching {
                    val cameraProvider = cameraProviderFuture.get()
                    val options = buildCameraOptions(cameraProvider)
                    availableCameras = options
                    val preview = Preview.Builder().build().apply {
                        setSurfaceProvider(previewView.surfaceProvider)
                    }
                    val targetId = options.getOrNull(selectedCameraIndex)?.cameraId
                    val selector = if (targetId != null && options.size > 1) {
                        CameraSelector.Builder()
                            .addCameraFilter { infos ->
                                val filtered = infos.filter {
                                    runCatching {
                                        Camera2CameraInfo.from(it).cameraId == targetId
                                    }.getOrDefault(false)
                                }.toMutableList()
                                filtered.ifEmpty { infos.toMutableList() }
                            }
                            .build()
                    } else {
                        CameraSelector.DEFAULT_BACK_CAMERA
                    }

                    cameraProvider.unbindAll()
                    camera = cameraProvider.bindToLifecycle(
                        lifecycleOwner,
                        selector,
                        preview,
                        imageCapture
                    )
                    val boundCamera = camera
                    val currentCameraId = boundCamera?.cameraInfo?.let { info ->
                        runCatching { Camera2CameraInfo.from(info).cameraId }.getOrNull()
                    }
                    val zoomState = boundCamera?.cameraInfo?.zoomState?.value
                    val min = zoomState?.minZoomRatio ?: 1f
                    val max = zoomState?.maxZoomRatio ?: 1f
                    val cameraChanged = currentCameraId != null && currentCameraId != boundCameraId
                    minZoomRatio = min
                    maxZoomRatio = max
                    zoomRatio = if (cameraChanged) min else zoomRatio.coerceIn(min, max)
                    boundCameraId = currentCameraId
                    boundCamera?.cameraControl?.setZoomRatio(zoomRatio)
                }.onSuccess {
                    cameraReady = true
                    errorMessage = null
                }.onFailure { throwable ->
                    cameraReady = false
                    errorMessage = "$captureErrorPrefix ${throwable.localizedMessage ?: throwable.javaClass.simpleName}"
                }
            }

            cameraProviderFuture.addListener(bindCameraRunnable, mainExecutor)

            onDispose {
                cameraReady = false
                camera = null
                boundCameraId = null
                if (cameraProviderFuture.isDone) {
                    runCatching {
                        cameraProviderFuture.get().unbindAll()
                    }
                }
            }
        }
    }

    LaunchedEffect(camera, zoomRatio, cameraReady) {
        if (cameraReady) {
            camera?.cameraControl?.setZoomRatio(zoomRatio)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(text = stringResource(R.string.capture_title), style = MaterialTheme.typography.headlineSmall)
        Text(text = stringResource(R.string.capture_subtitle))

        if (hasPermission) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(260.dp)
                    .clip(RoundedCornerShape(12.dp))
            ) {
                AndroidView(
                    factory = { previewView },
                    update = { view ->
                        val cameraRef = camera
                        view.setOnTouchListener { v, event ->
                            if (event.action == android.view.MotionEvent.ACTION_UP) {
                                val factory = view.meteringPointFactory
                                val point = factory.createPoint(event.x, event.y)
                                val action = FocusMeteringAction.Builder(point).build()
                                cameraRef?.cameraControl?.startFocusAndMetering(action)
                                v.performClick()
                            }
                            true
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(260.dp)
                )
            }

            if (!cameraReady) {
                Text(text = cameraLoadingMessage)
            }

            if (availableCameras.size > 1) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
                ) {
                    availableCameras.forEachIndexed { idx, option ->
                        FilterChip(
                            selected = selectedCameraIndex == idx,
                            onClick = { selectedCameraIndex = idx },
                            label = { Text(option.label) }
                        )
                    }
                }
            }

            if (cameraReady && maxZoomRatio - minZoomRatio > 0.01f) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = stringResource(R.string.capture_zoom_label, zoomRatio),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Slider(
                        value = zoomRatio,
                        onValueChange = { value ->
                            zoomRatio = value.coerceIn(minZoomRatio, maxZoomRatio)
                        },
                        valueRange = minZoomRatio..maxZoomRatio,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = stringResource(
                            R.string.capture_zoom_range,
                            minZoomRatio,
                            maxZoomRatio
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Text(
                text = stringResource(R.string.capture_whatsapp_notice),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth()
            )

            // Vyfotit button first, THEN preview of last photo below
            Button(
                onClick = {
                    takePhoto(
                        context = context,
                        imageCapture = imageCapture,
                        cameraExecutor = cameraExecutor,
                        shutterSound = shutterSound,
                        onCaptureStarted = {
                            isCapturing = true
                            errorMessage = null
                        },
                        onCaptureFinished = { result ->
                            isCapturing = false
                            result.onSuccess {
                                onCaptureSaved(it)
                            }.onFailure { throwable ->
                                errorMessage = "$captureErrorPrefix ${throwable.localizedMessage ?: throwable.javaClass.simpleName}"
                            }
                        }
                    )
                },
                enabled = cameraReady && !isCapturing,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    if (isCapturing) stringResource(R.string.capture_in_progress)
                    else stringResource(R.string.capture_action)
                )
            }

            val previewMetadata = lastCaptureMetadata
            if (previewMetadata != null && File(previewMetadata.filePath).exists()) {
                ImageFilePreview(
                    filePath = previewMetadata.filePath,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onNavigateToSend,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(stringResource(R.string.capture_action_resend))
                    }
                    Button(
                        onClick = onCaptureCleared,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(stringResource(R.string.capture_action_clear))
                    }
                }
            }
        } else {
            Text(text = permissionDeniedMessage, color = MaterialTheme.colorScheme.error)
            Button(onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) }) {
                Text(requestPermissionLabel)
            }
        }

        errorMessage?.let {
            Text(text = it, color = MaterialTheme.colorScheme.error)
        }

        lastCaptureMetadata?.let {
            CaptureMetadataCard(metadata = it)
        }
    }
}

@Composable
private fun CaptureMetadataCard(metadata: CaptureMetadata) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
        shape = RoundedCornerShape(20.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = stringResource(R.string.capture_metadata_title),
                style = MaterialTheme.typography.titleMedium
            )
            MetadataLine(stringResource(R.string.capture_metadata_file), metadata.filePath)
            MetadataLine(stringResource(R.string.capture_metadata_app_timestamp), metadata.createdAtEpochMillis.toString())
            MetadataLine(stringResource(R.string.capture_metadata_app_timestamp_iso), metadata.createdAtIsoUtc)
            MetadataLine(stringResource(R.string.capture_metadata_timezone), metadata.timezoneId)
            MetadataLine(
                stringResource(R.string.capture_metadata_exif_original),
                metadata.exifDateTimeOriginal ?: stringResource(R.string.capture_metadata_not_available)
            )
            MetadataLine(
                stringResource(R.string.capture_metadata_exif_datetime),
                metadata.exifDateTime ?: stringResource(R.string.capture_metadata_not_available)
            )
            MetadataLine(
                stringResource(R.string.capture_metadata_exif_timestamp),
                metadata.exifTimestampEpochMillis?.toString() ?: stringResource(R.string.capture_metadata_not_available)
            )
            MetadataLine(
                stringResource(R.string.capture_metadata_orientation),
                metadata.orientation?.toString() ?: stringResource(R.string.capture_metadata_not_available)
            )
            MetadataLine(
                stringResource(R.string.capture_metadata_source),
                metadata.sourceOfTruth.name
            )
        }
    }
}

@Composable
private fun MetadataLine(label: String, value: String) {
    Text(text = "$label$value")
}

private data class CameraOption(val cameraId: String, val label: String)

private fun buildCameraOptions(cameraProvider: ProcessCameraProvider): List<CameraOption> {
    val backCameras = cameraProvider.availableCameraInfos
        .filter { info ->
            runCatching {
                Camera2CameraInfo.from(info).getCameraCharacteristic(
                    CameraCharacteristics.LENS_FACING
                ) == CameraCharacteristics.LENS_FACING_BACK
            }.getOrDefault(false)
        }
        .mapNotNull { info ->
            runCatching {
                val cam2 = Camera2CameraInfo.from(info)
                val fl = cam2.getCameraCharacteristic(
                    CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS
                )?.firstOrNull() ?: 0f
                Triple(cam2.cameraId, fl, info)
            }.getOrNull()
        }
        .sortedBy { (_, fl, _) -> fl }
    return backCameras.mapIndexed { idx, (id, _, _) ->
        val label = when {
            backCameras.size == 1 -> "Hlavní"
            idx == 0 -> "Širokoúhlý"
            idx == backCameras.lastIndex && backCameras.size > 2 -> "Zoom"
            else -> "Hlavní"
        }
        CameraOption(id, label)
    }
}

private fun isCameraPermissionGranted(context: Context): Boolean {
    return ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.CAMERA
    ) == PackageManager.PERMISSION_GRANTED
}

private fun takePhoto(
    context: Context,
    imageCapture: ImageCapture,
    cameraExecutor: ExecutorService,
    shutterSound: MediaActionSound,
    onCaptureStarted: () -> Unit,
    onCaptureFinished: (Result<CaptureMetadata>) -> Unit
) {
    val captureTimeMillis = System.currentTimeMillis()
    val outputFile = CaptureFileHelper.createImageFile(context, captureTimeMillis)
    val outputOptions = ImageCapture.OutputFileOptions.Builder(outputFile).build()

    onCaptureStarted()
    shutterSound.play(MediaActionSound.SHUTTER_CLICK)
    imageCapture.takePicture(
        outputOptions,
        cameraExecutor,
        object : ImageCapture.OnImageSavedCallback {
            override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                val result = runCatching {
                    ExifHelper.writeCaptureTimestamp(outputFile, captureTimeMillis).getOrThrow()
                    ExifHelper.readCaptureMetadata(outputFile, captureTimeMillis).getOrThrow()
                }

                ContextCompat.getMainExecutor(context).execute {
                    onCaptureFinished(result)
                }
            }

            override fun onError(exception: ImageCaptureException) {
                ContextCompat.getMainExecutor(context).execute {
                    onCaptureFinished(Result.failure(exception))
                }
            }
        }
    )
}
