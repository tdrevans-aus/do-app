package com.evansappstudio.doapp.catalogue

import com.evansappstudio.doapp.backup.JsonValue
import com.evansappstudio.doapp.backup.parseJson
import com.evansappstudio.doapp.capture.DeepLink
import com.evansappstudio.doapp.capture.DeepLinks
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Spec 16 QA (independent tester). Tests marked "QA: fails until ..." pin real bugs; the
 * rest pin behaviour QA checked and found right. See specs/16-QA-REPORT.md.
 *
 * Spec 17 (2 Dec 2026), foundation build agent: updated for LIST-FORMAT version 2. Only codes
 * and framing changed (version 2 codes, no region in the payload, frequency choices in the
 * parity strings, the length-byte CRC via ListCode.listCrc, version 2 bytes in hand-made
 * payloads, and resolve()/start() without a region). The checks are QA's.
 */
class Spec16QaTest {
    private val catalogue: Catalogue by lazy {
        val file = listOf(File("src/main/assets/catalogue/sysd.json"), File("app/src/main/assets/catalogue/sysd.json")).first { it.isFile }
        CatalogueParser.parse(file.readText()).catalogue
    }

    private fun sourceFile(relative: String): String =
        listOf(File("src/main/java/com/evansappstudio/doapp/$relative"), File("app/src/main/java/com/evansappstudio/doapp/$relative"))
            .first { it.isFile }.readText()

    // ---- 1. Decoder parity with the website's listcode.js -------------------------------------------

    /** listcode-parity.json: the website's own decodeCode and encodeList on the same inputs (made with node). */
    private val parity: Map<String, JsonValue> by lazy {
        val text = javaClass.classLoader!!.getResource("qa16/listcode-parity.json")!!.readText()
        (parseJson(text) as JsonValue.Obj).fields
    }

    private fun str(v: JsonValue?): String? = (v as? JsonValue.Str)?.value
    private fun num(v: JsonValue?): Int? = (v as? JsonValue.Num)?.value?.toInt()
    private fun ints(v: JsonValue?): List<Int> = (v as JsonValue.Arr).items.map { (it as JsonValue.Num).value.toInt() }
    private fun strs(v: JsonValue?): List<String> = (v as JsonValue.Arr).items.map { (it as JsonValue.Str).value }
    private fun choices(v: JsonValue?): Map<Int, Int> = (v as JsonValue.Obj).fields.entries.associate { (k, n) -> k.toInt() to (n as JsonValue.Num).value.toInt() }

    /** "web said X, app said Y" for every corpus input where the two differ. */
    private fun mismatches(filter: (String) -> Boolean): List<String> {
        val out = ArrayList<String>()
        for (case in (parity.getValue("decode") as JsonValue.Arr).items) {
            val f = (case as JsonValue.Obj).fields
            val input = str(f["input"])!!
            if (!filter(input)) continue
            val web = if ((f["ok"] as JsonValue.Bool).value) {
                "ok raw=${str(f["raw"])} v=${num(f["version"])} areas=${strs(f["areas"])} ordinals=${ints(f["ordinals"])} choices=${choices(f["choices"])}"
            } else {
                "error ${str(f["error"])}" + (num(f["version"])?.let { " v=$it" } ?: "")
            }
            val app = when (val r = ListCode.decode(input)) {
                is ListCodeResult.Ok -> with(r.payload) { "ok raw=${r.raw} v=$version areas=$areas ordinals=$ordinals choices=$choices" }
                is ListCodeResult.Error -> "error ${r.error.name.lowercase()}" + (r.version?.let { " v=$it" } ?: "")
            }
            // Spec 21: the website still reports version 3 as needing a newer Do. The app reads it.
            val version3 = str(f["error"]) == "version" && num(f["version"]) == 3 &&
                app == "ok raw=$input v=3 areas=[] ordinals=[] choices={}"
            if (web != app && !version3) out += "input ${input.map { "%04x".format(it.code) }}: web $web, app $app"
        }
        return out
    }

