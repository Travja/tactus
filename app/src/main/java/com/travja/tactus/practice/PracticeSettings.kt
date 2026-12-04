package com.travja.tactus.practice

import com.travja.tactus.audio.PracticeProgram
import com.travja.tactus.rhythm.Rhythm
import kotlinx.serialization.Serializable

/**
 * A practice routine: play a phrase [runsPerTempo] times at each tempo from [startBpm] up to
 * [goalBpm] in steps of [stepBpm], with a count-in of [countInBeats] before every run.
 * Tempos are in the same note value as the main tempo.
 */
@Serializable
data class PracticeSettings(
    val startBpm: Int = 80,
    val goalBpm: Int = 120,
    val stepBpm: Int = 5,
    val runsPerTempo: Int = 2,
    val phraseMeasures: Int = 4,
    val countInBeats: Int = 4,
) {
    /** Clamp everything into range; the goal is never slower than the start. */
    fun normalized(minBpm: Int, maxBpm: Int): PracticeSettings {
        val start = startBpm.coerceIn(minBpm, maxBpm)
        return copy(
            startBpm = start,
            goalBpm = goalBpm.coerceIn(start, maxBpm),
            stepBpm = stepBpm.coerceIn(1, MAX_STEP),
            runsPerTempo = runsPerTempo.coerceIn(1, MAX_RUNS),
            phraseMeasures = phraseMeasures.coerceIn(1, MAX_MEASURES),
            countInBeats = countInBeats.coerceIn(0, MAX_COUNT_IN),
        )
    }

    fun toProgram() = PracticeProgram(
        startBpm.toDouble(), goalBpm.toDouble(), stepBpm.toDouble(), runsPerTempo, phraseMeasures, countInBeats,
    )

    /** Every tempo the routine plays, in order. */
    fun tempos(): List<Int> = buildList {
        var t = startBpm
        while (t < goalBpm) {
            add(t)
            t += stepBpm
        }
        add(goalBpm)
    }

    /** Seconds until the goal tempo's runs are done. */
    fun secondsToGoal(rhythm: Rhythm): Double {
        val measureBeats = rhythm.pulses().sumOf { it.duration }
        val beatsPerRun = countInBeats + phraseMeasures * measureBeats
        return tempos().sumOf { runsPerTempo * beatsPerRun * 60.0 / it }
    }

    companion object {
        const val MAX_STEP = 50
        const val MAX_RUNS = 20
        const val MAX_MEASURES = 64
        const val MAX_COUNT_IN = 16
    }
}
