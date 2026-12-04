package com.evansappstudio.doapp.ui

import android.content.Intent
import android.text.format.DateFormat
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.evansappstudio.doapp.R
import com.evansappstudio.doapp.alarm.AlertLevel
import com.evansappstudio.doapp.alarm.DoAlarmLog
import com.evansappstudio.doapp.alarm.NagSchedule
import com.evansappstudio.doapp.alarm.PostponeMode
import com.evansappstudio.doapp.alarm.QuickTimeSlot
import com.evansappstudio.doapp.alarm.QuickTimeUnit
import com.evansappstudio.doapp.alarm.QuickTimes
import com.evansappstudio.doapp.alarm.QuietConfig
import com.evansappstudio.doapp.alarm.QuietHours
import com.evansappstudio.doapp.alarm.ShortcutAnchor
import com.evansappstudio.doapp.alarm.SnoozeKind
import com.evansappstudio.doapp.alarm.SnoozeLabels
import com.evansappstudio.doapp.alarm.SnoozeOption
import com.evansappstudio.doapp.billing.PaywallCopy
import com.evansappstudio.doapp.billing.SubscriptionUiState
import com.evansappstudio.doapp.data.WeekStart
import java.util.Calendar
import kotlin.math.abs

/** Everything the Settings tab shows (design screen 12). */
data class SettingsUi(
    val subscription: SubscriptionUiState,
    val defaultNag: Int,
    val defaultLevel: AlertLevel,
    val quiet: QuietConfig,
    val weekStart: WeekStart,
    val parseDates: Boolean,
    val suggestionsOn: Boolean,
    val healthBadge: Boolean,
    val assistantsAvailable: Boolean,
    val fullScreenAllowed: Boolean,
    val dndAllowed: Boolean,
)

class SettingsActions(
    val onSubscription: () -> Unit = {},
    val onDefaultNag: (Int) -> Unit = {},
    val onDefaultLevel: (AlertLevel) -> Unit = {},
    val onQuietHours: () -> Unit = {},
    val onFollowDnd: (Boolean) -> Unit = {},
    val onLaterOptions: () -> Unit = {},
    val onTimeShortcuts: () -> Unit = {},
    val onAssistants: () -> Unit = {},
    val onSuggestions: (Boolean) -> Unit = {},
    /** Spec 16: "Enter a code from the website". */
    val onEnterCode: () -> Unit = {},
    val onHealth: () -> Unit = {},
    val onParseDates: (Boolean) -> Unit = {},
    val onWeekStart: (WeekStart) -> Unit = {},
    val onBackup: () -> Unit = {},
    val onAbout: () -> Unit = {},
    val onRestorePrompts: () -> Unit = {},
    val onOpenFullScreen: () -> Unit = {},
    val onOpenDnd: () -> Unit = {},
)

