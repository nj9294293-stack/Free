package com.example.domain

import com.example.data.local.InstallmentEntity
import com.example.data.local.LoanEntity
import com.example.data.local.LoanWithInstallments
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
 * Editable draft row used inside the Add / Edit Loan form for Custom/Variable EMI schedules.
 */
data class DraftInstallment(
    val installmentNumber: Int,
    val dueDate: String,
    val amountText: String,
    val isPaid: Boolean = false,
    val paidDate: String? = null
)

/**
 * Presentation model combining a [LoanEntity] and its [InstallmentEntity] schedule
 * with computed current-month due info, progress, and exact remaining balance.
 */
data class LoanUiItem(
    val entity: LoanEntity,
    val profileName: String = "Profile 1",
    val installments: List<InstallmentEntity>,
    val status: LoanMonthStatus,
    val isCompleted: Boolean,
    val isPaidThisMonth: Boolean,
    val isPendingThisMonth: Boolean,
    val paidInstallmentsCount: Int,
    val totalInstallmentsCount: Int,
    val remainingInstallments: Int,
    val progressFraction: Float,
    val paidAmountEstimate: Double,
    val remainingBalanceEstimate: Double,
    val totalLoanValue: Double,
    /**
     * The installment highlighted on the Loan Card:
     * 1) Earliest unpaid installment due in the current month, OR
     * 2) Latest paid installment due in the current month, OR
     * 3) Earliest unpaid installment overall (overdue/upcoming), OR
     * 4) Final installment (for completed loans).
     */
    val highlightInstallment: InstallmentEntity?,
    /** Specific installment to mark paid when tapping "Mark Paid" on the card. */
    val actionablePendingInstallment: InstallmentEntity?,
    /** Specific installment to revert when tapping "Undo / Mark Pending" on the card. */
    val actionableUndoInstallment: InstallmentEntity?,
    val pendingThisMonthAmount: Double,
    val paidThisMonthAmount: Double
) {
    val canMarkPaid: Boolean get() = actionablePendingInstallment != null
    val canUndoPaid: Boolean get() = actionablePendingInstallment == null && actionableUndoInstallment != null
}

/**
 * Aggregated monthly summary displayed in the top hero banner.
 * Sums exact individual installment amounts whose dueDate falls in [yearMonth].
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
 * Single installment paired with parent loan metadata for rendering inside
 * the selected-month due list and the expandable Monthly Forecast cards.
 */
data class ScheduledInstallmentEntry(
    val loanId: Long,
    val loanName: String,
    val profileId: Long = LoanEntity.DEFAULT_PROFILE_1_ID,
    val profileName: String = "Profile 1",
    val isCustomSchedule: Boolean,
    val installment: InstallmentEntity
)

/**
 * Aggregated monthly forecast group covering all scheduled installments
 * whose `dueDate` falls in [yearMonth].
 */
data class MonthlyForecastGroup(
    val yearMonth: String,
    val monthLabel: String,
    val totalPayable: Double,
    val paidAmount: Double,
    val pendingAmount: Double,
    val totalInstallments: Int,
    val paidCount: Int,
    val pendingCount: Int,
    val entries: List<ScheduledInstallmentEntry>
) {
    val isAllPaid: Boolean get() = totalInstallments > 0 && pendingCount == 0
    val isPartiallyPaid: Boolean get() = paidCount > 0 && pendingCount > 0
}

/**
 * Domain calculation utilities for Fixed and Custom/Variable EMI schedules.
 */
object LoanCalculator {

    /**
     * Generates a fixed-amount monthly installment schedule starting on [startDateIso].
     */
    fun generateFixedInstallments(
        loanId: Long = 0L,
        startDateIso: String,
        preferredDay: Int,
        totalInstallments: Int,
        fixedAmount: Double,
        alreadyPaidCount: Int,
        todayIso: String = CalendarDateHelper.todayIso()
    ): List<InstallmentEntity> {
        val safeTotal = totalInstallments.coerceAtLeast(1)
        val safePaid = alreadyPaidCount.coerceIn(0, safeTotal)
        val safeDay = preferredDay.coerceIn(1, 31)
        val normalizedStart = CalendarDateHelper.normalizeOrDefaultStartIso(startDateIso, safeDay)

        return List(safeTotal) { idx ->
            val dueDate = CalendarDateHelper.addMonthsToIsoDate(
                startIsoDate = normalizedStart,
                monthsToAdd = idx,
                preferredDay = safeDay
            )
            val isPaid = idx < safePaid
            InstallmentEntity(
                id = 0L,
                loanId = loanId,
                installmentNumber = idx + 1,
                dueDate = dueDate,
                amount = fixedAmount,
                isPaid = isPaid,
                paidDate = if (isPaid) todayIso else null
            )
        }
    }

