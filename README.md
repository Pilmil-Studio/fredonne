# Fredonne

<p align="center">
  <img src="docs/marketing/out/fr/readme_banner.png" alt="Fredonne — Offline melody notebook and transposer." width="100%">
</p>

Fredonne is a free, open-source, offline melody editor and transposer for Android (with shared Kotlin Multiplatform code for iOS). Write a 1- or 2-voice melody, listen back with acoustic samples, transpose instantly for Bb, Eb, F or C instruments, switch to dark music-stand mode with page-turn pedal support, and export clean MusicXML (`.musicxml` / `.mxl`), MIDI, PDF and ABC files.

No account, no ads, no trackers and no Internet permission.

- **Website:** [fredonne.pilmil.org](https://fredonne.pilmil.org/) · [English](https://fredonne.pilmil.org/en/)
- **Google Play:** [Install Fredonne](https://play.google.com/store/apps/details?id=fr.fredonne.app) · [Latest APK](https://github.com/Pilmil-Studio/fredonne/releases/latest)
- **Privacy:** [docs/confidentialite.html](https://fredonne.pilmil.org/confidentialite.html) · [English](https://fredonne.pilmil.org/en/privacy.html)
- **License:** [MPL-2.0](LICENSE)

## Highlights

- **1- or 2-voice melody editor:** notes, rests, accidentals, dotted rhythms, lyrics, breath marks, key and time signatures, tempo, undo/redo and automatic saving.
- **20 instruments & smart transposition:** flute, oboe, clarinet, saxophones, trumpet, French horn, trombone, violin, Celtic and pedal harps, guitar, bass, double bass and four voices, with range checks and octave-shift suggestions.
- **Rehearsal & music stand:** loop playback, adjustable speed, metronome, tap tempo, chromatic tuner (440/442 Hz), dark stand mode, Bluetooth page-turn pedal support and ensemble sharing via QR code, `.zip` or multi-part PDF book.
- **Input & open formats:** hum-to-write dictation, local camera staff scan, and import/export for MusicXML, compressed `.mxl`, MIDI, vector PDF and ABC notation.
- **6 languages:** English, French, Spanish, German, Italian and Portuguese.

## Privacy

Fredonne declares no Internet permission. Optional microphone access is used locally for the tuner and hum-to-write dictation; optional camera access is used locally for QR codes and staff scanning. Nothing is recorded or uploaded.

## Build and tests

```sh
git submodule update --init --recursive
./gradlew :core:music:jvmTest :shared:testDebugUnitTest :app:testDebugUnitTest :app:lintDebug
```

iOS tests (`:core:music:iosSimulatorArm64Test`) run on macOS CI.

## Guides

[Mode d’emploi](https://fredonne.pilmil.org/guides.html) · [User guides](https://fredonne.pilmil.org/en/guides.html)
