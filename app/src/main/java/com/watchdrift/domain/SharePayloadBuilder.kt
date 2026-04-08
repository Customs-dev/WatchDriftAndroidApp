package com.watchdrift.domain

object SharePayloadBuilder {
    fun buildWhatsAppPrompt(metadata: CaptureMetadata): String {
        return buildString {
            appendLine("Zmer odchylku.")
            appendLine("Cas foceni (primarni zdroj): ${metadata.createdAtIsoUtc}")
            appendLine("Casove pasmo zarizeni: ${metadata.timezoneId}")
            appendLine("Timestamp v ms: ${metadata.createdAtEpochMillis}")
            appendLine("Poznamka: WhatsApp stripuje EXIF, ber tento cas jako zdroj pravdy.")
        }.trim()
    }
}
