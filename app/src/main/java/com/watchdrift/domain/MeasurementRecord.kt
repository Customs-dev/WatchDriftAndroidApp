package com.watchdrift.domain

import kotlinx.serialization.Serializable

@Serializable
data class MeasurementRecord(
    val id: String,
    val createdAtEpochMillis: Long,
    val captureFilePath: String?,
    val capturePrimaryTimestampMillis: Long?,
    val watchTime: String,
    val referenceTime: String,
    val deltaSeconds: Int,
    val direction: String,
    val rawResponse: String
)
