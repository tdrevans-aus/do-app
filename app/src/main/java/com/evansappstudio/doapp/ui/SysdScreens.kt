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
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Button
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.StateFlow
import com.evansappstudio.doapp.R
import com.evansappstudio.doapp.alarm.ReminderCategory
import com.evansappstudio.doapp.catalogue.CardKind
import com.evansappstudio.doapp.catalogue.KeywordMatch
import com.evansappstudio.doapp.catalogue.LocalItem
import com.evansappstudio.doapp.catalogue.Picks
import com.evansappstudio.doapp.catalogue.PlannedAdd
import com.evansappstudio.doapp.catalogue.Frequencies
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
 * Spec 17 section B2: the item's frequency as a tappable chip ("Every month"). Tapping it
 * offers the item's choices; [onChoose] gets the key. The item's recommendNote shows under it
 * when a less-often choice than the default is picked. The chosen keys live in the caller's
 * map (the view model's, so a rotation keeps them); the open menu is saved too. An item with
 * no choices (an older catalogue file) shows its interval as plain text.
 */
@Composable
fun FrequencyChip(item: LocalItem, chosen: String?, onChoose: (String) -> Unit, modifier: Modifier = Modifier) {
    val key = FrequencyChoice.current(item.item, chosen)
    val frequency = Frequencies.byKey(key)
    if (frequency == null || !FrequencyChoice.offers(item.item)) {
        Text(intervalText(item), style = MaterialTheme.typography.bodySmall, color = DoLook.Secondary, modifier = modifier)
        return
    }
    var open by rememberSaveable(item.id) { mutableStateOf(false) }
    val label = frequencyLabel(frequency)
    val said = stringResource(R.string.sysd_how_often_named, label, item.title)
    Column(modifier = modifier) {
        Box {
            AssistChip(
                onClick = { open = true },
                label = { Text(label + " \u25BE") },
                modifier = Modifier
                    .heightIn(min = DoLook.MinTouch)
                    .semantics {
                        contentDescription = said
                        role = Role.Button
                    },
            )
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                item.item.choices.mapNotNull { Frequencies.byKey(it) }.forEach { choice ->
                    val choiceLabel = frequencyLabel(choice)
                    val isOn = choice.key == key
                    DropdownMenuItem(
                        text = { Text((if (isOn) "\u2713 " else "") + choiceLabel) },
                        onClick = {
                            onChoose(choice.key)
                            open = false
                        },
                        modifier = Modifier.heightIn(min = DoLook.MinTouch).semantics { selected = isOn },
                    )
                }
            }
        }
        FrequencyChoice.note(item.item, chosen)?.let { note ->
            Text(note, style = MaterialTheme.typography.bodySmall, color = DoLook.Secondary)
        }
    }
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

/** The date a `needsDate` item is due. [onPicked] gets null on cancel. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NeedsDateDialog(initial: LocalDate?, onPicked: (LocalDate?) -> Unit) {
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
            title = { Text(stringResource(R.string.sysd_pick_date_title), modifier = Modifier.padding(start = 24.dp, top = 16.dp)) },
        )
    }
}

private val dateFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM yyyy")

@Composable
private fun ItemText(item: LocalItem, showWhy: Boolean, modifier: Modifier = Modifier, showInterval: Boolean = true) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(item.title, style = MaterialTheme.typography.titleSmall, color = DoLook.Ink)
        if (showWhy && item.why.isNotEmpty()) {
            Text(item.why, style = MaterialTheme.typography.bodySmall, color = DoLook.Secondary)
        }
        if (showInterval) Text(intervalText(item), style = MaterialTheme.typography.bodySmall, color = DoLook.Secondary)
    }
}

/**
 * Spec 15: under a topic line with more than one job, "N more" (or Hide) and an
 * all-in-topic button ("Tick all" on step 4, "Add all" elsewhere). The count is computed.
 */
@Composable
private fun TopicActions(
    name: String,
    more: Int,
    open: Boolean,
    onToggle: () -> Unit,
    allLabel: String,
    allSaid: String,
    allEnabled: Boolean,
    onAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val toggleSaid = if (open) {
        stringResource(R.string.sysd_topic_hide_named, name)
    } else {
        pluralStringResource(R.plurals.sysd_topic_more_named, more, more, name)
    }
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        TextButton(
            onClick = onToggle,
            modifier = Modifier.heightIn(min = DoLook.MinTouch).semantics { contentDescription = toggleSaid },
        ) {
            Text(if (open) stringResource(R.string.sysd_topic_hide) else pluralStringResource(R.plurals.sysd_topic_more, more, more))
        }
        TextButton(
            onClick = onAll,
            enabled = allEnabled,
            modifier = Modifier.heightIn(min = DoLook.MinTouch).semantics { contentDescription = allSaid },
        ) { Text(allLabel) }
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
        NeedsDateDialog(null) { picked ->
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
                        Button(
                            onClick = { onAdd(viewModel.plan(chosen, dates.toMap(), frequencies.toMap())) },
                            enabled = count > 0,
                            modifier = Modifier.heightIn(min = DoLook.MinTouch),
                        ) {
                            Text(
                                if (count == 0) {
                                    stringResource(R.string.sysd_nothing_ticked)
                                } else {
                                    pluralStringResource(R.plurals.sysd_add_n, count, count)
                                },
                            )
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
            NeedsDateDialog(dates[item.id]) { picked ->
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
 * Spec 15: one topic on step 4. The lead's row; when the topic has more jobs, "N more"
 * opens them (each with its own tick) and "Tick all" ticks every job in the topic. A job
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
    /** Spec 17: the frequency choices, item id to key (the view model's map). */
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
            TopicActions(
                name = line.name,
                more = line.others.size,
                open = open,
                onToggle = { onOpen(!open) },
                allLabel = stringResource(R.string.sysd_tick_all),
                allSaid = stringResource(R.string.sysd_tick_all_named, line.name),
                allEnabled = line.items.any { ticked[it.id] != true },
                onAll = {
                    val waiting = line.items.filter { ticked[it.id] != true }
                    waiting.filter { !it.item.needsDate || dates[it.id] != null }.forEach { ticked[it.id] = true }
                    onAskDates(waiting.filter { it.item.needsDate && dates[it.id] == null }.map { it.id })
                    onOpen(true)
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

@Composable
private fun PickRow(
    item: LocalItem,
    ticked: Boolean,
    date: LocalDate?,
    onToggle: () -> Unit,
    onChangeDate: () -> Unit,
    frequency: String? = null,
    onFrequency: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .toggleable(value = ticked, role = Role.Checkbox, onValueChange = { onToggle() })
            .heightIn(min = DoLook.MinTouch)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Checkbox(checked = ticked, onCheckedChange = null, modifier = Modifier.padding(12.dp))
        Column(modifier = Modifier.weight(1f).padding(top = 8.dp)) {
            ItemText(item, showWhy = false, showInterval = false)
            // Spec 17: how often, as a chip that offers the item's choices.
            FrequencyChip(item, frequency, onFrequency)
            if (item.item.needsDate) {
                if (date != null && ticked) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.sysd_due_on, dateFormat.format(date)), style = MaterialTheme.typography.bodySmall)
                        TextButton(onClick = onChangeDate, modifier = Modifier.heightIn(min = DoLook.MinTouch)) {
                            Text(stringResource(R.string.sysd_change_date))
                        }
                    }
                } else {
                    Text(stringResource(R.string.sysd_needs_date), style = MaterialTheme.typography.bodySmall, color = DoLook.Secondary)
                }
            }
        }
    }
}

// --- Catalogue tab -------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CatalogueScreen(
    viewModel: SysdViewModel,
    onAdd: (LocalItem, LocalDate?) -> Unit,
    onRemove: (LocalItem) -> Unit,
    padding: androidx.compose.foundation.layout.PaddingValues = androidx.compose.foundation.layout.PaddingValues(),
    onAddAll: (List<LocalItem>) -> Unit = { list -> list.forEach { onAdd(it, null) } },
    /** Spec 16: "Enter a code from the website". */
    onEnterCode: (() -> Unit)? = null,
) {
    val items by viewModel.items.collectAsStateValue()
    val added by viewModel.added.collectAsStateValue()
    // The app hosts the view model's date queue (DateQueueHost in ReminderApp), so it survives a rotation.
    CatalogueContent(
        items, added, onAdd, onRemove, padding, onAddAll,
        dateQueue = viewModel.dateQueue,
        onEnterCode = onEnterCode,
        sources = viewModel.topicSources(),
    )
}

/** The Catalogue tab's content, without the view model (Spec 15 render tests use it directly). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CatalogueContent(
    items: List<LocalItem>,
    added: Set<String>,
    onAdd: (LocalItem, LocalDate?) -> Unit,
    onRemove: (LocalItem) -> Unit,
    padding: androidx.compose.foundation.layout.PaddingValues = androidx.compose.foundation.layout.PaddingValues(),
    onAddAll: (List<LocalItem>) -> Unit = { list -> list.forEach { onAdd(it, null) } },
    /** Where date questions go. Null: kept and shown here (tests); the app passes the view model's. */
    dateQueue: DateQueue? = null,
    /** Spec 16: "Enter a code from the website"; hidden when null. */
    onEnterCode: (() -> Unit)? = null,
    /** Spec 17: each topic's example sources, by topic id. */
    sources: Map<String, TopicSources> = emptyMap(),
) {
    var query by rememberSaveable { mutableStateOf("") }
    val sourcesOpen = rememberSaveable(saver = topicSaver) { mutableStateMapOf() }
    var area by rememberSaveable { mutableStateOf<String?>(null) }
    val queue = dateQueue ?: remember { DateQueue() }
    val topicOpen = rememberSaveable(saver = topicSaver) { mutableStateMapOf() }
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
    run {
        run {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                verticalArrangement = Arrangement.spacedBy(8.dp),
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
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            TopicName(line)
                            CatalogueRow(line.lead, line.lead.id in added, onRemove) { item ->
                                if (item.item.needsDate) queue.ask(listOf(item)) else onAdd(item, null)
                            }
                            if (line.others.isNotEmpty()) {
                                val open = topicOpen[line.topicId] == true
                                val notAdded = line.items.filter { it.id !in added }
                                TopicActions(
                                    name = line.name,
                                    more = line.others.size,
                                    open = open,
                                    onToggle = { topicOpen[line.topicId] = !open },
                                    allLabel = stringResource(R.string.sysd_add_all),
                                    allSaid = stringResource(R.string.sysd_add_all_named, line.name),
                                    allEnabled = notAdded.isNotEmpty(),
                                    onAll = {
                                        val now = notAdded.filter { !it.item.needsDate }
                                        queue.ask(notAdded.filter { it.item.needsDate })
                                        if (now.isNotEmpty()) onAddAll(now)
                                    },
                                )
                                if (open) {
                                    line.others.forEach { other ->
                                        CatalogueRow(other, other.id in added, onRemove, modifier = Modifier.padding(start = 12.dp)) { item ->
                                            if (item.item.needsDate) queue.ask(listOf(item)) else onAdd(item, null)
                                        }
                                    }
                                }
                            }
                            TopicSourcesLine(
                                sources = sources[line.topicId],
                                open = sourcesOpen[line.topicId] == true,
                                onToggle = { sourcesOpen[line.topicId] = sourcesOpen[line.topicId] != true },
                            )
                        }
                    }
                }
                item { Spacer(Modifier.padding(16.dp)) }
            }
        }
    }
    if (dateQueue == null) DateQueueHost(queue) { item, date, _ -> onAdd(item, date) }
}

