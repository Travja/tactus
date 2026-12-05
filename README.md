# Tactus

A sample-accurate Android metronome.

## Features

- Sample-accurate timing: clicks are placed by counting audio samples, so they never drift
- Tempo 20–400 BPM with slider, ±1/±5 buttons and tap tempo
- Any time signature, with beat grouping for compound and odd meters (6/8 as 3+3, 7/8 as 2+2+3);
  tempo counts the beat (♩. in 6/8) or the small note
- Subdivisions: 8ths, triplets, 16ths, quintuplets, sextuplets (duplets etc. in compound time)
- Per-pulse accents: tap a pulse to cycle strong / normal / soft / mute; long-press to change its sound
- 8 synthesized sounds (click, beep, woodblock, cowbell, clave, hi-hat, rimshot, tick) with
  per-layer pitch and volume
- Screen flash (full screen or border) and camera flash on measures or beats, each with its own
  timing calibration
- Vibrate on measures or beats, with a stronger buzz on the downbeat
- Silent-measure trainer: the click drops out for a few measures while you keep time
- Practice mode: step the tempo from a start to a goal, a set number of runs per tempo, with a
  count-in before every run — and confetti when you reach the goal
- Presets (tempo, rhythm, sounds, practice settings) and setlists you step through with ◀ ▶
- Back up the library to a file, or share it or a single setlist with another phone
  (`.tactus.json` files open straight into Tactus)
- Background playback with a notification, keeps the screen awake, remembers your settings

## Building

Requires JDK 17+ and the Android SDK (platform 35).

```sh
./gradlew assembleRelease
```

The APK is written to `app/build/outputs/apk/release/app-release.apk`.

### Signing

Android only installs an update over an app signed with the same key. To keep
updates installable (and saved presets intact), every build is signed with one
Tactus key when two files sit in the project root:

- `tactus.jks`: the keystore
- `keystore.properties`: `storeFile`, `storePassword`, `keyAlias`, `keyPassword`

Both are git-ignored and must never be committed. Without them the build still
works, but it's signed with that machine's throwaway debug key, and the APK won't
install over an existing Tactus.

## Tests

```sh
./gradlew testDebugUnitTest
```

Runs the timing and rhythm tests, and renders screenshots of the main screen
(via Robolectric and Roborazzi, no device needed) to `app/build/outputs/roborazzi/`.

## License

MIT

Third-party assets:

- Cowbell sample from the [Versilian Community Sample Library](https://github.com/sgossner/VCSL),
  CC0 1.0 (`licenses/VCSL-CC0.txt`)
- [Outfit](https://github.com/Outfitio/Outfit-Fonts) font, SIL Open Font License (`licenses/Outfit-OFL.txt`)
