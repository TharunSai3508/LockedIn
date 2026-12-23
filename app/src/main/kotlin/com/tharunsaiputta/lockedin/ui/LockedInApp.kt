package com.tharunsaiputta.lockedin.ui

import androidx.compose.runtime.Composable
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.tharunsaiputta.lockedin.core.game.GameMode
import com.tharunsaiputta.lockedin.core.ui.HomeExtra
import com.tharunsaiputta.lockedin.ui.history.HistoryScreen
import com.tharunsaiputta.lockedin.ui.home.HomeScreen
import com.tharunsaiputta.lockedin.ui.play.PlayScreen
import com.tharunsaiputta.lockedin.ui.race.RaceScreen
import com.tharunsaiputta.lockedin.ui.results.ReplayScreen
import com.tharunsaiputta.lockedin.ui.results.ResultsScreen
import com.tharunsaiputta.lockedin.ui.tools.ToolsScreen
import com.tharunsaiputta.lockedin.ui.watch.WatchScreen
import kotlinx.serialization.Serializable

/** The screens of the app. */
@Serializable
sealed interface Route {
    @Serializable
    data object Home : Route

    @Serializable
    data object Watch : Route

    @Serializable
    data object Play : Route

    @Serializable
    data object Race : Route

    @Serializable
    data object Tools : Route

    @Serializable
    data object History : Route

    @Serializable
    data class Results(val runFile: String) : Route

    @Serializable
    data class Replay(val runFile: String) : Route

    @Serializable
    data class Extra(val label: String) : Route

    companion object {
        /** The argument that names the run, in both [Results] and [Replay]. */
        const val RUN_FILE = "runFile"
    }
}

@Composable
fun LockedInApp(extras: Set<HomeExtra>) {
    val navigation = rememberNavController()
    val sortedExtras = extras.sortedBy { it.label }
    val goBack: () -> Unit = { navigation.popBackStack(Route.Home, inclusive = false) }
    val openExtra: (HomeExtra) -> Unit = { navigation.open(Route.Extra(it.label)) }
    // Going back from the results leads to Home, not to the finished game.
    val showResults: (String) -> Unit = { file ->
        navigation.navigate(Route.Results(file)) {
            popUpTo(Route.Home)
            launchSingleTop = true
        }
    }

    NavHost(navigation, startDestination = Route.Home) {
        composable<Route.Home> {
            HomeScreen(
                extras = sortedExtras,
                onOpenGame = { mode ->
                    navigation.open(
                        when (mode) {
                            GameMode.WATCH -> Route.Watch
                            GameMode.PLAY -> Route.Play
                            GameMode.RACE -> Route.Race
                        },
                    )
                },
                onOpenExtra = openExtra,
                onOpenTools = { navigation.open(Route.Tools) },
                onOpenHistory = { navigation.open(Route.History) },
            )
        }
        composable<Route.Watch> {
            WatchScreen(
                extras = sortedExtras,
                onBack = goBack,
                onOpenTools = { navigation.open(Route.Tools) },
                onOpenExtra = openExtra,
                onFinished = showResults,
            )
        }
        composable<Route.Play> { PlayScreen(onBack = goBack, onFinished = showResults) }
        composable<Route.Race> { RaceScreen(onBack = goBack, onFinished = showResults) }
        composable<Route.Tools> { ToolsScreen(onBack = { navigation.popBackStack() }) }
        composable<Route.History> {
            HistoryScreen(onBack = goBack, onOpenRun = { navigation.open(Route.Results(it)) })
        }
        composable<Route.Results> { entry ->
            val file = entry.arguments?.getString(Route.RUN_FILE).orEmpty()
            ResultsScreen(
                onReplay = { navigation.open(Route.Replay(file)) },
                // Takes the place of this side, so that Back doesn't go through both.
                onOpenRival = { rival ->
                    navigation.navigate(Route.Results(rival)) { popUpTo<Route.Results> { inclusive = true } }
                },
                onHome = goBack,
            )
        }
        composable<Route.Replay> { ReplayScreen(onBack = { navigation.popBackStack() }) }
        composable<Route.Extra> { entry ->
            val label = entry.arguments?.getString("label")
            sortedExtras.firstOrNull { it.label == label }?.Screen(goBack = { navigation.popBackStack() })
        }
    }
}

/** Two quick taps must not open the same screen twice. */
private fun NavHostController.open(route: Route) = navigate(route) { launchSingleTop = true }
