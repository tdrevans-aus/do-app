package com.evansappstudio.doapp.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertHeightIsAtLeast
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
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDate

/** Spec 15 AT-10: one line per topic with its lead, "N more" expands, "Add all" / "Tick all". */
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
        compose.onNodeWithText("Check smoke alarm expiry dates").assertDoesNotExist()
        compose.onNodeWithContentDescription("Show 1 more job in Smoke alarms").assertHeightIsAtLeast(48.dp).performClick()
        compose.onNodeWithText("Check smoke alarm expiry dates").assertExists()
        compose.onNodeWithContentDescription("Hide the other jobs in Smoke alarms").assertExists()
        compose.onNodeWithContentDescription("Add all in Smoke alarms").assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(listOf(listOf("home-smoke-alarm-test", "home-smoke-alarm-expiry")), all)
        assertEquals(emptyList<String>(), one)
        // A single-job topic is one line: no topic name, nothing to expand.
        compose.onNodeWithText("Safety switches").assertDoesNotExist()
        compose.onNodeWithText("Test the safety switches").assertExists()
    }

    @Test
    fun at10CatalogueSearchGroupsWhatIsLeft() {
        compose.setContent {
            DoLookTheme {
                CatalogueContent(items = items, added = emptySet(), region = wa, onRegion = {}, onAdd = { _, _ -> }, onRemove = {})
            }
        }
        compose.onNodeWithText("Search").performTextInput("air-con")
        compose.onNodeWithText("Clean the air-con filters").assertExists()
        compose.onNodeWithContentDescription("Show 1 more job in Air-con").performClick()
        compose.onNodeWithText("Book an air-con service").assertExists()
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
        compose.onNodeWithText("Check smoke alarm expiry dates").assertDoesNotExist()
        compose.onNodeWithContentDescription("Tick all in Smoke alarms").performClick()
        compose.waitForIdle()
        assertEquals(mapOf("home-smoke-alarm-test" to true, "home-smoke-alarm-expiry" to true), ticked.toMap())
        compose.onNodeWithText("Check smoke alarm expiry dates").assertExists()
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
        compose.onNodeWithContentDescription("Tick all in Microchip and registration").performClick()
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
        compose.onNodeWithText("Check smoke alarm expiry dates").assertDoesNotExist()
        compose.onNodeWithContentDescription("Show 1 more job in Smoke alarms").performClick()
        compose.onNodeWithText("Check smoke alarm expiry dates").assertExists()
        compose.onNodeWithContentDescription("Add all in Tyres").performClick()
        assertEquals(listOf(listOf("car-tyre-pressure", "car-tyre-rotation")), all)
    }
}
