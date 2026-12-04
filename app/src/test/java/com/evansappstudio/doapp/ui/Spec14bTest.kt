package com.evansappstudio.doapp.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.evansappstudio.doapp.alarm.ReminderSource
import com.evansappstudio.doapp.data.Reminder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.ZoneId
import java.time.ZonedDateTime

/** Spec 14b: Today is now and next, with no overdue count and no late-shaming words. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h2400dp")
class Spec14bTest {
    val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val chain: org.junit.rules.RuleChain = org.junit.rules.RuleChain.outerRule(object : org.junit.rules.ExternalResource() {
        override fun before() {
            val app = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
            org.robolectric.Shadows.shadowOf(app.packageManager).addActivityIfNotPresent(
                android.content.ComponentName(app, ComponentActivity::class.java),
            )
        }
    }).around(compose)

    private val perth: ZoneId = ZoneId.of("Australia/Perth")
    private val now = ZonedDateTime.of(2026, 11, 25, 14, 0, 0, 0, perth).toInstant().toEpochMilli()
    private val hour = 3_600_000L
    private val day = 24 * hour

    private fun reminder(id: Long, due: Long, nag: Int? = 5, title: String = "R$id", done: Boolean = false) =
        Reminder(id = id, uuid = "u$id", title = title, dueAt = due, nagMinutes = nag, createdAt = 0, source = ReminderSource.USER.name, isDone = done, doneAt = if (done) due else null)

    @Test
    fun comingUpIsOnlyTheNextReminderOrThoseSharingItsTime() {
        val list = listOf(
            reminder(1, now + 2 * day, title = "Day after"),
            reminder(2, now + day, title = "Tomorrow A"),
            reminder(3, now + day, title = "Tomorrow B"),
            reminder(4, now + 10 * day, title = "Far off"),
            reminder(5, now + hour, title = "Later"),
        )
        val groups = TodayGroups.of(list, now, perth)
        assertEquals(listOf(5L), groups.laterToday.map { it.id })
        assertEquals(listOf(2L, 3L), groups.comingUp.map { it.id })
        // All still lists every open reminder.
        assertEquals(5, AllList.filter(list, AllFilter.ACTIVE, "").size)
    }

    @Test
    fun aLongNowListFoldsWithNaggingRowsFirst() {
        val due = (1L..6L).map { reminder(it, now - it * hour, nag = if (it % 2 == 0L) 5 else null) }
        val fold = NowFold.of(due, now, expanded = false)
        assertEquals(NowFold.SHOWN, fold.shown.size)
        assertTrue(fold.shown.all { isNagging(it, now) })
        assertEquals(3, fold.folded.size)
        assertEquals(6, NowFold.of(due, now, expanded = true).shown.size)
        assertEquals(2, NowFold.of(due.take(2), now, expanded = false).shown.size)
    }

    @Test
    fun todayShowsNowWithNoCountAndExpandsTheFold() {
        val list = (1L..5L).map { reminder(it, now - it * hour, title = "Job $it") } + reminder(9, now + day, title = "Next one")
        compose.setContent {
            DoLookTheme(dark = false) { TodayScreen(list, now, perth, false, onOpen = {}, onDone = {}) }
        }
        compose.onNodeWithText("Now").assertExists()
        compose.onAllNodesWithText("Overdue").assertCountEquals(0)
        compose.onAllNodesWithText("5", substring = false).assertCountEquals(0)
        compose.onAllNodesWithText("Job", substring = true).assertCountEquals(3)
        compose.onNodeWithText("2 more still open").performClick()
        compose.onAllNodesWithText("Job", substring = true).assertCountEquals(5)
        compose.onNodeWithText("Next one").assertExists()
    }

    @Test
    fun noLateShamingWordsInStrings() {
        val xml = listOf(File("src/main/res/values/strings.xml"), File("app/src/main/res/values/strings.xml")).first { it.exists() }.readText()
        val values = Regex("<(string|item)[^>]*>(.*?)</\\1>", RegexOption.DOT_MATCHES_ALL).findAll(xml)
            .map { it.groupValues[2].replace("\\'", "'") }.toList()
        val banned = listOf("you're late", "You're late", "still not done", "Still not done", "overdue by", "Overdue by", "caught up", "%1\$d overdue", "%d overdue", "days late", "Overdue since")
        val offences = values.flatMap { v -> banned.filter { v.contains(it) }.map { "$v contains $it" } }
        assertEquals(emptyList<String>(), offences)
    }
}
