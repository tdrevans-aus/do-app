package com.evansappstudio.doapp.catalogue

import com.evansappstudio.doapp.alarm.Actor
import com.evansappstudio.doapp.alarm.EditResult
import com.evansappstudio.doapp.alarm.Origin
import com.evansappstudio.doapp.alarm.ReminderSource
import com.evansappstudio.doapp.alarm.SoftDelete
import com.evansappstudio.doapp.alarm.schedulerFixture
import com.evansappstudio.doapp.backup.PortableReminder
import com.evansappstudio.doapp.backup.toReminder
import com.evansappstudio.doapp.ui.AllFilter
import com.evansappstudio.doapp.ui.AllList
import com.evansappstudio.doapp.ui.RenamedJob
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The fixes for specs/17-QA-REPORT-APP.md findings 1, 2, 4 and 5, and the label change. */
class Spec17QaFixesTest {
    private val user = Origin(Actor.USER)
    private fun catalogueOrigin(id: String) = Origin(Actor.USER, ReminderSource.CATALOGUE, sourceId = id)
    private val asset by lazy {
        CatalogueParser.parse(projectFile("src/main/assets/catalogue/sysd.json").readText()).catalogue
    }

    // Finding 1: everywhere follows the flag, and Undo puts all of it back.
    @Test
    fun aRenamedJobIsOwnEverywhereAndUndoBringsItAllBack() = runBlocking {
        val fx = schedulerFixture()
        val actions = CatalogueActions(commands = { fx.commands }, dao = { fx.dao }, events = { fx.events })
        val live = fx.commands.add(catalogueOrigin("car-service"), "Service the car", fx.clockMillis + 120_000L, 5, templateId = "car-service")!!
        assertEquals(EditResult.SAVED, fx.commands.update(user, live, "Pay rent", fx.clockMillis + 120_000L, 5, null))
        assertFalse(AllList.filter(fx.dao.all(), AllFilter.CATALOGUE, "").any { it.id == live })
        assertFalse("car-service" in actions.addedIds())
        assertEquals(0, actions.remove("car-service"))
        assertNull(fx.dao.getById(live)!!.deletedAt)

        // Undo: back in the filter, added again, and removable from the Catalog tab.
        assertTrue(fx.commands.restoreCatalogueJob(user, live, "Service the car"))
        assertTrue(AllList.filter(fx.dao.all(), AllFilter.CATALOGUE, "").any { it.id == live })
        assertTrue("car-service" in actions.addedIds())
        assertTrue(actions.remove("car-service") >= 1)
        assertTrue(fx.dao.getById(live)!!.deletedAt != null)
    }

    @Test
    fun doneHistoryCountsOnlyCatalogueJobs() = runBlocking {
        val fx = schedulerFixture()
        val actions = CatalogueActions(commands = { fx.commands }, dao = { fx.dao }, events = { fx.events })
        val id = fx.commands.add(catalogueOrigin("car-service"), "Service the car", fx.clockMillis + 60_000L, 5, templateId = "car-service")!!
        fx.commands.update(user, id, "Pay rent", fx.clockMillis + 60_000L, 5, null)
        fx.commands.markDone(user, id)
        assertEquals(emptyList<String>(), actions.doneItemIds())
    }

    @Test
    fun theChipFilterAndEditWhyReadTheFlag() {
        val look = projectFile("src/main/java/com/evansappstudio/doapp/ui/DoLook.kt").readText()
        assertTrue(look.contains("fun SourceChip(source: String, catalogueJob: Boolean"))
        assertTrue(look.contains("catalogueJob -> CatalogueChip(modifier)"))
        assertTrue(projectFile("src/main/java/com/evansappstudio/doapp/ui/HomeScreens.kt").readText().contains("SourceChip(reminder.source, reminder.catalogueJob)"))
        val vm = projectFile("src/main/java/com/evansappstudio/doapp/ui/ReminderViewModel.kt").readText()
        assertTrue(vm.substringAfter("fun catalogueWhy(").substringBefore("}").contains("if (!reminder.catalogueJob) return null"))
    }

