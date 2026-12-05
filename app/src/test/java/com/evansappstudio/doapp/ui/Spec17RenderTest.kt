package com.evansappstudio.doapp.ui

import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.unit.dp
import com.evansappstudio.doapp.catalogue.CatalogueFilter
import com.evansappstudio.doapp.catalogue.CatalogueInterval
import com.evansappstudio.doapp.catalogue.CatalogueParser
import com.evansappstudio.doapp.catalogue.FrequencyChoice
import com.evansappstudio.doapp.catalogue.ImportStarts
import com.evansappstudio.doapp.catalogue.ListPayload
import com.evansappstudio.doapp.catalogue.LocalItem
import com.evansappstudio.doapp.catalogue.Topics
import com.evansappstudio.doapp.data.RepeatUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDate

/** Spec 17 AT-3 and the Sources line on screen (Robolectric). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h2400dp")
class Spec17RenderTest {
    val compose = createAndroidComposeRule<ComponentActivity>()

    // ui-test-manifest is not merged into the unit-test manifest, so register its activity first.
    @get:Rule
    val chain: org.junit.rules.RuleChain = org.junit.rules.RuleChain.outerRule(object : org.junit.rules.ExternalResource() {
        override fun before() {
            val app = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
            shadowOf(app.packageManager).addActivityIfNotPresent(android.content.ComponentName(app, ComponentActivity::class.java))
        }
    }).around(compose)

    private val catalogue by lazy {
        val file = listOf(File("src/main/assets/catalogue/sysd.json"), File("app/src/main/assets/catalogue/sysd.json")).first { it.isFile }
        CatalogueParser.parse(file.readText()).catalogue
    }

    private val smokeChip = "How often for Test the smoke alarms: Every month"

    /** Spec 11b: moves a frequency slider to [key]'s stop among [itemId]'s choices. */
    private fun slideTo(said: String, itemId: String, key: String) {
        val stop = catalogue.item(itemId)!!.choices.indexOf(key).toFloat()
        compose.onNodeWithContentDescription(said).performSemanticsAction(SemanticsActions.SetProgress) { it(stop) }
    }
    private val smokeNote by lazy { catalogue.item("home-smoke-alarm-test")!!.recommendNote!! }

    // AT-3 on the import screen: the default, a less-often choice with its note, and nothing added without Add.
    @Test
    fun at3TheImportChipShowsTheDefaultAndChoosingAnotherIsWhatGetsAdded() {
        val payload = ListPayload(2, listOf("home"), listOf(0))
        val state = ImportUi.Ready("raw", payload, ImportStarts.start(payload, catalogue, emptySet(), emptySet()), true)
        val ticked = mutableStateMapOf<String, Boolean>().apply { state.start.preTicked.forEach { put(it, true) } }
        val frequencies = mutableStateMapOf<String, String>().apply { putAll(state.start.import.frequencies) }
        val adds = ArrayList<List<LocalItem>>()
        compose.setContent {
            DoLookTheme {
                ImportContent(
                    state = state, ticked = ticked, dates = remember { mutableStateMapOf<String, LocalDate>() }, topicOpen = remember { mutableStateMapOf() },
                    onSubmit = {}, onUseAreas = {}, onAdd = { adds += it }, onClose = {}, frequencies = frequencies,
                )
            }
        }
        compose.onNodeWithContentDescription(smokeChip).assertExists().assertHeightIsAtLeast(48.dp)
        compose.onNodeWithText(smokeNote).assertDoesNotExist()
        compose.onNodeWithText("Every month").assertExists()
        slideTo(smokeChip, "home-smoke-alarm-test", "3months")
        assertEquals("3months", frequencies["home-smoke-alarm-test"])
        compose.onNodeWithContentDescription("How often for Test the smoke alarms: Every 3 months").assertExists()
        compose.onNodeWithText(smokeNote).assertExists()
        // Nothing is added until Add.
        assertTrue(adds.isEmpty())
        compose.onNodeWithText("Add 1 reminder").performClick()
        val chosen = FrequencyChoice.apply(adds.single(), frequencies)
        assertEquals(CatalogueInterval(3, RepeatUnit.MONTH), chosen.single().interval)
    }

    // AT-4 on screen: a list code's choice is shown on the chip straight away.
    @Test
    fun at4TheCodesChoiceShowsOnTheChip() {
        val payload = ListPayload(2, listOf("home"), listOf(0), choices = mapOf(0 to 6))
        val state = ImportUi.Ready("raw", payload, ImportStarts.start(payload, catalogue, emptySet(), emptySet()), true)
        val frequencies = mutableStateMapOf<String, String>().apply { putAll(state.start.import.frequencies) }
        compose.setContent {
            DoLookTheme {
                ImportContent(
                    state = state, ticked = remember { mutableStateMapOf() }, dates = remember { mutableStateMapOf() }, topicOpen = remember { mutableStateMapOf() },
                    onSubmit = {}, onUseAreas = {}, onAdd = {}, onClose = {}, frequencies = frequencies,
                )
            }
        }
        // Spec 11b: the slider shows once the row is ticked, on the code's choice.
        compose.onNodeWithText("Test the smoke alarms").performClick()
        compose.onNodeWithContentDescription("How often for Test the smoke alarms: Every 6 months").assertExists()
        compose.onNodeWithText(smokeNote).assertExists()
    }

    // AT-3 on first run step 4 (the picks line): the same chip; a more-often choice has no note.
    @Test
    fun at3ThePicksLineHasTheChipAndSelectedIsSaid() {
        val items = CatalogueFilter.all(catalogue)
        val line = Topics.lines(items).first { it.topicId == "safety-switches" }
        val frequencies = mutableStateMapOf<String, String>()
        compose.setContent {
            DoLookTheme {
                PickTopicLine(
                    line = line, ticked = remember { mutableStateMapOf() }, dates = emptyMap(), open = false, onOpen = {},
                    onAskDates = {}, frequencies = frequencies,
                )
            }
        }
        val chip = "How often for Test GFCI and safety switches: Every 3 months"
        // Spec 11b: the slider appears once the row is ticked.
        compose.onNodeWithContentDescription(chip).assertDoesNotExist()
        compose.onNodeWithText("Test GFCI and safety switches").performClick()
        compose.onNodeWithContentDescription(chip).assertHeightIsAtLeast(48.dp)
        slideTo(chip, "home-safety-switch-test", "month")
        assertEquals("month", frequencies["home-safety-switch-test"])
        compose.onNodeWithText(catalogue.item("home-safety-switch-test")!!.recommendNote!!).assertDoesNotExist()
    }

    // The Catalogue tab shows each topic's sources as a modest "Sources" line, kept open across rotation.
    @Test
    fun theCatalogueTabShowsTopicSourcesAndKeepsThemOpenOnRotation() {
        val restore = StateRestorationTester(compose)
        val items = CatalogueFilter.all(catalogue)
        restore.setContent {
            DoLookTheme {
                CatalogueContent(items = items, added = emptySet(), onAdd = { _, _ -> }, onRemove = {}, sources = catalogue.topicSources)
            }
        }
        val smoke = catalogue.topicSources.getValue("smoke-alarms")
        compose.onNodeWithText(smoke.sources.first().label).assertDoesNotExist()
        compose.onNodeWithContentDescription("Show sources for Smoke alarms").assertHeightIsAtLeast(48.dp).performClick()
        compose.onNodeWithText(smoke.sources.first().label).assertExists()
        compose.onNodeWithText(smoke.note).assertExists()
        restore.emulateSavedInstanceStateRestore()
        compose.onNodeWithText(smoke.sources.first().label).assertExists()
        compose.onNodeWithContentDescription("Hide sources for Smoke alarms").assertExists()
    }

    // QA finding 4: the Undo snackbar counts down from the rename's deadline, so a restart (as on
    // rotation) after the window has closed shows nothing and clears the rename.
    @Test
    fun theRenameUndoSnackbarRespectsItsDeadline() {
        val job = RenamedJob.at(7L, "Service the car", "Pay rent", savedAt = 1_000_000L)
        var done = 0
        var undone = 0
        val clock = 1_000_000L + 31_000L
        compose.setContent {
            DoLookTheme {
                val snackbar = remember { androidx.compose.material3.SnackbarHostState() }
                androidx.compose.material3.SnackbarHost(snackbar)
                UndoRenameSnackbar(snackbar, job, onUndo = { undone++ }, onDone = { done++ }, now = { clock })
            }
        }
        compose.waitForIdle()
        assertEquals(1, done)
        assertEquals(0, undone)
        compose.onNodeWithText("\"Pay rent\" is now one of your own Dos").assertDoesNotExist()
    }

    // QA finding 1: a renamed job's row is not Catalog; it is the user's own now, so it has no chip.
    @Test
    fun aRenamedJobHasNoCatalogChip() {
        compose.setContent {
            DoLookTheme {
                androidx.compose.foundation.layout.Column {
                    SourceChip("CATALOGUE", catalogueJob = false)
                    SourceChip("CATALOGUE", catalogueJob = true)
                }
            }
        }
        compose.onNodeWithText("You").assertDoesNotExist()
        compose.onAllNodesWithText("Catalog").assertCountEquals(1)
    }

    // Spec 11b AT-4: a ticked one-off shows its date and when the reminder comes, and no slider.
    @Test
    fun at4TheRentalInspectionOneOffShowsADateAndNoSlider() {
        val rental = CatalogueFilter.localise(catalogue.item("renter-inspection-prep")!!)
        compose.setContent {
            PickRow(rental, ticked = true, date = LocalDate.of(2026, 12, 14), onToggle = {}, onChangeDate = {})
        }
        compose.onNodeWithText("On 14 Dec 2026. Reminder 2 days before.").assertExists()
        compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress)).assertDoesNotExist()
        compose.onNodeWithText("Every", substring = true).assertDoesNotExist()
    }
}
