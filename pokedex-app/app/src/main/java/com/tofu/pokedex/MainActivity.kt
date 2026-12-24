package com.tofu.pokedex

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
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
import com.tofu.pokedex.ui.PokedexTheme
import com.tofu.pokedex.ui.SettingsScreen
import com.tofu.pokedex.ui.SettingsStore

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
                    val navController = rememberNavController()

                    NavHost(navController = navController, startDestination = "home") {
                        composable("home") {
                            HomeScreen(
                                repository = repository,
                                settings = settings,
                                onPokemonClick = { id ->
                                    navController.navigate("detail/$id")
                                },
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
                                onBack = { navController.popBackStack() },
                                onPokemonClick = { nextId ->
                                    navController.navigate("detail/$nextId")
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
