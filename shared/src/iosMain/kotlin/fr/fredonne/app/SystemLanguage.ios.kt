package fr.fredonne.app

import platform.Foundation.NSLocale
import platform.Foundation.preferredLanguages

actual fun systemLanguageCode(): String =
    (NSLocale.preferredLanguages.firstOrNull() as? String) ?: "fr"
