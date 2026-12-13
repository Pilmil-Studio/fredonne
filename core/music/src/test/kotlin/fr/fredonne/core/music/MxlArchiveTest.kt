package fr.fredonne.core.music

import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalEncodingApi::class)
class MxlArchiveTest {

    // Archives fabriquées avec Python (zipfile) : container.xml + score.xml de 2 mesures (7 notes).
    private val stored = Base64.decode(
            "UEsDBBQAAAAAACCjjV2DNJHDqwAAAKsAAAAWAAAATUVUQS1JTkYvY29udGFpbmVyLnhtbDw/eG1sIHZlcnNpb249IjEuMCIgZW5j" +
            "b2Rpbmc9IlVURi04Ij8+Cjxjb250YWluZXI+PHJvb3RmaWxlcz48cm9vdGZpbGUgZnVsbC1wYXRoPSJzY29yZS54bWwiIG1lZGlh" +
            "LXR5cGU9ImFwcGxpY2F0aW9uL3ZuZC5yZWNvcmRhcmUubXVzaWN4bWwreG1sIi8+PC9yb290ZmlsZXM+PC9jb250YWluZXI+ClBL" +
            "AwQUAAAAAAAgo41dDdbTXXQEAAB0BAAACQAAAHNjb3JlLnhtbDw/eG1sIHZlcnNpb249IjEuMCIgZW5jb2Rpbmc9IlVURi04Ij8+" +
            "CjxzY29yZS1wYXJ0d2lzZSB2ZXJzaW9uPSI0LjAiPjxwYXJ0LWxpc3Q+PHNjb3JlLXBhcnQgaWQ9IlAxIj48cGFydC1uYW1lPk1l" +
            "bG9kaWU8L3BhcnQtbmFtZT48L3Njb3JlLXBhcnQ+PC9wYXJ0LWxpc3Q+PHBhcnQgaWQ9IlAxIj48bWVhc3VyZSBudW1iZXI9IjEi" +
            "PjxhdHRyaWJ1dGVzPjxkaXZpc2lvbnM+MTwvZGl2aXNpb25zPjxrZXk+PGZpZnRocz4wPC9maWZ0aHM+PC9rZXk+PHRpbWU+PGJl" +
            "YXRzPjQ8L2JlYXRzPjxiZWF0LXR5cGU+NDwvYmVhdC10eXBlPjwvdGltZT48Y2xlZj48c2lnbj5HPC9zaWduPjxsaW5lPjI8L2xp" +
            "bmU+PC9jbGVmPjwvYXR0cmlidXRlcz48bm90ZT48cGl0Y2g+PHN0ZXA+Qzwvc3RlcD48b2N0YXZlPjQ8L29jdGF2ZT48L3BpdGNo" +
            "PjxkdXJhdGlvbj4xPC9kdXJhdGlvbj48dHlwZT5xdWFydGVyPC90eXBlPjwvbm90ZT48bm90ZT48cGl0Y2g+PHN0ZXA+RDwvc3Rl" +
            "cD48b2N0YXZlPjQ8L29jdGF2ZT48L3BpdGNoPjxkdXJhdGlvbj4xPC9kdXJhdGlvbj48dHlwZT5xdWFydGVyPC90eXBlPjwvbm90" +
            "ZT48bm90ZT48cGl0Y2g+PHN0ZXA+RTwvc3RlcD48b2N0YXZlPjQ8L29jdGF2ZT48L3BpdGNoPjxkdXJhdGlvbj4xPC9kdXJhdGlv" +
            "bj48dHlwZT5xdWFydGVyPC90eXBlPjwvbm90ZT48bm90ZT48cGl0Y2g+PHN0ZXA+Rjwvc3RlcD48b2N0YXZlPjQ8L29jdGF2ZT48" +
            "L3BpdGNoPjxkdXJhdGlvbj4xPC9kdXJhdGlvbj48dHlwZT5xdWFydGVyPC90eXBlPjwvbm90ZT48L21lYXN1cmU+PG1lYXN1cmUg" +
            "bnVtYmVyPSIyIj48bm90ZT48cGl0Y2g+PHN0ZXA+Rzwvc3RlcD48b2N0YXZlPjQ8L29jdGF2ZT48L3BpdGNoPjxkdXJhdGlvbj4x" +
            "PC9kdXJhdGlvbj48dHlwZT5xdWFydGVyPC90eXBlPjwvbm90ZT48bm90ZT48cGl0Y2g+PHN0ZXA+QTwvc3RlcD48b2N0YXZlPjQ8" +
            "L29jdGF2ZT48L3BpdGNoPjxkdXJhdGlvbj4xPC9kdXJhdGlvbj48dHlwZT5xdWFydGVyPC90eXBlPjwvbm90ZT48bm90ZT48cGl0" +
            "Y2g+PHN0ZXA+Qjwvc3RlcD48b2N0YXZlPjQ8L29jdGF2ZT48L3BpdGNoPjxkdXJhdGlvbj4xPC9kdXJhdGlvbj48dHlwZT5xdWFy" +
            "dGVyPC90eXBlPjwvbm90ZT48L21lYXN1cmU+PC9wYXJ0Pjwvc2NvcmUtcGFydHdpc2U+ClBLAQIUAxQAAAAAACCjjV2DNJHDqwAA" +
            "AKsAAAAWAAAAAAAAAAAAAACAAQAAAABNRVRBLUlORi9jb250YWluZXIueG1sUEsBAhQDFAAAAAAAIKONXQ3W0110BAAAdAQAAAkA" +
            "AAAAAAAAAAAAAIAB3wAAAHNjb3JlLnhtbFBLBQYAAAAAAgACAHsAAAB6BQAAAAA=",
    )

