package com.watchdrift

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import com.watchdrift.data.MeasurementStore
import com.watchdrift.domain.CaptureMetadata
import com.watchdrift.domain.DriftResult
import com.watchdrift.domain.MeasurementRecord
import java.util.UUID

class MeasurementHistoryViewModel(application: Application) : AndroidViewModel(application) {
    private val store = MeasurementStore(application.applicationContext)

    var measurements by mutableStateOf(store.loadMeasurements())
        private set

    fun addMeasurement(
        driftResult: DriftResult,
        rawResponse: String,
        captureMetadata: CaptureMetadata?
    ) {
        val newRecord = MeasurementRecord(
            id = UUID.randomUUID().toString(),
            createdAtEpochMillis = System.currentTimeMillis(),
            captureFilePath = captureMetadata?.filePath,
            capturePrimaryTimestampMillis = captureMetadata?.createdAtEpochMillis,
            watchTime = driftResult.watchTime,
            referenceTime = driftResult.referenceTime,
            deltaSeconds = driftResult.deltaSeconds,
            direction = driftResult.direction,
            rawResponse = rawResponse
        )

        measurements = listOf(newRecord) + measurements
        store.saveMeasurements(measurements)
    }

    fun clearAll() {
        measurements = emptyList()
        store.saveMeasurements(measurements)
    }
}
