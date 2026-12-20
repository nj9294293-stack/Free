package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.backup.LoanBackupManager
import com.example.data.local.InstallmentEntity
import com.example.data.local.LoanEntity
import com.example.data.repository.LoanRepository
import com.example.domain.CalendarDateHelper
import com.example.domain.LoanCalculator
import com.example.domain.LoanFilter
import com.example.domain.LoanUiItem
import com.example.domain.MonthlyForecastGroup
import com.example.domain.MonthlySummary
import com.example.domain.ScheduledInstallmentEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Snapshot of the Loan & EMI Tracker dashboard and forecast state.
 */
data class LoanTrackerUiState(
    val isLoading: Boolean = true,
    val selectedFilter: LoanFilter = LoanFilter.ALL,
    val todayYearMonth: String = CalendarDateHelper.currentYearMonth(),
    val selectedYearMonth: String = CalendarDateHelper.currentYearMonth(),
    val allLoans: List<LoanUiItem> = emptyList(),
    val visibleLoans: List<LoanUiItem> = emptyList(),
    val selectedMonthEntries: List<ScheduledInstallmentEntry> = emptyList(),
    val monthlyForecast: List<MonthlyForecastGroup> = emptyList(),
    val summary: MonthlySummary = LoanCalculator.buildSummary(
        items = emptyList(),
        currentYearMonth = CalendarDateHelper.currentYearMonth()
    )
) {
    val isViewingCurrentMonth: Boolean
        get() = selectedYearMonth == todayYearMonth
}

/**
 * Validated input payload submitted by the Add / Edit Loan form,
 * supporting both Fixed EMI and Custom / Variable EMI schedules.
 */
data class LoanFormInput(
    val existingLoan: LoanEntity? = null,
    val name: String,
    val isCustomSchedule: Boolean,
    val emiAmount: Double,
    val dueDay: Int,
    val totalInstallments: Int,
    val paidInstallments: Int,
    val startDate: String,
    val notes: String,
    val installments: List<InstallmentEntity>
)

/**
 * One-shot UI feedback events rendered via Snackbar.
 */
sealed interface LoanUiEvent {
    data class MarkedPaid(
        val loanName: String,
        val installment: InstallmentEntity,
        val dueLabel: String
    ) : LoanUiEvent

    data class MarkedPending(
        val loanName: String,
        val installmentNumber: Int
    ) : LoanUiEvent

    data class InstallmentUpdated(val installmentNumber: Int) : LoanUiEvent
    data object LoanSaved : LoanUiEvent
    data object LoanUpdated : LoanUiEvent
    data object LoanDeleted : LoanUiEvent
    data class ExportSuccess(val count: Int) : LoanUiEvent
    data class ImportSuccess(val count: Int) : LoanUiEvent
    data class ErrorMessage(val reason: String) : LoanUiEvent
}

/**
 * ViewModel managing relational Room flows (`LoanWithInstallments`),
 * interactive month-by-month switching, upcoming EMI forecasts,
 * individual installment editing, and offline JSON/CSV backup operations.
 */
