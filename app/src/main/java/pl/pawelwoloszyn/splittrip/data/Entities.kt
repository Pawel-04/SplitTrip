package pl.pawelwoloszyn.splittrip.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

// Daty zapisujemy jako tekst "2026-07-01", enumy jako nazwę ("OPEN").
// position pilnuje kolejności (np. organizator pierwszy).

@Entity(tableName = "trips")
data class TripEntity(
    @PrimaryKey val id: String,
    val name: String,
    val currency: String,
    val startDate: String,
    val inviteCode: String,
    val status: String
)

@Entity(
    tableName = "participants",
    foreignKeys = [ForeignKey(
        entity = TripEntity::class,
        parentColumns = ["id"],
        childColumns = ["tripId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index("tripId")]
)
data class ParticipantEntity(
    @PrimaryKey val id: String,
    val tripId: String,
    val displayName: String,
    val isOrganizer: Boolean,
    val position: Int
)

@Entity(
    tableName = "expenses",
    foreignKeys = [ForeignKey(
        entity = TripEntity::class,
        parentColumns = ["id"],
        childColumns = ["tripId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index("tripId")]
)
data class ExpenseEntity(
    @PrimaryKey val id: String,
    val tripId: String,
    val description: String,
    val amountCents: Long,
    val payerId: String,
    val date: String,
    val deleted: Boolean,
    val position: Int
)

@Entity(
    tableName = "shares",
    primaryKeys = ["expenseId", "participantId"],
    foreignKeys = [ForeignKey(
        entity = ExpenseEntity::class,
        parentColumns = ["id"],
        childColumns = ["expenseId"],
        onDelete = ForeignKey.CASCADE
    )]
)
data class ShareEntity(
    val expenseId: String,
    val participantId: String,
    val amountCents: Long,
    val position: Int
)

@Entity(
    tableName = "payments",
    foreignKeys = [ForeignKey(
        entity = TripEntity::class,
        parentColumns = ["id"],
        childColumns = ["tripId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index("tripId")]
)
data class PaymentEntity(
    @PrimaryKey val id: String,
    val tripId: String,
    val payerId: String,
    val recipientId: String,
    val amountCents: Long,
    val date: String,
    val position: Int
)

/** seq to lokalny numer kolejny; po nim wybieramy „zdarzenia od ostatniej synchronizacji”. */
@Entity(
    tableName = "log_events",
    foreignKeys = [ForeignKey(
        entity = TripEntity::class,
        parentColumns = ["id"],
        childColumns = ["tripId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index("tripId"), Index(value = ["eventId"], unique = true)]
)
data class LogEventEntity(
    val eventId: String,
    val tripId: String,
    val deviceId: String,
    val timestamp: Long,
    val type: String,
    val payload: String,
    @PrimaryKey(autoGenerate = true) val seq: Long = 0
)