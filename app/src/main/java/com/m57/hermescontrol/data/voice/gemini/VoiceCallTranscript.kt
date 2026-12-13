package com.m57.hermescontrol.data.voice.gemini

import java.text.Normalizer
import java.util.Locale

enum class VoiceSpeaker { USER, ASSISTANT }

data class VoiceTranscriptLine(
    val speaker: VoiceSpeaker,
    val text: String,
)

/**
 * The call's running transcript. Gemini transcribes in fragments, so consecutive fragments of
 * one speaker join into one line. [context] is what a delegation sends as `voice_context`: the
 * newest lines that fit in [CONTEXT_MAX_CHARS], oldest first.
 */
class VoiceCallTranscript(
    private val maxLines: Int = 200,
) {
    private val lines = ArrayDeque<VoiceTranscriptLine>()

    val snapshot: List<VoiceTranscriptLine> get() = lines.toList()

    fun append(
        speaker: VoiceSpeaker,
        fragment: String,
    ) {
        if (fragment.isBlank() && lines.lastOrNull()?.speaker != speaker) return
        val last = lines.lastOrNull()
        if (last != null && last.speaker == speaker) {
            lines[lines.lastIndex] = last.copy(text = last.text + fragment)
        } else {
            lines.addLast(VoiceTranscriptLine(speaker, fragment.trimStart()))
            while (lines.size > maxLines) lines.removeFirst()
        }
    }

    fun context(maxChars: Int = CONTEXT_MAX_CHARS): String {
        val kept = ArrayDeque<String>()
        var chars = 0
        for (line in lines.reversed()) {
            val text = line.text.replace(WHITESPACE, " ").trim()
            if (text.isEmpty()) continue
            val rendered = "${if (line.speaker == VoiceSpeaker.USER) "User" else "You"}: $text"
            val cost = rendered.length + if (kept.isEmpty()) 0 else 1
            if (chars + cost > maxChars) {
                // The newest line alone is too long: keep its tail rather than send nothing.
                if (kept.isEmpty()) kept.addFirst(rendered.takeLast(maxChars))
                break
            }
            chars += cost
            kept.addFirst(rendered)
        }
        return kept.joinToString("\n")
    }

    companion object {
        /** The server keeps `voice_context[:6000]` (tui_gateway/methods_prompt.py). */
        const val CONTEXT_MAX_CHARS = 6_000
        private val WHITESPACE = Regex("""\s+""")
    }
}

/**
 * The chat note written when a call ends: start time, duration and the spoken lines. Null when
 * nobody said anything (an aborted call leaves no empty message).
 */
fun formatVoiceCallRecord(
    lines: List<VoiceTranscriptLine>,
    startedAtMs: Long,
    durationMs: Long,
): String? {
    val spoken =
        lines
            .map { it.speaker to it.text.replace(Regex("""\s+"""), " ").trim() }
            .filter { it.second.isNotEmpty() }
    if (spoken.isEmpty()) return null
    val seconds = (durationMs / 1000).coerceAtLeast(0)
    val duration = if (seconds >= 60) "${seconds / 60}m ${seconds % 60}s" else "${seconds}s"
    val started = java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.SHORT, java.text.DateFormat.SHORT)
    return buildString {
        append("Voice call · ").append(started.format(java.util.Date(startedAtMs))).append(" · ").append(duration)
        spoken.forEach { (speaker, text) ->
            append('\n').append(if (speaker == VoiceSpeaker.USER) "You: " else "Hermes: ").append(text)
        }
    }
}

/**
 * Collects one user utterance from `inputTranscription` fragments. The utterance ends when the
 * model starts answering, calls a tool, or after a quiet gap; only then is it judged as a whole.
 */
class UtteranceTracker {
    private val text = StringBuilder()

    val isEmpty: Boolean get() = text.isBlank()

    fun add(fragment: String) {
        text.append(fragment)
    }

    /** The finished utterance (possibly blank); the tracker starts the next one empty. */
    fun finish(): String {
        val done = text.toString()
        text.clear()
        return done
    }
}

/**
 * The local stop phrase: the call ends only when a WHOLE utterance equals one of the phrases,
 * ignoring case, accents, punctuation and surrounding words like "please". "Stop the timer"
 * is a request for Hermes, not a hang-up.
 */
class StopPhraseMatcher(
    phrases: Collection<String>,
) {
    private val normalized = phrases.map(::normalize).filter { it.isNotEmpty() }.toSet()

    fun matches(utterance: String): Boolean {
        val said = normalize(utterance)
        if (said.isEmpty()) return false
        if (said in normalized) return true
        val trimmed = said.split(' ').filterNot { it in COURTESY }.joinToString(" ")
        return trimmed.isNotEmpty() && trimmed in normalized
    }

    companion object {
        /** Defaults (en + de); the first one is shown as the hint. */
        val DEFAULT_PHRASES =
            listOf("hang up", "end call", "stop call", "goodbye", "auflegen", "anruf beenden", "tschüss")

        private val COURTESY = setOf("please", "bitte", "now", "jetzt", "ok", "okay")
        private val MARKS = Regex("""\p{M}+""")
        private val NON_WORD = Regex("""[^\p{L}\p{N}]+""")

        fun normalize(text: String): String =
            Normalizer
                .normalize(text, Normalizer.Form.NFD)
                .replace(MARKS, "")
                .lowercase(Locale.ROOT)
                .replace(NON_WORD, " ")
                .trim()
    }
}
