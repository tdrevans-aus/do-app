package com.evansappstudio.doapp.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import com.evansappstudio.doapp.catalogue.CardKind
import com.evansappstudio.doapp.catalogue.CatalogueFilter
import com.evansappstudio.doapp.catalogue.CatalogueParser
import com.evansappstudio.doapp.catalogue.LocalItem
import com.evansappstudio.doapp.catalogue.Region
import com.evansappstudio.doapp.catalogue.RegionSetting
import com.evansappstudio.doapp.catalogue.RegionSource
import com.evansappstudio.doapp.catalogue.SuggestionCard
import com.evansappstudio.doapp.catalogue.Topics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDate

/**
 * Spec 15 AT-10: one line per topic with its lead, "N more" expands, "Add all" / "Tick all".
 * Spec 17: titles and topic names pinned in their new US English wording.
 */
@RunWith(RobolectricTestRunner::class)
// A tall screen, so every line under test is on screen and takes the click.
@Config(sdk = [35], qualifiers = "w411dp-h2400dp")
class Spec15RenderTest {
    val compose = createComposeRule()

    // ui-test-manifest is not merged into the unit-test manifest, so register its activity first.
    @get:Rule
    val chain: org.junit.rules.RuleChain = org.junit.rules.RuleChain.outerRule(object : org.junit.rules.ExternalResource() {
        override fun before() {
            val app = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
            org.robolectric.Shadows.shadowOf(app.packageManager).addActivityIfNotPresent(
                android.content.ComponentName(app, androidx.activity.ComponentActivity::class.java),
            )
        }
    }).around(compose)

    private val items: List<LocalItem> by lazy {
        val file = listOf(File("src/main/assets/catalogue/sysd.json"), File("app/src/main/assets/catalogue/sysd.json")).first { it.isFile }
        CatalogueFilter.forRegion(CatalogueParser.parse(file.readText()).catalogue, Region("AU-WA"))
    }

    private val wa = RegionSetting(Region("AU-WA"), RegionSource.AUTO, needsChoice = false)

    @Test
    fun at10CatalogueTabShowsTheLeadExpandsAndAddsAll() {
        val one = ArrayList<String>()
        val all = ArrayList<List<String>>()
        compose.setContent {
            DoLookTheme {
                CatalogueContent(
                    items = items,
                    added = emptySet(),
                    region = wa,
                    onRegion = {},
                    onAdd = { item, _ -> one += item.id },
                    onRemove = {},
                    onAddAll = { list -> all += list.map { it.id } },
                )
            }
        }
        compose.onNodeWithText("Smoke alarms").assertExists()
        compose.onNodeWithText("Test the smoke alarms").assertExists()
        compose.onNodeWithText("Check smoke alarm expiration dates").assertDoesNotExist()
        compose.onNodeWithContentDescription("Show 1 more job in Smoke alarms").assertHeightIsAtLeast(48.dp).performClick()
        compose.onNodeWithText("Check smoke alarm expiration dates").assertExists()
        compose.onNodeWithContentDescription("Hide the other jobs in Smoke alarms").assertExists()
        compose.onNodeWithContentDescription("Add all in Smoke alarms").assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(listOf(listOf("home-smoke-alarm-test", "home-smoke-alarm-expiry")), all)
        assertEquals(emptyList<String>(), one)
        // A single-job topic is one line: no topic name, nothing to expand.
        compose.onNodeWithText("GFCI and safety switches").assertDoesNotExist()
        compose.onNodeWithText("Test the GFCI outlets and safety switches").assertExists()
    }

    @Test
    fun at10CatalogueSearchGroupsWhatIsLeft() {
        compose.setContent {
            DoLookTheme {
                CatalogueContent(items = items, added = emptySet(), region = wa, onRegion = {}, onAdd = { _, _ -> }, onRemove = {})
            }
        }
        compose.onNodeWithText("Search").performTextInput("air conditioner")
        compose.onNodeWithText("Clean or replace the air conditioner filters").assertExists()
        compose.onNodeWithContentDescription("Show 1 more job in Air conditioning").performClick()
        compose.onNodeWithText("Book an air conditioner service").assertExists()
        compose.onNodeWithText("Test the smoke alarms").assertDoesNotExist()
    }

    @Test
    fun at10PicksLineTicksTheLeadAndTickAllTicksTheTopic() {
        val line = Topics.lines(items).first { it.topicId == "smoke-alarms" }
        val ticked = mutableStateMapOf<String, Boolean>()
        var open by mutableStateOf(false)
        compose.setContent {
            DoLookTheme {
                PickTopicLine(line, ticked, emptyMap(), open, onOpen = { open = it }, onAskDates = {})
            }
        }
        compose.onNodeWithText("Test the smoke alarms").performClick()
        assertEquals(mapOf("home-smoke-alarm-test" to true), ticked.toMap())
        compose.onNodeWithText("Check smoke alarm expiration dates").assertDoesNotExist()
        compose.onNodeWithContentDescription("Tick all in Smoke alarms").performClick()
        compose.waitForIdle()
        assertEquals(mapOf("home-smoke-alarm-test" to true, "home-smoke-alarm-expiry" to true), ticked.toMap())
        compose.onNodeWithText("Check smoke alarm expiration dates").assertExists()
        // After QA: the revealed job follows the button that revealed it.
        val toggle = compose.onNodeWithContentDescription("Hide the other jobs in Smoke alarms").getUnclippedBoundsInRoot()
        assertTrue(compose.onNodeWithText("Check smoke alarm expiration dates").getUnclippedBoundsInRoot().top > toggle.top)
    }

