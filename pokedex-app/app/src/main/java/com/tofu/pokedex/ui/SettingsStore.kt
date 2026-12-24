package com.tofu.pokedex.ui

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

enum class SpriteStyle { ARTWORK, PIXEL }

data class AppSettings(
    val language: String = "en",               // "en" or "de"
    val spriteStyle: SpriteStyle = SpriteStyle.ARTWORK
)

private val Context.dataStore by preferencesDataStore(name = "settings")

/** Persisted user settings (language + sprite style) via DataStore. */
class SettingsStore(private val context: Context) {

    private val languageKey = stringPreferencesKey("language")
    private val spriteKey = stringPreferencesKey("sprite_style")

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
}
