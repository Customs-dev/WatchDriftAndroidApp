package com.watchdrift.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Composable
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
    onCaptureCleared: () -> Unit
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
    var hasPermission by remember {
        mutableStateOf(isCameraPermissionGranted(context))
    }
    var cameraReady by remember { mutableStateOf(false) }
    var isCapturing by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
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

    DisposableEffect(hasPermission, lifecycleOwner, previewView, imageCapture) {
        if (!hasPermission) {
            onDispose { }
        } else {
            val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
            val mainExecutor = ContextCompat.getMainExecutor(context)
            val bindCameraRunnable = Runnable {
                runCatching {
                    val cameraProvider = cameraProviderFuture.get()
                    val preview = Preview.Builder().build().apply {
                        setSurfaceProvider(previewView.surfaceProvider)
                    }

                    cameraProvider.unbindAll()
                    cameraProvider.bindToLifecycle(
                        lifecycleOwner,
                        CameraSelector.DEFAULT_BACK_CAMERA,
                        preview,
                        imageCapture
                    )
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
                if (cameraProviderFuture.isDone) {
                    runCatching {
                        cameraProviderFuture.get().unbindAll()
                    }
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(text = stringResource(R.string.capture_title), style = MaterialTheme.typography.headlineSmall)
        Text(text = stringResource(R.string.capture_subtitle))

        if (hasPermission) {
            Box(modifier = Modifier.fillMaxWidth()) {
                AndroidView(
                    factory = { previewView },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(320.dp)
                )
            }

            if (!cameraReady) {
                Text(text = cameraLoadingMessage)
            }

            Text(text = stringResource(R.string.capture_whatsapp_notice))

            val previewMetadata = lastCaptureMetadata
            if (previewMetadata != null && File(previewMetadata.filePath).exists()) {
                ImageFilePreview(
                    filePath = previewMetadata.filePath,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Button(
                onClick = {
                    takePhoto(
                        context = context,
                        imageCapture = imageCapture,
                        cameraExecutor = cameraExecutor,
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
                modifier = Modifier.padding(top = 8.dp)
            ) {
                Text(
                    if (isCapturing) {
                        stringResource(R.string.capture_in_progress)
                    } else {
                        stringResource(R.string.capture_action)
                    }
                )
            }

            if (lastCaptureMetadata != null) {
                Button(onClick = onCaptureCleared) {
                    Text(stringResource(R.string.capture_action_clear))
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
    onCaptureStarted: () -> Unit,
    onCaptureFinished: (Result<CaptureMetadata>) -> Unit
) {
    val captureTimeMillis = System.currentTimeMillis()
    val outputFile = CaptureFileHelper.createImageFile(context, captureTimeMillis)
    val outputOptions = ImageCapture.OutputFileOptions.Builder(outputFile).build()

    onCaptureStarted()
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
