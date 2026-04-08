package com.watchdrift.integration

import android.content.Context
import java.io.File

object CaptureFileHelper {
    fun createImageFile(context: Context, captureTimeMillis: Long): File {
        val imagesDirectory = File(context.filesDir, "images").apply {
            mkdirs()
        }
        var candidate = File(imagesDirectory, "watch_drift_${captureTimeMillis}.jpg")
        var suffix = 1

        while (candidate.exists()) {
            candidate = File(imagesDirectory, "watch_drift_${captureTimeMillis}_$suffix.jpg")
            suffix += 1
        }

        return candidate
    }
}
