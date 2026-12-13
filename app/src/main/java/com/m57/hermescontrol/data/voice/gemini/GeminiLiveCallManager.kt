package com.m57.hermescontrol.data.voice.gemini

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import com.m57.hermescontrol.data.local.ChatMessageEntity
import com.m57.hermescontrol.data.local.HermesDatabase
import com.m57.hermescontrol.data.model.VoiceLiveHistoryTurn
import com.m57.hermescontrol.data.voice.BargeInDetector
import com.m57.hermescontrol.data.voice.LivePcmPlayer
import com.m57.hermescontrol.data.voice.PcmMicCapture
import com.m57.hermescontrol.data.ws.contract.VoicePromptExtras
import com.m57.hermescontrol.notification.BackgroundConnectionController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

/** How the call reaches the chat it was started from. */
interface VoiceCallChatBridge {
    /** The chat session this bridge's chat is showing now; null while it is still being created. */
    val sessionId: String?

    /** Shows the finished call's spoken lines in the chat if it is on screen for [sessionId]. */
    fun showCallRecord(
        sessionId: String,
        messages: List<VoiceCallChatMessage>,
    )

    /** Submit a delegated turn; false when the chat cannot take it (no live session yet). */
    fun submit(
        text: String,
        extras: VoicePromptExtras,
        steer: Boolean,
    ): Boolean

    /** Stop the running turn (`cancel_hermes`). */
    fun cancel()

    val turns: Flow<VoiceTurnSnapshot>
}

enum class VoiceCallPhase { IDLE, CONNECTING, LIVE, RECONNECTING, ENDED }

data class VoiceCallUiState(
    val phase: VoiceCallPhase = VoiceCallPhase.IDLE,
    val muted: Boolean = false,
    val level: Float = 0f,
    val modelSpeaking: Boolean = false,
    val delegating: Boolean = false,
    val transcript: List<VoiceTranscriptLine> = emptyList(),
    val closeReason: GeminiCloseReason? = null,
    val error: GeminiCallError? = null,
    val startError: String? = null,
) {
    val active: Boolean
        get() = phase != VoiceCallPhase.IDLE && phase != VoiceCallPhase.ENDED
}

/**
 * The one Gemini Live call this process may run. It outlives screens like `HermesWsClient`:
 * the chat starts it and renders [state]; the foreground service's notification hangs it up.
 * Hanging up never stops the chat: a delegated turn that is still running finishes there.
 */
object GeminiLiveCallManager {
    private val _state = MutableStateFlow(VoiceCallUiState())
    val state: StateFlow<VoiceCallUiState> = _state.asStateFlow()

    private var call: Call? = null

    @OptIn(ExperimentalCoroutinesApi::class)
    fun start(
        context: Context,
        bridge: VoiceCallChatBridge,
        history: List<VoiceLiveHistoryTurn>,
        botId: String? = null,
    ) {
        if (call != null) return
        val appContext = context.applicationContext
        val startSessionId = bridge.sessionId
        if (ContextCompat.checkSelfPermission(appContext, Manifest.permission.RECORD_AUDIO) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default.limitedParallelism(1))
        _state.value = VoiceCallUiState(phase = VoiceCallPhase.CONNECTING)
        val created =
            try {
                Call(appContext, scope, bridge, history, botId, startSessionId)
            } catch (e: Exception) {
                scope.cancel()
                _state.value = VoiceCallUiState(phase = VoiceCallPhase.ENDED, startError = e.message ?: "audio")
                return
            }
        call = created
        // The call hands work to the chat over the gateway socket; keep it up while the screen is off.
        BackgroundConnectionController.default.acquirePetHatchLease()
        VoiceCallService.start(appContext)
        created.start()
    }

    fun hangUp() {
        call?.session?.hangUp(GeminiCloseReason.HANGUP)
    }

    fun setMuted(muted: Boolean) {
        val current = call ?: return
        current.session.setMuted(muted)
        _state.update { it.copy(muted = muted) }
    }

    /** The chat screen went away or came back: delegations follow the visible chat. */
    fun attachBridge(bridge: VoiceCallChatBridge) {
        call?.attach(bridge)
    }

    fun detachBridge(bridge: VoiceCallChatBridge) {
        call?.detach(bridge)
    }

    /** Clears an ended call's banner. */
    fun dismiss() {
        if (call == null) _state.value = VoiceCallUiState()
    }

