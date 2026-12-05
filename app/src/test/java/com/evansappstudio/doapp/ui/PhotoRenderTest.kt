package com.evansappstudio.doapp.ui

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ResolveInfo
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Looper
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.evansappstudio.doapp.DoApp
import com.evansappstudio.doapp.alarm.AlarmScreen
import com.evansappstudio.doapp.alarm.QuickTimes
import com.evansappstudio.doapp.data.Reminder
import com.evansappstudio.doapp.photo.PhotoNames
import com.evansappstudio.doapp.photo.PhotoStore
import kotlinx.coroutines.Dispatchers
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
import java.io.ByteArrayOutputStream
import java.time.ZoneId

// Spec 19 on screen: the thumbnail on a card, the photo block in the form, the alarm screen, and the
// content descriptions. Photos here are real files in the app's own photo store.
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h2400dp")
class PhotoRenderTest {
    val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val chain: org.junit.rules.RuleChain = org.junit.rules.RuleChain.outerRule(object : org.junit.rules.ExternalResource() {
        override fun before() {
            val app = ApplicationProvider.getApplicationContext<Context>()
            shadowOf(app.packageManager).addActivityIfNotPresent(ComponentName(app, ComponentActivity::class.java))
        }
    }).around(compose)

    private val perth = ZoneId.of("Australia/Perth")
    private val now = 1_796_000_000_000L

    private fun appStore(): PhotoStore =
        (ApplicationProvider.getApplicationContext<Context>() as DoApp).container.photos

