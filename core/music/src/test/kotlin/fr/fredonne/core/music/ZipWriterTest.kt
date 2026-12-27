package fr.fredonne.core.music

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class ZipWriterTest {

    @Test
    fun crc32MatchesStandardVector() {
        assertEquals(0xCBF43926.toInt(), ZipWriter.crc32("123456789".encodeToByteArray()))
    }

    @Test
    fun packAndExtractMxlRoundTrip() {
        val xml = """<?xml version="1.0"?><score-partwise version="4.0"><part id="P1"/></score-partwise>"""
        val mxl = MxlArchive.packMusicXml(xml)
        assertTrue(MxlArchive.isZip(mxl))
        assertEquals(xml, MxlArchive.extractScoreXml(mxl))
    }

    @Test
    fun multiEntryZipStartsWithPkHeader() {
        val zip = ZipWriter.build(
            listOf(
                ZipWriter.Entry("a.txt", "Bonjour".encodeToByteArray()),
                ZipWriter.Entry("b/c.txt", "Fredonne".encodeToByteArray()),
            ),
        )
        assertTrue(MxlArchive.isZip(zip))
        assertTrue(zip.size > 100)
    }

    @Test
    fun rejectsEntryNameExceedingClassicZipLimit() {
        val longName = "a".repeat(65_536)
        assertFailsWith<IllegalArgumentException> {
            ZipWriter.build(listOf(ZipWriter.Entry(longName, byteArrayOf(1))))
        }
    }
}
