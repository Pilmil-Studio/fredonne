# Spécification — Correction de gamme douce et gravure expressive

## Objectif

Signaler les notes hors tonalité sans jamais bloquer ni culpabiliser le musicien, à la manière d’un correcteur orthographique discret (« Ignorer » dans Word), et compléter la gravure et l’expressivité musicale dans `:core:music` et `:shared`.

## 1. Modèle musical (`core/music`)

### Notes et mesures (rétrocompatible)

Sur `Note` (tous les champs nouveaux ont une valeur par défaut) :
- `keepAccidental: Boolean = false` : l’alerte de gamme est ignorée pour cette note précise.
- `tieStart: Boolean = false` : liaison de prolongation vers la note suivante de même hauteur.
- `slurStart: Boolean = false` et `slurEnd: Boolean = false` : liaison d’expression.
- `articulation: Articulation = Articulation.NONE` (`NONE`, `STACCATO`, `TENUTO`, `ACCENT`).
- `dynamic: DynamicMark? = null` (`PP`, `P`, `MP`, `MF`, `F`, `FF`, avec libellé, vélocité MIDI et gain audio).
- `chordSymbol: String? = null` : chiffrage d’accord facultatif au-dessus de la portée (ex. `Cm7`, `G7/B`).

Sur `Measure` (avec valeurs par défaut) :
- `repeatStart: Boolean = false`, `repeatEnd: Boolean = false`, `voltaEnding: Int? = null`, `rehearsalMark: String? = null`.

### Chiffrage d’accords (`ChordSymbol.kt`)

La fonction pure `transposeChordSymbol(symbol: String, interval: Interval): String` transpose la racine et l’éventuelle basse après `/`, en conservant la qualité (`m`, `7`, `maj7`, `dim`, `sus4`, etc.). `Melody.transposed(interval)` préserve tous les nouveaux champs de `Note` et `Measure` et transpose `chordSymbol`.

### Orthographe enharmonique (`Pitch.enharmonicSwap()`)

Échange les paires enharmoniques courantes (`C♯↔D♭`, `D♯↔E♭`, `F♯↔G♭`, `G♯↔A♭`, `A♯↔B♭`, et altérations doubles éventuelles vers leur équivalent simple).

## 2. Vérification de gamme douce (`ScaleCheck.kt` et `Verifier.kt`)

Nouvelle alerte non bloquante :

```kotlin
data class OutOfScaleNote(
    override val measure: Int,
    val eventIndex: Int,
    val pitch: Pitch,
    val key: Key,
    val suggestions: List<Pitch>,
    val suggestedKey: Key? = null,
) : Issue
```

`Verifier.check` accepte deux paramètres optionnels rétrocompatibles : `checkScale: Boolean = true` et `ignoredPitchClasses: Set<Int> = emptySet()`.

Règles musicales :
- Une note avec `keepAccidental == true` ou `pitch.midi.mod(12) in ignoredPitchClasses` ne déclenche jamais `OutOfScaleNote`.
- En mode mineur (`Mode.MINOR`), la sensible haussée (7e degré harmonique) et le 6e degré haussé (mineur mélodique) sont tolérés sans alerte afin d’éviter les faux positifs.
- `suggestions` contient 1 ou 2 hauteurs diatoniques de la tonalité courante à ±1 demi-ton.
- Lorsque la mélodie compte au moins 2 notes hors gamme non ignorées, `MusicTheory.detectKey(melody)` est interrogé : si une autre tonalité réduit strictement le nombre de notes hors gamme, elle est jointe dans `suggestedKey`.

## 3. Persistance et codecs

- `EditorSessionCodec` sérialise les champs supplémentaires de façon rétrocompatible (colonnes optionnelles en fin de ligne `N`/`N2`, lignes `mmeta`, `scale_ignore`, `scale_check`, `capo`, `reverb`, `humanize`). Les sessions anciennes restent lisibles sans erreur.
- `MusicXmlCodec` lit et écrit `<tie>`, `<tied>`, `<slur>`, `<articulations>` (`staccato`, `tenuto`, `accent`), `<dynamics>`, `<harmony>` et `<barline>` (`repeat`, `ending`).
- `MidiCodec` applique `dynamic.velocity`, les durées `staccato`/`tenuto` et la fusion des notes liées (`tieStart`).
- `ToneSynthesizer` applique `dynamic.gain`, les articulations, les liaisons tenues, les respirations (`breathMark` = 55 ms), le niveau de réverbération réglable (`reverbLevel`) et une variation humaine désactivable (`humanize = false` par défaut).

## 4. Interface non intrusive (`StaffCanvas`, `VerifierBar`, `EditorState`)

- **Soulignement doux sur la portée** : la tête de note d’une `OutOfScaleNote` reste couleur `ink` (jamais rouge) ; seul un fin trait ondulé ou pointillé `palette.scaleHint` est tracé sous la note (plus repère accessible en texte pour WCAG 1.4.1). Dès que la note est ignorée, le soulignement disparaît.
- **Barre d’alertes navigable (`VerifierBar`)** : boutons `‹` / `›` avec saut automatique du curseur vers l’alerte sélectionnée (incluant `OutOfScaleNote` et les 4 alertes à deux voix).
- **Actions « façon Word »** (annulables par Undo, cibles `>= 48 dp`) :
  - **Préécouter** la note suggérée.
  - **Corriger → [note]** (remplace la hauteur).
  - **Ignorer** (pose `keepAccidental = true` sur cette note).
  - **Garder tous les [note]** (ajoute la classe de hauteur à `ignoredOutOfScalePitchClasses` pour ce morceau).
  - **Passer en [tonalité]** (si `suggestedKey != null`).
  - Interrupteur global « Signaler les notes hors gamme » dans Réglages (`scaleCheckEnabled`).
- **Gravure et gestes** : ronde pointée corrigée (`denominator >= 2L`), têtes inclinées, icônes rythmiques vectorielles dans `DurationToolbar`, triolets `3`, liaisons de prolongation/expression en Bézier, articulations, nuances, chiffrage d’accords, reprises (`|:`, `:|`) et fins alternatives (`1.`, `2.`), noms de notes facultatifs, glisser vertical (voix 1 et 2) avec loupe, pincement pour zoomer, appui long ouvrant la feuille d’actions contextuelles et boutons `↑`/`↓` accessibles (`>= 48 dp`).

## Critères d’acceptation

- Tests unitaires dans `:core:music` couvrant `ScaleCheckTest` (majeur, mineur harmonique/mélodique, `keepAccidental`, `ignoredPitchClasses`, suggestion de tonalité), `ChordSymbolTest` et l’aller-retour MusicXML/MIDI.
- Tests dans `:shared` vérifiant l’annulation (`undo`), la persistance `EditorSessionCodec` et l’absence de régressions sur `EditorStateTest`.
- Parcours E2E émulateur vérifiant la saisie d’une note hors gamme, l’apparition de l’alerte douce, le clic « Ignorer » et sa disparition.
