package com.m57.hermescontrol.data.voice.gemini

import com.m57.hermescontrol.data.model.VoiceLiveHistoryTurn
import com.m57.hermescontrol.data.model.VoiceLiveSessionError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put

data class GeminiMintRequest(
    val model: String?,
    val voice: String?,
    val resumeHandle: String?,
    val history: List<VoiceLiveHistoryTurn>?,
)

data class GeminiMinted(
    val token: String,
    val wsUrl: String,
    val model: String,
    val voice: String,
    val resumed: Boolean,
    val greeting: String?,
)

/** Mints a fresh single-use token. Throws [GeminiMintException] when the server refuses. */
fun interface GeminiSessionMinter {
    suspend fun mint(request: GeminiMintRequest): GeminiMinted
}

class GeminiMintException(
    val error: VoiceLiveSessionError,
) : Exception(error.toString())

enum class GeminiPhase { IDLE, CONNECTING, LIVE, RECONNECTING, CLOSED }

enum class GeminiCloseReason { HANGUP, STOP_PHRASE, CONNECTION_LOST, FAILED }

sealed interface GeminiCallError {
    data class Mint(
        val error: VoiceLiveSessionError,
    ) : GeminiCallError

    data object SetupTimeout : GeminiCallError

    data class Closed(
        val code: Int,
        val reason: String,
        val quota: Boolean,
    ) : GeminiCallError

    data class Network(
        val message: String?,
    ) : GeminiCallError
}

/** What the voice asked Hermes to do (the server locks these three tools into the token). */
sealed interface GeminiDelegation {
    val callId: String

    data class Ask(
        override val callId: String,
        val request: String?,
    ) : GeminiDelegation

    data class Steer(
        override val callId: String,
        val message: String?,
    ) : GeminiDelegation

    data class Cancel(
        override val callId: String,
    ) : GeminiDelegation
}

interface GeminiLiveListener {
    fun onPhase(phase: GeminiPhase)

    fun onAudio(pcm: ByteArray)

    /** Drop queued playback now (barge-in, reconnect). */
    fun onInterrupted()

    fun onTranscript(
        speaker: VoiceSpeaker,
        fragment: String,
    )

    /** A whole user utterance ended (the model answered, called a tool, or a quiet gap). */
    fun onUserUtterance(text: String)

    fun onDelegation(delegation: GeminiDelegation)

    fun onClosed(
        reason: GeminiCloseReason,
        error: GeminiCallError?,
    )
}

/**
 * One Gemini Live call over the constrained WebSocket, from the first token to hang-up.
 *
 * All state is touched only from [scope], which must be confined to one thread; socket callbacks
 * hop onto it. [sendAudio] and [setMuted] are the exceptions and may be called from the mic
 * thread. Every (re)connect mints a NEW token: tokens are single-use. A `goAway` rotates once the
 * model's turn and its audio are done (or after [goAwayFallbackMs]), resuming with the latest
 * handle; a failed resume falls back to a fresh session seeded with the transcript.
 */