    // Même contenu en DEFLATE (bloc Huffman dynamique).
    private val deflated = Base64.decode(
            "UEsDBBQAAAAIACCjjV2DNJHDggAAAKsAAAAWAAAATUVUQS1JTkYvY29udGFpbmVyLnhtbE2NOw7CMBAF+5zC2hbZho7CTjpOAAdY" +
            "2RtYyT/ZTgS3x1She8W8GbO8YxA71cY5WbioMwhKLntOTwuP+01eYZkn43LqyInqbGrOfeVA7Zhi3UKQBfvLQnO5khpWEJE8o+yf" +
            "QhawlMAO+8joPXlVaXAeBxq3xm7wp99Hz0b/BfTRnb5QSwMEFAAAAAgAIKONXQ3W010uAQAAdAQAAAkAAABzY29yZS54bWy9VE1z" +
            "gkAMvfsrGO501fHQQ4xjP/TUmR7aH7BC0J3CQneDrf++gcVBx17llOTl471kFmD1WxbRkZw3lV3Gs4dpHJFNq8zY/TL+/Ngkj/EK" +
            "J+DTylFSa8c/xtPQsJAGhBZPCuMZLwojky3j99k5bXVJ+EaFjCZQAwRqaME+EUZdDylJ+8ZRZJtyR06kCqaZndk1TB4hM0fTavI4" +
            "AzUE8EUnhNzkfPA4BdV7oDqcTatgR5o9LkAFp4sTPtV0xkIAKpSnBeWyqNlb3Ir61kJhLOEcVGdBhRJ1qc9WLJnacHqQZqYan6W5" +
            "tVClrI8dWe/JGUJd1jjNske309mHTs13I+chJ6KCtjD/luVlFJbXUVg2d2BR/cO6fWHz+D8N21E2XY/C8nTXe6r+k77+d+DkD1BL" +
            "AQIUAxQAAAAIACCjjV2DNJHDggAAAKsAAAAWAAAAAAAAAAAAAACAAQAAAABNRVRBLUlORi9jb250YWluZXIueG1sUEsBAhQDFAAA" +
            "AAgAIKONXQ3W010uAQAAdAQAAAkAAAAAAAAAAAAAAIABtgAAAHNjb3JlLnhtbFBLBQYAAAAAAgACAHsAAAALAgAAAAA=",
    )