class LoanTrackerViewModel(
    private val repository: LoanRepository,
    initialYearMonth: String = CalendarDateHelper.currentYearMonth()
) : ViewModel() {

    private val _selectedFilter = MutableStateFlow(LoanFilter.ALL)
    private val _todayYearMonth = MutableStateFlow(initialYearMonth)
    private val _selectedYearMonth = MutableStateFlow(initialYearMonth)

    private val _events = MutableSharedFlow<LoanUiEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<LoanUiEvent> = _events.asSharedFlow()

    val uiState: StateFlow<LoanTrackerUiState> = combine(
        repository.allLoansWithInstallments,
        _selectedFilter,
        _todayYearMonth,
        _selectedYearMonth
    ) { records, filter, todayYm, selectedYm ->
        val uiItems = records.map { LoanCalculator.toUiItem(it, selectedYm) }
        val summary = LoanCalculator.buildSummary(uiItems, selectedYm)
        val filtered = LoanCalculator.filterAndSort(uiItems, filter)
        val monthEntries = LoanCalculator.installmentsForMonth(uiItems, selectedYm)
        val forecast = LoanCalculator.buildMonthlyForecast(uiItems)

        LoanTrackerUiState(
            isLoading = false,
            selectedFilter = filter,
            todayYearMonth = todayYm,
            selectedYearMonth = selectedYm,
            allLoans = uiItems,
            visibleLoans = filtered,
            selectedMonthEntries = monthEntries,
            monthlyForecast = forecast,
            summary = summary
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = LoanTrackerUiState(
            isLoading = true,
            todayYearMonth = initialYearMonth,
            selectedYearMonth = initialYearMonth,
            summary = LoanCalculator.buildSummary(emptyList(), initialYearMonth)
        )
    )

    /**
     * Refreshes the real calendar month (called when the app resumes).
     * Advances the selected month automatically only if the user was viewing
     * the previous "current" month.
     */
    fun refreshCurrentMonth() {
        val latest = CalendarDateHelper.currentYearMonth()
        val previousToday = _todayYearMonth.value
        if (previousToday != latest) {
            _todayYearMonth.value = latest
            if (_selectedYearMonth.value == previousToday) {
                _selectedYearMonth.value = latest
            }
        }
    }

    fun selectPreviousMonth() {
        _selectedYearMonth.value = CalendarDateHelper.shiftYearMonth(_selectedYearMonth.value, -1)
    }

    fun selectNextMonth() {
        _selectedYearMonth.value = CalendarDateHelper.shiftYearMonth(_selectedYearMonth.value, +1)
    }

    fun jumpToCurrentMonth() {
        _selectedYearMonth.value = _todayYearMonth.value
    }

    fun selectMonth(yearMonth: String) {
        _selectedYearMonth.value = yearMonth
    }

    fun selectFilter(filter: LoanFilter) {
        _selectedFilter.value = filter
    }

    fun saveLoan(input: LoanFormInput) {
        viewModelScope.launch {
            val existing = input.existingLoan
            if (existing == null) {
                repository.addLoanWithInstallments(
                    loan = LoanEntity(
                        name = input.name,
                        emiAmount = input.emiAmount,
                        dueDay = input.dueDay,
                        totalInstallments = input.totalInstallments,
                        paidInstallments = input.paidInstallments,
                        startDate = input.startDate,
                        notes = input.notes,
                        isCustomSchedule = input.isCustomSchedule
                    ),
                    installments = input.installments
                )
                _events.emit(LoanUiEvent.LoanSaved)
            } else {
                repository.updateLoanWithInstallments(
                    loan = existing.copy(
                        name = input.name,
                        emiAmount = input.emiAmount,
                        dueDay = input.dueDay,
                        totalInstallments = input.totalInstallments,
                        paidInstallments = input.paidInstallments,
                        startDate = input.startDate,
                        notes = input.notes,
                        isCustomSchedule = input.isCustomSchedule
                    ),
                    installments = input.installments
                )
                _events.emit(LoanUiEvent.LoanUpdated)
            }
        }
    }

    fun deleteLoan(loan: LoanEntity) {
        viewModelScope.launch {
            repository.deleteLoan(loan)
            _events.emit(LoanUiEvent.LoanDeleted)
        }
    }

    /**
     * Marks a specific installment Paid and immediately deducts its exact amount
     * from its calendar month's pending total.
     */
    fun markInstallmentPaid(loanName: String, installment: InstallmentEntity) {
        viewModelScope.launch {
            val updated = repository.setInstallmentPaid(installment, isPaid = true)
            _events.emit(
                LoanUiEvent.MarkedPaid(
                    loanName = loanName,
                    installment = updated,
                    dueLabel = CalendarDateHelper.formatDisplayDate(updated.dueDate)
                )
            )
        }
    }

    /**
     * Reverts a specific paid installment back to Pending.
     */
    fun undoInstallmentPaid(loanName: String, installment: InstallmentEntity) {
        viewModelScope.launch {
            repository.setInstallmentPaid(installment, isPaid = false)
            _events.emit(
                LoanUiEvent.MarkedPending(
                    loanName = loanName,
                    installmentNumber = installment.installmentNumber
                )
            )
        }
    }

    /**
     * Toggles a single installment's Paid / Pending state.
     */
    fun toggleInstallmentPaid(loanName: String, installment: InstallmentEntity) {
        if (installment.isPaid) {
            undoInstallmentPaid(loanName, installment)
        } else {
            markInstallmentPaid(loanName, installment)
        }
    }

    /**
     * Saves edits to an individual installment's amount, due date, or paid status.
     */
    fun updateSingleInstallment(updatedInstallment: InstallmentEntity) {
        viewModelScope.launch {
            repository.updateSingleInstallment(updatedInstallment)
            _events.emit(LoanUiEvent.InstallmentUpdated(updatedInstallment.installmentNumber))
        }
    }

    suspend fun generateJsonBackup(): Pair<String, Int> = withContext(Dispatchers.IO) {
        val snapshot = repository.getAllLoansSnapshot()
        LoanBackupManager.exportToJson(snapshot) to snapshot.size
    }

    suspend fun generateCsvBackup(): Pair<String, Int> = withContext(Dispatchers.IO) {
        val snapshot = repository.getAllLoansSnapshot()
        LoanBackupManager.exportToCsv(snapshot) to snapshot.size
    }

    fun notifyExportSuccess(count: Int) {
        viewModelScope.launch {
            _events.emit(LoanUiEvent.ExportSuccess(count))
        }
    }

    fun notifyError(reason: String) {
        viewModelScope.launch {
            _events.emit(LoanUiEvent.ErrorMessage(reason))
        }
    }

    fun importBackupContent(rawContent: String, replaceExisting: Boolean) {
        viewModelScope.launch {
            val parsedResult = withContext(Dispatchers.Default) {
                LoanBackupManager.parseBackup(rawContent)
            }
            parsedResult.fold(
                onSuccess = { importedEntries ->
                    if (replaceExisting) {
                        repository.replaceAllLoans(importedEntries)
                    } else {
                        repository.importLoansMerge(importedEntries)
                    }
                    _events.emit(LoanUiEvent.ImportSuccess(importedEntries.size))
                },
                onFailure = { error ->
                    _events.emit(
                        LoanUiEvent.ErrorMessage(
                            error.message ?: "Could not parse backup file."
                        )
                    )
                }
            )
        }
    }
}

class LoanTrackerViewModelFactory(
    private val repository: LoanRepository
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(LoanTrackerViewModel::class.java)) {
            return LoanTrackerViewModel(repository) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
