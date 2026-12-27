# Pokédex (working title)

An in-depth, reference-first Pokédex Android app built for Tofu, because the
existing ones hide the interesting stuff behind dropdowns and paywalls.

- **Package:** `com.tofu.pokedex`
- **Stack:** Kotlin, Jetpack Compose, Material 3 (dark mode by default — and
  currently dark only; no paywall anything, ever)
- **Data:** [PokéAPI](https://pokeapi.co/api/v2) (no key) +
  [Pokémon TCG API](https://pokemontcg.io) (no key, rate-limited) +
  veekun's CSV for bulk German species names
- **compileSdk / targetSdk:** 34 · **minSdk:** 26

## Features (v1)

### Home
- Searchable list of all 1025 species (id, name, sprite/artwork).
- Search matches English slug, localized name, or dex number.
- **Filters** (Filter chip with active-count badge; panel expands below):
  type (18 localized chips), generation (I–IX), and ability (text field
  with autocomplete over ability slugs). Filters combine with search text
  and All/Favorites as an intersection; active filters stay visible as
  removable chips even with the panel collapsed, with a result count.
  Session-only, not persisted. Type/ability filters match species ids
  only — a form-only typing/ability (e.g. Alolan Raichu's Psychic)
  doesn't make the species match.
- Star toggle on every row; **All / Favorites** filter chips show
  favorites only (persisted via DataStore).
- **List / Tiles view toggle** (icon chips next to the filters,
  persisted via DataStore): tiles mode is an image-only grid — no names,
  no dex numbers, just artwork/sprite tiles with a favorite star in the
  corner. Search and All/Favorites filtering work in both modes.
- Team icon in the top bar opens the team builder.
- General data loads on startup; responses are disk-cached for a week
  (OkHttp cache, 100 MB) per PokéAPI fair-use guidance, so repeat launches
  are fast and mostly offline-capable.

### Favorites + team builder (persisted via DataStore)
- Favorite any Pokémon from the home list or the star in the detail
  top bar; favorites survive restarts.
- Team of up to 6 (ordered, no duplicates): add/remove from the detail
  screen ("Add to team" / "In team — remove", disabled when full) or
  quick-add from favorites on the team screen.
- Team screen shows all 6 slots (empty ones included), sprite, localized
  name, and types; tap a member for its detail screen, X removes it,
  "Clear" empties the team.
- **Defensive coverage**: for each of the 18 attacking types, how many
  members are weak / resistant / immune (hardcoded Gen VI+ type chart,
  dual types multiplied).
- **STAB coverage**: which types the team hits super-effectively with
  its own types, and which it doesn't. All visible at once, no dropdowns.

### Settings (persisted via DataStore)
- Language: **English / Deutsch** — names and Pokédex entries.
- Sprite style: **official artwork / classic pixel sprites**.

### Pokémon detail (loaded on open)
- Header: artwork/sprite per setting, localized name (form pages add the
  form suffix, e.g. "Glurak (Mega X)"), species dex number, type chips
  (localized), height, weight, abilities on one line with the hidden
  ability in parentheses. **Speaker button** next to the name plays the
  Pokémon's cry (PokéAPI `cries`, latest with legacy fallback).
- **Ability descriptions**: ability names are tappable; tapping toggles a
  description block under the header facts. Text is the newest flavor
  text in the selected language, falling back to its short effect, then
  English flavor/short effect. German ability names replace the English
  slugs once details load (all of the Pokémon's abilities load up front,
  disk-cached).
- **Swipe left/right** anywhere on the page to go to the next/previous
  dex number (clamped to 1–1025). The flavor-entry pager keeps its own
  horizontal swipes and vertical scrolling is unaffected; swiping
  replaces the current detail screen instead of stacking, so back
  returns toward home.
- Base stats with color-coded bars and total.
- **Type effectiveness**: defensive multipliers for the Pokémon's types
  (Gen VI+ chart, dual types multiplied), grouped Very weak ×4 / Weak ×2
  / Resistant ×½ / Very resistant ×¼ / Immune ×0 with localized type
  chips; neutral types summarized in one line. All visible, no dropdown.
- **All forms visible, including shinies**: every variety of the species
  (default, Mega, regional, …) in a grid, each form showing its normal
  **and** shiny image side by side — no toggle hiding one. Images follow
  the artwork/sprite setting with cross-fallbacks; the section loads
  independently so a failing form fetch never breaks the page. Tapping a
  form card opens that form's own detail page (route
  `form/{pokemonId}/{speciesId}`) with its own stats, types, abilities,
  height/weight, and moves; species-level sections (entries, evolution,
  trivia, change history, TCG) stay species data, favorites toggle the
  species, and the form itself can join the team. The current form's card
  is highlighted, and swiping on a form page goes to the neighbouring
  species.
- **All Pokédex flavor entries** for the selected language, one card per
  game version, **swipe sideways** (HorizontalPager) with a page counter.
  No dropdowns hiding entries.
- **Evolution chain with methods**: trigger, min level, item, held item,
  happiness/affection/beauty, time of day, known move/type, location,
  trade species, party requirements, Attack vs Defense, gender, rain,
  upside-down — rendered as readable text, localized EN/DE. Tapping a
  stage navigates to that Pokémon.
- **Trivia**: genus (localized), generation, gender ratio, habitat, plus
  real fun facts as a bullet list — German from the Trivia section of
  bisafans.de's Pokédex page, English from Bulbapedia's Trivia section
  (MediaWiki API wikitext, cleaned to plain text; German falls back to
  English). Loads independently; a failed fetch only hides the bullets.
  (Egg groups, hatch cycles, capture rate, base happiness, growth rate,
  shape, color, flags, and the varieties list were removed per user
  request 2026-12-27.)
- **Change history**: base-stat eras for the default form from
  Bulbapedia's "Base stats" section (era subsections like "Generations
  I-V" / "Generation VI onward", parsed from the {{Stats}} templates;
  Mega/Gigantamax/regional form subsections ignored), with a
  "Sp. Atk 80 → 90"-style summary of what changed per era and the Gen I
  Special stat where listed. Species whose stats never changed get one
  "unchanged since introduction" line. Type and ability history come
  from PokéAPI's `past_types` / `past_abilities`. Loads independently;
  hides itself if Bulbapedia is unreachable and there is no past
  type/ability data.
- **Moves per generation, no dropdowns**: generation chips (all visible,
  latest generation preselected) and below them the full learnset grouped
  by learn method — level-up (sorted by level), TM/HM, egg, tutor, other
  methods — with counts per method. Move rows show type chip,
  power/accuracy/PP, damage class, and the German move name in German
  mode; details are fetched lazily for the selected generation only
  (max 8 parallel, disk-cached) and fill in row by row. Version groups
  within a generation are merged; a move that exists in only some of the
  generation's version groups names those groups in small print.
  Unknown version groups land on an "Other" chip instead of being dropped.
- **Encounters, collapsed by default**: the locations section starts
  closed; tapping its header expands it, and each game is a clickable
  button/chip — only the selected game's locations are shown (location
  area, method, level range, chance, condition values; capped at 30
  lines per game with a "+N more" note). Tap the game again to collapse
  it, or another game to switch.
