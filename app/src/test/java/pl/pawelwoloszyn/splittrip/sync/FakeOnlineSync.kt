package pl.pawelwoloszyn.splittrip.sync

import java.io.IOException

/** Udaje bazę w internecie. Trzyma zaszyfrowane wpisy tak jak prawdziwa: osobno dla każdego wyjazdu. */
class FakeOnlineSync(isOnline: Boolean) : OnlineSync {
    var online = isOnline

    /** true: telefon myśli, że ma internet, ale każde zapytanie się nie udaje. */
    var broken = false

    val rooms = mutableMapOf<String, MutableMap<String, String>>()

    override fun isOnline() = online

    override fun transport(tripId: String): SyncTransport {
        val cipher = EventCipher(tripId)
        val room = rooms.getOrPut(cipher.roomName) { linkedMapOf() }
        return FirestoreTransport(tripId, cipher, object : EventStore {
            override suspend fun load(): Map<String, String> = checked { room.toMap() }
            override suspend fun add(events: Map<String, String>) = checked {
                check(events.keys.none { it in room }) { "Wpisów w bazie nie można nadpisywać" }
                room.putAll(events)
            }
        })
    }

    private fun <T> checked(action: () -> T): T = if (broken) throw IOException("brak sieci") else action()
}
