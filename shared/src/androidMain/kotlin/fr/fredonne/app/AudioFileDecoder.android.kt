package fr.fredonne.app

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteOrder
import kotlin.math.roundToInt

actual suspend fun decodeAudioFileToMono16k(
    file: ImportedFile,
    maxSeconds: Int,
): DecodedAudio? = withContext(Dispatchers.IO) {
    // 1. Chemin rapide et exact pour WAV RIFF (pur Kotlin, sans codec Android).
    decodeWavBytesOrNull(file.bytes, maxSeconds)?.let { return@withContext it }

    // 2. Décodage M4A / AAC / MP4 via MediaExtractor + MediaCodec sur fichier temporaire local.
    val ext = file.fileName.substringAfterLast('.', "m4a").lowercase().takeIf { it.all(Char::isLetterOrDigit) } ?: "m4a"
    val tempFile = File.createTempFile("fredonne-audio-", ".$ext")
    val extractor = MediaExtractor()
    var codec: MediaCodec? = null
    try {
        tempFile.writeBytes(file.bytes)
        extractor.setDataSource(tempFile.absolutePath)
        var trackIndex = -1
        var trackFormat: MediaFormat? = null
        for (i in 0 until extractor.trackCount) {
            val fmt = extractor.getTrackFormat(i)
            val mime = fmt.getString(MediaFormat.KEY_MIME) ?: continue
            if (mime.startsWith("audio/")) {
                trackIndex = i
                trackFormat = fmt
                break
            }
        }
        if (trackIndex < 0 || trackFormat == null) return@withContext null
        val mime = trackFormat.getString(MediaFormat.KEY_MIME) ?: return@withContext null
        val sourceRate = if (trackFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
            trackFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceAtLeast(8_000)
        } else 44_100
        var channels = if (trackFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
            trackFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
        } else 1
        val durationUs = if (trackFormat.containsKey(MediaFormat.KEY_DURATION)) {
            trackFormat.getLong(MediaFormat.KEY_DURATION).coerceAtLeast(0L)
        } else 0L
        val originalDurationSec = durationUs / 1_000_000.0
        val maxSourceFrames = (sourceRate.toLong() * maxSeconds.toLong()).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()

        extractor.selectTrack(trackIndex)
        codec = MediaCodec.createDecoderByType(mime).apply {
            configure(trackFormat, null, null, 0)
            start()
        }

        val info = MediaCodec.BufferInfo()
        var monoSamples = FloatArray(minOf(maxSourceFrames, sourceRate * 10).coerceAtLeast(1024))
        var monoCount = 0
        var inputDone = false
        var outputDone = false
        var truncated = false
        var outputRate = sourceRate
        var idleIterations = 0
        val maxIdleIterations = 500

        while (!outputDone && monoCount < maxSourceFrames && idleIterations < maxIdleIterations) {
            var progressed = false
            if (!inputDone) {
                val inIdx = codec.dequeueInputBuffer(10_000L)
                if (inIdx >= 0) {
                    progressed = true
                    val inBuf = codec.getInputBuffer(inIdx)
                    if (inBuf != null) {
                        val size = extractor.readSampleData(inBuf, 0)
                        if (size < 0) {
                            codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(inIdx, 0, size, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
            }

            val outIdx = codec.dequeueOutputBuffer(info, 10_000L)
            when {
                outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    progressed = true
                    val outFmt = codec.outputFormat
                    if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                        outputRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceAtLeast(8_000)
                    }
                    if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                        channels = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
                    }
                }
                outIdx >= 0 -> {
                    progressed = true
                    val outBuf = codec.getOutputBuffer(outIdx)
                    if (outBuf != null && info.size > 0) {
                        outBuf.position(info.offset)
                        outBuf.limit(info.offset + info.size)
                        val shortBuf = outBuf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                        val sampleCount = shortBuf.remaining()
                        val frameCount = sampleCount / channels
                        val invCh = 1f / channels.toFloat()
                        val needed = minOf(monoCount + frameCount, maxSourceFrames)
                        if (needed > monoSamples.size) {
                            var newCap = monoSamples.size
                            while (newCap < needed) newCap = minOf(maxSourceFrames, newCap * 2)
                            monoSamples = monoSamples.copyOf(newCap)
                        }
                        for (f in 0 until frameCount) {
                            if (monoCount >= maxSourceFrames) {
                                truncated = true
                                break
                            }
                            var sum = 0f
                            repeat(channels) {
                                sum += shortBuf.get().toFloat() / 32768f
                            }
                            monoSamples[monoCount++] = (sum * invCh).coerceIn(-1f, 1f)
                        }
                    }
                    codec.releaseOutputBuffer(outIdx, false)
                    if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        outputDone = true
                    }
                }
            }
            if (progressed) idleIterations = 0 else idleIterations++
        }
        if (monoCount == 0) return@withContext null
        val src = if (monoCount == monoSamples.size) monoSamples else monoSamples.copyOf(monoCount)
        val ratio = outputRate.toDouble() / HUM_SAMPLE_RATE.toDouble()
        val outLen = (src.size / ratio).roundToInt().coerceAtLeast(1)
        val resampled = if (outputRate == HUM_SAMPLE_RATE) src else FloatArray(outLen) { i ->
            val pos = i * ratio
            val i0 = pos.toInt().coerceIn(0, src.lastIndex)
            val i1 = (i0 + 1).coerceIn(0, src.lastIndex)
            val frac = (pos - i0).toFloat()
            src[i0] * (1f - frac) + src[i1] * frac
        }
        val measuredDuration = if (originalDurationSec > 0.0) originalDurationSec else src.size.toDouble() / outputRate
        DecodedAudio(
            samples = resampled,
            originalDurationSeconds = measuredDuration,
            truncatedAtLimit = truncated || measuredDuration > maxSeconds.toDouble(),
        )
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (_: Throwable) {
        null
    } finally {
        runCatching { codec?.stop() }
        runCatching { codec?.release() }
        runCatching { extractor.release() }
        runCatching { tempFile.delete() }
    }
}
