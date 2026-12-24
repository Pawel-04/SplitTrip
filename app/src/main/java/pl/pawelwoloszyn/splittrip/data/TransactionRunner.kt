package pl.pawelwoloszyn.splittrip.data

/** Wykonuje blok jako jedną transakcję bazy: zapisze się wszystko albo nic. */
interface TransactionRunner {
    suspend fun run(block: suspend () -> Unit)
}