    /**
     * Ensures any [LoanWithInstallments] has usable installment rows (defensive fallback
     * if a legacy record has no rows yet).
     */
    fun resolveInstallments(record: LoanWithInstallments): List<InstallmentEntity> {
        val existing = record.sortedInstallments
        if (existing.isNotEmpty()) return existing

        val loan = record.loan
        val fallbackStart = CalendarDateHelper.normalizeOrDefaultStartIso(
            rawStart = loan.startDate,
            preferredDay = loan.dueDay
        )
        return generateFixedInstallments(
            loanId = loan.id,
            startDateIso = fallbackStart,
            preferredDay = loan.dueDay,
            totalInstallments = loan.totalInstallments,
            fixedAmount = loan.emiAmount,
            alreadyPaidCount = loan.paidInstallments
        )
    }

    fun toUiItem(
        record: LoanWithInstallments,
        currentYearMonth: String,
        profileName: String = "Profile 1"
    ): LoanUiItem {
        val loan = record.loan
        val installments = resolveInstallments(record)
        val totalCount = installments.size.coerceAtLeast(1)
        val paidCount = installments.count { it.isPaid }
        val remainingCount = (totalCount - paidCount).coerceAtLeast(0)
        val isCompleted = paidCount >= totalCount

        val thisMonthInstallments = installments.filter {
            CalendarDateHelper.yearMonthOf(it.dueDate) == currentYearMonth
        }
        val pendingThisMonthList = thisMonthInstallments.filter { !it.isPaid }
        val paidThisMonthList = thisMonthInstallments.filter { it.isPaid }

        val pendingThisMonthAmount = pendingThisMonthList.sumOf { it.amount }
        val paidThisMonthAmount = paidThisMonthList.sumOf { it.amount }

        val isPendingThisMonth = pendingThisMonthList.isNotEmpty()
        val isPaidThisMonth = !isPendingThisMonth && paidThisMonthList.isNotEmpty()

        val status = when {
            isCompleted -> LoanMonthStatus.COMPLETED
            isPendingThisMonth -> LoanMonthStatus.PENDING
            isPaidThisMonth -> LoanMonthStatus.PAID_THIS_MONTH
            else -> LoanMonthStatus.PENDING
        }

        val nextUnpaidOverall = installments.firstOrNull { !it.isPaid }
        val actionablePending = pendingThisMonthList.firstOrNull() ?: nextUnpaidOverall
        val actionableUndo = paidThisMonthList.lastOrNull()

        val highlightInstallment = when {
            pendingThisMonthList.isNotEmpty() -> pendingThisMonthList.first()
            paidThisMonthList.isNotEmpty() -> paidThisMonthList.last()
            nextUnpaidOverall != null -> nextUnpaidOverall
            else -> installments.lastOrNull()
        }

        val paidTotal = installments.filter { it.isPaid }.sumOf { it.amount }
        val remainingTotal = installments.filter { !it.isPaid }.sumOf { it.amount }
        val totalLoanValue = installments.sumOf { it.amount }

        return LoanUiItem(
            entity = loan,
            profileName = profileName,
            installments = installments,
            status = status,
            isCompleted = isCompleted,
            isPaidThisMonth = isPaidThisMonth,
            isPendingThisMonth = isPendingThisMonth,
            paidInstallmentsCount = paidCount,
            totalInstallmentsCount = totalCount,
            remainingInstallments = remainingCount,
            progressFraction = (paidCount.toFloat() / totalCount.toFloat()).coerceIn(0f, 1f),
            paidAmountEstimate = paidTotal,
            remainingBalanceEstimate = remainingTotal,
            totalLoanValue = totalLoanValue,
            highlightInstallment = highlightInstallment,
            actionablePendingInstallment = actionablePending,
            actionableUndoInstallment = actionableUndo,
            pendingThisMonthAmount = pendingThisMonthAmount,
            paidThisMonthAmount = paidThisMonthAmount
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

            pendingTotal += item.pendingThisMonthAmount
            paidThisMonthTotal += item.paidThisMonthAmount

            if (item.isPendingThisMonth) {
                pendingCount++
            } else if (item.isPaidThisMonth) {
                paidCount++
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

        return filtered.sortedWith(
            compareBy<LoanUiItem> {
                when {
                    it.isPendingThisMonth -> 0
                    !it.isCompleted && !it.isPaidThisMonth -> 1
                    it.isPaidThisMonth && !it.isCompleted -> 2
                    else -> 3
                }
            }.thenBy { it.highlightInstallment?.dueDate ?: "9999-12-31" }
                .thenBy { it.entity.name.lowercase(Locale.ROOT) }
        )
    }

    /**
     * Returns all individual installments (across Fixed and Custom loans) whose
     * `dueDate` falls in [yearMonth], ordered chronologically by due date.
     */
    fun installmentsForMonth(
        items: List<LoanUiItem>,
        yearMonth: String
    ): List<ScheduledInstallmentEntry> {
        return items.flatMap { item ->
            item.installments
                .filter { CalendarDateHelper.yearMonthOf(it.dueDate) == yearMonth }
                .map { inst ->
                    ScheduledInstallmentEntry(
                        loanId = item.entity.id,
                        loanName = item.entity.name,
                        profileId = item.entity.profileId,
                        profileName = item.profileName,
                        isCustomSchedule = item.entity.isCustomSchedule,
                        installment = inst
                    )
                }
        }.sortedWith(
            compareBy<ScheduledInstallmentEntry> { it.installment.isPaid }
                .thenBy { it.installment.dueDate }
                .thenBy { it.loanName.lowercase(Locale.ROOT) }
                .thenBy { it.installment.installmentNumber }
        )
    }

    /**
     * Groups all scheduled installments across every loan by `YearMonth` ("YYYY-MM"),
     * skipping empty months and computing exact total, paid, and pending amounts.
     */
    fun buildMonthlyForecast(items: List<LoanUiItem>): List<MonthlyForecastGroup> {
        val grouped = items.flatMap { item ->
            item.installments.mapNotNull { inst ->
                val ym = CalendarDateHelper.yearMonthOf(inst.dueDate)
                if (ym.isBlank()) {
                    null
                } else {
                    ym to ScheduledInstallmentEntry(
                        loanId = item.entity.id,
                        loanName = item.entity.name,
                        profileId = item.entity.profileId,
                        profileName = item.profileName,
                        isCustomSchedule = item.entity.isCustomSchedule,
                        installment = inst
                    )
                }
            }
        }.groupBy(keySelector = { it.first }, valueTransform = { it.second })

        return grouped.keys.sorted().map { ym ->
            val entries = grouped[ym].orEmpty().sortedWith(
                compareBy<ScheduledInstallmentEntry> { it.installment.dueDate }
                    .thenBy { it.loanName.lowercase(Locale.ROOT) }
                    .thenBy { it.installment.installmentNumber }
            )
            val paidAmount = entries.filter { it.installment.isPaid }.sumOf { it.installment.amount }
            val pendingAmount = entries.filter { !it.installment.isPaid }.sumOf { it.installment.amount }
            val paidCount = entries.count { it.installment.isPaid }
            val pendingCount = entries.count { !it.installment.isPaid }

            MonthlyForecastGroup(
                yearMonth = ym,
                monthLabel = CalendarDateHelper.formatMonthYearLabel(ym),
                totalPayable = paidAmount + pendingAmount,
                paidAmount = paidAmount,
                pendingAmount = pendingAmount,
                totalInstallments = entries.size,
                paidCount = paidCount,
                pendingCount = pendingCount,
                entries = entries
            )
        }
    }
}

/**
 * Calendar and ISO-8601 date helpers compatible with minSdk 24.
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

    /**
     * Shifts a `"YYYY-MM"` key backward or forward by [monthsDelta] months.
     */
    fun shiftYearMonth(yearMonth: String, monthsDelta: Int): String {
        val parts = yearMonth.split("-")
        val baseYear = parts.getOrNull(0)?.toIntOrNull()
            ?: Calendar.getInstance().get(Calendar.YEAR)
        val baseMonth = parts.getOrNull(1)?.toIntOrNull()
            ?: (Calendar.getInstance().get(Calendar.MONTH) + 1)
        val totalMonths = (baseYear * 12 + (baseMonth - 1)) + monthsDelta
        val targetYear = Math.floorDiv(totalMonths, 12)
        val targetMonth = Math.floorMod(totalMonths, 12) + 1
        return String.format(Locale.US, "%04d-%02d", targetYear, targetMonth)
    }

    fun todayIso(calendar: Calendar = Calendar.getInstance()): String {
        val year = calendar.get(Calendar.YEAR)
        val month = calendar.get(Calendar.MONTH) + 1
        val day = calendar.get(Calendar.DAY_OF_MONTH)
        return String.format(Locale.US, "%04d-%02d-%02d", year, month, day)
    }

    fun buildIsoDate(year: Int, monthOneBased: Int, day: Int): String {
        val clampedMonth = monthOneBased.coerceIn(1, 12)
        val cal = Calendar.getInstance().apply {
            clear()
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, clampedMonth - 1)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        val maxDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val clampedDay = day.coerceIn(1, maxDay)
        return String.format(Locale.US, "%04d-%02d-%02d", year, clampedMonth, clampedDay)
    }

    fun addMonthsToIsoDate(
        startIsoDate: String,
        monthsToAdd: Int,
        preferredDay: Int? = null
    ): String {
        val parsed = parseIsoDateParts(startIsoDate)
        val baseYear = parsed?.first ?: Calendar.getInstance().get(Calendar.YEAR)
        val baseMonth = parsed?.second ?: (Calendar.getInstance().get(Calendar.MONTH) + 1)
        val baseDay = preferredDay ?: parsed?.third ?: Calendar.getInstance().get(Calendar.DAY_OF_MONTH)

        val totalMonths = (baseYear * 12 + (baseMonth - 1)) + monthsToAdd
        val targetYear = Math.floorDiv(totalMonths, 12)
        val targetMonth = Math.floorMod(totalMonths, 12) + 1
        return buildIsoDate(targetYear, targetMonth, baseDay)
    }

    fun yearMonthOf(isoDate: String): String {
        val parts = parseIsoDateParts(isoDate) ?: return ""
        return String.format(Locale.US, "%04d-%02d", parts.first, parts.second)
    }

    fun dayOfIsoDate(isoDate: String): Int? = parseIsoDateParts(isoDate)?.third

    fun isValidIsoDate(value: String): Boolean {
        val parts = value.trim().split("-")
        if (parts.size != 3) return false
        val year = parts[0].toIntOrNull() ?: return false
        val month = parts[1].toIntOrNull() ?: return false
        val day = parts[2].toIntOrNull() ?: return false
        if (year !in 2000..2100 || month !in 1..12) return false
        val cal = Calendar.getInstance().apply {
            clear()
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month - 1)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        return day in 1..cal.getActualMaximum(Calendar.DAY_OF_MONTH)
    }

    fun parseIsoDateParts(isoDate: String): Triple<Int, Int, Int>? {
        val parts = isoDate.trim().split("-")
        if (parts.size != 3) return null
        val year = parts[0].toIntOrNull() ?: return null
        val month = parts[1].toIntOrNull() ?: return null
        val day = parts[2].toIntOrNull() ?: return null
        if (year !in 1970..2200 || month !in 1..12 || day !in 1..31) return null
        return Triple(year, month, day)
    }

    fun isoDateToUtcMillis(isoDate: String): Long? {
        val parts = parseIsoDateParts(isoDate) ?: return null
        val cal = Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(Calendar.YEAR, parts.first)
            set(Calendar.MONTH, parts.second - 1)
            set(Calendar.DAY_OF_MONTH, parts.third)
        }
        return cal.timeInMillis
    }

