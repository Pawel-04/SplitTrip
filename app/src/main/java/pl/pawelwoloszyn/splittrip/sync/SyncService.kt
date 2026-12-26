package pl.pawelwoloszyn.splittrip.sync

import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import pl.pawelwoloszyn.splittrip.data.TripRepository
import pl.pawelwoloszyn.splittrip.domain.LogEvent
import pl.pawelwoloszyn.splittrip.logic.TripService

/** Wynik synchronizacji. sealed = lista możliwości jest zamknięta, więc when nie potrzebuje else. */
sealed interface SyncResult {
    /** received: wpisy, których wcześniej tu nie było; sent: ile wpisów poszło w drugą stronę. */
    data class Success(val tripId: String, val received: List<LogEvent>, val sent: Int) : SyncResult

    /** Drugi telefon nie ma wyjazdu z tym kodem. */
    data object Refused : SyncResult

    /** Zerwane połączenie, brak odpowiedzi albo błędne dane. */
    data class Failed(val reason: String) : SyncResult
}

/**
 * Interfejs ISynchronizacja z dokumentacji (FR-15, UC-14). Przebieg rozmowy:
 *
 *     łączący się                  przyjmujący
 *     Hello(kod, moje id)    ->
 *                            <-    Offer(brakujące Ci wpisy, moje id)   albo Refused
 *     Events(brakujące Ci)   ->
 *                            <-    Done
 *
 * Łączący się może potem zacząć od nowa (Hello), np. żeby odesłać siebie jako nową osobę.
 * Przerwaną rozmowę wystarczy powtórzyć: idą tylko brakujące wpisy, więc nic się nie zdubluje.
 */
class SyncService(
    private val repository: TripRepository,
    private val tripService: TripService,
    private val timeoutMillis: Long = 30_000
) {

    /** Strona, która się łączy. Działa też, gdy wyjazdu jeszcze tu nie ma (dołączanie kodem). */
    suspend fun synchronize(inviteCode: String, transport: SyncTransport): SyncResult = guarded {
        val code = normalize(inviteCode)
        val localTripId = findTripId(code)
        val known = localTripId?.let { events(it) }.orEmpty()

        transport.send(SyncMessage.Hello(code, known.map { it.id }))
        val offer = when (val answer = transport.receive()) {
            is SyncMessage.Offer -> answer
            SyncMessage.Refused -> return@guarded SyncResult.Refused
            else -> unexpected(answer)
        }
        // Obcy telefon nie może podsunąć wpisów do innego wyjazdu niż ten, o który pytamy.
        if (localTripId != null) {
            require(offer.tripId == localTripId) { "Drugi telefon odesłał inny wyjazd" }
        } else {
            require(repository.loadTrip(offer.tripId) == null) { "Drugi telefon odesłał inny wyjazd" }
        }

        val received = tripService.applyEvents(offer.tripId, offer.events)
        val missingThere = known.missingIn(offer.knownEventIds)
        transport.send(SyncMessage.Events(missingThere))
        val end = transport.receive()
        if (end != SyncMessage.Done) unexpected(end)
        SyncResult.Success(offer.tripId, received, missingThere.size)
    }

    /** Strona, która czeka na połączenie i odpowiada, aż drugi telefon się rozłączy. */
    suspend fun answer(transport: SyncTransport): SyncResult {
        var total = answerOnce(transport)
        while (total is SyncResult.Success) {
            val next = answerOnce(transport) as? SyncResult.Success ?: break
            total = next.copy(received = total.received + next.received, sent = total.sent + next.sent)
        }
        // Po odmowie czekamy, aż drugi telefon ją odczyta i sam się rozłączy.
        if (total == SyncResult.Refused) answerOnce(transport)
        return total
    }

    private suspend fun answerOnce(transport: SyncTransport): SyncResult = guarded {
        val hello = when (val first = transport.receive()) {
            is SyncMessage.Hello -> first
            else -> unexpected(first)
        }
        val tripId = findTripId(normalize(hello.inviteCode))
        if (tripId == null) {
            transport.send(SyncMessage.Refused)
            return@guarded SyncResult.Refused
        }

        val known = events(tripId)
        val missingThere = known.missingIn(hello.knownEventIds)
        transport.send(SyncMessage.Offer(tripId, missingThere, known.map { it.id }))
        val incoming = when (val reply = transport.receive()) {
            is SyncMessage.Events -> reply.events
            else -> unexpected(reply)
        }
        val received = tripService.applyEvents(tripId, incoming)
        transport.send(SyncMessage.Done)
        SyncResult.Success(tripId, received, missingThere.size)
    }

    /** Wspólna obsługa błędów: ekran dostaje wynik, a nie wyjątek. */
    private suspend fun guarded(talk: suspend () -> SyncResult): SyncResult =
        try {
            withTimeoutOrNull(timeoutMillis) { talk() }
                ?: SyncResult.Failed("Drugi telefon nie odpowiada")
        } catch (e: CancellationException) {
            throw e // ktoś zamknął ekran; tego wyjątku nie wolno połykać
        } catch (_: IOException) {
            SyncResult.Failed("Połączenie zostało przerwane")
        } catch (_: IllegalArgumentException) { // tu wpada też błędny JSON
            SyncResult.Failed("Drugi telefon przysłał błędne dane")
        } catch (_: IllegalStateException) {
            SyncResult.Failed("Drugi telefon przysłał błędne dane")
        }

    private suspend fun findTripId(code: String): String? =
        repository.loadAllTrips().firstOrNull { it.inviteCode == code }?.id

    private suspend fun events(tripId: String): List<LogEvent> =
        repository.loadEventsSince(tripId, null)

    private fun List<LogEvent>.missingIn(otherIds: List<String>): List<LogEvent> {
        val ids = otherIds.toSet()
        return filter { it.id !in ids }
    }

    private fun normalize(code: String) = code.trim().uppercase()

    private fun unexpected(message: SyncMessage): Nothing =
        throw IllegalStateException("Nieoczekiwana wiadomość: ${message::class.simpleName}")
}
