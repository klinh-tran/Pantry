package app.mypantry.fridge.data

/**
 * Removes photo metadata (EXIF: GPS, maker, model, dates, thumbnails; XMP; IPTC; comments; text
 * chunks) from JPEG, PNG and WebP, keeping only the orientation tag so photos still show the right
 * way up. Pixel data is copied untouched (no re-encoding). Pure Kotlin, so every platform shares it.
 */
object PhotoMetadata {
    enum class Kind { Jpeg, Png, Webp }

    fun kind(b: ByteArray): Kind? = when {
        b.size >= 3 && b.u(0) == 0xFF && b.u(1) == 0xD8 && b.u(2) == 0xFF -> Kind.Jpeg
        b.size >= 8 && PNG_SIGNATURE.indices.all { b.u(it) == PNG_SIGNATURE[it] } -> Kind.Png
        b.size >= 12 && b.ascii(0, 4) == "RIFF" && b.ascii(8, 4) == "WEBP" -> Kind.Webp
        else -> null
    }

    /**
     * A clean copy. Bytes that aren't JPEG, PNG or WebP come back unchanged (callers that can
     * re-encode other formats check [kind] first). Null when the file claims to be one of these
     * but can't be read safely, so it is never kept with its metadata by mistake.
     */
    fun clean(bytes: ByteArray): ByteArray? = try {
        when (kind(bytes)) {
            Kind.Jpeg -> cleanJpeg(bytes)
            Kind.Png -> cleanPng(bytes)
            Kind.Webp -> cleanWebp(bytes)
            null -> bytes
        }
    } catch (e: IndexOutOfBoundsException) {
        null
    } catch (e: IllegalArgumentException) {
        null
    }

    /** Orientation 1–8 from an EXIF block (TIFF data, optionally after "Exif\0\0"), or null. */
    fun orientation(exif: ByteArray): Int? = try {
        orientationOrThrow(exif)
    } catch (e: IndexOutOfBoundsException) {
        null
    }

    private fun orientationOrThrow(exif: ByteArray): Int? {
        val t = if (exif.size >= 6 && exif.ascii(0, 4) == "Exif" && exif.u(4) == 0 && exif.u(5) == 0) 6 else 0
        val little = when (exif.ascii(t, 2)) { "II" -> true; "MM" -> false; else -> return null }
        fun u16(at: Int) = if (little) exif.u(t + at) or (exif.u(t + at + 1) shl 8) else (exif.u(t + at) shl 8) or exif.u(t + at + 1)
        fun u32(at: Int) = if (little) u16(at) or (u16(at + 2) shl 16) else (u16(at) shl 16) or u16(at + 2)
        if (u16(2) != 42) return null
        val ifd = u32(4)
        if (ifd < 8) return null
        val count = u16(ifd)
        return (0 until minOf(count, 512)).firstNotNullOfOrNull { i ->
            val e = ifd + 2 + i * 12
            if (u16(e) == 0x0112 && u16(e + 2) == 3) u16(e + 8).takeIf { it in 1..8 } else null
        }
    }

    /** The smallest valid EXIF block: big-endian TIFF with one entry, Orientation. */
    fun orientationOnlyTiff(o: Int): ByteArray = byteArrayOf(
        'M'.b, 'M'.b, 0, 42, 0, 0, 0, 8, // header, IFD0 at 8
        0, 1, // one entry
        0x01, 0x12, 0, 3, 0, 0, 0, 1, 0, o.toByte(), 0, 0, // Orientation, SHORT, 1, value
        0, 0, 0, 0, // no next IFD
    )

    // ---------- JPEG ----------

