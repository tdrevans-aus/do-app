package com.evansappstudio.doapp.ui

import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import com.evansappstudio.doapp.alarm.EditResult
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.evansappstudio.doapp.AppContainer
import com.evansappstudio.doapp.BuildConfig
import com.evansappstudio.doapp.R
import com.evansappstudio.doapp.UserUnlock
import com.evansappstudio.doapp.alarm.AlarmPermissions
import com.evansappstudio.doapp.alarm.AlertPermissions
import com.evansappstudio.doapp.alarm.Approval
import com.evansappstudio.doapp.alarm.DoAlarmLog
import com.evansappstudio.doapp.alarm.ExactAlarmPolicy
import com.evansappstudio.doapp.alarm.HealthActionKind
import com.evansappstudio.doapp.alarm.HealthFix
import com.evansappstudio.doapp.alarm.HealthIntents
import com.evansappstudio.doapp.alarm.QuickTimes
import com.evansappstudio.doapp.alarm.SnoozeLabels
import com.evansappstudio.doapp.alarm.SnoozeOption
import com.evansappstudio.doapp.alarm.alert
import com.evansappstudio.doapp.backup.BackupNames
import com.evansappstudio.doapp.billing.FreeTier
import com.evansappstudio.doapp.capture.CaptureEntry
import com.evansappstudio.doapp.capture.LaunchRequest
import com.evansappstudio.doapp.catalogue.CardKind
import com.evansappstudio.doapp.catalogue.ImportRoute
import com.evansappstudio.doapp.catalogue.ImportRoutes
import com.evansappstudio.doapp.catalogue.KeywordMatch
import com.evansappstudio.doapp.catalogue.LocalItem
import com.evansappstudio.doapp.catalogue.PlannedAdd
import com.evansappstudio.doapp.data.Reminder
import com.evansappstudio.doapp.photo.PhotoEdit
import com.evansappstudio.doapp.data.RepeatPromptMode
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.ZoneId

private const val EXACT_ALARM_PERMISSION_CHANGED =
    "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED"

/** Spec 14 screens. The four tabs are roots; everything else stacks on top of one. */
object Screens {
    const val TODAY = "today"
    const val ALL = "all"
    const val CATALOGUE = "catalogue"
    const val SETTINGS = "settings"
    const val ADD = "add"
    const val EDIT = "edit"
    const val HEALTH = "health"
    const val UNLOCK = "unlock"
    const val BACKUP = "backup"
    const val AREAS = "sysd_areas"
    const val PICKS = "sysd_picks"
    const val ASSISTANTS = "assistants"
    const val QUIET = "quiet"
    const val LATER = "later_options"
    const val SHORTCUTS = "time_shortcuts"
    const val ABOUT = "about"
    const val FIRST_PERMISSIONS = "first_permissions"
    const val FIRST_REMINDER = "first_reminder"
    const val IMPORT = "sysd_import"

    fun tab(tab: DoTab): String = when (tab) {
        DoTab.TODAY -> TODAY
        DoTab.ALL -> ALL
        DoTab.CATALOGUE -> CATALOGUE
        DoTab.SETTINGS -> SETTINGS
    }

    fun tabOf(screen: String): DoTab? = DoTab.entries.firstOrNull { tab(it) == screen }
}

/**
 * Spec 14 navigation: a back stack whose root is a tab. Back pops; on a tab other than
 * Today, Back goes to Today; on Today, Back leaves the app.
 */
class DoNav(initial: List<String> = listOf(Screens.TODAY)) {
    var stack by mutableStateOf(initial.ifEmpty { listOf(Screens.TODAY) })
        private set

    val current: String get() = stack.last()

    /** The tab under the current screen. */
    val tab: DoTab get() = Screens.tabOf(stack.first()) ?: DoTab.TODAY

    val canGoBack: Boolean get() = stack.size > 1 || current != Screens.TODAY

    fun selectTab(tab: DoTab) {
        stack = listOf(Screens.tab(tab))
    }

    fun go(screen: String) {
        if (current != screen) stack = stack + screen
    }

    /** Replaces the top screen (first-run steps move forward without stacking). */
    fun replace(screen: String) {
        stack = stack.dropLast(1) + screen
    }

    fun back(): Boolean {
        if (stack.size > 1) {
            stack = stack.dropLast(1)
            return true
        }
        if (current != Screens.TODAY) {
            stack = listOf(Screens.TODAY)
            return true
        }
        return false
    }

    /** Back to the root tab (after Save or Delete). */
    fun home() {
        stack = listOf(stack.first())
    }

    companion object {
        val Saver = listSaver<DoNav, String>(save = { it.stack }, restore = { DoNav(it) })
    }
}

/** System Back follows [nav]; on Today with nothing stacked it is left to the activity. */
@Composable
fun DoBackHandler(nav: DoNav) {
    BackHandler(enabled = nav.canGoBack) { nav.back() }
}

/** Spec 14: Delete then Undo, for Spec 9's 30-second window. */
@Composable
fun UndoDeleteSnackbar(
    snackbar: SnackbarHostState,
    pending: Pair<Long, String>?,
    onUndo: (Long) -> Unit,
    onDone: () -> Unit,
    windowMs: Long = com.evansappstudio.doapp.alarm.SoftDelete.UNDO_WINDOW_MS,
) {
    val message = pending?.let { stringResource(R.string.deleted_named, it.second) }
    val undo = stringResource(R.string.undo)
    LaunchedEffect(pending) {
        val item = pending ?: return@LaunchedEffect
        val result = withTimeoutOrNull(windowMs) {
            snackbar.showSnackbar(message!!, actionLabel = undo, duration = SnackbarDuration.Indefinite)
        }
        if (result == SnackbarResult.ActionPerformed) onUndo(item.first)
        onDone()
    }
}

