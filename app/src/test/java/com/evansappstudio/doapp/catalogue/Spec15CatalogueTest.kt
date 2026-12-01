package com.evansappstudio.doapp.catalogue

import com.evansappstudio.doapp.alarm.Actor
import com.evansappstudio.doapp.alarm.Origin
import com.evansappstudio.doapp.alarm.ReminderCategory
import com.evansappstudio.doapp.alarm.ReminderSource
import com.evansappstudio.doapp.alarm.schedulerFixture
import com.evansappstudio.doapp.backup.JsonValue
import com.evansappstudio.doapp.backup.parseJson
import com.evansappstudio.doapp.backup.toPortable
import com.evansappstudio.doapp.data.RepeatFrom
import com.evansappstudio.doapp.data.RepeatUnit
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Spec 15: catalogue v2 (global first, local overlays, topics, new content, safety pass). */
class Spec15CatalogueTest {
    private val catalogue: Catalogue by lazy { bundled() }
    private val wa: List<LocalItem> by lazy { CatalogueFilter.forRegion(catalogue, Region("AU-WA")) }
    private val cap = 5

    /** Every id in catalogue v1 (Spec 11 after Tim's merge). None may disappear. */
    private val v1Ids = setOf(
        "home-smoke-alarm-test", "home-smoke-alarm-expiry", "home-safety-switch-test", "home-gutters-clean",
        "home-aircon-filter-clean", "home-aircon-service", "home-hot-water-check", "home-termite-inspection",
        "home-dryer-vent-clean", "home-roof-check", "renter-inspection-prep", "renter-lease-end-check",
        "renter-contents-insurance", "renter-repairs-list", "renter-condition-photos", "car-rego-renewal",
        "car-service", "car-tyre-pressure", "car-tyre-rotation", "car-wiper-blades", "car-fluids-check",
        "car-insurance-renewal", "kids-health-check", "kids-dentist", "kids-immunisation-check",
        "kids-school-forms", "kids-emergency-contacts", "kids-car-seat-check", "kids-clothes-shoes-sizes",
        "pets-worming", "pets-flea-tick", "pets-vaccinations", "pets-vet-check", "pets-microchip-details",
        "pets-council-registration", "health-dentist", "health-skin-check", "health-eye-test",
        "health-gp-checkup", "health-flu-vaccine", "health-prescriptions-check", "health-first-aid-kit",
        "money-tax-return", "money-insurance-renewals", "money-health-insurance-review",
        "money-drivers-licence", "money-passport-expiry", "money-subscriptions-review", "money-super-check",
        "money-will-review", "money-energy-plan-compare", "digital-password-check", "digital-phone-backup",
        "digital-computer-backup", "digital-update-devices", "digital-app-permissions",
        "digital-account-recovery",
    )
    private val newIds = setOf("home-leak-check", "home-water-meter-test", "renter-report-problems")

    // ---- AT-1: the asset ---------------------------------------------------------------

    @Test
    fun at1AssetIsSchema2WithStableIdsAndATopicOnEveryItem() {
        val parse = CatalogueParser.parse(bundledText())
        assertEquals(emptyList<String>(), parse.skipped)
        assertEquals(2, parse.catalogue.schema)
        assertEquals(2, parse.catalogue.catalogueVersion)
        val ids = parse.catalogue.items.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        assertTrue("a v1 id went missing: ${v1Ids - ids.toSet()}", ids.containsAll(v1Ids))
        assertEquals(newIds, ids.toSet() - v1Ids)
        parse.catalogue.items.forEach { item ->
            item.related.forEach { assertTrue("${item.id} -> $it", parse.catalogue.item(it) != null) }
        }
        // Every item names its topic explicitly in the file (none falls back to its own id).
        val raw = (parseJson(bundledText()) as JsonValue.Obj).fields["items"] as JsonValue.Arr
        raw.items.forEach { value ->
            val obj = value as JsonValue.Obj
            val topic = obj.fields["topic"] as JsonValue.Obj
            assertTrue(obj.fields["id"].toString(), (topic.fields["name"] as JsonValue.Str).value.isNotBlank())
            assertNull("stateRules is now localRules", obj.fields["stateRules"])
            assertNull("stateVaries is now rulesVary", obj.fields["stateVaries"])
        }
    }

