package fr.fredonne.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import platform.Foundation.NSUserDefaults

class IosFredonnePrefs : FredonnePrefs {

    private val defaults = NSUserDefaults.standardUserDefaults

    override var onboarded: Boolean
        get() = defaults.boolForKey(KEY_ONBOARDED)
        set(value) {
            defaults.setBool(value, forKey = KEY_ONBOARDED)
        }

    override var preferredInstrumentId: String?
        get() = defaults.stringForKey(KEY_INSTRUMENT)
        set(value) {
            if (value == null) {
                defaults.removeObjectForKey(KEY_INSTRUMENT)
            } else {
                defaults.setObject(value, forKey = KEY_INSTRUMENT)
            }
        }

    override var keyboardOctaves: Int?
        get() = if (defaults.objectForKey(KEY_KEYBOARD_OCTAVES) != null) {
            defaults.integerForKey(KEY_KEYBOARD_OCTAVES).toInt().takeIf { it in 1..2 }
        } else {
            null
        }
        set(value) {
            if (value == null) {
                defaults.removeObjectForKey(KEY_KEYBOARD_OCTAVES)
            } else {
                defaults.setInteger(value.toLong(), forKey = KEY_KEYBOARD_OCTAVES)
            }
        }

    override var language: String?
        get() = defaults.stringForKey(KEY_LANGUAGE)
        set(value) {
            if (value == null) {
                defaults.removeObjectForKey(KEY_LANGUAGE)
            } else {
                defaults.setObject(value, forKey = KEY_LANGUAGE)
            }
        }

    private companion object {
        const val KEY_ONBOARDED = "fredonne_onboarded"
        const val KEY_INSTRUMENT = "fredonne_preferred_instrument"
        const val KEY_KEYBOARD_OCTAVES = "fredonne_keyboard_octaves"
        const val KEY_LANGUAGE = "fredonne_language"
    }
}

@Composable
actual fun rememberFredonnePrefs(): FredonnePrefs = remember { IosFredonnePrefs() }
