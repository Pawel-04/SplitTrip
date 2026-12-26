package pl.pawelwoloszyn.splittrip.ui.trips

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** Przycisk „Nowy wyjazd”. Wysuwa od dołu wybór: założyć własny czy dołączyć do istniejącego. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewTripButton(onNewTrip: () -> Unit, onJoin: () -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }

    ExtendedFloatingActionButton(
        onClick = { open = true },
        icon = { Icon(Icons.Default.Add, contentDescription = "Nowy wyjazd") },
        text = { Text("Nowy wyjazd") }
    )
    if (open) {
        ModalBottomSheet(onDismissRequest = { open = false }) {
            Choice("Załóż nowy wyjazd", "Będziesz jego organizatorem") {
                open = false
                onNewTrip()
            }
            Choice("Dołącz do istniejącego", "Zeskanuj kod QR albo wpisz kod zaproszenia") {
                open = false
                onJoin()
            }
        }
    }
}

@Composable
private fun Choice(title: String, description: String, onClick: () -> Unit) {
    ListItem(
        modifier = Modifier.clickable(onClick = onClick).padding(horizontal = 8.dp),
        headlineContent = { Text(title) },
        supportingContent = { Text(description) },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent)
    )
}
