package com.evansappstudio.doapp.catalogue

import com.evansappstudio.doapp.backup.JsonValue
import com.evansappstudio.doapp.backup.parseJson
import com.evansappstudio.doapp.data.RepeatUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.random.Random

/**
 * Spec 17 section C: list code version 2 (docs/web/LIST-FORMAT.md). Pins section 7 byte for
 * byte, as docs/catalogue/test_listcode_v2.py and web/test/listcode.test.js do, and checks the
 * app against QA's parity fixture (made from the website's own codec).
 */
class ListCodeV2Test {
    private val catalogue: Catalogue by lazy { bundled() }

    private fun hex(bytes: ByteArray) = bytes.joinToString(" ") { "%02x".format(it.toInt() and 0xff) }

    private fun repoFile(relative: String): File = listOf(File("../$relative"), File(relative)).first { it.exists() }

    private fun ok(code: String): ListPayload = (ListCode.decode(code) as ListCodeResult.Ok).payload

    private fun error(code: String): ListCodeError? = (ListCode.decode(code) as? ListCodeResult.Error)?.error

    private data class Example(val bytes: String, val code: String, val raw: String, val areas: List<String>, val ordinals: List<Int>, val choices: Map<Int, Int>)

    private val examples = mapOf(
        "a" to Example("02 00 00 ec", "DO-0800-1V0", "08001V0", emptyList(), emptyList(), emptyMap()),
        "b" to Example("02 05 01 05 6d", "DO-082G-21BD", "082G21BD", listOf("home", "car"), listOf(0, 2), emptyMap()),
        "c" to Example("02 05 01 05 00 04 b9", "DO-082G-2180-0JWG", "082G21800JWG", listOf("home", "car"), listOf(0, 2), mapOf(0 to 4)),
        "d" to Example("02 00 08 00 00 00 00 00 00 00 08 1d 88 cc", "DO-0800-G000-0000-0000-10ER-HK0", "0800G0000000000010ERHK0", emptyList(), listOf(59), mapOf(59 to 8)),
        "e" to Example("02 00 08 00 00 00 00 00 00 00 10 1e 04 ad", "DO-0800-G000-0000-0000-20F0-9B8", "0800G0000000000020F09B8", emptyList(), listOf(60), mapOf(60 to 4)),
    )
    private val longestOrdinals = (464..479).toList()
    private val longestChoices = longestOrdinals.associateWith { it - 464 }
    private val longest = "0803R000000000000000000000000000000000000000000000000000000000000000000000000000000000000" +
        "000000003ZZZT00X20YJ0Q9GFN09TM5XC3EQ1ZC13P8KV8AXP5YW37EHQQGXVWFA8"
    private val mustFail = listOf(
        "0410A18N" to ListCodeError.OLD,
        "04000M8" to ListCodeError.OLD,
        "082G21BZ" to ListCodeError.CRC,
        "082G21BD0" to ListCodeError.NONCANONICAL,
        "082G21BD00" to ListCodeError.CRC,
        "082G20810G3G" to ListCodeError.FORMAT,
        "082G21810G008A0" to ListCodeError.FORMAT,
        "082G21800G00CC0" to ListCodeError.FORMAT,
        "082G4180J0" to ListCodeError.FORMAT,
        "082GG1EG" to ListCodeError.FORMAT,
        "082G21805M" to ListCodeError.FORMAT,
        "0803T" + "0".repeat(96) + "09S" to ListCodeError.FORMAT,
        longest + "0" to ListCodeError.LONG,
    )

    @Test
    fun section7ExamplesEncodeAndDecodeByteForByte() {
        assertEquals(0xf4, ListCode.crc8("123456789".toByteArray(Charsets.US_ASCII)))
        assertEquals(0xd5, ListCode.listCrc("123456789".toByteArray(Charsets.US_ASCII)))
        for ((label, e) in examples) {
            val bytes = ListCode.encodePayload(e.areas, e.ordinals, e.choices)
            assertEquals(label, e.bytes, hex(bytes))
            assertEquals(label, e.raw, ListCode.encode(e.areas, e.ordinals, e.choices))
            assertEquals(label, e.code, ListCode.format(e.raw))
            val read = ListCode.decode(e.code) as ListCodeResult.Ok
            assertEquals(label, e.raw, read.raw)
            assertEquals(label, ListPayload(2, e.areas, e.ordinals, e.choices), read.payload)
        }
        assertEquals(listOf(0, 2), listOf("home-smoke-alarm-test", "home-safety-switch-test").map { catalogue.item(it)!!.ordinal })
        assertEquals("digital-account-recovery", catalogue.byOrdinal(59)!!.id)
    }

    @Test
    fun theLongestCodeIs154CharactersAndOneMoreIsRefused() {
        assertEquals(154, ListCode.MAX_CODE_CHARS)
        assertEquals(96, ListCode.encodePayload(emptyList(), longestOrdinals, longestChoices).size)
        assertEquals(longest, ListCode.encode(emptyList(), longestOrdinals, longestChoices))
        assertEquals(154, longest.length)
        assertEquals(ListPayload(2, emptyList(), longestOrdinals, longestChoices), ok(longest))
        assertEquals(ListCodeError.LONG, error("DO-$longest-0"))
    }

