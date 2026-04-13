package com.watchdrift.integration

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okhttp3.Dns
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.InetAddress
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import javax.net.ssl.HttpsURLConnection
import java.util.concurrent.TimeUnit

object OpenClawApiClient {
    private const val TAG = "OpenClawApiClient"
    private const val HOSTNAME = "home832.myds.me"
    private const val ENDPOINT = "https://$HOSTNAME/watch-drift"
    private const val API_KEY = "***REMOVED-API-KEY***"
    // Reduced payload profile: smaller side + stronger JPEG compression.
    private const val MAX_IMAGE_SIDE = 1024
    private const val JPEG_QUALITY = 70
    private const val SUBMIT_ATTEMPTS = 2
    private const val RETRY_DELAY_MS = 2_000L
    private const val POLL_INTERVAL_MS = 4_000L
    private const val POLL_TIMEOUT_MS = 15 * 60 * 1000L

    // Known IP of home832.myds.me — fallback when DoH is also unavailable.
    private const val FALLBACK_IP = "94.112.192.194"

    // OkHttpClient with custom DNS.
    // URL stays https://home832.myds.me so OkHttp sends SNI=home832.myds.me
    // and validates the Let's Encrypt cert against the proper hostname.
    // The Dns lambda bypasses Android system DNS: DoH first, then hardcoded IP.
    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .dns(CustomDns)
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .writeTimeout(90, TimeUnit.SECONDS)
            .callTimeout(120, TimeUnit.SECONDS)
            .build()
    }

    private object CustomDns : Dns {
        override fun lookup(hostname: String): List<InetAddress> {
            if (hostname != HOSTNAME) return Dns.SYSTEM.lookup(hostname)
            val ipString =
                resolveViaDoH("https://1.1.1.1/dns-query?name=$hostname&type=A")
                    ?: resolveViaDoH("https://8.8.8.8/resolve?name=$hostname&type=A")
                    ?: FALLBACK_IP
            val bytes = parseIpv4Bytes(ipString)
                ?: throw UnknownHostException("Failed to parse resolved IP: $ipString")
            // InetAddress.getByAddress(host, addr): TCP connects to addr (IP bytes),
            // but OkHttp reads the hostname from the URL for SNI and cert validation.
            return listOf(InetAddress.getByAddress(hostname, bytes))
        }
    }

    /**
     * Queries a JSON DNS-over-HTTPS endpoint (Cloudflare or Google) identified by literal IP.
     * No system DNS involved – avoids Android's unreliable DNS for DDNS hostnames.
     */
    private fun resolveViaDoH(dohUrl: String): String? {
        return try {
            val conn = (URL(dohUrl).openConnection() as HttpsURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8_000
                readTimeout = 8_000
                setRequestProperty("Accept", "application/dns-json")
            }
            val text = conn.inputStream.bufferedReader().readText()
            conn.disconnect()
            val root = runCatching { Json.parseToJsonElement(text) }.getOrNull() as? JsonObject
                ?: return null
            val answers = root["Answer"] as? JsonArray ?: return null
            for (item in answers) {
                val entry = item as? JsonObject ?: continue
                // type 1 = A record
                if ((entry["type"] as? JsonPrimitive)?.contentOrNull == "1") {
                    return (entry["data"] as? JsonPrimitive)?.contentOrNull
                }
            }
            null
        } catch (_: Exception) {
            null
        }
    }

    private fun parseIpv4Bytes(ip: String): ByteArray? {
        val parts = ip.trim().split(".")
        if (parts.size != 4) return null
        return runCatching { ByteArray(4) { parts[it].trim().toInt().toByte() } }.getOrNull()
    }

    suspend fun requestDrift(imageFile: File?, captureTime: String): Result<String> =
        withContext(Dispatchers.IO) {
            var lastError: Throwable? = null

            Log.i(
                TAG,
                "requestDrift start captureTime=$captureTime fileExists=${imageFile?.exists() == true} fileBytes=${imageFile?.length() ?: -1L}"
            )

            repeat(SUBMIT_ATTEMPTS) { index ->
                Log.i(TAG, "submit attempt ${index + 1}/$SUBMIT_ATTEMPTS")
                val attempt = runCatching { submitAndPoll(captureTime, imageFile) }

                if (attempt.isSuccess) {
                    Log.i(TAG, "request successful on submit attempt ${index + 1}")
                    return@withContext Result.success(attempt.getOrThrow())
                }

                lastError = attempt.exceptionOrNull()
                Log.e(TAG, "request failed on submit attempt ${index + 1}: ${summarizeThrowable(lastError)}", lastError)
                val canRetry = index < SUBMIT_ATTEMPTS - 1 && shouldRetry(lastError)
                if (canRetry) delay(RETRY_DELAY_MS)
                else return@withContext Result.failure(normalizeError(lastError))
            }

            Result.failure(normalizeError(lastError))
        }

    private suspend fun submitAndPoll(captureTime: String, imageFile: File?): String {
        val submit = executeSubmitRequest(captureTime, imageFile)
        val normalizedStatus = submit.status.lowercase()

        if (normalizedStatus == "done") {
            val readyReply = submit.reply?.takeIf { it.isNotBlank() }
                ?: throw IllegalStateException("DONE_WITHOUT_REPLY")
            return readyReply
        }

        val jobId = submit.jobId?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("SUBMIT_WITHOUT_JOB_ID")

        return pollJobUntilDone(jobId)
    }

    private data class SubmitResponse(
        val jobId: String?,
        val status: String,
        val reply: String?
    )

    private data class PollResponse(
        val status: String,
        val reply: String?,
        val error: String?
    )

    private fun executeSubmitRequest(captureTime: String, imageFile: File?): SubmitResponse {
        val bodyString = buildRequestBody(captureTime, imageFile)
        Log.i(
            TAG,
            "executeSubmitRequest bodyChars=${bodyString.length} hasImage=${imageFile?.exists() == true} endpoint=$ENDPOINT"
        )
        val request = Request.Builder()
            .url(ENDPOINT)
            .header("x-api-key", API_KEY)
            .post(bodyString.toRequestBody("application/json; charset=UTF-8".toMediaType()))
            .build()

        client.newCall(request).execute().use { response ->
            val responseBody = response.body?.string().orEmpty()
            Log.i(TAG, "executeSubmitRequest responseCode=${response.code} responseChars=${responseBody.length}")
            if (!response.isSuccessful) {
                error("OpenClaw HTTP ${response.code}: $responseBody")
            }

            val json = responseBody.toJsonObjectOrNull()
                ?: throw IllegalStateException("SUBMIT_INVALID_JSON: $responseBody")

            return SubmitResponse(
                jobId = json.stringValue("jobId"),
                status = json.stringValue("status") ?: "pending",
                reply = extractBestText(responseBody).takeIf { it.isNotBlank() }
            )
        }
    }

    private suspend fun pollJobUntilDone(jobId: String): String {
        val pollEndpoint = "$ENDPOINT/$jobId"
        val startedAt = System.currentTimeMillis()
        var pollCount = 0

        while (System.currentTimeMillis() - startedAt <= POLL_TIMEOUT_MS) {
            if (pollCount > 0) delay(POLL_INTERVAL_MS)
            pollCount++

            val poll = runCatching { executePollRequest(pollEndpoint, jobId) }
            if (poll.isFailure) {
                val failure = poll.exceptionOrNull()
                Log.e(TAG, "poll failed #$pollCount for jobId=$jobId: ${summarizeThrowable(failure)}", failure)

                if (shouldRetry(failure)) {
                    continue
                }
                throw failure ?: IllegalStateException("POLL_FAILED")
            }

            val result = poll.getOrThrow()
            val status = result.status.lowercase()
            Log.i(TAG, "poll #$pollCount jobId=$jobId status=$status")

            when (status) {
                "pending", "processing", "queued", "running" -> continue
                "done", "completed", "success" -> {
                    val reply = result.reply?.takeIf { it.isNotBlank() }
                        ?: throw IllegalStateException("DONE_WITHOUT_REPLY")
                    return reply
                }
                "error", "failed" -> {
                    throw IllegalStateException("SERVER_ERROR: ${result.error ?: "unknown"}")
                }
                else -> {
                    if (!result.reply.isNullOrBlank()) return result.reply
                    Log.w(TAG, "poll unknown status for jobId=$jobId: $status")
                }
            }
        }

        throw SocketTimeoutException("poll timeout after ${POLL_TIMEOUT_MS / 1000}s waiting for jobId=$jobId")
    }

    private fun executePollRequest(pollEndpoint: String, jobId: String): PollResponse {
        val request = Request.Builder()
            .url(pollEndpoint)
            .header("x-api-key", API_KEY)
            .get()
            .build()

        client.newCall(request).execute().use { response ->
            val responseBody = response.body?.string().orEmpty()
            Log.i(
                TAG,
                "executePollRequest jobId=$jobId responseCode=${response.code} responseChars=${responseBody.length}"
            )

            if (!response.isSuccessful) {
                error("OpenClaw HTTP ${response.code}: $responseBody")
            }

            val json = responseBody.toJsonObjectOrNull()
                ?: throw IllegalStateException("POLL_INVALID_JSON: $responseBody")

            return PollResponse(
                status = json.stringValue("status") ?: "pending",
                reply = extractBestText(responseBody).takeIf { it.isNotBlank() },
                error = json.stringValue("error")
            )
        }
    }

    private fun shouldRetry(error: Throwable?): Boolean = when (error) {
        is SocketTimeoutException -> true
        is SocketException -> error.message?.contains("connection abort", ignoreCase = true) == true
        else -> false
    }

    private fun normalizeError(error: Throwable?): Throwable = when {
        error is SocketTimeoutException ->
            SocketTimeoutException("timeout after ${POLL_TIMEOUT_MS / 1000}s waiting for OpenClaw response")
        error is UnknownHostException ->
            UnknownHostException("Unable to resolve host: $HOSTNAME")
        else -> error ?: IllegalStateException("OpenClaw request failed")
    }

    private fun buildRequestBody(captureTime: String, imageFile: File?): String {
        val escapedTime = escapeJson(captureTime)
        val imagePart = if (imageFile != null && imageFile.exists()) {
            val optimized = readOptimizedJpegBytes(imageFile)
            val base64 = Base64.encodeToString(optimized, Base64.NO_WRAP)
            ",\"imageFile\":\"${escapeJson(base64)}\""
        } else {
            ""
        }
        return "{\"captureTime\":\"$escapedTime\"$imagePart}"
    }

    private fun readOptimizedJpegBytes(imageFile: File): ByteArray {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(imageFile.absolutePath, bounds)
        val sampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, MAX_IMAGE_SIDE)
        Log.i(
            TAG,
            "optimizeImage source=${bounds.outWidth}x${bounds.outHeight} sampleSize=$sampleSize maxSide=$MAX_IMAGE_SIDE quality=$JPEG_QUALITY"
        )

        val options = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }

        val bitmap = BitmapFactory.decodeFile(imageFile.absolutePath, options)
            ?: return imageFile.readBytes()

        val output = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, output)
        bitmap.recycle()
        Log.i(TAG, "optimizeImage compressedBytes=${output.size()}")
        return output.toByteArray()
    }

    private fun calculateInSampleSize(width: Int, height: Int, maxSide: Int): Int {
        var sample = 1
        var w = width
        var h = height
        while (w > maxSide || h > maxSide) { sample *= 2; w /= 2; h /= 2 }
        return sample.coerceAtLeast(1)
    }

    private fun extractBestText(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return raw
        val parsed = runCatching { Json.parseToJsonElement(trimmed) }.getOrNull() ?: return raw
        return findFirstString(
            parsed,
            listOf("reply", "response", "content", "message", "answer", "text")
        )?.trim().takeUnless { it.isNullOrEmpty() } ?: raw
    }

    private fun findFirstString(element: JsonElement, keys: List<String>): String? = when (element) {
        is JsonPrimitive -> element.contentOrNull
        is JsonArray -> element.firstNotNullOfOrNull { findFirstString(it, keys) }
        is JsonObject -> {
            keys.firstNotNullOfOrNull { k ->
                element[k]?.let { findFirstString(it, keys) }?.takeUnless { it.isBlank() }
            } ?: element.values.firstNotNullOfOrNull { findFirstString(it, keys) }
        }
    }

    private fun String.toJsonObjectOrNull(): JsonObject? {
        val parsed = runCatching { Json.parseToJsonElement(this) }.getOrNull()
        return parsed as? JsonObject
    }

    private fun JsonObject.stringValue(key: String): String? {
        return (this[key] as? JsonPrimitive)?.contentOrNull
    }

    private fun escapeJson(input: String) = input
        .replace("\\", "\\\\")
        .replace("\"", "\\\"")
        .replace("\n", "\\n")
        .replace("\r", "\\r")

    private fun summarizeThrowable(error: Throwable?): String {
        if (error == null) return "unknown"
        val parts = mutableListOf<String>()
        var current: Throwable? = error
        var depth = 0
        while (current != null && depth < 4) {
            parts += "${current.javaClass.simpleName}: ${current.message ?: "<no-message>"}"
            current = current.cause
            depth++
        }
        return parts.joinToString(" | cause=")
    }
}


