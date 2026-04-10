package com.watchdrift.integration

import android.graphics.Bitmap
import android.graphics.BitmapFactory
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
    private const val HOSTNAME = "home832.myds.me"
    private const val ENDPOINT = "https://$HOSTNAME/watch-drift"
    private const val API_KEY = "***REMOVED-API-KEY***"
    private const val MAX_IMAGE_SIDE = 1600
    private const val JPEG_QUALITY = 82
    private const val RETRY_DELAY_MS = 2_000L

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
            .readTimeout(300, TimeUnit.SECONDS)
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
            val attempts = 2
            var lastError: Throwable? = null

            repeat(attempts) { index ->
                val attempt = runCatching { executeRequest(captureTime, imageFile) }

                if (attempt.isSuccess) {
                    return@withContext Result.success(attempt.getOrThrow())
                }

                lastError = attempt.exceptionOrNull()
                val canRetry = index < attempts - 1 && shouldRetry(lastError)
                if (canRetry) delay(RETRY_DELAY_MS)
                else return@withContext Result.failure(normalizeError(lastError))
            }

            Result.failure(normalizeError(lastError))
        }

    private fun executeRequest(captureTime: String, imageFile: File?): String {
        val bodyString = buildRequestBody(captureTime, imageFile)
        val request = Request.Builder()
            .url(ENDPOINT)
            .header("x-api-key", API_KEY)
            .post(bodyString.toRequestBody("application/json; charset=UTF-8".toMediaType()))
            .build()

        client.newCall(request).execute().use { response ->
            val responseBody = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                error("OpenClaw HTTP ${response.code}: $responseBody")
            }
            return extractBestText(responseBody)
        }
    }

    private fun shouldRetry(error: Throwable?): Boolean = when (error) {
        is SocketTimeoutException -> true
        is SocketException -> error.message?.contains("connection abort", ignoreCase = true) == true
        else -> false
    }

    private fun normalizeError(error: Throwable?): Throwable = when {
        error is SocketTimeoutException ->
            SocketTimeoutException("timeout after 300s waiting for OpenClaw response")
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

        val options = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }

        val bitmap = BitmapFactory.decodeFile(imageFile.absolutePath, options)
            ?: return imageFile.readBytes()

        val output = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, output)
        bitmap.recycle()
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

    private fun escapeJson(input: String) = input
        .replace("\\", "\\\\")
        .replace("\"", "\\\"")
        .replace("\n", "\\n")
        .replace("\r", "\\r")
}


