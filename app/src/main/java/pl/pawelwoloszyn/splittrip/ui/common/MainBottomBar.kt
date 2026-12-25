package pl.pawelwoloszyn.splittrip.ui.common

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.painterResource
import pl.pawelwoloszyn.splittrip.R

enum class MainTab(val label: String) {
    TRIPS("Wyjazdy"),
    SETTLEMENTS("Rozliczenia"),
    SETTINGS("Ustawienia")
}

/** Dolna nawigacja, widoczna tylko na trzech głównych ekranach. */
@Composable
fun MainBottomBar(selected: MainTab, onSelect: (MainTab) -> Unit) {
    NavigationBar {
        MainTab.entries.forEach { tab ->
            NavigationBarItem(
                selected = tab == selected,
                onClick = { onSelect(tab) },
                icon = { Icon(iconOf(tab), contentDescription = null) },
                label = { Text(tab.label) }
            )
        }
    }
}

@Composable
private fun iconOf(tab: MainTab): Painter = when (tab) {
    MainTab.TRIPS -> painterResource(R.drawable.ic_trips)
    MainTab.SETTLEMENTS -> painterResource(R.drawable.ic_settlements)
    MainTab.SETTINGS -> rememberVectorPainter(Icons.Default.Settings)
}
