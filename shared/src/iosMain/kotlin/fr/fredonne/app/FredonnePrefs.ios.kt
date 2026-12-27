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
            if (value == null) defaults.removeObjectForKey(KEY_INSTRUMENT)
            else defaults.setObject(value, forKey = KEY_INSTRUMENT)
        }

    override var keyboardOctaves: Int?
        get() = if (defaults.objectForKey(KEY_KEYBOARD_OCTAVES) != null) {
            defaults.integerForKey(KEY_KEYBOARD_OCTAVES).toInt().takeIf { it in 1..2 }
        } else {
            null
        }
        set(value) {
            if (value == null) defaults.removeObjectForKey(KEY_KEYBOARD_OCTAVES)
            else defaults.setInteger(value.toLong(), forKey = KEY_KEYBOARD_OCTAVES)
        }

    override var keyboardScaleOnly: Boolean
        get() = defaults.boolForKey(KEY_KEYBOARD_SCALE_ONLY)
        set(value) {
            defaults.setBool(value, forKey = KEY_KEYBOARD_SCALE_ONLY)
        }

    override var language: String?
        get() = defaults.stringForKey(KEY_LANGUAGE)
        set(value) {
            if (value == null) defaults.removeObjectForKey(KEY_LANGUAGE)
            else defaults.setObject(value, forKey = KEY_LANGUAGE)
        }

    override var pupitreNightMode: Boolean
        get() = defaults.boolForKey(KEY_PUPITRE_NIGHT)
        set(value) {
            defaults.setBool(value, forKey = KEY_PUPITRE_NIGHT)
        }

    override var scaleCheckEnabled: Boolean
        get() = if (defaults.objectForKey(KEY_SCALE_CHECK) == null) true else defaults.boolForKey(KEY_SCALE_CHECK)
        set(value) {
            defaults.setBool(value, forKey = KEY_SCALE_CHECK)
        }

    override var showNoteNamesOnStaff: Boolean
        get() = defaults.boolForKey(KEY_SHOW_NOTE_NAMES)
        set(value) {
            defaults.setBool(value, forKey = KEY_SHOW_NOTE_NAMES)
        }

    override var playNoteOnTap: Boolean
        get() = if (defaults.objectForKey(KEY_PLAY_NOTE_ON_TAP) == null) true else defaults.boolForKey(KEY_PLAY_NOTE_ON_TAP)
        set(value) {
            defaults.setBool(value, forKey = KEY_PLAY_NOTE_ON_TAP)
        }

    override var pedalMode: String?
        get() = defaults.stringForKey(KEY_PEDAL_MODE)
        set(value) {
            if (value == null) defaults.removeObjectForKey(KEY_PEDAL_MODE)
            else defaults.setObject(value, forKey = KEY_PEDAL_MODE)
        }

    override var pedalSwapDirection: Boolean
        get() = defaults.boolForKey(KEY_PEDAL_SWAP)
        set(value) {
            defaults.setBool(value, forKey = KEY_PEDAL_SWAP)
        }

    override var pedalAllowVolumeKeys: Boolean
        get() = defaults.boolForKey(KEY_PEDAL_VOLUME)
        set(value) {
            defaults.setBool(value, forKey = KEY_PEDAL_VOLUME)
        }

    override var libraryMetaSerialized: String?
        get() = defaults.stringForKey(KEY_LIBRARY_META)
        set(value) {
            if (value == null) defaults.removeObjectForKey(KEY_LIBRARY_META)
            else defaults.setObject(value, forKey = KEY_LIBRARY_META)
        }

    private companion object {
        const val KEY_ONBOARDED = "fredonne_onboarded"
        const val KEY_INSTRUMENT = "fredonne_preferred_instrument"
        const val KEY_KEYBOARD_OCTAVES = "fredonne_keyboard_octaves"
        const val KEY_KEYBOARD_SCALE_ONLY = "fredonne_keyboard_scale_only"
        const val KEY_LANGUAGE = "fredonne_language"
        const val KEY_PUPITRE_NIGHT = "fredonne_pupitre_night_mode"
        const val KEY_SCALE_CHECK = "fredonne_scale_check_enabled"
        const val KEY_SHOW_NOTE_NAMES = "fredonne_show_note_names"
        const val KEY_PLAY_NOTE_ON_TAP = "fredonne_play_note_on_tap"
        const val KEY_PEDAL_MODE = "fredonne_pedal_mode"
        const val KEY_PEDAL_SWAP = "fredonne_pedal_swap_direction"
        const val KEY_PEDAL_VOLUME = "fredonne_pedal_allow_volume"
        const val KEY_LIBRARY_META = "fredonne_library_meta"
    }
}

@Composable
actual fun rememberFredonnePrefs(): FredonnePrefs = remember { IosFredonnePrefs() }
