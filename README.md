# Fredonne

<p align="center">
  <img src="docs/marketing/out/fr/readme_banner.png" alt="Fredonne — Vos mélodies en poche, sans Internet." width="100%">
</p>

Fredonne is a free, open-source, offline melody editor for Android. Write a single-voice melody, hear it and transpose it for B-flat, E-flat or F instruments. It supports MusicXML, MIDI, PDF and ABC export, without an account.

Version 1.0 (`v1.0.8`) is published for Android; the iOS shell is incomplete. The interface is currently in French.

- **Website:** https://pilmil-studio.github.io/fredonne/
- **Download:** [Latest Android APK](https://github.com/Pilmil-Studio/fredonne/releases/latest)
- **Design notes:** [docs/conception.md](docs/conception.md)
- **Documentation:** [documentation/](documentation/)
- **Build and tests:** `./gradlew :core:music:jvmTest :shared:testDebugUnitTest :app:testDebugUnitTest :app:lintDebug`
- **License:** [MPL-2.0](LICENSE)

The project uses Kotlin Multiplatform and Compose Multiplatform.
