package pl.pawelwoloszyn.splittrip

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import pl.pawelwoloszyn.splittrip.ui.AppNavigation
import pl.pawelwoloszyn.splittrip.ui.theme.SplitTripTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as SplitTripApplication).container
        setContent {
            SplitTripTheme {
                AppNavigation(container)
            }
        }
    }
}