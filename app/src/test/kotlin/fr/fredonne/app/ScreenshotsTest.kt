package fr.fredonne.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import fr.fredonne.core.music.Durations
import fr.fredonne.core.music.Instruments
import fr.fredonne.core.music.Key
import fr.fredonne.core.music.Measure
import fr.fredonne.core.music.Melody
import fr.fredonne.core.music.Mode
import fr.fredonne.core.music.Note
import fr.fredonne.core.music.NoteResult
import fr.fredonne.core.music.PdfOptions
import fr.fredonne.core.music.Pitch
import fr.fredonne.core.music.PlayAlongReport
import fr.fredonne.core.music.PlayAlongVerdict
import fr.fredonne.core.music.PracticeSessionPlanner
import fr.fredonne.core.music.Step
import fr.fredonne.core.music.TimeSignature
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

    private fun twoVoiceChordCapoState(): EditorState {
        val upper = Melody(
            Key(Step.D, 0, Mode.MAJOR),
            TimeSignature(4, 4),
            listOf(
                Measure(
                    listOf(
                        Note(Pitch(Step.D, 4), Durations.QUARTER, chordSymbol = "Dmaj7"),
                        Note(Pitch(Step.F, 4, 1), Durations.QUARTER),
                        Note(Pitch(Step.A, 4), Durations.HALF, chordSymbol = "A7"),
                    ),
                ),
                Measure(
                    listOf(
                        Note(Pitch(Step.G, 4), Durations.HALF, chordSymbol = "G"),
                        Note(Pitch(Step.F, 4, 1), Durations.HALF, chordSymbol = "D"),
                    ),
                ),
            ),
        )
        val lower = Melody(
            Key(Step.D, 0, Mode.MAJOR),
            TimeSignature(4, 4),
            listOf(
                Measure(
                    listOf(
                        Note(Pitch(Step.D, 3), Durations.HALF),
                        Note(Pitch(Step.A, 2), Durations.HALF),
                    ),
                ),
                Measure(
                    listOf(
                        Note(Pitch(Step.G, 2), Durations.HALF),
                        Note(Pitch(Step.D, 3), Durations.HALF),
                    ),
                ),
            ),
        )
        return EditorState(
            title = "Duo en Ré",
            melody = upper,
            lowerVoice = lower,
            capoFret = 2,
            accompanimentEnabled = true,
            cursorMeasure = 0,
            cursorEventIndex = 1,
        )
    }

    @Test
    fun editeur_deux_voix_accords_capo_clair() {
        paparazzi.snapshot {
            FredonneTheme {
                FredonneApp(initialOnboarded = true, initialEditorState = twoVoiceChordCapoState())
            }
        }
    }

    @Test
    fun editeur_deux_voix_accords_capo_sombre() {
        paparazzi.snapshot {
            FredonneTheme(darkTheme = true) {
                FredonneApp(initialOnboarded = true, initialEditorState = twoVoiceChordCapoState())
            }
        }
    }

    @Test
    fun editeur_deux_voix_accords_capo_de_font2x() {
        Locale.setDefault(Locale.GERMAN)
        Strings.language = AppLanguage.DE
        try {
            paparazzi.unsafeUpdateConfig(deviceConfig = DeviceConfig.PIXEL_5.copy(locale = "de", fontScale = 2f))
            paparazzi.snapshot {
                FredonneTheme {
                    FredonneApp(initialOnboarded = true, initialEditorState = twoVoiceChordCapoState())
                }
            }
        } finally {
            Locale.setDefault(Locale.FRENCH)
            Strings.language = AppLanguage.FR
        }
    }

    @Test
    fun apercu_pdf_clair() {
        paparazzi.snapshot {
            FredonneTheme {
                PdfPrintPreviewContent(
                    state = twoVoiceChordCapoState(),
                    options = PdfOptions(),
                    pageIndex = 0,
                    onOptionsChange = {},
                    onPageIndexChange = {},
                    onPrint = {},
                    onSave = {},
                    onShare = {},
                    onDismiss = {},
                )
            }
        }
    }

    @Test
    fun apercu_pdf_sombre() {
        paparazzi.snapshot {
            FredonneTheme(darkTheme = true) {
                PdfPrintPreviewContent(
                    state = twoVoiceChordCapoState(),
                    options = PdfOptions(),
                    pageIndex = 0,
                    onOptionsChange = {},
                    onPageIndexChange = {},
                    onPrint = {},
                    onSave = {},
                    onShare = {},
                    onDismiss = {},
                )
            }
        }
    }

    @Test
    fun apercu_pdf_de_font2x() {
        Locale.setDefault(Locale.GERMAN)
        Strings.language = AppLanguage.DE
        try {
            paparazzi.unsafeUpdateConfig(deviceConfig = DeviceConfig.PIXEL_5.copy(locale = "de", fontScale = 2f))
            paparazzi.snapshot {
                FredonneTheme {
                    PdfPrintPreviewContent(
                        state = twoVoiceChordCapoState(),
                        options = PdfOptions(),
                        pageIndex = 0,
                        onOptionsChange = {},
                        onPageIndexChange = {},
                        onPrint = {},
                        onSave = {},
                        onShare = {},
                        onDismiss = {},
                    )
                }
            }
        } finally {
            Locale.setDefault(Locale.FRENCH)
            Strings.language = AppLanguage.FR
        }
    }

    private fun interleavedPracticeState(): EditorState {
        val melody = EditorState.sampleMelody()
        val report = PlayAlongReport(
            notes = listOf(
                NoteResult(0, 60, PlayAlongVerdict.FAUSSE, -40.0, 0L, true),
                NoteResult(0, 62, PlayAlongVerdict.FAUSSE, -38.0, 0L, true),
                NoteResult(2.coerceAtMost(melody.measures.lastIndex), 64, PlayAlongVerdict.FAUSSE, -42.0, 0L, true),
            ),
            measureCount = melody.measures.size,
        )
        return EditorState(melody = melody).startPracticePlan(PracticeSessionPlanner.plan(report))
    }

    @Test
    fun pupitre_seance_clair() {
        paparazzi.snapshot {
            FredonneTheme {
                FredonneApp(
                    initialOnboarded = true,
                    initialReadingMode = true,
                    initialEditorState = interleavedPracticeState(),
                )
            }
        }
    }

    @Test
    fun pupitre_seance_sombre() {
        paparazzi.snapshot {
            FredonneTheme(darkTheme = true) {
                FredonneApp(
                    initialOnboarded = true,
                    initialReadingMode = true,
                    initialEditorState = interleavedPracticeState(),
                )
            }
        }
    }

    @Test
    fun pupitre_seance_de_font2x() {
        Locale.setDefault(Locale.GERMAN)
        Strings.language = AppLanguage.DE
        try {
            paparazzi.unsafeUpdateConfig(deviceConfig = DeviceConfig.PIXEL_5.copy(locale = "de", fontScale = 2f))
            paparazzi.snapshot {
                FredonneTheme {
                    FredonneApp(
                        initialOnboarded = true,
                        initialReadingMode = true,
                        initialEditorState = interleavedPracticeState(),
                    )
                }
            }
        } finally {
            Locale.setDefault(Locale.FRENCH)
            Strings.language = AppLanguage.FR
        }
    }

    @Test
    fun play_along_resultat_de_font2x() {
        Locale.setDefault(Locale.GERMAN)
        Strings.language = AppLanguage.DE
        try {
            val report = PlayAlongReport(
                notes = listOf(
                    NoteResult(0, 60, PlayAlongVerdict.FAUSSE, -42.0, 25L, false),
                    NoteResult(0, 62, PlayAlongVerdict.FAUSSE, -40.0, -30L, false),
                    NoteResult(1, 64, PlayAlongVerdict.FAUSSE, -41.0, 0L, true),
                ),
                measureCount = 4,
            )
            paparazzi.unsafeUpdateConfig(
                deviceConfig = DeviceConfig.PIXEL_5.copy(screenHeight = 4200, locale = "de", fontScale = 2f),
            )
            paparazzi.snapshot {
                FredonneTheme {
                    Surface(modifier = Modifier.fillMaxSize()) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 24.dp, vertical = 16.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(4.dp),
                                tonalElevation = 0.dp,
                                shadowElevation = 0.dp,
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(24.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Text(
                                        text = "Mitspielen",
                                        style = MaterialTheme.typography.headlineSmall,
                                    )
                                    PlayAlongResult(
                                        report = report,
                                        onWorkLoop = {},
                                        onStartPracticePlan = {},
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } finally {
            Locale.setDefault(Locale.FRENCH)
            Strings.language = AppLanguage.FR
        }
    }
}
