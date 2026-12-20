package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.backup.LoanBackupManager
import com.example.data.local.AppDatabase
import com.example.data.local.InstallmentEntity
import com.example.data.local.LoanEntity
import com.example.data.local.LoanWithInstallments
import com.example.data.repository.LoanRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    private lateinit var database: AppDatabase
    private lateinit var repository: LoanRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = LoanRepository(database.loanDao())
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `read string from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("EMI Ledger", appName)
    }

    @Test
    fun `mark installment paid and undo updates Room persistence accurately`() = runTest {
        val id = repository.addLoanWithInstallments(
            loan = LoanEntity(
                name = "Variable Loan",
                emiAmount = 5000.0,
                dueDay = 5,
                totalInstallments = 2,
                isCustomSchedule = true
            ),
            installments = listOf(
                InstallmentEntity(loanId = 0, installmentNumber = 1, dueDate = "2026-12-05", amount = 5000.0, isPaid = false),
                InstallmentEntity(loanId = 0, installmentNumber = 2, dueDate = "2027-01-05", amount = 9500.0, isPaid = false)
            )
        )

        val saved = repository.allLoansWithInstallments.first().single { it.loan.id == id }
        val firstInst = saved.sortedInstallments[0]
        repository.setInstallmentPaid(firstInst, isPaid = true, paidDateIso = "2026-12-05")

        val afterPaid = repository.allLoansWithInstallments.first().single { it.loan.id == id }
        assertEquals(1, afterPaid.loan.paidInstallments)
        assertTrue(afterPaid.sortedInstallments[0].isPaid)

        repository.setInstallmentPaid(afterPaid.sortedInstallments[0], isPaid = false)
        val afterUndo = repository.allLoansWithInstallments.first().single { it.loan.id == id }
        assertEquals(0, afterUndo.loan.paidInstallments)
        assertFalse(afterUndo.sortedInstallments[0].isPaid)
    }

    @Test
    fun `v2 json backup round trip preserves variable installment schedule`() {
        val loan = LoanEntity(
            id = 1L,
            name = "Custom Plan",
            emiAmount = 5000.0,
            dueDay = 10,
            totalInstallments = 3,
            paidInstallments = 1,
            startDate = "2026-11-10",
            notes = "Variable monthly EMI",
            isCustomSchedule = true
        )
        val installments = listOf(
            InstallmentEntity(id = 1, loanId = 1, installmentNumber = 1, dueDate = "2026-11-10", amount = 5000.0, isPaid = true, paidDate = "2026-11-09"),
            InstallmentEntity(id = 2, loanId = 1, installmentNumber = 2, dueDate = "2026-12-10", amount = 8500.0, isPaid = false),
            InstallmentEntity(id = 3, loanId = 1, installmentNumber = 3, dueDate = "2027-01-10", amount = 12000.0, isPaid = false)
        )

        val json = LoanBackupManager.exportToJson(listOf(LoanWithInstallments(loan, installments)))
        val restored = LoanBackupManager.parseBackupWithProfiles(json).getOrThrow().loans

        assertEquals(1, restored.size)
        val (restoredLoan, restoredInstallments) = restored.first()
        assertEquals("Custom Plan", restoredLoan.name)
        assertTrue(restoredLoan.isCustomSchedule)
        assertEquals(3, restoredInstallments.size)
        assertEquals(8500.0, restoredInstallments[1].amount, 0.001)
        assertEquals(12000.0, restoredInstallments[2].amount, 0.001)
        assertTrue(restoredInstallments[0].isPaid)
    }
}
