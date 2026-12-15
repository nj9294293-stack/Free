package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Room Entity representing a single Loan / EMI record stored locally on the device.
 *
 * Monthly payment status is automatically derived by comparing [lastPaidYearMonth]
 * (formatted as "YYYY-MM") against the current calendar month. When a new calendar
 * month starts, any active loan automatically returns to Pending status while
 * preserving its cumulative [paidInstallments] count.
 */
@Entity(tableName = "loans")
data class LoanEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val name: String,
    val emiAmount: Double,
    val dueDay: Int,
    val totalInstallments: Int,
    val paidInstallments: Int = 0,
    val startDate: String = "",
    val notes: String = "",
    val lastPaidYearMonth: String? = null,
    val previousPaidYearMonth: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)
