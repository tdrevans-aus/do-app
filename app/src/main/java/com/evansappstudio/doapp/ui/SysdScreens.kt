package com.evansappstudio.doapp.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.AlertDialog
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.StateFlow
import com.evansappstudio.doapp.R
import com.evansappstudio.doapp.alarm.ReminderCategory
import com.evansappstudio.doapp.catalogue.CardKind
import com.evansappstudio.doapp.catalogue.CatalogueInterval
import com.evansappstudio.doapp.catalogue.IntervalChoice
import com.evansappstudio.doapp.catalogue.KeywordMatch
import com.evansappstudio.doapp.catalogue.LocalItem
import com.evansappstudio.doapp.catalogue.Picks
import com.evansappstudio.doapp.catalogue.PlannedAdd
import com.evansappstudio.doapp.catalogue.Frequency
import com.evansappstudio.doapp.catalogue.FrequencyChoice
import com.evansappstudio.doapp.catalogue.TopicSources
import com.evansappstudio.doapp.catalogue.SuggestionCard
import com.evansappstudio.doapp.catalogue.TopicLine
import com.evansappstudio.doapp.catalogue.Topics
import com.evansappstudio.doapp.data.RepeatFrom
import com.evansappstudio.doapp.data.RepeatUnit
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

// --- Shared pieces -------------------------------------------------------------

@Composable
fun areaLabel(area: String): String = stringResource(
    when (area) {
        "home" -> R.string.sysd_area_home
        "renter" -> R.string.sysd_area_renter
        "car" -> R.string.sysd_area_car
        "kids" -> R.string.sysd_area_kids
        "pets" -> R.string.sysd_area_pets
        "health" -> R.string.sysd_area_health
        "money" -> R.string.sysd_area_money
        else -> R.string.sysd_area_digital
    },
)

@Composable
fun intervalText(item: LocalItem): String {
    val every = item.interval.every
    val base = when (item.interval.unit) {
        RepeatUnit.DAY -> pluralStringResource(R.plurals.sysd_every_day, every, every)
        RepeatUnit.WEEK -> pluralStringResource(R.plurals.sysd_every_week, every, every)
        RepeatUnit.YEAR -> pluralStringResource(R.plurals.sysd_every_year, every, every)
        else -> pluralStringResource(R.plurals.sysd_every_month, every, every)
    }
    return if (item.item.repeatFrom == RepeatFrom.COMPLETION) {
        stringResource(R.string.sysd_from_completion, base)
    } else {
        stringResource(R.string.sysd_from_due, base)
    }
}

/** Spec 17: a row of the frequency table in words ("Every 3 months"), from the plurals. */
@Composable
fun frequencyLabel(frequency: Frequency): String = everyText(frequency.every, frequency.unit)

@Composable
private fun everyText(every: Int, unit: RepeatUnit): String = when (unit) {
    RepeatUnit.DAY -> pluralStringResource(R.plurals.sysd_every_day, every, every)
    RepeatUnit.WEEK -> pluralStringResource(R.plurals.sysd_every_week, every, every)
    RepeatUnit.YEAR -> pluralStringResource(R.plurals.sysd_every_year, every, every)
    else -> pluralStringResource(R.plurals.sysd_every_month, every, every)
}

/**
 * Spec 21: how often, as "Every [1 to 99] [days / weeks / months / years]". It starts on the
 * catalogue default, shown as Recommended. Any other interval, including one the job's
 * catalogue choices do not list, shows as it is, with "Recommended: every …" and Use
 * recommended. A one-off has no interval. Shown only once a row is ticked.
 */
@Composable
fun IntervalControl(item: LocalItem, chosen: String?, onChoose: (String) -> Unit, modifier: Modifier = Modifier) {
    if (item.item.oneOff) return
    val interval = IntervalChoice.current(item.item, chosen)
    val recommended = interval == item.item.interval
    val phrase = everyText(interval.every, interval.unit)
    val said = stringResource(R.string.sysd_how_often_named, phrase, item.title)
    val numberSaid = stringResource(R.string.sysd_interval_number, item.title)
    val unitSaid = stringResource(R.string.sysd_interval_unit, item.title)
    var text by remember(item.id) { mutableStateOf(interval.every.toString()) }
    var menu by remember(item.id) { mutableStateOf(false) }
    LaunchedEffect(interval.every) { text = interval.every.toString() }
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = DoLook.MinTouch).semantics { contentDescription = said },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(stringResource(R.string.sysd_every), style = MaterialTheme.typography.bodyMedium, color = DoLook.Ink)
            OutlinedTextField(
                value = text,
                onValueChange = { raw ->
                    val digits = raw.filter { it.isDigit() }.take(2)
                    text = digits
                    val n = digits.toIntOrNull()
                    if (n != null && n in IntervalChoice.MIN_EVERY..IntervalChoice.MAX_EVERY && n != interval.every) {
                        onChoose(IntervalChoice.stored(CatalogueInterval(n, interval.unit)))
                    }
                },
                modifier = Modifier
                    .width(88.dp)
                    .semantics { contentDescription = numberSaid }
                    .onFocusChanged { focus ->
                        if (!focus.isFocused) {
                            val n = text.toIntOrNull()
                            if (n == null || n !in IntervalChoice.MIN_EVERY..IntervalChoice.MAX_EVERY) text = interval.every.toString()
                        }
                    },
                textStyle = MaterialTheme.typography.bodyLarge,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
            Box {
                TextButton(
                    onClick = { menu = true },
                    modifier = Modifier.heightIn(min = DoLook.MinTouch).semantics { contentDescription = unitSaid },
                ) { Text(unitWord(interval.every, interval.unit)) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    IntervalChoice.UNITS.forEach { unit ->
                        DropdownMenuItem(
                            text = { Text(unitWord(interval.every, unit)) },
                            onClick = {
                                menu = false
                                if (unit != interval.unit) {
                                    onChoose(IntervalChoice.stored(CatalogueInterval(interval.every, unit)))
                                }
                            },
                        )
                    }
                }
            }
        }
        if (recommended) {
            Text(stringResource(R.string.sysd_recommended), style = MaterialTheme.typography.bodySmall, color = DoLook.Secondary)
        } else {
            val defaultPhrase = everyText(item.item.interval.every, item.item.interval.unit)
            val lower = defaultPhrase.replaceFirstChar { it.lowercase(Locale.US) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.sysd_recommended_every, lower),
                    style = MaterialTheme.typography.bodySmall,
                    color = DoLook.Secondary,
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    onClick = { onChoose(item.item.every ?: IntervalChoice.stored(item.item.interval)) },
                    modifier = Modifier.heightIn(min = DoLook.MinTouch),
                ) { Text(stringResource(R.string.sysd_use_recommended)) }
            }
        }
        FrequencyChoice.note(item.item, chosen)?.let { note ->
            Text(note, style = MaterialTheme.typography.bodySmall, color = DoLook.Secondary)
        }
    }
}

