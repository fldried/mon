package com.tofu.pokedex.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.tofu.pokedex.data.PokeRepository
import com.tofu.pokedex.data.PokemonDetail
import com.tofu.pokedex.data.TypeChart
import com.tofu.pokedex.data.prettify
import com.tofu.pokedex.data.spriteUrl
import com.tofu.pokedex.data.typeName
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

/**
 * Team builder: 6 slots (tap a member for its detail screen, X removes it),
 * quick-add from favorites, and full type-coverage analysis — everything
 * visible at once, nothing hidden behind a dropdown.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TeamScreen(
    repository: PokeRepository,
    settings: AppSettings,
    team: List<Int>,
    favorites: Set<Int>,
    onBack: () -> Unit,
    // (pokemonId, speciesId): team members can be forms (Mega etc.),
    // whose species id differs from their pokemon id.
    onPokemonClick: (pokemonId: Int, speciesId: Int) -> Unit,
    onAddToTeam: (Int) -> Unit,
    onRemoveFromTeam: (Int) -> Unit,
    onClearTeam: () -> Unit
) {
    val de = settings.language == "de"
    var details by remember { mutableStateOf<Map<Int, PokemonDetail>>(emptyMap()) }
    var names by remember { mutableStateOf<Map<Int, String>>(emptyMap()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableStateOf(0) }

    // Types come from each member's detail call (OkHttp-cached); localized
    // names from the bulk list, same as Home.
    LaunchedEffect(team, favorites, settings.language, reloadKey) {
        val ids = (team + favorites).distinct()
        if (ids.isEmpty()) {
            details = emptyMap()
            names = emptyMap()
            loading = false
            error = null
            return@LaunchedEffect
        }
        loading = true
        error = null
        runCatching {
            coroutineScope {
                val listAsync = async {
                    runCatching { repository.pokemonList() }.getOrDefault(emptyList())
                }
                val detailsAsync = ids.map { id ->
                    async { id to runCatching { repository.pokemon(id) }.getOrNull() }
                }
                val loaded = detailsAsync.awaitAll()
                    .mapNotNull { (id, detail) -> detail?.let { id to it } }
                    .toMap()
                if (loaded.isEmpty()) throw IllegalStateException("No Pokémon could be loaded")
                details = loaded
                names = listAsync.await()
                    .associate { it.id to it.displayName(settings.language) }
            }
        }.onFailure { error = it.message ?: "Failed to load" }
        loading = false
    }

    fun displayName(id: Int): String =
        names[id] ?: details[id]?.let { prettify(it.name) } ?: "#%04d".format(id)

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        (if (de) "Team" else "Team") +
                            " (${team.size}/${SettingsStore.MAX_TEAM_SIZE})"
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (team.isNotEmpty()) {
                        TextButton(onClick = onClearTeam) {
                            Text(if (de) "Leeren" else "Clear")
                        }
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    team.forEach { id ->
                        TeamSlot(
                            id = id,
                            name = displayName(id),
                            detail = details[id],
                            settings = settings,
                            de = de,
                            onClick = {
                                onPokemonClick(id, details[id]?.species?.id ?: id)
                            },
                            onRemove = { onRemoveFromTeam(id) }
                        )
                    }
                    repeat(SettingsStore.MAX_TEAM_SIZE - team.size) {
                        EmptySlot(de)
                    }
                    if (team.isEmpty()) {
                        Text(
                            if (de) "Noch leer. Füge Pokémon über ihre Detailseite hinzu " +
                                "oder wähle unten aus deinen Favoriten."
                            else "Empty for now. Add Pokémon from their detail page, " +
                                "or pick from your favorites below.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                }
            }

            if (loading) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(20.dp))
                        Spacer(Modifier.width(12.dp))
                        Text(if (de) "Lade Teamdaten…" else "Loading team data…")
                    }
                }
            }
            error?.let { message ->
                item {
                    Column {
                        Text("Couldn't load team data.\n$message")
                        Button(onClick = { reloadKey++ }, Modifier.padding(top = 12.dp)) {
                            Text("Retry")
                        }
                    }
                }
            }

            val members = team.mapNotNull { details[it] }
            if (members.isNotEmpty()) {
                item { DefensiveCoverage(members, de) }
                item { StabCoverage(members, de) }
            }

            val addableFavorites = favorites.filter { it !in team }.sorted()
            if (addableFavorites.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionTitle(if (de) "Aus Favoriten hinzufügen" else "Add from favorites")
                        addableFavorites.forEach { id ->
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Filled.Star,
                                    contentDescription = null,
                                    tint = Color(0xFFFFCA28),
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    displayName(id),
                                    Modifier
                                        .weight(1f)
                                        .clickable { onPokemonClick(id, id) },
                                    style = MaterialTheme.typography.titleMedium
                                )
                                OutlinedButton(
                                    onClick = { onAddToTeam(id) },
                                    enabled = team.size < SettingsStore.MAX_TEAM_SIZE
                                ) {
                                    Icon(
                                        Icons.Filled.Add,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (de) "Team" else "Team")
                                }
                            }
                        }
                        if (team.size >= SettingsStore.MAX_TEAM_SIZE) {
                            Text(
                                if (de) "Team ist voll (6/6)."
                                else "Team is full (6/6).",
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

// -------------------------------------------------------------------- slots

@Composable
private fun TeamSlot(
    id: Int,
    name: String,
    detail: PokemonDetail?,
    settings: AppSettings,
    de: Boolean,
    onClick: () -> Unit,
    onRemove: () -> Unit
) {
    val artwork = settings.spriteStyle == SpriteStyle.ARTWORK
    Card(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    .data(spriteUrl(id, artwork))
                    .crossfade(true)
                    .build(),
                contentDescription = name,
                modifier = Modifier.size(if (artwork) 56.dp else 48.dp),
                contentScale = ContentScale.Fit
            )
            Column(
                Modifier
                    .weight(1f)
                    .padding(start = 12.dp)
            ) {
                Text(name, style = MaterialTheme.typography.titleMedium)
                Text(
                    "#%04d".format(id),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (detail != null) {
                    Spacer(Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        detail.types.sortedBy { it.slot }.forEach { slot ->
                            SmallTypeChip(slot.type.name, de)
                        }
                    }
                }
            }
            IconButton(onClick = onRemove) {
                Icon(
                    Icons.Filled.Close,
                    contentDescription = if (de) "Aus Team entfernen" else "Remove from team"
                )
            }
        }
    }
}

@Composable
private fun EmptySlot(de: Boolean) {
    Card(Modifier.fillMaxWidth()) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(72.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                if (de) "Leerer Platz" else "Empty slot",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SmallTypeChip(type: String, de: Boolean) {
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(typeColor(type))
            .padding(horizontal = 10.dp, vertical = 3.dp)
    ) {
        Text(
            typeName(type, de),
            color = Color.White,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold
        )
    }
}

// ----------------------------------------------------------------- analysis

@Composable
private fun DefensiveCoverage(members: List<PokemonDetail>, de: Boolean) {
    Column {
        SectionTitle(if (de) "Defensive Abdeckung" else "Defensive coverage")
        Text(
            if (de) "Wie viele Teammitglieder gegen jeden Angriffstyp " +
                "schwach / resistent / immun sind:"
            else "How many team members are weak / resistant / immune " +
                "to each attacking type:",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(bottom = 8.dp)
        )
        TypeChart.types.forEach { attacking ->
            var weak = 0
            var resistant = 0
            var immune = 0
            members.forEach { member ->
                val multiplier = TypeChart.multiplier(
                    attacking,
                    member.types.map { it.type.name }
                )
                when {
                    multiplier == 0.0 -> immune++
                    multiplier > 1.0 -> weak++
                    multiplier < 1.0 -> resistant++
                }
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.width(100.dp)) { SmallTypeChip(attacking, de) }
                CountLabel(
                    modifier = Modifier.weight(1f),
                    label = if (de) "Schwach" else "Weak",
                    count = weak,
                    color = if (weak >= 2) Color(0xFFEF5350)
                    else MaterialTheme.colorScheme.onSurface
                )
                CountLabel(
                    modifier = Modifier.weight(1f),
                    label = if (de) "Resistent" else "Resist",
                    count = resistant,
                    color = if (resistant > 0) Color(0xFF66BB6A)
                    else MaterialTheme.colorScheme.onSurface
                )
                CountLabel(
                    modifier = Modifier.weight(1f),
                    label = if (de) "Immun" else "Immune",
                    count = immune,
                    color = if (immune > 0) Color(0xFF42A5F5)
                    else MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
private fun CountLabel(modifier: Modifier, label: String, count: Int, color: Color) {
    Text(
        "$label $count",
        modifier,
        color = color,
        fontWeight = if (count > 0) FontWeight.Bold else FontWeight.Normal,
        style = MaterialTheme.typography.bodyMedium
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StabCoverage(members: List<PokemonDetail>, de: Boolean) {
    val stabTypes = members.flatMap { member -> member.types.map { it.type.name } }
        .distinct()
    val covered = stabTypes.flatMap { TypeChart.superEffectiveAgainst(it) }.toSet()
    val uncovered = TypeChart.types.filter { it !in covered }

    Column {
        SectionTitle(if (de) "STAB-Abdeckung" else "STAB coverage")
        Text(
            if (de) "Typen, die dein Team mit eigenen Typen (STAB) " +
                "sehr effektiv trifft:"
            else "Types your team hits super-effectively with its own " +
                "types (STAB):",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(bottom = 8.dp)
        )
        if (covered.isEmpty()) {
            Text(
                if (de) "Keine." else "None.",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                TypeChart.types.filter { it in covered }.forEach { type ->
                    SmallTypeChip(type, de)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(
            if (de) "Nicht sehr effektiv getroffen:"
            else "Not hit super-effectively:",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(bottom = 8.dp)
        )
        if (uncovered.isEmpty()) {
            Text(
                if (de) "Alle 18 Typen abgedeckt. Stark."
                else "All 18 types covered. Nice.",
                fontWeight = FontWeight.Bold
            )
        } else {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                uncovered.forEach { type -> SmallTypeChip(type, de) }
            }
        }
    }
}
