@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class, kotlinx.cinterop.BetaInteropApi::class)

package fr.fredonne.app

import kotlinx.cinterop.addressOf
import kotlinx.cinterop.get
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import platform.AVFAudio.AVAudioFile
import platform.AVFAudio.AVAudioPCMBuffer
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.Foundation.create
import platform.Foundation.writeToFile
import kotlin.math.roundToInt

actual suspend fun decodeAudioFileToMono16k(
    file: ImportedFile,
    maxSeconds: Int,
): DecodedAudio? = withContext(Dispatchers.Default) {
    decodeWavBytesOrNull(file.bytes, maxSeconds)?.let { return@withContext it }

    val ext = file.fileName.substringAfterLast('.', "m4a").lowercase().takeIf { it.all(Char::isLetterOrDigit) } ?: "m4a"
    val tmpPath = NSTemporaryDirectory() + "fredonne-import-audio.$ext"
    val fm = NSFileManager.defaultManager
    try {
        val data = file.bytes.usePinned { pinned ->
            NSData.create(bytes = pinned.addressOf(0), length = file.bytes.size.toULong())
        } ?: return@withContext null
        if (!data.writeToFile(tmpPath, atomically = true)) return@withContext null
        val url = NSURL.fileURLWithPath(tmpPath)
        val audioFile = AVAudioFile(forReading = url, error = null)
        val format = audioFile.processingFormat
        val sourceRate = format.sampleRate
        val channels = format.channelCount.toInt()
        if (sourceRate <= 0.0 || channels <= 0) return@withContext null

        val totalFrames = audioFile.length
        val maxSourceFrames = (sourceRate * maxSeconds.toDouble()).toLong().coerceAtLeast(1L)
        val framesToRead = minOf(totalFrames, maxSourceFrames).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        if (framesToRead <= 0) return@withContext null

        val buffer = AVAudioPCMBuffer(pCMFormat = format, frameCapacity = framesToRead.toUInt())
        if (!audioFile.readIntoBuffer(buffer, error = null)) return@withContext null
        val frameLength = buffer.frameLength.toInt()
        if (frameLength <= 0) return@withContext null
        val channelData = buffer.floatChannelData ?: return@withContext null

        val mono = FloatArray(frameLength)
        val invCh = 1f / channels.toFloat()
        for (ch in 0 until channels) {
            val ptr = channelData[ch] ?: continue
            for (i in 0 until frameLength) {
                mono[i] += ptr[i] * invCh
            }
        }
        val ratio = sourceRate / HUM_SAMPLE_RATE.toDouble()
        val outLen = (mono.size / ratio).roundToInt().coerceAtLeast(1)
        val resampled = if (kotlin.math.abs(sourceRate - HUM_SAMPLE_RATE.toDouble()) < 1.0) mono else FloatArray(outLen) { i ->
            val pos = i * ratio
            val i0 = pos.toInt().coerceIn(0, mono.lastIndex)
            val i1 = (i0 + 1).coerceIn(0, mono.lastIndex)
            val frac = (pos - i0).toFloat()
            mono[i0] * (1f - frac) + mono[i1] * frac
        }
        DecodedAudio(
            samples = resampled,
            originalDurationSeconds = totalFrames.toDouble() / sourceRate,
            truncatedAtLimit = totalFrames > maxSourceFrames,
        )
    } catch (_: Throwable) {
        null
    } finally {
        fm.removeItemAtPath(tmpPath, error = null)
    }
}