/** Spec 11b: "N reminders added" and "Removed X", each with Undo. */
@Composable
private fun CatalogueUndoSnackbars(snackbar: SnackbarHostState, sysd: SysdViewModel) {
    val added = sysd.lastAdded
    val removed = sysd.lastRemoved
    val undo = stringResource(R.string.undo)
    val addedMessage = added?.let { pluralStringResource(R.plurals.sysd_added_n, it.size, it.size) }
    val removedMessage = removed?.let { stringResource(R.string.sysd_removed_named, it.first) }
    LaunchedEffect(added) {
        val ids = added ?: return@LaunchedEffect
        val result = snackbar.showSnackbar(addedMessage!!, actionLabel = undo, duration = SnackbarDuration.Short)
        if (result == SnackbarResult.ActionPerformed) sysd.undoAdd(ids)
        sysd.lastAdded = null
    }
    LaunchedEffect(removed) {
        val pair = removed ?: return@LaunchedEffect
        val result = snackbar.showSnackbar(removedMessage!!, actionLabel = undo, duration = SnackbarDuration.Short)
        if (result == SnackbarResult.ActionPerformed) sysd.undoRemove(pair.second)
        sysd.lastRemoved = null
    }
}

@Composable
fun ReminderApp(
    container: AppContainer,
    openRequest: Long?,
    onOpenRequestConsumed: () -> Unit,
    launchRequest: LaunchRequest? = null,
    onLaunchRequestConsumed: () -> Unit = {},
    laterRequest: Long? = null,
    onLaterRequestConsumed: () -> Unit = {},
) {
    val context = LocalContext.current
    val viewModel: ReminderViewModel = viewModel(factory = ReminderViewModelFactory(container))
    val chooseAlert = rememberAlertChoice(viewModel)
    val reminders by viewModel.reminders.collectAsStateWithLifecycle()
    val quickTimes by viewModel.quickTimes.collectAsStateWithLifecycle()
    val snoozeOptions by viewModel.snoozeOptions.collectAsStateWithLifecycle()
    val quiet by viewModel.quietHours.collectAsStateWithLifecycle()
    val nav = rememberSaveable(saver = DoNav.Saver) { DoNav() }
    var editId by rememberSaveable { mutableStateOf<Long?>(null) }
    var laterId by rememberSaveable { mutableStateOf<Long?>(null) }
    var exactAllowed by remember { mutableStateOf(AlarmPermissions.canScheduleExact(context)) }
    var notificationsAllowed by remember { mutableStateOf(AlarmPermissions.canPostNotifications(context)) }
    var permissionTick by remember { mutableIntStateOf(0) }
    val health by container.health.snapshot.collectAsStateWithLifecycle()
    val unlock by container.billing.ui.collectAsStateWithLifecycle()
    val backupUi by container.backup.ui.collectAsStateWithLifecycle()
    var replaceCount by remember { mutableIntStateOf(0) }
    val sysd: SysdViewModel = viewModel(factory = SysdViewModelFactory(container))
    val card by sysd.card.collectAsStateWithLifecycle()
    val sysdItems by sysd.items.collectAsStateWithLifecycle()
    val sysdAdded by sysd.added.collectAsStateWithLifecycle()
    var allFilter by rememberSaveable { mutableStateOf(AllFilter.ACTIVE) }
    var allQuery by rememberSaveable { mutableStateOf("") }
    var settingsTick by remember { mutableIntStateOf(0) }
    val snackbar = remember { SnackbarHostState() }
    var pendingUndo by remember { mutableStateOf<Pair<Long, String>?>(null) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val zone = ZoneId.systemDefault()
    val is24Hour = rememberIs24Hour()
    LaunchedEffect(reminders) { now = System.currentTimeMillis() }
    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(30_000)
            now = System.currentTimeMillis()
        }
    }

    DoBackHandler(nav)
    UndoDeleteSnackbar(snackbar, pendingUndo, onUndo = viewModel::restore, onDone = { pendingUndo = null })
    UndoRenameSnackbar(snackbar, viewModel.renamedForUndo, onUndo = viewModel::undoRename, onDone = { viewModel.renamedForUndo = null })
    CatalogueUndoSnackbars(snackbar, sysd)

    fun openUnlock() {
        // Paused before the screen opens, so no date question flashes over the paywall.
        sysd.dateQueue.pause()
        nav.go(Screens.UNLOCK)
    }

    // Spec 17 section E: catalogue jobs never count towards the free limit, so no catalogue
    // flow opens the paywall.
    fun catalogueAdd(item: LocalItem, date: java.time.LocalDate?, kind: CardKind? = null) {
        sysd.addOne(item, date, kind)
    }

    fun catalogueAddAll(items: List<LocalItem>, kind: CardKind? = null) {
        sysd.addAll(items, kind)
    }

    // Spec 15 (after QA): date questions from the Catalogue tab and the Today card, asked here so
    // they outlive the card (it goes once anything is added) and a rotation (the queue is in the view model).
    DateQueueHost(sysd.dateQueue) { item, date, kind -> catalogueAdd(item, date, kind) }

    fun finishPicks(plans: List<PlannedAdd>) {
        sysd.finishOnboarding()
        sysd.addPlans(plans)
        nav.selectTab(DoTab.TODAY)
    }

    // Spec 16: a list from the website (install referrer, do://import link or a typed code).
    fun openImport(code: String?) {
        sysd.openImport(code)
        if (nav.current == Screens.IMPORT) return
        nav.go(Screens.IMPORT)
    }

    fun listArrived(code: String?) {
        // First run steps 1 and 2 are on screen, or about to be (the referrer can answer first).
        val firstRunSteps = nav.current == Screens.FIRST_PERMISSIONS || nav.current == Screens.FIRST_REMINDER ||
            (!container.settings.firstRunIntroDone() && sysd.onboardingPending())
        when (ImportRoutes.onArrival(firstRunSteps)) {
            // Shown where first run step 3 would start; it then replaces steps 3 and 4.
            // Kept in settings until it is shown and then added or dismissed (QA finding 1).
            ImportRoute.AFTER_FIRST_REMINDER -> if (code != null) sysd.waitingImport = code
            ImportRoute.NOW -> openImport(code)
        }
    }

    /** Where first run steps 3 and 4 would start: a waiting list replaces them. */
    fun startStep3(replace: Boolean) {
        val waiting = sysd.waitingImport
        if (waiting != null) {
            sysd.waitingImport = null
            sysd.openImport(waiting)
            if (replace) nav.replace(Screens.IMPORT) else nav.go(Screens.IMPORT)
        } else {
            sysd.startOnboarding()
            if (replace) nav.replace(Screens.AREAS) else nav.go(Screens.AREAS)
        }
    }

    // As Spec 15's finishPicks. Spec 17 section E: catalogue jobs never count, so no paywall.
    fun finishImport(plans: List<PlannedAdd>) {
        sysd.finishImport(plans)
        nav.selectTab(DoTab.TODAY)
    }

    // Spec 16: the Play install referrer, read once on first launch; silent when there is none.
    LaunchedEffect(Unit) {
        try {
            // The code is stored before the referrer is marked read (QA finding 1).
            container.installReferrer.check { code -> container.settings.setPendingList(code) }
        } catch (error: kotlinx.coroutines.CancellationException) {
            throw error
        } catch (error: Exception) {
            // Silent: no list.
        }
        // A list kept from the referrer, or from before the process was stopped (QA findings 1 and 5).
        val pending = sysd.waitingImport
        if (pending != null) {
            if (nav.current == Screens.IMPORT) sysd.openImport(pending) else listArrived(pending)
        }
    }

    // A list with nothing to add arrived in place of first run steps 3 and 4: carry on to them.
    val importUi by sysd.importState.collectAsStateWithLifecycle()
    LaunchedEffect(importUi) {
        if (importUi == ImportUi.NothingForFirstRun) {
            sysd.nothingForFirstRunSeen()
            sysd.startOnboarding()
            nav.replace(Screens.AREAS)
        }
    }

    // A Done on a catalogue reminder (from the list or a notification) can bring a related card.
    LaunchedEffect(reminders) { sysd.refreshCard() }

    // Spec 14 first run steps 1 and 2, once, on a phone with no reminders yet.
    LaunchedEffect(Unit) {
        if (!container.settings.firstRunIntroDone()) {
            val empty = container.reminderDao().all().isEmpty()
            if (empty && sysd.onboardingPending()) {
                nav.go(Screens.FIRST_PERMISSIONS)
            } else {
                container.settings.setFirstRunIntroDone()
            }
        }
    }

    // First run steps 3 and 4 (Spec 11): once, the first time there is an active reminder.
    LaunchedEffect(nav.current, reminders) {
        if (nav.current == Screens.TODAY && reminders.any { !it.isDone } && sysd.onboardingPending()) {
            startStep3(replace = false)
        }
    }

    var addEntry by rememberSaveable { mutableStateOf(CaptureEntry.APP.name) }
    var addText by rememberSaveable { mutableStateOf("") }
    var addNonce by rememberSaveable { mutableIntStateOf(0) }
    // Spec 19: the photo chosen on the Add form. A new Add (new nonce) starts with none.
    var addPhoto by rememberSaveable(addNonce) { mutableStateOf<String?>(null) }

    fun openAdd(entry: CaptureEntry, text: String?) {
        viewModel.reloadQuickTimes()
        addEntry = entry.name
        addText = text.orEmpty()
        addNonce++
        nav.go(Screens.ADD)
    }

    fun openEdit(id: Long) {
        viewModel.reloadQuickTimes()
        editId = id
        nav.go(Screens.EDIT)
    }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        container.scope.launch { container.backup.exportToUri(uri) }
    }
    val openLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        container.scope.launch {
            val bytes = try {
                context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            } catch (error: Throwable) {
                null
            }
            container.backup.preview(bytes ?: byteArrayOf())
        }
    }
    val treeLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        container.scope.launch { container.backup.rememberTree(uri) }
    }
    val notificationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        notificationsAllowed = AlarmPermissions.canPostNotifications(context)
    }

    LaunchedEffect(backupUi.preview?.exportedAt) {
        if (backupUi.preview != null) replaceCount = container.backup.reminderCount()
    }

    fun suggestedExportName(): String = BackupNames.suggested(System.currentTimeMillis(), ZoneId.systemDefault())

    fun refreshPermissions() {
        exactAllowed = AlarmPermissions.canScheduleExact(context)
        notificationsAllowed = AlarmPermissions.canPostNotifications(context)
        permissionTick++
    }

    fun applyHealthFix(fix: HealthFix) {
        when (fix.kind) {
            HealthActionKind.RESTORE_ALARMS -> container.scope.launch { container.health.restoreAlarms() }
            HealthActionKind.REENABLE_BOOT -> container.scope.launch { container.health.reenableBootReceiver() }
            HealthActionKind.CLEAR_LATE -> container.scope.launch { container.health.clearLate() }
            HealthActionKind.BACKUP -> nav.go(Screens.BACKUP)
            else -> HealthIntents.open(context, fix)
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshPermissions()
                viewModel.reloadQuickTimes()
                viewModel.reloadQuiet()
                settingsTick++
                sysd.reload()
                now = System.currentTimeMillis()
                container.scope.launch {
                    if (UserUnlock.isUnlocked(context)) container.scheduler.rescheduleAll()
                    container.health.refresh()
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        val permissionReceiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                refreshPermissions()
                container.scope.launch {
                    if (UserUnlock.isUnlocked(context)) container.scheduler.rescheduleAll()
                }
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.registerReceiver(context, permissionReceiver, IntentFilter(EXACT_ALARM_PERMISSION_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED)
        }
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) context.unregisterReceiver(permissionReceiver)
        }
    }

    LaunchedEffect(openRequest) {
        val id = openRequest ?: return@LaunchedEffect
        openEdit(id)
        onOpenRequestConsumed()
    }
    LaunchedEffect(laterRequest) {
        val id = laterRequest ?: return@LaunchedEffect
        openEdit(id)
        laterId = id
        onLaterRequestConsumed()
    }
    LaunchedEffect(launchRequest) {
        val request = launchRequest ?: return@LaunchedEffect
        when (request) {
            is LaunchRequest.Add -> openAdd(request.entry, request.text)
            LaunchRequest.Today -> nav.selectTab(DoTab.TODAY)
            LaunchRequest.Health -> nav.go(Screens.HEALTH)
            is LaunchRequest.Import -> listArrived(request.code ?: "")
        }
        onLaunchRequestConsumed()
    }

    if (unlock.celebrate) {
        AlertDialog(
            onDismissRequest = { container.billing.clearCelebrate() },
            text = { Text(stringResource(R.string.paywall_active)) },
            confirmButton = { TextButton(onClick = { container.billing.clearCelebrate() }) { Text(stringResource(R.string.ok)) } },
        )
    }
    laterId?.let { id ->
        LaterDialog(
            options = snoozeOptions,
            onPick = { index, option ->
                viewModel.snooze(id, index, option)
                laterId = null
                nav.home()
            },
            onChooseTime = { laterId = null },
            onDismiss = { laterId = null },
        )
    }

    fun requestNotifications() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        !AlarmPermissions.canPostNotifications(context) &&
        !viewModel.hasRequestedNotificationPermission()

    when (val screen = nav.current) {
        Screens.ADD, Screens.FIRST_REMINDER -> {
            val first = screen == Screens.FIRST_REMINDER
            ReminderForm(
                mode = if (first) FormMode.FIRST else FormMode.ADD,
                formKey = if (first) "first" else "add-$addNonce",
                initialTitle = if (first) "" else addText,
                initialDueAt = null,
                initialNagMinutes = viewModel.defaultNagMinutes(),
                initialAlert = viewModel.defaultAlertLevel(),
                parseDates = viewModel.parseDatesEnabled(),
                onBack = { nav.back() },
                onSkip = if (first) {
                    {
                        container.settings.setFirstRunIntroDone()
                        if (sysd.onboardingPending()) {
                            startStep3(replace = true)
                        } else {
                            nav.selectTab(DoTab.TODAY)
                        }
                    }
                } else {
                    null
                },
                onSave = { title, dueAt, nagMinutes, rule, _, alert ->
                    val entry = if (first) CaptureEntry.APP else CaptureEntry.fromName(addEntry) ?: CaptureEntry.APP
                    if (first) container.settings.setFirstRunIntroDone()
                    viewModel.add(entry, title, dueAt, nagMinutes, rule, alert, photoName = addPhoto) { created ->
                        if (created) nav.selectTab(if (first) DoTab.TODAY else nav.tab) else openUnlock()
                    }
                },
                shortcuts = quickTimes.slots.take(QuickTimes.SHOWN_COUNT),
                postpone = quickTimes.postpone,
                promptMode = viewModel::repeatPromptMode,
                onPromptMode = viewModel::setRepeatPromptMode,
                weekStart = viewModel.weekStart(),
                requestNotificationsFirst = ::requestNotifications,
                onNotificationPrompt = { viewModel.markNotificationPermissionRequested() },
                onPermissionResult = { refreshPermissions() },
                chooseAlert = chooseAlert,
                related = if (first) null else { typed -> KeywordMatch.related(typed, sysdItems, sysdAdded) },
                onAddRelated = { item, date -> catalogueAdd(item, date) },
                photo = if (first) null else PhotoFormState(container.photos, addPhoto, initial = null) { addPhoto = it },
            )
        }
        Screens.EDIT -> EditReminderScreen(
            viewModel = viewModel,
            editId = editId,
            shortcuts = quickTimes.slots.take(QuickTimes.SHOWN_COUNT),
            postpone = quickTimes.postpone,
            chooseAlert = chooseAlert,
            now = now,
            onBack = { nav.back() },
            onSaved = { nav.home() },
            onRenameBlocked = { openUnlock() },
            onDone = { id ->
                viewModel.markDone(id)
                nav.home()
            },
            onDelete = { reminder ->
                viewModel.delete(reminder.id)
                pendingUndo = reminder.id to reminder.title
                nav.home()
            },
        )
        Screens.FIRST_PERMISSIONS -> {
            val tick = permissionTick
            FirstRunPermissionsScreen(
                items = firstRunItems(context, tick, onNotifications = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        viewModel.markNotificationPermissionRequested()
                        notificationLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        openNotificationSettings(context)
                    }
                }),
                testMessage = health.testMessage,
                onTest = { container.scope.launch { container.health.armTest() } },
                onContinue = { nav.replace(Screens.FIRST_REMINDER) },
            )
        }
        Screens.ASSISTANTS -> {
            val cloud = container.cloud
            if (cloud == null) {
                LaunchedEffect(Unit) { nav.back() }
            } else {
                val cloudUi by cloud.ui.collectAsStateWithLifecycle()
                LaunchedEffect(Unit) { if (cloud.hasIdentity()) cloud.refreshAgents() }
                AssistantsScreen(
                    ui = cloudUi,
                    held = reminders.filter { it.approval == Approval.PENDING.name && !it.isDone },
                    onBack = {
                        cloud.clearPairing()
                        nav.back()
                    },
                    onConnect = { container.scope.launch { cloud.connectAssistant() } },
                    onRefresh = { container.scope.launch { cloud.refreshAgents() } },
                    onDisconnect = { agentId -> container.scope.launch { cloud.disconnect(agentId) } },
                    onAssistantsEnabled = { on -> container.scope.launch { cloud.setAssistantsEnabled(on) } },
                    onAskBefore = cloud::setAskBeforeRingThrough,
                    onDecision = { id, decision -> container.scope.launch { cloud.resolveApproval(id, decision) } },
                )
            }
        }
        Screens.UNLOCK -> {
            val activity = context as? android.app.Activity
            // Spec 15 (Tim, after the QA re-test): no date question over the paywall. Paused while
            // this screen is open, back when it closes; buying resumes it at once.
            DisposableEffect(Unit) {
                sysd.dateQueue.pause()
                onDispose { sysd.dateQueue.resume() }
            }
            LaunchedEffect(unlock.active) { if (unlock.active) sysd.dateQueue.resume() }
            // Spec 17 section E: an Edit rename of a catalogue job waiting on the paywall (kept in
            // the view model across rotation). Catalogue flows never open the paywall.
            val rename = viewModel.pendingRename?.takeIf { it.onPaywall }
            // Back never saves. Spec 15 (Claude's call for Gareth): Back also drops the date
            // questions waiting behind the paywall, so picking a date never bounces back to it.
            val leaveUnlock: () -> Unit = {
                viewModel.pendingRename = null
                sysd.dateQueue.keepFree()
                nav.back()
            }
            // Bought while a rename waited: save it now (it no longer counts against a limit).
            LaunchedEffect(unlock.active, rename) {
                if (unlock.active && rename != null) {
                    viewModel.saveRename(rename.copy(onPaywall = false)) { result ->
                        if (result != EditResult.BLOCKED_BY_CAP) nav.home()
                    }
                }
            }
            // System Back does the same as the Back button (registered after DoBackHandler, so it wins).
            BackHandler { leaveUnlock() }
            UnlockScreen(
                state = unlock,
                onBack = leaveUnlock,
                onBuy = { if (activity != null) container.startPurchase(activity) },
                onRestore = { container.billing.restore() },
                onManage = { openSubscriptionPage(context) },
                onKeepFree = if (rename == null) {
                    {
                        sysd.dateQueue.keepFree()
                        nav.back()
                    }
                } else {
                    {
                        // "Keep as it was": nothing is saved; the job stays a catalogue job.
                        viewModel.pendingRename = null
                        sysd.dateQueue.keepFree()
                        nav.home()
                    }
                },
                keepLabel = if (rename == null) null else stringResource(R.string.rename_keep_as_it_was),
            )
        }
        Screens.IMPORT -> {
            // Spec 16: Back is "Not now": nothing is added or saved.
            BackHandler {
                sysd.cancelImport()
                nav.selectTab(DoTab.TODAY)
            }
            ImportScreen(
                viewModel = sysd,
                onAdd = { plans -> finishImport(plans) },
                onClose = {
                    sysd.cancelImport()
                    nav.selectTab(DoTab.TODAY)
                },
            )
        }
        Screens.AREAS -> AreasScreen(
            note = if (sysd.firstRunNote) stringResource(R.string.import_nothing_first_run) else null,
            initial = sysd.areas.collectAsStateWithLifecycle().value,
            onNext = { areas ->
                sysd.setAreas(areas)
                nav.replace(Screens.PICKS)
            },
            onSkip = {
                sysd.skipOnboarding()
                nav.selectTab(DoTab.TODAY)
            },
        )
        Screens.PICKS -> PicksScreen(
            viewModel = sysd,
            onAdd = { plans -> finishPicks(plans) },
            onSkip = {
                sysd.skipOnboarding()
                nav.selectTab(DoTab.TODAY)
            },
        )
        Screens.BACKUP -> BackupScreen(
            ui = backupUi,
            currentCount = replaceCount,
            onBack = { nav.back() },
            onBackupNow = {
                if (!backupUi.folderSet) {
                    exportLauncher.launch(suggestedExportName())
                } else {
                    container.scope.launch { container.backup.backupNow() }
                }
            },
            onChooseFolder = { treeLauncher.launch(null) },
            onStopFolder = { container.scope.launch { container.backup.configureFolder("", clearSuccess = false) } },
            onRestore = { openLauncher.launch(arrayOf("application/json", "*/*")) },
            onApply = { mode, uuids -> container.scope.launch { container.backup.applyPreview(mode, uuids) } },
            onDismissPreview = { container.backup.clearPreview() },
            onDismissError = { container.backup.clearError() },
            onExport = { exportLauncher.launch(suggestedExportName()) },
        )
        Screens.HEALTH -> HealthCheckScreen(
            report = health,
            onBack = { nav.back() },
            onFix = ::applyHealthFix,
            onTest = { container.scope.launch { container.health.armTest() } },
        )
        Screens.QUIET -> QuietHoursScreen(
            quiet = quiet,
            onBack = { nav.back() },
            onEnabled = viewModel::setQuietEnabled,
            onStart = viewModel::setQuietStart,
            onEnd = viewModel::setQuietEnd,
            onLoudPauses = viewModel::setQuietCriticalPauses,
        )
        Screens.LATER -> LaterOptionsScreen(options = snoozeOptions, onBack = { nav.back() }, onSave = viewModel::setSnoozeOption)
        Screens.SHORTCUTS -> TimeShortcutsScreen(
            slots = quickTimes.slots,
            postpone = quickTimes.postpone,
            onBack = { nav.back() },
            onSlot = viewModel::setQuickTimeSlot,
            onPostpone = viewModel::setPostponeMode,
        )
        Screens.ABOUT -> AboutScreen(version = BuildConfig.VERSION_NAME, onBack = { nav.back() })
        else -> {
            val tab = nav.tab
            HomeScaffold(
                tab = tab,
                onTab = nav::selectTab,
                onAdd = if (tab == DoTab.TODAY || tab == DoTab.ALL) {
                    { openAdd(CaptureEntry.APP, null) }
                } else {
                    null
                },
                settingsBadge = health.badge,
                snackbar = snackbar,
            ) { padding ->
                when (tab) {
                    DoTab.TODAY -> TodayScreen(
                        reminders = reminders,
                        now = now,
                        zone = zone,
                        is24Hour = is24Hour,
                        onOpen = ::openEdit,
                        onDone = viewModel::markDone,
                        onDelete = { r ->
                            viewModel.delete(r.id)
                            pendingUndo = r.id to r.title
                        },
                        padding = padding,
                        banners = {
                            if (ExactAlarmPolicy.shouldShowExactAlarmBanner(Build.VERSION.SDK_INT, exactAllowed)) {
                                item {
                                    PermissionBanner(
                                        stringResource(R.string.banner_exact_alarm),
                                        stringResource(R.string.banner_exact_alarm_button),
                                    ) { openExactAlarmSettings(context) }
                                }
                            }
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !notificationsAllowed) {
                                item {
                                    PermissionBanner(
                                        stringResource(R.string.banner_notifications),
                                        stringResource(R.string.banner_notifications_button),
                                    ) { openNotificationSettings(context) }
                                }
                            }
                        },
                        card = card?.let { shown ->
                            {
                                val doneTitle = shown.forItemId?.let { id -> container.catalogue.catalogue.item(id)?.title }
                                TodayCard(
                                    card = shown,
                                    doneTitle = doneTitle,
                                    onAdd = { item, date -> catalogueAdd(item, date, shown.kind) },
                                    onOpenCatalogue = {
                                        sysd.followed(shown.kind)
                                        nav.selectTab(DoTab.CATALOGUE)
                                    },
                                    onNotNow = { sysd.notNow(shown.kind) },
                                    onStop = sysd::stopSuggesting,
                                    others = { item -> sysd.topicMates(item, sysdAdded) },
                                    onAddPicked = { items, dates -> sysd.addPicked(items, dates, shown.kind) },
                                )
                            }
                        },
                    )
                    DoTab.ALL -> AllScreen(
                        reminders = reminders,
                        filter = allFilter,
                        onFilter = { allFilter = it },
                        query = allQuery,
                        onQuery = { allQuery = it },
                        free = AllList.freeIndicator(reminders, subscribed = unlock.active),
                        onFree = ::openUnlock,
                        now = now,
                        zone = zone,
                        is24Hour = is24Hour,
                        onOpen = ::openEdit,
                        onDone = viewModel::markDone,
                        onDelete = { r ->
                            viewModel.delete(r.id)
                            pendingUndo = r.id to r.title
                        },
                        padding = padding,
                    )
                    DoTab.CATALOGUE -> CatalogueScreen(
                        viewModel = sysd,
                        onAdd = { item, date -> catalogueAdd(item, date) },
                        onRemove = { item -> sysd.remove(item.id) },
                        padding = padding,
                        onAddPicked = { items, dates -> sysd.addPicked(items, dates) },
                        onEnterCode = { openImport(null) },
                    )
                    DoTab.SETTINGS -> {
                        val tick = settingsTick + permissionTick
                        SettingsScreen(
                            ui = SettingsUi(
                                subscription = unlock,
                                defaultNag = remember(tick) { viewModel.defaultNagMinutes() },
                                defaultLevel = remember(tick) { viewModel.defaultAlertLevel() },
                                quiet = quiet,
                                weekStart = remember(tick) { viewModel.weekStart() },
                                parseDates = remember(tick) { viewModel.parseDatesEnabled() },
                                suggestionsOn = remember(tick) { sysd.suggestionsOn() },
                                healthBadge = health.badge,
                                assistantsAvailable = container.cloudConfig.enabled,
                                fullScreenAllowed = remember(tick) { AlertPermissions.canUseFullScreenIntent(context) },
                                dndAllowed = remember(tick) { AlertPermissions.hasDndAccess(context) },
                            ),
                            actions = SettingsActions(
                                onSubscription = ::openUnlock,
                                onDefaultNag = {
                                    viewModel.setDefaultNagMinutes(it)
                                    settingsTick++
                                },
                                onDefaultLevel = { level ->
                                    chooseAlert(level) {
                                        viewModel.setDefaultAlertLevel(level)
                                        settingsTick++
                                    }
                                },
                                onQuietHours = { nav.go(Screens.QUIET) },
                                onFollowDnd = viewModel::setQuietFollowDnd,
                                onLaterOptions = { nav.go(Screens.LATER) },
                                onTimeShortcuts = { nav.go(Screens.SHORTCUTS) },
                                onAssistants = { nav.go(Screens.ASSISTANTS) },
                                onSuggestions = {
                                    sysd.setSuggestionsOn(it)
                                    settingsTick++
                                },
                                onHealth = { nav.go(Screens.HEALTH) },
                                onEnterCode = { openImport(null) },
                                onParseDates = {
                                    viewModel.setParseDatesEnabled(it)
                                    settingsTick++
                                },
                                onWeekStart = {
                                    viewModel.setWeekStart(it)
                                    settingsTick++
                                },
                                onBackup = { nav.go(Screens.BACKUP) },
                                onAbout = { nav.go(Screens.ABOUT) },
                                onRestorePrompts = { viewModel.setRepeatPromptMode(RepeatPromptMode.PROMPT) },
                                onOpenFullScreen = { openSettings(context, AlertPermissions.fullScreenSettings(context)) },
                                onOpenDnd = { openSettings(context, AlertPermissions.dndSettings()) },
                            ),
                            padding = padding,
                        )
                    }
                }
            }
        }
    }
}