@Composable
private fun unitWord(every: Int, unit: RepeatUnit): String {
    val id = when (unit) {
        RepeatUnit.DAY -> R.plurals.sysd_unit_day
        RepeatUnit.WEEK -> R.plurals.sysd_unit_week
        RepeatUnit.YEAR -> R.plurals.sysd_unit_year
        else -> R.plurals.sysd_unit_month
    }
    return pluralStringResource(id, every)
}

/**
 * Spec 17 section A3: a topic's example sources, kept modest: a small "Sources" button that
 * opens the links and the "check your local ..." line. Nothing shows for a topic with none.
 */
@Composable
fun TopicSourcesLine(sources: TopicSources?, open: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    if (sources == null || (sources.sources.isEmpty() && sources.note.isEmpty())) return
    val uri = androidx.compose.ui.platform.LocalUriHandler.current
    val said = stringResource(if (open) R.string.sysd_sources_hide_named else R.string.sysd_sources_named, sources.name)
    Column(modifier = modifier) {
        TextButton(
            onClick = onToggle,
            modifier = Modifier.heightIn(min = DoLook.MinTouch).semantics { contentDescription = said },
            colors = ButtonDefaults.textButtonColors(contentColor = DoLook.Secondary),
        ) { Text(stringResource(R.string.sysd_sources), style = MaterialTheme.typography.bodySmall) }
        if (open) {
            sources.sources.forEach { link ->
                TextButton(
                    onClick = {
                        try {
                            uri.openUri(link.url)
                        } catch (error: Exception) {
                            // No browser: nothing happens.
                        }
                    },
                    modifier = Modifier.heightIn(min = DoLook.MinTouch),
                ) { Text(link.label, style = MaterialTheme.typography.bodySmall) }
            }
            if (sources.note.isNotEmpty()) {
                Text(sources.note, style = MaterialTheme.typography.bodySmall, color = DoLook.Secondary, modifier = Modifier.padding(horizontal = 12.dp))
            }
        }
    }
}

/**
 * The date a `needsDate` item is due, or for a one-off (Spec 11b) the date of the event it
 * reminds you about. [onPicked] gets null on cancel.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NeedsDateDialog(initial: LocalDate?, oneOff: Boolean = false, onPicked: (LocalDate?) -> Unit) {
    val today = LocalDate.now()
    val start = (initial?.takeIf { !it.isBefore(today) } ?: today.plusDays(1)).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    // A past date would start nagging at once, so the picker offers today onwards.
    val state = rememberDatePickerState(
        initialSelectedDateMillis = start,
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long): Boolean =
                !Instant.ofEpochMilli(utcTimeMillis).atZone(ZoneOffset.UTC).toLocalDate().isBefore(today)

            override fun isSelectableYear(year: Int): Boolean = year >= today.year
        },
    )
    DatePickerDialog(
        onDismissRequest = { onPicked(null) },
        confirmButton = {
            TextButton(onClick = {
                val millis = state.selectedDateMillis
                onPicked(millis?.let { Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }?.takeIf { !it.isBefore(today) })
            }) { Text(stringResource(R.string.ok)) }
        },
        dismissButton = {
            TextButton(onClick = { onPicked(null) }) { Text(stringResource(R.string.cancel)) }
        },
    ) {
        DatePicker(
            state = state,
            title = { Text(stringResource(if (oneOff) R.string.sysd_pick_event_date_title else R.string.sysd_pick_date_title), modifier = Modifier.padding(start = 24.dp, top = 16.dp)) },
        )
    }
}

private val dateFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM yyyy")

/** Title and, where asked, the why. Spec 21: never the interval (the Every control says how often). */
@Composable
private fun ItemText(item: LocalItem, showWhy: Boolean, modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(item.title, style = MaterialTheme.typography.titleSmall, color = DoLook.Ink)
        if (showWhy && item.why.isNotEmpty()) {
            Text(item.why, style = MaterialTheme.typography.bodySmall, color = DoLook.Secondary)
        }
    }
}

/**
 * Spec 15 and 11b: under a topic line with more than one job, "Show N more" (or "Hide jobs").
 * Select all / Clear is shown only when two or more jobs are visible. The count is computed.
 */
