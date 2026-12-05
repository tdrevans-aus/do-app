package com.evansappstudio.doapp.ui

import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.evansappstudio.doapp.R
import com.evansappstudio.doapp.alarm.QuickTimes
import com.evansappstudio.doapp.alarm.RepeatText
import com.evansappstudio.doapp.data.Reminder
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Spec 14: the shell for the four tabs. [onAdd] null hides the floating Add button
 * (it shows on Today and All only).
 */
@Composable
fun HomeScaffold(
    tab: DoTab,
    onTab: (DoTab) -> Unit,
    onAdd: (() -> Unit)?,
    settingsBadge: Boolean = false,
    snackbar: SnackbarHostState? = null,
    content: @Composable (PaddingValues) -> Unit,
) {
    Scaffold(
        containerColor = DoLook.Ground,
        bottomBar = { DoTabs(tab, settingsBadge, onTab) },
        snackbarHost = { if (snackbar != null) SnackbarHost(snackbar) },
        floatingActionButton = {
            if (onAdd != null) {
                ExtendedFloatingActionButton(
                    onClick = onAdd,
                    containerColor = DoLook.Ink,
                    contentColor = DoLook.Ground,
                    modifier = Modifier.heightIn(min = DoLook.MinTouch),
                ) { Text(stringResource(R.string.add_button)) }
            }
        },
        content = content,
    )
}

@Composable
fun ScreenHeading(title: String, subtitle: String? = null) {
    Column(
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            title,
            style = MaterialTheme.typography.headlineSmall,
            color = DoLook.Ink,
            modifier = Modifier.semantics { heading() },
        )
        if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = DoLook.Secondary)
    }
}

@Composable
fun SectionHeading(text: String, alarm: Boolean = false) {
    Text(
        text = text,
        color = if (alarm) DoLook.Alarm else DoLook.Secondary,
        style = MaterialTheme.typography.titleSmall,
        modifier = Modifier
            .padding(start = 16.dp, end = 16.dp, top = 12.dp)
            .semantics { heading() },
    )
}

/** A red banner for a missing permission, with a real button. */
@Composable
fun PermissionBanner(message: String, button: String, onClick: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        color = DoLook.Surface,
        shape = RoundedCornerShape(12.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, DoLook.Alarm),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(text = message, color = DoLook.Ink, style = MaterialTheme.typography.bodyMedium)
            TextButton(onClick = onClick, modifier = Modifier.heightIn(min = DoLook.MinTouch)) {
                Text(button, color = DoLook.Alarm)
            }
        }
    }
}

/**
 * Spec 14, Today (design screen 5), as polished by Spec 14b: Now, then the one Stuff You
 * Should Do card, then Later today and the next thing Coming up. Every row shows its source and one-tap Done.
 */
@Composable
fun TodayScreen(
    reminders: List<Reminder>,
    now: Long,
    zone: ZoneId,
    is24Hour: Boolean,
    onOpen: (Long) -> Unit,
    onDone: (Long) -> Unit,
    padding: PaddingValues = PaddingValues(),
    onDelete: ((Reminder) -> Unit)? = null,
    banners: LazyListScope.() -> Unit = {},
    card: (@Composable () -> Unit)? = null,
) {
    val groups = remember(reminders, now, zone) { TodayGroups.of(reminders, now, zone) }
    var nowExpanded by rememberSaveable { mutableStateOf(false) }
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(padding),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        item { ScreenHeading(stringResource(R.string.tab_today)) }
        banners()
        if (groups.now.isNotEmpty()) {
            // Spec 14b: "Now" with no count and no red. Red stays on the rows that are nagging.
            val fold = NowFold.of(groups.now, now, expanded = nowExpanded)
            item(key = "h-now") { SectionHeading(stringResource(R.string.today_now)) }
            items(fold.shown, key = { it.id }) { ReminderRow(it, now, zone, is24Hour, onOpen, onDone, onDelete, Modifier.animateItem(fadeOutSpec = tween(TICK_LEAVE_MS))) }
            if (fold.folded.isNotEmpty()) {
                item(key = "now-more") {
                    val more = pluralStringResource(R.plurals.today_more_open, fold.folded.size, fold.folded.size)
                    TextButton(
                        onClick = { nowExpanded = true },
                        modifier = Modifier.padding(horizontal = 8.dp).heightIn(min = DoLook.MinTouch),
                    ) { Text(more, color = DoLook.Ink) }
                }
            }
        }
        if (card != null) item(key = "sysd-card") { card() }
        if (groups.laterToday.isNotEmpty()) {
            item(key = "h-later") { SectionHeading(stringResource(R.string.today_later)) }
            items(groups.laterToday, key = { it.id }) { ReminderRow(it, now, zone, is24Hour, onOpen, onDone, onDelete, Modifier.animateItem(fadeOutSpec = tween(TICK_LEAVE_MS))) }
        }
        if (groups.comingUp.isNotEmpty()) {
            item(key = "h-coming") { SectionHeading(stringResource(R.string.today_coming_up)) }
            items(groups.comingUp, key = { it.id }) { ReminderRow(it, now, zone, is24Hour, onOpen, onDone, onDelete, Modifier.animateItem(fadeOutSpec = tween(TICK_LEAVE_MS))) }
        }
        if (groups.noneDueToday) {
            item {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(stringResource(R.string.today_empty), color = DoLook.Secondary)
                    // Coming up (above) already names the next reminder, so no "Next:" line repeats it.
                }
            }
        }
        item { Spacer(Modifier.padding(40.dp)) }
    }
}

