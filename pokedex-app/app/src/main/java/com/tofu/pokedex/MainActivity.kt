package com.tofu.pokedex

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.tofu.pokedex.data.PokeRepository
import com.tofu.pokedex.ui.AppSettings
import com.tofu.pokedex.ui.DetailScreen
import com.tofu.pokedex.ui.HomeScreen
import com.tofu.pokedex.ui.HomeViewMode
import com.tofu.pokedex.ui.PokedexTheme
import com.tofu.pokedex.ui.SettingsScreen
import com.tofu.pokedex.ui.SettingsStore
import com.tofu.pokedex.ui.TeamScreen
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val repository = PokeRepository(applicationContext)
        val settingsStore = SettingsStore(applicationContext)

        setContent {
            PokedexTheme {
                Surface(
                    Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    val settings by settingsStore.settings
                        .collectAsState(initial = AppSettings())
                    val homeViewMode by settingsStore.homeViewMode
                        .collectAsState(initial = HomeViewMode.LIST)
                    val favorites by settingsStore.favorites
                        .collectAsState(initial = emptySet())
                    val team by settingsStore.team
                        .collectAsState(initial = emptyList())
                    val scope = rememberCoroutineScope()
                    val navController = rememberNavController()

                    NavHost(navController = navController, startDestination = "home") {
                        composable("home") {
                            HomeScreen(
                                repository = repository,
                                settings = settings,
                                favorites = favorites,
                                viewMode = homeViewMode,
                                onViewModeChange = { mode ->
                                    scope.launch { settingsStore.setHomeViewMode(mode) }
                                },
                                onToggleFavorite = { id ->
                                    scope.launch { settingsStore.toggleFavorite(id) }
                                },
                                onPokemonClick = { id ->
                                    navController.navigate("detail/$id")
                                },
                                onTeamClick = { navController.navigate("team") },
                                onSettingsClick = { navController.navigate("settings") }
                            )
                        }
                        composable(
                            route = "detail/{id}",
                            arguments = listOf(
                                navArgument("id") { type = NavType.IntType }
                            )
                        ) { backStackEntry ->
                            val id = backStackEntry.arguments?.getInt("id") ?: 1
                            DetailScreen(
                                pokemonId = id,
                                repository = repository,
                                settings = settings,
                                isFavorite = id in favorites,
                                onToggleFavorite = {
                                    scope.launch { settingsStore.toggleFavorite(id) }
                                },
                                team = team,
                                onAddToTeam = {
                                    scope.launch { settingsStore.addToTeam(id) }
                                },
                                onRemoveFromTeam = {
                                    scope.launch { settingsStore.removeFromTeam(id) }
                                },
                                onBack = { navController.popBackStack() },
                                onPokemonClick = { nextId ->
                                    navController.navigate("detail/$nextId")
                                },
                                onSwipeToPokemon = { nextId ->
                                    // Replace the current detail entry instead
                                    // of stacking: back returns toward home,
                                    // not through every swiped Pokémon.
                                    navController.navigate("detail/$nextId") {
                                        popUpTo("detail/{id}") { inclusive = true }
                                        launchSingleTop = true
                                    }
                                }
                            )
                        }
                        composable("team") {
                            TeamScreen(
                                repository = repository,
                                settings = settings,
                                team = team,
                                favorites = favorites,
                                onBack = { navController.popBackStack() },
                                onPokemonClick = { id ->
                                    navController.navigate("detail/$id")
                                },
                                onAddToTeam = { id ->
                                    scope.launch { settingsStore.addToTeam(id) }
                                },
                                onRemoveFromTeam = { id ->
                                    scope.launch { settingsStore.removeFromTeam(id) }
                                },
                                onClearTeam = {
                                    scope.launch { settingsStore.clearTeam() }
                                }
                            )
                        }
                        composable("settings") {
                            SettingsScreen(
                                settings = settings,
                                store = settingsStore,
                                onBack = { navController.popBackStack() }
                            )
                        }
                    }
                }
            }
        }
    }
}
