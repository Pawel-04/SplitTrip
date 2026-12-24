package pl.pawelwoloszyn.splittrip.ui

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import pl.pawelwoloszyn.splittrip.data.FakeTripRepository
import pl.pawelwoloszyn.splittrip.data.TransactionRunner
import pl.pawelwoloszyn.splittrip.domain.UserIdentity
import pl.pawelwoloszyn.splittrip.logic.TripService
import pl.pawelwoloszyn.splittrip.ui.newtrip.NewTripViewModel

/** Tożsamość w pamięci, zamiast SharedPreferences. */
class FakeUserIdentity : UserIdentity {
    private val participants = mutableMapOf<String, String>()
    override val deviceId = "telefon-testowy"
    override var displayName = ""
    override fun participantIn(tripId: String) = participants[tripId]
    override fun setParticipantIn(tripId: String, participantId: String) {
        participants[tripId] = participantId
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class NewTripViewModelTest {

    private val repo = FakeTripRepository()
    private val identity = FakeUserIdentity()
    private val noTransaction = object : TransactionRunner {
        override suspend fun run(block: suspend () -> Unit) = block()
    }
    private lateinit var viewModel: NewTripViewModel

    @Before
    fun setUp() {
        // viewModelScope działa na wątku ekranu (Main), którego w zwykłym teście nie ma
        Dispatchers.setMain(UnconfinedTestDispatcher())
        viewModel = NewTripViewModel(TripService(repo, noTransaction, identity.deviceId), identity)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun pusta_nazwa_daje_komunikat_i_nic_nie_zapisuje() = runBlocking {
        viewModel.onOrganizerChange("Ania")
        viewModel.save()
        assertEquals("Podaj nazwę wyjazdu", viewModel.state.value.nameError)
        assertTrue(repo.loadAllTrips().isEmpty())
    }

    @Test
    fun zapis_tworzy_wyjazd_i_zapamietuje_kim_jestem() = runBlocking {
        viewModel.onNameChange("Mazury")
        viewModel.onOrganizerChange("Ania")
        viewModel.save()

        val trip = repo.loadAllTrips().single()
        assertEquals("Mazury", trip.name)
        assertNotNull(viewModel.state.value.savedTripId)
        assertEquals(trip.participants.single().id, identity.participantIn(trip.id))
        assertEquals("Ania", identity.displayName)
    }

    @Test
    fun podwojne_klikniecie_zapisuje_jeden_wyjazd() = runBlocking {
        viewModel.onNameChange("Mazury")
        viewModel.onOrganizerChange("Ania")
        viewModel.save()
        viewModel.save()
        assertEquals(1, repo.loadAllTrips().size)
    }
}
