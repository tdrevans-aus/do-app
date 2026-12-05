package com.evansappstudio.doapp.ui

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.TopAppBar
import androidx.compose.ui.res.painterResource
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.evansappstudio.doapp.R
import com.evansappstudio.doapp.alarm.AlertLevel
import com.evansappstudio.doapp.alarm.AlertPermissions
import com.evansappstudio.doapp.alarm.AlertPolicy
import com.evansappstudio.doapp.alarm.DateParser
import com.evansappstudio.doapp.alarm.TitleTidy
import com.evansappstudio.doapp.alarm.PostponeMode
import com.evansappstudio.doapp.alarm.QuickTimeBase
import com.evansappstudio.doapp.alarm.QuickTimeDay
import com.evansappstudio.doapp.alarm.QuickTimeSlot
import com.evansappstudio.doapp.alarm.QuickTimes
import com.evansappstudio.doapp.alarm.RepeatText
import com.evansappstudio.doapp.catalogue.LocalItem
import com.evansappstudio.doapp.data.DueShiftMode
import com.evansappstudio.doapp.data.RepeatChoice
import com.evansappstudio.doapp.data.RepeatFrom
import com.evansappstudio.doapp.data.RepeatPresets
import com.evansappstudio.doapp.data.RepeatPromptMode
import com.evansappstudio.doapp.data.RepeatRule
import com.evansappstudio.doapp.data.WeekStart
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime

val nagChoices = listOf(0, 1, 5, 10, 15, 30, 60)

enum class FormMode { ADD, EDIT, FIRST }

/**
 * Spec 14 preview: once typing pauses, the parse is applied and the field itself shows the
 * tidied title (what you see is what you save, QA O2); one Undo puts the words back. An undone
 * parse is remembered by its [key] so it is not applied again until the words change. In Edit,
 * date words already in the saved title never apply, wherever the user edits (QA B2): the check
 * is by the matched text, not its position.
 */
object ParsePreview {
    /** How long typing must pause before the parse is applied to the field. */
    const val SETTLE_MS = 1_200L

    fun key(match: DateParser.Match): String = "${match.start}:${match.end}:${match.matched}"

    fun applied(match: DateParser.Match?, undoneKey: String?, savedTitle: String? = null): DateParser.Match? =
        match?.takeIf { key(it) != undoneKey && (savedTitle == null || !savedTitle.contains(it.matched, ignoreCase = true)) }

    /** Spec 5's pattern anchor for a parsed rule: none for a completion repeat. */
    fun pattern(match: DateParser.Match): Long? =
        if (match.rule == null || match.rule.from == RepeatFrom.COMPLETION) null else match.dueAt
}