- **TCG cards**: all cards for the species (searched by English base name,
  so forms still match), grid of small images with total count, tap for the
  large image plus set/series, release date, number, rarity, and artist.
  Shows up to 99 cards in v1; the header shows the true total.
- Loading and error states with retry on both screens.

## Building

Requirements: **JDK 17** and the **Android SDK** (platform 34,
build-tools 34.0.0). On this machine they live at:

- JDK: `~/workspace/toolchain/jdk-17.0.21.1+2`
- SDK: `~/workspace/android-sdk` (already referenced by `local.properties`;
  edit that file if you move the project)

```bash
cd ~/workspace/pokedex-app
export JAVA_HOME=~/workspace/toolchain/jdk-17.0.21.1+2
export ANDROID_HOME=~/workspace/android-sdk
./gradlew assembleDebug
# APK: app/build/outputs/apk/debug/app-debug.apk
```

Install on a device with USB debugging: `adb install app-debug.apk`, or copy
the APK to the phone and sideload it.

### ⚠️ Build status on this machine (2026-12-24)

The debug APK could **not** be built inside this sandbox, for an
environment reason, not a code reason: the sandbox intercepts raw TCP
connections ("Other TCP connections is turned off for this assistant"), and
Gradle's client↔daemon handshake is a localhost TCP socket. The daemon
starts, but its greeting is replaced by the sandbox's block message, so
every Gradle invocation fails with
`Could not receive a message from the daemon` /
`Unexpected type tag 109`. The Kotlin compile daemon and AGP workers would
hit the same wall.

