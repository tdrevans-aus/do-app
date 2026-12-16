package com.evansappstudio.doapp.catalogue

import com.evansappstudio.doapp.alarm.Actor
import com.evansappstudio.doapp.alarm.EventType
import com.evansappstudio.doapp.alarm.ReminderSource
import com.evansappstudio.doapp.alarm.schedulerFixture
import com.evansappstudio.doapp.data.RepeatUnit
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.ZoneId

/** Spec 17 ATs 2, 3, 4 (app side), 6 and 7 that the JVM can reach without a screen. */
class Spec17AppTest {
    private val perth = ZoneId.of("Australia/Perth")
    private val catalogue by lazy { CatalogueParser.parse(projectFile("src/main/assets/catalogue/sysd.json").readText()).catalogue }
    private fun local(id: String) = CatalogueFilter.localise(catalogue.item(id)!!)

    // AT-2: no region code left in the main source.
    @Test
    fun at2NoRegionSettingTimeZoneLookupOrUsingRulesLine() {
        val main = projectDir("src/main/java")
        val hits = ArrayList<String>()
        main.walkTopDown().filter { it.isFile && it.extension == "kt" }.forEach { file ->
            val code = file.readLines().filterNot { it.trimStart().startsWith("//") || it.trimStart().startsWith("*") }
                .joinToString("\n")
            for (banned in listOf("RegionResolver", "RegionSource", "sysdRegion", "KEY_SYSD_REGION", "setSysdRegion", "useRegionOffer", "RegionLine", "forRegion(")) {
                if (code.contains(banned)) hits += "${file.name}: $banned"
            }
            // The only time-zone use left is for dates and times, never to work out a place.
            if (Regex("""\.id\s*\.\s*(startsWith|substringBefore)\(\s*"(Australia|America)""").containsMatchIn(code)) hits += "${file.name}: zone id lookup"
            if (code.contains("ZoneId.systemDefault().id")) hits += "${file.name}: zone id read"
        }
        assertEquals(emptyList<String>(), hits)
        assertFalse(projectFile("src/main/java/com/evansappstudio/doapp/catalogue/LocalItem.kt").readText().contains("ZoneId"))
        assertFalse(File(main, "com/evansappstudio/doapp/catalogue/Region.kt").exists())

        val strings = projectFile("src/main/res/values/strings.xml").readText()
        assertFalse(strings.contains("sysd_region"))
        assertFalse(strings.contains("import_use_region"))
        assertFalse(Regex(""">Using [^<]* rules""").containsMatchIn(strings))
        assertFalse(strings.contains(" rules?<"))
        // Old backups and settings are still read safely, but nothing writes a region key.
        val codec = projectFile("src/main/java/com/evansappstudio/doapp/backup/BackupCodec.kt").readText()
        assertFalse(codec.contains("\"sysdRegion\""))
        assertFalse(codec.contains("\"sysdRegionSource\""))
    }

    // AT-3: the default, a less-often choice and its note. Spec 21 keeps any interval, including
    // one that is not among the job's catalogue choices. A string that is not an interval keeps the default.
    @Test
    fun at3FrequencyChoiceDefaultNoteAndApply() {
        val smoke = local("home-smoke-alarm-test").item
        assertTrue(FrequencyChoice.offers(smoke))
        assertEquals("month", FrequencyChoice.current(smoke, null))
        assertEquals("3months", FrequencyChoice.current(smoke, "3months"))
        assertEquals("week", FrequencyChoice.current(smoke, "week"))
        assertEquals("10:DAY", FrequencyChoice.current(smoke, "10:DAY"))
        assertEquals("month", FrequencyChoice.current(smoke, "nonsense"))
        assertNull(FrequencyChoice.note(smoke, null))
        assertNull(FrequencyChoice.note(smoke, "month"))
        assertEquals(smoke.recommendNote, FrequencyChoice.note(smoke, "3months"))
        assertNull(FrequencyChoice.note(smoke, "week"))
        assertEquals(smoke.recommendNote, FrequencyChoice.note(smoke, "99:YEAR"))
        // More often than the default: no note.
        val safety = local("home-safety-switch-test").item
        assertNull(FrequencyChoice.note(safety, "month"))
        assertEquals(safety.recommendNote, FrequencyChoice.note(safety, "year"))

        val items = listOf(local("home-smoke-alarm-test"), local("car-service"))
        val applied = FrequencyChoice.apply(items, mapOf("home-smoke-alarm-test" to "3months", "car-service" to "week"))
        assertEquals(CatalogueInterval(3, RepeatUnit.MONTH), applied[0].interval)
        assertEquals(CatalogueInterval(1, RepeatUnit.WEEK), applied[1].interval)
    }

