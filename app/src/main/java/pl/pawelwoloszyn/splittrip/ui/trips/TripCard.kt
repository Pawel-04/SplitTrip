package pl.pawelwoloszyn.splittrip.ui.trips

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import pl.pawelwoloszyn.splittrip.domain.Trip
import pl.pawelwoloszyn.splittrip.domain.UserIdentity
import pl.pawelwoloszyn.splittrip.logic.SettlementPlanner
import pl.pawelwoloszyn.splittrip.ui.common.BalanceText
import pl.pawelwoloszyn.splittrip.ui.common.InitialAvatar
import pl.pawelwoloszyn.splittrip.ui.common.formatDate
import pl.pawelwoloszyn.splittrip.ui.common.peopleLabel

/** Dane jednej karty wyjazdu. Używają jej ekran Start i lista „Moje wyjazdy”. */
data class TripCardUi(
    val id: String,
    val name: String,
    val startDate: LocalDate,
    val peopleCount: Int,
    val currency: String,
    val myBalanceCents: Long,
    val closed: Boolean
)

fun Trip.toCard(planner: SettlementPlanner, identity: UserIdentity) = TripCardUi(
    id = id,
    name = name,
    startDate = startDate,
    peopleCount = participants.size,
    currency = currency,
    myBalanceCents = planner.calculateBalances(this)[identity.participantIn(id)] ?: 0L,
    closed = isClosed()
)

@Composable
fun TripCard(trip: TripCardUi, onClick: () -> Unit) {
    ElevatedCard(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            InitialAvatar(trip.name)
            Column(modifier = Modifier.weight(1f)) {
                Text(trip.name, style = MaterialTheme.typography.titleMedium)
                val status = if (trip.closed) " · zamknięty" else ""
                Text(
                    text = "${formatDate(trip.startDate)} · ${peopleLabel(trip.peopleCount)}$status",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            BalanceText(trip.myBalanceCents, trip.currency)
        }
    }
}

@Composable
fun JoinCard(onJoin: () -> Unit) {
    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("Masz kod zaproszenia?")
            OutlinedButton(onClick = onJoin) { Text("Dołącz kodem") }
        }
    }
}
