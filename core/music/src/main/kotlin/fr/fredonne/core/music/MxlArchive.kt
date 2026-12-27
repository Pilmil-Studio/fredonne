package fr.fredonne.core.music

/**
 * Lecture d'une archive MusicXML compressée (`.mxl`) : un ZIP contenant `META-INF/container.xml`,
 * qui désigne le fichier de partition. Lecteur ZIP et DEFLATE (RFC 1951) en Kotlin pur,
 * sans dépendance de plateforme.
 */
object MxlArchive {
    private const val MAX_UNCOMPRESSED_BYTES = 20 * 1024 * 1024

    private class Entry(
        val name: String,
        val method: Int,
        val compressedSize: Int,
        val size: Int,
        val localOffset: Int,
    )

    /** Vrai si les octets commencent par la signature d'un en-tête local ZIP (`PK\u0003\u0004`). */
    fun isZip(bytes: ByteArray): Boolean =
        bytes.size >= 4 &&
            bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte() &&
            bytes[2] == 0x03.toByte() && bytes[3] == 0x04.toByte()

    /** Empaquette un texte MusicXML dans une archive `.mxl` conforme (`META-INF/container.xml` + `score.xml`). */
    fun packMusicXml(xml: String, entryName: String = "score.xml"): ByteArray {
        val safeName = entryName.trim().ifEmpty { "score.xml" }
        val container = """
            <?xml version="1.0" encoding="UTF-8"?>
            <container>
              <rootfiles>
                <rootfile full-path="$safeName"/>
              </rootfiles>
            </container>
        """.trimIndent()
        return ZipWriter.build(
            listOf(
                ZipWriter.Entry("META-INF/container.xml", container.encodeToByteArray()),
                ZipWriter.Entry(safeName, xml.encodeToByteArray()),
            ),
        )
    }

    /** Renvoie le texte XML de la partition principale de l'archive. */
    fun extractScoreXml(bytes: ByteArray): String {
        val entries = readEntries(bytes)
        val container = entries.firstOrNull { it.name.equals("META-INF/container.xml", ignoreCase = true) }
        val fromContainer = container?.let { entry ->
            val xml = decodeText(read(bytes, entry))
            Regex("""<rootfile\b[^>]*?\bfull-path\s*=\s*["']([^"']+)["']""").find(xml)
                ?.groupValues?.get(1)
                ?.let { path -> entries.firstOrNull { it.name == path } }
        }
        val target = fromContainer ?: entries.firstOrNull {
            !it.name.startsWith("META-INF/", ignoreCase = true) &&
                (it.name.endsWith(".musicxml", ignoreCase = true) || it.name.endsWith(".xml", ignoreCase = true))
        } ?: throw IllegalArgumentException("Archive .mxl sans partition MusicXML.")
        return decodeText(read(bytes, target))
    }

    private fun u16(b: ByteArray, o: Int): Int {
        if (o < 0 || o + 2 > b.size) throw IllegalArgumentException("Archive ZIP tronquée.")
        return (b[o].toInt() and 0xFF) or ((b[o + 1].toInt() and 0xFF) shl 8)
    }

    private fun u32(b: ByteArray, o: Int): Long = u16(b, o).toLong() or (u16(b, o + 2).toLong() shl 16)

    private fun readEntries(b: ByteArray): List<Entry> {
        var eocd = -1
        var i = b.size - 22
        val lowest = maxOf(0, b.size - 22 - 0xFFFF)
        while (i >= lowest) {
            if (u32(b, i) == 0x06054b50L) {
                eocd = i
                break
            }
            i--
        }
        if (eocd < 0) throw IllegalArgumentException("Archive ZIP invalide ou tronquée.")
        val count = u16(b, eocd + 10)
        val dirOffset = u32(b, eocd + 16)
        if (count == 0xFFFF || dirOffset == 0xFFFFFFFFL) {
            throw IllegalArgumentException("Archive ZIP64 non prise en charge.")
        }
        if (dirOffset >= b.size) throw IllegalArgumentException("Archive ZIP invalide ou tronquée.")
        var p = dirOffset.toInt()
        val entries = ArrayList<Entry>(count)
        repeat(count) {
            if (u32(b, p) != 0x02014b50L) throw IllegalArgumentException("Répertoire central ZIP invalide.")
            val flags = u16(b, p + 8)
            val method = u16(b, p + 10)
            val compressed = u32(b, p + 20)
            val size = u32(b, p + 24)
            val nameLen = u16(b, p + 28)
            val extraLen = u16(b, p + 30)
            val commentLen = u16(b, p + 32)
            val offset = u32(b, p + 42)
            if (flags and 1 != 0) throw IllegalArgumentException("Archive chiffrée non prise en charge.")
            if (compressed == 0xFFFFFFFFL || size == 0xFFFFFFFFL || offset == 0xFFFFFFFFL) {
                throw IllegalArgumentException("Archive ZIP64 non prise en charge.")
            }
            if (p + 46 + nameLen > b.size) throw IllegalArgumentException("Archive ZIP tronquée.")
            val name = b.decodeToString(p + 46, p + 46 + nameLen)
            if (!name.endsWith("/")) {
                if (method != 0 && method != 8) {
                    throw IllegalArgumentException("Méthode de compression ZIP non prise en charge ($method).")
                }
                if (size > MAX_UNCOMPRESSED_BYTES) {
                    throw IllegalArgumentException("Archive trop volumineuse une fois décompressée (maximum 20 Mo).")
                }
                if (compressed > b.size) throw IllegalArgumentException("Tailles incohérentes dans l'archive ZIP.")
                entries += Entry(name, method, compressed.toInt(), size.toInt(), offset.toInt())
            }
            p += 46 + nameLen + extraLen + commentLen
        }
        return entries
    }