What *was* verified here:
- JDK 17 (Temurin 17.0.21.1+2) and Android SDK platform 34 / build-tools
  34.0.0 / platform-tools installed under `~/workspace` (SDK packages were
  downloaded directly from dl.google.com because `sdkmanager` can't do the
  authenticated proxy).
- Gradle 8.7 distribution downloaded; wrapper jar + properties generated
  from it (`gradlew` is a minimal launcher script — regenerate the stock
  one anytime with `gradle wrapper --gradle-version 8.7`).
- Every pinned plugin/dependency version checked reachable (HTTP 200):
  AGP 8.5.2, Kotlin 2.0.20, Compose BOM 2024.09.00, Coil 2.7.0,
  kotlinx-serialization 1.7.3, DataStore 1.1.1, Navigation 2.7.7, etc.
- PokéAPI and the veekun CSV reachable; response shapes match the models.

So: on any normal machine (or if TCP loopback is enabled here),
`./gradlew assembleDebug` should just work. First build downloads
dependencies from Google Maven / Maven Central.

## Known limitations (v1)

- Species list covers ids 1–1025; alternate forms (Mega, Alolan, …)
  aren't in the list, but each has its own detail page reachable from the
  species' Forms section (and from the team screen if added there).
- German names in the *list* come from veekun's CSV; if that fetch fails,
  the list falls back to English (detail pages always use PokéAPI names).
- Ability names/descriptions, type names, species names, genus, flavor
  entries, trivia, and move names are localized (ability description
  falls back to English when no German text exists; ability *filter*
  autocomplete uses English slugs).
- Moves are merged per generation across its version groups (e.g. Gen VIII
  base games + DLC + BDSP + Legends: Arceus share one page); moves limited
  to some version groups are annotated, but there is no per-game learnset
  view yet.
- Encounters capped at 30 lines per game version; TCG grid capped at 99
  cards (totals are shown).
- TCG API without a key is rate-limited (~1000 requests/day/IP); responses
  are cached, and adding a free API key later is a one-line change.
- No release signing config yet. (Adaptive launcher icon: original
  red/white capture-ball vector on dark background.)

## Next-step ideas

- Per-version-group learnsets (split the merged generation pages by game).
- Offline-first database (Room) seeded from the cache.
- A name that isn't just "Pokédex".

## Project layout

```
app/src/main/java/com/tofu/pokedex/
  MainActivity.kt          navigation host
  data/Models.kt           PokéAPI + TCG response models
  data/PokeRepository.kt   OkHttp + disk cache, all endpoints
  data/TypeChart.kt        type-effectiveness chart + localized type names
  data/Trivia.kt           Bisafans/Bulbapedia fun-fact parsing
  data/History.kt          Bulbapedia base-stat era parsing
  ui/HomeScreen.kt         searchable species list + type/gen/ability filters
  ui/DetailScreen.kt       header + cry + abilities, stats, type
                           effectiveness, entries pager, evolution, trivia,
                           change history, moves, encounters, TCG grid
  ui/SettingsScreen.kt     language + sprite style toggles
  ui/TeamScreen.kt         team slots, favorites quick-add, coverage analysis
  ui/SettingsStore.kt      DataStore persistence (settings, favorites, team)
  ui/Theme.kt              Material 3 dark theme, type colors
```

## Build the APK for free in the cloud (GitHub Actions)

No PC needed — GitHub builds it for you:

1. Create a free account at github.com if you don't have one.
2. Create a new repository (public or private, either works; name it e.g. `pokedex`).
3. Upload the contents of this project folder to the repository (on the repo page: "uploading an existing file"). Make sure the `.github` folder is included — it contains the build workflow. If the upload UI skips hidden folders, create the file `.github/workflows/build-apk.yml` manually in the repo and paste in the contents from this project.
4. Go to the repository's **Actions** tab. The "Build APK" workflow runs automatically on upload (or tap "Run workflow" to start it manually).
5. When it finishes (green check), open the run and download the **pokedex-debug-apk** artifact — it contains `app-debug.apk`.
6. Open the APK on your Android phone and install it. You may need to allow "install unknown apps" for your browser/file manager once.

Every time you push a change, a fresh APK is built automatically.
