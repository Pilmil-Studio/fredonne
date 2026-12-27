package fr.fredonne.app

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import fr.fredonne.core.music.Instruments
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.util.Locale

class ScreenshotsTest {

    @get:Rule
    val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5.copy(locale = "fr"),
        theme = "android:Theme.Material.Light.NoActionBar",
    )

    init {
        Locale.setDefault(Locale.FRENCH)
    }

    @Before
    fun langueFrancaise() {
        Locale.setDefault(Locale.FRENCH)
        Strings.language = AppLanguage.FR
    }

    @Test
    fun bienvenue() {
        paparazzi.snapshot {
            FredonneTheme {
                FredonneApp(initialOnboarded = false)
            }
        }
    }

    @Test
    fun editeur() {
        paparazzi.snapshot {
            FredonneTheme {
                FredonneApp(
                    initialOnboarded = true,
                    initialEditorState = EditorState(
                        melody = EditorState.sampleMelody(),
                        cursorMeasure = 1,
                        cursorEventIndex = 2,
                    ),
                )
            }
        }
    }

    @Test
    fun transpositeur() {
        paparazzi.snapshot {
            FredonneTheme {
                FredonneApp(
                    initialOnboarded = true,
                    initialEditorState = EditorState(
                        melody = EditorState.sampleMelody(),
                        instrument = Instruments.CLARINET_BB,
                        cursorMeasure = 0,
                        cursorEventIndex = 1,
                    ),
                )
            }
        }
    }

    @Test
    fun editeur_sombre() {
        paparazzi.snapshot {
            FredonneTheme(darkTheme = true) {
                FredonneApp(
                    initialOnboarded = true,
                    initialEditorState = EditorState(
                        melody = EditorState.sampleMelody(),
                        cursorMeasure = 1,
                        cursorEventIndex = 2,
                    ),
                )
            }
        }
    }

    @Test
    fun pupitre_nocturne() {
        paparazzi.snapshot {
            FredonneTheme(nocturnal = true) {
                FredonneApp(
                    initialOnboarded = true,
                    initialReadingMode = true,
                    initialPupitreNightMode = true,
                    initialEditorState = EditorState(
                        melody = EditorState.sampleMelody(),
                        cursorMeasure = 0,
                        cursorEventIndex = 1,
                    ),
                )
            }
        }
    }

    @Test
    fun editeur_de_font2x() {
        Locale.setDefault(Locale.GERMAN)
        Strings.language = AppLanguage.DE
        try {
            paparazzi.unsafeUpdateConfig(deviceConfig = DeviceConfig.PIXEL_5.copy(locale = "de", fontScale = 2f))
            paparazzi.snapshot {
                FredonneTheme {
                    FredonneApp(
                        initialOnboarded = true,
                        initialEditorState = EditorState(
                            melody = EditorState.sampleMelody(),
                            cursorMeasure = 1,
                            cursorEventIndex = 2,
                        ),
                    )
                }
            }
        } finally {
            Locale.setDefault(Locale.FRENCH)
            Strings.language = AppLanguage.FR
        }
    }

    @Test
    fun editeur_tablette() {
        paparazzi.unsafeUpdateConfig(deviceConfig = DeviceConfig.PIXEL_C.copy(locale = "fr"))
        paparazzi.snapshot {
            FredonneTheme {
                FredonneApp(
                    initialOnboarded = true,
                    initialEditorState = EditorState(
                        melody = EditorState.sampleMelody(),
                        cursorMeasure = 1,
                        cursorEventIndex = 2,
                    ),
                )
            }
        }
    }
}
