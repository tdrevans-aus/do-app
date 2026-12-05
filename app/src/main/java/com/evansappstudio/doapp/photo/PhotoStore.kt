package com.evansappstudio.doapp.photo

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.media.ExifInterface
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream

/** What the command layer needs from photo storage: remove a file once nothing points at it. */
interface PhotoFiles {
    fun delete(name: String)

    /** Removes stored photos that none of [referenced] names, once they are old enough. Returns how many went. */
    fun sweepUnused(referenced: Set<String>, now: Long): Int = 0

    companion object {
        val None: PhotoFiles = object : PhotoFiles {
            override fun delete(name: String) = Unit
        }
    }
}

/**
 * Spec 19: the one place photos are made and kept. Files are in app-private storage
 * (`files/photos/`), named by [PhotoNames.create], never exposed to other apps.
 *
 * [process] is the only way a picture gets in: the long edge is cut to [PhotoMath.MAX_EDGE],
 * EXIF orientation is applied to the pixels, and the picture is re-encoded as JPEG at
 * [PhotoMath.JPEG_QUALITY]. Re-encoding writes a fresh JPEG with no metadata, so EXIF
 * (GPS, camera, time) is gone. Nothing reads the picture for meaning: no ML, no OCR.
 */
class PhotoStore(private val dir: File) : PhotoFiles {
    constructor(context: Context) : this(File(context.applicationContext.filesDir, DIR_NAME))

    /** Reads [open], processes it and stores it. Returns the new file name, or null when it is not a usable picture. */
    fun import(open: () -> InputStream?): String? {
        val bytes = try {
            open()?.use { readCapped(it) }
        } catch (error: Exception) {
            null
        } ?: return null
        return importBytes(bytes)
    }

    /** Processes [bytes] (any format Android decodes) and stores the result. Null when it is not a usable picture. */
    fun importBytes(bytes: ByteArray): String? {
        val jpeg = process(bytes) ?: return null
        return store(jpeg)
    }

    /** The stored file for [name], or null when the name is not one of ours or the file is gone. */
    fun file(name: String?): File? {
        if (!PhotoNames.isValid(name)) return null
        val file = File(dir, name!!)
        return file.takeIf { it.isFile }
    }

    fun exists(name: String?): Boolean = file(name) != null

    /** The stored JPEG bytes (for a Do backup), or null when missing. */
    fun readBytes(name: String?): ByteArray? = try {
        file(name)?.readBytes()
    } catch (error: Exception) {
        null
    }

    override fun delete(name: String) {
        if (!PhotoNames.isValid(name)) return
        try {
            File(dir, name).delete()
        } catch (error: Exception) {
            // A file that will not go is swept up later.
        }
    }

    /**
     * Deletes every stored photo that no reminder uses ([referenced]) and that is older than
     * [graceMs]. Catches photos from a form that was cancelled and files a failed save left.
     * Returns how many went. Files newer than the grace period are never touched, because a
     * form may still be open on them.
     */
    fun sweep(referenced: Set<String>, now: Long, graceMs: Long): Int {
        val files = dir.listFiles() ?: return 0
        var removed = 0
        for (file in files) {
            if (file.name in referenced) continue
            if (now - file.lastModified() < graceMs) continue
            if (file.delete()) removed++
        }
        return removed
    }

    override fun sweepUnused(referenced: Set<String>, now: Long): Int = sweep(referenced, now, SWEEP_GRACE_MS)

    /** A decoded copy no wider than [maxEdge], or null when the file is missing or unreadable. */
    fun thumbnail(name: String?, maxEdge: Int): Bitmap? {
        val file = file(name) ?: return null
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.path, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            val options = BitmapFactory.Options().apply {
                inSampleSize = PhotoMath.sampleSize(bounds.outWidth, bounds.outHeight, maxEdge)
            }
            BitmapFactory.decodeFile(file.path, options)
        } catch (error: Throwable) {
            null
        }
    }

    private fun store(jpeg: ByteArray): String? {
        return try {
            dir.mkdirs()
            val name = PhotoNames.create()
            val target = File(dir, name)
            val temp = File(dir, "$name.tmp")
            temp.writeBytes(jpeg)
            if (!temp.renameTo(target)) {
                temp.delete()
                return null
            }
            name
        } catch (error: Exception) {
            null
        }
    }

    companion object {
        const val DIR_NAME = "photos"

        /** A photo not used by any reminder is swept up after this long (a form can stay open for a while). */
        const val SWEEP_GRACE_MS = 24L * 60L * 60L * 1000L

        private fun readCapped(input: InputStream): ByteArray? {
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(64 * 1024)
            var total = 0L
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                total += read
                if (total > PhotoMath.MAX_SOURCE_BYTES) return null
                out.write(buffer, 0, read)
            }
            return out.toByteArray()
        }

        /**
         * The photo pipeline: decode a reduced copy, turn it upright, cut the long edge to
         * [PhotoMath.MAX_EDGE], re-encode as JPEG. Returns null for anything that is not a picture.
         */
        fun process(bytes: ByteArray): ByteArray? {
            return try {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                if (!PhotoMath.acceptable(bounds.outWidth, bounds.outHeight)) return null
                val options = BitmapFactory.Options().apply {
                    inSampleSize = PhotoMath.sampleSize(bounds.outWidth, bounds.outHeight)
                }
                val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) ?: return null
                val turn = PhotoMath.turnFor(readOrientation(bytes))
                val (turnedW, turnedH) = PhotoMath.turnedSize(decoded.width, decoded.height, turn)
                val (targetW, targetH) = PhotoMath.fit(turnedW, turnedH)
                val matrix = Matrix()
                // Turn first, then mirror the turned picture (the order EXIF defines).
                if (turn.degrees != 0) matrix.postRotate(turn.degrees.toFloat(), decoded.width / 2f, decoded.height / 2f)
                if (turn.flip) matrix.postScale(-1f, 1f, decoded.width / 2f, decoded.height / 2f)
                // After the turn the picture sits around the same centre; move it to the origin and scale.
                val scale = targetW.toFloat() / turnedW
                val turnedBox = android.graphics.RectF(0f, 0f, decoded.width.toFloat(), decoded.height.toFloat())
                matrix.mapRect(turnedBox)
                matrix.postTranslate(-turnedBox.left, -turnedBox.top)
                matrix.postScale(scale, scale)
                val output = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(output)
                // JPEG has no transparency: a PNG with clear pixels goes on white, not black.
                canvas.drawColor(Color.WHITE)
                canvas.drawBitmap(decoded, matrix, android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG))
                if (decoded !== output) decoded.recycle()
                val out = ByteArrayOutputStream()
                val ok = output.compress(Bitmap.CompressFormat.JPEG, PhotoMath.JPEG_QUALITY, out)
                output.recycle()
                if (ok) out.toByteArray() else null
            } catch (error: Throwable) {
                null
            }
        }

        /** The EXIF orientation of [bytes], or [PhotoMath.ORIENTATION_NORMAL] when there is none. */
        fun readOrientation(bytes: ByteArray): Int = try {
            ExifInterface(ByteArrayInputStream(bytes))
                .getAttributeInt(ExifInterface.TAG_ORIENTATION, PhotoMath.ORIENTATION_NORMAL)
        } catch (error: Throwable) {
            PhotoMath.ORIENTATION_NORMAL
        }
    }
}
