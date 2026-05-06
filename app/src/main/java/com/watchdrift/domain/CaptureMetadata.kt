package com.watchdrift.domain

import kotlinx.serialization.Serializable

@Serializable
enum class TimestampSource {
    APP_METADATA,
    EXIF_DATE_TIME_ORIGINAL,
    EXIF_DATE_TIME,
    UNKNOWN
}

@Serializable
data class CaptureMetadata(
    val filePath: String,
    val createdAtEpochMillis: Long,
    val createdAtIsoUtc: String,
    val timezoneId: String,
    val exifDateTimeOriginal: String?,
    val exifDateTime: String?,
    val exifTimestampEpochMillis: Long?,
    val orientation: Int?,
    val sourceOfTruth: TimestampSource,
    val mediaType: String = "image/jpeg",
    val durationMillis: Long? = null
)