    @Test
    fun qaDecoderMatchesTheWebsiteOnEveryAsciiInput() {
        // Section 7 examples, wrong CRC, typed forms, empty, non-base32, truncated, padding bits,
        // extra characters, other versions, unknown regions, 1000-character codes.
        val ascii = mismatches { input -> input.all { it.code in 0x20..0x7e || it == '\t' || it == '\n' || it == '\r' } }
        assertEquals(ascii.joinToString("\n"), emptyList<String>(), ascii)
    }

    // QA: fails until the app's normalise ignores the same spaces as the website's /\s/ (no-break
    // space U+00A0, ideographic space U+3000, byte order mark U+FEFF). Kotlin's Regex "\s" is ASCII
    // only; JavaScript's matches Unicode spaces. A code copied with a no-break space reads on the
    // website and fails in Do.
    @Test
    fun qaDecoderMatchesTheWebsiteOnUnicodeSpaces() {
        val unicode = mismatches { input -> input.any { it.code > 0x7e } }
        assertEquals(unicode.joinToString("\n"), emptyList<String>(), unicode)
    }

    @Test
    fun qaEncoderMatchesTheWebsite() {
        for (case in (parity.getValue("encode") as JsonValue.Arr).items) {
            val f = (case as JsonValue.Obj).fields
            val raw = ListCode.encode(strs(f["areas"]), ints(f["ordinals"]), choices(f["choices"]))
            assertEquals(str(f["raw"]), raw)
            assertEquals(str(f["formatted"]), ListCode.format(raw))
        }
    }

    @Test
    fun qaZeroPaddingAndExtraCharactersBehaveAsTheWebsiteDoes() {
        // Updated by the builder for the shared format change of 2 Dec 2026 (QA finding 3, coordinator's decision,
        // binding on both sides): a code must be canonical. Non-zero padding bits and an extra
        // character that does not complete a byte were ignored before; now both are refused, and
        // extra zero bytes fail the CRC (it covers the payload length). Stricter than before.
        val a = ListCode.encode(emptyList(), emptyList())
        val b = ListCode.encode(listOf("home", "car"), listOf(0, 2))
        assertTrue(ListCode.decode(a) is ListCodeResult.Ok)
        val nonZeroPadding = a.dropLast(1) + ListCode.CROCKFORD[ListCode.CROCKFORD.indexOf(a.last()) or 1]
        assertEquals(ListCodeError.NONCANONICAL, (ListCode.decode(nonZeroPadding) as ListCodeResult.Error).error)
        assertEquals(ListCodeError.NONCANONICAL, (ListCode.decode(b + "0") as ListCodeResult.Error).error)
        assertEquals(ListCodeError.CRC, (ListCode.decode(b + "00") as ListCodeResult.Error).error)
        assertEquals(ListCodeError.CRC, (ListCode.decode(a + "0") as ListCodeResult.Error).error)
        assertEquals(listOf(0, 2), (ListCode.decode(b) as ListCodeResult.Ok).payload.ordinals)
    }

    // QA: fails until a code far longer than any real list is refused before it is decoded. A
    // valid-CRC code of about 500,000 characters (fits in one Intent from any app, or a long
    // do://import link) decodes on the main thread into about 2.5 million ordinals and needs about
    // 300 MB in ListImports.resolve on the JVM: an out-of-memory crash on most phones.
    @Test
    fun qaAHugeCodeIsRefused() {
        val n = 20_000
        val bytes = ByteArray(n) { 0xff.toByte() }.also { it[0] = 2; it[1] = 2; it[2] = 60 }
        bytes[n - 1] = ListCode.listCrc(bytes.copyOf(n - 1)).toByte()
        val code = ListCode.base32Encode(bytes)
        assertTrue("a ${code.length}-character code should not read as a list", ListCode.decode(code) !is ListCodeResult.Ok)
    }

    // ---- 2. Ordinals -------------------------------------------------------------------------------

