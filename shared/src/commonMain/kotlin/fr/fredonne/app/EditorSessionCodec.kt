package fr.fredonne.app

import fr.fredonne.core.music.Articulation
import fr.fredonne.core.music.DynamicMark
import fr.fredonne.core.music.Event
import fr.fredonne.core.music.Fraction
import fr.fredonne.core.music.Instruments
import fr.fredonne.core.music.Key
import fr.fredonne.core.music.Measure
import fr.fredonne.core.music.Melody
import fr.fredonne.core.music.MetricModulation
import fr.fredonne.core.music.Mode
import fr.fredonne.core.music.Note
import fr.fredonne.core.music.Pitch
import fr.fredonne.core.music.Rest
import fr.fredonne.core.music.Step
import fr.fredonne.core.music.TimeSignature
import fr.fredonne.core.music.Tuplet

/**
 * Document versionné de reprise : tout ce que porte l'[EditorState] hors historique d'annulation.
 *
 * Format texte, une ligne par enregistrement, champs séparés par une tabulation :
 * ```
 * fredonne-session<TAB>1
 * key<TAB>C<TAB>0<TAB>M          (tonique, altération, M ou m)
 * time<TAB>4<TAB>4
 * tempo<TAB>96
 * instrument<TAB>clarinet_bb     (ou « - »)
 * duration<TAB>1<TAB>4<TAB>0     (valeur choisie en fraction de ronde, pointée 0/1)
 * cursor<TAB>mesure<TAB>indice
 * loop<TAB>0<TAB>début<TAB>fin
 * score<TAB>score_1             (entrée de bibliothèque ; absente tant qu'il n'y en a pas)
 * speed<TAB>1.0
 * tuner<TAB>440.0
 * view<TAB>1                    (vue en sons réels ; absente = notes écrites)
 * countin<TAB>1                  (décompte avant la lecture ; absente = non)
 * metro<TAB>1                    (métronome pendant la lecture ; absente = non)
 * voice<TAB>1                    (voix active : 1 = voix 2 ; absente = voix 1)
 * measure
 * N<TAB>pas<TAB>octave<TAB>altération<TAB>num<TAB>den<TAB>tupletA<TAB>tupletN<TAB>souffle<TAB>paroles
 * R<TAB>num<TAB>den<TAB>tupletA<TAB>tupletN
 * measure2                       (voix 2 facultative, même clé et chiffrage ; absente = une seule voix)
 * N2<TAB>…  /  R2<TAB>…          (mêmes champs que N et R)
 * ```
 * Les lignes inconnues sont ignorées : un champ ajouté plus tard ne casse pas la lecture d'une
 * version 1. Toute autre anomalie lève une exception, que [SessionRepository] transforme en mise
 * de côté du fichier. Les formats de partage (FR1, ABC, MusicXML) ne conviennent pas ici : ils
 * perdent les paroles et les respirations, bornent le tempo et ne portent ni curseur ni boucle.
 */
object EditorSessionCodec {

    const val VERSION = 1
    private const val HEADER = "fredonne-session"

