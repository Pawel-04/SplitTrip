package pl.pawelwoloszyn.splittrip.sync

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Log
import com.google.firebase.FirebaseException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.MemoryCacheSettings
import com.google.firebase.firestore.Source
import java.io.IOException
import kotlinx.coroutines.tasks.await

/** Synchronizacja przez Cloud Firestore. Działa też na telefonach bez Usług Google Play. */
class FirestoreSync(private val context: Context) : OnlineSync {

    private val db by lazy {
        FirebaseFirestore.getInstance().apply {
            // Wyjazdy trzyma Room, więc druga kopia na dysku telefonu nie jest potrzebna
            firestoreSettings = FirebaseFirestoreSettings.Builder()
                .setLocalCacheSettings(MemoryCacheSettings.newBuilder().build())
                .build()
        }
    }

    override fun isOnline(): Boolean {
        val manager = context.getSystemService(ConnectivityManager::class.java)
        val network = manager.getNetworkCapabilities(manager.activeNetwork) ?: return false
        // VALIDATED: samo połączenie z Wi-Fi nie znaczy jeszcze, że jest internet
        return network.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            network.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    override fun transport(tripId: String): SyncTransport {
        val cipher = EventCipher(tripId)
        val store = FirestoreEventStore(db, FirebaseAuth.getInstance(), cipher.roomName)
        return FirestoreTransport(tripId, cipher, store)
    }
}

/** Wpisy w bazie: trips/{roomName}/events/{id wpisu}, pole data. Reguły dostępu są w firestore.rules. */
class FirestoreEventStore(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth,
    roomName: String
) : EventStore {

    private val collection = db.collection("trips").document(roomName).collection("events")

    override suspend fun load(): Map<String, String> = online {
        // Source.SERVER: bez internetu ma być błąd, a nie pusta lista z pamięci podręcznej
        collection.get(Source.SERVER).await().documents.associate { it.id to it.getString(DATA).orEmpty() }
    }

    override suspend fun add(events: Map<String, String>): Unit = online {
        for (part in events.entries.chunked(MAX_BATCH)) {
            val batch = db.batch()
            part.forEach { (id, text) -> batch.set(collection.document(id), mapOf(DATA to text)) }
            batch.commit().await()
        }
    }

    /** Anonimowe logowanie: bez konta i danych osoby, telefon dostaje tylko losowy identyfikator. */
    private suspend fun <T> online(block: suspend () -> T): T =
        try {
            if (auth.currentUser == null) auth.signInAnonymously().await()
            block()
        } catch (e: FirebaseException) {
            Log.w("SplitTrip", "Firebase odrzucił zapytanie", e)
            throw IOException("Nie udało się połączyć z bazą", e)
        }

    private companion object {
        const val DATA = "data"

        /** Tyle wpisów na raz przyjmuje jedna paczka zapisu, z zapasem. */
        const val MAX_BATCH = 400
    }
}
