package com.evansappstudio.doapp.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.evansappstudio.doapp.R
import com.evansappstudio.doapp.billing.FreeTier
import com.evansappstudio.doapp.catalogue.ListCodeError
import com.evansappstudio.doapp.catalogue.LocalItem
import com.evansappstudio.doapp.catalogue.Picks
import com.evansappstudio.doapp.catalogue.PlannedAdd
import java.time.LocalDate

// Spec 16: a list from the website. The code field, then the confirm screen: the Spec 11/15
// picks screen seeded with the imported jobs. Nothing is added without a tap on Add.

/** The import screen, wired to the view model. */
@Composable
fun ImportScreen(
    viewModel: SysdViewModel,
    onAdd: (plans: List<PlannedAdd>, overCap: Boolean) -> Unit,
    onClose: () -> Unit,
) {
    val state = viewModel.importState.collectAsStateWithLifecycle().value
    DoLookTheme {
        ImportContent(
            state = state,
            ticked = viewModel.importTicks,
            dates = viewModel.importDates,
            topicOpen = viewModel.importTopicOpen,
            onSubmit = viewModel::submitCode,
            onUseRegion = viewModel::setUseRegionOffer,
            onUseAreas = viewModel::setUseAreasOffer,
            onAdd = { chosen, overCap -> onAdd(viewModel.plan(chosen, viewModel.importDates.toMap()), overCap) },
            onClose = onClose,
        )
    }
}

/** The import screen's content, without the view model (Spec 16 render tests use it directly). */
@Composable
fun ImportContent(
    state: ImportUi?,
    ticked: MutableMap<String, Boolean>,
    dates: MutableMap<String, LocalDate>,
    topicOpen: MutableMap<String, Boolean>,
    onSubmit: (String) -> Unit,
    onUseRegion: (Boolean) -> Unit,
    onUseAreas: (Boolean) -> Unit,
    onAdd: (chosen: List<LocalItem>, overCap: Boolean) -> Unit,
    onClose: () -> Unit,
) {
    when (state) {
        // After the process was stopped the screen comes back before any list: the code field,
        // with Not now (QA finding 5). The app reopens a kept list over it.
        null -> EnterCode(ImportUi.Enter(null), onSubmit, onClose)
        ImportUi.NothingForFirstRun -> Surface(color = DoLook.Ground, modifier = Modifier.fillMaxSize()) {}
        is ImportUi.Enter -> EnterCode(state, onSubmit, onClose)
        is ImportUi.Ready -> ConfirmList(state, ticked, dates, topicOpen, onUseRegion, onUseAreas, onAdd, onClose)
    }
}

/** Real codes are at most 103 characters, plus "DO-" and dashes. */
private const val MAX_CODE_FIELD = 160

@Composable
private fun EnterCode(state: ImportUi.Enter, onSubmit: (String) -> Unit, onClose: () -> Unit) {
    var typed by rememberSaveable(state.typed) { mutableStateOf(state.typed) }
    Scaffold(containerColor = DoLook.Ground) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                stringResource(R.string.import_enter_code),
                style = MaterialTheme.typography.headlineSmall,
                color = DoLook.Ink,
                modifier = Modifier.semantics { heading() },
            )
            val error = when (state.error) {
                null, ListCodeError.EMPTY -> null
                ListCodeError.VERSION -> stringResource(R.string.import_newer)
                else -> stringResource(R.string.import_bad_code)
            }
            OutlinedTextField(
                value = typed,
                onValueChange = { typed = it.take(MAX_CODE_FIELD) },
                label = { Text(stringResource(R.string.import_code_label)) },
                placeholder = { Text(stringResource(R.string.import_code_hint)) },
                singleLine = true,
                isError = error != null,
                supportingText = error?.let { { Text(it) } },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, autoCorrectEnabled = false, imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { onSubmit(typed) }),
                modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TextButton(onClick = onClose, modifier = Modifier.heightIn(min = DoLook.MinTouch)) {
                    Text(stringResource(R.string.import_not_now))
                }
                Spacer(Modifier.weight(1f))
                Button(onClick = { onSubmit(typed) }, enabled = typed.isNotBlank(), modifier = Modifier.heightIn(min = DoLook.MinTouch)) {
                    Text(stringResource(R.string.import_continue))
                }
            }
        }
    }
}

