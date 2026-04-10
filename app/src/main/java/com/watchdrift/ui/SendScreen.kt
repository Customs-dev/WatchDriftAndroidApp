package com.watchdrift.ui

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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.watchdrift.R
import com.watchdrift.domain.CaptureMetadata
import com.watchdrift.domain.DriftResult
import com.watchdrift.domain.ResultParser
import com.watchdrift.domain.SharePayloadBuilder
import com.watchdrift.integration.OpenClawApiClient
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.ceil

@Composable
fun SendScreen(
    lastCaptureMetadata: CaptureMetadata?,
    onMeasurementAdded: (DriftResult, String, CaptureMetadata?) -> Unit,
    onApiRawResponse: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var sendStatus by remember { mutableStateOf<String?>(null) }
    var rawApiResponse by remember { mutableStateOf("") }
    var parsedSummary by remember { mutableStateOf<String?>(null) }
    var isSending by remember { mutableStateOf(false) }

    val sendSuccessText = stringResource(R.string.send_status_success)
    val sendingText = stringResource(R.string.send_status_sending)
    val imageIncludedTemplate = stringResource(R.string.send_status_image_included)
    val autoSavedText = stringResource(R.string.send_status_auto_saved)
    val parseLaterText = stringResource(R.string.send_status_parse_later)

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
            val payload = SharePayloadBuilder.buildApiPrompt()
            val sendErrorPrefix = stringResource(R.string.send_status_error_prefix)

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
                    Text(text = payload)
                }
            }

            Button(
                onClick = {
                    scope.launch {
                        isSending = true
                        sendStatus = sendingText
                        parsedSummary = null

                        val estimatedBase64Bytes = ceil((imageFile.length() / 3.0) * 4.0).toLong()
                        val estimatedBase64Kb = (estimatedBase64Bytes / 1024L).coerceAtLeast(1L)
                        val imageIncludedText = imageIncludedTemplate.format(estimatedBase64Kb)

                        sendStatus = OpenClawApiClient.requestDrift(payload, imageFile).fold(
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
                            onFailure = { "$sendErrorPrefix${it.localizedMessage ?: it.javaClass.simpleName}" }
                        )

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
