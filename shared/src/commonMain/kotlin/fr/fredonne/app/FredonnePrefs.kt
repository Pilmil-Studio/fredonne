package fr.fredonne.app

import androidx.compose.runtime.Composable

interface FredonnePrefs {
    var onboarded: Boolean
    var preferredInstrumentId: String?

    /** Étendue du mini-clavier (1 ou 2 octaves) ; null = automatique selon la largeur. */
    var keyboardOctaves: Int?

    /** Clavier simplifié affichant uniquement les notes de la gamme courante. */
    var keyboardScaleOnly: Boolean get() = false; set(_) {}

    /** Langue de l'interface (« fr », « en », « es », « de », « it », « pt ») ; null = système. */
    var language: String?

    /** Mode pupitre nocturne basse lumière. */
    var pupitreNightMode: Boolean get() = false; set(_) {}

    /** Vérification douce des notes hors gamme (style correcteur). */
    var scaleCheckEnabled: Boolean get() = true; set(_) {}

    /** Affichage facultatif des noms de notes sous la portée écran. */
    var showNoteNamesOnStaff: Boolean get() = false; set(_) {}

    /** Préécoute automatique d'une note lorsqu'on la touche sur la portée. */
    var playNoteOnTap: Boolean get() = true; set(_) {}

    /** Mode de pédale Bluetooth : "page", "half" ou "play_next". */
    var pedalMode: String? get() = null; set(_) {}

    /** Inverse la gauche et la droite sur une pédale Bluetooth. */
    var pedalSwapDirection: Boolean get() = false; set(_) {}

    /** Autorise les touches Volume comme pédale de changement de page. */
    var pedalAllowVolumeKeys: Boolean get() = false; set(_) {}

    /** Favoris, dossiers et listes de concert sérialisés hors ligne. */
    var libraryMetaSerialized: String? get() = null; set(_) {}
}

@Composable
expect fun rememberFredonnePrefs(): FredonnePrefs
