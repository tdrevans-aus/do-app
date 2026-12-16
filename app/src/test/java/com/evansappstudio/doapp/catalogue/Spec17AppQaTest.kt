package com.evansappstudio.doapp.catalogue

import com.evansappstudio.doapp.alarm.Actor
import com.evansappstudio.doapp.alarm.EditResult
import com.evansappstudio.doapp.alarm.Origin
import com.evansappstudio.doapp.alarm.ReminderSource
import com.evansappstudio.doapp.alarm.RestoreResult
import com.evansappstudio.doapp.alarm.SoftDelete
import com.evansappstudio.doapp.alarm.schedulerFixture
import com.evansappstudio.doapp.backup.JsonValue
import com.evansappstudio.doapp.backup.PortableReminder
import com.evansappstudio.doapp.backup.parseJson
import com.evansappstudio.doapp.backup.toReminder
import com.evansappstudio.doapp.ui.AllFilter
import com.evansappstudio.doapp.ui.AllList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Spec 17 app QA (independent tester). Tests marked "QA: fails until ..." pin real bugs; the
 * rest pin behaviour QA checked and found right. See specs/17-QA-REPORT-APP.md.
 */
class Spec17AppQaTest {
    private val user = Origin(Actor.USER)
    private fun catalogue(id: String) = Origin(Actor.USER, ReminderSource.CATALOGUE, sourceId = id)

    private val asset: Catalogue by lazy {
        val file = listOf(File("src/main/assets/catalogue/sysd.json"), File("app/src/main/assets/catalogue/sysd.json")).first { it.isFile }
        CatalogueParser.parse(file.readText()).catalogue
    }

    // ---- List code version 2: three-way parity ---------------------------------------------------

    private fun str(v: JsonValue?): String? = (v as? JsonValue.Str)?.value
    private fun num(v: JsonValue?): Int? = (v as? JsonValue.Num)?.value?.toInt()
    private fun ints(v: JsonValue?): List<Int> = (v as JsonValue.Arr).items.map { (it as JsonValue.Num).value.toInt() }
    private fun strs(v: JsonValue?): List<String> = (v as JsonValue.Arr).items.map { (it as JsonValue.Str).value }
    private fun choices(v: JsonValue?): Map<Int, Int> =
        (v as JsonValue.Obj).fields.entries.associate { (k, n) -> k.toInt() to (n as JsonValue.Num).value.toInt() }

    /**
     * qa17/listcode-v2-fuzz.json: 2,657 seeded inputs (valid lists with choices, one character
     * changed, inserted, dropped or appended, truncations, typed forms with odd characters, random
     * strings up to 170 characters, every version byte) with the website's decodeCode result.
     * QA also ran the same inputs through docs/catalogue/listcode_v2.py: 0 differences.
     */
    @Test
    fun qaListCodeV2MatchesTheWebsiteOnASeededFuzzCorpus() {
        val text = javaClass.classLoader!!.getResource("qa17/listcode-v2-fuzz.json")!!.readText()
        val cases = ((parseJson(text) as JsonValue.Obj).fields.getValue("decode") as JsonValue.Arr).items
        assertTrue(cases.size > 2000)
        val out = ArrayList<String>()
        for (case in cases) {
            val f = (case as JsonValue.Obj).fields
            val input = str(f["input"])!!
            val web = if ((f["ok"] as JsonValue.Bool).value) {
                "ok raw=${str(f["raw"])} areas=${strs(f["areas"])} ordinals=${ints(f["ordinals"])} choices=${choices(f["choices"])}"
            } else {
                "error ${str(f["error"])}"
            }
            val app = when (val r = ListCode.decode(input)) {
                is ListCodeResult.Ok -> with(r.payload) { "ok raw=${r.raw} areas=$areas ordinals=$ordinals choices=$choices" }
                is ListCodeResult.Error -> "error ${r.error.name.lowercase()}"
            }
            // Spec 21: the website still reports version 3 as needing a newer Do. The app reads it.
            val version3 = str(f["error"]) == "version" && num(f["version"]) == 3 &&
                app == "ok raw=$input areas=[] ordinals=[] choices={}"
            if (web != app && !version3) out += "input ${input.map { "%04x".format(it.code) }}: web $web, app $app"
        }
        assertEquals(out.take(20).joinToString("\n"), 0, out.size)
    }

