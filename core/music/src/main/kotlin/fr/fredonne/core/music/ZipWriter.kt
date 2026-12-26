package fr.fredonne.core.music

/**
 * Écrivain d'archives ZIP (méthode STORED, CRC-32 IEEE 802.3) en Kotlin pur,
 * sans dépendance plateforme (`java.util.zip`), compatible Android et iOS.
 */
object ZipWriter {

    data class Entry(val name: String, val data: ByteArray)

    private val CRC_TABLE: IntArray = IntArray(256) { index ->
        var c = index
        repeat(8) {
            c = if ((c and 1) != 0) -0x12477ce0 xor (c ushr 1) else c ushr 1
        }
        c
    }

    fun crc32(bytes: ByteArray): Int {
        var crc = -1
        for (b in bytes) {
            val idx = (crc xor b.toInt()) and 0xFF
            crc = CRC_TABLE[idx] xor (crc ushr 8)
        }
        return crc.inv()
    }

    fun build(entries: List<Entry>): ByteArray {
        require(entries.size <= 0xFFFF) { "Archive ZIP classique limitée à 65 535 entrées" }
        val buffer = ByteBufferBuilder()
        val centralRecords = mutableListOf<CentralRecord>()

        for (entry in entries) {
            val nameBytes = entry.name.encodeToByteArray()
            require(nameBytes.size <= 0xFFFF) { "Nom d'entrée ZIP trop long" }
            val crc = crc32(entry.data)
            val size = entry.data.size
            val localOffset = buffer.size

            // Local file header (30 octets + nom)
            buffer.writeU32(0x04034b50)
            buffer.writeU16(20) // version needed (2.0)
            buffer.writeU16(0x0800) // drapeau UTF-8
            buffer.writeU16(0) // méthode STORED
            buffer.writeU16(0) // heure
            buffer.writeU16(0x5421) // date neutre
            buffer.writeU32(crc)
            buffer.writeU32(size)
            buffer.writeU32(size)
            buffer.writeU16(nameBytes.size)
            buffer.writeU16(0) // extra length
            buffer.writeBytes(nameBytes)
            buffer.writeBytes(entry.data)

            centralRecords += CentralRecord(nameBytes, crc, size, localOffset)
        }

        val centralStart = buffer.size
        for (rec in centralRecords) {
            // Central directory file header (46 octets + nom)
            buffer.writeU32(0x02014b50)
            buffer.writeU16(20) // version made by
            buffer.writeU16(20) // version needed
            buffer.writeU16(0x0800) // drapeau UTF-8
            buffer.writeU16(0) // méthode STORED
            buffer.writeU16(0)
            buffer.writeU16(0x5421)
            buffer.writeU32(rec.crc)
            buffer.writeU32(rec.size)
            buffer.writeU32(rec.size)
            buffer.writeU16(rec.nameBytes.size)
            buffer.writeU16(0) // extra
            buffer.writeU16(0) // comment
            buffer.writeU16(0) // disk number
            buffer.writeU16(0) // internal attrs
            buffer.writeU32(0) // external attrs
            buffer.writeU32(rec.localOffset)
            buffer.writeBytes(rec.nameBytes)
        }
        val centralSize = buffer.size - centralStart

        // End of central directory record (22 octets)
        buffer.writeU32(0x06054b50)
        buffer.writeU16(0)
        buffer.writeU16(0)
        buffer.writeU16(centralRecords.size)
        buffer.writeU16(centralRecords.size)
        buffer.writeU32(centralSize)
        buffer.writeU32(centralStart)
        buffer.writeU16(0)

        return buffer.toByteArray()
    }

    private class CentralRecord(
        val nameBytes: ByteArray,
        val crc: Int,
        val size: Int,
        val localOffset: Int,
    )

    private class ByteBufferBuilder {
        private var data = ByteArray(1024)
        var size: Int = 0
            private set

        private fun ensure(extra: Int) {
            if (size + extra <= data.size) return
            var next = data.size * 2
            while (next < size + extra) next *= 2
            data = data.copyOf(next)
        }

        fun writeU16(v: Int) {
            ensure(2)
            data[size++] = (v and 0xFF).toByte()
            data[size++] = ((v ushr 8) and 0xFF).toByte()
        }

        fun writeU32(v: Int) {
            ensure(4)
            data[size++] = (v and 0xFF).toByte()
            data[size++] = ((v ushr 8) and 0xFF).toByte()
            data[size++] = ((v ushr 16) and 0xFF).toByte()
            data[size++] = ((v ushr 24) and 0xFF).toByte()
        }

        fun writeBytes(bytes: ByteArray) {
            ensure(bytes.size)
            bytes.copyInto(data, destinationOffset = size)
            size += bytes.size
        }

        fun toByteArray(): ByteArray = data.copyOf(size)
    }
}
