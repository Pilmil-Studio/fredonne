package fr.fredonne.core.music

/**
 * Lecture et écriture au format standard MusicXML 4.0 (`<score-partwise version="4.0">`,
 * Michael Good, 2001 / W3C Music Notation Community Group).
 *
 * - À l'export : si un [Instrument] transpositeur est fourni, la partition est écrite dans la
 *   tonalité de l'instrument et accompagnée de la balise `<transpose>` (`<diatonic>`, `<chromatic>`,
 *   `<octave-change>`) afin que MuseScore, Dorico, LilyPond ou Sibelius affichent la partition
 *   transposée tout en jouant les sons réels.
 * - À l'import : lit les mesures, l'armure, le chiffrage, les divisions, les notes pointées,
 *   les tuplets (`<time-modification>`) et la transposition `<transpose>`, et restitue la [Melody]
 *   en sons réels ainsi que l'[Instrument] correspondant.
 */
object MusicXmlCodec {

    private const val DEFAULT_DIVISIONS = 120 // Multiple de 1, 2, 3, 4, 5, 6, 8, 10, 12, 15, 20, 24, 30, 40, 60

    fun export(
        melody: Melody,
        instrument: Instrument? = null,
        title: String = "Mélodie Fredonne",
        lowerVoice: Melody? = null,
    ): String {
        val divisions = DEFAULT_DIVISIONS
        val partName = instrumentPartName(instrument)
        val sb = StringBuilder()

        sb.appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
        sb.appendLine("""<!DOCTYPE score-partwise PUBLIC "-//Recordare//DTD MusicXML 4.0 Partwise//EN" "http://www.musicxml.org/dtds/partwise.dtd">""")
        sb.appendLine("""<score-partwise version="4.0">""")
        sb.appendLine("""  <work>""")
        sb.appendLine("""    <work-title>${escapeXml(title)}</work-title>""")
        sb.appendLine("""  </work>""")
        sb.appendLine("""  <identification>""")
        sb.appendLine("""    <encoding>""")
        sb.appendLine("""      <software>Fredonne (Pilmil Studio)</software>""")
        sb.appendLine("""    </encoding>""")
        sb.appendLine("""  </identification>""")
        sb.appendLine("""  <part-list>""")
        sb.appendLine("""    <score-part id="P1">""")
        sb.appendLine("""      <part-name>${escapeXml(partName)}</part-name>""")
        if (instrument != null) {
            sb.appendLine("""      <score-instrument id="P1-I1">""")
            sb.appendLine("""        <instrument-name>${escapeXml(instrument.id)}</instrument-name>""")
            sb.appendLine("""      </score-instrument>""")
        }
        sb.appendLine("""    </score-part>""")
        if (lowerVoice != null) {
            sb.appendLine("""    <score-part id="P2">""")
            sb.appendLine("""      <part-name>${escapeXml("$partName (voix 2)")}</part-name>""")
            if (instrument != null) {
                sb.appendLine("""      <score-instrument id="P2-I1">""")
                sb.appendLine("""        <instrument-name>${escapeXml(instrument.id)}</instrument-name>""")
                sb.appendLine("""      </score-instrument>""")
            }
            sb.appendLine("""    </score-part>""")
        }
        sb.appendLine("""  </part-list>""")
        appendPart(sb, "P1", melody, instrument, divisions)
        if (lowerVoice != null) appendPart(sb, "P2", lowerVoice, instrument, divisions)
        sb.append("""</score-partwise>""")
        return sb.toString()
    }

