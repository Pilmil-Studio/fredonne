package fr.fredonne.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

enum class AppLanguage {
    FR,
    EN,
    ES,
    DE,
    IT,
    PT;

    /** Valeur persistée : null = automatique (langue du système). */
    val code: String get() = name.lowercase()

    companion object {
        /** Décode la préférence ; null ou inconnue = automatique. */
        fun fromPreference(code: String?, systemCode: String = systemLanguageCode()): AppLanguage =
            when (code?.lowercase()) {
                "fr" -> FR
                "en" -> EN
                "es" -> ES
                "de" -> DE
                "it" -> IT
                "pt" -> PT
                else -> fromSystem(systemCode)
            }

        private fun fromSystem(systemCode: String): AppLanguage {
            val code = systemCode.lowercase()
            return entries.firstOrNull { it != FR && code.startsWith(it.code) } ?: FR
        }
    }
}

/** Dictionnaires des langues autres que FR et EN, indexés par le texte français de [tr]. */
internal object Translations {
    fun lookup(language: AppLanguage, fr: String): String? = when (language) {
        AppLanguage.ES -> TRANSLATIONS_ES[fr]
        AppLanguage.DE -> TRANSLATIONS_DE[fr]
        AppLanguage.IT -> TRANSLATIONS_IT[fr]
        AppLanguage.PT -> TRANSLATIONS_PT[fr]
        else -> null
    }
}

/** Langue de l'interface (état Compose). Français tant que l'application ne l'a pas appliquée. */
object Strings {
    var language by mutableStateOf(AppLanguage.FR)
}

/** Texte selon la langue courante ; le français sert de repli, l'anglais pour une traduction absente. */
fun tr(fr: String, en: String): String = when (val language = Strings.language) {
    AppLanguage.FR -> fr
    AppLanguage.EN -> en
    else -> Translations.lookup(language, fr) ?: en
}

/** Texte paramétré `{0}`, `{1}`… permettant la traduction des chaînes dynamiques. */
fun trf(frTemplate: String, enTemplate: String, vararg args: Any?): String {
    var result = tr(frTemplate, enTemplate)
    for (i in args.indices) {
        result = result.replace("{$i}", args[i]?.toString().orEmpty())
    }
    return result
}

/** Code de langue du système (« fr », « en »…). */
expect fun systemLanguageCode(): String
