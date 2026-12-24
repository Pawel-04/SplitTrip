package pl.pawelwoloszyn.splittrip.ui.invite

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import pl.pawelwoloszyn.splittrip.domain.Participant
import pl.pawelwoloszyn.splittrip.logic.TripService

data class InviteUiState(
    val tripName: String = "",
    val inviteCode: String = "",
    val closed: Boolean = false,
    val participants: List<Participant> = emptyList(),
    val newName: String = "",
    val nameError: String? = null,
    val saving: Boolean = false
)

class InviteViewModel(
    private val tripId: String,
    private val tripService: TripService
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