    @Test
    fun section7MustFailCodesFailForTheStatedReason() {
        for ((code, reason) in mustFail) assertEquals(code, reason, error(code))
        // Every code in the table is published in LIST-FORMAT.md, with the examples.
        val doc = repoFile("docs/web/LIST-FORMAT.md").readText()
        assertTrue(doc.startsWith("# ") && doc.contains("\nVersion 2,"))
        mustFail.forEach { (code, _) -> assertTrue(code, doc.contains("`$code`")) }
        examples.values.forEach { e -> listOf(e.bytes, e.code, e.raw).forEach { assertTrue(it, doc.contains("`$it`")) } }
        assertTrue(doc.contains("`$longest`"))
    }

    @Test
    fun version1CodesAreBadCodesAndANewerVersionNeedsANewerDo() {
        for (code in listOf("DO-0400-0M8", "DO-0410-A18N", "DO-0450-0000-0000-0000-12ZG", "DO-0450-0000-0000-0000-23VG", "04000TR", "0410A1CT")) {
            val result = ListCode.decode(code)
            assertTrue(code, result is ListCodeResult.Error)
            assertNotEquals(code, ListCodeError.VERSION, (result as ListCodeResult.Error).error)
        }
        assertEquals(ListCodeResult.Error(ListCodeError.OLD, 1), ListCode.decode("DO-0410-A18N"))
        // Spec 21: version 3 reads (an empty list here). Version 4 or more still needs a newer Do.
        val version3 = byteArrayOf(3, 0, 0)
        val read3 = ListCode.decode(ListCode.base32Encode(version3 + ListCode.listCrc(version3).toByte()))
        assertEquals(ListPayload(3, emptyList(), emptyList()), (read3 as ListCodeResult.Ok).payload)
        val version4 = byteArrayOf(4, 0, 0)
        assertEquals(
            ListCodeResult.Error(ListCodeError.VERSION, 4),
            ListCode.decode(ListCode.base32Encode(version4 + ListCode.listCrc(version4).toByte())),
        )
    }

    @Test
    fun typedFormsReadAsExampleB() {
        val bom = Char(0xFEFF)
        val nbsp = Char(0x00A0)
        val ideographic = Char(0x3000)
        val zeroWidth = Char(0x200B)
        listOf(
            "do-082g-21bd", " do 082g 21bd ", "082G21BD", "DO-O82G-21BD", "082g2lbd", "082G2IBD", "DO_082G_21BD",
            "${bom}do${nbsp}082g${ideographic}21bd", "do\t082g\n21bd", "DO${zeroWidth}082G21BD",
        ).forEach { typed -> assertEquals(typed, "082G21BD", (ListCode.decode(typed) as ListCodeResult.Ok).raw) }
    }

    @Test
    fun theEncoderRefusesBadLists() {
        val bad = listOf(
            { ListCode.encodePayload(emptyList(), listOf(480)) },
            { ListCode.encodePayload(emptyList(), listOf(-1)) },
            { ListCode.encodePayload(emptyList(), listOf(0), mapOf(1 to 2)) },
            { ListCode.encodePayload(emptyList(), listOf(0), mapOf(0 to 128)) },
            { ListCode.encodePayload(emptyList(), (463..479).toList(), (463..479).associateWith { 1 }) },
        )
        bad.forEach { block -> assertTrue(runCatching { block() }.exceptionOrNull() is IllegalArgumentException) }
    }

    @Test
    fun randomListsRoundTripAndAppendedZerosNeverRead() {
        val random = Random(17)
        repeat(1000) {
            val areas = ListCode.AREA_BITS.filter { random.nextBoolean() }
            val ordinals = (0 until 200).filter { random.nextInt(15) == 0 }
            val choices = ordinals.filter { random.nextInt(3) == 0 }.associateWith { random.nextInt(128) }
            val raw = ListCode.encode(areas, ordinals, choices)
            assertEquals(ListPayload(2, areas, ordinals, choices), ok(ListCode.format(raw).lowercase()))
            listOf("0", "00", "000", "0000").forEach { assertTrue(raw + it, ListCode.decode(raw + it) is ListCodeResult.Error) }
        }
    }

    // ---- Frequency choices: the table, and the fall back to the default ------------------------

