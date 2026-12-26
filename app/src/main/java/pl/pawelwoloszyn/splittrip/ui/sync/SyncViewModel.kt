package pl.pawelwoloszyn.splittrip.ui.sync

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import pl.pawelwoloszyn.splittrip.domain.SyncTimes
import pl.pawelwoloszyn.splittrip.logic.TripService
import pl.pawelwoloszyn.splittrip.sync.NoPhoneException
import pl.pawelwoloszyn.splittrip.sync.OnlineSync
import pl.pawelwoloszyn.splittrip.sync.PhoneFinder
import pl.pawelwoloszyn.splittrip.sync.SyncResult
import pl.pawelwoloszyn.splittrip.sync.SyncService
import pl.pawelwoloszyn.splittrip.ui.common.NEARBY_DENIED

/** Na jakim etapie jest synchronizacja. */
sealed interface SyncStep {
    data object Ready : SyncStep
    data object Searching : SyncStep
    data object Exchanging : SyncStep
    data object Online : SyncStep
    data class Finished(val received: Int, val sent: Int, val online: Boolean = false) : SyncStep
    data class Error(val message: String, val permissionDenied: Boolean = false) : SyncStep
}

data class SyncUiState(
    val tripName: String = "",
    val lastSync: Long? = null,
    val step: SyncStep = SyncStep.Ready,
    /** true: ekran ma zapytać o zgody dla Nearby. */
    val askPermission: Boolean = false
) {
    val running: Boolean
        get() = step == SyncStep.Searching || step == SyncStep.Exchanging || step == SyncStep.Online
}

/** FR-15, UC-14: wymiana zmian przez internet, a gdy go nie ma, z telefonem w pobliżu. */
class SyncViewModel(
    private val tripId: String,
    private val tripService: TripService,
    private val syncService: SyncService,
    private val phoneFinder: PhoneFinder,
    private val onlineSync: OnlineSync,
    private val syncTimes: SyncTimes,
    private val clock: () -> Long = { System.currentTimeMillis() }
) : ViewModel() {

    private val _state = MutableStateFlow(SyncUiState(lastSync = syncTimes.lastSync(tripId)))
    val state: StateFlow<SyncUiState> = _state.asStateFlow()
    private var job: Job? = null

    init {
        viewModelScope.launch {
            val name = tripService.getTrip(tripId)?.name.orEmpty()
            _state.update { it.copy(tripName = name) }
        }
    }

    /** Główny przycisk: sam wybiera drogę. */
    fun synchronize() {
        if (_state.value.running) return
        if (onlineSync.isOnline()) startOnline() else synchronizeNearby()
    }

    /** Telefony obok siebie. Szukanie zacznie się w onPermission, gdy ekran sprawdzi zgody. */
    fun synchronizeNearby() = _state.update { it.copy(askPermission = true) }

    fun onPermission(granted: Boolean) {
        _state.update { it.copy(askPermission = false) }
        if (granted) startNearby() else show(SyncStep.Error(NEARBY_DENIED, permissionDenied = true))
    }

    private fun startOnline() {
        show(SyncStep.Online)
        job = viewModelScope.launch {
            val code = tripService.getTrip(tripId)?.inviteCode ?: return@launch
            onResult(syncService.synchronize(code, onlineSync.transport(tripId)), online = true)
        }
    }

    private fun startNearby() {
        if (_state.value.running) return
        show(SyncStep.Searching)
        job = viewModelScope.launch {
            val code = tripService.getTrip(tripId)?.inviteCode ?: return@launch
            try {
                val result = phoneFinder.withPhone(tripId) { link ->
                    show(SyncStep.Exchanging)
                    if (link.isCaller) syncService.synchronize(code, link.transport)
                    else syncService.answer(link.transport)
                }
                onResult(result, online = false)
            } catch (e: NoPhoneException) {
                show(SyncStep.Error(e.message))
            }
        }
    }

    /** Przycisk „Przerwij”. Zapisane dane zostają, a przerwaną wymianę można powtórzyć. */
    fun stop() {
        job?.cancel()
        show(SyncStep.Ready)
    }

    private fun onResult(result: SyncResult, online: Boolean) {
        when (result) {
            is SyncResult.Success -> {
                syncTimes.setLastSync(result.tripId, clock())
                _state.update { it.copy(lastSync = syncTimes.lastSync(tripId)) }
                show(SyncStep.Finished(result.received.size, result.sent, online))
            }
            SyncResult.Refused -> show(SyncStep.Error("Na telefonach nie ma wyjazdu z tym samym kodem"))
            is SyncResult.Failed -> show(SyncStep.Error("${result.reason}. Spróbuj ponownie"))
        }
    }

    private fun show(step: SyncStep) = _state.update { it.copy(step = step) }
}
