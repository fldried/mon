package com.tofu.pokedex.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.ViewList
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.tofu.pokedex.data.PokeRepository
import com.tofu.pokedex.data.PokemonListEntry
import com.tofu.pokedex.data.TypeChart
import com.tofu.pokedex.data.prettify
import com.tofu.pokedex.data.typeName
import com.tofu.pokedex.data.spriteUrl

private sealed interface HomeState {
    data object Loading : HomeState
    data class Ready(val entries: List<PokemonListEntry>) : HomeState
    data class Error(val message: String) : HomeState
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    repository: PokeRepository,
    settings: AppSettings,
    favorites: Set<Int>,
    viewMode: HomeViewMode,
    onViewModeChange: (HomeViewMode) -> Unit,
    onToggleFavorite: (Int) -> Unit,
    onPokemonClick: (Int) -> Unit,
    onTeamClick: () -> Unit,
    onSettingsClick: () -> Unit
) {
    var state by remember { mutableStateOf<HomeState>(HomeState.Loading) }
    var query by remember { mutableStateOf("") }
    var favoritesOnly by remember { mutableStateOf(false) }
    var reloadKey by remember { mutableStateOf(0) }

    // Search filters (session only, not persisted). Each selected filter
    // resolves to a set of species ids via PokéAPI; the list shows the
    // intersection of all active filters, search text, and favorites.
    val de = settings.language == "de"
    var filtersExpanded by remember { mutableStateOf(false) }
    var selectedType by remember { mutableStateOf<String?>(null) }
    var typeIds by remember { mutableStateOf<Set<Int>?>(null) }
    var selectedGeneration by remember { mutableStateOf<Int?>(null) }
    var generationIds by remember { mutableStateOf<Set<Int>?>(null) }
    var abilityQuery by remember { mutableStateOf("") }
    var selectedAbility by remember { mutableStateOf<String?>(null) }
    var abilityIds by remember { mutableStateOf<Set<Int>?>(null) }
    var abilityNames by remember { mutableStateOf<List<String>>(emptyList()) }
    var filtersLoading by remember { mutableStateOf(0) }
    var filterError by remember { mutableStateOf<String?>(null) }
    val activeFilterCount = listOfNotNull(
        selectedType, selectedGeneration, selectedAbility
    ).size

    LaunchedEffect(selectedType) {
        val type = selectedType
        if (type == null) {
            typeIds = null
        } else {
            filtersLoading++
            filterError = null
            runCatching { repository.pokemonIdsByType(type) }
                .onSuccess { if (selectedType == type) typeIds = it }
                .onFailure {
                    if (selectedType == type) {
                        filterError =
                            if (de) "Typ-Filter konnte nicht geladen werden."
                            else "Couldn't load the type filter."
                        selectedType = null
                    }
                }
            filtersLoading--
        }
    }
    LaunchedEffect(selectedGeneration) {
        val generation = selectedGeneration
        if (generation == null) {
            generationIds = null
        } else {
            filtersLoading++
            filterError = null
            runCatching { repository.pokemonIdsByGeneration(generation) }
                .onSuccess {
                    if (selectedGeneration == generation) generationIds = it
                }
                .onFailure {
                    if (selectedGeneration == generation) {
                        filterError =
                            if (de) "Generationen-Filter konnte nicht geladen werden."
                            else "Couldn't load the generation filter."
                        selectedGeneration = null
                    }
                }
            filtersLoading--
        }
    }
    LaunchedEffect(selectedAbility) {
        val ability = selectedAbility
        if (ability == null) {
            abilityIds = null
        } else {
            filtersLoading++
            filterError = null
            runCatching { repository.pokemonIdsByAbility(ability) }
                .onSuccess { if (selectedAbility == ability) abilityIds = it }
                .onFailure {
                    if (selectedAbility == ability) {
                        filterError =
                            if (de) "Fähigkeiten-Filter konnte nicht geladen werden."
                            else "Couldn't load the ability filter."
                        selectedAbility = null
                    }
                }
            filtersLoading--
        }
    }
    // Ability slug list for autocomplete, fetched once when filters open.
    LaunchedEffect(filtersExpanded) {
        if (filtersExpanded && abilityNames.isEmpty()) {
            abilityNames = runCatching { repository.abilityNames() }
                .getOrDefault(emptyList())
        }
    }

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
                    IconButton(onClick = onTeamClick) {
                        Icon(
                            Icons.Filled.Groups,
                            contentDescription = if (settings.language == "de") "Team" else "Team"
                        )
                    }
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

            Row(
                Modifier
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = !favoritesOnly,
                    onClick = { favoritesOnly = false },
                    label = { Text(if (settings.language == "de") "Alle" else "All") }
                )
                FilterChip(
                    selected = favoritesOnly,
                    onClick = { favoritesOnly = true },
                    label = {
                        Text(
                            (if (settings.language == "de") "Favoriten" else "Favorites") +
                                " (${favorites.size})"
                        )
                    },
                    leadingIcon = {
                        Icon(
                            Icons.Filled.Star,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                )
                FilterChip(
                    selected = filtersExpanded || activeFilterCount > 0,
                    onClick = { filtersExpanded = !filtersExpanded },
                    label = {
                        Text(
                            "Filter" +
                                if (activeFilterCount > 0) " ($activeFilterCount)"
                                else ""
                        )
                    },
                    leadingIcon = {
                        Icon(
                            Icons.Filled.FilterList,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                )
                FilterChip(
                    selected = viewMode == HomeViewMode.LIST,
                    onClick = { onViewModeChange(HomeViewMode.LIST) },
                    label = {
                        Icon(
                            Icons.Filled.ViewList,
                            contentDescription =
                                if (settings.language == "de") "Listenansicht"
                                else "List view",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                )
                FilterChip(
                    selected = viewMode == HomeViewMode.TILES,
                    onClick = { onViewModeChange(HomeViewMode.TILES) },
                    label = {
                        Icon(
                            Icons.Filled.GridView,
                            contentDescription =
                                if (settings.language == "de")
                                    "Kachelansicht (nur Bilder, keine Namen)"
                                else "Tiles view (images only, no names)",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                )
            }

            // Active filters stay visible (and removable) even when the
            // filter panel is collapsed.
            if (activeFilterCount > 0) {
                Row(
                    Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    selectedType?.let { type ->
                        FilterChip(
                            selected = true,
                            onClick = { selectedType = null },
                            label = { Text(typeName(type, de)) },
                            trailingIcon = {
                                Icon(
                                    Icons.Filled.Close,
                                    contentDescription =
                                        if (de) "Typ-Filter entfernen"
                                        else "Clear type filter",
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        )
                    }
                    selectedGeneration?.let { generation ->
                        FilterChip(
                            selected = true,
                            onClick = { selectedGeneration = null },
                            label = {
                                Text(
                                    (if (de) "Generation " else "Gen ") +
                                        romanNumeral(generation)
                                )
                            },
                            trailingIcon = {
                                Icon(
                                    Icons.Filled.Close,
                                    contentDescription =
                                        if (de) "Generationen-Filter entfernen"
                                        else "Clear generation filter",
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        )
                    }
                    selectedAbility?.let { ability ->
                        FilterChip(
                            selected = true,
                            onClick = {
                                selectedAbility = null
                                abilityQuery = ""
                            },
                            label = { Text(prettify(ability)) },
                            trailingIcon = {
                                Icon(
                                    Icons.Filled.Close,
                                    contentDescription =
                                        if (de) "Fähigkeiten-Filter entfernen"
                                        else "Clear ability filter",
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        )
                    }
                    if (filtersLoading > 0) {
                        CircularProgressIndicator(Modifier.size(18.dp))
                    }
                }
            }
            filterError?.let { error ->
                Text(
                    error,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)
                )
            }

            if (filtersExpanded) {
                Column(Modifier.padding(vertical = 4.dp)) {
                    Text(
                        if (de) "Typ" else "Type",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                    Row(
                        Modifier
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TypeChart.types.forEach { type ->
                            FilterChip(
                                selected = selectedType == type,
                                onClick = {
                                    selectedType =
                                        if (selectedType == type) null else type
                                },
                                label = { Text(typeName(type, de)) }
                            )
                        }
                    }
                    Text(
                        if (de) "Generation" else "Generation",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                    Row(
                        Modifier
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        (1..9).forEach { generation ->
                            FilterChip(
                                selected = selectedGeneration == generation,
                                onClick = {
                                    selectedGeneration =
                                        if (selectedGeneration == generation) null
                                        else generation
                                },
                                label = { Text(romanNumeral(generation)) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = abilityQuery,
                        onValueChange = { abilityQuery = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        placeholder = {
                            Text(
                                if (de) "Fähigkeit filtern, z. B. Schwebe…"
                                else "Filter by ability, e.g. Levitate…"
                            )
                        },
                        singleLine = true,
                        trailingIcon = {
                            if (abilityQuery.isNotEmpty() ||
                                selectedAbility != null
                            ) {
                                IconButton(onClick = {
                                    abilityQuery = ""
                                    selectedAbility = null
                                }) {
                                    Icon(
                                        Icons.Filled.Close,
                                        contentDescription =
                                            if (de) "Fähigkeiten-Filter entfernen"
                                            else "Clear ability filter"
                                    )
                                }
                            }
                        }
                    )
                    // Autocomplete over ability slugs (English names;
                    // PokéAPI has no bulk localized ability list).
                    val abilityNeedle = abilityQuery.trim().lowercase()
                        .replace(' ', '-')
                    if (abilityNeedle.length >= 2 &&
                        abilityNeedle != selectedAbility
                    ) {
                        val suggestions = abilityNames
                            .filter { it.contains(abilityNeedle) }
                            .take(8)
                        if (suggestions.isNotEmpty()) {
                            FlowRow(
                                Modifier.padding(
                                    horizontal = 16.dp, vertical = 4.dp
                                ),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                suggestions.forEach { slug ->
                                    FilterChip(
                                        selected = false,
                                        onClick = {
                                            selectedAbility = slug
                                            abilityQuery = prettify(slug)
                                        },
                                        label = { Text(prettify(slug)) }
                                    )
                                }
                            }
                        }
                    }
                    if (activeFilterCount > 0) {
                        Button(
                            onClick = {
                                selectedType = null
                                selectedGeneration = null
                                selectedAbility = null
                                abilityQuery = ""
                            },
                            modifier = Modifier.padding(
                                horizontal = 16.dp, vertical = 4.dp
                            )
                        ) {
                            Text(if (de) "Alle Filter zurücksetzen"
                            else "Clear all filters")
                        }
                    }
                }
            }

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
                    val filtered = remember(
                        s.entries, query, settings.language, favoritesOnly,
                        favorites, typeIds, generationIds, abilityIds
                    ) {
                        val q = query.trim().lowercase()
                        s.entries.filter { entry ->
                            (!favoritesOnly || entry.id in favorites) &&
                                (typeIds == null || entry.id in typeIds) &&
                                (generationIds == null ||
                                    entry.id in generationIds) &&
                                (abilityIds == null || entry.id in abilityIds) &&
                                (q.isEmpty() ||
                                    entry.slug.contains(q) ||
                                    entry.displayName(settings.language)
                                        .lowercase().contains(q) ||
                                    entry.id.toString() == q)
                        }
                    }
                    if (activeFilterCount > 0 || query.isNotBlank()) {
                        Text(
                            "${filtered.size} Pokémon",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(
                                horizontal = 16.dp, vertical = 2.dp
                            )
                        )
                    }
                    if (filtered.isEmpty()) {
                        Box(Modifier.fillMaxSize(), Alignment.Center) {
                            Text(
                                when {
                                    favoritesOnly && favorites.isEmpty() ->
                                        if (settings.language == "de")
                                            "Noch keine Favoriten. Tippe auf den Stern " +
                                                "bei einem Pokémon."
                                        else "No favorites yet. Tap the star " +
                                            "on a Pokémon."
                                    else ->
                                        if (settings.language == "de") "Nichts gefunden."
                                        else "Nothing found."
                                },
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(24.dp)
                            )
                        }
                    } else if (viewMode == HomeViewMode.TILES) {
                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(minSize = 96.dp),
                            contentPadding = PaddingValues(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(filtered, key = { it.id }) { entry ->
                                PokemonTile(
                                    entry = entry,
                                    settings = settings,
                                    isFavorite = entry.id in favorites,
                                    onToggleFavorite = { onToggleFavorite(entry.id) },
                                    onClick = { onPokemonClick(entry.id) }
                                )
                            }
                        }
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(vertical = 8.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(filtered, key = { it.id }) { entry ->
                                PokemonRow(
                                    entry = entry,
                                    settings = settings,
                                    isFavorite = entry.id in favorites,
                                    onToggleFavorite = { onToggleFavorite(entry.id) },
                                    onClick = { onPokemonClick(entry.id) }
                                )
                            }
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
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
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
        Column(
            Modifier
                .weight(1f)
                .padding(start = 16.dp)
        ) {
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
        IconButton(onClick = onToggleFavorite) {
            Icon(
                if (isFavorite) Icons.Filled.Star else Icons.Filled.StarBorder,
                contentDescription = when {
                    isFavorite && settings.language == "de" -> "Favorit entfernen"
                    isFavorite -> "Remove favorite"
                    settings.language == "de" -> "Als Favorit markieren"
                    else -> "Mark as favorite"
                },
                tint = if (isFavorite) Color(0xFFFFCA28)
                else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * Image-only tile for [HomeViewMode.TILES]: no name, no dex number —
 * just the artwork/sprite, with the favorite star in the corner.
 */
@Composable
private fun PokemonTile(
    entry: PokemonListEntry,
    settings: AppSettings,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    onClick: () -> Unit
) {
    val artwork = settings.spriteStyle == SpriteStyle.ARTWORK
    Box(
        Modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onClick)
    ) {
        AsyncImage(
            model = ImageRequest.Builder(LocalContext.current)
                .data(spriteUrl(entry.id, artwork))
                .crossfade(true)
                .build(),
            // Not shown visually; keeps the tile identifiable for
            // screen readers even though names are hidden.
            contentDescription = entry.displayName(settings.language),
            modifier = Modifier
                .fillMaxSize()
                .padding(8.dp),
            contentScale = ContentScale.Fit
        )
        IconButton(
            onClick = onToggleFavorite,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .size(36.dp)
        ) {
            Icon(
                if (isFavorite) Icons.Filled.Star else Icons.Filled.StarBorder,
                contentDescription = when {
                    isFavorite && settings.language == "de" -> "Favorit entfernen"
                    isFavorite -> "Remove favorite"
                    settings.language == "de" -> "Als Favorit markieren"
                    else -> "Mark as favorite"
                },
                tint = if (isFavorite) Color(0xFFFFCA28)
                else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

private fun romanNumeral(n: Int): String = when (n) {
    1 -> "I"
    2 -> "II"
    3 -> "III"
    4 -> "IV"
    5 -> "V"
    6 -> "VI"
    7 -> "VII"
    8 -> "VIII"
    9 -> "IX"
    else -> n.toString()
}
