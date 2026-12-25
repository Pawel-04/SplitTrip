package pl.pawelwoloszyn.splittrip.ui.join

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import pl.pawelwoloszyn.splittrip.domain.UserIdentity
import pl.pawelwoloszyn.splittrip.logic.TripService

data class JoinUiState(
    val code: String = "",
    val name: String = "",
    val codeError: String? = null,
    val nameError: String? = null,
    val saving: Boolean = false,
    val joinedTripId: String? = null
)

/** FR-03: dołączenie do wyjazdu po kodzie wpisanym albo zeskanowanym. */
class JoinViewModel(
    private val tripService: TripService,
    private val identity: UserIdentity
) : ViewModel() {

    private val _state = MutableStateFlow(JoinUiState(name = identity.displayName))
    val state: StateFlow<JoinUiState> = _state.asStateFlow()

    /** Wielkie litery od razu, żeby „split-4f7k” też działało. */
    fun onCodeChange(value: String) =
        _state.update { it.copy(code = value.uppercase(), codeError = null) }

    fun onNameChange(value: String) = _state.update { it.copy(name = value, nameError = null) }

    fun join() {
        val form = _state.value
        if (form.saving) return
        val code = form.code.trim()
        val name = form.name.trim()
        val codeError = if (!codePattern.matches(code)) "Kod wygląda tak: SPLIT-4F7K" else null
        val nameError = if (name.isEmpty()) "Podaj swoją nazwę" else null
        if (codeError != null || nameError != null) {
            _state.update { it.copy(codeError = codeError, nameError = nameError) }
            return
        }

        _state.update { it.copy(saving = true) }
        viewModelScope.launch {
            // Na razie szukamy na tym telefonie. Szukanie u innych dojdzie z synchronizacją Nearby.
            val trip = tripService.getTrips().firstOrNull { it.inviteCode == code }
            val error = when {
                trip == null -> "Nie znaleziono wyjazdu z tym kodem"
                identity.participantIn(trip.id) != null -> "Już należysz do wyjazdu „${trip.name}”"
                trip.isClosed() -> "Ten wyjazd jest zamknięty"
                else -> null
            }
            if (trip == null || error != null) {
                _state.update { it.copy(saving = false, codeError = error) }
                return@launch
            }
            if (trip.participants.any { it.displayName.equals(name, ignoreCase = true) }) {
                _state.update { it.copy(saving = false, nameError = "Taka osoba już jest w tym wyjeździe") }
                return@launch
            }
            val me = tripService.joinTrip(code, name)
            identity.displayName = name
            identity.setParticipantIn(trip.id, me.id)
            _state.update { it.copy(joinedTripId = trip.id) }
        }
    }

    private companion object {
        val codePattern = Regex("SPLIT-[A-Z0-9]{4}")
    }
}
