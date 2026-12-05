package com.evansappstudio.doapp.ui

import com.evansappstudio.doapp.alarm.Actor
import com.evansappstudio.doapp.alarm.EventType
import com.evansappstudio.doapp.alarm.Origin
import com.evansappstudio.doapp.alarm.QuickTimeSlot
import com.evansappstudio.doapp.alarm.QuickTimeUnit
import com.evansappstudio.doapp.alarm.QuickTimes
import com.evansappstudio.doapp.alarm.ReminderSource
import com.evansappstudio.doapp.alarm.RestoreResult
import com.evansappstudio.doapp.alarm.ShortcutAnchor
import com.evansappstudio.doapp.alarm.SnoozeDue
import com.evansappstudio.doapp.alarm.SnoozeKind
import com.evansappstudio.doapp.alarm.schedulerFixture
import com.evansappstudio.doapp.backup.BackupCodec
import com.evansappstudio.doapp.data.Reminder
import com.evansappstudio.doapp.data.RepeatFrom
import com.evansappstudio.doapp.data.RepeatRule
import com.evansappstudio.doapp.data.RepeatUnit
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale

/** Spec 14 logic under the new screens (no Android). */
class Spec14LogicTest {
    private val perth = ZoneId.of("Australia/Perth")
    private fun at(y: Int, mo: Int, d: Int, h: Int, mi: Int) = ZonedDateTime.of(y, mo, d, h, mi, 0, 0, perth).toInstant().toEpochMilli()
    private fun local(millis: Long) = Instant.ofEpochMilli(millis).atZone(perth).toLocalDateTime().toString()

    private fun reminder(
        id: Long,
        due: Long,
        source: ReminderSource = ReminderSource.USER,
        done: Boolean = false,
        nag: Int? = 5,
        repeat: Boolean = false,
        title: String = "R$id",
    ): Reminder {
        val base = Reminder(id = id, uuid = "u$id", title = title, dueAt = due, nagMinutes = nag, isDone = done, doneAt = if (done) due else null, createdAt = 0, source = source.name, catalogueJob = source == ReminderSource.CATALOGUE)
        return if (repeat) base.withRepeat(RepeatRule.of(1, RepeatUnit.DAY, RepeatFrom.DUE_DATE), due) else base
    }

    // --- AT-3 Today grouping -------------------------------------------------

    @Test
    fun at3TodayGroupsOverdueLaterTodayAndComingUp() {
        val now = at(2026, 11, 25, 14, 0)
        val list = listOf(
            reminder(1, at(2026, 11, 25, 9, 0)),
            reminder(2, at(2026, 11, 25, 18, 0)),
            reminder(3, at(2026, 11, 26, 9, 0)),
            reminder(4, at(2026, 11, 24, 9, 0), done = true),
            reminder(5, at(2026, 11, 20, 9, 0)),
            reminder(6, at(2026, 11, 25, 23, 59)),
        )
        val groups = TodayGroups.of(list, now, perth)
        assertEquals(listOf(5L, 1L), groups.now.map { it.id })
        assertEquals(listOf(2L, 6L), groups.laterToday.map { it.id })
        assertEquals(listOf(3L), groups.comingUp.map { it.id })
    }

    @Test
    fun at3NaggingOnlyWhenOverdueWithANagInterval() {
        val now = at(2026, 11, 25, 14, 0)
        assertTrue(isNagging(reminder(1, now - 60_000), now))
        assertFalse(isNagging(reminder(2, now - 60_000, nag = null), now))
        assertFalse(isNagging(reminder(3, now + 60_000), now))
        assertFalse(isNagging(reminder(4, now - 60_000, done = true), now))
    }

    // --- AT-4 All filters ----------------------------------------------------

