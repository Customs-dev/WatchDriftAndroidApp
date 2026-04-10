package com.watchdrift.integration

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.io.BufferedReader
import java.io.File
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

object OpenClawApiClient {
    private const val ENDPOINT = "https://home832.myds.me/chat"
    private const val API_KEY = "***REMOVED-API-KEY***"

    suspend fun requestDrift(message: String, imageFile: File?): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val connection = (URL(ENDPOINT).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 20_000
                readTimeout = 60_000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("x-api-key", API_KEY)
            }

            val requestBody = buildRequestBody(message, imageFile)
            OutputStreamWriter(connection.outputStream).use { writer ->
                writer.write(requestBody)
            }

            val status = connection.responseCode
            val responseBody = (if (status in 200..299) connection.inputStream else connection.errorStream)
                ?.bufferedReader()
                ?.use(BufferedReader::readText)
                .orEmpty()

            if (status !in 200..299) {
                error("OpenClaw HTTP $status: $responseBody")
            }

            extractBestText(responseBody)
        }
    }

    private fun buildRequestBody(message: String, imageFile: File?): String {
        val escapedMessage = escapeJson(message)
        val imagePart = if (imageFile != null && imageFile.exists()) {
            val base64 = Base64.encodeToString(imageFile.readBytes(), Base64.NO_WRAP)
            ",\"imageFile\":\"${escapeJson(base64)}\""
        } else {
            ""
        }
        return "{\"message\":\"$escapedMessage\"$imagePart}"
    }

    private fun extractBestText(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return raw

        val parsed = runCatching { Json.parseToJsonElement(trimmed) }.getOrNull() ?: return raw

        val candidate = findFirstString(parsed, preferredKeys = listOf("response", "content", "message", "answer", "text"))
        return candidate?.trim().takeUnless { it.isNullOrEmpty() } ?: raw
    }

    private fun findFirstString(element: JsonElement, preferredKeys: List<String>): String? {
        when (element) {
            is JsonPrimitive -> return element.contentOrNull
            is JsonArray -> {
                element.forEach { item ->
                    val value = findFirstString(item, preferredKeys)
                    if (!value.isNullOrBlank()) return value
                }
            }

            is JsonObject -> {
                preferredKeys.forEach { key ->
                    val value = element[key]?.let { findFirstString(it, preferredKeys) }
                    if (!value.isNullOrBlank()) return value
                }
                element.values.forEach { value ->
                    val nested = findFirstString(value, preferredKeys)
                    if (!nested.isNullOrBlank()) return nested
                }
            }
        }
        return null
    }

    private fun escapeJson(input: String): String {
        return input
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("\n", "\\n")
            .replace("\r", "\\r")
    }

}