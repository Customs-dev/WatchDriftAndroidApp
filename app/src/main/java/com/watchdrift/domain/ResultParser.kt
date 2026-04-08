package com.watchdrift.domain

data class DriftResult(
    val watchTime: String,
    val referenceTime: String,
    val deltaSeconds: Int,
    val direction: String
) {
    fun toDisplay(): String {
        return "Hodinky: $watchTime | Referenční čas: $referenceTime | Odchylka: ${if (deltaSeconds > 0) "+" else ""}$deltaSeconds s | $direction"
    }
}

object ResultParser {
    private val watchRegex = Regex("(?:Čas na hodinkách|Cas na hodinkach):\\s*([0-2]\\d:[0-5]\\d:[0-5]\\d)", RegexOption.IGNORE_CASE)
    private val refRegex = Regex("(?:Přesný čas|Presny cas):\\s*([0-2]\\d:[0-5]\\d:[0-5]\\d)", RegexOption.IGNORE_CASE)
    private val deltaRegex = Regex("Odchylka:\\s*([+-]?\\d+)\\s*sekund", RegexOption.IGNORE_CASE)

    fun parse(raw: String): DriftResult? {
        val watch = watchRegex.find(raw)?.groupValues?.getOrNull(1) ?: return null
        val reference = refRegex.find(raw)?.groupValues?.getOrNull(1) ?: return null
        val delta = deltaRegex.find(raw)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: return null
        val direction = when {
            raw.contains("předbíhá", ignoreCase = true) || raw.contains("predbiha", ignoreCase = true) -> "Napřed"
            raw.contains("zpožďuje", ignoreCase = true) || raw.contains("zpozduje", ignoreCase = true) -> "Pozadu"
            delta > 0 -> "Napřed"
            delta < 0 -> "Pozadu"
            else -> "Přesně"
        }
        return DriftResult(watch, reference, delta, direction)
    }
}