    fun encode(state: EditorState, scoreId: String? = null): String {
        val sb = StringBuilder()
        fun line(vararg fields: Any?) {
            sb.append(fields.joinToString("\t")).append('\n')
        }
        val melody = state.melody
        line(HEADER, VERSION)
        if (scoreId != null) {
            line("score", escape(scoreId))
        }
        if (state.title.isNotEmpty()) {
            line("title", escape(state.title))
        }
        line("key", melody.key.tonicStep.name, melody.key.tonicAlter, if (melody.key.mode == Mode.MAJOR) "M" else "m")
        line("time", melody.time.beats, melody.time.unit)
        if (melody.time.grouping.isNotEmpty()) {
            line("time_group", melody.time.grouping.joinToString(","))
        }
        line("tempo", state.tempoBpm)
        line("instrument", state.instrument?.id ?: "-")
        line("duration", state.selectedDuration.numerator, state.selectedDuration.denominator, if (state.dotted) 1 else 0)
        line("cursor", state.cursorMeasure, state.cursorEventIndex)
        line("loop", if (state.loopEnabled) 1 else 0, state.loopStartMeasure, state.loopEndMeasure)
        line("speed", state.playbackSpeed)
        line("tuner", state.tunerReferenceA4Hz)
        if (state.concertPitchView) line("view", 1)
        if (state.countInBeforePlayback) line("countin", 1)
        if (state.metronomeDuringPlayback) line("metro", 1)
        if (state.ignoredOutOfScalePitchClasses.isNotEmpty()) {
            line("scale_ignore", state.ignoredOutOfScalePitchClasses.sorted().joinToString(","))
        }
        if (!state.scaleCheckEnabled) line("scale_check", 0)
        if (state.capoFret > 0) line("capo", state.capoFret)
        if (state.accompanimentEnabled) line("accomp", 1)
        if (state.reverbLevel != ToneSynthesizer.DEFAULT_REVERB_MIX) line("reverb", state.reverbLevel)
        if (state.humanizePlayback) line("humanize", 1)
        val lower = state.lowerVoice
        if (lower != null && state.activeVoice == 1) line("voice", 1)
        fun measures(voice: Melody, measureTag: String, noteTag: String, restTag: String) {
            for (measure in voice.measures) {
                sb.append(measureTag).append('\n')
                if ((measure.repeatStart || measure.repeatEnd || measure.voltaEnding != null || !measure.rehearsalMark.isNullOrEmpty())) {
                    line(
                        if (measureTag == "measure") "mmeta" else "mmeta2",
                        if (measure.repeatStart) 1 else 0,
                        if (measure.repeatEnd) 1 else 0,
                        measure.voltaEnding ?: 0,
                        escape(measure.rehearsalMark.orEmpty()),
                    )
                }
                measure.metricModulation?.let { mod ->
                    line(
                        if (measureTag == "measure") "mmod" else "mmod2",
                        mod.previousValue.numerator,
                        mod.previousValue.denominator,
                        mod.nextValue.numerator,
                        mod.nextValue.denominator,
                        mod.newTimeSignature?.beats ?: 0,
                        mod.newTimeSignature?.unit ?: 0,
                        mod.newTimeSignature?.grouping?.joinToString(",").orEmpty(),
                    )
                }
                measure.timeSignatureOverride?.let { ov ->
                    line(
                        if (measureTag == "measure") "mtime" else "mtime2",
                        ov.beats,
                        ov.unit,
                        ov.grouping.joinToString(","),
                    )
                }
                for (event in measure.events) {
                    val tuplet = event.tuplet
                    val tupA = tuplet?.actual ?: 0
                    val tupN = tuplet?.normal ?: 0
                    val tupChain = if (tuplet?.parent != null) {
                        tuplet.chainOuterToInner().joinToString(";") { "${it.actual}/${it.normal}" }
                    } else ""
                    when (event) {
                        is Note -> {
                            val hasExtra = event.keepAccidental || event.tieStart || event.slurStart || event.slurEnd ||
                                event.articulation != Articulation.NONE || event.dynamic != null ||
                                !event.chordSymbol.isNullOrEmpty() || tupChain.isNotEmpty()
                            if (hasExtra) {
                                line(
                                    noteTag, event.pitch.step.name, event.pitch.octave, event.pitch.alter,
                                    event.written.numerator, event.written.denominator, tupA, tupN,
                                    if (event.breathMark) 1 else 0, escape(event.lyric.orEmpty()),
                                    if (event.keepAccidental) 1 else 0,
                                    if (event.tieStart) 1 else 0,
                                    if (event.slurStart) 1 else 0,
                                    if (event.slurEnd) 1 else 0,
                                    event.articulation.name,
                                    event.dynamic?.label.orEmpty(),
                                    escape(event.chordSymbol.orEmpty()),
                                    tupChain,
                                )
                            } else {
                                line(
                                    noteTag, event.pitch.step.name, event.pitch.octave, event.pitch.alter,
                                    event.written.numerator, event.written.denominator, tupA, tupN,
                                    if (event.breathMark) 1 else 0, escape(event.lyric.orEmpty()),
                                )
                            }
                        }
                        is Rest -> if (tupChain.isNotEmpty()) {
                            line(restTag, event.written.numerator, event.written.denominator, tupA, tupN, tupChain)
                        } else {
                            line(restTag, event.written.numerator, event.written.denominator, tupA, tupN)
                        }
                    }
                }
            }
        }
        measures(melody, "measure", "N", "R")
        if (lower != null) measures(lower, "measure2", "N2", "R2")
        return sb.toString()
    }

    /** Entrée de bibliothèque à laquelle le document est rattaché, ou null. */
    fun decodeScoreId(text: String): String? = text.split('\n')
        .map { it.trimEnd('\r').split('\t') }
        .firstOrNull { it[0] == "score" }
        ?.getOrNull(1)
        ?.let(::unescape)
        ?.ifEmpty { null }

