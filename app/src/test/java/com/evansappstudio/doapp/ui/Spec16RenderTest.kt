package com.evansappstudio.doapp.ui

import android.app.Activity
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ResolveInfo
import android.speech.RecognizerIntent
import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.evansappstudio.doapp.alarm.QuickTimes
import com.evansappstudio.doapp.catalogue.CatalogueParser
import com.evansappstudio.doapp.catalogue.ImportStarts
import com.evansappstudio.doapp.catalogue.ListCode
import com.evansappstudio.doapp.catalogue.ListCodeError
import com.evansappstudio.doapp.catalogue.ListCodeResult
import com.evansappstudio.doapp.catalogue.ListPayload
import com.evansappstudio.doapp.catalogue.LocalItem
import com.evansappstudio.doapp.catalogue.Region
import com.evansappstudio.doapp.catalogue.RegionSetting
import com.evansappstudio.doapp.catalogue.RegionSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/** Spec 16 ATs 5, 6, 7 and 9 on screen (Robolectric). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h2400dp")
class Spec16RenderTest {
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

    private fun ready(payload: ListPayload, current: RegionSetting, added: Set<String> = emptySet(), active: Int = 0): ImportUi.Ready =
        ImportUi.Ready("raw", payload, ImportStarts.start(payload, catalogue, current, emptySet(), added, active, false, 5), true, true)

    // AT-5: a bad code shows the error; a typed code goes to the decoder.
    @Test
    fun at5ABadCodeShowsTheError() {
        val submitted = ArrayList<String>()
        compose.setContent {
            DoLookTheme {
                ImportContent(
                    state = ImportUi.Enter(ListCodeError.CRC, "0410A1CV"),
                    ticked = remember { mutableStateMapOf() }, dates = remember { mutableStateMapOf() }, topicOpen = remember { mutableStateMapOf() },
                    onSubmit = { submitted += it }, onUseRegion = {}, onUseAreas = {}, onAdd = { _, _ -> }, onClose = {},
                )
            }
        }
        compose.onNodeWithText("Enter a code from the website").assertExists()
        compose.onNodeWithText("That code didn't work; check it and try again.").assertExists()
        compose.onNodeWithText("Continue").performClick()
        assertEquals(listOf("0410A1CV"), submitted)
        assertTrue(ListCode.decode(submitted.single()) is ListCodeResult.Error)
    }

    @Test
    fun at5ANewerFormatSaysSo() {
        compose.setContent {
            DoLookTheme {
                ImportContent(
                    state = ImportUi.Enter(ListCodeError.VERSION, "x"),
                    ticked = remember { mutableStateMapOf() }, dates = remember { mutableStateMapOf() }, topicOpen = remember { mutableStateMapOf() },
                    onSubmit = {}, onUseRegion = {}, onUseAreas = {}, onAdd = { _, _ -> }, onClose = {},
                )
            }
        }
        compose.onNodeWithText("This list needs a newer version of Do. Update Do, then try again.").assertExists()
    }

    // AT-6 and AT-7: the confirm screen.
    @Test
    fun at6TheConfirmScreenPreTicksMarksAddedAndAddsOnlyOnConfirm() {
        val payload = ListPayload(1, 2, "AU-WA", listOf("home", "car"), listOf(0, 1, 2, 61))
        val unset = RegionSetting(Region.OUTSIDE, RegionSource.AUTO, needsChoice = false)
        val state = ready(payload, unset, added = setOf("home-safety-switch-test"))
        val ticked = mutableStateMapOf<String, Boolean>().apply { state.start.preTicked.forEach { put(it, true) } }
        val adds = ArrayList<List<String>>()
        var closed = 0
        val regionSwitch = ArrayList<Boolean>()
        compose.setContent {
            DoLookTheme {
                ImportContent(
                    state = state, ticked = ticked, dates = remember { mutableStateMapOf<String, LocalDate>() }, topicOpen = remember { mutableStateMapOf() },
                    onSubmit = {}, onUseRegion = { regionSwitch += it }, onUseAreas = {},
                    onAdd = { chosen: List<LocalItem>, _ -> adds += chosen.map { it.id } }, onClose = { closed++ },
                )
            }
        }
        compose.onNodeWithText("Your list from the website").assertExists()
        compose.onNodeWithText("Some items need a newer version of Do.").assertExists()
        compose.onNodeWithText("Use Western Australia rules?").assertExists()
        compose.onNodeWithText("Save the areas you picked on the website?").assertExists()
        compose.onNodeWithText("Already added").assertExists()
        compose.onNodeWithText("✓ Test the safety switches").assertExists()
        // One line per topic: the smoke alarm test leads, its expiry check is behind "1 more".
        compose.onNodeWithText("Test the smoke alarms").assertExists()
        compose.onNodeWithText("Check smoke alarm expiry dates").assertDoesNotExist()
        assertEquals(setOf("home-smoke-alarm-test"), state.start.preTicked)
        // Nothing is added until Add; Not now adds nothing.
        assertTrue(adds.isEmpty())
        compose.onNodeWithText("Not now").performClick()
        assertEquals(1, closed)
        assertTrue(adds.isEmpty())
        compose.onNodeWithText("Add 1 reminder").performClick()
        assertEquals(listOf(listOf("home-smoke-alarm-test")), adds)
    }

    @Test
    fun at7NoOfferWhenTheRegionAndAreasAreSet() {
        val payload = ListPayload(1, 2, "AU-WA", listOf("home"), listOf(0))
        val set = RegionSetting(Region("AU-VIC"), RegionSource.USER, needsChoice = false)
        val state = ImportUi.Ready("raw", payload, ImportStarts.start(payload, catalogue, set, setOf("pets"), emptySet(), 0, false, 5), true, true)
        compose.setContent {
            DoLookTheme {
                ImportContent(
                    state = state, ticked = remember { mutableStateMapOf() }, dates = remember { mutableStateMapOf() }, topicOpen = remember { mutableStateMapOf() },
                    onSubmit = {}, onUseRegion = {}, onUseAreas = {}, onAdd = { _, _ -> }, onClose = {},
                )
            }
        }
        compose.onNodeWithText("Use Western Australia rules?").assertDoesNotExist()
        compose.onNodeWithText("Save the areas you picked on the website?").assertDoesNotExist()
    }

    // AT-9: voice add.
    private val perth = ZoneId.of("Australia/Perth")
    private val clock = ZonedDateTime.of(2026, 12, 1, 18, 3, 0, 0, perth).toInstant().toEpochMilli()

    private fun registerRecogniser() {
        val info = ResolveInfo().apply {
            activityInfo = ActivityInfo().apply {
                packageName = "com.google.android.googlequicksearchbox"
                name = "VoiceActivity"
            }
        }
        shadowOf(compose.activity.packageManager).addResolveInfoForIntent(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH), info)
    }

    private fun form() {
        compose.setContent {
            DoLookTheme(dark = false) {
                ReminderForm(
                    mode = FormMode.ADD,
                    formKey = "voice",
                    initialTitle = "",
                    initialDueAt = null,
                    initialNagMinutes = 5,
                    onBack = {},
                    onSave = { _, _, _, _, _, _ -> },
                    shortcuts = QuickTimes.FACTORY.take(QuickTimes.SHOWN_COUNT),
                    postpone = QuickTimes.DEFAULT_POSTPONE,
                    clock = { clock },
                    zone = perth,
                )
            }
        }
    }

    @Test
    fun at9TheMicLaunchesTheRecogniserAndTheTextIsParsedAsIfTyped() {
        registerRecogniser()
        form()
        // The hint shows once the field has focus (the label sits in the field until then).
        compose.onNodeWithText("What needs doing?").performClick()
        compose.onNodeWithText("Say it or type it").assertExists()
        compose.onNodeWithContentDescription("Say it").performClick()
        val started = shadowOf(compose.activity).nextStartedActivityForResult
        assertNotNull(started)
        val intent = started.intent
        assertEquals(RecognizerIntent.ACTION_RECOGNIZE_SPEECH, intent.action)
        assertEquals(RecognizerIntent.LANGUAGE_MODEL_FREE_FORM, intent.getStringExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL))
        assertNotNull(intent.getStringExtra(RecognizerIntent.EXTRA_LANGUAGE))
        val heard = "bins out every Thursday at 7pm"
        val data = Intent().putStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS, arrayListOf(heard))
        shadowOf(compose.activity).receiveResult(started.intent, Activity.RESULT_OK, data)
        compose.waitForIdle()
        compose.onNode(hasSetTextAction()).assertTextContains(heard)
        // The normal parse preview follows, as for typed words.
        compose.mainClock.advanceTimeBy(ParsePreview.SETTLE_MS + 200)
        compose.onNodeWithText("Do understood").assertExists()
        compose.onNode(hasSetTextAction() and hasText(heard)).assertDoesNotExist()
        compose.onNode(hasSetTextAction()).assertTextContains("bins out", substring = true)
    }

    @Test
    fun at9ACancelledRecogniserLeavesTheFieldAlone() {
        registerRecogniser()
        form()
        compose.onNodeWithText("What needs doing?").performTextInput("Call mum")
        compose.onNodeWithContentDescription("Say it").performClick()
        val started = shadowOf(compose.activity).nextStartedActivityForResult
        shadowOf(compose.activity).receiveResult(started.intent, Activity.RESULT_CANCELED, null)
        compose.waitForIdle()
        compose.onNode(hasSetTextAction()).assertTextContains("Call mum")
    }

    @Test
    fun at9NoRecogniserNoMic() {
        form()
        compose.onNodeWithText("What needs doing?").performClick()
        compose.onNodeWithContentDescription("Say it").assertDoesNotExist()
        compose.onNodeWithText("Say it or type it").assertDoesNotExist()
    }
}