    @Test
    fun at10TickAllAsksForTheDatesItNeeds() {
        val line = Topics.lines(items).first { it.topicId == "pet-id" }
        val ticked = mutableStateMapOf<String, Boolean>()
        val asked = ArrayList<List<String>>()
        compose.setContent {
            DoLookTheme {
                PickTopicLine(line, ticked, emptyMap<String, LocalDate>(), open = false, onOpen = {}, onAskDates = { asked += it })
            }
        }
        compose.onNodeWithContentDescription("Tick all in Microchip and pet license").performClick()
        assertEquals(mapOf("pets-microchip-details" to true), ticked.toMap())
        assertEquals(listOf(listOf("pets-council-registration")), asked)
    }

    @Test
    fun at10TodayCardLineExpandsAndAddsAll() {
        val smoke = items.first { it.id == "home-smoke-alarm-test" }
        val card = SuggestionCard(CardKind.HEAD_START, listOf(smoke, items.first { it.id == "car-tyre-pressure" }))
        val all = ArrayList<List<String>>()
        compose.setContent {
            TodayCard(
                card = card,
                doneTitle = null,
                onAdd = { _, _ -> },
                onOpenCatalogue = {},
                onNotNow = {},
                onStop = {},
                others = { item -> Topics.mates(item, items) },
                onAddAll = { list -> all += list.map { it.id } },
            )
        }
        compose.onNodeWithText("Check smoke alarm expiration dates").assertDoesNotExist()
        compose.onNodeWithContentDescription("Show 1 more job in Smoke alarms").performClick()
        compose.onNodeWithText("Check smoke alarm expiration dates").assertExists()
        val toggle = compose.onNodeWithContentDescription("Hide the other jobs in Smoke alarms").getUnclippedBoundsInRoot()
        assertTrue(compose.onNodeWithText("Check smoke alarm expiration dates").getUnclippedBoundsInRoot().top > toggle.top)
        compose.onNodeWithContentDescription("Add all in Tires").performClick()
        assertEquals(listOf(listOf("car-tyre-pressure", "car-tyre-rotation")), all)
    }

    // After QA: the card goes once anything is added (as in the app), and every date is still asked
    // for, one at a time, through the queue the app hosts outside the card.
    @Test
    fun at10TodayCardAddAllAsksEveryDateAfterTheCardGoes() {
        val insurance = items.filter { it.topic.id == "insurance" }
        val lead = Topics.lines(insurance).single().lead
        var card by mutableStateOf<SuggestionCard?>(SuggestionCard(CardKind.HEAD_START, listOf(lead)))
        val queue = DateQueue()
        val now = ArrayList<String>()
        val dated = ArrayList<Pair<String, CardKind?>>()
        compose.setContent {
            card?.let { shown ->
                TodayCard(
                    card = shown, doneTitle = null, onAdd = { _, _ -> card = null },
                    onOpenCatalogue = {}, onNotNow = {}, onStop = {},
                    others = { item -> Topics.mates(item, items) },
                    onAddAll = { list -> now += list.map { it.id }; card = null },
                    dateQueue = queue,
                )
            }
            DateQueueHost(queue) { item, _, kind -> dated += item.id to kind; card = null }
        }
        compose.onNodeWithContentDescription("Add all in Insurance").performClick()
        compose.waitForIdle()
        // Both jobs need a date: nothing added yet, two questions waiting.
        assertEquals(emptyList<String>(), now)
        assertEquals(insurance.map { it.id }.toSet(), queue.pending.map { it.item.id }.toSet())
        compose.onNodeWithText("OK").performClick()
        compose.waitForIdle()
        // The card has gone; the second question is still asked.
        assertEquals(1, dated.size)
        compose.onNodeWithText("OK").performClick()
        compose.waitForIdle()
        assertEquals(insurance.map { it.id }.toSet(), dated.map { it.first }.toSet())
        assertTrue(dated.all { it.second == CardKind.HEAD_START })
        compose.onNodeWithText("Cancel").assertDoesNotExist()
    }

