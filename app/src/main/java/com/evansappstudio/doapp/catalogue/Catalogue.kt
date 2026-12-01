package com.evansappstudio.doapp.catalogue

import com.evansappstudio.doapp.alarm.ReminderCategory
import com.evansappstudio.doapp.backup.JsonParseException
import com.evansappstudio.doapp.backup.JsonValue
import com.evansappstudio.doapp.backup.parseJson
import com.evansappstudio.doapp.data.RepeatFrom
import com.evansappstudio.doapp.data.RepeatUnit

// The pure Stuff You Should Do catalogue model and parser. No Android imports:
// this file is in CorePurityTest's list. The loader that reads the asset is
// CatalogueLoader.kt on the Android side.

/** Do's alert names. Stored as today's names until Spec 14 renames them in code. */
enum class CatalogueAlert(val stored: String) {
    NORMAL("STANDARD"),
    LOUD("CRITICAL"),
    ALARM("PROMINENT"),
    ;

    companion object {
        fun fromName(raw: String?): CatalogueAlert? = entries.firstOrNull { it.name == raw }
    }
}

data class CatalogueInterval(val every: Int, val unit: RepeatUnit)

/**
 * Spec 15: one place's overlay on a job, keyed by region code (a country such as "AU",
 * or a state such as "AU-NSW"). A null field keeps the shared value. [why] is added after
 * the shared why, never instead of it. [source] is an editorial note, never shown.
 * Titles have no overlay: a title is the same everywhere.
 */
data class LocalRule(
    val interval: CatalogueInterval? = null,
    val why: String? = null,
    val source: String? = null,
    /** A schema-1 state rule: its why was the whole why there, so it replaces the shared one. */
    val replacesWhy: Boolean = false,
)

/** Spec 15: the topic a job belongs to. The app shows one line per topic. */
data class CatalogueTopic(val id: String, val name: String)

data class CatalogueItem(
    val id: String,
    val version: Int,
    /** The primary life area: stored on the reminder, and orders the item in lists. */
    val category: String,
    val title: String,
    val why: String,
    val interval: CatalogueInterval,
    val repeatFrom: RepeatFrom,
    /** 1 to 12, or null. */
    val suggestedMonth: Int?,
    /** Minutes after midnight, local time. */
    val suggestedMinute: Int,
    val alert: CatalogueAlert,
    /** "*", a country ("AU") or a state ("AU-WA"). */
    val regions: List<String>,
    /** Rules differ by place: shows the "Rules vary by place" tag. (Spec 11's `stateVaries`.) */
    val rulesVary: Boolean = false,
    /** Spec 15: overlays by region code. The most specific one wins, field by field. */
    val localRules: Map<String, LocalRule> = emptyMap(),
    /** Region codes (countries or states) where the job does not apply. */
    val hiddenIn: List<String> = emptyList(),
    val needsDate: Boolean = false,
    /** 0 to 100. */
    val priority: Int = 50,
    val related: List<String> = emptyList(),
    val keywords: List<String> = emptyList(),
    val health: Boolean = false,
    /** Every life area it shows under, [category] first. One item, one id, however many areas. */
    val areas: List<String> = listOf(category),
    /** False for low-confidence items: shown and tickable by hand, never pre-ticked. */
    val preTick: Boolean = true,
    /** Spec 15: the job's topic. A job with none is a topic of its own. */
    val topic: CatalogueTopic = CatalogueTopic(id, title),
    /** Spec 16: the item's stable number, shared with the website's list codes. Null in older files. */
    val ordinal: Int? = null,
)

data class Catalogue(
    val schema: Int,
    val catalogueVersion: Int,
    val items: List<CatalogueItem>,
    /** Spec 16: ordinals of items that were removed or merged; a list code naming one is ignored quietly. */
    val retiredOrdinals: Set<Int> = emptySet(),
) {
    private val byId: Map<String, CatalogueItem> = items.associateBy { it.id }
    private val byOrdinal: Map<Int, CatalogueItem> = items.mapNotNull { item -> item.ordinal?.let { it to item } }.toMap()

    fun item(id: String?): CatalogueItem? = if (id == null) null else byId[id]

    /** Spec 16: the item with stable number [ordinal] (docs/web/LIST-FORMAT.md section 1). */
    fun byOrdinal(ordinal: Int): CatalogueItem? = byOrdinal[ordinal]

    companion object {
        val EMPTY = Catalogue(schema = 0, catalogueVersion = 0, items = emptyList())
    }
}

/** What the parser kept and what it skipped, with a short reason per skipped item. */
data class CatalogueParse(
    val catalogue: Catalogue,
    val skipped: List<String>,
)

object CatalogueParser {
    /** Spec 15 is schema 2. Schema 1 (Spec 11) still reads: its `stateRules` are read as `localRules`. */
    const val SUPPORTED_SCHEMA = 2
    val READABLE_SCHEMAS: IntRange = 1..SUPPORTED_SCHEMA

