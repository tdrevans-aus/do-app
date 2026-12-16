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
     * LIST-FORMAT section 5, version 2: the key to use for [item] when a list code carried
     * [index] for it (null when it carried none). An index this build does not know, or a key
     * that is not among the item's choices, falls back to the item's default, quietly. Null
     * only for an item with no default (an older catalogue file). Version 3 does not use this:
     * it carries the interval itself, and [ListImports] keeps that interval as it is.
     */
    fun choiceFor(item: CatalogueItem, index: Int?): String? {
        val key = byIndex(index)?.key
        return if (key != null && key in item.choices) key else item.every
    }
}

/**
 * Spec 21: any interval, "every N days, weeks, months or years", with N from 1 to 99.
 * A screen stores one as a frequency key when the table has that interval, and as
 * "N:UNIT" (for example "10:DAY") when it does not. Pure, so the JVM tests reach it.
 */
object IntervalChoice {
    const val MIN_EVERY = 1
    const val MAX_EVERY = 99

    /** The units the control offers, in menu order. */
    val UNITS: List<RepeatUnit> = listOf(RepeatUnit.DAY, RepeatUnit.WEEK, RepeatUnit.MONTH, RepeatUnit.YEAR)

    /** How a screen stores [interval]: the table's key, or "N:UNIT" when the table has no such row. */
    fun stored(interval: CatalogueInterval): String =
        Frequencies.keyFor(interval) ?: "${interval.every}:${interval.unit.name}"

    /**
     * The interval in [raw]: a frequency key, or "N:UNIT" with N from 1 to 99 and a unit the
     * control offers. Null for anything else, including a key this build does not know.
     */
    fun parse(raw: String?): CatalogueInterval? {
        if (raw.isNullOrEmpty()) return null
        Frequencies.byKey(raw)?.let { return it.interval }
        val cut = raw.indexOf(':')
        if (cut <= 0 || cut != raw.lastIndexOf(':')) return null
        val every = raw.substring(0, cut).toIntOrNull() ?: return null
        val unit = RepeatUnit.fromName(raw.substring(cut + 1)) ?: return null
        if (every !in MIN_EVERY..MAX_EVERY || unit !in UNITS) return null
        return CatalogueInterval(every, unit)
    }

    /** The interval in force: [chosen] when it reads, otherwise [item]'s catalogue interval. */
    fun current(item: CatalogueItem, chosen: String?): CatalogueInterval = parse(chosen) ?: item.interval

    /** True when [chosen] is the catalogue default (nothing picked, or the same interval). */
    fun isRecommended(item: CatalogueItem, chosen: String?): Boolean = current(item, chosen) == item.interval

    /** True when [picked] comes around less often than [default], by a rough day count. */
    fun repeatsLessOften(picked: CatalogueInterval, default: CatalogueInterval): Boolean =
        spanDays(picked) > spanDays(default)

    private fun spanDays(interval: CatalogueInterval): Long = when (interval.unit) {
        RepeatUnit.DAY -> interval.every.toLong()
        RepeatUnit.WEEK -> interval.every * 7L
        RepeatUnit.MONTH -> interval.every * 30L
        RepeatUnit.YEAR -> interval.every * 365L
        else -> Long.MAX_VALUE
    }
}

/**
 * Spec 17 section B2, and Spec 21: how often on the picks, import and first run screens.
 * Pure, so the JVM tests reach it. The screens keep each choice as a string [IntervalChoice]
 * can read. Any interval it can read is used, including one that is not among the job's
 * catalogue choices. A string it cannot read keeps the default.
 */
object FrequencyChoice {
    /**
     * The stored form in force for [item]: [chosen] when it is an interval, else the default key.
     * A raw interval the table does not know comes back as "N:UNIT".
     */
    fun current(item: CatalogueItem, chosen: String?): String? {
        val interval = IntervalChoice.parse(chosen) ?: return item.every
        return Frequencies.keyFor(interval) ?: IntervalChoice.stored(interval)
    }

    /**
     * True when [key] repeats less often than [item]'s default. Two table rows compare by their
     * index (the table runs most often first). Any other interval compares by a rough day count.
     */
    fun lessOften(item: CatalogueItem, key: String?): Boolean {
        val picked = Frequencies.byKey(key)
        val default = Frequencies.byKey(item.every)
        if (picked != null && default != null) return picked.index > default.index
        val interval = IntervalChoice.parse(key) ?: return false
        return IntervalChoice.repeatsLessOften(interval, default?.interval ?: item.interval)
    }

    /** The item's recommendNote, shown only when a less-often choice than the default is picked. */
    fun note(item: CatalogueItem, chosen: String?): String? =
        item.recommendNote?.takeIf { lessOften(item, current(item, chosen)) }

    /** True when the old chip had more than one catalogue choice (an older file may have none). */
    fun offers(item: CatalogueItem): Boolean = item.every != null && item.choices.size > 1

    /** [items] each at its chosen interval; an item whose choice does not read keeps its default. */
    fun apply(items: List<LocalItem>, chosen: Map<String, String>): List<LocalItem> = items.map { local ->
        val interval = IntervalChoice.parse(chosen[local.id]) ?: return@map local
        if (interval == local.item.interval) local else local.copy(interval = interval)
    }
}