    /** @throws IllegalArgumentException si le document est absent, d'une autre version ou incohérent. */
    fun decode(text: String): EditorState {
        val lines = text.split('\n').map { it.trimEnd('\r') }.filter { it.isNotEmpty() }
        val head = lines.firstOrNull()?.split('\t')
        require(head != null && head[0] == HEADER) { "En-tête de session absent" }
        require(head.getOrNull(1)?.toIntOrNull() == VERSION) { "Version de session non prise en charge" }

        var key: Key? = null
        var time: TimeSignature? = null
        var timeGrouping: List<Int> = emptyList()
        var state = EditorState()
        val measures = mutableListOf<MutableList<Event>>()
        val measureMeta = mutableListOf<Measure>()
        val lowerMeasures = mutableListOf<MutableList<Event>>()
        val lowerMeta = mutableListOf<Measure>()
        var lowerActive = false

        fun parseTupletChain(raw: String?, actual: String, normal: String): Tuplet? {
            if (!raw.isNullOrBlank()) {
                var acc: Tuplet? = null
                for (part in raw.split(';')) {
                    val nums = part.split('/')
                    val a = nums.getOrNull(0)?.toIntOrNull()?.takeIf { it > 0 } ?: continue
                    val n = nums.getOrNull(1)?.toIntOrNull()?.takeIf { it > 0 } ?: continue
                    acc = Tuplet(a, n, parent = acc)
                }
                if (acc != null) return acc
            }
            return tuplet(actual, normal)
        }

        fun note(f: List<String>) = Note(
            pitch = Pitch(Step.valueOf(f[1]), f[2].toInt(), f[3].toInt()),
            written = fraction(f[4], f[5]),
            tuplet = parseTupletChain(f.getOrNull(17), f[6], f[7]),
            lyric = unescape(f.getOrElse(9) { "" }).ifEmpty { null },
            breathMark = f[8] == "1",
            keepAccidental = f.getOrNull(10) == "1",
            tieStart = f.getOrNull(11) == "1",
            slurStart = f.getOrNull(12) == "1",
            slurEnd = f.getOrNull(13) == "1",
            articulation = f.getOrNull(14)?.let { name -> runCatching { Articulation.valueOf(name) }.getOrNull() } ?: Articulation.NONE,
            dynamic = f.getOrNull(15)?.let { DynamicMark.fromLabel(it) },
            chordSymbol = f.getOrNull(16)?.let { unescape(it).ifEmpty { null } },
        )

        fun parseGrouping(raw: String?): List<Int> =
            raw.orEmpty().split(',').mapNotNull { it.toIntOrNull()?.takeIf { g -> g > 0 } }

        fun parseModLine(f: List<String>): MetricModulation? {
            val pn = f.getOrNull(1)?.toLongOrNull() ?: return null
            val pd = f.getOrNull(2)?.toLongOrNull()?.takeIf { it > 0 } ?: return null
            val nn = f.getOrNull(3)?.toLongOrNull() ?: return null
            val nd = f.getOrNull(4)?.toLongOrNull()?.takeIf { it > 0 } ?: return null
            val nb = f.getOrNull(5)?.toIntOrNull() ?: 0
            val nu = f.getOrNull(6)?.toIntOrNull() ?: 0
            val ng = parseGrouping(f.getOrNull(7)).takeIf { it.sum() == nb }.orEmpty()
            val nextTime = if (nb > 0 && nu in setOf(1, 2, 4, 8, 16, 32, 64)) TimeSignature(nb, nu, ng) else null
            return if (pn > 0 && nn > 0) MetricModulation(Fraction.of(pn, pd), Fraction.of(nn, nd), nextTime) else null
        }

        for (raw in lines.drop(1)) {
            val f = raw.split('\t')
            when (f[0]) {
                "title" -> state = state.copy(title = unescape(f.getOrElse(1) { "" }))
                "key" -> key = Key(
                    Step.valueOf(f[1]),
                    f[2].toInt().also { require(it in -2..2) { "Altération de tonique invalide" } },
                    when (f[3]) {
                        "M" -> Mode.MAJOR
                        "m" -> Mode.MINOR
                        else -> throw IllegalArgumentException("Mode inconnu : ${f[3]}")
                    },
                )
                "time" -> time = TimeSignature(f[1].toInt(), f[2].toInt())
                "time_group" -> timeGrouping = parseGrouping(f.getOrNull(1))
                "tempo" -> state = state.copy(tempoBpm = f[1].toInt().coerceIn(20, 400))
                "instrument" -> state = state.copy(instrument = if (f[1] == "-") null else Instruments.byId(f[1]))
                "duration" -> state = state.copy(
                    selectedDuration = fraction(f[1], f[2]),
                    dotted = f[3] == "1",
                )
                "cursor" -> state = state.copy(cursorMeasure = f[1].toInt(), cursorEventIndex = f[2].toInt())
                "loop" -> state = state.copy(
                    loopEnabled = f[1] == "1",
                    loopStartMeasure = f[2].toInt(),
                    loopEndMeasure = f[3].toInt(),
                )
                "speed" -> state = state.copy(playbackSpeed = f[1].toDouble().coerceIn(0.25, 2.0))
                "tuner" -> state = state.copy(tunerReferenceA4Hz = f[1].toDouble().coerceIn(380.0, 500.0))
                "view" -> state = state.copy(concertPitchView = f.getOrNull(1) == "1")
                "countin" -> state = state.copy(countInBeforePlayback = f.getOrNull(1) == "1")
                "metro" -> state = state.copy(metronomeDuringPlayback = f.getOrNull(1) == "1")
                "scale_ignore" -> state = state.copy(
                    ignoredOutOfScalePitchClasses = f.getOrNull(1).orEmpty()
                        .split(',')
                        .mapNotNull { it.toIntOrNull()?.mod(12) }
                        .toSet(),
                )
                "scale_check" -> state = state.copy(scaleCheckEnabled = f.getOrNull(1) != "0")
                "capo" -> state = state.copy(capoFret = f.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 12) ?: 0)
                "accomp" -> state = state.copy(accompanimentEnabled = f.getOrNull(1) == "1")
                "reverb" -> state = state.copy(reverbLevel = f.getOrNull(1)?.toFloatOrNull()?.coerceIn(0f, 0.35f) ?: ToneSynthesizer.DEFAULT_REVERB_MIX)
                "humanize" -> state = state.copy(humanizePlayback = f.getOrNull(1) == "1")
                "voice" -> lowerActive = f.getOrNull(1) == "1"
                "measure" -> {
                    measures.add(mutableListOf())
                    measureMeta.add(Measure(emptyList()))
                }
                "mmeta" -> {
                    if (measureMeta.isNotEmpty()) {
                        val last = measureMeta.lastIndex
                        measureMeta[last] = Measure(
                            events = emptyList(),
                            repeatStart = f.getOrNull(1) == "1",
                            repeatEnd = f.getOrNull(2) == "1",
                            voltaEnding = f.getOrNull(3)?.toIntOrNull()?.takeIf { it > 0 },
                            rehearsalMark = f.getOrNull(4)?.let { unescape(it).ifEmpty { null } },
                        )
                    }
                }
                "mmod" -> if (measureMeta.isNotEmpty()) {
                    val last = measureMeta.lastIndex
                    measureMeta[last] = measureMeta[last].copy(metricModulation = parseModLine(f))
                }
                "mtime" -> if (measureMeta.isNotEmpty()) {
                    val b = f.getOrNull(1)?.toIntOrNull() ?: 0
                    val u = f.getOrNull(2)?.toIntOrNull() ?: 0
                    val g = parseGrouping(f.getOrNull(3)).takeIf { it.sum() == b }.orEmpty()
                    if (b > 0 && u in setOf(1, 2, 4, 8, 16, 32, 64)) {
                        val last = measureMeta.lastIndex
                        measureMeta[last] = measureMeta[last].copy(timeSignatureOverride = TimeSignature(b, u, g))
                    }
                }
                "N" -> {
                    val target = requireNotNull(measures.lastOrNull()) { "Note hors mesure" }
                    target += note(f)
                }
                "R" -> {
                    val target = requireNotNull(measures.lastOrNull()) { "Silence hors mesure" }
                    target += Rest(fraction(f[1], f[2]), parseTupletChain(f.getOrNull(5), f[3], f[4]))
                }
                "measure2" -> {
                    lowerMeasures.add(mutableListOf())
                    lowerMeta.add(Measure(emptyList()))
                }
                "mmeta2" -> if (lowerMeta.isNotEmpty()) {
                    lowerMeta[lowerMeta.lastIndex] = Measure(
                        events = emptyList(),
                        repeatStart = f.getOrNull(1) == "1",
                        repeatEnd = f.getOrNull(2) == "1",
                        voltaEnding = f.getOrNull(3)?.toIntOrNull()?.takeIf { it > 0 },
                        rehearsalMark = f.getOrNull(4)?.let { unescape(it).ifEmpty { null } },
                    )
                }
                "mmod2" -> if (lowerMeta.isNotEmpty()) {
                    val last = lowerMeta.lastIndex
                    lowerMeta[last] = lowerMeta[last].copy(metricModulation = parseModLine(f))
                }
                "mtime2" -> if (lowerMeta.isNotEmpty()) {
                    val b = f.getOrNull(1)?.toIntOrNull() ?: 0
                    val u = f.getOrNull(2)?.toIntOrNull() ?: 0
                    val g = parseGrouping(f.getOrNull(3)).takeIf { it.sum() == b }.orEmpty()
                    if (b > 0 && u in setOf(1, 2, 4, 8, 16, 32, 64)) {
                        val last = lowerMeta.lastIndex
                        lowerMeta[last] = lowerMeta[last].copy(timeSignatureOverride = TimeSignature(b, u, g))
                    }
                }
                "N2" -> {
                    val target = requireNotNull(lowerMeasures.lastOrNull()) { "Note de la voix 2 hors mesure" }
                    target += note(f)
                }
                "R2" -> {
                    val target = requireNotNull(lowerMeasures.lastOrNull()) { "Silence de la voix 2 hors mesure" }
                    target += Rest(fraction(f[1], f[2]), parseTupletChain(f.getOrNull(5), f[3], f[4]))
                }
            }
        }