    private fun appendPart(sb: StringBuilder, partId: String, voice: Melody, instrument: Instrument?, divisions: Int) {
        val writtenMelody = if (instrument != null && instrument.transposition != Interval.UNISON) {
            voice.transposed(-instrument.transposition).respellPractical()
        } else {
            voice.respellPractical()
        }
        sb.appendLine("""  <part id="$partId">""")

        val measures = writtenMelody.measures.ifEmpty { listOf(Measure(emptyList())) }
        var tiePending = false
        measures.forEachIndexed { index, measure ->
            sb.appendLine("""    <measure number="${index + 1}">""")
            if (measure.repeatStart || measure.voltaEnding != null) {
                sb.appendLine("""      <barline location="left">""")
                if (measure.repeatStart) sb.appendLine("""        <bar-style>heavy-light</bar-style>""")
                measure.voltaEnding?.let { sb.appendLine("""        <ending number="$it" type="start"/>""") }
                if (measure.repeatStart) sb.appendLine("""        <repeat direction="forward"/>""")
                sb.appendLine("""      </barline>""")
            }
            if (index == 0) {
                sb.appendLine("""      <attributes>""")
                sb.appendLine("""        <divisions>$divisions</divisions>""")
                sb.appendLine("""        <key>""")
                sb.appendLine("""          <fifths>${writtenMelody.key.fifths}</fifths>""")
                sb.appendLine("""          <mode>${if (writtenMelody.key.mode == Mode.MAJOR) "major" else "minor"}</mode>""")
                sb.appendLine("""        </key>""")
                sb.appendLine("""        <time>""")
                sb.appendLine("""          <beats>${writtenMelody.time.beats}</beats>""")
                sb.appendLine("""          <beat-type>${writtenMelody.time.unit}</beat-type>""")
                sb.appendLine("""        </time>""")
                val clef = Clef.resolveFor(writtenMelody, instrument)
                sb.appendLine("""        <clef>""")
                sb.appendLine("""          <sign>${clef.sign}</sign>""")
                sb.appendLine("""          <line>${clef.line}</line>""")
                if (clef.octaveChange != 0) {
                    sb.appendLine("""          <clef-octave-change>${clef.octaveChange}</clef-octave-change>""")
                }
                sb.appendLine("""        </clef>""")
                if (instrument != null && instrument.transposition != Interval.UNISON) {
                    val octChange = instrument.transposition.semitones / 12
                    val remDiatonic = instrument.transposition.steps - octChange * 7
                    val remChromatic = instrument.transposition.semitones - octChange * 12
                    sb.appendLine("""        <transpose>""")
                    sb.appendLine("""          <diatonic>$remDiatonic</diatonic>""")
                    sb.appendLine("""          <chromatic>$remChromatic</chromatic>""")
                    if (octChange != 0) {
                        sb.appendLine("""          <octave-change>$octChange</octave-change>""")
                    }
                    sb.appendLine("""        </transpose>""")
                }
                sb.appendLine("""      </attributes>""")
            }

            if (!measure.rehearsalMark.isNullOrBlank()) {
                sb.appendLine("""      <direction placement="above">""")
                sb.appendLine("""        <direction-type>""")
                sb.appendLine("""          <rehearsal>${escapeXml(measure.rehearsalMark)}</rehearsal>""")
                sb.appendLine("""        </direction-type>""")
                sb.appendLine("""      </direction>""")
            }

            measure.events.forEach { event ->
                // Durée en divisions de noire : 1 ronde = 4 * divisions
                val durationUnits = ((event.length.numerator * 4L * divisions) / event.length.denominator)
                    .coerceAtLeast(1L)
                val (typeStr, isDotted) = writtenTypeAndDot(event.written)

                if (event is Note && !event.chordSymbol.isNullOrBlank()) {
                    emitHarmonyXml(sb, event.chordSymbol)
                }
                if (event is Note && event.dynamic != null) {
                    sb.appendLine("""      <direction placement="below">""")
                    sb.appendLine("""        <direction-type>""")
                    sb.appendLine("""          <dynamics><${event.dynamic.label}/></dynamics>""")
                    sb.appendLine("""        </direction-type>""")
                    sb.appendLine("""      </direction>""")
                }

                val isTieStop = event is Note && tiePending
                val isTieStart = event is Note && event.tieStart
                tiePending = isTieStart

                sb.appendLine("""      <note>""")
                when (event) {
                    is Note -> {
                        sb.appendLine("""        <pitch>""")
                        sb.appendLine("""          <step>${event.pitch.step.name}</step>""")
                        if (event.pitch.alter != 0) {
                            sb.appendLine("""          <alter>${event.pitch.alter}</alter>""")
                        }
                        sb.appendLine("""          <octave>${event.pitch.octave}</octave>""")
                        sb.appendLine("""        </pitch>""")
                    }
                    is Rest -> {
                        sb.appendLine("""        <rest/>""")
                    }
                }
                sb.appendLine("""        <duration>$durationUnits</duration>""")
                if (isTieStop) sb.appendLine("""        <tie type="stop"/>""")
                if (isTieStart) sb.appendLine("""        <tie type="start"/>""")
                sb.appendLine("""        <type>$typeStr</type>""")
                if (isDotted) {
                    sb.appendLine("""        <dot/>""")
                }
                val tuplet = event.tuplet
                if (tuplet != null) {
                    sb.appendLine("""        <time-modification>""")
                    sb.appendLine("""          <actual-notes>${tuplet.actual}</actual-notes>""")
                    sb.appendLine("""          <normal-notes>${tuplet.normal}</normal-notes>""")
                    sb.appendLine("""        </time-modification>""")
                }
                if (event is Note) {
                    val hasArticulations = event.breathMark || event.articulation != Articulation.NONE
                    val hasNotations = isTieStop || isTieStart || event.slurStart || event.slurEnd || hasArticulations
                    if (hasNotations) {
                        sb.appendLine("""        <notations>""")
                        if (isTieStop) sb.appendLine("""          <tied type="stop"/>""")
                        if (isTieStart) sb.appendLine("""          <tied type="start"/>""")
                        if (event.slurStart) sb.appendLine("""          <slur type="start" number="1"/>""")
                        if (event.slurEnd) sb.appendLine("""          <slur type="stop" number="1"/>""")
                        if (hasArticulations) {
                            sb.appendLine("""          <articulations>""")
                            if (event.breathMark) sb.appendLine("""            <breath-mark/>""")
                            when (event.articulation) {
                                Articulation.STACCATO -> sb.appendLine("""            <staccato/>""")
                                Articulation.TENUTO -> sb.appendLine("""            <tenuto/>""")
                                Articulation.ACCENT -> sb.appendLine("""            <accent/>""")
                                Articulation.NONE -> Unit
                            }
                            sb.appendLine("""          </articulations>""")
                        }
                        sb.appendLine("""        </notations>""")
                    }
                }
                if (event is Note && !event.lyric.isNullOrBlank()) {
                    sb.appendLine("""        <lyric number="1">""")
                    sb.appendLine("""          <text>${escapeXml(event.lyric)}</text>""")
                    sb.appendLine("""        </lyric>""")
                }
                sb.appendLine("""      </note>""")
            }

            val volta = measure.voltaEnding
            if (measure.repeatEnd || volta != null || index == measures.lastIndex) {
                sb.appendLine("""      <barline location="right">""")
                if (measure.repeatEnd || index == measures.lastIndex) {
                    sb.appendLine("""        <bar-style>light-heavy</bar-style>""")
                }
                if (volta != null) {
                    sb.appendLine("""        <ending number="$volta" type="${if (measure.repeatEnd) "stop" else "discontinue"}"/>""")
                }
                if (measure.repeatEnd) sb.appendLine("""        <repeat direction="backward"/>""")
                sb.appendLine("""      </barline>""")
            }
            sb.appendLine("""    </measure>""")
        }

        sb.appendLine("""  </part>""")
    }

