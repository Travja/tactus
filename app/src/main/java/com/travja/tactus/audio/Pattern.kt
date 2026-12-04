package com.travja.tactus.audio

/** How loudly a pulse sounds. Tapping a pulse in the UI will cycle through these. */
enum class Accent { STRONG, NORMAL, SOFT, MUTE }

/**
 * One click slot in a measure.
 *
 * @param duration length of this pulse in tempo beats (the note value the BPM refers to).
 *   For example, at "quarter = 120" in 4/4 with eighth subdivisions every pulse is 0.5.
 * @param accent how loud the click is.
 * @param isBeatStart true for the first pulse of a beat (as opposed to a subdivision).
 * @param isMeasureStart true for the first pulse of the measure.
 * @param beatIndex which beat of the measure this pulse belongs to (0-based).
 */
data class Pulse(
    val duration: Double,
    val accent: Accent,
    val isBeatStart: Boolean,
    val isMeasureStart: Boolean,
    val beatIndex: Int = 0,
)

/** One measure of pulses. The sequencer loops it. */
data class Pattern(val pulses: List<Pulse>) {
    init {
        require(pulses.isNotEmpty()) { "A pattern needs at least one pulse" }
        require(pulses.all { it.duration > 0 }) { "Pulse durations must be positive" }
    }

    companion object {
        /** A plain measure of [beats] beats with the downbeat accented. */
        fun simple(beats: Int): Pattern = Pattern(
            List(beats) { i ->
                Pulse(
                    duration = 1.0,
                    accent = if (i == 0) Accent.STRONG else Accent.NORMAL,
                    isBeatStart = true,
                    isMeasureStart = i == 0,
                    beatIndex = i,
                )
            }
        )
    }
}

/** A pulse that the sequencer has scheduled, with the exact output frame it starts on. */
data class PulseEvent(val index: Int, val pulse: Pulse, val frame: Long)
