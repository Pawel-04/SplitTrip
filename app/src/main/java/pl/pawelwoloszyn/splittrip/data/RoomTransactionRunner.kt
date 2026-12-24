package pl.pawelwoloszyn.splittrip.data

import androidx.room.withTransaction

/** Prawdziwa transakcja Room */
class RoomTransactionRunner(private val db: AppDatabase) : TransactionRunner {
    override suspend fun run(block: suspend () -> Unit) {
        db.withTransaction { block() }
    }
}