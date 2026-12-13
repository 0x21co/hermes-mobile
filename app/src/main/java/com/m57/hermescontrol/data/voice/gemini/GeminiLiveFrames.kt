package com.m57.hermescontrol.data.voice.gemini

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.util.Base64

/** Gemini Live audio formats (BidiGenerateContent): 16 kHz PCM16 in, 24 kHz PCM16 out. */
object GeminiLiveAudio {
    const val INPUT_SAMPLE_RATE = 16_000
    const val OUTPUT_SAMPLE_RATE = 24_000

    /** Samples per mic frame sent to Gemini (64 ms at 16 kHz). */
    const val MIC_FRAME_SAMPLES = 1_024
    const val MIC_FRAME_BYTES = MIC_FRAME_SAMPLES * 2
}

data class GeminiFunctionCall(
    val id: String?,
    val name: String,
    val args: JsonObject,
)

/** One thing a server frame said. A single frame may carry several (e.g. audio + transcript). */
sealed interface GeminiEvent {
    data object SetupComplete : GeminiEvent

    /** `serverContent.modelTurn` audio, already base64-decoded PCM16 at 24 kHz. */
    class Audio(
        val pcm: ByteArray,
    ) : GeminiEvent

    data class InputTranscript(
        val text: String,
    ) : GeminiEvent

    data class OutputTranscript(
        val text: String,
    ) : GeminiEvent

    /** The user talked over the model: queued playback must be dropped now. */
    data object Interrupted : GeminiEvent

    /** `serverContent.modelTurn` arrived: the model's turn is open (with or without audio). */
    data object ModelTurn : GeminiEvent

    data object TurnComplete : GeminiEvent

    data class ToolCalls(
        val calls: List<GeminiFunctionCall>,
    ) : GeminiEvent

    data class ToolCallCancellation(
        val ids: List<String>,
    ) : GeminiEvent

    /** The socket will close soon (~10 min lifetime): rotate onto a fresh token with the handle. */
    data class GoAway(
        val timeLeft: String?,
    ) : GeminiEvent

    /** A resumable `sessionResumptionUpdate` with its new handle (non-resumable ones are dropped). */
    data class ResumptionHandle(
        val handle: String,
    ) : GeminiEvent
}

/**
 * Parses Gemini Live server frames: `setupComplete`, `serverContent`, `toolCall`,
 * `toolCallCancellation`, `goAway` and `sessionResumptionUpdate`. Malformed or unknown frames
 * yield no events rather than throwing: a vendor frame must never take the call down.
 */
object GeminiFrameParser {
    private val json = Json { ignoreUnknownKeys = true }

    fun parse(text: String): List<GeminiEvent> {
        val frame = runCatching { json.parseToJsonElement(text) as? JsonObject }.getOrNull() ?: return emptyList()
        val events = mutableListOf<GeminiEvent>()
        if (frame.containsKey("setupComplete")) events += GeminiEvent.SetupComplete
        frame.obj("sessionResumptionUpdate")?.let { update ->
            val handle = update.string("newHandle")
            if (update.bool("resumable") == true && !handle.isNullOrBlank()) {
                events += GeminiEvent.ResumptionHandle(handle)
            }
        }
        frame.obj("goAway")?.let { events += GeminiEvent.GoAway(it.string("timeLeft")) }
        frame.obj("toolCallCancellation")?.let { cancel ->
            val ids = cancel.array("ids").mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
            if (ids.isNotEmpty()) events += GeminiEvent.ToolCallCancellation(ids)
        }
        frame.obj("toolCall")?.let { toolCall ->
            val calls =
                toolCall.array("functionCalls").mapNotNull { element ->
                    val call = element as? JsonObject ?: return@mapNotNull null
                    val name = call.string("name")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                    GeminiFunctionCall(call.string("id"), name, call.obj("args") ?: JsonObject(emptyMap()))
                }
            if (calls.isNotEmpty()) events += GeminiEvent.ToolCalls(calls)
        }
        frame.obj("serverContent")?.let { parseContent(it, events) }
        return events
    }

    private fun parseContent(
        content: JsonObject,
        events: MutableList<GeminiEvent>,
    ) {
        // Interrupted first: the flush must happen before any audio in the same frame is queued.
        if (content.bool("interrupted") == true) events += GeminiEvent.Interrupted
        content.obj("inputTranscription")?.string("text")?.takeIf { it.isNotEmpty() }?.let {
            events += GeminiEvent.InputTranscript(it)
        }
        content.obj("modelTurn")?.let { turn ->
            events += GeminiEvent.ModelTurn
            for (part in turn.array("parts")) {
                val inline = (part as? JsonObject)?.obj("inlineData") ?: continue
                val mime = inline.string("mimeType").orEmpty()
                val data = inline.string("data")
                if (!mime.startsWith("audio/pcm") || data.isNullOrEmpty()) continue
                val pcm = runCatching { Base64.getDecoder().decode(data) }.getOrNull() ?: continue
                if (pcm.isNotEmpty()) events += GeminiEvent.Audio(pcm)
            }
        }
        content.obj("outputTranscription")?.string("text")?.let { raw ->
            // Native-audio models leak a "<no speech>" token into captions on silent turns.
            val text = raw.replace(NO_SPEECH, "")
            if (text.isNotEmpty()) events += GeminiEvent.OutputTranscript(text)
        }
        if (content.bool("turnComplete") == true) events += GeminiEvent.TurnComplete
    }

