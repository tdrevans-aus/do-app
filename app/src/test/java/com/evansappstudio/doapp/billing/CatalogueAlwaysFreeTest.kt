package com.evansappstudio.doapp.billing

import com.evansappstudio.doapp.alarm.Actor
import com.evansappstudio.doapp.alarm.EditResult
import com.evansappstudio.doapp.alarm.EventType
import com.evansappstudio.doapp.alarm.Origin
import com.evansappstudio.doapp.alarm.ReminderSource
import com.evansappstudio.doapp.alarm.RestoreResult
import com.evansappstudio.doapp.alarm.SoftDelete
import com.evansappstudio.doapp.alarm.schedulerFixture
import com.evansappstudio.doapp.backup.BackupCodec
import com.evansappstudio.doapp.backup.BackupDecode
import com.evansappstudio.doapp.backup.BackupDocument
import com.evansappstudio.doapp.backup.BackupNames
import com.evansappstudio.doapp.backup.PortableReminder
import com.evansappstudio.doapp.backup.PortableSettings
import com.evansappstudio.doapp.backup.isCatalogueJob
import com.evansappstudio.doapp.backup.toPortable
import com.evansappstudio.doapp.backup.toReminder
import com.evansappstudio.doapp.alarm.AlertLevel
import com.evansappstudio.doapp.alarm.PostponeMode
import com.evansappstudio.doapp.alarm.QuickTimes
import com.evansappstudio.doapp.alarm.QuickTimesSettings
import com.evansappstudio.doapp.alarm.SnoozeDue
import com.evansappstudio.doapp.data.RepeatFrom
import com.evansappstudio.doapp.data.RepeatPromptMode
import com.evansappstudio.doapp.data.RepeatRule
import com.evansappstudio.doapp.data.RepeatUnit
import com.evansappstudio.doapp.data.WeekStart
import com.evansappstudio.doapp.ui.AllList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Spec 17 section E: Stuff You Should Do is always free; only own Dos count towards the free 5. */
class CatalogueAlwaysFreeTest {
    private val user = Origin(Actor.USER)
    private fun catalogue(id: String) = Origin(Actor.USER, ReminderSource.CATALOGUE, sourceId = id)

    @Test
    fun fortyCatalogueJobsAndFiveOwnDosThenTheSixthOwnDoIsBlocked() = runBlocking {
        val fx = schedulerFixture()
        fx.paid = false
        repeat(40) { fx.commands.add(catalogue("job-$it"), "Job $it", fx.clockMillis + 60_000L * (it + 1), 5, templateId = "job-$it") }
        repeat(5) { assertNotNull(fx.commands.add(user, "Mine $it", fx.clockMillis + 60_000L, 5)) }
        assertEquals(45, fx.dao.activeCount())
        assertEquals(5, fx.dao.activeOwnCount())
        assertNull(fx.commands.add(user, "Sixth", fx.clockMillis + 60_000L, 5))
        // A catalogue add still goes in at the limit.
        assertNotNull(fx.commands.add(catalogue("job-41"), "Job 41", fx.clockMillis + 60_000L, 5, templateId = "job-41"))
        // Agents and shares are own Dos.
        assertNull(fx.commands.add(Origin(Actor.AGENT, ReminderSource.AGENT, "a"), "Agent", fx.clockMillis + 60_000L, 5))
        assertEquals(5 to 5, AllList.freeIndicator(fx.dao.all(), subscribed = false))
    }

    @Test
    fun theFlagIsSetFromTheOriginAtCreate() = runBlocking {
        val fx = schedulerFixture()
        val job = fx.commands.add(catalogue("home-smoke-alarm-test"), "Test the smoke alarm", fx.clockMillis + 60_000L, 5)!!
        val own = fx.commands.add(user, "Milk", fx.clockMillis + 60_000L, 5)!!
        assertTrue(fx.dao.getById(job)!!.catalogueJob)
        assertFalse(fx.dao.getById(own)!!.catalogueJob)
        assertTrue(FreeTier.isCatalogueJob(ReminderSource.CATALOGUE))
        for (source in ReminderSource.entries.filter { it != ReminderSource.CATALOGUE }) {
            assertFalse(source.name, FreeTier.isCatalogueJob(source))
        }
    }