private fun firstRunItems(context: Context, tick: Int, onNotifications: () -> Unit): List<PermissionItem> {
    check(tick >= 0)
    return listOf(
        PermissionItem(
            title = context.getString(R.string.first_perm_notifications),
            body = context.getString(R.string.first_perm_notifications_body),
            allowed = AlarmPermissions.canPostNotifications(context),
            optional = false,
            onAllow = onNotifications,
        ),
        PermissionItem(
            title = context.getString(R.string.first_perm_alarms),
            body = context.getString(R.string.first_perm_alarms_body),
            allowed = AlarmPermissions.canScheduleExact(context),
            optional = false,
            onAllow = { openExactAlarmSettings(context) },
        ),
        PermissionItem(
            title = context.getString(R.string.first_perm_full_screen),
            body = context.getString(R.string.first_perm_full_screen_body),
            allowed = AlertPermissions.canUseFullScreenIntent(context),
            optional = true,
            onAllow = { openSettings(context, AlertPermissions.fullScreenSettings(context)) },
        ),
        PermissionItem(
            title = context.getString(R.string.first_perm_battery),
            body = context.getString(R.string.first_perm_battery_body),
            allowed = isIgnoringBattery(context),
            optional = false,
            // Opens the system list; never a direct exemption request (Play policy).
            onAllow = { openSettings(context, Intent(HealthIntents.ACTION_BATTERY_LIST)) },
        ),
    )
}

