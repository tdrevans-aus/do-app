package com.evansappstudio.doapp.ui

import com.evansappstudio.doapp.alarm.Actor
import com.evansappstudio.doapp.alarm.AlertLevel
import com.evansappstudio.doapp.alarm.EventType
import com.evansappstudio.doapp.alarm.ReminderSource
import com.evansappstudio.doapp.billing.FreeTier
import com.evansappstudio.doapp.data.Reminder
import com.evansappstudio.doapp.data.ReminderEvent
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

/**
 * Spec 14, Today (design screen 5), with the Spec 14b "now and next" polish: Now (due by now),
 * Later today, and Coming up. Coming up is only the next reminder after today (or the few that
 * share its time), not every future reminder: All has the rest. Done reminders are not on Today.
 */
data class TodayGroups(
    val now: List<Reminder>,
    val laterToday: List<Reminder>,
    val comingUp: List<Reminder>,
) {
    val isEmpty: Boolean get() = now.isEmpty() && laterToday.isEmpty() && comingUp.isEmpty()
    /** Nothing due now or later today. Coming-up items on later days do not change this. */
    val noneDueToday: Boolean get() = now.isEmpty() && laterToday.isEmpty()

    companion object {
        fun of(reminders: List<Reminder>, now: Long, zone: ZoneId): TodayGroups {
            val active = reminders.filter { !it.isDone && it.deletedAt == null }.sortedWith(compareBy({ it.dueAt }, { it.id }))
            val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
            val due = active.filter { it.dueAt <= now }
            val rest = active.filter { it.dueAt > now }
            val (later, coming) = rest.partition { Instant.ofEpochMilli(it.dueAt).atZone(zone).toLocalDate() == today }
            val next = coming.firstOrNull()?.dueAt
            return TodayGroups(due, later, if (next == null) emptyList() else coming.filter { it.dueAt == next })
        }
    }
}

/**
 * Spec 14b D4: a long Now list folds. Nagging rows come first; at most [shown] rows show and the
 * rest sit behind one "N more still open" line until it is tapped. Presentation only: due times,
 * nags and All are unchanged.
 */
data class NowFold(val shown: List<Reminder>, val folded: List<Reminder>) {
    companion object {
        const val SHOWN = 3

        fun of(now: List<Reminder>, at: Long, expanded: Boolean, shown: Int = SHOWN): NowFold {
            val ordered = now.sortedWith(compareBy<Reminder>({ !isNagging(it, at) }, { it.dueAt }, { it.id }))
            if (expanded || ordered.size <= shown) return NowFold(ordered, emptyList())
            return NowFold(ordered.take(shown), ordered.drop(shown))
        }
    }
}

/** True while Do is nagging: overdue, not done, with a nag interval. */
fun isNagging(reminder: Reminder, now: Long): Boolean =
    !reminder.isDone && reminder.dueAt <= now && (reminder.nagMinutes ?: 0) > 0

/** Spec 14, All (design screen 10). */
enum class AllFilter { ACTIVE, REPEATING, CATALOGUE, ASSISTANT, DONE }

object AllList {
    fun filter(reminders: List<Reminder>, filter: AllFilter, query: String): List<Reminder> {
        val needle = query.trim().lowercase(Locale.ROOT)
        val live = reminders.filter { it.deletedAt == null }
        val picked = when (filter) {
            AllFilter.ACTIVE -> live.filter { !it.isDone }
            AllFilter.REPEATING -> live.filter { !it.isDone && it.repeatRule() != null }
            AllFilter.CATALOGUE -> live.filter { !it.isDone && it.catalogueJob } // Spec 17 E: renamed jobs are own Dos
            AllFilter.ASSISTANT -> live.filter { !it.isDone && it.source == ReminderSource.AGENT.name }
            AllFilter.DONE -> live.filter { it.isDone }
        }
        val sorted = if (filter == AllFilter.DONE) {
            picked.sortedWith(compareByDescending<Reminder> { it.doneAt ?: it.updatedAt }.thenByDescending { it.id })
        } else {
            picked.sortedWith(compareBy({ it.dueAt }, { it.id }))
        }
        return if (needle.isEmpty()) sorted else sorted.filter { it.title.lowercase(Locale.ROOT).contains(needle) }
    }

    /**
     * "4 of 5 free": shown only to free users, and only while there is a cap. Spec 17 section E:
     * counts own Dos only; catalogue jobs never count.
     */
    fun freeIndicator(reminders: List<Reminder>, subscribed: Boolean, cap: Int? = FreeTier.ACTIVE_REMINDER_CAP): Pair<Int, Int>? {
        if (subscribed || cap == null || cap <= 0) return null
        return reminders.count { !it.isDone && it.deletedAt == null && !it.catalogueJob } to cap
    }
}