@Composable
private fun TopicActions(
    name: String,
    more: Int,
    open: Boolean,
    onToggle: () -> Unit,
    allSelected: Boolean,
    allEnabled: Boolean,
    onAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val toggleSaid = if (open) {
        stringResource(R.string.sysd_topic_hide_named, name)
    } else {
        pluralStringResource(R.plurals.sysd_topic_more_named, more, more, name)
    }
    val allLabel = stringResource(if (allSelected) R.string.sysd_clear else R.string.sysd_select_all)
    val allSaid = stringResource(if (allSelected) R.string.sysd_clear_named else R.string.sysd_select_all_named, name)
    val visible = if (open) more + 1 else 1
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        TextButton(
            onClick = onToggle,
            modifier = Modifier.heightIn(min = DoLook.MinTouch).semantics { contentDescription = toggleSaid },
        ) {
            Text(if (open) stringResource(R.string.sysd_topic_hide) else pluralStringResource(R.plurals.sysd_topic_more, more, more))
        }
        if (visible >= 2) {
            TextButton(
                onClick = onAll,
                enabled = allEnabled,
                modifier = Modifier.heightIn(min = DoLook.MinTouch).semantics { contentDescription = allSaid },
            ) { Text(allLabel) }
        }
    }
}

/** The topic's name over its lead, only when the topic has more than one job. */
@Composable
private fun TopicName(line: TopicLine, modifier: Modifier = Modifier) {
    if (line.others.isNotEmpty()) {
        // A heading, so TalkBack users can move from topic to topic (QA).
        Text(line.name, style = MaterialTheme.typography.labelMedium, color = DoLook.Secondary, modifier = modifier.semantics { heading() })
    }
}

/** Ids queued for a date, one dialog at a time (Spec 15 "Tick all" on step 4). */
internal fun queueOf(text: String): List<String> = text.split(',').filter { it.isNotEmpty() }

/** [ids] added to the end of a step 4 queue; a tap on one row never drops what "Tick all" queued. */
internal fun queued(text: String, ids: List<String>): String = (queueOf(text) + ids).distinct().joinToString(",")

/**
 * Spec 15 (after QA): jobs waiting for their date, asked one at a time. The app keeps one
 * in [SysdViewModel], so the questions outlive the Today card (which goes as soon as
 * anything is added) and a rotation; [DateQueueHost] shows them, outside the card.
 */
class DateQueue {
    /** A job waiting for its date, and the card it came from (null: the Catalogue tab). */
    data class Ask(val item: LocalItem, val kind: CardKind?)

    var pending by mutableStateOf(emptyList<Ask>())
        private set

    /** Adds [items] to the end; a job already waiting keeps its place. */
    fun ask(items: List<LocalItem>, kind: CardKind? = null) {
        val waiting = pending.map { it.item.id }.toSet()
        pending = pending + items.filter { it.id !in waiting }.distinctBy { it.id }.map { Ask(it, kind) }
    }

    /** The first job was answered (picked or cancelled). */
    fun answered() {
        pending = pending.drop(1)
    }

    /** True while the Unlock screen is open: no date question shows over the paywall. */
    var paused by mutableStateOf(false)
        private set

    fun pause() {
        paused = true
    }

    /** Questions show again (the Unlock screen closed, or the person bought Do Unlimited). */
    fun resume() {
        paused = false
    }

    /**
     * Leaving the paywall from Back or its keep button while questions wait. Spec 17 section E:
     * catalogue adds never open the paywall, so this only matters if it was open for another
     * reason; the questions wait behind it and their jobs are no longer asked about.
     */
    fun keepFree() {
        if (paused) pending = emptyList()
        paused = false
    }
}

/** Shows [queue]'s first job's date question; [onPicked] gets the job and its date (not on cancel). */
@Composable
fun DateQueueHost(queue: DateQueue, onPicked: (LocalItem, LocalDate, CardKind?) -> Unit) {
    if (queue.paused) return
    val ask = queue.pending.firstOrNull() ?: return
    androidx.compose.runtime.key(ask.item.id) {
        NeedsDateDialog(null, oneOff = ask.item.item.oneOff) { picked ->
            queue.answered()
            if (picked != null) onPicked(ask.item, picked, ask.kind)
        }
    }
}

@Composable
private fun StepHeader(step: Int, title: String, body: String) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.sysd_step, step), style = MaterialTheme.typography.labelMedium, color = DoLook.Secondary)
        Text(title, style = MaterialTheme.typography.headlineSmall, color = DoLook.Ink)
        Text(body, style = MaterialTheme.typography.bodyMedium, color = DoLook.Secondary)
    }
}

// --- First run, step 3 ---------------------------------------------------------

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AreasScreen(initial: Set<String>, onNext: (Set<String>) -> Unit, onSkip: () -> Unit, note: String? = null) {
    DoLookTheme {
        var picked by rememberSaveable { mutableStateOf(ReminderCategory.ALL.filter { it in initial }) }
        Scaffold(
            containerColor = DoLook.Ground,
            bottomBar = {
                Surface(color = DoLook.Ground) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        TextButton(onClick = onSkip, modifier = Modifier.heightIn(min = DoLook.MinTouch)) {
                            Text(stringResource(R.string.sysd_skip))
                        }
                        Spacer(Modifier.weight(1f))
                        Button(
                            onClick = { onNext(picked.toSet()) },
                            enabled = picked.isNotEmpty(),
                            modifier = Modifier.heightIn(min = DoLook.MinTouch),
                        ) { Text(stringResource(R.string.sysd_next)) }
                    }
                }
            },
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 24.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                StepHeader(3, stringResource(R.string.sysd_areas_title), stringResource(R.string.sysd_areas_body))
                // Spec 16: a website list with nothing to add came in place of these steps.
                if (note != null) Text(note, style = MaterialTheme.typography.bodyMedium, color = DoLook.Secondary)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    ReminderCategory.ALL.forEach { area ->
                        val on = area in picked
                        FilterChip(
                            selected = on,
                            onClick = { picked = if (on) picked - area else ReminderCategory.ALL.filter { it in picked || it == area } },
                            label = { Text(areaLabel(area), style = MaterialTheme.typography.bodyLarge) },
                            modifier = Modifier.heightIn(min = DoLook.MinTouch),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = DoLook.Ink,
                                selectedLabelColor = DoLook.Ground,
                                selectedLeadingIconColor = DoLook.Ground,
                            ),
                        )
                    }
                }
                Text(stringResource(R.string.sysd_privacy), style = MaterialTheme.typography.bodySmall, color = DoLook.Secondary)
            }
        }
    }
}

