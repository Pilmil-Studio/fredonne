# Feuille de route de Fredonne

Mise à jour du 13 décembre 2026. Voir les [principes de conception](docs/conception.md).

## Cap produit

Permettre de fredonner, de corriger puis de jouer ou partager une mélodie pour son instrument, même sans connaître le solfège. Conserver la gratuité, le fonctionnement local sans réseau, sans compte, sans publicité et sans traceur. Garder les formats ouverts et le traitement audio sur l’appareil.

Les versions ci-dessous sont des lots proposés. Une case reste ouverte jusqu’à validation, y compris si une première implémentation existe. Android est publié. Sur iOS, le micro, la lecture, les fichiers, la bibliothèque et le QR ont des implémentations à éprouver sur appareil.

## P0 · 1.1 · Préserver le travail et produire une partition fiable

- [ ] Enregistrer chaque partition et chaque brouillon automatiquement, y compris lors des changements et du passage en arrière-plan. Retrouver la bonne version après redémarrage, sans doublon. Afficher l’état de sauvegarde et signaler les erreurs sans perdre les modifications.
- [ ] Permettre de restaurer des versions antérieures et les partitions mises à la corbeille.
- [ ] Protéger la mélodie lors de la dictée. Refuser les résultats vides ou trop bruités, proposer écoute, nouvel essai, annulation et remplacement explicite réversible. Signaler les échecs du micro.
- [ ] Enregistrer le PDF à la destination choisie dans Fichiers sur iOS. Distinguer annulation, erreur et succès, puis vérifier que le fichier peut être rouvert et partagé.
- [ ] Utiliser les symboles SMuFL de Bravura hors ligne pour la portée et le PDF. Positionner les clés et armures, soigner les ligatures, les groupements rythmiques, les espacements et les collisions.
- [ ] Imprimer le vrai titre, supprimer la promotion en pied de page et paginer sans omettre de mesures. Vérifier la lisibilité des paroles, des notes extrêmes et du QR.

### Premier lot en attente de validation