    /**
     * A malformed item is skipped (its reason is in [CatalogueParse.skipped]) and the
     * rest load. A file that is not JSON, or has no items array, gives an empty catalogue.
     * A repeated id keeps the first. A `related` id that names no item is dropped.
     */
    fun parse(text: String): CatalogueParse {
        val root = try {
            parseJson(text, allowFractions = true) as? JsonValue.Obj
        } catch (error: JsonParseException) {
            null
        } ?: return CatalogueParse(Catalogue.EMPTY, listOf("file: not a JSON object"))
        val schema = intOf(root.fields["schema"]) ?: 0
        if (schema !in READABLE_SCHEMAS) {
            return CatalogueParse(Catalogue.EMPTY, listOf("file: unsupported schema $schema"))
        }
        val version = intOf(root.fields["catalogueVersion"]) ?: 0
        val array = root.fields["items"] as? JsonValue.Arr
            ?: return CatalogueParse(Catalogue(schema, version, emptyList()), listOf("file: no items"))
        val skipped = ArrayList<String>()
        val kept = LinkedHashMap<String, CatalogueItem>()
        array.items.forEachIndexed { index, value ->
            val result = item(value, schema)
            when {
                result.isFailure -> skipped += "item $index: ${result.exceptionOrNull()?.message}"
                kept.containsKey(result.getOrThrow().id) -> skipped += "item $index: duplicate id ${result.getOrThrow().id}"
                result.getOrThrow().ordinal != null && kept.values.any { it.ordinal == result.getOrThrow().ordinal } ->
                    skipped += "item $index: duplicate ordinal ${result.getOrThrow().ordinal}"
                else -> kept[result.getOrThrow().id] = result.getOrThrow()
            }
        }
        // One name per topic: the first item's.
        val topicNames = LinkedHashMap<String, String>()
        kept.values.forEach { topicNames.putIfAbsent(it.topic.id, it.topic.name) }
        val items = kept.values.map { item ->
            val related = item.related.filter { it in kept && it != item.id }
            if (related.size != item.related.size) {
                skipped += "item ${item.id}: dropped unknown related ${item.related - related.toSet()}"
            }
            item.copy(related = related, topic = CatalogueTopic(item.topic.id, topicNames.getValue(item.topic.id)))
        }
        val retired = (root.fields["retiredOrdinals"] as? JsonValue.Arr)?.items.orEmpty()
            .mapNotNull { intOf(it)?.takeIf { n -> n >= 0 } }.toSet()
        return CatalogueParse(Catalogue(schema, version, items, retired), skipped)
    }

    private fun item(value: JsonValue, schema: Int): Result<CatalogueItem> = runCatching {
        val obj = value as? JsonValue.Obj ?: bad("not an object")
        val f = obj.fields
        val id = str(f["id"]) ?: bad("no id")
        require(ID.matches(id)) { "bad id $id" }
        val category = ReminderCategory.normalize(str(f["category"])) ?: bad("bad category")
        val title = str(f["title"])?.trim()?.takeIf { it.isNotEmpty() } ?: bad("no title")
        val why = str(f["why"])?.trim().orEmpty()
        val interval = interval(f["interval"]) ?: bad("bad interval")
        val from = RepeatFrom.fromName(str(f["repeatFrom"])) ?: bad("bad repeatFrom")
        val month = when (val raw = f["suggestedMonth"]) {
            null, JsonValue.Null -> null
            else -> intOf(raw)?.takeIf { it in 1..12 } ?: bad("bad suggestedMonth")
        }
        val minute = minuteOf(str(f["suggestedTime"])) ?: bad("bad suggestedTime")
        val alert = when (val raw = f["alertLevel"]) {
            null, JsonValue.Null -> CatalogueAlert.NORMAL
            else -> CatalogueAlert.fromName(str(raw)) ?: bad("bad alertLevel")
        }
        val regions = strings(f["regions"]) ?: bad("bad regions")
        require(regions.isNotEmpty()) { "no regions" }
        val rules = when (val raw = f["localRules"] ?: f["stateRules"]) {
            null, JsonValue.Null -> emptyMap()
            is JsonValue.Obj -> raw.fields.mapValues { (code, rule) -> localRule(code, rule, replacesWhy = schema < 2) }
            else -> bad("bad localRules")
        }
        val hiddenIn = strings(f["hiddenIn"]).orEmpty()
        hiddenIn.forEach { require(REGION.matches(it)) { "bad hiddenIn $it" } }
        val priority = when (val raw = f["priority"]) {
            null, JsonValue.Null -> 50
            else -> intOf(raw)?.takeIf { it in 0..100 } ?: bad("bad priority")
        }
        CatalogueItem(
            id = id,
            version = intOf(f["version"])?.takeIf { it >= 1 } ?: bad("bad version"),
            category = category,
            title = title,
            why = why,
            interval = interval,
            repeatFrom = from,
            suggestedMonth = month,
            suggestedMinute = minute,
            alert = alert,
            regions = regions,
            rulesVary = bool(f["rulesVary"] ?: f["stateVaries"]),
            localRules = rules,
            hiddenIn = hiddenIn,
            needsDate = bool(f["needsDate"]),
            priority = priority,
            related = strings(f["related"]).orEmpty(),
            keywords = strings(f["keywords"]).orEmpty().map { it.trim().lowercase() }.filter { it.isNotEmpty() },
            health = bool(f["health"]),
            areas = areas(f["areas"], category),
            preTick = (f["preTick"] as? JsonValue.Bool)?.value ?: true,
            topic = topic(f["topic"]) ?: CatalogueTopic(id, title),
            ordinal = when (val raw = f["ordinal"]) {
                null, JsonValue.Null -> null
                else -> intOf(raw)?.takeIf { it >= 0 } ?: bad("bad ordinal")
            },
        )
    }

