package com.travja.tactus.settings

import com.travja.tactus.haptics.VibrationTiming
import com.travja.tactus.library.Library
import com.travja.tactus.library.Preset
import com.travja.tactus.practice.PracticeSettings
import com.travja.tactus.practice.SilentSettings
import com.travja.tactus.rhythm.Rhythm
import com.travja.tactus.sound.LayerSound
import com.travja.tactus.sound.Pitch
import com.travja.tactus.sound.SoundSettings
import com.travja.tactus.sound.SoundType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SoundUpgradeTest {
    private val old = SoundSettings(
        normal = LayerSound(SoundType.CLICK, Pitch.MID, 0.85f),
        soft = LayerSound(SoundType.CLICK, Pitch.MID, 0.6f),
    )

    @Test fun `old default beat sounds move to the new defaults, in settings and presets`() {
        val saved = SavedSettings(
            sounds = old,
            library = Library(listOf(Preset("a", "A", 100, Rhythm.of(4, 4), old, PracticeSettings()))),
        )
        val back = SettingsCodec.decode(SettingsCodec.encode(saved))
        assertEquals(SoundSettings(), back.sounds)
        assertEquals(SoundSettings(), back.library.presets.single().sounds)
    }

    @Test fun `sounds the user chose are kept`() {
        val custom = old.copy(normal = LayerSound(SoundType.WOODBLOCK, Pitch.MID, 0.85f))
        val back = SettingsCodec.decode(SettingsCodec.encode(SavedSettings(sounds = custom)))
        assertEquals(custom.normal, back.sounds.normal)
        assertEquals(SoundSettings().soft, back.sounds.soft)
    }

    @Test fun `new defaults separate beats from subdivisions clearly`() {
        val s = SoundSettings()
        assertTrue(s.normal.gain / s.soft.gain >= 3f) // about 10 dB
        assertTrue(s.soft.pitch != s.normal.pitch)
    }

    @Test fun `silent settings clamp and only run when enabled`() {
        assertNull(SilentSettings(enabled = false).toProgram())
        val p = SilentSettings(enabled = true, playMeasures = 0, silentMeasures = 99).toProgram()!!
        assertEquals(1, p.playMeasures)
        assertEquals(SilentSettings.MAX_MEASURES, p.silentMeasures)
    }

    @Test fun `downbeats buzz harder and buzzes stay short at fast tempos`() {
        val down = VibrationTiming.buzz(isMeasureStart = true, isCountIn = false, pulseSeconds = 0.5, strength = 1f)
        val beat = VibrationTiming.buzz(isMeasureStart = false, isCountIn = false, pulseSeconds = 0.5, strength = 1f)
        assertTrue(down.amplitude > beat.amplitude && down.millis > beat.millis)
        val fast = VibrationTiming.buzz(isMeasureStart = true, isCountIn = false, pulseSeconds = 0.06, strength = 1f)
        assertTrue(fast.millis <= 24)
        assertEquals(0.5f * 0.55f, VibrationTiming.buzz(false, false, 0.5, 0.5f).amplitude, 1e-6f)
    }
}
