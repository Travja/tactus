package com.travja.tactus.ui

import androidx.compose.material3.Surface
import com.travja.tactus.ui.theme.TactusTheme
import androidx.compose.runtime.Composable
import com.github.takahirom.roborazzi.captureRoboImage
import com.travja.tactus.audio.Accent
import com.travja.tactus.flash.FlashMode
import com.travja.tactus.playback.MetronomeState
import com.travja.tactus.audio.PracticePosition
import com.travja.tactus.practice.PracticeSettings
import com.travja.tactus.sound.SoundLayer
import com.travja.tactus.flash.FlashSettings
import com.travja.tactus.flash.FlashStyle
import com.travja.tactus.flash.TorchSettings
import com.travja.tactus.rhythm.Rhythm
import com.travja.tactus.rhythm.Subdivision
import com.travja.tactus.sound.LayerSound
import com.travja.tactus.sound.Pitch
import com.travja.tactus.sound.SoundSettings
import com.travja.tactus.sound.SoundType
import com.travja.tactus.library.Library
import com.travja.tactus.library.LibraryFile
import com.travja.tactus.library.Preset
import com.travja.tactus.library.Setlist
import com.travja.tactus.library.SetlistPosition
import com.travja.tactus.practice.SilentSettings
import com.travja.tactus.haptics.VibrationSettings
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

    private fun snap(
        name: String,
        state: MetronomeState,
        active: Int = -1,
        flash: Float = 0f,
        flashAccent: Accent? = null,
        practice: PracticePosition? = null,
        measure: Float = -1f,
        dark: Boolean = true,
        silentNow: Boolean = false,
    ) {
        captureRoboImage("build/outputs/roborazzi/$name.png") {
            Themed(dark) {
                MetronomeContent(
                    state, active, MetronomeActions(),
                    flashStrength = { flash }, flashAccent = { flashAccent },
                    measurePosition = { measure }, beatGlow = { if (active >= 0) 0.6f else 0f },
                    practicePosition = practice,
                    silentNow = silentNow,
                )
            }
        }
    }

    @Composable
    private fun Themed(dark: Boolean = true, content: @Composable () -> Unit) {
        TactusTheme(darkTheme = dark) { Surface(content = content) }
    }

    @Test fun fourFourQuarters() = snap("4-4_quarters", MetronomeState(rhythm = Rhythm.of(4, 4)), active = 2, measure = 0.56f)

    @Test fun fourFourLight() = snap(
        "4-4_light", MetronomeState(rhythm = Rhythm.of(4, 4).withSubdivision(Subdivision.PerBeat(2))),
        active = 0, measure = 0.04f, dark = false,
    )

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

    @Test fun soundSheetFocused() {
        captureRoboImage("build/outputs/roborazzi/sounds-focused.png") {
            Themed { SoundContent(SoundSettings(), { _, _ -> }, {}, focus = SoundLayer.NORMAL) }
        }
    }

    @Test fun flashSheet() {
        captureRoboImage("build/outputs/roborazzi/flash.png") {
            Themed {
                FlashContent(
                    FlashSettings(mode = FlashMode.BEAT, offsetMs = 35), {},
                    torch = TorchSettings(mode = FlashMode.MEASURE, strength = 0.6f, offsetMs = -20),
                    torchAvailable = true, torchCanDim = true,
                )
            }
        }
    }

    @Test fun flashFullAccent() = snap(
        "flash-full",
        MetronomeState(rhythm = Rhythm.of(4, 4), flash = FlashSettings(mode = FlashMode.BEAT), playing = true),
        active = 0, flash = 0.8f, flashAccent = Accent.STRONG,
    )

    @Test fun flashBorder() = snap(
        "flash-border",
        MetronomeState(
            rhythm = Rhythm.of(4, 4),
            flash = FlashSettings(mode = FlashMode.BEAT, style = FlashStyle.BORDER),
            playing = true,
        ),
        active = 1, flash = 1f, flashAccent = Accent.NORMAL,
    )

    @Test fun practiceSheet() {
        captureRoboImage("build/outputs/roborazzi/practice-sheet.png") {
            Themed { PracticeContent(PracticeSettings(), Rhythm.of(4, 4), active = false, onChange = {}, onStart = {}) }
        }
    }

    @Test fun practiceRunning() = snap(
        "practice-running",
        MetronomeState(rhythm = Rhythm.of(4, 4), practiceActive = true, playing = true),
        active = 2,
        practice = PracticePosition(bpm = 95.0, run = 2, measure = 3, countIn = 0, goalReached = false),
    )

    @Test fun practiceCountIn() = snap(
        "practice-countin",
        MetronomeState(rhythm = Rhythm.of(6, 8), practiceActive = true, playing = true),
        practice = PracticePosition(bpm = 100.0, run = 1, measure = 0, countIn = 3, goalReached = false),
    )

    @Test fun celebration() {
        captureRoboImage("build/outputs/roborazzi/celebration.png") {
            Themed {
                MetronomeContent(
                    MetronomeState(rhythm = Rhythm.of(4, 4), practiceActive = true, playing = true),
                    0, MetronomeActions(),
                    practicePosition = PracticePosition(120.0, 1, 2, 0, goalReached = true),
                )
                Celebration(goalBpm = 120, onKeepGoing = {}, onEnd = {}, seconds = 1.6f)
            }
        }
    }

    private val sampleLibrary: Library = run {
        fun p(id: String, name: String, bpm: Int, rhythm: Rhythm) =
            Preset(id, name, bpm, rhythm, SoundSettings(), PracticeSettings())
        Library(
            presets = listOf(
                p("a", "Amazing Grace", 76, Rhythm.of(3, 4)),
                p("b", "Danny Boy", 66, Rhythm.of(4, 4).withSubdivision(Subdivision.PerBeat(2))),
                p("c", "Irish Jig", 112, Rhythm.of(6, 8).withSubdivision(Subdivision.PerBeat(3))),
                p("d", "Take Five", 172, Rhythm.of(5, 4)),
                p("e", "Scales warm-up", 92, Rhythm.of(4, 4).withSubdivision(Subdivision.PerBeat(4))),
            ),
            setlists = listOf(
                Setlist("s1", "Sunday service", listOf("a", "b", "c")),
                Setlist("s2", "Recital", listOf("d", "e")),
                Setlist("s3", "Ideas", emptyList()),
            ),
        )
    }

    private fun stateWith(presetId: String, edited: Boolean = false, setlist: SetlistPosition? = null): MetronomeState {
        val p = sampleLibrary.preset(presetId)!!
        return MetronomeState(
            bpm = if (edited) p.bpm + 4 else p.bpm, rhythm = p.rhythm, library = sampleLibrary,
            loadedPresetId = presetId, setlistPosition = setlist,
        )
    }

    private fun library(name: String, state: MetronomeState, tab: Int = 0, setlistId: String? = null) {
        captureRoboImage("build/outputs/roborazzi/$name.png") {
            Themed { LibraryContent(state, LibraryActions(), onDone = {}, initialTab = tab, initialSetlistId = setlistId) }
        }
    }

    @Test fun libraryPresets() = library("library-presets", stateWith("c", edited = true))

    @Test fun libraryEmpty() = library("library-empty", MetronomeState())

    @Test fun librarySetlists() = library(
        "library-setlists", stateWith("b", setlist = SetlistPosition("s1", 1)), tab = 1,
    )

    @Test fun setlistDetail() = library(
        "setlist-detail", stateWith("b", setlist = SetlistPosition("s1", 1)), setlistId = "s1",
    )

    @Test fun mainWithSetlist() = snap("main-setlist", stateWith("b", setlist = SetlistPosition("s1", 1)), active = 1)

    @Test fun mainWithEditedPreset() = snap("main-preset-edited", stateWith("d", edited = true), active = 0)

    @Test fun importDialog() {
        val incoming = LibraryFile(
            name = "Sunday service",
            presets = listOf(sampleLibrary.presets[0].copy(bpm = 80), sampleLibrary.presets[1].copy(id = "new1", name = "Be Thou My Vision")),
            setlists = listOf(Setlist("new-s", "Sunday service", listOf("a", "new1"))),
        )
        captureRoboImage("build/outputs/roborazzi/import-dialog.png") {
            Themed { ImportDialog(incoming, sampleLibrary, onConfirm = {}, onDismiss = {}) }
        }
    }

    @Test fun silentMeasure() = snap(
        "silent-measure",
        MetronomeState(rhythm = Rhythm.of(4, 4), silent = SilentSettings(enabled = true, playMeasures = 2, silentMeasures = 2), playing = true),
        active = 1, measure = 0.3f, silentNow = true,
    )

    @Test fun practiceSheetWithSilent() {
        captureRoboImage("build/outputs/roborazzi/practice-sheet-silent.png") {
            Themed {
                PracticeContent(
                    PracticeSettings(), Rhythm.of(4, 4), active = false, onChange = {}, onStart = {},
                    silent = SilentSettings(enabled = true, playMeasures = 4, silentMeasures = 2),
                )
            }
        }
    }

    @Test fun flashSheetVibration() {
        captureRoboImage("build/outputs/roborazzi/flash-vibration.png") {
            Themed {
                FlashContent(
                    FlashSettings(), onChange = {}, torchAvailable = true,
                    vibration = VibrationSettings(mode = FlashMode.BEAT, strength = 0.8f),
                )
            }
        }
    }
}
