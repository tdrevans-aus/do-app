package com.evansappstudio.doapp.catalogue

import com.evansappstudio.doapp.alarm.Actor
import com.evansappstudio.doapp.alarm.ReminderCategory
import com.evansappstudio.doapp.alarm.schedulerFixture
import com.evansappstudio.doapp.backup.JsonValue
import com.evansappstudio.doapp.backup.parseJson
import com.evansappstudio.doapp.capture.DeepLink
import com.evansappstudio.doapp.capture.DeepLinks
import com.evansappstudio.doapp.capture.LaunchRequest
import com.evansappstudio.doapp.capture.LaunchRequests
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.time.ZoneId
import kotlin.random.Random

/** Spec 16: the list code shared with the website (docs/web/LIST-FORMAT.md) and its import. */
class Spec16ListImportTest {
    private val catalogue: Catalogue by lazy { bundled() }
    private val wa = Region("AU-WA")

    private fun hex(bytes: ByteArray) = bytes.joinToString(" ") { "%02x".format(it.toInt() and 0xff) }

    private fun ok(code: String): ListCodeResult.Ok = ListCode.decode(code) as ListCodeResult.Ok

    private fun repoFile(relative: String): File =
        listOf(File("../$relative"), File(relative)).first { it.exists() }

    // ---- AT-1: ordinals ----------------------------------------------------------------------

    @Test
    fun at1EveryAssetItemHasAUniqueOrdinalFromOrdinalsJson() {
        val table = (parseJson(repoFile("docs/catalogue/ordinals.json").readText()) as JsonValue.Obj).fields
        assertEquals(1L, (table["format"] as JsonValue.Num).value)
        val ordinals = (table["ordinals"] as JsonValue.Obj).fields.mapValues { (it.value as JsonValue.Num).value.toInt() }
        val retired = (table["retired"] as JsonValue.Arr).items.map { (it as JsonValue.Str).value }
        assertEquals(listOf("renter-smoke-alarm-test"), retired)
        catalogue.items.forEach { item -> assertEquals(item.id, ordinals[item.id], item.ordinal) }
        val numbers = catalogue.items.map { it.ordinal!! }
        assertEquals(numbers.size, numbers.toSet().size)
        // LIST-FORMAT section 1: 0 to 59 are the asset's items in file order; 60 is retired.
        assertEquals((0 until catalogue.items.size).toList(), numbers)
        assertEquals(setOf(60), catalogue.retiredOrdinals)
        assertEquals(60, ordinals["renter-smoke-alarm-test"])
        assertEquals("digital-account-recovery", catalogue.byOrdinal(59)!!.id)
    }

    @Test
    fun at1TheConverterFailsOnAMissingOrSharedOrdinal() {
        assumeTrue("python3 is on CI runners; skipped where it is missing", python() != null)
        val dir = kotlin.io.path.createTempDirectory("ordinals").toFile()
        val good = repoFile("docs/catalogue/ordinals.json").readText()
        // The real file converts, and matches the committed asset byte for byte.
        val out = File(dir, "sysd.json")
        assertEquals(0, convert(File(dir, "good.json").apply { writeText(good) }, out).first)
        assertEquals(repoFile("app/src/main/assets/catalogue/sysd.json").readText(), out.readText())
        val missing = good.replace("\"home-smoke-alarm-expiry\": 1,\n", "")
        val (code1, text1) = convert(File(dir, "missing.json").apply { writeText(missing) }, File(dir, "m.json"))
        assertTrue(text1, code1 != 0 && text1.contains("home-smoke-alarm-expiry has no ordinal"))
        val shared = good.replace("\"home-smoke-alarm-expiry\": 1,", "\"home-smoke-alarm-expiry\": 0,")
        val (code2, text2) = convert(File(dir, "shared.json").apply { writeText(shared) }, File(dir, "s.json"))
        assertTrue(text2, code2 != 0 && text2.contains("share ordinal 0"))
    }

    private fun python(): String? = listOf("/usr/bin/python3", "/usr/local/bin/python3").firstOrNull { File(it).canExecute() }

    private fun convert(ordinals: File, out: File): Pair<Int, String> {
        val script = repoFile("docs/catalogue/convert_sysd.py")
        val process = ProcessBuilder(python()!!, "-I", script.absolutePath, "--ordinals", ordinals.absolutePath, "--out", out.absolutePath)
            .redirectErrorStream(true).start()
        val text = process.inputStream.bufferedReader().readText()
        return process.waitFor() to text
    }