    private fun cleanJpeg(b: ByteArray): ByteArray {
        val out = Bytes(b.size)
        out.add(0xFF); out.add(0xD8)
        var i = 2
        while (true) {
            require(i < b.size && b.u(i) == 0xFF) { "marker expected" }
            while (i < b.size && b.u(i) == 0xFF) i++ // fill bytes
            require(i < b.size)
            val m = b.u(i++)
            when {
                m == 0xD9 -> { out.add(0xFF); out.add(0xD9); return out.toByteArray() } // end: anything after it (trailers) is dropped
                m == 0x01 || m in 0xD0..0xD7 -> { out.add(0xFF); out.add(m) }
                else -> {
                    val len = (b.u(i) shl 8) or b.u(i + 1)
                    require(len >= 2 && i + len <= b.size) { "bad segment" }
                    val body = b.copyOfRange(i + 2, i + len)
                    when {
                        m == 0xE1 && body.size >= 6 && body.ascii(0, 4) == "Exif" -> orientation(body)?.takeIf { it != 1 }?.let { o ->
                            val exif = "Exif".encodeToByteArray() + byteArrayOf(0, 0) + orientationOnlyTiff(o)
                            out.add(0xFF); out.add(0xE1); out.add16(exif.size + 2); out.addAll(exif)
                        }
                        m == 0xE2 && body.size >= 12 && body.ascii(0, 12) == "ICC_PROFILE\u0000" -> out.segment(m, b, i, len) // colours
                        m == 0xE0 || m == 0xEE -> out.segment(m, b, i, len) // JFIF, Adobe colour transform
                        m in 0xE1..0xEF || m == 0xFE -> Unit // other APPn (XMP, IPTC, MPF, maker data) and comments
                        else -> out.segment(m, b, i, len)
                    }
                    i += len
                    if (m == 0xDA) {
                        i = copyScan(b, i, out) // compressed image data up to the next marker
                        if (i < 0) return out.toByteArray() // truncated file, closed by copyScan
                    }
                }
            }
        }
    }

    /**
     * Copies entropy-coded data until a real marker (not a stuffed 00, restart or fill byte) and
     * returns its index; -1 when the file ends first (then the image data is kept and closed with EOI).
     */
    private fun copyScan(b: ByteArray, from: Int, out: Bytes): Int {
        var i = from
        while (i < b.size) {
            if (b.u(i) == 0xFF && i + 1 < b.size) {
                val n = b.u(i + 1)
                if (n != 0x00 && n !in 0xD0..0xD7 && n != 0xFF) { out.addAll(b, from, i); return i }
            }
            i++
        }
        out.addAll(b, from, b.size); out.add(0xFF); out.add(0xD9)
        return -1
    }

    // ---------- PNG ----------

