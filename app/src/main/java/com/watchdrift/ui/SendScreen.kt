package com.watchdrift.ui

import android.Manifest
import android.os.Build
import android.util.Log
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.watchdrift.R
import com.watchdrift.domain.CaptureMetadata
import com.watchdrift.domain.DriftResult
import com.watchdrift.domain.ResultParser
import com.watchdrift.integration.NotificationHelper
import com.watchdrift.integration.OpenClawApiClient
import kotlinx.coroutines.launch
import java.io.File
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.ceil

private const val SEND_SCREEN_TAG = "SendScreen"

@Composable
fun SendScreen(
    lastCaptureMetadata: CaptureMetadata?,
    onMeasurementAdded: (DriftResult, String, CaptureMetadata?) -> Unit,
    onApiRawResponse: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var sendStatus by remember { mutableStateOf<String?>(null) }
    var rawApiResponse by remember { mutableStateOf("") }
    var parsedSummary by remember { mutableStateOf<String?>(null) }
    var isSending by remember { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { }
    )

    val sendSuccessText = stringResource(R.string.send_status_success)
    val sendingText = stringResource(R.string.send_status_sending)
    val imageIncludedTemplate = stringResource(R.string.send_status_image_included)
    val autoSavedText = stringResource(R.string.send_status_auto_saved)
    val parseLaterText = stringResource(R.string.send_status_parse_later)
    val notificationSuccessTitle = stringResource(R.string.send_notification_title_success)
    val notificationErrorTitle = stringResource(R.string.send_notification_title_error)
    val sendTlsTemplate = stringResource(R.string.send_status_tls)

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
            val sendErrorPrefix = stringResource(R.string.send_status_error_prefix)
            val sendTimeoutText = stringResource(R.string.send_status_timeout)
            val sendDnsText = stringResource(R.string.send_status_dns)
            val sendConnectionAbortText = stringResource(R.string.send_status_connection_abort)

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

                    scope.launch {
                        isSending = true
                        sendStatus = sendingText
                        parsedSummary = null

                        val estimatedBase64Bytes = ceil((imageFile.length() / 3.0) * 4.0).toLong()
                        val estimatedBase64Kb = (estimatedBase64Bytes / 1024L).coerceAtLeast(1L)
                        val imageIncludedText = imageIncludedTemplate.format(estimatedBase64Kb)

                        sendStatus = OpenClawApiClient.requestDrift(imageFile, captureTime).fold(
                            onSuccess = { response ->
                                rawApiResponse = response
                                onApiRawResponse(response)

                                val parsed = ResultParser.parse(response)
                                if (parsed != null) {
                                    onMeasurementAdded(parsed, response, lastCaptureMetadata)
                                    parsedSummary = parsed.toDisplay()
                                    "$sendSuccessText $imageIncludedText $autoSavedText"
                                } else {
                                    parsedSummary = null
                                    "$sendSuccessText $imageIncludedText $parseLaterText"
                                }
                            },
                            onFailure = { error ->
                                Log.e(
                                    SEND_SCREEN_TAG,
                                    "OpenClaw request failed: ${error.javaClass.simpleName}: ${error.message}",
                                    error
                                )
                                val detailSuffix = " [${error.javaClass.simpleName}: ${error.message ?: "no-message"}]"
                                when {
                                    error is SocketTimeoutException -> sendTimeoutText + detailSuffix
                                    error is UnknownHostException -> sendDnsText + detailSuffix
                                    error is SocketException && error.message?.contains("connection abort", ignoreCase = true) == true -> sendConnectionAbortText + detailSuffix
                                    error.message?.startsWith("TLS_CERT_ERROR") == true -> sendTlsTemplate.format(error.message?.removePrefix("TLS_CERT_ERROR: ")) + detailSuffix
                                    else -> "$sendErrorPrefix${error.localizedMessage ?: error.javaClass.simpleName}" + detailSuffix
                                }
                            }
                        )

                        sendStatus?.let { statusMessage ->
                            val isError = statusMessage.startsWith(sendErrorPrefix) || statusMessage == sendTimeoutText
                            NotificationHelper.notifyResult(
                                context = context,
                                title = if (isError) notificationErrorTitle else notificationSuccessTitle,
                                text = statusMessage
                            )
                        }

                        isSending = false
                    }
                },
                enabled = imageFile.exists() && !isSending
            ) {
                Text(if (isSending) stringResource(R.string.send_action_sending) else stringResource(R.string.send_action))
            }

            if (!imageFile.exists()) {
                Text(text = stringResource(R.string.send_missing_file), color = MaterialTheme.colorScheme.error)
            }

            if (rawApiResponse.isNotBlank()) {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(text = stringResource(R.string.send_response_title), style = MaterialTheme.typography.titleMedium)
                        Text(text = rawApiResponse)
                    }
                }
            }

            parsedSummary?.let {
                Text(text = it)
            }
        }

        sendStatus?.let {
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