/** Spec 14 Settings: subscription first, then Nagging, Helpers and Your data. */
@Composable
fun SettingsScreen(ui: SettingsUi, actions: SettingsActions, padding: androidx.compose.foundation.layout.PaddingValues = androidx.compose.foundation.layout.PaddingValues()) {
    val copy = PaywallCopy.build(ui.subscription, paywallTemplates())
    LazyColumn(modifier = Modifier.fillMaxSize().padding(padding), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        item { ScreenHeading(stringResource(R.string.tab_settings)) }
        item {
            Surface(
                color = DoLook.Surface,
                shape = RoundedCornerShape(12.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, DoLook.Line),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .clickable(role = Role.Button, onClick = actions.onSubscription),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(stringResource(R.string.sub_name), style = MaterialTheme.typography.titleMedium, color = DoLook.Ink)
                    // The renewal price always sits beside an intro price (priceDetail), as on the paywall.
                    Text(copy.statusLine ?: copy.priceHeadline, color = DoLook.Ink, style = MaterialTheme.typography.bodyMedium)
                    if (copy.statusLine == null) copy.priceDetail?.let { Text(it, color = DoLook.Secondary, style = MaterialTheme.typography.bodySmall) }
                    // Spec 17 section E6.
                    Text(stringResource(R.string.free_tier_line), color = DoLook.Secondary, style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        item { SectionHeading(stringResource(R.string.settings_nagging)) }
        item {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                Text(stringResource(R.string.settings_default_nag), color = DoLook.Ink, style = MaterialTheme.typography.bodyLarge)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NagSchedule.ALLOWED_MINUTES.sorted().forEach { minutes ->
                        FilterChip(
                            selected = ui.defaultNag == minutes,
                            onClick = { actions.onDefaultNag(minutes) },
                            label = { Text(stringResource(R.string.nag_minutes, minutes)) },
                            modifier = Modifier.heightIn(min = DoLook.MinTouch),
                        )
                    }
                }
            }
        }
        item {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                Text(stringResource(R.string.settings_default_level), color = DoLook.Ink, style = MaterialTheme.typography.bodyLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AlertLevel.entries.forEach { level ->
                        FilterChip(
                            selected = ui.defaultLevel == level,
                            onClick = { actions.onDefaultLevel(level) },
                            label = { Text(alertName(level)) },
                            modifier = Modifier.heightIn(min = DoLook.MinTouch),
                        )
                    }
                }
            }
        }
        item {
            val context = LocalContext.current
            val value = if (ui.quiet.enabled) {
                stringResource(R.string.settings_quiet_on, formatQuietMinute(context, ui.quiet.startMinute), formatQuietMinute(context, ui.quiet.endMinute))
            } else {
                stringResource(R.string.settings_off)
            }
            SettingsRow(stringResource(R.string.quiet_hours), value, actions.onQuietHours)
        }
        item {
            SwitchRow(
                stringResource(R.string.quiet_follow_dnd),
                stringResource(R.string.quiet_follow_dnd_subtitle),
                ui.quiet.followDnd,
                actions.onFollowDnd,
            )
        }
        item { SettingsRow(stringResource(R.string.settings_later_options), stringResource(R.string.settings_later_options_value), actions.onLaterOptions) }
        item { SettingsRow(stringResource(R.string.settings_time_shortcuts), stringResource(R.string.settings_time_shortcuts_value), actions.onTimeShortcuts) }
        item {
            PermissionRow(stringResource(R.string.alert_fsi), ui.fullScreenAllowed, actions.onOpenFullScreen)
        }
        item {
            PermissionRow(stringResource(R.string.alert_dnd), ui.dndAllowed, actions.onOpenDnd)
        }

        item { SectionHeading(stringResource(R.string.settings_helpers)) }
        if (ui.assistantsAvailable) {
            item { SettingsRow(stringResource(R.string.assistants_settings_entry), stringResource(R.string.settings_assistants_value), actions.onAssistants) }
        }
        item {
            SwitchRow(
                stringResource(R.string.sysd_suggestions_setting),
                stringResource(R.string.sysd_suggestions_setting_subtitle),
                ui.suggestionsOn,
                actions.onSuggestions,
            )
        }
        item {
            SettingsRow(stringResource(R.string.import_enter_code), stringResource(R.string.import_enter_code_subtitle), actions.onEnterCode)
        }
        item {
            SettingsRow(
                stringResource(R.string.health_check),
                stringResource(if (ui.healthBadge) R.string.settings_health_badge else R.string.settings_health_ok),
                actions.onHealth,
                alarm = ui.healthBadge,
            )
        }
        item {
            SwitchRow(
                stringResource(R.string.settings_parse_dates),
                stringResource(R.string.settings_parse_dates_subtitle),
                ui.parseDates,
                actions.onParseDates,
            )
        }
        item {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                Text(stringResource(R.string.week_starts_on), color = DoLook.Ink, style = MaterialTheme.typography.bodyLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    WeekStart.entries.forEach { start ->
                        FilterChip(
                            selected = ui.weekStart == start,
                            onClick = { actions.onWeekStart(start) },
                            label = {
                                Text(
                                    stringResource(
                                        when (start) {
                                            WeekStart.MONDAY -> R.string.week_start_monday
                                            WeekStart.SATURDAY -> R.string.week_start_saturday
                                            WeekStart.SUNDAY -> R.string.week_start_sunday
                                        },
                                    ),
                                )
                            },
                            modifier = Modifier.heightIn(min = DoLook.MinTouch),
                        )
                    }
                }
            }
        }

        item { SectionHeading(stringResource(R.string.settings_your_data)) }
        item { SettingsRow(stringResource(R.string.backup), stringResource(R.string.settings_backup_value), actions.onBackup) }
        item { SettingsRow(stringResource(R.string.settings_about), null, actions.onAbout) }
        item {
            TextButton(onClick = actions.onRestorePrompts, modifier = Modifier.padding(horizontal = 8.dp).heightIn(min = DoLook.MinTouch)) {
                Text(stringResource(R.string.restore_prompts))
            }
        }
        item { Spacer(Modifier.padding(24.dp)) }
    }
}