    // AT-3: the chosen frequency is what gets saved, through ReminderCommands with the catalogue origin.
    @Test
    fun at3TheChosenFrequencyIsSavedWithTheCatalogueOrigin() = runBlocking {
        val fx = schedulerFixture()
        val actions = CatalogueActions(commands = { fx.commands }, dao = { fx.dao }, events = { fx.events })
        val items = FrequencyChoice.apply(listOf(local("home-smoke-alarm-test")), mapOf("home-smoke-alarm-test" to "3months"))
        val id = actions.add(FirstDue.plan(items, fx.clockMillis, perth), nagMinutes = 5).ids.single()
        val row = fx.dao.getById(id)!!
        val rule = row.repeatRule()!!
        assertEquals(3, rule.interval)
        assertEquals(RepeatUnit.MONTH, rule.unit)
        assertEquals(ReminderSource.CATALOGUE.name, row.source)
        assertEquals("home-smoke-alarm-test", row.templateId)
        assertTrue(row.catalogueJob)
        val created = fx.events.forUuid(row.uuid).single { it.type == EventType.CREATED.name }
        assertEquals(Actor.USER.name, created.actor)
        // Nothing is saved until the plan is added: planning alone writes nothing.
        FirstDue.plan(items, fx.clockMillis, perth)
        assertEquals(1, fx.dao.all().size)
    }

    // AT-4 (app side): import applies the code's choices; unknown or invalid ones fall back quietly.
    @Test
    fun at4ImportAppliesTheCodesFrequencies() {
        val payload = ListPayload(2, listOf("home", "car"), listOf(0, 2, 19), choices = mapOf(0 to 4, 2 to 99, 19 to 0))
        val start = ImportStarts.start(payload, catalogue, emptySet(), emptySet())
        assertEquals(
            mapOf("home-smoke-alarm-test" to "3months", "home-safety-switch-test" to "3months", "car-service" to "year"),
            start.import.frequencies,
        )
        val planned = FrequencyChoice.apply(start.import.toAdd, start.import.frequencies)
        assertEquals(CatalogueInterval(3, RepeatUnit.MONTH), planned.first { it.id == "home-smoke-alarm-test" }.interval)
        assertEquals(CatalogueInterval(1, RepeatUnit.YEAR), planned.first { it.id == "car-service" }.interval)
        // No pre-tick limit of 5 (Spec 17 E4): every preTick lead is ticked.
        val many = ListPayload(2, listOf("home", "car"), catalogue.items.mapNotNull { it.ordinal }.sorted())
        val all = ImportStarts.start(many, catalogue, emptySet(), emptySet())
        assertTrue(all.preTicked.size > 5)
    }

    // AT-6: no Australian words in customer-facing text.
    @Test
    fun at6NoTyreColourOrRegoInCustomerFacingText() {
        val strings = projectFile("src/main/res/values/strings.xml").readText()
            .replace(Regex("<!--.*?-->", RegexOption.DOT_MATCHES_ALL), "")
            .replace(Regex("name=\"[^\"]*\""), "")
        val asset = parseTexts(projectFile("src/main/assets/catalogue/sysd.json").readText())
        val notify = projectDir("src/main/java/com/evansappstudio/doapp/notify").walkTopDown()
            .filter { it.isFile }.joinToString("\n") { file -> stringLiterals(file.readText()) }
        val british = Regex("""\b(tyres?|colours?|rego)\b""", RegexOption.IGNORE_CASE)
        for ((where, text) in listOf("strings.xml" to strings, "catalogue" to asset, "notifications" to notify)) {
            assertEquals(where, emptyList<String>(), british.findAll(text).map { it.value }.toList())
        }
        val moreAustralian = Regex("""\b(optimis\w*|cancelled|licence|catalogue)\b""", RegexOption.IGNORE_CASE)
        assertEquals(emptyList<String>(), moreAustralian.findAll(strings).map { it.value }.toList())
    }

    private fun parseTexts(json: String): String =
        Regex(""""(title|why|recommendNote|name|sourcesNote|label)"\s*:\s*"([^"]*)"""").findAll(json).joinToString("\n") { it.groupValues[2] }

    private fun stringLiterals(code: String): String =
        Regex(""""([^"\\]|\\.)*"""").findAll(code).joinToString("\n") { it.value }

    private fun projectFile(relative: String): File {
        val candidates = listOf(File(relative), File("app/$relative"))
        return candidates.firstOrNull { it.isFile } ?: error("missing $relative from ${File(".").absolutePath}")
    }

    private fun projectDir(relative: String): File {
        val candidates = listOf(File(relative), File("app/$relative"))
        return candidates.firstOrNull { it.isDirectory } ?: error("missing $relative from ${File(".").absolutePath}")
    }
}
