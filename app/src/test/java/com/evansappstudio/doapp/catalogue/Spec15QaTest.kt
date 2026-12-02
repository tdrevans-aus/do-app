package com.evansappstudio.doapp.catalogue

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.evansappstudio.doapp.alarm.ReminderCategory
import com.evansappstudio.doapp.data.RepeatUnit
import com.evansappstudio.doapp.ui.CatalogueContent
import com.evansappstudio.doapp.ui.DoLookTheme
import com.evansappstudio.doapp.ui.TodayCard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

/**
 * Spec 15 QA (Claude test agent, 1 Dec 2026 AWST). Gaps in the build's tests and the bugs
 * QA found. A test marked "QA: fails until ..." fails on b0ad597 on purpose.
 *
 * Spec 17 (2 Dec 2026), foundation build agent: only wording and region expectations changed
 * (US English titles and topic names, "attic" for "roof space", and no Australia-only jobs);
 * the checks are otherwise QA's. Also covers Spec15QaRenderTest below.
 */
class Spec15QaTest {
    private val catalogue: Catalogue by lazy { bundled() }
    private val regions = listOf(Region("AU-WA"), Region("AU-NSW"), Region("AU"), Region("AU-TAS"), Region.OUTSIDE)

    // ---- Migration: schema 1 still reads ---------------------------------------------------------

    /** The Spec 11 (schema 1) shape of the safety switch item, NSW rule as shipped in catalogue v1. */
    private val schema1 = """{ "schema": 1, "catalogueVersion": 1, "items": [
        { "id": "home-safety-switch-test", "version": 1, "category": "home", "title": "Test the safety switches",
          "why": "Pressing the test button confirms the switch will cut power in a fault. Check your state's recommended interval.",
          "interval": { "every": 3, "unit": "MONTH" }, "repeatFrom": "COMPLETION", "suggestedMonth": null,
          "suggestedTime": "09:00", "alertLevel": "NORMAL", "regions": ["AU"], "stateVaries": true,
          "stateRules": { "AU-NSW": { "interval": { "every": 6, "unit": "MONTH" },
            "why": "Pressing the test button confirms the switch will cut power in a fault. NSW guidance says at least every 6 months." } },
          "hiddenIn": [], "needsDate": false, "priority": 88, "related": [], "keywords": ["rcd"], "health": false, "link": null }
    ] }"""

    @Test
    fun schema1FileStillParsesWithStateRulesAsLocalRules() {
        val parse = CatalogueParser.parse(schema1)
        assertEquals(emptyList<String>(), parse.skipped)
        val item = parse.catalogue.item("home-safety-switch-test")!!
        assertTrue(item.rulesVary)
        assertEquals(setOf("AU-NSW"), item.localRules.keys)
        // No topic in schema 1: the job is a topic of its own.
        assertEquals("home-safety-switch-test", item.topic.id)
        assertEquals(CatalogueInterval(6, RepeatUnit.MONTH), CatalogueFilter.localise(item, Region("AU-NSW")).interval)
    }

    // QA: fails until a schema-1 stateRules why is read as a replacement (Spec 11 meaning), not appended
    @Test
    fun schema1StateWhyIsNotDuplicatedWhenReadAsAnOverlay() {
        val item = CatalogueParser.parse(schema1).catalogue.item("home-safety-switch-test")!!
        val why = CatalogueFilter.localise(item, Region("AU-NSW")).why
        val times = Regex("Pressing the test button").findAll(why).count()
        assertEquals("schema 1 NSW why reads: $why", 1, times)
        assertFalse(why, why.contains("Check your state's recommended interval."))
    }

    @Test
    fun aV1IdThatWasMergedAwayHasNoItemSoEditShowsNoBox() {
        // ReminderViewModel.catalogueWhy falls back to catalogue.item(id): null hides the box.
        assertEquals(null, catalogue.item("renter-smoke-alarm-test"))
        // Every v1 id whose words changed still resolves, so Edit shows the current why.
        listOf("home-roof-check", "home-gutters-clean", "health-gp-checkup", "money-super-check", "renter-repairs-list").forEach {
            assertNotNull(it, catalogue.item(it))
        }
    }

    // ---- Content gaps ----------------------------------------------------------------------------

    @Test
    fun topicNamesAreSharedTextToo() {
        val hits = catalogue.items.map { it.topic.name }.distinct().flatMap { name -> Spec15CatalogueTest.banned(name).map { "$name: $it" } }
        assertEquals(emptyList<String>(), hits)
    }