/**
 * Spec 14 Add and Edit (design screens 6 and 11): "What needs doing?", Do understood, time
 * shortcuts, Next, Repeats, Nag until done and How it gets through. [extras] are Edit's own
 * sections (From Stuff You Should Do, History, Mark done, Delete).
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ReminderForm(
    mode: FormMode,
    formKey: Any,
    initialTitle: String,
    initialDueAt: Long?,
    initialNagMinutes: Int,
    onBack: () -> Unit,
    onSave: (title: String, dueAt: Long, nagMinutes: Int?, rule: RepeatRule?, shift: DueShiftMode?, alert: AlertLevel) -> Unit,
    shortcuts: List<QuickTimeSlot>,
    postpone: PostponeMode,
    initialRule: RepeatRule? = null,
    initialPatternDueAt: Long? = null,
    initialAlert: AlertLevel = AlertLevel.STANDARD,
    parseDates: Boolean = true,
    saveEnabled: Boolean = true,
    promptMode: () -> RepeatPromptMode = { RepeatPromptMode.PROMPT },
    onPromptMode: (RepeatPromptMode) -> Unit = {},
    weekStart: WeekStart = WeekStart.DEFAULT,
    requestNotificationsFirst: () -> Boolean = { false },
    onNotificationPrompt: () -> Unit = {},
    onPermissionResult: () -> Unit = {},
    chooseAlert: (AlertLevel, () -> Unit) -> Unit = { _, apply -> apply() },
    related: ((String) -> List<LocalItem>)? = null,
    onAddRelated: (LocalItem, java.time.LocalDate?) -> Unit = { _, _ -> },
    onSkip: (() -> Unit)? = null,
    clock: () -> Long = { System.currentTimeMillis() },
    zone: ZoneId = ZoneId.systemDefault(),
    extras: @Composable ColumnScope.() -> Unit = {},
    onDeleteFromBar: (() -> Unit)? = null,
    /** Spec 16: the "Say it" microphone on Add and the first reminder (not Edit). */
    voice: Boolean = mode != FormMode.EDIT,
    /** Spec 19: the photo block. Null hides it (the first-run reminder, and screens that have no photo). */
    photo: PhotoFormState? = null,
) {
    val initialDraft = remember(formKey) { startingDraft(initialDueAt, clock(), zone) }
    var title by rememberSaveable(formKey) { mutableStateOf(initialTitle) }
    var draftDueAt by rememberSaveable(formKey) { mutableLongStateOf(initialDraft) }
    var draftExact by rememberSaveable(formKey) { mutableStateOf(false) }
    var nagMinutes by rememberSaveable(formKey) { mutableIntStateOf(initialNagMinutes) }
    var ruleText by rememberSaveable(formKey) { mutableStateOf(RepeatRule.encodeDraft(initialRule)) }
    var patternText by rememberSaveable(formKey) { mutableStateOf(initialPatternDueAt?.toString().orEmpty()) }
    var alertName by rememberSaveable(formKey) { mutableStateOf(initialAlert.name) }
    var undoneKey by rememberSaveable(formKey) { mutableStateOf<String?>(null) }
    // The applied parse, for the Do understood card and Undo: the words as typed, the key, and the
    // draft before it ("due|exact|rule|pattern").
    var understoodRaw by rememberSaveable(formKey) { mutableStateOf<String?>(null) }
    var understoodKey by rememberSaveable(formKey) { mutableStateOf<String?>(null) }
    var understoodPrev by rememberSaveable(formKey) { mutableStateOf("") }
    var showDate by rememberSaveable(formKey) { mutableStateOf(false) }
    var showTime by rememberSaveable(formKey) { mutableStateOf(false) }
    var openTimeAfterDate by rememberSaveable(formKey) { mutableStateOf(false) }
    var saveAfterPermission by rememberSaveable(formKey) { mutableStateOf(false) }
    var showRepeatMenu by rememberSaveable(formKey) { mutableStateOf(false) }
    var showCustom by rememberSaveable(formKey) { mutableStateOf(false) }
    var showDuePrompt by rememberSaveable(formKey) { mutableStateOf(false) }
    var showPatternWarning by rememberSaveable(formKey) { mutableStateOf(false) }
    var now by remember { mutableLongStateOf(clock()) }
    LaunchedEffect(formKey) {
        while (true) {
            kotlinx.coroutines.delay(30_000)
            now = clock()
        }
    }
    val is24Hour = rememberIs24Hour()
    val locale = deviceLocale()
    val baseRule = RepeatRule.decodeDraft(ruleText)
    val parsed = if (parseDates && title.isNotBlank()) DateParser.parse(title, now, draftDueAt, zone, twelveHourClock = !is24Hour) else null
    val pending = ParsePreview.applied(parsed, undoneKey, savedTitle = if (mode == FormMode.EDIT) initialTitle else null)
    val draftRule = baseRule
    val patternDueAt = patternText.toLongOrNull()
    val dueAt = if (draftExact) draftDueAt else dueToSave(initialDueAt, draftDueAt, zone)
    val saveTitle = title
    val level = AlertLevel.fromName(alertName) ?: AlertLevel.STANDARD

    /** Applies a parse: the field shows the tidied title, the draft takes the date and any repeat. */
    fun settle(match: DateParser.Match) {
        understoodRaw = title
        understoodKey = ParsePreview.key(match)
        understoodPrev = listOf(draftDueAt.toString(), draftExact.toString(), ruleText, patternText).joinToString("|")
        title = TitleTidy.tidy(match.title)
        draftDueAt = match.dueAt
        draftExact = true
        if (match.rule != null) {
            ruleText = RepeatRule.encodeDraft(match.rule)
            patternText = ParsePreview.pattern(match)?.toString().orEmpty()
        }
    }

    /** Undo: the words go back, and so do the date and repeat from before the parse. */
    fun undoParse() {
        val raw = understoodRaw ?: return
        val prev = understoodPrev.split("|", limit = 4)
        title = raw
        draftDueAt = prev.getOrNull(0)?.toLongOrNull() ?: draftDueAt
        draftExact = prev.getOrNull(1) == "true"
        ruleText = prev.getOrNull(2).orEmpty()
        patternText = prev.getOrNull(3).orEmpty()
        undoneKey = understoodKey
        understoodRaw = null
    }

    /** An explicit choice while a parse waits for the typing pause applies it first. */
    fun settleParse() {
        pending?.let(::settle)
    }

    LaunchedEffect(pending?.let(ParsePreview::key), title) {
        val match = pending ?: return@LaunchedEffect
        kotlinx.coroutines.delay(ParsePreview.SETTLE_MS)
        settle(match)
    }

    fun moveDraftDue(newDue: Long, exact: Boolean) {
        settleParse()
        val rule = RepeatRule.decodeDraft(ruleText)
        if (initialDueAt == null && rule != null) {
            val retargeted = RepeatPresets.retargetIfPreset(rule, draftDueAt, newDue, zone)
            if (retargeted != null) {
                ruleText = RepeatRule.encodeDraft(retargeted)
                patternText = newDue.toString()
            }
        }
        draftDueAt = newDue
        draftExact = exact
    }

    fun applyDate(dateMillis: Long) {
        val current = Instant.ofEpochMilli(dueAt).atZone(zone)
        val date = Instant.ofEpochMilli(dateMillis).atZone(ZoneOffset.UTC).toLocalDate()
        moveDraftDue(ZonedDateTime.of(date, LocalTime.of(current.hour, current.minute), zone).toInstant().toEpochMilli(), exact = false)
    }

    fun applyClock(hour: Int, minute: Int) {
        val date = Instant.ofEpochMilli(dueAt).atZone(zone).toLocalDate()
        moveDraftDue(ZonedDateTime.of(date, LocalTime.of(hour, minute), zone).toInstant().toEpochMilli(), exact = false)
    }

    fun applyShortcut(slot: QuickTimeSlot, base: QuickTimeBase?, day: QuickTimeDay?) {
        val from = dueAt
        val next = QuickTimes.apply(slot, from, clock(), zone, postpone, base, day)
        moveDraftDue(next, exact = true)
    }

    fun persist(shift: DueShiftMode?) {
        // A lead-in ("remind me to") is dropped on Add even when no date words were found, unless
        // the user has just undone the parse: Undo means "keep my words".
        val finalTitle = if (mode != FormMode.EDIT && parseDates && undoneKey == null) {
            TitleTidy.tidyPlain(saveTitle)
        } else {
            saveTitle.trim()
        }
        onSave(finalTitle, dueAt, nagMinutes.takeIf { it != 0 }, draftRule, shift, level)
    }

    fun finishSave() {
        if (saveTitle.isBlank()) return
        val prompts = promptMode() == RepeatPromptMode.PROMPT
        if (saveNeedsPrompt(initialDueAt, dueAt, draftRule, prompts)) {
            showDuePrompt = true
            return
        }
        persist(dueShiftForSave(initialDueAt, dueAt, draftRule, prompts))
    }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        onPermissionResult()
        if (saveAfterPermission) finishSave()
        saveAfterPermission = false
    }

    fun commit() {
        // What you see is what you save: a parse still waiting is applied to the field first,
        // and the next Save stores it.
        if (pending != null) {
            settle(pending)
            return
        }
        if (saveTitle.isBlank()) return
        if (requestNotificationsFirst()) {
            saveAfterPermission = true
            onNotificationPrompt()
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            finishSave()
        }
    }

    if (showCustom) {
        CustomRepeatScreen(
            initial = draftRule,
            draftDueAt = dueAt,
            patternDueAt = patternDueAt,
            is24Hour = is24Hour,
            weekStart = weekStart,
            onAccept = { accepted ->
                val at = pending?.dueAt ?: dueAt
                settleParse()
                ruleText = RepeatRule.encodeDraft(accepted)
                patternText = if (accepted.from == RepeatFrom.COMPLETION) "" else patternText.ifBlank { at.toString() }
                showCustom = false
            },
            onBack = { showCustom = false },
        )
        return
    }

    val canSave = saveEnabled && saveTitle.isNotBlank()
    val headingText = stringResource(
        when (mode) {
            FormMode.ADD -> R.string.add_reminder
            FormMode.EDIT -> R.string.edit_reminder
            FormMode.FIRST -> R.string.first_reminder_title
        },
    )
    Scaffold(
        containerColor = DoLook.Ground,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = DoLook.Ground),
                title = { Text(headingText, modifier = Modifier.semantics { heading() }) },
                navigationIcon = {
                    if (onSkip != null) {
                        TextButton(onClick = onSkip, modifier = Modifier.heightIn(min = DoLook.MinTouch)) {
                            Text(stringResource(R.string.sysd_skip))
                        }
                    } else {
                        TextButton(onClick = onBack, modifier = Modifier.heightIn(min = DoLook.MinTouch)) {
                            Text(stringResource(R.string.back))
                        }
                    }
                },
                actions = {
                    if (onDeleteFromBar != null) {
                        IconButton(onClick = onDeleteFromBar) {
                            Icon(
                                painterResource(R.drawable.ic_delete),
                                contentDescription = stringResource(R.string.edit_delete),
                                tint = DoLook.Alarm,
                            )
                        }
                    }
                    TextButton(onClick = { commit() }, enabled = canSave, modifier = Modifier.heightIn(min = DoLook.MinTouch)) {
                        Text(stringResource(R.string.save))
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (mode == FormMode.FIRST) {
                Text(stringResource(R.string.first_reminder_body), color = DoLook.Secondary, style = MaterialTheme.typography.bodyMedium)
            }
            // Spec 16: what the recogniser heard goes in as if typed (added after any words already there).
            val speech = rememberSpeechInput(stringResource(R.string.add_field_label)) { heard ->
                title = if (title.isBlank()) heard else title.trimEnd() + " " + heard
                understoodRaw = null
            }
            val showVoice = voice && speech.available
            val sayIt = stringResource(R.string.voice_say_it)
            OutlinedTextField(
                value = title,
                onValueChange = {
                    title = it
                    understoodRaw = null
                },
                label = { Text(stringResource(R.string.add_field_label)) },
                placeholder = if (showVoice) {
                    { Text(stringResource(R.string.add_field_hint)) }
                } else {
                    null
                },
                trailingIcon = if (showVoice) {
                    {
                        IconButton(onClick = speech::listen, modifier = Modifier.semantics { contentDescription = sayIt }) {
                            Icon(painterResource(R.drawable.ic_mic), contentDescription = null, tint = DoLook.Ink)
                        }
                    }
                } else {
                    null
                },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                visualTransformation = underlineMatch(pending),
            )
            if (mode == FormMode.FIRST) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(
                        R.string.first_example_1,
                        R.string.first_example_2,
                        R.string.first_example_3,
                        R.string.first_example_4,
                    ).forEach { res ->
                        val example = stringResource(res)
                        FilterChip(
                            selected = false,
                            onClick = { title = example },
                            label = { Text(example) },
                            modifier = Modifier.heightIn(min = DoLook.MinTouch),
                        )
                    }
                }
            }
            if (understoodRaw != null) {
                UnderstoodCard(
                    title = title,
                    whenText = whenLine(dueAt, now, zone, is24Hour, locale),
                    repeat = draftRule?.let { RepeatText.describe(it, dueAt, zone, is24Hour, locale) },
                    onUndo = ::undoParse,
                )
            }
            if (related != null) RelatedLine(items = related(title), onAdd = onAddRelated)
            if (photo != null) PhotoSection(photo, title)

            FormSection(stringResource(R.string.form_next))
            Surface(
                color = DoLook.Surface,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, if (dueAt <= now) DoLook.Alarm else DoLook.Line),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = DoLook.MinTouch)
                    .clickable(role = Role.Button, onClickLabel = stringResource(R.string.form_change_time)) {
                        openTimeAfterDate = true
                        showDate = true
                    },
            ) {
                Text(
                    QuickTimes.bannerText(dueAt, now, zone, is24Hour, locale),
                    modifier = Modifier.padding(12.dp),
                    color = if (dueAt <= now) DoLook.Alarm else DoLook.Ink,
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            TimeShortcutRow(
                slots = shortcuts,
                is24Hour = is24Hour,
                now = now,
                zone = zone,
                onApply = ::applyShortcut,
                onChoose = {
                    openTimeAfterDate = true
                    showDate = true
                },
            )

            FormSection(stringResource(R.string.form_repeats))
            val repeatLabel = if (draftRule == null) {
                RepeatText.menuLabel(RepeatChoice.OFF, dueAt, zone, is24Hour, locale)
            } else {
                RepeatText.describe(draftRule, dueAt, zone, is24Hour, locale)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                OptionButton(text = repeatLabel, onClick = { showRepeatMenu = true }, modifier = Modifier.weight(1f))
                val offPattern = draftRule?.from == RepeatFrom.DUE_DATE && patternDueAt != null && patternDueAt != dueAt
                if (offPattern) {
                    TextButton(onClick = { showPatternWarning = true }, modifier = Modifier.heightIn(min = DoLook.MinTouch)) {
                        Text(stringResource(R.string.repeat_warning))
                    }
                }
            }

            FormSection(stringResource(R.string.form_nag))
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                nagChoices.forEach { choice ->
                    FilterChip(
                        selected = nagMinutes == choice,
                        onClick = { nagMinutes = choice },
                        label = { Text(if (choice == 0) stringResource(R.string.nag_off) else stringResource(R.string.nag_minutes, choice)) },
                        modifier = Modifier.heightIn(min = DoLook.MinTouch),
                    )
                }
            }
            Text(
                if (nagMinutes == 0) stringResource(R.string.nag_line_off) else stringResource(R.string.nag_line, nagMinutes),
                color = DoLook.Secondary,
                style = MaterialTheme.typography.bodySmall,
            )

            FormSection(stringResource(R.string.form_level))
            AlertLevelChooser(selected = level, onChoose = { choice -> chooseAlert(choice) { alertName = choice.name } })

            if (mode != FormMode.EDIT) {
                Button(
                    onClick = { commit() },
                    enabled = canSave,
                    modifier = Modifier.fillMaxWidth().heightIn(min = DoLook.MinTouch),
                    colors = ButtonDefaults.buttonColors(containerColor = DoLook.Ink, contentColor = DoLook.Ground),
                ) { Text(stringResource(R.string.save)) }
            }
            extras()
            Spacer(Modifier.padding(16.dp))
        }
    }

    if (showDate) {
        val state = rememberDatePickerState(initialSelectedDateMillis = utcDateMillis(dueAt, zone))
        DatePickerDialog(
            onDismissRequest = {
                showDate = false
                openTimeAfterDate = false
            },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { applyDate(it) }
                    showDate = false
                    if (openTimeAfterDate) {
                        openTimeAfterDate = false
                        showTime = true
                    }
                }) { Text(stringResource(R.string.ok)) }
            },
            dismissButton = {
                TextButton(onClick = {
                    showDate = false
                    openTimeAfterDate = false
                }) { Text(stringResource(R.string.cancel)) }
            },
        ) { DatePicker(state = state) }
    }
    if (showTime) {
        val zoned = Instant.ofEpochMilli(dueAt).atZone(zone)
        val state = rememberTimePickerState(initialHour = zoned.hour, initialMinute = zoned.minute, is24Hour = is24Hour)
        AlertDialog(
            onDismissRequest = { showTime = false },
            confirmButton = {
                TextButton(onClick = {
                    applyClock(state.hour, state.minute)
                    showTime = false
                }) { Text(stringResource(R.string.ok)) }
            },
            dismissButton = { TextButton(onClick = { showTime = false }) { Text(stringResource(R.string.cancel)) } },
            text = { TimePicker(state = state) },
        )
    }
    if (showRepeatMenu) {
        RepeatMenuDialog(
            dueAt = dueAt,
            rule = draftRule,
            patternDueAt = patternDueAt,
            is24Hour = is24Hour,
            weekStart = weekStart,
            onSelect = { choice ->
                showRepeatMenu = false
                when (choice) {
                    RepeatChoice.CUSTOM -> showCustom = true
                    RepeatChoice.OFF -> {
                        settleParse()
                        ruleText = ""
                        patternText = ""
                    }
                    else -> {
                        val at = pending?.dueAt ?: dueAt
                        settleParse()
                        ruleText = RepeatRule.encodeDraft(RepeatText.presetRule(choice, at, zone))
                        patternText = at.toString()
                    }
                }
            },
            onDismiss = { showRepeatMenu = false },
        )
    }
    if (showDuePrompt) {
        DueShiftDialog(
            onThis = {
                showDuePrompt = false
                persist(DueShiftMode.THIS)
            },
            onAll = {
                showDuePrompt = false
                persist(DueShiftMode.ALL)
            },
            onAlways = {
                showDuePrompt = false
                onPromptMode(RepeatPromptMode.ALWAYS_THIS)
                persist(DueShiftMode.THIS)
            },
            onDismiss = { showDuePrompt = false },
        )
    }
    if (showPatternWarning) {
        PatternWarningDialog(
            onApply = {
                showPatternWarning = false
                persist(DueShiftMode.ALL)
            },
            onDismiss = { showPatternWarning = false },
        )
    }
}

