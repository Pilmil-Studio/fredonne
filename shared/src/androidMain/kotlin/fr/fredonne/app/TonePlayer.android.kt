package fr.fredonne.app

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Handler
import android.os.Looper
import fr.fredonne.core.music.Melody
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

actual class TonePlayer {

    private val sampleRate = ToneSynthesizer.SAMPLE_RATE
    private val playing = AtomicBoolean(false)
    private val melodyGeneration = AtomicLong(0L)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val maxPolyphony = 4
    private val trackLock = Any()
    private val activeNoteTracks = ArrayDeque<AudioTrack>()

    @Volatile
    private var activeMelodyTrack: AudioTrack? = null

    private val melodyExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "fredonne-melody").apply { isDaemon = true }
    }

    private val singleNoteExecutor = Executors.newFixedThreadPool(2) { runnable ->
        Thread(runnable, "fredonne-note").apply { isDaemon = true }
    }

    private val noteReaper = Executors.newSingleThreadScheduledExecutor { runnable ->
        Thread(runnable, "fredonne-note-reaper").apply { isDaemon = true }
    }

    actual fun isPlaying(): Boolean = playing.get()

    actual fun stop() {
        melodyGeneration.incrementAndGet()
        playing.set(false)
        runCatching {
            activeMelodyTrack?.let { track ->
                track.pause()
                track.flush()
                track.stop()
            }
        }
    }

    actual fun playSingleNote(
        midi: Int,
        durationMs: Int,
        timbre: InstrumentTimbre,
        referenceA4Hz: Double,
    ) {
        singleNoteExecutor.execute {
            val samples = ToneSynthesizer.synthesizeTone(
                freqHz = ToneSynthesizer.midiToFreq(midi, referenceA4Hz),
                durationMs = durationMs,
                timbre = timbre,
            )
            playSingleNoteAsync(samples)
        }
    }

    actual fun playPcm16(
        samples: ShortArray,
        sampleRate: Int,
        onFinished: () -> Unit,
    ) {
        if (samples.isEmpty()) {
            mainHandler.post(onFinished)
            return
        }
        stop()
        val myGen = melodyGeneration.incrementAndGet()
        playing.set(true)
        melodyExecutor.execute {
            if (melodyGeneration.get() != myGen || !playing.get()) return@execute
            var track: AudioTrack? = null
            try {
                val minBuf = AudioTrack.getMinBufferSize(
                    sampleRate,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                ).coerceAtLeast(2048)
                track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(maxOf(samples.size * 2, minBuf))
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()
                activeMelodyTrack = track
                track.write(samples, 0, samples.size)
                if (melodyGeneration.get() != myGen || !playing.get()) return@execute
                track.play()
                val totalMs = ((samples.size * 1000L) / sampleRate).coerceAtLeast(50L)
                var waited = 0L
                while (waited < totalMs && playing.get() && melodyGeneration.get() == myGen) {
                    val step = minOf(40L, totalMs - waited)
                    Thread.sleep(step)
                    waited += step
                }
                runCatching { track.stop() }
            } catch (_: Throwable) {
                // Audio indisponible
            } finally {
                if (activeMelodyTrack === track) activeMelodyTrack = null
                runCatching { track?.release() }
                if (melodyGeneration.get() == myGen) {
                    playing.set(false)
                    mainHandler.post { if (melodyGeneration.get() == myGen) onFinished() }
                }
            }
        }
    }

    private fun playSingleNoteAsync(samples: ShortArray) {
        if (samples.isEmpty()) return
        val track = runCatching {
            val bufferBytes = samples.size * 2
            val minBuf = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            )
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(maxOf(bufferBytes, minBuf))
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
        }.getOrNull() ?: return

        val started = runCatching {
            track.write(samples, 0, samples.size)
            track.play()
        }.isSuccess

        if (!started) {
            releaseTrackSafely(track)
            return
        }

        // Limite la polyphonie active sans jamais bloquer le thread appelant avec Thread.sleep.
        val evicted: AudioTrack?
        synchronized(trackLock) {
            activeNoteTracks.addLast(track)
            evicted = if (activeNoteTracks.size > maxPolyphony) activeNoteTracks.removeFirst() else null
        }
        evicted?.let(::releaseTrackSafely)

        val totalMs = ((samples.size * 1000L) / sampleRate).coerceAtLeast(80L) + 60L
        noteReaper.schedule({
            val shouldRelease = synchronized(trackLock) { activeNoteTracks.remove(track) }
            if (shouldRelease) {
                releaseTrackSafely(track)
            }
        }, totalMs, TimeUnit.MILLISECONDS)
    }

    private fun releaseTrackSafely(track: AudioTrack) {
        runCatching { track.stop() }
        runCatching { track.release() }
    }

    actual fun playMelody(
        melody: Melody,
        bpm: Int,
        onEventPlaying: (measureIndex: Int, eventIndex: Int) -> Unit,
        onFinished: () -> Unit,
        timbre: InstrumentTimbre,
        referenceA4Hz: Double,
        click: ClickOptions,
        lowerVoice: Melody?,
        reverbMix: Float,
        humanize: Boolean,
        withAccompaniment: Boolean,
    ) {
        stop()
        val myGen = melodyGeneration.incrementAndGet()
        playing.set(true)
        melodyExecutor.execute {
            if (melodyGeneration.get() != myGen || !playing.get()) {
                return@execute
            }

            var track: AudioTrack? = null
            try {
                val (pcm, timings) = if (lowerVoice == null) {
                    ToneSynthesizer.synthesizeMelody(
                        melody = melody,
                        bpm = bpm,
                        timbre = timbre,
                        referenceA4Hz = referenceA4Hz,
                        click = click,
                        reverbMix = reverbMix,
                        humanize = humanize,
                        withAccompaniment = withAccompaniment,
                    )
                } else {
                    ToneSynthesizer.synthesizeTwoVoices(
                        upper = melody,
                        lower = lowerVoice,
                        bpm = bpm,
                        timbre = timbre,
                        referenceA4Hz = referenceA4Hz,
                        click = click,
                        reverbMix = reverbMix,
                        humanize = humanize,
                        withAccompaniment = withAccompaniment,
                    )
                }
                if (melodyGeneration.get() != myGen || !playing.get()) {
                    return@execute
                }
                if (pcm.isEmpty() || timings.isEmpty()) {
                    return@execute
                }

                val minBuf = AudioTrack.getMinBufferSize(
                    sampleRate,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                ).coerceAtLeast(4096)

                track = runCatching {
                    AudioTrack.Builder()
                        .setAudioAttributes(
                            AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_MEDIA)
                                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                                .build()
                        )
                        .setAudioFormat(
                            AudioFormat.Builder()
                                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                                .setSampleRate(sampleRate)
                                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                                .build()
                        )
                        .setBufferSizeInBytes(minBuf * 2)
                        .setTransferMode(AudioTrack.MODE_STREAM)
                        .build()
                }.getOrNull()
                activeMelodyTrack = track
                if (melodyGeneration.get() != myGen || !playing.get()) {
                    return@execute
                }

                track?.play()
                val chunkSamples = (sampleRate / 50).coerceAtLeast(256)
                var offset = 0
                var lastReportedIdx = -1
                val startNano = System.nanoTime()

                fun reportProgress(currentMs: Long) {
                    if (currentMs < timings[0].startMs) return
                    var activeIdx = 0
                    for (i in timings.indices) {
                        if (timings[i].startMs <= currentMs) activeIdx = i else break
                    }
                    if (activeIdx != lastReportedIdx) {
                        lastReportedIdx = activeIdx
                        val t = timings[activeIdx]
                        val m = t.measureIndex
                        val e = t.eventIndex
                        mainHandler.post {
                            if (melodyGeneration.get() == myGen && playing.get()) {
                                onEventPlaying(m, e)
                            }
                        }
                    }
                }

                reportProgress(0L)

                while (offset < pcm.size && playing.get() && melodyGeneration.get() == myGen) {
                    val count = minOf(chunkSamples, pcm.size - offset)
                    if (track != null) {
                        val written = track.write(pcm, offset, count, AudioTrack.WRITE_BLOCKING)
                        if (written < 0) break
                        val headSamples = track.playbackHeadPosition.toLong() and 0xFFFFFFFFL
                        val currentMs = if (headSamples > 0L) {
                            (headSamples * 1000L) / sampleRate
                        } else {
                            (System.nanoTime() - startNano) / 1_000_000L
                        }
                        reportProgress(currentMs)
                    } else {
                        val currentMs = (offset.toLong() * 1000L) / sampleRate
                        reportProgress(currentMs)
                        Thread.sleep((count * 1000L) / sampleRate)
                    }
                    offset += count
                }

                if (track != null && playing.get() && melodyGeneration.get() == myGen) {
                    val totalDurationMs = (pcm.size.toLong() * 1000L) / sampleRate
                    var safetyLoops = 0
                    while (playing.get() && melodyGeneration.get() == myGen && safetyLoops < 25) {
                        val headSamples = track.playbackHeadPosition.toLong() and 0xFFFFFFFFL
                        val headMs = (headSamples * 1000L) / sampleRate
                        reportProgress(headMs)
                        if (headSamples >= pcm.size - chunkSamples || headMs >= totalDurationMs) break
                        Thread.sleep(16L)
                        safetyLoops++
                    }
                }
                runCatching { track?.stop() }
            } catch (_: Throwable) {
                // Ignorer proprement sur périphérique audio indisponible ou interruption
            } finally {
                if (activeMelodyTrack === track) activeMelodyTrack = null
                runCatching { track?.release() }
                if (melodyGeneration.get() == myGen) {
                    playing.set(false)
                    mainHandler.post {
                        if (melodyGeneration.get() == myGen) {
                            onFinished()
                        }
                    }
                }
            }
        }
    }
}
