package com.example.data.repository

import com.example.data.local.AppDatabase
import com.example.data.local.InstallmentEntity
import com.example.data.local.LoanDao
import com.example.data.local.LoanEntity
import com.example.data.local.LoanWithInstallments
import com.example.data.local.ProfileEntity
import com.example.domain.CalendarDateHelper
import com.example.domain.LoanCalculator
import kotlinx.coroutines.flow.Flow

/**
 * Repository encapsulating all Room persistence operations for Profiles,
 * Fixed / Custom EMI loans, and individual installment schedules.
 */
class LoanRepository(
    private val loanDao: LoanDao
) {
    val allProfiles: Flow<List<ProfileEntity>> = loanDao.getAllProfiles()

    val allLoansWithInstallments: Flow<List<LoanWithInstallments>> =
        loanDao.getAllLoansWithInstallments()

    fun observeLoanWithInstallments(loanId: Long): Flow<LoanWithInstallments?> =
        loanDao.observeLoanWithInstallments(loanId)

    suspend fun getAllProfilesSnapshot(): List<ProfileEntity> =
        loanDao.getAllProfilesOnce()

    suspend fun getAllLoansSnapshot(): List<LoanWithInstallments> =
        loanDao.getAllLoansWithInstallmentsOnce()

    suspend fun ensureDefaultProfiles() {
        loanDao.insertProfilesIgnore(AppDatabase.DEFAULT_PROFILES)
    }

    suspend fun renameProfile(profileId: Long, newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isNotEmpty()) {
            ensureDefaultProfiles()
            loanDao.updateProfileName(profileId, trimmed)
        }
    }

    /**
     * Inserts a new loan together with its full list of monthly installments.
     */
    suspend fun addLoanWithInstallments(
        loan: LoanEntity,
        installments: List<InstallmentEntity>
    ): Long {
        ensureDefaultProfiles()
        val now = System.currentTimeMillis()
        val safeProfileId = resolveValidProfileId(loan.profileId)
        val normalizedInstallments = normalizeInstallments(loan, installments)
        val syncedLoan = syncParentFromInstallments(
            loan = loan.copy(
                id = 0L,
                profileId = safeProfileId,
                createdAt = now,
                updatedAt = now
            ),
            installments = normalizedInstallments
        )
        return loanDao.insertLoanWithInstallments(syncedLoan, normalizedInstallments)
    }

    /**
     * Updates an existing loan (including moving it to another profile) and
     * replaces its installment schedule atomically.
     */
    suspend fun updateLoanWithInstallments(
        loan: LoanEntity,
        installments: List<InstallmentEntity>
    ) {
        ensureDefaultProfiles()
        val safeProfileId = resolveValidProfileId(loan.profileId)
        val normalizedInstallments = normalizeInstallments(loan, installments)
        val syncedLoan = syncParentFromInstallments(
            loan = loan.copy(
                profileId = safeProfileId,
                updatedAt = System.currentTimeMillis()
            ),
            installments = normalizedInstallments
        )
        loanDao.updateLoanWithInstallments(syncedLoan, normalizedInstallments)
    }

    suspend fun deleteLoan(loan: LoanEntity) {
        loanDao.deleteLoan(loan)
    }

    /**
     * Marks a specific installment Paid or Pending and syncs the parent loan's
     * aggregate counters atomically.
     */
    suspend fun setInstallmentPaid(
        installment: InstallmentEntity,
        isPaid: Boolean,
        paidDateIso: String? = if (isPaid) CalendarDateHelper.todayIso() else null
    ): InstallmentEntity {
        val updatedInstallment = installment.copy(
            isPaid = isPaid,
            paidDate = if (isPaid) (paidDateIso ?: CalendarDateHelper.todayIso()) else null
        )
        loanDao.updateInstallment(updatedInstallment)
        refreshParentSummaryFields(installment.loanId)
        return updatedInstallment
    }

    /**
     * Updates an individual installment's amount, due date, or paid status
     * from the Loan Details / Schedule screen.
     */
    suspend fun updateSingleInstallment(updatedInstallment: InstallmentEntity) {
        val sanitized = updatedInstallment.copy(
            amount = updatedInstallment.amount.coerceAtLeast(0.01),
            paidDate = if (updatedInstallment.isPaid) {
                updatedInstallment.paidDate ?: CalendarDateHelper.todayIso()
            } else {
                null
            }
        )
        loanDao.updateInstallment(sanitized)
        refreshParentSummaryFields(sanitized.loanId)
    }

    /**
     * Imports backup loans by appending them with their installment schedules.
     */
    suspend fun importLoansMerge(
        entries: List<Pair<LoanEntity, List<InstallmentEntity>>>,
        importedProfiles: List<ProfileEntity> = emptyList()
    ) {
        ensureDefaultProfiles()
        if (importedProfiles.isNotEmpty()) {
            importedProfiles.forEach { profile ->
                if (profile.name.isNotBlank()) {
                    loanDao.updateProfileName(profile.id, profile.name.trim())
                }
            }
        }
        if (entries.isEmpty()) return
        val now = System.currentTimeMillis()
        entries.forEachIndexed { index, (loan, rawInstallments) ->
            val safeProfileId = resolveValidProfileId(loan.profileId)
            val normalized = normalizeInstallments(loan, rawInstallments)
            val syncedLoan = syncParentFromInstallments(
                loan = loan.copy(
                    id = 0L,
                    profileId = safeProfileId,
                    createdAt = now + index,
                    updatedAt = now + index
                ),
                installments = normalized
            )
            loanDao.insertLoanWithInstallments(syncedLoan, normalized)
        }
    }

    /**
     * Replaces all existing loans and installments atomically with imported data.
     */
    suspend fun replaceAllLoans(
        entries: List<Pair<LoanEntity, List<InstallmentEntity>>>,
        importedProfiles: List<ProfileEntity> = emptyList()
    ) {
        ensureDefaultProfiles()
        if (importedProfiles.isNotEmpty()) {
            importedProfiles.forEach { profile ->
                if (profile.name.isNotBlank()) {
                    loanDao.updateProfileName(profile.id, profile.name.trim())
                }
            }
        }
        val now = System.currentTimeMillis()
        val prepared = entries.mapIndexed { index, (loan, rawInstallments) ->
            val safeProfileId = resolveValidProfileId(loan.profileId)
            val normalized = normalizeInstallments(loan, rawInstallments)
            val syncedLoan = syncParentFromInstallments(
                loan = loan.copy(
                    id = 0L,
                    profileId = safeProfileId,
                    createdAt = now + index,
                    updatedAt = now + index
                ),
                installments = normalized
            )
            syncedLoan to normalized
        }
        loanDao.replaceAllLoansWithInstallments(prepared)
    }

    private suspend fun resolveValidProfileId(requestedId: Long): Long {
        val available = loanDao.getAllProfilesOnce().map { it.id }.toSet()
        return if (requestedId in available) requestedId else LoanEntity.DEFAULT_PROFILE_1_ID
    }

    private suspend fun refreshParentSummaryFields(loanId: Long) {
        val existing = loanDao.getLoanWithInstallmentsById(loanId) ?: return
        val synced = syncParentFromInstallments(
            loan = existing.loan.copy(updatedAt = System.currentTimeMillis()),
            installments = existing.sortedInstallments
        )
        loanDao.updateLoan(synced)
    }

    private fun normalizeInstallments(
        loan: LoanEntity,
        installments: List<InstallmentEntity>
    ): List<InstallmentEntity> {
        val base = if (installments.isNotEmpty()) {
            installments
        } else {
            LoanCalculator.generateFixedInstallments(
                loanId = loan.id,
                startDateIso = loan.startDate,
                preferredDay = loan.dueDay,
                totalInstallments = loan.totalInstallments,
                fixedAmount = loan.emiAmount,
                alreadyPaidCount = loan.paidInstallments
            )
        }
        return base.mapIndexed { idx, inst ->
            inst.copy(
                installmentNumber = idx + 1,
                amount = inst.amount.coerceAtLeast(0.01),
                paidDate = if (inst.isPaid) (inst.paidDate ?: CalendarDateHelper.todayIso()) else null
            )
        }
    }

    private fun syncParentFromInstallments(
        loan: LoanEntity,
        installments: List<InstallmentEntity>
    ): LoanEntity {
        val total = installments.size.coerceAtLeast(1)
        val paidCount = installments.count { it.isPaid }
        val firstDue = installments.firstOrNull()?.dueDate
        val representativeAmount = installments.firstOrNull { !it.isPaid }?.amount
            ?: installments.firstOrNull()?.amount
            ?: loan.emiAmount
        val derivedDueDay = firstDue?.let { CalendarDateHelper.dayOfIsoDate(it) }
            ?: loan.dueDay.coerceIn(1, 31)
        val latestPaidMonth = installments
            .filter { it.isPaid }
            .maxByOrNull { it.dueDate }
            ?.let { CalendarDateHelper.yearMonthOf(it.dueDate) }
            ?.takeIf { it.isNotBlank() }

        val hasVariableAmounts = installments.map { it.amount }.distinct().size > 1

        return loan.copy(
            name = loan.name.trim(),
            emiAmount = representativeAmount,
            dueDay = derivedDueDay,
            totalInstallments = total,
            paidInstallments = paidCount,
            startDate = loan.startDate.trim().ifBlank { firstDue.orEmpty() },
            notes = loan.notes.trim(),
            lastPaidYearMonth = latestPaidMonth,
            isCustomSchedule = loan.isCustomSchedule || hasVariableAmounts
        )
    }
}
