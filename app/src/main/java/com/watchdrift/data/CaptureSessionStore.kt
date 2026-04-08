package com.watchdrift.data

import android.content.Context
import com.watchdrift.domain.CaptureMetadata
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class CaptureSessionStore(context: Context) {
    private val preferences = context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun loadLastCapture(): CaptureMetadata? {
        val rawValue = preferences.getString(KEY_LAST_CAPTURE, null) ?: return null
        return runCatching {
            json.decodeFromString<CaptureMetadata>(rawValue)
        }.getOrNull()
    }

    fun saveLastCapture(metadata: CaptureMetadata) {
        preferences.edit()
            .putString(KEY_LAST_CAPTURE, json.encodeToString(metadata))
            .apply()
    }

    fun clearLastCapture() {
        preferences.edit()
            .remove(KEY_LAST_CAPTURE)
            .apply()
    }

    private companion object {
        const val PREFERENCES_NAME = "watch_drift_capture_session"
        const val KEY_LAST_CAPTURE = "last_capture"
    }
}
