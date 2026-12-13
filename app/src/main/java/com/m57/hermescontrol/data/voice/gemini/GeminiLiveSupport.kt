package com.m57.hermescontrol.data.voice.gemini

import android.content.Context
import com.m57.hermescontrol.data.model.GEMINI_LIVE_ENGINE
import com.m57.hermescontrol.data.model.VoiceLiveSessionError
import com.m57.hermescontrol.data.model.VoiceLiveSessionRequest
import com.m57.hermescontrol.data.remote.ApiClient
import com.m57.hermescontrol.data.remote.HermesApiService

/**
 * The call's local choices. No key lives here: the Gemini key stays on the Hermes server.
 * Blank model/voice means "the server's default".
 */
class GeminiLivePreferences(
    context: Context,
) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private val botPrefs = context.applicationContext.getSharedPreferences(BOT_PREFS, Context.MODE_PRIVATE)

    var model: String?
        get() = prefs.getString(KEY_MODEL, null)?.takeIf { it.isNotBlank() }
        set(value) = prefs.edit().putString(KEY_MODEL, value?.trim()).apply()

    var voice: String?
        get() = prefs.getString(KEY_VOICE, null)?.takeIf { it.isNotBlank() }
        set(value) = prefs.edit().putString(KEY_VOICE, value?.trim()).apply()

    /** A custom stop phrase; the defaults always apply too. */
    var stopPhrase: String?
        get() = prefs.getString(KEY_STOP_PHRASE, null)?.takeIf { it.isNotBlank() }
        set(value) = prefs.edit().putString(KEY_STOP_PHRASE, value?.trim()).apply()

    /**
     * The voice chosen for one bot (server profile name), else the global choice, else null for
     * the server default. Stored locally per bot.
     */
    fun voiceFor(botId: String?): String? =
        botId?.let { botPrefs.getString(it, null)?.takeIf { v -> v.isNotBlank() } } ?: voice

    /** The bot's own choice only (no global fallback). */
    fun botVoice(botId: String): String? = botPrefs.getString(botId, null)?.takeIf { it.isNotBlank() }

    /** Null clears the choice, so the bot goes back to the previous default. */
    fun setBotVoice(
        botId: String,
        voice: String?,
    ) {
        botPrefs.edit().apply { if (voice.isNullOrBlank()) remove(botId) else putString(botId, voice.trim()) }.apply()
    }

    fun stopPhrases(): List<String> = listOfNotNull(stopPhrase) + StopPhraseMatcher.DEFAULT_PHRASES

    private companion object {
        const val PREFS = "gemini_live"
        const val BOT_PREFS = "gemini_live_bot_voice"
        const val KEY_MODEL = "model"
        const val KEY_VOICE = "voice"
        const val KEY_STOP_PHRASE = "stop_phrase"
    }
}

/** Gemini's prebuilt Live voices (server: `GEMINI_LIVE_VOICES`); the server also accepts new names. */
val GEMINI_LIVE_VOICES =
    listOf(
        "Puck",
        "Kore",
        "Charon",
        "Fenrir",
        "Aoede",
        "Leda",
        "Orus",
        "Zephyr",
        "Callirrhoe",
        "Autonoe",
        "Enceladus",
        "Iapetus",
        "Umbriel",
        "Algieba",
        "Despina",
        "Erinome",
        "Algenib",
        "Rasalgethi",
        "Laomedeia",
        "Achernar",
        "Alnilam",
        "Schedar",
        "Gacrux",
        "Pulcherrima",
        "Achird",
        "Zubenelgenubi",
        "Vindemiatrix",
        "Sadachbia",
        "Sadaltager",
        "Sulafat",
    )

/** Mints through `POST /api/audio/voice-live/session` on the shared, authenticated client. */
class RestGeminiSessionMinter(
    private val api: () -> HermesApiService = { ApiClient.hermesApi },
) : GeminiSessionMinter {
    override suspend fun mint(request: GeminiMintRequest): GeminiMinted {
        val response =
            api().createVoiceLiveSession(
                VoiceLiveSessionRequest(
                    engine = GEMINI_LIVE_ENGINE,
                    model = request.model,
                    voice = request.voice,
                    resumeHandle = request.resumeHandle,
                    history = request.history,
                ),
            )
        if (!response.isSuccessful) {
            val body = runCatching { response.errorBody()?.string() }.getOrNull()
            throw GeminiMintException(VoiceLiveSessionError.from(response.code(), body))
        }
        val body = response.body()
        val token = body?.token
        val wsUrl = body?.wsUrl
        val model = body?.model
        if (token.isNullOrBlank() || wsUrl.isNullOrBlank() || model.isNullOrBlank()) {
            throw GeminiMintException(VoiceLiveSessionError.Failed(response.code(), "The server returned no session"))
        }
        return GeminiMinted(
            token = token,
            wsUrl = wsUrl,
            model = model,
            voice = body.voice.orEmpty(),
            resumed = body.resumed,
            greeting = body.greeting,
        )
    }
}

/** What the chat looks like to the call: is a turn running, and the newest assistant reply. */
data class VoiceTurnSnapshot(
    val busy: Boolean,
    val lastAssistantId: String?,
    val lastAssistantText: String?,
)

/**
 * Decides when a delegated Hermes turn has finished and what to read back. A result is relayed
 * once per delegation: when the chat went busy and then idle again with an assistant reply that
 * was not there when the request was made. A cancel (or a hang-up) drops the wait.
 */
class DelegationTracker {
    private var awaiting = false
    private var sawBusy = false
    private var baselineId: String? = null
    private var latest: VoiceTurnSnapshot? = null

    val isAwaiting: Boolean get() = awaiting

    fun onSubmitted() {
        awaiting = true
        sawBusy = latest?.busy == true
        baselineId = latest?.lastAssistantId
    }

    fun onCancelled() {
        awaiting = false
        sawBusy = false
    }

    /** Returns the reply to relay, or null. */
    fun onSnapshot(snapshot: VoiceTurnSnapshot): String? {
        latest = snapshot
        if (!awaiting) return null
        if (snapshot.busy) {
            sawBusy = true
            return null
        }
        val fresh = snapshot.lastAssistantId != null && snapshot.lastAssistantId != baselineId
        val text = snapshot.lastAssistantText?.trim()
        if (!sawBusy || !fresh || text.isNullOrEmpty()) return null
        awaiting = false
        sawBusy = false
        baselineId = snapshot.lastAssistantId
        return text
    }
}
