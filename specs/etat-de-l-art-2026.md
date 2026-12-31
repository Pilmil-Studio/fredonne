# État de l’art 2026 et lacunes utilisateurs — Fredonne

Mise à jour du 31 décembre 2026. Ce document complète [analyse-concurrents-etat-art.md](analyse-concurrents-etat-art.md) et [recherche-dictee.md](recherche-dictee.md) à partir de la littérature en pédagogie musicale, en sciences cognitives et en analyse de justesse vocale.

## 1. Ce que montre la littérature

### Pratique délibérée, interférence contextuelle et tempo

- **Duke, R. A., Simmons, A. L., & Cash, C. D. (2009)**, « It's Not How Much; It's How: Characteristics of Practice Behavior and Retention of Performance Skills », *Journal of Research in Music Education*, 56(4), 310–321 (`https://doi.org/10.1177/0022429408328851`). Étude observationnelle auprès de 17 pianistes avancés évalués le lendemain : le volume brut de répétition ne corrèle pas avec la qualité du rappel, contrairement aux stratégies de correction précoce des erreurs et d’ajustement délibéré du tempo. L’étude décrit des associations sans prescrire de paliers chiffrés universels.
- **Carter, C. E., & Grahn, J. A. (2016)**, « Optimizing Music Learning: Exploring How Blocked and Interleaved Practice Schedules Affect Advanced Performance », *Frontiers in Psychology*, 7:1251 (`https://doi.org/10.3389/fpsyg.2016.01251`). Comparaison expérimentale entre pratique en bloc et pratique entrelacée chez 10 clarinettistes avancés : la pratique en bloc procure un sentiment d’aisance immédiate pendant la séance, tandis que l’alternance de passages (entrelacement) montre un avantage nuancé selon les évaluateurs lors du rappel différé.
- **Gebrian, M. (2024)**, *Learn Faster, Perform Better: A Musician's Guide to the Neuroscience of Practicing*, Oxford University Press. Synthèse pédagogique appliquée recommandant de combiner ralentissement ciblé, alternance de courts passages difficiles et remise en contexte, afin d’éviter l’« illusion de maîtrise » créée par les répétitions identiques en boucle. Les paliers retenus dans Fredonne (`0,6× → 0,8× → 1,0×`, contexte à `0,9×`) sont des choix de conception à évaluer auprès d’élèves, et non des constantes issues de ces articles.

### Justesse relative vs décalage global de hauteur (chant et instruments non accompagnés)

- **Mauch, M., Frieler, K., & Dixon, S. (2014)**, « Intonation in Unaccompanied Singing: Accuracy, Drift, and a Model of Reference Pitch Memory », *Journal of the Acoustical Society of America*, 136(1), 401–411 (`https://doi.org/10.1121/1.4881915`). Lors d’une exécution vocale sans accompagnement continu, l’erreur d’intonation globale (départ un tiers ou un quart de ton trop bas ou trop haut, ou dérive progressive de la référence interne) est distincte de la justesse des intervalles mélodiques entre notes successives.
- Remarque acoustique : un écart de diapason orchestral courant de `440 Hz` à `442 Hz` ne représente qu’environ `7,85 cents` (`1200 × log2(442 / 440)`), soit bien en deçà de la tolérance par défaut de `35 cents` de `PlayAlongScorer`. En revanche, un chanteur parti à `±40..70 cents` de la note cible ou un instrument acoustique désaccordé d’un quart de ton (`50 cents`) franchit le seuil de `35 cents` sur la majorité des notes tout en conservant des intervalles cohérents. Distinguer ce décalage global d’erreurs mélodiques dispersées est une hypothèse ergonomique destinée à orienter l’élève vers la vérification de sa note de départ ou de l’accordeur.

## 2. Ce que `main` couvre déjà

- Pipeline de dictée non destructif jusqu’à 60 s avec confiance par note et ré-écoute comparative (`AudioMelodyTranscriber`, `HumBenchmarkTest`).
- Accordeur chromatique avec référence `La4` réglable (`ChromaticTuner`), métronome et décompte (`MetronomeEngine`).
- Boucle de travail A–B avec vitesses pré-réglées `0,5× / 0,6× / 0,8× / 1,0×` (`PracticeLoop`).
- Mode « Joue avec moi » (`PlayAlongScorer`, `PlayAlongDialog`) mesurant justesse en cents et placement rythmique en ms par note, avec liste des mesures les plus fautives (`hardestMeasures`).
- Mode Pupitre nocturne, tourne-page demi-page, listes de concert et prise en charge des pédales Bluetooth HID.
- Contrôle de gamme doux non bloquant (`Verifier`, `ScaleCheck`, Meredith PS13, Krumhansl-Schmuckler).

## 3. Lacunes utilisateurs restantes