    /** `{ "id": "smoke-alarms", "name": "Smoke alarms" }`, or null when absent. */
    private fun topic(value: JsonValue?): CatalogueTopic? {
        if (value == null || value == JsonValue.Null) return null
        val obj = value as? JsonValue.Obj ?: bad("bad topic")
        val id = str(obj.fields["id"])?.trim() ?: bad("no topic id")
        require(ID.matches(id)) { "bad topic id $id" }
        val name = str(obj.fields["name"])?.trim()?.takeIf { it.isNotEmpty() } ?: bad("no topic name")
        return CatalogueTopic(id, name)
    }

    /** [category] first, then the other known areas listed; unknown ones are dropped. */
    private fun areas(value: JsonValue?, category: String): List<String> {
        val listed = when (value) {
            null, JsonValue.Null -> emptyList()
            else -> strings(value) ?: bad("bad areas")
        }
        val known = listed.map { ReminderCategory.normalize(it) ?: bad("bad area $it") }
        return (listOf(category) + known).distinct()
    }

    private fun localRule(code: String, value: JsonValue, replacesWhy: Boolean): LocalRule {
        require(REGION.matches(code)) { "bad localRules key $code" }
        val obj = value as? JsonValue.Obj ?: bad("bad localRules for $code")
        val interval = obj.fields["interval"]?.let { interval(it) ?: bad("bad interval for $code") }
        return LocalRule(
            interval = interval,
            why = str(obj.fields["why"])?.trim()?.takeIf { it.isNotEmpty() },
            source = str(obj.fields["source"])?.trim()?.takeIf { it.isNotEmpty() },
            replacesWhy = replacesWhy,
        )
    }

    private fun interval(value: JsonValue?): CatalogueInterval? {
        val obj = value as? JsonValue.Obj ?: return null
        val every = intOf(obj.fields["every"])?.takeIf { it in 1..99 } ?: return null
        val unit = when (str(obj.fields["unit"])) {
            "DAY" -> RepeatUnit.DAY
            "WEEK" -> RepeatUnit.WEEK
            "MONTH" -> RepeatUnit.MONTH
            "YEAR" -> RepeatUnit.YEAR
            else -> return null
        }
        return CatalogueInterval(every, unit)
    }

    /** "HH:MM", 24 hour. */
    fun minuteOf(raw: String?): Int? {
        val match = TIME.matchEntire(raw?.trim() ?: return null) ?: return null
        val hour = match.groupValues[1].toInt()
        val minute = match.groupValues[2].toInt()
        if (hour !in 0..23 || minute !in 0..59) return null
        return hour * 60 + minute
    }

    private fun str(value: JsonValue?): String? = (value as? JsonValue.Str)?.value

    private fun intOf(value: JsonValue?): Int? = (value as? JsonValue.Num)?.value?.takeIf {
        it in Int.MIN_VALUE..Int.MAX_VALUE
    }?.toInt()

    private fun bool(value: JsonValue?): Boolean = (value as? JsonValue.Bool)?.value ?: false

    private fun strings(value: JsonValue?): List<String>? = when (value) {
        null, JsonValue.Null -> null
        is JsonValue.Arr -> value.items.map { str(it) ?: return null }
        else -> null
    }

    private fun bad(reason: String): Nothing = throw IllegalArgumentException(reason)

    private val ID = Regex("[a-z0-9]+(-[a-z0-9]+)*")
    /** A country ("AU") or a state ("AU-NSW"). */
    val REGION = Regex("[A-Z]{2}(-[A-Z]{2,3})?")
    private val TIME = Regex("(\\d{1,2}):(\\d{2})")
}
