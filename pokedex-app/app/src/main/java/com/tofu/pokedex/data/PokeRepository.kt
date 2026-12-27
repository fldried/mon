package com.tofu.pokedex.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Cache
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/**
 * All network access. PokéAPI asks clients to cache aggressively
 * (https://pokeapi.co/docs/v2#fairuse), so OkHttp gets a 100 MB disk cache
 * and we force-cache responses for a week — Pokédex data barely changes.
 * The TCG API works without a key at a limited rate; caching helps there too.
 */
class PokeRepository(context: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    private val client: OkHttpClient = OkHttpClient.Builder()
        .cache(Cache(File(context.cacheDir, "http_cache"), 100L * 1024 * 1024))
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .addNetworkInterceptor { chain ->
            // Rewrite cache headers so responses stay usable offline for a week.
            chain.proceed(chain.request()).newBuilder()
                .header("Cache-Control", "public, max-age=${7 * 24 * 60 * 60}")
                .removeHeader("Pragma")
                .build()
        }
        .build()

    private suspend fun get(url: String): String = withContext(Dispatchers.IO) {
        // Browser-like UA: bisafans.de (trivia) may reject OkHttp's default.
        val request = Request.Builder().url(url)
            .header(
                "User-Agent",
                "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 " +
                    "(KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36"
            )
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("HTTP ${response.code} for $url")
            }
            response.body?.string() ?: throw IllegalStateException("Empty body for $url")
        }
    }

    private suspend inline fun <reified T> getJson(url: String): T =
        json.decodeFromString(get(url))

    // ------------------------------------------------------------------ list

    /**
     * All species (ids 1..1025; form entries with id >= 10000 are skipped in
     * v1) plus German names from the veekun CSV — one bulk file instead of
     * 1025 species requests just to localize the list.
     */
    suspend fun pokemonList(): List<PokemonListEntry> {
        val list: PokemonListResponse =
            getJson("https://pokeapi.co/api/v2/pokemon?limit=100000")
        val german = runCatching { germanNames() }.getOrDefault(emptyMap())
        return list.results
            .mapNotNull { entry ->
                val id = entry.id ?: return@mapNotNull null
                if (id > 1025) null
                else PokemonListEntry(id = id, slug = entry.name, germanName = german[id])
            }
            .sortedBy { it.id }
    }

    /** species id -> German name (local_language_id 6 in veekun's CSV). */
    private suspend fun germanNames(): Map<Int, String> {
        val csv = get(
            "https://raw.githubusercontent.com/veekun/pokedex/master/" +
                "pokedex/data/csv/pokemon_species_names.csv"
        )
        val result = HashMap<Int, String>()
        csv.lineSequence().drop(1).forEach { line ->
            // pokemon_species_id,local_language_id,name,genus (names contain no commas)
            val parts = line.split(",")
            if (parts.size >= 3 && parts[1] == "6") {
                parts[0].toIntOrNull()?.let { result[it] = parts[2] }
            }
        }
        return result
    }

    // ---------------------------------------------------------------- detail

    suspend fun pokemon(id: Int): PokemonDetail =
        getJson("https://pokeapi.co/api/v2/pokemon/$id")

    suspend fun species(id: Int): SpeciesDetail =
        getJson("https://pokeapi.co/api/v2/pokemon-species/$id")

    suspend fun evolutionChain(url: String): EvolutionChainResponse = getJson(url)

    suspend fun encounters(pokemonId: Int): List<Encounter> =
        getJson("https://pokeapi.co/api/v2/pokemon/$pokemonId/encounters")

    /** Move details (type/power/accuracy/PP/class + localized names), disk-cached. */
    suspend fun move(id: Int): MoveDetail =
        getJson("https://pokeapi.co/api/v2/move/$id")

    /** Ability details (localized names + flavor/effect text), disk-cached. */
    suspend fun ability(id: Int): AbilityDetail =
        getJson("https://pokeapi.co/api/v2/ability/$id")

    // --------------------------------------------------------------- filters

    /**
     * Species ids (<= 1025) having [type]. The type endpoint also lists
     * form ids >= 10000; those are dropped, so a species whose *form* has
     * the type but whose default form doesn't (e.g. Alolan Raichu's
     * Psychic) won't match — acceptable v1 limitation.
     */
    suspend fun pokemonIdsByType(type: String): Set<Int> {
        val response: TypePokemonResponse =
            getJson("https://pokeapi.co/api/v2/type/$type")
        return response.pokemon.mapNotNull { it.pokemon.id }
            .filter { it in 1..1025 }.toSet()
    }

    /** Species ids introduced in generation [generation] (1..9). */
    suspend fun pokemonIdsByGeneration(generation: Int): Set<Int> {
        val response: GenerationResponse =
            getJson("https://pokeapi.co/api/v2/generation/$generation")
        return response.pokemonSpecies.mapNotNull { it.id }
            .filter { it in 1..1025 }.toSet()
    }

    /**
     * Species ids (<= 1025) having ability [slug], hidden ability
     * included. Form ids >= 10000 are dropped like in [pokemonIdsByType].
     */
    suspend fun pokemonIdsByAbility(slug: String): Set<Int> {
        val response: AbilityPokemonResponse =
            getJson("https://pokeapi.co/api/v2/ability/$slug")
        return response.pokemon.mapNotNull { it.pokemon.id }
            .filter { it in 1..1025 }.toSet()
    }

    /** All ability slugs, for filter autocomplete. One cached request. */
    suspend fun abilityNames(): List<String> {
        val response: PokemonListResponse =
            getJson("https://pokeapi.co/api/v2/ability?limit=100000")
        return response.results.map { it.name }.filter { it.isNotBlank() }
    }

    /**
     * TCG cards for a species, searched by its English base name so forms
     * (Mega, Alolan, ...) still find the species' cards. Capped at one page
     * of 250 in v1; [TcgCardsResponse.totalCount] says how many exist.
     */
    // ---------------------------------------------------------------- trivia

    /**
     * Fun facts for a species. German comes from bisafans.de, English from
     * Bulbapedia; if the German page yields nothing, English is the
     * fallback. Returns an empty item list (never throws) when no source
     * has trivia, so the UI can hide the list gracefully.
     */
    suspend fun trivia(id: Int, englishName: String, language: String): TriviaResult {
        if (language == "de") {
            val german = runCatching { bisafansTrivia(id) }.getOrDefault(emptyList())
            if (german.isNotEmpty()) return TriviaResult(german, "Bisafans")
        }
        val english = runCatching { bulbapediaTrivia(englishName) }
            .getOrDefault(emptyList())
        return TriviaResult(english, "Bulbapedia")
    }

    private suspend fun bisafansTrivia(id: Int): List<String> {
        val padded = id.toString().padStart(3, '0') // 1 -> 001, 1000 stays 1000
        return parseBisafansTrivia(get("https://www.bisafans.de/pokedex/$padded.php"))
    }

    private suspend fun bulbapediaTrivia(englishName: String): List<String> =
        bulbapediaSectionWikitext(englishName, "Trivia")
            ?.let { parseBulbapediaTrivia(it) }
            ?: emptyList()

    // --------------------------------------------------------------- history

    /**
     * Base-stat eras for the default form, from Bulbapedia's "Base stats"
     * section (see data/History.kt). Null means the fetch/parse failed —
     * distinct from a successful fetch, so the UI only claims "unchanged"
     * when it actually saw the data. Never throws.
     */
    suspend fun statHistory(englishName: String): List<StatEra>? =
        runCatching {
            bulbapediaSectionWikitext(englishName, "Base stats")
                ?.let { parseBulbapediaStatHistory(it) }
                ?.takeIf { it.isNotEmpty() }
        }.getOrNull()

    /**
     * Wikitext of one named section of the species' Bulbapedia article,
     * via the MediaWiki API; null when the article/section is missing.
     */
    private suspend fun bulbapediaSectionWikitext(
        englishName: String,
        sectionLine: String
    ): String? {
        // e.g. "Mr. Mime" -> Mr._Mime_(Pokémon); ♀/♂ and é survive encoding.
        val page = URLEncoder.encode(
            "${englishName.replace(' ', '_')}_(Pokémon)", "UTF-8"
        )
        val api = "https://bulbapedia.bulbagarden.net/w/api.php" +
            "?action=parse&page=$page&format=json"
        val sectionsJson = json.parseToJsonElement(get("$api&prop=sections"))
        val sections = ((sectionsJson as? JsonObject)?.get("parse") as? JsonObject)
            ?.get("sections") as? JsonArray ?: return null
        val sectionIndex = sections
            .mapNotNull { it as? JsonObject }
            .firstOrNull { it["line"]?.jsonPrimitive?.content == sectionLine }
            ?.get("index")?.jsonPrimitive?.content
            ?: return null
        val wikitextJson = json.parseToJsonElement(
            get("$api&prop=wikitext&section=$sectionIndex")
        )
        return (((wikitextJson as? JsonObject)?.get("parse") as? JsonObject)
            ?.get("wikitext") as? JsonObject)
            ?.get("*")?.jsonPrimitive?.content
    }

    suspend fun tcgCards(englishName: String): TcgCardsResponse {
        val query = URLEncoder.encode("name:\"$englishName\"", "UTF-8")
        return getJson(
            "https://api.pokemontcg.io/v2/cards?q=$query&pageSize=250" +
                "&orderBy=set.releaseDate,number" +
                "&select=id,name,number,rarity,artist,images,set"
        )
    }
}