1. **Pratique en bloc unique après « Joue avec moi »** : `PlayAlongReport.suggestedLoop()` ne proposait qu’une seule boucle fixe sur la mesure la plus fautive à `0,8×`, sans guider l’élève pour alterner plusieurs mesures difficiles, remonter le tempo par paliers ou réintégrer le passage dans son contexte.
2. **Absence de distinction entre erreurs mélodiques et décalage global ≥ 35 cents** : une prise entière chantée à `-45 cents` avec des intervalles réguliers produisait 0 % de notes justes sans indiquer que les intervalles relatifs étaient cohérents.
3. **Suivi espacé entre séances** (hors périmètre de ce lot, à étudier ensuite) : mémoriser localement par partition et par mesure les passages travaillés pour proposer des reprises espacées (J+1 / J+3 / J+7) sans compte ni serveur.
4. **Validation matérielle et corpus vocal réel** : mesures sur voix humaines réelles, acoustiques variées et essais iPhone/iPad physiques (voir [recherche-dictee.md](recherche-dictee.md)).

## 4. Spécification des deux améliorations de ce lot

### A. Planificateur de séance entrelacée et rampe de tempo (`PracticeSessionPlanner`)

Dans `:core:music` (`PracticeSessionPlanner.kt`, pur KMP sans dépendance plateforme, choix de conception déterministes) :
- À partir d’un `PlayAlongReport`, retient jusqu’aux **3 mesures fautives principales** (`hardestMeasures`, bornées à `0 until measureCount`).
- **0 mesure fautive** : plan vide (`isEmpty = true`).
- **1 mesure fautive `A`** : rampe de tempo `A @ 0,6×` → `A @ 0,8×` → `A @ 1,0×`, suivie d’une remise en contexte `[A−1 .. A+1] @ 0,9×` si la partition comporte plusieurs mesures.
- **2 ou 3 mesures fautives `A, B (, C)`** : séquence **entrelacée** (deux étapes isolées consécutives ne ciblent jamais la même mesure) :
  1. passage lent alterné (`0,6×`) : `A → B (→ C)` ;
  2. retour entrelacé accéléré (`0,8×`) : `A → B (→ C)` ;
  3. enchaînement en contexte couvrant la zone travaillée (`0,9×` puis `1,0×`, plafonné à 4 mesures).
- État **transitoire** dans `EditorState` : toute modification manuelle de la vitesse ou de la boucle quitte le plan pour éviter un affichage désynchronisé ; les actions « Arrêter » et « Terminer » coupent la lecture, désactivent la boucle et rétablissent la vitesse `1,0×`.
- Dans `PupitreScreen` : bandeau plat séparé par `HorizontalDivider`, sans `Card` ni ombre, angles `4 dp`, compteurs en chasse fixe, qualificatif d’étape en Sans avec retour à la ligne libre à `fontScale = 2×`, retour haptique `TextHandleMove`.

### B. Diagnostic de dérive d’accordage globale (`PlayAlongReport`)

Dans `:core:music` (`PlayAlong.kt`) :
- `medianCentsOffset: Double?` : médiane des écarts `centsError` des notes jouées, calculée uniquement s’il y a au moins **3 notes jouées**.
- `driftCorrectedJustCount: Int` : nombre de notes jouées dont l’écart résiduel `|centsError - medianCentsOffset|` est inférieur ou égal à `pitchToleranceCents`.
- `hasSystematicTuningDrift: Boolean` : vrai uniquement si :
  1. au moins 3 notes sont jouées ;
  2. `|medianCentsOffset|` appartient à `[pitchToleranceCents .. 80,0 cents]` (`35..80 cents` par défaut : en deçà de `35 cents`, une note isolée reste déjà dans la tolérance ; au-delà de `80 cents`, on s’approche d’une transposition d’un demi-ton à `100 cents`) ;
  3. le recentrage augmente strictement le nombre de notes justes (`driftCorrectedJustCount > justCount`, excluant par exemple un décalage uniforme de `+35 cents` déjà compté juste) ;
  4. au moins **75 %** des notes jouées ont un écart résiduel cohérent (`driftCorrectedJustCount / voicedCount >= 0,75`, excluant les erreurs dispersées).
- Dans `PlayAlongDialog` : conserve le score brut en encre sobre (`palette.ink` / `palette.muted`, accent réservé au bouton principal « Séance ») et affiche l’encart factuel `DÉRIVE D’ACCORDAGE` lorsque ces quatre critères sont réunis.

## 5. Limites et suites

- Aucune persistance multi-séances n’est ajoutée dans ce lot : la séance reste volatile pour ne pas modifier le format de session.
- L’utilité réelle des paliers `0,6× / 0,8× / 1,0×` et du diagnostic `35..80 cents` devra être évaluée auprès de musiciens volontaires, sans télémétrie.