/** Spec 14, All (design screen 10). */
@Composable
fun AllScreen(
    reminders: List<Reminder>,
    filter: AllFilter,
    onFilter: (AllFilter) -> Unit,
    query: String,
    onQuery: (String) -> Unit,
    free: Pair<Int, Int>?,
    onFree: () -> Unit,
    now: Long,
    zone: ZoneId,
    is24Hour: Boolean,
    onOpen: (Long) -> Unit,
    onDone: (Long) -> Unit,
    padding: PaddingValues = PaddingValues(),
    onDelete: ((Reminder) -> Unit)? = null,
) {
    val shown = remember(reminders, filter, query) { AllList.filter(reminders, filter, query) }
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(padding),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        item { ScreenHeading(stringResource(R.string.tab_all)) }
        if (free != null) {
            item {
                val text = stringResource(R.string.all_free_indicator, free.first, free.second)
                val hint = stringResource(R.string.all_free_hint)
                TextButton(
                    onClick = onFree,
                    modifier = Modifier
                        .padding(horizontal = 8.dp)
                        .heightIn(min = DoLook.MinTouch)
                        .semantics { contentDescription = "$text. $hint" },
                ) { Text(text, color = if (free.first >= free.second) DoLook.Alarm else DoLook.Ink) }
            }
        }
        item {
            OutlinedTextField(
                value = query,
                onValueChange = onQuery,
                label = { Text(stringResource(R.string.all_search)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            )
        }
        item {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AllFilter.entries.forEach { choice ->
                    FilterChip(
                        selected = filter == choice,
                        onClick = { onFilter(choice) },
                        label = { Text(filterLabel(choice)) },
                        modifier = Modifier.heightIn(min = DoLook.MinTouch),
                    )
                }
            }
        }
        if (shown.isEmpty()) {
            item { Text(stringResource(R.string.all_empty), color = DoLook.Secondary, modifier = Modifier.padding(16.dp)) }
        }
        items(shown, key = { it.id }) { ReminderRow(it, now, zone, is24Hour, onOpen, onDone, onDelete, Modifier.animateItem(fadeOutSpec = tween(TICK_LEAVE_MS))) }
        item { Spacer(Modifier.padding(40.dp)) }
    }
}

@Composable
fun filterLabel(filter: AllFilter): String = stringResource(
    when (filter) {
        AllFilter.ACTIVE -> R.string.filter_active
        AllFilter.REPEATING -> R.string.filter_repeating
        AllFilter.CATALOGUE -> R.string.filter_catalogue
        AllFilter.ASSISTANT -> R.string.filter_assistant
        AllFilter.DONE -> R.string.filter_done
    },
)

/**
 * One reminder row. With [onDelete], swiping the row left deletes it (the caller shows
 * the Undo snackbar) and swiping an open reminder right marks it done. TalkBack users get
 * "Delete" as an action instead of the swipe; Done is already the row's Done button.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReminderRow(
    reminder: Reminder,
    now: Long,
    zone: ZoneId,
    is24Hour: Boolean,
    onOpen: (Long) -> Unit,
    onDone: (Long) -> Unit,
    onDelete: ((Reminder) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    if (onDelete == null) {
        ReminderRowCard(reminder, now, zone, is24Hour, onOpen, onDone, modifier)
        return
    }
    val deleteSaid = stringResource(R.string.row_delete_named, reminder.title)
    // Fresh state once Done lands, so a row that stays listed (All, Done filter) slides back in.
    val state = androidx.compose.runtime.key(reminder.isDone) { rememberSwipeToDismissBoxState() }
    SwipeToDismissBox(
        state = state,
        enableDismissFromStartToEnd = !reminder.isDone,
        backgroundContent = {
            if (state.dismissDirection == SwipeToDismissBoxValue.StartToEnd) DoneSwipeBackground() else DeleteSwipeBackground()
        },
        onDismiss = { value ->
            when (value) {
                SwipeToDismissBoxValue.EndToStart -> onDelete(reminder)
                SwipeToDismissBoxValue.StartToEnd -> onDone(reminder.id)
                SwipeToDismissBoxValue.Settled -> Unit
            }
        },
        modifier = modifier.semantics {
            customActions = listOf(CustomAccessibilityAction(deleteSaid) { onDelete(reminder); true })
        },
    ) {
        ReminderRowCard(reminder, now, zone, is24Hour, onOpen, onDone)
    }
}

/** Red strip with a dustbin, revealed as the row slides left. */
@Composable
private fun DeleteSwipeBackground() {
    Box(
        contentAlignment = Alignment.CenterEnd,
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 2.dp)
            .background(DoLook.Alarm, RoundedCornerShape(12.dp))
            .padding(end = 20.dp),
    ) {
        Icon(painterResource(R.drawable.ic_delete), contentDescription = null, tint = Color.White)
    }
}