@Composable
fun SettingsRow(title: String, value: String?, onClick: () -> Unit, alarm: Boolean = false) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = DoLook.MinTouch)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(title, color = DoLook.Ink, style = MaterialTheme.typography.bodyLarge)
        if (value != null) Text(value, color = if (alarm) DoLook.Alarm else DoLook.Secondary, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
fun SwitchRow(title: String, subtitle: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = DoLook.MinTouch)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, color = DoLook.Ink, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) Text(subtitle, color = DoLook.Secondary, style = MaterialTheme.typography.bodySmall)
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun PermissionRow(title: String, allowed: Boolean, onOpen: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = DoLook.Ink, style = MaterialTheme.typography.bodyMedium)
            Text(
                stringResource(if (allowed) R.string.alert_allowed else R.string.alert_missing),
                color = if (allowed) DoLook.Secondary else DoLook.Alarm,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        val said = stringResource(R.string.settings_open_named, title)
        TextButton(onClick = onOpen, modifier = Modifier.heightIn(min = DoLook.MinTouch).semantics { contentDescription = said }) {
            Text(stringResource(R.string.alert_open))
        }
    }
}

/** A sub-screen of Settings with a Back button. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubScreen(title: String, onBack: () -> Unit, content: @Composable () -> Unit) {
    Scaffold(
        containerColor = DoLook.Ground,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = DoLook.Ground),
                title = { Text(title, modifier = Modifier.semantics { heading() }) },
                navigationIcon = {
                    TextButton(onClick = onBack, modifier = Modifier.heightIn(min = DoLook.MinTouch)) { Text(stringResource(R.string.back)) }
                },
            )
        },
    ) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize()) { content() }
    }
}

/** Quiet hours, with "Loud also pauses" (stored as criticalPauses). */
@Composable
fun QuietHoursScreen(
    quiet: QuietConfig,
    onBack: () -> Unit,
    onEnabled: (Boolean) -> Unit,
    onStart: (Int) -> Boolean,
    onEnd: (Int) -> Boolean,
    onLoudPauses: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    var picking by remember { mutableStateOf<String?>(null) }
    var rejected by remember { mutableStateOf(false) }
    SubScreen(stringResource(R.string.quiet_hours), onBack) {
        Column(modifier = Modifier.padding(vertical = 8.dp)) {
            Text(stringResource(R.string.quiet_caption), color = DoLook.Secondary, modifier = Modifier.padding(horizontal = 16.dp))
            SwitchRow(stringResource(R.string.quiet_hours), null, quiet.enabled, onEnabled)
            SettingsRow(stringResource(R.string.quiet_starts), formatQuietMinute(context, quiet.startMinute), { rejected = false; picking = "start" })
            SettingsRow(stringResource(R.string.quiet_ends), formatQuietMinute(context, quiet.endMinute), { rejected = false; picking = "end" })
            if (rejected) Text(stringResource(R.string.quiet_same), color = DoLook.Alarm, modifier = Modifier.padding(horizontal = 16.dp))
            SwitchRow(stringResource(R.string.quiet_critical), stringResource(R.string.quiet_critical_subtitle), quiet.criticalPauses, onLoudPauses)
        }
    }
    val which = picking
    if (which != null) {
        QuietMinuteDialog(
            title = stringResource(if (which == "start") R.string.quiet_starts else R.string.quiet_ends),
            minute = if (which == "start") quiet.startMinute else quiet.endMinute,
            is24Hour = rememberIs24Hour(),
            rejected = rejected,
            onDismiss = {
                rejected = false
                picking = null
            },
            onSave = { minute ->
                rejected = !(if (which == "start") onStart(minute) else onEnd(minute))
                // Keep the dialog open on a refusal so the reason shows where the user is looking.
                if (!rejected) picking = null
            },
        )
    }
}

/** The three choices behind the notification's Later... (Spec 2's snooze options). */
@Composable
fun LaterOptionsScreen(options: List<SnoozeOption>, onBack: () -> Unit, onSave: (Int, SnoozeOption) -> Unit) {
    var editing by remember { mutableStateOf<Int?>(null) }
    SubScreen(stringResource(R.string.settings_later_options), onBack) {
        Column(modifier = Modifier.padding(vertical = 8.dp)) {
            Text(stringResource(R.string.later_options_caption), color = DoLook.Secondary, modifier = Modifier.padding(horizontal = 16.dp))
            options.forEachIndexed { index, option ->
                SettingsRow(stringResource(R.string.later_option_row, index + 1), SnoozeLabels.format(option), { editing = index })
            }
        }
    }
    val index = editing
    if (index != null && index in options.indices) {
        SnoozeOptionDialog(
            option = options[index],
            onDismiss = { editing = null },
            onSave = { option ->
                onSave(index, option)
                editing = null
            },
        )
    }
}

