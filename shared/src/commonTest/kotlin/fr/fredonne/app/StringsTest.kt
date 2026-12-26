package fr.fredonne.app

import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class StringsTest {

    @AfterTest
    fun restoreLanguage() {
        Strings.language = AppLanguage.FR
    }

    @Test
    fun tr_suitLaLangueCourante() {
        Strings.language = AppLanguage.FR
        assertEquals("Fermer", tr("Fermer", "Close"))
        Strings.language = AppLanguage.EN
        assertEquals("Close", tr("Fermer", "Close"))
    }

    @Test
    fun preferenceExplicite_l_emporteSurLeSysteme() {
        assertEquals(AppLanguage.FR, AppLanguage.fromPreference("fr", systemCode = "en"))
        assertEquals(AppLanguage.EN, AppLanguage.fromPreference("en", systemCode = "fr"))
    }

    @Test
    fun preferenceAbsenteOuInconnue_suitLeSysteme() {
        assertEquals(AppLanguage.EN, AppLanguage.fromPreference(null, systemCode = "en"))
        assertEquals(AppLanguage.EN, AppLanguage.fromPreference(null, systemCode = "en-GB"))
        assertEquals(AppLanguage.FR, AppLanguage.fromPreference(null, systemCode = "fr"))
        assertEquals(AppLanguage.DE, AppLanguage.fromPreference("zz", systemCode = "de"))
        assertEquals(AppLanguage.ES, AppLanguage.fromPreference(null, systemCode = "es-MX"))
        assertEquals(AppLanguage.IT, AppLanguage.fromPreference(null, systemCode = "it"))
        assertEquals(AppLanguage.PT, AppLanguage.fromPreference(null, systemCode = "pt-BR"))
        assertEquals(AppLanguage.FR, AppLanguage.fromPreference("zz", systemCode = "ja"))
    }

    @Test
    fun code_serialisePourLesPreferences() {
        assertEquals("fr", AppLanguage.FR.code)
        assertEquals("en", AppLanguage.EN.code)
        assertEquals(
            listOf("es", "de", "it", "pt"),
            listOf(AppLanguage.ES, AppLanguage.DE, AppLanguage.IT, AppLanguage.PT).map { it.code },
        )
        assertEquals(AppLanguage.PT, AppLanguage.fromPreference("pt", systemCode = "fr"))
    }

    @Test
    fun tr_traduitChaqueLangueAvecLeTexteFrancaisCommeCle() {
        val attendu = mapOf(
            AppLanguage.ES to "Cerrar",
            AppLanguage.DE to "Schließen",
            AppLanguage.IT to "Chiudi",
            AppLanguage.PT to "Fechar",
        )
        attendu.forEach { (langue, texte) ->
            Strings.language = langue
            assertEquals(texte, tr("Fermer", "Close"))
        }
    }

    @Test
    fun tr_repliSurLAnglaisQuandLaCleEstAbsente() {
        listOf(AppLanguage.ES, AppLanguage.DE, AppLanguage.IT, AppLanguage.PT).forEach { langue ->
            Strings.language = langue
            assertEquals("Not translated", tr("Texte absent du dictionnaire", "Not translated"))
        }
    }

    @Test
    fun dictionnaires_sansValeurVideEtAvecLesMemesRetoursALaLigne() {
        mapOf(
            "es" to TRANSLATIONS_ES,
            "de" to TRANSLATIONS_DE,
            "it" to TRANSLATIONS_IT,
            "pt" to TRANSLATIONS_PT,
        ).forEach { (langue, dictionnaire) ->
            assertTrue(dictionnaire.isNotEmpty(), "$langue : dictionnaire vide")
            dictionnaire.forEach { (fr, valeur) ->
                assertTrue(valeur.isNotBlank(), "$langue : valeur vide pour « $fr »")
                assertEquals(
                    fr.count { it == '\n' },
                    valeur.count { it == '\n' },
                    "$langue : retours à la ligne différents pour « $fr »",
                )
            }
        }
    }

    @Test
    fun trf_remplaceLesParametresDansToutesLesLangues() {
        AppLanguage.entries.forEach { langue ->
            Strings.language = langue
            val texte = trf("Mesure {0} / {1}", "Measure {0} / {1}", 2, 8)
            assertTrue(texte.contains("2") && texte.contains("8"), "$langue : $texte")
            assertTrue(!texte.contains("{0}") && !texte.contains("{1}"), "$langue : placeholder restant dans $texte")
        }
    }
}
