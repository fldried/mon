package com.tofu.pokedex.ui

import android.media.AudioAttributes
import android.media.MediaPlayer
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.tofu.pokedex.data.AbilityDetail
import com.tofu.pokedex.data.AbilitySlot
import com.tofu.pokedex.data.ChainLink
import com.tofu.pokedex.data.Encounter
import com.tofu.pokedex.data.MoveDetail
import com.tofu.pokedex.data.EvolutionDetail
import com.tofu.pokedex.data.PokeRepository
import com.tofu.pokedex.data.PokemonDetail
import com.tofu.pokedex.data.SpeciesDetail
import com.tofu.pokedex.data.StatEra
import com.tofu.pokedex.data.TcgCard
import com.tofu.pokedex.data.TcgCardsResponse
import com.tofu.pokedex.data.TriviaResult
import com.tofu.pokedex.data.Variety
import com.tofu.pokedex.data.TypeChart
import com.tofu.pokedex.data.prettify
import com.tofu.pokedex.data.typeName
import com.tofu.pokedex.data.spriteUrl
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

private data class DetailData(
    val pokemon: PokemonDetail,
    val species: SpeciesDetail,
    val evolution: ChainLink?,
    val encounters: List<Encounter>,
    val tcg: TcgCardsResponse?
)

private sealed interface DetailState {
    data object Loading : DetailState
    data class Ready(val data: DetailData) : DetailState
    data class Error(val message: String) : DetailState
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetailScreen(
    pokemonId: Int,
    // Species id differs from pokemonId on form pages (Mega Charizard X is
    // pokemon 10034 but species 6). Species-level data (entries, trivia,
    // evolution, favorites) always keys off speciesId; the species endpoint
    // must never be called with a variety id.
    speciesId: Int = pokemonId,
    repository: PokeRepository,
    settings: AppSettings,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    team: List<Int>,
    onAddToTeam: () -> Unit,
    onRemoveFromTeam: () -> Unit,
    onBack: () -> Unit,
    onPokemonClick: (Int) -> Unit,
    onSwipeToPokemon: (Int) -> Unit,
    onFormClick: (pokemonId: Int, speciesId: Int) -> Unit
) {
    var state by remember(pokemonId, speciesId) {
        mutableStateOf<DetailState>(DetailState.Loading)
    }
    var reloadKey by remember { mutableStateOf(0) }

    LaunchedEffect(pokemonId, speciesId, reloadKey) {
        state = DetailState.Loading
        state = runCatching {
            coroutineScope {
                val pokemon = async { repository.pokemon(pokemonId) }
                val species = async { repository.species(speciesId) }
                val encounters = async {
                    runCatching { repository.encounters(pokemonId) }.getOrDefault(emptyList())
                }
                val p = pokemon.await()
                val s = species.await()
                val evolution = s.evolutionChain?.url?.let { url ->
                    async { runCatching { repository.evolutionChain(url).chain }.getOrNull() }
                }?.await()
                // TCG search by English base species name so forms still match.
                val tcg = async {
                    runCatching { repository.tcgCards(prettify(s.name)) }.getOrNull()
                }.await()
                DetailState.Ready(
                    DetailData(p, s, evolution, encounters.await(), tcg)
                ) as DetailState
            }
        }.getOrElse { DetailState.Error(it.message ?: "Failed to load") }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        when (val s = state) {
                            is DetailState.Ready ->
                                displayName(s.data, settings.language)
                            else -> "#%04d".format(speciesId)
                        }
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = onToggleFavorite) {
                        Icon(
                            if (isFavorite) Icons.Filled.Star
                            else Icons.Filled.StarBorder,
                            contentDescription = when {
                                isFavorite && settings.language == "de" ->
                                    "Favorit entfernen"
                                isFavorite -> "Remove favorite"
                                settings.language == "de" -> "Als Favorit markieren"
                                else -> "Mark as favorite"
                            },
                            tint = if (isFavorite) Color(0xFFFFCA28)
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            )
        }
    ) { padding ->
        Box(
            Modifier
                .fillMaxSize()
                .padding(padding)
                // Swipe left/right anywhere on the page -> next/previous dex
                // number. Children get first claim on gestures in the Main
                // pass: the flavor-entry HorizontalPager consumes its own
                // horizontal drags and the LazyColumn its vertical ones, so
                // this detector only fires for page-level horizontal swipes
                // that nothing else consumed.
                .pointerInput(speciesId) {
                    val thresholdPx = 90.dp.toPx()
                    var totalDrag = 0f
                    var triggered = false
                    detectHorizontalDragGestures(
                        onDragStart = {
                            totalDrag = 0f
                            triggered = false
                        },
                        onDragEnd = {
                            totalDrag = 0f
                            triggered = false
                        },
                        onDragCancel = {
                            totalDrag = 0f
                            triggered = false
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            totalDrag += dragAmount
                            if (!triggered) {
                                when {
                                    // Swipe left -> next entry.
                                    totalDrag <= -thresholdPx &&
                                        speciesId in 1..1024 -> {
                                        triggered = true
                                        onSwipeToPokemon(speciesId + 1)
                                    }
                                    // Swipe right -> previous entry.
                                    totalDrag >= thresholdPx &&
                                        speciesId in 2..1025 -> {
                                        triggered = true
                                        onSwipeToPokemon(speciesId - 1)
                                    }
                                }
                            }
                        }
                    )
                }
        ) {
            when (val s = state) {
                DetailState.Loading ->
                    CircularProgressIndicator(Modifier.align(Alignment.Center))
                is DetailState.Error -> Column(
                    Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("Couldn't load this Pokémon.\n${s.message}")
                    Button(onClick = { reloadKey++ }, Modifier.padding(top = 16.dp)) {
                        Text("Retry")
                    }
                }
                is DetailState.Ready -> DetailContent(
                    data = s.data,
                    repository = repository,
                    settings = settings,
                    inTeam = pokemonId in team,
                    teamFull = team.size >= SettingsStore.MAX_TEAM_SIZE,
                    onAddToTeam = onAddToTeam,
                    onRemoveFromTeam = onRemoveFromTeam,
                    onPokemonClick = onPokemonClick,
                    onFormClick = onFormClick
                )
            }
        }
    }
}

@Composable
private fun DetailContent(
    data: DetailData,
    repository: PokeRepository,
    settings: AppSettings,
    inTeam: Boolean,
    teamFull: Boolean,
    onAddToTeam: () -> Unit,
    onRemoveFromTeam: () -> Unit,
    onPokemonClick: (Int) -> Unit,
    onFormClick: (pokemonId: Int, speciesId: Int) -> Unit
) {
    val de = settings.language == "de"
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        item { Header(data, repository, settings) }
        item {
            TeamButton(
                inTeam = inTeam,
                teamFull = teamFull,
                de = settings.language == "de",
                onAddToTeam = onAddToTeam,
                onRemoveFromTeam = onRemoveFromTeam
            )
        }
        item { StatsSection(data.pokemon, de) }
        item { TypeEffectivenessSection(data.pokemon, de) }
        item { FormsSection(data, repository, settings, de, onFormClick) }
        item { FlavorSection(data.species, settings.language, de) }
        data.evolution?.let { chain ->
            item { EvolutionSection(chain, settings, onPokemonClick, de) }
        }
        item { TriviaSection(data, repository, settings.language, de) }
        item { HistorySection(data, repository, de) }
        item { MovesSection(data.pokemon, repository, de) }
        item { EncountersSection(data.encounters, de) }
        item { TcgSection(data.tcg, de) }
    }
}

