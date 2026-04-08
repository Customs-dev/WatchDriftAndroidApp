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
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.watchdrift.R
import com.watchdrift.domain.CaptureMetadata
import com.watchdrift.domain.SharePayloadBuilder
import com.watchdrift.integration.WhatsAppSender
import java.io.File

@Composable
fun SendScreen(
    lastCaptureMetadata: CaptureMetadata?
) {
    val context = LocalContext.current
    var sendStatus by remember { mutableStateOf<String?>(null) }
    val sendSuccessText = stringResource(R.string.send_status_success)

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
            val payload = SharePayloadBuilder.buildWhatsAppPrompt(lastCaptureMetadata)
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
                    sendStatus = WhatsAppSender.sendImageWithPrompt(context, imageFile, payload)
                        .fold(
                            onSuccess = { sendSuccessText },
                            onFailure = { "$sendErrorPrefix${it.localizedMessage ?: it.javaClass.simpleName}" }
                        )
                },
                enabled = imageFile.exists()
            ) {
                Text(stringResource(R.string.send_action))
            }

            if (!imageFile.exists()) {
                Text(text = stringResource(R.string.send_missing_file), color = MaterialTheme.colorScheme.error)
            }
        }

        sendStatus?.let {
            Text(text = it)
        }
    }
}
