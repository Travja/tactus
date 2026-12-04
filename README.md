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
- Practice mode: step the tempo from a start to a goal, a set number of runs per tempo, with a
  count-in before every run — and confetti when you reach the goal
- Background playback with a notification, keeps the screen awake, remembers your settings

## Building

Requires JDK 17+ and the Android SDK (platform 35).

```sh
./gradlew assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

## Tests

```sh
./gradlew testDebugUnitTest
```

Runs the timing and rhythm tests, and renders screenshots of the main screen
(via Robolectric and Roborazzi, no device needed) to `app/build/outputs/roborazzi/`.

## License

MIT
