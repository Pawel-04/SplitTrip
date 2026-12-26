package pl.pawelwoloszyn.splittrip.sync

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import pl.pawelwoloszyn.splittrip.domain.EventJson
import pl.pawelwoloszyn.splittrip.domain.LogEvent

/** Wiadomości, które wymieniają telefony. Przesyłane jako JSON, pole "type" mówi, która to klasa. */
@Serializable
sealed interface SyncMessage {

    /** Pierwsza wiadomość: kod zaproszenia i id wpisów, które już mam (pusto, gdy dopiero dołączam). */
    @Serializable
    @SerialName("hello")
    data class Hello(val inviteCode: String, val knownEventIds: List<String>) : SyncMessage

    /** Odpowiedź: wpisy, których Ci brakuje, i lista wszystkich, które ja mam. */
    @Serializable
    @SerialName("offer")
    data class Offer(
        val tripId: String,
        val events: List<LogEvent>,
        val knownEventIds: List<String>
    ) : SyncMessage

    /** Wpisy, których brakowało drugiej stronie. */
    @Serializable
    @SerialName("events")
    data class Events(val events: List<LogEvent>) : SyncMessage

    /** Potwierdzenie, że druga strona wszystko zapisała. */
    @Serializable
    @SerialName("done")
    data object Done : SyncMessage

    /** Odmowa: na tym telefonie nie ma wyjazdu z takim kodem. */
    @Serializable
    @SerialName("refused")
    data object Refused : SyncMessage
}

fun SyncMessage.toJson(): String = EventJson.encodeToString(SyncMessage.serializer(), this)

fun parseSyncMessage(json: String): SyncMessage =
    EventJson.decodeFromString(SyncMessage.serializer(), json)