    // Tim, after the QA re-test: the paywall pauses the date questions; "Keep 5 for free" drops
    // them (those jobs will not be added); buying, or closing the paywall, brings them back.
    @Test
    fun at10ThePaywallPausesTheDateQuestions() {
        val insurance = items.filter { it.topic.id == "insurance" }
        val queue = DateQueue()
        val dated = ArrayList<String>()
        compose.setContent { DateQueueHost(queue) { item, _, _ -> dated += item.id } }
        queue.ask(insurance, CardKind.HEAD_START)
        compose.onNodeWithText("Cancel").assertExists()
        // The free cap stops an add: the Unlock screen opens and the question goes away.
        queue.pause()
        compose.waitForIdle()
        compose.onNodeWithText("Cancel").assertDoesNotExist()
        // Bought (or the paywall closed): the same question is back, then the next.
        queue.resume()
        compose.waitForIdle()
        compose.onNodeWithText("OK").performClick()
        compose.waitForIdle()
        assertEquals(1, dated.size)
        compose.onNodeWithText("Cancel").assertExists()
        // "Keep 5 for free": the rest will not be added, so nothing more is asked.
        queue.pause()
        queue.keepFree()
        compose.waitForIdle()
        assertEquals(emptyList<DateQueue.Ask>(), queue.pending)
        assertEquals(false, queue.paused)
        compose.onNodeWithText("Cancel").assertDoesNotExist()
        assertEquals(1, dated.size)
        // Keep 5 for free with nothing paused (first-run picks) leaves questions alone.
        queue.ask(insurance)
        queue.keepFree()
        assertEquals(insurance.size, queue.pending.size)
    }

    @Test
    fun at10TheAppPausesTheQueueWhileUnlockIsOpen() {
        // Wiring guard: ReminderApp pauses on the way to Unlock, resumes on close or purchase,
        // and drops the waiting questions on "Keep 5 for free".
        val source = listOf(File("src/main/java/com/evansappstudio/doapp/ui/RemindersUi.kt"), File("app/src/main/java/com/evansappstudio/doapp/ui/RemindersUi.kt"))
            .first { it.isFile }.readText()
        val unlock = source.substringAfter("Screens.UNLOCK -> {").substringBefore("Screens.AREAS ->")
        assertTrue(source.substringAfter("fun openUnlock()").substringBefore("}").contains("sysd.dateQueue.pause()"))
        assertTrue(unlock.contains("onDispose { sysd.dateQueue.resume() }"))
        assertTrue(unlock.contains("if (unlock.active) sysd.dateQueue.resume()"))
        assertTrue(unlock.contains("sysd.dateQueue.keepFree()"))
        // Claude's call for Gareth: Back (the button and system Back) drops them too, like Keep 5 for free.
        val leave = unlock.substringAfter("val leaveUnlock").substringBefore("BackHandler")
        assertTrue(leave.contains("sysd.dateQueue.keepFree()"))
        assertTrue(unlock.contains("BackHandler { leaveUnlock() }"))
        assertTrue(unlock.contains("onBack = leaveUnlock"))
    }

    @Test
    fun at10BackOnThePaywallDropsTheWaitingDatesLikeKeepFree() {
        val insurance = items.filter { it.topic.id == "insurance" }
        val queue = DateQueue()
        compose.setContent { DateQueueHost(queue) { _, _, _ -> } }
        queue.ask(insurance, CardKind.HEAD_START)
        // The add was refused at the free cap: the paywall opens (paused), then Back.
        queue.pause()
        queue.keepFree()
        compose.waitForIdle()
        assertTrue(queue.pending.isEmpty())
        compose.onNodeWithText("Cancel").assertDoesNotExist()
    }

    @Test
    fun at10ATapOnOneRowAddsToTheTickAllQueueAndNeverReplacesIt() {
        assertEquals("a,b,c", queued("a,b", listOf("c")))
        assertEquals("a,b", queued("a,b", listOf("a")))
        assertEquals("c", queued("", listOf("c")))
    }
}

/** After QA: the longest title wraps on a narrow phone rather than being cut off. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w320dp-h800dp")
class Spec15NarrowRenderTest {
    val compose = createComposeRule()

    @get:Rule
    val chain: org.junit.rules.RuleChain = org.junit.rules.RuleChain.outerRule(object : org.junit.rules.ExternalResource() {
        override fun before() {
            val app = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
            org.robolectric.Shadows.shadowOf(app.packageManager).addActivityIfNotPresent(
                android.content.ComponentName(app, androidx.activity.ComponentActivity::class.java),
            )
        }
    }).around(compose)

    @Test
    fun theRenterReportTitleWrapsOnStep4() {
        val file = listOf(File("src/main/assets/catalogue/sysd.json"), File("app/src/main/assets/catalogue/sysd.json")).first { it.isFile }
        val items = CatalogueFilter.forRegion(CatalogueParser.parse(file.readText()).catalogue, Region("AU-WA"))
        val line = Topics.lines(items).first { it.topicId == "rental-repairs" }
        val title = "Report leaks, roof or gutter problems to your landlord or property manager"
        assertEquals(title, line.lead.title)
        compose.setContent {
            DoLookTheme { PickTopicLine(line, androidx.compose.runtime.remember { mutableStateMapOf() }, emptyMap(), open = false, onOpen = {}, onAskDates = {}) }
        }
        val node = compose.onNodeWithText(title)
        node.assertExists()
        val bounds = node.getUnclippedBoundsInRoot()
        // On screen, and taller than one line: the title wraps instead of running off the edge.
        assertTrue(bounds.right <= 320.dp)
        assertTrue("title height ${(bounds.bottom - bounds.top)}", (bounds.bottom - bounds.top) >= 30.dp)
    }
}