    @Test
    fun localWhyNeverRepeatsTheSharedWhy() {
        catalogue.items.forEach { item ->
            item.localRules.forEach { (code, rule) ->
                val why = rule.why ?: return@forEach
                assertFalse("${item.id} $code", item.why.contains(why) || why.contains(item.why))
                assertTrue("${item.id} $code ends a sentence", why.endsWith("."))
            }
        }
    }

    @Test
    fun healthItemsOnlyDeferToAProfessionalAndCarryNoLink() {
        val professional = Regex("doctor|dentist|pharmacist|pharmacy|optometrist|nurse")
        val health = catalogue.items.filter { it.health }
        assertTrue(health.size >= 10)
        // The model drops `link`; check the file: no health job carries one.
        val raw = (com.evansappstudio.doapp.backup.parseJson(bundledText()) as com.evansappstudio.doapp.backup.JsonValue.Obj)
            .fields["items"] as com.evansappstudio.doapp.backup.JsonValue.Arr
        raw.items.map { it as com.evansappstudio.doapp.backup.JsonValue.Obj }
            .filter { (it.fields["health"] as? com.evansappstudio.doapp.backup.JsonValue.Bool)?.value == true }
            .forEach { assertEquals(it.fields["id"].toString(), com.evansappstudio.doapp.backup.JsonValue.Null, it.fields["link"]) }
        health.forEach { item ->
            assertTrue("${item.id}: ${item.why}", professional.containsMatchIn(item.why))
        }
        // Everything in Health is flagged, so no health job can carry a sponsor or link later.
        catalogue.items.filter { it.category == "health" }.forEach { assertTrue(it.id, it.health) }
    }

    @Test
    fun everyHazardJobNamesAProfessionalOrSaysNotToClimb() {
        val hazard = Regex("ladder|roof|electric|mains|gas|radiator|coolant|spray|chemical|relief valve", RegexOption.IGNORE_CASE)
        val safe = Regex("licensed|professional|roofer|tyre shop|mechanic|don't climb|book someone|never open", RegexOption.IGNORE_CASE)
        val missing = catalogue.items.filter { hazard.containsMatchIn(it.why) && !safe.containsMatchIn(it.why) }.map { it.id }
        assertEquals(emptyList<String>(), missing)
    }

    // QA: fails until home-roof-check's roof-space line says to look from the hatch or switch the power off first
    @Test
    fun roofSpaceAdviceCarriesTheElectricalWarning() {
        // WA Building and Energy and Electrical Safety Office Qld: live wiring in roof spaces has
        // killed people; switch off at the switchboard before going in, step only on the joists.
        val why = catalogue.item("home-roof-check")!!.why
        // Spec 17: US English, "attic" for the roof space.
        assertTrue(why, why.contains("attic"))
        assertTrue(
            "roof space line has no electrical warning: $why",
            Regex("hatch|switch (the power )?off|power off|turn off the power", RegexOption.IGNORE_CASE).containsMatchIn(why),
        )
    }

    // ---- Topics across regions and areas ---------------------------------------------------------

    @Test
    fun picksNeverDuplicateATopicInAnyRegionOrAreaPair() {
        val sets = ReminderCategory.ALL.map { setOf(it) } + listOf(emptySet()) +
            ReminderCategory.ALL.flatMap { a -> ReminderCategory.ALL.filter { it > a }.map { setOf(a, it) } }
        for (region in regions) {
            val items = CatalogueFilter.forRegion(catalogue, region)
            for (areas in sets) {
                val groups = Picks.topicGroups(items, areas, emptySet(), ReminderCategory.ALL)
                val topics = groups.flatMap { (_, lines) -> lines.map { it.topicId } }
                assertEquals("$region $areas", topics.size, topics.toSet().size)
                // Every job of a picked area is in exactly one line.
                val jobs = groups.flatMap { (_, lines) -> lines.flatMap { l -> l.items.map { it.id } } }
                val expected = items.filter { Picks.displayArea(it.item, areas, ReminderCategory.ALL) != null }.map { it.id }
                assertEquals("$region $areas", expected.toSet(), jobs.toSet())
                assertEquals("$region $areas", jobs.size, jobs.toSet().size)
                for ((active, unlocked) in listOf(0 to false, 3 to false, 5 to false, 0 to true)) {
                    val ticked = Picks.preTicked(groups.flatMap { (_, l) -> l.flatMap { it.items } }, active, unlocked, 5, areas)
                    val tickedTopics = ticked.map { id -> items.first { it.id == id }.topic.id }
                    assertEquals("$region $areas", tickedTopics.size, tickedTopics.toSet().size)
                    val leads = groups.flatMap { (_, l) -> l.take(Picks.SHOWN_PER_AREA).map { it.lead.id } }.toSet()
                    assertTrue("$region $areas $ticked", leads.containsAll(ticked))
                    ticked.forEach { id -> items.first { it.id == id }.item.let { assertTrue(id, it.preTick && !it.needsDate) } }
                }
            }
        }
    }

