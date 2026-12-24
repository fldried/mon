package com.tofu.pokedex.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.tofu.pokedex.data.PokeRepository
import com.tofu.pokedex.data.PokemonListEntry
import com.tofu.pokedex.data.spriteUrl

private sealed interface HomeState {
    data object Loading : HomeState
    data class Ready(val entries: List<PokemonListEntry>) : HomeState
    data class Error(val message: String) : HomeState
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    repository: PokeRepository,
    settings: AppSettings,
    onPokemonClick: (Int) -> Unit,
    onSettingsClick: () -> Unit
) {
    var state by remember { mutableStateOf<HomeState>(HomeState.Loading) }
    var query by remember { mutableStateOf("") }
    var reloadKey by remember { mutableStateOf(0) }

    LaunchedEffect(reloadKey) {
        state = HomeState.Loading
        state = runCatching { HomeState.Ready(repository.pokemonList()) }
            .getOrElse { HomeState.Error(it.message ?: "Failed to load") }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Pokédex") },
                actions = {
                    IconButton(onClick = onSettingsClick) {
                        Icon(Icons.Filled.Settings, contentDescription = "Settings")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                placeholder = {
                    Text(if (settings.language == "de") "Pokémon suchen…" else "Search Pokémon…")
                },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true
            )

            when (val s = state) {
                HomeState.Loading -> Box(Modifier.fillMaxSize(), Alignment.Center) {
                    CircularProgressIndicator()
                }
                is HomeState.Error -> Column(
                    Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text("Couldn't load the Pokédex.\n${s.message}")
                    Button(onClick = { reloadKey++ }, Modifier.padding(top = 16.dp)) {
                        Text("Retry")
                    }
                }
                is HomeState.Ready -> {
                    val filtered = remember(s.entries, query, settings.language) {
                        val q = query.trim().lowercase()
                        if (q.isEmpty()) s.entries
                        else s.entries.filter { entry ->
                            entry.slug.contains(q) ||
                                entry.displayName(settings.language).lowercase().contains(q) ||
                                entry.id.toString() == q
                        }
                    }
                    LazyColumn(
                        contentPadding = PaddingValues(vertical = 8.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(filtered, key = { it.id }) { entry ->
                            PokemonRow(entry, settings) { onPokemonClick(entry.id) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PokemonRow(
    entry: PokemonListEntry,
    settings: AppSettings,
    onClick: () -> Unit
) {
    val artwork = settings.spriteStyle == SpriteStyle.ARTWORK
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AsyncImage(
            model = ImageRequest.Builder(LocalContext.current)
                .data(spriteUrl(entry.id, artwork))
                .crossfade(true)
                .build(),
            contentDescription = entry.displayName(settings.language),
            modifier = Modifier.size(if (artwork) 56.dp else 48.dp),
            contentScale = ContentScale.Fit
        )
        Column(Modifier.padding(start = 16.dp)) {
            Text(
                entry.displayName(settings.language),
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                "#%04d".format(entry.id),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
