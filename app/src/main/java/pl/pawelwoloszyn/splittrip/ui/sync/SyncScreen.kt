package pl.pawelwoloszyn.splittrip.ui.sync

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import pl.pawelwoloszyn.splittrip.ui.common.changesLabel
import pl.pawelwoloszyn.splittrip.ui.common.formatDateTime
import pl.pawelwoloszyn.splittrip.ui.common.openAppSettings
import pl.pawelwoloszyn.splittrip.ui.common.rememberNearbyPermission

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SyncScreen(viewModel: SyncViewModel, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val askAndStart = rememberNearbyPermission(viewModel::onPermission)
    val context = LocalContext.current

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Synchronizacja") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Wstecz")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(state.tripName, style = MaterialTheme.typography.titleLarge)
                    Text(state.lastSync?.let { "Zsynchronizowano ${formatDateTime(it)}" } ?: "Jeszcze nie synchronizowano")
                }
            }
            Text(
                "Połóż telefony blisko siebie, włącz na obu Bluetooth i Wi-Fi, a potem na obu kliknij " +
                    "„Synchronizuj”. Internet nie jest potrzebny. Kto dopiero dołącza, wybiera u siebie " +
                    "„Dołącz kodem”."
            )
            StepInfo(state.step)
            if (state.running) {
                OutlinedButton(onClick = viewModel::stop, modifier = Modifier.fillMaxWidth()) { Text("Przerwij") }
            } else {
                Button(onClick = askAndStart, modifier = Modifier.fillMaxWidth()) { Text("Synchronizuj") }
            }
            if ((state.step as? SyncStep.Error)?.permissionDenied == true) {
                OutlinedButton(onClick = { openAppSettings(context) }, modifier = Modifier.fillMaxWidth()) {
                    Text("Otwórz ustawienia aplikacji")
                }
            }
        }
    }
}

@Composable
private fun StepInfo(step: SyncStep) {
    when (step) {
        SyncStep.Ready -> Unit
        SyncStep.Searching -> Progress("Szukam drugiego telefonu…")
        SyncStep.Exchanging -> Progress("Wymieniam dane…")
        is SyncStep.Finished -> Text(
            text = if (step.received == 0 && step.sent == 0) "Gotowe. Dane były już aktualne."
            else "Gotowe. Pobrano: ${changesLabel(step.received)}, wysłano: ${changesLabel(step.sent)}.",
            style = MaterialTheme.typography.titleMedium
        )
        is SyncStep.Error -> Text(step.message, color = MaterialTheme.colorScheme.error)
    }
}

/** Kółko z opisem, używane też przy dołączaniu do wyjazdu. */
@Composable
fun Progress(label: String) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        CircularProgressIndicator()
        Text(label, textAlign = TextAlign.Center)
    }
}
