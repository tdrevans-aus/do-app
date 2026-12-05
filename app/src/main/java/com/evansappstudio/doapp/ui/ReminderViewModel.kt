package com.evansappstudio.doapp.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.evansappstudio.doapp.AppContainer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.evansappstudio.doapp.alarm.Actor
import com.evansappstudio.doapp.alarm.EditResult
import com.evansappstudio.doapp.alarm.EventLog
import com.evansappstudio.doapp.alarm.ReminderSource
import com.evansappstudio.doapp.alarm.AlertLevel
import com.evansappstudio.doapp.alarm.Origin
import com.evansappstudio.doapp.alarm.QuietConfig
import com.evansappstudio.doapp.alarm.QuietHours
import com.evansappstudio.doapp.alarm.PostponeMode
import com.evansappstudio.doapp.alarm.QuickTimeSlot
import com.evansappstudio.doapp.alarm.QuickTimesSettings
import com.evansappstudio.doapp.alarm.SnoozeOption
import com.evansappstudio.doapp.capture.CaptureEntry
import com.evansappstudio.doapp.capture.CaptureResult
import com.evansappstudio.doapp.data.DueShiftMode
import com.evansappstudio.doapp.data.Reminder
import com.evansappstudio.doapp.photo.PhotoEdit
import com.evansappstudio.doapp.data.RepeatPromptMode
import com.evansappstudio.doapp.data.RepeatRule
import com.evansappstudio.doapp.data.WeekStart
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ReminderViewModel(
    private val container: AppContainer,
) : ViewModel() {
    fun defaultNagMinutes(): Int = container.settings.defaultNagMinutes()

    fun setDefaultNagMinutes(minutes: Int) {
        container.settings.setDefaultNagMinutes(minutes)
        container.backup.noteChange()
    }

    /** Spec 14: Edit's History, newest first, from the Spec 9 event log. */
    suspend fun history(reminder: Reminder): List<HistoryLine> =
        HistoryText.lines(container.reminderEventDao().forReminder(reminder.uuid, EventLog.MAX_PER_REMINDER), reminder)

    /**
     * Spec 14: the item's why, for a reminder that came from Stuff You Should Do. Spec 15:
     * the current catalogue's why. Spec 17: no region; the shared why only.
     * Only this box reads the catalogue; the reminder itself is never changed.
     */
    fun catalogueWhy(reminder: Reminder): String? {
        // Spec 17 section E: a renamed job is one of your own Dos, so no catalogue why.
        if (!reminder.catalogueJob) return null
        val id = reminder.templateId ?: reminder.sourceId ?: return null
        return container.catalogue.items().firstOrNull { it.id == id }?.why
            ?: container.catalogue.catalogue.item(id)?.why
    }

    /** Spec 14: Undo on the delete snackbar, inside Spec 9's 30-second window. */
    fun restore(id: Long) {
        viewModelScope.launch { container.commands.restore(USER, id) }
    }

    /** Spec 14: a choice from Later... (one of the three snooze options). It started from the notification (QA O1). */
    fun snooze(id: Long, index: Int, option: SnoozeOption) {
        viewModelScope.launch { container.commands.snooze(Origin(Actor.NOTIFICATION), id, index, option) }
    }

    val reminders: StateFlow<List<Reminder>> = container.reminderDao().observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val snoozeOptionState = MutableStateFlow(container.settings.snoozeOptions())
    val snoozeOptions: StateFlow<List<SnoozeOption>> = snoozeOptionState.asStateFlow()

    private val quickTimesState = MutableStateFlow(container.settings.quickTimes())
    val quickTimes: StateFlow<QuickTimesSettings> = quickTimesState.asStateFlow()

    private val quietState = MutableStateFlow(container.quiet.read())
    val quietHours: StateFlow<QuietConfig> = quietState.asStateFlow()

    fun reloadQuiet() {
        quietState.value = container.quiet.read()
    }

    fun quietConfig(): QuietConfig = container.quiet.read()

    fun setQuietEnabled(enabled: Boolean) = writeQuiet { it.copy(enabled = enabled) }

    fun setQuietFollowDnd(enabled: Boolean) = writeQuiet { it.copy(followDnd = enabled) }

    fun setQuietCriticalPauses(enabled: Boolean) = writeQuiet { it.copy(criticalPauses = enabled) }

    /** False when the minute matches the other end. The stored window is left as it was. */
    fun setQuietStart(minute: Int): Boolean {
        val current = container.quiet.read()
        if (!QuietHours.minuteInRange(minute) || minute == current.endMinute) return false
        writeQuiet { it.copy(startMinute = minute) }
        return true
    }

    /** False when the minute matches the other end. The stored window is left as it was. */
    fun setQuietEnd(minute: Int): Boolean {
        val current = container.quiet.read()
        if (!QuietHours.minuteInRange(minute) || minute == current.startMinute) return false
        writeQuiet { it.copy(endMinute = minute) }
        return true
    }

    private fun writeQuiet(block: (QuietConfig) -> QuietConfig) {
        viewModelScope.launch {
            val next = block(container.quiet.read())
            if (container.quiet.write(next)) {
                quietState.value = container.quiet.read()
                container.scheduler.reconcileQuietHours()
            }
        }
    }

    fun reloadQuickTimes() {
        quickTimesState.value = container.settings.quickTimes()
    }

    fun setQuickTimeSlot(index: Int, slot: QuickTimeSlot) {
        viewModelScope.launch {
            container.settings.setQuickTimeSlot(index, slot)
            reloadQuickTimes()
            container.backup.noteChange()
        }
    }

    fun setPostponeMode(mode: PostponeMode) {
        viewModelScope.launch {
            container.settings.setPostponeMode(mode)
            reloadQuickTimes()
            container.backup.noteChange()
        }
    }

    /** [entry] is the surface that opened Add (the app itself, the widget, the tile, a shortcut or a link). */
    fun add(
        entry: CaptureEntry,
        title: String,
        dueAt: Long,
        nagMinutes: Int?,
        rule: RepeatRule?,
        alert: AlertLevel,
        photoName: String? = null,
        onResult: (created: Boolean) -> Unit = {},
    ) {
        viewModelScope.launch {
            val result = container.capture.add(entry, title, dueAt, nagMinutes, rule, alert, photoName = photoName)
            onResult(result is CaptureResult.Saved)
        }
    }

    fun update(
        id: Long,
        title: String,
        dueAt: Long,
        nagMinutes: Int?,
        rule: RepeatRule?,
        dueShift: DueShiftMode?,
        alert: AlertLevel,
        photo: PhotoEdit = PhotoEdit.Keep,
        onResult: (EditResult) -> Unit = {},
    ) {
        viewModelScope.launch {
            onResult(container.commands.update(USER, id, title, dueAt, nagMinutes, rule, dueShift, alert, photo))
        }
    }

    /**
     * Spec 17 section E: an Edit save that renames a catalogue job, waiting on the confirm
     * ("This becomes one of your own Dos ...") or, over the free limit, on the paywall. Kept
     * here so a rotation keeps it. Null when nothing is waiting.
     */
    var pendingRename by mutableStateOf<PendingRename?>(null)

    /** Spec 17 section E: the last rename that made a catalogue job one of your own Dos, for Undo. */
    var renamedForUndo by mutableStateOf<RenamedJob?>(null)

    /** Saves [edit]. Over the free limit it waits on the paywall instead ([PendingRename.onPaywall]). */
    fun saveRename(edit: PendingRename, onResult: (EditResult) -> Unit) {
        update(edit.id, edit.title, edit.dueAt, edit.nagMinutes, edit.rule, edit.shift, edit.alert, edit.photo) { result ->
            pendingRename = if (result == EditResult.BLOCKED_BY_CAP) edit.copy(onPaywall = true) else null
            if (result == EditResult.SAVED) renamedForUndo = RenamedJob.at(edit.id, edit.oldTitle, edit.title, System.currentTimeMillis())
            onResult(result)
        }
    }

    /** Undo: the old title back, and a catalogue job again. Refused once the window has closed. */
    fun undoRename(job: RenamedJob) {
        if (job.remainingMs(System.currentTimeMillis()) <= 0L) return
        viewModelScope.launch { container.commands.restoreCatalogueJob(USER, job.id, job.oldTitle) }
    }

    fun setAlertLevel(id: Long, level: AlertLevel) {
        viewModelScope.launch { container.commands.setAlertLevel(USER, id, level) }
    }

    fun parseDatesEnabled(): Boolean = container.settings.parseDatesEnabled()

    fun setParseDatesEnabled(enabled: Boolean) {
        container.settings.setParseDatesEnabled(enabled)
        container.backup.noteChange()
    }

    fun defaultAlertLevel(): AlertLevel = container.settings.defaultAlertLevel()

    fun setDefaultAlertLevel(level: AlertLevel) {
        container.settings.setDefaultAlertLevel(level)
        container.backup.noteChange()
    }

    fun hasExplainedAlert(level: AlertLevel): Boolean = container.settings.hasExplainedAlert(level)

    fun markAlertExplained(level: AlertLevel) {
        container.settings.markAlertExplained(level)
    }

    fun repeatPromptMode(): RepeatPromptMode = container.settings.repeatPromptMode()

    fun setRepeatPromptMode(mode: RepeatPromptMode) {
        container.settings.setRepeatPromptMode(mode)
        container.backup.noteChange()
    }

    fun weekStart(): WeekStart = container.settings.weekStart()

    fun setWeekStart(start: WeekStart) {
        container.settings.setWeekStart(start)
        container.backup.noteChange()
    }

    /** A soft-deleted row is treated as gone. */
    suspend fun reminderOrNull(id: Long): Reminder? =
        container.reminderDao().getById(id)?.takeIf { it.deletedAt == null }

    fun setSnoozeOption(index: Int, option: SnoozeOption) {
        viewModelScope.launch {
            container.saveSnoozeOption(index, option)
            snoozeOptionState.value = container.settings.snoozeOptions()
            container.scheduler.rebuildShowingNotifications()
            container.backup.noteChange()
        }
    }

    fun markDone(id: Long) {
        viewModelScope.launch { container.commands.markDone(USER, id) }
    }

    fun delete(id: Long) {
        viewModelScope.launch { container.commands.delete(USER, id) }
    }

    fun hasRequestedNotificationPermission(): Boolean =
        container.settings.hasRequestedNotificationPermission()

    fun markNotificationPermissionRequested() {
        container.settings.markNotificationPermissionRequested()
    }
}

