package pl.pawelwoloszyn.splittrip.ui.invite

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import pl.pawelwoloszyn.splittrip.domain.EventJson
import pl.pawelwoloszyn.splittrip.domain.EventType
import pl.pawelwoloszyn.splittrip.domain.Participant
import pl.pawelwoloszyn.splittrip.domain.ParticipantJoinedPayload
import pl.pawelwoloszyn.splittrip.domain.SyncTimes
import pl.pawelwoloszyn.splittrip.logic.TripService
import pl.pawelwoloszyn.splittrip.sync.NoPhoneException
import pl.pawelwoloszyn.splittrip.sync.PhoneFinder
import pl.pawelwoloszyn.splittrip.sync.SyncResult
import pl.pawelwoloszyn.splittrip.sync.SyncService
import pl.pawelwoloszyn.splittrip.ui.common.NEARBY_DENIED

data class InviteUiState(
    val tripName: String = "",
    val inviteCode: String = "",
    val closed: Boolean = false,
    val participants: List<Participant> = emptyList(),
    val newName: String = "",
    val nameError: String? = null,
    val saving: Boolean = false,
    /** true: telefon czeka na osoby, które dołączają kodem w pobliżu. */
    val waiting: Boolean = false,
    val nearbyError: String? = null,
    /** Komunikat na dole ekranu. */
    val message: String? = null
)

class InviteViewModel(
    private val tripId: String,
    private val tripService: TripService,
    private val syncService: SyncService,
    private val phoneFinder: PhoneFinder,
    private val syncTimes: SyncTimes
) : ViewModel() {

    private val _state = MutableStateFlow(InviteUiState())
    val state: StateFlow<InviteUiState> = _state.asStateFlow()

    fun load() {
        viewModelScope.launch { refresh() }
    }

    fun onNameChange(value: String) = _state.update { it.copy(newName = value, nameError = null) }

    /** Dodaje osobę na tym telefonie, np. kogoś, kto nie ma aplikacji. */
    fun addPerson() {
        val form = _state.value
        if (form.saving) return
        val name = form.newName.trim()
        val error = when {
            name.isEmpty() -> "Podaj nazwę osoby"
            form.participants.any { it.displayName.equals(name, ignoreCase = true) } ->
                "Taka osoba już jest na liście"
            else -> null
        }
        if (error != null) {
            _state.update { it.copy(nameError = error) }
            return
        }

        _state.update { it.copy(saving = true) }
        viewModelScope.launch {
            tripService.joinTrip(form.inviteCode, name)
            refresh()
            _state.update { it.copy(newName = "", saving = false) }
        }
    }

    // ---------- dołączanie w pobliżu ----------

    private var waitingJob: Job? = null

    /** Dopóki ekran jest otwarty, przyjmuje kolejne osoby, które wpisały albo zeskanowały kod. */
    fun startWaiting() {
        if (waitingJob?.isActive == true) return
        waitingJob = viewModelScope.launch {
            _state.update { it.copy(waiting = true, nearbyError = null) }
            try {
                while (true) {
                    onGuest(phoneFinder.waitForPhone(tripId) { link -> syncService.answer(link.transport) })
                }
            } catch (e: NoPhoneException) {
                _state.update { it.copy(waiting = false, nearbyError = e.message) }
            }
        }
    }

    fun stopWaiting() {
        waitingJob?.cancel()
        _state.update { it.copy(waiting = false) }
    }

    fun onPermission(granted: Boolean) {
        if (granted) startWaiting() else _state.update { it.copy(nearbyError = NEARBY_DENIED) }
    }

    fun onMessageShown() = _state.update { it.copy(message = null) }

    private suspend fun onGuest(result: SyncResult) {
        // Błąd pokazuje telefon, który dołącza. Tutaj po prostu czekamy dalej.
        if (result !is SyncResult.Success) return
        syncTimes.setLastSync(result.tripId, System.currentTimeMillis())
        refresh()
        val names = result.received
            .filter { it.type == EventType.PARTICIPANT_JOINED }
            .map { EventJson.decodeFromString<ParticipantJoinedPayload>(it.payload).displayName }
        val message =
            if (names.isEmpty()) "Zsynchronizowano z telefonem w pobliżu"
            else "Nowa osoba w wyjeździe: ${names.joinToString()}"
        _state.update { it.copy(message = message) }
    }

    private suspend fun refresh() {
        val trip = tripService.getTrip(tripId) ?: return
        _state.update {
            it.copy(
                tripName = trip.name,
                inviteCode = trip.inviteCode,
                closed = trip.isClosed(),
                participants = trip.participants
            )
        }
    }
}