    @Test
    fun at1ChangedItemsAreVersion2AndNewItemsVersion1() {
        // Version 2 or later (Tim, 1 Dec 2026: three items changed again after the QA re-test, now version 3).
        val v2 = catalogue.items.filter { it.version >= 2 }.map { it.id }.toSet()
        listOf("home-roof-check", "home-gutters-clean", "home-safety-switch-test", "money-super-check").forEach {
            assertTrue(it, it in v2)
        }
        newIds.forEach { assertEquals(it, 1, catalogue.item(it)!!.version) }
        // Unchanged jobs stay at version 1.
        listOf("health-dentist", "pets-vet-check", "digital-phone-backup").forEach {
            assertEquals(it, 1, catalogue.item(it)!!.version)
        }
    }

    // ---- AT-2: shared text is global ---------------------------------------------------------

    @Test
    fun at2NoSharedTitleOrWhyNamesAustralia() {
        val hits = catalogue.items.flatMap { item ->
            (banned(item.title) + banned(item.why)).map { "${item.id}: $it" }
        }
        assertEquals("shared text with Australian words: $hits", emptyList<String>(), hits)
        // The list itself catches what it should.
        assertEquals(listOf("rego"), banned("Renew the rego"))
        assertEquals(listOf("your state"), banned("Check your state rules"))
        assertEquals(listOf("WA"), banned("Using WA rules"))
        assertEquals(listOf("GP"), banned("Book a GP check-up"))
        assertTrue(banned("Was it a wasp? Actually no, a sage plant.").isEmpty())
    }

    @Test
    fun at2AustralianWordsLiveOnlyInTheOverlay() {
        // Every v1 "check your state" line survives, in the Australian overlay.
        val withState = catalogue.items.filter { it.rulesVary }
        assertTrue(withState.isNotEmpty())
        withState.forEach { item ->
            assertFalse(item.id, item.why.contains("state", ignoreCase = true))
            val au = CatalogueFilter.localise(item, Region("AU-WA")).why
            assertTrue("${item.id}: $au", au.contains("state", ignoreCase = true))
        }
        // Neutral words in shared text.
        assertEquals("Renew the car registration", catalogue.item("car-rego-renewal")!!.title)
        assertTrue(catalogue.item("home-safety-switch-test")!!.why.contains("safety switch (RCD or GFCI)"))
    }

    // ---- AT-3: localRules keys are valid -------------------------------------------------------

    @Test
    fun at3EveryLocalRulesAndHiddenInKeyIsAKnownRegion() {
        assertEquals(listOf("AU") + RegionResolver.STATES, RegionResolver.RULE_KEYS)
        catalogue.items.forEach { item ->
            (item.localRules.keys + item.hiddenIn).forEach { code ->
                assertTrue("${item.id} $code", code in RegionResolver.RULE_KEYS)
            }
            item.localRules.values.forEach { rule ->
                assertTrue(item.id, rule.interval != null || rule.why != null || rule.source != null)
            }
        }
    }

    @Test
    fun at3AMalformedLocalRulesKeySkipsTheItem() {
        val text = """{ "schema": 2, "catalogueVersion": 2, "items": [
            ${item("home-a", extra = "\"localRules\": { \"australia\": { \"why\": \"x\" } }")},
            ${item("home-b", extra = "\"localRules\": { \"AU-NSW\": { \"interval\": { \"every\": 0, \"unit\": \"MONTH\" } } }")},
            ${item("home-c", extra = "\"hiddenIn\": [\"wa\"]")},
            ${item("home-d", extra = "\"localRules\": { \"GB\": { \"why\": \"UK line.\", \"source\": \"s\" }, \"AU-WA\": { \"why\": \"WA line.\" } }")}
        ] }"""
        val parse = CatalogueParser.parse(text)
        assertEquals(listOf("home-d"), parse.catalogue.items.map { it.id })
        assertEquals(3, parse.skipped.size)
        // A well-formed future country (GB) parses, so a later file can add one.
        assertEquals("UK line.", parse.catalogue.item("home-d")!!.localRules["GB"]!!.why)
    }

    // ---- AT-4: the overlay -------------------------------------------------------------------

