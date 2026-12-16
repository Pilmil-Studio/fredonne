# Spécification technique — Numérisation de partition (OMR monophonique hors-ligne)

## 1. Objectif

Permettre à l'utilisateur de photographier (ou importer depuis la galerie) une partition papier imprimée à une voix afin de la convertir localement en séquence `Melody`, puis de l'écouter, de la transposer (Si♭, Mi♭, Fa…) et de l'exporter en MusicXML, MIDI ou PDF sans connexion réseau.

## 2. Périmètre v1 (strict)

- **Inclus** : partitions **imprimées** (gravure standard), **une seule voix** sur **une seule portée** par système (partie d'instrument à vent, ligne de chant, thème mélodique), clé de Sol (`G2`) et clé de Fa (`F4`), armures pratiques (`-5` à `+5`), chiffrages courants (`2/4`, `3/4`, `4/4`, `6/8`), figures de base (ronde, blanche, noire, croche, double croche, notes pointées), silences correspondants, altérations accidentelles (`♯`, `♭`, `♮`) et barres de mesure.
- **Exclus en v1** : piano et orgue (systèmes à deux portées ou plus reliées par accolade), polyphonie sur une même portée (accords, deux voix avec hampes opposées), partitions manuscrites, tablatures, nuances et paroles.

## 3. Choix d'architecture : CRNN + CTC + ONNX (plutôt que détecteur d'objets + règles)

La première ébauche prévoyait un détecteur d'objets (type YOLO) suivi d'une reconstruction géométrique par règles. Cette piste multiplie les cas particuliers sur les ligatures, les points et les silences et dépend de deux étapes fragiles.

L'architecture retenue pour la v1 est un modèle séquence-à-séquence léger de type **CRNN** (encodeur convolutif préservant l'axe vertical des hauteurs + BiLSTM + perte **CTC**), entraîné sur des portées synthétiques propres à Fredonne, quantifié et exporté au format **ONNX**.

### Pourquoi réentraîner notre propre modèle (audit de licences)

- **homr** : code sous AGPL et poids sous CC BY-SA 4.0, incompatibles avec la licence MPL-2.0 du dépôt et la diffusion App Store sans avis juridique.
- **Audiveris** : sous AGPL en Java bureautique, non embarquable sur mobile.
- **oemer** : sous MIT mais pipeline lourd, non maintenu depuis 2023 et sans précision mesurée sur photo mobile.
- **ML Kit Document Scanner** : dépend des services Google Play, exclu de F-Droid et contraire à la règle hors-ligne.
- **PrIMuS / Camera-PrIMuS** : périmètre proche mais aucune licence explicite affichée pour distribuer un modèle dérivé.

Les données d'entraînement du prototype sont donc **générées synthétiquement** par nos scripts (`tools/omr/`) et complétées si besoin par des partitions libres en CC0 (OpenScore), rendues par Verovio avec des dégradations photographiques simulées (perspective, ombres, flou, grain, compression JPEG). Les poids produits appartiennent ainsi au projet et peuvent être distribués sous MPL-2.0.

## 4. Pipeline technique (100 % sur appareil)

### Étape 1 — Capture et cadrage d'une portée

- Réutilisation de la caméra déjà intégrée pour le lecteur QR (CameraX sur Android, AVCapture sur iOS) avec un cadre guide horizontal pour viser une portée à la fois.
- Import direct d'une image de la galerie via le sélecteur de fichiers existant.
- Prétraitement en Kotlin pur (sans OpenCV au départ) : conversion en niveaux de gris, redressement d'inclinaison, découpe de la bande de portée et normalisation à hauteur fixe (`128 px`) en conservant le rapport d'aspect.

### Étape 2 — Inférence CRNN (ONNX Runtime)

- Exécution locale du modèle `fredonne_omr_crnn.onnx` derrière une interface `expect/actual` commune (`OcrStaffRecognizer` ou équivalent) s'appuyant sur ONNX Runtime Mobile sur Android et iOS.
- Décodage CTC glouton en Kotlin pur (suppression des répétitions et du jeton `<blank>`).

### Étape 3 — Vocabulaire visuel-sémantique et reconstruction `Melody`

Plutôt que de demander au réseau de neurones de mémoriser l'armure et les altérations d'une mesure à l'autre, le modèle prédit des jetons **visuels-sémantiques** dans l'ordre de lecture gauche→droite :

- `clef:G2`, `clef:F4`
- `key:-5` à `key:+5` (hors `0`, omis quand l'armure est vide)
- `time:2/4`, `time:3/4`, `time:4/4`, `time:6/8`
- `barline`
- `vis_acc:#`, `vis_acc:b`, `vis_acc:n` (uniquement lorsqu'une altération est imprimée devant la note)
- `staff_step:-6` à `staff_step:+14` (position diatonique relative à la ligne du bas de la portée, indépendante de la clé)
- `dur:whole`, `dur:half.`, `dur:half`, `dur:quarter.`, `dur:quarter`, `dur:eighth.`, `dur:eighth`, `dur:16th`
- `rest:whole`, `rest:half`, `rest:quarter.`, `rest:quarter`, `rest:eighth.`, `rest:eighth`, `rest:16th`

La reconstruction musicale (`Clef`, `Key`, `MeasureAccidentals`, `TimeSignature`) reste ainsi **100 % déterministe et testable** en Kotlin pur dans `core/music` (`omr_vocab.py` côté prototype Python).

## 5. UX, garde-fous et relecture obligatoire

- **Guidage à la prise de vue** : cadre horizontal à l'écran et alerte si l'image est trop sombre, trop floue ou trop inclinée.
- **Écran de révision obligatoire avant ajout** : la partition reconnue s'ouvre dans l'éditeur avec surlignage des mesures dont la somme rythmique ne correspond pas au chiffrage (`Verifier`), lecture audio immédiate pour détecter les erreurs à l'oreille et correction directe par glissement vertical ou suppression.
- **Aucun envoi serveur** : image et inférence restent entièrement en mémoire locale ; le fichier temporaire est supprimé après conversion.

## 6. Protocole de validation du prototype (`tools/omr/`)

Avant toute intégration dans l'application Android/iOS, le prototype est validé hors de l'application sur Kaggle (notebooks et jeux privés uniquement, sans aucun jeton ni donnée réelle dans le dépôt) :

1. **Génération et tests déterministes** : génération de portées MusicXML valides dont chaque mesure respecte exactement le chiffrage, avec vérification par tests unitaires du va-et-vient jetons → `Score`.
2. **Entraînement synthétique** : entraînement du CRNN sur portées rendues avec plusieurs polices SMuFL et dégradations photographiques, avec arrêt anticipé (*early stopping*) sur validation et export ONNX.
3. **Critères d'évaluation avant intégration** : taux d'erreur par symbole (SER) et taux d'erreur par note (NER) sur validation synthétique et sur une vingtaine de photos fabriquées de parties imprimées, taille du fichier ONNX quantifié et latence d'inférence sur téléphone d'entrée de gamme (objectif indicatif à confirmer : plus de 90 % de notes exactes sur photos cadrées de parties imprimées simples).

## 7. Pourquoi le polyphonique et le multi-portées restent exclus en v1

Le choix de borner la v1 à **une seule portée imprimée à une voix** est volontaire. Étendre l'OMR au polyphonique ou au multi-portées (piano, conducteur) change la nature du problème : empilements d'accords et collisions d'altérations, séparation de voix simultanées à hampes opposées, synchronisation verticale inter-portées et modèles beaucoup plus lourds sur téléphone d'entrée de gamme.