    @Test
    fun at4EachFilterReturnsTheRightRows() {
        val list = listOf(
            reminder(1, 100, ReminderSource.USER),
            reminder(2, 200, ReminderSource.CATALOGUE, repeat = true),
            reminder(3, 300, ReminderSource.AGENT),
            reminder(4, 400, ReminderSource.CATALOGUE, done = true),
            reminder(5, 500, ReminderSource.SHARE, repeat = true, title = "Bins out"),
        )
        assertEquals(listOf(1L, 2L, 3L, 5L), AllList.filter(list, AllFilter.ACTIVE, "").map { it.id })
        assertEquals(listOf(2L, 5L), AllList.filter(list, AllFilter.REPEATING, "").map { it.id })
        assertEquals(listOf(2L), AllList.filter(list, AllFilter.CATALOGUE, "").map { it.id })
        assertEquals(listOf(3L), AllList.filter(list, AllFilter.ASSISTANT, "").map { it.id })
        assertEquals(listOf(4L), AllList.filter(list, AllFilter.DONE, "").map { it.id })
        assertEquals(listOf(5L), AllList.filter(list, AllFilter.ACTIVE, "bins").map { it.id })
        // Spec 17 section E: a renamed catalogue job is one of your own Dos, not in this filter.
        val renamed = list[1].copy(id = 6, title = "Pay rent", catalogueJob = false)
        assertEquals(listOf(2L), AllList.filter(list + renamed, AllFilter.CATALOGUE, "").map { it.id })
    }

    @Test
    fun at4FreeIndicatorOnlyForFreeUsers() {
        val list = listOf(reminder(1, 100), reminder(2, 200), reminder(3, 300, done = true))
        assertEquals(2 to 5, AllList.freeIndicator(list, subscribed = false))
        assertNull(AllList.freeIndicator(list, subscribed = true))
    }

    // --- AT-5 History and Undo ------------------------------------------------

    @Test
    fun at5HistoryIsPlainWordsNewestFirstFromTheEventLog() = runBlocking {
        val fx = schedulerFixture()
        val catalogue = Origin(Actor.USER, ReminderSource.CATALOGUE, "home-smoke-alarm-test")
        val due = fx.clockMillis + 60_000L
        val id = fx.commands.add(catalogue, "Test the smoke alarms", due, 5)!!
        var fire = due
        repeat(4) {
            fx.clockMillis = fire
            fx.scheduler.onFire(id, fire, fire)
            fire = fx.alarms.at(id)!!
        }
        fx.clockMillis += 1_000L
        fx.commands.snooze(Origin(Actor.NOTIFICATION), id, SnoozeDue.TEN_MINUTES_INDEX, SnoozeDue.TEN_MINUTES)
        fx.clockMillis += 60_000L
        fx.commands.markDone(Origin(Actor.USER), id)
        val row = fx.dao.getById(id)!!
        val lines = HistoryText.lines(fx.events.forReminder(row.uuid, 200), row)
        assertEquals(
            listOf("Done", "Snoozed 10 min", "Nagged 3 times", "First reminder went off", "Added from Stuff You Should Do"),
            lines.map { it.text },
        )
        assertEquals(lines.map { it.at }.sortedDescending(), lines.map { it.at })
    }

    @Test
    fun at5DeleteThenUndoWithin30SecondsRestores() = runBlocking {
        val fx = schedulerFixture()
        val user = Origin(Actor.USER)
        val id = fx.commands.add(user, "Bins", fx.clockMillis + 3_600_000L, 5)!!
        fx.commands.delete(user, id)
        assertTrue(fx.dao.getById(id)!!.deletedAt != null)
        assertNull(fx.alarms.at(id))
        fx.clockMillis += 29_000L
        assertEquals(RestoreResult.RESTORED, fx.commands.restore(user, id))
        assertNull(fx.dao.getById(id)!!.deletedAt)
        assertTrue(fx.alarms.at(id) != null)
        assertEquals(30_000L, com.evansappstudio.doapp.alarm.SoftDelete.UNDO_WINDOW_MS)
        val uuid = fx.dao.getById(id)!!.uuid
        assertEquals(listOf(EventType.RESTORED.name, EventType.DELETED.name), fx.events.forReminder(uuid, 2).map { it.type })
    }

