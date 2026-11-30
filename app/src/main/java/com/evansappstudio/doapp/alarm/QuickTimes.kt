package com.evansappstudio.doapp.alarm

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import kotlin.math.abs

/**
 * One time shortcut (Spec 3's slot, Spec 14's wording).
 *
 * [amount] is minutes from midnight (0 to 1439) for [SnoozeKind.AT_TIME].
 * The unit is ignored for At Time. For [SnoozeKind.FROM_NOW], [amount] is a
 * non-zero signed count of [unit]. Days and weeks are calendar amounts, not
 * a flattened number of minutes.
 *
 * [anchor] is where the shortcut lands (Spec 14). [ShortcutAnchor.DRAFT] is Spec 3's
 * behaviour, and the value for anything stored before Spec 14.
 */
data class QuickTimeSlot(
    val kind: SnoozeKind,
    val amount: Int,
    val unit: QuickTimeUnit,
    val anchor: ShortcutAnchor = ShortcutAnchor.DRAFT,
) {
    fun isValid(): Boolean = when (kind) {
        SnoozeKind.AT_TIME -> amount in 0 until SnoozeOption.MINUTES_PER_DAY && anchor != ShortcutAnchor.NOW
        SnoozeKind.FROM_NOW -> amount != 0 &&
            (anchor == ShortcutAnchor.DRAFT || (anchor == ShortcutAnchor.NOW && amount > 0))
    }

    companion object {
        fun orNull(
            kind: SnoozeKind,
            amount: Int,
            unit: QuickTimeUnit,
            anchor: ShortcutAnchor = ShortcutAnchor.DRAFT,
        ): QuickTimeSlot? {
            val slot = QuickTimeSlot(kind, amount, unit, anchor)
            return if (slot.isValid()) slot else null
        }
    }
}

/**
 * Spec 14: where a time shortcut lands.
 *
 * - [DRAFT]: Spec 3. At Time sets the clock time on the draft's date (rolling forward
 *   past now); From Now adds to the draft due, with [PostponeMode] when it is overdue.
 * - [NOW]: From Now only. Always counts from now ("In an hour").
 * - [TODAY]: At Time today, or tomorrow once that time has passed ("Tonight 7 pm").
 * - [TOMORROW]: At Time tomorrow ("Tomorrow 9 am").
 * - a weekday: At Time on the next such day; today counts while the time is still
 *   ahead ("Saturday morning").
 * - [NEXT_WEEK]: At Time on the Monday of next week ("Next week").
 */
enum class ShortcutAnchor(val weekday: DayOfWeek? = null) {
    DRAFT,
    NOW,
    TODAY,
    TOMORROW,
    MONDAY(DayOfWeek.MONDAY),
    TUESDAY(DayOfWeek.TUESDAY),
    WEDNESDAY(DayOfWeek.WEDNESDAY),
    THURSDAY(DayOfWeek.THURSDAY),
    FRIDAY(DayOfWeek.FRIDAY),
    SATURDAY(DayOfWeek.SATURDAY),
    SUNDAY(DayOfWeek.SUNDAY),
    NEXT_WEEK,
    ;

    companion object {
        fun fromName(raw: String?): ShortcutAnchor? = entries.firstOrNull { it.name == raw }
    }
}

enum class QuickTimeUnit {
    MINUTE,
    HOUR,
    DAY,
    WEEK,
    ;

    companion object {
        fun fromName(raw: String?): QuickTimeUnit? = entries.firstOrNull { it.name == raw }
    }
}

/** Where an overdue adjustment counts from. Auto is the factory default. */
enum class PostponeMode {
    AUTO,
    FROM_DUE,
    FROM_NOW,
    ;

    companion object {
        fun fromName(raw: String?): PostponeMode? = entries.firstOrNull { it.name == raw }
    }
}

/** Long-press override for one adjustment tap. */
enum class QuickTimeBase {
    NOW,
    DUE,
    ;

    companion object {
        fun fromName(raw: String?): QuickTimeBase? = entries.firstOrNull { it.name == raw }
    }
}

/** Long-press override for one At Time tap. */
enum class QuickTimeDay {
    TODAY,
    TOMORROW,
    DUE,
    ;

