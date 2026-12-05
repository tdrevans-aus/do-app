package com.evansappstudio.doapp.alarm

import com.evansappstudio.doapp.billing.FreeTier
import com.evansappstudio.doapp.data.DueShiftMode
import com.evansappstudio.doapp.data.Reminder
import com.evansappstudio.doapp.data.ReminderDao
import com.evansappstudio.doapp.data.ReminderEvent
import com.evansappstudio.doapp.data.ReminderEventDao
import com.evansappstudio.doapp.data.RepeatFrom
import com.evansappstudio.doapp.data.RepeatRule
import com.evansappstudio.doapp.data.WeekStart
import com.evansappstudio.doapp.data.updateDetails
import com.evansappstudio.doapp.photo.PhotoEdit
import com.evansappstudio.doapp.photo.PhotoFiles
import com.evansappstudio.doapp.photo.PhotoNames
import kotlinx.coroutines.sync.Mutex
import java.time.ZoneId
import java.util.UUID

/** What an editor save did. */
enum class EditResult {
    SAVED,
    UNCHANGED,

    /** Spec 17 section E: renaming a catalogue job would pass the free limit; nothing was saved. */
    BLOCKED_BY_CAP,
}

/**
 * Arms, cancels and rebuilds the single alarm for every active reminder.
 * [rescheduleAll] is idempotent: it cancels, then sets, for each active reminder.
 * Callers share one mutex so a fire, a Done action and a reschedule cannot interleave.
 * The lock is held across Room suspensions on purpose.
 *
 * A repeating row stays active on Mark Done. The next due is one pattern step,
 * or one interval after completion, and the nag loop starts again from that due.
 *
 * The mutators are internal: callers go through [ReminderCommands]. Each one writes
 * the reminder change (updatedAt, version + 1) and its [ReminderEvent] inside the
 * same guarded block and the same [inTransaction] call, before any alarm or mirror
 * side effect. Fires write an event but never bump version: a fire changes nothing
 * in Room. Before unlock Room is closed, so mirror-only paths write no event; a
 * pending Done or snooze is written with [Actor.SYSTEM] when [rescheduleAll] applies it.
 */
