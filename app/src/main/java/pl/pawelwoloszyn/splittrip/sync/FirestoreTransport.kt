package pl.pawelwoloszyn.splittrip.sync

import java.io.IOException

/**
 * Wymiana przez bazę w internecie zamiast bezpośrednio z drugim telefonem.
 * Dla SyncService wygląda jak telefon, który zna wszystkie wysłane dotąd wpisy:
 * na Hello odpowiada ofertą z bazy, a wpisy z Events do niej dopisuje.
 */
class FirestoreTransport(
    private val tripId: String,
    private val cipher: EventCipher,
    private val store: EventStore
) : SyncTransport {

    private var answer: SyncMessage? = null

    override suspend fun send(message: SyncMessage) {
        answer = when (message) {
            is SyncMessage.Hello -> offer(message.knownEventIds.toSet())
            is SyncMessage.Events -> {
                if (message.events.isNotEmpty()) {
                    store.add(message.events.associate { it.id to cipher.encrypt(it) })
                }
                SyncMessage.Done
            }
            else -> null
        }
    }

    override suspend fun receive(): SyncMessage =
        answer.also { answer = null } ?: throw IOException("Nie ma na co odpowiedzieć")

    private suspend fun offer(known: Set<String>): SyncMessage {
        val stored = store.load()
        // Nikt jeszcze nie wysłał tego wyjazdu, a pytający też go nie ma
        if (stored.isEmpty() && known.isEmpty()) return SyncMessage.Refused
        val missing = stored.filterKeys { it !in known }.map { (id, text) -> cipher.decrypt(id, text) }
        return SyncMessage.Offer(tripId, missing, stored.keys.toList())
    }
}