private fun isIgnoringBattery(context: Context): Boolean {
    val power = context.getSystemService(Context.POWER_SERVICE) as? android.os.PowerManager ?: return false
    return power.isIgnoringBatteryOptimizations(context.packageName)
}

/** Spec 14: the notification's Later... opens this over the reminder's Edit. */
@Composable
fun LaterDialog(
    options: List<SnoozeOption>,
    onPick: (Int, SnoozeOption) -> Unit,
    onChooseTime: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.later_title)) },
        text = {
            Column {
                options.forEachIndexed { index, option ->
                    TextButton(onClick = { onPick(index, option) }, modifier = Modifier.heightIn(min = DoLook.MinTouch)) {
                        Text(SnoozeLabels.format(option))
                    }
                }
                TextButton(onClick = onChooseTime, modifier = Modifier.heightIn(min = DoLook.MinTouch)) {
                    Text(stringResource(R.string.later_choose_time))
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun EditReminderScreen(
    viewModel: ReminderViewModel,
    editId: Long?,
    shortcuts: List<com.evansappstudio.doapp.alarm.QuickTimeSlot>,
    postpone: com.evansappstudio.doapp.alarm.PostponeMode,
    chooseAlert: (com.evansappstudio.doapp.alarm.AlertLevel, () -> Unit) -> Unit,
    now: Long,
    onBack: () -> Unit,
    onSaved: () -> Unit,
    onDone: (Long) -> Unit,
    onDelete: (Reminder) -> Unit,
    /** Spec 17 section E: renaming a catalogue job would pass the free limit; open the paywall. */
    onRenameBlocked: () -> Unit = {},
) {
    var reminder by remember(editId) { mutableStateOf<Reminder?>(null) }
    var history by remember(editId) { mutableStateOf<List<HistoryLine>>(emptyList()) }
    var checked by remember(editId) { mutableStateOf(false) }
    LaunchedEffect(editId) {
        val id = editId
        val loaded = if (id == null) null else viewModel.reminderOrNull(id)
        reminder = loaded
        history = if (loaded == null) emptyList() else viewModel.history(loaded)
        checked = true
    }
    when {
        !checked -> Unit
        reminder == null -> SubScreen(stringResource(R.string.edit_reminder), onBack) {
            Text(stringResource(R.string.missing_reminder), modifier = Modifier.padding(16.dp))
        }
        else -> {
            val current = reminder!!
            val store = rememberPhotoStore()
            // Spec 19: what the form shows now; Keep until the person changes it.
            var photoName by rememberSaveable(current.id) { mutableStateOf(current.photoName) }
            ReminderForm(
                mode = FormMode.EDIT,
                formKey = current.id,
                initialTitle = current.title,
                initialDueAt = current.dueAt,
                initialNagMinutes = current.nagMinutes ?: 0,
                initialRule = current.repeatRule(),
                initialPatternDueAt = current.patternDueAt,
                initialAlert = current.alert(),
                parseDates = viewModel.parseDatesEnabled(),
                saveEnabled = !current.isDone,
                onBack = onBack,
                onSave = { title, dueAt, nagMinutes, rule, shift, alert ->
                    val photoEdit = if (photoName == current.photoName) PhotoEdit.Keep else PhotoEdit.Set(photoName)
                    if (renamesCatalogueJob(current, title)) {
                        // Spec 17 section E: say so first; the save waits on the confirm.
                        viewModel.pendingRename = PendingRename(current.id, current.title, title.trim(), dueAt, nagMinutes, rule, shift, alert, photo = photoEdit)
                    } else {
                        viewModel.update(current.id, title, dueAt, nagMinutes, rule, shift, alert, photoEdit)
                        onSaved()
                    }
                },
                shortcuts = shortcuts,
                postpone = postpone,
                promptMode = viewModel::repeatPromptMode,
                onPromptMode = viewModel::setRepeatPromptMode,
                weekStart = viewModel.weekStart(),
                chooseAlert = chooseAlert,
                onDeleteFromBar = { onDelete(current) },
                photo = store?.let { PhotoFormState(it, photoName, initial = current.photoName) { photoName = it } },
                extras = {
                    EditExtras(
                        reminder = current,
                        why = viewModel.catalogueWhy(current),
                        history = history,
                        now = now,
                        onDone = { onDone(current.id) },
                        onDelete = { onDelete(current) },
                    )
                },
            )
            val waiting = viewModel.pendingRename?.takeIf { it.id == current.id && !it.onPaywall }
            if (waiting != null) {
                RenameConfirmDialog(
                    onConfirm = {
                        viewModel.saveRename(waiting) { result ->
                            if (result == EditResult.BLOCKED_BY_CAP) onRenameBlocked() else onSaved()
                        }
                    },
                    onCancel = { viewModel.pendingRename = null },
                )
            }
        }
    }
}

/** Spec 17 section E: shown before a catalogue job's renamed title is saved. */
@Composable
fun RenameConfirmDialog(onConfirm: () -> Unit, onCancel: () -> Unit) {
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(stringResource(R.string.rename_confirm_title)) },
        text = { Text(stringResource(R.string.rename_confirm_body)) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onClick = onCancel) { Text(stringResource(R.string.cancel)) } },
    )
}

