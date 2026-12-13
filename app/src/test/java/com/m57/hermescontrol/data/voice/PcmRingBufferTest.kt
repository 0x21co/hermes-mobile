package com.m57.hermescontrol.data.voice

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.concurrent.thread

class PcmRingBufferTest {
    private fun bytes(range: IntRange) = ByteArray(range.count()) { (range.first + it).toByte() }

    @Test
    fun overflowDropsOldestAudioAndCountsIt() {
        val ring = PcmRingBuffer(8)
        ring.write(bytes(0..5))
        ring.write(bytes(6..9)) // 10 bytes into 8: the first 2 are lost
        assertEquals(2L, ring.dropped)
        val frame = ByteArray(8)
        assertTrue(ring.readFrame(frame, 0))
        assertArrayEquals(bytes(2..9), frame)
    }

    @Test
    fun writeLargerThanCapacityKeepsOnlyTheNewest() {
        val ring = PcmRingBuffer(4)
        ring.write(bytes(0..9))
        val frame = ByteArray(4)
        assertTrue(ring.readFrame(frame, 0))
        assertArrayEquals(bytes(6..9), frame)
        assertEquals(6L, ring.dropped)
    }

    @Test
    fun partialFrameWaitsAndWrapsAroundTheEnd() {
        val ring = PcmRingBuffer(6)
        ring.write(bytes(0..3))
        val frame = ByteArray(4)
        assertTrue(ring.readFrame(frame, 0))
        ring.write(bytes(4..6))
        assertFalse("three bytes are not a frame", ring.readFrame(frame, 0))
        ring.write(bytes(7..7))
        assertTrue(ring.readFrame(frame, 0))
        assertArrayEquals(bytes(4..7), frame)
    }

    @Test
    fun closeReleasesABlockedReader() {
        val ring = PcmRingBuffer(4)
        var result: Boolean? = null
        val reader = thread { result = ring.readFrame(ByteArray(4), 10_000) }
        Thread.sleep(50)
        ring.close()
        reader.join(2_000)
        assertEquals(false, result)
    }

    @Test
    fun pcmLevelOfFullScaleSquareIsOne() {
        val square =
            ByteArray(8) {
                when {
                    it % 2 == 0 -> 0x00
                    it % 4 == 1 -> 0x80.toByte()
                    else -> 0x7f
                }
            }
        assertTrue(pcm16Rms(square) > 0.99f)
        assertEquals(0f, pcm16Rms(ByteArray(8)))
    }

    @Test
    fun bargeInFiresOnSecondLoudFrameOnlyWhileTheModelPlays() {
        val detector = BargeInDetector()
        repeat(20) { assertFalse(detector.onFrame(0.005f, playing = true)) } // room noise
        assertFalse(detector.onFrame(0.3f, playing = true))
        // 2 frames x 64 ms: inside the 200 ms barge-in budget.
        assertTrue(detector.onFrame(0.3f, playing = true))
        assertFalse("once per burst", detector.onFrame(0.3f, playing = true))
        val silent = BargeInDetector()
        repeat(5) { assertFalse(silent.onFrame(0.3f, playing = false)) }
    }
}
