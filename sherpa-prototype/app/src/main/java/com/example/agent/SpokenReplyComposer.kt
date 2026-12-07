package com.example.agent

import com.example.core.security.SensitiveDataRedactor

/**
 * Pure-Kotlin selection of the text that may be spoken by TTS.
 * This class deliberately has no Android, coroutine, network, or persistence dependency.
 */
data class SpokenReply(
    val full: String,
    val spoken: String
)

object SpokenReplyComposer {
    const val SENSITIVE_SCREEN_ONLY_REPLY = "Sir, zaroori detail screen par dikha di hai."

    /**
     * Keeps [fullAnswer] byte-for-byte unchanged in [SpokenReply.full].
     * [spokenCandidate] is plain spoken text, not a JSON response envelope.
     */
    fun compose(
        fullAnswer: String,
        userRequest: String,
        spokenCandidate: String? = null
    ): SpokenReply {
        if (SensitiveDataRedactor.containsSensitiveData(fullAnswer) ||
            spokenCandidate?.let(SensitiveDataRedactor::containsSensitiveData) == true
        ) {
            return SpokenReply(fullAnswer, SENSITIVE_SCREEN_ONLY_REPLY)
        }

        val maxSentences = sentenceBudget(userRequest)
        val candidate = spokenCandidate
            ?.takeIf { it.isNotBlank() && !looksLikeJson(it) }
            ?.let(::cleanCandidate)
            ?.takeIf { it.isNotBlank() && !looksLikeJson(it) }

        val source = candidate ?: fullAnswer.takeUnless(::looksLikeJson).orEmpty()
        val sourceSentences = splitSentences(source)
        val fullSentences = splitSentences(fullAnswer)

        // If the full answer explicitly marks a memory as uncertain, do not accept a
        // candidate that removes that uncertainty and turns it into a confident claim.
        val hasUncertaintyInFull = fullSentences.any(::containsUncertaintyMarker)
        val candidateDropsUncertainty = candidate != null && hasUncertaintyInFull &&
            !sourceSentences.any(::containsUncertaintyMarker)

        val selected = when {
            looksLikeJson(fullAnswer) -> emptyList()
            candidateDropsUncertainty || sourceSentences.isEmpty() -> selectSentences(fullSentences, maxSentences)
            else -> selectSentences(sourceSentences, maxSentences)
        }

        // Preserve critical source sentences verbatim. They may make the spoken reply
        // longer than the normal sentence budget; safety/transaction details win.
        val critical = if (looksLikeJson(fullAnswer)) emptyList()
            else fullSentences.filter(::isCriticalSentence)
        val resultSentences = selected.toMutableList()
        critical.forEach { criticalSentence ->
            if (resultSentences.none { normalizeForComparison(it) == normalizeForComparison(criticalSentence) }) {
                resultSentences += criticalSentence
            }
        }

        val spoken = resultSentences.joinToString(" ").trim()
        return SpokenReply(
            full = fullAnswer,
            spoken = spoken.ifBlank { "Sir, jawab screen par dikha diya hai." }
        )
    }

    private fun sentenceBudget(request: String): Int {
        val normalized = request.lowercase()
        val questionCount = normalized.count { it == '?' || it == '।' }
        val complexityMarkers = listOf(
            "compare", "difference", "pros and cons", "step by step", "explain why",
            "analyze", "analyse", "multiple", "several", "detail mein", "vistaar",
            "samjhao", "tulna", "फर्क", "तुलना", "कदम", "विश्लेषण", "विस्तार"
        )
        val conjunctionCount = Regex("\\b(and|or|also|aur|ya| तथा | एवं )\\b", RegexOption.IGNORE_CASE)
            .findAll(" $normalized ").count()

        return when {
            questionCount > 1 || complexityMarkers.any(normalized::contains) ||
                request.length > 220 || conjunctionCount >= 2 -> 4
            request.length > 90 || conjunctionCount == 1 -> 2
            else -> 1
        }
    }

