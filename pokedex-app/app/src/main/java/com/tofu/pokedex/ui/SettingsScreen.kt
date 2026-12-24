package com.tofu.pokedex.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: AppSettings,
    store: SettingsStore,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val de = settings.language == "de"

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (de) "Einstellungen" else "Settings") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
        ) {
            Text(
                if (de) "Sprache (Namen & Einträge)" else "Language (names & entries)",
                style = MaterialTheme.typography.titleMedium
            )
            Row(Modifier.padding(vertical = 8.dp)) {
                FilterChip(
                    selected = settings.language == "en",
                    onClick = { scope.launch { store.setLanguage("en") } },
                    label = { Text("English") },
                    modifier = Modifier.padding(end = 8.dp)
                )
                FilterChip(
                    selected = settings.language == "de",
                    onClick = { scope.launch { store.setLanguage("de") } },
                    label = { Text("Deutsch") }
                )
            }

            Text(
                if (de) "Sprite-Stil" else "Sprite style",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 24.dp)
            )
            Row(Modifier.padding(vertical = 8.dp)) {
                FilterChip(
                    selected = settings.spriteStyle == SpriteStyle.ARTWORK,
                    onClick = { scope.launch { store.setSpriteStyle(SpriteStyle.ARTWORK) } },
                    label = { Text(if (de) "Offizielles Artwork" else "Official artwork") },
                    modifier = Modifier.padding(end = 8.dp)
                )
                FilterChip(
                    selected = settings.spriteStyle == SpriteStyle.PIXEL,
                    onClick = { scope.launch { store.setSpriteStyle(SpriteStyle.PIXEL) } },
                    label = { Text(if (de) "Pixel-Sprites" else "Pixel sprites") }
                )
            }

            Text(
                if (de) "Dark Mode ist Standard. Kein Paywall-Quatsch, versprochen."
                else "Dark mode is the default. No paywall nonsense, promise.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 32.dp)
            )
        }
    }
}