private val USER = Origin(Actor.USER)

/** Spec 17 section E: an Edit save that renames a catalogue job, waiting on the confirm or the paywall. */
data class PendingRename(
    val id: Long,
    val oldTitle: String,
    val title: String,
    val dueAt: Long,
    val nagMinutes: Int?,
    val rule: RepeatRule?,
    val shift: DueShiftMode?,
    val alert: AlertLevel,
    /** True once saving hit the free limit and the paywall opened. */
    val onPaywall: Boolean = false,
    /** Spec 19: what the save does to the photo. */
    val photo: PhotoEdit = PhotoEdit.Keep,
)

/** Spec 17 section E: a catalogue job just renamed into an own Do, for the Undo snackbar. */
/**
 * Spec 17 section E: a rename that can still be undone. [undoUntil] is fixed when the rename is
 * saved, so a rotation (which restarts the snackbar) counts down from it rather than starting a
 * fresh 30 seconds (Spec 17 QA finding 4).
 */
data class RenamedJob(val id: Long, val oldTitle: String, val newTitle: String, val undoUntil: Long) {
    fun remainingMs(now: Long): Long = (undoUntil - now).coerceAtLeast(0L)

    companion object {
        fun at(id: Long, oldTitle: String, newTitle: String, savedAt: Long): RenamedJob =
            RenamedJob(id, oldTitle, newTitle, savedAt + com.evansappstudio.doapp.alarm.SoftDelete.UNDO_WINDOW_MS)
    }
}

/** Spec 17 section E: true when saving [newTitle] on [reminder] renames a catalogue job (it then counts). */
fun renamesCatalogueJob(reminder: Reminder, newTitle: String): Boolean =
    reminder.catalogueJob && newTitle.trim() != reminder.title

class ReminderViewModelFactory(
    private val container: AppContainer,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(ReminderViewModel::class.java)) {
            return ReminderViewModel(container) as T
        }
        throw IllegalArgumentException("Unknown model $modelClass")
    }
}