// --- First run, step 4 ---------------------------------------------------------

@Composable
fun PicksScreen(
    viewModel: SysdViewModel,
    onAdd: (plans: List<PlannedAdd>) -> Unit,
    onSkip: () -> Unit,
) {
    // The picks live in the view model, so rotation keeps them.
    LaunchedEffect(Unit) { viewModel.loadPicks() }
    val loaded = viewModel.picks.collectAsStateValue().value
    DoLookTheme {
        if (loaded == null) {
            Surface(color = DoLook.Ground, modifier = Modifier.fillMaxSize()) {}
        } else {
            PicksContent(viewModel, onAdd, onSkip)
        }
    }
}

@Composable
private fun PicksContent(
    viewModel: SysdViewModel,
    onAdd: (plans: List<PlannedAdd>) -> Unit,
    onSkip: () -> Unit,
) {
    val ticked = viewModel.pickTicks
    val dates = viewModel.pickDates
    val frequencies = viewModel.pickFrequencies
    val expanded = viewModel.pickExpanded
    // The dates still to ask for, comma-separated ids, first one showing.
    var askQueue by rememberSaveable { mutableStateOf("") }
    val items by viewModel.items.collectAsStateValue()
    val askDateFor = queueOf(askQueue).firstOrNull()?.let { id -> items.firstOrNull { it.id == id } }
    val areas by viewModel.areas.collectAsStateValue()
    val added by viewModel.added.collectAsStateValue()
    // Spec 15: one line per topic, each topic under one area only.
    val groups = remember(items, areas, added) { Picks.topicGroups(items, areas, added, ReminderCategory.ALL) }
    val topicOpen = viewModel.pickTopicOpen
    val chosen = groups.flatMap { (_, lines) -> lines.flatMap { it.items } }.filter { ticked[it.id] == true }
    val count = chosen.size

    Scaffold(
        containerColor = DoLook.Ground,
        bottomBar = {
            Surface(color = DoLook.Surface) {
                Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Spec 17 section E: catalogue jobs are always free, so no free-slot counter.
                    Text(
                        text = pluralStringResource(R.plurals.sysd_selected, count, count),
                        style = MaterialTheme.typography.bodyMedium,
                        color = DoLook.Secondary,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = onSkip, modifier = Modifier.heightIn(min = DoLook.MinTouch)) {
                            Text(stringResource(R.string.sysd_skip))
                        }
                        Spacer(Modifier.weight(1f))
                        if (count > 0) {
                            Button(
                                onClick = { onAdd(viewModel.plan(chosen, dates.toMap(), frequencies.toMap())) },
                                modifier = Modifier.heightIn(min = DoLook.MinTouch),
                            ) {
                                Text(pluralStringResource(R.plurals.sysd_add_n, count, count))
                            }
                        }
                    }
                }
            }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            item {
                Column(modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 24.dp)) {
                    StepHeader(4, stringResource(R.string.sysd_picks_title), stringResource(R.string.sysd_picks_body))
                }
            }
            if (groups.isEmpty()) {
                item {
                    Text(stringResource(R.string.sysd_no_items), modifier = Modifier.padding(16.dp), color = DoLook.Secondary)
                }
            }
            groups.forEach { (area, list) ->
                item(key = "area-$area") {
                    Text(
                        areaLabel(area),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp),
                    )
                }
                val open = expanded[area] == true
                val shown = if (open) list else list.take(Picks.SHOWN_PER_AREA)
                items(shown, key = { "topic-${it.topicId}" }) { line ->
                    PickTopicLine(
                        line = line,
                        ticked = ticked,
                        dates = dates,
                        open = topicOpen[line.topicId] == true,
                        onOpen = { topicOpen[line.topicId] = it },
                        onAskDates = { ids -> askQueue = queued(askQueue, ids) },
                        frequencies = frequencies,
                    )
                }
                if (list.size > Picks.SHOWN_PER_AREA) {
                    item(key = "more-$area") {
                        TextButton(
                            onClick = { expanded[area] = !open },
                            modifier = Modifier.padding(horizontal = 8.dp).heightIn(min = DoLook.MinTouch),
                        ) { Text(stringResource(if (open) R.string.sysd_show_less else R.string.sysd_show_more)) }
                    }
                }
            }
            item { Spacer(Modifier.padding(16.dp)) }
        }
    }
    askDateFor?.let { item ->
        androidx.compose.runtime.key(item.id) {
            NeedsDateDialog(dates[item.id], oneOff = item.item.oneOff) { picked ->
                askQueue = queueOf(askQueue).filter { it != item.id }.joinToString(",")
                if (picked != null) {
                    dates[item.id] = picked
                    ticked[item.id] = true
                }
            }
        }
    }
}

/**
 * Spec 15: one topic on step 4. The lead's row; when the topic has more jobs, "Show N more"
 * opens them (each with its own tick) and "Select all" (once two or more are visible) ticks
 * every job in the topic. A job
 * that needs a date is ticked once its date is picked ([onAskDates], one at a time).
 */
