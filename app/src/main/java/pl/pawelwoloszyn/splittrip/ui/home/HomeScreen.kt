package pl.pawelwoloszyn.splittrip.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import pl.pawelwoloszyn.splittrip.ui.common.DebtSummaryCard
import pl.pawelwoloszyn.splittrip.ui.common.InitialAvatar
import pl.pawelwoloszyn.splittrip.ui.trips.JoinCard
import pl.pawelwoloszyn.splittrip.ui.trips.TripCard

/** Ekran startowy: podsumowanie, trzy aktywne wyjazdy i ostatnie aktywności. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    bottomBar: @Composable () -> Unit,
    onNewTrip: () -> Unit,
    onJoin: () -> Unit,
    onAllTrips: () -> Unit,
    onTripClick: (String) -> Unit
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.load() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("SplitTrip") },
                actions = {
                    IconButton(onClick = onAllTrips) {
                        Icon(Icons.Default.Search, contentDescription = "Szukaj wyjazdów")
                    }
                }
            )
        },
        bottomBar = bottomBar,
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onNewTrip,
                icon = { Icon(Icons.Default.Add, contentDescription = "Nowy wyjazd") },
                text = { Text("Nowy wyjazd") }
            )
        }
    ) { innerPadding ->
        if (state.loading) return@Scaffold
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            // dolny margines, żeby przycisk nie zasłaniał końca listy
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                val greeting = if (state.userName.isBlank()) "Cześć!" else "Cześć, ${state.userName}"
                Text(greeting, style = MaterialTheme.typography.headlineSmall)
            }
            item { DebtSummaryCard(state.owed, state.toReceive) }
            item {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Aktywne wyjazdy",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f)
                    )
                    if (state.hasAnyTrip) {
                        TextButton(onClick = onAllTrips) { Text("Zobacz wszystkie") }
                    }
                }
            }
            if (state.activeTrips.isEmpty()) {
                item {
                    Text(
                        text = "Nie masz aktywnych wyjazdów. Załóż nowy przyciskiem poniżej.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                item { JoinCard(onJoin) }
            }
            items(state.activeTrips, key = { it.id }) { trip ->
                TripCard(trip, onClick = { onTripClick(trip.id) })
            }
            if (state.activity.isNotEmpty()) {
                item { Text("Ostatnie aktywności", style = MaterialTheme.typography.titleMedium) }
            }
            items(state.activity, key = { it.id }) { ActivityRow(it) }
        }
    }
}

@Composable
private fun ActivityRow(activity: ActivityUi) {
    ListItem(
        leadingContent = { InitialAvatar(activity.tripName) },
        headlineContent = { Text(activity.title) },
        supportingContent = { Text(activity.tripName) },
        trailingContent = activity.amount?.let { amount ->
            { Text(amount, style = MaterialTheme.typography.titleMedium) }
        }
    )
    HorizontalDivider()
}
