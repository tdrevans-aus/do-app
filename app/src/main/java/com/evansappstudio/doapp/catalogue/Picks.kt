package com.evansappstudio.doapp.catalogue

import com.evansappstudio.doapp.alarm.ReminderCategory
import com.evansappstudio.doapp.data.MonthOn
import com.evansappstudio.doapp.data.RepeatFrom
import com.evansappstudio.doapp.data.RepeatRule
import com.evansappstudio.doapp.data.RepeatUnit
import com.evansappstudio.doapp.data.WeekDay
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

// Pure first-run picks logic: topics, grouping, pre-tick and first-due spreading. No
// Android imports (CorePurityTest).

/**
 * Spec 15: one line on screen for one topic: its [lead] job and the [others] it expands
 * to. A single-job topic has no others.
 */
data class TopicLine(
    val topicId: String,
    val name: String,
    val lead: LocalItem,
    val others: List<LocalItem>,
) {
    val items: List<LocalItem> get() = listOf(lead) + others
}

object Topics {
    /**
     * [items] as one line per topic. A topic's lead is the first of its jobs in
     * [Picks.displayOrder] (jobs that can be pre-ticked first, then highest priority), and
     * the others follow in that order. Lines are ordered by their lead, highest priority
     * first, file order breaking ties. Each job is in one line, once.
     */
    fun lines(items: List<LocalItem>): List<TopicLine> {
        val byTopic = LinkedHashMap<String, MutableList<LocalItem>>()
        items.distinctBy { it.id }.forEach { byTopic.getOrPut(it.topic.id) { ArrayList() } += it }
        val lines = byTopic.map { (topicId, members) ->
            val order = Picks.displayOrder(members)
            TopicLine(topicId, order.first().topic.name, order.first(), order.drop(1))
        }
        val byLead = lines.associateBy { it.lead.id }
        return Picks.ordered(lines.map { it.lead }).map { byLead.getValue(it.id) }
    }

    /** The other jobs in [item]'s topic among [items], in the topic's order, [item] left out. */
    fun mates(item: LocalItem, items: List<LocalItem>): List<LocalItem> =
        Picks.displayOrder(items.filter { it.topic.id == item.topic.id && it.id != item.id }.distinctBy { it.id })
}

object Picks {
    /** At most this many topic lines per area show before "Show more". */
    const val SHOWN_PER_AREA = 4

    /** Pre-ticking never goes past this, even for an Unlimited user, so first run stays short. */
    const val PRE_TICK_CAP = 5

    /** Highest priority first, file order breaking ties. */
    fun ordered(items: List<LocalItem>): List<LocalItem> =
        items.withIndex().sortedWith(compareByDescending<IndexedValue<LocalItem>> { it.value.item.priority }.thenBy { it.index })
            .map { it.value }

    /**
     * Within one area, the order step 4 shows: items that can be pre-ticked first
     * (highest priority first), then `needsDate` items, so a renewal waiting for its
     * date never pushes a ticked item behind "Show more".
     */
    fun displayOrder(items: List<LocalItem>): List<LocalItem> {
        val ordered = ordered(items)
        return ordered.filter { !it.item.needsDate } + ordered.filter { it.item.needsDate }
    }

    /**
     * The one area an item is listed under: the first of its areas, in [areaOrder], that
     * is among [areas] (all eight when empty). Null when none is. An item in two areas
     * (the smoke alarm test, home and renting) is therefore listed, and ticked, once.
     */
    fun displayArea(item: CatalogueItem, areas: Set<String>, areaOrder: List<String>): String? {
        val wanted = if (areas.isEmpty()) areaOrder.toSet() else areas
        return areaOrder.firstOrNull { it in wanted && it in item.areas }
    }

    /**
     * Spec 15: topic lines for [areas] (all eight when empty), grouped by area in
     * [areaOrder] order, items already [added] left out. A topic is listed under one area
     * only, its lead's ([displayArea]), so step 4 never shows two lines for one topic.
     * Within an area, lines whose lead can be pre-ticked come first (highest priority
     * first), then lines led by a `needsDate` job.
     */
    fun topicGroups(
        items: List<LocalItem>,
        areas: Set<String>,
        added: Set<String>,
        areaOrder: List<String>,
    ): List<Pair<String, List<TopicLine>>> {
        val wanted = if (areas.isEmpty()) areaOrder.toSet() else areas
        val listed = items.distinctBy { it.id }
            .filter { it.id !in added && displayArea(it.item, areas, areaOrder) != null }
        val lines = Topics.lines(listed)
        return areaOrder.filter { it in wanted }.mapNotNull { area ->
            val inArea = lines.filter { displayArea(it.lead.item, areas, areaOrder) == area }
            if (inArea.isEmpty()) {
                null
            } else {
                val byLead = inArea.associateBy { it.lead.id }
                area to displayOrder(inArea.map { it.lead }).map { byLead.getValue(it.id) }
            }
        }
    }

    /**
     * The jobs of [topicGroups] per area: every line's lead in line order, then the other
     * jobs. So the first [SHOWN_PER_AREA] of an area are the leads shown before "Show more".
     */
    fun grouped(
        items: List<LocalItem>,
        areas: Set<String>,
        added: Set<String>,
        areaOrder: List<String>,
    ): List<Pair<String, List<LocalItem>>> =
        topicGroups(items, areas, added, areaOrder).map { (area, lines) ->
            area to lines.map { it.lead } + lines.flatMap { it.others }
        }

