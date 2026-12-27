package com.tofu.pokedex

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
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
import kotlinx.coroutines.CoroutineScope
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
                            DetailDestination(
                                navController = navController,
                                pokemonId = id,
                                speciesId = id,
                                currentRoute = "detail/{id}",
                                repository = repository,
                                settings = settings,
                                favorites = favorites,
                                team = team,
                                scope = scope,
                                settingsStore = settingsStore
                            )
                        }
                        // Form pages (Mega, regional, Gmax, ...): pokemonId is
                        // the variety id (>= 10000), speciesId the dex number.
                        composable(
                            route = "form/{pokemonId}/{speciesId}",
                            arguments = listOf(
                                navArgument("pokemonId") { type = NavType.IntType },
                                navArgument("speciesId") { type = NavType.IntType }
                            )
                        ) { backStackEntry ->
                            val pokemonId =
                                backStackEntry.arguments?.getInt("pokemonId") ?: 1
                            val speciesId =
                                backStackEntry.arguments?.getInt("speciesId") ?: pokemonId
                            DetailDestination(
                                navController = navController,
                                pokemonId = pokemonId,
                                speciesId = speciesId,
                                currentRoute = "form/{pokemonId}/{speciesId}",
                                repository = repository,
                                settings = settings,
                                favorites = favorites,
                                team = team,
                                scope = scope,
                                settingsStore = settingsStore
                            )
                        }
                        composable("team") {
                            TeamScreen(
                                repository = repository,
                                settings = settings,
                                team = team,
                                favorites = favorites,
                                onBack = { navController.popBackStack() },
                                onPokemonClick = { pokemonId, speciesId ->
                                    if (pokemonId == speciesId) {
                                        navController.navigate("detail/$pokemonId")
                                    } else {
                                        navController.navigate(
                                            "form/$pokemonId/$speciesId"
                                        )
                                    }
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

/**
 * Shared destination for species pages ("detail/{id}") and form pages
 * ("form/{pokemonId}/{speciesId}"). Favorites key off the species; the team
 * stores the exact pokemon id, so a Mega can be a team member. Swiping goes
 * to the neighbouring species page, replacing the current entry.
 */
@Composable
private fun DetailDestination(
    navController: NavHostController,
    pokemonId: Int,
    speciesId: Int,
    currentRoute: String,
    repository: PokeRepository,
    settings: AppSettings,
    favorites: Set<Int>,
    team: List<Int>,
    scope: CoroutineScope,
    settingsStore: SettingsStore
) {
    DetailScreen(
        pokemonId = pokemonId,
        speciesId = speciesId,
        repository = repository,
        settings = settings,
        isFavorite = speciesId in favorites,
        onToggleFavorite = {
            scope.launch { settingsStore.toggleFavorite(speciesId) }
        },
        team = team,
        onAddToTeam = {
            scope.launch { settingsStore.addToTeam(pokemonId) }
        },
        onRemoveFromTeam = {
            scope.launch { settingsStore.removeFromTeam(pokemonId) }
        },
        onBack = { navController.popBackStack() },
        onPokemonClick = { nextId ->
            navController.navigate("detail/$nextId")
        },
        onSwipeToPokemon = { nextSpeciesId ->
            // Replace the current entry instead of stacking: back returns
            // toward home, not through every swiped Pokémon.
            navController.navigate("detail/$nextSpeciesId") {
                popUpTo(currentRoute) { inclusive = true }
                launchSingleTop = true
            }
        },
        onFormClick = { formPokemonId, formSpeciesId ->
            // The default form is the species page itself.
            if (formPokemonId == formSpeciesId) {
                navController.navigate("detail/$formSpeciesId")
            } else {
                navController.navigate("form/$formPokemonId/$formSpeciesId")
            }
        }
    )
}