/** Dark strip with a tick, revealed as the row slides right. */
@Composable
private fun DoneSwipeBackground() {
    Box(
        contentAlignment = Alignment.CenterStart,
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 2.dp)
            .background(DoLook.Ink, RoundedCornerShape(12.dp))
            .padding(start = 20.dp),
    ) {
        Text("✓", color = DoLook.Surface, style = MaterialTheme.typography.titleLarge)
    }
}

/** Title, when, source chip, repeat mark, nagging line, one-tap Done. */
@Composable
private fun ReminderRowCard(
    reminder: Reminder,
    now: Long,
    zone: ZoneId,
    is24Hour: Boolean,
    onOpen: (Long) -> Unit,
    onDone: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val locale = deviceLocale()
    val nagging = isNagging(reminder, now)
    val whenText = if (reminder.isDone) {
        stringResource(R.string.row_done_at, whenLine(reminder.doneAt ?: reminder.updatedAt, now, zone, is24Hour, locale))
    } else {
        whenLine(reminder.dueAt, now, zone, is24Hour, locale)
    }
    val openLabel = stringResource(R.string.row_open)
    Surface(
        color = DoLook.Surface,
        shape = RoundedCornerShape(12.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, if (nagging) DoLook.Alarm else DoLook.Line),
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.heightIn(min = 64.dp)) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clickable(role = Role.Button, onClickLabel = openLabel) { onOpen(reminder.id) }
                    .padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    reminder.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (reminder.isDone) DoLook.Secondary else DoLook.Ink,
                    textDecoration = if (reminder.isDone) TextDecoration.LineThrough else null,
                )
                Text(
                    whenText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = DoLook.Secondary,
                )
                val rule = reminder.repeatRule()
                if (hasSourceChip(reminder.source, reminder.catalogueJob) || rule != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        SourceChip(reminder.source, reminder.catalogueJob)
                        if (rule != null) {
                            val repeats = RepeatText.describe(rule, reminder.dueAt, zone, is24Hour, locale)
                            val said = stringResource(R.string.row_repeats, repeats)
                            Text(
                                "↻",
                                color = DoLook.Secondary,
                                style = MaterialTheme.typography.titleSmall,
                                modifier = Modifier.semantics { contentDescription = said },
                            )
                        }
                    }
                }
                if (nagging) {
                    Text(
                        stringResource(R.string.row_nagging, reminder.nagMinutes ?: 0),
                        color = DoLook.Alarm,
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
            // Spec 19: the photo, small. Tap for full size. Nothing is drawn when the file is gone.
            PhotoThumb(reminder.photoName, reminder.title, modifier = Modifier.padding(end = 8.dp))
            if (!reminder.isDone) {
                // Reset if this row comes back open after Done (Undo or a repeat
                // advancing to the next due), so the button is fresh.
                androidx.compose.runtime.key(reminder.id, reminder.isDone, reminder.dueAt) {
                    DoneButton(
                        title = reminder.title,
                        onDone = { onDone(reminder.id) },
                        modifier = Modifier.padding(end = 12.dp),
                    )
                }
            } else {
                Spacer(Modifier.width(12.dp))
                val doneState = stringResource(R.string.filter_done)
                Text(
                    "✓",
                    color = DoLook.Secondary,
                    modifier = Modifier.padding(end = 16.dp).semantics { stateDescription = doneState },
                )
            }
        }
    }
}

/** "Today 4 pm", "Tomorrow 9 am", "Yesterday 3:15 pm", "Tue 2 Dec, 9 am". Never "overdue" or "late". */
fun whenLine(at: Long, now: Long, zone: ZoneId, is24Hour: Boolean, locale: Locale): String {
    val zoned = Instant.ofEpochMilli(at).atZone(zone)
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val time = QuickTimes.shortTime(zoned.hour * 60 + zoned.minute, is24Hour, locale)
    val date = zoned.toLocalDate()
    val day = when (date) {
        today -> "Today"
        today.plusDays(1) -> "Tomorrow"
        today.minusDays(1) -> "Yesterday"
        else -> DateTimeFormatter.ofPattern(if (date.year == today.year) "EEE d MMM" else "EEE d MMM yyyy", locale).format(zoned) + ","
    }
    return "$day $time"
}

/** Day label for "Next: <title>, <day>" on the Today empty state. */
fun nextDueDay(at: Long, now: Long, zone: ZoneId, locale: Locale): String {
    val date = Instant.ofEpochMilli(at).atZone(zone).toLocalDate()
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    return when {
        date == today.plusDays(1) -> "Tomorrow"
        date.isAfter(today) && !date.isAfter(today.plusDays(6)) -> DateTimeFormatter.ofPattern("EEEE", locale).format(date)
        else -> DateTimeFormatter.ofPattern(if (date.year == today.year) "EEE d MMM" else "EEE d MMM yyyy", locale).format(date)
    }
}