    @Test
    fun at4SafetySwitchOverlayByRegion() {
        val safety = catalogue.item("home-safety-switch-test")!!
        val nsw = CatalogueFilter.localise(safety, Region("AU-NSW"))
        assertEquals(CatalogueInterval(6, RepeatUnit.MONTH), nsw.interval)
        assertEquals(safety.why + " NSW guidance says at least every 6 months.", nsw.why)
        assertEquals("NSW guidance says at least every 6 months.", nsw.localWhy)
        assertTrue(nsw.source!!.contains("NSW"))
        // Sydney before the tap: the Australian rule only.
        val au = CatalogueFilter.localise(safety, Region("AU"))
        assertEquals(CatalogueInterval(3, RepeatUnit.MONTH), au.interval)
        assertEquals(safety.why + " Check your state's recommended interval.", au.why)
        // Another state with no rule of its own: the country's.
        assertEquals(au.why, CatalogueFilter.localise(safety, Region("AU-WA")).why)
        // Outside Australia: the shared words only.
        val outside = CatalogueFilter.localise(safety, Region.OUTSIDE)
        assertEquals(safety.why, outside.why)
        assertNull(outside.localWhy)
        assertEquals(safety.interval, outside.interval)
        assertTrue(CatalogueFilter.forRegion(catalogue, Region.OUTSIDE).all { it.why == it.item.why && it.localWhy == null })
    }

    @Test
    fun at4StateBeatsCountryFieldByField() {
        val item = testItem("home-x", regions = listOf("*")).item.copy(
            localRules = mapOf(
                "AU" to LocalRule(CatalogueInterval(2, RepeatUnit.MONTH), "AU line.", "AU source"),
                "AU-QLD" to LocalRule(why = "QLD line."),
            ),
        )
        val qld = CatalogueFilter.localise(item, Region("AU-QLD"))
        assertEquals("Why home-x QLD line.", qld.why)
        assertEquals(CatalogueInterval(2, RepeatUnit.MONTH), qld.interval)
        assertEquals("AU source", qld.source)
        assertEquals("Why home-x AU line.", CatalogueFilter.localise(item, Region("AU-VIC")).why)
        // hiddenIn may name a country.
        assertFalse(CatalogueFilter.visible(item.copy(hiddenIn = listOf("AU")), Region("AU-QLD")))
        assertTrue(CatalogueFilter.visible(item.copy(hiddenIn = listOf("AU")), Region.OUTSIDE))
    }

    @Test
    fun at4EverySpec11AustralianRuleIsStillThere() {
        assertEquals(listOf("AU-WA", "AU-TAS", "AU-NT"), catalogue.item("money-energy-plan-compare")!!.hiddenIn)
        listOf(
            "home-smoke-alarm-test", "home-smoke-alarm-expiry", "home-safety-switch-test", "renter-inspection-prep",
            "renter-lease-end-check", "car-rego-renewal", "kids-school-forms", "pets-microchip-details",
            "pets-council-registration", "money-drivers-licence", "money-energy-plan-compare",
        ).forEach { id ->
            val au = CatalogueFilter.localise(catalogue.item(id)!!, Region("AU-WA"))
            assertTrue("$id: ${au.why}", au.localWhy!!.contains("state"))
        }
        // The tax return keeps its Australian dates as an overlay, and stays in Australia.
        val tax = catalogue.item("money-tax-return")!!
        assertEquals(listOf("AU"), tax.regions)
        assertEquals(7, tax.suggestedMonth)
        assertTrue(CatalogueFilter.localise(tax, Region("AU-WA")).why.contains("31 October"))
        // Jobs true anywhere now show outside Australia; month-bound ones do not.
        val outside = CatalogueFilter.forRegion(catalogue, Region.OUTSIDE).map { it.id }.toSet()
        assertTrue(outside.containsAll(setOf("home-smoke-alarm-test", "home-safety-switch-test", "money-super-check")))
        assertFalse(outside.any { it in setOf("money-tax-return", "health-flu-vaccine", "kids-school-forms", "car-rego-renewal") })
    }

    // ---- AT-5: topics --------------------------------------------------------------------------

