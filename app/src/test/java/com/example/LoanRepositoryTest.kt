package com.example

import com.example.data.local.LoanDao
import com.example.data.local.LoanEntity
import com.example.data.repository.LoanRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

private class FakeLoanDao : LoanDao {
    private val items = MutableStateFlow<List<LoanEntity>>(emptyList())
    private var nextId = 1L

    override fun getAllLoans(): Flow<List<LoanEntity>> = items

    override suspend fun getAllLoansOnce(): List<LoanEntity> = items.value

    override suspend fun getLoanById(id: Long): LoanEntity? = items.value.find { it.id == id }

    override suspend fun insertLoan(loan: LoanEntity): Long {
        val assignedId = if (loan.id == 0L) nextId++ else loan.id
        val record = loan.copy(id = assignedId)
        items.value = items.value.filterNot { it.id == assignedId } + record
        return assignedId
    }

    override suspend fun insertLoans(loans: List<LoanEntity>) {
        loans.forEach { insertLoan(it) }
    }

    override suspend fun updateLoan(loan: LoanEntity) {
        items.value = items.value.map { if (it.id == loan.id) loan else it }
    }

    override suspend fun deleteLoan(loan: LoanEntity) {
        items.value = items.value.filterNot { it.id == loan.id }
    }

    override suspend fun deleteLoanById(id: Long) {
        items.value = items.value.filterNot { it.id == id }
    }

    override suspend fun deleteAllLoans() {
        items.value = emptyList()
    }
}

class LoanRepositoryTest {

    @Test
    fun markPaidAndUndo_updatesInstallmentsAndMonthlyStatusCorrectly() = runTest {
        val repo = LoanRepository(FakeLoanDao())
        val id = repo.addLoan(
            LoanEntity(
                name = "Bike EMI",
                emiAmount = 4200.0,
                dueDay = 12,
                totalInstallments = 12,
                paidInstallments = 11
            )
        )

        val initial = repo.allLoans.first().single { it.id == id }
        val paid = repo.markPaidForMonth(initial, "2026-12")!!
        assertEquals(12, paid.paidInstallments)
        assertEquals("2026-12", paid.lastPaidYearMonth)

        // Marking paid again when already completed should be a no-op
        assertNull(repo.markPaidForMonth(paid, "2026-12"))

        // Undoing reverts back to 11/12 and Pending
        val undone = repo.undoPaidForMonth(paid, "2026-12")!!
        assertEquals(11, undone.paidInstallments)
        assertNull(undone.lastPaidYearMonth)
    }

    @Test
    fun replaceAndMergeImport_persistLoansProperly() = runTest {
        val repo = LoanRepository(FakeLoanDao())
        repo.addLoan(LoanEntity(name = "Existing Loan", emiAmount = 5000.0, dueDay = 5, totalInstallments = 12))

        repo.importLoansMerge(
            listOf(LoanEntity(name = "Merged Loan", emiAmount = 8000.0, dueDay = 10, totalInstallments = 24))
        )
        assertEquals(2, repo.getAllLoansSnapshot().size)

        repo.replaceAllLoans(
            listOf(LoanEntity(name = "Restored Loan", emiAmount = 15000.0, dueDay = 1, totalInstallments = 36))
        )
        val snapshot = repo.getAllLoansSnapshot()
        assertEquals(1, snapshot.size)
        assertEquals("Restored Loan", snapshot.first().name)
    }
}
