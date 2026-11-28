package app.mypantry.fridge.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import app.mypantry.fridge.data.backup.BackupPlatform
import app.mypantry.fridge.data.backup.BackupService
import app.mypantry.fridge.data.backup.FilePhotoStore
import app.mypantry.fridge.data.backup.JvmZipCodec
import app.mypantry.fridge.data.backup.SafetyCopyStore
import app.mypantry.fridge.data.db.createDatabase
import app.mypantry.fridge.data.repo.CategoryRepo
import app.mypantry.fridge.data.repo.ProductRepo
import app.mypantry.fridge.data.repo.SettingsRepo
import app.mypantry.fridge.data.repo.StockRepo
import app.mypantry.fridge.db.PantryDatabase
import kotlinx.datetime.LocalDate
import java.io.ByteArrayOutputStream
import java.nio.file.Files
import java.util.Properties
import kotlin.test.Test
import kotlin.test.assertFalse

/**
 * Photos must not carry EXIF (GPS, device model, time) once saved or exported.
 *
 * CameraX writes Make/Model/DateTime and gallery picks may carry GPS: the photo store, camera,
 * picker and backup export all go through PhotoMetadata.clean.
 */
class PhotoExifTest {
    /** A minimal JPEG with an EXIF (APP1) block naming a phone model and a GPS-looking value. */
    private fun jpegWithExif(): ByteArray {
        val payload = "Exif\u0000\u0000".encodeToByteArray() + "MM\u0000*\u0000\u0000\u0000\u0008".encodeToByteArray() +
            "samsung SM-S938B 2026:11:27 10:15:30 GPS 51.5007N 0.1246W".encodeToByteArray()
        val out = ByteArrayOutputStream()
        out.write(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE1.toByte()))
        val len = payload.size + 2
        out.write(len shr 8); out.write(len and 0xFF); out.write(payload)
        out.write(byteArrayOf(0xFF.toByte(), 0xD9.toByte()))
        return out.toByteArray()
    }

    private fun ByteArray.hasExif(): Boolean = String(this, Charsets.ISO_8859_1).let { "Exif\u0000\u0000" in it || "SM-S938B" in it }

    @Test fun savedAndExportedPhotosHaveNoExif() {
        val dir = Files.createTempDirectory("pantry-exif").toFile()
        try {
            val store = FilePhotoStore(dir.resolve("photos"))
            val path = store.save(jpegWithExif(), "jpg")
            assertFalse(java.io.File(path).readBytes().hasExif(), "saved photo still has EXIF")

            val db = createDatabase(
                JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, Properties().apply { put("foreign_keys", "true") }).also { PantryDatabase.Schema.create(it) },
            )
            val categories = CategoryRepo(db).also { it.seedIfEmpty() }
            val products = ProductRepo(db)
            val stock = StockRepo(db)
            val milk = products.insert("Milk", categories.all().first().id)
            stock.add(milk, LocalDate(2026, 11, 27), userPhotoPath = path)
            val backup = BackupService(db, products, stock, SettingsRepo(db), BackupPlatform(JvmZipCodec, store, SafetyCopyStore { _, n -> n }))
            val photos = JvmZipCodec.read(backup.exportZip("2026-11-27T10:15:30Z")).filterKeys { it.startsWith("photos/") }
            photos.forEach { (name, bytes) -> assertFalse(bytes.hasExif(), "exported $name still has EXIF") }
        } finally {
            dir.deleteRecursively()
        }
    }
}