    @Test
    fun at5TopicsGroupCorrectly() {
        val byTopic = catalogue.items.groupBy { it.topic.id }
        byTopic.forEach { (topic, items) ->
            assertEquals(topic, 1, items.map { it.category }.distinct().size)
            assertEquals(topic, 1, items.map { it.topic.name }.distinct().size)
        }
        assertEquals(setOf("home-smoke-alarm-test", "home-smoke-alarm-expiry"), byTopic.getValue("smoke-alarms").map { it.id }.toSet())
        assertEquals(setOf("home-aircon-filter-clean", "home-aircon-service"), byTopic.getValue("air-con").map { it.id }.toSet())
        assertEquals(setOf("car-tyre-pressure", "car-tyre-rotation"), byTopic.getValue("tyres").map { it.id }.toSet())
        assertEquals(setOf("home-leak-check", "home-water-meter-test"), byTopic.getValue("water-leaks").map { it.id }.toSet())
        assertEquals("Water leaks", byTopic.getValue("water-leaks").first().topic.name)
        val lines = Topics.lines(wa)
        assertEquals(lines.size, lines.map { it.topicId }.toSet().size)
        assertEquals(wa.size, lines.sumOf { it.items.size })
        val smoke = lines.first { it.topicId == "smoke-alarms" }
        assertEquals("home-smoke-alarm-test", smoke.lead.id)
        assertEquals(listOf("home-smoke-alarm-expiry"), smoke.others.map { it.id })
        assertEquals("home-aircon-filter-clean", lines.first { it.topicId == "air-con" }.lead.id)
        assertEquals("car-tyre-pressure", lines.first { it.topicId == "tyres" }.lead.id)
        assertEquals("Tyres", lines.first { it.topicId == "tyres" }.name)
        assertEquals("Check the tyre pressures", catalogue.item("car-tyre-pressure")!!.title)
        assertEquals("Check the tread and rotate the tyres", catalogue.item("car-tyre-rotation")!!.title)
        assertTrue(catalogue.item("car-tyre-pressure")!!.why.contains("spare included"))
        // A single-job topic is one line with nothing to expand.
        assertTrue(lines.first { it.topicId == "safety-switches" }.others.isEmpty())
        // The lead is the first in the picks order: a job that can be pre-ticked before one that needs a date.
        assertEquals("pets-microchip-details", lines.first { it.topicId == "pet-id" }.lead.id)
        lines.forEach { line -> assertEquals(line.topicId, Picks.displayOrder(line.items), line.items) }
        // Lines run highest-priority lead first.
        assertEquals(lines.map { it.lead.item.priority }.sortedDescending(), lines.map { it.lead.item.priority })
        assertEquals(listOf("home-smoke-alarm-expiry"), Topics.mates(smoke.lead, wa).map { it.id })
    }

    // ---- AT-6: picks never show two lines for one topic ----------------------------------------------

    @Test
    fun at6PicksNeverDuplicateATopic() {
        val areaSets = ReminderCategory.ALL.map { setOf(it) } + listOf(emptySet(), setOf("home", "renter"), setOf("renter"))
        for (areas in areaSets) {
            val groups = Picks.topicGroups(wa, areas, emptySet(), ReminderCategory.ALL)
            val topics = groups.flatMap { (_, lines) -> lines.map { it.topicId } }
            assertEquals("$areas: $topics", topics.size, topics.toSet().size)
            val jobs = groups.flatMap { (_, lines) -> lines.flatMap { line -> line.items.map { it.id } } }
            assertEquals(areas.toString(), jobs.size, jobs.toSet().size)
            // grouped() is the same jobs, leads first.
            assertEquals(areas.toString(), jobs.toSet(), Picks.grouped(wa, areas, emptySet(), ReminderCategory.ALL).flatMap { it.second }.map { it.id }.toSet())
        }
        // Home and Renting: the smoke alarm topic is under Home once, with both jobs.
        val both = Picks.topicGroups(wa, setOf("home", "renter"), emptySet(), ReminderCategory.ALL)
        val smoke = both.flatMap { (area, lines) -> lines.filter { it.topicId == "smoke-alarms" }.map { area to it } }
        assertEquals(1, smoke.size)
        assertEquals("home", smoke.single().first)
        assertEquals(2, smoke.single().second.items.size)
        // Renting only: the test alone, under Renting (the expiry check is a Home job).
        val renter = Picks.topicGroups(wa, setOf("renter"), emptySet(), ReminderCategory.ALL).single()
        assertEquals("renter", renter.first)
        assertEquals(listOf("home-smoke-alarm-test"), renter.second.first { it.topicId == "smoke-alarms" }.items.map { it.id })
        // An added lead hands the line to the next job in its topic.
        val added = Picks.topicGroups(wa, setOf("home"), setOf("home-smoke-alarm-test"), ReminderCategory.ALL).single().second
        assertEquals("home-smoke-alarm-expiry", added.first { it.topicId == "smoke-alarms" }.lead.id)
    }