    @Test
    fun qaEveryValidCodeIsAtMost154CharactersAndTheEncoderRefusesMore() {
        // Ordinals 464 to 479 with 16 choices is the longest valid list (LIST-FORMAT section 7).
        val longest = ListCode.encode(emptyList(), (464..479).toList(), (464..479).associateWith { it - 464 })
        assertEquals(154, longest.length)
        assertTrue(ListCode.decode(longest) is ListCodeResult.Ok)
        assertEquals(ListCodeError.LONG, (ListCode.decode(longest + "0") as ListCodeResult.Error).error)
        val tooMany = runCatching { ListCode.encode(emptyList(), (463..479).toList(), (463..479).associateWith { 1 }) }
        assertTrue("17 choices with the full bitmap is over 96 bytes", tooMany.isFailure)
        assertTrue(runCatching { ListCode.encode(emptyList(), listOf(480)) }.isFailure)
        assertTrue(runCatching { ListCode.encode(emptyList(), listOf(0), mapOf(0 to 128)) }.isFailure)
        assertTrue(runCatching { ListCode.encode(emptyList(), listOf(0), mapOf(2 to 1)) }.isFailure)
    }

    @Test
    fun qaImportFrequencyChoicesFallBackQuietly() {
        val smoke = asset.items.first { it.id == "home-smoke-alarm-test" }
        val index = { key: String -> Frequencies.byKey(key)!!.index }
        // A valid choice is used; anything else is the default.
        val other = smoke.choices.first { it != smoke.every }
        assertEquals(other, Frequencies.choiceFor(smoke, index(other)))
        assertEquals(smoke.every, Frequencies.choiceFor(smoke, null))
        assertEquals(smoke.every, Frequencies.choiceFor(smoke, 12))
        assertEquals(smoke.every, Frequencies.choiceFor(smoke, 127))
        assertEquals(smoke.every, Frequencies.choiceFor(smoke, -1))
        val notAChoice = Frequencies.ALL.first { it.key !in smoke.choices }
        assertEquals(smoke.every, Frequencies.choiceFor(smoke, notAChoice.index))
        // The same through a code: ordinal 0 with an index that is not one of its choices.
        val code = ListCode.encode(emptyList(), listOf(0), mapOf(0 to notAChoice.index))
        val import = ListImports.resolve((ListCode.decode(code) as ListCodeResult.Ok).payload, asset, emptySet())
        assertEquals(smoke.every, import.frequencies["home-smoke-alarm-test"])
        // A string that is not an interval never reaches the plan. Spec 21: a real interval does,
        // even when it is not one of the job's catalogue choices.
        val local = CatalogueFilter.localise(smoke)
        assertEquals(local.interval, FrequencyChoice.apply(listOf(local), mapOf(smoke.id to "fortnightly")).single().interval)
        assertEquals(notAChoice.interval, FrequencyChoice.apply(listOf(local), mapOf(smoke.id to notAChoice.key)).single().interval)
        // Every asset item's default is among its choices, and the choices run most often first.
        for (item in asset.items.filter { !it.oneOff }) { // Spec 11b: one-offs have no choices.
            assertTrue(item.id, item.every in item.choices && item.choices.size in 3..5)
            val order = item.choices.map { Frequencies.byKey(it)!!.index }
            assertEquals(item.id, order.sorted(), order)
        }
    }

    // ---- Catalogue always free -----------------------------------------------------------------

    @Test
    fun qaEveryCountingRouteAgreesAtTheLimit() = runBlocking {
        val fx = schedulerFixture()
        fx.paid = false
        val job = fx.commands.add(catalogue("car-service"), "Service the car", fx.clockMillis + 60_000L, 5, templateId = "car-service")!!
        repeat(4) { fx.commands.add(user, "Mine $it", fx.clockMillis + 60_000L, 5) }
        // Rename at 4 own: allowed, now 5.
        assertEquals(EditResult.SAVED, fx.commands.update(user, job, "Pay rent", fx.clockMillis + 60_000L, 5, null))
        assertEquals(5, fx.dao.activeOwnCount())
        // Delete the renamed one, add another own, then restore it after the undo window: blocked.
        fx.commands.delete(user, job)
        assertNotNull(fx.commands.add(user, "Fifth", fx.clockMillis + 60_000L, 5))
        fx.clockMillis += SoftDelete.UNDO_WINDOW_MS + 1
        assertEquals(RestoreResult.BLOCKED_BY_CAP, fx.commands.restore(user, job))
        // A second catalogue job renamed at 5 own: blocked, nothing saved.
        val job2 = fx.commands.add(catalogue("car-tire-pressure"), "Check tire pressure", fx.clockMillis + 60_000L, 5, templateId = "car-tire-pressure")!!
        assertEquals(EditResult.BLOCKED_BY_CAP, fx.commands.update(user, job2, "Check the bike", fx.clockMillis + 60_000L, 5, null))
        assertEquals("Check tire pressure", fx.dao.getById(job2)!!.title)
        assertTrue(fx.dao.getById(job2)!!.catalogueJob)
        assertEquals(5 to 5, AllList.freeIndicator(fx.dao.all(), subscribed = false))
    }

