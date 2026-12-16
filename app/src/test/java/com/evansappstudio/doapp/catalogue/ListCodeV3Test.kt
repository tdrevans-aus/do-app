package com.evansappstudio.doapp.catalogue

import com.evansappstudio.doapp.data.RepeatFrom
import com.evansappstudio.doapp.data.RepeatUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * Spec 21: list code version 3 (docs/catalogue/listcode_v3.py). Pins the spec's examples byte
 * for byte, the must-fail list, and that the version 2 examples still import as before.
 */
class ListCodeV3Test {
    private val catalogue: Catalogue by lazy { bundled() }

    private fun hex(bytes: ByteArray) = bytes.joinToString(" ") { "%02x".format(it.toInt() and 0xff) }

    private fun ok(code: String): ListPayload = (ListCode.decode(code) as ListCodeResult.Ok).payload

    private data class Example(
        val bytes: String,
        val raw: String,
        val areas: List<String>,
        val ordinals: List<Int>,
        val intervals: Map<Int, CatalogueInterval>,
    )

    private val examples = mapOf(
        "f" to Example(
            "03 05 01 05 00 00 0a 88",
            "0C2G21800058G",
            listOf("home", "car"),
            listOf(0, 2),
            mapOf(0 to CatalogueInterval(10, RepeatUnit.DAY)),
        ),
        "g" to Example(
            "03 05 01 05 00 01 04 00 04 83 b3",
            "0C2G218004200143PC",
            listOf("home", "car"),
            listOf(0, 2),
            mapOf(0 to CatalogueInterval(4, RepeatUnit.MONTH), 2 to CatalogueInterval(3, RepeatUnit.WEEK)),
        ),
        "h" to Example(
            "03 00 13 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 20 01 2b e3 26",
            "0C01600000000000000000000000000000G02AZ34R",
            emptyList(),
            listOf(149),
            mapOf(149 to CatalogueInterval(99, RepeatUnit.YEAR)),
        ),
        "i" to Example(
            "03 05 01 05 7b",
            "0C2G21BV",
            listOf("home", "car"),
            listOf(0, 2),
            emptyMap(),
        ),
    )

    private val mustFail = listOf(
        "0C2G2180000BW" to ListCodeError.FORMAT,
        "0C2G218001J8A" to ListCodeError.FORMAT,
        "0C2G218400526" to ListCodeError.FORMAT,
        "0C2G2180005027R" to ListCodeError.FORMAT,
        "0C2G20840057P" to ListCodeError.FORMAT,
        "0C2G2184061G008APC" to ListCodeError.FORMAT,
        "0C2G21800050000BY0" to ListCodeError.FORMAT,
        "0G00148" to ListCodeError.VERSION,
    )

    @Test
    fun specExamplesMatchByteForByte() {
        for ((label, e) in examples) {
            val bytes = ListCode.base32Decode(e.raw)
            assertEquals(label, e.bytes, hex(bytes!!))
            val read = ListCode.decode(e.raw) as ListCodeResult.Ok
            assertEquals(label, e.raw, read.raw)
            assertEquals(label, ListPayload(3, e.areas, e.ordinals, intervals = e.intervals), read.payload)
            assertEquals(label, e.raw, (ListCode.decode(ListCode.format(e.raw)) as ListCodeResult.Ok).raw)
        }
    }

    @Test
    fun mustFailCodesFailForTheStatedReason() {
        for ((code, reason) in mustFail) {
            val result = ListCode.decode(code)
            assertTrue(code, result is ListCodeResult.Error)
            assertEquals(code, reason, (result as ListCodeResult.Error).error)
        }
        assertEquals(4, (ListCode.decode("0G00148") as ListCodeResult.Error).version)
    }

    @Test
    fun version2ExamplesStillImportAsBefore() {
        assertEquals(ListPayload(2, emptyList(), emptyList()), ok("08001V0"))
        assertEquals(ListPayload(2, listOf("home", "car"), listOf(0, 2)), ok("082G21BD"))
        assertEquals(ListPayload(2, listOf("home", "car"), listOf(0, 2), mapOf(0 to 4)), ok("082G21800JWG"))
        assertEquals(ListPayload(2, emptyList(), listOf(59), mapOf(59 to 8)), ok("0800G0000000000010ERHK0"))
        assertEquals(ListPayload(2, emptyList(), listOf(60), mapOf(60 to 4)), ok("0800G0000000000020F09B8"))

        assertEquals(
            mapOf("home-smoke-alarm-test" to "month", "home-safety-switch-test" to "3months"),
            ListImports.resolve(ok("082G21BD"), catalogue, emptySet()).frequencies,
        )
        assertEquals(
            mapOf("home-smoke-alarm-test" to "3months", "home-safety-switch-test" to "3months"),
            ListImports.resolve(ok("DO-082G-2180-0JWG"), catalogue, emptySet()).frequencies,
        )
        assertEquals(
            mapOf("digital-account-recovery" to "2years"),
            ListImports.resolve(ok("DO-0800-G000-0000-0000-10ER-HK0"), catalogue, emptySet()).frequencies,
        )
        val retired = ListImports.resolve(ok("0800G0000000000020F09B8"), catalogue, emptySet())
        assertTrue(retired.items.isEmpty())
        assertEquals(listOf(60), retired.retired)
        assertTrue(retired.frequencies.isEmpty())
    }

