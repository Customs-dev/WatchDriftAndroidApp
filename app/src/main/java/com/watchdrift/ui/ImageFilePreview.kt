package com.watchdrift.ui

import android.graphics.BitmapFactory
import android.widget.VideoView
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
import androidx.compose.ui.viewinterop.AndroidView
import com.watchdrift.R
import java.io.File

@Composable
fun ImageFilePreview(
    filePath: String,
    modifier: Modifier = Modifier
) {
    val isVideo = remember(filePath) {
        filePath.lowercase().endsWith(".mp4") || filePath.lowercase().endsWith(".mov")
    }

    val bitmap = remember(filePath) {
        val file = File(filePath)
        if (!isVideo && file.exists()) {
            BitmapFactory.decodeFile(file.absolutePath)
        } else {
            null
        }
    }

    Card(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp)
    ) {
        if (isVideo && File(filePath).exists()) {
            AndroidView(
                factory = { context ->
                    VideoView(context).apply {
                        tag = filePath
                    }
                },
                update = { view ->
                    val currentPath = view.tag as? String
                    if (currentPath != filePath) {
                        view.stopPlayback()
                        view.setVideoPath(filePath)
                        view.tag = filePath
                    }
                    view.setOnPreparedListener { mediaPlayer ->
                        mediaPlayer.isLooping = true
                        mediaPlayer.setVolume(0f, 0f)
                        view.seekTo(0)
                        view.start()
                    }
                    if (!view.isPlaying) {
                        view.start()
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp)
            )
        } else if (bitmap == null) {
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
