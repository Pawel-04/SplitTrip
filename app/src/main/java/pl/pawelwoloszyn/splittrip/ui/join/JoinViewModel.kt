package pl.pawelwoloszyn.splittrip.ui.join

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import pl.pawelwoloszyn.splittrip.domain.Invitation
import pl.pawelwoloszyn.splittrip.domain.Participant
import pl.pawelwoloszyn.splittrip.domain.SyncTimes
import pl.pawelwoloszyn.splittrip.domain.Trip
import pl.pawelwoloszyn.splittrip.domain.UserIdentity
import pl.pawelwoloszyn.splittrip.logic.TripService
import pl.pawelwoloszyn.splittrip.sync.NoPhoneException
import pl.pawelwoloszyn.splittrip.sync.OnlineSync
import pl.pawelwoloszyn.splittrip.sync.PhoneFinder
import pl.pawelwoloszyn.splittrip.sync.SyncResult
import pl.pawelwoloszyn.splittrip.sync.SyncService
import pl.pawelwoloszyn.splittrip.sync.SyncTransport
import pl.pawelwoloszyn.splittrip.ui.common.NEARBY_DENIED

/** Organizator dopisał wcześniej osobę o tej samej nazwie. Pytamy, czy to ja. */
data class SamePerson(val tripId: String, val participant: Participant)

data class JoinUiState(
    val code: String = "",
    /** Pełne zaproszenie z kodu QR albo z wiadomości; bez niego dołączymy tylko w pobliżu. */
    val invitation: Invitation? = null,
    val name: String = "",
    val codeError: String? = null,
    val nameError: String? = null,
    /** Błąd szukania telefonu, niezwiązany z żadnym polem. */
    val error: String? = null,
    val saving: Boolean = false,
    /** true: trwa pobieranie przez internet, a nie szukanie w pobliżu. */
    val online: Boolean = false,
    /** true: ekran ma zapytać o zgody dla Nearby. */
    val askPermission: Boolean = false,
    val samePerson: SamePerson? = null,
    val joinedTripId: String? = null
)