class GeminiLiveSession(
    private val scope: CoroutineScope,
    private val minter: GeminiSessionMinter,
    private val socketFactory: LiveSocketFactory,
    private val listener: GeminiLiveListener,
    private val model: String? = null,
    private val voice: String? = null,
    private val history: List<VoiceLiveHistoryTurn>? = null,
    private val isPlaying: () -> Boolean = { false },
    private val setupTimeoutMs: Long = SETUP_TIMEOUT_MS,
    private val goAwayFallbackMs: Long = GO_AWAY_FALLBACK_MS,
    private val utteranceGapMs: Long = UTTERANCE_GAP_MS,
) {
    @Volatile
    var phase: GeminiPhase = GeminiPhase.IDLE
        private set

    @Volatile
    private var socket: LiveSocket? = null

    @Volatile
    private var muted = false

    private var socketGen = 0
    private var activeGen = 0
    private var pending: PendingSocket? = null
    private var resumeHandle: String? = null
    private var currentModel: String? = model
    private var currentVoice: String? = voice
    private var greeted = false
    private var turnOpen = false
    private var reconnecting = false
    private var goAwayPending = false
    private var goAwayTimer: Job? = null
    private var utteranceTimer: Job? = null
    private var noticeTimer: Job? = null
    private var delegationCounter = 0
    private val cancelledCalls = mutableSetOf<String>()
    private val pendingNotices = ArrayDeque<String>()
    private val utterance = UtteranceTracker()
    val transcript = VoiceCallTranscript()

    /** Total mints this call made (first connect + rotations); exposed for diagnostics/tests. */
    var mintCount = 0
        private set

    private class PendingSocket(
        val gen: Int,
        val model: String,
        val ready: CompletableDeferred<Unit>,
    )

    fun start() {
        check(phase == GeminiPhase.IDLE) { "Gemini Live session already started" }
        setPhase(GeminiPhase.CONNECTING)
        scope.launch {
            try {
                connectSession(resume = null, seed = history)
                if (phase == GeminiPhase.CLOSED) return@launch
                setPhase(GeminiPhase.LIVE)
                scheduleNotices(0)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                finish(GeminiCloseReason.FAILED, e.toCallError())
            }
        }
    }

    /** Mic thread: one 16 kHz PCM16 frame. Dropped unless the call is live and unmuted. */
    fun sendAudio(pcm: ByteArray) {
        if (muted || phase != GeminiPhase.LIVE) return
        socket?.send(GeminiClientFrames.audio(pcm))
    }

    fun setMuted(value: Boolean) {
        muted = value
        if (value) socket?.send(GeminiClientFrames.audioStreamEnd())
    }

    /** Asks the voice to say [text] (one short realtime text turn). Used for voice samples. */
    fun say(text: String) {
        scope.launch { if (phase == GeminiPhase.LIVE) socket?.send(GeminiClientFrames.realtimeText(text)) }
    }

    /** Hang up: the call ends here; a Hermes turn it started keeps running in the chat. */
    fun hangUp(reason: GeminiCloseReason = GeminiCloseReason.HANGUP) {
        scope.launch { finish(reason, null) }
    }

    /**
     * Feeds a Hermes result back: chunks of at most [GEMINI_APPEND_CHAR_LIMIT] chars as
     * `clientContent` with `turnComplete: false`, then one short instruction to say it. Sent at
     * a quiet moment (the model's turn and audio are done) so it never talks over the model.
     */
    fun relayResult(text: String) {
        scope.launch {
            val chunks = chunkForGemini(text, GEMINI_APPEND_CHAR_LIMIT - RESULT_PREFIX.length)
            if (chunks.isEmpty()) return@launch
            chunks.forEach { pendingNotices.addLast(GeminiClientFrames.contextText(RESULT_PREFIX + it)) }
            pendingNotices.addLast(GeminiClientFrames.realtimeText(RESULT_INSTRUCTION))
            scheduleNotices(0)
        }
    }

    /** The player drained: a deferred rotation or queued notice may go now. */
    fun onPlaybackIdle() {
        scope.launch {
            if (goAwayPending && !turnOpen) rotateForGoAway() else scheduleNotices(0)
        }
    }

    private fun setPhase(value: GeminiPhase) {
        if (phase == value) return
        phase = value
        listener.onPhase(value)
    }

    private suspend fun connectSession(
        resume: String?,
        seed: List<VoiceLiveHistoryTurn>?,
    ) {
        mintCount++
        val minted =
            minter.mint(
                GeminiMintRequest(
                    model = currentModel,
                    voice = currentVoice,
                    resumeHandle = resume,
                    history = if (resume == null) seed?.takeIf { it.isNotEmpty() } else null,
                ),
            )
        if (phase == GeminiPhase.CLOSED) return
        currentModel = minted.model
        currentVoice = minted.voice
        val url =
            OkHttpLiveSocketFactory.socketUrl(minted.wsUrl, minted.token)
                ?: throw GeminiMintException(VoiceLiveSessionError.Failed(0, "Unexpected Gemini socket URL"))
        val gen = ++socketGen
        val ready = CompletableDeferred<Unit>()
        pending = PendingSocket(gen, minted.model, ready)
        val opened = socketFactory.open(url, SocketListener(gen))
        openedSockets[gen] = opened
        try {
            withTimeout(setupTimeoutMs) { ready.await() }
        } catch (e: TimeoutCancellationException) {
            opened.close(1000, "setup timeout")
            throw SetupTimeout()
        } catch (e: Exception) {
            opened.close(1000, "setup failed")
            throw e
        } finally {
            openedSockets.remove(gen)
            if (pending?.gen == gen) pending = null
        }
        if (phase == GeminiPhase.CLOSED) {
            opened.close(1000, "closed")
            return
        }
        val old = socket
        socket = opened
        activeGen = gen
        turnOpen = false
        old?.close(1000, "replaced")
        val greeting = minted.greeting?.trim().orEmpty()
        if (greeting.isNotEmpty() && !greeted) {
            greeted = true
            pendingNotices.addFirst(
                GeminiClientFrames.realtimeText(
                    "[System] The call just connected. Greet the user now with one short line in your own " +
                        "words, like \"$greeting\", then listen.",
                ),
            )
        }
    }

    private inner class SocketListener(
        private val gen: Int,
    ) : LiveSocketListener {
        override fun onOpen() {
            scope.launch {
                val waiting = pending?.takeIf { it.gen == gen } ?: return@launch
                socketFor(gen)?.send(GeminiClientFrames.setup(waiting.model))
            }
        }

        override fun onText(text: String) {
            scope.launch { handleText(gen, text) }
        }

        override fun onClosed(
            code: Int,
            reason: String,
        ) {
            scope.launch { handleClose(gen, GeminiCallError.Closed(code, reason, isQuota(reason)), code) }
        }

        override fun onFailure(error: Throwable) {
            scope.launch { handleClose(gen, GeminiCallError.Network(error.message), null) }
        }
    }

    // The socket a pending handshake writes its setup to: the factory returned it before onOpen ran.
    private val openedSockets = mutableMapOf<Int, LiveSocket>()

    private fun socketFor(gen: Int): LiveSocket? = openedSockets[gen] ?: socket.takeIf { gen == activeGen }

    private fun handleText(
        gen: Int,
        text: String,
    ) {
        val events = GeminiFrameParser.parse(text)
        val waiting = pending?.takeIf { it.gen == gen }
        if (waiting != null && !waiting.ready.isCompleted) {
            if (events.none { it == GeminiEvent.SetupComplete }) return
            waiting.ready.complete(Unit)
            return
        }
        if (gen != activeGen || phase == GeminiPhase.CLOSED) return
        events.forEach(::handleEvent)
    }

    private fun handleClose(
        gen: Int,
        error: GeminiCallError,
        code: Int?,
    ) {
        openedSockets.remove(gen)
        val waiting = pending?.takeIf { it.gen == gen }
        if (waiting != null && !waiting.ready.isCompleted) {
            waiting.ready.completeExceptionally(SocketClosed(error))
            return
        }
        if (gen != activeGen || phase == GeminiPhase.CLOSED) return
        socket = null
        val final = (error as? GeminiCallError.Closed)?.let { it.quota || code == 1007 || code == 1008 } == true
        if (final) {
            finish(GeminiCloseReason.FAILED, error)
        } else {
            scope.launch { reconnect() }
        }
    }

    private fun handleEvent(event: GeminiEvent) {
        when (event) {
            GeminiEvent.SetupComplete -> {
                Unit
            }

            is GeminiEvent.ResumptionHandle -> {
                resumeHandle = event.handle
            }

            is GeminiEvent.GoAway -> {
                deferGoAway()
            }

            is GeminiEvent.ToolCallCancellation -> {
                cancelledCalls += event.ids
            }

            is GeminiEvent.ToolCalls -> {
                endUtterance()
                event.calls.forEach(::handleToolCall)
            }

            GeminiEvent.Interrupted -> {
                listener.onInterrupted()
                turnOpen = false
                if (goAwayPending) scope.launch { rotateForGoAway() }
            }

            is GeminiEvent.InputTranscript -> {
                utterance.add(event.text)
                transcript.append(VoiceSpeaker.USER, event.text)
                listener.onTranscript(VoiceSpeaker.USER, event.text)
                utteranceTimer?.cancel()
                utteranceTimer =
                    scope.launch {
                        delay(utteranceGapMs)
                        endUtterance()
                    }
            }

            GeminiEvent.ModelTurn -> {
                turnOpen = true
                endUtterance()
            }

            is GeminiEvent.Audio -> {
                listener.onAudio(event.pcm)
            }

            is GeminiEvent.OutputTranscript -> {
                transcript.append(VoiceSpeaker.ASSISTANT, event.text)
                listener.onTranscript(VoiceSpeaker.ASSISTANT, event.text)
            }

            GeminiEvent.TurnComplete -> {
                turnOpen = false
                endUtterance()
                if (goAwayPending && !isPlaying()) {
                    scope.launch { rotateForGoAway() }
                } else {
                    scheduleNotices(if (isPlaying()) NOTICE_RETRY_MS else NOTICE_SETTLE_MS)
                }
            }
        }
    }

    private fun endUtterance() {
        utteranceTimer?.cancel()
        utteranceTimer = null
        if (utterance.isEmpty) {
            utterance.finish()
            return
        }
        listener.onUserUtterance(utterance.finish())
    }

    // Receipts are SILENT: the voice already acknowledged out loud, and a default (WHEN_IDLE)
    // receipt makes Gemini take an extra turn that it fills with an invented answer.
    private fun handleToolCall(call: GeminiFunctionCall) {
        val id = call.id ?: "gemini_del_${++delegationCounter}"
        if (call.id != null && cancelledCalls.remove(call.id)) return
        val delegation =
            when (call.name) {
                "ask_hermes" -> GeminiDelegation.Ask(id, call.args.text("request"))
                "steer_hermes" -> GeminiDelegation.Steer(id, call.args.text("message") ?: call.args.text("request"))
                "cancel_hermes" -> GeminiDelegation.Cancel(id)
                else -> null
            }
        val status =
            when (delegation) {
                is GeminiDelegation.Ask -> "working"
                is GeminiDelegation.Steer -> "steered"
                is GeminiDelegation.Cancel -> "cancelled"
                null -> null
            }
        val response =
            buildJsonObject {
                if (status != null) {
                    put("status", status)
                    put("scheduling", "SILENT")
                } else {
                    put("error", "Unknown tool: ${call.name}")
                }
            }
        socket?.send(GeminiClientFrames.toolResponse(id, call.name, response))
        delegation?.let(listener::onDelegation)
    }

    private fun deferGoAway() {
        if (phase == GeminiPhase.CLOSED || reconnecting) return
        goAwayPending = true
        if (!turnOpen && !isPlaying()) {
            scope.launch { rotateForGoAway() }
            return
        }
        if (goAwayTimer == null) {
            goAwayTimer =
                scope.launch {
                    delay(goAwayFallbackMs)
                    goAwayTimer = null
                    rotateForGoAway()
                }
        }
    }

    private suspend fun rotateForGoAway() {
        if (!goAwayPending || phase == GeminiPhase.CLOSED) return
        clearGoAway()
        reconnect()
    }

    private fun clearGoAway() {
        goAwayPending = false
        goAwayTimer?.cancel()
        goAwayTimer = null
    }

    private suspend fun reconnect() {
        if (reconnecting || phase == GeminiPhase.CLOSED) return
        reconnecting = true
        setPhase(GeminiPhase.RECONNECTING)
        clearGoAway()
        turnOpen = false
        listener.onInterrupted()
        try {
            for (attempt in 1..RECONNECT_ATTEMPTS) {
                if (phase == GeminiPhase.CLOSED) return
                val handle = resumeHandle
                try {
                    connectSession(resume = handle, seed = carryOverHistory())
                    if (phase == GeminiPhase.CLOSED) return
                    setPhase(GeminiPhase.LIVE)
                    scheduleNotices(NOTICE_RETRY_MS)
                    return
                } catch (e: CancellationException) {
                    throw e
                } catch (e: GeminiMintException) {
                    // A missing or rejected server key will not fix itself on retry.
                    if (e.error !is VoiceLiveSessionError.Failed) {
                        finish(GeminiCloseReason.FAILED, GeminiCallError.Mint(e.error))
                        return
                    }
                    if (handle != null) resumeHandle = null
                } catch (e: Exception) {
                    // A refused resume falls back to a fresh session carrying the transcript.
                    if (handle != null) resumeHandle = null
                }
                if (attempt < RECONNECT_ATTEMPTS) delay(RECONNECT_BACKOFF_MS * attempt)
            }
            finish(GeminiCloseReason.CONNECTION_LOST, null)
        } finally {
            reconnecting = false
        }
    }

    private fun carryOverHistory(): List<VoiceLiveHistoryTurn>? {
        val turns =
            transcript.snapshot
                .map { line ->
                    VoiceLiveHistoryTurn.of(
                        role = if (line.speaker == VoiceSpeaker.USER) "user" else "assistant",
                        text = collapseForVoice(line.text),
                    )
                }.filter { turn -> turn.content.any { part -> part.text.isNotEmpty() } }
                .takeLast(24)
        return turns.ifEmpty { history }
    }

    private fun scheduleNotices(delayMs: Long) {
        noticeTimer?.cancel()
        if (pendingNotices.isEmpty() || phase == GeminiPhase.CLOSED) return
        noticeTimer =
            scope.launch {
                if (delayMs > 0) delay(delayMs)
                flushNotices()
            }
    }

    private fun flushNotices() {
        noticeTimer = null
        if (pendingNotices.isEmpty() || phase != GeminiPhase.LIVE) return
        val live = socket ?: return
        if (turnOpen || isPlaying() || !utterance.isEmpty) {
            scheduleNotices(NOTICE_RETRY_MS)
            return
        }
        while (pendingNotices.isNotEmpty()) {
            if (!live.send(pendingNotices.first())) break
            pendingNotices.removeFirst()
        }
    }

    private fun finish(
        reason: GeminiCloseReason,
        error: GeminiCallError?,
    ) {
        if (phase == GeminiPhase.CLOSED) return
        setPhase(GeminiPhase.CLOSED)
        clearGoAway()
        utteranceTimer?.cancel()
        noticeTimer?.cancel()
        pendingNotices.clear()
        pending?.ready?.cancel()
        pending = null
        val closing = socket
        socket = null
        closing?.close(1000, "closed")
        openedSockets.values.forEach { it.close(1000, "closed") }
        openedSockets.clear()
        listener.onClosed(reason, error)
    }

    private fun Exception.toCallError(): GeminiCallError =
        when (this) {
            is GeminiMintException -> GeminiCallError.Mint(error)
            is SetupTimeout -> GeminiCallError.SetupTimeout
            is SocketClosed -> error
            else -> GeminiCallError.Network(message)
        }

    private class SetupTimeout : Exception("Gemini did not answer the call setup in time")

    private class SocketClosed(
        val error: GeminiCallError,
    ) : Exception(error.toString())

    private fun JsonObject.text(key: String): String? =
        (this[key] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }

    companion object {
        const val SETUP_TIMEOUT_MS = 15_000L
        const val RECONNECT_ATTEMPTS = 4
        const val RECONNECT_BACKOFF_MS = 600L
        const val GO_AWAY_FALLBACK_MS = 4_000L
        const val UTTERANCE_GAP_MS = 1_200L
        private const val NOTICE_RETRY_MS = 500L
        private const val NOTICE_SETTLE_MS = 350L
        const val RESULT_PREFIX = "[Task result] "
        const val RESULT_INSTRUCTION =
            "[System] Hermes finished. Tell the user the task result above in a few short spoken sentences. " +
                "Keep every number exact and do not call a tool."

        private val QUOTA = Regex("""quota|rate limit|resource.?exhausted|billing""", RegexOption.IGNORE_CASE)

        fun isQuota(reason: String): Boolean = QUOTA.containsMatchIn(reason)
    }
}