@Composable
fun FormSection(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = DoLook.Secondary,
        modifier = Modifier.padding(top = 8.dp).semantics { heading() },
    )
}

/** A full-width row button that shows the current value. */
@Composable
fun OptionButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, description: String? = null) {
    Surface(
        color = DoLook.Surface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, DoLook.Line),
        modifier = modifier
            .heightIn(min = DoLook.MinTouch)
            .clickable(role = Role.Button, onClick = onClick)
            .let { if (description != null) it.semantics { contentDescription = description } else it },
    ) {
        Text(text, modifier = Modifier.padding(12.dp), color = DoLook.Ink, style = MaterialTheme.typography.bodyLarge)
    }
}

/** "Do understood": what the words became, with one Undo that puts them back. */
@Composable
fun UnderstoodCard(title: String, whenText: String, repeat: String?, onUndo: () -> Unit) {
    Surface(
        color = DoLook.Surface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, DoLook.Line),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(modifier = Modifier.padding(start = 12.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(stringResource(R.string.understood_heading), style = MaterialTheme.typography.labelMedium, color = DoLook.Secondary)
                Text(title.ifBlank { stringResource(R.string.understood_no_title) }, style = MaterialTheme.typography.titleSmall, color = DoLook.Ink)
                Text(listOfNotNull(whenText, repeat).joinToString(" · "), style = MaterialTheme.typography.bodyMedium, color = DoLook.Ink)
            }
            val said = stringResource(R.string.understood_undo_description)
            TextButton(
                onClick = onUndo,
                modifier = Modifier.heightIn(min = DoLook.MinTouch).semantics { contentDescription = said },
            ) { Text(stringResource(R.string.understood_undo)) }
        }
    }
}

