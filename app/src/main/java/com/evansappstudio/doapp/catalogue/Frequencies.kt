package com.evansappstudio.doapp.catalogue

import com.evansappstudio.doapp.data.RepeatUnit

// Spec 17 section C: the shared, append-only frequency table. The same table as
// docs/catalogue/frequencies.json (a unit test checks they match). Pure: no Android imports,
// on CorePurityTest's list.

/** One row: [index] is what a list code carries (7 bits); [key] is what the catalogue uses. */
data class Frequency(
    val index: Int,
    val key: String,
    val every: Int,
    val unit: RepeatUnit,
    /** US English, for example "Every 3 months". */
    val label: String,
) {
    val interval: CatalogueInterval get() = CatalogueInterval(every, unit)
}

object Frequencies {
    /** Append-only: never change or reuse an index or a key. */
    val ALL: List<Frequency> = listOf(
        Frequency(0, "week", 1, RepeatUnit.WEEK, "Every week"),
        Frequency(1, "2weeks", 2, RepeatUnit.WEEK, "Every 2 weeks"),
        Frequency(2, "month", 1, RepeatUnit.MONTH, "Every month"),
        Frequency(3, "2months", 2, RepeatUnit.MONTH, "Every 2 months"),
        Frequency(4, "3months", 3, RepeatUnit.MONTH, "Every 3 months"),
        Frequency(5, "4months", 4, RepeatUnit.MONTH, "Every 4 months"),
        Frequency(6, "6months", 6, RepeatUnit.MONTH, "Every 6 months"),
        Frequency(7, "year", 1, RepeatUnit.YEAR, "Every year"),
        Frequency(8, "2years", 2, RepeatUnit.YEAR, "Every 2 years"),
        Frequency(9, "3years", 3, RepeatUnit.YEAR, "Every 3 years"),
        Frequency(10, "5years", 5, RepeatUnit.YEAR, "Every 5 years"),
        Frequency(11, "10years", 10, RepeatUnit.YEAR, "Every 10 years"),
    )

    private val byKey: Map<String, Frequency> = ALL.associateBy { it.key }

    /** The row for [key], or null for a key this build does not know. */
    fun byKey(key: String?): Frequency? = key?.let { byKey[it] }

    /** The row at [index], or null for an index this build does not know (a newer website). */
    fun byIndex(index: Int?): Frequency? = index?.let { ALL.getOrNull(it) }

    /** The key whose interval is exactly [interval], or null (older catalogue files). */
    fun keyFor(interval: CatalogueInterval): String? = ALL.firstOrNull { it.interval == interval }?.key

    /**
     * LIST-FORMAT section 5: the key to use for [item] when a list code carried [index] for it
     * (null when it carried none). An index this build does not know, or a key that is not
     * among the item's choices, falls back to the item's default, quietly. Null only for an
     * item with no default (an older catalogue file).
     */
    fun choiceFor(item: CatalogueItem, index: Int?): String? {
        val key = byIndex(index)?.key
        return if (key != null && key in item.choices) key else item.every
    }
}
