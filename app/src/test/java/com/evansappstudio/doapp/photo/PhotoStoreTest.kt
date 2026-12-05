package com.evansappstudio.doapp.photo

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.media.ExifInterface
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.io.File

// Spec 19: the photo pipeline on real bitmaps (Robolectric): downscale, EXIF orientation applied,
// EXIF (including GPS) stripped, JPEG out, and the store's delete and sweep.
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class PhotoStoreTest {
    @get:Rule
    val temp = TemporaryFolder()

    private fun store() = PhotoStore(File(temp.root, "photos"))

    /** Left half red, right half blue, so a turn or a mirror shows in the pixels. */
    private fun halves(width: Int, height: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        for (x in 0 until width) {
            val colour = if (x < width / 2) Color.RED else Color.BLUE
            for (y in 0 until height) bitmap.setPixel(x, y, colour)
        }
        return bitmap
    }

    private fun jpeg(bitmap: Bitmap, quality: Int = 95): ByteArray {
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
        return out.toByteArray()
    }

    /** A JPEG carrying EXIF: [orientation], and a GPS position and camera make that must not survive. */
    private fun jpegWithExif(bitmap: Bitmap, orientation: Int): ByteArray {
        val file = temp.newFile()
        file.writeBytes(jpeg(bitmap))
        val exif = ExifInterface(file.path)
        exif.setAttribute(ExifInterface.TAG_ORIENTATION, orientation.toString())
        exif.setAttribute(ExifInterface.TAG_MAKE, "SecretCameraCo")
        exif.setAttribute(ExifInterface.TAG_GPS_LATITUDE, "31/1,57/1,8/1")
        exif.setAttribute(ExifInterface.TAG_GPS_LATITUDE_REF, "S")
        exif.setAttribute(ExifInterface.TAG_GPS_LONGITUDE, "115/1,51/1,40/1")
        exif.setAttribute(ExifInterface.TAG_GPS_LONGITUDE_REF, "E")
        exif.saveAttributes()
        return file.readBytes()
    }

    private fun decode(bytes: ByteArray): Bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)

    private fun near(expected: Int, actual: Int): Boolean {
        fun channel(c: Int, shift: Int) = (c shr shift) and 0xff
        return listOf(16, 8, 0).all { Math.abs(channel(expected, it) - channel(actual, it)) < 60 }
    }

    @Test
    fun aLargePhotoIsCutToAbout1600OnTheLongEdgeAndKeepsItsShape() {
        val out = PhotoStore.process(jpeg(halves(3200, 2400)))!!
        val bitmap = decode(out)
        assertEquals(1600, bitmap.width)
        assertEquals(1200, bitmap.height)
    }

    @Test
    fun aTallPhotoIsCutOnItsHeight() {
        val bitmap = decode(PhotoStore.process(jpeg(halves(2000, 4000)))!!)
        assertEquals(800, bitmap.width)
        assertEquals(1600, bitmap.height)
    }

    @Test
    fun aSmallPhotoIsNotScaledUp() {
        val bitmap = decode(PhotoStore.process(jpeg(halves(640, 480)))!!)
        assertEquals(640, bitmap.width)
        assertEquals(480, bitmap.height)
    }

    @Test
    fun theOutputIsAJpeg() {
        val out = PhotoStore.process(jpeg(halves(800, 600)))!!
        assertEquals(0xFF, out[0].toInt() and 0xFF)
        assertEquals(0xD8, out[1].toInt() and 0xFF)
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(out, 0, out.size, options)
        assertEquals("image/jpeg", options.outMimeType)
    }

    @Test
    fun aPngIsStoredAsAJpeg() {
        val png = ByteArrayOutputStream().also { halves(300, 200).compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        val out = PhotoStore.process(png)!!
        BitmapFactory.decodeByteArray(out, 0, out.size, options)
        assertEquals("image/jpeg", options.outMimeType)
    }

    @Test
    fun orientation6IsAppliedSoThePhotoIsUprightAndTheShapeSwaps() {
        // 400 wide by 200 high, red left and blue right, marked "rotate 90 clockwise to view".
        val out = PhotoStore.process(jpegWithExif(halves(400, 200), ExifInterface.ORIENTATION_ROTATE_90))!!
        val bitmap = decode(out)
        assertEquals(200, bitmap.width)
        assertEquals(400, bitmap.height)
        // Turned a quarter clockwise: the red left half is now the top half.
        assertTrue(near(Color.RED, bitmap.getPixel(100, 50)))
        assertTrue(near(Color.BLUE, bitmap.getPixel(100, 350)))
    }

    @Test
    fun orientation8IsAppliedTheOtherWay() {
        val bitmap = decode(PhotoStore.process(jpegWithExif(halves(400, 200), ExifInterface.ORIENTATION_ROTATE_270))!!)
        assertEquals(200, bitmap.width)
        assertEquals(400, bitmap.height)
        assertTrue(near(Color.BLUE, bitmap.getPixel(100, 50)))
        assertTrue(near(Color.RED, bitmap.getPixel(100, 350)))
    }

    @Test
    fun orientation3TurnsItUpsideDown() {
        val bitmap = decode(PhotoStore.process(jpegWithExif(halves(400, 200), ExifInterface.ORIENTATION_ROTATE_180))!!)
        assertEquals(400, bitmap.width)
        assertEquals(200, bitmap.height)
        assertTrue(near(Color.BLUE, bitmap.getPixel(50, 100)))
        assertTrue(near(Color.RED, bitmap.getPixel(350, 100)))
    }

    @Test
    fun orientation2MirrorsIt() {
        val bitmap = decode(PhotoStore.process(jpegWithExif(halves(400, 200), ExifInterface.ORIENTATION_FLIP_HORIZONTAL))!!)
        assertEquals(400, bitmap.width)
        assertTrue(near(Color.BLUE, bitmap.getPixel(50, 100)))
        assertTrue(near(Color.RED, bitmap.getPixel(350, 100)))
    }

    @Test
    fun aRotatedLargePhotoIsAlsoCutToTheLongEdge() {
        val bitmap = decode(PhotoStore.process(jpegWithExif(halves(3200, 1600), ExifInterface.ORIENTATION_ROTATE_90))!!)
        assertEquals(800, bitmap.width)
        assertEquals(1600, bitmap.height)
        assertTrue(near(Color.RED, bitmap.getPixel(400, 100)))
    }

    @Test
    fun exifIncludingGpsIsStripped() {
        val source = jpegWithExif(halves(400, 300), ExifInterface.ORIENTATION_ROTATE_90)
        // The test file really does carry the GPS and make, so the check below means something.
        val before = temp.newFile().also { it.writeBytes(source) }.let { ExifInterface(it.path) }
        assertNotNull(before.getAttribute(ExifInterface.TAG_GPS_LATITUDE))
        assertTrue(before.getLatLong(FloatArray(2)))
        assertEquals("SecretCameraCo", before.getAttribute(ExifInterface.TAG_MAKE))

        val out = PhotoStore.process(source)!!
        val after = temp.newFile().also { it.writeBytes(out) }.let { ExifInterface(it.path) }
        assertFalse(after.getLatLong(FloatArray(2)))
        assertNull(after.getAttribute(ExifInterface.TAG_GPS_LONGITUDE))
        assertNull(after.getAttribute(ExifInterface.TAG_MAKE))
        assertNull(after.getAttribute(ExifInterface.TAG_GPS_LATITUDE))
        assertNull(after.getAttribute(ExifInterface.TAG_DATETIME))
        // The turn is baked into the pixels, so no orientation tag is left to apply twice.
        assertTrue(PhotoMath.turnFor(after.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)).isIdentity)
        assertFalse(String(out, Charsets.ISO_8859_1).contains("SecretCameraCo"))
    }

    @Test
    fun somethingThatIsNotAPictureIsRefused() {
        assertNull(PhotoStore.process("not a picture".toByteArray()))
        assertNull(PhotoStore.process(ByteArray(0)))
        assertNull(store().importBytes(ByteArray(10)))
        assertNull(store().import { null })
    }

    @Test
    fun importStoresOneFileUnderARandomNameAndItReadsBack() {
        val store = store()
        val name = store.import { jpeg(halves(800, 600)).inputStream() }!!
        assertTrue(PhotoNames.isValid(name))
        assertTrue(store.exists(name))
        assertEquals(800, decode(store.readBytes(name)!!).width)
        val thumb = store.thumbnail(name, 200)!!
        assertTrue(maxOf(thumb.width, thumb.height) in 200..400)
        // Nothing but the photo is left in the folder (no temp file).
        assertEquals(listOf(name), File(temp.root, "photos").list()!!.toList())
    }

    @Test
    fun deleteRemovesTheFileAndIgnoresNamesThatAreNotOurs() {
        val store = store()
        val name = store.importBytes(jpeg(halves(100, 100)))!!
        val outside = temp.newFile("outside.jpg")
        store.delete("../outside.jpg")
        assertTrue(outside.exists())
        store.delete(name)
        assertFalse(store.exists(name))
        assertNull(store.file(name))
        assertNull(store.readBytes(name))
        assertNull(store.thumbnail(name, 100))
        // Deleting what is not there is quiet.
        store.delete(name)
    }

    @Test
    fun aNameThatIsNotOursNeverResolvesToAFile() {
        val store = store()
        temp.newFile("secret.jpg")
        assertNull(store.file("../secret.jpg"))
        assertNull(store.file(null))
        assertNull(store.file(File(temp.root, "secret.jpg").path))
    }

    @Test
    fun sweepRemovesOldUnusedPhotosAndKeepsUsedAndNewOnes() {
        val store = store()
        val used = store.importBytes(jpeg(halves(100, 100)))!!
        val unusedOld = store.importBytes(jpeg(halves(100, 100)))!!
        val unusedNew = store.importBytes(jpeg(halves(100, 100)))!!
        val now = 1_700_000_000_000L
        val grace = PhotoStore.SWEEP_GRACE_MS
        store.file(used)!!.setLastModified(now - 2 * grace)
        store.file(unusedOld)!!.setLastModified(now - 2 * grace)
        store.file(unusedNew)!!.setLastModified(now - 1000)
        assertEquals(1, store.sweepUnused(setOf(used), now))
        assertTrue(store.exists(used))
        assertFalse(store.exists(unusedOld))
        assertTrue(store.exists(unusedNew))
    }
}
