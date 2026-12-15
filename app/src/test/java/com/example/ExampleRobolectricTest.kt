package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.backup.LoanBackupManager
import com.example.data.local.AppDatabase
import com.example.data.local.LoanEntity
import com.example.data.repository.LoanRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
    fun `mark paid and undo updates Room persistence accurately`() = runTest {
        val id = repository.addLoan(
            LoanEntity(
                name = "Car Loan",
                emiAmount = 14500.0,
                dueDay = 5,
                totalInstallments = 24,
                paidInstallments = 10
            )
        )

        val saved = repository.allLoans.first().single { it.id == id }
        val markedPaid = repository.markPaidForMonth(saved, "2026-12")!!
        assertEquals(11, markedPaid.paidInstallments)
        assertEquals("2026-12", markedPaid.lastPaidYearMonth)

        val reverted = repository.undoPaidForMonth(markedPaid, "2026-12")!!
        assertEquals(10, reverted.paidInstallments)
        assertNull(reverted.lastPaidYearMonth)
    }

    @Test
    fun `json backup round trip preserves all loan fields`() {
        val original = listOf(
            LoanEntity(
                name = "Home Loan",
                emiAmount = 35000.5,
                dueDay = 10,
                totalInstallments = 180,
                paidInstallments = 15,
                startDate = "Oct 2025",
                notes = "HDFC Bank Auto-debit",
                lastPaidYearMonth = "2026-12"
            )
        )

        val json = LoanBackupManager.exportToJson(original)
        val restored = LoanBackupManager.parseBackup(json).getOrThrow()

        assertEquals(1, restored.size)
        assertEquals("Home Loan", restored[0].name)
        assertEquals(35000.5, restored[0].emiAmount, 0.001)
        assertEquals(10, restored[0].dueDay)
        assertEquals(180, restored[0].totalInstallments)
        assertEquals(15, restored[0].paidInstallments)
        assertEquals("Oct 2025", restored[0].startDate)
        assertEquals("HDFC Bank Auto-debit", restored[0].notes)
        assertEquals("2026-12", restored[0].lastPaidYearMonth)
    }
}
