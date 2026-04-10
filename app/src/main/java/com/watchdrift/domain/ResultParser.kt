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
    // Regex patterns that handle emoji prefixes, parentheses, backticks, asterisks
    // Watch time: accept backticks and asterisks around values
    private val watchRegex = Regex(
        "(?:Čas na hodinkách|Cas na hodinkach|Watch time|čas na hodinách)\\s*[:\\-=]+\\s*[`*]*\\s*([0-2]?\\d:[0-5]\\d:[0-5]\\d)\\s*[`*]*",
        RegexOption.IGNORE_CASE
    )
    
    // Reference time (often with "(foto)" or similar annotation)
    private val refRegex = Regex(
        "(?:Přesný čas|Presny cas|Precise time|přesný čas|exact time)\\s*(?:\\([^)]*\\))?\\s*[:\\-=]+\\s*[`*]*\\s*([0-2]?\\d:[0-5]\\d:[0-5]\\d)\\s*[`*]*",
        RegexOption.IGNORE_CASE
    )
    
    // Delta: capture sign and number, handle backticks and asterisks
    private val deltaRegex = Regex(
        "(?:Odchylka|Drift|odchylka|deviation)\\s*[:\\-=]+\\s*[`*]*\\s*([+\\−\\-–—]?\\d+)\\s*[`*]*\\s*(?:sekund|sec|s)?",
        RegexOption.IGNORE_CASE
    )

    fun parse(raw: String): DriftResult? {
        val watch = watchRegex.find(raw)?.groupValues?.getOrNull(1) ?: return null
        val reference = refRegex.find(raw)?.groupValues?.getOrNull(1) ?: return null
        val deltaStr = deltaRegex.find(raw)?.groupValues?.getOrNull(1) ?: return null
        
        // Convert various minus signs to standard minus for toIntOrNull
        val normalizedDelta = deltaStr.replace(Regex("[\\−–—]"), "-")
        val delta = normalizedDelta.toIntOrNull() ?: return null
        
        // Detect direction from keywords anywhere in the text
        val direction = when {
            raw.contains("předbíhá", ignoreCase = true) || raw.contains("predbiha", ignoreCase = true) || 
            raw.contains("ahead", ignoreCase = true) || raw.contains("fast", ignoreCase = true) -> "Napřed"
            raw.contains("zpožďuje", ignoreCase = true) || raw.contains("zpozduje", ignoreCase = true) ||
            raw.contains("behind", ignoreCase = true) || raw.contains("slow", ignoreCase = true) -> "Pozadu"
            delta > 0 -> "Napřed"
            delta < 0 -> "Pozadu"
            else -> "Přesně"
        }
        return DriftResult(watch, reference, delta, direction)
    }
}