/** Spec 3's customisation, reworded as Time shortcuts. Only the shortcuts shown on Add are listed. */
@Composable
fun TimeShortcutsScreen(
    slots: List<QuickTimeSlot>,
    postpone: PostponeMode,
    onBack: () -> Unit,
    onSlot: (Int, QuickTimeSlot) -> Unit,
    onPostpone: (PostponeMode) -> Unit,
) {
    var editing by remember { mutableStateOf<Int?>(null) }
    val is24Hour = rememberIs24Hour()
    val locale = deviceLocale()
    SubScreen(stringResource(R.string.settings_time_shortcuts), onBack) {
        LazyColumn(modifier = Modifier.padding(vertical = 8.dp)) {
            item { Text(stringResource(R.string.shortcuts_caption), color = DoLook.Secondary, modifier = Modifier.padding(horizontal = 16.dp)) }
            items(QuickTimes.SHOWN_COUNT.coerceAtMost(slots.size)) { index ->
                SettingsRow(stringResource(R.string.shortcut_row, index + 1), QuickTimes.label(slots[index], is24Hour, locale), { editing = index })
            }
            item {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Text(stringResource(R.string.shortcuts_overdue_title), color = DoLook.Ink, style = MaterialTheme.typography.bodyLarge)
                    Text(stringResource(R.string.shortcuts_overdue_subtitle), color = DoLook.Secondary, style = MaterialTheme.typography.bodySmall)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PostponeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = postpone == mode,
                                onClick = { onPostpone(mode) },
                                label = {
                                    Text(
                                        stringResource(
                                            when (mode) {
                                                PostponeMode.AUTO -> R.string.shortcuts_overdue_auto
                                                PostponeMode.FROM_DUE -> R.string.shortcuts_overdue_from_due
                                                PostponeMode.FROM_NOW -> R.string.shortcuts_overdue_from_now
                                            },
                                        ),
                                    )
                                },
                                modifier = Modifier.heightIn(min = DoLook.MinTouch),
                            )
                        }
                    }
                }
            }
        }
    }
    val index = editing
    if (index != null && index in slots.indices) {
        ShortcutDialog(
            index = index,
            slot = slots[index],
            is24Hour = is24Hour,
            onDismiss = { editing = null },
            onSave = { slot ->
                onSlot(index, slot)
                editing = null
            },
        )
    }
}

@Composable
fun AboutScreen(version: String, onBack: () -> Unit) {
    SubScreen(stringResource(R.string.settings_about), onBack) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineSmall, color = DoLook.Ink)
            Text(stringResource(R.string.about_version, version), color = DoLook.Secondary)
            Text(stringResource(R.string.about_body), color = DoLook.Ink)
        }
    }
}

private val atAnchors = listOf(
    ShortcutAnchor.DRAFT,
    ShortcutAnchor.TODAY,
    ShortcutAnchor.TOMORROW,
    ShortcutAnchor.MONDAY,
    ShortcutAnchor.TUESDAY,
    ShortcutAnchor.WEDNESDAY,
    ShortcutAnchor.THURSDAY,
    ShortcutAnchor.FRIDAY,
    ShortcutAnchor.SATURDAY,
    ShortcutAnchor.SUNDAY,
    ShortcutAnchor.NEXT_WEEK,
)

