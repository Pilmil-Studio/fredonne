package fr.fredonne.app

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import fr.fredonne.core.music.Durations
import fr.fredonne.core.music.Instruments
import fr.fredonne.core.music.Key
import fr.fredonne.core.music.Measure
import fr.fredonne.core.music.Melody
import fr.fredonne.core.music.Mode
import fr.fredonne.core.music.Note
import fr.fredonne.core.music.Pitch
import fr.fredonne.core.music.Step
import fr.fredonne.core.music.TimeSignature
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.util.Locale

class MarketingScreensEnTest {

    @get:Rule
    val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5.copy(locale = "en"),
        theme = "android:Theme.Material.Light.NoActionBar",
        maxPercentDifference = 0.1,
        useDeviceResolution = true,
    )

    init {
        Locale.setDefault(Locale.ENGLISH)
    }

    private fun n(step: Step, duration: fr.fredonne.core.music.Fraction, lyric: String? = null) =
        Note(Pitch(step, 4), duration, lyric = lyric)

    private fun demoMelody(): Melody {
        val q = Durations.QUARTER
        val h = Durations.HALF
        return Melody(
            key = Key(Step.C, 0, Mode.MAJOR),
            time = TimeSignature(4, 4),
            measures = listOf(
                Measure(listOf(n(Step.C, q, "Are"), n(Step.D, q, "you"), n(Step.E, q, "sleep"), n(Step.C, q, "ing"))),
                Measure(listOf(n(Step.C, q, "Are"), n(Step.D, q, "you"), n(Step.E, q, "sleep"), n(Step.C, q, "ing"))),
                Measure(listOf(n(Step.E, q, "Bro"), n(Step.F, q, "ther"), n(Step.G, h, "John"))),
                Measure(listOf(n(Step.E, q), n(Step.F, q), n(Step.G, h))),
            ),
        )
    }

    private fun capture(state: EditorState) {
        paparazzi.snapshot {
            FredonneTheme {
                FredonneApp(initialOnboarded = true, initialEditorState = state)
            }
        }
    }

    @Before
    fun englishLocale() {
        Locale.setDefault(Locale.ENGLISH)
        Strings.language = AppLanguage.EN
    }

    @Test
    fun bienvenue() {
        paparazzi.snapshot { FredonneTheme { FredonneApp(initialOnboarded = false) } }
    }

    @Test
    fun editeur() {
        capture(EditorState(melody = demoMelody(), cursorMeasure = 1, cursorEventIndex = 2))
    }

    @Test
    fun saisie() {
        val melody = demoMelody()
        val e = Durations.EIGHTH
        val withEighths = melody.copy(
            measures = melody.measures.take(2) + Measure(
                listOf(n(Step.E, e), n(Step.F, e), n(Step.G, Durations.QUARTER), n(Step.G, Durations.HALF)),
            ),
        )
        capture(
            EditorState(
                melody = withEighths,
                selectedDuration = Durations.EIGHTH,
                cursorMeasure = 2,
                cursorEventIndex = 2,
            ),
        )
    }

    @Test
    fun transposition() {
        capture(
            EditorState(
                melody = demoMelody(),
                instrument = Instruments.CLARINET_BB,
                cursorMeasure = 0,
                cursorEventIndex = 1,
            ),
        )
    }

    @Test
    fun repetition() {
        capture(
            EditorState(
                melody = demoMelody(),
                cursorMeasure = 1,
                cursorEventIndex = 4,
                loopEnabled = true,
                loopStartMeasure = 1,
                loopEndMeasure = 2,
                playbackSpeed = 0.75,
            ),
        )
    }
}