    companion object {
        fun fromName(raw: String?): QuickTimeDay? = entries.firstOrNull { it.name == raw }
    }
}

data class QuickTimesSettings(
    val slots: List<QuickTimeSlot>,
    val postpone: PostponeMode,
)

/**
 * Time shortcuts on the add/edit draft. Nothing here writes a reminder.
 *
 * At Time sets that clock time on the draft's due date, then moves one local
 * day at a time until the instant is after now. From Now adds a signed amount
 * to the draft due. When the draft is overdue, [PostponeMode] chooses the
 * base. Minutes and hours are elapsed durations. Days and weeks keep the
 * local wall time. Gaps and overlaps use java.time's default resolver.
 *
 * A [QuickTimeBase] or [QuickTimeDay] replaces that choice for the tap being
 * applied and does not change the stored postpone mode.
 *
 * Spec 14: a slot with an [ShortcutAnchor] other than DRAFT lands relative to now
 * (see [ShortcutAnchor]); a long-press override still uses the Spec 3 rules.
 */
object QuickTimes {
    /** Stored slots: backups, settings and the debug hooks keep twelve. */
    const val SLOT_COUNT: Int = 12

    /** Spec 14: the shortcuts shown on Add and edited in Settings are the first [SHOWN_COUNT]. */
    const val SHOWN_COUNT: Int = 5
    val DEFAULT_POSTPONE: PostponeMode = PostponeMode.AUTO

    /**
     * Do's defaults: In an hour, Tonight 7 pm, Tomorrow 9 am, Saturday morning, Next week
     * (then Choose... on Add, which is not a slot). Slots 5 to 11 are stored but not shown.
     */
    val FACTORY: List<QuickTimeSlot> = listOf(
        QuickTimeSlot(SnoozeKind.FROM_NOW, 1, QuickTimeUnit.HOUR, ShortcutAnchor.NOW),
        at(19 * 60, ShortcutAnchor.TODAY),
        at(9 * 60, ShortcutAnchor.TOMORROW),
        at(9 * 60, ShortcutAnchor.SATURDAY),
        at(9 * 60, ShortcutAnchor.NEXT_WEEK),
        adjust(10, QuickTimeUnit.MINUTE),
        adjust(2, QuickTimeUnit.HOUR),
        adjust(2, QuickTimeUnit.DAY),
        adjust(1, QuickTimeUnit.WEEK),
        QuickTimeSlot(SnoozeKind.FROM_NOW, 30, QuickTimeUnit.MINUTE, ShortcutAnchor.NOW),
        at(18 * 60, ShortcutAnchor.TOMORROW),
        at(9 * 60, ShortcutAnchor.MONDAY),
    )

    /**
     * Spec 3's factory set (values only, DRAFT anchors), as every backup and settings file written
     * before Spec 14 holds it, and as the Spec 4 runner restored it. Never shown: [upgrade] swaps it.
     */
    val SPEC3_FACTORY: List<QuickTimeSlot> = listOf(
        at(570), at(720), at(1110), at(1320),
        adjust(10, QuickTimeUnit.MINUTE), adjust(1, QuickTimeUnit.HOUR), adjust(3, QuickTimeUnit.HOUR), adjust(1, QuickTimeUnit.DAY),
        adjust(-10, QuickTimeUnit.MINUTE), adjust(-1, QuickTimeUnit.HOUR), adjust(-3, QuickTimeUnit.HOUR), adjust(-1, QuickTimeUnit.DAY),
    )

    /**
     * Spec 14 QA B1: a whole set still equal to Spec 3's factory set was never customised, so it
     * becomes Do's factory shortcuts. Any customised set stays exactly as the user set it.
     */
    fun upgrade(slots: List<QuickTimeSlot>): List<QuickTimeSlot> = if (slots == SPEC3_FACTORY) FACTORY else slots