@Composable
fun PickTopicLine(
    line: TopicLine,
    ticked: MutableMap<String, Boolean>,
    dates: Map<String, LocalDate>,
    open: Boolean,
    onOpen: (Boolean) -> Unit,
    onAskDates: (List<String>) -> Unit,
    /** Spec 21: the intervals, item id to a stored interval (the view model's map). */
    frequencies: MutableMap<String, String> = remember { mutableStateMapOf() },
) {
    fun toggle(item: LocalItem) {
        when {
            ticked[item.id] == true -> ticked[item.id] = false
            item.item.needsDate && dates[item.id] == null -> onAskDates(listOf(item.id))
            else -> ticked[item.id] = true
        }
    }
    Column {
        TopicName(line, modifier = Modifier.padding(start = 20.dp, top = 6.dp))
        PickRow(
            item = line.lead,
            ticked = ticked[line.lead.id] == true,
            date = dates[line.lead.id],
            onToggle = { toggle(line.lead) },
            onChangeDate = { onAskDates(listOf(line.lead.id)) },
            frequency = frequencies[line.lead.id],
            onFrequency = { frequencies[line.lead.id] = it },
        )
        if (line.others.isNotEmpty()) {
            // Revealed jobs follow the button that revealed them (TalkBack order).
            val allSelected = line.items.all { ticked[it.id] == true }
            TopicActions(
                name = line.name,
                more = line.others.size,
                open = open,
                onToggle = { onOpen(!open) },
                allSelected = allSelected,
                allEnabled = true,
                onAll = {
                    if (allSelected) {
                        line.items.forEach { ticked[it.id] = false }
                    } else {
                        val waiting = line.items.filter { ticked[it.id] != true }
                        waiting.filter { !it.item.needsDate || dates[it.id] != null }.forEach { ticked[it.id] = true }
                        onAskDates(waiting.filter { it.item.needsDate && dates[it.id] == null }.map { it.id })
                        onOpen(true)
                    }
                },
                modifier = Modifier.padding(start = 56.dp),
            )
            if (open) {
                line.others.forEach { other ->
                    PickRow(
                        item = other,
                        ticked = ticked[other.id] == true,
                        date = dates[other.id],
                        onToggle = { toggle(other) },
                        onChangeDate = { onAskDates(listOf(other.id)) },
                        frequency = frequencies[other.id],
                        onFrequency = { frequencies[other.id] = it },
                        modifier = Modifier.padding(start = 24.dp),
                    )
                }
            }
        }
    }
}

/**
 * Spec 11b section A: every job is a tickbox row. Once ticked, a repeating job shows its
 * Every control and a date job its date. An [added] job is shown ticked and labelled Added.
 */
@Composable
internal fun PickRow(
    item: LocalItem,
    ticked: Boolean,
    date: LocalDate?,
    onToggle: () -> Unit,
    onChangeDate: () -> Unit,
    modifier: Modifier = Modifier,
    frequency: String? = null,
    onFrequency: (String) -> Unit = {},
    added: Boolean = false,
    showWhy: Boolean = false,
) {
    val addedSaid = stringResource(R.string.sysd_added_item)
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .toggleable(value = ticked || added, role = Role.Checkbox, onValueChange = { onToggle() })
                .heightIn(min = DoLook.MinTouch)
                .padding(horizontal = 8.dp, vertical = 6.dp)
                .then(if (added) Modifier.semantics { stateDescription = addedSaid } else Modifier),
            verticalAlignment = Alignment.Top,
        ) {
            Checkbox(checked = ticked || added, onCheckedChange = null, modifier = Modifier.padding(12.dp))
            Column(modifier = Modifier.weight(1f).padding(top = 8.dp)) {
                ItemText(item, showWhy = showWhy)
                if (added) {
                    Text(addedSaid, style = MaterialTheme.typography.bodySmall, color = DoLook.Secondary)
                } else if (item.item.needsDate && !(date != null && ticked)) {
                    Text(stringResource(R.string.sysd_needs_date), style = MaterialTheme.typography.bodySmall, color = DoLook.Secondary)
                }
            }
        }
        if (ticked && !added) {
            Column(modifier = Modifier.padding(start = 56.dp, end = 16.dp)) {
                if (item.item.needsDate && date != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        // Spec 11b: a one-off names the event's date and when the reminder comes.
                        val dateText = if (item.item.oneOff) {
                            pluralStringResource(
                                R.plurals.sysd_one_off_on, item.item.remindDaysBefore,
                                dateFormat.format(date), item.item.remindDaysBefore,
                            )
                        } else {
                            stringResource(R.string.sysd_due_on, dateFormat.format(date))
                        }
                        Text(dateText, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f, fill = false))
                        TextButton(onClick = onChangeDate, modifier = Modifier.heightIn(min = DoLook.MinTouch)) {
                            Text(stringResource(R.string.sysd_change_date))
                        }
                    }
                }
                // Spec 21: the only place the picker says how often.
                IntervalControl(item, frequency, onFrequency)
            }
        }
    }
}

/**
 * Spec 11b: ticks, chosen frequencies and picked dates for a picker that confirms with one
 * "Add N reminders" (the Catalogue tab and the Today card). Kept across a rotation.
 */
class PickerState(
    val ticks: androidx.compose.runtime.snapshots.SnapshotStateMap<String, Boolean>,
    val frequencies: androidx.compose.runtime.snapshots.SnapshotStateMap<String, String>,
    val dates: androidx.compose.runtime.snapshots.SnapshotStateMap<String, LocalDate>,
) {
    fun chosen(items: List<LocalItem>, added: Set<String>): List<LocalItem> =
        items.distinctBy { it.id }.filter { ticks[it.id] == true && it.id !in added }

    fun clear(ids: Collection<String>) {
        ids.forEach {
            ticks.remove(it)
            frequencies.remove(it)
            dates.remove(it)
        }
    }
}