    @Test
    fun importingExampleGKeepsTheCarriedIntervalsAndTheCatalogueFields() {
        val resolved = ListImports.resolve(ok("DO-0C2G-2180-0420-0143-PC"), catalogue, emptySet())
        assertEquals(
            mapOf("home-smoke-alarm-test" to "4months", "home-safety-switch-test" to "3:WEEK"),
            resolved.frequencies,
        )
        val applied = FrequencyChoice.apply(resolved.toAdd, resolved.frequencies)
        val smoke = applied.first { it.id == "home-smoke-alarm-test" }
        val safety = applied.first { it.id == "home-safety-switch-test" }
        val smokeBase = CatalogueFilter.localise(catalogue.item("home-smoke-alarm-test")!!)
        val safetyBase = CatalogueFilter.localise(catalogue.item("home-safety-switch-test")!!)
        assertEquals(smokeBase.copy(interval = CatalogueInterval(4, RepeatUnit.MONTH)), smoke)
        assertEquals(safetyBase.copy(interval = CatalogueInterval(3, RepeatUnit.WEEK)), safety)
        val smokeRule = FirstDue.rule(smoke, LocalDate.of(2026, 6, 1))!!
        val safetyRule = FirstDue.rule(safety, LocalDate.of(2026, 6, 1))!!
        assertEquals(4, smokeRule.interval)
        assertEquals(RepeatUnit.MONTH, smokeRule.unit)
        assertEquals(RepeatFrom.COMPLETION, smokeRule.from)
        assertEquals(3, safetyRule.interval)
        assertEquals(RepeatUnit.WEEK, safetyRule.unit)
        assertEquals(RepeatFrom.COMPLETION, safetyRule.from)
        assertEquals(smokeBase.item.alert, smoke.item.alert)
        assertEquals(smokeBase.item.needsDate, smoke.item.needsDate)
        assertEquals(safetyBase.item.alert, safety.item.alert)
        assertEquals(safetyBase.item.needsDate, safety.item.needsDate)
    }

    @Test
    fun importingExampleFUsesTenDaysAndLeavesTheOtherJobOnItsDefault() {
        val resolved = ListImports.resolve(ok("0C2G21800058G"), catalogue, emptySet())
        assertEquals(
            mapOf("home-smoke-alarm-test" to "10:DAY", "home-safety-switch-test" to "3months"),
            resolved.frequencies,
        )
        val applied = FrequencyChoice.apply(resolved.toAdd, resolved.frequencies)
        assertEquals(CatalogueInterval(10, RepeatUnit.DAY), applied.first { it.id == "home-smoke-alarm-test" }.interval)
        assertEquals(CatalogueInterval(3, RepeatUnit.MONTH), applied.first { it.id == "home-safety-switch-test" }.interval)
    }

    @Test
    fun aVersion3CodeWithNoChoicesImportsTheDefaults() {
        val resolved = ListImports.resolve(ok("0C2G21BV"), catalogue, emptySet())
        assertEquals(
            mapOf("home-smoke-alarm-test" to "month", "home-safety-switch-test" to "3months"),
            resolved.frequencies,
        )
    }

    @Test
    fun exampleHImportsEvery99YearsEvenThoughThatIsNotACatalogueChoice() {
        val payload = ok("0C01600000000000000000000000000000G02AZ34R")
        assertEquals(listOf(149), payload.ordinals)
        assertEquals(CatalogueInterval(99, RepeatUnit.YEAR), payload.intervals[149])
        val item = catalogue.byOrdinal(149)!!
        assertEquals("digital-photo-offsite", item.id)
        assertFalse(item.choices.contains("99:YEAR"))
        val resolved = ListImports.resolve(payload, catalogue, emptySet())
        assertTrue(resolved.unknownOrdinals.isEmpty())
        assertEquals(mapOf("digital-photo-offsite" to "99:YEAR"), resolved.frequencies)
        val applied = FrequencyChoice.apply(resolved.toAdd, resolved.frequencies).single()
        val base = CatalogueFilter.localise(item)
        assertEquals(base.copy(interval = CatalogueInterval(99, RepeatUnit.YEAR)), applied)
        val rule = FirstDue.rule(applied, LocalDate.of(2026, 6, 1))!!
        assertEquals(99, rule.interval)
        assertEquals(RepeatUnit.YEAR, rule.unit)
        assertEquals(item.repeatFrom, rule.from)
        assertEquals(item.alert, applied.item.alert)
        assertEquals(item.needsDate, applied.item.needsDate)
    }
}