    fun apply(
        slot: QuickTimeSlot,
        draftDueAt: Long,
        now: Long,
        zone: ZoneId,
        postpone: PostponeMode,
        base: QuickTimeBase? = null,
        day: QuickTimeDay? = null,
    ): Long {
        if (slot.anchor != ShortcutAnchor.DRAFT && base == null && day == null) {
            return when (slot.kind) {
                SnoozeKind.FROM_NOW -> add(now, slot.amount, slot.unit, zone)
                SnoozeKind.AT_TIME -> anchored(slot.amount, slot.anchor, now, zone)
            }
        }
        return when (slot.kind) {
            SnoozeKind.AT_TIME -> atTime(slot.amount, draftDueAt, now, zone, day)
            SnoozeKind.FROM_NOW -> {
                val baseInstant = adjustmentBase(slot, draftDueAt, now, zone, postpone, base)
                add(baseInstant, slot.amount, slot.unit, zone)
            }
        }
    }

    /**
     * Applies the same tap [count] times. Each tap sees the draft produced by
     * the previous tap and the same [now], so a second +10 min adds another
     * 10 minutes and an overdue Auto tap can change base between taps.
     */
    fun applyRepeated(
        slot: QuickTimeSlot,
        draftDueAt: Long,
        now: Long,
        zone: ZoneId,
        postpone: PostponeMode,
        count: Int,
        base: QuickTimeBase? = null,
        day: QuickTimeDay? = null,
    ): Long {
        require(count >= 1) { "count must be at least 1" }
        var due = draftDueAt
        repeat(count) {
            due = apply(slot, due, now, zone, postpone, base, day)
        }
        return due
    }