    // QA: fails until a job renamed into one of your own Dos stops being treated as a Stuff You
    // Should Do job elsewhere. Today it still has the Stuff You Should Do chip and filter (both read
    // Reminder.source, ui/DoLook.kt:237 and ui/ListModel.kt:48), the Catalog tab still shows its
    // item as added (CatalogueActions.addedIds reads templateId), and the Catalog tab's Remove for
    // that item soft-deletes the person's renamed Do (CatalogueActions.remove, templateId).
    @Test
    fun qaARenamedJobIsNoLongerShownOrRemovedAsAStuffYouShouldDoJob() = runBlocking {
        val fx = schedulerFixture()
        val actions = CatalogueActions(commands = { fx.commands }, dao = { fx.dao }, events = { fx.events })
        val id = fx.commands.add(catalogue("car-service"), "Service the car", fx.clockMillis + 60_000L, 5, templateId = "car-service")!!
        assertEquals(EditResult.SAVED, fx.commands.update(user, id, "Pay rent", fx.clockMillis + 60_000L, 5, null))
        val rows = fx.dao.all()
        val problems = ArrayList<String>()
        if (AllList.filter(rows, AllFilter.CATALOGUE, "").any { it.id == id }) problems += "listed under the Stuff You Should Do filter"
        if ("car-service" in CatalogueActions.addedIds(rows)) problems += "Catalog tab shows the item as added"
        actions.remove("car-service")
        if (fx.dao.getById(id)?.deletedAt != null) problems += "Catalog tab Remove deleted the renamed own Do"
        assertEquals(problems.joinToString("; "), emptyList<String>(), problems)
    }

    // QA: fails until a backup cannot make one of your own Dos a catalogue job. A file whose
    // reminder has "source": "USER" (or SHARE, AGENT ...) and "catalogueJob": true imports as a
    // catalogue job (backup/BackupDocument.kt:94), so it never counts again. Edit the export, import
    // it, and every own Do is free. Imports may go over the limit (27 Nov decision 12), but they
    // should not change what counts afterwards.
    @Test
    fun qaABackupCannotMarkAnOwnDoAsACatalogueJob() {
        val own = PortableReminder(
            uuid = "u1", title = "Pay rent", dueAt = 1L, nagMinutes = 5, isDone = false, doneAt = null, createdAt = 1L,
            repeatInterval = null, repeatUnit = null, repeatFrom = null, repeatWeekDays = null, repeatMonthOn = null,
            patternDueAt = null, alertLevel = "STANDARD", source = ReminderSource.USER.name, catalogueJob = true,
        )
        val bad = ReminderSource.entries.filter { it != ReminderSource.CATALOGUE }
            .filter { own.copy(source = it.name).toReminder(0).catalogueJob }
        assertEquals("sources that import as catalogue jobs with catalogueJob=true", emptyList<ReminderSource>(), bad)
        // The migration rule for older files still holds.
        assertTrue(own.copy(source = "CATALOGUE", catalogueJob = null).toReminder(0).catalogueJob)
        assertFalse(own.copy(source = "CATALOGUE", catalogueJob = false).toReminder(0).catalogueJob)
    }

    // ---- US English ------------------------------------------------------------------------------

    // QA: fails until the widget picker's description drops "tick" (US: "check off"). Spec 17 B5
    // and the build notes ("Check and Uncheck (not tick)"); res/values/strings.xml:268.
    @Test
    fun qaNoTickInCustomerFacingStrings() {
        val strings = listOf(File("src/main/res/values/strings.xml"), File("app/src/main/res/values/strings.xml")).first { it.isFile }.readText()
        val texts = Regex("""<(string|item)[^>]*>([^<]*)</\1>""").findAll(strings).map { it.groupValues[2] }.toList()
        val ticks = texts.filter { Regex("""\b[Tt]ick(s|ed|ing)?\b|\b[Uu]ntick""").containsMatchIn(it) }
        assertEquals(emptyList<String>(), ticks)
        val aussie = Regex("""\b(tyres?|colours?|rego|[Cc]atalogue|organis\w*|favourit\w*|licence|centre|cancelled|optimis\w*|recognis\w*|whilst|fortnight)\b""")
        assertEquals(emptyList<String>(), texts.filter { aussie.containsMatchIn(it) })
    }
}
