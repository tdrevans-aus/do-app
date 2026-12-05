package com.evansappstudio.doapp.ui

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.evansappstudio.doapp.alarm.ReminderSource
import com.evansappstudio.doapp.data.Reminder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.ZoneId

/** The labelled Done button on reminder cards, and the cards' source chips. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h1800dp")
class DoneButtonRenderTest {
    val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val chain: org.junit.rules.RuleChain = org.junit.rules.RuleChain.outerRule(object : org.junit.rules.ExternalResource() {
        override fun before() {
            val app = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
            shadowOf(app.packageManager).addActivityIfNotPresent(android.content.ComponentName(app, ComponentActivity::class.java))
        }
    }).around(compose)

    private val perth = ZoneId.of("Australia/Perth")
    private val now = 1_800_000_000_000L
    private val hour = 3_600_000L

    private fun reminder(id: Long, title: String, source: ReminderSource = ReminderSource.USER) = Reminder(
        id = id, uuid = "u$id", title = title, dueAt = now - hour, nagMinutes = null, createdAt = 0,
        source = source.name, catalogueJob = source == ReminderSource.CATALOGUE,
    )

    @Test
    fun cardShowsALabelledDoneButtonNotACheckbox() {
        val done = ArrayList<Long>()
        compose.setContent {
            DoLookTheme(dark = false) {
                TodayScreen(listOf(reminder(7, "Turn the pool hose off")), now, perth, false, onOpen = {}, onDone = { done += it })
            }
        }
        compose.onNodeWithText("Done").assertExists()
        compose.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Checkbox)).assertCountEquals(0)
        compose.onNodeWithContentDescription("Mark Turn the pool hose off done").assertHeightIsAtLeast(48.dp).performClick()
        compose.waitForIdle()
        assertEquals(listOf(7L), done)
    }

    @Test
    fun doneIsCalledOnceEvenIfTappedTwice() {
        val done = ArrayList<Long>()
        compose.setContent {
            DoLookTheme(dark = false) {
                TodayScreen(listOf(reminder(7, "Bins")), now, perth, false, onOpen = {}, onDone = { done += it })
            }
        }
        val button = compose.onNodeWithContentDescription("Mark Bins done")
        button.performClick()
        button.performClick()
        compose.waitForIdle()
        assertEquals(listOf(7L), done)
    }

    @Test
    fun doneWaitsForTheTickAnimationBeforeTheCardLeaves() {
        compose.mainClock.autoAdvance = false
        val done = ArrayList<Long>()
        compose.setContent {
            DoLookTheme(dark = false) {
                TodayScreen(listOf(reminder(7, "Bins")), now, perth, false, onOpen = {}, onDone = { done += it })
            }
        }
        compose.onNodeWithContentDescription("Mark Bins done").performClick()
        repeat(3) { compose.mainClock.advanceTimeByFrame() }
        compose.mainClock.advanceTimeBy(TICK_MS / 2L)
        assertTrue("card must stay while the tick draws", done.isEmpty())
        compose.mainClock.advanceTimeBy((TICK_MS / 2L) + (TICK_HOLD_MS / 2L))
        assertTrue("card must stay while the completed tick is held", done.isEmpty())
        compose.mainClock.advanceTimeBy(TICK_HOLD_MS.toLong())
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        assertEquals(listOf(7L), done)
    }

    @Test
    fun rowStaysOnTheCompletedTickThenLeavesTheList() {
        compose.mainClock.autoAdvance = false
        var items by mutableStateOf(listOf(reminder(7, "Bins")))
        compose.setContent {
            DoLookTheme(dark = false) {
                TodayScreen(items, now, perth, false, onOpen = {}, onDone = { id -> items = items.filter { it.id != id } })
            }
        }
        compose.onNodeWithText("Bins").assertExists()
        compose.onNodeWithContentDescription("Mark Bins done").performClick()
        repeat(3) { compose.mainClock.advanceTimeByFrame() }
        compose.mainClock.advanceTimeBy(300)
        compose.onNodeWithText("Bins").assertExists()
        compose.mainClock.advanceTimeBy(700)
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        compose.onNodeWithText("Bins").assertDoesNotExist()
    }

    @Test
    fun tappingDoneOnTwoRowsMarksBoth() {
        val done = ArrayList<Long>()
        compose.setContent {
            DoLookTheme(dark = false) {
                TodayScreen(
                    listOf(reminder(7, "Bins"), reminder(8, "Pool")),
                    now, perth, false, onOpen = {}, onDone = { done += it },
                )
            }
        }
        compose.onNodeWithContentDescription("Mark Bins done").performClick()
        compose.onNodeWithContentDescription("Mark Pool done").performClick()
        compose.waitForIdle()
        assertEquals(listOf(7L, 8L), done)
    }

    @Test
    fun tickHoldShortensWhenAnimationsAreOff() {
        assertEquals(TICK_HOLD_MS, tickHoldMs(1f))
        assertEquals(TICK_HOLD_MS, tickHoldMs(0.5f))
        assertEquals(TICK_HOLD_REDUCED_MS, tickHoldMs(0f))
    }

    @Test
    fun yourOwnRemindersHaveNoYouChipButCatalogueAndAssistantKeepTheirs() {
        assertFalse(hasSourceChip(ReminderSource.USER.name, catalogueJob = false))
        assertFalse(hasSourceChip(ReminderSource.SHARE.name, catalogueJob = false))
        assertFalse(hasSourceChip(ReminderSource.CATALOGUE.name, catalogueJob = false))
        assertTrue(hasSourceChip(ReminderSource.CATALOGUE.name, catalogueJob = true))
        assertTrue(hasSourceChip(ReminderSource.AGENT.name, catalogueJob = false))
        compose.setContent {
            DoLookTheme(dark = false) {
                TodayScreen(
                    listOf(reminder(1, "Mine"), reminder(2, "From the list", ReminderSource.CATALOGUE)),
                    now, perth, false, onOpen = {}, onDone = {},
                )
            }
        }
        compose.onAllNodesWithText("You").assertCountEquals(0)
        compose.onAllNodesWithText("Catalog").assertCountEquals(1)
    }
}
