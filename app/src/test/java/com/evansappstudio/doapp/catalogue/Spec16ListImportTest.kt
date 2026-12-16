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

/**
 * Spec 16: the list code shared with the website (docs/web/LIST-FORMAT.md) and its import.
 * Spec 17: updated to list code version 2 (only codes, framing and the region parts changed;
 * ListCodeV2Test pins the full section 7 table).
 */
class Spec16ListImportTest {
    private val catalogue: Catalogue by lazy { bundled() }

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
        // LIST-FORMAT section 1: 0 to 59 are the original items in file order; 60 is retired;
        // 61 to 150 are the SYSD v3 expansion items.
        assertEquals((0..59).toList() + (61..150).toList(), numbers)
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
        data class Example(val code: String, val raw: String, val bytes: String, val areas: List<String>, val ordinals: List<Int>, val choices: Map<Int, Int>)
        val examples = listOf(
            Example("DO-0800-1V0", "08001V0", "02 00 00 ec", emptyList(), emptyList(), emptyMap()),
            Example("DO-082G-21BD", "082G21BD", "02 05 01 05 6d", listOf("home", "car"), listOf(0, 2), emptyMap()),
            Example("DO-082G-2180-0JWG", "082G21800JWG", "02 05 01 05 00 04 b9", listOf("home", "car"), listOf(0, 2), mapOf(0 to 4)),
            Example("DO-0800-G000-0000-0000-10ER-HK0", "0800G0000000000010ERHK0", "02 00 08 00 00 00 00 00 00 00 08 1d 88 cc", emptyList(), listOf(59), mapOf(59 to 8)),
            Example("DO-0800-G000-0000-0000-20F0-9B8", "0800G0000000000020F09B8", "02 00 08 00 00 00 00 00 00 00 10 1e 04 ad", emptyList(), listOf(60), mapOf(60 to 4)),
        )
        for (e in examples) {
            val bytes = ListCode.encodePayload(e.areas, e.ordinals, e.choices)
            assertEquals(e.code, e.bytes, hex(bytes))
            assertEquals(e.code, e.raw, ListCode.encode(e.areas, e.ordinals, e.choices))
            assertEquals(e.code, ListCode.format(e.raw))
            val read = ok(e.code)
            assertEquals(e.raw, read.raw)
            assertEquals(e.areas, read.payload.areas)
            assertEquals(e.ordinals, read.payload.ordinals)
            assertEquals(e.choices, read.payload.choices)
            assertEquals(2, read.payload.version)
        }
    }

    @Test
    fun at2WrongCrcAndBadInputFail() {
        assertEquals(ListCodeResult.Error(ListCodeError.CRC), ListCode.decode("DO-082G-21BZ"))
        assertEquals(ListCodeResult.Error(ListCodeError.CRC), ListCode.decode("082G21BZ"))
        assertEquals(ListCodeResult.Error(ListCodeError.EMPTY), ListCode.decode("  - "))
        assertEquals(ListCodeResult.Error(ListCodeError.EMPTY), ListCode.decode(null))
        assertEquals(ListCodeResult.Error(ListCodeError.CHARS), ListCode.decode("082G21B*"))
        assertEquals(ListCodeResult.Error(ListCodeError.CHARS), ListCode.decode("082G21BU"))
        assertEquals(ListCodeResult.Error(ListCodeError.SHORT), ListCode.decode("0800"))
        // Spec 17: a version 1 code is a bad code, not "needs a newer Do".
        assertEquals(ListCodeResult.Error(ListCodeError.OLD, 1), ListCode.decode("DO-0410-A18N"))
    }

    @Test
    fun at2TypedFormsReadAsExampleB() {
        listOf("do-082g-21bd", " do 082g 21bd ", "082G21BD", "DO-O82G-21BD", "082g2lbd", "082G2IBD", "DO_082G_21BD").forEach { typed ->
            val read = ok(typed)
            assertEquals(typed, "082G21BD", read.raw)
            assertEquals(typed, listOf(0, 2), read.payload.ordinals)
        }
    }

    @Test
    fun at2EachIgnoredSpacingCharacterReadsAsExampleB() {
        // LIST-FORMAT section 3: exactly U+0009 to U+000D, U+0020, U+00A0, U+1680, U+2000 to U+200B,
        // U+2028, U+2029, U+202F, U+205F, U+3000, U+FEFF, plus dashes and underscores.
        // Spec 17: kept from the Spec 16 fix; only the code changed to version 2's (b).
        val ignored = (0x09..0x0D) + 0x20 + 0xA0 + 0x1680 + (0x2000..0x200B) + 0x2028 + 0x2029 + 0x202F + 0x205F + 0x3000 + 0xFEFF
        for (code in ignored) {
            val c = code.toChar()
            assertTrue("U+%04X".format(code), ListCode.isSpace(c))
            val read = ListCode.decode("${c}DO$c-082G${c}21BD$c")
            assertTrue("U+%04X".format(code), read is ListCodeResult.Ok && read.raw == "082G21BD")
        }
        // And nothing else: some lookalikes that are not on the list are refused.
        for (code in listOf(0x85, 0x200C, 0x200D, 0x2060, 0x180E, 0x2011, 0x2013, 0xFF0D)) {
            assertFalse("U+%04X".format(code), ListCode.isSpace(code.toChar()))
            assertTrue("U+%04X".format(code), ListCode.decode("082G${code.toChar()}21BD") !is ListCodeResult.Ok)
        }
        assertEquals(listOf(0, 2), ok("DO-082G-2IBD").payload.ordinals)
    }

    @Test
    fun at2AnUnknownVersionIsRefusedAsNeedingANewerDo() {
        // Spec 21: version 3 reads. Version 4 still needs a newer Do.
        val body = byteArrayOf(4, 5, 1, 5)
        val code = ListCode.base32Encode(body + ListCode.listCrc(body).toByte())
        assertEquals(ListCodeResult.Error(ListCodeError.VERSION, 4), ListCode.decode(code))
    }

    @Test
    fun at2RandomListsRoundTrip() {
        val random = Random(16)
        repeat(500) {
            val areas = ListCode.AREA_BITS.filter { random.nextBoolean() }
            val ordinals = (0 until 120).filter { random.nextInt(6) == 0 }
            val choices = ordinals.filter { random.nextInt(4) == 0 }.associateWith { random.nextInt(128) }
            val code = ListCode.format(ListCode.encode(areas, ordinals, choices))
            val read = ok(code.lowercase())
            assertEquals(areas, read.payload.areas)
            assertEquals(ordinals, read.payload.ordinals)
            assertEquals(choices, read.payload.choices)
        }
    }

    // ---- AT-3: unknown and retired items (Spec 17: nothing is unavailable by place) -------------------

    @Test
    fun at3UnknownAndRetiredAreReportedAndSkipped() {
        val tax = catalogue.item("money-tax-return")!!.ordinal!!
        val payload = ListPayload(2, emptyList(), listOf(0, 2, tax, 60, 151, 200))
        val read = ListImports.resolve(payload, catalogue, added = setOf("home-smoke-alarm-test"))
        assertEquals(listOf("home-smoke-alarm-test", "home-safety-switch-test", "money-tax-return"), read.items.map { it.id })
        assertEquals(setOf("home-smoke-alarm-test"), read.alreadyAdded)
        assertEquals(listOf("home-safety-switch-test", "money-tax-return"), read.toAdd.map { it.id })
        assertEquals(listOf(151, 200), read.unknownOrdinals)
        assertEquals(listOf(60), read.retired)
        // Spec 17: the shared wording, with no local line.
        assertEquals(catalogue.item("money-tax-return")!!.why, read.items.first { it.id == "money-tax-return" }.why)
        // Example (e): the retired ordinal alone (with a choice) gives nothing to add and no "newer Do" note.
        val e = ListImports.resolve(ok("DO-0800-G000-0000-0000-20F0-9B8").payload, catalogue, emptySet())
        assertTrue(e.items.isEmpty() && e.unknownOrdinals.isEmpty() && e.frequencies.isEmpty())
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
        val check = InstallReferrerImport(store) { reads++; ReferrerRead.Ok("utm_source=site&sysd=082G21BD") }
        assertEquals("082G21BD", check.check())
        assertNull(check.check())
        assertNull(check.check())
        assertEquals(1, reads)
    }

    @Test
    fun at4OtherReferrersAndFailuresAreIgnored() = runBlocking {
        for (referrer in listOf(null, "", "utm_source=google-play&utm_medium=organic", "sysd=", "notsysd=082G21BD")) {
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
        val lateCheck = InstallReferrerImport(late) { if (n++ == 0) ReferrerRead.TryLater else ReferrerRead.Ok("sysd=082G21BD") }
        assertNull(lateCheck.check())
        assertEquals("082G21BD", lateCheck.check())
        assertNull(lateCheck.check())
    }

    @Test
    fun at4TheListIsStoredBeforeTheReferrerIsMarkedRead() = runBlocking {
        // After QA (finding 1): the code is kept first; if keeping it fails, the referrer is read again next launch.
        val store = MemoryStore()
        val kept = ArrayList<String>()
        val check = InstallReferrerImport(store) { ReferrerRead.Ok("sysd=082G21BD") }
        assertEquals("082G21BD", check.check { kept += it; assertNull("kept before it is marked read", store.state) })
        assertEquals(listOf("082G21BD"), kept)
        assertEquals(InstallReferrerImport.DONE, store.state)
        val failing = MemoryStore()
        assertTrue(runCatching { InstallReferrerImport(failing) { ReferrerRead.Ok("sysd=082G21BD") }.check { error("disk full") } }.isFailure)
        assertNull(failing.state)
    }

    @Test
    fun at4ReferrerStringsInTheFormsPlayGives() {
        assertEquals("082G21BD", ListLinks.codeFromReferrer("sysd=082G21BD"))
        assertEquals("082G21BD", ListLinks.codeFromReferrer("sysd%3D082G21BD"))
        assertEquals("082G21BD", ListLinks.codeFromReferrer("utm_source%3Dweb%26sysd%3D082G21BD"))
        assertEquals("082G21BD", ListLinks.codeFromReferrer("utm_campaign=x&sysd=082G21BD&utm_medium=y"))
        assertNull(ListLinks.codeFromReferrer("utm_source=google-play"))
    }

    // ---- AT-5: the do://import link -----------------------------------------------------------------

    @Test
    fun at5ImportLinksParse() {
        assertEquals(DeepLink.Import("082G21BD"), DeepLinks.parse("do://import?list=082G21BD"))
        assertEquals(DeepLink.Import("082G21BD"), DeepLinks.parse("DO://Import/?list=082G21BD"))
        assertEquals(DeepLink.Import(null), DeepLinks.parse("do://import"))
        assertEquals(LaunchRequest.Import("082G21BD"), LaunchRequests.from("android.intent.action.VIEW", "do://import?list=082G21BD", null, null))
        // A bad code still opens the screen; it then shows the error (Spec16RenderTest).
        assertEquals(LaunchRequest.Import("082G21BZ"), LaunchRequests.from("android.intent.action.VIEW", "do://import?list=082G21BZ", null, null))
        assertEquals(ListCodeResult.Error(ListCodeError.CRC), ListCode.decode("082G21BZ"))
        val manifest = repoFile("app/src/main/AndroidManifest.xml").readText()
        assertTrue(manifest.contains("<data android:host=\"import\" />"))
    }

    // ---- AT-6: the confirm screen's start -----------------------------------------------------------

    private fun everything(): ListPayload = ListPayload(2, emptyList(), catalogue.items.map { it.ordinal!! })

    @Test
    fun at6PreTickWithinTheFreeSlotsOnePerTopicAndAddedItemsMarked() {
        // Spec 17 section E: catalogue jobs never count, so no free-slot limit and no limit of 5.
        // Spec 17 (Gareth, 2 Dec): every item on the list that can be added is ticked, not only
        // topic leads or preTick items; a job that needs a date waits for its date.
        run {
            val start = ImportStarts.start(everything(), catalogue, setOf("home"), setOf("home-smoke-alarm-test"))
            assertTrue(start.preTicked.toString(), start.preTicked.size > 5)
            val listed = start.groups.flatMap { (_, lines) -> lines.flatMap { it.items } }
            assertEquals(listed.filter { !it.item.needsDate }.map { it.id }.toSet(), start.preTicked)
            assertTrue(start.preTicked.none { catalogue.item(it)!!.needsDate })
            // Added items are listed as already added, never offered for adding.
            assertEquals(setOf("home-smoke-alarm-test"), start.import.alreadyAdded)
            assertFalse(start.groups.any { (_, lines) -> lines.any { l -> l.items.any { it.id == "home-smoke-alarm-test" } } })
        }
        // Every item that can be added is pre-ticked on the confirm screen (no "Show more").
        val all = ImportStarts.start(everything(), catalogue, emptySet(), emptySet())
        val tickable = all.import.toAdd.filter { !it.item.needsDate }
        assertEquals(tickable.map { it.id }.toSet(), all.preTicked)
        // Never two lines for one topic.
        val topics = ImportStarts.start(everything(), catalogue, emptySet(), emptySet())
            .groups.flatMap { (_, lines) -> lines.map { it.topicId } }
        assertEquals(topics.size, topics.toSet().size)
    }

    @Test
    fun at6AddsUseTheCatalogueOriginAndNothingIsAddedBeforeConfirm() = runBlocking {
        val fx = schedulerFixture()
        fx.paid = true
        val actions = CatalogueActions(commands = { fx.commands }, dao = { fx.dao }, events = { fx.events })
        val start = ImportStarts.start(ok("DO-082G-21BD").payload, catalogue, emptySet(), emptySet())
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

    // ---- AT-7: areas offered only when unset (Spec 17: no region in the code, none offered) ----------

    @Test
    fun at7AreasAreOfferedOnlyWhenUnsetAndNoRegionIsOffered() {
        val b = ok("DO-082G-21BD").payload
        assertEquals(ListImportOffer(setOf("home", "car")), ListImports.offer(b, emptySet()))
        assertNull(ListImports.offer(b, setOf("pets")).areas)
        // No areas in the code, none offered.
        val d = ok("DO-0800-G000-0000-0000-10ER-HK0").payload
        assertEquals(ListImportOffer(null), ListImports.offer(d, emptySet()))
        // The shared words; there is no region.
        val start = ImportStarts.start(b, catalogue, emptySet(), emptySet())
        start.import.items.forEach { assertEquals(it.item.why, it.why) }
    }

    @Test
    fun at7OffersAreSavedOnlyOnConfirm() {
        // The view model saves the offered areas in finishImport only. Spec 17: no region at all.
        val vm = sourceFile("ui/SysdViewModel.kt")
        val importPart = vm.substringAfter("// --- Spec 16: a list from the website")
        val finish = importPart.substringAfter("fun finishImport(").substringBefore("fun cancelImport(")
        assertTrue(finish.contains("setAreas(it)"))
        assertFalse(vm.contains("setRegion("))
        val rest = importPart.replace(finish, "")
        assertFalse(rest.contains("setAreas("))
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
        assertTrue(app.contains("container.installReferrer.check"))
        val step3 = app.substringAfter("fun startStep3(").substringBefore("fun finishImport(")
        assertTrue(step3.contains("sysd.waitingImport") && step3.contains("Screens.IMPORT") && step3.contains("Screens.AREAS"))
        assertTrue(app.substringAfter("// First run steps 3 and 4 (Spec 11)").substringBefore("var addEntry").contains("startStep3("))
        val vm = sourceFile("ui/SysdViewModel.kt")
        // After QA: only a list shown with something to add takes over first run (findings 9 and 10).
        assertTrue(vm.substringAfter("fun submitCode(").substringBefore("fun nothingForFirstRunSeen(").contains("ImportRoutes.replacesSteps3And4(onboardingPending())"))
        assertTrue(vm.substringAfter("fun submitCode(").substringBefore("fun nothingForFirstRunSeen(").contains("start.import.toAdd.isEmpty()"))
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