    @Test
    fun qaExampleDReadsAsRetiredOnlyAndUnknownOrdinalsAreReported() {
        // Updated by the builder for the revised format (LIST-FORMAT 03674ba): example (d)'s code
        // changes with the CRC framing; what it must read as is unchanged.
        // Spec 17: version 2's (e) is the retired ordinal alone (with a choice).
        val d = (ListCode.decode("DO-0800-G000-0000-0000-20F0-9B8") as ListCodeResult.Ok).payload
        val r = ListImports.resolve(d, catalogue, emptySet())
        assertEquals(listOf(60), r.retired)
        assertTrue(r.items.isEmpty() && r.unknownOrdinals.isEmpty())
        val mixed = ListPayload(2, emptyList(), listOf(59, 60, 151, 200, 59))
        val r2 = ListImports.resolve(mixed, catalogue, setOf("digital-account-recovery"))
        assertEquals(listOf("digital-account-recovery"), r2.items.map { it.item.id })
        assertEquals(setOf("digital-account-recovery"), r2.alreadyAdded)
        assertTrue(r2.toAdd.isEmpty())
        assertEquals(listOf(151, 200), r2.unknownOrdinals)
        assertEquals(listOf(60), r2.retired)
        // The original 60 live ordinals are unchanged; 60 stays retired; 61-150 are the v3 expansion.
        assertEquals((0..59).map { catalogue.items[it].id }, (0..59).map { catalogue.byOrdinal(it)?.id })
        assertNull(catalogue.byOrdinal(60))
        assertEquals("home-bore-pump", catalogue.byOrdinal(61)!!.id)
        assertEquals(150, catalogue.byOrdinal(150)!!.ordinal)
    }

    @Test
    fun qaPreTicksFollowSpec15PicksWithinTheFreeSlots() {
        val random = kotlin.random.Random(16)
        repeat(200) {
            val ordinals = (0..61).filter { random.nextInt(3) == 0 }
            val payload = ListPayload(2, emptyList(), ordinals)
            val added = catalogue.items.filter { random.nextInt(8) == 0 }.map { it.id }.toSet()
            // Spec 17 section E: no free-slot limit, whatever is active or paid for.
            val start = ImportStarts.start(payload, catalogue, emptySet(), added)
            val byId = start.import.toAdd.associateBy { it.id }
            assertTrue(start.preTicked.all { it in byId && it !in added })
            // Spec 17 (Gareth, 2 Dec): everything picked on the website that can be added is
            // ticked; only a job that needs a date waits for its date.
            assertTrue(start.preTicked.none { byId.getValue(it).item.needsDate })
            assertEquals(start.import.toAdd.filter { !it.item.needsDate }.map { it.id }.toSet(), start.preTicked)
        }
    }

    // ---- 3. Install referrer -----------------------------------------------------------------------

    private class MemoryStore : ReferrerStateStore {
        var state: String? = null
        override fun get(): String? = state
        override fun set(state: String) {
            this.state = state
        }
    }

    // QA: fails until InstallReferrerImport.check lets cancellation through instead of catching it
    // as "try later". ReminderApp runs the check in LaunchedEffect(Unit), so a rotation or the
    // activity closing during Play's answer (up to 10 s on first launch) cancels it; today that
    // spends one of the three tries, and the coroutine carries on after its cancellation.
    @Test
    fun qaACancelledReferrerReadDoesNotSpendATry() = runBlocking {
        val store = MemoryStore()
        val check = InstallReferrerImport(store) { awaitCancellation() }
        var carriedOn = false
        val job = launch {
            check.check()
            carriedOn = true
        }
        delay(50)
        job.cancel()
        job.join()
        assertNull("a cancelled read should leave the state alone, was ${store.state}", store.state)
        assertFalse("the launch effect should stop when cancelled", carriedOn)
    }