        val finalKey = requireNotNull(key) { "Tonalité absente" }
        val rawTime = requireNotNull(time) { "Chiffrage absent" }
        val finalTime = if (timeGrouping.sum() == rawTime.beats) rawTime.copy(grouping = timeGrouping) else rawTime
        val finalMeasures = measures.mapIndexed { i, list ->
            val meta = measureMeta.getOrNull(i)
            Measure(
                events = list.toList(),
                repeatStart = meta?.repeatStart ?: false,
                repeatEnd = meta?.repeatEnd ?: false,
                voltaEnding = meta?.voltaEnding,
                rehearsalMark = meta?.rehearsalMark,
                metricModulation = meta?.metricModulation,
                timeSignatureOverride = meta?.timeSignatureOverride,
            )
        }.ifEmpty { listOf(Measure(emptyList())) }
        val lastMeasure = finalMeasures.lastIndex
        // La voix 2 est ramenée au nombre de mesures de la voix 1 (silences en complément, excédent écarté).
        val finalLower = if (lowerMeasures.isEmpty()) {
            null
        } else {
            Melody(
                finalKey,
                finalTime,
                List(finalMeasures.size) { i ->
                    lowerMeasures.getOrNull(i)?.let {
                        val meta = lowerMeta.getOrNull(i)
                        Measure(
                            events = it.toList(),
                            repeatStart = meta?.repeatStart ?: false,
                            repeatEnd = meta?.repeatEnd ?: false,
                            voltaEnding = meta?.voltaEnding,
                            rehearsalMark = meta?.rehearsalMark,
                            metricModulation = meta?.metricModulation,
                            timeSignatureOverride = meta?.timeSignatureOverride,
                        )
                    } ?: silentMeasure(finalTime)
                },
            )
        }
        val activeVoice = if (finalLower != null && lowerActive) 1 else 0
        val cursorMeasure = state.cursorMeasure.coerceIn(0, lastMeasure)
        val cursorMeasures = if (activeVoice == 1) finalLower!!.measures else finalMeasures
        return state.copy(
            melody = Melody(finalKey, finalTime, finalMeasures),
            lowerVoice = finalLower,
            activeVoice = activeVoice,
            cursorMeasure = cursorMeasure,
            cursorEventIndex = state.cursorEventIndex.coerceIn(0, cursorMeasures[cursorMeasure].events.size),
            loopStartMeasure = state.loopStartMeasure.coerceIn(0, lastMeasure),
            loopEndMeasure = state.loopEndMeasure.coerceIn(0, lastMeasure),
        )
    }

    private fun fraction(num: String, den: String): Fraction {
        val n = num.toLong()
        val d = den.toLong()
        require(n > 0 && d > 0) { "Durée invalide : $num/$den" }
        return Fraction.of(n, d)
    }

    private fun tuplet(actual: String, normal: String): Tuplet? {
        val a = actual.toInt()
        val n = normal.toInt()
        return if (a == 0 && n == 0) null else Tuplet(a, n)
    }

    private fun escape(s: String): String = buildString {
        for (c in s) when (c) {
            '\\' -> append("\\\\")
            '\t' -> append("\\t")
            '\n' -> append("\\n")
            '\r' -> append("\\r")
            else -> append(c)
        }
    }

    private fun unescape(s: String): String = buildString {
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '\\' && i + 1 < s.length) {
                i++
                append(
                    when (s[i]) {
                        't' -> '\t'
                        'n' -> '\n'
                        'r' -> '\r'
                        else -> s[i]
                    },
                )
            } else {
                append(c)
            }
            i++
        }
    }
}
