package pl.pawelwoloszyn.splittrip.ui.settings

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
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import pl.pawelwoloszyn.splittrip.domain.UserIdentity

private const val PRIVACY =
    "Wyjazdy, osoby i kwoty są zapisane na tym telefonie. Aplikacja nie ma kont, reklam ani " +
        "modułów śledzących. Synchronizacja w pobliżu przesyła dane wyjazdu, w zaszyfrowanym " +
        "połączeniu, tylko do telefonów, które znają kod zaproszenia. Synchronizacja przez internet " +
        "trzyma wpisy wyjazdu w bazie Google Firebase w zaszyfrowanej postaci: odczyta je tylko " +
        "ktoś, kto dostał zaproszenie. Firebase nadaje telefonowi losowy, anonimowy identyfikator. " +
        "Bluetooth, Wi-Fi, a na " +
        "starszych Androidach także lokalizacja służą wyłącznie do znalezienia tych telefonów. " +
        "Aparat służy wyłącznie do skanowania kodu QR."

/** Ekran jest tak prosty (jedno pole), że nie potrzebuje ViewModelu. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(identity: UserIdentity) {
    // displayName jako klucz: nazwa mogła się zmienić przy dołączaniu do wyjazdu
    var name by rememberSaveable(identity.displayName) { mutableStateOf(identity.displayName) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    Scaffold(
        topBar = { TopAppBar(title = { Text("Ustawienia") }) },
        snackbarHost = { SnackbarHost(snackbar) }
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
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Twoja nazwa") },
                supportingText = { Text("Podpowiadana przy nowych wyjazdach. W obecnych się nie zmieni.") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                modifier = Modifier.fillMaxWidth()
            )
            Button(
                onClick = {
                    identity.displayName = name.trim()
                    scope.launch { snackbar.showSnackbar("Zapisano") }
                },
                enabled = name.isNotBlank()
            ) { Text("Zapisz") }
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Prywatność", style = MaterialTheme.typography.titleMedium)
                    Text(PRIVACY)
                }
            }
        }
    }
}
