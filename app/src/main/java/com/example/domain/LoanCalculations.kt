package com.example.domain

import com.example.data.local.LoanEntity
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * Filter categories displayed on the Dashboard.
 */
enum class LoanFilter {
    ALL,
    PENDING_THIS_MONTH,
    PAID_THIS_MONTH,
    COMPLETED
}

/**
 * Computed status of a loan relative to the active calendar month.
 */
enum class LoanMonthStatus {
    PENDING,
    PAID_THIS_MONTH,
    COMPLETED
}

/**
 * Presentation model combining a [LoanEntity] with computed progress,
 * balance estimates, and current-month status.
 */
data class LoanUiItem(
    val entity: LoanEntity,
    val status: LoanMonthStatus,
    val isCompleted: Boolean,
    val isPaidThisMonth: Boolean,
    val isPendingThisMonth: Boolean,
    val remainingInstallments: Int,
    val progressFraction: Float,
    val paidAmountEstimate: Double,
    val remainingBalanceEstimate: Double,
    val totalLoanValue: Double,
    val canMarkPaid: Boolean,
    val canUndoPaid: Boolean
)

/**
 * Aggregated monthly summary displayed in the top hero banner.
 */
data class MonthlySummary(
    val yearMonth: String,
    val monthLabel: String,
    val pendingEmiTotal: Double,
    val paidThisMonthEmiTotal: Double,
    val totalMonthlyObligation: Double,
    val pendingCount: Int,
    val paidThisMonthCount: Int,
    val activeLoanCount: Int,
    val completedLoanCount: Int,
    val totalLoanCount: Int,
    val monthlyCompletionFraction: Float
)

/**
 * Domain calculation utilities for EMI progress, monthly resets, and summary totals.
 */
object LoanCalculator {

    fun toUiItem(loan: LoanEntity, currentYearMonth: String): LoanUiItem {
        val safeTotal = loan.totalInstallments.coerceAtLeast(1)
        val safePaid = loan.paidInstallments.coerceIn(0, safeTotal)
        val isCompleted = safePaid >= safeTotal
        val isPaidThisMonth = loan.lastPaidYearMonth == currentYearMonth && safePaid > 0
        val isPendingThisMonth = !isCompleted && !isPaidThisMonth
        val remainingInstallments = (safeTotal - safePaid).coerceAtLeast(0)

        val status = when {
            isCompleted -> LoanMonthStatus.COMPLETED
            isPaidThisMonth -> LoanMonthStatus.PAID_THIS_MONTH
            else -> LoanMonthStatus.PENDING
        }

        val paidEstimate = safePaid * loan.emiAmount
        val remainingEstimate = remainingInstallments * loan.emiAmount
        val totalValue = safeTotal * loan.emiAmount

        return LoanUiItem(
            entity = loan,
            status = status,
            isCompleted = isCompleted,
            isPaidThisMonth = isPaidThisMonth,
            isPendingThisMonth = isPendingThisMonth,
            remainingInstallments = remainingInstallments,
            progressFraction = (safePaid.toFloat() / safeTotal.toFloat()).coerceIn(0f, 1f),
            paidAmountEstimate = paidEstimate,
            remainingBalanceEstimate = remainingEstimate,
            totalLoanValue = totalValue,
            canMarkPaid = isPendingThisMonth,
            canUndoPaid = isPaidThisMonth
        )
    }

    fun buildSummary(items: List<LoanUiItem>, currentYearMonth: String): MonthlySummary {
        var pendingTotal = 0.0
        var paidThisMonthTotal = 0.0
        var pendingCount = 0
        var paidCount = 0
        var activeCount = 0
        var completedCount = 0

        for (item in items) {
            if (item.isCompleted) {
                completedCount++
            } else {
                activeCount++
            }

            if (item.isPendingThisMonth) {
                pendingCount++
                pendingTotal += item.entity.emiAmount
            } else if (item.isPaidThisMonth) {
                paidCount++
                paidThisMonthTotal += item.entity.emiAmount
            }
        }

        val totalObligation = pendingTotal + paidThisMonthTotal
        val completionFraction = if (totalObligation > 0.0) {
            (paidThisMonthTotal / totalObligation).toFloat().coerceIn(0f, 1f)
        } else if (activeCount == 0 && paidCount > 0) {
            1f
        } else {
            0f
        }

        return MonthlySummary(
            yearMonth = currentYearMonth,
            monthLabel = CalendarDateHelper.formatMonthYearLabel(currentYearMonth),
            pendingEmiTotal = pendingTotal,
            paidThisMonthEmiTotal = paidThisMonthTotal,
            totalMonthlyObligation = totalObligation,
            pendingCount = pendingCount,
            paidThisMonthCount = paidCount,
            activeLoanCount = activeCount,
            completedLoanCount = completedCount,
            totalLoanCount = items.size,
            monthlyCompletionFraction = completionFraction
        )
    }

