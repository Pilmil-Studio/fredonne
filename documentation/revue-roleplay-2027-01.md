# Revue en roleplay et allègement — Fredonne (janvier 2027)

## Personas joués

1. **Musicien dans le bus avec un air en tête (1re ouverture)** : veut ouvrir l'appli, poser 3 notes au clavier tactile et écouter en quelques secondes, sans compte ni boîte modale bloquante.
2. **Instrumentiste transpositeur (clarinette si♭, saxophone, cor)** : bascule d'instrument en un geste et repère immédiatement toute note hors tessiture.
3. **Lecteur en `fontScale = 2f` et TalkBack** : parcourt la bibliothèque, la barre de durées et la description de la portée sans cible trop petite ni label coupé.

## Tableau d'élagage et constats sourcés

| Fichier / zone | Constat | Risque / effet | Statut |
| --- | --- | --- | --- |
| `app/src/main/java/fr/fredonne/app/feedback/ReviewPrompt.kt` | Absent de `main` | Aucune base sobre pour une future invite Play Store | Fait (règle pure hors ligne + tests, **inactive** sans SDK Play Core tant qu'un renvoi hors ligne n'est pas branché) |
| `shared/src/commonMain/kotlin/fr/fredonne/app/{ScoreLibraryScreen.kt:373,526,700,831,PupitreScreen.kt:661,RehearsalDialog.kt:292,402,PianoKeyboard.kt:287,592,LyricsInputBar.kt:58,DurationToolbar.kt:106}` | `RoundedCornerShape(8.dp..14.dp)` sur plusieurs encadrés, dialogues et barres d'outils (`QrScanner.kt:74`, `OmrCameraDialog.kt:86` en `12.dp`) | Angles supérieurs à la charte Pilmil (`<= 4.dp`) | Proposé pour validation visuelle (à ramener à `4.dp` après contrôle des captures piano et pupitre) |
| `shared/src/commonMain/kotlin/fr/fredonne/app/{UiHelpers.kt:36,47,PianoKeyboard.kt:510,555}` | Dégradés `Brush` (`horizontalGradient` / `verticalGradient`) | Dégradés décoratifs à distinguer des repères tactiles utiles du clavier | Proposé pour validation visuelle |
| `core/music/.../Instruments.kt` | 20 instruments confirmés dans le code | Cohérent avec le site, le README et `docs/marketing/manifest.json` | Invariant vérifié |
| `core/music` (`PlatformNeutralSourceTest`) et chaînes 6 langues (`Strings.kt`, `Translations{De,Es,It,Pt}.kt`) | Neutralité multiplateforme et parité i18n | Toute évolution doit rester Kotlin pur et traduite en 6 langues | Invariant intouchable |

## Ce qui reste à vérifier

- Contrôle visuel sur appareil réel / captures du mode pupitre sombre, de la bibliothèque et du clavier à `fontScale = 2f` et TalkBack.
- Arbitrer le branchement ultérieur de `ReviewPrompt` sur un renvoi manuel hors ligne vers Play Store.