@Composable
fun rememberPickerState(): PickerState {
    val ticks = rememberSaveable(saver = topicSaver) { mutableStateMapOf() }
    val frequencies = rememberSaveable(saver = stringMapSaver) { mutableStateMapOf() }
    val dates = rememberSaveable(saver = dateMapSaver) { mutableStateMapOf() }
    return remember(ticks, frequencies, dates) { PickerState(ticks, frequencies, dates) }
}

private val stringMapSaver = androidx.compose.runtime.saveable.Saver<
    androidx.compose.runtime.snapshots.SnapshotStateMap<String, String>, ArrayList<String>,
    >(
    save = { map -> ArrayList(map.entries.map { it.key + "=" + it.value }) },
    restore = { pairs -> mutableStateMapOf<String, String>().apply { pairs.forEach { val (k, v) = it.split('=', limit = 2); put(k, v) } } },
)

private val dateMapSaver = androidx.compose.runtime.saveable.Saver<
    androidx.compose.runtime.snapshots.SnapshotStateMap<String, LocalDate>, ArrayList<String>,
    >(
    save = { map -> ArrayList(map.entries.map { it.key + "=" + it.value.toEpochDay() }) },
    restore = { pairs ->
        mutableStateMapOf<String, LocalDate>().apply {
            pairs.forEach { val (k, v) = it.split('=', limit = 2); put(k, LocalDate.ofEpochDay(v.toLong())) }
        }
    },
)

/**
 * One topic with ticks for the confirm-to-add pickers (Spec 11b). Added jobs show ticked; tapping
 * one asks [onRemoveAsk]. A date job asks for its date ([onAskDates]) before it is ticked.
 */
@Composable
private fun PickerTopic(
    name: String,
    lead: LocalItem,
    others: List<LocalItem>,
    state: PickerState,
    added: Set<String>,
    open: Boolean,
    onOpen: (Boolean) -> Unit,
    onAskDates: (List<LocalItem>) -> Unit,
    onRemoveAsk: (LocalItem) -> Unit,
    showWhy: Boolean,
) {
    fun toggle(item: LocalItem) {
        when {
            item.id in added -> onRemoveAsk(item)
            state.ticks[item.id] == true -> state.ticks[item.id] = false
            item.item.needsDate && state.dates[item.id] == null -> onAskDates(listOf(item))
            else -> state.ticks[item.id] = true
        }
    }
    @Composable
    fun row(item: LocalItem, modifier: Modifier = Modifier) = PickRow(
        item = item,
        ticked = state.ticks[item.id] == true,
        date = state.dates[item.id],
        onToggle = { toggle(item) },
        onChangeDate = { onAskDates(listOf(item)) },
        modifier = modifier,
        frequency = state.frequencies[item.id],
        onFrequency = { state.frequencies[item.id] = it },
        added = item.id in added,
        showWhy = showWhy,
    )
    Column {
        if (others.isNotEmpty()) {
            Text(name, style = MaterialTheme.typography.labelMedium, color = DoLook.Secondary, modifier = Modifier.padding(start = 12.dp).semantics { heading() })
        }
        row(lead)
        if (others.isNotEmpty()) {
            val pickable = (listOf(lead) + others).filter { it.id !in added }
            val allSelected = pickable.isNotEmpty() && pickable.all { state.ticks[it.id] == true }
            TopicActions(
                name = name,
                more = others.size,
                open = open,
                onToggle = { onOpen(!open) },
                allSelected = allSelected,
                allEnabled = pickable.isNotEmpty(),
                onAll = {
                    if (allSelected) {
                        pickable.forEach { state.ticks[it.id] = false }
                    } else {
                        pickable.filter { !it.item.needsDate || state.dates[it.id] != null }.forEach { state.ticks[it.id] = true }
                        onAskDates(pickable.filter { it.item.needsDate && state.dates[it.id] == null && state.ticks[it.id] != true })
                        onOpen(true)
                    }
                },
                modifier = Modifier.padding(start = 48.dp),
            )
            if (open) others.forEach { row(it, Modifier.padding(start = 16.dp)) }
        }
    }
}

/** Asks for the first queued job's date; a picked date ticks the job, cancel leaves it unticked. */
@Composable
private fun PickerDateQuestions(queue: String, items: List<LocalItem>, picker: PickerState, onQueue: (String) -> Unit) {
    val id = queueOf(queue).firstOrNull() ?: return
    val item = items.firstOrNull { it.id == id }
    if (item == null) {
        onQueue(queueOf(queue).drop(1).joinToString(","))
        return
    }
    androidx.compose.runtime.key(id) {
        NeedsDateDialog(picker.dates[id], oneOff = item.item.oneOff) { picked ->
            onQueue(queueOf(queue).filter { it != id }.joinToString(","))
            if (picked != null) {
                picker.dates[id] = picked
                picker.ticks[id] = true
            }
        }
    }
}

/** The sticky confirm: "Add N reminders", hidden until at least one job is ticked. */
@Composable
private fun AddBar(count: Int, onAdd: () -> Unit, modifier: Modifier = Modifier) {
    if (count == 0) return
    Surface(color = DoLook.Surface, modifier = modifier.fillMaxWidth()) {
        Button(
            onClick = onAdd,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).heightIn(min = DoLook.MinTouch),
        ) {
            Text(pluralStringResource(R.plurals.sysd_add_n, count, count))
        }
    }
}

