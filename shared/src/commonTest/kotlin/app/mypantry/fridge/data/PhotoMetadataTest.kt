package app.mypantry.fridge.data

import app.mypantry.fridge.data.TestPhotos.hasAny
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PhotoMetadataTest {
    private fun ByteArray.indexOf(p: ByteArray): Int =
        (0..size - p.size).firstOrNull { i -> p.indices.all { this[i + it] == p[it] } } ?: -1

    private fun exifOrientation(b: ByteArray): Int? {
        val at = b.indexOf("Exif\u0000\u0000".encodeToByteArray())
        return if (at < 0) null else PhotoMetadata.orientation(b.copyOfRange(at, b.size))
    }

    @Test fun jpegLosesEverythingButOrientationAndPixels() {
        val dirty = TestPhotos.jpeg(orientation = 6)
        assertTrue(dirty.hasAny())
        assertEquals(6, exifOrientation(dirty))
        val clean = assertNotNull(PhotoMetadata.clean(dirty))
        assertFalse(clean.hasAny(), "maker, model, date, GPS, XMP, comment or trailer left")
        assertEquals(6, exifOrientation(clean), "rotation kept")
        assertTrue(clean.indexOf(TestPhotos.scan) > 0, "image data copied untouched")
        assertTrue(clean.indexOf("ICC_PROFILE".encodeToByteArray()) > 0, "colour profile kept")
        assertEquals(0xD9, clean.last().toInt() and 0xFF)
        assertContentEquals(clean, PhotoMetadata.clean(clean), "cleaning twice changes nothing")
    }

    @Test fun uprightOrNoOrientationMeansNoExifAtAll() {
        for (o in listOf(1, null)) {
            val clean = assertNotNull(PhotoMetadata.clean(TestPhotos.jpeg(orientation = o)))
            assertEquals(-1, clean.indexOf("Exif".encodeToByteArray()), "orientation $o")
        }
    }

    @Test fun pngKeepsOnlyOrientationWithAValidCrc() {
        val clean = assertNotNull(PhotoMetadata.clean(TestPhotos.png(orientation = 8)))
        assertFalse(clean.hasAny())
        val types = mutableListOf<String>()
        var i = 8
        while (i < clean.size) {
            val len = ((clean[i].toInt() and 0xFF) shl 24) or ((clean[i + 1].toInt() and 0xFF) shl 16) or
                ((clean[i + 2].toInt() and 0xFF) shl 8) or (clean[i + 3].toInt() and 0xFF)
            val type = clean.copyOfRange(i + 4, i + 8).decodeToString()
            val crc = clean.copyOfRange(i + 8 + len, i + 12 + len)
            val want = PhotoMetadata.crc32(clean.copyOfRange(i + 4, i + 8 + len))
            assertContentEquals(TestPhotos.bytes(want ushr 24, want shr 16 and 0xFF, want shr 8 and 0xFF, want and 0xFF), crc, "CRC of $type")
            if (type == "eXIf") assertEquals(8, PhotoMetadata.orientation(clean.copyOfRange(i + 8, i + 8 + len)))
            types += type
            i += 12 + len
        }
        assertEquals(listOf("IHDR", "eXIf", "IDAT", "IEND"), types)
    }

    @Test fun webpDropsExifAndXmpAndFixesFlagsAndSize() {
        val clean = assertNotNull(PhotoMetadata.clean(TestPhotos.webp(orientation = 3)))
        assertFalse(clean.hasAny())
        val riffSize = (clean[4].toInt() and 0xFF) or ((clean[5].toInt() and 0xFF) shl 8) or ((clean[6].toInt() and 0xFF) shl 16)
        assertEquals(clean.size - 8, riffSize)
        val flags = clean[20].toInt() and 0xFF // RIFF(12) + VP8X header(8)
        assertEquals(0x08 or 0x10, flags, "EXIF flag kept for the orientation, XMP flag cleared, others kept")
        assertEquals(3, PhotoMetadata.orientation(clean.copyOfRange(clean.indexOf("EXIF".encodeToByteArray()) + 8, clean.size)))
        val none = assertNotNull(PhotoMetadata.clean(TestPhotos.webp(orientation = null)))
        assertEquals(0x10, none[20].toInt() and 0xFF)
        assertEquals(-1, none.indexOf("EXIF".encodeToByteArray()))
    }

    @Test fun otherFilesUnchangedBrokenImagesRefused() {
        val text = "not a photo".encodeToByteArray()
        assertContentEquals(text, PhotoMetadata.clean(text))
        assertNull(PhotoMetadata.clean(TestPhotos.bytes(0xFF, 0xD8, 0xFF, 0x01, 2, 3)))
        assertNull(PhotoMetadata.clean(TestPhotos.png().copyOf(20)))
        assertNull(PhotoMetadata.clean(TestPhotos.webp().copyOf(30)))
        // A JPEG cut off inside the image data keeps its pixels, without metadata, closed properly.
        val dirty = TestPhotos.jpeg(trailer = false)
        val cut = assertNotNull(PhotoMetadata.clean(dirty.copyOf(dirty.size - 3)))
        assertFalse(cut.hasAny())
        assertEquals(0xD9, cut.last().toInt() and 0xFF)
    }

    @Test fun mutatedPhotosNeverThrow() {
        val rnd = Random(6)
        val seeds = listOf(TestPhotos.jpeg(), TestPhotos.png(), TestPhotos.webp())
        repeat(3_000) {
            val b = seeds.random(rnd).copyOf()
            repeat(rnd.nextInt(1, 6)) { b[rnd.nextInt(b.size)] = rnd.nextInt(256).toByte() }
            val cut = if (rnd.nextBoolean()) b.copyOf(rnd.nextInt(b.size + 1)) else b
            PhotoMetadata.clean(cut) // must not throw
        }
    }
}
