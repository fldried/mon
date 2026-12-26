package com.tofu.pokedex.ui

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

enum class SpriteStyle { ARTWORK, PIXEL }

/** Home screen layout: named list rows, or image-only tiles. */
enum class HomeViewMode { LIST, TILES }

data class AppSettings(
    val language: String = "en",               // "en" or "de"
    val spriteStyle: SpriteStyle = SpriteStyle.ARTWORK
)

private val Context.dataStore by preferencesDataStore(name = "settings")

/** Persisted user settings (language + sprite style) via DataStore. */
class SettingsStore(private val context: Context) {

    private val languageKey = stringPreferencesKey("language")
    private val spriteKey = stringPreferencesKey("sprite_style")
    private val homeViewModeKey = stringPreferencesKey("home_view_mode")
    private val favoritesKey = stringSetPreferencesKey("favorite_ids")
    private val teamKey = stringPreferencesKey("team_ids")

    val settings: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        AppSettings(
            language = prefs[languageKey] ?: "en",
            spriteStyle = runCatching {
                SpriteStyle.valueOf(prefs[spriteKey] ?: SpriteStyle.ARTWORK.name)
            }.getOrDefault(SpriteStyle.ARTWORK)
        )
    }

    suspend fun setLanguage(language: String) {
        context.dataStore.edit { it[languageKey] = language }
    }

    suspend fun setSpriteStyle(style: SpriteStyle) {
        context.dataStore.edit { it[spriteKey] = style.name }
    }

    /** Home layout (list rows vs image-only tiles); defaults to list. */
    val homeViewMode: Flow<HomeViewMode> = context.dataStore.data.map { prefs ->
        runCatching {
            HomeViewMode.valueOf(prefs[homeViewModeKey] ?: HomeViewMode.LIST.name)
        }.getOrDefault(HomeViewMode.LIST)
    }

    suspend fun setHomeViewMode(mode: HomeViewMode) {
        context.dataStore.edit { it[homeViewModeKey] = mode.name }
    }

    // --------------------------------------------------- favorites + team
    // Same DataStore file as the settings (one preferencesDataStore
    // delegate per file), so favorites/team live here too.

    /** Favorite species ids (unordered set). */
    val favorites: Flow<Set<Int>> = context.dataStore.data.map { prefs ->
        prefs[favoritesKey].orEmpty().mapNotNull { it.toIntOrNull() }.toSet()
    }

    /** Team species ids, in slot order, at most [MAX_TEAM_SIZE]. */
    val team: Flow<List<Int>> = context.dataStore.data.map { prefs ->
        prefs[teamKey].orEmpty().split(",")
            .mapNotNull { it.trim().toIntOrNull() }
            .distinct()
            .take(MAX_TEAM_SIZE)
    }

    suspend fun toggleFavorite(id: Int) {
        context.dataStore.edit { prefs ->
            val current = prefs[favoritesKey].orEmpty().toMutableSet()
            if (!current.remove(id.toString())) current.add(id.toString())
            prefs[favoritesKey] = current
        }
    }

    /** Adds [id] if there is a free slot and it isn't already in. */
    suspend fun addToTeam(id: Int) {
        context.dataStore.edit { prefs ->
            val current = prefs[teamKey].orEmpty().split(",")
                .mapNotNull { it.trim().toIntOrNull() }.toMutableList()
            if (id !in current && current.size < MAX_TEAM_SIZE) {
                current.add(id)
                prefs[teamKey] = current.joinToString(",")
            }
        }
    }

    suspend fun removeFromTeam(id: Int) {
        context.dataStore.edit { prefs ->
            val current = prefs[teamKey].orEmpty().split(",")
                .mapNotNull { it.trim().toIntOrNull() }
                .filter { it != id }
            prefs[teamKey] = current.joinToString(",")
        }
    }

    suspend fun clearTeam() {
        context.dataStore.edit { it[teamKey] = "" }
    }

    companion object {
        const val MAX_TEAM_SIZE = 6
    }
}
