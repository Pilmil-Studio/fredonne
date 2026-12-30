# Feuille de route de Fredonne

Mise à jour du 25 décembre 2026. Voir les [principes de conception](docs/conception.md) et les spécifications dans [specs/](specs/).

Sur cette mise à jour, les tests JVM, Android, lint, mesures de dictée synthétiques, captures Paparazzi (clair, sombre, pupitre nocturne, allemand `fontScale=2`, tablette) et la vérification émulateur Android (flux principaux, correction de gamme douce, mode pupitre, pédale Bluetooth HID, 0 crash/ANR) ont été exécutés localement. Les cases exigeant un iPhone/iPad physique, des essais humains, un logiciel tiers (Dorico/MuseScore) ou des widgets/Siri restent ouvertes.

## Cap produit

Permettre de fredonner, de corriger puis de jouer ou partager une mélodie pour son instrument, même sans connaître le solfège. Conserver la gratuité, le fonctionnement local sans réseau, sans compte, sans publicité et sans traceur. Garder les formats ouverts et le traitement audio sur l’appareil.

Les versions ci-dessous sont des lots proposés. Une case reste ouverte jusqu’à validation, y compris si une première implémentation existe. Android est publié. Sur iOS, le micro, la lecture, les fichiers, la bibliothèque et le QR ont des implémentations à éprouver sur appareil.

Le parcours à privilégier sur téléphone va de l’idée chantée à la partie jouable pour son instrument, puis à la répétition et au partage. Le vérifier avec des musiciens amateurs, des professeurs et leurs élèves, notamment en harmonie et en fanfare.

## P0 · 1.1 · Préserver le travail et produire une partition fiable

- [x] Enregistrer chaque partition et chaque brouillon automatiquement, y compris lors des changements et du passage en arrière-plan. Retrouver la bonne version après redémarrage, sans doublon. Afficher l’état de sauvegarde et signaler les erreurs sans perdre les modifications.
- [x] Permettre de restaurer des versions antérieures et les partitions mises à la corbeille.
- [x] Protéger la mélodie lors de la dictée. Refuser les résultats vides ou trop bruités, proposer écoute, nouvel essai, annulation et remplacement explicite réversible. Signaler les échecs du micro.
- [ ] Enregistrer le PDF à la destination choisie dans Fichiers sur iOS. Distinguer annulation, erreur et succès, puis vérifier que le fichier peut être rouvert et partagé.
- [x] Utiliser les symboles SMuFL de Bravura hors ligne pour la portée et le PDF. Positionner les clés et armures, soigner les ligatures, les groupements rythmiques, les espacements et les collisions.
- [x] Imprimer le vrai titre, supprimer la promotion en pied de page et paginer sans omettre de mesures. Vérifier la lisibilité des paroles, des notes extrêmes et du QR.

### Premier lot en attente de validation

