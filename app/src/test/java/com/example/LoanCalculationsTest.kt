package com.example

import com.example.data.backup.LoanBackupManager
import com.example.data.local.LoanEntity
import com.example.domain.CalendarDateHelper
import com.example.domain.InrFormatter
import com.example.domain.LoanCalculator
import com.example.domain.LoanFilter
import com.example.domain.LoanMonthStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LoanCalculationsTest {

    @Test
    fun inrFormatter_formatsIndianNumberingSystemAccurately() {
        assertEquals("₹0", InrFormatter.format(0.0))
        assertEquals("₹950", InrFormatter.format(950.0))
        assertEquals("₹12,500", InrFormatter.format(12500.0))
        assertEquals("₹1,25,000", InrFormatter.format(125000.0))
        assertEquals("₹1,50,00,000", InrFormatter.format(15000000.0))
        assertEquals("₹14,250.50", InrFormatter.format(14250.5))
    }

    @Test
    fun ordinalDay_handlesSpecialTeenCasesAndStandardSuffixes() {
        assertEquals("1st", CalendarDateHelper.formatOrdinalDay(1))
        assertEquals("2nd", CalendarDateHelper.formatOrdinalDay(2))
        assertEquals("3rd", CalendarDateHelper.formatOrdinalDay(3))
        assertEquals("4th", CalendarDateHelper.formatOrdinalDay(4))
        assertEquals("11th", CalendarDateHelper.formatOrdinalDay(11))
        assertEquals("12th", CalendarDateHelper.formatOrdinalDay(12))
        assertEquals("13th", CalendarDateHelper.formatOrdinalDay(13))
        assertEquals("21st", CalendarDateHelper.formatOrdinalDay(21))
        assertEquals("22nd", CalendarDateHelper.formatOrdinalDay(22))
        assertEquals("23rd", CalendarDateHelper.formatOrdinalDay(23))
        assertEquals("31st", CalendarDateHelper.formatOrdinalDay(31))
    }

    @Test
    fun monthlyReset_automaticallyResetsPaidStatusOnNewCalendarMonthWhilePreservingCount() {
        val carLoan = LoanEntity(
            id = 1L,
            name = "Car Loan",
            emiAmount = 15000.0,
            dueDay = 5,
            totalInstallments = 36,
            paidInstallments = 10,
            lastPaidYearMonth = "2026-12"
        )

        // In December 2026, it should be Paid This Month and excluded from pending total
        val decItem = LoanCalculator.toUiItem(carLoan, "2026-12")
        assertEquals(LoanMonthStatus.PAID_THIS_MONTH, decItem.status)
        assertTrue(decItem.isPaidThisMonth)
        assertFalse(decItem.isPendingThisMonth)
        assertTrue(decItem.canUndoPaid)
        assertFalse(decItem.canMarkPaid)

        val decSummary = LoanCalculator.buildSummary(listOf(decItem), "2026-12")
        assertEquals(0.0, decSummary.pendingEmiTotal, 0.01)
        assertEquals(15000.0, decSummary.paidThisMonthEmiTotal, 0.01)
        assertEquals(0, decSummary.pendingCount)
        assertEquals(1, decSummary.paidThisMonthCount)
        assertEquals(1, decSummary.activeLoanCount)

        // When January 2027 begins, the same record automatically resets to Pending
        // while preserving paidInstallments == 10
        val janItem = LoanCalculator.toUiItem(carLoan, "2027-01")
        assertEquals(LoanMonthStatus.PENDING, janItem.status)
        assertTrue(janItem.isPendingThisMonth)
        assertFalse(janItem.isPaidThisMonth)
        assertTrue(janItem.canMarkPaid)
        assertEquals(10, janItem.entity.paidInstallments)
        assertEquals(26, janItem.remainingInstallments)

        val janSummary = LoanCalculator.buildSummary(listOf(janItem), "2027-01")
        assertEquals(15000.0, janSummary.pendingEmiTotal, 0.01)
        assertEquals(1, janSummary.pendingCount)
        assertEquals(0, janSummary.paidThisMonthCount)
    }

    @Test
    fun filteringAndSummary_categorizesPendingPaidAndCompletedLoansProperly() {
        val month = "2026-12"
        val loans = listOf(
            LoanEntity(id = 1, name = "Home Loan", emiAmount = 32000.0, dueDay = 5, totalInstallments = 120, paidInstallments = 20, lastPaidYearMonth = null),
            LoanEntity(id = 2, name = "Bike EMI", emiAmount = 4500.0, dueDay = 10, totalInstallments = 24, paidInstallments = 12, lastPaidYearMonth = month),
            LoanEntity(id = 3, name = "Phone EMI", emiAmount = 3000.0, dueDay = 15, totalInstallments = 12, paidInstallments = 12, lastPaidYearMonth = "2026-10")
        )

        val items = loans.map { LoanCalculator.toUiItem(it, month) }
        val summary = LoanCalculator.buildSummary(items, month)

        assertEquals(32000.0, summary.pendingEmiTotal, 0.01)
        assertEquals(4500.0, summary.paidThisMonthEmiTotal, 0.01)
        assertEquals(1, summary.pendingCount)
        assertEquals(1, summary.paidThisMonthCount)
        assertEquals(2, summary.activeLoanCount)
        assertEquals(1, summary.completedLoanCount)

        assertEquals(3, LoanCalculator.filterAndSort(items, LoanFilter.ALL).size)
        assertEquals(listOf("Home Loan"), LoanCalculator.filterAndSort(items, LoanFilter.PENDING_THIS_MONTH).map { it.entity.name })
        assertEquals(listOf("Bike EMI"), LoanCalculator.filterAndSort(items, LoanFilter.PAID_THIS_MONTH).map { it.entity.name })
        assertEquals(listOf("Phone EMI"), LoanCalculator.filterAndSort(items, LoanFilter.COMPLETED).map { it.entity.name })
    }

    @Test
    fun backupManager_roundTripsCsvWithQuotedNotesAndCommas() {
        val original = listOf(
            LoanEntity(
                name = "Home Loan, SBI",
                emiAmount = 28500.75,
                dueDay = 7,
                totalInstallments = 180,
                paidInstallments = 24,
                startDate = "Jan 2025",
                notes = "Auto-debit \"Primary\" account, branch #12",
                lastPaidYearMonth = "2026-12"
            )
        )

        val csv = LoanBackupManager.exportToCsv(original)
        val parsed = LoanBackupManager.parseBackup(csv).getOrThrow()

        assertEquals(1, parsed.size)
        val restored = parsed.first()
        assertEquals("Home Loan, SBI", restored.name)
        assertEquals(28500.75, restored.emiAmount, 0.001)
        assertEquals(7, restored.dueDay)
        assertEquals(180, restored.totalInstallments)
        assertEquals(24, restored.paidInstallments)
        assertEquals("Jan 2025", restored.startDate)
        assertEquals("Auto-debit \"Primary\" account, branch #12", restored.notes)
        assertEquals("2026-12", restored.lastPaidYearMonth)
    }
}