/**
 * Spec 14 time shortcuts: one wrapping row of chips, then Choose... A long press on a shortcut
 * keeps Spec 3's one-tap override (from now or from its time; today, tomorrow or its date).
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun TimeShortcutRow(
    slots: List<QuickTimeSlot>,
    is24Hour: Boolean,
    now: Long,
    zone: ZoneId,
    onApply: (QuickTimeSlot, QuickTimeBase?, QuickTimeDay?) -> Unit,
    onChoose: () -> Unit,
) {
    val locale = deviceLocale()
    var menuFor by remember { mutableStateOf<QuickTimeSlot?>(null) }
    val longPress = stringResource(R.string.shortcut_long_press)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        slots.forEach { slot ->
            ShortcutChip(
                text = QuickTimes.label(slot, is24Hour, locale, now, zone),
                onClick = { onApply(slot, null, null) },
                onLongClick = { menuFor = slot },
                longClickLabel = longPress,
            )
        }
        ShortcutChip(text = stringResource(R.string.shortcut_choose), onClick = onChoose)
    }
    menuFor?.let { slot ->
        ShortcutOverrideDialog(
            title = QuickTimes.label(slot, is24Hour, locale, now, zone),
            atTime = slot.kind == com.evansappstudio.doapp.alarm.SnoozeKind.AT_TIME,
            onDismiss = { menuFor = null },
            onBase = { base ->
                menuFor = null
                onApply(slot, base, null)
            },
            onDay = { day ->
                menuFor = null
                onApply(slot, null, day)
            },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ShortcutChip(text: String, onClick: () -> Unit, onLongClick: (() -> Unit)? = null, longClickLabel: String? = null) {
    Surface(
        color = DoLook.Surface,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, DoLook.Line),
        modifier = Modifier
            .heightIn(min = DoLook.MinTouch)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick, onLongClickLabel = longClickLabel, role = Role.Button),
    ) {
        Text(
            text,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 13.dp),
            style = MaterialTheme.typography.labelLarge,
            color = DoLook.Ink,
        )
    }
}

@Composable
private fun ShortcutOverrideDialog(
    title: String,
    atTime: Boolean,
    onDismiss: () -> Unit,
    onBase: (QuickTimeBase) -> Unit,
    onDay: (QuickTimeDay) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                if (!atTime) {
                    TextButton(onClick = { onBase(QuickTimeBase.NOW) }) { Text(stringResource(R.string.shortcut_from_now)) }
                    TextButton(onClick = { onBase(QuickTimeBase.DUE) }) { Text(stringResource(R.string.shortcut_from_its_time)) }
                } else {
                    TextButton(onClick = { onDay(QuickTimeDay.TODAY) }) { Text(stringResource(R.string.shortcut_today)) }
                    TextButton(onClick = { onDay(QuickTimeDay.TOMORROW) }) { Text(stringResource(R.string.shortcut_tomorrow)) }
                    TextButton(onClick = { onDay(QuickTimeDay.DUE) }) { Text(stringResource(R.string.shortcut_its_date)) }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** Normal, Loud and Alarm, each with Do's one-line explanation (design screen 6). */
