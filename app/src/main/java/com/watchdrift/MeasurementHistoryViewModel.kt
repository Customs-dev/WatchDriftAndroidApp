package com.watchdrift

import android.app.Application
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.watchdrift.R
import com.watchdrift.data.MeasurementStore
import com.watchdrift.domain.CaptureMetadata
import com.watchdrift.domain.DriftResult
import com.watchdrift.domain.MeasurementRecord
import com.watchdrift.domain.ResultParser
import com.watchdrift.integration.NotificationHelper
import com.watchdrift.integration.OpenClawApiClient
import kotlinx.coroutines.launch
import java.io.File
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.text.SimpleDateFormat
import java.util.UUID
import java.util.Date
import java.util.Locale
import kotlin.math.ceil

class MeasurementHistoryViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext = application.applicationContext
    private val store = MeasurementStore(application.applicationContext)
    private val tag = "MeasurementHistoryVM"

    var measurements by mutableStateOf(store.loadMeasurements())
        private set

    var sendStatus by mutableStateOf<String?>(null)
        private set

    var rawApiResponse by mutableStateOf("")
        private set

    var parsedSummary by mutableStateOf<String?>(null)
        private set

    var isSending by mutableStateOf(false)
        private set

    fun sendForAnalysis(lastCaptureMetadata: CaptureMetadata?) {
        if (isSending || lastCaptureMetadata == null) return

        val imageFile = File(lastCaptureMetadata.filePath)
        if (!imageFile.exists()) {
            sendStatus = appContext.getString(R.string.send_missing_file)
            return
        }

        viewModelScope.launch {
            val captureTime = formatCaptureTime(lastCaptureMetadata)
            val sendSuccessText = appContext.getString(R.string.send_status_success)
            val sendingText = appContext.getString(R.string.send_status_sending)
            val imageIncludedTemplate = appContext.getString(R.string.send_status_image_included)
            val autoSavedText = appContext.getString(R.string.send_status_auto_saved)
            val parseLaterText = appContext.getString(R.string.send_status_parse_later)
            val sendErrorPrefix = appContext.getString(R.string.send_status_error_prefix)
            val sendTimeoutText = appContext.getString(R.string.send_status_timeout)
            val sendDnsText = appContext.getString(R.string.send_status_dns)
            val sendConnectionAbortText = appContext.getString(R.string.send_status_connection_abort)
            val sendTlsTemplate = appContext.getString(R.string.send_status_tls)
            val notificationSuccessTitle = appContext.getString(R.string.send_notification_title_success)
            val notificationErrorTitle = appContext.getString(R.string.send_notification_title_error)

            isSending = true
            sendStatus = sendingText
            parsedSummary = null

            val estimatedBase64Bytes = ceil((imageFile.length() / 3.0) * 4.0).toLong()
            val estimatedBase64Kb = (estimatedBase64Bytes / 1024L).coerceAtLeast(1L)
            val imageIncludedText = imageIncludedTemplate.format(estimatedBase64Kb)

            sendStatus = OpenClawApiClient.requestDrift(imageFile, captureTime).fold(
                onSuccess = { response ->
                    rawApiResponse = response

                    val parsed = ResultParser.parse(response)
                    if (parsed != null) {
                        addMeasurement(parsed, response, lastCaptureMetadata)
                        parsedSummary = parsed.toDisplay()
                        "$sendSuccessText $imageIncludedText $autoSavedText"
                    } else {
                        parsedSummary = null
                        "$sendSuccessText $imageIncludedText $parseLaterText"
                    }
                },
                onFailure = { error ->
                    Log.e(
                        tag,
                        "OpenClaw request failed: ${error.javaClass.simpleName}: ${error.message}",
                        error
                    )
                    val detailSuffix = " [${error.javaClass.simpleName}: ${error.message ?: "no-message"}]"
                    when {
                        error is SocketTimeoutException -> sendTimeoutText + detailSuffix
                        error is UnknownHostException -> sendDnsText + detailSuffix
                        error is SocketException && error.message?.contains("connection abort", ignoreCase = true) == true -> sendConnectionAbortText + detailSuffix
                        error.message?.startsWith("TLS_CERT_ERROR") == true -> sendTlsTemplate.format(error.message?.removePrefix("TLS_CERT_ERROR: ")) + detailSuffix
                        else -> "$sendErrorPrefix${error.localizedMessage ?: error.javaClass.simpleName}" + detailSuffix
                    }
                }
            )

            sendStatus?.let { statusMessage ->
                val isError = statusMessage.startsWith(sendErrorPrefix) || statusMessage == sendTimeoutText
                NotificationHelper.notifyResult(
                    context = appContext,
                    title = if (isError) notificationErrorTitle else notificationSuccessTitle,
                    text = statusMessage
                )
            }

            isSending = false
        }
    }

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

    private fun formatCaptureTime(metadata: CaptureMetadata): String {
        val exif = metadata.exifDateTimeOriginal ?: metadata.exifDateTime
        if (exif != null && exif.length >= 19) {
            // EXIF format: "2026:04:10 09:15:32" -> "2026-04-10T09:15:32"
            return exif.substring(0, 10).replace(':', '-') + "T" + exif.substring(11, 19)
        }
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US)
        return sdf.format(Date(metadata.createdAtEpochMillis))
    }
}