    /**
     * Free slots left: the cap minus active reminders (which includes the first
     * reminder), never below zero. Null cap means no cap.
     */
    fun freeSlots(activeCount: Int, cap: Int?): Int? {
        if (cap == null || cap <= 0) return null
        return (cap - activeCount).coerceAtLeast(0)
    }

    /**
     * Which items start ticked: the highest-priority ones across [items], never a
     * `needsDate` item, never a low-confidence item (`preTick` false), never more than
     * the free slots left, at most one per topic (its lead, Spec 15), and only among the
     * first [SHOWN_PER_AREA] topic lines of each area, so every ticked item is on screen
     * before "Show more". An [unlocked] user gets the top [PRE_TICK_CAP] whatever is
     * active, the same cap as a new free user.
     */
    fun preTicked(
        items: List<LocalItem>,
        activeCount: Int,
        unlocked: Boolean,
        cap: Int?,
        areas: Set<String> = emptySet(),
        areaOrder: List<String> = ReminderCategory.ALL,
    ): Set<String> {
        val limit = if (unlocked) {
            PRE_TICK_CAP
        } else {
            minOf(PRE_TICK_CAP, freeSlots(activeCount, cap) ?: PRE_TICK_CAP)
        }
        if (limit <= 0) return emptySet()
        val visible = topicGroups(items, areas, emptySet(), areaOrder)
            .flatMap { (_, lines) -> lines.take(SHOWN_PER_AREA).map { it.lead } }
            .filter { !it.item.needsDate && it.item.preTick }
        return ordered(visible).take(limit).map { it.id }.toSet()
    }

    /** The counter: free slots left after [ticked] more, or null when there is no cap. */
    fun freeLeft(activeCount: Int, ticked: Int, unlocked: Boolean, cap: Int?): Int? {
        if (unlocked) return null
        val slots = freeSlots(activeCount, cap) ?: return null
        return slots - ticked
    }

    /** True when adding [ticked] would pass the free cap for a free user (so the paywall opens first). */
    fun overCap(activeCount: Int, ticked: Int, unlocked: Boolean, cap: Int?): Boolean {
        if (unlocked || cap == null || cap <= 0) return false
        return activeCount + ticked > cap
    }
}

/** How one added item becomes a reminder's due and repeat. */
data class PlannedAdd(
    val item: LocalItem,
    val dueAt: Long,
    val rule: RepeatRule?,
)

object FirstDue {
    /**
     * First dues for a batch, in order, so they do not all land at once:
     * - `needsDate` items: the date the user picked, at the suggested time (an item with no
     *   picked date is left out).
     * - from-due-date items with a suggested month: tomorrow at the suggested time when
     *   added during that month (call for Gareth, after QA); otherwise the 1st of the next
     *   such month at the suggested time (next year when this year's has passed).
     * - every other item (from-completion, or from-due-date with no month): the i-th of them
     *   at its suggested time i days from tomorrow, i starting at 0.
     */
    fun plan(
        items: List<LocalItem>,
        now: Long,
        zone: ZoneId,
        pickedDates: Map<String, LocalDate> = emptyMap(),
    ): List<PlannedAdd> {
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        var spread = 0
        return items.mapNotNull { local ->
            val item = local.item
            val time = LocalTime.of(item.suggestedMinute / 60, item.suggestedMinute % 60)
            val date = when {
                item.needsDate -> pickedDates[item.id] ?: return@mapNotNull null
                item.repeatFrom == RepeatFrom.DUE_DATE && item.suggestedMonth == today.monthValue ->
                    today.plusDays(1)
                item.repeatFrom == RepeatFrom.DUE_DATE && item.suggestedMonth != null ->
                    nextMonthStart(item.suggestedMonth, time, now, zone)
                else -> today.plusDays(1L + spread++)
            }
            val dueAt = date.atTime(time).atZone(zone).toInstant().toEpochMilli()
            PlannedAdd(local, dueAt, rule(local, date))
        }
    }

    /** The 1st of [month] at [time], this year if that is still ahead of [now], else next year. */
    fun nextMonthStart(month: Int, time: LocalTime, now: Long, zone: ZoneId): LocalDate {
        val year = Instant.ofEpochMilli(now).atZone(zone).year
        val thisYear = LocalDate.of(year, month, 1)
        val at = LocalDateTime.of(thisYear, time).atZone(zone).toInstant().toEpochMilli()
        return if (at > now) thisYear else thisYear.plusYears(1)
    }

    /** The item's repeat (after state rules). Monthly from-due-date repeats keep the first due's day. */
    fun rule(local: LocalItem, firstDue: LocalDate): RepeatRule? {
        val interval = local.interval
        val from = local.item.repeatFrom
        val monthOn = if (interval.unit == RepeatUnit.MONTH && from == RepeatFrom.DUE_DATE) {
            MonthOn.DayOfMonth(firstDue.dayOfMonth)
        } else {
            null
        }
        val weekDays = if (interval.unit == RepeatUnit.WEEK && from == RepeatFrom.DUE_DATE) {
            listOf(WeekDay.fromDayOfWeek(firstDue.dayOfWeek))
        } else {
            emptyList()
        }
        return RepeatRule.of(interval.every, interval.unit, from, weekDays, monthOn)
    }
}
