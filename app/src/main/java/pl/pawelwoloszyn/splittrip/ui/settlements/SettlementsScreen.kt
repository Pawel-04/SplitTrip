package pl.pawelwoloszyn.splittrip.ui.settlements

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import pl.pawelwoloszyn.splittrip.ui.common.BalanceText
import pl.pawelwoloszyn.splittrip.ui.common.InitialAvatar

/** Zakładka „Rozliczenia”: moje przelewy ze wszystkich wyjazdów w jednym miejscu. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettlementsScreen(
    viewModel: SettlementsViewModel,
    bottomBar: @Composable () -> Unit,
    onTripClick: (String) -> Unit
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.load() }

    Scaffold(
        topBar = { TopAppBar(title = { Text("Rozliczenia") }) },
        bottomBar = bottomBar
    ) { innerPadding ->
        if (state.loading) return@Scaffold
        LazyColumn(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            if (state.transfers.isEmpty()) {
                item {
                    Text(
                        text = "Nie masz nic do oddania ani do odzyskania.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
            section("Do oddania", state.toPay, onTripClick)
            section("Do odzyskania", state.toReceive, onTripClick)
        }
    }
}

/** Nagłówek i wiersze jednej grupy. Pustej grupy nie pokazujemy. */
private fun LazyListScope.section(
    title: String,
    transfers: List<MyTransferUi>,
    onTripClick: (String) -> Unit
) {
    if (transfers.isEmpty()) return
    item {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 8.dp)
        )
    }
    items(transfers) { transfer ->
        ListItem(
            modifier = Modifier.clickable { onTripClick(transfer.tripId) },
            leadingContent = { InitialAvatar(transfer.personName) },
            headlineContent = { Text(transfer.personName) },
            supportingContent = { Text(transfer.tripName) },
            trailingContent = {
                val sign = if (transfer.iPay) -1 else 1
                BalanceText(sign * transfer.amountCents, transfer.currency)
            }
        )
        HorizontalDivider()
    }
}