@Composable
private fun TeamButton(
    inTeam: Boolean,
    teamFull: Boolean,
    de: Boolean,
    onAddToTeam: () -> Unit,
    onRemoveFromTeam: () -> Unit
) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (inTeam) {
            OutlinedButton(onClick = onRemoveFromTeam) {
                Icon(
                    Icons.Filled.Groups,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(if (de) "Im Team — entfernen" else "In team — remove")
            }
        } else {
            Button(onClick = onAddToTeam, enabled = !teamFull) {
                Icon(
                    Icons.Filled.Groups,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    when {
                        teamFull && de -> "Team voll (6/6)"
                        teamFull -> "Team full (6/6)"
                        de -> "Zum Team hinzufügen"
                        else -> "Add to team"
                    }
                )
            }
        }
    }
}

// ------------------------------------------------------------------- header

/**
 * "Charizard" on the species page, "Charizard (Mega X)" / "Glurak (Mega X)"
 * on a form page: localized species name plus the form suffix derived from
 * the variety slug. Default varieties whose slug carries a suffix
 * (wormadam-plant, deoxys-normal, indeedee-male) get it too — descriptive.
 */
private fun displayName(data: DetailData, language: String): String {
    val base = data.species.localizedName(language) ?: prettify(data.species.name)
    val suffix = data.pokemon.name.removePrefix(data.species.name + "-")
    return if (suffix.isBlank() || suffix == data.pokemon.name) {
        base
    } else {
        "$base (${prettify(suffix)})"
    }
}

@Composable
private fun Header(data: DetailData, repository: PokeRepository, settings: AppSettings) {
    val p = data.pokemon
    val artwork = settings.spriteStyle == SpriteStyle.ARTWORK
    val imageUrl = if (artwork) {
        p.sprites.other?.officialArtwork?.frontDefault ?: spriteUrl(p.id, true)
    } else {
        p.sprites.frontDefault ?: spriteUrl(p.id, false)
    }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        AsyncImage(
            model = ImageRequest.Builder(LocalContext.current)
                .data(imageUrl).crossfade(true).build(),
            contentDescription = p.name,
            modifier = Modifier.size(if (artwork) 220.dp else 160.dp),
            contentScale = ContentScale.Fit
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                displayName(data, settings.language),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )
            CryButton(
                url = p.cries?.latest ?: p.cries?.legacy,
                de = settings.language == "de"
            )
        }
        Text(
            "#%04d".format(data.species.id),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            p.types.sortedBy { it.slot }.forEach {
                TypeChip(it.type.name, settings.language == "de")
            }
        }
        Spacer(Modifier.height(12.dp))
        val de = settings.language == "de"
        FactRow(if (de) "Größe" else "Height", "%.1f m".format(p.height / 10.0))
        FactRow(if (de) "Gewicht" else "Weight", "%.1f kg".format(p.weight / 10.0))
        AbilitiesBlock(data, repository, settings)
    }
}

/**
 * Speaker button playing the Pokémon's cry (ogg from PokéAPI). Hidden when
 * no cry URL exists. A new tap stops the previous playback; the player is
 * released on completion, error, and when the header leaves composition.
 */
@Composable
private fun CryButton(url: String?, de: Boolean) {
    if (url.isNullOrBlank()) return
    val playerRef = remember {
        java.util.concurrent.atomic.AtomicReference<MediaPlayer?>(null)
    }
    DisposableEffect(Unit) {
        onDispose { playerRef.getAndSet(null)?.release() }
    }
    IconButton(onClick = {
        playerRef.getAndSet(null)?.release()
        val player = MediaPlayer()
        playerRef.set(player)
        runCatching {
            player.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            player.setDataSource(url)
            player.setOnPreparedListener { it.start() }
            player.setOnCompletionListener {
                it.release()
                playerRef.compareAndSet(it, null)
            }
            player.setOnErrorListener { mp, _, _ ->
                mp.release()
                playerRef.compareAndSet(mp, null)
                true
            }
            player.prepareAsync()
        }.onFailure {
            player.release()
            playerRef.compareAndSet(player, null)
        }
    }) {
        Icon(
            Icons.Filled.VolumeUp,
            contentDescription = if (de) "Ruf abspielen" else "Play cry",
            tint = MaterialTheme.colorScheme.primary
        )
    }
}