    private fun storedPhoto(): String {
        val bitmap = Bitmap.createBitmap(120, 80, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.MAGENTA) }
        val bytes = ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }.toByteArray()
        return appStore().importBytes(bytes)!!
    }

    private fun reminder(title: String, photo: String?) = Reminder(
        id = 1,
        uuid = "u1",
        title = title,
        dueAt = now + 3_600_000L,
        nagMinutes = 5,
        createdAt = 0,
        photoName = photo,
    )

    // Decode on the main thread so Compose idling covers the load. On Robolectric the
    // test shares the main thread, and waitUntil does not always pump a Dispatchers.IO
    // result back into the composition before it times out.
    private fun show(content: @Composable () -> Unit) {
        compose.setContent {
            CompositionLocalProvider(LocalPhotoDecodeDispatcher provides Dispatchers.Main.immediate) {
                content()
            }
        }
    }

    private fun row(reminder: Reminder) {
        show {
            DoLookTheme(dark = false) {
                ReminderRow(reminder, now, perth, false, onOpen = {}, onDone = {}, onDelete = {})
            }
        }
    }

    private fun waitForPhotoCount(description: String, count: Int) {
        compose.waitUntil(5_000) {
            shadowOf(Looper.getMainLooper()).idle()
            compose.onAllNodesWithContentDescriptionCount(description) == count
        }
    }

    @Test
    fun aCardWithAPhotoShowsAThumbnailDescribedAsPhotoForTheTitle() {
        row(reminder("Fix this", storedPhoto()))
        waitForPhotoCount("Photo for Fix this", 1)
        compose.onNodeWithContentDescription("Photo for Fix this").assertIsDisplayed()
        // The title is exactly what was typed.
        compose.onNodeWithText("Fix this").assertIsDisplayed()
    }

    @Test
    fun tappingTheThumbnailOpensTheFullPhotoAndCloseGoesBack() {
        row(reminder("Fix this", storedPhoto()))
        waitForPhotoCount("Photo for Fix this", 1)
        compose.onNodeWithContentDescription("Photo for Fix this").performClick()
        waitForPhotoCount("Photo for Fix this", 2)
        compose.onNodeWithText("Close photo").performClick()
        waitForPhotoCount("Photo for Fix this", 1)
    }

    @Test
    fun aCardWithoutAPhotoShowsNoThumbnail() {
        row(reminder("Fix this", null))
        compose.onNodeWithText("Fix this").assertIsDisplayed()
        assertEquals(0, compose.onAllNodesWithContentDescriptionCount("Photo for Fix this"))
    }

    @Test
    fun aCardWhosePhotoFileIsGoneDrawsNothingAndDoesNotCrash() {
        row(reminder("Fix this", PhotoNames.create()))
        compose.onNodeWithText("Fix this").assertIsDisplayed()
        compose.waitForIdle()
        assertEquals(0, compose.onAllNodesWithContentDescriptionCount("Photo for Fix this"))
    }

    @Test
    fun theAlarmScreenShowsThePhotoToo() {
        val name = storedPhoto()
        show {
            DoLookTheme(dark = false) {
                AlarmScreen("Fix this", "Wed 25 Nov, 6 pm", 5, {}, {}, {}, photo = name)
            }
        }
        waitForPhotoCount("Photo for Fix this", 1)
        compose.onNodeWithContentDescription("Photo for Fix this").assertIsDisplayed()
        compose.onNodeWithText("Done").assertIsDisplayed()
    }

    private fun form(state: PhotoFormState?, title: String = "Fix this") {
        show {
            DoLookTheme(dark = false) {
                ReminderForm(
                    mode = FormMode.ADD,
                    formKey = "photo",
                    initialTitle = title,
                    initialDueAt = null,
                    initialNagMinutes = 5,
                    onBack = {},
                    onSave = { _, _, _, _, _, _ -> },
                    shortcuts = QuickTimes.FACTORY.take(QuickTimes.SHOWN_COUNT),
                    postpone = QuickTimes.DEFAULT_POSTPONE,
                    clock = { now },
                    zone = perth,
                    photo = state,
                )
            }
        }
    }

    @Test
    fun theFormHasNoPhotoBlockUnlessItIsGivenOne() {
        form(null)
        compose.onNodeWithText("Fix this").assertIsDisplayed()
        assertEquals(0, compose.onAllNodesWithTextCount("Choose photo"))
    }

    @Test
    fun theFormOffersChoosePhotoAndHidesTakePhotoWhenThereIsNoCameraApp() {
        form(PhotoFormState(appStore(), null, null) {})
        compose.onNodeWithText("Choose photo").performScrollTo().assertIsDisplayed()
        assertEquals(0, compose.onAllNodesWithTextCount("Take photo"))
        assertEquals(0, compose.onAllNodesWithTextCount("Remove photo"))
    }

    @Test
    fun theFormOffersTakePhotoWhenACameraAppExists() {
        val app = ApplicationProvider.getApplicationContext<Context>()
        val info = ResolveInfo().apply {
            activityInfo = ActivityInfo().apply {
                packageName = "com.example.camera"
                name = "com.example.camera.Capture"
            }
        }
        shadowOf(app.packageManager).addResolveInfoForIntent(Intent(MediaStore.ACTION_IMAGE_CAPTURE), info)
        form(PhotoFormState(appStore(), null, null) {})
        compose.onNodeWithText("Take photo").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun removeDropsAPhotoAddedInThisFormAndDeletesItsFile() {
        val store = appStore()
        val added = storedPhoto()
        val changes = ArrayList<String?>()
        form(PhotoFormState(store, added, initial = null) { changes += it })
        compose.onNodeWithText("Remove photo").performScrollTo().performClick()
        assertEquals(listOf<String?>(null), changes)
        assertFalse(store.exists(added))
    }

    @Test
    fun removeKeepsTheFileOfAPhotoTheReminderAlreadyHadUntilSave() {
        val store = appStore()
        val original = storedPhoto()
        val changes = ArrayList<String?>()
        form(PhotoFormState(store, original, initial = original) { changes += it })
        compose.onNodeWithText("Remove photo").performScrollTo().performClick()
        assertEquals(listOf<String?>(null), changes)
        assertTrue(store.exists(original))
    }

    @Test
    fun aPhotoMissingFromThePhoneIsSaidSoInTheFormAndCanBeRemoved() {
        val gone = PhotoNames.create()
        val changes = ArrayList<String?>()
        form(PhotoFormState(appStore(), gone, initial = gone) { changes += it })
        compose.onNodeWithText("This photo is no longer on this phone").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Remove photo").performScrollTo().performClick()
        assertNull(changes.single())
    }

    @Test
    fun theFormShowsThePhotoWithItsDescription() {
        val name = storedPhoto()
        form(PhotoFormState(appStore(), name, initial = name) {}, title = "Fix this")
        waitForPhotoCount("Photo for Fix this", 1)
        compose.onNodeWithContentDescription("Photo for Fix this").performScrollTo().assertIsDisplayed()
    }

    private fun androidx.compose.ui.test.junit4.AndroidComposeTestRule<*, *>.onAllNodesWithContentDescriptionCount(text: String): Int =
        onAllNodes(androidx.compose.ui.test.hasContentDescription(text)).fetchSemanticsNodes().size

    private fun androidx.compose.ui.test.junit4.AndroidComposeTestRule<*, *>.onAllNodesWithTextCount(text: String): Int =
        onAllNodes(androidx.compose.ui.test.hasText(text)).fetchSemanticsNodes().size
}
