package com.example

import com.example.data.backup.LoanBackupManager
import com.example.data.local.InstallmentEntity
import com.example.data.local.LoanDao
import com.example.data.local.LoanEntity
import com.example.data.local.LoanWithInstallments
import com.example.data.local.ProfileEntity
import com.example.data.repository.LoanRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakeLoanDao : LoanDao {
    private val profiles = MutableStateFlow<List<ProfileEntity>>(emptyList())
    private val loans = MutableStateFlow<List<LoanEntity>>(emptyList())
    private val installments = MutableStateFlow<List<InstallmentEntity>>(emptyList())
    private var nextLoanId = 1L
    private var nextInstallmentId = 1L

    override fun getAllProfiles(): Flow<List<ProfileEntity>> = profiles

    override suspend fun getAllProfilesOnce(): List<ProfileEntity> = profiles.value

    override suspend fun insertProfilesIgnore(profiles: List<ProfileEntity>) {
        val current = this.profiles.value.toMutableList()
        profiles.forEach { candidate ->
            if (current.none { it.id == candidate.id }) {
                current.add(candidate)
            }
        }
        this.profiles.value = current.sortedBy { it.id }
    }

    override suspend fun updateProfileName(id: Long, name: String) {
        profiles.value = profiles.value.map { if (it.id == id) it.copy(name = name) else it }
    }

    override fun getAllLoansWithInstallments(): Flow<List<LoanWithInstallments>> =
        combine(loans, installments) { l, i ->
            l.map { loan -> LoanWithInstallments(loan, i.filter { it.loanId == loan.id }) }
        }

    override suspend fun getAllLoansWithInstallmentsOnce(): List<LoanWithInstallments> =
        loans.value.map { loan ->
            LoanWithInstallments(loan, installments.value.filter { it.loanId == loan.id })
        }

    override fun observeLoanWithInstallments(loanId: Long): Flow<LoanWithInstallments?> =
        getAllLoansWithInstallments().map { list -> list.firstOrNull { it.loan.id == loanId } }

    override suspend fun getLoanWithInstallmentsById(loanId: Long): LoanWithInstallments? =
        getAllLoansWithInstallmentsOnce().firstOrNull { it.loan.id == loanId }

    override suspend fun insertLoan(loan: LoanEntity): Long {
        val assignedId = if (loan.id == 0L) nextLoanId++ else loan.id
        val record = loan.copy(id = assignedId)
        loans.value = loans.value.filterNot { it.id == assignedId } + record
        return assignedId
    }

    override suspend fun updateLoan(loan: LoanEntity) {
        loans.value = loans.value.map { if (it.id == loan.id) loan else it }
    }

    override suspend fun deleteLoan(loan: LoanEntity) {
        loans.value = loans.value.filterNot { it.id == loan.id }
        installments.value = installments.value.filterNot { it.loanId == loan.id }
    }

    override suspend fun deleteAllLoans() {
        loans.value = emptyList()
        installments.value = emptyList()
    }

    override suspend fun insertInstallments(installments: List<InstallmentEntity>) {
        val assigned = installments.map { inst ->
            val id = if (inst.id == 0L) nextInstallmentId++ else inst.id
            inst.copy(id = id)
        }
        this.installments.value = this.installments.value + assigned
    }

    override suspend fun updateInstallment(installment: InstallmentEntity) {
        installments.value = installments.value.map {
            if (it.id == installment.id) installment else it
        }
    }

    override suspend fun deleteInstallmentsForLoan(loanId: Long) {
        installments.value = installments.value.filterNot { it.loanId == loanId }
    }

    override suspend fun getInstallmentsForLoan(loanId: Long): List<InstallmentEntity> =
        installments.value.filter { it.loanId == loanId }
}

class LoanRepositoryTest {

