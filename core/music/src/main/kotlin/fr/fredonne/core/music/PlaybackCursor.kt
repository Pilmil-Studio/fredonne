package fr.fredonne.core.music

/**
 * Position de lecture synchronisée sur une partition ou une boucle active.
 * Calcul pur et neutre (sans API plateforme) aligné sur la durée des événements du synthétiseur.
 */
data class PlaybackCursorState(
    val measureIndex: Int,
    val eventIndex: Int,
    val totalMeasures: Int,
    val beatIndex: Int,
    val pulsesInMeasure: Int,
    val elapsedMs: Long,
    val eventDurationMs: Long,
    val totalDurationMs: Long,
    val currentEvent: Event,
    /** Temps déjà écoulé dans la pulsation courante au début de l'événement (0 si l'événement tombe sur le temps). */
    val beatOffsetMs: Long = 0L,
) {
    /** Numéro de mesure (base 1) pour l'affichage. */
    val measureNumber: Int get() = measureIndex + 1

    /** Progression [0..1] au début de l'événement courant, ou décalée de [withinEventMs]. */
    fun progressAt(withinEventMs: Long = 0L): Float {
        if (totalDurationMs <= 0L) return 0f
        val clampedWithin = withinEventMs.coerceIn(0L, eventDurationMs)
        return ((elapsedMs + clampedWithin).toFloat() / totalDurationMs.toFloat()).coerceIn(0f, 1f)
    }

    /** Temps écoulé courant en millisecondes, borné à la durée totale. */
    fun elapsedAt(withinEventMs: Long = 0L): Long {
        val clampedWithin = withinEventMs.coerceIn(0L, eventDurationMs)
        return (elapsedMs + clampedWithin).coerceIn(0L, totalDurationMs)
    }
}

/**
 * Calcule la durée d'un événement en millisecondes selon la même règle que `ToneSynthesizer`
 * (tempo à la noire, borné à 30 BPM minimum, durée minimale d'événement de 60 ms).
 */
fun eventDurationMs(event: Event, bpm: Int): Long {
    val wholeMs = 240_000.0 / bpm.coerceAtLeast(30)
    return (event.length.toDouble() * wholeMs).toInt().coerceAtLeast(60).toLong()
}

/** Nombre de pulsations par mesure (par noire pointée en mesure composée 6/8, 9/8, 12/8…). */
fun TimeSignature.pulsesPerMeasure(): Int =
    (if (unit == 8 && beats > 3 && beats % 3 == 0) beats / 3 else beats).coerceAtLeast(1)

/** Durée d'une pulsation de la mesure, en fraction de ronde. */
fun TimeSignature.pulseLength(): Fraction =
    if (unit == 8 && beats > 3 && beats % 3 == 0) Fraction.of(3, 8) else Fraction.of(1, unit)

/** Durée totale (en ms) de la plage de mesures `[rangeStartMeasure..rangeEndMeasure]`. */
fun Melody.playbackDurationMs(
    bpm: Int,
    rangeStartMeasure: Int = 0,
    rangeEndMeasure: Int = (measures.size - 1).coerceAtLeast(0),
): Long {
    if (measures.isEmpty()) return 0L
    val start = rangeStartMeasure.coerceIn(0, measures.lastIndex)
    val end = rangeEndMeasure.coerceIn(start, measures.lastIndex)
    var total = 0L
    for (mIdx in start..end) {
        for (event in measures[mIdx].events) {
            total += eventDurationMs(event, bpm)
        }
    }
    return total
}

/**
 * Calcule l'état du curseur de lecture pour la position globale ([measureIndex], [eventIndex]).
 * Retourne `null` si la mélodie est vide ou si la position est hors bornes.
 */
fun Melody.playbackCursorAt(
    measureIndex: Int,
    eventIndex: Int,
    bpm: Int,
    rangeStartMeasure: Int = 0,
    rangeEndMeasure: Int = (measures.size - 1).coerceAtLeast(0),
): PlaybackCursorState? {
    if (measures.isEmpty()) return null
    val measure = measures.getOrNull(measureIndex) ?: return null
    val currentEvent = measure.events.getOrNull(eventIndex) ?: return null

    val start = rangeStartMeasure.coerceIn(0, measures.lastIndex)
    val end = rangeEndMeasure.coerceIn(start, measures.lastIndex)
    val effectiveStart = minOf(start, measureIndex)
    val effectiveEnd = maxOf(end, measureIndex)

    var totalMs = 0L
    var elapsedMs = 0L
    for (mIdx in effectiveStart..effectiveEnd) {
        val events = measures[mIdx].events
        for (eIdx in events.indices) {
            val dur = eventDurationMs(events[eIdx], bpm)
            if (mIdx < measureIndex || (mIdx == measureIndex && eIdx < eventIndex)) {
                elapsedMs += dur
            }
            totalMs += dur
        }
    }

    val pulses = time.pulsesPerMeasure()
    val pulseLen = time.pulseLength()
    var offsetInMeasure = Fraction.ZERO
    for (i in 0 until eventIndex) {
        offsetInMeasure += measure.events[i].length
    }
    val beatIndex = ((offsetInMeasure.numerator * pulseLen.denominator) /
        (offsetInMeasure.denominator * pulseLen.numerator))
        .toInt()
        .coerceIn(0, pulses - 1)

    val pulseNum = offsetInMeasure.numerator.toLong() * pulseLen.denominator
    val pulseDen = offsetInMeasure.denominator.toLong() * pulseLen.numerator
    val intoPulseNum = if (pulseDen > 0L) pulseNum % pulseDen else 0L
    val pulseMs = eventDurationMs(Rest(pulseLen), bpm)
    val beatOffsetMs = if (pulseDen > 0L) pulseMs * intoPulseNum / pulseDen else 0L

    return PlaybackCursorState(
        beatOffsetMs = beatOffsetMs,
        measureIndex = measureIndex,
        eventIndex = eventIndex,
        totalMeasures = measures.size,
        beatIndex = beatIndex,
        pulsesInMeasure = pulses,
        elapsedMs = elapsedMs,
        eventDurationMs = eventDurationMs(currentEvent, bpm),
        totalDurationMs = totalMs,
        currentEvent = currentEvent,
    )
}

/** Formate une durée en millisecondes en `m:ss` (ex. `0:04`, `1:23`). */
fun formatPlaybackTime(ms: Long): String {
    val totalSeconds = (ms.coerceAtLeast(0L) / 1_000L)
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    val secText = if (seconds < 10L) "0$seconds" else "$seconds"
    return "$minutes:$secText"
}