    private fun ended(
        finished: Call,
        reason: GeminiCloseReason,
        error: GeminiCallError?,
    ) {
        if (call !== finished) return
        call = null
        BackgroundConnectionController.default.releasePetHatchLease()
        // A call the user ended closes the banner at once; only failures stay up to explain themselves.
        if (error == null && (reason == GeminiCloseReason.HANGUP || reason == GeminiCloseReason.STOP_PHRASE)) {
            _state.value = VoiceCallUiState()
            return
        }
        _state.update {
            it.copy(
                phase = VoiceCallPhase.ENDED,
                closeReason = reason,
                error = error,
                level = 0f,
                modelSpeaking = false,
                delegating = false,
            )
        }
    }

    private class Call(
        private val context: Context,
        private val scope: CoroutineScope,
        initialBridge: VoiceCallChatBridge,
        history: List<VoiceLiveHistoryTurn>,
        botId: String?,
        private val startSessionId: String?,
    ) : GeminiLiveListener {
        private val startedAtMs = System.currentTimeMillis()

        private val prefs = GeminiLivePreferences(context)
        private val stopPhrase = StopPhraseMatcher(prefs.stopPhrases())
        private val tracker = DelegationTracker()
        private val bargeIn = BargeInDetector()
        private var bridge: VoiceCallChatBridge? = initialBridge
        private var turnsJob: Job? = null
        private var restoreJob: Job? = null

        @Volatile
        private var ending = false

        val player: LivePcmPlayer =
            LivePcmPlayer(
                context,
                GeminiLiveAudio.OUTPUT_SAMPLE_RATE,
                onFocusLost = { session.hangUp(GeminiCloseReason.HANGUP) },
                onIdle = {
                    _state.update { it.copy(modelSpeaking = false) }
                    session.onPlaybackIdle()
                },
            )

        val session: GeminiLiveSession =
            GeminiLiveSession(
                scope = scope,
                minter = RestGeminiSessionMinter(),
                socketFactory = OkHttpLiveSocketFactory(),
                listener = this,
                model = prefs.model,
                voice = prefs.voiceFor(botId),
                history = history,
                isPlaying = { player.isPlaying },
            )

        private val mic: PcmMicCapture =
            PcmMicCapture(
                sampleRate = GeminiLiveAudio.INPUT_SAMPLE_RATE,
                frameSamples = GeminiLiveAudio.MIC_FRAME_SAMPLES,
                onFrame = ::onMicFrame,
                onError = { session.hangUp(GeminiCloseReason.FAILED) },
            )

        fun start() {
            observe(bridge)
            session.start()
            try {
                mic.start()
            } catch (e: SecurityException) {
                session.hangUp(GeminiCloseReason.FAILED)
            } catch (e: IOException) {
                session.hangUp(GeminiCloseReason.FAILED)
            }
        }

        fun attach(next: VoiceCallChatBridge) {
            scope.launch {
                bridge = next
                observe(next)
            }
        }

        fun detach(old: VoiceCallChatBridge) {
            scope.launch {
                if (bridge !== old) return@launch
                bridge = null
                turnsJob?.cancel()
            }
        }

        private fun observe(target: VoiceCallChatBridge?) {
            turnsJob?.cancel()
            turnsJob =
                target?.let { chat ->
                    scope.launch {
                        chat.turns.collect { snapshot ->
                            val reply = tracker.onSnapshot(snapshot)
                            _state.update { it.copy(delegating = tracker.isAwaiting) }
                            if (reply != null && !ending) session.relayResult(reply)
                        }
                    }
                }
        }

        // Mic thread.
        private fun onMicFrame(
            pcm: ByteArray,
            level: Float,
        ) {
            if (ending) return
            if (bargeIn.onFrame(level, player.isPlaying) && !_state.value.muted) {
                // Silence the voice now (well inside 200 ms); Gemini's `interrupted` flushes it.
                player.silence(true)
                restoreJob?.cancel()
                restoreJob =
                    scope.launch {
                        delay(bargeIn.holdMs)
                        player.silence(false)
                    }
            }
            _state.update { it.copy(level = if (it.muted) 0f else level) }
            session.sendAudio(pcm)
        }

        override fun onPhase(phase: GeminiPhase) {
            val mapped =
                when (phase) {
                    GeminiPhase.IDLE, GeminiPhase.CONNECTING -> VoiceCallPhase.CONNECTING
                    GeminiPhase.LIVE -> VoiceCallPhase.LIVE
                    GeminiPhase.RECONNECTING -> VoiceCallPhase.RECONNECTING
                    GeminiPhase.CLOSED -> return
                }
            _state.update { it.copy(phase = mapped) }
        }

        override fun onAudio(pcm: ByteArray) {
            if (ending) return
            player.enqueue(pcm)
            if (!_state.value.modelSpeaking) _state.update { it.copy(modelSpeaking = true) }
        }

        override fun onInterrupted() {
            restoreJob?.cancel()
            bargeIn.reset()
            player.flush()
            _state.update { it.copy(modelSpeaking = false) }
        }

        override fun onTranscript(
            speaker: VoiceSpeaker,
            fragment: String,
        ) {
            _state.update { it.copy(transcript = session.transcript.snapshot.takeLast(TRANSCRIPT_LINES)) }
        }

        override fun onUserUtterance(text: String) {
            if (!ending && stopPhrase.matches(text)) {
                // Set before any tool call in the same frame is routed: "hang up" is never delegated.
                ending = true
                session.hangUp(GeminiCloseReason.STOP_PHRASE)
            }
        }

        override fun onDelegation(delegation: GeminiDelegation) {
            if (ending) return
            val chat = bridge
            if (chat == null) {
                session.relayResult("Hermes is not reachable: the chat this call belongs to is closed.")
                return
            }
            val extras = VoicePromptExtras(voiceContext = session.transcript.context())
            scope.launch {
                when (delegation) {
                    is GeminiDelegation.Ask, is GeminiDelegation.Steer -> {
                        val steer = delegation is GeminiDelegation.Steer
                        val spoken =
                            when (delegation) {
                                is GeminiDelegation.Ask -> delegation.request
                                is GeminiDelegation.Steer -> delegation.message
                                else -> null
                            } ?: lastUserLine()
                        // A leading "/" would run as a slash command in the chat.
                        val text = spoken?.trimStart('/', ' ')?.takeIf { it.isNotBlank() } ?: return@launch
                        if (!tracker.isAwaiting) tracker.onSubmitted()
                        val accepted = withContext(Dispatchers.Main) { chat.submit(text, extras, steer) }
                        if (!accepted && !steer) {
                            tracker.onCancelled()
                            session.relayResult("Hermes could not take that request: the chat is not ready yet.")
                        }
                    }

                    is GeminiDelegation.Cancel -> {
                        tracker.onCancelled()
                        withContext(Dispatchers.Main) { chat.cancel() }
                    }
                }
                _state.update { it.copy(delegating = tracker.isAwaiting) }
            }
        }

        private fun lastUserLine(): String? =
            session.transcript.snapshot
                .lastOrNull { it.speaker == VoiceSpeaker.USER }
                ?.text
                ?.trim()

        /** Writes the spoken lines into the chat the call was started from, never another one. */
        private fun saveRecord() {
            val sessionId = startSessionId ?: bridge?.sessionId ?: return
            val now = System.currentTimeMillis()
            val messages = voiceCallChatMessages(session.transcript.snapshot, startedAtMs, now)
            if (messages.isEmpty()) return
            val target = bridge
            persistScope.launch {
                runCatching {
                    val dao = HermesDatabase.get(context).chatMessageDao()
                    messages.forEach { message ->
                        dao.upsert(
                            ChatMessageEntity(
                                id = message.id,
                                sessionId = sessionId,
                                role = if (message.speaker == VoiceSpeaker.USER) "USER" else "ASSISTANT",
                                content = message.text,
                                timestamp = message.timestamp,
                            ),
                        )
                    }
                }
                withContext(Dispatchers.Main) { target?.showCallRecord(sessionId, messages) }
            }
        }

        override fun onClosed(
            reason: GeminiCloseReason,
            error: GeminiCallError?,
        ) {
            ending = true
            restoreJob?.cancel()
            turnsJob?.cancel()
            tracker.onCancelled()
            // Off the session thread: stop() joins the mic threads.
            Thread {
                mic.stop()
                player.close()
            }.start()
            VoiceCallService.stop(context)
            saveRecord()
            ended(this, reason, error)
            scope.cancel()
        }
    }

    private const val TRANSCRIPT_LINES = 6

    /** Outlives the call's own scope, which is cancelled right after it closes. */
    private val persistScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
}