    /**
     * Analyse un document MusicXML (`<score-partwise>`) et renvoie la [Melody] en sons réels
     * ainsi que l'[Instrument] détecté (si précisé par `<instrument-name>` ou `<transpose>`).
     */
    fun import(xml: String): Pair<Melody, Instrument?> {
        val score = importScore(xml)
        return score.melody to score.instrument
    }

    /** Résultat d'un import : [lowerVoice] n'est renseignée que pour un fichier à deux parties de même structure. */
    data class ImportedScore(val melody: Melody, val instrument: Instrument?, val lowerVoice: Melody?)

    /**
     * Comme [import], mais relit deux `<part>` de même tonalité, même chiffrage et même nombre de mesures
     * comme voix 1 et voix 2. Toute autre structure suit le comportement d'[import] sur le document entier.
     */
    fun importScore(xml: String): ImportedScore {
        val parts = Regex("""<part\s[^>]*>([\s\S]*?)</part>""").findAll(xml).map { it.groupValues[1] }.toList()
        if (parts.size == 2) {
            val (upper, instrument) = importPart(parts[0], xml)
            val (lower, _) = importPart(parts[1], xml)
            if (upper.key == lower.key && upper.time == lower.time &&
                upper.measures.size == lower.measures.size && Regex("""<measure\b""").containsMatchIn(parts[0]) &&
                Regex("""<measure\b""").containsMatchIn(parts[1])
            ) {
                return ImportedScore(upper, instrument, lower)
            }
        }
        val (melody, instrument) = importPart(xml, xml)
        return ImportedScore(melody, instrument, null)
    }

