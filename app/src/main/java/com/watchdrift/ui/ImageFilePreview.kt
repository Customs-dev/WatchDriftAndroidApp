package com.watchdrift.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.watchdrift.R
import java.io.File

@Composable
fun ImageFilePreview(
    filePath: String,
    modifier: Modifier = Modifier
) {
    val bitmap = remember(filePath) {
        val file = File(filePath)
        if (file.exists()) {
            BitmapFactory.decodeFile(file.absolutePath)
        } else {
            null
        }
    }

    Card(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp)
    ) {
        if (bitmap == null) {
            Text(
                text = stringResource(R.string.capture_preview_missing),
                modifier = Modifier.fillMaxWidth()
            )
        } else {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = stringResource(R.string.capture_preview_content_description),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp),
                contentScale = ContentScale.Crop
            )
        }
    }
}
