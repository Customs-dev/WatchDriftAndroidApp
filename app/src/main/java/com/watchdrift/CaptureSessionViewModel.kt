package com.watchdrift

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import com.watchdrift.data.CaptureSessionStore
import com.watchdrift.domain.CaptureMetadata
import java.io.File

class CaptureSessionViewModel(application: Application) : AndroidViewModel(application) {
    private val store = CaptureSessionStore(application.applicationContext)

    var lastCaptureMetadata by mutableStateOf(store.loadLastCapture())
        private set

    fun saveCapture(metadata: CaptureMetadata) {
        lastCaptureMetadata = metadata
        store.saveLastCapture(metadata)
    }

    fun clearCapture() {
        lastCaptureMetadata?.filePath?.let { path ->
            runCatching {
                File(path).delete()
            }
        }
        lastCaptureMetadata = null
        store.clearLastCapture()
    }
}
