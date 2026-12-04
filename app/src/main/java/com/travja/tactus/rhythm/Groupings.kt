package com.travja.tactus.rhythm

object Groupings {
    /** The usual way to feel [numerator]/[unit]. */
    fun default(numerator: Int, unit: Int): List<Int> = when {
        unit <= 4 || numerator <= 4 -> List(numerator) { 1 }
        numerator % 3 == 0 -> List(numerator / 3) { 3 }               // 6/8, 9/8, 12/8
        numerator % 2 == 0 -> List(numerator / 2) { 2 }
        else -> List((numerator - 3) / 2) { 2 } + 3                    // 5/8 = 2+3, 7/8 = 2+2+3
    }

    /** Groupings to offer: the default, one beat per note, then splits into 2s and 3s. */
    fun options(numerator: Int, unit: Int, max: Int = 12): List<List<Int>> {
        val result = LinkedHashSet<List<Int>>()
        result += default(numerator, unit)
        result += List(numerator) { 1 }
        compositions(numerator).sortedBy { it.size }.forEach { result += it }
        return result.take(max)
    }

    /** All ordered ways to write [n] as a sum of 2s and 3s. */
    fun compositions(n: Int): List<List<Int>> {
        if (n == 0) return listOf(emptyList())
        val out = mutableListOf<List<Int>>()
        for (part in intArrayOf(2, 3)) {
            if (part <= n) compositions(n - part).forEach { out += listOf(part) + it }
        }
        return out
    }

    data class Preset(val numerator: Int, val unit: Int) {
        val label get() = "$numerator/$unit"
    }

    val presets = listOf(
        Preset(2, 4), Preset(3, 4), Preset(4, 4), Preset(5, 4),
        Preset(6, 8), Preset(7, 8), Preset(9, 8), Preset(12, 8),
    )
}
