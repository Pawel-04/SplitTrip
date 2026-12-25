package pl.pawelwoloszyn.splittrip.ui

import com.google.zxing.BinaryBitmap
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import pl.pawelwoloszyn.splittrip.data.FakeTripRepository
import pl.pawelwoloszyn.splittrip.data.TransactionRunner
import pl.pawelwoloszyn.splittrip.domain.Trip
import pl.pawelwoloszyn.splittrip.logic.TripService
import pl.pawelwoloszyn.splittrip.ui.common.qrMatrix
import pl.pawelwoloszyn.splittrip.ui.join.JoinViewModel

@OptIn(ExperimentalCoroutinesApi::class)
class JoinViewModelTest {

    private val identity = FakeUserIdentity()
    private val noTransaction = object : TransactionRunner {
        override suspend fun run(block: suspend () -> Unit) = block()
    }
    private val service = TripService(FakeTripRepository(), noTransaction, identity.deviceId)
    private lateinit var trip: Trip
    private lateinit var screen: JoinViewModel

    @Before
    fun setUp() = runBlocking {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        // wyjazd Ani, do którego użytkownik tego telefonu jeszcze nie należy
        trip = service.createTrip("Mazury", "PLN", LocalDate.of(2026, 7, 1), "Ania")
        screen = JoinViewModel(service, identity)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun join(code: String, name: String) {
        screen.onCodeChange(code)
        screen.onNameChange(name)
        screen.join()
    }

    private suspend fun people() = service.getTrip(trip.id)!!.participants.map { it.displayName }

    @Test
    fun poprawny_kod_dodaje_mnie_do_wyjazdu_fr03() = runBlocking {
        join(" ${trip.inviteCode.lowercase()} ", "Bartek")
        assertEquals(trip.id, screen.state.value.joinedTripId)
        assertEquals(listOf("Ania", "Bartek"), people())
        assertEquals(service.getTrip(trip.id)!!.participants[1].id, identity.participantIn(trip.id))
    }

    @Test
    fun zly_kod_daje_komunikat_i_nic_nie_zmienia_fr03() = runBlocking {
        join("mazury", "Bartek")
        assertEquals("Kod wygląda tak: SPLIT-4F7K", screen.state.value.codeError)
        // 0 i 1 nigdy nie występują w prawdziwych kodach
        join("SPLIT-0011", "Bartek")
        assertEquals("Nie znaleziono wyjazdu z tym kodem", screen.state.value.codeError)
        assertEquals(listOf("Ania"), people())
    }

    @Test
    fun nie_mozna_dolaczyc_drugi_raz_ani_z_zajeta_nazwa() = runBlocking {
        join(trip.inviteCode, "ania")
        assertEquals("Taka osoba już jest w tym wyjeździe", screen.state.value.nameError)

        identity.setParticipantIn(trip.id, trip.participants[0].id)
        join(trip.inviteCode, "Bartek")
        assertEquals("Już należysz do wyjazdu „Mazury”", screen.state.value.codeError)
        assertEquals(listOf("Ania"), people())
    }

    /** Rysujemy kod do tablicy pikseli i czytamy go dekoderem. */
    @Test
    fun kod_qr_zawiera_ten_sam_kod_fr02() {
        val matrix = qrMatrix(trip.inviteCode)
        val scale = 8
        val margin = 4
        val side = (matrix.width + 2 * margin) * scale
        val pixels = IntArray(side * side) { i ->
            val x = i % side / scale - margin
            val y = i / side / scale - margin
            val inside = x in 0 until matrix.width && y in 0 until matrix.height
            if (inside && matrix.get(x, y)) 0x000000 else 0xFFFFFF
        }
        val image = BinaryBitmap(HybridBinarizer(RGBLuminanceSource(side, side, pixels)))
        assertEquals(trip.inviteCode, QRCodeReader().decode(image).text)
    }
}
