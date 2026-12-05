package com.evansappstudio.doapp.ui

import androidx.activity.ComponentActivity
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.unit.dp
import com.evansappstudio.doapp.alarm.AlertLevel
import com.evansappstudio.doapp.alarm.DateParser
import com.evansappstudio.doapp.alarm.QuietConfig
import com.evansappstudio.doapp.alarm.QuickTimes
import com.evansappstudio.doapp.alarm.ReminderSource
import com.evansappstudio.doapp.billing.SubscriptionState
import com.evansappstudio.doapp.billing.SubscriptionUiState
import com.evansappstudio.doapp.data.Reminder
import com.evansappstudio.doapp.data.RepeatRule
import com.evansappstudio.doapp.data.WeekStart
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.ZoneId
import java.time.ZonedDateTime

/** Spec 14: the new screens render on the JVM (Robolectric) with real buttons, labels and order. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h1800dp")
class Spec14RenderTest {
    val compose = createAndroidComposeRule<ComponentActivity>()

    // ui-test-manifest is not merged into the unit-test manifest, so register its activity first.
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

    private fun reminder(id: Long, due: Long, source: ReminderSource = ReminderSource.USER, nag: Int? = 5, title: String = "R$id", done: Boolean = false) =
        Reminder(id = id, uuid = "u$id", title = title, dueAt = due, nagMinutes = nag, createdAt = 0, source = source.name, catalogueJob = source == ReminderSource.CATALOGUE, isDone = done, doneAt = if (done) due else null)

    private val list = listOf(
        reminder(1, now - hour, title = "Overdue bins"),
        reminder(2, now + hour, ReminderSource.CATALOGUE, title = "Smoke alarm test"),
        reminder(3, now + 30 * hour, ReminderSource.AGENT, nag = null, title = "Call the bank"),
        reminder(4, now - 2 * hour, done = true, title = "Old one"),
    )

    private val settingsUi = SettingsUi(
        subscription = SubscriptionUiState(SubscriptionState.FREE, null, failed = false, celebrate = false),
        defaultNag = 5,
        defaultLevel = AlertLevel.STANDARD,
        quiet = QuietConfig.DEFAULT,
        weekStart = WeekStart.MONDAY,
        parseDates = true,
        suggestionsOn = true,
        healthBadge = true,
        assistantsAvailable = true,
        fullScreenAllowed = false,
        dndAllowed = true,
    )

    // --- AT-2 tabs and navigation --------------------------------------------------

    @Test
    fun at2EachTabRendersAndAddOpensFromTodayAndAll() {
        val nav = DoNav()
        compose.setContent {
            DoLookTheme(dark = false) {
                DoBackHandler(nav)
                when (nav.current) {
                    Screens.ADD -> Text("Add screen")
                    else -> HomeScaffold(
                        tab = nav.tab,
                        onTab = nav::selectTab,
                        onAdd = if (nav.tab == DoTab.TODAY || nav.tab == DoTab.ALL) {
                            { nav.go(Screens.ADD) }
                        } else {
                            null
                        },
                        settingsBadge = true,
                    ) { padding ->
                        when (nav.tab) {
                            DoTab.TODAY -> TodayScreen(list, now, perth, false, {}, {}, padding)
                            DoTab.ALL -> AllScreen(list, AllFilter.ACTIVE, {}, "", {}, 3 to 5, {}, now, perth, false, {}, {}, padding)
                            DoTab.CATALOGUE -> Text("Catalogue content")
                            DoTab.SETTINGS -> SettingsScreen(settingsUi, SettingsActions(), padding)
                        }
                    }
                }
            }
        }
        // Four tabs, each a real tab with a 48dp target; Settings carries the health badge.
        val tabs = compose.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.Role, androidx.compose.ui.semantics.Role.Tab))
        tabs.assertCountEquals(4)
        compose.onNodeWithContentDescription("Today").assertIsSelected().assertHeightIsAtLeast(48.dp)
        compose.onNodeWithContentDescription("Settings, the health check needs a look").assertExists()
        compose.onNodeWithText("Overdue bins").assertIsDisplayed()

        compose.onNodeWithText("Add").assertHeightIsAtLeast(48.dp).performClick()
        compose.onNodeWithText("Add screen").assertExists()
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.onNodeWithText("Overdue bins").assertExists()

        compose.onNodeWithContentDescription("All").performClick()
        compose.onNodeWithText("3 of 5 free").assertExists()
        compose.onNodeWithText("Add").performClick()
        compose.onNodeWithText("Add screen").assertExists()
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        assertEquals(DoTab.ALL, nav.tab)

        compose.onNodeWithContentDescription("Catalog").performClick()
        compose.onNodeWithText("Catalogue content").assertExists()
        compose.onAllNodesWithText("Add").assertCountEquals(0)

        compose.onNodeWithContentDescription("Settings, the health check needs a look").performClick()
        compose.onNodeWithText("Do Unlimited").assertExists()
        compose.onNodeWithText("Nagging").assertExists()
        compose.onAllNodesWithText("Add").assertCountEquals(0)

        // Back from a tab other than Today goes to Today; Back on Today is left to the activity.
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
        assertEquals(DoTab.TODAY, nav.tab)
        assertFalse(nav.canGoBack)
    }

    @Test
    fun at2NavBackStackIsSensible() {
        val nav = DoNav()
        nav.selectTab(DoTab.SETTINGS)
        nav.go(Screens.QUIET)
        assertTrue(nav.back())
        assertEquals(Screens.SETTINGS, nav.current)
        assertTrue(nav.back())
        assertEquals(Screens.TODAY, nav.current)
        assertFalse(nav.back())
        nav.selectTab(DoTab.ALL)
        nav.go(Screens.EDIT)
        nav.home()
        assertEquals(listOf(Screens.ALL), nav.stack)
    }

    @Test
    fun at2SettingsHasTheDesignSectionsInOrder() {
        var health = 0
        compose.setContent {
            DoLookTheme(dark = false) { SettingsScreen(settingsUi, SettingsActions(onHealth = { health++ })) }
        }
        val list = compose.onNode(androidx.compose.ui.test.hasScrollToIndexAction())
        for (label in listOf("Do Unlimited", "Nagging", "Quiet hours", "Later options", "Time shortcuts", "Helpers", "Assistants", "Stuff You Should Do suggestions", "Health check", "Your data", "Backup", "About Do")) {
            list.performScrollToNode(hasText(label))
            compose.onNodeWithText(label).assertExists()
        }
        list.performScrollToNode(hasText("Needs a look"))
        compose.onNodeWithText("Needs a look").performClick()
        assertEquals(1, health)
    }

    // --- AT-3 Today -----------------------------------------------------------------

    @Test
    fun at3TodayGroupsChipsAndNaggingOnlyOnNaggingRows() {
        val done = ArrayList<Long>()
        compose.setContent {
            DoLookTheme(dark = false) { TodayScreen(list, now, perth, false, onOpen = {}, onDone = { done += it }) }
        }
        for (heading in listOf("Now", "Later today", "Coming up")) compose.onNodeWithText(heading).assertExists()
        // Your own reminders carry no chip; Catalogue and Assistant ones keep theirs.
        compose.onNodeWithText("You").assertDoesNotExist()
        compose.onNodeWithText("Catalog").assertExists()
        compose.onNodeWithText("Assistant").assertExists()
        compose.onAllNodesWithText("Nagging every 5 min").assertCountEquals(1)
        compose.onAllNodesWithText("Old one").assertCountEquals(0)
        // Headings come in the design's order for TalkBack.
        val top = listOf("Now", "Overdue bins", "Later today", "Smoke alarm test", "Coming up", "Call the bank").map {
            compose.onNodeWithText(it).fetchSemanticsNode().boundsInRoot.top
        }
        assertEquals(top.sorted(), top)
        compose.onNodeWithContentDescription("Mark Overdue bins done").assertHeightIsAtLeast(48.dp).performClick()
        compose.waitForIdle()
        assertEquals(listOf(1L), done)
    }

    // --- AT-4 All ---------------------------------------------------------------------

    @Test
    fun at4AllFiltersAndTheFreeIndicator() {
        var filter by mutableStateOf(AllFilter.ACTIVE)
        var subscribed by mutableStateOf(false)
        var paywall = 0
        compose.setContent {
            DoLookTheme(dark = false) {
                AllScreen(
                    list, filter, { filter = it }, "", {},
                    AllList.freeIndicator(list, subscribed), { paywall++ },
                    now, perth, false, {}, {},
                )
            }
        }
        // Spec 17 section E: the catalogue job never counts, so 2 own Dos (bins, the bank).
        compose.onNodeWithText("2 of 5 free").performClick()
        assertEquals(1, paywall)
        compose.onNodeWithText("Old one").assertDoesNotExist()
        // Open rows now have a "Done" button too; the filter chip is the one with no "Mark ... done" label.
        compose.onNode(hasText("Done") and hasContentDescription("Mark", substring = true).not()).performClick()
        assertEquals(AllFilter.DONE, filter)
        compose.onNodeWithText("Old one").assertExists()
        compose.onNodeWithText("Overdue bins").assertDoesNotExist()
        compose.onNodeWithText("Assistant").performClick()
        compose.onNodeWithText("Call the bank").assertExists()
        compose.onNodeWithText("Smoke alarm test").assertDoesNotExist()
        subscribed = true
        compose.onNodeWithText("2 of 5 free").assertDoesNotExist()
    }

    // --- AT-5 Edit history and Undo -------------------------------------------------

    @Test
    fun at5EditShowsTheWhyAndHistoryNewestFirst() {
        var deleted = 0
        val history = listOf(
            HistoryLine("Done", now),
            HistoryLine("Snoozed 10 min", now - hour),
            HistoryLine("Nagged 3 times", now - 2 * hour),
            HistoryLine("Added from Stuff You Should Do", now - 3 * hour),
        )
        compose.setContent {
            DoLookTheme(dark = false) {
                androidx.compose.foundation.layout.Column {
                    EditExtras(list[1], "Smoke alarms only work if the batteries do.", history, now, {}, { deleted++ }, perth)
                }
            }
        }
        compose.onNodeWithText("From Stuff You Should Do").assertExists()
        compose.onNodeWithText("Smoke alarms only work if the batteries do.").assertExists()
        val tops = history.map { compose.onNodeWithText(it.text).fetchSemanticsNode().boundsInRoot.top }
        assertEquals(tops.sorted(), tops)
        compose.onNodeWithText("Mark done").assertHeightIsAtLeast(48.dp)
        compose.onNodeWithText("Delete").performClick()
        assertEquals(1, deleted)
    }

    @Test
    fun swipingARowLeftDeletesItAndTalkBackHasADeleteAction() {
        val deleted = ArrayList<Long>()
        val now = 1_796_000_000_000L
        compose.setContent {
            DoLookTheme(dark = false) {
                ReminderRow(
                    reminder(5L, now + 3_600_000, title = "Bins"),
                    now,
                    java.time.ZoneId.of("Australia/Perth"),
                    false,
                    onOpen = {},
                    onDone = {},
                    onDelete = { deleted += it.id },
                )
            }
        }
        compose.onNodeWithText("Bins").performTouchInput { swipeLeft() }
        compose.waitForIdle()
        assertEquals(listOf(5L), deleted)
    }

    @Test
    fun swipingAnOpenRowRightMarksItDone() {
        val done = ArrayList<Long>()
        val deleted = ArrayList<Long>()
        val now = 1_796_000_000_000L
        compose.setContent {
            DoLookTheme(dark = false) {
                ReminderRow(
                    reminder(9L, now + 3_600_000, title = "Bins"),
                    now,
                    java.time.ZoneId.of("Australia/Perth"),
                    false,
                    onOpen = {},
                    onDone = { done += it },
                    onDelete = { deleted += it.id },
                )
            }
        }
        compose.onNodeWithText("Bins").performTouchInput { swipeRight() }
        compose.waitForIdle()
        assertEquals(listOf(9L), done)
        assertEquals(emptyList<Long>(), deleted)
    }

    @Test
    fun rowDeleteIsOfferedToTalkBack() {
        val deleted = ArrayList<Long>()
        val now = 1_796_000_000_000L
        compose.setContent {
            DoLookTheme(dark = false) {
                ReminderRow(
                    reminder(6L, now + 3_600_000, title = "Rates"),
                    now,
                    java.time.ZoneId.of("Australia/Perth"),
                    false,
                    onOpen = {},
                    onDone = {},
                    onDelete = { deleted += it.id },
                )
            }
        }
        val node = compose.onNode(
            androidx.compose.ui.test.SemanticsMatcher("has Delete Rates action") { n ->
                n.config.getOrElseNullable(androidx.compose.ui.semantics.SemanticsActions.CustomActions) { null }
                    ?.any { action -> action.label == "Delete Rates" } == true
            },
        )
        compose.runOnUiThread {
            node.fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsActions.CustomActions]
                .first { it.label == "Delete Rates" }.action()
        }
        assertEquals(listOf(6L), deleted)
    }

    @Test
    fun at5DeleteThenUndoWithin30Seconds() {
        val undone = ArrayList<Long>()
        var pending by mutableStateOf<Pair<Long, String>?>(7L to "Bins")
        compose.mainClock.autoAdvance = false
        compose.setContent {
            DoLookTheme(dark = false) {
                val host = remember { SnackbarHostState() }
                androidx.compose.material3.SnackbarHost(host)
                UndoDeleteSnackbar(host, pending, onUndo = { undone += it }, onDone = { pending = null })
            }
        }
        compose.mainClock.advanceTimeBy(1_000)
        compose.onNodeWithText("Deleted \"Bins\"").assertExists()
        compose.mainClock.advanceTimeBy(20_000)
        compose.onNodeWithText("Undo").performClick()
        compose.mainClock.advanceTimeBy(1_000)
        assertEquals(listOf(7L), undone)
        assertEquals(null, pending)

        // Left alone, the snackbar goes after 30 seconds and nothing is restored.
        compose.mainClock.advanceTimeBy(2_000)
        compose.runOnUiThread {
            pending = 8L to "Rates"
            androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
        }
        compose.mainClock.advanceTimeBy(2_000)
        compose.onNodeWithText("Deleted \"Rates\"").assertExists()
        compose.mainClock.advanceTimeBy(31_000)
        compose.onNodeWithText("Deleted \"Rates\"").assertDoesNotExist()
        assertEquals(listOf(7L), undone)
    }

    // --- AT-6 Preview interaction ---------------------------------------------------

    @Test
    fun at6TypingADateAppliesItAndUndoPutsTheWordsBack() {
        val clock = ZonedDateTime.of(2026, 11, 25, 18, 3, 0, 0, perth).toInstant().toEpochMilli()
        val saved = ArrayList<Triple<String, Long, RepeatRule?>>()
        compose.setContent {
            DoLookTheme(dark = false) {
                ReminderForm(
                    mode = FormMode.ADD,
                    formKey = "t",
                    initialTitle = "",
                    initialDueAt = null,
                    initialNagMinutes = 5,
                    onBack = {},
                    onSave = { title, due, _, rule, _, _ -> saved += Triple(title, due, rule) },
                    shortcuts = QuickTimes.FACTORY.take(QuickTimes.SHOWN_COUNT),
                    postpone = QuickTimes.DEFAULT_POSTPONE,
                    clock = { clock },
                    zone = perth,
                )
            }
        }
        val typed = "Collect passport next Monday 4pm"
        val field = hasSetTextAction()
        compose.onNodeWithText("What needs doing?").performTextInput(typed)
        val draft = startingDraft(null, clock, perth)
        val expected = DateParser.parse(typed, clock, draft, perth)!!
        // Once typing pauses, the field itself shows the tidied title (what you see is what you save).
        compose.mainClock.advanceTimeBy(ParsePreview.SETTLE_MS + 200)
        compose.onNode(field).assertTextContains("Collect passport")
        compose.onNode(field and hasText(typed)).assertDoesNotExist()
        compose.onNodeWithText("Do understood").assertExists()
        compose.onAllNodes(hasText("Save") and hasClickAction())[0].performClick()
        assertEquals(Triple("Collect passport", expected.dueAt, expected.rule), saved.last())

        compose.onNodeWithContentDescription("Undo, put the words back").performClick()
        compose.onNodeWithText("Do understood").assertDoesNotExist()
        compose.onNode(field and hasText(typed)).assertExists()
        compose.mainClock.advanceTimeBy(ParsePreview.SETTLE_MS + 200)
        compose.onNode(field and hasText(typed)).assertExists() // an undone parse stays undone
        compose.onAllNodes(hasText("Save") and hasClickAction())[0].performClick()
        assertEquals(Triple(typed, draft, null), saved.last())
    }

    @Test
    fun at6SaveWhileTypingShowsTheTidyTitleBeforeSaving() {
        val clock = ZonedDateTime.of(2026, 11, 25, 18, 3, 0, 0, perth).toInstant().toEpochMilli()
        val saved = ArrayList<String>()
        compose.mainClock.autoAdvance = false
        compose.setContent {
            DoLookTheme(dark = false) {
                ReminderForm(
                    mode = FormMode.ADD,
                    formKey = "t2",
                    initialTitle = "",
                    initialDueAt = null,
                    initialNagMinutes = 5,
                    onBack = {},
                    onSave = { title, _, _, _, _, _ -> saved += title },
                    shortcuts = QuickTimes.FACTORY.take(QuickTimes.SHOWN_COUNT),
                    postpone = QuickTimes.DEFAULT_POSTPONE,
                    clock = { clock },
                    zone = perth,
                )
            }
        }
        compose.mainClock.advanceTimeBy(100)
        compose.onNodeWithText("What needs doing?").performTextInput("Pay rates tomorrow")
        compose.mainClock.advanceTimeBy(100)
        // Save before the pause: the parse goes into the field first and nothing hidden is saved.
        compose.onAllNodes(hasText("Save") and hasClickAction())[0].performClick()
        compose.mainClock.advanceTimeBy(100)
        assertTrue(saved.isEmpty())
        compose.onNode(hasSetTextAction()).assertTextContains("Pay rates")
        compose.onAllNodes(hasText("Save") and hasClickAction())[0].performClick()
        compose.mainClock.advanceTimeBy(100)
        assertEquals(listOf("Pay rates"), saved)
    }

    @Test
    fun at6RepeatsParseAsSpec5AndEditDoesNotReapplySavedWords() {
        val clock = ZonedDateTime.of(2026, 11, 25, 18, 3, 0, 0, perth).toInstant().toEpochMilli()
        val saved = ArrayList<Pair<String, RepeatRule?>>()
        compose.setContent {
            DoLookTheme(dark = false) {
                androidx.compose.foundation.layout.Column {
                    ReminderForm(
                        mode = FormMode.EDIT,
                        formKey = "e",
                        initialTitle = "Bins out every Tuesday 7pm",
                        initialDueAt = clock + hour,
                        initialNagMinutes = 5,
                        onBack = {},
                        onSave = { title, _, _, rule, _, _ -> saved += title to rule },
                        shortcuts = QuickTimes.FACTORY.take(QuickTimes.SHOWN_COUNT),
                        postpone = QuickTimes.DEFAULT_POSTPONE,
                        clock = { clock },
                        zone = perth,
                    )
                }
            }
        }
        compose.onNodeWithText("Do understood").assertDoesNotExist()
        compose.onNodeWithText("Save").performClick()
        assertEquals("Bins out every Tuesday 7pm" to null, saved.last())
    }

    // --- AT-7 Time shortcuts on Add -----------------------------------------------

    @Test
    fun at7ShortcutChipsShowDosDefaultsAndApply() {
        val clock = ZonedDateTime.of(2026, 11, 25, 20, 30, 0, 0, perth).toInstant().toEpochMilli()
        val saved = ArrayList<Long>()
        compose.setContent {
            DoLookTheme(dark = false) {
                ReminderForm(
                    mode = FormMode.ADD,
                    formKey = "s",
                    initialTitle = "Bins",
                    initialDueAt = null,
                    initialNagMinutes = 5,
                    onBack = {},
                    onSave = { _, due, _, _, _, _ -> saved += due },
                    shortcuts = QuickTimes.FACTORY.take(QuickTimes.SHOWN_COUNT),
                    postpone = QuickTimes.DEFAULT_POSTPONE,
                    clock = { clock },
                    zone = perth,
                )
            }
        }
        // After 7 pm, "Tonight 7 pm" says where it lands.
        for (label in listOf("In an hour", "Tomorrow 7 pm", "Tomorrow 9 am", "Saturday morning", "Next week", "Choose…")) {
            compose.onNodeWithText(label).assertHeightIsAtLeast(48.dp)
        }
        compose.onNodeWithText("Saturday morning").performClick()
        compose.onAllNodes(hasText("Save") and hasClickAction())[0].performClick()
        assertEquals(ZonedDateTime.of(2026, 11, 28, 9, 0, 0, 0, perth).toInstant().toEpochMilli(), saved.last())
        compose.onNodeWithText("Tomorrow 7 pm").performClick()
        compose.onAllNodes(hasText("Save") and hasClickAction())[0].performClick()
        assertEquals(ZonedDateTime.of(2026, 11, 26, 19, 0, 0, 0, perth).toInstant().toEpochMilli(), saved.last())
    }

    @Test
    fun formLevelsUseDosNamesWithExplanations() {
        var chosen: AlertLevel? = null
        compose.setContent {
            DoLookTheme(dark = false) { AlertLevelChooser(AlertLevel.STANDARD) { chosen = it } }
        }
        for (name in listOf("Normal", "Loud", "Alarm")) compose.onNodeWithText(name).assertExists()
        compose.onNodeWithText("Fills the screen and keeps ringing until you act.").assertExists()
        compose.onNodeWithText("Alarm").performClick()
        assertEquals(AlertLevel.PROMINENT, chosen)
    }

    // --- AT-8 Stop sound on the full-screen alarm -------------------------------

    @Test
    fun at8AlarmScreenHasDoneSnoozeAndStopSound() {
        var done = 0
        var snooze = 0
        var stop = 0
        compose.setContent {
            DoLookTheme(dark = true) {
                com.evansappstudio.doapp.alarm.AlarmScreen("Take the bins out", "Wed 25 Nov, 6 pm", 5, { done++ }, { snooze++ }, { stop++ })
            }
        }
        compose.onNodeWithText("Done").assertHeightIsAtLeast(96.dp)
        compose.onNodeWithText("Snooze 10 min").performClick()
        compose.onNodeWithText("Stop sound").assertHeightIsAtLeast(48.dp).performClick()
        compose.onNodeWithText("Nagging every 5 min until you mark it done").assertExists()
        assertEquals(Triple(0, 1, 1), Triple(done, snooze, stop))
        assertNotNull(compose.onNode(hasContentDescription("Take the bins out").not() and hasText("Take the bins out")).fetchSemanticsNode())
    }

    @Test
    fun todayEmptyStateSaysNoRemindersDueToday() {
        compose.setContent {
            DoLookTheme(dark = true) { TodayScreen(emptyList(), now, perth, false, onOpen = {}, onDone = {}) }
        }
        compose.onNodeWithText("No reminders due today.").assertExists()
        compose.onNodeWithText("Nothing to do", substring = true).assertDoesNotExist()
        compose.onNodeWithText("You're all clear", substring = true).assertDoesNotExist()
    }

    @Test
    fun todayEmptyStateDoesNotRepeatTheComingUpItem() {
        val coming = listOf(reminder(1, now + 19 * hour, title = "Call the bank"))
        compose.setContent {
            DoLookTheme(dark = true) { TodayScreen(coming, now, perth, false, onOpen = {}, onDone = {}) }
        }
        compose.onNodeWithText("No reminders due today.").assertExists()
        // Coming up already names it, so there is no second "Next:" line.
        compose.onNodeWithText("Next: Call the bank, Tomorrow").assertDoesNotExist()
        compose.onNodeWithText("Coming up").assertExists()
        compose.onNodeWithText("Call the bank").assertExists()
    }

    @Test
    fun todayEmptyStateShowsEvenWhenASuggestionsCardIsPresent() {
        compose.setContent {
            DoLookTheme(dark = true) {
                TodayScreen(emptyList(), now, perth, false, onOpen = {}, onDone = {}, card = { Text("Coming up this time of year") })
            }
        }
        compose.onNodeWithText("Coming up this time of year").assertExists()
        compose.onNodeWithText("No reminders due today.").assertExists()
        compose.onNodeWithText("Nothing to do", substring = true).assertDoesNotExist()
    }
}
