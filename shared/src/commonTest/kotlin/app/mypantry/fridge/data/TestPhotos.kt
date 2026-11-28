package app.mypantry.fridge.data

/** Tiny but well-formed JPEG / PNG / WebP files carrying identifiable metadata, for the EXIF tests. */
object TestPhotos {
    const val MAKE = "samsung"
    const val MODEL = "SM-S938B"
    const val DATE = "2026:11:27 10:15:30"
    const val GPS = "GPS 51.5007N 0.1246W"
    val secrets = listOf(MAKE, MODEL, DATE, GPS, "xmpmeta", "SEFT")

    /** JPEG scan data with a stuffed 0xFF00 and a restart marker, which must survive byte for byte. */
    val scan = bytes(0x12, 0x34, 0xFF, 0x00, 0x56, 0xFF, 0xD0, 0x78)

    fun ByteArray.hasAny(words: List<String> = secrets): Boolean =
        buildString { for (b in this@hasAny) append((b.toInt() and 0xFF).toChar()) }.let { s -> words.any { it in s } }

    /** Big-endian TIFF: Make, Model, (Orientation), DateTime. */
    fun tiff(orientation: Int? = 6): ByteArray {
        val entries = buildList<Pair<Int, Any>> {
            add(0x010F to MAKE); add(0x0110 to MODEL)
            if (orientation != null) add(0x0112 to orientation)
            add(0x0132 to "$DATE $GPS")
        }
        val head = Out(); val data = Out()
        val dataAt = 8 + 2 + entries.size * 12 + 4
        head.ascii("MM"); head.u16(42); head.u32(8); head.u16(entries.size)
        for ((tag, v) in entries) {
            head.u16(tag)
            if (v is String) {
                val b = (v + "\u0000").encodeToByteArray()
                head.u16(2); head.u32(b.size); head.u32(dataAt + data.size); data.all(b)
            } else {
                head.u16(3); head.u32(1); head.u16(v as Int); head.u16(0)
            }
        }
        head.u32(0)
        return head.bytes() + data.bytes()
    }

    fun jpeg(orientation: Int? = 6, trailer: Boolean = true): ByteArray = Out().apply {
        u8(0xFF, 0xD8)
        segment(0xE0, "JFIF\u0000".encodeToByteArray() + bytes(1, 1, 0, 0, 1, 0, 1, 0, 0))
        segment(0xE1, "Exif\u0000\u0000".encodeToByteArray() + tiff(orientation))
        segment(0xE1, "http://ns.adobe.com/xap/1.0/\u0000<x:xmpmeta>$GPS</x:xmpmeta>".encodeToByteArray())
        segment(0xFE, "Taken on $MODEL".encodeToByteArray())
        segment(0xE2, "ICC_PROFILE\u0000".encodeToByteArray() + bytes(1, 1, 0x42))
        segment(0xDB, ByteArray(65) { it.toByte() })
        segment(0xDA, bytes(1, 1, 0, 0, 0x3F, 0))
        all(scan)
        u8(0xFF, 0xD9)
        if (trailer) all("SEFT motion photo from $MODEL".encodeToByteArray())
    }.bytes()

    fun png(orientation: Int? = 6): ByteArray = Out().apply {
        u8(0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
        chunk("IHDR", bytes(0, 0, 0, 1, 0, 0, 0, 1, 8, 2, 0, 0, 0))
        chunk("eXIf", tiff(orientation))
        chunk("tEXt", "Author\u0000$MODEL".encodeToByteArray())
        chunk("tIME", bytes(7, 0xEA, 11, 27, 10, 15, 30))
        chunk("IDAT", bytes(1, 2, 3, 4))
        chunk("IEND", ByteArray(0))
        all("SEFT".encodeToByteArray())
    }.bytes()

    fun webp(orientation: Int? = 6): ByteArray {
        val body = Out().apply {
            riff("VP8X", bytes(0x0C or 0x10, 0, 0, 0, 0, 0, 0, 0, 0, 0))
            riff("VP8L", bytes(0x2F, 1, 2, 3, 4)) // odd size: padded
            riff("EXIF", tiff(orientation))
            riff("XMP ", "<x:xmpmeta>$GPS</x:xmpmeta>".encodeToByteArray())
        }.bytes()
        return Out().apply { ascii("RIFF"); le32(4 + body.size); ascii("WEBP"); all(body) }.bytes()
    }

    fun bytes(vararg v: Int) = ByteArray(v.size) { v[it].toByte() }

    class Out {
        private val b = mutableListOf<Byte>()
        val size get() = b.size
        fun u8(vararg v: Int) = v.forEach { b += it.toByte() }
        fun u16(v: Int) = u8(v shr 8 and 0xFF, v and 0xFF)
        fun u32(v: Int) { u16(v ushr 16); u16(v and 0xFFFF) }
        fun le32(v: Int) = u8(v and 0xFF, v shr 8 and 0xFF, v shr 16 and 0xFF, v ushr 24)
        fun ascii(s: String) = all(s.encodeToByteArray())
        fun all(x: ByteArray) { b += x.toList() }
        fun segment(marker: Int, body: ByteArray) { u8(0xFF, marker); u16(body.size + 2); all(body) }
        fun chunk(type: String, data: ByteArray) {
            val td = type.encodeToByteArray() + data
            u32(data.size); all(td); u32(PhotoMetadata.crc32(td))
        }
        fun riff(fourcc: String, data: ByteArray) { ascii(fourcc); le32(data.size); all(data); if (data.size % 2 == 1) u8(0) }
        fun bytes() = b.toByteArray()
    }
}
