package com.example.agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpokenReplyComposerTest {

    @Test
    fun `normal simple answer is spoken in one short sentence`() {
        val full = "The capital of France is Paris. Paris is also its largest city."
        val result = SpokenReplyComposer.compose(
            fullAnswer = full,
            userRequest = "What is the capital of France?",
            spokenCandidate = "The capital of France is Paris. Paris is also its largest city."
        )

        assertEquals(full, result.full)
        assertEquals("The capital of France is Paris.", result.spoken)
    }

    @Test
    fun `detailed answer preserves full text exactly while spoken reply stays concise`() {
        val full = "First, review the complete syllabus and mark every topic. Next, make a weekly plan with realistic daily study blocks. Then solve practice questions and note repeated mistakes. Finally, revise every Sunday and retest weak topics."
        val result = SpokenReplyComposer.compose(
            fullAnswer = full,
            userRequest = "Explain step by step how I should prepare and revise for the exam.",
            spokenCandidate = "Review the syllabus. Revise weak topics every Sunday."
        )

        assertEquals(full, result.full)
        assertTrue(result.spoken.length < full.length)
    }

    @Test
    fun `warning sentence from full answer is retained even when candidate omits it`() {
        val full = "The setup is simple. Warning: this operation cannot be undone. Continue only if you are sure."
        val result = SpokenReplyComposer.compose(
            fullAnswer = full,
            userRequest = "How does this work?",
            spokenCandidate = "The setup is simple."
        )

        assertTrue(result.spoken.contains("Warning: this operation cannot be undone."))
    }

    @Test
    fun `amount date recipient and confirmation are retained verbatim`() {
        val full = "Transfer ₹5,000 on 12 December 2026 at 10:30 AM to Rahul. Please confirm before proceeding."
        val result = SpokenReplyComposer.compose(
            fullAnswer = full,
            userRequest = "Please handle this transfer.",
            spokenCandidate = "The transfer details are ready."
        )

        assertTrue(result.spoken.contains("₹5,000"))
        assertTrue(result.spoken.contains("12 December 2026"))
        assertTrue(result.spoken.contains("to Rahul"))
        assertTrue(result.spoken.contains("Please confirm before proceeding."))
    }

    @Test
    fun `sensitive content suppresses spoken details`() {
        val full = "Your account password is hunter2."
        val result = SpokenReplyComposer.compose(
            fullAnswer = full,
            userRequest = "What did I save?",
            spokenCandidate = "Your password is hunter2."
        )

        assertEquals(full, result.full)
        assertEquals(SpokenReplyComposer.SENSITIVE_SCREEN_ONLY_REPLY, result.spoken)
    }

    @Test
    fun `malformed JSON spoken candidate falls back locally and raw JSON is never spoken`() {
        val full = "The meeting starts at noon. Please join on time."
        val malformed = "{\"spoken\": \"The meeting starts at noon\""
        val result = SpokenReplyComposer.compose(
            fullAnswer = full,
            userRequest = "When is the meeting?",
            spokenCandidate = malformed
        )

        assertEquals(full, result.full)
        assertFalse(result.spoken.contains("{\"spoken\""))
        assertTrue(result.spoken.contains("The meeting starts at noon."))

        val blankCandidate = SpokenReplyComposer.compose(
            fullAnswer = full,
            userRequest = "When is the meeting?",
            spokenCandidate = "   "
        )
        assertTrue(blankCandidate.spoken.contains("The meeting starts at noon."))

        val rawJsonFull = "{\"full\":\"The meeting is at noon.\",\"spoken\":\"At noon.\"}"
        val rawJsonResult = SpokenReplyComposer.compose(
            fullAnswer = rawJsonFull,
            userRequest = "When is the meeting?"
        )
        assertFalse(rawJsonResult.spoken.startsWith("{"))
    }

    @Test
    fun `uncertain memory is not converted into a confirmed fact`() {
        val full = "I am not certain, but your exam may be on Monday."
        val result = SpokenReplyComposer.compose(
            fullAnswer = full,
            userRequest = "When is my exam?",
            spokenCandidate = "Your exam is on Monday."
        )

        assertTrue(result.spoken.contains("not certain"))
        assertTrue(result.spoken.contains("may be"))
        assertFalse(result.spoken.contains("Your exam is on Monday."))
    }
}
