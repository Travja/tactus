package com.travja.tactus.settings

import android.content.Context
import com.travja.tactus.flash.FlashSettings
import com.travja.tactus.flash.TorchSettings
import com.travja.tactus.library.Library
import com.travja.tactus.library.SetlistPosition
import com.travja.tactus.practice.PracticeSettings
import com.travja.tactus.rhythm.Rhythm
import com.travja.tactus.sound.SoundSettings
import kotlinx.serialization.Serializable
import com.travja.tactus.haptics.VibrationSettings
import com.travja.tactus.practice.SilentSettings
import kotlinx.serialization.json.Json

/** Everything that is remembered between app launches. */
@Serializable
data class SavedSettings(
    val bpm: Int = 120,
    val rhythm: Rhythm = Rhythm.of(4, 4),
    val sounds: SoundSettings = SoundSettings(),
    val flash: FlashSettings = FlashSettings(),
    val flashWarningAccepted: Boolean = false,
    val practice: PracticeSettings = PracticeSettings(),
    val torch: TorchSettings = TorchSettings(),
    val library: Library = Library(),
    val loadedPresetId: String? = null,
    val setlistPosition: SetlistPosition? = null,
    val silent: SilentSettings = SilentSettings(),
    val vibration: VibrationSettings = VibrationSettings(),
)

object SettingsCodec {
    private val json = Json {
        ignoreUnknownKeys = true   // tolerate settings written by a newer version
        encodeDefaults = true
        coerceInputValues = true   // unknown enum values fall back to defaults
    }

    fun encode(s: SavedSettings): String = json.encodeToString(SavedSettings.serializer(), s)

    /** Never throws: unreadable settings fall back to defaults. */
    fun decode(text: String?): SavedSettings {
        if (text.isNullOrBlank()) return SavedSettings()
        return runCatching {
            val s = json.decodeFromString(SavedSettings.serializer(), text)
            s.copy(
                rhythm = s.rhythm.normalized(),
                sounds = s.sounds.upgraded(),
                library = s.library.copy(presets = s.library.presets.map { p -> p.copy(sounds = p.sounds.upgraded()) }),
            )
        }.getOrDefault(SavedSettings())
    }
}

/** Stores [SavedSettings] as one JSON string in SharedPreferences. */
class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("tactus", Context.MODE_PRIVATE)

    fun load(): SavedSettings = SettingsCodec.decode(prefs.getString(KEY, null))

    fun save(s: SavedSettings) {
        prefs.edit().putString(KEY, SettingsCodec.encode(s)).apply()
    }

    private companion object {
        const val KEY = "settings_v1"
    }
}
