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
 * @param isCountIn true for practice-mode count-in clicks, which are not part of the measure.
 */
data class Pulse(
    val duration: Double,
    val accent: Accent,
    val isBeatStart: Boolean,
    val isMeasureStart: Boolean,
    val beatIndex: Int = 0,
    val isCountIn: Boolean = false,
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

/**
 * A pulse that the sequencer has scheduled, with the exact output frame it starts on.
 *
 * @param index position in the measure's pattern, or -1 for a count-in click.
 * @param bpm the tempo in effect for this pulse.
 * @param practice where practice mode is, if it is running.
 * @param silent true in a silent measure of the trainer. The pulse is then reported as
 *   muted, so nothing sounds, flashes or vibrates, but the count carries on.
 */
data class PulseEvent(
    val index: Int,
    val pulse: Pulse,
    val frame: Long,
    val bpm: Double = 0.0,
    val practice: PracticePosition? = null,
    val silent: Boolean = false,
)

/** Silent-measure trainer: play [playMeasures], then go silent for [silentMeasures], repeating. */
data class SilenceProgram(val playMeasures: Int, val silentMeasures: Int) {
    init {
        require(playMeasures >= 1 && silentMeasures >= 1)
    }

    /** Whether measure [n] (0-based, counted from when the trainer started) is silent. */
    fun isSilent(n: Int) = n % (playMeasures + silentMeasures) >= playMeasures
}

/** Practice mode as the sequencer runs it: tempos in BPM, counts in tempo beats. */
data class PracticeProgram(
    val startBpm: Double,
    val goalBpm: Double,
    val stepBpm: Double,
    val runsPerTempo: Int,
    val phraseMeasures: Int,
    val countInBeats: Int,
) {
    init {
        require(startBpm > 0 && goalBpm > 0 && stepBpm > 0)
        require(runsPerTempo >= 1 && phraseMeasures >= 1 && countInBeats >= 0)
    }
}

/**
 * Where practice mode is at one pulse.
 *
 * @param run 1-based run at the current tempo.
 * @param measure 1-based measure of the phrase, or 0 during a count-in.
 * @param countIn 1-based count-in click, or 0 while the phrase plays.
 * @param goalReached true once all runs at the goal tempo have been played.
 */
data class PracticePosition(
    val bpm: Double,
    val run: Int,
    val measure: Int,
    val countIn: Int,
    val goalReached: Boolean,
)
