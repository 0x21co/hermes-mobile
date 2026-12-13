package com.m57.hermescontrol.data.voice

/**
 * Local barge-in: the user's voice on the (echo-cancelled) mic while the model is audible.
 *
 * Tracks an adaptive noise floor and fires once the level stays above
 * `max(minLevel, floor * ratio)` for [framesToTrigger] consecutive frames. At 64 ms frames the
 * default of 2 frames reacts in ~130 ms, inside the 200 ms budget. The caller silences playback
 * at once and flushes it on Gemini's `interrupted`, or restores it after [holdMs] without one
 * (a cough, a door).
 */
class BargeInDetector(
    private val minLevel: Float = 0.04f,
    private val ratio: Float = 3f,
    private val framesToTrigger: Int = 2,
    val holdMs: Long = 1_200L,
) {
    var noiseFloor: Float = 0.01f
        private set
    private var loudFrames = 0

    /** True once per burst of speech while [playing]; never while the model is silent. */
    fun onFrame(
        level: Float,
        playing: Boolean,
    ): Boolean {
        // The floor follows quiet frames quickly and loud ones very slowly.
        noiseFloor =
            if (level < noiseFloor) noiseFloor * 0.9f + level * 0.1f else noiseFloor * 0.998f + level * 0.002f
        val loud = level > maxOf(minLevel, noiseFloor * ratio)
        loudFrames = if (loud) loudFrames + 1 else 0
        if (!playing) return false
        return loudFrames == framesToTrigger
    }

    fun reset() {
        loudFrames = 0
    }
}
