package pl.pawelwoloszyn.splittrip.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        TripEntity::class,
        ParticipantEntity::class,
        ExpenseEntity::class,
        ShareEntity::class,
        PaymentEntity::class,
        LogEventEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun tripDao(): TripDao
    abstract fun logEventDao(): LogEventDao

    companion object {
        @Volatile
        private var instance: AppDatabase? = null

        /** Jedna baza na całą aplikację. */
        fun get(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "splittrip.db"
                ).build().also { instance = it }
            }
    }
}