    private val PNG_SIGNATURE = intArrayOf(0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
    private val PNG_DROP = setOf("eXIf", "tEXt", "zTXt", "iTXt", "tIME")

    private fun cleanPng(b: ByteArray): ByteArray {
        val out = Bytes(b.size)
        out.addAll(b, 0, 8)
        var i = 8
        while (true) {
            val len = b.be32(i)
            require(len in 0..(b.size - i - 12)) { "bad chunk" }
            val type = b.ascii(i + 4, 4)
            val end = i + 12 + len
            if (type == "eXIf") {
                orientation(b.copyOfRange(i + 8, i + 8 + len))?.takeIf { it != 1 }?.let { o ->
                    val data = orientationOnlyTiff(o)
                    val typeAndData = "eXIf".encodeToByteArray() + data
                    out.add32(data.size); out.addAll(typeAndData); out.add32(crc32(typeAndData))
                }
            } else if (type !in PNG_DROP) {
                out.addAll(b, i, end)
            }
            i = end
            if (type == "IEND") return out.toByteArray() // anything after the end is dropped
        }
    }

    private val crcTable = IntArray(256) { n ->
        var c = n
        repeat(8) { c = if (c and 1 != 0) (c ushr 1) xor 0xEDB88320.toInt() else c ushr 1 }
        c
    }

    internal fun crc32(data: ByteArray): Int {
        var c = -1
        for (x in data) c = crcTable[(c xor x.toInt()) and 0xFF] xor (c ushr 8)
        return c.inv()
    }

    // ---------- WebP ----------

    private fun cleanWebp(b: ByteArray): ByteArray {
        val riffEnd = 8L + b.le32(4).toLong().and(0xFFFFFFFFL)
        require(riffEnd <= b.size) { "short file" }
        val chunks = mutableListOf<ByteArray>()
        var orientationKept: Int? = null
        var i = 12
        while (i + 8 <= riffEnd) {
            val fourcc = b.ascii(i, 4)
            val size = b.le32(i + 4).toLong().and(0xFFFFFFFFL)
            val end = i + 8 + size + (size and 1)
            require(i + 8 + size <= riffEnd) { "bad chunk" }
            when (fourcc) {
                "XMP " -> Unit
                "EXIF" -> orientation(b.copyOfRange(i + 8, i + 8 + size.toInt()))?.takeIf { it != 1 }?.let { orientationKept = it }
                else -> chunks += b.copyOfRange(i, minOf(end, riffEnd).toInt())
            }
            i = end.toInt()
        }
        orientationKept?.let { o ->
            val data = orientationOnlyTiff(o)
            chunks += Bytes(8 + data.size).apply { addAll("EXIF".encodeToByteArray()); addLe32(data.size); addAll(data) }.toByteArray()
        }
        // VP8X flags: XMP (0x04) never, EXIF (0x08) only if the orientation was kept.
        chunks.firstOrNull { it.ascii(0, 4) == "VP8X" && it.size >= 9 }?.let { c ->
            val flags = (c.u(8) and 0x04.inv() and 0x08.inv()) or (if (orientationKept != null) 0x08 else 0)
            c[8] = flags.toByte()
        }
        val body = chunks.fold(ByteArray(0)) { acc, c -> acc + c }
        return Bytes(12 + body.size).apply {
            addAll("RIFF".encodeToByteArray()); addLe32(4 + body.size); addAll("WEBP".encodeToByteArray()); addAll(body)
        }.toByteArray()
    }

    // ---------- Helpers ----------

    private val Char.b get() = code.toByte()
    private fun ByteArray.u(i: Int) = this[i].toInt() and 0xFF
    private fun ByteArray.ascii(at: Int, n: Int): String {
        if (at + n > size) throw IndexOutOfBoundsException()
        return buildString { for (k in at until at + n) append(this@ascii[k].toInt().and(0xFF).toChar()) }
    }
    private fun ByteArray.be32(i: Int) = (u(i) shl 24) or (u(i + 1) shl 16) or (u(i + 2) shl 8) or u(i + 3)
    private fun ByteArray.le32(i: Int) = u(i) or (u(i + 1) shl 8) or (u(i + 2) shl 16) or (u(i + 3) shl 24)

    private class Bytes(capacity: Int) {
        private var buf = ByteArray(maxOf(16, capacity))
        private var n = 0
        private fun room(k: Int) { if (n + k > buf.size) buf = buf.copyOf(maxOf(buf.size * 2, n + k)) }
        fun add(v: Int) { room(1); buf[n++] = v.toByte() }
        fun add16(v: Int) { add(v shr 8); add(v) }
        fun add32(v: Int) { add(v ushr 24); add(v ushr 16); add(v ushr 8); add(v) }
        fun addLe32(v: Int) { add(v); add(v ushr 8); add(v ushr 16); add(v ushr 24) }
        fun addAll(b: ByteArray) = addAll(b, 0, b.size)
        fun addAll(b: ByteArray, from: Int, to: Int) { room(to - from); b.copyInto(buf, n, from, to); n += to - from }
        fun segment(m: Int, b: ByteArray, lenAt: Int, len: Int) { add(0xFF); add(m); addAll(b, lenAt, lenAt + len) }
        fun toByteArray() = buf.copyOf(n)
    }
}
