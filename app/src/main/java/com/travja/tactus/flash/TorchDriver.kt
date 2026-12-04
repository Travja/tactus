package com.travja.tactus.flash

import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Build
import android.os.Process
import android.util.Log
import com.travja.tactus.audio.MetronomeEngine
import java.util.concurrent.locks.LockSupport
import kotlin.math.roundToInt

/**
 * Blinks the camera flash in time with the metronome. Runs its own thread, which looks at
 * the pulses the sequencer has decided (up to its lookahead ahead of the speaker) and
 * switches the torch early enough to cover the LED's lag.
 */
class TorchDriver(context: Context, private val engine: MetronomeEngine) {
    private val cameras = context.getSystemService(CameraManager::class.java)
    private val cameraId: String? = findTorchCamera()
    private val maxStrength: Int = cameraId?.let(::strengthLevels) ?: 1

    val available: Boolean get() = cameraId != null
    val canDim: Boolean get() = maxStrength > 1

    @Volatile var settings = TorchSettings()

    /** Called (on the torch thread) if the torch cannot be used, e.g. the camera is busy. */
    @Volatile var onError: ((String) -> Unit)? = null

    @Volatile private var running = false
    private var thread: Thread? = null

    fun start() {
        if (running || cameraId == null) return
        running = true
        thread = Thread(::loop, "TactusTorch").apply { start() }
    }

    fun stop() {
        if (!running) return
        running = false
        thread?.let {
            LockSupport.unpark(it)
            it.join(300)
        }
        thread = null
        setTorch(false)
    }

    private fun loop() {
        Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_DISPLAY)
        var lastFrame = Long.MIN_VALUE
        var lastOff = 0L
        try {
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
                val pulseNanos = (e.pulse.duration * 60.0 / e.bpm * 1e9).toLong()
                when (val a = TorchTiming.decide(System.nanoTime(), play, pulseNanos, s.offsetMs, lastOff)) {
                    is TorchTiming.Action.Wait -> LockSupport.parkNanos(a.nanos)
                    TorchTiming.Action.Skip -> lastFrame = e.frame
                    is TorchTiming.Action.Fire -> {
                        lastFrame = e.frame
                        if (!setTorch(true, s.strength)) return
                        LockSupport.parkNanos(a.onNanos)
                        setTorch(false)
                        lastOff = System.nanoTime()
                    }
                }
            }
        } finally {
            setTorch(false)
        }
    }

    /** Returns false if the torch could not be used. */
    private fun setTorch(on: Boolean, strength: Float = 1f): Boolean {
        val id = cameraId ?: return false
        return try {
            if (on && canDim && Build.VERSION.SDK_INT >= 33) {
                cameras.turnOnTorchWithStrengthLevel(id, (strength * maxStrength).roundToInt().coerceIn(1, maxStrength))
            } else {
                cameras.setTorchMode(id, on)
            }
            true
        } catch (e: Exception) {
            Log.w("TactusTorch", "Torch unavailable", e)
            running = false
            if (on) onError?.invoke("The camera flash is in use by another app.")
            false
        }
    }

    private fun findTorchCamera(): String? = try {
        val withFlash = cameras.cameraIdList.filter {
            cameras.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        }
        // Prefer the back camera's flash.
        withFlash.firstOrNull {
            cameras.getCameraCharacteristics(it).get(CameraCharacteristics.LENS_FACING) ==
                CameraCharacteristics.LENS_FACING_BACK
        } ?: withFlash.firstOrNull()
    } catch (e: Exception) {
        null
    }

    private fun strengthLevels(id: String): Int =
        if (Build.VERSION.SDK_INT >= 33) {
            runCatching {
                cameras.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_STRENGTH_MAXIMUM_LEVEL)
            }.getOrNull() ?: 1
        } else 1
}
