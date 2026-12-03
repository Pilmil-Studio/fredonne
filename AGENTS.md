# AGENTS.md — Fredonne

Noter une mélodie sur téléphone, l'écouter et la transposer pour un instrument (si bémol, mi bémol, fa), hors ligne. Android et iOS (Kotlin Multiplatform, Compose Multiplatform).

## Structure

```
core/music/     logique musicale pure (notes, tonalités, transposition, MusicXML, MIDI) ; tests src/test
shared/         code KMP partagé (commonTest)
app/            appli Android
iosApp/         appli iOS
specs/          spécifications des évolutions
docs/           site GitHub Pages ; pages transposer-*.html générées par scripts/pages-instruments.py
```

## Vérification

```sh
./gradlew :core:music:jvmTest                                  # ciblé
./gradlew :core:music:jvmTest :shared:testDebugUnitTest :app:testDebugUnitTest :app:lintDebug   # comme la CI
```

iOS : `:core:music:iosSimulatorArm64Test` (CI macOS seulement). Publication : étiquette `vX.Y.Z`, uniquement sur demande ; la version vient de l'étiquette (`scripts/version-from-tag.sh`).

## Pièges

- Régénérer les pages d'instruments par le script, ne pas les éditer à la main.
- La logique musicale va dans `core/music`, pas dans l'interface.
- `core/music/src/main/kotlin` est compilé comme `commonMain` : pas de `java.*`, `Math.` ni `System.` (contrôlé par `PlatformNeutralSourceTest`).

## Règles du dépôt

- Hors ligne par principe : aucune permission réseau, aucun traceur, aucun compte, aucune bibliothèque qui en ajoute.
- Données de test fabriquées uniquement, jamais de données réelles d'utilisateur, ni dans les tests ni dans les captures.
- `pilmil-core/` est un sous-module (`git submodule update --init --recursive` avant tout Gradle). Ne pas le modifier depuis ce dépôt : changer `Pilmil-Studio/pilmil-core`, puis faire avancer le sous-module dans un commit dédié (`Sous-module pilmil-core : …`).
- Pas de build complet en local (la machine de dev chauffe) : lancer la tâche de test ciblée ci-dessus, sinon s'en remettre à la CI.
- Ce dépôt est développé avec l'aide d'agents, et c'est assumé ; l'auteur des commits reste le mainteneur : pas de ligne `Co-Authored-By` ni de signature d'outil dans les commits, le code ou les PR.
- Messages de commit en français : `Domaine : ce qui change`.
- Markdown : un paragraphe par ligne.

## Travail à plusieurs agents

- Une tâche = une branche = un worktree frère (`git worktree add ../<dépôt>-<tâche> -b <type>/<tâche>`). Jamais deux agents dans le même dossier ; personne n'écrit directement sur `main`.
- Si `../.orchestration/<dépôt>/TODO.md` existe (fichier hors git, partagé entre worktrees ; `<dépôt>` = nom du checkout principal), le lire avant de commencer, y réserver sa tâche et son périmètre de fichiers, et ne toucher qu'à ce périmètre.
- Une tâche se termine par la commande de vérification (résultat noté dans `TODO.md`) et un commit sur sa branche ; la fusion dans `main` se fait après relecture.