@Composable
private fun ConfirmList(
    state: ImportUi.Ready,
    ticked: MutableMap<String, Boolean>,
    dates: MutableMap<String, LocalDate>,
    topicOpen: MutableMap<String, Boolean>,
    onUseRegion: (Boolean) -> Unit,
    onUseAreas: (Boolean) -> Unit,
    onAdd: (chosen: List<LocalItem>, overCap: Boolean) -> Unit,
    onClose: () -> Unit,
) {
    val start = state.start
    var askQueue by rememberSaveable { mutableStateOf("") }
    val all = start.groups.flatMap { (_, lines) -> lines.flatMap { it.items } }
    val askDateFor = queueOf(askQueue).firstOrNull()?.let { id -> all.firstOrNull { it.id == id } }
    val chosen = all.filter { ticked[it.id] == true }
    val count = chosen.size
    val cap = FreeTier.ACTIVE_REMINDER_CAP
    val freeLeft = Picks.freeLeft(start.activeCount, count, start.unlocked, cap)
    val overCap = Picks.overCap(start.activeCount, count, start.unlocked, cap)
    val alreadyAdded = start.import.items.filter { it.id in start.import.alreadyAdded }
    Scaffold(
        containerColor = DoLook.Ground,
        bottomBar = {
            Surface(color = DoLook.Surface) {
                Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val counter = when {
                        freeLeft == null -> pluralStringResource(R.plurals.sysd_selected, count, count)
                        freeLeft >= 0 -> pluralStringResource(R.plurals.sysd_free_left, freeLeft, freeLeft)
                        else -> pluralStringResource(R.plurals.sysd_over_free, -freeLeft, -freeLeft, cap ?: 0)
                    }
                    Text(counter, style = MaterialTheme.typography.bodyMedium, color = if (overCap) DoLook.Alarm else DoLook.Secondary)
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = onClose, modifier = Modifier.heightIn(min = DoLook.MinTouch)) {
                            Text(stringResource(R.string.import_not_now))
                        }
                        Spacer(Modifier.weight(1f))
                        Button(onClick = { onAdd(chosen, overCap) }, enabled = count > 0, modifier = Modifier.heightIn(min = DoLook.MinTouch)) {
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
        LazyColumn(modifier = Modifier.fillMaxSize().padding(padding), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            item {
                Column(modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        stringResource(R.string.import_title),
                        style = MaterialTheme.typography.headlineSmall,
                        color = DoLook.Ink,
                        modifier = Modifier.semantics { heading() },
                    )
                    Text(stringResource(R.string.import_body), style = MaterialTheme.typography.bodyMedium, color = DoLook.Secondary)
                    if (start.import.unknownOrdinals.isNotEmpty()) {
                        Text(stringResource(R.string.import_some_newer), style = MaterialTheme.typography.bodyMedium, color = DoLook.Secondary)
                    }
                    // Spec 17: UI to follow. Codes carry no region, so offer.region is always null.
                    start.offer.region?.let { region ->
                        OfferRow(stringResource(R.string.import_use_region, stateName(region.code.orEmpty(), short = false)), state.useRegionOffer, onUseRegion)
                    }
                    start.offer.areas?.let {
                        OfferRow(stringResource(R.string.import_use_areas), state.useAreasOffer, onUseAreas)
                    }
                }
            }
            if (start.groups.isEmpty()) {
                item { Text(stringResource(R.string.import_nothing), modifier = Modifier.padding(16.dp), color = DoLook.Secondary) }
            }
            start.groups.forEach { (area, lines) ->
                item(key = "area-$area") {
                    Text(
                        areaLabel(area),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp),
                    )
                }
                items(lines, key = { "topic-${it.topicId}" }) { line ->
                    PickTopicLine(
                        line = line,
                        ticked = ticked,
                        dates = dates,
                        open = topicOpen[line.topicId] == true,
                        onOpen = { topicOpen[line.topicId] = it },
                        onAskDates = { ids -> askQueue = queued(askQueue, ids) },
                    )
                }
            }
            if (alreadyAdded.isNotEmpty()) {
                item(key = "already") {
                    Column(modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(stringResource(R.string.import_already_added), style = MaterialTheme.typography.titleMedium)
                        alreadyAdded.forEach { item ->
                            Text("✓ " + item.title, style = MaterialTheme.typography.bodyMedium, color = DoLook.Secondary)
                        }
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

@Composable
private fun OfferRow(text: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = DoLook.MinTouch),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = on, onCheckedChange = onChange)
    }
}