La branche de travail contient la sauvegarde par partition et brouillon, la préécoute avant remplacement, le choix de destination du PDF sur iOS et la pagination. Les clés, armures, altérations accidentelles et silences utilisent les mêmes contours de [Bravura](https://github.com/steinbergmedia/bravura) à l’écran et dans le PDF. Les tracés sont extraits avec `python3 scripts/extraire-bravura.py /chemin/vers/Bravura.otf` et fontTools. La [licence](core/music/licenses/Bravura-OFL.txt) est accessible dans À propos.

La branche contient aussi l’historique restaurable par partition (20 versions au plus, une toutes les dix minutes sauf effacement important), la corbeille avec restauration et suppression définitive, le rejet des prises bruitées ou peu fiables, les ligatures des croches et subdivisions et l’adaptation des systèmes aux paroles et aux registres extrêmes. Une prise jugée peu fiable n’est jamais appliquée d’office : le musicien peut l’écouter s’il le demande, puis décider.

Restent à contrôler sur appareil les seuils de fiabilité de la dictée avec de vraies voix et des bruits variés, les gros documents et les temps de sauvegarde pendant la saisie.

### Premiers éléments P1 en attente de validation

La branche ajoute aussi l’import du MusicXML compressé (.mxl), l’export audio WAV, la saisie et l’affichage au choix en notes écrites ou en sons réels pour les instruments transpositeurs, la hauteur et le niveau en direct pendant la dictée avec un décompte d’une mesure, un métronome audible et un décompte avant la lecture, et un clavier d’une ou deux octaves aux touches décrites pour TalkBack et VoiceOver. Les essais sur appareil restent à faire.

L’accueil propose de fredonner, de jouer ou d’écrire, avec accès à l’exemple, à l’import et à la bibliothèque. Seul le choix de fredonner à l’accueil peut déclencher une demande de micro. Le mode sombre suit le système. Sur écran large ou en paysage, la portée et les commandes peuvent s’afficher côte à côte.

Le mode pupitre agrandit la portée et la suit pendant la lecture. Il propose la boucle, le ralentissement, le métronome audible et le décompte. L’écran reste allumé pendant son utilisation. Le métronome visuel en lecture et l’accompagnement restent à intégrer au pupitre.

Contrôler sur iPhone et iPad la première ouverture avec micro refusé, la fermeture du pupitre, la rotation pendant la saisie et la lisibilité à grande taille de texte. Les captures Paparazzi doivent être régénérées avec les écrans validés.

La dictée permet de réécouter une même prise à la noire, à la croche ou à la double croche et de régler son tempo entre 30 et 240 BPM avant validation. L’annulation restaure le tempo précédent. Vérifier la fluidité du curseur sur une prise de 20 secondes. L’aide aux mesures incomplètes propose des silences ou la prolongation de la dernière note quand la durée le permet. Chaque correction s’annule en une fois.

Le corpus de régression couvre les 20 instruments du catalogue en notes écrites et en sons réels, avec aller-retour MusicXML interne. La compatibilité avec les logiciels tiers reste à vérifier.

### Preuves attendues avant diffusion

- [x] Tester sur données fabriquées la reprise après interruption, les changements entre deux partitions, une écriture refusée, le silence et une prise annulée.
- [ ] Comparer écran et PDF sur plusieurs clés, armures et instruments transpositeurs. Vérifier les première et dernière mesures d’une longue partition, puis ouvrir le PDF dans un lecteur indépendant.
- [ ] Faire passer les tests communs, Android et simulateur iOS en CI. Sur iPhone et iPad, essayer le refus des permissions, les écouteurs Bluetooth, les interruptions, les changements de sortie, l’export local et le partage AirDrop.
- [ ] Confronter les sorties à Dorico et MuseScore sur un corpus fabriqué. Contrôler chaque instrument, les changements d’octave, les tonalités et les durées, y compris les échanges MusicXML dans les deux sens.
- [ ] Mesurer la régularité des clics, la latence des touches et les interruptions audio. Tester les limites de mémoire, les fichiers volumineux, les partitions longues et la récupération après arrêt brutal.

### Objectifs proposés pour les essais

Ces seuils sont des cibles à valider. Publier le protocole, les appareils, les versions du système, le nombre d’essais et les résultats séparés par appareil. Utiliser des mesures locales et un corpus versionné de données fabriquées.

| Indicateur | Cible | Mesure |
|---|---:|---|
| Démarrage à froid | < 1,5 s | Du lancement à la première action possible |
| Accès au fredonnement | 1 action | Depuis l’accueil ou l’éditeur, autorisation déjà accordée |
| Latence du clavier | < 30 ms | Du toucher au début du son sur haut-parleur intégré · Synthèse JVM : médiane 3,47 ms, p95 5,04 ms (15 exécutions, à valider sur appareil physique) |
| Fluidité | 60 images/s | Défilement et saisie sur partition longue, relever aussi les images manquées (appareil physique à valider) |
| Transcription | < 3 s | De la fin d’une prise de 20 s à la préécoute disponible · Synthétique JVM : 131 ms pour 20 s (40 notes), 381 ms pour 60 s (120 notes) |
| Hauteurs sur son propre | > 95 % | Notes correctement appariées, octave comprise, rapportées aux notes attendues · Synthétique JVM : 100,00 % hauteurs et rythme (48/48 notes) ; voix humaines à valider |
| Transposition | 100 % | Cas conformes aux hauteurs écrites et réelles de référence pour chaque instrument (20/20 instruments vérifiés par tests JVM) |
| Reprise | 100 % | Scénarios d’interruption avec restitution du dernier état enregistré |
| Import MusicXML | > 99 % | Aller-retour MusicXML 4.0 / `.mxl` synthétique JVM : 100,00 % (20/20 cas : 20 instruments, 2 voix, accords, chiffrages irréguliers, modulations, tuplets imbriqués) ; Dorico/MuseScore tiers à valider |
| Métronome | ≤ 1 ms | Génération des horodatages vérifiée sur 36 métriques (100 mesures) ; gigue audio matérielle à mesurer sur appareil physique |
| Hors ligne | 100 % | Parcours musicaux terminés en mode avion |

## P1 · 1.2 · Créer et corriger sur téléphone

Suivre le [protocole de recherche sur la dictée](specs/recherche-dictee.md) pour comparer les versions du moteur et mesurer le temps de correction sur téléphone.

- [x] Ouvrir directement sur « Fredonner une idée », « Jouer une mélodie » et « Écrire une partition ». Garder import, exemple et compositions accessibles. Demander le micro au premier usage.
- [x] Afficher en direct niveau et hauteur. Détecter le tempo et la tonalité, corriger les sauts d’octave, atténuer vibrato et bruit, reconnaître le sifflement et les instruments monophoniques.
- [x] Recalculer une prise sans rechanter en ajustant la quantification, la sensibilité, le découpage et la durée minimale des notes. Dépasser la limite de 20 secondes en maîtrisant mémoire et temps de calcul. Importer les enregistrements locaux WAV/M4A (iOS Dictaphone à éprouver sur appareil physique).
- [x] Marquer les notes incertaines en orange avec un repère accessible, comparer en synchronisation le chant original et la restitution, corriger avant validation. Enchaîner les phrases, ajouter, remplacer ou créer une partition et transposer aussitôt.
- [ ] Mesurer hauteur et rythme sur voix synthétiques, puis lors d’essais consentis avec différents registres, bruits et microphones. Garder les prises réelles hors du dépôt.
- [x] Toucher une note pour la sélectionner et l’entendre, glisser verticalement avec loupe pour changer sa hauteur et horizontalement pour la déplacer. Modifier la durée par double toucher, ouvrir les actions par appui long et zoomer par pincement.
- [x] Sélectionner plusieurs mesures, copier, déplacer, transposer et annuler. Jouer en continu en glissant sur le clavier avec retour sonore immédiat et vibrations discrètes.
- [ ] Distinguer sons réels et notes écrites. Garder les commandes principales visibles et adapter le plein écran au paysage et à l’iPad. Soigner les gestes de retour, la taille du texte, les menus contextuels et VoiceOver pour la portée et toutes les touches.
- [x] Harmoniser papier ivoire, encre anthracite, vert sauge et terre cuite avec la typographie système, le mode sombre et des animations discrètes.

### Gravure et impression

- [x] Dessiner les liaisons de prolongation et d’expression, les chiffres de triolets, les nuances, les articulations, les reprises et les fins alternatives. Respecter les anacrouses et la séparation syllabique des paroles.
- [x] Placer les accords au-dessus de la portée (écran et PDF vectoriel). Affiner collisions et sauts de page, permettre de choisir le papier (A4/Letter) et la taille des portées. Prévisualiser dans l’appli et imprimer via l’OS (AirPrint et AirDrop à éprouver sur iPhone/iPad physiques).
- [ ] Faire relire une partition imprimée par un professeur et vérifier qu’elle peut être distribuée telle quelle en cours.

## P1 · 1.3 · Répéter et apprendre

- [x] Réunir accordeur, métronome et transposition rapide. En mode pupitre, proposer décompte, ralentissement, boucle, métronome visuel synchronisé et accompagnement facultatif.
- [x] « Joue avec moi » doit suivre la partition au micro, distinguer notes justes, écarts de hauteur, avance et retard avec repères visuels et accessibles. Identifier les passages difficiles, proposer une boucle et augmenter progressivement le tempo.
- [x] Expliquer la durée manquante dans une mesure. Proposer de compléter par des silences ou de prolonger la note précédente. Pour une tessiture dépassée, proposer un changement d’octave de la phrase. Préécoute, validation et annulation restent sous le contrôle du musicien.
- [x] Proposer des exercices courts, les noms de notes facultatifs, un clavier simplifié et l’enregistrement local de sa propre interprétation.

### Son et expressivité

- [ ] Évaluer à l’écoute le piano, la clarinette, la flûte et le saxophone en priorité. Comparer le synthétiseur avec des échantillons acoustiques libres dont la provenance, la licence et le poids sont documentés.
- [x] Prévoir plusieurs niveaux de vélocité, legato, staccato, tenuto, respirations des vents, nuances, réverbération réglable et variation humaine désactivable. Vérifier que la lecture de travail reste régulière et que l’export WAV ou AAC restitue les réglages.

## P1 · 1.4 · Distribuer à un ensemble

- [x] Générer en une action les parties de flûte, clarinette, saxophone alto, trompette, cor et une référence en sons réels. Vérifier les tessitures, proposer les adaptations d’octave avant export groupé.
- [x] Permettre au professeur de distribuer un exercice par QR sans compte. Chaque élève choisit instrument et tempo, écoute l’exemple, travaille une boucle et peut partager son interprétation.
- [x] Organiser la navigation autour de Mes partitions, Créer, Répéter et Outils. Ajouter vignettes musicales, recherche, favoris, dossiers et listes de concert.
- [x] Faciliter les échanges avec d’autres applications par MusicXML, MusicXML compressé (.mxl), MIDI, ABC, PDF et audio (Android `ACTION_VIEW`/`ACTION_SEND` + extensions et `Info.plist` iOS complétés ; parcours Fichiers/feuille de partage iOS à éprouver sur appareil physique).

## En parallèle dès la stabilisation de la version 1.1

- [x] Extraire les textes de l’interface et traduire en anglais puis en espagnol, allemand, italien et portugais. Adapter les noms de notes et les conventions musicales.
- [ ] Préparer les fiches App Store et Google Play et actualiser le site autour du parcours chant, partition, instrument. Tester ce parcours sans aide avec des élèves, musiciens d’harmonie et débutants, sans télémétrie.
- [ ] Accélérer la capture depuis un widget (widget Android « Fredonner » implémenté ; raccourcis Siri et widget iOS à faire sur macOS/iPhone).

## P2 · 2.0 · Composer et arranger

- [x] Éditer deux portées et deux voix simultanées, dont le piano (clé de Fa auto + accolade), avec vérification en direct par `Verifier.checkTwoVoices`, chiffrage d’accords éditable, accompagnement harmonique automatique désactivable et capodastre.
- [ ] Saisir par MIDI Bluetooth et USB (`MidiManager` Android + contrat et pilote Swift `CoreMIDI` iOS implémentés, essais matériels à faire). Ajouter les raccourcis clavier matériels (implémentés pour tablette/iPad/Chromebook). Sur iPad, sélectionner, déplacer et annoter avec Apple Pencil.
- [x] Proposer les modulations métriques en fractions exactes, les chiffrages irréguliers et les tuplets imbriqués après les parcours courants.

## P3 · Exploration

- [ ] Évaluer la reconnaissance locale de partitions photographiées, la correction des erreurs et le coût sur appareil.

## Acquis de la version Android 1.0

- **Moteur théorique & formats (`core:music`)** :
  - Modèle musical en fractions exactes (`Fraction`), transposition et instruments transpositeurs (`Instrument`, `Instruments`).
  - Import et export **MusicXML 4.0** (`MusicXmlCodec`, `<score-partwise version="4.0">` avec gestion de `<transpose>`, des points et des tuplets `<time-modification>`).
  - Import et export **MIDI standard** (`MidiCodec`, SMF Format 0 `.mid`).
  - Export **PDF A4 vectoriel** sans filigrane (`ScorePdfGenerator`) avec espacement logarithmique de Gourlay (1987).
  - Export et import **ABC** (`AbcCodec`) ; l'import passe par le collage de texte ou le QR Code (`ShareCodec.decodeAny`, `EditorState.importShareCode`).
  - Partage par **QR Code** découpé en plusieurs codes (`ShareCodec`, `QrChunker`, lecture par `QrScanner`).
  - Outils de répétition : accordeur chromatique (`ChromaticTuner`), métronome (`MetronomeEngine`), boucle de travail (`PracticeLoop`) et saisie d'une mélodie en fredonnant (`AudioMelodyTranscriber`).
  - Orthographe enharmonique contextuelle inspirée de **Meredith PS13 (2006)**, simplification automatique des armures $> 6$ altérations (`respellPractical`) et détection de tonalité par profils de **Krumhansl & Schmuckler (1990)** (`Theory.kt`).
  - Vérificateur de mesures, de tessiture et de contrepoint à deux voix : quintes/octaves parallèles, croisements de voix (**Fux / Tymoczko**) et dissonance sensorielle (**Plomp & Levelt 1965 / Sethares 1993**) (`Verifier.kt`).
- **Synthèse acoustique & interface (`shared`, `app`, `iosApp`)** :
  - Synthétiseur multi-timbres à 44,1 kHz (`ToneSynthesizer` : piano feutré à double corde, flûte, anche, cuivre, cordes), pondération d'isosonie **ISO 226:2023** et réverbération à filtres passe-tout (`RoomReverb`).
  - Portée interactive avec espacement logarithmique des durées, mini clavier de piano, historique annuler/rétablir, dialogue d'import/export MusicXML, MIDI et PDF (`FredonneApp.kt`, `ScoreExporter`).
