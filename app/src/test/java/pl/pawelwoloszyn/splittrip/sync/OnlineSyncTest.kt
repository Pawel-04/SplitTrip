package pl.pawelwoloszyn.splittrip.sync

import java.time.LocalDate
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.pawelwoloszyn.splittrip.data.FakeTripRepository
import pl.pawelwoloszyn.splittrip.data.TransactionRunner
import pl.pawelwoloszyn.splittrip.data.toRows
import pl.pawelwoloszyn.splittrip.domain.EventType
import pl.pawelwoloszyn.splittrip.domain.Invitation
import pl.pawelwoloszyn.splittrip.domain.LogEvent
import pl.pawelwoloszyn.splittrip.logic.TripService

/** Synchronizacja przez internet (FR-15) na atrapie bazy, z prawdziwym szyfrowaniem. */
class OnlineSyncTest {

    private class Phone(name: String) {
        val repo = FakeTripRepository()
        val trips = TripService(
            repository = repo,
            transaction = object : TransactionRunner {
                override suspend fun run(block: suspend () -> Unit) = block()
            },
            deviceId = name
        )
        val sync = SyncService(repo, trips)
    }

    private val day = LocalDate.of(2026, 7, 1)
    private val online = FakeOnlineSync(isOnline = true)
    private val phoneA = Phone("A")
    private val phoneB = Phone("B")
    private val event = LogEvent("e1", "A", 5, EventType.TRIP_CLOSED, "{\"byParticipantId\":\"Żółw\"}")

    private suspend fun Phone.synchronize(code: String, tripId: String) =
        sync.synchronize(code, online.transport(tripId))

    @Test
    fun telefony_wymieniaja_sie_zmianami_nie_bedac_razem_fr15() = runTest {
        val trip = phoneA.trips.createTrip("Mazury", "PLN", day, "Ania")
        phoneA.synchronize(trip.inviteCode, trip.id)
        val first = phoneB.synchronize(trip.inviteCode, trip.id)
        assertEquals(2, (first as SyncResult.Success).received.size)

        val ania = trip.participants.single().id
        phoneA.trips.addExpense(trip.id, "Paliwo", 100, ania, day) { it.splitEqually(listOf(ania)) }
        phoneB.trips.joinTrip(trip.inviteCode, "Bartek")
        phoneA.synchronize(trip.inviteCode, trip.id)
        phoneB.synchronize(trip.inviteCode, trip.id)
        phoneA.synchronize(trip.inviteCode, trip.id)

        assertEquals(phoneA.repo.loadTrip(trip.id)!!.toRows(), phoneB.repo.loadTrip(trip.id)!!.toRows())
        assertEquals(2, phoneA.repo.loadTrip(trip.id)!!.participants.size)
        assertEquals(
            SyncResult.Success(trip.id, emptyList(), 0),
            phoneA.synchronize(trip.inviteCode, trip.id)
        )
    }

    @Test
    fun wyjazdu_ktorego_nikt_nie_wyslal_nie_ma() = runTest {
        val result = phoneB.synchronize("SPLIT-AAAA", "nieznany")
        assertEquals(SyncResult.Refused, result)
        assertTrue(phoneB.repo.loadAllTrips().isEmpty())
    }

    @Test
    fun w_bazie_nie_widac_danych_wyjazdu_nfr05() = runTest {
        val trip = phoneA.trips.createTrip("Mazury", "PLN", day, "Ania")
        phoneA.synchronize(trip.inviteCode, trip.id)

        val everything = online.rooms.toString()
        for (secret in listOf("Mazury", "Ania", trip.id, trip.inviteCode)) assertFalse(secret in everything)
    }

    @Test
    fun wpis_odczyta_tylko_ktos_z_id_wyjazdu_nfr05() {
        val cipher = EventCipher("wyjazd")
        val text = cipher.encrypt(event)
        assertEquals(event, cipher.decrypt("e1", text))
        assertNotEquals(text, cipher.encrypt(event))
        assertEquals(64, cipher.roomName.length)

        assertThrows(IllegalArgumentException::class.java) { EventCipher("inny").decrypt("e1", text) }
        assertThrows(IllegalArgumentException::class.java) { cipher.decrypt("e2", text) }
        assertThrows(IllegalArgumentException::class.java) { cipher.decrypt("e1", "abcd") }
    }

    @Test
    fun podmieniony_wpis_nie_zmienia_danych() = runTest {
        val trip = phoneA.trips.createTrip("Mazury", "PLN", day, "Ania")
        phoneA.synchronize(trip.inviteCode, trip.id)
        online.rooms.values.single()["obcy"] = "bzdury"

        assertEquals(SyncResult.Failed("Otrzymano błędne dane"), phoneB.synchronize(trip.inviteCode, trip.id))
        assertNull(phoneB.repo.loadTrip(trip.id))
    }

    @Test
    fun zaproszenie_znajduje_sie_w_calej_wiadomosci_fr02() {
        val invitation = Invitation("SPLIT-4F7K", "0b9f3c1e-1111-4222-8333-abcdefabcdef")
        assertEquals(invitation, Invitation.find("Dołącz!\n$invitation Do zobaczenia"))
        assertEquals(invitation, Invitation.find(invitation.toString().uppercase()))
        assertNull(Invitation.find("SPLIT-4F7K"))
    }
}
