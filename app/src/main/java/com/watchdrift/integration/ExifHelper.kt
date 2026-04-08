package com.watchdrift.integration

import androidx.exifinterface.media.ExifInterface
import com.watchdrift.domain.CaptureMetadata
import com.watchdrift.domain.TimestampSource
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object ExifHelper {
    private const val EXIF_DATE_PATTERN = "yyyy:MM:dd HH:mm:ss"
    private const val ISO_UTC_PATTERN = "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'"

    fun writeCurrentTimestamp(file: File): Result<Unit> {
        return writeCaptureTimestamp(file, System.currentTimeMillis())
    }

    fun writeCaptureTimestamp(file: File, captureTimeMillis: Long): Result<Unit> {
        return runCatching {
            val formattedTimestamp = exifDateFormat().format(Date(captureTimeMillis))
            val exif = ExifInterface(file)
            exif.setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, formattedTimestamp)
            exif.setAttribute(ExifInterface.TAG_DATETIME, formattedTimestamp)
            exif.saveAttributes()
        }
    }

    fun readCaptureMetadata(file: File, appCaptureTimeMillis: Long): Result<CaptureMetadata> {
        return runCatching {
            val exif = ExifInterface(file)
            val exifOriginal = exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)
            val exifDateTime = exif.getAttribute(ExifInterface.TAG_DATETIME)
            val orientation = exif.getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_UNDEFINED
            ).takeIf { it != ExifInterface.ORIENTATION_UNDEFINED }
            val exifTimestamp = parseExifTimestamp(exifOriginal) ?: parseExifTimestamp(exifDateTime)

            CaptureMetadata(
                filePath = file.absolutePath,
                createdAtEpochMillis = appCaptureTimeMillis,
                createdAtIsoUtc = isoUtcDateFormat().format(Date(appCaptureTimeMillis)),
                timezoneId = TimeZone.getDefault().id,
                exifDateTimeOriginal = exifOriginal,
                exifDateTime = exifDateTime,
                exifTimestampEpochMillis = exifTimestamp,
                orientation = orientation,
                sourceOfTruth = TimestampSource.APP_METADATA
            )
        }
    }

    private fun parseExifTimestamp(value: String?): Long? {
        if (value.isNullOrBlank()) {
            return null
        }

        return runCatching {
            exifDateFormat().parse(value)?.time
        }.getOrNull()
    }

    private fun exifDateFormat(): SimpleDateFormat {
        return SimpleDateFormat(EXIF_DATE_PATTERN, Locale.US).apply {
            timeZone = TimeZone.getDefault()
            isLenient = false
        }
    }

    private fun isoUtcDateFormat(): SimpleDateFormat {
        return SimpleDateFormat(ISO_UTC_PATTERN, Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
            isLenient = false
        }
    }
}
