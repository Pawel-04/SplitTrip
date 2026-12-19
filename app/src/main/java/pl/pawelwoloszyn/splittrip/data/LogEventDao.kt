package pl.pawelwoloszyn.splittrip.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface LogEventDao {

    /** IGNORE: zdarzenie o tym samym eventId już jest, więc pomijamy (nic nie kasujemy). */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(events: List<LogEventEntity>)

    /**
     * Zdarzenia wyjazdu dopisane po zdarzeniu afterEventId, w kolejności zapisu.
     * afterEventId = null zwraca cały dziennik.
     */
    @Query(
        "SELECT * FROM log_events WHERE tripId = :tripId AND seq > " +
                "COALESCE((SELECT seq FROM log_events WHERE eventId = :afterEventId), 0) " +
                "ORDER BY seq"
    )
    suspend fun findAfter(tripId: String, afterEventId: String?): List<LogEventEntity>
}