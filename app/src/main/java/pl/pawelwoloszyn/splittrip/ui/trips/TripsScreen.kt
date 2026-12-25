package pl.pawelwoloszyn.splittrip.ui.trips

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.LocalDate
import pl.pawelwoloszyn.splittrip.ui.common.BalanceText
import pl.pawelwoloszyn.splittrip.ui.common.formatDate
import pl.pawelwoloszyn.splittrip.ui.common.peopleLabel
import pl.pawelwoloszyn.splittrip.ui.theme.SplitTripTheme

/** Łączy ekran z ViewModelem. Sam wygląd jest niżej, w TripsContent. */
@Composable
fun TripsScreen(
    viewModel: TripsViewModel,
    onNewTrip: () -> Unit,
    onJoin: () -> Unit,
    onTripClick: (String) -> Unit
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.load() }
    TripsContent(state = state, onNewTrip = onNewTrip, onJoin = onJoin, onTripClick = onTripClick)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TripsContent(
    state: TripsUiState,
    onNewTrip: () -> Unit,
    onJoin: () -> Unit,
    onTripClick: (String) -> Unit
) {
    Scaffold(
        topBar = { TopAppBar(title = { Text("Moje wyjazdy") }) },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onNewTrip,
                icon = { Icon(Icons.Default.Add, contentDescription = "Nowy wyjazd") },
                text = { Text("Nowy wyjazd") }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentAlignment = Alignment.Center
        ) {
            when {
                state.loading -> CircularProgressIndicator()
                state.trips.isEmpty() -> Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(24.dp)
                ) {
                    Text(
                        text = "Nie masz jeszcze żadnego wyjazdu.\nZałóż pierwszy przyciskiem poniżej.",
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    JoinCard(onJoin)
                }
                else -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    // dolny margines, żeby przycisk nie zasłaniał ostatniej karty
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(state.trips, key = { it.id }) { trip ->
                        TripCard(trip, onClick = { onTripClick(trip.id) })
                    }
                    item { JoinCard(onJoin) }
                }
            }
        }
    }
}

@Composable
private fun JoinCard(onJoin: () -> Unit) {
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

@Composable
private fun TripCard(trip: TripCardUi, onClick: () -> Unit) {
    ElevatedCard(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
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

@Preview
@Composable
private fun TripsPreview() {
    val day = LocalDate.of(2026, 7, 1)
    SplitTripTheme(dynamicColor = false) {
        TripsContent(
            state = TripsUiState(
                loading = false,
                trips = listOf(
                    TripCardUi("1", "Włochy", day, 4, "EUR", 42345, closed = false),
                    TripCardUi("2", "Tatry", day, 5, "PLN", -8720, closed = false),
                    TripCardUi("3", "Barcelona", day, 1, "PLN", 0, closed = true)
                )
            ),
            onNewTrip = {},
            onJoin = {},
            onTripClick = {}
        )
    }
}