    // ---- AT-2: the decoder, against LIST-FORMAT section 7 --------------------------------------

    @Test
    fun at2TheSection7ExamplesDecodeExactly() {
        assertEquals(0xf4, ListCode.crc8("123456789".toByteArray(Charsets.US_ASCII)))
        data class Example(val code: String, val raw: String, val bytes: String, val region: String?, val areas: List<String>, val ordinals: List<Int>)
        val examples = listOf(
            Example("DO-0400-0TR", "04000TR", "01 00 00 6b", null, emptyList(), emptyList()),
            Example("DO-0410-A1CT", "0410A1CT", "01 02 05 05 9a", "AU-WA", listOf("home", "car"), listOf(0, 2)),
            Example("DO-0450-0000-0000-0000-12Z0", "045000000000000012Z0", "01 0a 00 00 00 00 00 00 00 00 08 be", "GB", emptyList(), listOf(59)),
            Example("DO-0450-0000-0000-0000-23V0", "045000000000000023V0", "01 0a 00 00 00 00 00 00 00 00 10 f6", "GB", emptyList(), listOf(60)),
        )
        for (e in examples) {
            val bytes = ListCode.encodePayload(e.region, e.areas, e.ordinals)
            assertEquals(e.code, e.bytes, hex(bytes))
            assertEquals(e.code, e.raw, ListCode.encode(e.region, e.areas, e.ordinals))
            assertEquals(e.code, ListCode.format(e.raw))
            val read = ok(e.code)
            assertEquals(e.raw, read.raw)
            assertEquals(e.region, read.payload.region)
            assertEquals(e.areas, read.payload.areas)
            assertEquals(e.ordinals, read.payload.ordinals)
            assertEquals(1, read.payload.version)
        }
        assertEquals(2, ok("DO-0410-A1CT").payload.regionIndex)
    }

    @Test
    fun at2WrongCrcAndBadInputFail() {
        assertEquals(ListCodeResult.Error(ListCodeError.CRC), ListCode.decode("DO-0410-A1CV"))
        assertEquals(ListCodeResult.Error(ListCodeError.CRC), ListCode.decode("0410A1CV"))
        assertEquals(ListCodeResult.Error(ListCodeError.EMPTY), ListCode.decode("  - "))
        assertEquals(ListCodeResult.Error(ListCodeError.EMPTY), ListCode.decode(null))
        assertEquals(ListCodeResult.Error(ListCodeError.CHARS), ListCode.decode("0410A1C*"))
        assertEquals(ListCodeResult.Error(ListCodeError.CHARS), ListCode.decode("0410A1CU"))
        assertEquals(ListCodeResult.Error(ListCodeError.SHORT), ListCode.decode("0400"))
    }

    @Test
    fun at2TypedFormsReadAsExampleB() {
        listOf("do-0410-a1ct", " do 0410 a1ct ", "0410A1CT", "DO-O41O-AICT", "do-o410-alct", "DO_0410_A1CT").forEach { typed ->
            val read = ok(typed)
            assertEquals(typed, "0410A1CT", read.raw)
            assertEquals(typed, listOf(0, 2), read.payload.ordinals)
        }
    }

    @Test
    fun at2AnUnknownVersionIsRefusedAsNeedingANewerDo() {
        val body = byteArrayOf(2, 2, 5, 5)
        val code = ListCode.base32Encode(body + ListCode.crc8(body).toByte())
        assertEquals(ListCodeResult.Error(ListCodeError.VERSION, 2), ListCode.decode(code))
    }

    @Test
    fun at2RandomListsRoundTrip() {
        val random = Random(16)
        repeat(500) {
            val region = ListCode.REGION_INDEX.random(random)
            val areas = ListCode.AREA_BITS.filter { random.nextBoolean() }
            val ordinals = (0 until 120).filter { random.nextInt(6) == 0 }
            val code = ListCode.format(ListCode.encode(region, areas, ordinals))
            val read = ok(code.lowercase())
            assertEquals(region, read.payload.region)
            assertEquals(areas, read.payload.areas)
            assertEquals(ordinals, read.payload.ordinals)
        }
    }

    // ---- AT-3: unknown, retired and region-unavailable items -------------------------------------