    @Test
    fun at5SnoozeSpansReadPlainly() {
        assertEquals("10 min", HistoryText.span(600_000L))
        assertEquals("1 hr", HistoryText.span(3_600_000L))
        assertEquals("3 hr", HistoryText.span(3 * 3_600_000L))
        assertEquals("1 day", HistoryText.span(24 * 3_600_000L))
    }

    // --- AT-7 Time shortcuts ---------------------------------------------------

    @Test
    fun at7DosDefaultsLandWhereTheySay() {
        val wednesdayMorning = at(2026, 11, 25, 8, 15) // a Wednesday
        val due = wednesdayMorning + 5 * 60_000L
        fun land(index: Int, now: Long) = local(QuickTimes.apply(QuickTimes.FACTORY[index], due, now, perth, QuickTimes.DEFAULT_POSTPONE))
        assertEquals("2026-11-25T09:15", land(0, wednesdayMorning))
        assertEquals("2026-11-25T19:00", land(1, wednesdayMorning))
        assertEquals("2026-11-26T09:00", land(2, wednesdayMorning))
        assertEquals("2026-11-28T09:00", land(3, wednesdayMorning))
        assertEquals("2026-11-30T09:00", land(4, wednesdayMorning))
    }

    @Test
    fun at7TonightAfter7pmIsTomorrowAndSaysSo() {
        val tonight = QuickTimes.FACTORY[1]
        val before = at(2026, 11, 25, 18, 59)
        val exactly = at(2026, 11, 25, 19, 0)
        val after = at(2026, 11, 25, 21, 30)
        assertEquals("2026-11-25T19:00", local(QuickTimes.apply(tonight, after, before, perth, QuickTimes.DEFAULT_POSTPONE)))
        assertEquals("2026-11-26T19:00", local(QuickTimes.apply(tonight, after, exactly, perth, QuickTimes.DEFAULT_POSTPONE)))
        assertEquals("2026-11-26T19:00", local(QuickTimes.apply(tonight, after, after, perth, QuickTimes.DEFAULT_POSTPONE)))
        assertEquals("Tonight 7 pm", QuickTimes.label(tonight, false, Locale.US, before, perth))
        assertEquals("Tomorrow 7 pm", QuickTimes.label(tonight, false, Locale.US, after, perth))
        assertEquals("Tomorrow 19:00", QuickTimes.label(tonight, true, Locale.US, after, perth))
    }

    @Test
    fun at7SaturdayMorningOnASaturday() {
        val saturday = QuickTimes.FACTORY[3]
        val early = at(2026, 11, 28, 7, 30) // Saturday
        val late = at(2026, 11, 28, 10, 0)
        assertEquals("2026-11-28T09:00", local(QuickTimes.apply(saturday, early, early, perth, QuickTimes.DEFAULT_POSTPONE)))
        assertEquals("2026-12-05T09:00", local(QuickTimes.apply(saturday, late, late, perth, QuickTimes.DEFAULT_POSTPONE)))
        val sunday = at(2026, 11, 29, 9, 0)
        assertEquals("2026-12-05T09:00", local(QuickTimes.apply(saturday, sunday, sunday, perth, QuickTimes.DEFAULT_POSTPONE)))
        val mondayNextWeek = QuickTimes.FACTORY[4]
        assertEquals("2026-11-30T09:00", local(QuickTimes.apply(mondayNextWeek, sunday, sunday, perth, QuickTimes.DEFAULT_POSTPONE)))
        val monday = at(2026, 11, 30, 8, 0)
        assertEquals("2026-12-07T09:00", local(QuickTimes.apply(mondayNextWeek, monday, monday, perth, QuickTimes.DEFAULT_POSTPONE)))
    }

