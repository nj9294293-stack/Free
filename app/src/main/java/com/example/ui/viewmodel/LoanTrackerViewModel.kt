package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.backup.LoanBackupManager
import com.example.data.local.AppDatabase
import com.example.data.local.InstallmentEntity
import com.example.data.local.LoanEntity
import com.example.data.local.ProfileEntity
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
 * Snapshot of the Loan & EMI Tracker dashboard and forecast state,
 * scoped strictly to [selectedProfileId] (or combined across all profiles when null).
 */
data class LoanTrackerUiState(
    val isLoading: Boolean = true,
    val profiles: List<ProfileEntity> = AppDatabase.DEFAULT_PROFILES,
    /** Selected profile ID, or `null` when "All" profiles are combined. */
    val selectedProfileId: Long? = LoanEntity.DEFAULT_PROFILE_1_ID,
    val selectedFilter: LoanFilter = LoanFilter.ALL,
    val todayYearMonth: String = CalendarDateHelper.currentYearMonth(),
    val selectedYearMonth: String = CalendarDateHelper.currentYearMonth(),
    /** All loans across every profile (used for backup count & details lookup). */
    val allLoansEveryProfile: List<LoanUiItem> = emptyList(),
    /** Loans scoped strictly to the active profile (or all when "All" is selected). */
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

    val isAllProfilesSelected: Boolean
        get() = selectedProfileId == null

    val defaultNewLoanProfileId: Long
        get() = selectedProfileId
            ?: profiles.firstOrNull()?.id
            ?: LoanEntity.DEFAULT_PROFILE_1_ID
}

/**
 * Validated input payload submitted by the Add / Edit Loan form,
 * supporting both Fixed EMI and Custom / Variable EMI schedules
 * plus profile assignment.
 */
data class LoanFormInput(
    val existingLoan: LoanEntity? = null,
    val profileId: Long = LoanEntity.DEFAULT_PROFILE_1_ID,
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
    data object ProfilesRenamed : LoanUiEvent
    data object LoanSaved : LoanUiEvent
    data object LoanUpdated : LoanUiEvent
    data object LoanDeleted : LoanUiEvent
    data class ExportSuccess(val count: Int) : LoanUiEvent
    data class ImportSuccess(val count: Int) : LoanUiEvent
    data class ErrorMessage(val reason: String) : LoanUiEvent
}

private data class MonthWindowState(
    val todayYearMonth: String,
    val selectedYearMonth: String
)

/**
 * ViewModel managing Profiles, relational Room flows (`LoanWithInstallments`),
 * interactive month-by-month switching, upcoming EMI forecasts,
 * individual installment editing, and offline JSON/CSV backup operations.
 */