    private fun importPart(xml: String, instrumentSource: String): Pair<Melody, Instrument?> {
        var divisions = 1
        var fifths = 0
        var mode = Mode.MAJOR
        var beats = 4
        var beatType = 4
        var transposeDiatonic = 0
        var transposeChromatic = 0
        var transposeOctave = 0
        var hasTranspose = false

        val instIdMatch = Regex("""<instrument-name>\s*([^<]+?)\s*</instrument-name>""").find(instrumentSource)
            ?.groupValues?.get(1)?.trim()
        val explicitInstrument = instIdMatch?.let { Instruments.byId(it) }

        val measureBlocks = Regex("""<measure\b[^>]*>([\s\S]*?)</measure>""").findAll(xml).toList()
        val parsedMeasures = mutableListOf<Measure>()

        for (mMatch in measureBlocks) {
            val mContent = mMatch.groupValues[1]

            // Attributs globaux s'ils sont présents dans cette mesure
            Regex("""<divisions>\s*(\d+)\s*</divisions>""").find(mContent)?.let {
                divisions = it.groupValues[1].toIntOrNull()?.coerceAtLeast(1) ?: divisions
            }
            Regex("""<fifths>\s*(-?\d+)\s*</fifths>""").find(mContent)?.let {
                fifths = it.groupValues[1].toIntOrNull() ?: fifths
            }
            Regex("""<mode>\s*([a-zA-Z]+)\s*</mode>""").find(mContent)?.let {
                mode = if (it.groupValues[1].lowercase() == "minor") Mode.MINOR else Mode.MAJOR
            }
            Regex("""<beats>\s*(\d+)\s*</beats>""").find(mContent)?.let {
                beats = it.groupValues[1].toIntOrNull()?.coerceAtLeast(1) ?: beats
            }
            Regex("""<beat-type>\s*(\d+)\s*</beat-type>""").find(mContent)?.let {
                val u = it.groupValues[1].toIntOrNull() ?: beatType
                if (u in setOf(1, 2, 4, 8, 16, 32, 64)) beatType = u
            }
            Regex("""<transpose>([\s\S]*?)</transpose>""").find(mContent)?.let { tMatch ->
                val tBlock = tMatch.groupValues[1]
                hasTranspose = true
                transposeDiatonic = Regex("""<diatonic>\s*(-?\d+)\s*</diatonic>""")
                    .find(tBlock)?.groupValues?.get(1)?.toIntOrNull() ?: 0
                transposeChromatic = Regex("""<chromatic>\s*(-?\d+)\s*</chromatic>""")
                    .find(tBlock)?.groupValues?.get(1)?.toIntOrNull() ?: 0
                transposeOctave = Regex("""<octave-change>\s*(-?\d+)\s*</octave-change>""")
                    .find(tBlock)?.groupValues?.get(1)?.toIntOrNull() ?: 0
            }

            val repeatStart = Regex("""<repeat\b[^>]*direction\s*=\s*["']forward["']""").containsMatchIn(mContent)
            val repeatEnd = Regex("""<repeat\b[^>]*direction\s*=\s*["']backward["']""").containsMatchIn(mContent)
            val voltaEnding = Regex("""<ending\b[^>]*number\s*=\s*["'](\d+)["']""")
                .find(mContent)?.groupValues?.get(1)?.toIntOrNull()
            val rehearsalMark = Regex("""<rehearsal\b[^>]*>([\s\S]*?)</rehearsal>""")
                .find(mContent)?.groupValues?.get(1)?.let { unescapeXml(it).trim() }?.takeIf { it.isNotEmpty() }

            var pendingDynamic: DynamicMark? = null
            var pendingChord: String? = null
            val events = mutableListOf<Event>()
            val tokenRegex = Regex("""<(note|direction|harmony)\b[^>]*>[\s\S]*?</\1>""")
            for (tok in tokenRegex.findAll(mContent)) {
                val tag = tok.groupValues[1]
                val block = tok.value
                if (tag == "direction") {
                    Regex("""<dynamics\b[^>]*>[\s\S]*?<([a-zA-Z]+)\s*/?>""").find(block)
                        ?.groupValues?.get(1)
                        ?.let { DynamicMark.fromLabel(it) }
                        ?.let { pendingDynamic = it }
                    continue
                }
                if (tag == "harmony") {
                    parseHarmonyXml(block)?.let { pendingChord = it }
                    continue
                }
                val nContent = block.substringAfter('>').substringBeforeLast("</note>")
                // Ignore les notes secondaires d'accords (<chord/>) ou les notes de grâce (<grace/>)
                if (Regex("""<chord\s*/?>""").containsMatchIn(nContent)) continue
                if (Regex("""<grace\b""").containsMatchIn(nContent)) continue

                val actualNotes = Regex("""<actual-notes>\s*(\d+)\s*</actual-notes>""")
                    .find(nContent)?.groupValues?.get(1)?.toIntOrNull()
                val normalNotes = Regex("""<normal-notes>\s*(\d+)\s*</normal-notes>""")
                    .find(nContent)?.groupValues?.get(1)?.toIntOrNull()
                val tuplet = if (actualNotes != null && normalNotes != null && actualNotes > 0 && normalNotes > 0) {
                    Tuplet(actualNotes, normalNotes)
                } else {
                    null
                }

                val typeStr = Regex("""<type>\s*([^<]+?)\s*</type>""").find(nContent)?.groupValues?.get(1)?.trim()
                val isDotted = Regex("""<dot\s*/?>""").containsMatchIn(nContent)
                val durUnits = Regex("""<duration>\s*(\d+)\s*</duration>""")
                    .find(nContent)?.groupValues?.get(1)?.toLongOrNull() ?: divisions.toLong()

                val writtenFraction = if (typeStr != null) {
                    val base = typeToFraction(typeStr)
                    if (isDotted) Durations.dotted(base) else base
                } else {
                    val rawLength = Fraction.of(durUnits, divisions.toLong() * 4L)
                    if (tuplet != null) rawLength / tuplet.factor else rawLength
                }

                val isRest = Regex("""<rest\b""").containsMatchIn(nContent)
                if (isRest) {
                    events += Rest(writtenFraction, tuplet)
                } else {
                    val stepChar = Regex("""<step>\s*([A-G])\s*</step>""")
                        .find(nContent)?.groupValues?.get(1) ?: "C"
                    val step = Step.valueOf(stepChar)
                    val octave = Regex("""<octave>\s*(-?\d+)\s*</octave>""")
                        .find(nContent)?.groupValues?.get(1)?.toIntOrNull() ?: 4
                    val alter = Regex("""<alter>\s*(-?\d+)\s*</alter>""")
                        .find(nContent)?.groupValues?.get(1)?.toIntOrNull() ?: 0
                    val lyricRaw = Regex("""<lyric\b[^>]*>[\s\S]*?<text\b[^>]*>([\s\S]*?)</text>[\s\S]*?</lyric>""")
                        .find(nContent)?.groupValues?.get(1)
                    val lyric = lyricRaw?.let { unescapeXml(it) }?.takeIf { it.isNotBlank() }
                    val breathMark = Regex("""<breath-mark\b""").containsMatchIn(nContent)
                    val tieStart = Regex("""<(tie|tied)\b[^>]*type\s*=\s*["']start["']""").containsMatchIn(nContent)
                    val slurStart = Regex("""<slur\b[^>]*type\s*=\s*["']start["']""").containsMatchIn(nContent)
                    val slurEnd = Regex("""<slur\b[^>]*type\s*=\s*["']stop["']""").containsMatchIn(nContent)
                    val articulation = when {
                        Regex("""<staccato\b""").containsMatchIn(nContent) -> Articulation.STACCATO
                        Regex("""<tenuto\b""").containsMatchIn(nContent) -> Articulation.TENUTO
                        Regex("""<accent\b""").containsMatchIn(nContent) -> Articulation.ACCENT
                        else -> Articulation.NONE
                    }
                    events += Note(
                        pitch = Pitch(step, octave, alter),
                        written = writtenFraction,
                        tuplet = tuplet,
                        lyric = lyric,
                        breathMark = breathMark,
                        tieStart = tieStart,
                        slurStart = slurStart,
                        slurEnd = slurEnd,
                        articulation = articulation,
                        dynamic = pendingDynamic,
                        chordSymbol = pendingChord,
                    )
                    pendingDynamic = null
                    pendingChord = null
                }
            }
            parsedMeasures += Measure(
                events = events,
                repeatStart = repeatStart,
                repeatEnd = repeatEnd,
                voltaEnding = voltaEnding,
                rehearsalMark = rehearsalMark,
            )
        }

        val writtenKey = Key.fromFifths(fifths.coerceIn(-7, 7), mode)
        val writtenMelody = Melody(
            key = writtenKey,
            time = TimeSignature(beats, beatType),
            measures = parsedMeasures.ifEmpty { listOf(Measure(emptyList())) },
        )

        val transpositionInterval = when {
            explicitInstrument != null -> explicitInstrument.transposition
            hasTranspose -> Interval(
                steps = transposeDiatonic + transposeOctave * 7,
                semitones = transposeChromatic + transposeOctave * 12,
            )
            else -> Interval.UNISON
        }

        val resolvedInstrument = explicitInstrument ?: if (hasTranspose && transpositionInterval != Interval.UNISON) {
            Instruments.ALL.firstOrNull { it.transposition == transpositionInterval }
        } else {
            null
        }

        val soundingMelody = if (transpositionInterval != Interval.UNISON) {
            writtenMelody.transposed(transpositionInterval).respellPractical()
        } else {
            writtenMelody.respellPractical()
        }

        return soundingMelody to resolvedInstrument
    }

