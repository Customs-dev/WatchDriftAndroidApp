package com.watchdrift.integration

import android.content.Context
import java.io.File

object CaptureFileHelper {
    fun createVideoFile(context: Context, captureTimeMillis: Long): File {
        val videosDirectory = File(context.filesDir, "videos").apply {
            mkdirs()
        }
        var candidate = File(videosDirectory, "watch_drift_${captureTimeMillis}.mp4")
        var suffix = 1

        while (candidate.exists()) {
            candidate = File(videosDirectory, "watch_drift_${captureTimeMillis}_$suffix.mp4")
            suffix += 1
        }

        return candidate
    }
}
