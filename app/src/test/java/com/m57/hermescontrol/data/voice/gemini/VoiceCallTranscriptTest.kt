package com.m57.hermescontrol.data.voice.gemini

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceCallTranscriptTest {
    private val stop = StopPhraseMatcher(listOf("Leg auf") + StopPhraseMatcher.DEFAULT_PHRASES)

    @Test
    fun stopPhraseMatchesOnlyTheWholeUtterance() {
        assertTrue(stop.matches("hang up"))
        assertTrue(stop.matches("  Hang up! "))
        assertFalse("a request that contains the phrase is not a hang-up", stop.matches("hang up the timer"))
        assertFalse(stop.matches("could you hang up the laundry reminder"))
        assertFalse(stop.matches("hang"))
        assertFalse(stop.matches(""))
    }

    @Test
    fun stopPhraseIgnoresCourtesyWordsCaseAndAccents() {
        assertTrue(stop.matches("Please, hang up."))
        assertTrue(stop.matches("leg auf bitte"))
        assertTrue(stop.matches("Tschuess".replace("ue", "ü")))
        assertTrue(stop.matches("TSCHÜSS"))
        assertFalse(stop.matches("please"))
    }

    @Test
    fun utteranceIsJudgedOnceComplete() {
        val tracker = UtteranceTracker()
        tracker.add("hang")
        assertFalse(stop.matches("hang"))
        tracker.add(" up the timer")
        assertFalse(stop.matches(tracker.finish()))
        assertTrue(tracker.isEmpty)
        tracker.add(" Hang")
        tracker.add(" up.")
        assertTrue(stop.matches(tracker.finish()))
    }

    @Test
    fun fragmentsOfOneSpeakerJoinIntoOneLine() {
        val transcript = VoiceCallTranscript()
        transcript.append(VoiceSpeaker.USER, " What is")
        transcript.append(VoiceSpeaker.USER, " the weather?")
        transcript.append(VoiceSpeaker.ASSISTANT, "Let me check.")
        assertEquals(
            listOf(
                VoiceTranscriptLine(VoiceSpeaker.USER, "What is the weather?"),
                VoiceTranscriptLine(VoiceSpeaker.ASSISTANT, "Let me check."),
            ),
            transcript.snapshot,
        )
        assertEquals("User: What is the weather?\nYou: Let me check.", transcript.context())
    }

    @Test
    fun contextKeepsNewestLinesWithinServerLimit() {
        val transcript = VoiceCallTranscript()
        repeat(100) {
            transcript.append(VoiceSpeaker.USER, "question $it " + "q".repeat(100))
            transcript.append(VoiceSpeaker.ASSISTANT, "answer $it " + "a".repeat(100))
        }
        val context = transcript.context()
        assertTrue(context.length <= VoiceCallTranscript.CONTEXT_MAX_CHARS)
        assertTrue("newest kept", context.endsWith("answer 99 " + "a".repeat(100)))
        assertFalse("oldest dropped", context.contains("question 0 "))
        assertTrue("whole lines only", context.lines().first().startsWith("User: ") || context.startsWith("You: "))
    }

    @Test
    fun oversizedSingleLineKeepsItsTail() {
        val transcript = VoiceCallTranscript()
        transcript.append(VoiceSpeaker.USER, "x".repeat(10_000) + " end")
        val context = transcript.context()
        assertEquals(VoiceCallTranscript.CONTEXT_MAX_CHARS, context.length)
        assertTrue(context.endsWith(" end"))
    }

    @Test
    fun trackerRelaysOnceWhenTheDelegatedTurnFinishes() {
        val tracker = DelegationTracker()
        assertNull(tracker.onSnapshot(VoiceTurnSnapshot(false, "a0", "old answer")))
        tracker.onSubmitted()
        assertNull("not finished before it started", tracker.onSnapshot(VoiceTurnSnapshot(false, "a0", "old answer")))
        assertNull(tracker.onSnapshot(VoiceTurnSnapshot(true, "a1", "partial")))
        assertEquals("final answer", tracker.onSnapshot(VoiceTurnSnapshot(false, "a1", "final answer")))
        assertFalse(tracker.isAwaiting)
        assertNull("relayed once", tracker.onSnapshot(VoiceTurnSnapshot(false, "a1", "final answer")))
    }

    @Test
    fun cancelledDelegationRelaysNothing() {
        val tracker = DelegationTracker()
        tracker.onSnapshot(VoiceTurnSnapshot(false, "a0", "old"))
        tracker.onSubmitted()
        tracker.onSnapshot(VoiceTurnSnapshot(true, "a1", "partial"))
        tracker.onCancelled()
        assertNull(tracker.onSnapshot(VoiceTurnSnapshot(false, "a1", "partial answer")))
    }

    @Test
    fun callWithoutSpeechLeavesNoChatMessages() {
        assertTrue(voiceCallChatMessages(emptyList(), 0L, 5_000L).isEmpty())
        val blank =
            listOf(
                VoiceTranscriptLine(VoiceSpeaker.USER, "  "),
                VoiceTranscriptLine(VoiceSpeaker.ASSISTANT, ""),
            )
        assertTrue(voiceCallChatMessages(blank, 0L, 5_000L).isEmpty())
    }

    @Test
    fun spokenLinesBecomeOrderedChatMessagesPerSpeaker() {
        val lines =
            listOf(
                VoiceTranscriptLine(VoiceSpeaker.USER, "what's  the weather"),
                VoiceTranscriptLine(VoiceSpeaker.ASSISTANT, "Sunny."),
            )
        val messages = voiceCallChatMessages(lines, 1_700_000_000_000L, 1_700_000_134_000L)
        assertEquals(listOf(VoiceSpeaker.USER, VoiceSpeaker.ASSISTANT), messages.map { it.speaker })
        assertEquals(listOf("what's the weather", "Sunny."), messages.map { it.text })
        // Ids sort in speaking order even past ten lines (stored messages tie on sort order).
        assertTrue(messages[0].id < messages[1].id)
    }
}