/** FR-03: dołączenie do wyjazdu po kodzie wpisanym albo zeskanowanym. */
class JoinViewModel(
    private val tripService: TripService,
    private val identity: UserIdentity,
    private val syncService: SyncService,
    private val phoneFinder: PhoneFinder,
    private val onlineSync: OnlineSync,
    private val syncTimes: SyncTimes
) : ViewModel() {

    private val _state = MutableStateFlow(JoinUiState(name = identity.displayName))
    val state: StateFlow<JoinUiState> = _state.asStateFlow()

    /** Przyjmuje wpisywany kod, zeskanowany QR albo całą wklejoną wiadomość z zaproszeniem. */
    fun onCodeChange(value: String) {
        val invitation = Invitation.find(value)
        _state.update {
            it.copy(
                code = invitation?.code ?: value.uppercase(), // „split-4f7k” też ma działać
                invitation = invitation,
                codeError = null,
                error = null
            )
        }
    }

    fun onNameChange(value: String) = _state.update { it.copy(name = value, nameError = null) }

    fun join() {
        val form = _state.value
        if (form.saving) return
        val codeError = if (!codePattern.matches(code)) "Kod wygląda tak: SPLIT-4F7K" else null
        val nameError = if (name.isEmpty()) "Podaj swoją nazwę" else null
        if (codeError != null || nameError != null) {
            _state.update { it.copy(codeError = codeError, nameError = nameError) }
            return
        }

        onlineError = null
        _state.update { it.copy(saving = true, error = null) }
        viewModelScope.launch {
            val trip = tripService.getTrips().firstOrNull {
                if (form.invitation != null) it.id == form.invitation.tripId else it.inviteCode == code
            }
            when {
                trip != null -> enter(trip)
                form.invitation != null && onlineSync.isOnline() -> downloadOnline(form.invitation)
                else -> askForNearby()
            }
        }
    }

    /** Szukanie w pobliżu zacznie się w onPermission, gdy ekran sprawdzi zgody. */
    private fun askForNearby() = _state.update { it.copy(askPermission = true) }

    /** Dlaczego nie udało się przez internet; pokazywane, gdy w pobliżu też się nie uda. */
    private var onlineError: String? = null

    /** Gdy przez internet się nie uda, próbujemy jeszcze w pobliżu. */
    private suspend fun downloadOnline(invitation: Invitation) {
        _state.update { it.copy(online = true) }
        val transport = onlineSync.transport(invitation.tripId)
        val result = syncService.synchronize(invitation.code, transport)
        _state.update { it.copy(online = false) }
        onlineError = when (result) {
            is SyncResult.Success -> return enterDownloaded(result.tripId, transport)
            SyncResult.Refused ->
                "Tego wyjazdu nie ma jeszcze w internecie. Osoba zapraszająca musi mieć internet " +
                    "i otworzyć ekran „Zaproś uczestników”."
            is SyncResult.Failed -> "Przez internet się nie udało. ${result.reason}."
        }
        askForNearby()
    }

    private fun withOnlineError(message: String) = listOfNotNull(onlineError, message).joinToString("\n\n")

    /** Dołącza do pobranego wyjazdu i tym samym połączeniem odsyła siebie. */
    private suspend fun enterDownloaded(tripId: String, transport: SyncTransport) {
        syncTimes.setLastSync(tripId, System.currentTimeMillis())
        val trip = checkNotNull(tripService.getTrip(tripId))
        // Gdyby drugie wysłanie się nie udało, wpis pójdzie przy następnej synchronizacji.
        if (enter(trip)) syncService.synchronize(trip.inviteCode, transport)
    }

    fun onPermission(granted: Boolean) {
        _state.update { it.copy(askPermission = false) }
        if (granted) {
            viewModelScope.launch { download() }
        } else {
            _state.update { it.copy(saving = false, error = withOnlineError(NEARBY_DENIED)) }
        }
    }

    /** Pobiera wyjazd z telefonu w pobliżu. */
    private suspend fun download() {
        try {
            phoneFinder.withPhone(tripId = null) { link ->
                when (val result = syncService.synchronize(code, link.transport)) {
                    is SyncResult.Success -> enterDownloaded(result.tripId, link.transport)
                    SyncResult.Refused -> _state.update {
                        it.copy(saving = false, codeError = "Telefon w pobliżu nie zna tego kodu")
                    }
                    is SyncResult.Failed -> _state.update {
                        it.copy(saving = false, error = withOnlineError("${result.reason}. Spróbuj ponownie"))
                    }
                }
            }
        } catch (e: NoPhoneException) {
            _state.update { it.copy(saving = false, error = withOnlineError(e.message)) }
        }
    }

    /** Dopisuje mnie do wyjazdu, który jest już na tym telefonie. Zwraca true, gdy powstała nowa osoba. */
    private suspend fun enter(trip: Trip): Boolean {
        val sameName = trip.participants.firstOrNull { it.displayName.equals(name, ignoreCase = true) }
        when {
            identity.participantIn(trip.id) != null ->
                _state.update { it.copy(saving = false, codeError = "Już należysz do wyjazdu „${trip.name}”") }
            sameName != null && !sameName.isOrganizer ->
                _state.update { it.copy(saving = false, samePerson = SamePerson(trip.id, sameName)) }
            sameName != null ->
                _state.update { it.copy(saving = false, nameError = "Taka osoba już jest w tym wyjeździe") }
            trip.isClosed() ->
                _state.update { it.copy(saving = false, codeError = "Ten wyjazd jest zamknięty") }
            else -> {
                finish(trip.id, tripService.joinTrip(trip.inviteCode, name))
                return true
            }
        }
        return false
    }

    /** Odpowiedź na „To Ty?”. */
    fun onSamePerson(itsMe: Boolean) {
        val same = _state.value.samePerson ?: return
        _state.update { it.copy(samePerson = null) }
        if (itsMe) {
            finish(same.tripId, same.participant)
        } else {
            _state.update { it.copy(nameError = "Wpisz inną nazwę, np. z nazwiskiem") }
        }
    }

    private fun finish(tripId: String, me: Participant) {
        identity.displayName = me.displayName
        identity.setParticipantIn(tripId, me.id)
        _state.update { it.copy(joinedTripId = tripId) }
    }

    private val code get() = _state.value.code.trim()
    private val name get() = _state.value.name.trim()

    private companion object {
        val codePattern = Regex("SPLIT-[A-Z0-9]{4}")
    }
}
