package pl.pawelwoloszyn.splittrip.sync

import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.pawelwoloszyn.splittrip.data.FakeTripRepository
import pl.pawelwoloszyn.splittrip.data.TransactionRunner
import pl.pawelwoloszyn.splittrip.data.toRows
import pl.pawelwoloszyn.splittrip.domain.EventType
import pl.pawelwoloszyn.splittrip.domain.Trip
import pl.pawelwoloszyn.splittrip.logic.TripService

/** Rozmowa dwóch telefonów (UC-14) na atrapie połączenia. */
class SyncServiceTest {
    private class FakeTransport(
        private val outgoing: Channel<String>,
        private val incoming: Channel<String>,
        private var sendsBeforeBreak: Int = Int.MAX_VALUE
    ) : SyncTransport {
        val sent = mutableListOf<SyncMessage>()

        override suspend fun send(message: SyncMessage) {
            if (sendsBeforeBreak-- <= 0) {
                outgoing.close(IOException("zerwane"))
                incoming.close(IOException("zerwane"))
                throw IOException("zerwane")
            }
            sent.add(message)
            outgoing.send(message.toJson())
        }

        override suspend fun receive(): SyncMessage = parseSyncMessage(incoming.receive())
    }

    private class Phone(name: String) {
        private var nextId = 0
        val repo = FakeTripRepository()
        val trips = TripService(
            repository = repo,
            transaction = object : TransactionRunner {
                override suspend fun run(block: suspend () -> Unit) = block()
            },
            deviceId = name,
            newId = { "$name-${++nextId}" },
            clock = { 1_000 }
        )
        val sync = SyncService(repo, trips)
    }

    private class Talk(
        val caller: SyncResult,
        val host: SyncResult,
        val callerSent: List<SyncMessage>,
        val hostSent: List<SyncMessage>
    )

    private val day = LocalDate.of(2026, 7, 1)
    private val phoneA = Phone("A")
    private val phoneB = Phone("B")

    /** [caller] łączy się z [host]; limity pozwalają zerwać połączenie po tylu wysłanych wiadomościach. */
    private suspend fun talk(
        caller: Phone,
        host: Phone,
        code: String,
        callerLimit: Int = Int.MAX_VALUE,
        hostLimit: Int = Int.MAX_VALUE
    ): Talk = coroutineScope {
        val there = Channel<String>(Channel.UNLIMITED)
        val back = Channel<String>(Channel.UNLIMITED)
        val callerSide = FakeTransport(there, back, callerLimit)
        val hostSide = FakeTransport(back, there, hostLimit)
        val hostResult = async { host.sync.answer(hostSide) }
        val callerResult = caller.sync.synchronize(code, callerSide)
        Talk(callerResult, hostResult.await(), callerSide.sent, hostSide.sent)
    }

    private suspend fun newTrip(): Trip = phoneA.trips.createTrip("Mazury", "PLN", day, "Ania")

    private suspend fun Phone.trip(id: String) = repo.loadTrip(id)!!

    private suspend fun Phone.addExpense(tripId: String, description: String) {
        val people = trip(tripId).participants.map { it.id }
        trips.addExpense(tripId, description, 10000, people.first(), day) { it.splitEqually(people) }
    }

    private suspend fun assertSameTrip(id: String) =
        assertEquals(phoneA.trip(id).toRows(), phoneB.trip(id).toRows())

    @Test
    fun nowy_telefon_pobiera_wyjazd_po_kodzie() = runTest {
        val trip = newTrip()
        phoneA.addExpense(trip.id, "Paliwo")

        val result = talk(phoneB, phoneA, trip.inviteCode.lowercase())

        assertEquals(3, (result.caller as SyncResult.Success).received.size)
        assertSameTrip(trip.id)
    }

    @Test
    fun oba_telefony_oddaja_sobie_wydatki_fr15() = runTest {
        val trip = newTrip()
        talk(phoneB, phoneA, trip.inviteCode)
        phoneA.addExpense(trip.id, "Paliwo")
        phoneB.addExpense(trip.id, "Obiad")

        val result = talk(phoneB, phoneA, trip.inviteCode)

        assertEquals(1, (result.caller as SyncResult.Success).received.size)
        assertEquals(1, (result.host as SyncResult.Success).received.size)
        assertEquals(2, phoneA.trip(trip.id).expenses.size)
        assertSameTrip(trip.id)
    }

