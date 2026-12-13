package com.m57.hermescontrol.data.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import android.os.Handler
import android.os.Looper
import java.io.IOException
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * Streaming 24 kHz PCM16 output for a live call, modelled on `AndroidPcmOutput`.
 *
 * Chunks queue up and a writer thread feeds `AudioTrack` with non-blocking writes, so [flush]
 * (barge-in) takes effect within one small platform buffer: the queue is dropped and the track
 * paused + flushed immediately. [silence] mutes in place while a barge-in is being confirmed.
 *
 * The track uses `USAGE_VOICE_COMMUNICATION` so the platform echo canceller has its reference,
 * holds call audio focus (`MODE_IN_COMMUNICATION`), and routes to a headset when one is
 * connected, else to the loudspeaker.
 */
class LivePcmPlayer(
    context: Context,
    private val sampleRate: Int,
    private val onFocusLost: () -> Unit = {},
    private val onIdle: () -> Unit = {},
) {
    private val manager = context.applicationContext.getSystemService(AudioManager::class.java)
    private val queue = LinkedBlockingQueue<ByteArray>()
    private val closed = AtomicBoolean(false)
    private val generation = AtomicLong(0)
    private val framesWritten = AtomicLong(0)
    private val track: AudioTrack
    private val focus: AudioFocusRequest
    private val previousMode: Int
    private val writer: Thread

    @Volatile
    private var writing = false

    init {
        val minimum =
            AudioTrack.getMinBufferSize(sampleRate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
        if (minimum <= 0) throw IOException("Unsupported audio output format")
        val attributes =
            AudioAttributes
                .Builder()
                .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
        track =
            AudioTrack
                .Builder()
                .setAudioAttributes(attributes)
                .setAudioFormat(
                    AudioFormat
                        .Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build(),
                ).setTransferMode(AudioTrack.MODE_STREAM)
                // ~100 ms of headroom: big enough not to underrun, small enough to cut fast.
                .setBufferSizeInBytes(maxOf(minimum, sampleRate / 5))
                .build()
        focus =
            AudioFocusRequest
                .Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
                .setAudioAttributes(attributes)
                .setOnAudioFocusChangeListener(
                    { change -> if (change == AudioManager.AUDIOFOCUS_LOSS) onFocusLost() },
                    Handler(Looper.getMainLooper()),
                ).build()
        previousMode = manager.mode
        if (track.state != AudioTrack.STATE_INITIALIZED) {
            track.release()
            throw IOException("Could not initialize call audio")
        }
        if (manager.requestAudioFocus(focus) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            track.release()
            throw IOException("Call audio focus denied")
        }
        manager.mode = AudioManager.MODE_IN_COMMUNICATION
        routeOutput()
        track.play()
        writer = Thread(::writeLoop, "gemini-playback").apply { start() }
    }

    /** True while queued or buffered model audio is still to be heard. */
    val isPlaying: Boolean
        get() =
            !closed.get() &&
                (
                    writing || queue.isNotEmpty() ||
                        (track.playbackHeadPosition.toLong() and 0xffffffffL) < framesWritten.get()
                )

    fun enqueue(pcm: ByteArray) {
        if (closed.get() || pcm.isEmpty()) return
        queue.offer(pcm)
    }

    /** Barge-in: drop everything queued and buffered now. */
    fun flush() {
        if (closed.get()) return
        generation.incrementAndGet()
        queue.clear()
        runCatching {
            track.pause()
            track.flush()
            track.setVolume(1f)
            track.play()
        }
        framesWritten.set(0)
    }

    /** Mute in place (local barge-in), or undo it when Gemini did not confirm an interruption. */
    fun silence(muted: Boolean) {
        if (!closed.get()) runCatching { track.setVolume(if (muted) 0f else 1f) }
    }

    private fun writeLoop() {
        try {
            writeChunks()
        } catch (_: InterruptedException) {
            // close() interrupts a writer parked in poll/sleep.
        }
    }

    private fun writeChunks() {
        while (!closed.get()) {
            val chunk = queue.poll(IDLE_POLL_MS, TimeUnit.MILLISECONDS)
            if (chunk == null) {
                if (writing && !isPlaying) {
                    writing = false
                    onIdle()
                }
                continue
            }
            writing = true
            val gen = generation.get()
            var offset = 0
            while (offset < chunk.size && !closed.get() && gen == generation.get()) {
                val written =
                    runCatching {
                        track.write(chunk, offset, chunk.size - offset, AudioTrack.WRITE_NON_BLOCKING)
                    }.getOrDefault(-1)
                if (written < 0) break
                if (written == 0) {
                    Thread.sleep(WRITE_BACKOFF_MS)
                } else {
                    offset += written
                    framesWritten.addAndGet((written / 2).toLong())
                }
            }
            writing = queue.isNotEmpty()
        }
    }

    private fun routeOutput() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val devices = manager.availableCommunicationDevices
            val preferred =
                PREFERRED_DEVICES.firstNotNullOfOrNull { type -> devices.firstOrNull { it.type == type } }
                    ?: devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
            preferred?.let { manager.setCommunicationDevice(it) }
        } else {
            @Suppress("DEPRECATION")
            val headset =
                manager.isWiredHeadsetOn || manager.isBluetoothScoOn || manager.isBluetoothA2dpOn
            @Suppress("DEPRECATION")
            manager.isSpeakerphoneOn = !headset
        }
    }

    fun close() {
        if (!closed.compareAndSet(false, true)) return
        queue.clear()
        writer.interrupt()
        runCatching { writer.join(JOIN_TIMEOUT_MS) }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                manager.clearCommunicationDevice()
            } else {
                @Suppress("DEPRECATION")
                manager.isSpeakerphoneOn = false
            }
            manager.mode = previousMode
            manager.abandonAudioFocusRequest(focus)
        } finally {
            runCatching {
                track.pause()
                track.flush()
            }
            track.release()
        }
    }

    private companion object {
        const val IDLE_POLL_MS = 50L
        const val WRITE_BACKOFF_MS = 5L
        const val JOIN_TIMEOUT_MS = 500L
        val PREFERRED_DEVICES =
            listOf(
                AudioDeviceInfo.TYPE_BLE_HEADSET,
                AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
                AudioDeviceInfo.TYPE_WIRED_HEADSET,
                AudioDeviceInfo.TYPE_USB_HEADSET,
            )
    }
}
