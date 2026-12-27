# Analyse concurrentielle et état de l’art — Fredonne

Document de référence rédigé avant l’exécution du lot d’évolution (25 décembre 2026). Chaque écart est relié à une spécification dédiée et à [ROADMAP.md](../ROADMAP.md).

## Positionnement

Fredonne reste centré sur un parcours complet hors ligne, gratuit, sans compte et sans traceur : fredonner ou jouer une idée, la corriger sur la portée, l’adapter à un instrument transpositeur, la travailler au pupitre et la distribuer à un ensemble via des formats ouverts (MusicXML, `.mxl`, MIDI, ABC, PDF, WAV, QR).

## Matrice comparative factuelle

| Domaine | Références | Forces de l’existant concurrent | État dans Fredonne (`main` @ `31a719d`) | Cible |
|---|---|---|---|---|
| Pupitre et scène | **forScore** (iOS), **MobileSheets** (Android/Windows) | Tourne-page demi-page, zones tactiles gauche/droite, mode concert épuré, défilement auto variable, mode sombre/nuit, listes de concert | Mode pupitre basique avec boucle, vitesse, zoom `A−`/`A+` et métronome visuel ; pas de mode nuit dédié, pas de tourne-page tactile ni de défilement auto, pas de setlists | [pupitre-live-et-pedale.md](pupitre-live-et-pedale.md) |
| Pédales Bluetooth | **forScore**, **MobileSheets**, **Newzik** | Prise en charge universelle HID (`PageUp`/`PageDown`, flèches, volume en option), actions configurables, test de détection | Prototype isolé sur `t3/pedale-changement-page` (`86600a5`), absent de `main`, sans demi-page ni diagnostic ni inversion | [pupitre-live-et-pedale.md](pupitre-live-et-pedale.md) |
| Ensemble et partage | **Newzik**, **forScore** (Cue), apps d’harmonie hors ligne | PDF multi-parties, partage sans friction, QR de session, aperçu des tessitures par instrument | Export séquentiel cassé sur Android (`ACTION_SEND` empilé), 6 vents figés sans aperçu de tessiture ni PDF groupé ni `.mxl`/`.zip` exportables | [partage-ensemble-et-bibliotheque.md](partage-ensemble-et-bibliotheque.md) |
| Notation mobile | **MuseScore**, **Flat.io**, **Notion Mobile**, **StaffPad**, **Maestro** | Transposition fluide, UI lisible sans surcharge, clavier réactif, gravure complète (liaisons, nuances, articulations, reprises, accords, triolets) | 2 voix, Bravura partiel, Gourlay ; têtes ovales non inclinées, ronde pointée buggée, clavier déclenché au relâchement sans haptique, pas de liaisons/nuances/articulations/accords/reprises/triolets | [correction-gamme-douce.md](correction-gamme-douce.md) |
| Dictée et transcription | **ScoreCloud**, pipeline AMT moderne | Audio brut conservé pour ré-analyse non destructive, confiance par note, détection tempo/tonalité, comparaison chant/partition | YIN + médian + correction d’octave + grille/tempo réglables ; limite 20 s, audio brut jeté après analyse, ni confiance par note ni auto-détection de tonalité/tempo | [recherche-dictee.md](recherche-dictee.md) et lots P1 1.2 |
| Orthographe & contrôle de gamme | **Dorico**, **Sibelius** (alerte contextuelle) | Détection enharmonique contextuelle (PS13), alertes douces non bloquantes plutôt que faux rouges culpabilisants | PS13 + détection Krumhansl-Schmuckler présents mais non reliés au contrôle de gamme ; aucune alerte douce hors gamme ni action « Ignorer » façon Word | [correction-gamme-douce.md](correction-gamme-douce.md) |

## Synthèse de l’état de l’art retenue