    // ---- AT-7: pre-tick at most one job per topic --------------------------------------------------

    @Test
    fun at7PreTickPicksAtMostOneJobPerTopicWithinTheFreeSlots() {
        val areaSets = ReminderCategory.ALL.map { setOf(it) } + listOf(emptySet(), setOf("home", "renter"), setOf("home"), setOf("car", "pets"))
        for (areas in areaSets) {
            val groups = Picks.topicGroups(wa, areas, emptySet(), ReminderCategory.ALL)
            val items = groups.flatMap { (_, lines) -> lines.flatMap { it.items } }
            val leads = groups.flatMap { (_, lines) -> lines.take(Picks.SHOWN_PER_AREA).map { it.lead.id } }.toSet()
            for ((active, unlocked) in (0..6).map { it to false } + listOf(0 to true, 9 to true)) {
                val ticked = Picks.preTicked(items, active, unlocked, cap, areas)
                val topics = ticked.map { id -> items.first { it.id == id }.topic.id }
                assertEquals("$areas $active", topics.size, topics.toSet().size)
                assertTrue("$areas $active $ticked", leads.containsAll(ticked))
                assertTrue(ticked.size <= Picks.PRE_TICK_CAP)
                if (!unlocked) assertTrue("$areas $active", active + ticked.size <= maxOf(cap, active))
            }
        }
        // Home alone, nothing active: five home topics, never both smoke alarm jobs or both air-con jobs.
        val home = Picks.topicGroups(wa, setOf("home"), emptySet(), ReminderCategory.ALL).flatMap { (_, l) -> l.flatMap { it.items } }
        val ticked = Picks.preTicked(home, 0, unlocked = true, cap = cap, areas = setOf("home"))
        assertTrue("home-smoke-alarm-test" in ticked)
        assertFalse("home-smoke-alarm-expiry" in ticked)
        assertFalse("home-aircon-filter-clean" in ticked && "home-aircon-service" in ticked)
    }

    // ---- AT-8: new items parse -------------------------------------------------------------------

    @Test
    fun at8NewItemsParse() {
        val leak = catalogue.item("home-leak-check")!!
        assertEquals("Check for leaks around the house", leak.title)
        assertEquals("water-leaks", leak.topic.id)
        assertEquals(CatalogueInterval(6, RepeatUnit.MONTH), leak.interval)
        assertEquals(RepeatFrom.COMPLETION, leak.repeatFrom)
        assertEquals(listOf("home"), leak.areas)
        assertEquals(listOf("*"), leak.regions)
        listOf("sinks", "toilets", "taps", "hot water", "damp", "stains", "musty").forEach { assertTrue(it, leak.why.contains(it)) }

        val meter = catalogue.item("home-water-meter-test")!!
        assertEquals("Do a water meter leak test", meter.title)
        assertEquals("water-leaks", meter.topic.id)
        assertEquals(CatalogueInterval(6, RepeatUnit.MONTH), meter.interval)
        listOf("tap", "meter", "an hour").forEach { assertTrue(it, meter.why.contains(it)) }

        val report = catalogue.item("renter-report-problems")!!
        assertEquals("Report leaks, roof or gutter problems to your agent or landlord", report.title)
        assertEquals("renter", report.category)
        assertEquals(CatalogueInterval(1, RepeatUnit.YEAR), report.interval)
        assertEquals(RepeatFrom.COMPLETION, report.repeatFrom)
        assertNull(report.suggestedMonth)
        assertTrue(report.why.contains("landlord's job"))
        assertEquals(setOf("renter-report-problems", "renter-repairs-list"), catalogue.items.filter { it.topic.id == report.topic.id }.map { it.id }.toSet())

        val roof = catalogue.item("home-roof-check")!!
        assertEquals("Check the roof from the ground", roof.title)
        listOf("From the ground", "binoculars", "tiles", "roof space", "hatch with a light", "main switch (fuse box)", "joists", "leave it to a professional").forEach { assertTrue(it, roof.why.contains(it)) }
        assertTrue(roof.why.contains("don't climb onto the roof"))
        // Tim, 1 Dec 2026: neutral words in the shared why, the Australian ones in the overlay; about 260 characters.
        assertFalse(roof.why.contains("torch") || roof.why.contains("switchboard"))
        val auRoof = CatalogueFilter.localise(roof, Region("AU-WA")).localWhy!!
        assertTrue(auRoof, auRoof.contains("torch") && auRoof.contains("switchboard"))
        assertTrue("roof why is ${roof.why.length} characters", roof.why.length <= 270)
        val gutters = catalogue.item("home-gutters-clean")!!
        assertEquals("Get the gutters cleaned", gutters.title)
        listOf("stable ladder", "don't go up alone", "book someone").forEach { assertTrue(it, gutters.why.contains(it)) }
        assertEquals(gutters.topic, roof.topic)
        // New jobs show everywhere, and in step 4 for Home and for Renting.
        newIds.forEach { id -> assertTrue(id, CatalogueFilter.forRegion(catalogue, Region.OUTSIDE).any { it.id == id }) }
    }

