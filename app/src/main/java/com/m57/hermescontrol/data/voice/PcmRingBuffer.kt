package com.m57.hermescontrol.data.voice

import java.util.concurrent.TimeUnit
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock
import kotlin.math.sqrt

/**
 * Fixed-size byte ring between the `AudioRecord` read loop and the network sender. The reader
 * never blocks: when the sender falls behind, the OLDEST audio is overwritten (stale speech is
 * worth less than the latest), and [dropped] counts what was lost. Reads take whole frames.
 */
class PcmRingBuffer(
    capacityBytes: Int,
) {
    init {
        require(capacityBytes > 0 && capacityBytes % 2 == 0) { "capacity must be a positive even byte count" }
    }

    private val buffer = ByteArray(capacityBytes)
    private val lock = ReentrantLock()
    private val notEmpty = lock.newCondition()
    private var head = 0 // next read
    private var size = 0
    private var closed = false

    var dropped: Long = 0
        private set

    val available: Int get() = lock.withLock { size }

    fun write(
        data: ByteArray,
        offset: Int = 0,
        length: Int = data.size - offset,
    ) {
        require(offset >= 0 && length >= 0 && offset + length <= data.size)
        lock.withLock {
            if (closed) return
            var start = offset
            var count = length
            if (count > buffer.size) {
                // Only the newest capacity's worth can survive.
                dropped += count - buffer.size
                start += count - buffer.size
                count = buffer.size
            }
            val overflow = size + count - buffer.size
            if (overflow > 0) {
                head = (head + overflow) % buffer.size
                size -= overflow
                dropped += overflow
            }
            var tail = (head + size) % buffer.size
            var remaining = count
            var src = start
            while (remaining > 0) {
                val run = minOf(remaining, buffer.size - tail)
                System.arraycopy(data, src, buffer, tail, run)
                tail = (tail + run) % buffer.size
                src += run
                remaining -= run
            }
            size += count
            notEmpty.signalAll()
        }
    }

    /**
     * Fills [frame] completely, waiting up to [timeoutMs]. Returns false on timeout or after
     * [close] (a partial frame stays buffered for the next call).
     */
    fun readFrame(
        frame: ByteArray,
        timeoutMs: Long,
    ): Boolean {
        require(frame.size <= buffer.size)
        lock.withLock {
            var waitNanos = TimeUnit.MILLISECONDS.toNanos(timeoutMs)
            while (size < frame.size) {
                if (closed || waitNanos <= 0L) return false
                waitNanos = notEmpty.awaitNanos(waitNanos)
            }
            var dst = 0
            while (dst < frame.size) {
                val run = minOf(frame.size - dst, buffer.size - head)
                System.arraycopy(buffer, head, frame, dst, run)
                head = (head + run) % buffer.size
                dst += run
            }
            size -= frame.size
            return true
        }
    }

    fun clear() =
        lock.withLock {
            head = 0
            size = 0
        }

    fun close() =
        lock.withLock {
            closed = true
            notEmpty.signalAll()
        }
}

/** Root-mean-square level of little-endian PCM16, normalised to 0..1. */
fun pcm16Rms(
    pcm: ByteArray,
    length: Int = pcm.size,
): Float {
    val samples = length / 2
    if (samples == 0) return 0f
    var sum = 0.0
    for (i in 0 until samples) {
        val lo = pcm[2 * i].toInt() and 0xff
        val hi = pcm[2 * i + 1].toInt()
        val sample = (hi shl 8) or lo
        sum += sample.toDouble() * sample
    }
    return (sqrt(sum / samples) / 32_768.0).toFloat().coerceIn(0f, 1f)
}
