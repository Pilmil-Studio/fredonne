package fr.fredonne.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

enum class AppLanguage {
    FR,
    EN;

    /** Valeur persistée : null = automatique (langue du système). */
    val code: String get() = name.lowercase()

    companion object {
        /** Décode la préférence ; null ou inconnue = automatique. */
        fun fromPreference(code: String?, systemCode: String = systemLanguageCode()): AppLanguage =
            when (code?.lowercase()) {
                "fr" -> FR
                "en" -> EN
                else -> if (systemCode.lowercase().startsWith("en")) EN else FR
            }
    }
}

/** Langue de l'interface (état Compose). Français tant que l'application ne l'a pas appliquée. */
object Strings {
    var language by mutableStateOf(AppLanguage.FR)
}

/** Texte selon la langue courante ; le français sert de repli. */
fun tr(fr: String, en: String): String = if (Strings.language == AppLanguage.EN) en else fr

/** Code de langue du système (« fr », « en »…). */
expect fun systemLanguageCode(): String