    // Sans container.xml : seul chant.musicxml, compressé.
    private val withoutContainer = Base64.decode(
            "UEsDBBQAAAAIACCjjV0N1tNdLgEAAHQEAAAOAAAAY2hhbnQubXVzaWN4bWy9VE1zgkAMvfsrGO501fHQQ4xjP/TUmR7aH7BC0J3C" +
            "QneDrf++gcVBx17llOTl471kFmD1WxbRkZw3lV3Gs4dpHJFNq8zY/TL+/Ngkj/EKJ+DTylFSa8c/xtPQsJAGhBZPCuMZLwojky3j" +
            "99k5bXVJ+EaFjCZQAwRqaME+EUZdDylJ+8ZRZJtyR06kCqaZndk1TB4hM0fTavI4AzUE8EUnhNzkfPA4BdV7oDqcTatgR5o9LkAF" +
            "p4sTPtV0xkIAKpSnBeWyqNlb3Ir61kJhLOEcVGdBhRJ1qc9WLJnacHqQZqYan6W5tVClrI8dWe/JGUJd1jjNske309mHTs13I+ch" +
            "J6KCtjD/luVlFJbXUVg2d2BR/cO6fWHz+D8N21E2XY/C8nTXe6r+k77+d+DkD1BLAQIUAxQAAAAIACCjjV0N1tNdLgEAAHQEAAAO" +
            "AAAAAAAAAAAAAACAAQAAAABjaGFudC5tdXNpY3htbFBLBQYAAAAAAQABADwAAABaAQAAAAA=",
    )

    @Test
    fun extraitUneArchiveStockee() {
        val xml = MxlArchive.extractScoreXml(stored)
        assertTrue(xml.contains("<score-partwise"))
        assertTrue(xml.contains("<part-name>Melodie</part-name>"))
    }

    @Test
    fun extraitUneArchiveDeflateEtDonneLeMemeTexte() {
        assertEquals(MxlArchive.extractScoreXml(stored), MxlArchive.extractScoreXml(deflated))
    }

    @Test
    fun retombeSurLePremierMusicXmlSansContainer() {
        val xml = MxlArchive.extractScoreXml(withoutContainer)
        assertEquals(MxlArchive.extractScoreXml(stored), xml)
    }

    @Test
    fun refuseUneArchiveSansPartition() {
        // Archive vide : seule la fin de répertoire central.
        val empty = ByteArray(22).also {
            it[0] = 0x50; it[1] = 0x4B; it[2] = 0x05; it[3] = 0x06
        }
        assertFailsWith<IllegalArgumentException> { MxlArchive.extractScoreXml(empty) }
    }

    @Test
    fun refuseUneArchiveTronquee() {
        assertFailsWith<IllegalArgumentException> {
            MxlArchive.extractScoreXml(deflated.copyOf(deflated.size / 2))
        }
        assertFailsWith<IllegalArgumentException> { MxlArchive.extractScoreXml(ByteArray(10)) }
    }

    @Test
    fun refuseUneMethodeInconnue() {
        val bad = deflated.copyOf()
        // Méthode de la première entrée du répertoire central (décalage 10 après la signature PK\u0001\u0002).
        val central = (0 until bad.size - 4).first {
            bad[it] == 0x50.toByte() && bad[it + 1] == 0x4B.toByte() &&
                bad[it + 2] == 0x01.toByte() && bad[it + 3] == 0x02.toByte()
        }
        bad[central + 10] = 99
        assertFailsWith<IllegalArgumentException> { MxlArchive.extractScoreXml(bad) }
    }

    @Test
    fun reconnaitLaSignatureZip() {
        assertTrue(MxlArchive.isZip(stored))
        assertFalse(MxlArchive.isZip("<?xml".encodeToByteArray()))
        assertFalse(MxlArchive.isZip(ByteArray(2)))
    }

    @Test
    fun alleRetourAvecMusicXmlCodec() {
        val (melody, _) = MusicXmlCodec.import(MxlArchive.extractScoreXml(deflated))
        assertEquals(2, melody.measures.size)
    }
}
