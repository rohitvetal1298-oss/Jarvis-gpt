package com.example.data.local

/**
 * Decides when older conversation turns may be rolled into a summary.
 *
 * The newest messages remain verbatim. Private mode and low-quota sessions
 * never trigger background summarization.
 */
object RollingSummaryPolicy {
    const val VERBATIM_RECENT_MESSAGES: Int = 8
    const val MIN_UNSUMMARIZED_MESSAGES: Int = 13
    const val MIN_TURNS_BETWEEN_SUMMARIES: Int = 30

    fun shouldSummarizeOlderTurns(
        unsummarizedMessageCount: Int,
        turnsSinceLastSummary: Int,
        lastSummarizedMessageId: Long,
        privateModeEnabled: Boolean,
        isQuotaLow: Boolean,
        lastSummaryAt: Long = 0L
    ): Boolean {
        if (privateModeEnabled || isQuotaLow) return false
        if (unsummarizedMessageCount < MIN_UNSUMMARIZED_MESSAGES) return false
        if (turnsSinceLastSummary < MIN_TURNS_BETWEEN_SUMMARIES) return false
        return unsummarizedMessageCount > VERBATIM_RECENT_MESSAGES
    }
}
