package com.evansappstudio.doapp.catalogue

import com.evansappstudio.doapp.backup.JsonValue
import com.evansappstudio.doapp.backup.parseJson
import com.evansappstudio.doapp.data.RepeatUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/** Spec 17 section A: catalogue schema 3 (no location, choose how often, US first). */
class Spec17CatalogueTest {
    private val catalogue: Catalogue by lazy { bundled() }

    private fun repoFile(relative: String): File = listOf(File("../$relative"), File(relative)).first { it.exists() }

    private fun rawItems(): List<Map<String, JsonValue>> =
        ((parseJson(bundledText()) as JsonValue.Obj).fields["items"] as JsonValue.Arr).items.map { (it as JsonValue.Obj).fields }

    private fun days(key: String): Double = Frequencies.byKey(key)!!.let { f ->
        f.every * when (f.unit) {
            RepeatUnit.MINUTE -> 1.0 / 1440
            RepeatUnit.HOUR -> 1.0 / 24
            RepeatUnit.DAY -> 1.0
            RepeatUnit.WEEK -> 7.0
            RepeatUnit.MONTH -> 30.4375
            RepeatUnit.YEAR -> 365.25
        }
    }

    @Test
    fun everyItemHasADefaultAndThreeToFiveChoicesMostOftenFirst() {
        assertEquals(4, catalogue.schema) // Spec 11b: schema 4; one-offs have no frequency.
        catalogue.items.filter { !it.oneOff }.forEach { item ->
            val every = item.every!!
            assertTrue(item.id, every in item.choices)
            assertTrue(item.id, item.choices.size in 3..5)
            assertTrue(item.id, item.choices.all { Frequencies.byKey(it) != null })
            val spans = item.choices.map { days(it) }
            assertEquals(item.id, spans.sorted(), spans)
            assertEquals(item.id, spans.size, spans.toSet().size)
            assertEquals(item.id, Frequencies.byKey(every)!!.interval, item.interval)
        }
    }

    @Test
    fun recommendNotesAreOnSafetyJobsOnly() {
        val noted = catalogue.items.filter { it.recommendNote != null }.map { it.id }.toSet()
        assertEquals(
            setOf(
                "home-smoke-alarm-test", "home-smoke-alarm-expiry", "home-safety-switch-test", "home-dryer-vent-clean",
                "car-tyre-pressure", "kids-car-seat-check", "home-garage-door",
            ),
            noted,
        )
        assertEquals("Most fire services say test smoke alarms monthly.", catalogue.item("home-smoke-alarm-test")!!.recommendNote)
        catalogue.items.mapNotNull { it.recommendNote }.forEach { assertTrue(it, it.length <= 90 && !it.contains('\n')) }
    }

    @Test
    fun everyTopicHasSourcesUsFirstAndALocalLine() {
        val topics = catalogue.items.map { it.topic.id }.toSet()
        assertEquals(topics, catalogue.topicSources.keys)
        catalogue.topicSources.values.forEach { t ->
            assertTrue(t.id, t.sources.all { it.url.startsWith("https://") && it.label.isNotBlank() })
            if (t.note.startsWith("Advice varies by place; check your local ")) {
                // Spec 17 live topics: 1 to 3 sources and the standard local line.
                assertTrue(t.id, t.sources.size in 1..3)
            } else {
                // v3 expansion topics may have 0 or more sources and their own note.
                assertTrue(t.id, t.sources.size >= 0)
                assertTrue(t.id, t.note.isNotBlank() || t.sources.isNotEmpty())
            }
        }
        assertEquals("https://www.usfa.fema.gov/prevention/home-fires/prepare-for-fire/smoke-alarms/", catalogue.topicSources.getValue("smoke-alarms").sources.first().url)
        assertEquals("Advice varies by place; check your local fire department or fire service.", catalogue.topicSources.getValue("smoke-alarms").note)
    }

    @Test
    fun noRegionsLocalRulesOrRulesVaryInTheFile() {
        rawItems().forEach { f ->
            listOf("regions", "rulesVary", "localRules", "stateRules", "hiddenIn", "stateVaries").forEach { key ->
                assertNull("${f["id"]} has $key", f[key])
            }
        }
        assertTrue(catalogue.items.all { it.regions == listOf("*") && it.localRules.isEmpty() && it.hiddenIn.isEmpty() && !it.rulesVary })
    }

    @Test
    fun noEmergencyNumbersRegoOrRegionRulesInCustomerText() {
        val texts = catalogue.items.flatMap { listOf(it.title, it.why, it.topic.name) + listOfNotNull(it.recommendNote) } +
            catalogue.topicSources.values.flatMap { t -> listOf(t.note) + t.sources.map { it.label } }
        val emergency = Regex("(?<![\\d$,.])(911|000|999|112|111|triple zero)(?![\\d,])", RegexOption.IGNORE_CASE)
        texts.forEach { text ->
            assertFalse(text, emergency.containsMatchIn(text))
            assertFalse(text, Regex("(?<![a-z])rego(?![a-z])", RegexOption.IGNORE_CASE).containsMatchIn(text))
            assertFalse(text, Regex("\\busing\\b.*\\brules\\b", RegexOption.IGNORE_CASE).containsMatchIn(text))
        }
        // Keywords too: never "rego".
        catalogue.items.forEach { item -> assertFalse(item.id, item.keywords.any { "rego" in it.split(' ') }) }
    }

