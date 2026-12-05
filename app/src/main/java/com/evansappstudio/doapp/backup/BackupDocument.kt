package com.evansappstudio.doapp.backup

import com.evansappstudio.doapp.alarm.AlertLevel
import com.evansappstudio.doapp.alarm.Approval
import com.evansappstudio.doapp.alarm.ReminderSource
import com.evansappstudio.doapp.alarm.QuietConfig
import com.evansappstudio.doapp.alarm.QuietPatch
import com.evansappstudio.doapp.alarm.PostponeMode
import com.evansappstudio.doapp.alarm.QuickTimeSlot
import com.evansappstudio.doapp.alarm.QuickTimes
import com.evansappstudio.doapp.alarm.QuickTimesSettings
import com.evansappstudio.doapp.alarm.SnoozeKind
import com.evansappstudio.doapp.alarm.SnoozeOption
import com.evansappstudio.doapp.data.Reminder
import com.evansappstudio.doapp.data.RepeatPromptMode
import com.evansappstudio.doapp.data.WeekStart
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Backup document. Local Room ids are not portable and are not in the file.
 * Schema 2 added the reminder provenance and change-tracking keys; every one is
 * optional on decode, so schema 1 files still import with the column defaults.
 */
data class PortableSettings(
    val defaultNagMinutes: Int,
    val snooze: List<SnoozeOption>,
    val quickTimes: QuickTimesSettings,
    val weekStart: WeekStart,
    val parseDates: Boolean,
    val defaultAlertLevel: AlertLevel,
    val repeatPromptMode: RepeatPromptMode,
    val quietEnabled: Boolean? = null,
    val quietStartMinute: Int? = null,
    val quietEndMinute: Int? = null,
    val quietFollowDnd: Boolean? = null,
    val quietCriticalPauses: Boolean? = null,
    // Spec 17: the Spec 11 region keys ("sysdRegion", "sysdRegionSource") are no longer written;
    // an older file's are skipped on read.
    /** Spec 11 optional key: the onboarding profile (life areas). */
    val sysdAreas: List<String>? = null,
)

fun PortableSettings.withQuiet(config: QuietConfig): PortableSettings = copy(
    quietEnabled = config.enabled,
    quietStartMinute = config.startMinute,
    quietEndMinute = config.endMinute,
    quietFollowDnd = config.followDnd,
    quietCriticalPauses = config.criticalPauses,
)

fun PortableSettings.quietPatch() = QuietPatch(
    enabled = quietEnabled,
    startMinute = quietStartMinute,
    endMinute = quietEndMinute,
    followDnd = quietFollowDnd,
    criticalPauses = quietCriticalPauses,
)

data class PortableReminder(
    val uuid: String,
    val title: String,
    val dueAt: Long,
    val nagMinutes: Int?,
    val isDone: Boolean,
    val doneAt: Long?,
    val createdAt: Long,
    val repeatInterval: Int?,
    val repeatUnit: String?,
    val repeatFrom: String?,
    val repeatWeekDays: String?,
    val repeatMonthOn: String?,
    val patternDueAt: Long?,
    val alertLevel: String,
    val source: String = ReminderSource.DEFAULT.name,
    val sourceId: String? = null,
    val category: String? = null,
    val templateId: String? = null,
    val templateVersion: Int? = null,
    /** Null when the file has no updatedAt (schema 1); import then uses [createdAt]. */
    val updatedAt: Long? = null,
    val version: Int = 1,
    val approval: String = Approval.DEFAULT.name,
    val requestedAlertLevel: String? = null,
    /**
     * Spec 17 section E: a Stuff You Should Do job (never counts towards the free limit). Null when
     * the file has no such key (older files): import then uses the migration rule, [source] CATALOGUE.
     */
    val catalogueJob: Boolean? = null,
    /**
     * Spec 19 (backup schema 3): the reminder's photo, a JPEG as standard Base64, or null. Absent in
     * older files and when the photo was missing or over the file's photo budget; import then keeps no photo.
     */
    val photoJpegBase64: String? = null,
)

/**
 * Spec 17 section E: whether this row imports as a catalogue job. Only a row whose [source] is
 * CATALOGUE can be one, so a hand-edited file cannot make own Dos free (Spec 17 QA finding 2);
 * `catalogueJob: false` (a renamed job) keeps it own. With no key (older files) this is the
 * migration 5 to 6 rule. When [isItem] is given (the app's import), the row's sourceId (or
 * templateId) must also be an item in the current catalogue.
 */
