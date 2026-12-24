package com.tofu.pokedex.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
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
        val request = Request.Builder().url(url).build()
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

    /**
     * TCG cards for a species, searched by its English base name so forms
     * (Mega, Alolan, ...) still find the species' cards. Capped at one page
     * of 250 in v1; [TcgCardsResponse.totalCount] says how many exist.
     */
    suspend fun tcgCards(englishName: String): TcgCardsResponse {
        val query = URLEncoder.encode("name:\"$englishName\"", "UTF-8")
        return getJson(
            "https://api.pokemontcg.io/v2/cards?q=$query&pageSize=250" +
                "&orderBy=set.releaseDate,number" +
                "&select=id,name,number,rarity,artist,images,set"
        )
    }
}