    @Test
    fun at3UnknownRetiredAndUnavailableAreReportedAndSkipped() {
        val tax = catalogue.item("money-tax-return")!!.ordinal!!
        val payload = ListPayload(1, 0, null, emptyList(), listOf(0, 2, tax, 60, 61, 200))
        val outside = ListImports.resolve(payload, catalogue, Region.OUTSIDE, added = setOf("home-smoke-alarm-test"))
        assertEquals(listOf("home-smoke-alarm-test", "home-safety-switch-test"), outside.items.map { it.id })
        assertEquals(setOf("home-smoke-alarm-test"), outside.alreadyAdded)
        assertEquals(listOf("home-safety-switch-test"), outside.toAdd.map { it.id })
        assertEquals(listOf(61, 200), outside.unknownOrdinals)
        assertEquals(listOf(60), outside.retired)
        assertEquals(listOf("money-tax-return"), outside.unavailable)
        // In Western Australia the tax return applies, with the Australian wording.
        val inWa = ListImports.resolve(payload, catalogue, wa, emptySet())
        assertTrue(inWa.items.any { it.id == "money-tax-return" })
        assertTrue(inWa.items.first { it.id == "money-tax-return" }.why.contains("31 October"))
        // Example (d): the retired ordinal alone gives nothing to add and no "newer Do" note.
        val d = ListImports.resolve(ok("DO-0450-0000-0000-0000-23V0").payload, catalogue, Region.OUTSIDE, emptySet())
        assertTrue(d.items.isEmpty() && d.unknownOrdinals.isEmpty())
    }

    // ---- AT-4: the install referrer ------------------------------------------------------------

    private class MemoryStore : ReferrerStateStore {
        var state: String? = null
        override fun get(): String? = state
        override fun set(state: String) {
            this.state = state
        }
    }

    @Test
    fun at4TheReferrerStartsOneImportOnly() = runBlocking {
        val store = MemoryStore()
        var reads = 0
        val check = InstallReferrerImport(store) { reads++; ReferrerRead.Ok("utm_source=site&sysd=0410A1CT") }
        assertEquals("0410A1CT", check.check())
        assertNull(check.check())
        assertNull(check.check())
        assertEquals(1, reads)
    }

    @Test
    fun at4OtherReferrersAndFailuresAreIgnored() = runBlocking {
        for (referrer in listOf(null, "", "utm_source=google-play&utm_medium=organic", "sysd=", "notsysd=0410A1CT")) {
            val store = MemoryStore()
            assertNull(referrer, InstallReferrerImport(store) { ReferrerRead.Ok(referrer) }.check())
            assertEquals(InstallReferrerImport.DONE, store.state)
        }
        val unsupported = MemoryStore()
        assertNull(InstallReferrerImport(unsupported) { ReferrerRead.NotSupported }.check())
        assertEquals(InstallReferrerImport.DONE, unsupported.state)
        // Try later is retried on the next launches, three tries in all; a throw counts as try later.
        val busy = MemoryStore()
        var reads = 0
        val check = InstallReferrerImport(busy) { reads++; if (reads == 2) error("Play went away") else ReferrerRead.TryLater }
        repeat(5) { assertNull(check.check()) }
        assertEquals(3, reads)
        // A later answer still counts while tries remain.
        val late = MemoryStore()
        var n = 0
        val lateCheck = InstallReferrerImport(late) { if (n++ == 0) ReferrerRead.TryLater else ReferrerRead.Ok("sysd=0410A1CT") }
        assertNull(lateCheck.check())
        assertEquals("0410A1CT", lateCheck.check())
        assertNull(lateCheck.check())
    }

    @Test
    fun at4ReferrerStringsInTheFormsPlayGives() {
        assertEquals("0410A1CT", ListLinks.codeFromReferrer("sysd=0410A1CT"))
        assertEquals("0410A1CT", ListLinks.codeFromReferrer("sysd%3D0410A1CT"))
        assertEquals("0410A1CT", ListLinks.codeFromReferrer("utm_source%3Dweb%26sysd%3D0410A1CT"))
        assertEquals("0410A1CT", ListLinks.codeFromReferrer("utm_campaign=x&sysd=0410A1CT&utm_medium=y"))
        assertNull(ListLinks.codeFromReferrer("utm_source=google-play"))
    }

    // ---- AT-5: the do://import link -----------------------------------------------------------------

