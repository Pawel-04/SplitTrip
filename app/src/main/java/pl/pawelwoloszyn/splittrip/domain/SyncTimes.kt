package pl.pawelwoloszyn.splittrip.domain

/** Kiedy ostatnio udało się zsynchronizować wyjazd (czas w milisekundach); null, gdy nigdy. */
interface SyncTimes {
    fun lastSync(tripId: String): Long?
    fun setLastSync(tripId: String, time: Long)
}
