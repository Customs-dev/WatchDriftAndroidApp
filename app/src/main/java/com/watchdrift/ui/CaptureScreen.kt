package com.watchdrift.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.watchdrift.R

@Composable
fun CaptureScreen() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(text = stringResource(R.string.capture_title), style = MaterialTheme.typography.headlineSmall)
        Text(text = stringResource(R.string.capture_subtitle))
        Button(onClick = { /* TODO: trigger capture flow */ }, modifier = Modifier.padding(top = 16.dp)) {
            Text(stringResource(R.string.capture_action))
        }
    }
}