@Composable
private fun anchorLabel(anchor: ShortcutAnchor): String = when (anchor) {
    ShortcutAnchor.DRAFT -> stringResource(R.string.anchor_its_date)
    ShortcutAnchor.TODAY -> stringResource(R.string.anchor_today)
    ShortcutAnchor.TOMORROW -> stringResource(R.string.anchor_tomorrow)
    ShortcutAnchor.NEXT_WEEK -> stringResource(R.string.anchor_next_week)
    ShortcutAnchor.NOW -> stringResource(R.string.shortcut_from_now)
    else -> anchor.weekday!!.name.lowercase().replaceFirstChar { it.uppercase() }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ShortcutDialog(
    index: Int,
    slot: QuickTimeSlot,
    is24Hour: Boolean,
    onDismiss: () -> Unit,
    onSave: (QuickTimeSlot) -> Unit,
) {
    var kind by remember(slot) { mutableStateOf(slot.kind) }
    var anchor by remember(slot) { mutableStateOf(slot.anchor) }
    var negative by remember(slot) { mutableStateOf(slot.kind == SnoozeKind.FROM_NOW && slot.amount < 0) }
    var amountText by remember(slot) { mutableStateOf(if (slot.kind == SnoozeKind.FROM_NOW) abs(slot.amount).toString() else "1") }
    var unit by remember(slot) { mutableStateOf(if (slot.kind == SnoozeKind.FROM_NOW) slot.unit else QuickTimeUnit.HOUR) }
    var atMinutes by remember(slot) { mutableIntStateOf(if (slot.kind == SnoozeKind.AT_TIME) slot.amount else 9 * 60) }
    var showTime by remember { mutableStateOf(false) }
    val magnitude = amountText.toIntOrNull()
    val draft = when (kind) {
        SnoozeKind.AT_TIME -> QuickTimeSlot.orNull(
            SnoozeKind.AT_TIME,
            atMinutes,
            QuickTimeUnit.MINUTE,
            if (anchor == ShortcutAnchor.NOW) ShortcutAnchor.TODAY else anchor,
        )
        SnoozeKind.FROM_NOW -> magnitude?.let { count ->
            val fromNow = anchor == ShortcutAnchor.NOW
            QuickTimeSlot.orNull(
                SnoozeKind.FROM_NOW,
                if (negative && !fromNow) -count else count,
                unit,
                if (fromNow) ShortcutAnchor.NOW else ShortcutAnchor.DRAFT,
            )
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.shortcut_row, index + 1)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.heightIn(max = 480.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = kind == SnoozeKind.AT_TIME,
                        onClick = {
                            kind = SnoozeKind.AT_TIME
                            if (anchor == ShortcutAnchor.NOW) anchor = ShortcutAnchor.TODAY
                        },
                        label = { Text(stringResource(R.string.shortcut_kind_at)) },
                    )
                    FilterChip(
                        selected = kind == SnoozeKind.FROM_NOW,
                        onClick = {
                            kind = SnoozeKind.FROM_NOW
                            if (anchor != ShortcutAnchor.DRAFT) anchor = ShortcutAnchor.NOW
                        },
                        label = { Text(stringResource(R.string.shortcut_kind_after)) },
                    )
                }
                if (kind == SnoozeKind.AT_TIME) {
                    TextButton(onClick = { showTime = true }) {
                        Text(QuickTimes.shortTime(atMinutes, is24Hour, deviceLocale()))
                    }
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        atAnchors.forEach { choice ->
                            FilterChip(selected = anchor == choice, onClick = { anchor = choice }, label = { Text(anchorLabel(choice)) })
                        }
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = anchor == ShortcutAnchor.NOW, onClick = { anchor = ShortcutAnchor.NOW }, label = { Text(stringResource(R.string.shortcut_from_now)) })
                        FilterChip(selected = anchor == ShortcutAnchor.DRAFT, onClick = { anchor = ShortcutAnchor.DRAFT }, label = { Text(stringResource(R.string.shortcut_added_to_time)) })
                    }
                    if (anchor == ShortcutAnchor.DRAFT) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(selected = !negative, onClick = { negative = false }, label = { Text(stringResource(R.string.shortcut_later)) })
                            FilterChip(selected = negative, onClick = { negative = true }, label = { Text(stringResource(R.string.shortcut_earlier)) })
                        }
                    }
                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { amountText = it.filter { char -> char.isDigit() }.take(6) },
                        label = { Text(stringResource(R.string.shortcut_amount)) },
                        supportingText = { if (magnitude == 0) Text(stringResource(R.string.shortcut_amount_zero)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                    )
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        QuickTimeUnit.entries.forEach { choice ->
                            FilterChip(selected = unit == choice, onClick = { unit = choice }, label = { Text(unitWord(choice)) })
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { draft?.let(onSave) }, enabled = draft != null && draft.isValid()) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
    if (showTime) {
        val state = rememberTimePickerState(initialHour = atMinutes / 60, initialMinute = atMinutes % 60, is24Hour = is24Hour)
        AlertDialog(
            onDismissRequest = { showTime = false },
            confirmButton = {
                TextButton(onClick = {
                    atMinutes = state.hour * 60 + state.minute
                    showTime = false
                }) { Text(stringResource(R.string.ok)) }
            },
            dismissButton = { TextButton(onClick = { showTime = false }) { Text(stringResource(R.string.cancel)) } },
            text = { TimePicker(state = state) },
        )
    }
}