    @Test
    fun qaReferrerParsingEdgeCases() {
        // Plain, URL-encoded once, among other pairs, first sysd wins, plus signs and spaces trimmed.
        assertEquals("082G21BD", ListLinks.codeFromReferrer(" sysd=082G21BD "))
        assertEquals("082G21BD", ListLinks.codeFromReferrer("sysd=082G21BD&sysd=082G21BZ"))
        assertEquals("082G21BD", ListLinks.codeFromReferrer("sysd%3D082G21BD%26utm_medium%3Dweb"))
        assertEquals("082G21BD", ListLinks.codeFromReferrer("utm_source=web&sysd=082G21BD+"))
        // A sysd inside another pair's value is not a sysd pair.
        assertNull(ListLinks.codeFromReferrer("utm_content=sysd%3D082G21BD"))
        assertNull(ListLinks.codeFromReferrer("utm_content=sysd=082G21BD"))
        assertNull(ListLinks.codeFromReferrer("Sysd=082G21BD"))
        // Bad percent escapes do not throw.
        assertEquals("%ZZ", ListLinks.codeFromReferrer("sysd=%ZZ"))
        assertEquals(ListCodeError.CHARS, (ListCode.decode("%ZZ") as ListCodeResult.Error).error)
        // An oversized value is handed on as text (the decoder then refuses it); nothing throws.
        val big = "sysd=" + "Z".repeat(100_000)
        assertEquals(100_000, ListLinks.codeFromReferrer(big)!!.length)
        // do://import edge cases.
        assertEquals(DeepLink.Import(null), DeepLinks.parse("do://import?list="))
        assertEquals(DeepLink.Import(null), DeepLinks.parse("do://import?other=1"))
        assertTrue(DeepLinks.parse("do://import?list=%3082G21BD") is DeepLink.Import)
    }

    @Test
    fun qaReferrerRetriesThreeTimesThenStopsForGood() = runBlocking {
        val store = MemoryStore()
        var reads = 0
        val check = InstallReferrerImport(store) { reads++; ReferrerRead.TryLater }
        repeat(6) { assertNull(check.check()) }
        assertEquals(3, reads)
        assertEquals(InstallReferrerImport.DONE, store.state)
        // An odd stored state does not crash the check; it starts counting again.
        val odd = MemoryStore().apply { state = "try:x" }
        assertEquals("082G21BD", InstallReferrerImport(odd) { ReferrerRead.Ok("sysd=082G21BD") }.check())
    }

    // ---- 4 to 6. App wiring (source guards: the JVM tests do not build the app container) ------------

    // QA: fails until "Keep 5 for free" on a paywall opened from the import screen stops re-opening
    // the paywall. The keep-free branch calls finishImport(waiting), whose callback opens the
    // paywall again when the add is blocked, which it always is over the cap (Spec 15's picks
    // path, finishPicks, has no such callback).
    @Test
    fun qaKeepFiveForFreeFromAnImportDoesNotReopenThePaywall() {
        // Spec 17 E: catalogue flows never open the paywall at all, so there is no
        // "Keep 5 for free" round trip left to loop.
        val app = sourceFile("ui/RemindersUi.kt")
        val finishImport = app.substringAfter("fun finishImport(plans: List<PlannedAdd>)").substringBefore("LaunchedEffect(Unit)")
        val importScreen = app.substringAfter("Screens.IMPORT ->").substringBefore("Screens.AREAS ->")
        assertFalse(finishImport.contains("openUnlock"))
        assertFalse(importScreen.contains("openUnlock"))
        assertFalse(app.contains("finishImport(waiting)"))
    }

    // QA: fails until a list that arrives during first run steps 1 and 2 survives the app's process
    // being stopped before step 3. The referrer is marked done as soon as it is read, but the list
    // waits only in SysdViewModel.waitingImport (memory). First run sends people to system settings
    // (alarms, notifications, battery); if Android stops Do meanwhile, the website list is lost
    // for good.
    @Test
    fun qaAWaitingListIsKeptAcrossAProcessRestart() {
        val vm = sourceFile("ui/SysdViewModel.kt")
        val declaration = vm.lines().first { it.contains("var waitingImport") }
        assertFalse("waitingImport lives only in memory: $declaration", declaration.contains("mutableStateOf"))
    }

    // QA: fails until opening the empty code field (Catalogue tab or Settings) and leaving it with
    // Not now no longer skips first run steps 3 and 4. openImport(null) takes over first run while
    // it is pending, and cancelImport then calls skipOnboarding(), although no list was shown.
    @Test
    fun qaLeavingAnEmptyCodeFieldDoesNotSkipFirstRun() {
        val vm = sourceFile("ui/SysdViewModel.kt")
        val open = vm.substringAfter("fun openImport(code: String?)").substringBefore("fun submitCode(")
        val takeOver = open.lines().first { it.contains("importReplacesFirstRun =") }
        assertTrue("openImport(null) should not take over first run: $takeOver", takeOver.contains("code != null") || takeOver.contains("code == null"))
    }
}
