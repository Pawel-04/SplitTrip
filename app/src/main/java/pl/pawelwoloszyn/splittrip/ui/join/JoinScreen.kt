package pl.pawelwoloszyn.splittrip.ui.join

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import pl.pawelwoloszyn.splittrip.ui.common.rememberNearbyPermission
import pl.pawelwoloszyn.splittrip.ui.sync.Progress

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JoinScreen(viewModel: JoinViewModel, onClose: () -> Unit, onJoined: (String) -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    // Skaner to osobny ekran z biblioteki. Sam prosi o dostęp do aparatu; null = ktoś go zamknął.
    val scanner = rememberLauncherForActivityResult(ScanContract()) { result ->
        result.contents?.let(viewModel::onCodeChange)
    }

    val askPermission = rememberNearbyPermission(viewModel::onPermission)
    LaunchedEffect(state.askPermission) {
        if (state.askPermission) askPermission()
    }

    LaunchedEffect(state.joinedTripId) {
        state.joinedTripId?.let(onJoined)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Dołącz do wyjazdu") },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(Icons.Default.Close, contentDescription = "Zamknij")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            OutlinedButton(
                onClick = {
                    scanner.launch(
                        ScanOptions()
                            .setDesiredBarcodeFormats(ScanOptions.QR_CODE)
                            .setPrompt("Skieruj aparat na kod QR wyjazdu")
                            .setBeepEnabled(false)
                            .setOrientationLocked(false)
                    )
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Skanuj kod QR") }
            OutlinedTextField(
                value = state.code,
                onValueChange = viewModel::onCodeChange,
                label = { Text("Kod zaproszenia") },
                placeholder = { Text("SPLIT-4F7K") },
                singleLine = true,
                isError = state.codeError != null,
                supportingText = {
                    Text(
                        state.codeError
                            ?: if (state.invitation != null) "Wczytano pełne zaproszenie"
                            else "Możesz też wkleić całą wiadomość z zaproszeniem"
                    )
                },
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Characters,
                    autoCorrectEnabled = false
                ),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = state.name,
                onValueChange = viewModel::onNameChange,
                label = { Text("Twoja nazwa") },
                singleLine = true,
                isError = state.nameError != null,
                supportingText = state.nameError?.let { message -> { Text(message) } },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                modifier = Modifier.fillMaxWidth()
            )
            Button(
                onClick = viewModel::join,
                enabled = !state.saving,
                modifier = Modifier.fillMaxWidth()
            ) { Text("Dołącz") }
            state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            if (state.saving) {
                Progress(
                    if (state.online) "Pobieram wyjazd z internetu…"
                    else "Szukam wyjazdu na telefonach w pobliżu…"
                )
            }
            Text(
                "Przez internet dołączysz z dowolnego miejsca, gdy zeskanujesz kod QR albo wkleisz " +
                    "całą wiadomość z zaproszeniem.\n\n" +
                    "Bez internetu albo z samym krótkim kodem połóż telefony blisko siebie, z włączonym " +
                    "Bluetooth i Wi-Fi. Druga osoba musi mieć otwarty ekran „Zaproś uczestników”.",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    state.samePerson?.let { same ->
        AlertDialog(
            onDismissRequest = { viewModel.onSamePerson(false) },
            text = { Text("W tym wyjeździe jest już ${same.participant.displayName}. To Ty?") },
            confirmButton = {
                TextButton(onClick = { viewModel.onSamePerson(true) }) { Text("Tak, to ja") }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.onSamePerson(false) }) { Text("Nie") }
            }
        )
    }
}