    @Test
    fun insuranceTopicLeadFollowsTheRegion() {
        // Spec 17: health insurance is no longer Australia-only, so the same lead shows everywhere.
        val au = Topics.lines(CatalogueFilter.forRegion(catalogue, Region("AU-WA"))).first { it.topicId == "insurance" }
        assertEquals("money-health-insurance-review", au.lead.id)
        val outside = Topics.lines(CatalogueFilter.forRegion(catalogue, Region.OUTSIDE)).first { it.topicId == "insurance" }
        assertEquals("money-health-insurance-review", outside.lead.id)
        assertEquals(listOf("money-insurance-renewals"), outside.others.map { it.id })
    }

    @Test
    fun todayCardsShowOneJobPerTopicEveryMonthAndArea() {
        for (region in regions) {
            val items = CatalogueFilter.forRegion(catalogue, region)
            for (areas in ReminderCategory.ALL.map { setOf(it) } + listOf(emptySet())) {
                for (month in 1..12) {
                    val today = LocalDate.of(2027, month, 10)
                    val seasonal = SuggestionPolicy.decide(SuggestionInput(today, areas, emptySet(), emptyList(), items, SuggestionState.DEFAULT)).card
                    seasonal?.let { assertEquals("$region $areas $month", it.items.size, it.items.map { i -> i.topic.id }.toSet().size) }
                }
                val state = SuggestionPolicy.skipped(SuggestionState.DEFAULT, LocalDate.of(2027, 3, 1))
                val head = SuggestionPolicy.decide(SuggestionInput(LocalDate.of(2027, 3, 2), areas, emptySet(), emptyList(), items, state)).card
                head?.let { card ->
                    assertEquals(CardKind.HEAD_START, card.kind)
                    assertEquals("$region $areas", card.items.size, card.items.map { it.topic.id }.toSet().size)
                    // Each is its topic's lead.
                    val leads = Topics.lines(items).map { it.lead.id }.toSet()
                    assertTrue("$region $areas", leads.containsAll(card.items.map { it.id }))
                }
            }
        }
    }

    /**
     * Re-test: the render test proves DateQueueHost outlives the card only when the app wires it.
     * Guard the wiring, so a refactor that drops it (TodayCard then falls back to its own queue,
     * and bug 1 returns) fails here.
     */
    @Test
    fun theAppHostsTheViewModelsDateQueueOutsideTheCard() {
        fun source(name: String) = listOf("src/main/java/com/evansappstudio/doapp/ui/$name", "app/src/main/java/com/evansappstudio/doapp/ui/$name")
            .map { java.io.File(it) }.first { it.isFile }.readText()
        val app = source("RemindersUi.kt")
        assertTrue(Regex("""DateQueueHost\(sysd\.dateQueue\)""").containsMatchIn(app))
        assertTrue(Regex("""dateQueue = sysd\.dateQueue""").containsMatchIn(app))
        assertTrue(Regex("""CatalogueScreen\(\s*viewModel = sysd""").containsMatchIn(app))
        assertTrue(Regex("""dateQueue = viewModel\.dateQueue""").containsMatchIn(source("SysdScreens.kt")))
        assertTrue(source("SysdViewModel.kt").contains("val dateQueue = DateQueue()"))
    }

    @Test
    fun aRenewalAddedFromAnotherTopicNeverBlocksTheHeadStartLeads() {
        // The head start stops once anything is added (Spec 11 rule 1).
        val items = CatalogueFilter.forRegion(catalogue, Region("AU-WA"))
        val state = SuggestionPolicy.skipped(SuggestionState.DEFAULT, LocalDate.of(2027, 3, 1))
        val card = SuggestionPolicy.decide(SuggestionInput(LocalDate.of(2027, 3, 2), setOf("pets"), setOf("pets-vet-check"), emptyList(), items, state)).card
        assertEquals(null, card)
    }
}

