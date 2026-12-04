package com.travja.tactus.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import com.github.takahirom.roborazzi.captureRoboImage
import com.travja.tactus.audio.Accent
import com.travja.tactus.rhythm.Rhythm
import com.travja.tactus.rhythm.Subdivision
import com.travja.tactus.sound.LayerSound
import com.travja.tactus.sound.Pitch
import com.travja.tactus.sound.SoundSettings
import com.travja.tactus.sound.SoundType
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Renders the screen on the JVM (no device needed) so layout changes can be checked.
 * Images are written to app/build/outputs/roborazzi/.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class MetronomeScreenshotTest {

    private fun snap(name: String, state: MetronomeState, active: Int = -1, sheet: Boolean = false) {
        captureRoboImage("build/outputs/roborazzi/$name.png") {
            Themed { MetronomeContent(state, active, MetronomeActions(), showTimeSignatureInitially = sheet) }
        }
    }

    @Composable
    private fun Themed(content: @Composable () -> Unit) {
        MaterialTheme(colorScheme = darkColorScheme()) { Surface(content = content) }
    }

    @Test fun fourFourQuarters() = snap("4-4_quarters", MetronomeState(rhythm = Rhythm.of(4, 4)), active = 2)

    @Test fun fourFourTriplets() = snap(
        "4-4_triplets",
        MetronomeState(rhythm = Rhythm.of(4, 4).withSubdivision(Subdivision.PerBeat(3))),
        active = 4,
    )

    @Test fun sixEightEighths() = snap(
        "6-8_eighths",
        MetronomeState(bpm = 72, rhythm = Rhythm.of(6, 8).withSubdivision(Subdivision.PerBeat(3))),
        active = 3,
    )

    @Test fun sevenEightCustomAccents() = snap(
        "7-8_accents",
        MetronomeState(
            bpm = 280,
            rhythm = Rhythm.of(7, 8).withSubdivision(Subdivision.PerUnit)
                .withAccent(3, Accent.MUTE).withAccent(4, Accent.STRONG),
        ),
        active = 0,
    )

    @Test fun fourFourSextuplets() = snap(
        "4-4_sextuplets",
        MetronomeState(rhythm = Rhythm.of(4, 4).withSubdivision(Subdivision.PerBeat(6))),
        active = 7,
    )

    @Test fun timeSignatureSheet() {
        captureRoboImage("build/outputs/roborazzi/time-signature.png") {
            Themed { TimeSignatureContent(Rhythm.of(7, 8), { _, _ -> }, {}) }
        }
    }

    @Test fun soundSheet() {
        val settings = SoundSettings(
            accent = LayerSound(SoundType.COWBELL, Pitch.HIGH, 1f),
            normal = LayerSound(SoundType.WOODBLOCK, Pitch.MID, 0.8f),
            soft = LayerSound(SoundType.HIHAT, Pitch.MID, 0.5f),
        )
        captureRoboImage("build/outputs/roborazzi/sounds.png") {
            Themed { SoundContent(settings, { _, _ -> }, {}) }
        }
    }
}