    fun utcMillisToIsoDate(utcMillis: Long): String {
        val cal = Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
            timeInMillis = utcMillis
        }
        return buildIsoDate(
            year = cal.get(Calendar.YEAR),
            monthOneBased = cal.get(Calendar.MONTH) + 1,
            day = cal.get(Calendar.DAY_OF_MONTH)
        )
    }

    /**
     * Converts a legacy start date string (like "Jan 2026"), ISO date ("2026-01-05"),
     * or empty string into a clean ISO start date anchored on [preferredDay].
     */
    fun normalizeOrDefaultStartIso(
        rawStart: String,
        preferredDay: Int,
        fallbackCalendar: Calendar = Calendar.getInstance()
    ): String {
        val trimmed = rawStart.trim()
        if (isValidIsoDate(trimmed)) {
            return trimmed
        }
        // Try parsing "MMM yyyy" (e.g., "Jan 2026")
        val tokens = trimmed.split(" ").filter { it.isNotBlank() }
        if (tokens.size == 2) {
            val monthIdx = shortMonthNames.indexOfFirst { it.equals(tokens[0], ignoreCase = true) }
                .takeIf { it >= 0 }
                ?: monthNames.indexOfFirst { it.equals(tokens[0], ignoreCase = true) }
            val year = tokens[1].toIntOrNull()
            if (monthIdx >= 0 && year != null && year in 2000..2100) {
                return buildIsoDate(year, monthIdx + 1, preferredDay)
            }
        }
        return buildIsoDate(
            year = fallbackCalendar.get(Calendar.YEAR),
            monthOneBased = fallbackCalendar.get(Calendar.MONTH) + 1,
            day = preferredDay
        )
    }

    fun formatDisplayDate(isoDate: String): String {
        val parts = parseIsoDateParts(isoDate) ?: return isoDate
        val shortMonth = shortMonthNames[(parts.second - 1).coerceIn(0, 11)]
        return "${parts.third} $shortMonth ${parts.first}"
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
