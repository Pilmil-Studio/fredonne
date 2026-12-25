# Spécification — Mode pupitre live et pédale Bluetooth HID

## Objectif

Rendre le mode pupitre utilisable en répétition et en concert (salle sombre ou lumineuse), mains libres avec une pédale Bluetooth HID standard (AirTurn, PageFlip, Donner, BlueTurn…), tout en gardant des commandes accessibles en un appui simple (WCAG 2.5.1).

## 1. Mode pupitre nocturne et curseur synchronisé

Reprise et achèvement du lot `refonte/tahiti-pupitre-nocturne` :
- Palette nocturne dédiée (`FredonnePalette.nocturnal()`) : fond `#0D0D0C`, encre chaude `#EAE3D2`, contrastes WCAG 2.2 AA mesurés (`>= 7:1` pour les textes, `>= 3:1` pour les bordures).
- Barres système Android accordées dynamiquement via `SystemBarsAppearance(darkBackground = nightMode || isSystemInDarkTheme())`.
- `PlaybackCursor.kt` (`core/music`) : calcul pur et neutre de la mesure, du temps, de la progression et du chrono (`m:ss`), synchronisé sur `ToneSynthesizer` et résistant à une boucle d’une mesure ou d’un événement (`playbackEventTick`).
- `PupitrePlaybackStrip` : bandeau permanent affichant mesure/total, temps, **note jouée en texte** (exigence accessibilité), chrono et barre de progression interpolée.
- `PupitreBeatIndicator` : pulsation visuelle synchronisée sur `playbackEventTick` et resynchronisée sans dérive entre les événements.
- `SaveStatus` : badge discret `Brouillon`, `Enregistrement…`, `Enregistré` ou `Échec · Réessayer` (jamais bloqué sur `Enregistrement…` pendant la lecture grâce à `withoutTransientState()`).

## 2. Pédale Bluetooth HID (`PageTurner.kt`)

Extension de `t3/pedale-changement-page` (`86600a5`) :
- Manifeste Android : `android:configChanges="keyboard|keyboardHidden|navigation"` afin qu’appairer/réveiller une pédale ne recrée pas l’activité ni ne coupe la lecture.
- Touches reconnues (sans modificateur Alt/Ctrl/Meta) :
  - `PageDown` / `PageUp` (toujours actifs hors modale de saisie).
  - Flèches `DirectionDown`/`DirectionRight` et `DirectionUp`/`DirectionLeft` (actifs au pupitre, ou quand aucun champ texte n’a le focus).
  - `VolumeDown` / `VolumeUp` (activables via `allowVolumeKeys`).
  - `Spacebar` / `Enter` (actifs en mode `PLAY_PAUSE_AND_NEXT`).
- Modes de pédale persistés (`FredonnePrefs`, Android + iOS) :
  - `PAGE_TURN` : défilement aligné sur les systèmes de portée avec 1 système de recouvrement.
  - `HALF_PAGE_TURN` : avance/recul d’environ la moitié de la hauteur visible (inspiré forScore).
  - `PLAY_PAUSE_AND_NEXT` : pédale gauche = Lire/Arrêter, pédale droite = Page suivante.
  - `swapDirection: Boolean` : inversion gauche/droite pour pédales branchées à l’envers.
- Diagnostic en direct : état `PedalDiagnostic(keyLabel, actionLabel, timestampMs)` exposé dans le widget « Tester ma pédale » (Réglages et panneau Pédale du pupitre).

## 3. Ergonomie scène et répétition

- **Tourne-page tactile et boutons explicites** : zones de tap bord gauche (page préc.) / bord droit (page suiv.) sur la portée en mode pupitre, doublées de boutons `Page −` / `Page +` (`>= 48 dp`) pour TalkBack/VoiceOver.
- **Anticipation du défilement (lookahead)** : pendant la lecture, la portée défile dès que le système joué atteint le tiers inférieur de la fenêtre pour laisser lire la suite à l’avance.
- **Défilement continu automatique** : mode optionnel réglable (systèmes par minute) pour jouer en acoustique sans lecture synthétique.
- **Repli/dépli explicite du panneau de commandes** : bouton `Masquer les commandes` / `Afficher les commandes` (jamais d’auto-masquage temporisé qui piège un lecteur d’écran).
- **Commandes rapides** : `−5` / `+5 BPM`, bascule `Écrit / Sons réels`, accompagnement harmonique léger facultatif (`synthesizeAccompaniment`), raccourcis directs **Accordeur** et **Joue avec moi**.
- **Liste de concert** : lorsque la partition est ouverte depuis une liste de concert, barre de navigation `‹ Morceau préc.` / `Morceau suiv. ›` avec position `i / n`.

## Critères d’acceptation

- `PlaybackCursorTest` et `PageTurnerTest` couvrent les cas limites (1 seul système, grande police `fontScale = 2f`, demi-page, inversion, volume, mode lecture/page suivante).
- Le flux E2E émulateur `03_pupitre_live_and_night.yaml` et les `adb shell input keyevent` (`PAGE_DOWN`, `PAGE_UP`, `DPAD_RIGHT`, `DPAD_LEFT`, `VOLUME_DOWN`) vérifient la réaction du pupitre et du testeur de pédale.
