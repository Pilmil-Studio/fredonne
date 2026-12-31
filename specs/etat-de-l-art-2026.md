# État de l’art 2026 et lacunes utilisateurs — Fredonne

Mise à jour du 30 décembre 2026. Ce document complète [analyse-concurrents-etat-art.md](analyse-concurrents-etat-art.md) et [recherche-dictee.md](recherche-dictee.md) à partir de la littérature en pédagogie musicale, en sciences cognitives et en transcription vocale.

## 1. Ce que demande la recherche

### Répétition entrelacée, espacement et tempo progressif

- **Duke, R. A., Simmons, A. L., & Cash, C. D. (2009)**, « It's Not How Much; It's How: Characteristics of Practice Behavior and Retention of Performance Skills », *Journal of Research in Music Education*, 56(4), 310–321. Ce qui prédit la rétention d’un passage n’est pas le volume total de répétition, mais la manière de cibler les erreurs, de structurer le tempo et d’enchaîner des essais maîtrisés.
- **Carter, C. E., & Grahn, J. A. (2016)**, « Optimizing Music Learning: Exploring How Blocked and Interleaved Practice Schedules Affect Advanced Performance », *Frontiers in Psychology* (août 2016). L’effet d’interférence contextuelle observé chez des clarinettistes avancés montre que la pratique en bloc (répéter le même passage d’affilée) donne une impression d’aisance immédiate, tandis que la pratique **entrelacée** (alterner plusieurs passages au sein d’une même séance) améliore la rétention à long terme.
- **Gebrian, M. (2024)**, *Learn Faster, Perform Better: A Musician's Guide to the Neuroscience of Practicing*, Oxford University Press. Synthèse entre neurosciences et pédagogie instrumentale : la pratique en bloc entretient une « illusion de maîtrise », alors que l’**espacement** entre séances, l’**entrelacement** entre passages difficiles et la progression délibérée du tempo créent des difficultés souhaitables favorables à la fiabilité en situation de jeu.

### Diagnostic de justesse et dérive globale (dictée / jeu accompagné)

- Les études sur la transcription chantée / *Query-by-Humming* sur téléphone (segmentation des attaques, vibrato, bruit ambiant et dérive tonale) montrent qu’un écart de référence global (par exemple jouer à `La 442 Hz` ou chanter un quart de ton trop bas en gardant des intervalles justes) peut faire passer toute une prise comme fausse lorsqu’on ne compare que des hauteurs absolues. Les approches récentes recommandent de distinguer l’**erreur relative entre notes** de l’**écart systématique propre à l’utilisateur ou à l’instrument** et de présenter un retour compréhensible plutôt que des alertes rouges uniformes.

## 2. Ce que `main` couvre déjà

- Pipeline de dictée non destructif jusqu’à 60 s avec confiance par note et ré-écoute comparative (`AudioMelodyTranscriber`, `HumBenchmarkTest`).
- Accordeur chromatique avec référence `La4` réglable (`ChromaticTuner`), métronome et décompte (`MetronomeEngine`).
- Boucle de travail A–B avec vitesses pré-réglées `0,5× / 0,6× / 0,8× / 1,0×` (`PracticeLoop`).
- Mode « Joue avec moi » (`PlayAlongScorer`, `PlayAlongDialog`) mesurant justesse en cents et placement rythmique en ms par note, avec liste des mesures les plus fautives (`hardestMeasures`).
- Mode Pupitre nocturne, tourne-page demi-page, listes de concert et prise en charge des pédales Bluetooth HID.
- Contrôle de gamme doux non bloquant (`Verifier`, `ScaleCheck`, Meredith PS13, Krumhansl-Schmuckler).

## 3. Lacunes utilisateurs restantes

