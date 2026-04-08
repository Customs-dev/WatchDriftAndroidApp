package com.watchdrift.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.watchdrift.R
import com.watchdrift.domain.CaptureMetadata
import com.watchdrift.domain.DriftResult
import com.watchdrift.domain.ResultParser

@Composable
fun ResultScreen(
    lastCaptureMetadata: CaptureMetadata?,
    onMeasurementAdded: (DriftResult, String, CaptureMetadata?) -> Unit
) {
    var rawText by remember { mutableStateOf("") }
    var parsedResult by remember { mutableStateOf("") }
    var statusText by remember { mutableStateOf("") }
    val parseErrorText = stringResource(R.string.result_parse_error)
    val defaultNoDataText = stringResource(R.string.result_default_no_data)
    val parseAndSaveText = stringResource(R.string.result_action_parse_save)
    val savedText = stringResource(R.string.result_saved)
    val missingCaptureText = stringResource(R.string.result_capture_missing_notice)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(text = stringResource(R.string.result_title), style = MaterialTheme.typography.headlineSmall)

        if (lastCaptureMetadata == null) {
            Text(text = missingCaptureText)
        } else {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(text = stringResource(R.string.result_capture_context_title), style = MaterialTheme.typography.titleSmall)
                    Text(text = "${stringResource(R.string.result_capture_context_file)}${lastCaptureMetadata.filePath}")
                    Text(text = "${stringResource(R.string.result_capture_context_timestamp)}${lastCaptureMetadata.createdAtEpochMillis}")
                }
            }
        }

        OutlinedTextField(
            value = rawText,
            onValueChange = { rawText = it },
            label = { Text(stringResource(R.string.result_input_label)) },
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        )
        Button(onClick = {
            val parsed = ResultParser.parse(rawText)
            if (parsed == null) {
                parsedResult = parseErrorText
                statusText = ""
            } else {
                parsedResult = parsed.toDisplay()
                onMeasurementAdded(parsed, rawText, lastCaptureMetadata)
                statusText = savedText
            }
        }) {
            Text(parseAndSaveText)
        }
        Text(if (parsedResult.isBlank()) defaultNoDataText else parsedResult)
        if (statusText.isNotBlank()) {
            Text(statusText)
        }
    }
}