    @Test
    fun at7InAnHourCountsFromNowEvenWhenTheDraftIsLater() {
        val now = at(2026, 11, 25, 8, 0)
        val draftNextWeek = at(2026, 12, 2, 8, 0)
        assertEquals("2026-11-25T09:00", local(QuickTimes.apply(QuickTimes.FACTORY[0], draftNextWeek, now, perth, QuickTimes.DEFAULT_POSTPONE)))
        assertEquals("In an hour", QuickTimes.label(QuickTimes.FACTORY[0], false, Locale.US))
    }

    @Test
    fun at7CustomisedShortcutsKeepTheirAnchorThroughABackup() {
        val custom = QuickTimeSlot(SnoozeKind.AT_TIME, 17 * 60 + 30, QuickTimeUnit.MINUTE, ShortcutAnchor.FRIDAY)
        assertEquals("Friday evening", QuickTimes.label(custom, false, Locale.US))
        assertFalse(QuickTimeSlot(SnoozeKind.FROM_NOW, -1, QuickTimeUnit.HOUR, ShortcutAnchor.NOW).isValid())
        assertFalse(QuickTimeSlot(SnoozeKind.AT_TIME, 60, QuickTimeUnit.MINUTE, ShortcutAnchor.NOW).isValid())
        val slots = QuickTimes.FACTORY.toMutableList().also { it[2] = custom }
        val settings = com.evansappstudio.doapp.backup.PortableSettings(
            defaultNagMinutes = 5,
            snooze = SnoozeDue.DEFAULTS,
            quickTimes = com.evansappstudio.doapp.alarm.QuickTimesSettings(slots, com.evansappstudio.doapp.alarm.PostponeMode.AUTO),
            weekStart = com.evansappstudio.doapp.data.WeekStart.MONDAY,
            parseDates = true,
            defaultAlertLevel = com.evansappstudio.doapp.alarm.AlertLevel.STANDARD,
            repeatPromptMode = com.evansappstudio.doapp.data.RepeatPromptMode.PROMPT,
        )
        val document = com.evansappstudio.doapp.backup.BackupDocument(
            schemaVersion = com.evansappstudio.doapp.backup.BackupNames.SCHEMA_VERSION,
            appId = com.evansappstudio.doapp.backup.BackupNames.APP_ID,
            appVersionName = "1.0",
            exportedAt = 1L,
            settings = settings,
            reminders = emptyList(),
        )
        val decoded = BackupCodec.decode(BackupCodec.encode(document))
        assertEquals(slots, (decoded as com.evansappstudio.doapp.backup.BackupDecode.Ok).document.settings.quickTimes.slots)
        // A Spec 3 backup (no anchor field) reads as DRAFT.
        val old = BackupCodec.encode(document).replace(Regex(",?\\s*\"anchor\"\\s*:\\s*\"[A-Z_]+\""), "")
        val oldSlots = (BackupCodec.decode(old) as com.evansappstudio.doapp.backup.BackupDecode.Ok).document.settings.quickTimes.slots
        assertTrue(oldSlots.all { it.anchor == ShortcutAnchor.DRAFT })
    }

    // --- AT-8 Stop sound ---------------------------------------------------------

    @Test
    fun at8StopSoundStopsTheRingingAndKeepsTheNextNagScheduled() = runBlocking {
        val fx = schedulerFixture()
        val due = fx.clockMillis + 60_000L
        val id = fx.commands.add(Origin(Actor.USER), "Bins", due, 5, alertLevel = com.evansappstudio.doapp.alarm.AlertLevel.PROMINENT)!!
        fx.clockMillis = due
        fx.scheduler.onFire(id, due, due)
        // Stop sound a little after it starts ringing, as the alarm screen and the notification do.
        fx.clockMillis = due + 45_000L
        fx.commands.stopAlert(Origin(Actor.NOTIFICATION), id)
        val row = fx.dao.getById(id)!!
        assertFalse(row.isDone)
        assertEquals(fx.clockMillis + 5 * 60_000L, fx.alarms.at(id))
        assertEquals(fx.clockMillis + 5 * 60_000L, fx.mirror.get(id)!!.nextFireAt)
        assertEquals(EventType.ALERT_STOPPED.name, fx.events.forReminder(row.uuid, 1).single().type)
        // The next nag fires and rings again; only Done ends it.
        fx.clockMillis = fx.alarms.at(id)!!
        val before = fx.alerts.shown.size
        fx.scheduler.onFire(id, fx.clockMillis, fx.clockMillis)
        assertEquals(before + 1, fx.alerts.shown.size)
        fx.commands.markDone(Origin(Actor.NOTIFICATION), id)
        assertTrue(fx.dao.getById(id)!!.isDone)
    }

