package pl.pawelwoloszyn.splittrip.ui.trips

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.LocalDate
import pl.pawelwoloszyn.splittrip.ui.theme.SplitTripTheme

/** Łączy ekran z ViewModelem. Sam wygląd jest niżej, w TripsContent. */
@Composable
fun TripsScreen(
    viewModel: TripsViewModel,
    onBack: () -> Unit,
    onNewTrip: () -> Unit,
    onJoin: () -> Unit,
    onTripClick: (String) -> Unit
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.load() }
    TripsContent(
        state = state,
        onQueryChange = viewModel::onQueryChange,
        onFilterChange = viewModel::onFilterChange,
        onBack = onBack,
        onNewTrip = onNewTrip,
        onJoin = onJoin,
        onTripClick = onTripClick
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TripsContent(
    state: TripsUiState,
    onQueryChange: (String) -> Unit,
    onFilterChange: (TripsFilter) -> Unit,
    onBack: () -> Unit,
    onNewTrip: () -> Unit,
    onJoin: () -> Unit,
    onTripClick: (String) -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Moje wyjazdy") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Wstecz")
                    }
                }
            )
        },
        floatingActionButton = { NewTripButton(onNewTrip, onJoin) }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            // dolny margines, żeby przycisk nie zasłaniał końca listy
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                OutlinedTextField(
                    value = state.query,
                    onValueChange = onQueryChange,
                    placeholder = { Text("Szukaj wyjazdów") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    shape = CircleShape,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TripsFilter.entries.forEach { filter ->
                        FilterChip(
                            selected = state.filter == filter,
                            onClick = { onFilterChange(filter) },
                            label = { Text(filter.label) }
                        )
                    }
                }
            }
            if (!state.loading && state.visibleTrips.isEmpty()) {
                item {
                    Text("Brak wyjazdów do pokazania", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            items(state.visibleTrips, key = { it.id }) { trip ->
                TripCard(trip, onClick = { onTripClick(trip.id) })
            }
            item { JoinCard(onJoin) }
        }
    }
}

@Preview
@Composable
private fun TripsPreview() {
    val day = LocalDate.of(2026, 7, 1)
    SplitTripTheme {
        TripsContent(
            state = TripsUiState(
                loading = false,
                trips = listOf(
                    TripCardUi("1", "Włochy", day, 4, "EUR", 42345, closed = false),
                    TripCardUi("2", "Tatry", day, 5, "PLN", -8720, closed = false),
                    TripCardUi("3", "Barcelona", day, 1, "PLN", 0, closed = true)
                ),
                filter = TripsFilter.ALL
            ),
            onQueryChange = {},
            onFilterChange = {},
            onBack = {},
            onNewTrip = {},
            onJoin = {},
            onTripClick = {}
        )
    }
}
