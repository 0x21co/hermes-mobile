package com.m57.hermescontrol.data.voice

import android.Manifest
import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.AudioEffect
import android.media.audiofx.AutomaticGainControl
import android.media.audiofx.NoiseSuppressor
import androidx.annotation.RequiresPermission
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Raw 16-bit mono mic capture for a live voice call.
 *
 * `VOICE_COMMUNICATION` routes through the platform's call DSP (echo cancellation and noise
 * suppression), which is what lets the user talk over the model on the loudspeaker; the effects
 * are attached explicitly too where the device offers them. A reader thread drains `AudioRecord`
 * into a [PcmRingBuffer] so a slow network never stalls the recorder; a sender thread hands
 * fixed frames of [frameSamples] to [onFrame] with their RMS level.
 */
class PcmMicCapture(
    private val sampleRate: Int,
    private val frameSamples: Int,
    private val onFrame: (pcm: ByteArray, level: Float) -> Unit,
    private val onError: (Throwable) -> Unit = {},
) {
    private val running = AtomicBoolean(false)
    private val frameBytes = frameSamples * 2
    private val ring = PcmRingBuffer(frameBytes * RING_FRAMES)
    private var record: AudioRecord? = null
    private val effects = mutableListOf<AudioEffect>()
    private var reader: Thread? = null
    private var sender: Thread? = null

    @SuppressLint("MissingPermission")
    @RequiresPermission(Manifest.permission.RECORD_AUDIO)
    fun start() {
        if (!running.compareAndSet(false, true)) return
        val minimum =
            AudioRecord.getMinBufferSize(sampleRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        if (minimum <= 0) {
            running.set(false)
            throw IOException("Unsupported microphone format")
        }
        val created =
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                maxOf(minimum, frameBytes * 4),
            )
        if (created.state != AudioRecord.STATE_INITIALIZED) {
            created.release()
            running.set(false)
            throw IOException("Could not open the microphone")
        }
        record = created
        attachEffects(created.audioSessionId)
        try {
            created.startRecording()
        } catch (e: IllegalStateException) {
            stop()
            throw IOException("Microphone is busy", e)
        }
        reader =
            Thread({ readLoop(created) }, "gemini-mic-read").apply {
                priority = Thread.MAX_PRIORITY
                start()
            }
        sender = Thread(::sendLoop, "gemini-mic-send").apply { start() }
    }

    private fun attachEffects(sessionId: Int) {
        if (AcousticEchoCanceler.isAvailable()) {
            AcousticEchoCanceler.create(sessionId)?.let {
                it.enabled = true
                effects += it
            }
        }
        if (NoiseSuppressor.isAvailable()) {
            NoiseSuppressor.create(sessionId)?.let {
                it.enabled = true
                effects += it
            }
        }
        if (AutomaticGainControl.isAvailable()) {
            AutomaticGainControl.create(sessionId)?.let {
                it.enabled = true
                effects += it
            }
        }
    }

    private fun readLoop(source: AudioRecord) {
        val chunk = ByteArray(frameBytes)
        try {
            while (running.get()) {
                val read = source.read(chunk, 0, chunk.size)
                when {
                    read > 0 -> ring.write(chunk, 0, read - read % 2)
                    read == 0 -> Unit
                    else -> throw IOException("Microphone read failed ($read)")
                }
            }
        } catch (e: Exception) {
            if (running.get()) onError(e)
        }
    }

    private fun sendLoop() {
        while (running.get()) {
            val frame = ByteArray(frameBytes)
            if (!ring.readFrame(frame, READ_TIMEOUT_MS)) continue
            try {
                onFrame(frame, pcm16Rms(frame))
            } catch (e: Exception) {
                if (running.get()) onError(e)
            }
        }
    }

    fun stop() {
        running.set(false)
        ring.close()
        reader?.join(JOIN_TIMEOUT_MS)
        sender?.join(JOIN_TIMEOUT_MS)
        reader = null
        sender = null
        record?.let { source ->
            runCatching { source.stop() }
            source.release()
        }
        record = null
        effects.forEach { runCatching { it.release() } }
        effects.clear()
    }

    private companion object {
        const val RING_FRAMES = 32 // ~2 s at 1024 samples / 16 kHz
        const val READ_TIMEOUT_MS = 200L
        const val JOIN_TIMEOUT_MS = 500L
    }
}
