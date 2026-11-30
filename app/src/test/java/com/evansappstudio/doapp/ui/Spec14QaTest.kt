package com.evansappstudio.doapp.ui

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import com.evansappstudio.doapp.MainActivity
import com.evansappstudio.doapp.alarm.AlertLevel
import com.evansappstudio.doapp.alarm.DateParser
import com.evansappstudio.doapp.alarm.PostponeMode
import com.evansappstudio.doapp.alarm.QuickTimeSlot
import com.evansappstudio.doapp.alarm.QuickTimeUnit
import com.evansappstudio.doapp.alarm.QuickTimes
import com.evansappstudio.doapp.alarm.QuickTimesSettings
import com.evansappstudio.doapp.alarm.RepeatText
import com.evansappstudio.doapp.alarm.ShortcutAnchor
import com.evansappstudio.doapp.alarm.SnoozeDue
import com.evansappstudio.doapp.alarm.SnoozeKind
import com.evansappstudio.doapp.alarm.SnoozeReceiver
import com.evansappstudio.doapp.backup.BackupCodec
import com.evansappstudio.doapp.backup.BackupDecode
import com.evansappstudio.doapp.backup.BackupDocument
import com.evansappstudio.doapp.backup.BackupNames
import com.evansappstudio.doapp.backup.PortableSettings
import com.evansappstudio.doapp.data.RepeatChoice
import com.evansappstudio.doapp.data.RepeatPresets
import com.evansappstudio.doapp.data.RepeatPromptMode
import com.evansappstudio.doapp.data.SettingsStore
import com.evansappstudio.doapp.data.WeekStart
import com.evansappstudio.doapp.notify.ReminderNotifier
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
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale

