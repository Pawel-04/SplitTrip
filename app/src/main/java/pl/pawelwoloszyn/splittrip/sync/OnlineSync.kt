package pl.pawelwoloszyn.splittrip.sync

/** Synchronizacja przez internet. Interfejs, żeby ViewModele dało się testować bez sieci. */
interface OnlineSync {
    /** Czy telefon ma teraz działający internet. */
    fun isOnline(): Boolean

    fun transport(tripId: String): SyncTransport
}

/** Zaszyfrowane wpisy jednego wyjazdu w internecie: id wpisu i jego treść. Błędy zgłasza jako IOException. */
interface EventStore {
    suspend fun load(): Map<String, String>
    suspend fun add(events: Map<String, String>)
}
