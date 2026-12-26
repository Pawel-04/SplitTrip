package pl.pawelwoloszyn.splittrip.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import kotlinx.coroutines.launch
import pl.pawelwoloszyn.splittrip.ui.common.MainBottomBar
import pl.pawelwoloszyn.splittrip.ui.common.MainTab

/** Trzy główne zakładki obok siebie. Można je przesuwać palcem albo wybierać na dolnym pasku. */
@Composable
fun MainScreen(
    trips: @Composable () -> Unit,
    settlements: @Composable () -> Unit,
    settings: @Composable () -> Unit
) {
    val pager = rememberPagerState { MainTab.entries.size }
    val scope = rememberCoroutineScope()
    fun show(tab: MainTab) {
        scope.launch { pager.animateScrollToPage(tab.ordinal) }
    }

    // „Wstecz” z Rozliczeń i Ustawień wraca na Start, a dopiero stamtąd zamyka aplikację
    BackHandler(enabled = pager.currentPage != MainTab.TRIPS.ordinal) { show(MainTab.TRIPS) }

    Scaffold(
        bottomBar = { MainBottomBar(MainTab.entries[pager.targetPage], ::show) },
        // górny pasek i odstęp od krawędzi ekranu ma każda zakładka własny
        contentWindowInsets = WindowInsets(0)
    ) { innerPadding ->
        HorizontalPager(
            state = pager,
            // sąsiednia zakładka wczytuje dane wcześniej, więc nie wjeżdża pusta
            beyondViewportPageCount = 1,
            modifier = Modifier.padding(innerPadding).consumeWindowInsets(innerPadding)
        ) { page ->
            when (MainTab.entries[page]) {
                MainTab.TRIPS -> trips()
                MainTab.SETTLEMENTS -> settlements()
                MainTab.SETTINGS -> settings()
            }
        }
    }
}
