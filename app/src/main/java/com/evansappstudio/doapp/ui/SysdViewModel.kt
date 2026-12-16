package com.evansappstudio.doapp.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.evansappstudio.doapp.AppContainer
import com.evansappstudio.doapp.alarm.DoAlarmLog
import com.evansappstudio.doapp.alarm.ReminderCategory
import com.evansappstudio.doapp.catalogue.CardKind
import com.evansappstudio.doapp.catalogue.ImportRoutes
import com.evansappstudio.doapp.catalogue.ImportStart
import com.evansappstudio.doapp.catalogue.ImportStarts
import com.evansappstudio.doapp.catalogue.ListCode
import com.evansappstudio.doapp.catalogue.ListCodeError
import com.evansappstudio.doapp.catalogue.ListCodeResult
import com.evansappstudio.doapp.catalogue.ListPayload
import com.evansappstudio.doapp.catalogue.CatalogueActions
import com.evansappstudio.doapp.catalogue.FrequencyChoice
import com.evansappstudio.doapp.catalogue.LocalItem
import com.evansappstudio.doapp.catalogue.Picks
import com.evansappstudio.doapp.catalogue.PlannedAdd
import com.evansappstudio.doapp.catalogue.SuggestionCard
import com.evansappstudio.doapp.catalogue.SuggestionPolicy
import com.evansappstudio.doapp.data.SettingsStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

/** Spec 16: the import screen. */
sealed interface ImportUi {
    /** A list with nothing to add arrived in place of first run steps 3 and 4: first run carries on. */
    data object NothingForFirstRun : ImportUi

    /** The code field, with the last error (null before any try) and what was typed. */
    data class Enter(val error: ListCodeError?, val typed: String = "") : ImportUi

    /** A list to confirm. [raw] is the clean code. */
    data class Ready(
        val raw: String,
        val payload: ListPayload,
        val start: ImportStart,
        val useAreasOffer: Boolean,
    ) : ImportUi
}

/** What step 4 starts with. Spec 17 section E: no free-slot count, as catalogue jobs never count. */
data class PicksStart(
    val groups: List<Pair<String, List<LocalItem>>>,
    val preTicked: Set<String>,
)

/** Stuff You Should Do on the screens: first run steps 3 and 4, the Catalogue tab and the Today card. */
class SysdViewModel(private val container: AppContainer) : ViewModel() {
    private val service get() = container.catalogue

    private val itemsState = MutableStateFlow(service.items())
    val items: StateFlow<List<LocalItem>> = itemsState.asStateFlow()

    private val areasState = MutableStateFlow(service.areas())
    val areas: StateFlow<Set<String>> = areasState.asStateFlow()

