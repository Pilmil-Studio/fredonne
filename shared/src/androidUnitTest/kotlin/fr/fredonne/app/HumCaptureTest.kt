package fr.fredonne.app

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import kotlin.math.PI
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class HumCaptureTest {

    @Test
    fun `les blocs deposes depuis plusieurs fils sont tous conserves`() = runBlocking {
        val capture = HumCapture(CoroutineScope(SupervisorJob() + Dispatchers.Default))
        (1..4).map {
            async(Dispatchers.Default) { repeat(250) { capture.offer(FloatArray(100) { 1f }) } }
        }.awaitAll()
        assertEquals(4 * 250 * 100, capture.finish().size)
    }

    @Test
    fun `le bloc est copie a la frontiere`() = runBlocking {
        val capture = HumCapture(CoroutineScope(SupervisorJob() + Dispatchers.Default))
        val chunk = floatArrayOf(1f, 2f, 3f)
        capture.offer(chunk)
        chunk.fill(0f)
        assertEquals(listOf(1f, 2f, 3f), capture.finish().toList())
    }

    @Test
    fun `la capture est plafonnee`() = runBlocking {
        val capture = HumCapture(CoroutineScope(SupervisorJob() + Dispatchers.Default), maxSamples = 150)
        repeat(3) { capture.offer(FloatArray(100)) }
        assertEquals(150, capture.finish().size)
    }

    @Test
    fun `une capture vide retourne un tableau vide`() = runBlocking {
        val capture = HumCapture(CoroutineScope(SupervisorJob() + Dispatchers.Default))
        assertEquals(0, capture.finish().size)
    }

    @Test
    fun `une capture annulee ignore les nouveaux blocs sans erreur`() {
        val capture = HumCapture(CoroutineScope(SupervisorJob() + Dispatchers.Default))
        capture.offer(floatArrayOf(0.5f, -0.5f))
        capture.cancel()
        capture.offer(floatArrayOf(0.25f))
    }

    @Test
    fun `un sinus 440 Hz donne la lecture live midi 69`() = runBlocking {
        val capture = HumCapture(CoroutineScope(SupervisorJob() + Dispatchers.Default))
        val sine = FloatArray(HUM_SAMPLE_RATE) { 0.5f * sin(2 * PI * 440 * it / HUM_SAMPLE_RATE).toFloat() }
        sine.toList().chunked(512).forEach { capture.offer(it.toFloatArray()) }
        assertEquals(sine.size, capture.finish().size)
        val reading = assertNotNull(capture.live.value)
        assertEquals(69, reading.midi)
        assertTrue(reading.level > 0.5f)
    }

    @Test
    fun `le silence donne midi nul et niveau nul`() = runBlocking {
        val capture = HumCapture(CoroutineScope(SupervisorJob() + Dispatchers.Default))
        repeat(20) { capture.offer(FloatArray(512)) }
        assertEquals(20 * 512, capture.finish().size)
        val reading = assertNotNull(capture.live.value)
        assertNull(reading.midi)
        assertEquals(0f, reading.level, 0.01f)
    }

    @Test
    fun `finish renvoie tous les echantillons meme avec lecture live`() = runBlocking {
        val capture = HumCapture(CoroutineScope(SupervisorJob() + Dispatchers.Default))
        val expected = FloatArray(10_000) { 0.3f * sin(2 * PI * 220 * it / HUM_SAMPLE_RATE).toFloat() }
        expected.toList().chunked(333).forEach { capture.offer(it.toFloatArray()) }
        assertEquals(expected.toList(), capture.finish().toList())
    }

    @Test
    fun `le nom de note live est en francais avec octave`() {
        assertEquals("La 4", humLiveNoteLabel(69))
        assertEquals("Sol 4", humLiveNoteLabel(67))
        assertEquals("Do 4", humLiveNoteLabel(60))
        assertEquals("Fa# 3", humLiveNoteLabel(54))
    }

    @Test
    fun `isHumAudioSilent detecte silence et valeurs non finies`() {
        assertTrue(isHumAudioSilent(FloatArray(0)))
        assertTrue(isHumAudioSilent(FloatArray(100) { 0f }))
        assertTrue(isHumAudioSilent(floatArrayOf(Float.NaN, Float.POSITIVE_INFINITY, 0.002f)))
        assertFalse(isHumAudioSilent(floatArrayOf(0f, -0.02f, 0f)))
    }
}
