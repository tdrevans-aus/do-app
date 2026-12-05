package com.evansappstudio.doapp.ui

import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.evansappstudio.doapp.catalogue.CardKind
import com.evansappstudio.doapp.catalogue.CatalogueFilter
import com.evansappstudio.doapp.catalogue.CatalogueParser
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

/** QA: renders Spec 11 screens with Robolectric (no emulator). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class Spec11RenderQaTest {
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

    private val items by lazy {
        val file = listOf(File("src/main/assets/catalogue/sysd.json"), File("app/src/main/assets/catalogue/sysd.json")).first { it.isFile }
        CatalogueFilter.all(CatalogueParser.parse(file.readText()).catalogue)
    }

    @Test
    fun areasScreenSkipAndNext() {
        var skipped = 0
        var next: Set<String>? = null
        compose.setContent { AreasScreen(initial = emptySet(), onNext = { next = it }, onSkip = { skipped++ }) }
        compose.onNodeWithText("What do you look after?").assertExists()
        compose.onNodeWithText("Your answers stay on this phone and only shape suggestions.").assertExists()
        compose.onNodeWithText("Next").assertIsNotEnabled()
        compose.onNodeWithText("Skip").assertHeightIsAtLeast(44.dp).performClick()
        assertEquals(1, skipped)
        compose.onNodeWithText("Car").performClick()
        compose.onNodeWithText("Pets").performClick()
        compose.onNodeWithText("Next").assertIsEnabled().performClick()
        assertEquals(setOf("car", "pets"), next)
    }

    @Test
    fun todayCardShowsOneSetOfActions() {
        val card = SuggestionCard(CardKind.SEASONAL, items.filter { it.id == "kids-school-forms" })
        var notNow = 0
        var stop = 0
        val added = ArrayList<String>()
        compose.setContent {
            TodayCard(card = card, doneTitle = null, onAdd = { item, _ -> added += item.id }, onOpenCatalogue = {}, onNotNow = { notNow++ }, onStop = { stop++ })
        }
        compose.onNodeWithText("Coming up this time of year").assertExists()
        compose.onNodeWithText("Not now").assertHeightIsAtLeast(48.dp).performClick()
        compose.onNodeWithText("Stop suggesting").assertHeightIsAtLeast(48.dp).performClick()
        // Spec 11b: tick the job, then the one "Add 1 reminder".
        compose.onNodeWithText("Sort out school and childcare forms").performClick()
        compose.onNodeWithText("Add 1 reminder").performClick()
        assertEquals(1, notNow)
        assertEquals(1, stop)
        assertEquals(listOf("kids-school-forms"), added)
    }

    @Test
    fun relatedLineOffersAtMostTwo() {
        val related = com.evansappstudio.doapp.catalogue.KeywordMatch.related("car service", items, emptySet())
        compose.setContent { RelatedLine(items = related, onAdd = { _, _ -> }) }
        compose.onNodeWithText("Related:").assertExists()
        assertTrue(compose.onAllNodesWithText("Add ", substring = true).fetchSemanticsNodes().size <= 2)
    }

    @Test
    fun todayCardRowsAreCheckboxesThatNameTheirJob() {
        // Spec 11b: no per-row Add buttons; each job is a checkbox row read with its title.
        val card = SuggestionCard(CardKind.HEAD_START, items.filter { it.id in setOf("home-smoke-alarm-test", "car-tyre-pressure") })
        compose.setContent { TodayCard(card = card, doneTitle = null, onAdd = { _, _ -> }, onOpenCatalogue = {}, onNotNow = {}, onStop = {}) }
        assertEquals(0, compose.onAllNodes(androidx.compose.ui.test.hasClickAction() and androidx.compose.ui.test.hasText("Add")).fetchSemanticsNodes().size)
        card.items.forEach { item ->
            compose.onNode(androidx.compose.ui.test.hasText(item.title) and androidx.compose.ui.test.isToggleable(), useUnmergedTree = false).assertExists()
        }
        compose.onNodeWithText("Nothing checked").assertDoesNotExist()
        compose.onNodeWithText("Add 1 reminder").assertDoesNotExist()
        compose.onNodeWithText("Add 2 reminders").assertDoesNotExist()
        compose.onNodeWithText(card.items.first().title).performClick()
        compose.onNodeWithText("Add 1 reminder").assertExists()
    }

    @Test
    fun todayCardHidesSelectAllUntilTwoJobsAreVisible() {
        val lead = items.first { it.id == "kids-school-forms" }
        val card = SuggestionCard(CardKind.SEASONAL, listOf(lead))
        compose.setContent {
            TodayCard(
                card = card, doneTitle = null, onAdd = { _, _ -> }, onOpenCatalogue = {}, onNotNow = {}, onStop = {},
                others = { item -> Topics.mates(item, items) },
            )
        }
        compose.onNodeWithText("Sort out school and childcare forms").assertExists()
        compose.onNodeWithText("Show 1 more").assertExists()
        compose.onNodeWithText("Select all").assertDoesNotExist()
        compose.onNodeWithText("Nothing checked").assertDoesNotExist()
        compose.onNodeWithContentDescription("Show 1 more job in School").performClick()
        compose.onNodeWithText("Update emergency contacts at school").assertExists()
        compose.onNodeWithContentDescription("Select all in School").assertExists()
    }

    @Test
    fun todayCardWithOneJobHidesTheExpander() {
        val card = SuggestionCard(CardKind.SEASONAL, items.filter { it.id == "kids-school-forms" })
        compose.setContent { TodayCard(card = card, doneTitle = null, onAdd = { _, _ -> }, onOpenCatalogue = {}, onNotNow = {}, onStop = {}) }
        compose.onNodeWithText("Show 1 more").assertDoesNotExist()
        compose.onNodeWithText("Select all").assertDoesNotExist()
        compose.onNodeWithText("Nothing checked").assertDoesNotExist()
        compose.onNodeWithText("See the catalog").assertExists()
        compose.onNodeWithText("Not now").assertExists()
        compose.onNodeWithText("Stop suggesting").assertExists()
    }

    @Test
    @Config(qualifiers = "w320dp-h800dp")
    fun todayCardActionsFitOnANarrowPhone() {
        val card = SuggestionCard(CardKind.SEASONAL, items.filter { it.id == "kids-school-forms" })
        compose.setContent { TodayCard(card = card, doneTitle = null, onAdd = { _, _ -> }, onOpenCatalogue = {}, onNotNow = {}, onStop = {}) }
        for (label in listOf("See the catalog", "Not now", "Stop suggesting")) {
            val node = compose.onNodeWithText(label)
            node.assertHeightIsAtLeast(48.dp)
            val unclipped = node.getUnclippedBoundsInRoot()
            val clipped = node.getBoundsInRoot()
            assertEquals("clipped $label: unclipped=$unclipped clipped=$clipped", unclipped, clipped)
        }
    }
}