    private fun read(b: ByteArray, e: Entry): ByteArray {
        val h = e.localOffset
        if (u32(b, h) != 0x04034b50L) throw IllegalArgumentException("En-tête local ZIP invalide.")
        val start = h + 30 + u16(b, h + 26) + u16(b, h + 28)
        val end = start.toLong() + e.compressedSize
        if (end > b.size) throw IllegalArgumentException("Archive ZIP tronquée.")
        val data = if (e.method == 0) {
            if (e.compressedSize != e.size) throw IllegalArgumentException("Tailles incohérentes dans l'archive ZIP.")
            b.copyOfRange(start, end.toInt())
        } else {
            Inflater(b, start, end.toInt(), e.size).run()
        }
        if (data.size != e.size) throw IllegalArgumentException("Tailles incohérentes dans l'archive ZIP.")
        return data
    }

    /** Décode en UTF-8 (BOM toléré) ou en UTF-16 si un BOM ou la déclaration XML l'indique. */
    private fun decodeText(d: ByteArray): String {
        fun b(i: Int) = d[i].toInt() and 0xFF
        if (d.size >= 2 && b(0) == 0xFE && b(1) == 0xFF) return utf16(d, 2, bigEndian = true)
        if (d.size >= 2 && b(0) == 0xFF && b(1) == 0xFE) return utf16(d, 2, bigEndian = false)
        val skip = if (d.size >= 3 && b(0) == 0xEF && b(1) == 0xBB && b(2) == 0xBF) 3 else 0
        return d.decodeToString(skip, d.size)
    }

    private fun utf16(d: ByteArray, from: Int, bigEndian: Boolean): String {
        val sb = StringBuilder((d.size - from) / 2)
        var i = from
        while (i + 1 < d.size) {
            val hi = d[if (bigEndian) i else i + 1].toInt() and 0xFF
            val lo = d[if (bigEndian) i + 1 else i].toInt() and 0xFF
            sb.append(((hi shl 8) or lo).toChar())
            i += 2
        }
        return sb.toString()
    }

    private class Huffman(lengths: IntArray) {
        val count = IntArray(16)
        val symbol = IntArray(lengths.size)

        init {
            for (l in lengths) count[l]++
            val offs = IntArray(16)
            for (l in 1 until 15) offs[l + 1] = offs[l] + count[l]
            for (s in lengths.indices) if (lengths[s] != 0) symbol[offs[lengths[s]]++] = s
        }
    }