@Composable
private fun unitWord(unit: QuickTimeUnit): String = stringResource(
    when (unit) {
        QuickTimeUnit.MINUTE -> R.string.unit_minutes
        QuickTimeUnit.HOUR -> R.string.unit_hours
        QuickTimeUnit.DAY -> R.string.unit_days
        QuickTimeUnit.WEEK -> R.string.unit_weeks
    },
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SnoozeOptionDialog(
    option: SnoozeOption,
    onDismiss: () -> Unit,
    onSave: (SnoozeOption) -> Unit,
) {
    var kind by remember(option) { mutableStateOf(option.kind) }
    var minutesText by remember(option) {
        mutableStateOf(if (option.kind == SnoozeKind.FROM_NOW) option.value.toString() else "60")
    }
    var atHour by remember(option) { mutableIntStateOf(if (option.kind == SnoozeKind.AT_TIME) option.value / 60 else 9) }
    var atMinute by remember(option) { mutableIntStateOf(if (option.kind == SnoozeKind.AT_TIME) option.value % 60 else 0) }
    var showTime by remember { mutableStateOf(false) }
    val fromNowMinutes = minutesText.toIntOrNull()?.takeIf { it in 0..999_999 }
    val draft = when (kind) {
        SnoozeKind.FROM_NOW -> fromNowMinutes?.let { SnoozeOption(kind, it) }
        SnoozeKind.AT_TIME -> SnoozeOption(kind, atHour * 60 + atMinute)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_later_options)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = kind == SnoozeKind.FROM_NOW, onClick = { kind = SnoozeKind.FROM_NOW }, label = { Text(stringResource(R.string.snooze_from_now)) })
                    FilterChip(selected = kind == SnoozeKind.AT_TIME, onClick = { kind = SnoozeKind.AT_TIME }, label = { Text(stringResource(R.string.snooze_at_time)) })
                }
                if (kind == SnoozeKind.FROM_NOW) {
                    OutlinedTextField(
                        value = minutesText,
                        onValueChange = { minutesText = it.filter { char -> char.isDigit() }.take(6) },
                        label = { Text(stringResource(R.string.snooze_minutes_label)) },
                        supportingText = { Text(stringResource(R.string.snooze_minutes_hint)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                    )
                } else {
                    TextButton(onClick = { showTime = true }) { Text(SnoozeLabels.atTime(atHour * 60 + atMinute)) }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { draft?.let(onSave) }, enabled = draft != null && draft.isValid()) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
    if (showTime) {
        val state = rememberTimePickerState(initialHour = atHour, initialMinute = atMinute, is24Hour = false)
        AlertDialog(
            onDismissRequest = { showTime = false },
            confirmButton = {
                TextButton(onClick = {
                    atHour = state.hour
                    atMinute = state.minute
                    showTime = false
                }) { Text(stringResource(R.string.ok)) }
            },
            dismissButton = { TextButton(onClick = { showTime = false }) { Text(stringResource(R.string.cancel)) } },
            text = { TimePicker(state = state) },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QuietMinuteDialog(
    title: String,
    minute: Int,
    is24Hour: Boolean,
    rejected: Boolean,
    onDismiss: () -> Unit,
    onSave: (Int) -> Unit,
) {
    val state = rememberTimePickerState(initialHour = minute / 60, initialMinute = minute % 60, is24Hour = is24Hour)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                TimePicker(state = state)
                if (rejected) Text(stringResource(R.string.quiet_same), color = DoLook.Alarm)
            }
        },
        confirmButton = { TextButton(onClick = { onSave(state.hour * 60 + state.minute) }) { Text(stringResource(R.string.ok)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

internal fun formatQuietMinute(context: android.content.Context, minute: Int): String {
    val safe = minute.coerceIn(0, QuietHours.MINUTES_PER_DAY - 1)
    val calendar = Calendar.getInstance()
    calendar.set(Calendar.HOUR_OF_DAY, safe / 60)
    calendar.set(Calendar.MINUTE, safe % 60)
    calendar.set(Calendar.SECOND, 0)
    calendar.set(Calendar.MILLISECOND, 0)
    return DateFormat.getTimeFormat(context).format(calendar.time)
}

internal fun openSettings(context: android.content.Context, intent: Intent) {
    try {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    } catch (error: Exception) {
        DoAlarmLog.handlingFailed(id = -1, error)
    }
}
