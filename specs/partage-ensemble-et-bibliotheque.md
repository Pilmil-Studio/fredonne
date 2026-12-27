# Spécification — Partage d’ensemble, formats et bibliothèque

## Objectif

Rendre la distribution de partitions fiable pour un musicien, un professeur ou un ensemble (harmonie, fanfare, chorale) sur Android et iOS, sans réseau ni compte, et doter la bibliothèque de la recherche, des favoris, des dossiers et des listes de concert.

## 1. Export multi-parties et archive `.zip` pure Kotlin

- **`ZipWriter.kt` (`core/music`)** : écrivain ZIP PKZIP pur Kotlin (CRC32 + compression `STORED`, zéro `java.util.zip`), compatible `commonMain` (Android + iOS) et relu directement par `MxlArchive.extractMusicXml`.
- **Export `.mxl`** : `MxlArchive.packMusicXml(xml: String): ByteArray` produit un conteneur MusicXML compressé valide (`META-INF/container.xml` + `score.xml`).
- **Options PDF (`PdfOptions`)** : choix du format de papier (`A4` 595×842 pt ou `LETTER` 612×792 pt) et de la taille des portées (`COMPACT`, `NORMAL`, `LARGE`).
- **PDF unique multi-parties (`ScorePdfGenerator.generateEnsembleBook`)** : rassemble toutes les parties sélectionnées dans un seul PDF paginé, avec titre de la partie, transposition, décalage d’octave choisi et gestion de la voix 2 si présente.
- **Correction du partage multiple Android (`shareMultipleBytes`)** :
  - `ScoreExporter.shareMultipleBytes(files: List<ExportFile>, subject: String, onResult: (ExportResult) -> Unit)`.
  - Android : `Intent.ACTION_SEND_MULTIPLE` avec une seule feuille de partage (corrige le bug qui empilait N `Intent.createChooser`).
  - iOS : `UIActivityViewController` avec la liste complète des URLs locales.
- **Onglet Ensemble dans `FormatsDialog`** :
  - Presets rapides (`Harmonie`, `Quatuor vents`, `Chœur SATB`, `Cordes`) et sélection libre parmi les 20 instruments du catalogue.
  - Aperçu préalable des tessitures et des décalages d’octave recommandés, avec ajustement individuel avant export.
  - 3 actions en un clic : **PDF unique multi-parties** (Enregistrer / Partager), **Archive `.zip`** (PDF + MusicXML de chaque partie), ou **Partager les PDF séparés**.

## 2. Parité des formats, QR et ouverture depuis l’OS

- Tous les noms de fichiers exportés sont dérivés du titre réel de la partition (`sanitizeFileName(state.title)`), et MusicXML/ABC reçoivent `state.title` (et non une chaîne figée).
- Parité **Enregistrer** (`saveBytes` avec MIME dynamique côté Android SAF) et **Partager** (`shareBytes`) pour PDF, MusicXML, `.mxl`, MIDI, ABC, WAV et ZIP.
- Export WAV : prend désormais en charge la voix 2 via `ToneSynthesizer.synthesizeTwoVoices`.
- QR Code : bouton **Plein écran** haute lisibilité pour projection en classe/répétition, `contentDescription` explicite et bouton **Copier le code**.
- Import : le message de résultat (succès, mesures à vérifier après OMR ou import) est affiché via `SnackbarHost` même lorsque `FormatsDialog` se ferme.
- Ouverture système : `intent-filter` `ACTION_VIEW` / `ACTION_SEND` pour `.musicxml`, `.xml`, `.mxl`, `.mid`, `.midi`, `.abc` dans `AndroidManifest.xml` et `CFBundleDocumentTypes` dans `iosApp/Fredonne/Info.plist`.

## 3. Bibliothèque, favoris, dossiers et listes de concert

- **Métadonnées persistées (`ScoreLibraryMeta`)** : `favorites: Set<String>`, `folders: Map<String, String>` et `setlists: List<ConcertSetlist>` stockés dans un fichier dédié à côté de la bibliothèque (`SessionStore.kt`).
- **Interface (`ScoreLibraryScreen.kt`)** :
  - Liste virtualisée (`LazyColumn`) avec champ de recherche (titre, instrument, tonalité).
  - Filtres rapides : `Toutes`, `Favoris`, dossiers créés, et onglet `Listes de concert`.
  - Chaque carte (`mergeDescendants = true`, cibles `>= 48 dp`) affiche titre, résumé musical, étoile favori et dossier.
  - Listes de concert : création, ajout/retrait, réordonnancement (`↑`/`↓`), suppression et bouton **Ouvrir au pupitre** connectant directement la navigation précédent/suivant au mode pupitre.
  - Disposition maître-détail deux panneaux sur tablette en largeur `Expanded` (`>= 840 dp`).

## Critères d’acceptation

- `ZipWriterTest` valide l’aller-retour `MxlArchive.packMusicXml` → `MxlArchive.extractMusicXml` et les multi-entrées ZIP.
- `AudioExportTest` couvre l’export WAV à 2 voix.
- `ScoreLibraryMetaTest` couvre recherche, favoris, dossiers et sérialisation/désérialisation des listes de concert.
- `FormatsDialog` et `ScoreLibraryScreen` sont validés dans les flux E2E émulateur `04_sharing_and_ensemble.yaml` et `05_library_setlists_and_rehearsal.yaml`.
