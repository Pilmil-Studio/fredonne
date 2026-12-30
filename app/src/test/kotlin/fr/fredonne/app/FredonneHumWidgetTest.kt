package fr.fredonne.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class FredonneHumWidgetTest {

    @Test
    fun widgetActionConstantAndResourcesExist() {
        assertEquals("fr.fredonne.app.ACTION_QUICK_HUM", FredonneHumWidgetProvider.ACTION_QUICK_HUM)
        val resDir = listOf(File("src/main/res"), File("app/src/main/res")).first { it.isDirectory }
        assertTrue(File(resDir, "layout/widget_fredonner.xml").isFile)
        assertTrue(File(resDir, "xml/widget_fredonner_info.xml").isFile)
        assertTrue(File(resDir, "drawable/widget_fredonner_bg.xml").isFile)
        assertTrue(File(resDir, "drawable/ic_widget_mic.xml").isFile)
        assertTrue(File(resDir, "values/colors.xml").isFile)
        assertTrue(File(resDir, "values-night/colors.xml").isFile)
    }
}