    @Test
    fun at5ImportLinksParse() {
        assertEquals(DeepLink.Import("0410A1CT"), DeepLinks.parse("do://import?list=0410A1CT"))
        assertEquals(DeepLink.Import("0410A1CT"), DeepLinks.parse("DO://Import/?list=0410A1CT"))
        assertEquals(DeepLink.Import(null), DeepLinks.parse("do://import"))
        assertEquals(LaunchRequest.Import("0410A1CT"), LaunchRequests.from("android.intent.action.VIEW", "do://import?list=0410A1CT", null, null))
        // A bad code still opens the screen; it then shows the error (Spec16RenderTest).
        assertEquals(LaunchRequest.Import("0410A1CV"), LaunchRequests.from("android.intent.action.VIEW", "do://import?list=0410A1CV", null, null))
        assertEquals(ListCodeResult.Error(ListCodeError.CRC), ListCode.decode("0410A1CV"))
        val manifest = repoFile("app/src/main/AndroidManifest.xml").readText()
        assertTrue(manifest.contains("<data android:host=\"import\" />"))
    }

    // ---- AT-6: the confirm screen's start -----------------------------------------------------------

    private val waSetting = RegionSetting(wa, RegionSource.AUTO, needsChoice = false)

    private fun everything(): ListPayload = ListPayload(1, 2, "AU-WA", emptyList(), catalogue.items.map { it.ordinal!! })

    @Test
    fun at6PreTickWithinTheFreeSlotsOnePerTopicAndAddedItemsMarked() {
        for (active in 0..6) {
            val start = ImportStarts.start(everything(), catalogue, waSetting, setOf("home"), setOf("home-smoke-alarm-test"), active, unlocked = false, cap = 5)
            assertTrue("active=$active ${start.preTicked}", active + start.preTicked.size <= maxOf(5, active))
            val topics = start.preTicked.map { id -> catalogue.item(id)!!.topic.id }
            assertEquals(topics.size, topics.toSet().size)
            val leads = start.groups.flatMap { (_, lines) -> lines.map { it.lead.id } }.toSet()
            assertTrue(leads.containsAll(start.preTicked))
            assertTrue(start.preTicked.none { catalogue.item(it)!!.needsDate })
            // Added items are listed as already added, never offered for adding.
            assertEquals(setOf("home-smoke-alarm-test"), start.import.alreadyAdded)
            assertFalse(start.groups.any { (_, lines) -> lines.any { l -> l.items.any { it.id == "home-smoke-alarm-test" } } })
        }
        assertEquals(5, ImportStarts.start(everything(), catalogue, waSetting, emptySet(), emptySet(), 9, unlocked = true, cap = 5).preTicked.size)
        // Never two lines for one topic.
        val topics = ImportStarts.start(everything(), catalogue, waSetting, emptySet(), emptySet(), 0, false, 5)
            .groups.flatMap { (_, lines) -> lines.map { it.topicId } }
        assertEquals(topics.size, topics.toSet().size)
    }

    @Test
    fun at6AddsUseTheCatalogueOriginAndNothingIsAddedBeforeConfirm() = runBlocking {
        val fx = schedulerFixture()
        fx.paid = true
        val actions = CatalogueActions(commands = { fx.commands }, dao = { fx.dao }, events = { fx.events })
        val start = ImportStarts.start(ok("DO-0410-A1CT").payload, catalogue, waSetting, emptySet(), emptySet(), 0, false, 5)
        // Working out the screen adds nothing.
        assertTrue(fx.dao.all().isEmpty())
        val chosen = start.groups.flatMap { (_, lines) -> lines.flatMap { it.items } }.filter { it.id in start.preTicked }
        assertEquals(setOf("home-smoke-alarm-test", "home-safety-switch-test"), chosen.map { it.id }.toSet())
        val result = actions.add(FirstDue.plan(chosen, fx.clockMillis, ZoneId.of("Australia/Perth")), nagMinutes = 5)
        result.ids.forEach { id ->
            val row = fx.dao.getById(id)!!
            assertEquals("CATALOGUE", row.source)
            assertEquals(row.templateId, row.sourceId)
            val created = fx.events.forUuid(row.uuid).single()
            assertEquals(Actor.USER.name, created.actor)
        }
        assertEquals(2, fx.dao.all().size)
    }

    // ---- AT-7: region and areas offered only when unset ----------------------------------------------

