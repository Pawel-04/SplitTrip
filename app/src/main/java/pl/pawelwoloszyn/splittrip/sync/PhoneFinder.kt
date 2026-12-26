package pl.pawelwoloszyn.splittrip.sync

/** Połączenie z drugim telefonem. isCaller mówi, która strona zaczyna rozmowę. */
class PhoneLink(val transport: SyncTransport, val isCaller: Boolean)

/** Nie udało się połączyć; message to gotowy tekst dla użytkownika. */
class NoPhoneException(override val message: String) : Exception(message)

/** Szuka telefonu w pobliżu. Interfejs, żeby ViewModele dało się testować bez Bluetootha. */
interface PhoneFinder {
    /**
     * Łączy się z telefonem, wykonuje [talk] i zawsze się rozłącza.
     * tripId == null: dopiero dołączam, więc łączę się z dowolnym telefonem ze SplitTrip.
     */
    suspend fun <T> withPhone(tripId: String?, talk: suspend (PhoneLink) -> T): T

    /** Sam nikogo nie szuka, tylko czeka bez limitu czasu, aż ktoś się połączy, np. dołączający. */
    suspend fun <T> waitForPhone(tripId: String, talk: suspend (PhoneLink) -> T): T
}