1. **Transcription monophonique non destructive à double couche** : garder les échantillons PCM en mémoire vive le temps du dialogue pour permettre la ré-écoute comparative chant/restitution et le recalcul (grille, sensibilité, durée minimale) sans rechanter, en signalant les notes incertaines et en proposant tonalité/tempo détectés sans jamais écraser le travail du musicien.
2. **Gravure SMuFL et contrôle théorique non intrusif** : contours Bravura, espacement logarithmique de Gourlay (1987), orthographe contextuelle Meredith PS13 (2006), détection de tonalité Krumhansl-Schmuckler (1990), et soulignement doux hors gamme tolérant la sensible et le 6e degré mélodique en mineur, avec suppression explicite par note ou par classe de hauteur (« Ignorer »).
3. **Ergonomie mobile et accessibilité WCAG 2.2 AA** : cibles tactiles `>= 48 dp`, schémas Material 3 complets sans violet résiduel, contrastes mesurés (`>= 4,5:1` texte, `>= 3:1` bordures actives), mise en page guidée par la taille de fenêtre (`Compact`/`Medium`/`Expanded`), support `fontScale = 2.0`, clavier tactile immédiat à `awaitFirstDown` avec haptique et glissando.
4. **Pupitre basse lumière et contrôle mains libres** : palette nocturne dédiée avec barres système accordées, curseur interpolé hors `EditorState` (pas d’autosave ni de `Verifier.check` pendant la lecture), lookahead de défilement, support HID Bluetooth multi-modes et widget de diagnostic.
5. **Distribution d’ensemble hors ligne** : PDF multi-parties unique, archive `.zip` pure Kotlin (`ZipWriter`) et export `.mxl`, partage multiple natif (`ACTION_SEND_MULTIPLE` / multi-URL iOS), aperçu préalable des tessitures/octaves, ouverture directe depuis les gestionnaires de fichiers (`ACTION_VIEW` / `CFBundleDocumentTypes`).

## Tableau des écarts traités

| Écart | Spécification | Modules touchés |
|---|---|---|
| Fuite violet M3, contrastes, cibles `< 48 dp`, `Thread.sleep` audio, fluidité `playMelody`, I/O UI | Audit UX/UI et issues #29–#35 | `shared` (`Theme.kt`, `FredonnePalette.kt`, `TonePlayer.android.kt`, `StaffCanvas.kt`, `FredonneApp.kt`) |
| Correction de gamme douce, « Ignorer » par note/morceau, gravure et expressivité | [correction-gamme-douce.md](correction-gamme-douce.md) | `core/music` (`Melody.kt`, `ChordSymbol.kt`, `ScaleCheck.kt`, `Verifier.kt`, `MusicXmlCodec.kt`, `MidiCodec.kt`, `ScorePdfGenerator.kt`), `shared` (`EditorState.kt`, `VerifierBar.kt`, `StaffCanvas.kt`, `DurationToolbar.kt`, `ToneSynthesizer.kt`) |
| Pupitre nocturne, tourne-page tactile, défilement auto, pédale HID Bluetooth | [pupitre-live-et-pedale.md](pupitre-live-et-pedale.md) | `core/music` (`PlaybackCursor.kt`), `shared` (`PageTurner.kt`, `PupitreScreen.kt`, `SaveStatus.kt`, `FredonnePrefs*.kt`), `app` (`AndroidManifest.xml`) |
| Dictée 60 s, confiance par note, auto-tonalité/tempo, comparaison voix, exercices et hub Répéter | [recherche-dictee.md](recherche-dictee.md), [outils-repetition.md](outils-repetition.md) | `core/music` (`AudioMelodyTranscriber.kt`, `PracticeExercises.kt`), `shared` (`HumCapture.kt`, `HumDialog.kt`, `RehearsalDialog.kt`, `PlayAlongDialog.kt`) |
| Partage ensemble, `.zip`/`.mxl`, PDF livre, ouverture fichier OS, bibliothèque/favoris/setlists | [partage-ensemble-et-bibliotheque.md](partage-ensemble-et-bibliotheque.md) | `core/music` (`ZipWriter.kt`, `MxlArchive.kt`, `ScorePdfGenerator.kt`), `shared` (`FormatsDialog.kt`, `ScoreExporter*.kt`, `ScoreLibraryScreen.kt`, `SessionStore.kt`), `app`/`iosApp` |
| Scripts E2E émulateur économes en jetons | Vague 5 | `scripts/e2e/flows/*.yaml`, `scripts/e2e/run_e2e.py` |