    @Test
    fun ida_tylko_brakujace_wpisy() = runTest {
        val trip = newTrip()
        talk(phoneB, phoneA, trip.inviteCode)

        val result = talk(phoneB, phoneA, trip.inviteCode)

        assertTrue(result.hostSent.filterIsInstance<SyncMessage.Offer>().single().events.isEmpty())
        assertTrue(result.callerSent.filterIsInstance<SyncMessage.Events>().single().events.isEmpty())
        assertEquals(SyncResult.Success(trip.id, emptyList(), 0), result.caller)
    }

    @Test
    fun zly_kod_nie_ujawnia_zadnych_danych_nfr05() = runTest {
        val trip = newTrip()

        val result = talk(phoneB, phoneA, "SPLIT-XXXX")

        assertEquals(SyncResult.Refused, result.caller)
        assertEquals(listOf<SyncMessage>(SyncMessage.Refused), result.hostSent)
        assertNull(phoneB.repo.loadTrip(trip.id))
    }

    @Test
    fun po_zerwaniu_wystarczy_powtorzyc() = runTest {
        val trip = newTrip()
        talk(phoneB, phoneA, trip.inviteCode)
        phoneA.addExpense(trip.id, "Paliwo")
        phoneB.addExpense(trip.id, "Obiad")

        // B dostaje wpisy od A, ale połączenie pada, zanim odeśle swoje
        val broken = talk(phoneB, phoneA, trip.inviteCode, callerLimit = 1)
        assertTrue(broken.caller is SyncResult.Failed)
        assertTrue(broken.host is SyncResult.Failed)
        assertEquals(1, phoneA.trip(trip.id).expenses.size)

        talk(phoneB, phoneA, trip.inviteCode)
        assertEquals(2, phoneA.trip(trip.id).expenses.size)
        assertSameTrip(trip.id)
    }

    @Test
    fun zerwanie_przed_odpowiedzia_nie_zmienia_danych() = runTest {
        val trip = newTrip()

        val result = talk(phoneB, phoneA, trip.inviteCode, hostLimit = 0)

        assertTrue(result.caller is SyncResult.Failed)
        assertNull(phoneB.repo.loadTrip(trip.id))
    }

    @Test
    fun brak_odpowiedzi_konczy_sie_bledem_zamiast_czekac_bez_konca() = runTest {
        val silent = FakeTransport(Channel(Channel.UNLIMITED), Channel())

        val result = phoneB.sync.synchronize("SPLIT-AAAA", silent)

        assertEquals(SyncResult.Failed("Drugi telefon nie odpowiada"), result)
    }

    /** Podstawiony telefon, który na Hello odsyła gotową odpowiedź (tekst). */
    private suspend fun answerFromFake(code: String, json: String): SyncResult {
        val back = Channel<String>(Channel.UNLIMITED)
        back.send(json)
        return phoneA.sync.synchronize(code, FakeTransport(Channel(Channel.UNLIMITED), back))
    }

    @Test
    fun bledny_json_i_zla_wiadomosc_daja_blad() = runTest {
        assertTrue(answerFromFake("SPLIT-AAAA", "to nie json") is SyncResult.Failed)
        assertTrue(answerFromFake("SPLIT-AAAA", SyncMessage.Done.toJson()) is SyncResult.Failed)
    }

    @Test
    fun obcy_telefon_nie_dopisze_nic_do_innego_wyjazdu() = runTest {
        val mine = newTrip()
        val before = phoneA.trip(mine.id).toRows()
        val closing = phoneA.repo.loadEventsSince(mine.id, null).first()
            .copy(id = "obcy", type = EventType.TRIP_CLOSED)
        val offer = SyncMessage.Offer(mine.id, listOf(closing), emptyList()).toJson()

        assertTrue(answerFromFake("SPLIT-AAAA", offer) is SyncResult.Failed)
        assertEquals(before, phoneA.trip(mine.id).toRows())
    }
}