@Composable
fun AlertLevelChooser(selected: AlertLevel, onChoose: (AlertLevel) -> Unit) {
    val context = LocalContext.current
    val askPermissions = rememberPermissionChain()
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        AlertLevel.entries.forEach { choice ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = DoLook.MinTouch)
                    .selectable(selected = choice == selected, role = Role.RadioButton, onClick = { if (choice != selected) onChoose(choice) }),
            ) {
                RadioButton(selected = choice == selected, onClick = null)
                Column(modifier = Modifier.padding(start = 8.dp)) {
                    Text(alertName(choice), style = MaterialTheme.typography.titleSmall, color = DoLook.Ink)
                    Text(alertLine(choice), style = MaterialTheme.typography.bodySmall, color = DoLook.Secondary)
                }
            }
        }
        if (selected != AlertLevel.STANDARD) {
            val decision = AlertPolicy.decide(
                selected,
                AlertPermissions.canUseFullScreenIntent(context),
                AlertPermissions.hasDndAccess(context),
            )
            if (decision.reasons.isNotEmpty()) {
                Text(
                    stringResource(R.string.level_fallback, alertName(decision.effective)),
                    color = DoLook.Secondary,
                    style = MaterialTheme.typography.bodySmall,
                )
                TextButton(onClick = { askPermissions(selected) }, modifier = Modifier.heightIn(min = DoLook.MinTouch)) {
                    Text(stringResource(R.string.level_allow))
                }
            }
        }
    }
}