    val added: StateFlow<Set<String>> = container.reminderDao().observeAll()
        .map { CatalogueActions.addedIds(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    private val cardState = MutableStateFlow<SuggestionCard?>(null)
    val card: StateFlow<SuggestionCard?> = cardState.asStateFlow()

    /** Reads settings again (after a resume, or a debug hook) and works out the Today card. */
    fun reload() {
        itemsState.value = service.items()
        areasState.value = service.areas()
        refreshCard()
    }

    fun refreshCard() {
        viewModelScope.launch {
            try {
                val decision = service.decide()
                val shown = decision.card
                if (shown != null) {
                    val today = service.suggestionDate()
                    service.updateSuggestions { SuggestionPolicy.shown(it, shown, today) }
                }
                cardState.value = shown
            } catch (error: Throwable) {
                DoAlarmLog.handlingFailed(id = -1, error)
                cardState.value = null
            }
        }
    }

    fun setAreas(areas: Set<String>) {
        val ordered = ReminderCategory.ALL.filter { it in areas }.toCollection(LinkedHashSet())
        service.setAreas(ordered)
        areasState.value = ordered
        container.backup.noteChange()
    }

    /** First run steps 3 and 4 are due once, the first time there is a reminder. */
    fun onboardingPending(): Boolean = container.settings.sysdOnboarding() == SettingsStore.ONBOARDING_PENDING

    fun startOnboarding() = container.settings.setSysdOnboarding(SettingsStore.ONBOARDING_STARTED)

    fun finishOnboarding() {
        container.settings.setSysdOnboarding(SettingsStore.ONBOARDING_DONE)
        clearPicks()
    }

    /** Skip on step 3 or 4: go to Today and arm the head-start card for the next day. */
    fun skipOnboarding() {
        clearPicks()
        container.settings.setSysdOnboarding(SettingsStore.ONBOARDING_SKIPPED)
        val today = service.suggestionDate()
        service.updateSuggestions { SuggestionPolicy.skipped(it, today) }
        refreshCard()
    }

    suspend fun picksStart(): PicksStart {
        val added = service.actions.addedIds()
        val groups = Picks.grouped(itemsState.value, areasState.value, added, ReminderCategory.ALL)
        val pre = Picks.preTicked(groups.flatMap { it.second }, areasState.value)
        return PicksStart(groups, pre)
    }

    private val picksState = MutableStateFlow<PicksStart?>(null)
    val picks: StateFlow<PicksStart?> = picksState.asStateFlow()

    /** Step 4's ticks, picked dates and Show more, kept here so rotation keeps them. */
    val pickTicks = mutableStateMapOf<String, Boolean>()
    val pickDates = mutableStateMapOf<String, LocalDate>()

    /** Spec 21: step 4's intervals (item id to a stored interval); an item with none keeps its default. */
    val pickFrequencies = mutableStateMapOf<String, String>()
    val pickExpanded = mutableStateMapOf<String, Boolean>()

    /** Spec 15 (after QA): jobs waiting for their date from the Catalogue tab and the Today card. */
    val dateQueue = DateQueue()

    /** Spec 15: which topic lines on step 4 are open, by topic id. */
    val pickTopicOpen = mutableStateMapOf<String, Boolean>()

    fun loadPicks() {
        if (picksState.value != null) return
        viewModelScope.launch {
            val start = picksStart()
            pickTicks.clear()
            start.preTicked.forEach { pickTicks[it] = true }
            picksState.value = start
        }
    }

    fun clearPicks() {
        picksState.value = null
        pickTicks.clear()
        pickDates.clear()
        pickFrequencies.clear()
        pickExpanded.clear()
        pickTopicOpen.clear()
    }

    fun suggestionsOn(): Boolean = !service.suggestionState().stopped

    /** The Settings switch: off is "Stop suggesting", on brings the cards back. */
    fun setSuggestionsOn(on: Boolean) {
        service.updateSuggestions { it.copy(stopped = !on) }
        refreshCard()
    }

    /**
     * First dues for [items], each at its chosen interval ([frequencies], item id to a stored
     * interval; Spec 21). An item with no choice, or a value that does not read, keeps its default.
     */
    fun plan(
        items: List<LocalItem>,
        dates: Map<String, LocalDate>,
        frequencies: Map<String, String> = emptyMap(),
    ): List<PlannedAdd> = service.plan(FrequencyChoice.apply(items, frequencies), dates)

    /**
     * Adds in order. Spec 17 section E: catalogue jobs never count towards the free limit, so
     * nothing here opens the paywall.
     */
    fun addPlans(plans: List<PlannedAdd>) {
        viewModelScope.launch {
            service.add(plans)
            refreshCard()
        }
    }

    /** One item (Catalogue tab, Today card, the Related line): section D with i = 0. */
    fun addOne(item: LocalItem, date: LocalDate?, from: CardKind? = null) {
        if (from != null) service.updateSuggestions { SuggestionPolicy.followed(it, from) }
        val dates = if (date == null) emptyMap() else mapOf(item.id to date)
        addPlans(service.plan(listOf(item), dates))
    }

    /**
     * Spec 15: "Add all" in a topic (Catalogue tab, Today card): one batch, so first dues
     * are spread as in Spec 11 section D. `needsDate` jobs go through [addOne] with their date.
     */
    fun addAll(items: List<LocalItem>, from: CardKind? = null) {
        if (items.isEmpty()) return
        if (from != null) service.updateSuggestions { SuggestionPolicy.followed(it, from) }
        addPlans(service.plan(items, emptyMap()))
    }

    /**
     * Spec 11b: the ticked jobs from the Catalogue tab or the Today card, each already at its
     * chosen frequency, with the dates picked for date jobs. One batch, so first dues spread as
     * in Spec 11 section D. The new ids are kept for the "N reminders added" Undo.
     */
    fun addPicked(items: List<LocalItem>, dates: Map<String, LocalDate>, from: CardKind? = null) {
        if (items.isEmpty()) return
        if (from != null) service.updateSuggestions { SuggestionPolicy.followed(it, from) }
        val plans = service.plan(items, dates)
        viewModelScope.launch {
            val result = service.add(plans)
            if (result.ids.isNotEmpty()) lastAdded = result.ids
            refreshCard()
        }
    }

    /** Spec 11b: ids from the last "Add N reminders", for its Undo; null once shown. */
    var lastAdded by mutableStateOf<List<Long>?>(null)

    /** Spec 11b: the title and ids of the last removed job, for its Undo; null once shown. */
    var lastRemoved by mutableStateOf<Pair<String, List<Long>>?>(null)

    fun undoAdd(ids: List<Long>) {
        viewModelScope.launch {
            service.actions.undoAdd(ids)
            refreshCard()
        }
    }

    fun undoRemove(ids: List<Long>) {
        viewModelScope.launch {
            service.actions.undoRemove(ids)
            refreshCard()
        }
    }

    /** Spec 17: each topic's example sources, for the Catalogue tab. */
    fun topicSources(): Map<String, com.evansappstudio.doapp.catalogue.TopicSources> = service.catalogue.topicSources

    /** Spec 15: the other jobs in [item]'s topic, not yet added. */
    fun topicMates(item: LocalItem, added: Set<String>): List<LocalItem> =
        com.evansappstudio.doapp.catalogue.Topics.mates(item, itemsState.value.filter { it.id !in added })

    /** Soft delete, so it can be restored. */
    fun remove(itemId: String) {
        val title = itemsState.value.firstOrNull { it.id == itemId }?.title
        viewModelScope.launch {
            val ids = service.actions.removeIds(itemId)
            if (ids.isNotEmpty() && title != null) lastRemoved = title to ids
            refreshCard()
        }
    }

    fun notNow(kind: CardKind) {
        val today = service.suggestionDate()
        service.updateSuggestions { SuggestionPolicy.dismiss(it, kind, today) }
        cardState.value = null
    }

    fun stopSuggesting() {
        service.updateSuggestions { SuggestionPolicy.stop(it) }
        cardState.value = null
    }

    fun followed(kind: CardKind) {
        service.updateSuggestions { SuggestionPolicy.followed(it, kind) }
        refreshCard()
    }

    // --- Spec 16: a list from the website ---------------------------------------------------

    /** The import screen's state: entering a code, or a list to confirm. Null when no import is open. */
    private val importStateFlow = MutableStateFlow<ImportUi?>(null)
    val importState: StateFlow<ImportUi?> = importStateFlow.asStateFlow()

    /**
     * A website list waiting to be shown (it arrived during first run steps 1 and 2, or the
     * process was stopped before it was confirmed). Kept in settings (QA finding 1), so it
     * survives the process being stopped; cleared when it is added or dismissed.
     */
    var waitingImport: String?
        get() = if (importStateFlow.value == null) container.settings.pendingListCode() else null
        set(value) {
            container.settings.setPendingList(value)
        }

    /** True while the open import replaces first run steps 3 and 4. */
    var importReplacesFirstRun by mutableStateOf(false)
        private set

    /** Set when a list with nothing to add came in place of first run steps 3 and 4 (shown on step 3). */
    var firstRunNote by mutableStateOf(false)

    /** The confirm screen's ticks and dates (kept apart from step 4's). */
    val importTicks = mutableStateMapOf<String, Boolean>()
    val importDates = mutableStateMapOf<String, LocalDate>()
    val importTopicOpen = mutableStateMapOf<String, Boolean>()

    /** Spec 21: the confirm screen's intervals, seeded from the code (ImportStart.import.frequencies). */
    val importFrequencies = mutableStateMapOf<String, String>()

    /**
     * Opens the import screen: with [code] (a bad one shows the code field and its error), or the
     * empty code field. Only a list that is shown with something to add takes over first run
     * (QA findings 9 and 10): see [submitCode].
     */
    fun openImport(code: String?) {
        importReplacesFirstRun = code != null && container.settings.pendingListReplacesFirstRun()
        if (code == null) {
            importStateFlow.value = ImportUi.Enter(error = null)
        } else {
            submitCode(code)
        }
    }

    /** "Enter a code from the website": decodes [typed] and shows the list or the error. */
    fun submitCode(typed: String) {
        when (val result = ListCode.decode(typed)) {
            is ListCodeResult.Error -> importStateFlow.value = ImportUi.Enter(result.error, typed.take(MAX_TYPED))
            is ListCodeResult.Ok -> viewModelScope.launch {
                val start = prepare(result.payload)
                val takeOver = importReplacesFirstRun || ImportRoutes.replacesSteps3And4(onboardingPending())
                if (takeOver && start.import.toAdd.isEmpty()) {
                    // Nothing to add: first run carries on to steps 3 and 4, with a short note.
                    container.settings.setPendingList(null)
                    closeImport()
                    firstRunNote = true
                    importStateFlow.value = ImportUi.NothingForFirstRun
                    return@launch
                }
                if (takeOver && onboardingPending()) startOnboarding()
                importReplacesFirstRun = takeOver
                // Kept until it is added or dismissed (QA finding 1).
                container.settings.setPendingList(result.raw, takeOver)
                val ready = ImportUi.Ready(result.raw, result.payload, start, useAreasOffer = true)
                importTicks.clear()
                importDates.clear()
                importTopicOpen.clear()
                importFrequencies.clear()
                ready.start.preTicked.forEach { importTicks[it] = true }
                // Spec 21: the list's intervals. Version 2 already fell back to each default.
                // Version 3 kept the carried interval, including one outside the job's choices.
                importFrequencies.putAll(ready.start.import.frequencies)
                importStateFlow.value = ready
            }
        }
    }

    /** First run moved on to step 3 after a list with nothing to add. */
    fun nothingForFirstRunSeen() {
        if (importStateFlow.value == ImportUi.NothingForFirstRun) importStateFlow.value = null
    }

    fun setUseAreasOffer(on: Boolean) {
        val ready = importStateFlow.value as? ImportUi.Ready ?: return
        importStateFlow.value = ready.copy(useAreasOffer = on)
    }

    // Spec 17: no region in the code or the list. The intervals are in
    // start.import.frequencies, seeded into importFrequencies and applied on Add.
    private suspend fun prepare(payload: ListPayload): ImportStart = ImportStarts.start(
        payload = payload,
        catalogue = service.catalogue,
        currentAreas = service.areas(),
        added = service.actions.addedIds(),
    )

    /**
     * Confirm: saves the offered areas (only if the person left the switch on, and only
     * because none were set), then adds [plans] through the catalogue path. Ends first run
     * when the import replaced steps 3 and 4.
     */
    fun finishImport(plans: List<PlannedAdd>) {
        val ready = importStateFlow.value as? ImportUi.Ready
        if (ready != null) {
            ready.start.offer.areas?.takeIf { ready.useAreasOffer }?.let { setAreas(it) }
        }
        if (importReplacesFirstRun) container.settings.setSysdOnboarding(SettingsStore.ONBOARDING_DONE)
        container.settings.setPendingList(null)
        closeImport()
        addPlans(plans)
    }

    /** "Not now" or Back: nothing is added or saved. If it replaced first run, that counts as a skip. */
    fun cancelImport() {
        val replaced = importReplacesFirstRun
        container.settings.setPendingList(null)
        closeImport()
        if (replaced) skipOnboarding()
    }

    private fun closeImport() {
        importStateFlow.value = null
        importReplacesFirstRun = false
        importTicks.clear()
        importDates.clear()
        importTopicOpen.clear()
        importFrequencies.clear()
    }
}

/** A typed code longer than any real one is cut before it is kept on screen. */
private const val MAX_TYPED = 200

class SysdViewModelFactory(private val container: AppContainer) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(SysdViewModel::class.java)) return SysdViewModel(container) as T
        throw IllegalArgumentException("Unknown model $modelClass")
    }
}
