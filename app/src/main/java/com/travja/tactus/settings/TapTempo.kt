package com.travja.tactus.settings

import kotlin.math.roundToInt

/** Works out a tempo from taps: the average of the last few intervals. */
class TapTempo(
    private val maxIntervals: Int = 5,
    private val resetAfterNanos: Long = 2_000_000_000L,
) {
    private val taps = ArrayDeque<Long>()

    /** Record a tap at [nanos]; returns the tempo once there are at least two taps. */
    fun tap(nanos: Long): Int? {
        if (taps.isNotEmpty() && nanos - taps.last() > resetAfterNanos) taps.clear()
        taps.addLast(nanos)
        while (taps.size > maxIntervals + 1) taps.removeFirst()
        if (taps.size < 2) return null
        val avg = (taps.last() - taps.first()).toDouble() / (taps.size - 1)
        return (60_000_000_000.0 / avg).roundToInt()
    }
}