    private fun writtenTypeAndDot(written: Fraction): Pair<String, Boolean> {
        val candidates = listOf(
            Durations.WHOLE to "whole",
            Durations.HALF to "half",
            Durations.QUARTER to "quarter",
            Durations.EIGHTH to "eighth",
            Durations.SIXTEENTH to "16th",
            Durations.THIRTY_SECOND to "32nd",
        )
        for ((dur, name) in candidates) {
            if (written == dur) return name to false
            if (written == Durations.dotted(dur)) return name to true
        }
        return when {
            written >= Durations.WHOLE -> "whole" to false
            written >= Durations.HALF -> "half" to false
            written >= Durations.QUARTER -> "quarter" to false
            written >= Durations.EIGHTH -> "eighth" to false
            written >= Durations.SIXTEENTH -> "16th" to false
            else -> "32nd" to false
        }
    }

    private fun typeToFraction(type: String): Fraction = when (type.lowercase()) {
        "whole" -> Durations.WHOLE
        "half" -> Durations.HALF
        "quarter" -> Durations.QUARTER
        "eighth" -> Durations.EIGHTH
        "16th" -> Durations.SIXTEENTH
        "32nd" -> Durations.THIRTY_SECOND
        else -> Durations.QUARTER
    }

    private fun instrumentPartName(instrument: Instrument?): String = when (instrument?.id) {
        null -> "Voix / Ut (Sons réels)"
        "flute" -> "Flûte"
        "oboe" -> "Hautbois"
        "clarinet_bb" -> "Clarinette en Sib"
        "sax_soprano" -> "Saxophone soprano en Sib"
        "sax_alto" -> "Saxophone alto en Mib"
        "sax_tenor" -> "Saxophone ténor en Sib"
        "sax_baritone" -> "Saxophone baryton en Mib"
        "trumpet_bb" -> "Trompette en Sib"
        "horn_f" -> "Cor en Fa"
        "trombone" -> "Trombone"
        "violin" -> "Violon"
        "harp_celtic" -> "Harpe celtique"
        "harp_pedal" -> "Harpe à pédales (Concert)"
        "guitar" -> "Guitare"
        "bass_electric" -> "Basse électrique"
        "contrabass" -> "Contrebasse"
        "voice_soprano" -> "Soprano"
        "voice_alto" -> "Alto"
        "voice_tenor" -> "Ténor"
        "voice_bass" -> "Basse"
        else -> instrument.id
    }