    // ---- AT-9: safety wording --------------------------------------------------------------------

    @Test
    fun at9SafetyWordingIsOnTheListedItems() {
        val missing = SAFETY.mapNotNull { (id, phrases) ->
            val why = catalogue.item(id)!!.why
            val absent = phrases.filter { !why.contains(it) }
            if (absent.isEmpty()) null else "$id lacks $absent"
        }
        assertEquals(emptyList<String>(), missing)
        // Nothing in the catalogue tells anyone to get on the roof.
        catalogue.items.forEach { item ->
            // Only the warning itself may mention climbing onto a roof.
            val rest = item.why.replace("don't climb onto the roof", "", ignoreCase = true)
            assertFalse(item.id, Regex("climb (up )?onto|get on the roof|go up on the roof|walk on the roof", RegexOption.IGNORE_CASE).containsMatchIn(rest))
        }
    }

    // ---- AT-11: old reminders are left alone -------------------------------------------------------

    @Test
    fun at11ARemindersFromV1WordingKeepsItsTitleAndVersion() = runBlocking {
        // Strengthened after QA: the reminder is made the real way, from a v1 (schema 1) item,
        // then the v2 catalogue goes through every path that reads catalogue state.
        val fx = schedulerFixture()
        fx.paid = true
        val actions = CatalogueActions(commands = { fx.commands }, dao = { fx.dao }, events = { fx.events })
        val v1Roof = CatalogueParser.parse(
            """{ "schema": 1, "catalogueVersion": 1, "items": [ { "id": "home-roof-check", "version": 1, "category": "home",
              "title": "Check the roof for damage", "why": "Spotting a loose tile or rusted sheet early can prevent leaks and bigger repairs.",
              "interval": { "every": 1, "unit": "YEAR" }, "repeatFrom": "COMPLETION", "suggestedMonth": null, "suggestedTime": "09:00",
              "alertLevel": "NORMAL", "regions": ["*"], "stateVaries": false, "stateRules": {}, "hiddenIn": [], "needsDate": false,
              "priority": 36, "related": [], "keywords": ["roof check"], "health": false, "link": null } ] }""",
        ).catalogue.item("home-roof-check")!!
        val zone = java.time.ZoneId.of("Australia/Perth")
        val made = actions.add(FirstDue.plan(listOf(CatalogueFilter.localise(v1Roof, Region("AU-WA"))), fx.clockMillis, zone), nagMinutes = 5)
        val id = made.ids.single()
        val before = fx.dao.getById(id)!!
        assertEquals("Check the roof for damage", before.title)
        assertEquals(1, before.templateVersion)

        // The v2 catalogue, used for everything the app does with it.
        val v2 = bundled()
        assertTrue(v2.item("home-roof-check")!!.version >= 2)
        val items = CatalogueFilter.forRegion(v2, Region("AU-WA"))
        val added = actions.addedIds()
        assertTrue("home-roof-check" in added)
        actions.doneItemIds()
        Picks.topicGroups(items, emptySet(), added, ReminderCategory.ALL)
        SuggestionPolicy.decide(SuggestionInput(java.time.LocalDate.parse("2026-12-02"), emptySet(), added, emptyList(), items, SuggestionState.DEFAULT))
        KeywordMatch.related("roof check", items, added)
        // Adding and removing other v2 jobs leaves it alone too.
        val gutters = items.first { it.id == "home-gutters-clean" }
        actions.add(FirstDue.plan(listOf(gutters), fx.clockMillis, zone), nagMinutes = 5)
        actions.remove("home-gutters-clean")
        assertEquals(before, fx.dao.getById(id))
        // A backup round trip keeps the v1 words and version.
        val doc = com.evansappstudio.doapp.backup.BackupCodec.encode(
            com.evansappstudio.doapp.backup.BackupDocument(
                1, com.evansappstudio.doapp.backup.BackupNames.APP_ID, "0.9", 10L,
                com.evansappstudio.doapp.backup.PortableSettings(
                    defaultNagMinutes = 5,
                    snooze = com.evansappstudio.doapp.alarm.SnoozeDue.DEFAULTS,
                    quickTimes = com.evansappstudio.doapp.alarm.QuickTimesSettings(com.evansappstudio.doapp.alarm.QuickTimes.FACTORY, com.evansappstudio.doapp.alarm.PostponeMode.AUTO),
                    weekStart = com.evansappstudio.doapp.data.WeekStart.MONDAY,
                    parseDates = true,
                    defaultAlertLevel = com.evansappstudio.doapp.alarm.AlertLevel.STANDARD,
                    repeatPromptMode = com.evansappstudio.doapp.data.RepeatPromptMode.PROMPT,
                ),
                fx.dao.all().filter { it.id == id }.map { it.toPortable() },
            ),
        )
        val back = (com.evansappstudio.doapp.backup.BackupCodec.decode(doc) as com.evansappstudio.doapp.backup.BackupDecode.Ok).document.reminders.single()
        assertEquals("Check the roof for damage", back.title)
        assertEquals(1, back.templateVersion)
        // Edit's box shows the current why for the region (the only place the v2 words reach it).
        val shown = items.firstOrNull { it.id == before.templateId }?.why
        assertTrue(shown!!.contains("switchboard"))
        // Nothing in the catalogue code edits a reminder: it only adds and deletes.
        val source = sourceFile("catalogue/CatalogueActions.kt") + sourceFile("catalogue/CatalogueService.kt")
        listOf(".edit(", ".update(", ".rename(", "setTitle").forEach { assertFalse(it, source.contains(it)) }
    }

