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

    override var language: String?
        get() = prefs.getString(KEY_LANGUAGE, null)
        set(value) {
            if (value == null) prefs.edit().remove(KEY_LANGUAGE).apply()
            else prefs.edit().putString(KEY_LANGUAGE, value).apply()
        }

    private companion object {
        const val KEY_ONBOARDED = "onboarded"
        const val KEY_INSTRUMENT = "preferred_instrument"
        const val KEY_KEYBOARD_OCTAVES = "keyboard_octaves"
        const val KEY_LANGUAGE = "language"
    }
}

@Composable
actual fun rememberFredonnePrefs(): FredonnePrefs {
    val context = LocalContext.current
    return remember { AndroidFredonnePrefs(context) }
}