    private fun escapeXml(s: String): String = s
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")

    private fun unescapeXml(s: String): String = s
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&apos;", "'")
        .replace("&amp;", "&")

    private fun emitHarmonyXml(sb: StringBuilder, symbol: String) {
        val m = Regex("""^([A-Ga-g])([#b♯♭]?)(.*?)(?:/([A-Ga-g])([#b♯♭]?))?$""").matchEntire(symbol.trim()) ?: return
        val rootStep = m.groupValues[1].uppercase()
        val rootAlter = when (m.groupValues[2]) { "#" , "♯" -> 1; "b", "♭" -> -1; else -> 0 }
        val kindText = m.groupValues[3]
        val kind = when {
            kindText.startsWith("maj7") -> "major-seventh"
            kindText.startsWith("m7") -> "minor-seventh"
            kindText.startsWith("m") -> "minor"
            kindText.startsWith("dim") -> "diminished"
            kindText.startsWith("sus4") -> "suspended-fourth"
            kindText.startsWith("sus2") -> "suspended-second"
            kindText.startsWith("7") -> "dominant"
            else -> "major"
        }
        sb.appendLine("""      <harmony>""")
        sb.appendLine("""        <root><root-step>$rootStep</root-step>${if (rootAlter != 0) "<root-alter>$rootAlter</root-alter>" else ""}</root>""")
        sb.appendLine("""        <kind text="${escapeXml(kindText)}">$kind</kind>""")
        val bassStep = m.groupValues[4].uppercase()
        if (bassStep.isNotEmpty()) {
            val bassAlter = when (m.groupValues[5]) { "#", "♯" -> 1; "b", "♭" -> -1; else -> 0 }
            sb.appendLine("""        <bass><bass-step>$bassStep</bass-step>${if (bassAlter != 0) "<bass-alter>$bassAlter</bass-alter>" else ""}</bass>""")
        }
        sb.appendLine("""      </harmony>""")
    }

