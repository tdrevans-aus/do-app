package com.evansappstudio.doapp.catalogue

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The frequency slider's thumb starts on the stop for the item's own default interval. */
class FrequencySliderStopTest {
    private val catalogue by lazy {
        val file = listOf(File("src/main/assets/catalogue/sysd.json"), File("app/src/main/assets/catalogue/sysd.json")).first { it.isFile }
        CatalogueParser.parse(file.readText()).catalogue
    }

    /** The same stop the slider computes: the position of the key in force among the item's choices. */
    private fun stopIndex(item: CatalogueItem, chosen: String?): Int {
        val key = FrequencyChoice.current(item, chosen)
        val stops = item.choices.mapNotNull { Frequencies.byKey(it) }
        return stops.indexOfFirst { it.key == key }
    }

    @Test
    fun everySliderItemsDefaultIsOneOfItsStops() {
        var checked = 0
        for (local in catalogue.items) {
            val item = local
            if (!FrequencyChoice.offers(item)) continue
            checked++
            assertTrue("${item.id} default ${item.every} is not one of ${item.choices}", item.every in item.choices)
            assertEquals(item.id, item.choices.indexOf(item.every), stopIndex(item, null))
        }
        assertTrue(checked > 0)
    }

    @Test
    fun heartwormThumbIsOnEveryMonthItsDefaultAndMovesWithTheChoice() {
        val item = catalogue.item("pets-heartworm")!!
        assertEquals(listOf("month", "3months", "year"), item.choices)
        assertEquals("month", item.every)
        // Every month is the most often of three stops, so the first. The thumb is at the left because
        // that is the default, not because the value was lost.
        assertEquals(0, stopIndex(item, null))
        assertEquals(1, stopIndex(item, "3months"))
        assertEquals(2, stopIndex(item, "year"))
        // A choice that is not one of the stops falls back to the default's stop.
        assertEquals(0, stopIndex(item, "2weeks"))
    }
}
