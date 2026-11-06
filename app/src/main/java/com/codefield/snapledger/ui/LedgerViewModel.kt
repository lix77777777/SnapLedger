package com.codefield.snapledger.ui

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.codefield.snapledger.AppContainer
import com.codefield.snapledger.LedgerApplication
import com.codefield.snapledger.logic.BudgetCheck
import com.codefield.snapledger.logic.BudgetLevel
import com.codefield.snapledger.logic.CsvExport
import com.codefield.snapledger.logic.CsvLabels
import com.codefield.snapledger.logic.CurrencyConverter
import com.codefield.snapledger.logic.DemoData
import com.codefield.snapledger.logic.LocationPolicy
import com.codefield.snapledger.logic.MonthlyStats
import com.codefield.snapledger.logic.RateTable
import com.codefield.snapledger.model.Category
import com.codefield.snapledger.model.Currency
import com.codefield.snapledger.model.Entry
import com.codefield.snapledger.model.Money
import com.codefield.snapledger.model.ParsedReceipt
import com.codefield.snapledger.model.Source
import java.io.File
import java.io.IOException
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface LedgerMessage {
    data object Saved : LedgerMessage
    data class SavedSeveral(val count: Int) : LedgerMessage
    data class Deleted(val entry: Entry) : LedgerMessage
    data object ImageFailed : LedgerMessage
    data class Budget(val level: BudgetLevel, val spent: Money, val budget: Money) : LedgerMessage
    data object DemoFilled : LedgerMessage
    data class Exported(val count: Int) : LedgerMessage
    data object ExportFailed : LedgerMessage
}

data class PendingShot(
    val image: String,
    val takenAt: Long?,
    val draft: Entry? = null,
    val candidates: List<Money> = emptyList(),
    val items: List<Entry> = emptyList(),
    val selected: Set<Int>? = null,
)

enum class RateStatus { IDLE, UPDATING, FAILED }

data class ImportQueue(val shots: List<PendingShot> = emptyList(), val done: Int = 0) {
    val current: PendingShot? get() = shots.firstOrNull()
    val position: Int get() = done + 1
    val total: Int get() = done + shots.size
}

