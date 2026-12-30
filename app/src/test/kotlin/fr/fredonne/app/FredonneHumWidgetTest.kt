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
        val layout = File(resDir, "layout/widget_fredonner.xml").readText()
        val bg = File(resDir, "drawable/widget_fredonner_bg.xml").readText()
        val info = File(resDir, "xml/widget_fredonner_info.xml").readText()
        val manifest = listOf(File("src/main/AndroidManifest.xml"), File("app/src/main/AndroidManifest.xml")).first { it.isFile }.readText()

        assertTrue(layout.contains("""android:minHeight="56dp""""))
        assertTrue(layout.contains("""android:contentDescription="@string/widget_hum_description""""))
        assertTrue(bg.contains("""android:radius="4dp""""))
        assertTrue(info.contains("""android:minHeight="48dp""""))
        assertTrue(manifest.contains("FredonneHumWidgetProvider"))
        assertTrue(manifest.contains("android.appwidget.action.APPWIDGET_UPDATE"))
        assertTrue(!manifest.contains("""android:mimeType="text/plain""""))

        listOf("values", "values-en", "values-de", "values-es", "values-it", "values-pt").forEach { dir ->
            val strings = File(resDir, "$dir/strings.xml")
            assertTrue("Manque $dir/strings.xml", strings.isFile)
            val txt = strings.readText()
            assertTrue("widget_hum_label absent dans $dir", txt.contains("name=\"widget_hum_label\""))
            assertTrue("widget_hum_kicker absent dans $dir", txt.contains("name=\"widget_hum_kicker\""))
            assertTrue("widget_hum_description absent dans $dir", txt.contains("name=\"widget_hum_description\""))
        }
        assertTrue(File(resDir, "drawable/ic_widget_mic.xml").isFile)
        assertTrue(File(resDir, "values/colors.xml").isFile)
        assertTrue(File(resDir, "values-night/colors.xml").isFile)
    }
}
