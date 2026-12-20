package com.example

import com.example.data.backup.LoanBackupManager
import com.example.data.local.InstallmentEntity
import com.example.data.local.LoanEntity
import com.example.data.local.LoanWithInstallments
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
    fun addMonths_clampsMonthEndDaysWithoutSkippingFebruary() {
        val jan31 = "2026-01-31"
        assertEquals("2026-02-28", CalendarDateHelper.addMonthsToIsoDate(jan31, 1, preferredDay = 31))
        assertEquals("2026-03-31", CalendarDateHelper.addMonthsToIsoDate(jan31, 2, preferredDay = 31))
    }

    @Test
    fun customVariableSchedule_sumsExactCurrentMonthPendingAndRemainingBalance() {
        val loan = LoanEntity(
            id = 1L,
            name = "3-Month Variable Loan",
            emiAmount = 5000.0,
            dueDay = 10,
            totalInstallments = 3,
            paidInstallments = 1,
            startDate = "2026-11-10",
            isCustomSchedule = true
        )
        val installments = listOf(
            InstallmentEntity(id = 1, loanId = 1, installmentNumber = 1, dueDate = "2026-11-10", amount = 5000.0, isPaid = true, paidDate = "2026-11-09"),
            InstallmentEntity(id = 2, loanId = 1, installmentNumber = 2, dueDate = "2026-12-10", amount = 8500.0, isPaid = false, paidDate = null),
            InstallmentEntity(id = 3, loanId = 1, installmentNumber = 3, dueDate = "2027-01-12", amount = 12000.0, isPaid = false, paidDate = null)
        )

        val item = LoanCalculator.toUiItem(LoanWithInstallments(loan, installments), "2026-12")
        assertEquals(LoanMonthStatus.PENDING, item.status)
        assertTrue(item.isPendingThisMonth)
        assertEquals(1, item.paidInstallmentsCount)
        assertEquals(3, item.totalInstallmentsCount)
        assertEquals(2, item.remainingInstallments)
        assertEquals(5000.0, item.paidAmountEstimate, 0.01)
        assertEquals(20500.0, item.remainingBalanceEstimate, 0.01)
        assertEquals(25500.0, item.totalLoanValue, 0.01)
        assertEquals(8500.0, item.highlightInstallment!!.amount, 0.01)
        assertEquals("2026-12-10", item.highlightInstallment!!.dueDate)

        // Top summary banner must sum only December's pending installment (₹8,500)
        val summary = LoanCalculator.buildSummary(listOf(item), "2026-12")
        assertEquals(8500.0, summary.pendingEmiTotal, 0.01)
        assertEquals(0.0, summary.paidThisMonthEmiTotal, 0.01)
        assertEquals(1, summary.pendingCount)
        assertEquals(0, summary.paidThisMonthCount)
        assertEquals(1, summary.activeLoanCount)

        // When installment #2 is marked Paid, pending total immediately drops to ₹0
        val updatedInstallments = installments.map {
            if (it.id == 2L) it.copy(isPaid = true, paidDate = "2026-12-10") else it
        }
        val paidItem = LoanCalculator.toUiItem(LoanWithInstallments(loan, updatedInstallments), "2026-12")
        assertEquals(LoanMonthStatus.PAID_THIS_MONTH, paidItem.status)
        assertFalse(paidItem.isPendingThisMonth)
        assertTrue(paidItem.isPaidThisMonth)
        assertEquals(12000.0, paidItem.remainingBalanceEstimate, 0.01)

        val paidSummary = LoanCalculator.buildSummary(listOf(paidItem), "2026-12")
        assertEquals(0.0, paidSummary.pendingEmiTotal, 0.01)
        assertEquals(8500.0, paidSummary.paidThisMonthEmiTotal, 0.01)
        assertEquals(0, paidSummary.pendingCount)
        assertEquals(1, paidSummary.paidThisMonthCount)

        // When January 2027 begins, installment #3 (₹12,000) automatically appears as Pending
        val janItem = LoanCalculator.toUiItem(LoanWithInstallments(loan, updatedInstallments), "2027-01")
        assertEquals(LoanMonthStatus.PENDING, janItem.status)
        assertEquals(12000.0, janItem.highlightInstallment!!.amount, 0.01)
        val janSummary = LoanCalculator.buildSummary(listOf(janItem), "2027-01")
        assertEquals(12000.0, janSummary.pendingEmiTotal, 0.01)
    }

    @Test
    fun filteringAndSummary_categorizesPendingPaidAndCompletedLoansProperly() {
        val month = "2026-12"
        val homeLoan = LoanWithInstallments(
            loan = LoanEntity(id = 1, name = "Home Loan", emiAmount = 32000.0, dueDay = 5, totalInstallments = 2),
            installments = listOf(
                InstallmentEntity(id = 1, loanId = 1, installmentNumber = 1, dueDate = "2026-12-05", amount = 32000.0, isPaid = false),
                InstallmentEntity(id = 2, loanId = 1, installmentNumber = 2, dueDate = "2027-01-05", amount = 32000.0, isPaid = false)
            )
        )
        val bikeLoan = LoanWithInstallments(
            loan = LoanEntity(id = 2, name = "Bike EMI", emiAmount = 4500.0, dueDay = 10, totalInstallments = 2),
            installments = listOf(
                InstallmentEntity(id = 3, loanId = 2, installmentNumber = 1, dueDate = "2026-12-10", amount = 4500.0, isPaid = true, paidDate = "2026-12-08"),
                InstallmentEntity(id = 4, loanId = 2, installmentNumber = 2, dueDate = "2027-01-10", amount = 4500.0, isPaid = false)
            )
        )
        val phoneLoan = LoanWithInstallments(
            loan = LoanEntity(id = 3, name = "Phone EMI", emiAmount = 3000.0, dueDay = 15, totalInstallments = 1),
            installments = listOf(
                InstallmentEntity(id = 5, loanId = 3, installmentNumber = 1, dueDate = "2026-10-15", amount = 3000.0, isPaid = true, paidDate = "2026-10-14")
            )
        )

        val items = listOf(homeLoan, bikeLoan, phoneLoan).map { LoanCalculator.toUiItem(it, month) }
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
        val loan = LoanEntity(
            id = 1L,
            name = "Home Loan, SBI",
            emiAmount = 28500.75,
            dueDay = 7,
            totalInstallments = 3,
            paidInstallments = 1,
            startDate = "2026-11-07",
            notes = "Auto-debit \"Primary\" account, branch #12",
            lastPaidYearMonth = "2026-11",
            isCustomSchedule = false
        )
        val installments = LoanCalculator.generateFixedInstallments(
            loanId = 1L,
            startDateIso = "2026-11-07",
            preferredDay = 7,
            totalInstallments = 3,
            fixedAmount = 28500.75,
            alreadyPaidCount = 1
        )

        val csv = LoanBackupManager.exportToCsv(listOf(LoanWithInstallments(loan, installments)))
        val parsed = LoanBackupManager.parseBackup(csv).getOrThrow()

        assertEquals(1, parsed.size)
        val (restoredLoan, restoredInst) = parsed.first()
        assertEquals("Home Loan, SBI", restoredLoan.name)
        assertEquals(28500.75, restoredLoan.emiAmount, 0.001)
        assertEquals(3, restoredInst.size)
        assertEquals("Auto-debit \"Primary\" account, branch #12", restoredLoan.notes)
    }

    @Test
    fun shiftYearMonth_navigatesAcrossYearBoundariesAccurately() {
        assertEquals("2027-01", CalendarDateHelper.shiftYearMonth("2026-12", +1))
        assertEquals("2026-11", CalendarDateHelper.shiftYearMonth("2026-12", -1))
        assertEquals("2026-12", CalendarDateHelper.shiftYearMonth("2027-01", -1))
        assertEquals("2027-03", CalendarDateHelper.shiftYearMonth("2026-12", +3))
    }

    @Test
    fun monthlyForecast_groupsFixedAndVariableEmisAndSkipsEmptyMonths() {
        val fixedLoan = LoanWithInstallments(
            loan = LoanEntity(id = 1, name = "Car Loan", emiAmount = 10000.0, dueDay = 5, totalInstallments = 2),
            installments = listOf(
                InstallmentEntity(id = 1, loanId = 1, installmentNumber = 1, dueDate = "2026-12-05", amount = 10000.0, isPaid = true, paidDate = "2026-12-04"),
                InstallmentEntity(id = 2, loanId = 1, installmentNumber = 2, dueDate = "2027-01-05", amount = 10000.0, isPaid = false)
            )
        )
        // Variable loan skips February 2027 and has a larger installment in March 2027
        val variableLoan = LoanWithInstallments(
            loan = LoanEntity(id = 2, name = "Custom Plan", emiAmount = 4000.0, dueDay = 15, totalInstallments = 3, isCustomSchedule = true),
            installments = listOf(
                InstallmentEntity(id = 3, loanId = 2, installmentNumber = 1, dueDate = "2026-12-15", amount = 4000.0, isPaid = false),
                InstallmentEntity(id = 4, loanId = 2, installmentNumber = 2, dueDate = "2027-01-15", amount = 6500.0, isPaid = false),
                InstallmentEntity(id = 5, loanId = 2, installmentNumber = 3, dueDate = "2027-03-15", amount = 9000.0, isPaid = false)
            )
        )

        val items = listOf(fixedLoan, variableLoan).map { LoanCalculator.toUiItem(it, "2026-12") }
        val forecast = LoanCalculator.buildMonthlyForecast(items)

        // February 2027 has no dues, so it must be skipped
        assertEquals(listOf("2026-12", "2027-01", "2027-03"), forecast.map { it.yearMonth })

        val dec = forecast[0]
        assertEquals(14000.0, dec.totalPayable, 0.01)
        assertEquals(10000.0, dec.paidAmount, 0.01)
        assertEquals(4000.0, dec.pendingAmount, 0.01)
        assertEquals(2, dec.totalInstallments)
        assertEquals(1, dec.paidCount)
        assertEquals(1, dec.pendingCount)
        assertTrue(dec.isPartiallyPaid)

        val jan = forecast[1]
        assertEquals(16500.0, jan.totalPayable, 0.01)
        assertEquals(2, jan.totalInstallments)
        assertEquals(16500.0, jan.pendingAmount, 0.01)

        val mar = forecast[2]
        assertEquals(9000.0, mar.totalPayable, 0.01)
        assertEquals(1, mar.totalInstallments)

        // Empty month returns empty list via installmentsForMonth
        assertTrue(LoanCalculator.installmentsForMonth(items, "2027-02").isEmpty())
        assertEquals(2, LoanCalculator.installmentsForMonth(items, "2027-01").size)
    }
}