    // ---- AT-12: no hard-coded counts ------------------------------------------------------------

    @Test
    fun at12NoHardCodedCountsInStuffYouShouldDoCopy() {
        val strings = sourceFile("res/values/strings.xml")
        val entries = Regex("""<(string|plurals) name="(sysd_[a-z_]+)"[^>]*>(.*?)</\1>""", RegexOption.DOT_MATCHES_ALL)
            .findAll(strings).map { it.groupValues[2] to it.groupValues[3] }.toList()
        assertTrue(entries.size > 20)
        // "Step 3 of 4" counts first-run steps, not catalogue jobs.
        val offenders = entries.filter { (name, text) ->
            name != "sysd_step" && Regex("\\d").containsMatchIn(text.replace(Regex("%\\d\\$[ds]"), ""))
        }
        assertEquals(emptyList<Pair<String, String>>(), offenders)
    }

    // ---- AT-13: core purity ---------------------------------------------------------------------

    @Test
    fun at13CatalogueFilesStayPure() {
        listOf("catalogue/Catalogue.kt", "catalogue/Region.kt", "catalogue/Picks.kt", "catalogue/SuggestionPolicy.kt").forEach { path ->
            assertTrue(path, path in com.evansappstudio.doapp.core.CorePurityTest.CORE_FILES)
            assertFalse(path, sourceFile(path).contains("import android"))
        }
    }

    // ---- SuggestionPolicy reads topics -------------------------------------------------------------

    @Test
    fun headStartOffersTopicsAndSeasonalOneJobPerTopic() {
        val state = SuggestionPolicy.skipped(SuggestionState.DEFAULT, java.time.LocalDate.parse("2026-12-01"))
        val card = SuggestionPolicy.decide(
            SuggestionInput(java.time.LocalDate.parse("2026-12-02"), setOf("home"), emptySet(), emptyList(), wa, state),
        ).card!!
        assertEquals(CardKind.HEAD_START, card.kind)
        assertEquals(card.items.size, card.items.map { it.topic.id }.toSet().size)
        assertTrue(card.items.any { it.id == "home-smoke-alarm-test" })
        assertFalse(card.items.any { it.id == "home-smoke-alarm-expiry" })
        val seasonal = SuggestionPolicy.decide(
            SuggestionInput(java.time.LocalDate.parse("2026-12-20"), setOf("kids"), emptySet(), emptyList(), wa, SuggestionState.DEFAULT),
        ).card!!
        assertEquals(seasonal.items.size, seasonal.items.map { it.topic.id }.toSet().size)
    }