/**
 * Spec 14 QA (independent checks by the Claude test agent, 30 Nov 2026 AWST).
 * Tests marked "QA: fails until ..." expose a bug and are expected to fail until it is fixed.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h1800dp")
class Spec14QaTest {
    val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val chain: org.junit.rules.RuleChain = org.junit.rules.RuleChain.outerRule(object : org.junit.rules.ExternalResource() {
        override fun before() {
            val app = ApplicationProvider.getApplicationContext<Context>()
            shadowOf(app.packageManager).addActivityIfNotPresent(android.content.ComponentName(app, ComponentActivity::class.java))
        }
    }).around(compose)

    private val perth: ZoneId = ZoneId.of("Australia/Perth")
    private val clock = ZonedDateTime.of(2026, 11, 25, 14, 0, 0, 0, perth).toInstant().toEpochMilli()
    private val hour = 3_600_000L

    /** Spec 3's twelve factory slots (Due's grid), as every pre-Spec 14 backup and runner restore wrote them. */
    private val oldTwelve = listOf(
        QuickTimeSlot(SnoozeKind.AT_TIME, 570, QuickTimeUnit.MINUTE),
        QuickTimeSlot(SnoozeKind.AT_TIME, 720, QuickTimeUnit.MINUTE),
        QuickTimeSlot(SnoozeKind.AT_TIME, 1110, QuickTimeUnit.MINUTE),
        QuickTimeSlot(SnoozeKind.AT_TIME, 1320, QuickTimeUnit.MINUTE),
        QuickTimeSlot(SnoozeKind.FROM_NOW, 10, QuickTimeUnit.MINUTE),
        QuickTimeSlot(SnoozeKind.FROM_NOW, 1, QuickTimeUnit.HOUR),
        QuickTimeSlot(SnoozeKind.FROM_NOW, 3, QuickTimeUnit.HOUR),
        QuickTimeSlot(SnoozeKind.FROM_NOW, 1, QuickTimeUnit.DAY),
        QuickTimeSlot(SnoozeKind.FROM_NOW, -10, QuickTimeUnit.MINUTE),
        QuickTimeSlot(SnoozeKind.FROM_NOW, -1, QuickTimeUnit.HOUR),
        QuickTimeSlot(SnoozeKind.FROM_NOW, -3, QuickTimeUnit.HOUR),
        QuickTimeSlot(SnoozeKind.FROM_NOW, -1, QuickTimeUnit.DAY),
    )

    private fun document(slots: List<QuickTimeSlot>) = BackupDocument(
        schemaVersion = BackupNames.SCHEMA_VERSION,
        appId = BackupNames.APP_ID,
        appVersionName = "1.0",
        exportedAt = 1L,
        settings = PortableSettings(
            defaultNagMinutes = 5,
            snooze = SnoozeDue.DEFAULTS,
            quickTimes = QuickTimesSettings(slots, PostponeMode.AUTO),
            weekStart = WeekStart.MONDAY,
            parseDates = true,
            defaultAlertLevel = AlertLevel.STANDARD,
            repeatPromptMode = RepeatPromptMode.PROMPT,
        ),
        reminders = emptyList(),
    )

    private fun shownLabels(store: SettingsStore): List<String> =
        store.quickTimes().slots.take(QuickTimes.SHOWN_COUNT).map { QuickTimes.label(it, false, Locale.US, clock, perth) }

    // --- B1: Due's twelve come back from older data ---------------------------------------

    // QA: fails until stored Spec 3 factory slots (from any pre-Spec 14 backup, or the Spec 4 runner's restore) are migrated to Do's defaults
    @Test
    fun qaRestoringAPreSpec14BackupDoesNotBringBackDuesTwelve() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = SettingsStore(context)
        // A backup written before Spec 14 has every slot, at Spec 3's factory values, with no anchor.
        val old = BackupCodec.encode(document(oldTwelve)).replace(Regex(",?\\s*\"anchor\"\\s*:\\s*\"[A-Z_]+\""), "")
        val decoded = (BackupCodec.decode(old) as BackupDecode.Ok).document
        store.replacePortable(decoded.settings)
        val shown = shownLabels(store)
        assertEquals(
            "Add shows Due's grid after restoring an older backup: $shown",
            emptyList<String>(),
            shown.filter { it in DueWordingTest.OLD_TWELVE },
        )
    }

    @Test
    fun qaAllTwelveAnchoredSlotsRoundTripThroughABackupAndSettings() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = SettingsStore(context)
        val slots = QuickTimes.FACTORY.toMutableList()
        slots[5] = QuickTimeSlot(SnoozeKind.AT_TIME, 13 * 60, QuickTimeUnit.MINUTE, ShortcutAnchor.SUNDAY)
        slots[6] = QuickTimeSlot(SnoozeKind.FROM_NOW, 3, QuickTimeUnit.DAY, ShortcutAnchor.NOW)
        slots[7] = QuickTimeSlot(SnoozeKind.FROM_NOW, -2, QuickTimeUnit.HOUR) // Earlier, Spec 3 DRAFT
        val decoded = (BackupCodec.decode(BackupCodec.encode(document(slots))) as BackupDecode.Ok).document
        store.replacePortable(decoded.settings)
        assertEquals(slots, store.quickTimes().slots)
        assertEquals(slots, store.portable().quickTimes.slots)
    }

    // --- B2: Edit re-applies words already in a saved title --------------------------------

    private fun renderEdit(initialTitle: String, initialDue: Long, saved: MutableList<Pair<String, Long>>) {
        compose.setContent {
            DoLookTheme(dark = false) {
                ReminderForm(
                    mode = FormMode.EDIT,
                    formKey = "qa-edit",
                    initialTitle = initialTitle,
                    initialDueAt = initialDue,
                    initialNagMinutes = 5,
                    onBack = {},
                    onSave = { title, due, _, _, _, _ -> saved += title to due },
                    shortcuts = QuickTimes.FACTORY.take(QuickTimes.SHOWN_COUNT),
                    postpone = QuickTimes.DEFAULT_POSTPONE,
                    clock = { clock },
                    zone = perth,
                )
            }
        }
    }

    @Test
    fun qaEditAppendingToASavedTitleDoesNotReapplyItsWords() {
        // A title saved after Undo; the reminder is due next week, not tomorrow.
        val due = clock + 7 * 24 * hour
        val saved = ArrayList<Pair<String, Long>>()
        renderEdit("Call mum tomorrow", due, saved)
        compose.onNodeWithText("Call mum tomorrow").performTextReplacement("Call mum tomorrow re Xmas")
        compose.onNodeWithText("Do understood").assertDoesNotExist()
        compose.onNodeWithText("Save").performClick()
        assertEquals("Call mum tomorrow re Xmas" to due, saved.last())
    }

    // QA: fails until Edit's "already in the saved title" check survives an edit before the date words (B2)
    @Test
    fun qaEditFixingATypoBeforeTheDateWordsDoesNotMoveTheReminder() {
        val due = clock + 7 * 24 * hour
        val saved = ArrayList<Pair<String, Long>>()
        renderEdit("Cal mum tomorrow", due, saved)
        // The user only fixes the typo. "tomorrow" was already in the saved title.
        compose.onNodeWithText("Cal mum tomorrow").performTextReplacement("Call mum tomorrow")
        compose.onNodeWithText("Save").performClick()
        assertEquals("Call mum tomorrow" to due, saved.last())
    }

    // --- Preview (QA O2, decided by the coordinator for Gareth): what you see is what you save ---
    // Was qaPreviewSavesTheTidiedTitleNotWhatTheFieldShows, which pinned the first build's behaviour
    // (saved title differed from the field). O2 reversed that call; the test now pins the new one.

    @Test
    fun qaPreviewSavesWhatTheFieldShows() {
        val saved = ArrayList<Pair<String, Long>>()
        compose.setContent {
            DoLookTheme(dark = false) {
                ReminderForm(
                    mode = FormMode.ADD,
                    formKey = "qa-add",
                    initialTitle = "",
                    initialDueAt = null,
                    initialNagMinutes = 5,
                    onBack = {},
                    onSave = { title, due, _, _, _, _ -> saved += title to due },
                    shortcuts = QuickTimes.FACTORY.take(QuickTimes.SHOWN_COUNT),
                    postpone = QuickTimes.DEFAULT_POSTPONE,
                    clock = { clock },
                    zone = perth,
                )
            }
        }
        val typed = "Watch Friday Night Lights"
        compose.onNodeWithText("What needs doing?").performTextReplacement(typed)
        compose.mainClock.advanceTimeBy(ParsePreview.SETTLE_MS + 200)
        compose.onNode(androidx.compose.ui.test.hasSetTextAction() and hasText("Watch Night Lights")).assertExists()
        compose.onNodeWithText("Do understood").assertExists()
        compose.onAllNodes(hasText("Save") and hasClickAction())[0].performClick()
        val expected = DateParser.parse(typed, clock, startingDraft(null, clock, perth), perth)!!
        assertEquals("Watch Night Lights" to expected.dueAt, saved.last())
    }

    // --- B3: dark theme on the Assistants approval card -----------------------------------------

    // QA: fails until AssistantsScreen uses the palette's assistant tokens instead of fixed light colours
    @Test
    fun qaAssistantsScreenUsesThePaletteSoDarkThemeTextIsReadable() {
        val source = projectFile("src/main/java/com/evansappstudio/doapp/ui/AssistantsScreen.kt").readText()
        val fixed = Regex("Color\\(0x([0-9A-Fa-f]{8})\\)").findAll(source).map { it.groupValues[1] }.toList()
        // The approval card draws the default content colour (Ink) and Secondary on the fixed light ground.
        val ground = androidx.compose.ui.graphics.Color(0xFFE8EFFB)
        val darkInk = DoContrast.ratio(DoPalette.Dark.ink, ground)
        val darkSecondary = DoContrast.ratio(DoPalette.Dark.secondary, ground)
        assertEquals(
            "fixed colours $fixed; dark ink on the card %.2f:1, dark secondary %.2f:1".format(darkInk, darkSecondary),
            emptyList<String>(),
            fixed,
        )
    }

    // --- Notification actions -------------------------------------------------------------------

    @Test
    fun qaNotificationActionsAreDoneTenMinutesAndLaterWithTheirIntents() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val notifier = ReminderNotifier(context) { SnoozeDue.DEFAULTS }
        notifier.show(42L, "Bins", clock, AlertLevel.STANDARD)
        val manager = context.getSystemService(NotificationManager::class.java)
        val posted = shadowOf(manager).allNotifications.firstOrNull { it.extras.getString("android.title") == "Bins" }
        assertNotNull("no notification posted", posted)
        val actions = posted!!.actions.toList()
        assertEquals(listOf("Done", "+10 min", "Later…"), actions.map { it.title.toString() })
        val ten = shadowOf(actions[1].actionIntent).savedIntent
        assertEquals(SnoozeReceiver.ACTION, ten.action)
        assertEquals(SnoozeDue.TEN_MINUTES_INDEX, ten.getIntExtra(SnoozeReceiver.EXTRA_OPTION, -1))
        assertEquals(SnoozeDue.TEN_MINUTES, SnoozeReceiver.optionFrom(ten))
        assertEquals(Uri.parse("doapp://snooze/42/3"), ten.data)
        val later = shadowOf(actions[2].actionIntent).savedIntent
        assertEquals(42L, MainActivity.parseLaterId(later))
        // Channel ids are unchanged; only the names are Do's.
        assertEquals("Loud reminders", manager.getNotificationChannel(ReminderNotifier.CRITICAL_CHANNEL_ID)?.name)
        assertEquals("Alarm reminders", manager.getNotificationChannel(ReminderNotifier.PROMINENT_CHANNEL_ID)?.name)
        assertEquals("reminders_critical", ReminderNotifier.CRITICAL_CHANNEL_ID)
        assertEquals("reminders_prominent", ReminderNotifier.PROMINENT_CHANNEL_ID)
    }

    // QA: fails until ensureSpecialChannel renames an existing channel (upgraded phones keep "Critical/Prominent reminders")
    @Test
    fun qaUpgradedPhoneSeesDosChannelNames() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = context.getSystemService(NotificationManager::class.java)
        // The channels as Spec 5 created them on a phone that already has Do installed.
        for ((id, old) in listOf(ReminderNotifier.CRITICAL_CHANNEL_ID to "Critical reminders", ReminderNotifier.PROMINENT_CHANNEL_ID to "Prominent reminders")) {
            manager.createNotificationChannel(android.app.NotificationChannel(id, old, NotificationManager.IMPORTANCE_HIGH).apply { description = old })
        }
        ReminderNotifier(context) { SnoozeDue.DEFAULTS }.ensureChannelsCreated()
        assertEquals(
            listOf("Loud reminders", "Alarm reminders"),
            listOf(ReminderNotifier.CRITICAL_CHANNEL_ID, ReminderNotifier.PROMINENT_CHANNEL_ID).map { manager.getNotificationChannel(it)?.name.toString() },
        )
    }

    @Test
    fun qaLaterLinkOnlyAcceptsDosOwnScheme() {
        assertEquals(7L, MainActivity.parseLaterId(Intent().setData(Uri.parse("doapp://later/7"))))
        assertEquals(null, MainActivity.parseLaterId(Intent().setData(Uri.parse("https://later/7"))))
        assertEquals(null, MainActivity.parseLaterId(Intent().setData(Uri.parse("doapp://open/7"))))
        assertEquals(null, MainActivity.parseLaterId(Intent().setData(Uri.parse("doapp://later/x"))))
    }

    // --- Repeat menu: every Spec 4 choice still reachable -------------------------------------------

    @Test
    fun qaRepeatMenuOffersEveryChoiceInDosOrderAndEachPresetRoundTrips() {
        val picked = ArrayList<RepeatChoice>()
        val zone = ZoneId.systemDefault()
        val due = ZonedDateTime.of(2026, 11, 25, 17, 30, 0, 0, zone).toInstant().toEpochMilli() // a Wednesday
        compose.setContent {
            DoLookTheme(dark = false) {
                RepeatMenuDialog(
                    dueAt = due,
                    rule = null,
                    patternDueAt = null,
                    is24Hour = false,
                    weekStart = WeekStart.MONDAY,
                    onSelect = { picked += it },
                    onDismiss = {},
                )
            }
        }
        val labels = listOf("Never", "Every day", "Weekdays", "Every week on Wednesday", "Every month on the 25th", "Every year on 25 Nov", "Custom…")
        for (label in labels) {
            compose.onNode(hasText(label, substring = true) and hasClickAction()).performClick()
        }
        assertEquals(RepeatChoice.entries.toList(), picked.toList())
        for (choice in listOf(RepeatChoice.DAILY, RepeatChoice.WEEKDAYS, RepeatChoice.WEEKLY, RepeatChoice.MONTHLY, RepeatChoice.YEARLY)) {
            val rule = RepeatText.presetRule(choice, due, zone)
            assertNotNull(choice.name, rule)
            assertEquals(choice, RepeatPresets.choice(rule, due, zone))
        }
    }

    // --- AT-1 gaps: the rest of the Due review's list ---------------------------------------------------

    @Test
    fun qaNoOtherDueReviewPhraseInStringsOrSources() {
        val strings = Regex("<(string|item)[^>]*>(.*?)</\\1>", RegexOption.DOT_MATCHES_ALL)
            .findAll(projectFile("src/main/res/values/strings.xml").readText())
            .map { it.groupValues[2].replace("&amp;", "&").replace("\\'", "'").replace("\\\"", "\"").trim() }
            .toList()
        val literals = projectFile("src/main/java").walkTopDown().filter { it.isFile && it.extension == "kt" }.flatMap { file ->
            file.readLines()
                .filterNot { line -> line.trim().let { it.startsWith("//") || it.startsWith("*") || it.startsWith("/*") } }
                .flatMap { line -> Regex("\"((?:[^\"\\\\]|\\\\.)*)\"").findAll(line).map { it.groupValues[1] }.toList() }
        }.toList()
        val all = strings + literals
        // Whole-string bans: the old preview buttons and menu items as they stood alone.
        val exact = setOf("Keep", "Set", "Set to", "Snooze to…", "Snooze to...", "Mark Done", "Customise times")
        // Substring bans not in DueWordingTest.
        val contains = listOf(
            "Auto Snooze", "Upgrade Pass", "Quick Access", "each month at", "after completion",
            "Mondays ", "Tuesdays ", "Wednesdays ", "Thursdays ", "Fridays ", "Saturdays ", "Sundays ",
            "Critical Alert", "Prominent Alert",
        )
        val hits = all.filter { it in exact } + all.filter { text -> contains.any { text.contains(it) } }
        assertEquals(emptyList<String>(), hits)
    }

    // --- Runner check (qa/run-spec-05.ps1 cannot run here) -------------------------------------------

    // QA: fails until run-spec-05 AT-09 matches the Done action title, not any "done" in dumpsys
    @Test
    fun qaSpec05RunnerDoneCheckIsSpecific() {
        val script = projectFile("../qa/run-spec-05.ps1").readText()
        val pattern = Regex("\\\$done = \\\$dump -c?match '([^']*)'").find(script)?.groupValues?.get(1)
        assertNotNull(pattern)
        // PowerShell -match is case-insensitive; 'Done' also matches DoneReceiver and doapp://done/ in dumpsys.
        assertTrue(
            "AT-09 pattern '$pattern' matches a dump with no Done action",
            !Regex(pattern!!, RegexOption.IGNORE_CASE).containsMatchIn("PendingIntent{ doapp://done/12 cmp=com.evansappstudio.doapp/.alarm.DoneReceiver }"),
        )
    }

    private fun projectFile(path: String): File =
        listOf(File(path), File("app/$path"), File(path.removePrefix("../"))).firstOrNull { it.exists() } ?: error("missing $path")
}
