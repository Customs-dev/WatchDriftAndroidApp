package com.watchdrift.data

import android.content.Context
import com.watchdrift.domain.MeasurementRecord
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class MeasurementStore(context: Context) {
    private val preferences = context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun loadMeasurements(): List<MeasurementRecord> {
        val rawValue = preferences.getString(KEY_MEASUREMENTS, null) ?: return emptyList()
        return runCatching {
            json.decodeFromString<List<MeasurementRecord>>(rawValue)
        }.getOrDefault(emptyList())
    }

    fun saveMeasurements(measurements: List<MeasurementRecord>) {
        preferences.edit()
            .putString(KEY_MEASUREMENTS, json.encodeToString(measurements))
            .apply()
    }

    private companion object {
        const val PREFERENCES_NAME = "watch_drift_measurements"
        const val KEY_MEASUREMENTS = "measurements"
    }
}
