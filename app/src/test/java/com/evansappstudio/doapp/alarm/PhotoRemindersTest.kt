package com.evansappstudio.doapp.alarm

import com.evansappstudio.doapp.data.RepeatFrom
import com.evansappstudio.doapp.data.RepeatRule
import com.evansappstudio.doapp.data.RepeatUnit
import com.evansappstudio.doapp.photo.PhotoEdit
import com.evansappstudio.doapp.photo.PhotoNames
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// Spec 19: the command layer's side of photo reminders. The photo is a file name on the row; the
// file is deleted only when nothing can bring the reminder or the photo back.
class PhotoRemindersTest {
    private val user = Origin(Actor.USER)
    private val photo = PhotoNames.create()
    private val other = PhotoNames.create()

    private suspend fun Fixture.addWithPhoto(title: String = "Fix this", name: String? = photo): Long =
        commands.add(user, title, clockMillis + 3_600_000L, 5, photoName = name)!!

    @Test
    fun addKeepsTheTitleExactlyAsTypedAndStoresThePhotoName() = runBlocking {
        val fx = schedulerFixture()
        val id = fx.addWithPhoto("Fix this")
        val row = fx.dao.getById(id)!!
        assertEquals("Fix this", row.title)
        assertEquals(photo, row.photoName)
        // The mirror (read by the notification and the alarm screen, even before unlock) knows it too.
        assertEquals(photo, fx.mirror.get(id)!!.photo)
    }

    @Test
    fun aNameThatIsNotOneOfOursIsNotStored() = runBlocking {
        val fx = schedulerFixture()
        val id = fx.addWithPhoto(name = "../../databases/do.db")
        assertNull(fx.dao.getById(id)!!.photoName)
        assertNull(fx.mirror.get(id)!!.photo)
    }

    @Test
    fun aReminderWithNoPhotoStillWorksAsBefore() = runBlocking {
        val fx = schedulerFixture()
        val id = fx.addWithPhoto(name = null)
        assertNull(fx.dao.getById(id)!!.photoName)
        assertNull(fx.mirror.get(id)!!.photo)
    }

    @Test
    fun anEditThatSaysKeepLeavesThePhotoAlone() = runBlocking {
        val fx = schedulerFixture()
        val id = fx.addWithPhoto()
        val row = fx.dao.getById(id)!!
        fx.commands.update(user, id, "Fix this properly", row.dueAt, row.nagMinutes, null)
        assertEquals(photo, fx.dao.getById(id)!!.photoName)
        assertTrue(fx.photoFiles.deleted.isEmpty())
    }

    @Test
    fun replacingThePhotoSwapsTheNameDeletesTheOldFileAndUpdatesTheMirror() = runBlocking {
        val fx = schedulerFixture()
        val id = fx.addWithPhoto()
        val row = fx.dao.getById(id)!!
        val result = fx.commands.update(user, id, row.title, row.dueAt, row.nagMinutes, null, photo = PhotoEdit.Set(other))
        assertEquals(EditResult.SAVED, result)
        assertEquals(other, fx.dao.getById(id)!!.photoName)
        assertEquals(other, fx.mirror.get(id)!!.photo)
        assertEquals(listOf(photo), fx.photoFiles.deleted)
    }

    @Test
    fun removingThePhotoClearsItAndDeletesTheFileEvenWhenNothingElseChanged() = runBlocking {
        val fx = schedulerFixture()
        val id = fx.addWithPhoto()
        val row = fx.dao.getById(id)!!
        val result = fx.commands.update(user, id, row.title, row.dueAt, row.nagMinutes, null, photo = PhotoEdit.Set(null))
        assertEquals(EditResult.SAVED, result)
        assertNull(fx.dao.getById(id)!!.photoName)
        assertNull(fx.mirror.get(id)!!.photo)
        assertEquals(listOf(photo), fx.photoFiles.deleted)
        assertEquals(2, fx.dao.getById(id)!!.version)
    }

    @Test
    fun addingAPhotoToAReminderThatHadNoneIsASavedEdit() = runBlocking {
        val fx = schedulerFixture()
        val id = fx.addWithPhoto(name = null)
        val row = fx.dao.getById(id)!!
        val result = fx.commands.update(user, id, row.title, row.dueAt, row.nagMinutes, null, photo = PhotoEdit.Set(photo))
        assertEquals(EditResult.SAVED, result)
        assertEquals(photo, fx.dao.getById(id)!!.photoName)
        assertTrue(fx.photoFiles.deleted.isEmpty())
    }

