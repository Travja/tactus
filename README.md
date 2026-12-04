# Tactus

A sample-accurate Android metronome.

## Planned features

- Tempo 20–300 BPM, tap tempo
- Any time signature, with beat grouping for compound and odd meters (6/8 as 3+3, 7/8 as 2+2+3)
- Subdivisions: 8ths, triplets, 16ths, quintuplets, sextuplets
- Per-pulse accents: tap to cycle strong / normal / soft / mute
- Multiple synthesized sounds with separate downbeat, beat and subdivision volumes
- Screen flash and camera flash on measures, beats or subdivisions, with latency calibration
- Background playback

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