/**
 * Keeps the stored due when the form is still on that minute. Debug adds and
 * snoozes carry seconds the minute picker cannot show; saving a title or nag
 * change must not look like a new due time.
 */
internal fun dueToSave(initialDueAt: Long?, edited: Long, zone: ZoneId): Long {
    if (initialDueAt == null) return edited
    val original = Instant.ofEpochMilli(initialDueAt).atZone(zone)
    val next = Instant.ofEpochMilli(edited).atZone(zone)
    val sameMinute = original.toLocalDate() == next.toLocalDate() &&
        original.hour == next.hour &&
        original.minute == next.minute
    return if (sameMinute) initialDueAt else edited
}

/** New reminders start at now plus 5 minutes, truncated to the minute the picker can show. */
internal fun startingDraft(initialDueAt: Long?, now: Long, zone: ZoneId): Long {
    if (initialDueAt != null) return initialDueAt
    val zoned = Instant.ofEpochMilli(now).atZone(zone).plusMinutes(5)
    return ZonedDateTime.of(zoned.toLocalDate(), LocalTime.of(zoned.hour, zoned.minute), zone).toInstant().toEpochMilli()
}

private fun utcDateMillis(dueAt: Long, zone: ZoneId): Long {
    val date = Instant.ofEpochMilli(dueAt).atZone(zone).toLocalDate()
    return date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
}

private fun underlineMatch(match: DateParser.Match?): VisualTransformation {
    if (match == null) return VisualTransformation.None
    return VisualTransformation { text ->
        val annotated = androidx.compose.ui.text.AnnotatedString.Builder(text.text).apply {
            if (match.start < match.end && match.end <= text.text.length) {
                addStyle(SpanStyle(textDecoration = TextDecoration.Underline), match.start, match.end)
            }
        }.toAnnotatedString()
        TransformedText(annotated, OffsetMapping.Identity)
    }
}
