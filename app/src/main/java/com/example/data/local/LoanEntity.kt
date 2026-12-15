package com.example.data.local

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

/**
 * Room Entity representing a Loan / EMI parent record stored locally on the device.
 *
 * Each loan owns a list of [InstallmentEntity] rows that define either a Fixed
 * monthly schedule (all rows share the same amount) or a Custom / Variable schedule
 * (each month can have a distinct amount and due date).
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
    val updatedAt: Long = System.currentTimeMillis(),
    val isCustomSchedule: Boolean = false
)

/**
 * Individual monthly installment linked to a parent [LoanEntity].
 *
 * Dates are stored in ISO-8601 format ("YYYY-MM-DD") for reliable sorting,
 * calendar-month filtering, and display formatting across all Android API levels.
 */
@Entity(
    tableName = "installments",
    foreignKeys = [
        ForeignKey(
            entity = LoanEntity::class,
            parentColumns = ["id"],
            childColumns = ["loanId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["loanId"])]
)
data class InstallmentEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val loanId: Long,
    val installmentNumber: Int,
    val dueDate: String,
    val amount: Double,
    val isPaid: Boolean = false,
    val paidDate: String? = null
)

/**
 * Room relational projection pairing a [LoanEntity] with all of its [InstallmentEntity] rows.
 */
data class LoanWithInstallments(
    @Embedded
    val loan: LoanEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "loanId"
    )
    val installments: List<InstallmentEntity>
) {
    val sortedInstallments: List<InstallmentEntity>
        get() = installments.sortedWith(
            compareBy<InstallmentEntity> { it.installmentNumber }.thenBy { it.dueDate }
        )
}