/** One line of Edit's History, in plain words. */
data class HistoryLine(val text: String, val at: Long)

/**
 * Spec 14, Edit history from the Spec 9 event log. [events] are newest first (as
 * ReminderEventDao.forReminder returns them); the lines stay newest first. A run of
 * nags reads "Nagged 3 times". Details never hold the title, so nothing here does either.
 */
object HistoryText {
    fun lines(events: List<ReminderEvent>, reminder: Reminder): List<HistoryLine> {
        val out = ArrayList<HistoryLine>()
        var index = 0
        while (index < events.size) {
            val event = events[index]
            if (event.type == EventType.NAGGED.name) {
                var count = 0
                while (index + count < events.size && events[index + count].type == EventType.NAGGED.name) count++
                out += HistoryLine(if (count == 1) "Nagged once" else "Nagged $count times", event.at)
                index += count
                continue
            }
            phrase(event, reminder)?.let { out += HistoryLine(it, event.at) }
            index++
        }
        return out
    }

    fun phrase(event: ReminderEvent, reminder: Reminder): String? {
        val detail = parse(event.detail)
        return when (EventType.entries.firstOrNull { it.name == event.type }) {
            EventType.CREATED -> when {
                event.actor == Actor.AGENT.name || reminder.source == ReminderSource.AGENT.name -> "Added by an assistant"
                reminder.source == ReminderSource.CATALOGUE.name -> "Added from Stuff You Should Do"
                reminder.source == ReminderSource.SHARE.name -> "Added from Share to Do"
                reminder.source == ReminderSource.WIDGET.name -> "Added from the widget"
                reminder.source == ReminderSource.IMPORT.name -> "Added from a backup"
                else -> "Added"
            }
            EventType.EDITED -> when {
                // Spec 17 section E: a rename made a catalogue job one of your own Dos, or Undo put it back.
                detail["catalogue"] == "own" -> "Renamed, now one of your own Dos"
                detail["catalogue"] == "restored" -> "Back in Stuff You Should Do"
                detail["field"] == "title" -> "Renamed"
                else -> "Changed"
            }
            EventType.FIRED -> "First reminder went off"
            EventType.NAGGED -> "Nagged once"
            EventType.HELD -> "Held while Do Not Disturb was on"
            EventType.SNOOZED -> {
                val until = detail["until"]?.toLongOrNull()
                if (until == null || until <= event.at) "Snoozed" else "Snoozed ${span(until - event.at)}"
            }
            EventType.ALERT_STOPPED -> "Sound stopped, still nagging"
            EventType.LEVEL_CHANGED -> {
                val held = AlertLevel.fromName(detail["held"])
                val to = AlertLevel.fromName(detail["to"])
                when {
                    held != null -> "Asked to ring ${levelWord(held)}, waiting for you"
                    to != null -> "Now gets through as ${levelWord(to)}"
                    else -> "How it gets through changed"
                }
            }
            EventType.REPEAT_CHANGED -> "Repeat changed"
            EventType.DONE -> "Done"
            EventType.ADVANCED -> "Next one set"
            EventType.DELETED -> "Deleted"
            EventType.RESTORED -> "Brought back"
            EventType.IMPORTED -> "Restored from a backup"
            null -> null
        }
    }

    /** "10 min", "1 hr", "3 hr", "1 day", "2 days". */
    fun span(millis: Long): String {
        val minutes = (millis + 30_000L) / 60_000L
        return when {
            minutes < 60 -> "$minutes min"
            minutes % (24 * 60) == 0L -> {
                val days = minutes / (24 * 60)
                if (days == 1L) "1 day" else "$days days"
            }
            minutes % 60 == 0L -> "${minutes / 60} hr"
            minutes < 24 * 60 -> "${minutes / 60} hr ${minutes % 60} min"
            else -> {
                val days = minutes / (24 * 60)
                if (days == 1L) "1 day" else "$days days"
            }
        }
    }

    private fun levelWord(level: AlertLevel): String = when (level) {
        AlertLevel.STANDARD -> "Normal"
        AlertLevel.CRITICAL -> "Loud"
        AlertLevel.PROMINENT -> "Alarm"
    }

    private fun parse(detail: String?): Map<String, String> = detail.orEmpty()
        .split(' ')
        .mapNotNull { part -> part.indexOf('=').takeIf { it > 0 }?.let { part.substring(0, it) to part.substring(it + 1) } }
        .toMap()
}
