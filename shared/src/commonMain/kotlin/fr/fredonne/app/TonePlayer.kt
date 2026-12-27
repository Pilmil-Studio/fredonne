package fr.fredonne.app

import fr.fredonne.core.music.Melody

/**
 * Synthétiseur hors-ligne léger (PCM 16 bits, 44 100 Hz).
 * Aucun fichier SoundFont requis, aucune permission réseau.
 */
expect class TonePlayer() {
    fun isPlaying(): Boolean
    fun stop()
    fun playSingleNote(
        midi: Int,
        durationMs: Int = 520,
        timbre: InstrumentTimbre = InstrumentTimbre.WARM_KEYS,
        referenceA4Hz: Double = 440.0,
    )
    fun playPcm16(
        samples: ShortArray,
        sampleRate: Int = ToneSynthesizer.SAMPLE_RATE,
        onFinished: () -> Unit = {},
    )
    fun playMelody(
        melody: Melody,
        bpm: Int,
        onEventPlaying: (measureIndex: Int, eventIndex: Int) -> Unit,
        onFinished: () -> Unit,
        timbre: InstrumentTimbre = InstrumentTimbre.WARM_KEYS,
        referenceA4Hz: Double = 440.0,
        click: ClickOptions = ClickOptions(),
        lowerVoice: Melody? = null,
        reverbMix: Float = ToneSynthesizer.DEFAULT_REVERB_MIX,
        humanize: Boolean = false,
        withAccompaniment: Boolean = false,
    )
}
