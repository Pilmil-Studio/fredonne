package fr.fredonne.app

import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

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
        assertEquals(AppLanguage.FR, AppLanguage.fromPreference("zz", systemCode = "de"))
    }

    @Test
    fun code_serialisePourLesPreferences() {
        assertEquals("fr", AppLanguage.FR.code)
        assertEquals("en", AppLanguage.EN.code)
    }
}