    // --- AT-9 Dark theme contrast --------------------------------------------------

    @Test
    fun at9EveryTextTokenPasses45To1InLightAndDark() {
        for (palette in listOf(DoPalette.Light, DoPalette.Dark)) {
            val failing = palette.textPairs().filter { (_, pair) -> DoContrast.ratio(pair.first, pair.second) < 4.5 }
                .map { (name, pair) -> "${if (palette.dark) "dark" else "light"} $name %.2f".format(DoContrast.ratio(pair.first, pair.second)) }
            assertEquals(emptyList<String>(), failing)
        }
        assertTrue(DoPalette.Dark.dark && !DoPalette.Light.dark)
        assertTrue(DoPalette.Dark.textPairs().keys == DoPalette.Light.textPairs().keys)
        // The checker itself: black on white is 21:1 and the design's secondary grey passes on ground.
        assertEquals(21.0, DoContrast.ratio(androidx.compose.ui.graphics.Color.Black, androidx.compose.ui.graphics.Color.White), 0.01)
        assertTrue(DoContrast.ratio(androidx.compose.ui.graphics.Color(0xFF9CA3AF), androidx.compose.ui.graphics.Color.White) < 4.5)
    }

    @Test
    fun nextDueDayUsesTomorrowWeekdayOrDate() {
        val now = at(2026, 11, 25, 14, 0)
        val us = Locale.US
        assertEquals("Tomorrow", nextDueDay(at(2026, 11, 26, 9, 0), now, perth, us))
        assertEquals("Saturday", nextDueDay(at(2026, 11, 28, 9, 0), now, perth, us))
        assertEquals("Wed 2 Dec", nextDueDay(at(2026, 12, 2, 9, 0), now, perth, us))
        assertEquals("Mon 1 Feb 2027", nextDueDay(at(2027, 2, 1, 9, 0), now, perth, us))
    }

    @Test
    fun noneDueTodayIgnoresComingUpItems() {
        val now = at(2026, 11, 25, 14, 0)
        val onlyComing = TodayGroups.of(listOf(reminder(1, at(2026, 11, 26, 9, 0))), now, perth)
        assertTrue(onlyComing.noneDueToday)
        assertFalse(onlyComing.isEmpty)
        val laterToday = TodayGroups.of(listOf(reminder(1, at(2026, 11, 25, 18, 0))), now, perth)
        assertFalse(laterToday.noneDueToday)
        val empty = TodayGroups.of(emptyList(), now, perth)
        assertTrue(empty.noneDueToday)
        assertTrue(empty.isEmpty)
    }

    @Test
    fun tabBarAndMainActivityHandleEdgeToEdgeInsets() {
        fun read(vararg paths: String) = paths.map(::File).first { it.isFile }.readText()
        val tabs = read("src/main/java/com/evansappstudio/doapp/ui/DoLook.kt", "app/src/main/java/com/evansappstudio/doapp/ui/DoLook.kt")
        val activity = read("src/main/java/com/evansappstudio/doapp/MainActivity.kt", "app/src/main/java/com/evansappstudio/doapp/MainActivity.kt")
        assertTrue(tabs.contains("navigationBarsPadding()"))
        assertTrue(activity.contains("enableEdgeToEdge()"))
    }
}
