package com.tofu.pokedex.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * PokéAPI (https://pokeapi.co/api/v2) + Pokémon TCG API response models.
 * Only the fields the app actually uses are declared; unknown keys are
 * ignored by the Json config in [PokeRepository].
 */

@Serializable
// name is absent for url-only resources e.g. evolution_chain
data class NamedResource(val name: String = "", val url: String = "") {
    /** Trailing numeric id of a PokéAPI resource URL, e.g. ".../pokemon/25/" -> 25. */
    val id: Int? get() = url.trimEnd('/').substringAfterLast('/').toIntOrNull()
}

@Serializable
data class PokemonListResponse(
    val count: Int = 0,
    val results: List<NamedResource> = emptyList()
)

// ---------------------------------------------------------------- Pokémon ---

@Serializable
data class PokemonDetail(
    val id: Int,
    val name: String,
    val height: Int = 0,          // decimetres
    val weight: Int = 0,          // hectograms
    @SerialName("base_experience") val baseExperience: Int? = null,
    val abilities: List<AbilitySlot> = emptyList(),
    val types: List<TypeSlot> = emptyList(),
    val stats: List<StatSlot> = emptyList(),
    val species: NamedResource,
    val sprites: Sprites = Sprites(),
    @SerialName("past_types") val pastTypes: List<PastTypes> = emptyList(),
    @SerialName("past_abilities") val pastAbilities: List<PastAbilities> = emptyList(),
    val moves: List<PokemonMove> = emptyList(),
    val cries: Cries? = null
)

/** PokéAPI cry audio URLs (ogg). Either may be missing for newer forms. */
@Serializable
data class Cries(
    val latest: String? = null,
    val legacy: String? = null
)

@Serializable
data class AbilitySlot(
    @SerialName("is_hidden") val isHidden: Boolean = false,
    val slot: Int = 0,
    val ability: NamedResource? = null // null in past_abilities when a slot had no ability
)

@Serializable
data class TypeSlot(val slot: Int = 0, val type: NamedResource)

@Serializable
data class StatSlot(
    @SerialName("base_stat") val baseStat: Int,
    val effort: Int = 0,
    val stat: NamedResource
)

@Serializable
data class Sprites(
    @SerialName("front_default") val frontDefault: String? = null,
    @SerialName("front_shiny") val frontShiny: String? = null,
    val other: OtherSprites? = null
)

@Serializable
data class OtherSprites(
    @SerialName("official-artwork") val officialArtwork: OfficialArtwork? = null
)

@Serializable
data class OfficialArtwork(
    @SerialName("front_default") val frontDefault: String? = null,
    @SerialName("front_shiny") val frontShiny: String? = null
)

@Serializable
data class PastTypes(
    val generation: NamedResource,
    val types: List<TypeSlot> = emptyList()
)

@Serializable
data class PastAbilities(
    val generation: NamedResource,
    val abilities: List<AbilitySlot> = emptyList()
)

// ------------------------------------------------------------------ Moves ---

@Serializable
data class PokemonMove(
    val move: NamedResource,
    @SerialName("version_group_details")
    val versionGroupDetails: List<VersionGroupDetail> = emptyList()
)

@Serializable
data class VersionGroupDetail(
    @SerialName("level_learned_at") val levelLearnedAt: Int = 0,
    @SerialName("version_group") val versionGroup: NamedResource,
    @SerialName("move_learn_method") val moveLearnMethod: NamedResource
)

/** PokéAPI /move/{id} — fetched lazily per move for the selected generation. */
@Serializable
data class MoveDetail(
    val id: Int = 0,
    val name: String = "",
    val type: NamedResource? = null,
    val power: Int? = null,
    val accuracy: Int? = null,
    val pp: Int? = null,
    @SerialName("damage_class") val damageClass: NamedResource? = null,
    val names: List<LocalizedName> = emptyList()
) {
    fun localizedName(language: String): String? =
        names.firstOrNull { it.language.name == language }?.name
}

// --------------------------------------------------------------- Abilities ---

/** PokéAPI /ability/{id} — fetched lazily when an ability is tapped. */
@Serializable
data class AbilityDetail(
    val id: Int = 0,
    val name: String = "",
    val names: List<LocalizedName> = emptyList(),
    @SerialName("flavor_text_entries")
    val flavorTextEntries: List<AbilityFlavorEntry> = emptyList(),
    @SerialName("effect_entries")
    val effectEntries: List<AbilityEffectEntry> = emptyList()
) {
    fun localizedName(language: String): String? =
        names.firstOrNull { it.language.name == language }?.name

    /**
     * Best description for [language]: newest flavor text in that language,
     * then its short effect, then the same in English. Flavor entries are
     * not ordered by recency, so "newest" = highest version-group id.
     */
    fun description(language: String): String? {
        fun flavor(lang: String): String? = flavorTextEntries
            .filter { it.language.name == lang }
            .maxByOrNull { it.versionGroup.id ?: 0 }
            ?.flavorText?.replace(Regex("\\s+"), " ")?.trim()
        fun shortEffect(lang: String): String? = effectEntries
            .firstOrNull { it.language.name == lang }
            ?.shortEffect?.replace(Regex("\\s+"), " ")?.trim()
        return flavor(language) ?: shortEffect(language)
            ?: flavor("en") ?: shortEffect("en")
    }
}

@Serializable
data class AbilityFlavorEntry(
    @SerialName("flavor_text") val flavorText: String = "",
    val language: NamedResource,
    @SerialName("version_group") val versionGroup: NamedResource
)

@Serializable
data class AbilityEffectEntry(
    val effect: String = "",
    @SerialName("short_effect") val shortEffect: String = "",
    val language: NamedResource
)

// ---------------------------------------------------------------- Filters ---

/** PokéAPI /type/{name} — pokemon list includes form ids >= 10000. */
@Serializable
data class TypePokemonResponse(
    val pokemon: List<TypePokemonSlot> = emptyList()
)

@Serializable
data class TypePokemonSlot(
    val slot: Int = 0,
    val pokemon: NamedResource
)

/** PokéAPI /generation/{n} — species ids directly. */
@Serializable
data class GenerationResponse(
    @SerialName("pokemon_species") val pokemonSpecies: List<NamedResource> = emptyList()
)

/** PokéAPI /ability/{slug} — pokemon list includes hidden-ability holders. */
@Serializable
data class AbilityPokemonResponse(
    val pokemon: List<AbilityPokemonSlot> = emptyList()
)

@Serializable
data class AbilityPokemonSlot(
    @SerialName("is_hidden") val isHidden: Boolean = false,
    val slot: Int = 0,
    val pokemon: NamedResource
)

// ---------------------------------------------------------------- Species ---

@Serializable
data class SpeciesDetail(
    val id: Int,
    val name: String,
    val order: Int = 0,
    @SerialName("gender_rate") val genderRate: Int = -1, // eighths female, -1 = genderless
    @SerialName("capture_rate") val captureRate: Int = 0,
    @SerialName("base_happiness") val baseHappiness: Int? = null,
    @SerialName("is_baby") val isBaby: Boolean = false,
    @SerialName("is_legendary") val isLegendary: Boolean = false,
    @SerialName("is_mythical") val isMythical: Boolean = false,
    @SerialName("hatch_counter") val hatchCounter: Int = 0,
    @SerialName("has_gender_differences") val hasGenderDifferences: Boolean = false,
    @SerialName("forms_switchable") val formsSwitchable: Boolean = false,
    @SerialName("growth_rate") val growthRate: NamedResource? = null,
    @SerialName("egg_groups") val eggGroups: List<NamedResource> = emptyList(),
    val shape: NamedResource? = null,
    val color: NamedResource? = null,
    val habitat: NamedResource? = null,
    val generation: NamedResource? = null,
    @SerialName("flavor_text_entries") val flavorTextEntries: List<FlavorTextEntry> = emptyList(),
    val genera: List<Genus> = emptyList(),
    val names: List<LocalizedName> = emptyList(),
    @SerialName("evolution_chain") val evolutionChain: NamedResource? = null,
    val varieties: List<Variety> = emptyList()
) {
    fun localizedName(language: String): String? =
        names.firstOrNull { it.language.name == language }?.name

    fun genus(language: String): String? =
        genera.firstOrNull { it.language.name == language }?.genus
}

@Serializable
data class FlavorTextEntry(
    @SerialName("flavor_text") val flavorText: String,
    val language: NamedResource,
    val version: NamedResource
)

@Serializable
data class Genus(val genus: String, val language: NamedResource)

@Serializable
data class LocalizedName(val name: String, val language: NamedResource)

@Serializable
data class Variety(
    @SerialName("is_default") val isDefault: Boolean = false,
    val pokemon: NamedResource
)

// -------------------------------------------------------------- Evolution ---

@Serializable
data class EvolutionChainResponse(val id: Int = 0, val chain: ChainLink)

@Serializable
data class ChainLink(
    val species: NamedResource,
    @SerialName("evolution_details") val evolutionDetails: List<EvolutionDetail> = emptyList(),
    @SerialName("evolves_to") val evolvesTo: List<ChainLink> = emptyList()
)

@Serializable
data class EvolutionDetail(
    val trigger: NamedResource? = null,
    @SerialName("min_level") val minLevel: Int? = null,
    val item: NamedResource? = null,
    @SerialName("held_item") val heldItem: NamedResource? = null,
    @SerialName("min_happiness") val minHappiness: Int? = null,
    @SerialName("min_beauty") val minBeauty: Int? = null,
    @SerialName("min_affection") val minAffection: Int? = null,
    @SerialName("time_of_day") val timeOfDay: String = "",
    @SerialName("known_move") val knownMove: NamedResource? = null,
    @SerialName("known_move_type") val knownMoveType: NamedResource? = null,
    val location: NamedResource? = null,
    @SerialName("trade_species") val tradeSpecies: NamedResource? = null,
    @SerialName("needs_overworld_rain") val needsOverworldRain: Boolean = false,
    @SerialName("turn_upside_down") val turnUpsideDown: Boolean = false,
    @SerialName("relative_physical_stats") val relativePhysicalStats: Int? = null,
    @SerialName("party_species") val partySpecies: NamedResource? = null,
    @SerialName("party_type") val partyType: NamedResource? = null,
    val gender: Int? = null
)

// ------------------------------------------------------------- Encounters ---

@Serializable
data class Encounter(
    @SerialName("location_area") val locationArea: NamedResource,
    @SerialName("version_details") val versionDetails: List<EncounterVersionDetail> = emptyList()
)

@Serializable
data class EncounterVersionDetail(
    val version: NamedResource,
    @SerialName("max_chance") val maxChance: Int = 0,
    @SerialName("encounter_details") val encounterDetails: List<EncounterDetail> = emptyList()
)

@Serializable
data class EncounterDetail(
    @SerialName("min_level") val minLevel: Int = 0,
    @SerialName("max_level") val maxLevel: Int = 0,
    val chance: Int = 0,
    val method: NamedResource,
    @SerialName("condition_values") val conditionValues: List<NamedResource> = emptyList()
)

// -------------------------------------------------------------------- TCG ---

@Serializable
data class TcgCardsResponse(
    val data: List<TcgCard> = emptyList(),
    val page: Int = 1,
    val pageSize: Int = 0,
    val count: Int = 0,
    val totalCount: Int = 0
)

@Serializable
data class TcgCard(
    val id: String,
    val name: String,
    val number: String = "",
    val rarity: String? = null,
    val artist: String? = null,
    val images: TcgImages = TcgImages(),
    val set: TcgSet? = null
)

@Serializable
data class TcgImages(val small: String? = null, val large: String? = null)

@Serializable
data class TcgSet(
    val id: String = "",
    val name: String = "",
    val series: String = "",
    val releaseDate: String = ""
)

// --------------------------------------------------------------- App-level ---

/** One row of the home list. [germanName] is filled from a bulk CSV (see repository). */
data class PokemonListEntry(
    val id: Int,
    val slug: String,
    val germanName: String? = null
) {
    fun displayName(language: String): String =
        if (language == "de" && !germanName.isNullOrBlank()) germanName
        else prettify(slug)
}

/** "mr-mime" -> "Mr Mime", "ho-oh" -> "Ho-Oh" (good enough for slugs). */
fun prettify(slug: String): String =
    slug.split("-").joinToString(" ") { part ->
        part.replaceFirstChar { it.uppercase() }
    }.replace("Ho Oh", "Ho-Oh")

/** Sprite/artwork URLs follow the PokeAPI/sprites repo layout. */
fun spriteUrl(id: Int, artwork: Boolean): String =
    if (artwork)
        "https://raw.githubusercontent.com/PokeAPI/sprites/master/sprites/pokemon/other/official-artwork/$id.png"
    else
        "https://raw.githubusercontent.com/PokeAPI/sprites/master/sprites/pokemon/$id.png"