    private val NO_SPEECH = Regex("""<no speech>(\{[^}]*\})?""", RegexOption.IGNORE_CASE)

    private fun JsonObject.obj(key: String): JsonObject? = this[key] as? JsonObject

    private fun JsonObject.array(key: String): JsonArray = this[key] as? JsonArray ?: JsonArray(emptyList())

    private fun JsonObject.string(key: String): String? = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content

    private fun JsonObject.bool(key: String): Boolean? = (this[key] as? JsonPrimitive)?.booleanOrNull
}

/** Client → Gemini frames. Every builder returns the exact JSON text to put on the socket. */
object GeminiClientFrames {
    /** The constrained endpoint takes only the model: everything else is locked into the token. */
    fun setup(model: String): String =
        buildJsonObject {
            putJsonObject("setup") { put("model", "models/${model.removePrefix("models/")}") }
        }.toString()

    fun audio(pcm16: ByteArray): String =
        buildJsonObject {
            putJsonObject("realtimeInput") {
                putJsonObject("audio") {
                    put("data", Base64.getEncoder().encodeToString(pcm16))
                    put("mimeType", "audio/pcm;rate=${GeminiLiveAudio.INPUT_SAMPLE_RATE}")
                }
            }
        }.toString()

    /** Muted: tells Gemini's VAD the stream paused so it does not wait for more audio. */
    fun audioStreamEnd(): String =
        buildJsonObject {
            putJsonObject("realtimeInput") { put("audioStreamEnd", true) }
        }.toString()

    /** Text that starts a model turn (the model answers it out loud). */
    fun realtimeText(text: String): String =
        buildJsonObject {
            putJsonObject("realtimeInput") { put("text", text) }
        }.toString()

    /**
     * Background context: a `clientContent` user turn with `turnComplete: false` is appended to
     * the conversation without asking for a reply.
     */
    fun contextText(text: String): String =
        buildJsonObject {
            putJsonObject("clientContent") {
                put("turnComplete", false)
                putJsonArray("turns") {
                    add(
                        buildJsonObject {
                            put("role", "user")
                            put("parts", buildJsonArray { add(buildJsonObject { put("text", text) }) })
                        },
                    )
                }
            }
        }.toString()

    fun toolResponse(
        id: String,
        name: String,
        response: JsonElement,
    ): String =
        buildJsonObject {
            putJsonObject("toolResponse") {
                putJsonArray("functionResponses") {
                    add(
                        buildJsonObject {
                            put("id", id)
                            put("name", name)
                            put("response", response)
                        },
                    )
                }
            }
        }.toString()
}

/** Vendor cap is ~500 tokens per context append; ~4 chars per token with headroom. */
const val GEMINI_APPEND_CHAR_LIMIT = 1_400

/**
 * Splits [text] into chunks of at most [limit] chars on sentence boundaries; a single sentence
 * longer than the limit is hard-split. Whitespace is collapsed. Mirrors the desktop's
 * `chunkForCommentary` so both clients feed Gemini the same shapes.
 */
fun chunkForGemini(
    text: String,
    limit: Int = GEMINI_APPEND_CHAR_LIMIT,
): List<String> {
    require(limit > 0)
    val clean = text.replace(WHITESPACE, " ").trim()
    if (clean.isEmpty()) return emptyList()
    if (clean.length <= limit) return listOf(clean)
    val chunks = mutableListOf<String>()
    var current = ""
    for (sentence in clean.split(SENTENCE_END)) {
        if (sentence.length > limit) {
            if (current.isNotEmpty()) {
                chunks += current
                current = ""
            }
            sentence.chunked(limit).forEach { chunks += it }
            continue
        }
        val candidate = if (current.isEmpty()) sentence else "$current $sentence"
        if (candidate.length > limit) {
            chunks += current
            current = sentence
        } else {
            current = candidate
        }
    }
    if (current.isNotEmpty()) chunks += current
    return chunks
}

private val WHITESPACE = Regex("""\s+""")
private val SENTENCE_END = Regex("""(?<=[.!?])\s+""")

private val VOICE_WHITESPACE = Regex("""\s+""")

/** Collapses whitespace and clips [text] for Gemini history/context. */
fun collapseForVoice(
    text: String,
    limit: Int = 1_200,
): String = text.replace(VOICE_WHITESPACE, " ").trim().take(limit)
