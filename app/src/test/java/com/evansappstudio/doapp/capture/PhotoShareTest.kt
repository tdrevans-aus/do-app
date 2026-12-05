package com.evansappstudio.doapp.capture

import android.content.Intent
import android.net.Uri
import com.evansappstudio.doapp.alarm.Actor
import com.evansappstudio.doapp.alarm.AlertLevel
import com.evansappstudio.doapp.alarm.ReminderCommands
import com.evansappstudio.doapp.alarm.ReminderSource
import com.evansappstudio.doapp.alarm.schedulerFixture
import com.evansappstudio.doapp.photo.PhotoNames
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.ZoneId

// Spec 19: Share an image to Do. One image, the text (if any) is the title, never read from the picture.
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PhotoShareTest {
    private val uri = Uri.parse("content://media/external/images/media/42")

    private fun send(type: String?, text: String? = null, stream: Uri? = uri, action: String = Intent.ACTION_SEND) =
        Intent(action).apply {
            if (type != null) setType(type)
            if (text != null) putExtra(Intent.EXTRA_TEXT, text)
            if (stream != null) putExtra(Intent.EXTRA_STREAM, stream)
        }

    @Test
    fun anImageShareYieldsItsUri() {
        assertEquals(uri, ShareActivity.sharedImage(send("image/jpeg")))
        assertEquals(uri, ShareActivity.sharedImage(send("image/png")))
        assertEquals(uri, ShareActivity.sharedImage(send("image/*")))
    }

    @Test
    fun otherSharesYieldNoImage() {
        assertNull(ShareActivity.sharedImage(send("text/plain", text = "hello")))
        assertNull(ShareActivity.sharedImage(send("video/mp4")))
        assertNull(ShareActivity.sharedImage(send(null)))
        assertNull(ShareActivity.sharedImage(send("image/jpeg", stream = null)))
        assertNull(ShareActivity.sharedImage(send("image/jpeg", action = Intent.ACTION_SEND_MULTIPLE)))
        assertNull(ShareActivity.sharedImage(null))
    }

    @Test
    fun sharedTextWithAnImageIsStillTheTitleSource() {
        val intent = send("image/jpeg", text = "Fix this")
        assertEquals("Fix this", ShareActivity.sharedText(intent))
        assertEquals(uri, ShareActivity.sharedImage(intent))
    }

    @Test
    fun savingAShareWithAPhotoStoresItAndKeepsTheTypedTitleAndTheShareSource() = runBlocking {
        val fx = schedulerFixture()
        val capture = CaptureCommands(fx.commands)
        val now = fx.clockMillis
        val draft = CaptureDrafts.fromText("Fix this", now, ZoneId.of("Australia/Perth"))!!
        val photo = PhotoNames.create()
        val result = capture.saveShare(
            draft = draft,
            title = "Fix this",
            dueAt = null,
            nagMinutes = 5,
            alertLevel = AlertLevel.STANDARD,
            callerPackage = "com.google.android.apps.photos",
            photoName = photo,
        )
        val id = (result as CaptureResult.Saved).id
        val row = fx.dao.getById(id)!!
        assertEquals("Fix this", row.title)
        assertEquals(photo, row.photoName)
        assertEquals(ReminderSource.SHARE.name, row.source)
        assertEquals("com.google.android.apps.photos", row.sourceId)
        assertEquals(photo, fx.mirror.get(id)!!.photo)
    }

    @Test
    fun aPictureWithNoTextNeedsATypedTitleBeforeItSaves() = runBlocking {
        // The sheet keeps Save off while the title is blank; the command layer refuses a blank title too.
        val fx = schedulerFixture()
        val capture = CaptureCommands(fx.commands)
        val blank = CaptureDraft(text = "", title = "", dueAt = fx.clockMillis + 1000L, rule = null, matched = null)
        val outcome = runCatching {
            capture.saveShare(blank, title = "  ", dueAt = null, nagMinutes = 5, alertLevel = AlertLevel.STANDARD, callerPackage = null, photoName = PhotoNames.create())
        }
        assertTrue(outcome.isFailure)
        assertEquals(0, fx.dao.all().size)
    }
}
