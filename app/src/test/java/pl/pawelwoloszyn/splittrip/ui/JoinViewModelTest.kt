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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import pl.pawelwoloszyn.splittrip.data.FakeTripRepository
import pl.pawelwoloszyn.splittrip.data.TransactionRunner
import pl.pawelwoloszyn.splittrip.data.toRows
import pl.pawelwoloszyn.splittrip.domain.Invitation
import pl.pawelwoloszyn.splittrip.domain.Trip
import pl.pawelwoloszyn.splittrip.logic.TripService
import pl.pawelwoloszyn.splittrip.sync.FakeOnlineSync
import pl.pawelwoloszyn.splittrip.sync.FakePhoneFinder
import pl.pawelwoloszyn.splittrip.sync.SyncService
import pl.pawelwoloszyn.splittrip.ui.common.NEARBY_DENIED
import pl.pawelwoloszyn.splittrip.ui.common.qrMatrix
import pl.pawelwoloszyn.splittrip.ui.join.JoinViewModel

@OptIn(ExperimentalCoroutinesApi::class)
class JoinViewModelTest {

    private val identity = FakeUserIdentity()
    private val noTransaction = object : TransactionRunner {
        override suspend fun run(block: suspend () -> Unit) = block()
    }
    private val repo = FakeTripRepository()
    private val service = TripService(repo, noTransaction, identity.deviceId)
    private val finder = FakePhoneFinder(host = null)
    private val online = FakeOnlineSync(isOnline = false)
    private val times = FakeSyncTimes()
    private lateinit var trip: Trip
    private lateinit var screen: JoinViewModel

    @Before
    fun setUp() = runBlocking {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        // wyjazd Ani, do którego użytkownik tego telefonu jeszcze nie należy
        trip = service.createTrip("Mazury", "PLN", LocalDate.of(2026, 7, 1), "Ania")
        screen = JoinViewModel(service, identity, SyncService(repo, service), finder, online, times)
    }

    // Drugi telefon: Celina ma wyjazd w Tatry, do którego sama dopisała Darka.
    private val otherRepo = FakeTripRepository()
    private val otherService = TripService(otherRepo, noTransaction, "telefon-celiny")
    private val otherSync = SyncService(otherRepo, otherService)
    private val tatryId = runBlocking {
        val tatry = otherService.createTrip("Tatry", "PLN", LocalDate.of(2026, 8, 1), "Celina")
        otherService.joinTrip(tatry.inviteCode, "Darek")
        tatry.id
    }

    private suspend fun tatry() = otherService.getTrip(tatryId)!!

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
        finder.host = otherSync
        screen.onPermission(true)
        assertEquals("Telefon w pobliżu nie zna tego kodu", screen.state.value.codeError)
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

    @Test
    fun dolaczenie_z_drugiego_telefonu_pobiera_wyjazd_i_odsyla_mnie_fr03() = runBlocking {
        finder.host = otherSync
        join(tatry().inviteCode, "Bartek")
        assertTrue(screen.state.value.askPermission)
        screen.onPermission(true)

        val here = service.getTrip(tatryId)!!
        assertEquals(tatryId, screen.state.value.joinedTripId)
        assertEquals(listOf("Celina", "Darek", "Bartek"), here.participants.map { it.displayName })
        assertEquals(here.participants.last().id, identity.participantIn(tatryId))
        assertEquals(here.toRows(), tatry().toRows()) // organizator też już mnie widzi
        assertNotNull(times.lastSync(tatryId))
    }

    @Test
    fun osoba_dodana_recznie_przez_organizatora_nie_jest_dublowana() = runBlocking {
        finder.host = otherSync
        join(tatry().inviteCode, "darek")
        screen.onPermission(true)
        assertEquals("Darek", screen.state.value.samePerson?.participant?.displayName)

        screen.onSamePerson(true)
        assertEquals(2, service.getTrip(tatryId)!!.participants.size)
        assertEquals(tatry().participants[1].id, identity.participantIn(tatryId))
        assertEquals(tatryId, screen.state.value.joinedTripId)
    }

    @Test
    fun inna_osoba_o_tej_samej_nazwie_musi_wpisac_inna() = runBlocking {
        finder.host = otherSync
        join(tatry().inviteCode, "Darek")
        screen.onPermission(true)
        screen.onSamePerson(false)
        assertNull(identity.participantIn(tatryId))

        join(tatry().inviteCode, "Darek K.")
        assertEquals(tatryId, screen.state.value.joinedTripId)
        assertEquals(3, service.getTrip(tatryId)!!.participants.size)
    }

    @Test
    fun brak_telefonu_i_brak_zgody_daja_komunikat() = runBlocking {
        join("SPLIT-0011", "Bartek")
        screen.onPermission(true)
        assertEquals("Nie znaleziono telefonu", screen.state.value.error)
        assertFalse(screen.state.value.saving)

        screen.join()
        screen.onPermission(false)
        assertEquals(NEARBY_DENIED, screen.state.value.error)
    }

    private suspend fun publishTatry() =
        otherSync.synchronize(tatry().inviteCode, online.transport(tatryId))

    @Test
    fun wklejone_zaproszenie_dolacza_przez_internet_fr03() = runBlocking {
        online.online = true
        publishTatry()
        join("Dołącz do wyjazdu „Tatry”. Kod: ${Invitation(tatry().inviteCode, tatryId)}", "Bartek")

        assertEquals(tatryId, screen.state.value.joinedTripId)
        assertFalse(screen.state.value.askPermission) // Nearby nie było potrzebne
        publishTatry() // Celina synchronizuje się później i widzi nową osobę
        assertEquals(listOf("Celina", "Darek", "Bartek"), tatry().participants.map { it.displayName })
    }

    @Test
    fun sam_krotki_kod_nie_dziala_przez_internet_nfr05() = runBlocking {
        online.online = true
        publishTatry()
        join(tatry().inviteCode, "Bartek")
        assertTrue(screen.state.value.askPermission)
        assertNull(service.getTrip(tatryId))
    }

    @Test
    fun gdy_w_internecie_nie_ma_wyjazdu_szukamy_w_poblizu() = runBlocking {
        online.online = true
        join(Invitation(tatry().inviteCode, tatryId).toString(), "Bartek")
        assertTrue(screen.state.value.askPermission)

        screen.onPermission(true) // nikogo obok też nie ma
        assertTrue(screen.state.value.error!!.startsWith("Tego wyjazdu nie ma jeszcze w internecie"))

        finder.host = otherSync
        screen.join()
        screen.onPermission(true)
        assertEquals(tatryId, screen.state.value.joinedTripId)
    }

    /** Rysujemy kod do tablicy pikseli i czytamy go prawdziwym dekoderem. */
    @Test
    fun kod_qr_zawiera_ten_sam_kod_fr02() {
        val invitation = Invitation(trip.inviteCode, trip.id)
        val matrix = qrMatrix(invitation.toString())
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
        assertEquals(invitation, Invitation.find(QRCodeReader().decode(image).text))
    }
}