La branche de travail contient la sauvegarde par partition et brouillon, la préécoute avant remplacement, le choix de destination du PDF sur iOS et la pagination. Les clés, armures, altérations accidentelles et silences utilisent les mêmes contours de [Bravura](https://github.com/steinbergmedia/bravura) à l’écran et dans le PDF. Les tracés sont extraits avec `python3 scripts/extraire-bravura.py /chemin/vers/Bravura.otf` et fontTools. La [licence](core/music/licenses/Bravura-OFL.txt) est accessible dans À propos.

La branche contient aussi l’historique restaurable par partition (20 versions au plus, une toutes les dix minutes sauf effacement important), la corbeille avec restauration et suppression définitive, le rejet des prises bruitées ou peu fiables, les ligatures des croches et subdivisions et l’adaptation des systèmes aux paroles et aux registres extrêmes. Une prise jugée peu fiable n’est jamais appliquée d’office : le musicien peut l’écouter s’il le demande, puis décider.

Restent à contrôler sur appareil les seuils de fiabilité de la dictée avec de vraies voix et des bruits variés, les gros documents et les temps de sauvegarde pendant la saisie.

### Premiers éléments P1 en attente de validation

La branche ajoute aussi l’import du MusicXML compressé (.mxl), l’export audio WAV, la saisie et l’affichage au choix en notes écrites ou en sons réels pour les instruments transpositeurs, la hauteur et le niveau en direct pendant la dictée avec un décompte d’une mesure, un métronome audible et un décompte avant la lecture, et un clavier d’une ou deux octaves aux touches décrites pour TalkBack et VoiceOver. Ces éléments ne sont ni compilés ni essayés sur appareil.

L’accueil propose de fredonner, de jouer ou d’écrire, avec accès à l’exemple, à l’import et à la bibliothèque. Seul le choix de fredonner à l’accueil peut déclencher une demande de micro. Le mode sombre suit le système. Sur écran large ou en paysage, la portée et les commandes peuvent s’afficher côte à côte.

Le mode pupitre agrandit la portée et la suit pendant la lecture. Il propose la boucle, le ralentissement, le métronome audible et le décompte. L’écran reste allumé pendant son utilisation. Le métronome visuel en lecture et l’accompagnement restent à intégrer au pupitre.

Contrôler sur iPhone et iPad la première ouverture avec micro refusé, la fermeture du pupitre, la rotation pendant la saisie et la lisibilité à grande taille de texte. Les captures Paparazzi doivent être régénérées avec les écrans validés.

### Preuves attendues avant diffusion

- [ ] Tester sur données fabriquées la reprise après interruption, les changements entre deux partitions, une écriture refusée, le silence et une prise annulée.
- [ ] Comparer écran et PDF sur plusieurs clés, armures et instruments transpositeurs. Vérifier les première et dernière mesures d’une longue partition, puis ouvrir le PDF dans un lecteur indépendant.
- [ ] Faire passer les tests communs, Android et simulateur iOS en CI. Sur iPhone et iPad, essayer le refus des permissions, les écouteurs Bluetooth, les interruptions, les changements de sortie, l’export local et le partage AirDrop.

## P1 · 1.2 · Créer sans apprentissage préalable

- [ ] Ouvrir directement sur « Fredonner une idée », « Jouer une mélodie » et « Écrire une partition ». Garder import, exemple et compositions accessibles. Demander le micro à la première utilisation.
- [ ] Organiser la navigation autour de Mes partitions, Créer, Répéter et Outils. Proposer vignettes musicales, recherche, favoris et dossiers. Réunir accordeur, métronome et transposition rapide.
- [ ] Donner la priorité à la portée dans l’éditeur plein écran. Agrandir les touches, rendre visibles les actions principales, distinguer tonalité réelle et écrite, déplacer les notes par glissement vertical avec loupe.
- [ ] Pendant la prise, visualiser le signal et la hauteur en direct. Détecter le tempo, régler la quantification, signaler et corriger les notes incertaines, comparer chant et transcription, enchaîner des phrases, ajouter ou créer une partition et transposer aussitôt.
- [ ] Mesurer les erreurs de hauteur et de rythme avec voix synthétiques, bruits variés et essais consentis sur appareil. Ne conserver aucune prise réelle dans le dépôt.
- [ ] Unifier l’interface autour du papier ivoire, de l’encre anthracite, du vert sauge et de la terre cuite. Utiliser la typographie système, un mode sombre, des animations discrètes et des retours haptiques.
- [ ] Adapter l’interface au paysage et à l’iPad. Soigner les gestes de retour et de fermeture, les menus contextuels, les tailles de texte et VoiceOver, y compris pour la portée et les touches noires.

## P1 · 1.3 · Répéter, échanger et élargir le public

- [ ] Importer le MusicXML compressé (.mxl), exporter le son en WAV ou AAC et proposer aperçu PDF, impression dont AirPrint, AirDrop et partage vers d’autres applications.
- [ ] Créer un mode pupitre plein écran avec boucle, ralentissement, métronome visuel et accompagnement. Faciliter le partage par QR et l’export de parties pour plusieurs instruments.
- [ ] Pour les élèves et professeurs, proposer exercices courts, noms de notes facultatifs et échange de partitions. Pour les débutants, proposer un clavier simplifié et des corrections guidées.
- [ ] Extraire les textes de l’interface, traduire en anglais puis en espagnol, allemand, italien et portugais. Adapter les noms de notes et conventions musicales.
- [ ] Préparer les fiches App Store et Google Play et actualiser le site autour du parcours chant, partition, instrument. Tester ce parcours sans aide avec des élèves, musiciens d’harmonie et débutants, sans télémétrie.
- [ ] Accélérer la capture depuis un widget et les raccourcis Siri.

## P2 · 2.0 · Élargir la création musicale

- [ ] Éditer deux portées et deux voix simultanées, dont le piano, avec vérification par `Verifier.checkTwoVoices`, chiffrage d’accords, accompagnement automatique et capodastre.
- [ ] Saisir par MIDI Bluetooth et USB. Sur iPad, sélectionner, déplacer et annoter avec Apple Pencil, ajouter des raccourcis clavier.
- [ ] Proposer les modulations métriques en fractions exactes, les chiffrages irréguliers et les tuplets imbriqués après les parcours courants.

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