/** Spec 15 QA: the grouped UI under Robolectric. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h2400dp")
class Spec15QaRenderTest {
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

    private val items: List<LocalItem> by lazy { CatalogueFilter.forRegion(bundled(), Region("AU-WA")) }
    private val wa = RegionSetting(Region("AU-WA"), RegionSource.AUTO, needsChoice = false)

    /** The Pets-only head start in WA: its third line is Microchip and pet license (registration needs a date). */
    private fun petsHeadStart(): SuggestionCard {
        val state = SuggestionPolicy.skipped(SuggestionState.DEFAULT, LocalDate.of(2027, 3, 1))
        val card = SuggestionPolicy.decide(SuggestionInput(LocalDate.of(2027, 3, 2), setOf("pets"), emptySet(), emptyList(), items, state)).card!!
        assertTrue(card.items.any { it.id == "pets-microchip-details" })
        return card
    }

    /** The harness keeps the card up, so the date dialog shows: proves the harness itself works. */
    @Test
    fun todayCardAddAllAsksForTheDateWhileTheCardStays() {
        val card = petsHeadStart()
        val added = ArrayList<String>()
        compose.setContent {
            TodayCard(
                card = card, doneTitle = null, onAdd = { i, _ -> added += i.id }, onOpenCatalogue = {}, onNotNow = {}, onStop = {},
                others = { item -> Topics.mates(item, items) },
                onAddAll = { list -> added += list.map { it.id } },
            )
        }
        compose.onNodeWithContentDescription("Add all in Microchip and pet license").performClick()
        compose.waitForIdle()
        assertEquals(listOf("pets-microchip-details"), added)
        compose.onNodeWithText("Cancel").assertExists()
    }

    // QA: fails until the Today card's date queue outlives the card (hoist it out of TodayCard)
    @Test
    fun headStartAddAllStillAsksForTheDateAfterTheCardGoes() {
        // As in ReminderApp: any add refreshes the card, and the head start is gone once anything
        // is added (SuggestionPolicy rule 1), so TodayCard leaves composition with its askQueue.
        var card by mutableStateOf<SuggestionCard?>(petsHeadStart())
        val added = ArrayList<String>()
        // After the fix the app keeps the queue in SysdViewModel and hosts it outside the card
        // (ReminderApp's DateQueueHost); this wiring mirrors that.
        val queue = com.evansappstudio.doapp.ui.DateQueue()
        compose.setContent {
            card?.let { shown ->
                TodayCard(
                    card = shown, doneTitle = null,
                    onAdd = { i, _ -> added += i.id; card = null },
                    onOpenCatalogue = {}, onNotNow = {}, onStop = {},
                    others = { item -> Topics.mates(item, items) },
                    onAddAll = { list -> added += list.map { it.id }; card = null },
                    dateQueue = queue,
                )
            }
            com.evansappstudio.doapp.ui.DateQueueHost(queue) { i, _, _ -> added += i.id }
        }
        compose.onNodeWithContentDescription("Add all in Microchip and pet license").performClick()
        compose.waitForIdle()
        assertEquals(listOf("pets-microchip-details"), added)
        // The registration renewal's date must still be asked for.
        compose.onNodeWithText("Cancel").assertExists()
    }

    // QA: fails until a topic's revealed jobs come after its "N more" button (TalkBack and reading order)
    @Test
    fun revealedJobsFollowTheButtonThatRevealedThem() {
        compose.setContent {
            DoLookTheme {
                CatalogueContent(items = items, added = emptySet(), region = wa, onRegion = {}, onAdd = { _, _ -> }, onRemove = {})
            }
        }
        compose.onNodeWithContentDescription("Show 1 more job in Smoke alarms").performClick()
        val toggle = compose.onNodeWithContentDescription("Hide the other jobs in Smoke alarms").getUnclippedBoundsInRoot()
        val revealed = compose.onNodeWithText("Check smoke alarm expiration dates").getUnclippedBoundsInRoot()
        assertTrue("revealed job at ${revealed.top} sits above its toggle at ${toggle.top}", revealed.top > toggle.top)
    }

    @Test
    fun topicButtonsNameTheTopicAndTheirState() {
        compose.setContent {
            DoLookTheme {
                CatalogueContent(items = items, added = setOf("home-smoke-alarm-test", "home-smoke-alarm-expiry"), region = wa, onRegion = {}, onAdd = { _, _ -> }, onRemove = {})
            }
        }
        compose.onNodeWithContentDescription("Show 1 more job in Air conditioning").assertExists()
        compose.onNodeWithContentDescription("Add all in Air conditioning").assertExists()
        // A topic with everything added cannot "Add all" again.
        compose.onNodeWithContentDescription("Add all in Smoke alarms").assertIsNotEnabled()
    }
}