    @Test
    fun at7RegionAndAreasAreOfferedOnlyWhenUnset() {
        val b = ok("DO-0410-A1CT").payload
        // Outside Australia by time zone, nothing chosen: both offered.
        val unset = RegionSetting(Region.OUTSIDE, RegionSource.AUTO, needsChoice = false)
        assertEquals(ListImportOffer(Region("AU-WA"), setOf("home", "car")), ListImports.offer(b, unset, emptySet()))
        // Sydney before its tap counts as unset.
        assertEquals(Region("AU-WA"), ListImports.offer(b, RegionSetting(Region("AU"), RegionSource.AUTO, true), emptySet()).region)
        // A state from the time zone, or any choice by hand, is never overwritten.
        assertNull(ListImports.offer(b, waSetting, emptySet()).region)
        assertNull(ListImports.offer(b, RegionSetting(Region("AU-VIC"), RegionSource.AUTO, false), emptySet()).region)
        assertNull(ListImports.offer(b, RegionSetting(Region.OUTSIDE, RegionSource.USER, false), emptySet()).region)
        assertNull(ListImports.offer(b, unset, setOf("pets")).areas)
        // A region this build cannot use (GB) is not offered; no areas in the code, none offered.
        val c = ok("DO-0450-0000-0000-0000-12Z0").payload
        assertEquals(ListImportOffer(null, null), ListImports.offer(c, unset, emptySet()))
        // Switching the offer off shows the list for the person's own region.
        val on = ImportStarts.start(b, catalogue, unset, emptySet(), emptySet(), 0, false, 5, useRegionOffer = true)
        val off = ImportStarts.start(b, catalogue, unset, emptySet(), emptySet(), 0, false, 5, useRegionOffer = false)
        assertEquals(Region("AU-WA"), on.region)
        assertEquals(Region.OUTSIDE, off.region)
        assertTrue(on.import.items.first().why.length > off.import.items.first().why.length)
    }

    @Test
    fun at7OffersAreSavedOnlyOnConfirm() {
        // The view model saves the offered region and areas in finishImport only.
        val vm = sourceFile("ui/SysdViewModel.kt")
        val importPart = vm.substringAfter("// --- Spec 16: a list from the website")
        val finish = importPart.substringAfter("fun finishImport(").substringBefore("fun cancelImport(")
        assertTrue(finish.contains("setRegion(it)") && finish.contains("setAreas(it)"))
        val rest = importPart.replace(finish, "")
        assertFalse(rest.contains("setRegion(") || rest.contains("setAreas("))
        assertFalse(rest.contains("settings.setSysd"))
    }

    // ---- AT-8: the referrer import replaces first run steps 3 and 4 ---------------------------------

    @Test
    fun at8AListDuringFirstRunReplacesSteps3And4() {
        assertEquals(ImportRoute.AFTER_FIRST_REMINDER, ImportRoutes.onArrival(onFirstRunSteps1And2 = true))
        assertEquals(ImportRoute.NOW, ImportRoutes.onArrival(onFirstRunSteps1And2 = false))
        assertTrue(ImportRoutes.replacesSteps3And4(onboardingPending = true))
        assertFalse(ImportRoutes.replacesSteps3And4(onboardingPending = false))
        // Wiring: the referrer is read once at launch; where step 3 would start, a waiting list goes
        // to the import screen instead of the areas screen, and confirming ends first run.
        val app = sourceFile("ui/RemindersUi.kt")
        assertTrue(app.contains("container.installReferrer.check()"))
        val step3 = app.substringAfter("fun startStep3(").substringBefore("fun finishImport(")
        assertTrue(step3.contains("sysd.waitingImport") && step3.contains("Screens.IMPORT") && step3.contains("Screens.AREAS"))
        assertTrue(app.substringAfter("// First run steps 3 and 4 (Spec 11)").substringBefore("var addEntry").contains("startStep3("))
        val vm = sourceFile("ui/SysdViewModel.kt")
        assertTrue(vm.substringAfter("fun openImport(").substringBefore("fun submitCode(").contains("ImportRoutes.replacesSteps3And4(onboardingPending())"))
        assertTrue(vm.substringAfter("fun finishImport(").substringBefore("fun cancelImport(").contains("ONBOARDING_DONE"))
        assertTrue(vm.substringAfter("fun cancelImport(").contains("skipOnboarding()"))
    }

    @Test
    fun areasInTheCodeAreKnownAreas() {
        assertEquals(ReminderCategory.ALL.toSet(), ListCode.AREA_BITS.toSet())
    }

    private fun sourceFile(relative: String): String =
        listOf(File("src/main/java/com/evansappstudio/doapp/$relative"), File("app/src/main/java/com/evansappstudio/doapp/$relative"))
            .first { it.isFile }.readText()
}
