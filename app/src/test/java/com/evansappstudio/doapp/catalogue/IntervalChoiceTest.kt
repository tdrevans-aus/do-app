package com.evansappstudio.doapp.catalogue

import com.evansappstudio.doapp.data.RepeatUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Spec 21: the Every control's interval, including one the job's catalogue choices do not list. */
class IntervalChoiceTest {
    private val catalogue by lazy { bundled() }

    @Test
    fun aRepeatingJobsDefaultIsRecommended() {
        var checked = 0
        for (item in catalogue.items) {
            if (item.oneOff) continue
            checked++
            assertTrue(item.id, IntervalChoice.isRecommended(item, null))
            assertEquals(item.id, item.interval, IntervalChoice.current(item, null))
            assertEquals(item.id, item.every, FrequencyChoice.current(item, null))
        }
        assertTrue(checked > 0)
    }

    @Test
    fun aCarriedIntervalOutsideTheChoicesIsKept() {
        val item = catalogue.item("pets-heartworm")!!
        assertEquals(listOf("month", "3months", "year"), item.choices)
        assertFalse("10:DAY" in item.choices)
        assertEquals(CatalogueInterval(10, RepeatUnit.DAY), IntervalChoice.current(item, "10:DAY"))
        assertFalse(IntervalChoice.isRecommended(item, "10:DAY"))
        assertEquals("10:DAY", FrequencyChoice.current(item, "10:DAY"))
        val applied = FrequencyChoice.apply(listOf(CatalogueFilter.localise(item)), mapOf(item.id to "10:DAY"))
        assertEquals(CatalogueInterval(10, RepeatUnit.DAY), applied.single().interval)
    }

    @Test
    fun storedFormUsesTheTableKeyWhenThereIsOne() {
        assertEquals("4months", IntervalChoice.stored(CatalogueInterval(4, RepeatUnit.MONTH)))
        assertEquals("3:WEEK", IntervalChoice.stored(CatalogueInterval(3, RepeatUnit.WEEK)))
        assertEquals("99:YEAR", IntervalChoice.stored(CatalogueInterval(99, RepeatUnit.YEAR)))
        assertEquals(CatalogueInterval(4, RepeatUnit.MONTH), IntervalChoice.parse("4months"))
        assertEquals(CatalogueInterval(3, RepeatUnit.WEEK), IntervalChoice.parse("3:WEEK"))
        assertEquals(CatalogueInterval(1, RepeatUnit.WEEK), IntervalChoice.parse("week"))
    }

    @Test
    fun everyOutside1To99AndUnknownUnitsDoNotRead() {
        assertNull(IntervalChoice.parse("0:DAY"))
        assertNull(IntervalChoice.parse("100:DAY"))
        assertNull(IntervalChoice.parse("1:HOUR"))
        assertNull(IntervalChoice.parse("1:MINUTE"))
        assertNull(IntervalChoice.parse("fortnightly"))
        assertNull(IntervalChoice.parse(null))
        assertEquals(CatalogueInterval(1, RepeatUnit.DAY), IntervalChoice.parse("1:DAY"))
        assertEquals(CatalogueInterval(99, RepeatUnit.YEAR), IntervalChoice.parse("99:YEAR"))
    }
}