    /**
     * The shortcut's words. [now] and [zone] matter only for [ShortcutAnchor.TODAY]:
     * "Tonight 7 pm" reads "Tomorrow 7 pm" once 7 pm has passed, because that is where it lands.
     */
    fun label(
        slot: QuickTimeSlot,
        is24Hour: Boolean,
        locale: Locale,
        now: Long = System.currentTimeMillis(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): String = when (slot.kind) {
        SnoozeKind.AT_TIME -> when (slot.anchor) {
            ShortcutAnchor.DRAFT, ShortcutAnchor.NOW -> atTimeLabel(slot.amount, is24Hour, locale)
            ShortcutAnchor.TODAY -> {
                val time = shortTime(slot.amount, is24Hour, locale)
                val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
                when {
                    resolve(today, clockTime(slot.amount), zone) <= now -> "Tomorrow $time"
                    slot.amount >= EVENING_FROM -> "Tonight $time"
                    else -> "Today $time"
                }
            }
            ShortcutAnchor.TOMORROW -> "Tomorrow ${shortTime(slot.amount, is24Hour, locale)}"
            ShortcutAnchor.NEXT_WEEK -> "Next week"
            else -> "${dayName(slot.anchor.weekday!!)} ${partOfDay(slot.amount)}"
        }
        SnoozeKind.FROM_NOW -> if (slot.anchor == ShortcutAnchor.NOW) {
            inLabel(slot.amount, slot.unit)
        } else {
            adjustmentLabel(slot.amount, slot.unit)
        }
    }

    /** Spec 14 debug line beside [dumpLine], so the Spec 3 line keeps its shape. */
    fun anchorLine(index: Int, slot: QuickTimeSlot): String =
        "DoAlarm qat-anchor slot=$index anchor=${slot.anchor.name}"

    fun bannerText(
        dueAt: Long,
        now: Long,
        zone: ZoneId,
        is24Hour: Boolean,
        locale: Locale,
    ): String = "${formatDateTime(dueAt, zone, is24Hour, locale)} (${relativePhrase(dueAt, now)})"

    fun formatDateTime(dueAt: Long, zone: ZoneId, is24Hour: Boolean, locale: Locale): String {
        val zoned = Instant.ofEpochMilli(dueAt).atZone(zone)
        val pattern = if (is24Hour) "EEE d MMM yyyy, HH:mm" else "EEE d MMM yyyy, h:mm a"
        return normalizeClock(DateTimeFormatter.ofPattern(pattern, locale).format(zoned), is24Hour)
    }

    /**
     * Short relative phrase for the date banner. Counts use whole minutes,
     * then whole hours, then whole days: 90 minutes is "in 1 hour".
     * Less than a minute ahead is "in 1 minute". Due or overdue by less than
     * a minute is "now".
     */
    fun relativePhrase(dueAt: Long, now: Long): String {
        val delta = dueAt - now
        val absMillis = if (delta < 0) -delta else delta
        if (absMillis < 60_000L) {
            return if (dueAt <= now) "now" else "in 1 minute"
        }
        val minutes = absMillis / 60_000L
        val hours = minutes / 60L
        val days = hours / 24L
        val past = dueAt < now
        return when {
            days >= 1L -> span(days, "day", "days", past)
            hours >= 1L -> span(hours, "hour", "hours", past)
            else -> span(minutes, "minute", "minutes", past)
        }
    }

    fun dumpLine(
        postpone: PostponeMode,
        index: Int,
        slot: QuickTimeSlot,
        is24Hour: Boolean,
        locale: Locale,
    ): String {
        val shown = label(slot, is24Hour, locale)
        return "DoAlarm qat-config postpone=${postpone.name} slot=$index " +
            "kind=${slot.kind.name} amount=${slot.amount} unit=${slot.unit.name} label=$shown"
    }

    private fun atTime(
        minutesFromMidnight: Int,
        draftDueAt: Long,
        now: Long,
        zone: ZoneId,
        day: QuickTimeDay?,
    ): Long {
        val time = clockTime(minutesFromMidnight)
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val dueDate = Instant.ofEpochMilli(draftDueAt).atZone(zone).toLocalDate()
        if (day != null) {
            val date = when (day) {
                QuickTimeDay.TODAY -> today
                QuickTimeDay.TOMORROW -> today.plusDays(1)
                QuickTimeDay.DUE -> dueDate
            }
            return resolve(date, time, zone)
        }
        var date = if (dueDate.isBefore(today)) today else dueDate
        repeat(4) {
            val candidate = resolve(date, time, zone)
            if (candidate > now) return candidate
            date = date.plusDays(1)
        }
        return resolve(date, time, zone)
    }

    private fun anchored(minutesFromMidnight: Int, anchor: ShortcutAnchor, now: Long, zone: ZoneId): Long {
        val time = clockTime(minutesFromMidnight)
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        return when (anchor) {
            ShortcutAnchor.TODAY -> {
                val tonight = resolve(today, time, zone)
                if (tonight > now) tonight else resolve(today.plusDays(1), time, zone)
            }
            ShortcutAnchor.TOMORROW -> resolve(today.plusDays(1), time, zone)
            ShortcutAnchor.NEXT_WEEK -> resolve(today.with(TemporalAdjusters.next(DayOfWeek.MONDAY)), time, zone)
            ShortcutAnchor.DRAFT, ShortcutAnchor.NOW -> resolve(today, time, zone)
            else -> {
                val date = today.with(TemporalAdjusters.nextOrSame(anchor.weekday!!))
                val candidate = resolve(date, time, zone)
                if (candidate > now) candidate else resolve(date.plusWeeks(1), time, zone)
            }
        }
    }

    private fun adjustmentBase(
        slot: QuickTimeSlot,
        draftDueAt: Long,
        now: Long,
        zone: ZoneId,
        postpone: PostponeMode,
        base: QuickTimeBase?,
    ): Long {
        if (base == QuickTimeBase.NOW) return now
        if (base == QuickTimeBase.DUE) return draftDueAt
        if (draftDueAt > now) return draftDueAt
        return when (postpone) {
            PostponeMode.FROM_DUE -> draftDueAt
            PostponeMode.FROM_NOW -> now
            PostponeMode.AUTO -> {
                val fromDue = add(draftDueAt, slot.amount, slot.unit, zone)
                if (fromDue > now) draftDueAt else now
            }
        }
    }

    private fun add(base: Long, amount: Int, unit: QuickTimeUnit, zone: ZoneId): Long {
        val zoned = Instant.ofEpochMilli(base).atZone(zone)
        val shifted = when (unit) {
            QuickTimeUnit.MINUTE -> zoned.plusMinutes(amount.toLong())
            QuickTimeUnit.HOUR -> zoned.plusHours(amount.toLong())
            QuickTimeUnit.DAY -> zoned.plusDays(amount.toLong())
            QuickTimeUnit.WEEK -> zoned.plusWeeks(amount.toLong())
        }
        return shifted.toInstant().toEpochMilli()
    }

    /** java.time default resolver: gap moves to the next valid local time, overlap uses the earlier offset. */
    private fun resolve(date: LocalDate, time: LocalTime, zone: ZoneId): Long {
        return ZonedDateTime.of(date, time, zone).toInstant().toEpochMilli()
    }

    private fun clockTime(minutesFromMidnight: Int): LocalTime {
        val minutes = minutesFromMidnight.coerceIn(0, SnoozeOption.MINUTES_PER_DAY - 1)
        return LocalTime.of(minutes / 60, minutes % 60)
    }

    private fun atTimeLabel(minutesFromMidnight: Int, is24Hour: Boolean, locale: Locale): String {
        val pattern = if (is24Hour) "HH:mm" else "h:mm a"
        val formatted = DateTimeFormatter.ofPattern(pattern, locale).format(clockTime(minutesFromMidnight))
        return normalizeClock(formatted, is24Hour)
    }

    private fun adjustmentLabel(amount: Int, unit: QuickTimeUnit): String {
        val count = abs(amount)
        val word = when (unit) {
            QuickTimeUnit.MINUTE -> "min"
            QuickTimeUnit.HOUR -> "hr"
            QuickTimeUnit.DAY -> if (count == 1) "day" else "days"
            QuickTimeUnit.WEEK -> if (count == 1) "week" else "weeks"
        }
        val sign = if (amount > 0) "+" else "-"
        return "$sign$count $word"
    }

    private fun inLabel(amount: Int, unit: QuickTimeUnit): String = when {
        amount == 1 && unit == QuickTimeUnit.HOUR -> "In an hour"
        amount == 1 && unit == QuickTimeUnit.DAY -> "In a day"
        amount == 1 && unit == QuickTimeUnit.WEEK -> "In a week"
        unit == QuickTimeUnit.MINUTE -> "In $amount min"
        unit == QuickTimeUnit.HOUR -> "In $amount hours"
        unit == QuickTimeUnit.DAY -> "In $amount days"
        else -> "In $amount weeks"
    }

    /** "7 pm", "9:30 am", or "19:00" on a 24-hour phone. */
    fun shortTime(minutesFromMidnight: Int, is24Hour: Boolean, locale: Locale): String {
        val time = clockTime(minutesFromMidnight)
        if (is24Hour) return atTimeLabel(minutesFromMidnight, true, locale)
        val pattern = if (time.minute == 0) "h a" else "h:mm a"
        return normalizeClock(DateTimeFormatter.ofPattern(pattern, locale).format(time), false)
    }

    private fun partOfDay(minutesFromMidnight: Int): String = when {
        minutesFromMidnight < 12 * 60 -> "morning"
        minutesFromMidnight < EVENING_FROM -> "afternoon"
        else -> "evening"
    }

    private fun dayName(day: DayOfWeek): String =
        day.name.lowercase(Locale.ROOT).replaceFirstChar { it.uppercase(Locale.ROOT) }

    private const val EVENING_FROM = 17 * 60

    private fun normalizeClock(formatted: String, is24Hour: Boolean): String {
        val spaced = formatted.replace('\u202f', ' ').replace('\u00a0', ' ')
        return if (is24Hour) spaced else spaced.replace("AM", "am").replace("PM", "pm")
    }

    private fun span(count: Long, singular: String, plural: String, past: Boolean): String {
        val unit = if (count == 1L) singular else plural
        return if (past) "$count $unit ago" else "in $count $unit"
    }

    private fun at(minutesFromMidnight: Int, anchor: ShortcutAnchor = ShortcutAnchor.DRAFT): QuickTimeSlot {
        return QuickTimeSlot(SnoozeKind.AT_TIME, minutesFromMidnight, QuickTimeUnit.MINUTE, anchor)
    }

    private fun adjust(amount: Int, unit: QuickTimeUnit): QuickTimeSlot {
        return QuickTimeSlot(SnoozeKind.FROM_NOW, amount, unit)
    }
}