    @Test
    fun changingFrequencyDateNotesOrAlertKeepsTheFlag() = runBlocking {
        val fx = schedulerFixture()
        fx.paid = false
        val id = fx.commands.add(catalogue("car-service"), "Service the car", fx.clockMillis + 60_000L, 5)!!
        val row = fx.dao.getById(id)!!
        val result = fx.commands.update(
            user, id, row.title, row.dueAt + 86_400_000L, 15,
            RepeatRule.of(6, RepeatUnit.MONTH, RepeatFrom.COMPLETION)!!,
            alertLevel = AlertLevel.CRITICAL,
        )
        assertEquals(EditResult.SAVED, result)
        val saved = fx.dao.getById(id)!!
        assertEquals(6, saved.repeatRule()!!.interval)
        assertEquals("CRITICAL", saved.alertLevel)
        assertTrue(saved.catalogueJob)
        // Trailing spaces are not a rename.
        fx.commands.update(user, id, "  ${row.title} ", row.dueAt, 5, null)
        assertTrue(fx.dao.getById(id)!!.catalogueJob)
        assertFalse(fx.events.forUuid(row.uuid).any { it.detail?.contains("catalogue=") == true })
    }

    @Test
    fun renamingMakesItOwnAndIsLoggedAndUndoRestoresIt() = runBlocking {
        val fx = schedulerFixture()
        fx.paid = false
        val id = fx.commands.add(catalogue("car-service"), "Service the car", fx.clockMillis + 60_000L, 5)!!
        val row = fx.dao.getById(id)!!
        assertEquals(EditResult.SAVED, fx.commands.update(user, id, "Service the ute", row.dueAt, 5, null))
        val renamed = fx.dao.getById(id)!!
        assertFalse(renamed.catalogueJob)
        assertEquals("Service the ute", renamed.title)
        assertEquals(1, fx.dao.activeOwnCount())
        val edited = fx.events.forUuid(row.uuid).last { it.type == EventType.EDITED.name }
        assertTrue(edited.detail!!.contains("catalogue=own"))

        // Undo: the old title and the catalogue status both come back.
        assertTrue(fx.commands.restoreCatalogueJob(user, id, "Service the car"))
        val back = fx.dao.getById(id)!!
        assertTrue(back.catalogueJob)
        assertEquals("Service the car", back.title)
        assertEquals(0, fx.dao.activeOwnCount())
        assertTrue(fx.events.forUuid(row.uuid).last().detail!!.contains("catalogue=restored"))
        // A second undo does nothing; an own Do can never be made a catalogue job.
        assertFalse(fx.commands.restoreCatalogueJob(user, id, "Service the car"))
        val own = fx.commands.add(user, "Milk", fx.clockMillis + 60_000L, 5)!!
        assertFalse(fx.commands.restoreCatalogueJob(user, own, "Milk"))
        assertFalse(fx.dao.getById(own)!!.catalogueJob)
    }

    @Test
    fun renamingOverTheLimitIsBlockedAndNothingIsSaved() = runBlocking {
        val fx = schedulerFixture()
        fx.paid = false
        val id = fx.commands.add(catalogue("car-service"), "Service the car", fx.clockMillis + 60_000L, 5)!!
        repeat(5) { fx.commands.add(user, "Mine $it", fx.clockMillis + 60_000L, 5) }
        val row = fx.dao.getById(id)!!
        assertEquals(EditResult.BLOCKED_BY_CAP, fx.commands.update(user, id, "Service the ute", row.dueAt, 5, null))
        assertEquals(row, fx.dao.getById(id))
        // Other edits to the job still save at the limit.
        assertEquals(EditResult.SAVED, fx.commands.update(user, id, row.title, row.dueAt + 60_000L, 5, null))
        assertTrue(fx.dao.getById(id)!!.catalogueJob)
        // Paid: the rename goes through.
        fx.paid = true
        assertEquals(EditResult.SAVED, fx.commands.update(user, id, "Service the ute", row.dueAt, 5, null))
        assertFalse(fx.dao.getById(id)!!.catalogueJob)
    }

    @Test
    fun aLateRestoreOfACatalogueJobIsNeverBlocked() = runBlocking {
        val fx = schedulerFixture()
        fx.paid = false
        val job = fx.commands.add(catalogue("car-service"), "Service the car", fx.clockMillis + 60_000L, 5)!!
        val mine = fx.commands.add(user, "Mine", fx.clockMillis + 60_000L, 5)!!
        fx.commands.delete(user, job)
        fx.commands.delete(user, mine)
        repeat(5) { fx.commands.add(user, "Own $it", fx.clockMillis + 60_000L, 5) }
        fx.clockMillis += SoftDelete.UNDO_WINDOW_MS + 1_000L
        assertEquals(RestoreResult.RESTORED, fx.commands.restore(user, job))
        assertEquals(RestoreResult.BLOCKED_BY_CAP, fx.commands.restore(user, mine))
    }

