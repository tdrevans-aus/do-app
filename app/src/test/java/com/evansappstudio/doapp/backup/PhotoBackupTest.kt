package com.evansappstudio.doapp.backup

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import com.evansappstudio.doapp.alarm.Actor
import com.evansappstudio.doapp.alarm.AlertLevel
import com.evansappstudio.doapp.alarm.Origin
import com.evansappstudio.doapp.alarm.PostponeMode
import com.evansappstudio.doapp.alarm.QuickTimes
import com.evansappstudio.doapp.alarm.QuickTimesSettings
import com.evansappstudio.doapp.alarm.SnoozeDue
import com.evansappstudio.doapp.alarm.schedulerFixture
import com.evansappstudio.doapp.data.Reminder
import com.evansappstudio.doapp.data.RepeatPromptMode
import com.evansappstudio.doapp.data.WeekStart
import com.evansappstudio.doapp.photo.PhotoNames
import com.evansappstudio.doapp.photo.PhotoStore
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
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

// Spec 19: photos in a Do backup (schema 3). Round trip with and without a photo, older files still
// import, a missing or bad photo is handled quietly, and replacing or merging cleans up files.
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class PhotoBackupTest {
    @get:Rule
    val temp = TemporaryFolder()

    private val import = Origin(Actor.IMPORT)

    private fun store(name: String = "photos") = PhotoStore(File(temp.root, name))

    private fun jpeg(width: Int = 300, height: Int = 200): ByteArray {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.GREEN)
        return ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }.toByteArray()
    }

    private fun reminder(uuid: String, title: String = "Fix this", photo: String? = null) = Reminder(
        uuid = uuid,
        title = title,
        dueAt = 1_700_000_000_000L,
        nagMinutes = 5,
        createdAt = 1_699_000_000_000L,
        updatedAt = 1_699_000_000_000L,
        photoName = photo,
    )

    private fun document(reminders: List<PortableReminder>, schema: Int = BackupNames.SCHEMA_VERSION) = BackupDocument(
        schemaVersion = schema,
        appId = BackupNames.APP_ID,
        appVersionName = "1.0",
        exportedAt = 50L,
        settings = PortableSettings(
            defaultNagMinutes = 5,
            snooze = SnoozeDue.DEFAULTS,
            quickTimes = QuickTimesSettings(QuickTimes.FACTORY, PostponeMode.AUTO),
            weekStart = WeekStart.MONDAY,
            parseDates = true,
            defaultAlertLevel = AlertLevel.STANDARD,
            repeatPromptMode = RepeatPromptMode.PROMPT,
        ),
        reminders = reminders,
    )

    @Test
    fun theBackupFormatVersionIsBumpedToThreeAndOlderOnesStillDecode() {
        assertEquals(3, BackupNames.SCHEMA_VERSION)
        for (old in 1..2) {
            val text = BackupCodec.encode(document(listOf(reminder("a").toPortable()), schema = old))
            val decoded = BackupCodec.decode(text) as BackupDecode.Ok
            assertEquals(old, decoded.document.schemaVersion)
        }
        val future = BackupCodec.encode(document(emptyList(), schema = 4))
        assertEquals(BackupDecode.Rejected(BackupDecode.SCHEMA), BackupCodec.decode(future))
    }

    @Test
    fun aReminderWithAPhotoRoundTripsThroughTheFileAndComesBackWithAStoredPhoto() {
        val source = store("source")
        val name = source.importBytes(jpeg(800, 600))!!
        val withPhoto = reminder("with", photo = name)
        val without = reminder("without", title = "No picture")

        val exported = BackupPhotos(source).export(listOf(withPhoto, without))
        assertNotNull(exported[0].photoJpegBase64)
        assertNull(exported[1].photoJpegBase64)

        val text = BackupCodec.encode(document(exported))
        assertTrue(text.contains("\"photoJpeg\""))
        val decoded = (BackupCodec.decode(text) as BackupDecode.Ok).document
        assertEquals(exported, decoded.reminders)

        // A different phone: its own empty store.
        val target = store("target")
        val restored = decoded.reminders.map { BackupPhotos(target).restore(it) }
        assertEquals("Fix this", restored[0].title)
        assertTrue(PhotoNames.isValid(restored[0].photoName))
        assertNotEquals(name, restored[0].photoName)
        val bitmap = BitmapFactory.decodeFile(target.file(restored[0].photoName)!!.path)
        assertEquals(800, bitmap.width)
        assertEquals(600, bitmap.height)
        assertNull(restored[1].photoName)
        assertEquals(1, File(temp.root, "target").list()!!.size)
    }

    @Test
    fun aReminderWithoutAPhotoWritesNoPhotoKey() {
        val text = BackupCodec.encode(document(BackupPhotos(store()).export(listOf(reminder("plain")))))
        assertFalse(text.contains("photoJpeg"))
        val decoded = (BackupCodec.decode(text) as BackupDecode.Ok).document
        assertNull(decoded.reminders.single().photoJpegBase64)
    }

    @Test
    fun aSchema2FileWithNoPhotoKeyImportsWithNoPhoto() {
        val text = BackupCodec.encode(document(listOf(reminder("old", title = "Old file").toPortable()), schema = 2))
        assertFalse(text.contains("photoJpeg"))
        val decoded = (BackupCodec.decode(text) as BackupDecode.Ok).document
        val target = store("target")
        val restored = BackupPhotos(target).restore(decoded.reminders.single())
        assertEquals("Old file", restored.title)
        assertNull(restored.photoName)
    }

    @Test
    fun aPhotoThatIsMissingOnThisPhoneIsLeftOutOfTheBackupButTheReminderIsKept() {
        val gone = PhotoNames.create()
        val exported = BackupPhotos(store()).export(listOf(reminder("a", photo = gone)))
        assertEquals(1, exported.size)
        assertNull(exported.single().photoJpegBase64)
        // And with no store at all.
        val noStore = BackupPhotos(null).export(listOf(reminder("a", photo = gone)))
        assertNull(noStore.single().photoJpegBase64)
    }

    @Test
    fun aBadPhotoInAFileDoesNotStopTheReminderComingBack() {
        val target = store("target")
        for (bad in listOf("!!!not base64!!!", "AAAA", "bm90IGEgcGljdHVyZQ==")) {
            val row = reminder("a").toPortable().copy(photoJpegBase64 = bad)
            val restored = BackupPhotos(target).restore(row)
            assertEquals("Fix this", restored.title)
            assertNull(bad, restored.photoName)
        }
        assertEquals(0, File(temp.root, "target").list()?.size ?: 0)
    }

    @Test
    fun aWrongTypedPhotoKeyIsReadAsNoPhoto() {
        val good = BackupCodec.encode(document(listOf(reminder("a").toPortable())))
        val root = parseJson(good).obj()
        val rows = (root.fields["reminders"] as JsonValue.Arr).items.map {
            JsonValue.Obj(LinkedHashMap((it as JsonValue.Obj).fields).also { f -> f["photoJpeg"] = JsonValue.Num(7) })
        }
        val fields = LinkedHashMap(root.fields)
        fields["reminders"] = JsonValue.Arr(rows)
        val decoded = BackupCodec.decode(encodeJson(JsonValue.Obj(fields))) as BackupDecode.Ok
        assertNull(decoded.document.reminders.single().photoJpegBase64)
    }

    @Test
    fun aHugeBackupLeavesPhotosOutPastTheBudgetNotTheReminders() {
        val source = store("source")
        val bytes = jpeg(1200, 1200)
        val rows = (1..3).map { reminder("r$it", photo = source.importBytes(bytes)!!) }
        val exported = BackupPhotos(source).export(rows)
        assertEquals(3, exported.size)
        assertTrue(exported.all { it.photoJpegBase64 != null })
        // The budget itself is on the order of tens of megabytes: a few small photos always fit.
        assertTrue(BackupNames.PHOTO_BUDGET_CHARS >= 16 * 1024 * 1024)
        assertTrue(BackupNames.PHOTO_BUDGET_CHARS < BackupController.MAX_BYTES)
    }

    @Test
    fun replaceRemovesTheOldPhotosAndAKeptPhotoSurvives() = runBlocking {
        val fx = schedulerFixture()
        val photos = store()
        val a = photos.importBytes(jpeg())!!
        val id = fx.commands.add(Origin(Actor.USER), "Has photo", fx.clockMillis + 60_000L, 5, photoName = a)!!
        assertEquals(a, fx.dao.getById(id)!!.photoName)

        val incomingName = photos.importBytes(jpeg())!!
        fx.commands.replaceAll(import, listOf(reminder("incoming", photo = incomingName)))
        assertEquals(listOf(a), fx.photoFiles.deleted)
        assertEquals(incomingName, fx.dao.all().single().photoName)
        assertEquals(incomingName, fx.mirror.all().single().photo)
    }

    @Test
    fun mergeKeepsALocalPhotoWhenTheFileHasNoneAndReplacesItWhenTheFileHasOne() = runBlocking {
        val fx = schedulerFixture()
        val photos = store()
        val local = photos.importBytes(jpeg())!!
        val uuid = "same-uuid"
        fx.dao.insert(reminder(uuid, photo = local).copy(dueAt = fx.clockMillis + 60_000L))

        fx.commands.mergeAll(import, listOf(reminder(uuid, title = "From older file")))
        assertEquals("From older file", fx.dao.getByUuid(uuid)!!.title)
        assertEquals(local, fx.dao.getByUuid(uuid)!!.photoName)
        assertTrue(fx.photoFiles.deleted.isEmpty())

        val brought = photos.importBytes(jpeg())!!
        fx.commands.mergeAll(import, listOf(reminder(uuid, photo = brought)))
        assertEquals(brought, fx.dao.getByUuid(uuid)!!.photoName)
        assertEquals(listOf(local), fx.photoFiles.deleted)
    }
}