    private fun item(id: String, extra: String) = """
        { "id": "$id", "version": 1, "category": "home", "title": "Title", "why": "Why",
          "topic": { "id": "t-$id", "name": "T" },
          "interval": { "every": 1, "unit": "MONTH" }, "repeatFrom": "COMPLETION",
          "suggestedMonth": null, "suggestedTime": "09:00", "alertLevel": "NORMAL",
          "regions": ["*"], "needsDate": false, "priority": 50, "related": [], "keywords": ["x"],
          "health": false, "link": null, $extra }
    """.trimIndent()

    /** A file under app/src/main: "java/..." paths are given from the app package, "res/..." as they are. */
    private fun sourceFile(relative: String): String {
        val path = if (relative.startsWith("res/")) relative else "java/com/evansappstudio/doapp/$relative"
        val file = listOf(File("src/main/$path"), File("app/src/main/$path")).first { it.isFile }
        return file.readText()
    }

    companion object {
        /** Words that frame a job as Australian. Whole words; the short forms are case-sensitive. */
        val BANNED_WORDS = listOf(
            "rego", "medicare", "centrelink", "super", "superannuation", "bushfire", "bond", "lodge",
            "council", "logbook", "australia", "australian", "your state", "state's",
            "new south wales", "victoria", "victorian", "queensland", "western australia", "south australia",
            "tasmania", "tasmanian", "northern territory", "australian capital territory",
            // After QA: regional terms with a neutral word available.
            // "tyre" is a spelling difference, like licence and storey, so it is allowed (Tim, 1 Dec 2026).
            "child health nurse", "trustee service",
        )
        val BANNED_EXACT = listOf("ATO", "GP", "CTP", "NSW", "VIC", "Vic", "QLD", "Qld", "WA", "SA", "TAS", "Tas", "ACT", "NT")

        fun banned(text: String): List<String> {
            val lower = text.lowercase()
            return BANNED_WORDS.filter { Regex("(?<![a-z])" + Regex.escape(it) + "(?![a-z])").containsMatchIn(lower) } +
                BANNED_EXACT.filter { Regex("(?<![A-Za-z])" + Regex.escape(it) + "(?![A-Za-z])").containsMatchIn(text) }
        }

        /**
         * The safety pass (Spec 15 section C.5): each item involving ladders, heights,
         * electricity, gas or chemicals, and the words that must stay in its shared why.
         */
        val SAFETY: Map<String, List<String>> = mapOf(
            "home-smoke-alarm-test" to listOf("broom handle", "licensed electrician"),
            "home-smoke-alarm-expiry" to listOf("licensed electrician"),
            "home-safety-switch-test" to listOf("licensed electrician"),
            "home-gutters-clean" to listOf("stable ladder", "don't go up alone", "power lines", "second storey", "book someone"),
            // Every roof safety point (Tim, 1 Dec 2026): look from the ground, don't climb onto the roof, the
            // roof space from the hatch, power off at the main switch before going in, joists only, a professional if unsure.
            "home-roof-check" to listOf(
                "From the ground", "don't climb onto the roof", "roof space from the hatch",
                "Before going in, switch off at the main switch", "step only on joists", "If unsure, leave it to a professional",
            ),
            "home-aircon-filter-clean" to listOf("Switch it off first", "stable step ladder", "licensed technician"),
            "home-aircon-service" to listOf("licensed technician", "Don't open up the unit"),
            "home-hot-water-check" to listOf("keep clear of the hot water", "licensed plumber or electrician", "smell gas"),
            "home-dryer-vent-clean" to listOf("Unplug it first", "book a professional"),
            "home-termite-inspection" to listOf("licensed inspector"),
            "home-leak-check" to listOf("licensed plumber"),
            "home-water-meter-test" to listOf("licensed plumber", "irrigation", "toilets finish filling", "leak dial"),
            "renter-report-problems" to listOf("usually your landlord's job", "don't climb up"),
            "car-fluids-check" to listOf("engine cold", "never open a hot radiator cap"),
            "car-tyre-rotation" to listOf("tyre shop or mechanic do the rotation"),
            "pets-flea-tick" to listOf("made for that animal", "poisonous to cats"),
        )
    }
}
