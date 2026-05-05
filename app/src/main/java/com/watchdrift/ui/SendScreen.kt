package com.watchdrift.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.watchdrift.R
import com.watchdrift.MeasurementHistoryViewModel
import com.watchdrift.domain.CaptureMetadata
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SendScreen(
    lastCaptureMetadata: CaptureMetadata?,
    viewModel: MeasurementHistoryViewModel
) {
    val context = LocalContext.current

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { }
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(text = stringResource(R.string.send_title), style = MaterialTheme.typography.headlineSmall)
        Text(text = stringResource(R.string.send_subtitle))

        if (lastCaptureMetadata == null) {
            Text(text = stringResource(R.string.send_missing_capture))
        } else {
            val imageFile = File(lastCaptureMetadata.filePath)
            val captureTime = formatCaptureTime(lastCaptureMetadata)

            ImageFilePreview(
                filePath = lastCaptureMetadata.filePath,
                modifier = Modifier.fillMaxWidth()
            )

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(text = stringResource(R.string.send_payload_title), style = MaterialTheme.typography.titleMedium)
                    Text(text = captureTime)
                }
            }

            Button(
                onClick = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
                    ) {
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                    viewModel.sendForAnalysis(lastCaptureMetadata)
                },
                enabled = imageFile.exists() && !viewModel.isSending
            ) {
                Text(if (viewModel.isSending) stringResource(R.string.send_action_sending) else stringResource(R.string.send_action))
            }

            if (!imageFile.exists()) {
                Text(text = stringResource(R.string.send_missing_file), color = MaterialTheme.colorScheme.error)
            }

            if (viewModel.rawApiResponse.isNotBlank()) {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(text = stringResource(R.string.send_response_title), style = MaterialTheme.typography.titleMedium)
                        Text(text = viewModel.rawApiResponse)
                    }
                }
            }

            viewModel.parsedSummary?.let {
                Text(text = it)
            }
        }

        viewModel.sendStatus?.let {
            Text(text = it)
        }
    }
}

private fun formatCaptureTime(metadata: CaptureMetadata): String {
    val exif = metadata.exifDateTimeOriginal ?: metadata.exifDateTime
    if (exif != null && exif.length >= 19) {
        // EXIF format: "2026:04:10 09:15:32" -> "2026-04-10T09:15:32"
        return exif.substring(0, 10).replace(':', '-') + "T" + exif.substring(11, 19)
    }
    val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US)
    return sdf.format(Date(metadata.createdAtEpochMillis))
}
