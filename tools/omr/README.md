# Prototype OMR (`tools/omr/`)

Outillage hors-application pour générer des portées monophoniques synthétiques, entraîner le modèle CRNN + CTC décrit dans `specs/numerisation-partition-omr.md` et exporter le graphe ONNX.

## Fichiers

- `omr_vocab.py` : vocabulaire visuel-sémantique (`VOCAB`), décodage CTC glouton, suivi des altérations de mesure (`MeasureAccidentals`) et calcul des métriques SER/NER.
- `score_generator.py` : génération de partitions MusicXML monophoniques aléatoires à mesures exactes et de leurs jetons alignés.
- `render_synth.py` : rendu Verovio (plusieurs polices SMuFL) et dégradations photographiques simulées (rotation, ombres, flou, grain, compression JPEG).
- `model_crnn.py` : réseau CRNN (CNN conservant 8 bandes verticales + BiLSTM 2 couches) et export ONNX à largeur dynamique.
- `train_crnn.py` : boucle d'entraînement CTC avec arrêt anticipé, reprise sur point de contrôle (`--resume`), quantification INT8 et vérification PyTorch / ONNX Runtime.
- `kaggle_run.py` : envoi et suivi d'un kernel privé sur Kaggle via `KAGGLE_API_TOKEN` ou `~/.kaggle/access_token`.
- `test_omr.py` : tests unitaires Python sans dépendance externe.

## Vérification locale

```sh
python3 -m unittest discover -s tools/omr -v
```

## Entraînement sur Kaggle

Prérequis : jeton API Kaggle placé dans `~/.kaggle/access_token` (droits `0600`) ou dans `KAGGLE_API_TOKEN`, sans jamais l'enregistrer dans le dépôt.

```sh
python3 tools/omr/kaggle_run.py push --preset prototype --wait --out-dir .omr-runs/proto-01
```
