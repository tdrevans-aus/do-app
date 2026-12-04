package com.evansappstudio.doapp.catalogue

// Pure: no Android imports (CorePurityTest). Spec 17: no region. Do never asks or works out
// where someone lives, so there is no region setting, no time-zone lookup and no hiding by
// place. Older catalogue files (schemas 1 and 2) still parse, but their local rules, region
// availability and hiding are never applied: every item shows with its shared words.

/**
 * An item as the screens use it: its shared words and its default interval. A screen that
 * offers a frequency choice (Spec 17) copies it with the chosen [interval].
 */
data class LocalItem(
    val item: CatalogueItem,
    val title: String,
    val why: String,
    val interval: CatalogueInterval,
) {
    val id: String get() = item.id
    val topic: CatalogueTopic get() = item.topic

    /** Spec 17: this item repeating at frequency [key], or as it is when the key is unknown. */
    fun withFrequency(key: String?): LocalItem {
        val frequency = Frequencies.byKey(key) ?: return this
        return copy(interval = frequency.interval)
    }
}

object CatalogueFilter {
    /** The item with its shared words and default interval. */
    fun localise(item: CatalogueItem): LocalItem = LocalItem(
        item = item,
        title = item.title,
        why = item.why,
        interval = item.interval,
    )

    /** Every item, in file order. Spec 17: nothing is hidden by place. */
    fun all(catalogue: Catalogue): List<LocalItem> = catalogue.items.map { localise(it) }
}
