package com.evansappstudio.doapp.backup

import com.evansappstudio.doapp.data.Reminder
import com.evansappstudio.doapp.photo.PhotoStore

/**
 * Spec 19: moves reminder photos in and out of a Do backup file (schema 3). A photo travels as a
 * Base64 JPEG in the reminder's `photoJpeg` key. Every failure is quiet: a photo that is missing on
 * export, or bad on import, means that reminder has no photo; the reminder itself always moves.
 * With no [store] backups carry no photos.
 */
class BackupPhotos(private val store: PhotoStore?) {
    /** [rows] ready to export (soft-deleted rows left out), each with its photo while the file's photo budget lasts. */
    fun export(rows: List<Reminder>): List<PortableReminder> {
        var budget = BackupNames.PHOTO_BUDGET_CHARS
        return rows.filter { it.deletedAt == null }.map { row ->
            val portable = row.toPortable()
            val photos = store ?: return@map portable
            val bytes = photos.readBytes(row.photoName) ?: return@map portable
            val encoded = java.util.Base64.getEncoder().encodeToString(bytes)
            if (encoded.length > budget) return@map portable
            budget -= encoded.length
            portable.copy(photoJpegBase64 = encoded)
        }
    }

    /**
     * [row] as a Reminder, with its photo stored again. The photo is decoded, cut down and re-encoded
     * on the way in (a file is untrusted), under a fresh file name.
     */
    fun restore(row: PortableReminder, isItem: ((String) -> Boolean)? = null): Reminder {
        val reminder = row.toReminder(0, isItem)
        val photos = store ?: return reminder
        val text = row.photoJpegBase64 ?: return reminder
        val bytes = try {
            java.util.Base64.getDecoder().decode(text)
        } catch (error: IllegalArgumentException) {
            return reminder
        }
        val name = photos.importBytes(bytes) ?: return reminder
        return reminder.copy(photoName = name)
    }
}
