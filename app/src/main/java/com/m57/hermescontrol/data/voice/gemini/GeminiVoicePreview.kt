package com.m57.hermescontrol.data.voice.gemini

import android.content.Context
import com.m57.hermescontrol.data.voice.LivePcmPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.IOException

/**
 * Plays one short sample of a Gemini Live voice: a throwaway session minted with that voice,
 * asked to say a sentence, then hung up. Never runs while a real call is active.
 */
class GeminiVoicePreview(
    context: Context,
) {
    private val appContext = context.applicationContext
    private val _playing = MutableStateFlow<String?>(null)

    /** The voice currently connecting or playing, else null. */
    val playing: StateFlow<String?> = _playing.asStateFlow()

    private var run: Run? = null

    @OptIn(ExperimentalCoroutinesApi::class)
    @Synchronized
    fun play(
        voice: String,
        sentence: String,
    ) {
        stop()
        val phase = GeminiLiveCallManager.state.value.phase
        if (phase != VoiceCallPhase.IDLE && phase != VoiceCallPhase.ENDED) {
            return
        }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default.limitedParallelism(1))
        val created =
            try {
                Run(scope, voice, sentence)
            } catch (e: IOException) {
                scope.cancel()
                return
            }
        run = created
        _playing.value = voice
        created.session.start()
        scope.launch {
            delay(TIMEOUT_MS)
            created.finish()
        }
    }

    @Synchronized
    fun stop() {
        run?.finish()
    }

    private inner class Run(
        private val scope: CoroutineScope,
        voice: String,
        private val sentence: String,
    ) : GeminiLiveListener {
        @Volatile
        private var done = false

        @Volatile
        private var heard = false
        private var idleJob: Job? = null

        private val player =
            LivePcmPlayer(
                appContext,
                GeminiLiveAudio.OUTPUT_SAMPLE_RATE,
                onFocusLost = { finish() },
                onIdle = { if (heard) scope.launch { finishWhenSettled() } },
            )

        val session =
            GeminiLiveSession(
                scope = scope,
                minter = RestGeminiSessionMinter(),
                socketFactory = OkHttpLiveSocketFactory(),
                listener = this,
                model = GeminiLivePreferences(appContext).model,
                voice = voice,
                isPlaying = { player.isPlaying },
            )

        // The player goes idle between chunks too; only a quiet moment that lasts ends the sample.
        private fun finishWhenSettled() {
            idleJob?.cancel()
            idleJob =
                scope.launch {
                    delay(SETTLE_MS)
                    if (!player.isPlaying) finish()
                }
        }

        fun finish() {
            if (done) return
            done = true
            session.hangUp()
            runCatching { player.close() }
            scope.cancel()
            synchronized(this@GeminiVoicePreview) {
                if (run === this) {
                    run = null
                    _playing.value = null
                }
            }
        }

        override fun onPhase(phase: GeminiPhase) {
            if (phase == GeminiPhase.LIVE) session.say(sentence)
        }

        override fun onAudio(pcm: ByteArray) {
            if (done) return
            heard = true
            idleJob?.cancel()
            player.enqueue(pcm)
        }

        override fun onInterrupted() = player.flush()

        override fun onTranscript(
            speaker: VoiceSpeaker,
            fragment: String,
        ) = Unit

        override fun onUserUtterance(text: String) = Unit

        override fun onDelegation(delegation: GeminiDelegation) = Unit

        override fun onClosed(
            reason: GeminiCloseReason,
            error: GeminiCallError?,
        ) {
            // Let queued audio finish when the server closes right after the turn.
            if (heard && error == null) finishWhenSettled() else finish()
        }
    }

    private companion object {
        const val TIMEOUT_MS = 20_000L
        const val SETTLE_MS = 700L
    }
}