/** Spec 17 section E: after a rename made a catalogue job one of your own Dos, Undo puts it back. */
@Composable
fun UndoRenameSnackbar(
    snackbar: SnackbarHostState,
    renamed: RenamedJob?,
    onUndo: (RenamedJob) -> Unit,
    onDone: () -> Unit,
    now: () -> Long = { System.currentTimeMillis() },
) {
    val message = renamed?.let { stringResource(R.string.rename_now_own, it.newTitle) }
    val undo = stringResource(R.string.undo)
    LaunchedEffect(renamed) {
        val job = renamed ?: return@LaunchedEffect
        // Counts down from the rename's own deadline, so a rotation never restarts the window.
        val left = job.remainingMs(now())
        if (left <= 0L) {
            onDone()
            return@LaunchedEffect
        }
        val result = withTimeoutOrNull(left) {
            snackbar.showSnackbar(message!!, actionLabel = undo, duration = SnackbarDuration.Indefinite)
        }
        if (result == SnackbarResult.ActionPerformed) onUndo(job)
        onDone()
    }
}

/** Edit's own sections (design screen 11): the catalogue why, History, Mark done and Delete. */
@Composable
fun ColumnScope.EditExtras(
    reminder: Reminder,
    why: String?,
    history: List<HistoryLine>,
    now: Long,
    onDone: () -> Unit,
    onDelete: () -> Unit,
    zone: ZoneId = ZoneId.systemDefault(),
) {
    val is24Hour = rememberIs24Hour()
    val locale = deviceLocale()
    if (why != null) {
        Surface(
            color = DoLook.CatalogueGround,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.edit_from_sysd), color = DoLook.CatalogueInk, style = MaterialTheme.typography.titleSmall)
                Text(why, color = DoLook.CatalogueInk, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
    if (!reminder.isDone) {
        Button(
            onClick = onDone,
            modifier = Modifier.fillMaxWidth().heightIn(min = DoLook.MinTouch).padding(top = 8.dp),
            colors = ButtonDefaults.buttonColors(containerColor = DoLook.Ink, contentColor = DoLook.Ground),
        ) { Text(stringResource(R.string.edit_mark_done)) }
    }
    FormSection(stringResource(R.string.edit_history))
    if (history.isEmpty()) {
        Text(stringResource(R.string.edit_history_empty), color = DoLook.Secondary, style = MaterialTheme.typography.bodySmall)
    }
    history.forEach { line ->
        Column(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
            Text(line.text, color = DoLook.Ink, style = MaterialTheme.typography.bodyMedium)
            Text(whenLine(line.at, now, zone, is24Hour, locale), color = DoLook.Secondary, style = MaterialTheme.typography.bodySmall)
        }
    }
    OutlinedButton(
        onClick = onDelete,
        modifier = Modifier.fillMaxWidth().heightIn(min = DoLook.MinTouch).padding(top = 8.dp),
    ) { Text(stringResource(R.string.edit_delete), color = DoLook.Alarm) }
}

internal fun openExactAlarmSettings(context: Context) {
    val intent = Intent("android.settings.REQUEST_SCHEDULE_EXACT_ALARM").apply {
        data = Uri.parse("package:${context.packageName}")
    }
    try {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    } catch (error: Exception) {
        DoAlarmLog.handlingFailed(id = -1, error)
    }
}

internal fun openNotificationSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
    }
    try {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    } catch (error: Exception) {
        DoAlarmLog.handlingFailed(id = -1, error)
    }
}

/** Opens Play's management page for Do Unlimited. Does nothing if no app can open it. */
internal fun openSubscriptionPage(context: Context) {
    val url = FreeTier.manageSubscriptionUrl(context.packageName)
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: ActivityNotFoundException) {
        // No browser or Play Store: leave the paywall as it is.
    }
}