/** Unticking an added job: confirm, then it is soft-deleted (Undo is on the snackbar). */
@Composable
private fun RemoveDialog(item: LocalItem, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.sysd_remove_title, item.title)) },
        text = { Text(stringResource(R.string.sysd_remove_body)) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(R.string.sysd_remove_confirm)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

// --- Catalogue tab -------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CatalogueScreen(
    viewModel: SysdViewModel,
    onAdd: (LocalItem, LocalDate?) -> Unit,
    onRemove: (LocalItem) -> Unit,
    padding: androidx.compose.foundation.layout.PaddingValues = androidx.compose.foundation.layout.PaddingValues(),
    onAddPicked: (List<LocalItem>, Map<String, LocalDate>) -> Unit = { list, dates -> list.forEach { onAdd(it, dates[it.id]) } },
    /** Spec 16: "Enter a code from the website". */
    onEnterCode: (() -> Unit)? = null,
) {
    val items by viewModel.items.collectAsStateValue()
    val added by viewModel.added.collectAsStateValue()
    CatalogueContent(
        items, added, onAdd, onRemove, padding, onAddPicked,
        onEnterCode = onEnterCode,
        sources = viewModel.topicSources(),
    )
}

/**
 * The Catalogue tab's content, without the view model (render tests use it directly).
 * Spec 11b: tickbox rows, Select all / Clear per topic, and one sticky "Add N reminders".
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CatalogueContent(
    items: List<LocalItem>,
    added: Set<String>,
    onAdd: (LocalItem, LocalDate?) -> Unit,
    onRemove: (LocalItem) -> Unit,
    padding: androidx.compose.foundation.layout.PaddingValues = androidx.compose.foundation.layout.PaddingValues(),
    onAddPicked: (List<LocalItem>, Map<String, LocalDate>) -> Unit = { list, dates -> list.forEach { onAdd(it, dates[it.id]) } },
    /** Spec 16: "Enter a code from the website"; hidden when null. */
    onEnterCode: (() -> Unit)? = null,
    /** Spec 17: each topic's example sources, by topic id. */
    sources: Map<String, TopicSources> = emptyMap(),
) {
    var query by rememberSaveable { mutableStateOf("") }
    val sourcesOpen = rememberSaveable(saver = topicSaver) { mutableStateMapOf() }
    var area by rememberSaveable { mutableStateOf<String?>(null) }
    val topicOpen = rememberSaveable(saver = topicSaver) { mutableStateMapOf() }
    val picker = rememberPickerState()
    // Date questions, one at a time (comma-separated ids, first showing).
    var askQueue by rememberSaveable { mutableStateOf("") }
    var removeId by rememberSaveable { mutableStateOf<String?>(null) }
    val needle = KeywordMatch.normalise(query)
    // Spec 15: filter the jobs, then show one card per topic, areas in order.
    val shown = items
        .filter { area == null || area in it.item.areas }
        .filter { local ->
            needle.isEmpty() ||
                KeywordMatch.normalise(local.title).contains(needle) ||
                local.item.keywords.any { KeywordMatch.normalise(it).contains(needle) }
        }
        .let { list -> ReminderCategory.ALL.flatMap { a -> Topics.lines(list.filter { it.item.category == a }) } }
    val chosen = picker.chosen(items, added)
    Box(modifier = Modifier.fillMaxSize().padding(padding)) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 88.dp),
        ) {
            item {
                Column(
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(stringResource(R.string.sysd_catalogue_title), style = MaterialTheme.typography.headlineSmall)
                    Text(stringResource(R.string.sysd_name), style = MaterialTheme.typography.bodyMedium, color = DoLook.Secondary)
                    if (onEnterCode != null) {
                        TextButton(onClick = onEnterCode, modifier = Modifier.heightIn(min = DoLook.MinTouch)) {
                            Text(stringResource(R.string.import_enter_code))
                        }
                    }
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        label = { Text(stringResource(R.string.sysd_search)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            item {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = area == null,
                        onClick = { area = null },
                        label = { Text(stringResource(R.string.sysd_all_areas)) },
                        modifier = Modifier.heightIn(min = DoLook.MinTouch),
                    )
                    ReminderCategory.ALL.forEach { a ->
                        FilterChip(
                            selected = area == a,
                            onClick = { area = if (area == a) null else a },
                            label = { Text(areaLabel(a)) },
                            modifier = Modifier.heightIn(min = DoLook.MinTouch),
                        )
                    }
                }
            }
            if (shown.isEmpty()) {
                item { Text(stringResource(R.string.sysd_no_matches), modifier = Modifier.padding(16.dp), color = DoLook.Secondary) }
            }
            items(shown, key = { "topic-${it.topicId}" }) { line ->
                Surface(
                    color = DoLook.Surface,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, DoLook.Line),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                ) {
                    Column(modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        PickerTopic(
                            name = line.name,
                            lead = line.lead,
                            others = line.others,
                            state = picker,
                            added = added,
                            open = topicOpen[line.topicId] == true,
                            onOpen = { topicOpen[line.topicId] = it },
                            onAskDates = { list -> askQueue = queued(askQueue, list.map { it.id }) },
                            onRemoveAsk = { removeId = it.id },
                            showWhy = true,
                        )
                        TopicSourcesLine(
                            sources = sources[line.topicId],
                            open = sourcesOpen[line.topicId] == true,
                            onToggle = { sourcesOpen[line.topicId] = sourcesOpen[line.topicId] != true },
                            modifier = Modifier.padding(horizontal = 8.dp),
                        )
                    }
                }
            }
        }
        AddBar(
            count = chosen.size,
            onAdd = {
                onAddPicked(FrequencyChoice.apply(chosen, picker.frequencies.toMap()), picker.dates.filterKeys { id -> chosen.any { it.id == id } })
                picker.clear(chosen.map { it.id })
            },
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }
    PickerDateQuestions(askQueue, items, picker) { askQueue = it }
    removeId?.let { id ->
        val item = items.firstOrNull { it.id == id }
        if (item == null) {
            removeId = null
        } else {
            RemoveDialog(item, onConfirm = {
                removeId = null
                onRemove(item)
            }, onDismiss = { removeId = null })
        }
    }
}