    @Test
    fun savingTheSamePhotoIsNoChange() = runBlocking {
        val fx = schedulerFixture()
        val id = fx.addWithPhoto()
        val row = fx.dao.getById(id)!!
        val result = fx.commands.update(user, id, row.title, row.dueAt, row.nagMinutes, null, photo = PhotoEdit.Set(photo))
        assertEquals(EditResult.UNCHANGED, result)
        assertTrue(fx.photoFiles.deleted.isEmpty())
    }

    @Test
    fun aSoftDeleteKeepsTheFileSoUndoStillShowsThePhoto() = runBlocking {
        val fx = schedulerFixture()
        val id = fx.addWithPhoto()
        fx.commands.delete(user, id)
        assertTrue(fx.photoFiles.deleted.isEmpty())
        assertEquals(RestoreResult.RESTORED, fx.commands.restore(user, id))
        assertEquals(photo, fx.dao.getById(id)!!.photoName)
        assertEquals(photo, fx.mirror.get(id)!!.photo)
    }

    @Test
    fun purgingADeletedReminderDeletesItsPhotoFileAndOnlyIts() = runBlocking {
        val fx = schedulerFixture()
        val start = fx.clockMillis
        val doomed = fx.addWithPhoto(name = photo)
        val kept = fx.addWithPhoto(title = "Keep", name = other)
        val plain = fx.addWithPhoto(title = "Plain", name = null)
        fx.commands.delete(user, doomed)
        fx.commands.delete(user, plain)
        fx.clockMillis = start + 31 * SoftDelete.DAY_MS
        fx.scheduler.rescheduleAll()
        assertNull(fx.dao.getById(doomed))
        assertEquals(listOf(photo), fx.photoFiles.deleted)
        assertNotNull(fx.dao.getById(kept))
        assertEquals(other, fx.dao.getById(kept)!!.photoName)
    }

    @Test
    fun theUnusedPhotoSweepIsToldEveryPhotoARowStillUses() = runBlocking {
        val fx = schedulerFixture()
        fx.addWithPhoto(name = photo)
        val deleted = fx.addWithPhoto(title = "Deleted", name = other)
        fx.commands.delete(user, deleted)
        fx.scheduler.rescheduleAll()
        // A soft-deleted row still uses its photo (Undo), so the sweep must not touch it.
        assertEquals(setOf(photo, other), fx.photoFiles.sweptReferenced)
    }

    @Test
    fun doneAndRepeatKeepThePhoto() = runBlocking {
        val fx = schedulerFixture()
        val weekly = RepeatRule.of(1, RepeatUnit.DAY, RepeatFrom.DUE_DATE)!!
        val repeating = fx.commands.add(user, "Water plants", fx.clockMillis + 60_000L, 5, weekly, photoName = photo)!!
        val oneOff = fx.addWithPhoto(title = "Fix this", name = other)
        fx.clockMillis += 120_000L
        fx.commands.markDone(Origin(Actor.NOTIFICATION), repeating)
        fx.commands.markDone(Origin(Actor.NOTIFICATION), oneOff)
        val next = fx.dao.getById(repeating)!!
        assertEquals(false, next.isDone)
        assertTrue(next.dueAt > fx.clockMillis)
        assertEquals(photo, next.photoName)
        assertEquals(photo, fx.mirror.get(repeating)?.photo)
        // A finished one-off keeps its photo too, so the All list still shows it.
        val done = fx.dao.getById(oneOff)!!
        assertEquals(true, done.isDone)
        assertEquals(other, done.photoName)
        assertTrue(fx.photoFiles.deleted.isEmpty())
    }

    @Test
    fun theTitleIsNeverDerivedFromThePhoto() = runBlocking {
        val fx = schedulerFixture()
        val id = fx.addWithPhoto(title = "Fix this")
        assertEquals("Fix this", fx.dao.getById(id)!!.title)
        assertNull(fx.dao.getById(id)!!.category)
    }

    @Test
    fun theMirrorFileFromBeforePhotosStillReads() {
        val fx = schedulerFixture()
        val file = java.io.File(fx.dir, "reminder-mirror.json")
        file.writeText(
            """[{"id":1,"title":"Old","dueAt":5,"nagMinutes":null,"nextFireAt":5,"pendingDone":false,"wallClock":false,"alertLevel":"STANDARD","awaitingAttend":false,"dndHeld":false}]""",
        )
        val entry = ReminderMirror(file).get(1)!!
        assertEquals("Old", entry.title)
        assertNull(entry.photo)
    }
}