    @Test
    fun variableSchedule_togglePaidAndEditInstallmentSyncsParentAccurately() = runTest {
        val repo = LoanRepository(FakeLoanDao())
        val loanId = repo.addLoanWithInstallments(
            loan = LoanEntity(
                name = "Custom Appliance Plan",
                emiAmount = 4000.0,
                dueDay = 5,
                totalInstallments = 3,
                isCustomSchedule = true,
                profileId = LoanEntity.DEFAULT_PROFILE_1_ID
            ),
            installments = listOf(
                InstallmentEntity(loanId = 0, installmentNumber = 1, dueDate = "2026-12-05", amount = 4000.0, isPaid = false),
                InstallmentEntity(loanId = 0, installmentNumber = 2, dueDate = "2027-01-05", amount = 6500.0, isPaid = false),
                InstallmentEntity(loanId = 0, installmentNumber = 3, dueDate = "2027-02-05", amount = 9000.0, isPaid = false)
            )
        )

        val saved = repo.allLoansWithInstallments.first().single { it.loan.id == loanId }
        assertEquals(3, saved.sortedInstallments.size)
        assertTrue(saved.loan.isCustomSchedule)

        // Mark installment #1 paid
        val firstInst = saved.sortedInstallments[0]
        repo.setInstallmentPaid(firstInst, isPaid = true, paidDateIso = "2026-12-05")
        val afterPay = repo.allLoansWithInstallments.first().single { it.loan.id == loanId }
        assertEquals(1, afterPay.loan.paidInstallments)
        assertTrue(afterPay.sortedInstallments[0].isPaid)

        // Edit installment #2 amount & due date
        val secondInst = afterPay.sortedInstallments[1]
        repo.updateSingleInstallment(
            secondInst.copy(amount = 7200.0, dueDate = "2027-01-12")
        )
        val afterEdit = repo.allLoansWithInstallments.first().single { it.loan.id == loanId }
        assertEquals(7200.0, afterEdit.sortedInstallments[1].amount, 0.01)
        assertEquals("2027-01-12", afterEdit.sortedInstallments[1].dueDate)

        // Undo installment #1 paid
        repo.setInstallmentPaid(afterEdit.sortedInstallments[0], isPaid = false)
        val afterUndo = repo.allLoansWithInstallments.first().single { it.loan.id == loanId }
        assertEquals(0, afterUndo.loan.paidInstallments)
        assertFalse(afterUndo.sortedInstallments[0].isPaid)
    }

    @Test
    fun profiles_seedRenameAndMoveLoanBetweenProfilesWorkProperly() = runTest {
        val repo = LoanRepository(FakeLoanDao())
        repo.ensureDefaultProfiles()
        assertEquals(listOf("Profile 1", "Profile 2"), repo.getAllProfilesSnapshot().map { it.name })

        repo.renameProfile(LoanEntity.DEFAULT_PROFILE_1_ID, "Personal")
        repo.renameProfile(LoanEntity.DEFAULT_PROFILE_2_ID, "Business")
        assertEquals(listOf("Personal", "Business"), repo.getAllProfilesSnapshot().map { it.name })

        val loanId = repo.addLoanWithInstallments(
            loan = LoanEntity(
                name = "Shop Printer",
                emiAmount = 6000.0,
                dueDay = 10,
                totalInstallments = 2,
                profileId = LoanEntity.DEFAULT_PROFILE_1_ID
            ),
            installments = emptyList()
        )
        val created = repo.getAllLoansSnapshot().single { it.loan.id == loanId }
        assertEquals(LoanEntity.DEFAULT_PROFILE_1_ID, created.loan.profileId)

        // Move loan to Business profile (id = 2)
        repo.updateLoanWithInstallments(
            loan = created.loan.copy(profileId = LoanEntity.DEFAULT_PROFILE_2_ID),
            installments = created.sortedInstallments
        )
        val moved = repo.getAllLoansSnapshot().single { it.loan.id == loanId }
        assertEquals(LoanEntity.DEFAULT_PROFILE_2_ID, moved.loan.profileId)

        // Verify CSV export/import preserves profileId without requiring Android org.json stubs
        val csv = LoanBackupManager.exportToCsv(listOf(moved))
        val parsed = LoanBackupManager.parseBackupWithProfiles(csv).getOrThrow()
        assertEquals(LoanEntity.DEFAULT_PROFILE_2_ID, parsed.loans.single().first.profileId)
    }

    @Test
    fun replaceAndMergeImport_persistLoansAndInstallmentsProperly() = runTest {
        val repo = LoanRepository(FakeLoanDao())
        repo.addLoanWithInstallments(
            LoanEntity(name = "Existing Loan", emiAmount = 5000.0, dueDay = 5, totalInstallments = 2),
            emptyList()
        )

        repo.importLoansMerge(
            listOf(
                LoanEntity(name = "Merged Loan", emiAmount = 8000.0, dueDay = 10, totalInstallments = 3) to emptyList()
            )
        )
        assertEquals(2, repo.getAllLoansSnapshot().size)

        repo.replaceAllLoans(
            listOf(
                LoanEntity(name = "Restored Loan", emiAmount = 15000.0, dueDay = 1, totalInstallments = 4) to emptyList()
            )
        )
        val snapshot = repo.getAllLoansSnapshot()
        assertEquals(1, snapshot.size)
        assertEquals("Restored Loan", snapshot.first().loan.name)
        assertEquals(4, snapshot.first().sortedInstallments.size)
    }
}