fun PortableReminder.isCatalogueJob(isItem: ((String) -> Boolean)? = null): Boolean {
    if (source != ReminderSource.CATALOGUE.name || catalogueJob == false) return false
    if (isItem == null) return true
    val itemId = sourceId ?: templateId ?: return false
    return isItem(itemId)
}

data class BackupDocument(
    val schemaVersion: Int,
    val appId: String,
    val appVersionName: String,
    val exportedAt: Long,
    val settings: PortableSettings,
    val reminders: List<PortableReminder>,
)

fun Reminder.toPortable(): PortableReminder = PortableReminder(
    uuid = uuid,
    title = title,
    dueAt = dueAt,
    nagMinutes = nagMinutes,
    isDone = isDone,
    doneAt = doneAt,
    createdAt = createdAt,
    repeatInterval = repeatInterval,
    repeatUnit = repeatUnit,
    repeatFrom = repeatFrom,
    repeatWeekDays = repeatWeekDays,
    repeatMonthOn = repeatMonthOn,
    patternDueAt = patternDueAt,
    alertLevel = alertLevel,
    source = source,
    sourceId = sourceId,
    category = category,
    templateId = templateId,
    templateVersion = templateVersion,
    updatedAt = updatedAt,
    version = version,
    approval = approval,
    requestedAlertLevel = requestedAlertLevel,
    catalogueJob = catalogueJob,
)

/** Soft-deleted rows are never exported, and deletedAt is never written. */
fun List<Reminder>.exportable(): List<PortableReminder> = filter { it.deletedAt == null }.map { it.toPortable() }

/** [isItem]: see [isCatalogueJob]. */
fun PortableReminder.toReminder(id: Long, isItem: ((String) -> Boolean)? = null): Reminder = Reminder(
    id = id,
    uuid = uuid,
    title = title,
    dueAt = dueAt,
    nagMinutes = nagMinutes,
    isDone = isDone,
    doneAt = doneAt,
    createdAt = createdAt,
    repeatInterval = repeatInterval,
    repeatUnit = repeatUnit,
    repeatFrom = repeatFrom,
    repeatWeekDays = repeatWeekDays,
    repeatMonthOn = repeatMonthOn,
    patternDueAt = patternDueAt,
    alertLevel = alertLevel.ifBlank { AlertLevel.STANDARD.name },
    source = source,
    sourceId = sourceId,
    category = category,
    templateId = templateId,
    templateVersion = templateVersion,
    updatedAt = updatedAt ?: createdAt,
    version = version,
    deletedAt = null,
    approval = approval,
    requestedAlertLevel = requestedAlertLevel,
    catalogueJob = isCatalogueJob(isItem),
)

object BackupNames {
    /**
     * Schema 3 (Spec 19) adds the optional per-reminder `photoJpeg`. Files of schema 1 and 2 still import.
     */
    const val SCHEMA_VERSION = 3

    /**
     * The most photo data (Base64 characters) one backup file carries. The file limit on import is
     * [BackupController.MAX_BYTES]; keeping photos under this leaves room for the reminders and keeps
     * writing and reading inside the phone's memory. Photos past it are left out; the reminder is not.
     */
    const val PHOTO_BUDGET_CHARS = 24 * 1024 * 1024
    const val APP_ID = "com.evansappstudio.doapp"
    const val AUTO_GAP_MS = 24L * 60L * 60L * 1000L
    private val stamp = DateTimeFormatter.ofPattern("yyyyMMdd-HHmm")

    /** Device local time, 24-hour digits, no spaces. */
    fun suggested(epochMs: Long, zone: ZoneId): String {
        val local = Instant.ofEpochMilli(epochMs).atZone(zone)
        return "do-backup-${stamp.format(local)}.json"
    }
}

/**
 * Write an automatic backup when a folder is set and either nothing has succeeded
 * yet or the last automatic backup is at least 24 hours old.
 */
object BackupSchedule {
    fun due(now: Long, lastSuccessAt: Long, lastAutoAt: Long, folderSet: Boolean): Boolean {
        if (!folderSet) return false
        if (lastSuccessAt <= 0L) return true
        if (lastAutoAt <= 0L) return true
        return now - lastAutoAt >= BackupNames.AUTO_GAP_MS
    }
}

enum class BackupMode {
    MERGE,
    REPLACE,
    ;

    companion object {
        fun fromName(raw: String?): BackupMode? = entries.firstOrNull { it.name.equals(raw, ignoreCase = true) }
    }
}
