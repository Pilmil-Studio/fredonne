package fr.fredonne.app

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

class AndroidFredonnePrefs(context: Context) : FredonnePrefs {

    private val prefs = context.getSharedPreferences("fredonne_prefs", Context.MODE_PRIVATE)

    override var onboarded: Boolean
        get() = prefs.getBoolean(KEY_ONBOARDED, false)
        set(value) = prefs.edit().putBoolean(KEY_ONBOARDED, value).apply()

    override var preferredInstrumentId: String?
        get() = prefs.getString(KEY_INSTRUMENT, null)
        set(value) = prefs.edit().putString(KEY_INSTRUMENT, value).apply()

    override var keyboardOctaves: Int?
        get() = if (prefs.contains(KEY_KEYBOARD_OCTAVES)) prefs.getInt(KEY_KEYBOARD_OCTAVES, 0).takeIf { it in 1..2 } else null
        set(value) {
            if (value == null) prefs.edit().remove(KEY_KEYBOARD_OCTAVES).apply()
            else prefs.edit().putInt(KEY_KEYBOARD_OCTAVES, value).apply()
        }

    override var keyboardScaleOnly: Boolean
        get() = prefs.getBoolean(KEY_KEYBOARD_SCALE_ONLY, false)
        set(value) = prefs.edit().putBoolean(KEY_KEYBOARD_SCALE_ONLY, value).apply()

    override var language: String?
        get() = prefs.getString(KEY_LANGUAGE, null)
        set(value) {
            if (value == null) prefs.edit().remove(KEY_LANGUAGE).apply()
            else prefs.edit().putString(KEY_LANGUAGE, value).apply()
        }

    override var pupitreNightMode: Boolean
        get() = prefs.getBoolean(KEY_PUPITRE_NIGHT, false)
        set(value) = prefs.edit().putBoolean(KEY_PUPITRE_NIGHT, value).apply()

    override var scaleCheckEnabled: Boolean
        get() = prefs.getBoolean(KEY_SCALE_CHECK, true)
        set(value) = prefs.edit().putBoolean(KEY_SCALE_CHECK, value).apply()

    override var showNoteNamesOnStaff: Boolean
        get() = prefs.getBoolean(KEY_SHOW_NOTE_NAMES, false)
        set(value) = prefs.edit().putBoolean(KEY_SHOW_NOTE_NAMES, value).apply()

    override var playNoteOnTap: Boolean
        get() = prefs.getBoolean(KEY_PLAY_NOTE_ON_TAP, true)
        set(value) = prefs.edit().putBoolean(KEY_PLAY_NOTE_ON_TAP, value).apply()

    override var pedalMode: String?
        get() = prefs.getString(KEY_PEDAL_MODE, null)
        set(value) {
            if (value == null) prefs.edit().remove(KEY_PEDAL_MODE).apply()
            else prefs.edit().putString(KEY_PEDAL_MODE, value).apply()
        }

    override var pedalSwapDirection: Boolean
        get() = prefs.getBoolean(KEY_PEDAL_SWAP, false)
        set(value) = prefs.edit().putBoolean(KEY_PEDAL_SWAP, value).apply()

    override var pedalAllowVolumeKeys: Boolean
        get() = prefs.getBoolean(KEY_PEDAL_VOLUME, false)
        set(value) = prefs.edit().putBoolean(KEY_PEDAL_VOLUME, value).apply()

    override var libraryMetaSerialized: String?
        get() = prefs.getString(KEY_LIBRARY_META, null)
        set(value) {
            if (value == null) prefs.edit().remove(KEY_LIBRARY_META).apply()
            else prefs.edit().putString(KEY_LIBRARY_META, value).apply()
        }

    private companion object {
        const val KEY_ONBOARDED = "onboarded"
        const val KEY_INSTRUMENT = "preferred_instrument"
        const val KEY_KEYBOARD_OCTAVES = "keyboard_octaves"
        const val KEY_KEYBOARD_SCALE_ONLY = "keyboard_scale_only"
        const val KEY_LANGUAGE = "language"
        const val KEY_PUPITRE_NIGHT = "pupitre_night_mode"
        const val KEY_SCALE_CHECK = "scale_check_enabled"
        const val KEY_SHOW_NOTE_NAMES = "show_note_names_on_staff"
        const val KEY_PLAY_NOTE_ON_TAP = "play_note_on_tap"
        const val KEY_PEDAL_MODE = "pedal_mode"
        const val KEY_PEDAL_SWAP = "pedal_swap_direction"
        const val KEY_PEDAL_VOLUME = "pedal_allow_volume"
        const val KEY_LIBRARY_META = "library_meta"
    }
}

@Composable
actual fun rememberFredonnePrefs(): FredonnePrefs {
    val context = LocalContext.current
    return remember { AndroidFredonnePrefs(context) }
}