class LoanTrackerViewModel(
    private val repository: LoanRepository,
    initialYearMonth: String = CalendarDateHelper.currentYearMonth()
) : ViewModel() {

    private val _selectedProfileId = MutableStateFlow<Long?>(LoanEntity.DEFAULT_PROFILE_1_ID)
    private val _selectedFilter = MutableStateFlow(LoanFilter.ALL)
    private val _monthState = MutableStateFlow(
        MonthWindowState(
            todayYearMonth = initialYearMonth,
            selectedYearMonth = initialYearMonth
        )
    )

    private val _events = MutableSharedFlow<LoanUiEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<LoanUiEvent> = _events.asSharedFlow()

    init {
        viewModelScope.launch {
            repository.ensureDefaultProfiles()
        }
    }

    val uiState: StateFlow<LoanTrackerUiState> = combine(
        repository.allProfiles,
        repository.allLoansWithInstallments,
        _selectedProfileId,
        _selectedFilter,
        _monthState
    ) { dbProfiles, records, selectedProfileId, filter, monthState ->
        val profiles = if (dbProfiles.isNotEmpty()) dbProfiles else AppDatabase.DEFAULT_PROFILES
        val profileNameMap = profiles.associate { it.id to it.name }

        val allItemsEveryProfile = records.map { record ->
            val pName = profileNameMap[record.loan.profileId] ?: "Profile ${record.loan.profileId}"
            LoanCalculator.toUiItem(record, monthState.selectedYearMonth, profileName = pName)
        }

        val scopedItems = if (selectedProfileId == null) {
            allItemsEveryProfile
        } else {
            allItemsEveryProfile.filter { it.entity.profileId == selectedProfileId }
        }

        val summary = LoanCalculator.buildSummary(scopedItems, monthState.selectedYearMonth)
        val filtered = LoanCalculator.filterAndSort(scopedItems, filter)
        val monthEntries = LoanCalculator.installmentsForMonth(scopedItems, monthState.selectedYearMonth)
        val forecast = LoanCalculator.buildMonthlyForecast(scopedItems)

        LoanTrackerUiState(
            isLoading = false,
            profiles = profiles,
            selectedProfileId = selectedProfileId,
            selectedFilter = filter,
            todayYearMonth = monthState.todayYearMonth,
            selectedYearMonth = monthState.selectedYearMonth,
            allLoansEveryProfile = allItemsEveryProfile,
            allLoans = scopedItems,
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

    fun selectProfile(profileId: Long?) {
        _selectedProfileId.value = profileId
    }

    fun renameProfiles(profile1Name: String, profile2Name: String) {
        viewModelScope.launch {
            repository.renameProfile(LoanEntity.DEFAULT_PROFILE_1_ID, profile1Name)
            repository.renameProfile(LoanEntity.DEFAULT_PROFILE_2_ID, profile2Name)
            _events.emit(LoanUiEvent.ProfilesRenamed)
        }
    }

    /**
     * Refreshes the real calendar month (called when the app resumes).
     */
    fun refreshCurrentMonth() {
        val latest = CalendarDateHelper.currentYearMonth()
        val current = _monthState.value
        if (current.todayYearMonth != latest) {
            _monthState.value = MonthWindowState(
                todayYearMonth = latest,
                selectedYearMonth = if (current.selectedYearMonth == current.todayYearMonth) {
                    latest
                } else {
                    current.selectedYearMonth
                }
            )
        }
    }

    fun selectPreviousMonth() {
        val current = _monthState.value
        _monthState.value = current.copy(
            selectedYearMonth = CalendarDateHelper.shiftYearMonth(current.selectedYearMonth, -1)
        )
    }

    fun selectNextMonth() {
        val current = _monthState.value
        _monthState.value = current.copy(
            selectedYearMonth = CalendarDateHelper.shiftYearMonth(current.selectedYearMonth, +1)
        )
    }

    fun jumpToCurrentMonth() {
        val current = _monthState.value
        _monthState.value = current.copy(selectedYearMonth = current.todayYearMonth)
    }

    fun selectMonth(yearMonth: String) {
        val current = _monthState.value
        _monthState.value = current.copy(selectedYearMonth = yearMonth)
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
                        isCustomSchedule = input.isCustomSchedule,
                        profileId = input.profileId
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
                        isCustomSchedule = input.isCustomSchedule,
                        profileId = input.profileId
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

    fun toggleInstallmentPaid(loanName: String, installment: InstallmentEntity) {
        if (installment.isPaid) {
            undoInstallmentPaid(loanName, installment)
        } else {
            markInstallmentPaid(loanName, installment)
        }
    }

    fun updateSingleInstallment(updatedInstallment: InstallmentEntity) {
        viewModelScope.launch {
            repository.updateSingleInstallment(updatedInstallment)
            _events.emit(LoanUiEvent.InstallmentUpdated(updatedInstallment.installmentNumber))
        }
    }

    suspend fun generateJsonBackup(): Pair<String, Int> = withContext(Dispatchers.IO) {
        val snapshot = repository.getAllLoansSnapshot()
        val profiles = repository.getAllProfilesSnapshot()
        LoanBackupManager.exportToJson(snapshot, profiles) to snapshot.size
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
                LoanBackupManager.parseBackupWithProfiles(rawContent)
            }
            parsedResult.fold(
                onSuccess = { parsedData ->
                    if (replaceExisting) {
                        repository.replaceAllLoans(parsedData.loans, parsedData.profiles)
                    } else {
                        repository.importLoansMerge(parsedData.loans, parsedData.profiles)
                    }
                    _events.emit(LoanUiEvent.ImportSuccess(parsedData.loans.size))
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