class Scheduler(
    private val daoProvider: () -> ReminderDao,
    private val eventsProvider: () -> ReminderEventDao,
    private val mirror: ReminderMirror,
    private val alarms: AlarmArm,
    private val notifications: ReminderAlerts,
    private val unlocked: () -> Boolean,
    private val zones: ZoneMemory,
    private val weekStart: () -> WeekStart,
    private val paidUnlocked: () -> Boolean,
    private val inTransaction: suspend (suspend () -> Unit) -> Unit,
    private val onCommitted: () -> Unit,
    private val quietConfig: () -> QuietConfig,
    private val dndActive: () -> Boolean,
    private val zone: () -> ZoneId = { ZoneId.systemDefault() },
    private val clock: () -> Long = { System.currentTimeMillis() },
    /** Spec 13: told after a fire is logged (the cloud mirror sync). Must return at once. */
    private val onFired: (Long) -> Unit = {},
    /** Spec 19: deletes a photo file once no reminder uses it (purge, replace, a changed or removed photo). */
    private val photos: PhotoFiles = PhotoFiles.None,
) {
    private val gate = Mutex()

    private companion object {
        /**
         * Fires, zone alignment, and a Done or snooze tapped before unlock and applied
         * from the mirror later (who tapped is not recorded; detail says deferred=1).
         */
        val SYSTEM = Origin(Actor.SYSTEM)

        /** uuids per event delete in a purge, well under SQLite's 999-variable limit. */
        const val PURGE_CHUNK = 500
    }

    internal suspend fun add(
        title: String,
        dueAt: Long,
        nagMinutes: Int?,
        rule: RepeatRule? = null,
        alertLevel: AlertLevel = AlertLevel.STANDARD,
        origin: Origin = Origin(Actor.USER),
        category: String? = null,
        templateId: String? = null,
        templateVersion: Int? = null,
        approval: Approval = Approval.DEFAULT,
        requestedAlertLevel: AlertLevel? = null,
        photoName: String? = null,
    ): Long? = guarded {
        check(unlocked()) { "Cannot save a reminder before unlock" }
        alignRoomLocked(zone())
        val cleanTitle = title.trim()
        require(cleanTitle.isNotEmpty()) { "title is required" }
        // Spec 17 section E: a Stuff You Should Do job never counts and is never blocked.
        val catalogueJob = FreeTier.isCatalogueJob(origin.source)
        if (!catalogueJob) {
            val own = dao().activeOwnCount()
            if (FreeTier.blocksAdd(own, paidUnlocked())) {
                DoAlarmLog.unlockBlocked(own, FreeTier.capLabel())
                return@guarded null
            }
        }
        val nag = NagSchedule.normalize(nagMinutes)
        val now = clock()
        val pattern = if (rule?.from == RepeatFrom.DUE_DATE) dueAt else null
        val row = Reminder(
            uuid = UUID.randomUUID().toString(),
            title = cleanTitle,
            dueAt = dueAt,
            nagMinutes = nag,
            isDone = false,
            doneAt = null,
            createdAt = now,
            alertLevel = alertLevel.name,
            source = origin.source.name,
            sourceId = origin.cleanSourceId(),
            category = ReminderCategory.normalize(category),
            templateId = Origin.clipSourceId(templateId),
            templateVersion = templateVersion,
            updatedAt = now,
            version = 1,
            approval = approval.name,
            requestedAlertLevel = requestedAlertLevel?.name,
            catalogueJob = catalogueJob,
            photoName = photoName?.takeIf { PhotoNames.isValid(it) },
        ).withRepeat(rule, pattern)
        val id = tx {
            val inserted = dao().insert(row)
            record(row.uuid, EventType.CREATED, origin, describe(row))
            inserted
        }
        val stored = dao().getById(id) ?: error("Inserted reminder $id was not readable")
        armFirstFire(stored, now)
        changed()
        id
    }

    internal suspend fun stopAlert(id: Long, origin: Origin = Origin(Actor.USER)) = guarded {
        alarms.cancel(id)
        notifications.dismiss(id)
        AlertSession.attended(id)
        val now = clock()
        if (!unlocked()) {
            val entry = mirror.get(id) ?: return@guarded
            val next = deferIfNag(id, entry.dueAt, nextAfterAttend(entry.nagMinutes, now), entry.alertLevel)
            mirror.upsert(entry.copy(awaitingAttend = false, nextFireAt = next, dndHeld = false))
            if (next != null) alarms.schedule(id, next)
            DoAlarmLog.alertStop(id, next)
            return@guarded
        }
        alignRoomLocked(zone())
        val reminder = liveById(id)
        if (reminder == null || reminder.isDone) {
            mirror.remove(id)
            DoAlarmLog.alertStop(id, null)
            return@guarded
        }
        val next = deferIfNag(id, reminder.dueAt, nextAfterAttend(reminder.nagMinutes, now), reminder.alertLevel)
        tx {
            if (dao().touch(id, now) > 0) {
                record(reminder.uuid, EventType.ALERT_STOPPED, origin, EventLog.detail("next" to next))
            }
        }
        mirror.upsert(reminder.toMirror(nextFireAt = next))
        if (next != null) alarms.schedule(id, next)
        DoAlarmLog.alertStop(id, next)
    }

    internal suspend fun setAlertLevel(id: Long, level: AlertLevel, origin: Origin = Origin(Actor.USER)) = guarded {
        check(unlocked()) { "Cannot save a reminder before unlock" }
        alignRoomLocked(zone())
        val existing = liveById(id) ?: return@guarded
        if (existing.isDone) return@guarded
        val stored = existing.copy(alertLevel = level.name)
        if (stored.alertLevel != existing.alertLevel) {
            tx {
                if (dao().updateDetails(stored, clock()) > 0) {
                    record(
                        existing.uuid,
                        EventType.LEVEL_CHANGED,
                        origin,
                        EventLog.detail("from" to existing.alertLevel, "to" to stored.alertLevel),
                    )
                }
            }
            applyLevelOnly(stored)
            changed()
        }
        DoAlarmLog.alert(id, level.name)
    }

    /** Spec 13: the level an agent asked for, or null. */
    internal suspend fun requestedAlertLevelOf(id: Long): AlertLevel? =
        liveById(id)?.requestedAlertLevel?.let { AlertLevel.fromName(it) }

    /** The level in force, or null when the row is missing, deleted or done. */
    internal suspend fun alertLevelOf(id: Long): AlertLevel? = liveById(id)?.takeIf { !it.isDone }?.alert()

    /**
     * Spec 12 agent hold after create: records the level an agent asked for and
     * sets approval PENDING, leaving the level in force as it is.
     */
    internal suspend fun holdAlertLevel(id: Long, requested: AlertLevel, origin: Origin) = guarded {
        check(unlocked()) { "Cannot save a reminder before unlock" }
        val existing = liveById(id) ?: return@guarded
        if (existing.isDone) return@guarded
        if (existing.requestedAlertLevel == requested.name && existing.approval == Approval.PENDING.name) return@guarded
        val now = clock()
        val held = existing.copy(
            requestedAlertLevel = requested.name,
            approval = Approval.PENDING.name,
            updatedAt = now,
            version = existing.version + 1,
        )
        tx {
            dao().update(held)
            record(
                existing.uuid,
                EventType.LEVEL_CHANGED,
                origin,
                EventLog.detail("held" to requested.name, "level" to existing.alertLevel, "approval" to Approval.PENDING.name),
            )
        }
        changed()
    }

    /**
     * Spec 13: settles a held request. Only a row whose approval is PENDING changes:
     * approval becomes [approval] and the level in force becomes [level]. Returns false
     * when nothing was pending (already settled, done, deleted or missing).
     */
    internal suspend fun settleApproval(id: Long, approval: Approval, level: AlertLevel, origin: Origin): Boolean = guarded {
        check(unlocked()) { "Cannot save a reminder before unlock" }
        alignRoomLocked(zone())
        val existing = liveById(id) ?: return@guarded false
        if (existing.isDone || existing.approval != Approval.PENDING.name) return@guarded false
        val now = clock()
        val settled = existing.copy(
            approval = approval.name,
            alertLevel = level.name,
            updatedAt = now,
            version = existing.version + 1,
        )
        tx {
            dao().update(settled)
            record(
                existing.uuid,
                EventType.LEVEL_CHANGED,
                origin,
                EventLog.detail("from" to existing.alertLevel, "to" to settled.alertLevel, "approval" to approval.name),
            )
        }
        if (settled.alertLevel != existing.alertLevel) applyLevelOnly(settled)
        changed()
        DoAlarmLog.alert(id, settled.alertLevel)
        true
    }

    internal suspend fun markDone(id: Long, origin: Origin = Origin(Actor.USER)) = guarded {
        alarms.cancel(id)
        notifications.dismiss(id)
        AlertSession.attended(id)
        if (!unlocked()) {
            val existing = mirror.get(id)
            val tappedAt = clock()
            mirror.upsert(
                (existing ?: MirrorEntry(
                    id = id,
                    title = "",
                    dueAt = 0L,
                    nagMinutes = null,
                    nextFireAt = null,
                )).copy(
                    pendingDone = true,
                    nextFireAt = null,
                    pendingDoneAt = existing?.pendingDoneAt ?: tappedAt,
                    dndHeld = false,
                ),
            )
            changed()
            return@guarded
        }
        alignRoomLocked(zone())
        finishDoneLocked(id, clock(), origin)
        changed()
    }

    /**
     * One-tap snooze. [option] is the choice baked into the action, not a fresh
     * settings read, so a lock-screen tap does not need credential storage.
     * Before unlock the new due is stored on the mirror and applied to Room
     * by [rescheduleAll]. A pending done wins over a pending snooze.
     * The repeat rule and pattern anchor are left alone.
     */
    internal suspend fun snooze(
        id: Long,
        optionIndex: Int,
        option: SnoozeOption,
        origin: Origin = Origin(Actor.USER),
    ) = guarded {
        applySnooze(id, optionIndex, option, origin)
        changed()
    }

    /** Applies [option] to every reminder notification currently showing. One event per reminder. */
    internal suspend fun snoozeShowing(
        optionIndex: Int,
        option: SnoozeOption,
        origin: Origin = Origin(Actor.USER),
    ) = guarded {
        val ids = notifications.showingIds()
        for (id in ids) {
            applySnooze(id, optionIndex, option, origin)
        }
        changed()
    }

    /**
     * Edit save. [rule] null is Repeat Off. When the due time of a from-due-date
     * series changes, [dueShift] chooses this occurrence or all future ones.
     * A null [dueShift] on that path postpones this occurrence only.
     */
    internal suspend fun update(
        id: Long,
        title: String,
        dueAt: Long,
        nagMinutes: Int?,
        rule: RepeatRule?,
        dueShift: DueShiftMode? = null,
        alertLevel: AlertLevel = AlertLevel.STANDARD,
        origin: Origin = Origin(Actor.USER),
        photo: PhotoEdit = PhotoEdit.Keep,
    ): EditResult = guarded {
        check(unlocked()) { "Cannot save a reminder before unlock" }
        alignRoomLocked(zone())
        val cleanTitle = title.trim()
        require(cleanTitle.isNotEmpty()) { "title is required" }
        val nag = NagSchedule.normalize(nagMinutes)
        val existing = liveById(id) ?: return@guarded EditResult.UNCHANGED
        if (existing.isDone) return@guarded EditResult.UNCHANGED
        val deviceZone = zone()
        val dueChanged = dueAt != existing.dueAt
        val finalDue: Long
        val finalPattern: Long?
        val finalRule: RepeatRule?
        val dueDateRule = rule?.takeIf { it.from == RepeatFrom.DUE_DATE }
        if (dueDateRule != null && (dueChanged || dueShift == DueShiftMode.ALL)) {
            val placed = RepeatMath.applyDueShift(
                existingPattern = existing.patternDueAt,
                existingDue = existing.dueAt,
                draftRule = dueDateRule,
                newDue = dueAt,
                mode = dueShift ?: DueShiftMode.THIS,
                zone = deviceZone,
            )
            finalDue = placed.dueAt
            finalPattern = placed.patternDueAt
            finalRule = placed.rule
        } else {
            finalDue = dueAt
            finalRule = rule
            val ruleChanged = rule != existing.repeatRule()
            finalPattern = when {
                rule == null -> null
                rule.from == RepeatFrom.COMPLETION -> null
                ruleChanged || existing.patternDueAt == null -> dueAt
                else -> existing.patternDueAt
            }
        }
        val titleChanged = cleanTitle != existing.title
        // Spec 17 section E: renaming a catalogue job makes it one of your own Dos, so it counts.
        // Over the free limit nothing is saved (the screen opens the paywall). Changing how often,
        // the date, the nag or the level never changes it.
        val becomesOwn = titleChanged && existing.catalogueJob
        if (becomesOwn) {
            val own = dao().activeOwnCount()
            if (FreeTier.blocksAdd(own, paidUnlocked())) {
                DoAlarmLog.unlockBlocked(own, FreeTier.capLabel())
                return@guarded EditResult.BLOCKED_BY_CAP
            }
        }
        val stored = existing.copy(
            title = cleanTitle,
            dueAt = finalDue,
            nagMinutes = nag,
            alertLevel = alertLevel.name,
            catalogueJob = existing.catalogueJob && !becomesOwn,
            photoName = when (photo) {
                PhotoEdit.Keep -> existing.photoName
                is PhotoEdit.Set -> photo.name?.takeIf { PhotoNames.isValid(it) }
            },
        ).withRepeat(finalRule, finalPattern)
        val photoChanged = stored.photoName != existing.photoName
        val nagChanged = nag != existing.nagMinutes
        val scheduleChanged = finalDue != existing.dueAt
        val levelChanged = stored.alertLevel != existing.alertLevel
        if (!scheduleChanged && !nagChanged && !titleChanged && !levelChanged && !photoChanged && sameSeries(existing, stored)) {
            return@guarded EditResult.UNCHANGED
        }
        tx {
            if (dao().updateDetails(stored, clock()) > 0) {
                val detail = if (becomesOwn) {
                    EventLog.clipDetail(listOfNotNull(describe(stored), "catalogue=own").joinToString(" "))
                } else {
                    describe(stored)
                }
                record(existing.uuid, EventType.EDITED, origin, detail)
            }
        }
        if (photoChanged) {
            // The notification and the alarm screen read the photo from the mirror.
            mirror.get(id)?.let { mirror.upsert(it.copy(photo = stored.photoName)) }
            existing.photoName?.let(photos::delete)
        }
        if (scheduleChanged) {
            armDue(stored, clock(), dismiss = true)
            return@guarded EditResult.SAVED
        }
        if (nagChanged) {
            val now = clock()
            val next = deferIfNag(
                id,
                stored.dueAt,
                SnoozeDue.nextFireAfterNagChange(stored.dueAt, nag, now),
                stored.alertLevel,
            )
            alarms.cancel(id)
            mirror.upsert(stored.toMirror(nextFireAt = next))
            if (next != null) alarms.schedule(id, next)
        } else if (levelChanged) {
            applyLevelOnly(stored)
        } else {
            val entry = mirror.get(id)
            if (entry != null) {
                mirror.upsert(
                    entry.copy(
                        title = cleanTitle,
                        nagMinutes = nag,
                        wallClock = stored.repeatRule()?.keepsWallClock() == true,
                        alertLevel = stored.alertLevel,
                    ),
                )
            }
        }
        if ((titleChanged || photoChanged) && !levelChanged) {
            notifications.refreshIfShowing(id, cleanTitle, stored.dueAt, stored.alert())
        }
        changed()
        EditResult.SAVED
    }

    /**
     * Debug SET_REPEAT. Does not move [Reminder.dueAt]. A new from-due-date
     * rule copies the current due into [Reminder.patternDueAt] when that
     * anchor is still null. Repeat Off clears the anchor.
     */
    internal suspend fun setRepeat(id: Long, rule: RepeatRule?, origin: Origin = Origin(Actor.USER)) = guarded {
        check(unlocked()) { "Cannot save a reminder before unlock" }
        alignRoomLocked(zone())
        val existing = liveById(id) ?: return@guarded
        if (existing.isDone) return@guarded
        val pattern = when {
            rule == null -> null
            rule.from == RepeatFrom.COMPLETION -> null
            existing.patternDueAt != null -> existing.patternDueAt
            else -> existing.dueAt
        }
        val stored = existing.withRepeat(rule, pattern)
        if (!sameSeries(existing, stored)) {
            tx {
                if (dao().updateDetails(stored, clock()) > 0) {
                    record(
                        existing.uuid,
                        EventType.REPEAT_CHANGED,
                        origin,
                        EventLog.detail("repeat" to (rule?.token() ?: "OFF"), "pattern" to stored.patternDueAt),
                    )
                }
            }
        }
        val entry = mirror.get(id)
        if (entry != null) {
            mirror.upsert(entry.copy(wallClock = rule?.keepsWallClock() == true))
        }
        changed()
    }

    /** Debug SHIFT_DUE and the warning-icon apply. Returns the stored placement. */
    internal suspend fun shiftDue(
        id: Long,
        newDue: Long,
        mode: DueShiftMode,
        origin: Origin = Origin(Actor.USER),
    ): Reminder? = guarded {
        check(unlocked()) { "Cannot save a reminder before unlock" }
        alignRoomLocked(zone())
        val existing = liveById(id) ?: return@guarded null
        if (existing.isDone) return@guarded null
        val rule = existing.repeatRule()
        val stored = if (rule?.from == RepeatFrom.DUE_DATE) {
            val placed = RepeatMath.applyDueShift(
                existingPattern = existing.patternDueAt,
                existingDue = existing.dueAt,
                draftRule = rule,
                newDue = newDue,
                mode = mode,
                zone = zone(),
            )
            existing.copy(dueAt = placed.dueAt).withRepeat(placed.rule, placed.patternDueAt)
        } else {
            existing.copy(dueAt = newDue).withRepeat(rule, if (rule == null) null else existing.patternDueAt)
        }
        val moved = stored.dueAt != existing.dueAt || stored.patternDueAt != existing.patternDueAt
        if (moved || !sameSeries(existing, stored)) {
            tx {
                if (dao().updateDetails(stored, clock()) > 0) {
                    record(
                        existing.uuid,
                        EventType.EDITED,
                        origin,
                        EventLog.detail("shift" to mode.name, "due" to stored.dueAt, "pattern" to stored.patternDueAt),
                    )
                }
            }
        }
        if (moved) {
            armDue(stored, clock(), dismiss = true)
        }
        changed()
        liveById(id) ?: stored
    }

    suspend fun rebuildShowingNotifications() = guarded {
        notifications.rebuildShowing()
    }

    /**
     * Soft delete: sets deletedAt and keeps the row for [SoftDelete.PURGE_AFTER_DAYS]
     * days. The alarm, the notification and the mirror entry go, as hard delete did.
     */
    internal suspend fun delete(id: Long, origin: Origin = Origin(Actor.USER)) = guarded {
        if (unlocked()) {
            val existing = liveById(id)
            if (existing != null) {
                tx {
                    if (dao().softDelete(id, clock()) > 0) {
                        record(existing.uuid, EventType.DELETED, origin)
                    }
                }
            }
        }
        alarms.cancel(id)
        notifications.dismiss(id)
        mirror.remove(id)
        changed()
    }

    /**
     * Clears deletedAt and re-arms a not-done row through the first-fire path (a past
     * due catches up). An undo within [SoftDelete.UNDO_WINDOW_MS] of the delete always
     * works. A later restore of a not-done row is blocked for a free user already at the
     * active cap, with the same check and log line as [add]. Done rows do not count.
     */
    internal suspend fun restore(id: Long, origin: Origin = Origin(Actor.USER)): RestoreResult = guarded {
        check(unlocked()) { "Cannot save a reminder before unlock" }
        alignRoomLocked(zone())
        val existing = dao().getById(id) ?: return@guarded RestoreResult.REFUSED
        val deletedAt = existing.deletedAt ?: return@guarded RestoreResult.REFUSED
        val now = clock()
        if (!SoftDelete.canRestore(deletedAt, now)) return@guarded RestoreResult.REFUSED
        // Spec 17 section E: a catalogue job never counts, so its restore is never blocked.
        if (!existing.isDone && !existing.catalogueJob && !SoftDelete.isUndo(deletedAt, now)) {
            val own = dao().activeOwnCount()
            if (FreeTier.blocksAdd(own, paidUnlocked())) {
                DoAlarmLog.unlockBlocked(own, FreeTier.capLabel())
                return@guarded RestoreResult.BLOCKED_BY_CAP
            }
        }
        val restored = tx {
            val count = dao().restore(id, now)
            if (count > 0) record(existing.uuid, EventType.RESTORED, origin)
            count > 0
        }
        if (!restored) return@guarded RestoreResult.REFUSED
        val stored = dao().getById(id) ?: return@guarded RestoreResult.REFUSED
        if (!stored.isDone) {
            alarms.cancel(id)
            armFirstFire(stored, now)
        }
        changed()
        RestoreResult.RESTORED
    }

    /**
     * Removes rows soft-deleted more than [days] days ago, with their events.
     * Runs on every [rescheduleAll]. Returns how many rows went.
     */
    suspend fun purgeDeleted(days: Int = SoftDelete.PURGE_AFTER_DAYS): Int = guarded {
        check(unlocked()) { "Cannot purge before unlock" }
        purgeLocked(days)
    }

    /** Debug title edit. Keeps the uuid and the local id. */
    internal suspend fun setTitle(id: Long, title: String, origin: Origin = Origin(Actor.USER)): Reminder? = guarded {
        check(unlocked()) { "Cannot save a reminder before unlock" }
        val clean = title.trim()
        if (clean.isEmpty()) return@guarded null
        val existing = liveById(id) ?: return@guarded null
        if (existing.isDone) return@guarded null
        val stored = existing.copy(title = clean)
        if (clean != existing.title) {
            tx {
                if (dao().updateDetails(stored, clock()) > 0) {
                    record(existing.uuid, EventType.EDITED, origin, EventLog.detail("field" to "title"))
                }
            }
        }
        val entry = mirror.get(id)
        if (entry != null) mirror.upsert(entry.copy(title = clean))
        notifications.refreshIfShowing(id, clean, stored.dueAt, stored.alert())
        changed()
        liveById(id) ?: stored
    }

    /**
     * Spec 17 section E: Undo after a rename made a catalogue job one of your own Dos. Puts
     * [title] back and makes it a catalogue job again, logged as an edit (catalogue=restored).
     * Never blocked: a catalogue job does not count. Returns false when the row is gone, done,
     * or already a catalogue job.
     */
    internal suspend fun restoreCatalogueJob(id: Long, title: String, origin: Origin = Origin(Actor.USER)): Boolean = guarded {
        check(unlocked()) { "Cannot save a reminder before unlock" }
        val clean = title.trim()
        if (clean.isEmpty()) return@guarded false
        val existing = liveById(id) ?: return@guarded false
        if (existing.isDone || existing.catalogueJob || existing.source != ReminderSource.CATALOGUE.name) return@guarded false
        val stored = existing.copy(title = clean, catalogueJob = true)
        var saved = false
        tx {
            if (dao().updateDetails(stored, clock()) > 0) {
                record(existing.uuid, EventType.EDITED, origin, EventLog.detail("field" to "title", "catalogue" to "restored"))
                saved = true
            }
        }
        if (!saved) return@guarded false
        val entry = mirror.get(id)
        if (entry != null) mirror.upsert(entry.copy(title = clean))
        notifications.refreshIfShowing(id, clean, stored.dueAt, stored.alert())
        changed()
        true
    }

    /**
     * Replace every reminder. Clears every row, soft-deleted ones included, and
     * every event, then writes one IMPORTED event per row. Imported rows keep
     * their exported version and updatedAt. Reschedules afterwards.
     */
    internal suspend fun replaceAll(
        reminders: List<Reminder>,
        origin: Origin = Origin(Actor.IMPORT),
    ): List<Long> = guarded {
        check(unlocked()) { "Cannot save a reminder before unlock" }
        alignRoomLocked(zone())
        val replaced = dao().allIncludingDeleted()
        for (row in replaced) {
            alarms.cancel(row.id)
            notifications.dismiss(row.id)
            mirror.remove(row.id)
        }
        tx {
            events().deleteAll()
            dao().deleteAll()
            for (row in reminders) {
                val incoming = imported(row)
                dao().insert(incoming)
                record(incoming.uuid, EventType.IMPORTED, origin, EventLog.detail("mode" to "replace"))
            }
        }
        // Spec 19: the old rows are gone, so their photos go (a photo the import brought back has a new name).
        val kept = reminders.mapNotNull { it.photoName }.toSet()
        replaced.mapNotNull { it.photoName }.filter { it !in kept }.forEach(photos::delete)
        rescheduleAllLocked()
        reconcileQuietLocked()
        changed()
        dao().all().map { it.id }
    }

    /**
     * Upsert by uuid. Local-only rows stay. Imported fields win. A match on a
     * soft-deleted local row restores it with the incoming values.
     */
    internal suspend fun mergeAll(
        reminders: List<Reminder>,
        origin: Origin = Origin(Actor.IMPORT),
    ): List<Long> = guarded {
        check(unlocked()) { "Cannot save a reminder before unlock" }
        alignRoomLocked(zone())
        val ids = ArrayList<Long>()
        tx {
            for (row in reminders) {
                val incoming = imported(row)
                val local = dao().getByUuid(incoming.uuid)
                if (local == null) {
                    ids += dao().insert(incoming)
                    record(incoming.uuid, EventType.IMPORTED, origin, EventLog.detail("mode" to "merge"))
                } else {
                    // Merge onto a local row is a change to it: version never goes down.
                    // Spec 19: a file with no photo (an older backup) never takes a local photo away.
                    val photoName = incoming.photoName ?: local.photoName
                    if (local.photoName != null && photoName != local.photoName) photos.delete(local.photoName)
                    dao().update(
                        incoming.copy(
                            id = local.id,
                            photoName = photoName,
                            version = maxOf(local.version, incoming.version) + 1,
                            updatedAt = clock(),
                        ),
                    )
                    ids += local.id
                    val restored = if (local.deletedAt != null) 1 else null
                    record(
                        incoming.uuid,
                        EventType.IMPORTED,
                        origin,
                        EventLog.detail("mode" to "merge", "restored" to restored),
                    )
                }
            }
        }
        rescheduleAllLocked()
        reconcileQuietLocked()
        changed()
        ids
    }

    suspend fun onFire(id: Long, actual: Long, scheduled: Long = actual) = guarded {
        if (unlocked()) {
            val reminder = liveById(id)
            if (reminder == null || reminder.isDone) {
                alarms.cancel(id)
                notifications.dismiss(id)
                mirror.remove(id)
                return@guarded
            }
            val wasNag = mirror.get(id)?.pendingNag() == true
            if (holdNagIfNeeded(
                    id = reminder.id,
                    dueAt = reminder.dueAt,
                    nagMinutes = reminder.nagMinutes,
                    title = reminder.title,
                    wallClock = reminder.repeatRule()?.keepsWallClock() == true,
                    alertLevel = reminder.alertLevel,
                    scheduled = scheduled,
                    actual = actual,
                )
            ) {
                recordFire(reminder, EventType.HELD, EventLog.detail("reason" to "dnd", "next" to mirror.get(id)?.nextFireAt))
                return@guarded
            }
            val decision = notifications.show(reminder.id, reminder.title, reminder.dueAt, reminder.alert())
            logFallback(reminder.id, decision)
            if (decision.loopUntilAttended) {
                holdUntilAttended(
                    reminder.id,
                    reminder.dueAt,
                    reminder.nagMinutes,
                    reminder.title,
                    reminder.repeatRule()?.keepsWallClock() == true,
                    reminder.alertLevel,
                )
            } else {
                scheduleAfterDelivery(
                    reminder.id,
                    reminder.dueAt,
                    reminder.nagMinutes,
                    reminder.title,
                    actual,
                    reminder.repeatRule()?.keepsWallClock() == true,
                    reminder.alertLevel,
                )
            }
            recordFire(
                reminder,
                if (wasNag) EventType.NAGGED else EventType.FIRED,
                EventLog.detail("scheduled" to scheduled, "level" to decision.effective.name),
            )
            try {
                onFired(reminder.id)
            } catch (error: Throwable) {
                DoAlarmLog.handlingFailed(reminder.id, error)
            }
        } else {
            val entry = mirror.get(id)
            if (entry == null || entry.pendingDone) {
                alarms.cancel(id)
                notifications.dismiss(id)
                return@guarded
            }
            if (holdNagIfNeeded(
                    id = entry.id,
                    dueAt = entry.dueAt,
                    nagMinutes = entry.nagMinutes,
                    title = entry.title,
                    wallClock = entry.wallClock,
                    alertLevel = entry.alertLevel,
                    scheduled = scheduled,
                    actual = actual,
                )
            ) {
                return@guarded
            }
            val level = AlertLevel.fromName(entry.alertLevel) ?: AlertLevel.STANDARD
            val decision = notifications.show(entry.id, entry.title, entry.dueAt, level)
            logFallback(entry.id, decision)
            if (decision.loopUntilAttended) {
                holdUntilAttended(entry.id, entry.dueAt, entry.nagMinutes, entry.title, entry.wallClock, level.name)
            } else {
                scheduleAfterDelivery(
                    entry.id,
                    entry.dueAt,
                    entry.nagMinutes,
                    entry.title,
                    actual,
                    entry.wallClock,
                    level.name,
                )
            }
        }
    }

    /** Re-places pending nags after a quiet-hours or Do Not Disturb change. */
    suspend fun reconcileQuietHours() = guarded {
        reconcileQuietLocked()
    }

    suspend fun rescheduleAll() = guarded {
        check(unlocked()) { "Cannot reconcile from Room before unlock" }
        alignRoomLocked(zone())
        rescheduleAllLocked()
    }

    /**
     * Boot, clock and timezone broadcasts. Timezone changes rewrite calendar
     * repeats onto the same local wall time. TIME_SET does not.
     */
    suspend fun onExternalClock(zoneChanged: Boolean) = guarded {
        val open = unlocked()
        if (!open) {
            if (zoneChanged) alignMirrorLocked(zone())
            rescheduleFromMirrorLocked()
        } else {
            if (zoneChanged) alignRoomLocked(zone())
            rescheduleAllLocked()
        }
        reconcileQuietLocked()
    }

    /** Direct-boot path. Does not open Room. */
    suspend fun rescheduleFromMirror() = guarded {
        rescheduleFromMirrorLocked()
    }

    private suspend fun rescheduleAllLocked() {
        val now = clock()
        try {
            purgeLocked(SoftDelete.PURGE_AFTER_DAYS)
        } catch (error: Throwable) {
            // A purge failure must never stop alarms being re-armed. The rows stay for the next run.
            DoAlarmLog.handlingFailed(id = -1, error)
        }
        try {
            // Spec 19: photos from a cancelled form or a failed save that no reminder uses.
            photos.sweepUnused(dao().allIncludingDeleted().mapNotNull { it.photoName }.toSet(), now)
        } catch (error: Throwable) {
            DoAlarmLog.handlingFailed(id = -1, error)
        }
        val pending = mirror.all().filter { it.pendingDone }
        for (entry in pending) {
            finishDoneLocked(entry.id, entry.pendingDoneAt ?: now, SYSTEM, deferred = true)
        }
        val pendingSnooze = mirror.all().filter { !it.pendingDone && it.pendingSnoozeDueAt != null }
        for (entry in pendingSnooze) {
            val due = entry.pendingSnoozeDueAt ?: continue
            val reminder = liveById(entry.id)
            if (reminder == null || reminder.isDone) continue
            tx {
                if (dao().updateDueAt(reminder.id, due, now) > 0) {
                    record(reminder.uuid, EventType.SNOOZED, SYSTEM, EventLog.detail("until" to due, "deferred" to 1))
                }
            }
            val updated = reminder.copy(dueAt = due)
            mirror.upsert(
                updated.toMirror(
                    nextFireAt = entry.nextFireAt,
                    pendingSnoozeDueAt = null,
                ),
            )
        }
        val active = dao().active()
        val activeIds = active.map { it.id }.toSet()
        val stale = mirror.all().filter { it.id !in activeIds }
        for (entry in stale) {
            alarms.cancel(entry.id)
            notifications.dismiss(entry.id)
            mirror.remove(entry.id)
        }
        for (reminder in active) {
            val entry = mirror.get(reminder.id)
            val resolved = ScheduleResolver.resolve(
                dueAt = reminder.dueAt,
                now = now,
                hasMirror = entry != null,
                mirroredNext = entry?.nextFireAt,
            )
            val isNag = entry?.pendingNag() == true
            val next = if (isNag) {
                deferIfNag(reminder.id, reminder.dueAt, resolved, reminder.alertLevel)
            } else {
                resolved
            }
            alarms.cancel(reminder.id)
            val stillHeld = entry != null && isNag && entry.dndHeld
            val marker = if (isNag || next == null) next else firstFireMarker(reminder.dueAt, next)
            mirror.upsert(reminder.toMirror(nextFireAt = marker, dndHeld = stillHeld))
            if (next != null) alarms.schedule(reminder.id, next)
        }
    }

    private fun rescheduleFromMirrorLocked() {
        val now = clock()
        for (entry in mirror.all()) {
            val nextFireAt = entry.nextFireAt
            if (entry.pendingDone || nextFireAt == null) {
                alarms.cancel(entry.id)
                continue
            }
            val isNag = entry.pendingNag()
            val caughtUp = if (nextFireAt > now) nextFireAt else now
            val whenAt = if (isNag) {
                deferIfNag(entry.id, entry.dueAt, caughtUp, entry.alertLevel) ?: caughtUp
            } else {
                caughtUp
            }
            // A missed first fire stays nextFireAt == dueAt so the catch-up still alerts.
            if (isNag && whenAt != nextFireAt) {
                mirror.upsert(entry.copy(nextFireAt = whenAt))
            }
            alarms.cancel(entry.id)
            alarms.schedule(entry.id, whenAt)
        }
    }

    private suspend fun finishDoneLocked(id: Long, completedAt: Long, origin: Origin, deferred: Boolean = false) {
        val reminder = liveById(id)
        if (reminder == null || reminder.isDone) {
            mirror.remove(id)
            return
        }
        val flag = if (deferred) 1 else null
        val rule = reminder.repeatRule()
        if (rule == null) {
            tx {
                if (dao().markDone(id, completedAt, clock()) > 0) {
                    record(reminder.uuid, EventType.DONE, origin, EventLog.detail("at" to completedAt, "deferred" to flag))
                }
            }
            mirror.remove(id)
            return
        }
        val placed = RepeatMath.step(
            dueAt = reminder.dueAt,
            patternDueAt = reminder.patternDueAt,
            rule = rule,
            completedAt = completedAt,
            zone = zone(),
            weekStart = weekStart(),
        )
        tx {
            if (dao().advanceOccurrence(id, placed.dueAt, placed.patternDueAt, clock()) > 0) {
                record(reminder.uuid, EventType.DONE, origin, EventLog.detail("at" to completedAt, "deferred" to flag))
                record(
                    reminder.uuid,
                    EventType.ADVANCED,
                    origin,
                    EventLog.detail("due" to placed.dueAt, "pattern" to placed.patternDueAt, "from" to rule.from.name),
                )
            }
        }
        val now = clock()
        val stored = reminder.copy(
            dueAt = placed.dueAt,
            patternDueAt = placed.patternDueAt,
            isDone = false,
            doneAt = null,
        )
        armFirstFire(stored, now)
        DoAlarmLog.repeatAdvance(id, placed.dueAt, placed.patternDueAt, rule.from.name)
    }

    private suspend fun applySnooze(id: Long, optionIndex: Int, option: SnoozeOption, origin: Origin) {
        val now = clock()
        val newDue = SnoozeDue.compute(option, now, zone())
        val nextFire = SnoozeDue.nextFire(newDue, now)
        DoAlarmLog.snooze(id, newDue, optionIndex)
        alarms.cancel(id)
        notifications.dismiss(id)
        AlertSession.attended(id)
        if (!unlocked()) {
            val existing = mirror.get(id)
            if (existing?.pendingDone == true) {
                DoAlarmLog.snoozeSkipped(id, "pending-done")
                return
            }
            val base = existing ?: MirrorEntry(
                id = id,
                title = "",
                dueAt = newDue,
                nagMinutes = null,
                nextFireAt = nextFire,
            )
            mirror.upsert(
                base.copy(
                    dueAt = newDue,
                    nextFireAt = nextFire,
                    pendingDone = false,
                    pendingSnoozeDueAt = newDue,
                    dndHeld = false,
                ),
            )
            alarms.schedule(id, nextFire)
            return
        }
        alignRoomLocked(zone())
        val reminder = liveById(id)
        if (reminder == null || reminder.isDone) {
            mirror.remove(id)
            DoAlarmLog.snoozeSkipped(id, "inactive")
            return
        }
        tx {
            if (dao().updateDueAt(id, newDue, now) > 0) {
                record(reminder.uuid, EventType.SNOOZED, origin, EventLog.detail("option" to optionIndex, "until" to newDue))
            }
        }
        mirror.upsert(reminder.copy(dueAt = newDue).toMirror(nextFireAt = nextFire))
        alarms.schedule(id, nextFire)
    }

    private fun scheduleAfterDelivery(
        id: Long,
        dueAt: Long,
        nagMinutes: Int?,
        title: String,
        actual: Long,
        wallClock: Boolean,
        alertLevel: String,
    ) {
        val next = deferIfNag(id, dueAt, NagSchedule.afterDelivery(dueAt, nagMinutes, actual), alertLevel)
        val existing = mirror.get(id)
        mirror.upsert(
            MirrorEntry(
                id = id,
                title = title,
                dueAt = dueAt,
                nagMinutes = nagMinutes,
                nextFireAt = next,
                pendingDone = existing?.pendingDone ?: false,
                pendingSnoozeDueAt = existing?.pendingSnoozeDueAt,
                pendingDoneAt = existing?.pendingDoneAt,
                wallClock = wallClock,
                alertLevel = alertLevel,
                awaitingAttend = false,
            ),
        )
        if (next == null) {
            alarms.cancel(id)
        } else {
            alarms.schedule(id, next)
        }
    }

    private fun holdUntilAttended(
        id: Long,
        dueAt: Long,
        nagMinutes: Int?,
        title: String,
        wallClock: Boolean,
        alertLevel: String,
    ) {
        alarms.cancel(id)
        val existing = mirror.get(id)
        mirror.upsert(
            MirrorEntry(
                id = id,
                title = title,
                dueAt = dueAt,
                nagMinutes = nagMinutes,
                nextFireAt = null,
                pendingDone = existing?.pendingDone ?: false,
                pendingSnoozeDueAt = existing?.pendingSnoozeDueAt,
                pendingDoneAt = existing?.pendingDoneAt,
                wallClock = wallClock,
                alertLevel = alertLevel,
                awaitingAttend = true,
            ),
        )
    }

    private fun applyLevelOnly(stored: Reminder) {
        val now = clock()
        val decision = notifications.decide(stored.alert())
        val entry = mirror.get(stored.id)
        if (entry?.awaitingAttend == true && !decision.loopUntilAttended) {
            AlertSession.attended(stored.id)
            notifications.dismiss(stored.id)
            val next = deferIfNag(stored.id, stored.dueAt, nextAfterAttend(stored.nagMinutes, now), stored.alertLevel)
            mirror.upsert(stored.toMirror(nextFireAt = next))
            alarms.cancel(stored.id)
            if (next != null) alarms.schedule(stored.id, next)
            return
        }
        if (entry != null) {
            mirror.upsert(
                entry.copy(
                    title = stored.title,
                    nagMinutes = stored.nagMinutes,
                    alertLevel = stored.alertLevel,
                    wallClock = stored.repeatRule()?.keepsWallClock() == true,
                ),
            )
        }
        notifications.refreshIfShowing(stored.id, stored.title, stored.dueAt, stored.alert())
    }

    private fun reconcileQuietLocked() {
        val config = quietConfig()
        val active = dndActive()
        val deviceZone = zone()
        val now = clock()
        for (entry in mirror.all()) {
            if (entry.pendingDone || entry.awaitingAttend || !entry.pendingNag()) continue
            val minutes = NagSchedule.normalize(entry.nagMinutes) ?: continue
            val level = AlertLevel.fromName(entry.alertLevel) ?: AlertLevel.STANDARD
            val stored = entry.nextFireAt ?: continue
            if (entry.dndHeld && QuietHours.holdForDnd(level, config, active)) continue
            val raw: Long
            val held = false
            if (entry.dndHeld) {
                raw = now
                DoAlarmLog.dndRelease(entry.id, now)
            } else {
                raw = NagSchedule.nextAnchorStrictlyAfter(entry.dueAt, minutes, now)
            }
            val placed = if (raw <= entry.dueAt) raw else deferNag(entry.id, raw, level, stored)
            if (placed == stored && held == entry.dndHeld) continue
            if (placed != stored) {
                alarms.cancel(entry.id)
                alarms.schedule(entry.id, placed)
            }
            mirror.upsert(entry.copy(nextFireAt = placed, dndHeld = held))
        }
    }

    /**
     * A nag whose stored next fire is after the due. First fires (next == due,
     * including a catch-up that kept that marker) always alert.
     */
    private fun holdNagIfNeeded(
        id: Long,
        dueAt: Long,
        nagMinutes: Int?,
        title: String,
        wallClock: Boolean,
        alertLevel: String,
        scheduled: Long,
        actual: Long,
    ): Boolean {
        val entry = mirror.get(id) ?: return false
        if (!entry.pendingNag()) return false
        val level = AlertLevel.fromName(alertLevel) ?: AlertLevel.STANDARD
        if (!QuietHours.holdForDnd(level, quietConfig(), dndActive())) return false
        val minutes = NagSchedule.normalize(nagMinutes) ?: return false
        val raw = NagSchedule.nextAnchorStrictlyAfter(dueAt, minutes, actual)
        val next = deferNag(id, raw, level)
        alarms.cancel(id)
        mirror.upsert(
            (mirror.get(id) ?: entry).copy(
                title = title,
                dueAt = dueAt,
                nagMinutes = nagMinutes,
                nextFireAt = next,
                wallClock = wallClock,
                alertLevel = alertLevel,
                awaitingAttend = false,
                dndHeld = true,
            ),
        )
        alarms.schedule(id, next)
        DoAlarmLog.dndHold(id, scheduled, next)
        return true
    }

    private fun deferIfNag(id: Long, dueAt: Long, planned: Long?, levelName: String): Long? {
        if (planned == null || planned <= dueAt) return planned
        val level = AlertLevel.fromName(levelName) ?: AlertLevel.STANDARD
        return deferNag(id, planned, level)
    }

    private fun deferNag(id: Long, planned: Long, level: AlertLevel, previous: Long? = null): Long {
        val placed = QuietHours.placeNag(planned, level, quietConfig(), zone())
        if (placed != planned && placed != previous) DoAlarmLog.quietDefer(id, planned, placed)
        return placed
    }

    private fun nextAfterAttend(nagMinutes: Int?, now: Long): Long? {
        val nag = NagSchedule.normalize(nagMinutes) ?: return null
        return now + NagSchedule.intervalMillis(nag)
    }

    private fun logFallback(id: Long, decision: AlertDecision) {
        decision.reasons.forEach { reason ->
            DoAlarmLog.alertFallback(id, decision.requested.name, decision.effective.name, reason.name)
        }
    }

    private fun armDue(reminder: Reminder, now: Long, dismiss: Boolean) {
        if (dismiss) {
            alarms.cancel(reminder.id)
            notifications.dismiss(reminder.id)
            AlertSession.attended(reminder.id)
        }
        val next = SnoozeDue.nextFire(reminder.dueAt, now)
        mirror.upsert(reminder.toMirror(nextFireAt = next))
        alarms.schedule(reminder.id, next)
    }

    private suspend fun alignRoomLocked(device: ZoneId) {
        val stored = zones.roomZone()
        if (stored == null || stored == device) {
            zones.setRoomZone(device)
            zones.setMirrorZone(device)
            return
        }
        val rows = dao().active()
        for (row in rows) {
            val rule = row.repeatRule() ?: continue
            if (!rule.keepsWallClock()) continue
            val newDue = RepeatMath.adjustZone(row.dueAt, rule, stored, device)
            val newPattern = row.patternDueAt?.let { RepeatMath.adjustZone(it, rule, stored, device) }
            if (newDue != row.dueAt || newPattern != row.patternDueAt) {
                tx {
                    if (dao().updateDueAndPattern(row.id, newDue, newPattern, clock()) > 0) {
                        record(
                            row.uuid,
                            EventType.EDITED,
                            SYSTEM,
                            EventLog.detail("zone" to device.id, "due" to newDue, "pattern" to newPattern),
                        )
                    }
                }
            }
        }
        zones.setRoomZone(device)
        zones.setMirrorZone(device)
    }

    private fun alignMirrorLocked(device: ZoneId) {
        val stored = zones.mirrorZone() ?: zones.roomZone()
        if (stored == null || stored == device) {
            zones.setMirrorZone(device)
            return
        }
        for (entry in mirror.all()) {
            if (!entry.wallClock) continue
            val newDue = RepeatMath.sameWallTime(entry.dueAt, stored, device)
            val delta = newDue - entry.dueAt
            val newNext = entry.nextFireAt?.let { it + delta }
            val newSnooze = entry.pendingSnoozeDueAt?.let { RepeatMath.sameWallTime(it, stored, device) }
            if (newDue != entry.dueAt || newNext != entry.nextFireAt || newSnooze != entry.pendingSnoozeDueAt) {
                mirror.upsert(
                    entry.copy(
                        dueAt = newDue,
                        nextFireAt = newNext,
                        pendingSnoozeDueAt = newSnooze,
                    ),
                )
            }
        }
        zones.setMirrorZone(device)
    }

    private fun sameSeries(before: Reminder, after: Reminder): Boolean {
        return before.repeatRule() == after.repeatRule() && before.patternDueAt == after.patternDueAt
    }

    private suspend fun <T> guarded(block: suspend () -> T): T {
        gate.lock()
        try {
            return block()
        } finally {
            gate.unlock()
        }
    }

    private fun dao(): ReminderDao = daoProvider()

    private fun events(): ReminderEventDao = eventsProvider()

    /** A row that has not been soft-deleted. A deleted row is treated as gone. */
    private suspend fun liveById(id: Long): Reminder? = dao().getById(id)?.takeIf { it.deletedAt == null }

    /** Runs [block] in one Room transaction and returns its result. */
    private suspend fun <T> tx(block: suspend () -> T): T {
        var result: Any? = null
        inTransaction { result = block() }
        @Suppress("UNCHECKED_CAST")
        return result as T
    }

    /** Appends one event and trims the reminder's log. Call inside [tx], beside the reminder write. */
    private suspend fun record(uuid: String, type: EventType, origin: Origin, detail: String? = null) {
        events().insert(
            ReminderEvent(
                reminderUuid = uuid,
                at = clock(),
                type = type.name,
                actor = origin.actor.name,
                sourceId = origin.cleanSourceId(),
                detail = EventLog.clipDetail(detail),
            ),
        )
        events().trim(uuid, EventLog.MAX_PER_REMINDER)
    }

    /**
     * A fire changes nothing in Room, so it does not bump version. It is written
     * after the alarm work so a failed event write cannot stop the nag loop.
     */
    private suspend fun recordFire(reminder: Reminder, type: EventType, detail: String?) {
        try {
            tx { record(reminder.uuid, type, SYSTEM, detail) }
        } catch (error: Throwable) {
            DoAlarmLog.handlingFailed(reminder.id, error)
        }
    }

    private suspend fun purgeLocked(days: Int): Int {
        val cutoff = SoftDelete.cutoff(clock(), days)
        val doomed = dao().deletedBefore(cutoff)
        if (doomed.isEmpty()) return 0
        val removed = tx {
            // Chunked: SQLite before Android 11 allows at most 999 bound variables.
            doomed.map { it.uuid }.chunked(PURGE_CHUNK).forEach { events().deleteForReminders(it) }
            dao().purgeDeletedBefore(cutoff)
        }
        for (row in doomed) {
            alarms.cancel(row.id)
            mirror.remove(row.id)
            // Spec 19: a purged reminder takes its photo with it. (A soft delete keeps the file for Undo.)
            row.photoName?.let(photos::delete)
        }
        return removed
    }

    /**
     * Arms the first fire of [reminder]. A due already past is armed at [now], but the
     * mirror keeps next fire = due, the first-fire marker, so the catch-up alerts as a
     * first fire (never held as a nag) and is logged FIRED. Same rule as the direct-boot path.
     */
    private fun armFirstFire(reminder: Reminder, now: Long) {
        val armAt = NagSchedule.catchUp(reminder.dueAt, now)
        mirror.upsert(reminder.toMirror(nextFireAt = firstFireMarker(reminder.dueAt, armAt)))
        alarms.schedule(reminder.id, armAt)
    }

    private fun firstFireMarker(dueAt: Long, armAt: Long): Long = if (armAt > dueAt) dueAt else armAt

    private fun describe(reminder: Reminder): String? = EventLog.detail(
        "due" to reminder.dueAt,
        "nag" to (reminder.nagMinutes ?: 0),
        "level" to reminder.alertLevel,
        "repeat" to (reminder.repeatRule()?.token() ?: "OFF"),
    )

    /** An incoming import row: new local id, a uuid, never deleted, updatedAt never before createdAt. */
    private fun imported(row: Reminder): Reminder {
        val uuid = row.uuid.ifBlank { UUID.randomUUID().toString() }
        val updatedAt = if (row.updatedAt <= 0L) row.createdAt else row.updatedAt
        return row.copy(id = 0, uuid = uuid, deletedAt = null, updatedAt = updatedAt)
    }

    private fun changed() {
        try {
            onCommitted()
        } catch (error: Throwable) {
            DoAlarmLog.handlingFailed(id = -1, error)
        }
    }
}
