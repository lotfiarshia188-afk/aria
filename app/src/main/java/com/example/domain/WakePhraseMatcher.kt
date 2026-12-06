package com.example.domain

data class WakeDetectionResult(
    val detected: Boolean,
    val trailingCommand: String
)

object WakePhraseMatcher {

    private val wakePatterns = listOf(
        "سلام آریا",
        "سلام اریا",
        "سلام علیکم آریا",
        "سلام علیکم اریا",
        "درود آریا",
        "هی آریا",
        "آریا جان",
        "salam aria",
        "salam arya",
        "hi aria",
        "hello aria",
        "hey aria"
    )

    private val normalizedPatterns: List<String> by lazy {
        wakePatterns.map { normalizeText(it) }
    }

    fun normalizeText(input: String): String {
        return input
            .lowercase()
            .replace('ي', 'ی')
            .replace('ك', 'ک')
            .replace('ة', 'ه')
            .replace('أ', 'ا')
            .replace('إ', 'ا')
            .replace('آ', 'ا')
            .replace("\u200c", " ")
            .replace(Regex("[\\u064B-\\u065F\\u0670]"), "")
            .replace(Regex("[،؟!.,:;\"'«»]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    fun match(rawTranscript: String): WakeDetectionResult {
        val trimmed = rawTranscript.trim()
        if (trimmed.isEmpty()) return WakeDetectionResult(detected = false, trailingCommand = "")

        val normalized = normalizeText(trimmed)
        for (pattern in normalizedPatterns) {
            val idx = normalized.indexOf(pattern)
            if (idx >= 0) {
                val after = normalized.substring(idx + pattern.length).trim()
                return WakeDetectionResult(
                    detected = true,
                    trailingCommand = after
                )
            }
        }
        return WakeDetectionResult(detected = false, trailingCommand = "")
    }
}