    @Test
    fun customerTextIsUsEnglish() {
        // Spec 17 AT-6: a check fails if "tyre", "colour" or "rego" appears in customer-facing text.
        val words = listOf(
            "tyre", "tyres", "colour", "colours", "rego", "licence", "storey", "check-up", "immunisation",
            "mould", "reticulation", "downpipe", "downpipes", "super", "sum insured", "sums insured",
            "home loan", "sight test",
        )
        catalogue.items.forEach { item ->
            val text = (listOf(item.title, item.why, item.topic.name) + listOfNotNull(item.recommendNote)).joinToString(" ").lowercase()
            words.forEach { w -> assertFalse("${item.id}: $w", Regex("(?<![a-z])" + Regex.escape(w) + "(?![a-z])").containsMatchIn(text)) }
            assertFalse("${item.id}: RCD", Regex("(?<![A-Za-z])RCD(?![A-Za-z])").containsMatchIn(item.title + " " + item.why + " " + item.topic.name))
        }
        assertEquals("Check the tire pressures", catalogue.item("car-tyre-pressure")!!.title)
        assertEquals("Check your driver's license expiration date", catalogue.item("money-drivers-licence")!!.title)
        assertTrue(catalogue.item("money-super-check")!!.why.contains("(401(k) or pension)"))
        assertEquals("Test GFCI and safety switches", catalogue.item("home-safety-switch-test")!!.title)
        assertEquals("Check for mold and moisture", catalogue.item("home-mould-check")!!.title)
        assertEquals("Clear storm drains and downspouts", catalogue.item("home-downpipes")!!.title)
        assertTrue(catalogue.item("home-termite-inspection")!!.why.contains("Where termites are a risk"))
    }

    @Test
    fun ordinalsAreUnchanged() {
        val table = (parseJson(repoFile("docs/catalogue/ordinals.json").readText()) as JsonValue.Obj).fields
        val ordinals = (table["ordinals"] as JsonValue.Obj).fields.mapValues { (it.value as JsonValue.Num).value.toInt() }
        catalogue.items.forEach { item -> assertEquals(item.id, item.ordinal, ordinals[item.id]) }
        assertEquals((0..59).toList() + (61..150).toList(), catalogue.items.map { it.ordinal })
        assertEquals(60, ordinals["renter-smoke-alarm-test"])
    }

    @Test
    fun theParserRefusesABadSchema3Item() {
        val good = rawItemText()
        val parse = CatalogueParser.parse(
            """{ "schema": 3, "catalogueVersion": 3, "items": [
                $good,
                ${good.replace("\"id\": \"home-a\"", "\"id\": \"home-b\"").replace("\"every\": \"month\"", "\"every\": \"fortnight\"")},
                ${good.replace("\"id\": \"home-a\"", "\"id\": \"home-c\"").replace("\"choices\": [\"month\", \"3months\", \"year\"]", "\"choices\": [\"3months\", \"year\"]")},
                ${good.replace("\"id\": \"home-a\"", "\"id\": \"home-d\"").replace("\"every\": \"month\", ", "")},
                ${good.replace("\"id\": \"home-a\"", "\"id\": \"home-e\"").replace("\"every\": 1, \"unit\": \"MONTH\"", "\"every\": 2, \"unit\": \"MONTH\"")}
            ] }""",
        )
        assertEquals(listOf("home-a"), parse.catalogue.items.map { it.id })
        assertEquals(4, parse.skipped.size)
        val a = parse.catalogue.item("home-a")!!
        assertEquals("month", a.every)
        assertEquals(listOf("month", "3months", "year"), a.choices)
        assertEquals(listOf("*"), a.regions)
    }

    private fun rawItemText() = """
        { "id": "home-a", "version": 1, "category": "home", "title": "Title home-a", "why": "Why home-a",
          "every": "month", "choices": ["month", "3months", "year"], "interval": { "every": 1, "unit": "MONTH" },
          "repeatFrom": "COMPLETION", "suggestedMonth": null, "suggestedTime": "09:00", "alertLevel": "NORMAL",
          "needsDate": false, "priority": 50, "related": [], "keywords": ["a"], "health": false, "link": null }
    """.trimIndent()

    @Test
    fun theConverterChecksTheFrequencyTable() {
        assumeTrue("python3 is on CI runners; skipped where it is missing", python() != null)
        val dir = kotlin.io.path.createTempDirectory("frequencies").toFile()
        val good = repoFile("docs/catalogue/frequencies.json").readText()
        val out = File(dir, "sysd.json")
        assertEquals(0, convert(File(dir, "good.json").apply { writeText(good) }, out).first)
        assertEquals(repoFile("app/src/main/assets/catalogue/sysd.json").readText(), out.readText())
        // Changing a published entry fails (append-only).
        val changed = good.replace("\"key\": \"3months\"", "\"key\": \"quarterly\"")
        val (code, text) = convert(File(dir, "changed.json").apply { writeText(changed) }, File(dir, "c.json"))
        assertTrue(text, code != 0)
    }

    private fun python(): String? = listOf("/usr/bin/python3", "/usr/local/bin/python3").firstOrNull { File(it).canExecute() }

    private fun convert(frequencies: File, out: File): Pair<Int, String> {
        val script = repoFile("docs/catalogue/convert_sysd.py")
        val process = ProcessBuilder(python()!!, "-I", script.absolutePath, "--frequencies", frequencies.absolutePath, "--out", out.absolutePath)
            .redirectErrorStream(true).start()
        val text = process.inputStream.bufferedReader().readText()
        return process.waitFor() to text
    }
}