    fun filterAndSort(items: List<LoanUiItem>, filter: LoanFilter): List<LoanUiItem> {
        val filtered = when (filter) {
            LoanFilter.ALL -> items
            LoanFilter.PENDING_THIS_MONTH -> items.filter { it.isPendingThisMonth }
            LoanFilter.PAID_THIS_MONTH -> items.filter { it.isPaidThisMonth }
            LoanFilter.COMPLETED -> items.filter { it.isCompleted }
        }

        // Order: Pending loans first (by upcoming dueDay), then Paid this month, then Completed
        return filtered.sortedWith(
            compareBy<LoanUiItem> {
                when {
                    it.isPendingThisMonth -> 0
                    it.isPaidThisMonth && !it.isCompleted -> 1
                    else -> 2
                }
            }.thenBy { it.entity.dueDay }
                .thenBy { it.entity.name.lowercase(Locale.ROOT) }
        )
    }
}

/**
 * Calendar and ordinal date helpers compatible with minSdk 24.
 */
object CalendarDateHelper {

    private val monthNames = arrayOf(
        "January", "February", "March", "April", "May", "June",
        "July", "August", "September", "October", "November", "December"
    )

    private val shortMonthNames = arrayOf(
        "Jan", "Feb", "Mar", "Apr", "May", "Jun",
        "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"
    )

    fun currentYearMonth(calendar: Calendar = Calendar.getInstance()): String {
        val year = calendar.get(Calendar.YEAR)
        val month = calendar.get(Calendar.MONTH) + 1
        return String.format(Locale.US, "%04d-%02d", year, month)
    }

    fun currentShortMonthYear(calendar: Calendar = Calendar.getInstance()): String {
        val year = calendar.get(Calendar.YEAR)
        val monthIdx = calendar.get(Calendar.MONTH).coerceIn(0, 11)
        return "${shortMonthNames[monthIdx]} $year"
    }

    fun formatMonthYearLabel(yearMonth: String): String {
        val parts = yearMonth.split("-")
        if (parts.size != 2) return yearMonth
        val year = parts[0].toIntOrNull() ?: return yearMonth
        val month = parts[1].toIntOrNull() ?: return yearMonth
        if (month !in 1..12) return yearMonth
        return "${monthNames[month - 1]} $year"
    }

    fun formatOrdinalDay(day: Int): String {
        val clamped = day.coerceIn(1, 31)
        val suffix = if (clamped in 11..13) {
            "th"
        } else {
            when (clamped % 10) {
                1 -> "st"
                2 -> "nd"
                3 -> "rd"
                else -> "th"
            }
        }
        return "$clamped$suffix"
    }
}

/**
 * Deterministic Indian Rupee (₹) currency formatter using the Indian numbering system
 * (e.g., ₹12,500, ₹1,25,000, ₹12,450.50).
 */
object InrFormatter {

    fun format(amount: Double, showZeroDecimals: Boolean = false): String {
        val isNegative = amount < -0.005
        val roundedPaise = (abs(amount) * 100.0).roundToLong()
        val rupees = roundedPaise / 100L
        val paise = (roundedPaise % 100L).toInt()

        val groupedRupees = groupIndianDigits(rupees.toString())
        val sign = if (isNegative) "-" else ""

        return if (paise == 0 && !showZeroDecimals) {
            "${sign}₹$groupedRupees"
        } else {
            val paiseStr = String.format(Locale.US, "%02d", paise)
            "${sign}₹$groupedRupees.$paiseStr"
        }
    }

    private fun groupIndianDigits(digits: String): String {
        if (digits.length <= 3) return digits
        val lastThree = digits.takeLast(3)
        val remaining = digits.dropLast(3)
        val groupedPrefix = buildString {
            var i = remaining.length
            val chunks = mutableListOf<String>()
            while (i > 0) {
                val start = (i - 2).coerceAtLeast(0)
                chunks.add(remaining.substring(start, i))
                i = start
            }
            chunks.reversed().forEachIndexed { idx, chunk ->
                if (idx > 0) append(',')
                append(chunk)
            }
        }
        return "$groupedPrefix,$lastThree"
    }
}
