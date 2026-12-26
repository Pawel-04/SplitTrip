package pl.pawelwoloszyn.splittrip.sync

/**
 * Otwarte połączenie z jednym telefonem. SyncService nie wie, co jest pod spodem,
 * więc sposób łączenia można wymienić bez zmian w scalaniu.
 * Zerwane połączenie zgłasza jako IOException.
 */
interface SyncTransport {
    suspend fun send(message: SyncMessage)

    /** Czeka na następną wiadomość od drugiego telefonu. */
    suspend fun receive(): SyncMessage
}
