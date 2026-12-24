package pl.pawelwoloszyn.splittrip.ui.newtrip

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.time.LocalDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import pl.pawelwoloszyn.splittrip.domain.UserIdentity
import pl.pawelwoloszyn.splittrip.logic.TripService

data class NewTripUiState(
    val name: String = "",
    val organizerName: String = "",
    val currency: String = "PLN",
    val startDate: LocalDate = LocalDate.now(),
    val nameError: String? = null,
    val organizerError: String? = null,
    val saving: Boolean = false,
    /** Id zapisanego wyjazdu; gdy się pojawi, ekran się zamyka. */
    val savedTripId: String? = null
)

class NewTripViewModel(
    private val tripService: TripService,
    private val identity: UserIdentity
) : ViewModel() {

    private val _state = MutableStateFlow(NewTripUiState(organizerName = identity.displayName))
    val state: StateFlow<NewTripUiState> = _state.asStateFlow()

    fun onNameChange(value: String) = _state.update { it.copy(name = value, nameError = null) }

    fun onOrganizerChange(value: String) =
        _state.update { it.copy(organizerName = value, organizerError = null) }

    fun onCurrencyChange(value: String) = _state.update { it.copy(currency = value) }

    fun onDateChange(value: LocalDate) = _state.update { it.copy(startDate = value) }

    /** FR-01: błędne dane dają komunikat przy polu i nic się nie zapisuje. */
    fun save() {
        val form = _state.value
        if (form.saving) return // drugie kliknięcie nie założy drugiego wyjazdu

        val nameError = if (form.name.isBlank()) "Podaj nazwę wyjazdu" else null
        val organizerError = if (form.organizerName.isBlank()) "Podaj swoją nazwę" else null
        if (nameError != null || organizerError != null) {
            _state.update { it.copy(nameError = nameError, organizerError = organizerError) }
            return
        }

        _state.update { it.copy(saving = true) }
        viewModelScope.launch {
            val trip = tripService.createTrip(
                name = form.name,
                currency = form.currency,
                startDate = form.startDate,
                organizerName = form.organizerName
            )
            identity.displayName = form.organizerName.trim()
            identity.setParticipantIn(trip.id, trip.participants.first().id)
            _state.update { it.copy(savedTripId = trip.id) }
        }
    }
}