    private class Inflater(
        private val src: ByteArray,
        private var pos: Int,
        private val end: Int,
        private val expected: Int,
    ) {
        private var bitBuf = 0
        private var bitCnt = 0
        private val out = ByteArray(expected.coerceAtLeast(16))
        private var outLen = 0

        fun run(): ByteArray {
            do {
                val last = bits(1)
                when (bits(2)) {
                    0 -> stored()
                    1 -> codes(FIXED_LIT, FIXED_DIST)
                    2 -> dynamicCodes()
                    else -> throw IllegalArgumentException("Données DEFLATE invalides.")
                }
            } while (last == 0)
            return out.copyOf(outLen)
        }

        private fun bits(n: Int): Int {
            while (bitCnt < n) {
                if (pos >= end) throw IllegalArgumentException("Archive ZIP tronquée.")
                bitBuf = bitBuf or ((src[pos++].toInt() and 0xFF) shl bitCnt)
                bitCnt += 8
            }
            val v = bitBuf and ((1 shl n) - 1)
            bitBuf = bitBuf ushr n
            bitCnt -= n
            return v
        }

        private fun put(v: Int) {
            if (outLen >= expected) throw IllegalArgumentException("Tailles incohérentes dans l'archive ZIP.")
            out[outLen++] = v.toByte()
        }

        private fun stored() {
            bitBuf = 0
            bitCnt = 0
            if (pos + 4 > end) throw IllegalArgumentException("Archive ZIP tronquée.")
            val len = u16(src, pos)
            val nlen = u16(src, pos + 2)
            if (len != nlen.inv() and 0xFFFF) throw IllegalArgumentException("Données DEFLATE invalides.")
            pos += 4
            if (pos + len > end) throw IllegalArgumentException("Archive ZIP tronquée.")
            repeat(len) { put(src[pos++].toInt()) }
        }

        private fun decode(h: Huffman): Int {
            var code = 0
            var first = 0
            var index = 0
            for (len in 1..15) {
                code = code or bits(1)
                val c = h.count[len]
                if (code - c < first) return h.symbol[index + (code - first)]
                index += c
                first = (first + c) shl 1
                code = code shl 1
            }
            throw IllegalArgumentException("Données DEFLATE invalides.")
        }

        private fun codes(lit: Huffman, dist: Huffman) {
            while (true) {
                val sym = decode(lit)
                if (sym < 256) {
                    put(sym)
                } else if (sym == 256) {
                    return
                } else {
                    val s = sym - 257
                    if (s >= 29) throw IllegalArgumentException("Données DEFLATE invalides.")
                    val len = LEN_BASE[s] + bits(LEN_EXTRA[s])
                    val d = decode(dist)
                    if (d >= 30) throw IllegalArgumentException("Données DEFLATE invalides.")
                    val distance = DIST_BASE[d] + bits(DIST_EXTRA[d])
                    if (distance > outLen) throw IllegalArgumentException("Données DEFLATE invalides.")
                    repeat(len) { put(out[outLen - distance].toInt()) }
                }
            }
        }

        private fun dynamicCodes() {
            val nlen = bits(5) + 257
            val ndist = bits(5) + 1
            val ncode = bits(4) + 4
            if (nlen > 286 || ndist > 30) throw IllegalArgumentException("Données DEFLATE invalides.")
            val lengths = IntArray(320)
            for (i in 0 until ncode) lengths[CL_ORDER[i]] = bits(3)
            val cl = Huffman(lengths.copyOf(19))
            lengths.fill(0)
            var i = 0
            while (i < nlen + ndist) {
                val sym = decode(cl)
                if (sym < 16) {
                    lengths[i++] = sym
                } else {
                    val prev: Int
                    val rep: Int
                    when (sym) {
                        16 -> {
                            if (i == 0) throw IllegalArgumentException("Données DEFLATE invalides.")
                            prev = lengths[i - 1]
                            rep = 3 + bits(2)
                        }
                        17 -> { prev = 0; rep = 3 + bits(3) }
                        else -> { prev = 0; rep = 11 + bits(7) }
                    }
                    if (i + rep > nlen + ndist) throw IllegalArgumentException("Données DEFLATE invalides.")
                    repeat(rep) { lengths[i++] = prev }
                }
            }
            codes(Huffman(lengths.copyOfRange(0, nlen)), Huffman(lengths.copyOfRange(nlen, nlen + ndist)))
        }

        private companion object {
            val LEN_BASE = intArrayOf(3, 4, 5, 6, 7, 8, 9, 10, 11, 13, 15, 17, 19, 23, 27, 31, 35, 43, 51, 59, 67, 83, 99, 115, 131, 163, 195, 227, 258)
            val LEN_EXTRA = intArrayOf(0, 0, 0, 0, 0, 0, 0, 0, 1, 1, 1, 1, 2, 2, 2, 2, 3, 3, 3, 3, 4, 4, 4, 4, 5, 5, 5, 5, 0)
            val DIST_BASE = intArrayOf(1, 2, 3, 4, 5, 7, 9, 13, 17, 25, 33, 49, 65, 97, 129, 193, 257, 385, 513, 769, 1025, 1537, 2049, 3073, 4097, 6145, 8193, 12289, 16385, 24577)
            val DIST_EXTRA = intArrayOf(0, 0, 0, 0, 1, 1, 2, 2, 3, 3, 4, 4, 5, 5, 6, 6, 7, 7, 8, 8, 9, 9, 10, 10, 11, 11, 12, 12, 13, 13)
            val CL_ORDER = intArrayOf(16, 17, 18, 0, 8, 7, 9, 6, 10, 5, 11, 4, 12, 3, 13, 2, 14, 1, 15)
            val FIXED_LIT = Huffman(IntArray(288) { if (it < 144) 8 else if (it < 256) 9 else if (it < 280) 7 else 8 })
            val FIXED_DIST = Huffman(IntArray(30) { 5 })
        }
    }
}
