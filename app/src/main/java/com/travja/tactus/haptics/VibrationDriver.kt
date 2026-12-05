package com.travja.tactus.haptics

import android.content.Context
import android.media.AudioAttributes
import android.os.Build
import android.os.Process
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.travja.tactus.audio.MetronomeEngine
import com.travja.tactus.flash.FlashLogic
import com.travja.tactus.flash.FlashMode
import java.util.concurrent.locks.LockSupport
import kotlin.math.roundToInt

/**
 * Vibrates in time with the metronome. Like the camera flash, it runs its own thread and
 * reads the pulses the sequencer has decided ahead of the speaker, firing each buzz
 * slightly early to cover the motor's lag.
 */
class VibrationDriver(context: Context, private val engine: MetronomeEngine) {
    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= 31) {
        context.getSystemService(VibratorManager::class.java)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION") context.getSystemService(Vibrator::class.java)
    }

    val available: Boolean get() = vibrator?.hasVibrator() == true
    val canVaryStrength: Boolean get() = vibrator?.hasAmplitudeControl() == true

    @Volatile var settings = VibrationSettings()

    @Volatile private var running = false
    private var thread: Thread? = null

    fun start() {
        if (running || !available) return
        running = true
        thread = Thread(::loop, "TactusVibration").apply { start() }
    }

    fun stop() {
        if (!running) return
        running = false
        thread?.let {
            LockSupport.unpark(it)
            it.join(300)
        }
        thread = null
        vibrator?.cancel()
    }

    private fun loop() {
        Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_DISPLAY)
        var lastFrame = Long.MIN_VALUE
        while (running) {
            val s = settings
            if (s.mode == FlashMode.OFF) {
                LockSupport.parkNanos(20_000_000L)
                continue
            }
            val e = engine.nextPulseAfter(lastFrame) { FlashLogic.matches(s.mode, it) }
            val play = e?.let { engine.nanosAtFrame(it.frame) }
            if (e == null || play == null) {
                LockSupport.parkNanos(5_000_000L)
                continue
            }
            val wait = play - VibrationTiming.LATENCY_MS * 1_000_000L - System.nanoTime()
            when {
                wait > 2_000_000L -> LockSupport.parkNanos(minOf(wait, 20_000_000L))
                wait < -VibrationTiming.LATE_LIMIT_NANOS -> lastFrame = e.frame
                else -> {
                    lastFrame = e.frame
                    val pulseSeconds = e.pulse.duration * 60.0 / e.bpm
                    buzz(VibrationTiming.buzz(e.pulse.isMeasureStart, e.pulse.isCountIn, pulseSeconds, s.strength))
                }
            }
        }
    }

    private fun buzz(b: VibrationTiming.Buzz) {
        val v = vibrator ?: return
        val amplitude = if (canVaryStrength) (b.amplitude * 255).roundToInt().coerceIn(1, 255) else VibrationEffect.DEFAULT_AMPLITUDE
        val effect = VibrationEffect.createOneShot(b.millis, amplitude)
        runCatching {
            if (Build.VERSION.SDK_INT >= 33) {
                v.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_MEDIA))
            } else {
                @Suppress("DEPRECATION")
                v.vibrate(effect, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build())
            }
        }
    }
}