/** One job on the Catalogue tab: its words and Add, or Added (tap to remove). */
@Composable
private fun CatalogueRow(
    item: LocalItem,
    isAdded: Boolean,
    onRemove: (LocalItem) -> Unit,
    modifier: Modifier = Modifier,
    onAdd: (LocalItem) -> Unit,
) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        ItemText(item, showWhy = true, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(8.dp))
        if (isAdded) {
            OutlinedButton(
                onClick = { onRemove(item) },
                modifier = Modifier.heightIn(min = DoLook.MinTouch),
            ) { Text("✓ " + stringResource(R.string.sysd_added_item)) }
        } else {
            Button(
                onClick = { onAdd(item) },
                modifier = Modifier.heightIn(min = DoLook.MinTouch),
            ) { Text(stringResource(R.string.sysd_add_item)) }
        }
    }
}

// --- Today card ----------------------------------------------------------------

/** The one Stuff You Should Do card on Today, below Overdue. */
@Composable
fun TodayCard(
    card: SuggestionCard,
    doneTitle: String?,
    onAdd: (LocalItem, LocalDate?) -> Unit,
    onOpenCatalogue: () -> Unit,
    onNotNow: () -> Unit,
    onStop: () -> Unit,
    /** Spec 15: the other jobs in an item's topic, not added, for "N more" and "Add all". */
    others: (LocalItem) -> List<LocalItem> = { emptyList() },
    onAddAll: (List<LocalItem>) -> Unit = { list -> list.forEach { onAdd(it, null) } },
    /**
     * Where date questions go. The app passes the view model's and hosts it outside the
     * card, which goes as soon as anything is added. Null: kept and shown here.
     */
    dateQueue: DateQueue? = null,
) {
    val queue = dateQueue ?: remember { DateQueue() }
    val topicOpen = rememberSaveable(saver = topicSaver) { mutableStateMapOf() }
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
                card.items.distinctBy { it.topic.id }.forEach { item ->
                    CardRow(item) { if (it.item.needsDate) queue.ask(listOf(it), card.kind) else onAdd(it, null) }
                    val mates = others(item)
                    if (mates.isNotEmpty()) {
                        val open = topicOpen[item.topic.id] == true
                        TopicActions(
                            name = item.topic.name,
                            more = mates.size,
                            open = open,
                            onToggle = { topicOpen[item.topic.id] = !open },
                            allLabel = stringResource(R.string.sysd_add_all),
                            allSaid = stringResource(R.string.sysd_add_all_named, item.topic.name),
                            allEnabled = true,
                            onAll = {
                                val all = listOf(item) + mates
                                val now = all.filter { !it.item.needsDate }
                                // Queue the dates first: adding ends the head start, and the card with it.
                                queue.ask(all.filter { it.item.needsDate }, card.kind)
                                if (now.isNotEmpty()) onAddAll(now)
                            },
                        )
                        if (open) {
                            mates.forEach { other ->
                                CardRow(other, modifier = Modifier.padding(start = 12.dp)) {
                                    if (it.item.needsDate) queue.ask(listOf(it), card.kind) else onAdd(it, null)
                                }
                            }
                        }
                    }
                }
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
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
    if (dateQueue == null) DateQueueHost(queue) { item, date, _ -> onAdd(item, date) }
}

/** Open topics by id, kept across a rotation. */
private val topicSaver = androidx.compose.runtime.saveable.Saver<
    androidx.compose.runtime.snapshots.SnapshotStateMap<String, Boolean>, ArrayList<String>,
    >(
    save = { map -> ArrayList(map.filterValues { it }.keys) },
    restore = { ids -> mutableStateMapOf<String, Boolean>().apply { ids.forEach { put(it, true) } } },
)

/** One job on the Today card, with an Add button that says what it adds. */
@Composable
private fun CardRow(item: LocalItem, modifier: Modifier = Modifier, onAdd: (LocalItem) -> Unit) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        ItemText(item, showWhy = false, modifier = Modifier.weight(1f))
        val said = stringResource(R.string.sysd_add_named, item.title)
        TextButton(
            onClick = { onAdd(item) },
            modifier = Modifier.heightIn(min = DoLook.MinTouch).semantics { contentDescription = said },
        ) { Text(stringResource(R.string.sysd_add_item)) }
    }
}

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
        NeedsDateDialog(null) { picked ->
            askDateFor = null
            if (picked != null) onAdd(item, picked)
        }
    }
}

@Composable
private fun <T> StateFlow<T>.collectAsStateValue() = collectAsStateWithLifecycle()
