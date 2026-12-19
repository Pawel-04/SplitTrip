package pl.pawelwoloszyn.splittrip.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert

@Dao
abstract class TripDao {

    // ---------- zapis ----------

    /** Upsert = INSERT albo UPDATE. Nie kasuje wiersza, więc CASCADE nie usunie dziennika. */
    @Upsert
    abstract suspend fun upsertTrip(trip: TripEntity)

    @Insert
    abstract suspend fun insertParticipants(participants: List<ParticipantEntity>)

    @Insert
    abstract suspend fun insertExpenses(expenses: List<ExpenseEntity>)

    @Insert
    abstract suspend fun insertShares(shares: List<ShareEntity>)

    @Insert
    abstract suspend fun insertPayments(payments: List<PaymentEntity>)

    @Query("DELETE FROM participants WHERE tripId = :tripId")
    abstract suspend fun deleteParticipants(tripId: String)

    /** Udziały znikają razem z wydatkami (CASCADE na shares). */
    @Query("DELETE FROM expenses WHERE tripId = :tripId")
    abstract suspend fun deleteExpenses(tripId: String)

    @Query("DELETE FROM payments WHERE tripId = :tripId")
    abstract suspend fun deletePayments(tripId: String)

    /** Cały wyjazd w jednej transakcji: albo wszystko, albo nic. */
    @Transaction
    open suspend fun saveTripRows(rows: TripRows) {
        val tripId = rows.trip.id
        upsertTrip(rows.trip)
        deleteExpenses(tripId)
        deletePayments(tripId)
        deleteParticipants(tripId)
        insertParticipants(rows.participants)
        insertExpenses(rows.expenses)
        insertShares(rows.shares)
        insertPayments(rows.payments)
    }

    /** Upsert wydatku nie kasuje wiersza, więc kaskada nie rusza udziałów; wymieniamy je sami. */
    @Upsert
    abstract suspend fun upsertExpense(expense: ExpenseEntity)

    @Query("DELETE FROM shares WHERE expenseId = :expenseId")
    abstract suspend fun deleteShares(expenseId: String)

    @Transaction
    open suspend fun saveExpenseRows(expense: ExpenseEntity, shares: List<ShareEntity>) {
        upsertExpense(expense)
        deleteShares(expense.id)
        insertShares(shares)
    }

    // ---------- odczyt ----------

    @Query("SELECT * FROM trips WHERE id = :tripId")
    abstract suspend fun findTrip(tripId: String): TripEntity?

    @Query("SELECT * FROM trips ORDER BY startDate DESC")
    abstract suspend fun findAllTrips(): List<TripEntity>

    @Query("SELECT * FROM participants WHERE tripId = :tripId ORDER BY position")
    abstract suspend fun findParticipants(tripId: String): List<ParticipantEntity>

    @Query("SELECT * FROM expenses WHERE tripId = :tripId ORDER BY position")
    abstract suspend fun findExpenses(tripId: String): List<ExpenseEntity>

    @Query(
        "SELECT s.* FROM shares s JOIN expenses e ON e.id = s.expenseId " +
                "WHERE e.tripId = :tripId ORDER BY s.expenseId, s.position"
    )
    abstract suspend fun findShares(tripId: String): List<ShareEntity>

    @Query("SELECT * FROM payments WHERE tripId = :tripId ORDER BY position")
    abstract suspend fun findPayments(tripId: String): List<PaymentEntity>

    @Query("SELECT position FROM expenses WHERE id = :expenseId")
    abstract suspend fun findExpensePosition(expenseId: String): Int?

    @Query("SELECT COUNT(*) FROM expenses WHERE tripId = :tripId")
    abstract suspend fun countExpenses(tripId: String): Int

    /** Wszystkie wiersze wyjazdu albo null, gdy takiego wyjazdu nie ma. */
    @Transaction
    open suspend fun loadTripRows(tripId: String): TripRows? {
        val trip = findTrip(tripId) ?: return null
        return TripRows(
            trip = trip,
            participants = findParticipants(tripId),
            expenses = findExpenses(tripId),
            shares = findShares(tripId),
            payments = findPayments(tripId)
        )
    }
}