    @Test
    fun frequencyTableMatchesFrequenciesJson() {
        val table = (parseJson(repoFile("docs/catalogue/frequencies.json").readText()) as JsonValue.Obj).fields
        assertEquals(1L, (table["format"] as JsonValue.Num).value)
        val rows = (table["frequencies"] as JsonValue.Arr).items.map { (it as JsonValue.Obj).fields }
        assertEquals(rows.size, Frequencies.ALL.size)
        rows.zip(Frequencies.ALL).forEach { (row, f) ->
            assertEquals(f.index.toLong(), (row["index"] as JsonValue.Num).value)
            assertEquals(f.key, (row["key"] as JsonValue.Str).value)
            assertEquals(f.every.toLong(), (row["every"] as JsonValue.Num).value)
            assertEquals(f.unit.name, (row["unit"] as JsonValue.Str).value)
            assertEquals(f.label, (row["label"] as JsonValue.Str).value)
        }
        assertEquals(
            listOf("week", "2weeks", "month", "2months", "3months", "4months", "6months", "year", "2years", "3years", "5years", "10years"),
            Frequencies.ALL.take(12).map { it.key },
        )
        assertEquals(CatalogueInterval(3, RepeatUnit.MONTH), Frequencies.byKey("3months")!!.interval)
        assertEquals("6months", Frequencies.keyFor(CatalogueInterval(6, RepeatUnit.MONTH)))
        assertNull(Frequencies.keyFor(CatalogueInterval(7, RepeatUnit.MONTH)))
    }

    @Test
    fun importUsesTheCodesChoicesAndFallsBackToTheDefault() {
        val smoke = catalogue.item("home-smoke-alarm-test")!!
        assertEquals("month", smoke.every)
        assertEquals("3months", Frequencies.choiceFor(smoke, 4))
        assertEquals("month", Frequencies.choiceFor(smoke, null))
        assertEquals("month", Frequencies.choiceFor(smoke, 0), )
        assertEquals("month", Frequencies.choiceFor(smoke, 127))
        // Example (c): ordinal 0 set to 3 months; ordinal 2 keeps its default.
        val c = ListImports.resolve(ok("DO-082G-2180-0JWG"), catalogue, emptySet())
        assertEquals(mapOf("home-smoke-alarm-test" to "3months", "home-safety-switch-test" to "3months"), c.frequencies)
        assertEquals("3months", catalogue.item("home-safety-switch-test")!!.every)
        // Unknown index (a newer website) and a key not among the item's choices: the default, quietly.
        val odd = ListImports.resolve(ListPayload(2, emptyList(), listOf(0, 2), mapOf(0 to 127, 2 to 0)), catalogue, emptySet())
        assertEquals(mapOf("home-smoke-alarm-test" to "month", "home-safety-switch-test" to "3months"), odd.frequencies)
        // Example (d): 59 set to 2 years.
        assertEquals(mapOf("digital-account-recovery" to "2years"), ListImports.resolve(ok("DO-0800-G000-0000-0000-10ER-HK0"), catalogue, emptySet()).frequencies)
    }

    // ---- QA's parity fixture (made with the website's own listcode.js) ---------------------------

    private val parity: Map<String, JsonValue> by lazy {
        val text = javaClass.classLoader!!.getResource("qa16/listcode-parity.json")!!.readText()
        (parseJson(text) as JsonValue.Obj).fields
    }

    private fun str(v: JsonValue?): String? = (v as? JsonValue.Str)?.value
    private fun num(v: JsonValue?): Int? = (v as? JsonValue.Num)?.value?.toInt()
    private fun ints(v: JsonValue?): List<Int> = (v as JsonValue.Arr).items.map { (it as JsonValue.Num).value.toInt() }
    private fun strs(v: JsonValue?): List<String> = (v as JsonValue.Arr).items.map { (it as JsonValue.Str).value }
    private fun choices(v: JsonValue?): Map<Int, Int> = (v as JsonValue.Obj).fields.entries.associate { (k, n) -> k.toInt() to (n as JsonValue.Num).value.toInt() }

    @Test
    fun decoderMatchesTheWebsiteOnEveryParityInput() {
        val cases = (parity.getValue("decode") as JsonValue.Arr).items
        assertTrue(cases.size > 100)
        val mismatches = cases.mapNotNull { case ->
            val f = (case as JsonValue.Obj).fields
            val input = str(f["input"])!!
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
            if (web == app || version3) null else "input ${input.map { "%04x".format(it.code) }}: web $web, app $app"
        }
        assertEquals(mismatches.joinToString("\n"), emptyList<String>(), mismatches)
    }

    @Test
    fun encoderMatchesTheWebsite() {
        for (case in (parity.getValue("encode") as JsonValue.Arr).items) {
            val f = (case as JsonValue.Obj).fields
            val raw = ListCode.encode(strs(f["areas"]), ints(f["ordinals"]), choices(f["choices"]))
            assertEquals(str(f["raw"]), raw)
            assertEquals(str(f["formatted"]), ListCode.format(raw))
        }
        assertFalse(str(parity["source"]).isNullOrBlank())
    }

    @Test
    fun aHugeCodeIsRefusedWithoutDecoding() {
        val bytes = ByteArray(20_000) { 0xff.toByte() }.also { it[0] = 2; it[1] = 0; it[2] = 60 }
        bytes[bytes.size - 1] = ListCode.listCrc(bytes.copyOf(bytes.size - 1)).toByte()
        assertEquals(ListCodeError.LONG, error(ListCode.base32Encode(bytes)))
        assertEquals(ListCodeError.LONG, error("0".repeat(500_000)))
    }
}
