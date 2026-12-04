package com.travja.tactus.settings

import com.travja.tactus.audio.Accent
import com.travja.tactus.flash.FlashMode
import com.travja.tactus.flash.FlashSettings
import com.travja.tactus.rhythm.Rhythm
import com.travja.tactus.rhythm.Subdivision
import com.travja.tactus.sound.Pitch
import com.travja.tactus.sound.SoundType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SettingsTest {
    @Test fun `settings survive a round trip`() {
        val base = SavedSettings()
        val s = SavedSettings(
            bpm = 87,
            rhythm = Rhythm.of(7, 8).withSubdivision(Subdivision.PerUnit).withAccent(3, Accent.MUTE),
            sounds = base.sounds.copy(soft = base.sounds.soft.copy(type = SoundType.HIHAT, pitch = Pitch.LOW)),
            flash = FlashSettings(mode = FlashMode.BEAT, offsetMs = -40),
            flashWarningAccepted = true,
        )
        assertEquals(s, SettingsCodec.decode(SettingsCodec.encode(s)))
        val compound = s.copy(rhythm = Rhythm.of(6, 8).withSubdivision(Subdivision.PerBeat(3)))
        assertEquals(compound, SettingsCodec.decode(SettingsCodec.encode(compound)))
    }

    @Test fun `bad or missing settings fall back to defaults`() {
        assertEquals(SavedSettings(), SettingsCodec.decode(null))
        assertEquals(SavedSettings(), SettingsCodec.decode("not json"))
        assertEquals(SavedSettings(bpm = 90), SettingsCodec.decode("""{"bpm":90,"someFutureField":1}"""))
    }

    @Test fun `tap tempo averages recent taps and resets after a pause`() {
        val t = TapTempo()
        val ms = 1_000_000L
        assertNull(t.tap(0))
        assertEquals(120, t.tap(500 * ms))
        assertEquals(120, t.tap(1000 * ms))
        assertEquals(110, t.tap(1000 * ms + 636 * ms)) // average of 500, 500, 636 ms
        assertNull(t.tap(10_000 * ms))                  // long pause: start over
        assertEquals(60, t.tap(11_000 * ms))
    }
}