1. **Pratique en bloc imposée après « Joue avec moi »** : `PlayAlongReport.suggestedLoop()` ne propose qu’une seule boucle fixe sur la mesure la plus fautive à `0,8×`. Rien n’aide le musicien à alterner 2 ou 3 passages difficiles puis à remonter le tempo progressivement et à recontextualiser la phrase.
2. **Confusion entre justesse relative et dérive d’accordage globale** : un instrument accordé à `442 Hz` ou un chanteur parti légèrement trop bas/haut voit des erreurs de hauteur sur toutes ses notes sans diagnostic sur le décalage médian global.
3. **Suivi espacé entre séances** (hors périmètre de ce lot, à étudier ensuite) : mémoriser localement par partition et par mesure les passages travaillés et leur tempo validé pour proposer des rappels espacés à J+1 / J+3 / J+7 sans compte ni serveur.
4. **Validation matérielle et corpus vocal réel** : mesures sur voix humaines réelles, acoustiques variées et essais iPhone/iPad physiques (voir [recherche-dictee.md](recherche-dictee.md)).

## 4. Spécification des deux améliorations de ce lot

### A. Planificateur de séance entrelacée et rampe de tempo (`PracticeSessionPlanner`)

Dans `:core:music` (`PracticeSessionPlanner.kt`, pur KMP sans dépendance plateforme) :
- À partir d’un `PlayAlongReport` et d’un tempo de base, retient jusqu’aux **3 mesures fautives principales** (`hardestMeasures`).
- **0 mesure fautive** : plan vide (`isEmpty = true`).
- **1 mesure fautive `A`** : rampe de tempo `A @ 0,6×` → `A @ 0,8×` → `A @ 1,0×`, suivie d’une remise en contexte `[A−1 .. A+1] @ 0,9×` si la partition comporte plusieurs mesures.
- **2 ou 3 mesures fautives `A, B (, C)`** : séquence **entrelacée** (deux étapes consécutives ne ciblent jamais exactement la même mesure) :
  1. passage lent alterné (`0,6×`) : `A → B (→ C)` ;
  2. retour entrelacé accéléré (`0,8×`) : `A → B (→ C)` ;
  3. enchaînement en contexte couvrant la zone travaillée (`0,9×` puis `1,0×`, plafonné à une fenêtre lisible).
- État **transitoire** dans `EditorState` (aucune rupture du format de sauvegarde existant).
- Dans `PlayAlongDialog` : bouton principal « Séance » qui lance le plan dans le mode Pupitre, et bouton secondaire « Boucle » pour conserver l’accès direct à une boucle simple sur la mesure la plus fautive.
- Dans `PupitreScreen` : barre plate séparée par un filet (`HorizontalDivider`, aucune `Card`, aucune ombre, rayons `4 dp` max, compteurs en chasse fixe `1/6 · M.3 · 60 % · 72 BPM`, cibles ≥ `48 dp`, retour haptique `TextHandleMove`, annonce `liveRegion`, libellés courts « Précédent », « Suivant », « Arrêter »).

### B. Diagnostic de dérive d’accordage globale (`PlayAlongReport`)

Dans `:core:music` (`PlayAlong.kt`, rétrocompatible avec les constructeurs existants) :
- `medianCentsOffset: Double?` : médiane des écarts `centsError` des notes jouées (non manquées), calculée uniquement s’il y a au moins **3 notes jouées**.
- `driftCorrectedJustCount: Int` : nombre de notes qui entreraient dans `pitchToleranceCents` après soustraction de `medianCentsOffset` (jamais utilisé pour masquer les scores bruts).
- `hasSystematicTuningDrift: Boolean` : vrai lorsque au moins 3 notes sont jouées, que `|medianCentsOffset|` est compris entre `15` et `80 cents`, et que `driftCorrectedJustCount > justCount`.
- Dans `PlayAlongDialog` : affiche toujours le score brut honnête et, si une dérive globale est détectée, ajoute une ligne en chasse fixe signalant le décalage médian et le nombre de notes cohérentes en intervalles, avec une invitation neutre à vérifier l’accordage ou la note de départ.

## 5. Limites et suites

- Aucune persistance multi-séances n’est ajoutée dans ce lot : la séance entrelacée est volontairement volatile pour ne pas modifier le format de session.
- L’efficacité pédagogique réelle de cette séquence sur l’apprentissage à J+7 devra être évaluée auprès de musiciens volontaires, sans télémétrie.
