package com.watchdrift.integration

import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object ExifHelper {
    private val exifDateFormat = SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.US)

    fun writeCurrentTimestamp(file: File): Result<Unit> {
        return runCatching {
            val exif = ExifInterface(file)
            exif.setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, exifDateFormat.format(Date()))
            exif.setAttribute(ExifInterface.TAG_DATETIME, exifDateFormat.format(Date()))
            exif.saveAttributes()
        }
    }
}