/**
 * Abilities on one line, hidden ability in parentheses — each name is
 * tappable and toggles a description block underneath. Details for all
 * of this Pokémon's abilities (usually 2–3) load up front so German
 * names replace the English slugs as soon as they arrive and tapping is
 * instant; everything is disk-cached after the first visit.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AbilitiesBlock(
    data: DetailData,
    repository: PokeRepository,
    settings: AppSettings
) {
    val p = data.pokemon
    val de = settings.language == "de"
    val slots = p.abilities.filter { it.ability != null }
        .sortedWith(compareBy({ it.isHidden }, { it.slot }))
    if (slots.isEmpty()) return

    val details = remember(p.id) { mutableStateMapOf<Int, AbilityDetail>() }
    var loadFinished by remember(p.id) { mutableStateOf(false) }
    var selectedId by remember(p.id) { mutableStateOf<Int?>(null) }

    LaunchedEffect(p.id) {
        loadFinished = false
        coroutineScope {
            slots.mapNotNull { it.ability?.id }.distinct().map { abilityId ->
                async {
                    runCatching { repository.ability(abilityId) }.getOrNull()
                        ?.let { details[abilityId] = it }
                }
            }.awaitAll()
        }
        loadFinished = true
    }

    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(vertical = 2.dp)
        ) {
            Text(
                if (de) "Fähigkeiten" else "Abilities",
                Modifier.weight(1f),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium
            )
            FlowRow(
                Modifier.weight(1.4f),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                val normal = slots.filter { !it.isHidden }
                val hidden = slots.filter { it.isHidden }
                normal.forEachIndexed { index, slot ->
                    AbilityNameText(
                        slot = slot,
                        detail = slot.ability?.id?.let { details[it] },
                        language = settings.language,
                        selected = selectedId == slot.ability?.id,
                        onClick = {
                            val id = slot.ability?.id
                            selectedId = if (selectedId == id) null else id
                        }
                    )
                    if (index < normal.lastIndex) {
                        Text(",", style = MaterialTheme.typography.bodyMedium)
                    }
                }
                if (hidden.isNotEmpty()) {
                    Text("(", style = MaterialTheme.typography.bodyMedium)
                    hidden.forEachIndexed { index, slot ->
                        AbilityNameText(
                            slot = slot,
                            detail = slot.ability?.id?.let { details[it] },
                            language = settings.language,
                            selected = selectedId == slot.ability?.id,
                            onClick = {
                                val id = slot.ability?.id
                                selectedId = if (selectedId == id) null else id
                            }
                        )
                        if (index < hidden.lastIndex) {
                            Text(",", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    Text(")", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        val selectedSlot = slots.firstOrNull { it.ability?.id == selectedId }
        if (selectedSlot != null) {
            val detail = selectedId?.let { details[it] }
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(12.dp)
            ) {
                Column {
                    Text(
                        (detail?.localizedName(settings.language)
                            ?: prettify(selectedSlot.ability?.name ?: "none")) +
                            if (selectedSlot.isHidden) {
                                if (de) " (versteckte Fähigkeit)"
                                else " (hidden ability)"
                            } else "",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(4.dp))
                    when {
                        detail != null -> Text(
                            detail.description(settings.language)
                                ?: if (de) "Keine Beschreibung verfügbar."
                                else "No description available.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        !loadFinished -> Row(
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(Modifier.size(16.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                if (de) "Lädt…" else "Loading…",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                        else -> Text(
                            if (de) "Beschreibung konnte nicht geladen werden."
                            else "Couldn't load the description.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AbilityNameText(
    slot: AbilitySlot,
    detail: AbilityDetail?,
    language: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Text(
        detail?.localizedName(language)
            ?: prettify(slot.ability?.name ?: "none"),
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 2.dp, vertical = 1.dp)
    )
}

/**
 * Defensive type effectiveness for this Pokémon's types (Gen VI+ chart,
 * dual types multiplied). All non-neutral attacking types visible at
 * once, grouped by multiplier; neutral types get one summary line.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TypeEffectivenessSection(pokemon: PokemonDetail, de: Boolean) {
    val defending = pokemon.types.sortedBy { it.slot }.map { it.type.name }
    if (defending.isEmpty()) return
    val byMultiplier = TypeChart.types
        .groupBy { TypeChart.multiplier(it, defending) }
    Column {
        SectionTitle(if (de) "Typeneffektivitäten" else "Type effectiveness")
        val groups = listOf(
            4.0 to (if (de) "Sehr schwach" else "Very weak"),
            2.0 to (if (de) "Schwach" else "Weak"),
            0.5 to (if (de) "Resistent" else "Resistant"),
            0.25 to (if (de) "Sehr resistent" else "Very resistant"),
            0.0 to (if (de) "Immun" else "Immune")
        )
        groups.forEach { (multiplier, label) ->
            val types = byMultiplier[multiplier].orEmpty()
            if (types.isNotEmpty()) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "$label ×${formatMultiplier(multiplier)}",
                        Modifier.width(150.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    FlowRow(
                        Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        types.forEach { TypeChip(it, de) }
                    }
                }
            }
        }
        val neutral = byMultiplier[1.0].orEmpty()
        if (neutral.isNotEmpty()) {
            Text(
                (if (de) "Neutral (×1): " else "Neutral (×1): ") +
                    neutral.joinToString(", ") { typeName(it, de) },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp)
            )
        }
    }
}

private fun formatMultiplier(multiplier: Double): String = when (multiplier) {
    4.0 -> "4"
    2.0 -> "2"
    1.0 -> "1"
    0.5 -> "½"
    0.25 -> "¼"
    0.0 -> "0"
    else -> multiplier.toString()
}

@Composable
fun TypeChip(type: String, de: Boolean = false, suffix: String = "") {
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(typeColor(type))
            .padding(horizontal = 14.dp, vertical = 4.dp)
    ) {
        Text(
            typeName(type, de) + suffix,
            color = Color.White,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
fun FactRow(label: String, value: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
    ) {
        Text(
            label,
            Modifier.weight(1f),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium
        )
        Text(
            value,
            Modifier.weight(1.4f),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
fun SectionTitle(title: String) {
    Text(
        title,
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(bottom = 8.dp)
    )
}

// -------------------------------------------------------------------- stats

@Composable
private fun StatsSection(pokemon: PokemonDetail, de: Boolean) {
    Column {
        SectionTitle(if (de) "Basiswerte" else "Base stats")
        var total = 0
        pokemon.stats.forEach { slot ->
            total += slot.baseStat
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    statLabel(slot.stat.name, de),
                    Modifier.width(110.dp),
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    slot.baseStat.toString(),
                    Modifier.width(40.dp),
                    fontWeight = FontWeight.Bold
                )
                LinearProgressIndicator(
                    progress = { (slot.baseStat / 255f).coerceIn(0f, 1f) },
                    modifier = Modifier
                        .weight(1f)
                        .height(10.dp)
                        .clip(RoundedCornerShape(5.dp)),
                    color = when {
                        slot.baseStat >= 120 -> Color(0xFF66BB6A)
                        slot.baseStat >= 90 -> Color(0xFF9CCC65)
                        slot.baseStat >= 60 -> Color(0xFFFFCA28)
                        else -> Color(0xFFEF5350)
                    }
                )
            }
        }
        FactRow(if (de) "Gesamt" else "Total", total.toString())
    }
}

private fun statLabel(stat: String, de: Boolean): String = when (stat) {
    "hp" -> "HP"
    "attack" -> if (de) "Angriff" else "Attack"
    "defense" -> if (de) "Verteidigung" else "Defense"
    "special-attack" -> if (de) "Spez.-Angriff" else "Sp. Atk"
    "special-defense" -> if (de) "Spez.-Verteidigung" else "Sp. Def"
    "speed" -> if (de) "Initiative" else "Speed"
    else -> prettify(stat)
}

// -------------------------------------------------------------------- forms

/**
 * All varieties/forms of the species, each with normal AND shiny image side
 * by side — nothing behind a toggle. Loads independently of the rest of the
 * screen: a slow or failing form fetch never blocks or breaks the detail
 * page, and a form whose data fails still renders from constructed sprite
 * URLs.
 */