    private fun splitSentences(text: String): List<String> =
        text.replace('\r', '\n')
            .split(Regex("(?<=[.!?।])\\\\s+|\\\\n+"))
            .map(String::trim)
            .filter(String::isNotBlank)

    private fun selectSentences(sentences: List<String>, maxSentences: Int): List<String> {
        if (sentences.isEmpty()) return emptyList()
        val selected = linkedSetOf<String>()
        selected += sentences.first()
        sentences.filter(::isCriticalSentence).forEach(selected::add)
        sentences.forEach { sentence ->
            if (selected.size < maxSentences) selected += sentence
        }
        return selected.toList()
    }

    private fun isCriticalSentence(sentence: String): Boolean {
        val value = sentence.lowercase()
        val warning = listOf(
            "warning", "caution", "danger", "risk", "cannot be undone", "irreversible",
            "do not", "don't", "never", "alert", "चेतावनी", "सावधान", "खतरा", "जोखिम",
            "नहीं करना", "मत करना"
        ).any(value::contains)
        val moneyOrNumber = Regex("(?:₹|rs\\.?\\s*|inr\\s*)\\s*\\d|\\b\\d+(?:[.,:]\\d+)*(?:%|\\s*(?:rupees?|rs|inr|am|pm))?\\b", RegexOption.IGNORE_CASE)
            .containsMatchIn(sentence)
        val dateOrTime = Regex("\\b(?:\\d{1,2}[/-]\\d{1,2}(?:[/-]\\d{2,4})?|\\d{1,2}:\\d{2}|\\d{1,2}\\s*(?:am|pm)|today|tomorrow|monday|tuesday|wednesday|thursday|friday|saturday|sunday|january|february|march|april|may|june|july|august|september|october|november|december)\\b", RegexOption.IGNORE_CASE)
            .containsMatchIn(sentence)
        val recipient = Regex("\\b(?:recipient|to\\s+[A-Z][\\p{L}.-]+|send\\s+.+\\s+to|\\p{L}+\\s+ko)\\b", RegexOption.IGNORE_CASE)
            .containsMatchIn(sentence)
        val confirmation = listOf(
            "confirm", "confirmation", "are you sure", "shall i proceed", "approve",
            "pakka kar", "confirm kar", "manzoori", "पुष्टि", "क्या मैं", "पक्का"
        ).any(value::contains)
        return warning || moneyOrNumber || dateOrTime || recipient || confirmation
    }

    private fun containsUncertaintyMarker(sentence: String): Boolean {
        val value = sentence.lowercase()
        return listOf(
            "maybe", "might", "may be", "possibly", "perhaps", "not sure", "uncertain",
            "i think", "i'm not certain", "i am not certain", "could be", "unconfirmed",
            "not confirmed", "not verified", "not yet verified", "unclear",
            "shayad", "ho sakta", "lagta hai", "pakka nahi", "yaqeen nahi", "pata nahi",
            "confirm nahi hua", "abhi pakka nahi", "संभव है", "शायद", "लगता है",
            "पक्का नहीं", "निश्चित नहीं", "पुष्टि नहीं", "पुष्टि नहीं हुई"
        ).any(value::contains)
    }

    private fun looksLikeJson(text: String): Boolean {
        val value = text.trim()
        if (value.isEmpty()) return false
        return value.startsWith('{') || value.startsWith('[') ||
            Regex("^\\s*\"(?:full|spoken)\"\\s*:", RegexOption.IGNORE_CASE).containsMatchIn(value)
    }

    private fun cleanCandidate(text: String): String = text
        .replace(Regex("```[\\s\\S]*?```"), " ")
        .replace(Regex("https?://\\S+", RegexOption.IGNORE_CASE), " ")
        .replace(Regex("[`*_#>]"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()

    private fun normalizeForComparison(text: String): String =
        text.lowercase().replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()
}
