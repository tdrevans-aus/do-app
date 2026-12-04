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

/** Spec 17: one example source link for a topic (US first). */
data class CatalogueSource(val label: String, val url: String)

/**
 * Spec 17 section A3: a topic's example sources and its "Advice varies by place; check your
 * local ..." line. Read from the schema 3 file's `topics` list.
 */
data class TopicSources(
    val id: String,
    val name: String,
    val sources: List<CatalogueSource>,
    val note: String,
)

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
    /** "*", a country ("AU") or a state ("AU-WA"). Spec 17: always "*" in schema 3 (no regions). */
    val regions: List<String> = listOf("*"),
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
    /**
     * Spec 17: the default frequency, a key from [Frequencies]; [interval] spells it out. Null
     * only in older files whose interval is not in the table.
     */
    val every: String? = Frequencies.keyFor(interval),
    /** Spec 17: 3 to 5 frequency keys, most often first, [every] among them. Empty in older files. */
    val choices: List<String> = listOfNotNull(every),
    /** Spec 17: one short line for safety jobs, shown when someone picks other than [every]. */
    val recommendNote: String? = null,
    /** True when a typical household would hire someone for the job. Default false. */
    val paidService: Boolean = false,
    /** Short lowercase label such as "pest control" when [paidService] is true, otherwise null. */
    val serviceType: String? = null,
    /**
     * Spec 11b: a one-off date job (schema 4). It never repeats, has no [every] or [choices],
     * and always [needsDate]. [interval] is a placeholder that nothing reads.
     */
    val oneOff: Boolean = false,
    /** Spec 11b: days before the picked date the reminder is due. 0 is on the date. */
    val remindDaysBefore: Int = 0,
)