// --- Today card ----------------------------------------------------------------

/**
 * The one Stuff You Should Do card on Today, below Now. Spec 11b: tickbox rows and one
 * "Add N reminders"; nothing is added until it is pressed.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TodayCard(
    card: SuggestionCard,
    doneTitle: String?,
    onAdd: (LocalItem, LocalDate?) -> Unit,
    onOpenCatalogue: () -> Unit,
    onNotNow: () -> Unit,
    onStop: () -> Unit,
    /** Spec 15: the other jobs in an item's topic, not added, for "Show N more" and "Select all". */
    others: (LocalItem) -> List<LocalItem> = { emptyList() },
    onAddPicked: (List<LocalItem>, Map<String, LocalDate>) -> Unit = { list, dates -> list.forEach { onAdd(it, dates[it.id]) } },
) {
    val topicOpen = rememberSaveable(saver = topicSaver) { mutableStateMapOf() }
    val picker = rememberPickerState()
    var askQueue by rememberSaveable { mutableStateOf("") }
    val leads = card.items.distinctBy { it.topic.id }
    val all = leads.flatMap { listOf(it) + others(it) }
    val chosen = picker.chosen(all, emptySet())
    DoLookTheme {
        Surface(
            color = DoLook.Surface,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, DoLook.Line),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                CatalogueChip()
                val (title, body) = when (card.kind) {
                    CardKind.HEAD_START -> stringResource(R.string.sysd_card_head_start) to stringResource(R.string.sysd_card_head_start_body)
                    CardKind.SEASONAL -> stringResource(R.string.sysd_card_seasonal) to stringResource(R.string.sysd_card_seasonal_body)
                    CardKind.RELATED -> stringResource(R.string.sysd_card_related) to
                        stringResource(R.string.sysd_card_related_body, doneTitle.orEmpty())
                }
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(body, style = MaterialTheme.typography.bodySmall, color = DoLook.Secondary)
                // Spec 15: one line per topic; never two items of one topic on the card.
                leads.forEach { item ->
                    PickerTopic(
                        name = item.topic.name,
                        lead = item,
                        others = others(item),
                        state = picker,
                        added = emptySet(),
                        open = topicOpen[item.topic.id] == true,
                        onOpen = { topicOpen[item.topic.id] = it },
                        onAskDates = { list -> askQueue = queued(askQueue, list.map { it.id }) },
                        onRemoveAsk = {},
                        showWhy = false,
                    )
                }
                if (chosen.isNotEmpty()) {
                    Button(
                        onClick = {
                            onAddPicked(FrequencyChoice.apply(chosen, picker.frequencies.toMap()), picker.dates.filterKeys { id -> chosen.any { it.id == id } })
                            picker.clear(chosen.map { it.id })
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = DoLook.MinTouch),
                    ) {
                        Text(pluralStringResource(R.plurals.sysd_add_n, chosen.size, chosen.size))
                    }
                }
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    TextButton(onClick = onOpenCatalogue, modifier = Modifier.heightIn(min = DoLook.MinTouch)) {
                        Text(stringResource(R.string.sysd_card_open))
                    }
                    TextButton(onClick = onNotNow, modifier = Modifier.heightIn(min = DoLook.MinTouch)) {
                        Text(stringResource(R.string.sysd_card_not_now))
                    }
                    TextButton(
                        onClick = onStop,
                        modifier = Modifier.heightIn(min = DoLook.MinTouch),
                        colors = ButtonDefaults.textButtonColors(contentColor = DoLook.Secondary),
                    ) { Text(stringResource(R.string.sysd_card_stop)) }
                }
            }
        }
    }
    PickerDateQuestions(askQueue, all, picker) { askQueue = it }
}

/** Open topics by id, kept across a rotation. */
private val topicSaver = androidx.compose.runtime.saveable.Saver<
    androidx.compose.runtime.snapshots.SnapshotStateMap<String, Boolean>, ArrayList<String>,
    >(
    save = { map -> ArrayList(map.filterValues { it }.keys) },
    restore = { ids -> mutableStateMapOf<String, Boolean>().apply { ids.forEach { put(it, true) } } },
)

/** Rule 5: "Related: ..." under the Add field. Tapping adds per section D. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RelatedLine(items: List<LocalItem>, onAdd: (LocalItem, LocalDate?) -> Unit) {
    if (items.isEmpty()) return
    var askDateFor by remember { mutableStateOf<LocalItem?>(null) }
    FlowRow(verticalArrangement = Arrangement.Center, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            stringResource(R.string.sysd_related_line),
            style = MaterialTheme.typography.bodySmall,
            color = DoLook.CatalogueInk,
            modifier = Modifier.align(Alignment.CenterVertically),
        )
        items.forEach { item ->
            TextButton(
                onClick = { if (item.item.needsDate) askDateFor = item else onAdd(item, null) },
                modifier = Modifier.heightIn(min = DoLook.MinTouch),
            ) { Text(stringResource(R.string.sysd_add_named, item.title), style = MaterialTheme.typography.bodySmall) }
        }
    }
    askDateFor?.let { item ->
        NeedsDateDialog(null, oneOff = item.item.oneOff) { picked ->
            askDateFor = null
            if (picked != null) onAdd(item, picked)
        }
    }
}

@Composable
private fun <T> StateFlow<T>.collectAsStateValue() = collectAsStateWithLifecycle()
