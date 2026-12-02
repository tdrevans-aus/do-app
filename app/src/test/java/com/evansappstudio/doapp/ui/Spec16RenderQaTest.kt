package com.evansappstudio.doapp.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import com.evansappstudio.doapp.data.SettingsStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import java.util.Locale

/**
 * Spec 16 QA (independent tester), on screen and on the device side (Robolectric).
 * Spec 17 (2 Dec 2026), foundation build agent: checked for list code version 2; it holds no
 * list codes or framing, so nothing in it needed to change.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h2400dp")
class Spec16RenderQaTest {
    val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val chain: org.junit.rules.RuleChain = org.junit.rules.RuleChain.outerRule(object : org.junit.rules.ExternalResource() {
        override fun before() {
            val app = ApplicationProvider.getApplicationContext<Context>()
            shadowOf(app.packageManager).addActivityIfNotPresent(android.content.ComponentName(app, ComponentActivity::class.java))
        }
    }).around(compose)

    // QA: fails until the import screen shows something to act on when it has no state. The nav
    // stack is saved (rememberSaveable) but SysdViewModel.importState is not, so after Android stops
    // Do while the import screen is open (for example while the person copies a code in the browser)
    // the screen comes back as an empty page: no title, no field, no Not now. Only system Back leaves.
    @Test
    fun qaAnEmptyImportStateStillOffersAWayOut() {
        compose.setContent {
            DoLookTheme {
                ImportContent(
                    state = null,
                    ticked = remember { mutableStateMapOf() }, dates = remember { mutableStateMapOf() }, topicOpen = remember { mutableStateMapOf() },
                    onSubmit = {}, onUseRegion = {}, onUseAreas = {}, onAdd = { _, _ -> }, onClose = {},
                )
            }
        }
        val shown = compose.onAllNodes(hasText("Not now") or hasText("Enter a code from the website")).fetchSemanticsNodes()
        assertTrue("the import screen with no state is an empty page", shown.isNotEmpty())
    }

    // QA: fails until the install referrer state is kept out of Android's own backup. It is in
    // do_settings.xml, which backup_rules.xml and data_extraction_rules.xml include. Someone who
    // uninstalls Do, builds a list on the website and reinstalls through the Play link gets the old
    // "done" restored before first launch, so the list is silently never read.
    @Test
    fun qaTheReferrerStateIsNotInAndroidBackup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        SettingsStore(context).setInstallReferrerState("qa-sentinel-16")
        val res = listOf(File("src/main/res/xml"), File("app/src/main/res/xml")).first { it.isDirectory }
        val included = listOf("backup_rules.xml", "data_extraction_rules.xml").flatMap { name ->
            Regex("""<include\s+domain="sharedpref"\s+path="([^"]+)\.xml"""").findAll(File(res, name).readText()).map { it.groupValues[1] }.toList()
        }.toSet()
        assertTrue(included.isNotEmpty())
        val backedUp = included.filter { prefs ->
            context.getSharedPreferences(prefs, Context.MODE_PRIVATE).all.values.any { it == "qa-sentinel-16" }
        }
        assertEquals("the referrer state is in backed-up prefs $backedUp", emptyList<String>(), backedUp)
    }

    @Test
    fun qaTheRecogniserIntentAndResults() {
        val intent = Speech.intent("What needs doing?", Locale.forLanguageTag("en-AU"))
        assertEquals(RecognizerIntent.ACTION_RECOGNIZE_SPEECH, intent.action)
        assertEquals(RecognizerIntent.LANGUAGE_MODEL_FREE_FORM, intent.getStringExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL))
        assertEquals("en-AU", intent.getStringExtra(RecognizerIntent.EXTRA_LANGUAGE))
        assertFalse(intent.hasExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE))
        assertNull(Speech.intent(null).getStringExtra(RecognizerIntent.EXTRA_PROMPT))
        fun result(vararg heard: String) = Intent().putStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS, arrayListOf(*heard))
        assertEquals("bins out every Thursday at 7pm", Speech.text(Activity.RESULT_OK, result("  bins out every Thursday at 7pm ", "bins")))
        assertNull(Speech.text(Activity.RESULT_CANCELED, result("bins")))
        assertNull(Speech.text(Activity.RESULT_OK, null))
        assertNull(Speech.text(Activity.RESULT_OK, Intent()))
        assertNull(Speech.text(Activity.RESULT_OK, result()))
        assertNull(Speech.text(Activity.RESULT_OK, result("   ")))
        // No recogniser on this Robolectric device: nothing resolves, so the mic is hidden.
        assertFalse(Speech.available(ApplicationProvider.getApplicationContext()))
    }

    @Test
    fun qaNoMicrophonePermissionInTheManifest() {
        val manifest = listOf(File("src/main/AndroidManifest.xml"), File("app/src/main/AndroidManifest.xml")).first { it.isFile }.readText()
        assertFalse(manifest.contains("RECORD_AUDIO"))
        assertTrue(manifest.contains("android.speech.action.RECOGNIZE_SPEECH"))
    }
}
