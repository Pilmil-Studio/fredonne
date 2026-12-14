# Améliorer la dictée fredonnée

Le critère principal pour un musicien est le temps nécessaire pour obtenir une phrase jouable et fidèle, corrections comprises. Le banc synthétique sert à isoler les défauts du moteur. Il ne valide ni le microphone ni la facilité de correction.

## Reproduire une mesure

Dans le résumé de la CI Android, relever le SHA et les résultats de « Dictée · corpus synthétique JVM ». Sur un poste équipé, exécuter `./gradlew :core:music:jvmTest --tests '*HumBenchmarkTest' --rerun-tasks` et consulter la sortie standard du rapport dans `core/music/build/reports/tests/jvmTest/`. Une mesure absente reste inconnue.

Comparer deux révisions avec le même corpus, la même grille et le même tempo. En cas de changement du générateur ou du calcul des scores, rejouer les deux moteurs avec le nouveau test. Garder les résultats par scénario. Une moyenne peut masquer la perte d’une octave ou l’apparition d’une note dans le silence.

Le test `HumBenchmarkTest` compare sept cas synthétiques à 120 BPM. Le score de hauteur compare les notes au même rang, octave comprise. Le score de durée inclut les silences. Le dénominateur est la plus grande des deux longueurs. Une insertion peut donc décaler toute la suite. Les cas de silence et de bruit seul sont jugés sur le statut et l’absence de mélodie validée.

## Première expérience sur les tenues

Le test de régression dans `AudioMelodyTranscriberTest` injecte deux trames à l’octave opposée dans vingt trames de 20 ms. À 120 BPM sur une grille à la croche, 400 ms donnent une noire et 360 ms une croche. La variante restitue ce temps si les deux voisins ont la même hauteur et durent au moins trois trames. Le calcul de confiance continue d’exclure les trames écartées. Le test vérifie les deux directions et un saut prolongé. Il reste à évaluer la correction sur des phrases indépendantes et des voix réelles.

### Protocole d’extension

Hypothèse à vérifier sur la référence : une excursion brève de la voix peut raccourcir une note tenue au point de changer sa valeur rythmique. Dans `AudioMelodyTranscriber`, les segments de moins de trois trames sont supprimés. Ensuite, `buildMelody` réunit les voisins identiques sans restituer les trames supprimées.

1. Fabriquer deux séries appariées. Dans la première, insérer une brève excursion entre deux parties d’une même note tenue. Dans la seconde, répéter volontairement la note avec une attaque distincte et une respiration. Ajouter un vrai saut d’octave et un demi-ton bref.
2. Mesurer d’abord les erreurs de la version actuelle. Si elles sont reproduites, comparer une variante qui restitue les trames écartées entre deux voisins identiques uniquement en présence d’une hauteur parasite instable. Ne changer aucun autre paramètre.
3. Régler la variante sur une partie des phrases. Réserver d’autres mélodies, registres et tempos à l’évaluation finale. Figer les cas avant le réglage.
4. Adopter la variante seulement si elle réduit les erreurs de durée sur les tenues sans perdre de répétitions, de sauts ou de silences sur le jeu réservé. Vérifier aussi les durées, le taux de prises refusées et le temps de calcul. Conserver un cas de régression par défaut corrigé.

## Essai sur téléphone

Faire chanter une phrase connue puis une idée libre, avec accord des participants. Alterner l’ordre des versions entre les séances. Utiliser le même téléphone et la même sortie audio pour chaque comparaison. Essayer pièce calme, bruit ambiant, voix douce et registres variés.

Chronométrer de la fin de la prise à la validation par le musicien. Compter les corrections de hauteur, d’octave et de rythme, les changements de tempo, les nouvelles prises et les abandons. Relever séparément le délai avant la préécoute. Pour une idée libre, demander au musicien si le résultat correspond à son intention.

Conserver uniquement des résultats agrégés par condition, sans compte ni télémétrie. Ne verser aucune prise réelle dans le dépôt ou la CI. Publier les effectifs et les limites de l’essai avec les résultats.
