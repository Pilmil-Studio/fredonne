# Revue en roleplay et allègement — Fredonne (janvier 2027)

## Personas joués

1. **Musicien dans le bus avec un air en tête** : veut ouvrir, poser 3 notes et écouter en moins de 10 secondes, sans compte ni fenêtre de choix bloquant.
2. **Instrumentiste transpositeur (clarinette si♭, saxophone, cor)** : bascule d'instrument en un appui et repère tout de suite une note hors tessiture.
3. **Lecteur TalkBack / `fontScale = 2f`** : accède à la note et à la description de la portée en texte lisible.

## Constats (statique, à valider sur captures)

| Fichier | Constat | Action retenue |
| --- | --- | --- |
| `app/.../feedback/ReviewPrompt.kt` | Absent de `main` | Ajout de la règle locale sobre (5 jours distincts + jalon atteint, Play Store uniquement) + tests unitaires |
| `shared/.../{PupitreScreen,LyricsInputBar,RehearsalDialog,DurationToolbar,PianoKeyboard,ScoreLibraryScreen}.kt` | `RoundedCornerShape(8.dp..14.dp)` sur plusieurs barres et encadrés | À harmoniser à `4.dp` max (après contrôle visuel sur le clavier piano et le pupitre) |
| `shared/.../{UiHelpers,PianoKeyboard}.kt` | Dégradés `Brush` décoratifs | À évaluer visuellement : conserver uniquement ce qui aide le contraste tactile des touches de piano, retirer tout dégradé superflu |
| `core/music/.../Instruments.kt` | 20 instruments confirmés dans le code | Cohérent avec le site, le README et `docs/marketing/manifest.json` |

## Garde-fous respectés

- Aucune logique musicale déplacée hors de `core/music` (`PlatformNeutralSourceTest` préservé : zéro `java.*`, `Math.` ou `System.`).
- Chaînes multilingues (`Strings.kt`, `Translations{De,Es,It,Pt}.kt`) intactes tant que la refonte de libellés n'est pas validée sur les 6 langues.
