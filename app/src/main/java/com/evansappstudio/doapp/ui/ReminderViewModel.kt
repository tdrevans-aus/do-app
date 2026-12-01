package com.evansappstudio.doapp.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.evansappstudio.doapp.AppContainer
import com.evansappstudio.doapp.alarm.Actor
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
     * the current catalogue's why for the user's region (shared why plus any local line).
     * Only this box reads the catalogue; the reminder itself is never changed.
     */
    fun catalogueWhy(reminder: Reminder): String? {
        if (reminder.source != ReminderSource.CATALOGUE.name) return null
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
        onResult: (created: Boolean) -> Unit = {},
    ) {
        viewModelScope.launch {
            val result = container.capture.add(entry, title, dueAt, nagMinutes, rule, alert)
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
    ) {
        viewModelScope.launch {
            container.commands.update(USER, id, title, dueAt, nagMinutes, rule, dueShift, alert)
        }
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