data class Catalogue(
    val schema: Int,
    val catalogueVersion: Int,
    val items: List<CatalogueItem>,
    /** Spec 16: ordinals of items that were removed or merged; a list code naming one is ignored quietly. */
    val retiredOrdinals: Set<Int> = emptySet(),
    /** Spec 17: each topic's example sources, by topic id. Empty in older files. */
    val topicSources: Map<String, TopicSources> = emptyMap(),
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
    /**
     * Spec 11b is schema 4: schema 3 plus one-off date jobs (`oneOff`, `remindDaysBefore`).
     * Spec 17 is schema 3: `every`, `choices`, `recommendNote` and topic `sources`; no local
     * rules or regions. Schema 2 (Spec 15) and 1 (Spec 11) still read: schema 1's `stateRules`
     * are read as `localRules`.
     */
    const val SUPPORTED_SCHEMA = 4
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
        val sources = LinkedHashMap<String, TopicSources>()
        (root.fields["topics"] as? JsonValue.Arr)?.items.orEmpty().forEachIndexed { index, value ->
            val result = runCatching { topicSources(value) }
            when {
                result.isFailure -> skipped += "topic $index: ${result.exceptionOrNull()?.message}"
                else -> sources.putIfAbsent(result.getOrThrow().id, result.getOrThrow())
            }
        }
        return CatalogueParse(Catalogue(schema, version, items, retired, sources), skipped)
    }

    /** Spec 17: `{ "id", "name", "sources": [{ "label", "url" }], "sourcesNote" }`. */
    private fun topicSources(value: JsonValue): TopicSources {
        val obj = value as? JsonValue.Obj ?: bad("not an object")
        val id = str(obj.fields["id"])?.trim() ?: bad("no id")
        require(ID.matches(id)) { "bad topic id $id" }
        val name = str(obj.fields["name"])?.trim()?.takeIf { it.isNotEmpty() } ?: bad("no name")
        val links = (obj.fields["sources"] as? JsonValue.Arr)?.items.orEmpty().mapNotNull { link ->
            val fields = (link as? JsonValue.Obj)?.fields ?: return@mapNotNull null
            val label = str(fields["label"])?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            val url = str(fields["url"])?.trim()?.takeIf { it.startsWith("https://") } ?: return@mapNotNull null
            CatalogueSource(label, url)
        }
        return TopicSources(id, name, links, str(obj.fields["sourcesNote"])?.trim().orEmpty())
    }

    private fun item(value: JsonValue, schema: Int): Result<CatalogueItem> = runCatching {
        val obj = value as? JsonValue.Obj ?: bad("not an object")
        val f = obj.fields
        val id = str(f["id"]) ?: bad("no id")
        require(ID.matches(id)) { "bad id $id" }
        val category = ReminderCategory.normalize(str(f["category"])) ?: bad("bad category")
        val title = str(f["title"])?.trim()?.takeIf { it.isNotEmpty() } ?: bad("no title")
        val why = str(f["why"])?.trim().orEmpty()
        // Spec 17: schema 3 names the default frequency (`every`) and its `choices`; `interval`
        // spells `every` out and must agree. Older schemas have only `interval`.
        // Spec 11b: a schema 4 one-off has a date, no repeat and no frequency fields.
        val oneOff = schema >= 4 && bool(f["oneOff"])
        val remindDaysBefore = when (val raw = f["remindDaysBefore"]) {
            null, JsonValue.Null -> 0
            else -> intOf(raw)?.takeIf { it in 0..MAX_DAYS_BEFORE } ?: bad("bad remindDaysBefore")
        }
        if (oneOff) {
            require(bool(f["needsDate"])) { "a one-off needs a date" }
            listOf("every", "choices", "interval").forEach { key ->
                require(f[key] == null || f[key] == JsonValue.Null) { "a one-off has no $key" }
            }
        }
        val every = when (val raw = f["every"]) {
            null, JsonValue.Null -> null
            else -> Frequencies.byKey(str(raw))?.key ?: bad("bad every")
        }
        if (schema >= 3 && every == null && !oneOff) bad("no every")
        val interval = when {
            oneOff -> ONE_OFF_PLACEHOLDER
            every != null -> Frequencies.byKey(every)!!.interval.also { fromKey ->
                f["interval"]?.let { require(interval(it) == fromKey) { "interval does not match every" } }
            }
            else -> interval(f["interval"]) ?: bad("bad interval")
        }
        val choices = when (val raw = f["choices"]) {
            null, JsonValue.Null -> if (oneOff) emptyList() else if (schema >= 3) bad("no choices") else listOfNotNull(Frequencies.keyFor(interval))
            else -> (strings(raw) ?: bad("bad choices")).map { Frequencies.byKey(it)?.key ?: bad("bad choice $it") }.distinct()
        }
        if (every != null) require(every in choices) { "every is not among choices" }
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
        // Spec 17: schema 3 has no regions; every item shows everywhere.
        val regions = if (schema >= 3) listOf("*") else strings(f["regions"]) ?: bad("bad regions")
        require(regions.isNotEmpty()) { "no regions" }
        // Spec 17: schema 3 has no local rules or hiding by place; they are ignored if present.
        val rules = when (val raw = if (schema >= 3) null else f["localRules"] ?: f["stateRules"]) {
            null, JsonValue.Null -> emptyMap()
            is JsonValue.Obj -> raw.fields.mapValues { (code, rule) -> localRule(code, rule, replacesWhy = schema < 2) }
            else -> bad("bad localRules")
        }
        val hiddenIn = if (schema >= 3) emptyList() else strings(f["hiddenIn"]).orEmpty()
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
            rulesVary = schema < 3 && bool(f["rulesVary"] ?: f["stateVaries"]),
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
            every = if (oneOff) null else every ?: Frequencies.keyFor(interval),
            choices = choices,
            recommendNote = str(f["recommendNote"])?.trim()?.takeIf { it.isNotEmpty() },
            paidService = bool(f["paidService"]),
            serviceType = if (bool(f["paidService"])) str(f["serviceType"])?.trim()?.takeIf { it.isNotEmpty() } else null,
            oneOff = oneOff,
            remindDaysBefore = remindDaysBefore,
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

    /** Spec 11b: the most days before a picked date a one-off can be due. */
    const val MAX_DAYS_BEFORE = 365

    /** Never read: one-offs have no repeat. Keeps [CatalogueItem.interval] non-null. */
    private val ONE_OFF_PLACEHOLDER = CatalogueInterval(1, RepeatUnit.YEAR)

    private fun bad(reason: String): Nothing = throw IllegalArgumentException(reason)

    private val ID = Regex("[a-z0-9]+(-[a-z0-9]+)*")
    /** A country ("AU") or a state ("AU-NSW"). */
    val REGION = Regex("[A-Z]{2}(-[A-Z]{2,3})?")
    private val TIME = Regex("(\\d{1,2}):(\\d{2})")
}
