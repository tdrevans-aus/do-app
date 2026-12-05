package com.evansappstudio.doapp.alarm

import com.evansappstudio.doapp.capture.AgentHold
import com.evansappstudio.doapp.data.DueShiftMode
import com.evansappstudio.doapp.data.Reminder
import com.evansappstudio.doapp.data.RepeatRule
import com.evansappstudio.doapp.photo.PhotoEdit

/**
 * The one public way to change reminders. Every entry point (screens, notification
 * buttons, the Prominent screen, import, debug hooks, the health test) calls this
 * with an [Origin]. It wraps [Scheduler], which writes the reminder and its event
 * inside one guarded block and one Room transaction.
 *
 * Fires and the reschedule paths stay on [Scheduler]: they are system events.
 *
 * Spec 12: listeners added with [addListener] run after every command returns,
 * which is after its Room transaction has committed. The home-screen widgets
 * refresh from here, so they never poll.
 */
class ReminderCommands(private val scheduler: Scheduler) {
    private val listeners = java.util.concurrent.CopyOnWriteArrayList<() -> Unit>()

    /** Runs [listener] after each command. A listener that throws is logged and skipped. */
    fun addListener(listener: () -> Unit) {
        listeners += listener
    }

    fun removeListener(listener: () -> Unit) {
        listeners -= listener
    }

    private fun <T> T.committed(): T {
        for (listener in listeners) {
            try {
                listener()
            } catch (error: Throwable) {
                DoAlarmLog.handlingFailed(id = -1, error)
            }
        }
        return this
    }

    /**
     * An [Actor.AGENT] add above Standard is held: it is created at Standard with
     * [Reminder.requestedAlertLevel] set and [Approval.PENDING] (see [AgentHold]).
     * [update] and [setAlertLevel] hold agent requests the same way.
     */
    suspend fun add(
        origin: Origin,
        title: String,
        dueAt: Long,
        nagMinutes: Int?,
        rule: RepeatRule? = null,
        alertLevel: AlertLevel = AlertLevel.STANDARD,
        category: String? = null,
        templateId: String? = null,
        templateVersion: Int? = null,
        photoName: String? = null,
    ): Long? {
        val held = AgentHold.apply(origin.actor == Actor.AGENT, alertLevel)
        return scheduler.add(
            title = title,
            dueAt = dueAt,
            nagMinutes = nagMinutes,
            rule = rule,
            alertLevel = held.alertLevel,
            origin = origin,
            category = category,
            templateId = templateId,
            templateVersion = templateVersion,
            approval = held.approval,
            requestedAlertLevel = held.requested,
            photoName = photoName,
        ).committed()
    }

    suspend fun update(
        origin: Origin,
        id: Long,
        title: String,
        dueAt: Long,
        nagMinutes: Int?,
        rule: RepeatRule?,
        dueShift: DueShiftMode? = null,
        alertLevel: AlertLevel = AlertLevel.STANDARD,
        photo: PhotoEdit = PhotoEdit.Keep,
    ): EditResult {
        if (!heldForAgent(origin, alertLevel)) {
            return scheduler.update(id, title, dueAt, nagMinutes, rule, dueShift, alertLevel, origin, photo).committed()
        }
        val inForce = scheduler.alertLevelOf(id) ?: AlertLevel.STANDARD
        val result = scheduler.update(id, title, dueAt, nagMinutes, rule, dueShift, inForce, origin, photo)
        scheduler.holdAlertLevel(id, alertLevel, origin)
        return result.committed()
    }

    suspend fun markDone(origin: Origin, id: Long) = scheduler.markDone(id, origin).committed()

    suspend fun snooze(origin: Origin, id: Long, optionIndex: Int, option: SnoozeOption) =
        scheduler.snooze(id, optionIndex, option, origin).committed()

    suspend fun snoozeShowing(origin: Origin, optionIndex: Int, option: SnoozeOption) =
        scheduler.snoozeShowing(optionIndex, option, origin).committed()

    suspend fun stopAlert(origin: Origin, id: Long) = scheduler.stopAlert(id, origin).committed()

    /** An agent asking for above Normal is held: the level in force stays, approval goes PENDING. */
    suspend fun setAlertLevel(origin: Origin, id: Long, level: AlertLevel) {
        if (heldForAgent(origin, level)) {
            scheduler.holdAlertLevel(id, level, origin).committed()
        } else {
            scheduler.setAlertLevel(id, level, origin).committed()
        }
    }

    /**
     * Spec 13: the approval card. Settles a PENDING request from an assistant.
     * [ApprovalDecision.ALLOW] rings at the requested level, [ApprovalDecision.AS_NORMAL]
     * keeps Normal, [ApprovalDecision.DECLINE] keeps Normal and deletes the reminder.
     * An agent can never approve its own request. Returns false when nothing was pending.
     */
    suspend fun resolveApproval(origin: Origin, id: Long, decision: ApprovalDecision): Boolean {
        if (origin.actor == Actor.AGENT) return false
        val requested = scheduler.requestedAlertLevelOf(id) ?: AlertLevel.STANDARD
        val settled = when (decision) {
            ApprovalDecision.ALLOW -> scheduler.settleApproval(id, Approval.APPROVED, requested, origin)
            ApprovalDecision.AS_NORMAL -> scheduler.settleApproval(id, Approval.DECLINED, AlertLevel.STANDARD, origin)
            ApprovalDecision.DECLINE -> scheduler.settleApproval(id, Approval.DECLINED, AlertLevel.STANDARD, origin).also {
                if (it) scheduler.delete(id, origin)
            }
        }
        return settled.committed()
    }

    private fun heldForAgent(origin: Origin, level: AlertLevel): Boolean =
        AgentHold.apply(origin.actor == Actor.AGENT, level).approval == Approval.PENDING

    suspend fun setRepeat(origin: Origin, id: Long, rule: RepeatRule?) = scheduler.setRepeat(id, rule, origin).committed()

    suspend fun shiftDue(origin: Origin, id: Long, newDue: Long, mode: DueShiftMode): Reminder? =
        scheduler.shiftDue(id, newDue, mode, origin).committed()

    suspend fun setTitle(origin: Origin, id: Long, title: String): Reminder? = scheduler.setTitle(id, title, origin).committed()

    /**
     * Spec 17 section E: Undo after renaming a catalogue job. Puts [title] back and makes it a
     * catalogue job again (never counted, never blocked). False when there was nothing to undo.
     */
    suspend fun restoreCatalogueJob(origin: Origin, id: Long, title: String): Boolean =
        scheduler.restoreCatalogueJob(id, title, origin).committed()

    /** Soft delete. The row stays for [SoftDelete.PURGE_AFTER_DAYS] days. */
    suspend fun delete(origin: Origin, id: Long) = scheduler.delete(id, origin).committed()

    /**
     * [RestoreResult.BLOCKED_BY_CAP] when a free user is at the cap and the undo window
     * has passed (open the paywall, as for a null add). [RestoreResult.REFUSED] when the
     * row is missing, not deleted, or past the purge window.
     */
    suspend fun restore(origin: Origin, id: Long): RestoreResult = scheduler.restore(id, origin).committed()

    suspend fun replaceAll(origin: Origin, reminders: List<Reminder>): List<Long> =
        scheduler.replaceAll(reminders, origin).committed()

    suspend fun mergeAll(origin: Origin, reminders: List<Reminder>): List<Long> =
        scheduler.mergeAll(reminders, origin).committed()
}
