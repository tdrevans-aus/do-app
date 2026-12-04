package com.evansappstudio.doapp.catalogue

import com.evansappstudio.doapp.alarm.Actor
import com.evansappstudio.doapp.alarm.Origin
import com.evansappstudio.doapp.alarm.ReminderSource
import com.evansappstudio.doapp.alarm.schedulerFixture
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/** Spec 11b: schema 4, the rental inspection one-off, its due date and "already added". */
class Spec11bCatalogueTest {
    private val perth = ZoneId.of("Australia/Perth")
    private val rentalId = "renter-inspection-prep"

    private fun millis(date: LocalDate, time: LocalTime) = ZonedDateTime.of(date, time, perth).toInstant().toEpochMilli()

    // AT-1: the bundled asset is schema 4, nothing skipped, the rental item is a one-off.
    @Test
    fun at1AssetIsSchema4AndTheRentalInspectionIsAOneOff() {
        val parse = CatalogueParser.parse(bundledText())
        assertEquals(emptyList<String>(), parse.skipped)
        assertEquals(4, parse.catalogue.schema)
        val rental = parse.catalogue.item(rentalId)!!
        assertTrue(rental.oneOff)
        assertTrue(rental.needsDate)
        assertEquals(2, rental.remindDaysBefore)
        assertNull(rental.every)
        assertEquals(emptyList<String>(), rental.choices)
        assertFalse(FrequencyChoice.offers(rental))
        assertTrue(rental.version >= 3)
        assertEquals("Get ready for the rental inspection", rental.title)
        val interval = Regex("""\b(every|months?|yearly|weekly|3-month)\b""", RegexOption.IGNORE_CASE)
        assertFalse(rental.why, interval.containsMatchIn(rental.why))
        assertFalse(interval.containsMatchIn(rental.title))
        // Every other item still repeats with 3 to 5 choices including its default.
        parse.catalogue.items.filter { it.id != rentalId }.forEach { item ->
            assertFalse(item.id, item.oneOff)
            assertEquals(item.id, 0, item.remindDaysBefore)
            assertTrue(item.id, item.every != null && item.every in item.choices && item.choices.size in 3..5)
        }
        // The topic mate stays a repeating job.
        assertFalse(parse.catalogue.item("renter-condition-photos")!!.oneOff)
    }

    @Test
    fun at1ASchema3FileStillLoadsAndIgnoresOneOff() {
        val text = """
            { "schema": 3, "catalogueVersion": 3, "items": [
              { "id": "home-example-job", "version": 1, "category": "home",
                "title": "Example job", "why": "A test fixture.", "oneOff": true,
                "every": "year", "choices": ["year", "2years", "3years"],
                "repeatFrom": "COMPLETION", "suggestedTime": "09:00", "alertLevel": "NORMAL" }
            ] }
        """.trimIndent()
        val parse = CatalogueParser.parse(text)
        assertEquals(emptyList<String>(), parse.skipped)
        assertFalse(parse.catalogue.items.single().oneOff)
    }

    @Test
    fun aOneOffMustHaveADateAndNoFrequency() {
        fun item(extra: String) = """
            { "schema": 4, "catalogueVersion": 5, "items": [
              { "id": "home-example-job", "version": 1, "category": "home",
                "title": "Example job", "why": "A test fixture.", "oneOff": true, $extra
                "repeatFrom": "COMPLETION", "suggestedTime": "09:00", "alertLevel": "NORMAL" }
            ] }
        """.trimIndent()
        val ok = CatalogueParser.parse(item(""""needsDate": true, "remindDaysBefore": 3,"""))
        assertEquals(emptyList<String>(), ok.skipped)
        assertEquals(3, ok.catalogue.items.single().remindDaysBefore)
        assertEquals(1, CatalogueParser.parse(item("")).skipped.size)
        assertEquals(1, CatalogueParser.parse(item(""""needsDate": true, "every": "year", "choices": ["year", "2years", "3years"],""")).skipped.size)
        assertEquals(1, CatalogueParser.parse(item(""""needsDate": true, "remindDaysBefore": -1,""")).skipped.size)
    }

    // AT-2: due two days before the picked date at 09:00, no repeat.
    @Test
    fun at2OneOffIsDueTwoDaysBeforeWithNoRepeat() {
        val rental = CatalogueFilter.localise(bundled().item(rentalId)!!)
        val today = LocalDate.of(2026, 12, 4)
        val now = millis(today, LocalTime.of(14, 0))
        val inspection = today.plusDays(10)
        val plan = FirstDue.plan(listOf(rental), now, perth, mapOf(rentalId to inspection)).single()
        assertEquals(millis(inspection.minusDays(2), LocalTime.of(9, 0)), plan.dueAt)
        assertNull(plan.rule)
        // No date (cancelled): nothing is planned.
        assertEquals(emptyList<PlannedAdd>(), FirstDue.plan(listOf(rental), now, perth))
    }

    @Test
    fun at2ASoonDateIsNeverAlreadyOverdue() {
        val rental = CatalogueFilter.localise(bundled().item(rentalId)!!)
        val today = LocalDate.of(2026, 12, 4)
        // Tomorrow, picked at 07:00: today at 09:00 is still ahead.
        val early = millis(today, LocalTime.of(7, 0))
        assertEquals(
            millis(today, LocalTime.of(9, 0)),
            FirstDue.plan(listOf(rental), early, perth, mapOf(rentalId to today.plusDays(1))).single().dueAt,
        )
        // Tomorrow, picked at 14:00: in one hour.
        val late = millis(today, LocalTime.of(14, 0))
        assertEquals(
            late + 60 * 60 * 1000L,
            FirstDue.plan(listOf(rental), late, perth, mapOf(rentalId to today.plusDays(1))).single().dueAt,
        )
    }

    // AT-8: a Done one-off is not "added"; a repeating job still is when Done.
    @Test
    fun at8ADoneOneOffCanBePickedAgain() = runBlocking {
        val fx = schedulerFixture()
        val actions = CatalogueActions(commands = { fx.commands }, dao = { fx.dao }, events = { fx.events })
        val rental = CatalogueFilter.localise(bundled().item(rentalId)!!)
        val photos = CatalogueFilter.localise(bundled().item("renter-condition-photos")!!)
        val inspection = java.time.Instant.ofEpochMilli(fx.clockMillis).atZone(fx.zone).toLocalDate().plusDays(10)
        val plans = FirstDue.plan(listOf(rental, photos), fx.clockMillis, fx.zone, mapOf(rentalId to inspection))
        val ids = actions.add(plans, nagMinutes = null).ids
        assertEquals(setOf(rentalId, "renter-condition-photos"), actions.addedIds())
        ids.forEach { fx.commands.markDone(Origin(Actor.USER, ReminderSource.USER), it) }
        assertEquals(setOf("renter-condition-photos"), actions.addedIds())
        // A second add with a new date makes a new reminder.
        val again = FirstDue.plan(listOf(rental), fx.clockMillis, fx.zone, mapOf(rentalId to inspection.plusDays(30)))
        val second = actions.add(again, nagMinutes = null).ids.single()
        assertFalse(second in ids)
        assertEquals(setOf(rentalId, "renter-condition-photos"), actions.addedIds())
    }
}