    private fun parseHarmonyXml(block: String): String? {
        val rootStep = Regex("""<root-step>\s*([A-G])\s*</root-step>""").find(block)?.groupValues?.get(1) ?: return null
        val rootAlter = Regex("""<root-alter>\s*(-?\d+)\s*</root-alter>""").find(block)?.groupValues?.get(1)?.toIntOrNull() ?: 0
        val rootAcc = when (rootAlter) { 1 -> "#"; -1 -> "b"; else -> "" }
        val kindTag = Regex("""<kind\b([^>]*)>([\s\S]*?)</kind>""").find(block)
        val kindText = kindTag?.groupValues?.get(1)
            ?.let { Regex("""text\s*=\s*["']([^"']*)["']""").find(it)?.groupValues?.get(1) }
            ?.let(::unescapeXml)
        val suffix = kindText ?: when (kindTag?.groupValues?.get(2)?.trim()?.lowercase()) {
            "minor" -> "m"
            "minor-seventh" -> "m7"
            "major-seventh" -> "maj7"
            "dominant" -> "7"
            "diminished" -> "dim"
            "suspended-fourth" -> "sus4"
            "suspended-second" -> "sus2"
            else -> ""
        }
        val bassStep = Regex("""<bass-step>\s*([A-G])\s*</bass-step>""").find(block)?.groupValues?.get(1)
        val bassAlter = Regex("""<bass-alter>\s*(-?\d+)\s*</bass-alter>""").find(block)?.groupValues?.get(1)?.toIntOrNull() ?: 0
        val bassAcc = when (bassAlter) { 1 -> "#"; -1 -> "b"; else -> "" }
        val bass = if (bassStep != null) "/$bassStep$bassAcc" else ""
        return "$rootStep$rootAcc$suffix$bass"
    }
}
