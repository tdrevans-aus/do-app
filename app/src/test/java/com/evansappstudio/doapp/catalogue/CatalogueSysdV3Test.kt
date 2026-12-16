package com.evansappstudio.doapp.catalogue

import com.evansappstudio.doapp.data.RepeatUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** SYSD v3 expansion: counts, paidService parsing, and Tim's wording rules. */
class CatalogueSysdV3Test {
    private val catalogue = bundled()

    @Test
    fun bundledCatalogueHasTheV3CountsAndVersion() {
        val parse = CatalogueParser.parse(bundledText())
        assertEquals(emptyList<String>(), parse.skipped)
        // Spec 11b: schema 4, catalogue version 5 (the rental inspection is a one-off).
        assertEquals(4, parse.catalogue.schema)
        assertEquals(5, parse.catalogue.catalogueVersion)
        assertEquals(150, parse.catalogue.items.size)
        assertEquals(92, parse.catalogue.topicSources.size)
        assertEquals(setOf(60), parse.catalogue.retiredOrdinals)
    }

    @Test
    fun paidServiceParsesAndHealthItemsAreNeverPaid() {
        val paid = catalogue.items.filter { it.paidService }
        assertEquals(26, paid.size)
        assertTrue(paid.all { !it.serviceType.isNullOrBlank() })
        assertTrue(catalogue.items.filter { !it.paidService }.all { it.serviceType == null })
        assertTrue(catalogue.items.filter { it.health }.all { !it.paidService && it.serviceType == null })
        val pest = catalogue.item("home-pest-inspection")!!
        assertTrue(pest.paidService)
        assertEquals("pest control", pest.serviceType)
    }

    @Test
    fun paidServiceDefaultsToFalseWhenTheFieldIsMissing() {
        val text = """
            { "schema": 3, "catalogueVersion": 3, "items": [
              { "id": "home-example-job", "version": 1, "category": "home",
                "title": "Example job", "why": "A test fixture.",
                "every": "year", "choices": ["year", "2years", "3years"],
                "interval": { "every": 1, "unit": "YEAR" },
                "repeatFrom": "COMPLETION", "suggestedTime": "09:00",
                "alertLevel": "NORMAL" }
            ] }
        """.trimIndent()
        val parse = CatalogueParser.parse(text)
        assertEquals(emptyList<String>(), parse.skipped)
        val item = parse.catalogue.items.single()
        assertFalse(item.paidService)
        assertNull(item.serviceType)
    }

    @Test
    fun titlesHaveNoIfPhrasingAndNoFrequencyWords() {
        val frequency = Regex(
            """\b(every|monthly|yearly|annually|annual|weekly|daily|quarterly|biannual|biennial|once a|times a)\b""",
            RegexOption.IGNORE_CASE,
        )
        catalogue.items.forEach { item ->
            assertFalse("${item.id} title has if: ${item.title}", Regex("""\bif\b""", RegexOption.IGNORE_CASE).containsMatchIn(item.title))
            assertFalse("${item.id} title has a frequency word: ${item.title}", frequency.containsMatchIn(item.title))
        }
    }

    @Test
    fun whyTextHasNoIfYouAreConditionals() {
        val conditional = Regex("""\bif you (are|'re|have|need)\b""", RegexOption.IGNORE_CASE)
        catalogue.items.forEach { item ->
            assertFalse("${item.id} why: ${item.why}", conditional.containsMatchIn(item.why))
        }
    }

    @Test
    fun v3CallsWereApplied() {
        val flu = catalogue.item("health-flu-vaccine")!!
        assertEquals("Check whether you are due for any vaccines (for example flu or COVID)", flu.title)
        assertEquals("adult-vaccines", flu.topic.id)
        assertNull(flu.suggestedMonth)
        assertFalse(flu.paidService)
        assertEquals("Service the well pump", catalogue.item("home-bore-pump")!!.title)
        assertNull(catalogue.item("money-offset"))
        assertNull(catalogue.item("home-appliance-service"))
        assertNull(catalogue.item("health-covid-vaccine"))
        assertTrue(catalogue.topicSources.keys.none { it == "flu-vaccine" })
        assertTrue(catalogue.item("health-hearing-test") != null)
        assertTrue(catalogue.item("digital-domain") != null)
        assertTrue(catalogue.item("home-irrigation-winterize") != null)
        assertTrue(catalogue.item("home-pool-open") != null)
        assertTrue(catalogue.item("home-pool-close") != null)
    }

    @Test
    fun twoDefaultsWentBackOn16Dec2026() {
        // Tim, 16 Dec 2026: yearly and 6 months again. Choices stay, because each list already
        // includes the new default. Spec 20 had these at version 2; the interval change is version 3.
        val garage = catalogue.item("home-garage-door")!!
        assertEquals("year", garage.every)
        assertEquals(listOf("month", "3months", "6months", "year"), garage.choices)
        assertEquals(CatalogueInterval(1, RepeatUnit.YEAR), garage.interval)
        assertEquals(3, garage.version)
        val security = catalogue.item("home-security-system")!!
        assertEquals("6months", security.every)
        assertEquals(listOf("month", "3months", "6months", "year"), security.choices)
        assertEquals(CatalogueInterval(6, RepeatUnit.MONTH), security.interval)
        assertEquals(3, security.version)
    }
}