@Composable
private fun FormsSection(
    data: DetailData,
    repository: PokeRepository,
    settings: AppSettings,
    de: Boolean,
    onFormClick: (pokemonId: Int, speciesId: Int) -> Unit
) {
    val species = data.species
    // null = still loading; each pair is variety -> fetched data (or null).
    var forms by remember(species.id) {
        mutableStateOf<List<Pair<Variety, PokemonDetail?>>?>(null)
    }
    LaunchedEffect(species.id) {
        forms = null
        forms = runCatching {
            coroutineScope {
                species.varieties
                    .sortedWith(
                        compareByDescending<Variety> { it.isDefault }
                            .thenBy { it.pokemon.id ?: Int.MAX_VALUE }
                    )
                    .map { variety ->
                        async {
                            variety to variety.pokemon.id?.let { id ->
                                runCatching { repository.pokemon(id) }.getOrNull()
                            }
                        }
                    }
                    .awaitAll()
            }
        }.getOrDefault(emptyList())
    }

    Column {
        SectionTitle(
            (if (de) "Formen" else "Forms") + " (${species.varieties.size})"
        )
        val loaded = forms
        when {
            species.varieties.isEmpty() -> Text(
                if (de) "Keine Formen verzeichnet." else "No forms recorded.",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            loaded == null -> Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    if (de) "Formen werden geladen …" else "Loading forms …",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            else -> loaded.chunked(2).forEach { rowForms ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    rowForms.forEach { (variety, detail) ->
                        FormCard(
                            species = species,
                            variety = variety,
                            detail = detail,
                            settings = settings,
                            de = de,
                            isCurrent = variety.pokemon.id == data.pokemon.id,
                            onClick = {
                                variety.pokemon.id?.let { formId ->
                                    // Tapping the form already on screen is a
                                    // no-op instead of stacking the same page.
                                    if (formId != data.pokemon.id) {
                                        onFormClick(formId, species.id)
                                    }
                                }
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    repeat(2 - rowForms.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FormCard(
    species: SpeciesDetail,
    variety: Variety,
    detail: PokemonDetail?,
    settings: AppSettings,
    de: Boolean,
    isCurrent: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val artwork = settings.spriteStyle == SpriteStyle.ARTWORK
    Card(
        onClick = onClick,
        modifier = modifier,
        colors = if (isCurrent) {
            CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer
            )
        } else {
            CardDefaults.cardColors()
        },
        border = if (isCurrent) {
            BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
        } else {
            null
        }
    ) {
        Column(
            Modifier.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                formLabel(species, variety, de),
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleSmall
            )
            detail?.types?.let { types ->
                Text(
                    types.sortedBy { it.slot }
                        .joinToString(" / ") { prettify(it.type.name) },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(
                    Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    FormImage(
                        urls = formImageUrls(detail, variety.pokemon.id, artwork, shiny = false),
                        contentDescription = variety.pokemon.name,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                    )
                    Text(
                        "Normal",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Column(
                    Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    FormImage(
                        urls = formImageUrls(detail, variety.pokemon.id, artwork, shiny = true),
                        contentDescription = variety.pokemon.name + " shiny",
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                    )
                    Text(
                        "Shiny",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

/** "charizard-mega-x" -> "Mega X"; the default form keeps the species name. */
private fun formLabel(species: SpeciesDetail, variety: Variety, de: Boolean): String {
    if (variety.isDefault) {
        return prettify(species.name) + if (de) " (Standard)" else " (Default)"
    }
    val suffix = variety.pokemon.name.removePrefix(species.name + "-")
    return if (suffix.isBlank() || suffix == variety.pokemon.name) {
        prettify(variety.pokemon.name)
    } else {
        prettify(suffix)
    }
}

/**
 * Image URL candidates for one form, best first: the style the user picked
 * (official artwork or pixel sprite) from the fetched data, then the other
 * style, then URLs constructed from the variety id following the
 * PokeAPI/sprites repo layout. [FormImage] walks the list on load errors,
 * since not every form has every image (shiny artwork especially).
 */
private fun formImageUrls(
    detail: PokemonDetail?,
    varietyId: Int?,
    artwork: Boolean,
    shiny: Boolean
): List<String> {
    val artworkUrl = if (shiny) {
        detail?.sprites?.other?.officialArtwork?.frontShiny
    } else {
        detail?.sprites?.other?.officialArtwork?.frontDefault
    }
    val spriteUrlFromData = if (shiny) {
        detail?.sprites?.frontShiny
    } else {
        detail?.sprites?.frontDefault
    }
    val urls = mutableListOf<String?>()
    if (artwork) {
        urls += artworkUrl
        urls += spriteUrlFromData
    } else {
        urls += spriteUrlFromData
        urls += artworkUrl
    }
    varietyId?.let { id ->
        val shinyDir = if (shiny) "shiny/" else ""
        val constructedArtwork =
            "https://raw.githubusercontent.com/PokeAPI/sprites/master/" +
                "sprites/pokemon/other/official-artwork/$shinyDir$id.png"
        val constructedSprite =
            "https://raw.githubusercontent.com/PokeAPI/sprites/master/" +
                "sprites/pokemon/$shinyDir$id.png"
        if (artwork) {
            urls += constructedArtwork
            urls += constructedSprite
        } else {
            urls += constructedSprite
            urls += constructedArtwork
        }
    }
    return urls.filterNotNull().distinct()
}

@Composable
private fun FormImage(
    urls: List<String>,
    contentDescription: String,
    modifier: Modifier = Modifier
) {
    var index by remember(urls) { mutableStateOf(0) }
    Box(
        modifier.background(
            MaterialTheme.colorScheme.surfaceVariant,
            RoundedCornerShape(12.dp)
        ),
        contentAlignment = Alignment.Center
    ) {
        if (index < urls.size) {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    .data(urls[index]).crossfade(true).build(),
                contentDescription = contentDescription,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(4.dp),
                contentScale = ContentScale.Fit,
                onError = { index++ }
            )
        } else {
            Text(
                "—",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

// ------------------------------------------------- flavor entries (no menus)

@Composable
private fun FlavorSection(species: SpeciesDetail, language: String, de: Boolean) {
    // Every entry for the language, one per game version, swipe sideways.
    // Nothing hidden behind a dropdown — that was the whole point.
    val entries = remember(species, language) {
        species.flavorTextEntries
            .filter { it.language.name == language }
            .distinctBy { it.version.name }
            .sortedBy { it.version.id ?: Int.MAX_VALUE }
    }
    Column {
        SectionTitle(
            if (de) "Pokédex-Einträge (${entries.size})"
            else "Pokédex entries (${entries.size})"
        )
        if (entries.isEmpty()) {
            Text(
                if (de) "Keine Einträge in dieser Sprache."
                else "No entries in this language.",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            return@Column
        }
        val pagerState = rememberPagerState(pageCount = { entries.size })
        HorizontalPager(state = pagerState) { page ->
            val entry = entries[page]
            Card(
                Modifier
                    .fillMaxWidth()
                    .padding(end = 8.dp)
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text(
                        "Pokémon " + prettify(entry.version.name),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.secondary,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        entry.flavorText.replace("\n", " ").replace("\u000C", " "),
                        style = MaterialTheme.typography.bodyLarge
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            "${pagerState.currentPage + 1} / ${entries.size}  ·  " +
                if (de) "seitlich wischen" else "swipe sideways",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

// ---------------------------------------------------------------- evolution

private data class EvolutionNode(
    val speciesId: Int?,
    val speciesSlug: String,
    val fromSlug: String?,
    val methods: List<String>
)

private fun flattenChain(
    link: ChainLink,
    fromSlug: String?,
    de: Boolean,
    out: MutableList<EvolutionNode>
) {
    out += EvolutionNode(
        speciesId = link.species.id,
        speciesSlug = link.species.name,
        fromSlug = fromSlug,
        methods = link.evolutionDetails.map { describeEvolution(it, de) }
    )
    link.evolvesTo.forEach { flattenChain(it, link.species.name, de, out) }
}

/** Human-readable evolution method from PokéAPI evolution_details. */
fun describeEvolution(d: EvolutionDetail, de: Boolean): String {
    val parts = mutableListOf<String>()
    when (d.trigger?.name) {
        "level-up" -> parts += if (de) "Levelaufstieg" else "Level up"
        "trade" -> parts += if (de) "Tausch" else "Trade"
        "use-item" -> parts += if (de) "Item einsetzen" else "Use item"
        "shed" -> parts += if (de) "Häutung" else "Shed"
        "spin" -> parts += if (de) "Drehen" else "Spin"
        "tower-of-darkness" -> parts += "Tower of Darkness"
        "tower-of-waters" -> parts += "Tower of Waters"
        "three-critical-hits" -> parts += if (de) "3 Volltreffer" else "3 critical hits"
        "take-damage" -> parts += if (de) "Schaden nehmen" else "Take damage"
        "other" -> parts += if (de) "Sonstiges" else "Other"
        null -> Unit
        else -> parts += prettify(d.trigger.name)
    }
    d.minLevel?.let { parts += "Lv. $it" }
    d.item?.let { parts += prettify(it.name) }
    d.heldItem?.let {
        parts += (if (de) "hält " else "holding ") + prettify(it.name)
    }
    d.tradeSpecies?.let {
        parts += (if (de) "gegen " else "for ") + prettify(it.name)
    }
    d.minHappiness?.let {
        parts += (if (de) "Freundschaft ≥ " else "happiness ≥ ") + it
    }
    d.minAffection?.let {
        parts += (if (de) "Zuneigung ≥ " else "affection ≥ ") + it
    }
    d.minBeauty?.let {
        parts += (if (de) "Schönheit ≥ " else "beauty ≥ ") + it
    }
    if (d.timeOfDay.isNotBlank()) {
        parts += when (d.timeOfDay) {
            "day" -> if (de) "tagsüber" else "daytime"
            "night" -> if (de) "nachts" else "nighttime"
            "dusk" -> if (de) "Abenddämmerung" else "dusk"
            else -> d.timeOfDay
        }
    }
    d.knownMove?.let {
        parts += (if (de) "kennt " else "knows ") + prettify(it.name)
    }
    d.knownMoveType?.let {
        parts += (if (de) "kennt " else "knows a ") + prettify(it.name) +
            (if (de) "-Attacke" else " move")
    }
    d.location?.let {
        parts += (if (de) "bei " else "at ") + prettify(it.name)
    }
    d.partySpecies?.let {
        parts += (if (de) "mit " else "with ") + prettify(it.name) +
            (if (de) " im Team" else " in party")
    }
    d.partyType?.let {
        parts += (if (de) "mit " else "with a ") + prettify(it.name) +
            (if (de) "-Pokémon im Team" else " Pokémon in party")
    }
    d.relativePhysicalStats?.let {
        parts += when {
            it > 0 -> if (de) "Angriff > Verteidigung" else "Attack > Defense"
            it < 0 -> if (de) "Angriff < Verteidigung" else "Attack < Defense"
            else -> if (de) "Angriff = Verteidigung" else "Attack = Defense"
        }
    }
    d.gender?.let {
        parts += when (it) {
            1 -> if (de) "weiblich" else "female"
            2 -> if (de) "männlich" else "male"
            else -> ""
        }
    }
    if (d.needsOverworldRain) parts += if (de) "bei Regen" else "while raining"
    if (d.turnUpsideDown) parts += if (de) "Konsole umdrehen" else "turn console upside down"
    return parts.filter { it.isNotBlank() }.joinToString(" · ")
        .ifBlank { if (de) "Spezialmethode" else "Special method" }
}

@Composable
private fun EvolutionSection(
    chain: ChainLink,
    settings: AppSettings,
    onPokemonClick: (Int) -> Unit,
    de: Boolean
) {
    val nodes = remember(chain, de) {
        mutableListOf<EvolutionNode>().also { flattenChain(chain, null, de, it) }
    }
    Column {
        SectionTitle(if (de) "Entwicklung" else "Evolution")
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            nodes.forEach { node ->
                Card(
                    Modifier
                        .width(150.dp)
                        .clickable(enabled = node.speciesId != null) {
                            node.speciesId?.let(onPokemonClick)
                        }
                ) {
                    Column(
                        Modifier.padding(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        node.speciesId?.let { id ->
                            AsyncImage(
                                model = ImageRequest.Builder(LocalContext.current)
                                    .data(
                                        spriteUrl(
                                            id,
                                            settings.spriteStyle == SpriteStyle.ARTWORK
                                        )
                                    )
                                    .crossfade(true).build(),
                                contentDescription = node.speciesSlug,
                                modifier = Modifier.size(84.dp),
                                contentScale = ContentScale.Fit
                            )
                        }
                        Text(
                            prettify(node.speciesSlug),
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleSmall
                        )
                        node.fromSlug?.let { from ->
                            Text(
                                (if (de) "aus " else "from ") + prettify(from),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        node.methods.forEach { method ->
                            Text(
                                method,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }
                }
            }
        }
    }
}

// ------------------------------------------------------------------- trivia

/**
 * Basic facts plus real trivia (fun facts). The fun facts load
 * independently, like FormsSection: German from bisafans.de, English from
 * Bulbapedia (see data/Trivia.kt). A failed or empty fetch only hides the
 * bullet list, never the rest of the page.
 */
@Composable
private fun TriviaSection(
    data: DetailData,
    repository: PokeRepository,
    language: String,
    de: Boolean
) {
    val s = data.species
    // null = still loading; empty items = nothing found / load failed.
    var trivia by remember(s.id, language) {
        mutableStateOf<TriviaResult?>(null)
    }
    LaunchedEffect(s.id, language) {
        trivia = null
        val englishName = s.localizedName("en") ?: prettify(s.name)
        trivia = runCatching { repository.trivia(s.id, englishName, language) }
            .getOrNull()
    }
    Column {
        SectionTitle(if (de) "Wissenswertes" else "Trivia")
        s.genus(language)?.let {
            FactRow(if (de) "Kategorie" else "Genus", it)
        }
        s.generation?.let {
            FactRow(
                if (de) "Generation" else "Generation",
                prettify(it.name.removePrefix("generation-").uppercase())
            )
        }
        FactRow(
            if (de) "Geschlechterverhältnis" else "Gender ratio",
            when {
                s.genderRate < 0 -> if (de) "geschlechtslos" else "genderless"
                s.genderRate == 0 -> if (de) "100 % männlich" else "100% male"
                s.genderRate == 8 -> if (de) "100 % weiblich" else "100% female"
                else -> {
                    val female = s.genderRate * 12.5
                    "${100 - female}% ♂ / $female% ♀"
                }
            }
        )
        s.habitat?.let {
            FactRow(if (de) "Lebensraum" else "Habitat", prettify(it.name))
        }
        // Fun facts, loaded independently (see above).
        val loadedTrivia = trivia
        when {
            loadedTrivia == null -> Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(top = 12.dp)
            ) {
                CircularProgressIndicator(Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    if (de) "Trivia wird geladen …" else "Loading trivia …",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            loadedTrivia.items.isEmpty() -> Text(
                if (de) "Keine Trivia gefunden." else "No trivia found.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 12.dp)
            )
            else -> {
                Spacer(Modifier.height(12.dp))
                loadedTrivia.items.forEach { fact ->
                    Row(Modifier.padding(bottom = 6.dp)) {
                        Text("•")
                        Spacer(Modifier.width(8.dp))
                        Text(fact, Modifier.weight(1f))
                    }
                }
                Text(
                    (if (de) "Quelle: " else "Source: ") + loadedTrivia.source,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

// ------------------------------------------------------------------ history

/**
 * Change history, implemented properly: base-stat eras from Bulbapedia's
 * "Base stats" section (data/History.kt), type/ability history from
 * PokéAPI's past_types / past_abilities ("until generation X" semantics).
 * Loads independently like TriviaSection; if the Bulbapedia fetch fails
 * and there is no past type/ability data either, the section hides
 * itself instead of showing an empty shell.
 */
@Composable
private fun HistorySection(
    data: DetailData,
    repository: PokeRepository,
    de: Boolean
) {
    val s = data.species
    val pokemon = data.pokemon
    val hasPastData = pokemon.pastTypes.isNotEmpty() ||
        pokemon.pastAbilities.isNotEmpty()
    // eras == null + loadFinished == fetch failed (repository returns
    // null instead of throwing); a successful fetch yields >= 1 era.
    var eras by remember(s.id) { mutableStateOf<List<StatEra>?>(null) }
    var loadFinished by remember(s.id) { mutableStateOf(false) }
    LaunchedEffect(s.id) {
        eras = null
        loadFinished = false
        val englishName = s.localizedName("en") ?: prettify(s.name)
        eras = runCatching { repository.statHistory(englishName) }.getOrNull()
        loadFinished = true
    }
    if (loadFinished && eras == null && !hasPastData) return
    Column {
        SectionTitle(
            if (de) "Änderungen über Generationen" else "Change history"
        )
        val loadedEras = eras
        when {
            !loadFinished -> Row(
                verticalAlignment = Alignment.CenterVertically
            ) {
                CircularProgressIndicator(Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    if (de) "Verlauf wird geladen …" else "Loading history …",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            loadedEras == null -> Text(
                if (de) "Basiswert-Verlauf konnte nicht geladen werden."
                else "Couldn't load base stat history.",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            loadedEras.size <= 1 -> {
                Text(
                    if (de) "Basiswerte seit Einführung unverändert."
                    else "Base stats unchanged since introduction."
                )
                loadedEras.firstOrNull()?.special?.let { special ->
                    Text(
                        (if (de) "Spezial (Gen. I): " else "Special (Gen I): ") +
                            special,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            else -> loadedEras.forEachIndexed { index, era ->
                if (index > 0) Spacer(Modifier.height(10.dp))
                Text(
                    eraLabel(era.label, de, multiEra = true),
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleSmall
                )
                Text(eraStatLine(era, de))
                era.special?.let { special ->
                    Text(
                        (if (de) "Spezial (Gen. I): " else "Special (Gen I): ") +
                            special,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (index > 0) {
                    val changes = eraChanges(loadedEras[index - 1], era, de)
                    if (changes.isNotEmpty()) {
                        Text(
                            changes,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Medium,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
        }
        // Type history (PokéAPI: what the type was UNTIL that generation).
        pokemon.pastTypes.forEach { past ->
            Spacer(Modifier.height(6.dp))
            FactRow(
                (if (de) "Typ bis Generation " else "Type until Generation ") +
                    generationNumeral(past.generation.name),
                past.types.sortedBy { it.slot }
                    .joinToString(" / ") { prettify(it.type.name) }
            )
        }
        // Ability history, hidden ability in parentheses like the header.
        pokemon.pastAbilities.forEach { past ->
            Spacer(Modifier.height(6.dp))
            val normal = past.abilities.filter { !it.isHidden }
                .sortedBy { it.slot }
                .joinToString(", ") { prettify(it.ability?.name ?: "none") }
            val hidden = past.abilities.filter { it.isHidden }
                .sortedBy { it.slot }
                .joinToString(", ") { prettify(it.ability?.name ?: "none") }
            FactRow(
                (if (de) "Fähigkeiten bis Generation "
                else "Abilities until Generation ") +
                    generationNumeral(past.generation.name),
                listOf(
                    normal,
                    if (hidden.isNotEmpty()) "($hidden)" else ""
                ).filter { it.isNotEmpty() }.joinToString(" ")
                    .ifEmpty { "—" }
            )
        }
        if (loadFinished) {
            Text(
                if (de) "Quelle: Bulbapedia, PokéAPI"
                else "Source: Bulbapedia, PokéAPI",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
    }
}

/** "generation-v" -> "V". */
private fun generationNumeral(slug: String): String =
    slug.removePrefix("generation-").uppercase()

/** Bulbapedia era heading, lightly translated for German. */
private fun eraLabel(label: String, de: Boolean, multiEra: Boolean): String {
    if (label.isBlank()) {
        return when {
            multiEra && de -> "Frühere Generationen"
            multiEra -> "Earlier generations"
            de -> "Aktuell"
            else -> "Current"
        }
    }
    if (!de) return label
    return label
        .replace("Generations", "Generationen")
        .replace("onward", "und später")
        .replace(Regex("""\band\b"""), "und")
        .replace("-", "–")
}

/** Compact one-line stat row for an era, with total. */
private fun eraStatLine(era: StatEra, de: Boolean): String {
    val labels = if (de) {
        listOf("KP", "Ang", "Ver", "SpA", "SpV", "Init")
    } else {
        listOf("HP", "Atk", "Def", "SpA", "SpD", "Spe")
    }
    val values = listOf(
        era.hp, era.attack, era.defense, era.spAtk, era.spDef, era.speed
    )
    val stats = labels.zip(values).joinToString(" · ") { (label, value) ->
        "$label $value"
    }
    return stats + " · " + (if (de) "Gesamt " else "Total ") + era.total
}

/** "Sp. Atk 80 → 90, Total 385 → 395" for stats that changed vs. prev era. */
private fun eraChanges(prev: StatEra, era: StatEra, de: Boolean): String {
    val fields = listOf(
        Triple("hp", prev.hp, era.hp),
        Triple("attack", prev.attack, era.attack),
        Triple("defense", prev.defense, era.defense),
        Triple("special-attack", prev.spAtk, era.spAtk),
        Triple("special-defense", prev.spDef, era.spDef),
        Triple("speed", prev.speed, era.speed)
    )
    val changes = fields
        .filter { it.second != it.third }
        .map { "${statLabel(it.first, de)} ${it.second} → ${it.third}" }
        .toMutableList()
    val prevTypes = prev.types.map { it.lowercase() }
    val eraTypes = era.types.map { it.lowercase() }
    if (prevTypes != eraTypes && prevTypes.isNotEmpty() && eraTypes.isNotEmpty()) {
        changes += (if (de) "Typ " else "Type ") +
            prev.types.joinToString("/") { prettify(it) } + " → " +
            era.types.joinToString("/") { prettify(it) }
    }
    if (prev.total != era.total) {
        changes += (if (de) "Gesamt " else "Total ") +
            "${prev.total} → ${era.total}"
    }
    return changes.joinToString(", ")
}

// -------------------------------------------------------------------- moves

/** One move in one generation via one learn method (merged across version groups). */
private data class MoveEntry(
    val moveId: Int,
    val slug: String,
    val method: String,
    val level: Int,
    val versionGroups: Set<String>
)

private data class GenMoves(
    val generation: Int?, // null = unknown version groups, shown as "Other"
    val groupsPresent: Set<String>,
    val byMethod: Map<String, List<MoveEntry>>
)

private val versionGroupGeneration: Map<String, Int> = buildMap {
    listOf("red-blue", "yellow", "red-green-japan", "blue-japan")
        .forEach { put(it, 1) }
    listOf("gold-silver", "crystal").forEach { put(it, 2) }
    listOf("ruby-sapphire", "emerald", "firered-leafgreen", "colosseum", "xd")
        .forEach { put(it, 3) }
    listOf("diamond-pearl", "platinum", "heartgold-soulsilver")
        .forEach { put(it, 4) }
    listOf("black-white", "black-2-white-2").forEach { put(it, 5) }
    listOf("x-y", "omega-ruby-alpha-sapphire").forEach { put(it, 6) }
    listOf(
        "sun-moon", "ultra-sun-ultra-moon", "lets-go-pikachu-lets-go-eevee"
    ).forEach { put(it, 7) }
    listOf(
        "sword-shield", "the-isle-of-armor", "the-crown-tundra",
        "brilliant-diamond-shining-pearl", "legends-arceus"
    ).forEach { put(it, 8) }
    listOf(
        "scarlet-violet", "the-teal-mask", "the-indigo-disk",
        "legends-za", "mega-dimension"
    ).forEach { put(it, 9) }
}

private fun romanNumeral(n: Int): String = when (n) {
    1 -> "I"; 2 -> "II"; 3 -> "III"; 4 -> "IV"; 5 -> "V"
    6 -> "VI"; 7 -> "VII"; 8 -> "VIII"; 9 -> "IX"; 10 -> "X"
    else -> n.toString()
}

private val moveMethodOrder =
    listOf("level-up", "machine", "egg", "tutor", "train")

private fun moveMethodLabel(method: String, de: Boolean): String = when (method) {
    "level-up" -> if (de) "Levelaufstieg" else "Level-up"
    "machine" -> if (de) "TM/VM" else "TM/HM"
    "egg" -> if (de) "Ei-Attacken" else "Egg moves"
    "tutor" -> "Tutor"
    "train" -> "Training"
    else -> prettify(method)
}

/**
 * Moves per generation, no dropdowns: generation chips (all visible,
 * horizontally scrollable, latest generation preselected) and below them
 * the full learnset grouped by learn method. Version groups within a
 * generation are merged; a move that only exists in some of the
 * generation's version groups gets those groups named in small print.
 * Move details (type/power/accuracy/PP/class, German name) are fetched
 * lazily for the selected generation only, max 8 in parallel, and kept in
 * a snapshot map so rows fill in individually without recomposing the list.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MovesSection(pokemon: PokemonDetail, repository: PokeRepository, de: Boolean) {
    val generations = remember(pokemon.id) {
        // gen -> method -> moveId -> merged entry; plus groups present per gen
        val merged = mutableMapOf<Int?, MutableMap<String, MutableMap<Int, MoveEntry>>>()
        val groupsPresent = mutableMapOf<Int?, MutableSet<String>>()
        pokemon.moves.forEach { pokemonMove ->
            val moveId = pokemonMove.move.id ?: return@forEach
            pokemonMove.versionGroupDetails.forEach { detail ->
                val group = detail.versionGroup.name
                val generation = versionGroupGeneration[group]
                groupsPresent.getOrPut(generation) { mutableSetOf() } += group
                val byMethod = merged.getOrPut(generation) { mutableMapOf() }
                val byId = byMethod.getOrPut(detail.moveLearnMethod.name) { mutableMapOf() }
                val existing = byId[moveId]
                byId[moveId] = if (existing == null) {
                    MoveEntry(
                        moveId = moveId,
                        slug = pokemonMove.move.name,
                        method = detail.moveLearnMethod.name,
                        level = detail.levelLearnedAt,
                        versionGroups = setOf(group)
                    )
                } else {
                    existing.copy(
                        level = listOf(existing.level, detail.levelLearnedAt)
                            .filter { it > 0 }.minOrNull() ?: 0,
                        versionGroups = existing.versionGroups + group
                    )
                }
            }
        }
        merged.entries
            .sortedWith(compareBy({ it.key == null }, { it.key ?: 0 }))
            .map { (generation, byMethod) ->
                val sortedMethods = byMethod.entries
                    .sortedWith(
                        compareBy(
                            { moveMethodOrder.indexOf(it.key).let { i -> if (i < 0) 99 else i } },
                            { it.key }
                        )
                    )
                    .associate { (method, byId) ->
                        method to byId.values.sortedWith(
                            if (method == "level-up") {
                                compareBy({ it.level == 0 }, { it.level }, { it.slug })
                            } else {
                                compareBy { it.slug }
                            }
                        )
                    }
                GenMoves(
                    generation = generation,
                    groupsPresent = groupsPresent[generation].orEmpty(),
                    byMethod = sortedMethods
                )
            }
    }

    Column {
        SectionTitle(if (de) "Attacken" else "Moves")
        if (generations.isEmpty()) {
            Text(
                if (de) "Keine Attacken verzeichnet." else "No moves recorded.",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            return@Column
        }

        var selectedGeneration by remember(pokemon.id) {
            mutableStateOf(
                generations.lastOrNull { it.generation != null }?.generation
                    ?: generations.last().generation
            )
        }
        val selected = generations.firstOrNull { it.generation == selectedGeneration }
            ?: generations.last()

        // Move details, fetched lazily per selected generation (cached in
        // memory here and on disk by OkHttp, so revisiting a gen is free).
        val moveDetails = remember(pokemon.id) {
            mutableStateMapOf<Int, MoveDetail>()
        }
        LaunchedEffect(pokemon.id, selectedGeneration) {
            val missing = selected.byMethod.values.flatten()
                .map { it.moveId }.distinct()
                .filter { it !in moveDetails }
            if (missing.isEmpty()) return@LaunchedEffect
            val semaphore = Semaphore(8)
            coroutineScope {
                missing.map { moveId ->
                    async {
                        semaphore.withPermit {
                            runCatching { repository.move(moveId) }.getOrNull()
                                ?.let { moveDetails[moveId] = it }
                        }
                    }
                }.awaitAll()
            }
        }

        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            generations.forEach { gen ->
                FilterChip(
                    selected = gen.generation == selectedGeneration,
                    onClick = { selectedGeneration = gen.generation },
                    label = {
                        Text(
                            gen.generation?.let { "Gen. ${romanNumeral(it)}" }
                                ?: if (de) "Sonstige" else "Other"
                        )
                    }
                )
            }
        }

        selected.byMethod.forEach { (method, entries) ->
            Text(
                "${moveMethodLabel(method, de)} (${entries.size})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 14.dp, bottom = 4.dp)
            )
            entries.forEach { entry ->
                MoveRow(entry, moveDetails[entry.moveId], selected, de)
            }
        }
    }
}

@Composable
private fun MoveRow(
    entry: MoveEntry,
    detail: MoveDetail?,
    generation: GenMoves,
    de: Boolean
) {
    val name = (if (de) detail?.localizedName("de") else null)
        ?: prettify(entry.slug)
    Column(Modifier.padding(vertical = 3.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                name + if (entry.method == "level-up" && entry.level > 0) {
                    " · Lv. ${entry.level}"
                } else "",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f)
            )
            detail?.type?.name?.let { type ->
                Box(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(typeColor(type))
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text(
                        prettify(type),
                        color = Color.White,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
        val subline = buildList {
            detail?.let { d ->
                add(
                    listOf(
                        (if (de) "Stärke " else "Power ") + (d.power?.toString() ?: "—"),
                        (if (de) "Genauigkeit " else "Accuracy ") +
                            (d.accuracy?.let { "$it%" } ?: "—"),
                        "${d.pp?.toString() ?: "—"} PP",
                        when (d.damageClass?.name) {
                            "physical" -> if (de) "Physisch" else "Physical"
                            "special" -> if (de) "Spezial" else "Special"
                            "status" -> "Status"
                            else -> d.damageClass?.name?.let { prettify(it) } ?: ""
                        }
                    ).filter { it.isNotBlank() }.joinToString(" · ")
                )
            }
            // Only in some of this generation's version groups? Name them.
            if (generation.groupsPresent.size > 1 &&
                entry.versionGroups != generation.groupsPresent
            ) {
                add(
                    entry.versionGroups.sorted()
                        .joinToString(", ") { prettify(it.removePrefix("the-")) }
                )
            }
        }
        if (subline.isNotEmpty()) {
            Text(
                subline.joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

// --------------------------------------------------------------- encounters

/**
 * Locations, collapsed by default (explicit user request — unlike the rest
 * of the app, this section does NOT show everything at once). Tapping the
 * header expands it; inside, each game is a clickable chip and only the
 * selected game's locations are shown. Tap the game again to collapse it,
 * or another game to switch.
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun EncountersSection(encounters: List<Encounter>, de: Boolean) {
    // Group by game version: version -> lines of "location · method · Lv x–y · chance"
    val byVersion = remember(encounters) {
        val map = sortedMapOf<String, MutableList<String>>()
        encounters.forEach { encounter ->
            encounter.versionDetails.forEach { versionDetail ->
                val lines = map.getOrPut(versionDetail.version.name) { mutableListOf() }
                versionDetail.encounterDetails.forEach { detail ->
                    val conditions = detail.conditionValues
                        .joinToString(", ") { prettify(it.name) }
                    lines += buildString {
                        append(prettify(encounter.locationArea.name))
                        append(" · ")
                        append(prettify(detail.method.name))
                        append(" · Lv. ${detail.minLevel}–${detail.maxLevel}")
                        append(" · ${detail.chance}%")
                        if (conditions.isNotBlank()) append(" · $conditions")
                    }
                }
            }
        }
        map
    }
    var expanded by remember(encounters) { mutableStateOf(false) }
    var selectedVersion by remember(encounters) { mutableStateOf<String?>(null) }

    Column {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded }
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                (if (de) "Fundorte" else "Where to find it") +
                    " (${byVersion.size} " +
                    (if (de) "Spiele" else "games") + ")",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            Icon(
                if (expanded) Icons.Filled.KeyboardArrowUp
                else Icons.Filled.KeyboardArrowDown,
                contentDescription = when {
                    expanded && de -> "Fundorte einklappen"
                    expanded -> "Collapse locations"
                    de -> "Fundorte ausklappen"
                    else -> "Expand locations"
                }
            )
        }
        if (!expanded) return@Column
        if (byVersion.isEmpty()) {
            Text(
                if (de) "Keine wilden Begegnungen verzeichnet (Event/Entwicklung/Tausch?)."
                else "No wild encounters recorded (event/evolution/trade?).",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            return@Column
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(top = 4.dp)
        ) {
            byVersion.keys.forEach { version ->
                FilterChip(
                    selected = selectedVersion == version,
                    onClick = {
                        selectedVersion =
                            if (selectedVersion == version) null else version
                    },
                    label = { Text("Pokémon " + prettify(version)) }
                )
            }
        }
        val selected = selectedVersion
        if (selected == null) {
            Text(
                if (de) "Tippe auf ein Spiel, um seine Fundorte zu sehen."
                else "Tap a game to see its locations.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp)
            )
        } else {
            val distinct = byVersion[selected].orEmpty().distinct()
            Spacer(Modifier.height(8.dp))
            distinct.take(30).forEach { line ->
                Text(line, style = MaterialTheme.typography.bodyMedium)
            }
            if (distinct.size > 30) {
                Text(
                    "+${distinct.size - 30} " +
                        (if (de) "weitere Einträge" else "more entries"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

// ---------------------------------------------------------------------- TCG

@Composable
private fun TcgSection(tcg: TcgCardsResponse?, de: Boolean) {
    var selected by remember { mutableStateOf<TcgCard?>(null) }
    Column {
        SectionTitle(
            (if (de) "Sammelkarten" else "TCG cards") +
                (tcg?.let { " (${it.totalCount})" } ?: "")
        )
        when {
            tcg == null -> Text(
                if (de) "Karten konnten nicht geladen werden."
                else "Couldn't load cards.",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            tcg.data.isEmpty() -> Text(
                if (de) "Keine Karten gefunden."
                else "No cards found.",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            else -> {
                val shown = tcg.data.take(99)
                shown.chunked(3).forEach { rowCards ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowCards.forEach { card ->
                            AsyncImage(
                                model = ImageRequest.Builder(LocalContext.current)
                                    .data(card.images.small)
                                    .crossfade(true).build(),
                                contentDescription = card.name,
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(0.72f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { selected = card },
                                contentScale = ContentScale.Fit
                            )
                        }
                        repeat(3 - rowCards.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
                if (tcg.totalCount > shown.size) {
                    Text(
                        (if (de) "Zeige ${shown.size} von ${tcg.totalCount} Karten."
                        else "Showing ${shown.size} of ${tcg.totalCount} cards."),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    selected?.let { card ->
        Dialog(onDismissRequest = { selected = null }) {
            Card {
                Column(
                    Modifier
                        .padding(16.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    AsyncImage(
                        model = ImageRequest.Builder(LocalContext.current)
                            .data(card.images.large ?: card.images.small)
                            .crossfade(true).build(),
                        contentDescription = card.name,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(0.72f),
                        contentScale = ContentScale.Fit
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        card.name,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    card.set?.let {
                        FactRow("Set", "${it.name} (${it.series})")
                        if (it.releaseDate.isNotBlank()) {
                            FactRow(
                                if (de) "Erschienen" else "Released",
                                it.releaseDate
                            )
                        }
                    }
                    FactRow(if (de) "Nummer" else "Number", card.number)
                    card.rarity?.let {
                        FactRow(if (de) "Seltenheit" else "Rarity", it)
                    }
                    card.artist?.let {
                        FactRow(if (de) "Illustration" else "Artist", it)
                    }
                    Button(
                        onClick = { selected = null },
                        Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp)
                    ) { Text(if (de) "Schließen" else "Close") }
                }
            }
        }
    }
}