class LedgerViewModel(
    private val container: AppContainer,
    private val savedState: SavedStateHandle,
) : ViewModel() {
    private val repository = container.repository
    private val zone = ZoneId.systemDefault()

    val entries: StateFlow<List<Entry>?> = repository.observeEntries()
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val rates: StateFlow<RateTable> = repository.observeRates()
        .map { RateTable(it) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, RateTable.EMPTY)

    private val _homeCurrency = MutableStateFlow(container.settings.homeCurrency)
    val homeCurrency: StateFlow<Currency> = _homeCurrency.asStateFlow()

    private val _rateStatus = MutableStateFlow(RateStatus.IDLE)
    val rateStatus: StateFlow<RateStatus> = _rateStatus.asStateFlow()
    private var updatingRates: Job? = null

    private val _reviewReminder = MutableStateFlow(container.settings.reviewReminder)
    val reviewReminder: StateFlow<Boolean> = _reviewReminder.asStateFlow()

    private val _recordLocation = MutableStateFlow(container.settings.recordLocation)
    val recordLocation: StateFlow<Boolean> = _recordLocation.asStateFlow()

    private val _budget = MutableStateFlow(container.settings.budget)
    val budget: StateFlow<Money?> = _budget.asStateFlow()

    private val _openReview = MutableStateFlow<YearMonth?>(null)
    val openReview: StateFlow<YearMonth?> = _openReview.asStateFlow()

    val debuggable: Boolean get() = container.debuggable

    private val _messages = MutableSharedFlow<LedgerMessage>(extraBufferCapacity = 8)
    val messages: SharedFlow<LedgerMessage> = _messages.asSharedFlow()

    private val _imports = MutableStateFlow(restoreImports())
    val imports: StateFlow<ImportQueue> = _imports.asStateFlow()
    private var reading: Job? = null

    init {
        readPending()
        viewModelScope.launch {
            val saved = entries.filterNotNull().first()
            container.screenshots.removeUnused(saved.mapNotNull { it.imagePath }.toSet() + _imports.value.shots.map { it.image })
        }
    }

    fun save(entry: Entry) {
        viewModelScope.launch {
            val before = entries.value.orEmpty()
            val saved = if (entry.id == 0L) withLocation(listOf(entry)).single() else entry
            if (saved.id == 0L) repository.add(saved) else repository.update(saved)
            _messages.emit(budgetCrossed(before, listOf(saved)) ?: LedgerMessage.Saved)
            refreshRates()
        }
    }

    private suspend fun withLocation(list: List<Entry>): List<Entry> {
        if (!container.settings.recordLocation) return list
        val now = System.currentTimeMillis()
        val needs = list.filter { it.location == null && LocationPolicy.shouldAttach(it.time, now) }
        if (needs.isEmpty()) return list
        val place = container.locationProvider.current() ?: return list
        return list.map { if (it in needs) it.copy(location = place) else it }
    }

    private fun budgetCrossed(before: List<Entry>, changed: List<Entry>): LedgerMessage.Budget? {
        val budget = budgetInHome() ?: return null
        val month = YearMonth.now(zone)
        val home = homeCurrency.value
        val table = rates.value
        val after = before.filterNot { old -> changed.any { it.id != 0L && it.id == old.id } } + changed
        val spentBefore = MonthlyStats.summarize(before, month, home, table, zone).totalMinor
        val spentAfter = MonthlyStats.summarize(after, month, home, table, zone).totalMinor
        val level = BudgetCheck.crossed(spentBefore, spentAfter, budget.minor) ?: return null
        return LedgerMessage.Budget(level, Money(spentAfter, home), budget)
    }

    fun budgetInHome(): Money? {
        val budget = _budget.value ?: return null
        return CurrencyConverter.convert(budget, homeCurrency.value, rates.value.latest)
    }

    fun setBudget(budget: Money?) {
        container.settings.budget = budget
        _budget.value = budget
    }

    fun setRecordLocation(enabled: Boolean) {
        container.settings.recordLocation = enabled
        _recordLocation.value = enabled
    }

    val shouldAskLocation: Boolean
        get() = container.settings.recordLocation && !container.settings.locationAsked && !container.locationProvider.hasPermission()

    fun locationAsked() {
        container.settings.locationAsked = true
    }

    fun setHomeCurrency(currency: Currency) {
        container.settings.homeCurrency = currency
        _homeCurrency.value = currency
    }

    fun setReviewReminder(enabled: Boolean) {
        container.settings.reviewReminder = enabled
        _reviewReminder.value = enabled
        if (enabled) container.reviewReminder.schedule() else container.reviewReminder.cancel()
    }

    fun sendTestReminder(month: YearMonth) = container.reviewReminder.sendNow(month)

    fun fillDemoData() {
        viewModelScope.launch {
            repository.replaceAll(DemoData.entries(ZonedDateTime.now(zone)))
            _messages.emit(LedgerMessage.DemoFilled)
            refreshRates()
        }
    }

    fun openReview(month: YearMonth) {
        _openReview.value = month
    }

    fun reviewOpened() {
        _openReview.value = null
    }

    fun exportCsv(uri: Uri, labels: CsvLabels) {
        viewModelScope.launch {
            val list = repository.observeEntries().first()
            val table = RateTable(repository.observeRates().first())
            val text = CsvExport.csv(list, homeCurrency.value, table, zone, labels)
            val written = try {
                container.documentWriter.write(uri, text)
                true
            } catch (e: IOException) {
                false
            } catch (e: SecurityException) {
                false
            }
            _messages.emit(if (written) LedgerMessage.Exported(list.size) else LedgerMessage.ExportFailed)
        }
    }

    suspend fun shareImage(bitmap: Bitmap, name: String, chooserTitle: String): Intent =
        container.imageSharer.shareIntent(bitmap, name, chooserTitle)

    fun refreshRates(force: Boolean = false) {
        if (updatingRates?.isActive == true) return
        updatingRates = viewModelScope.launch {
            val settings = container.settings
            val now = System.currentTimeMillis()
            val checkNewer = force || now - settings.ratesCheckedAt >= RATE_CHECK_INTERVAL_MS
            _rateStatus.value = RateStatus.UPDATING
            _rateStatus.value = try {
                container.rateUpdater.update(repository.observeEntries().first(), LocalDate.now(zone), zone, checkNewer)
                if (checkNewer) settings.ratesCheckedAt = now
                RateStatus.IDLE
            } catch (e: IOException) {
                RateStatus.FAILED
            }
        }
    }

    fun delete(entry: Entry) {
        viewModelScope.launch {
            repository.delete(entry.id)
            _messages.emit(LedgerMessage.Deleted(entry))
        }
    }

    fun restore(entry: Entry) {
        viewModelScope.launch { repository.restore(entry) }
    }

    fun imageFile(name: String): File = container.screenshots.file(name)

    fun importImages(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            var failed = false
            for (uri in uris) {
                val saved = container.screenshots.save(uri)
                if (saved == null) {
                    failed = true
                    continue
                }
                updateImports { it.copy(shots = it.shots + PendingShot(saved.name, saved.takenAt)) }
                readPending()
            }
            if (failed) _messages.emit(LedgerMessage.ImageFailed)
        }
    }

    fun confirmImport(entry: Entry) {
        if (_imports.value.current == null) return
        popImport()
        save(entry)
    }

    fun selectImportItems(selected: Set<Int>) = updateCurrent { it.copy(selected = selected) }

    fun editImportItem(index: Int, entry: Entry) = updateCurrent { shot ->
        shot.copy(items = shot.items.mapIndexed { i, item -> if (i == index) entry else item })
    }

    fun confirmImportItems(items: List<Entry>) {
        if (_imports.value.current == null || items.isEmpty()) return
        popImport()
        viewModelScope.launch {
            val before = entries.value.orEmpty()
            val saved = withLocation(items)
            repository.addAll(saved)
            _messages.emit(budgetCrossed(before, saved) ?: LedgerMessage.SavedSeveral(items.size))
            refreshRates()
        }
    }

    fun skipImport() {
        val shot = _imports.value.current ?: return
        popImport()
        viewModelScope.launch { container.screenshots.delete(shot.image) }
    }

    private fun readPending() {
        if (reading?.isActive == true) return
        reading = viewModelScope.launch {
            while (true) {
                val shot = _imports.value.shots.firstOrNull { it.draft == null } ?: break
                val takenAt = shot.takenAt ?: System.currentTimeMillis()
                val read = recognized(shot, container.screenshotReader.read(shot.image, homeCurrency.value, takenAt, zone), takenAt)
                updateImports { queue -> queue.copy(shots = queue.shots.map { if (it.image == shot.image) read else it }) }
            }
        }
    }

    private fun recognized(shot: PendingShot, parsed: ParsedReceipt, takenAt: Long): PendingShot {
        fun entry(amount: Money?, category: Category?, merchant: String?, time: Long?) = Entry(
            amount = amount ?: Money(0, homeCurrency.value),
            category = category ?: Category.OTHER,
            merchant = merchant.orEmpty(),
            time = time ?: takenAt,
            source = Source.SCREENSHOT,
            imagePath = shot.image,
        )
        return shot.copy(
            draft = entry(parsed.amount, parsed.category, parsed.merchant, parsed.time),
            candidates = parsed.amountCandidates,
            items = parsed.items.map { entry(it.amount, it.category, it.merchant, it.time) },
        )
    }

    private fun updateCurrent(change: (PendingShot) -> PendingShot) = updateImports { queue ->
        val shot = queue.current ?: return@updateImports queue
        queue.copy(shots = listOf(change(shot)) + queue.shots.drop(1))
    }

    private fun popImport() = updateImports { queue ->
        val rest = queue.shots.drop(1)
        if (rest.isEmpty()) ImportQueue() else queue.copy(shots = rest, done = queue.done + 1)
    }

    private fun updateImports(change: (ImportQueue) -> ImportQueue) {
        val queue = change(_imports.value)
        _imports.value = queue
        savedState[KEY_IMAGES] = ArrayList(queue.shots.map { it.image })
        savedState[KEY_TIMES] = queue.shots.map { it.takenAt ?: NO_TIME }.toLongArray()
        savedState[KEY_DONE] = queue.done
    }

    private fun restoreImports(): ImportQueue {
        val images = savedState.get<ArrayList<String>>(KEY_IMAGES) ?: return ImportQueue()
        val times = savedState.get<LongArray>(KEY_TIMES) ?: LongArray(0)
        return ImportQueue(
            shots = images.mapIndexed { i, image -> PendingShot(image, times.getOrNull(i)?.takeIf { it != NO_TIME }) },
            done = savedState.get<Int>(KEY_DONE) ?: 0,
        )
    }

    companion object {
        private const val KEY_IMAGES = "import_images"
        private const val KEY_TIMES = "import_times"
        private const val KEY_DONE = "import_done"
        private const val NO_TIME = -1L

        private const val RATE_CHECK_INTERVAL_MS = 6 * 60 * 60 * 1000L

        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as LedgerApplication
                LedgerViewModel(app.container, createSavedStateHandle())
            }
        }
    }
}
