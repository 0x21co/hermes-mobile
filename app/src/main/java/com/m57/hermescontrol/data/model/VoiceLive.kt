package com.m57.hermescontrol.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * `GET /api/audio/voice-live/status` (hermes_cli/web_routers/audio.py): which voice chat mode the
 * profile selected and every live engine's readiness. Non-secret: no key ever rides on it.
 */
@Serializable
data class VoiceLiveStatus(
    val ok: Boolean = false,
    val selected: String? = null,
    val mode: String? = null,
    val available: Boolean = false,
    val reason: String? = null,
    val model: String? = null,
    val voice: String? = null,
    val greeting: Boolean = false,
    val engines: Map<String, VoiceLiveEngineStatus> = emptyMap(),
) {
    /** Gemini Live's own row; a server without the engine table reports nothing for it. */
    val gemini: VoiceLiveEngineStatus? get() = engines[GEMINI_LIVE_ENGINE]
}

@Serializable
data class VoiceLiveEngineStatus(
    val available: Boolean = false,
    val reason: String? = null,
    val model: String? = null,
    val voice: String? = null,
)

/** `GET /api/audio/voice-live/gemini/models`: conversational Live models plus the server default. */
@Serializable
data class GeminiLiveModels(
    val ok: Boolean = false,
    val available: Boolean = false,
    val models: List<GeminiLiveModel> = emptyList(),
    val default: String? = null,
)

@Serializable
data class GeminiLiveModel(
    val id: String,
    val label: String? = null,
    val description: String? = null,
    val conversational: Boolean = true,
)

/**
 * `POST /api/audio/voice-live/session` for Gemini Live. Persona, voice, VAD and the delegation
 * tools are locked into the token server-side; the client only picks model/voice and resumes.
 * [engine] has no default so it is always encoded (the client Json omits defaults).
 */
@Serializable
data class VoiceLiveSessionRequest(
    val engine: String,
    val model: String? = null,
    val voice: String? = null,
    @SerialName("resume_handle") val resumeHandle: String? = null,
    val history: List<VoiceLiveHistoryTurn>? = null,
    @SerialName("no_search") val noSearch: Boolean? = null,
)

/** One prior text turn (`{"type":"message","role":..,"content":[{"type":..,"text":..}]}`). */
@Serializable
data class VoiceLiveHistoryTurn(
    val type: String,
    val role: String,
    val content: List<VoiceLiveHistoryPart>,
) {
    companion object {
        fun of(
            role: String,
            text: String,
        ) = VoiceLiveHistoryTurn(
            type = "message",
            role = role,
            content =
                listOf(
                    VoiceLiveHistoryPart(
                        type = if (role == "assistant") "output_text" else "input_text",
                        text = text,
                    ),
                ),
        )
    }
}

@Serializable
data class VoiceLiveHistoryPart(
    val type: String,
    val text: String,
)

@Serializable
data class VoiceLiveSessionResponse(
    val ok: Boolean = false,
    val token: String? = null,
    @SerialName("ws_url") val wsUrl: String? = null,
    val model: String? = null,
    val voice: String? = null,
    @SerialName("expires_at") val expiresAt: String? = null,
    val resumed: Boolean = false,
    val greeting: String? = null,
)

const val GEMINI_LIVE_ENGINE = "gemini-live"

/** Why a voice-live session could not be minted, from the dashboard's HTTP error. */
sealed interface VoiceLiveSessionError {
    /** 503: the server has no Gemini key for this profile. Keys are never entered in the app. */
    data object NoServerKey : VoiceLiveSessionError

    /** 502 `{kind:"api_key_rejected"}`: Google refused the server's key. */
    data class KeyRejected(
        val message: String?,
    ) : VoiceLiveSessionError

    data class Failed(
        val code: Int,
        val message: String?,
    ) : VoiceLiveSessionError

    companion object {
        private val lenient = Json { ignoreUnknownKeys = true }

        /** Maps a failed response; [body] is the raw error body (FastAPI `{"detail": ...}`). */
        fun from(
            code: Int,
            body: String?,
        ): VoiceLiveSessionError {
            val detail =
                runCatching { lenient.parseToJsonElement(body.orEmpty()).jsonObject["detail"] }.getOrNull()
            val structured = detail as? JsonObject
            val message =
                structured?.get("message")?.primitiveOrNull()
                    ?: (detail as? JsonPrimitive)?.contentOrNull
            return when {
                code == 503 -> NoServerKey
                structured?.get("kind")?.primitiveOrNull() == "api_key_rejected" -> KeyRejected(message)
                else -> Failed(code, message)
            }
        }

        private fun JsonElement.primitiveOrNull(): String? = runCatching { jsonPrimitive.contentOrNull }.getOrNull()
    }
}