    // Finding 2: a backup can only mark a CATALOGUE row whose item is real.
    @Test
    fun aBackupCanOnlyKeepCatalogueStatusForARealCatalogueItem() {
        val row = PortableReminder(
            uuid = "u1", title = "Test the smoke alarms", dueAt = 1L, nagMinutes = 5, isDone = false, doneAt = null, createdAt = 1L,
            repeatInterval = null, repeatUnit = null, repeatFrom = null, repeatWeekDays = null, repeatMonthOn = null,
            patternDueAt = null, alertLevel = "STANDARD", source = ReminderSource.CATALOGUE.name,
            sourceId = "home-smoke-alarm-test", templateId = "home-smoke-alarm-test", catalogueJob = true,
        )
        val isItem = { id: String -> asset.item(id) != null }
        assertTrue(row.toReminder(0, isItem).catalogueJob)
        assertFalse(row.copy(sourceId = "made-up", templateId = "made-up").toReminder(0, isItem).catalogueJob)
        assertFalse(row.copy(sourceId = null, templateId = null).toReminder(0, isItem).catalogueJob)
        assertFalse(row.copy(source = ReminderSource.USER.name).toReminder(0, isItem).catalogueJob)
        assertFalse(row.copy(catalogueJob = false).toReminder(0, isItem).catalogueJob)
        // An older file (no key) follows the migration rule, with the same item check.
        assertTrue(row.copy(catalogueJob = null).toReminder(0, isItem).catalogueJob)
        assertFalse(row.copy(catalogueJob = null, sourceId = "made-up", templateId = null).toReminder(0, isItem).catalogueJob)
        val container = projectFile("src/main/java/com/evansappstudio/doapp/AppContainer.kt").readText()
        assertTrue(container.contains("catalogueItem = { id -> catalogue.catalogue.item(id) != null }"))
    }

    // Finding 4: the Undo window has a fixed deadline, so a restart counts down from it.
    @Test
    fun theRenameUndoWindowHasAFixedDeadline() {
        val job = RenamedJob.at(1L, "Service the car", "Pay rent", savedAt = 1_000_000L)
        assertEquals(1_000_000L + SoftDelete.UNDO_WINDOW_MS, job.undoUntil)
        assertEquals(SoftDelete.UNDO_WINDOW_MS, job.remainingMs(1_000_000L))
        // Rotating 20 seconds in leaves 10 seconds, not a fresh 30.
        assertEquals(SoftDelete.UNDO_WINDOW_MS - 20_000L, job.remainingMs(1_020_000L))
        assertEquals(0L, job.remainingMs(1_000_000L + SoftDelete.UNDO_WINDOW_MS + 1))
    }

    // Finding 5, decided: the import ticks everything on the list that can be added.
    @Test
    fun theImportTicksEverythingThePersonPickedThatCanBeAdded() {
        val ordinals = asset.items.mapNotNull { it.ordinal }.sorted()
        val added = setOf("home-safety-switch-test")
        val start = ImportStarts.start(ListPayload(2, listOf("home"), ordinals), asset, emptySet(), added)
        val expected = asset.items.filter { it.id !in added && !it.needsDate }.map { it.id }.toSet()
        assertEquals(expected, start.preTicked)
        // Non-leads and preTick=false items are ticked too.
        assertTrue(asset.items.any { !it.preTick && it.id in start.preTicked })
        assertTrue("home-smoke-alarm-expiry" in start.preTicked)
        assertFalse(asset.items.filter { it.needsDate }.any { it.id in start.preTicked })
    }

    // Catalogue labels: a non-US source names its country in brackets.
    @Test
    fun sourceLabelsNameTheCountryNotTheGovernment() {
        val labels = asset.topicSources.values.flatMap { topic -> topic.sources.map { it.label } }
        assertEquals(emptyList<String>(), labels.filter { it.contains("Government)") })
        assertTrue(labels.any { it.startsWith("Energy Made Easy (Australia):") })
        assertTrue(labels.any { it.startsWith("Moneysmart (Australia):") })
        assertNull(labels.firstOrNull { it.contains("Australian Government") })
    }

    private fun projectFile(relative: String): File {
        val candidates = listOf(File(relative), File("app/$relative"))
        return candidates.firstOrNull { it.isFile } ?: error("missing $relative from ${File(".").absolutePath}")
    }
}