    @Test
    fun backupsCarryTheFlagAndOlderFilesUseTheMigrationRule() = runBlocking {
        val fx = schedulerFixture()
        val renamed = fx.commands.add(catalogue("car-service"), "Service the car", fx.clockMillis + 60_000L, 5)!!
        fx.commands.update(user, renamed, "Service the ute", fx.dao.getById(renamed)!!.dueAt, 5, null)
        val job = fx.commands.add(catalogue("home-smoke-alarm-test"), "Test the smoke alarm", fx.clockMillis + 60_000L, 5)!!
        val exported = fx.dao.all().map { it.toPortable() }
        assertEquals(listOf(false, true), exported.map { it.catalogueJob })
        val document = BackupDocument(1, BackupNames.APP_ID, "1.0", 50L, settings(), exported)
        val decoded = (BackupCodec.decode(BackupCodec.encode(document)) as BackupDecode.Ok).document
        assertEquals(exported, decoded.reminders)
        // The renamed job stays own even though its source is CATALOGUE.
        assertFalse(decoded.reminders[0].toReminder(0).catalogueJob)
        assertTrue(decoded.reminders[1].toReminder(0).catalogueJob)
        assertTrue(fx.dao.getById(job)!!.catalogueJob)

        // A file from before Spec 17 has no catalogueJob key: source decides.
        val old = BackupCodec.encode(document.copy(reminders = exported.map { it.copy(catalogueJob = null) }))
        assertFalse(old.contains("catalogueJob"))
        val oldRows = (BackupCodec.decode(old) as BackupDecode.Ok).document.reminders
        assertEquals(listOf(true, true), oldRows.map { it.isCatalogueJob() })
        val plain = PortableReminder("u", "Milk", 1L, 5, false, null, 1L, null, null, null, null, null, null, "STANDARD")
        assertFalse(plain.isCatalogueJob())
    }

    @Test
    fun everyPlaceThatCountsTheLimitAgrees() {
        val main = "src/main/java/com/evansappstudio/doapp"
        val scheduler = projectFile("$main/alarm/Scheduler.kt")
        // The add and restore checks count own Dos; activeCount() is never used for the cap.
        assertFalse(Regex("""blocksAdd\(\s*dao\(\)\.activeCount\(\)""").containsMatchIn(scheduler))
        assertTrue(scheduler.contains("activeOwnCount()"))
        val dao = projectFile("$main/data/ReminderDao.kt")
        assertTrue(dao.contains("catalogueJob = 0"))
        val agent = projectFile("$main/capture/AgentFunctions.kt")
        assertTrue(agent.contains("Stuff You Should Do jobs never count"))
        // The server never counts reminders; its fallback text says the same as the phone.
        val serverErrors = projectFile("../cloud/functions/src/core/errors.ts")
        assertTrue(serverErrors.contains("5 of the person's own active reminders (Stuff You Should Do jobs never count)"))
        val contract = projectFile("../cloud/CONTRACT.md")
        assertTrue(contract.contains("Stuff You Should Do (catalogue) jobs never count"))
        // The catalogue flows have no cap left.
        val picks = projectFile("$main/catalogue/Picks.kt")
        assertFalse(picks.contains("PRE_TICK_CAP"))
        assertFalse(picks.contains("freeSlots"))
        val strings = projectFile("src/main/res/values/strings.xml")
        assertTrue(strings.contains("5 of your own Dos free. Stuff You Should Do is always free."))
        assertTrue(strings.contains("This becomes one of your own Dos and counts towards your free 5."))
    }

    private fun settings() = PortableSettings(
        defaultNagMinutes = 5,
        snooze = SnoozeDue.DEFAULTS,
        quickTimes = QuickTimesSettings(QuickTimes.FACTORY, PostponeMode.AUTO),
        weekStart = WeekStart.MONDAY,
        parseDates = true,
        defaultAlertLevel = AlertLevel.STANDARD,
        repeatPromptMode = RepeatPromptMode.PROMPT,
    )

    private fun projectFile(relative: String): String {
        val candidates = listOf(File(relative), File("app/$relative"))
        val file = candidates.firstOrNull { it.isFile } ?: error("missing $relative from ${File(".").absolutePath}")
        return file.readText()
    }
}
