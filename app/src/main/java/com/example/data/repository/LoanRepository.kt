package com.example.data.repository

import com.example.data.local.LoanDao
import com.example.data.local.LoanEntity
import kotlinx.coroutines.flow.Flow

/**
 * Repository encapsulating all Room persistence operations and monthly payment
 * transitions for loans.
 */
class LoanRepository(
    private val loanDao: LoanDao
) {
    val allLoans: Flow<List<LoanEntity>> = loanDao.getAllLoans()

    suspend fun getAllLoansSnapshot(): List<LoanEntity> = loanDao.getAllLoansOnce()

    suspend fun addLoan(loan: LoanEntity): Long {
        val now = System.currentTimeMillis()
        val sanitized = loan.copy(
            id = 0L,
            name = loan.name.trim(),
            dueDay = loan.dueDay.coerceIn(1, 31),
            totalInstallments = loan.totalInstallments.coerceAtLeast(1),
            paidInstallments = loan.paidInstallments.coerceIn(0, loan.totalInstallments.coerceAtLeast(1)),
            startDate = loan.startDate.trim(),
            notes = loan.notes.trim(),
            createdAt = now,
            updatedAt = now
        )
        return loanDao.insertLoan(sanitized)
    }

    suspend fun updateLoan(loan: LoanEntity) {
        val safeTotal = loan.totalInstallments.coerceAtLeast(1)
        val safePaid = loan.paidInstallments.coerceIn(0, safeTotal)
        val sanitized = loan.copy(
            name = loan.name.trim(),
            dueDay = loan.dueDay.coerceIn(1, 31),
            totalInstallments = safeTotal,
            paidInstallments = safePaid,
            startDate = loan.startDate.trim(),
            notes = loan.notes.trim(),
            // If user manually reduced paid installments to 0, clear monthly paid marker
            lastPaidYearMonth = if (safePaid == 0) null else loan.lastPaidYearMonth,
            updatedAt = System.currentTimeMillis()
        )
        loanDao.updateLoan(sanitized)
    }

    suspend fun deleteLoan(loan: LoanEntity) {
        loanDao.deleteLoan(loan)
    }

    /**
     * Marks a loan's EMI as Paid for [currentYearMonth].
     * Increments [LoanEntity.paidInstallments] by 1 (capped at totalInstallments) and
     * records [currentYearMonth] so the loan is excluded from this month's pending total.
     */
    suspend fun markPaidForMonth(loan: LoanEntity, currentYearMonth: String): LoanEntity? {
        if (loan.paidInstallments >= loan.totalInstallments) return null
        if (loan.lastPaidYearMonth == currentYearMonth) return null

        val updated = loan.copy(
            paidInstallments = (loan.paidInstallments + 1).coerceAtMost(loan.totalInstallments),
            previousPaidYearMonth = loan.lastPaidYearMonth,
            lastPaidYearMonth = currentYearMonth,
            updatedAt = System.currentTimeMillis()
        )
        loanDao.updateLoan(updated)
        return updated
    }

    /**
     * Reverts a loan that was marked Paid in [currentYearMonth] back to Pending.
     * Decrements [LoanEntity.paidInstallments] by 1 (floored at 0) and restores
     * the previous month marker.
     */
    suspend fun undoPaidForMonth(loan: LoanEntity, currentYearMonth: String): LoanEntity? {
        if (loan.lastPaidYearMonth != currentYearMonth) return null
        if (loan.paidInstallments <= 0) return null

        val restoredPrevious = loan.previousPaidYearMonth?.takeIf { it != currentYearMonth }
        val updated = loan.copy(
            paidInstallments = (loan.paidInstallments - 1).coerceAtLeast(0),
            lastPaidYearMonth = restoredPrevious,
            previousPaidYearMonth = null,
            updatedAt = System.currentTimeMillis()
        )
        loanDao.updateLoan(updated)
        return updated
    }

    /**
     * Imports backup loans by appending them as new entries.
     */
    suspend fun importLoansMerge(loans: List<LoanEntity>) {
        if (loans.isEmpty()) return
        val now = System.currentTimeMillis()
        val prepared = loans.mapIndexed { index, loan ->
            val safeTotal = loan.totalInstallments.coerceAtLeast(1)
            loan.copy(
                id = 0L,
                name = loan.name.trim(),
                dueDay = loan.dueDay.coerceIn(1, 31),
                totalInstallments = safeTotal,
                paidInstallments = loan.paidInstallments.coerceIn(0, safeTotal),
                startDate = loan.startDate.trim(),
                notes = loan.notes.trim(),
                createdAt = now + index,
                updatedAt = now + index
            )
        }
        loanDao.insertLoans(prepared)
    }

    /**
     * Replaces all existing loans with the imported backup dataset atomically.
     */
    suspend fun replaceAllLoans(loans: List<LoanEntity>) {
        val now = System.currentTimeMillis()
        val prepared = loans.mapIndexed { index, loan ->
            val safeTotal = loan.totalInstallments.coerceAtLeast(1)
            loan.copy(
                id = 0L,
                name = loan.name.trim(),
                dueDay = loan.dueDay.coerceIn(1, 31),
                totalInstallments = safeTotal,
                paidInstallments = loan.paidInstallments.coerceIn(0, safeTotal),
                startDate = loan.startDate.trim(),
                notes = loan.notes.trim(),
                createdAt = now + index,
                updatedAt = now + index
            )
        }
        loanDao.replaceAllLoans(prepared)
    }
}
