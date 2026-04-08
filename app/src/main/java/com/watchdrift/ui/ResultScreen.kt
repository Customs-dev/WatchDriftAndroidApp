package com.watchdrift.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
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
import com.watchdrift.domain.ResultParser

@Composable
fun ResultScreen() {
    var rawText by remember { mutableStateOf("") }
    var parsedResult by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(text = stringResource(R.string.result_title), style = MaterialTheme.typography.headlineSmall)
        OutlinedTextField(
            value = rawText,
            onValueChange = { rawText = it },
            label = { Text(stringResource(R.string.result_input_label)) },
            modifier = Modifier.fillMaxSize(0.9f)
        )
        Button(onClick = {
            parsedResult = ResultParser.parse(rawText)?.toDisplay() ?: stringResource(R.string.result_parse_error)
        }) {
            Text(stringResource(R.string.result_action_parse))
        }
        Text(if (parsedResult.isBlank()) stringResource(R.string.result_default_no_data) else parsedResult)
    }
}
