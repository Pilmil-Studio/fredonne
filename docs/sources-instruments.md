# Sources des transpositions et des tessitures

Références musicales correspondant aux 20 instruments déclarés dans `core/music/src/main/kotlin/fr/fredonne/core/music/Instruments.kt`.

## Conventions

- Les tessitures sont indiquées en **hauteurs écrites** (telles que lues par l'instrumentiste). Pour les instruments en ut non transpositeurs, la hauteur écrite coïncide avec la hauteur sonore.
- Les transpositions décrivent la hauteur sonore produite lorsqu'un *do* écrit (do 4) est joué.
- Le trombone modélisé est le trombone ténor en ut (clé de Fa), conformément à l'usage d'orchestre et aux éditions pédagogiques courantes.
- Les bornes de tessiture servent d'avertissement confortable : aucune note hors repère n'est bloquée à la saisie.

## Transpositions et tessitures écrites

| Instrument (`id`) | Transposition (son réel pour un *do* écrit) | Clé | Tessiture écrite |
|---|---|---|---|
| Flûte (`flute`) | Ut (aucune) | Sol | Do4 – Do7 |
| Hautbois (`oboe`) | Ut (aucune) | Sol | Sib3 – La6 |
| Clarinette en Sib (`clarinet_bb`) | Seconde majeure plus bas | Sol | Mi3 – Do7 |
| Saxophone soprano (`sax_soprano`) | Seconde majeure plus bas | Sol | Sib3 – Fa6 |
| Saxophone alto (`sax_alto`) | Sixte majeure plus bas | Sol | Sib3 – Fa6 |
| Saxophone ténor (`sax_tenor`) | Neuvième majeure plus bas | Sol | Sib3 – Fa6 |
| Saxophone baryton (`sax_baritone`) | Treizième majeure plus bas | Sol | Sib3 – Fa6 |
| Trompette en Sib (`trumpet_bb`) | Seconde majeure plus bas | Sol | Fa#3 – Do6 |
| Cor en Fa (`horn_f`) | Quinte juste plus bas | Sol | Fa#2 – Do6 |
| Trombone ténor (`trombone`) | Ut (aucune) | Fa | Mi2 – Sib4 |
| Violon (`violin`) | Ut (aucune) | Sol | Sol3 – Mi7 |
| Harpe celtique (`harp_celtic`) | Ut (diatonique) | Sol / Fa | Do2 – La6 |
| Harpe à pédales (`harp_pedal`) | Ut (47 cordes) | Sol / Fa | Dob1 – Sol#7 |
| Guitare (`guitar`) | Octave inférieure | Sol | Mi3 – Si6 |
| Guitare basse électrique (`bass_electric`) | Octave inférieure | Fa | Mi2 – Sol4 |
| Contrebasse (`contrabass`) | Octave inférieure | Fa | Mi2 – Ré4 |
| Voix soprano (`voice_soprano`) | Ut | Sol | Do4 – Do6 |
| Voix alto (`voice_alto`) | Ut | Sol | Sol3 – Ré5 |
| Voix ténor (`voice_tenor`) | Ut | Sol 8vb | Do3 – Do5 |
| Voix basse (`voice_bass`) | Ut | Fa | Mi2 – Mi4 |

## Références consultées

- **Yale University Library**, *Vocal ranges* (d'après le *New Harvard Dictionary of Music* et *Grove Music Online*). https://web.library.yale.edu/printpdf/cataloging/music/vocal-ranges
- **Vienna Symphonic Library (VSL)**, *Tenor trombone: Range*. https://vsl.co.at/en/Tenor_trombone/Range
- **Orchestral Library**, *Range reference table*. https://orchestralibrary.com/reftables/rang.html
- **New World Encyclopedia**, *French horn*. https://www.newworldencyclopedia.org/entry/French_horn
- **Samuel Adler**, *The Study of Orchestration* (référence générale d'orchestration).
- **Wikipédia (en)**, articles *List of transposing instruments*, *Clarinet*, *Violin*, *Double bass*, *Pedal harp*, *Bass guitar tuning*.
