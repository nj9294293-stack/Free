package com.example.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/**
 * Data Access Object for reactive and transactional Profile, Loan, and Installment
 * operations in Room.
 */
@Dao
interface LoanDao {

    // --- Profiles ---

    @Query("SELECT * FROM profiles ORDER BY id ASC")
    fun getAllProfiles(): Flow<List<ProfileEntity>>

    @Query("SELECT * FROM profiles ORDER BY id ASC")
    suspend fun getAllProfilesOnce(): List<ProfileEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertProfilesIgnore(profiles: List<ProfileEntity>)

    @Query("UPDATE profiles SET name = :name WHERE id = :id")
    suspend fun updateProfileName(id: Long, name: String)

    // --- Loans & Installments ---

    @Transaction
    @Query("SELECT * FROM loans ORDER BY dueDay ASC, createdAt DESC")
    fun getAllLoansWithInstallments(): Flow<List<LoanWithInstallments>>

    @Transaction
    @Query("SELECT * FROM loans ORDER BY dueDay ASC, createdAt DESC")
    suspend fun getAllLoansWithInstallmentsOnce(): List<LoanWithInstallments>

    @Transaction
    @Query("SELECT * FROM loans WHERE id = :loanId")
    fun observeLoanWithInstallments(loanId: Long): Flow<LoanWithInstallments?>

    @Transaction
    @Query("SELECT * FROM loans WHERE id = :loanId")
    suspend fun getLoanWithInstallmentsById(loanId: Long): LoanWithInstallments?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLoan(loan: LoanEntity): Long

    @Update
    suspend fun updateLoan(loan: LoanEntity)

    @Delete
    suspend fun deleteLoan(loan: LoanEntity)

    @Query("DELETE FROM loans")
    suspend fun deleteAllLoans()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertInstallments(installments: List<InstallmentEntity>)

    @Update
    suspend fun updateInstallment(installment: InstallmentEntity)

    @Query("DELETE FROM installments WHERE loanId = :loanId")
    suspend fun deleteInstallmentsForLoan(loanId: Long)

    @Query("SELECT * FROM installments WHERE loanId = :loanId ORDER BY installmentNumber ASC, dueDate ASC")
    suspend fun getInstallmentsForLoan(loanId: Long): List<InstallmentEntity>

    @Transaction
    suspend fun insertLoanWithInstallments(
        loan: LoanEntity,
        installments: List<InstallmentEntity>
    ): Long {
        val insertedId = insertLoan(loan)
        val boundInstallments = installments.mapIndexed { idx, inst ->
            inst.copy(
                id = 0L,
                loanId = insertedId,
                installmentNumber = idx + 1
            )
        }
        insertInstallments(boundInstallments)
        return insertedId
    }

    @Transaction
    suspend fun updateLoanWithInstallments(
        loan: LoanEntity,
        installments: List<InstallmentEntity>
    ) {
        updateLoan(loan)
        deleteInstallmentsForLoan(loan.id)
        val boundInstallments = installments.mapIndexed { idx, inst ->
            inst.copy(
                id = 0L,
                loanId = loan.id,
                installmentNumber = idx + 1
            )
        }
        insertInstallments(boundInstallments)
    }

    @Transaction
    suspend fun replaceAllLoansWithInstallments(
        entries: List<Pair<LoanEntity, List<InstallmentEntity>>>
    ) {
        deleteAllLoans()
        entries.forEach { (loan, installments) ->
            insertLoanWithInstallments(loan, installments)
        }
    }
}
