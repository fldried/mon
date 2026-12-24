package com.tofu.pokedex.data

/**
 * Hardcoded type-effectiveness chart (Gen VI onwards, 18 types).
 * Only non-neutral matchups are listed: attacking type -> defending type ->
 * damage multiplier. Anything missing is neutral (1x).
 */
object TypeChart {

    val types: List<String> = listOf(
        "normal", "fire", "water", "electric", "grass", "ice",
        "fighting", "poison", "ground", "flying", "psychic", "bug",
        "rock", "ghost", "dragon", "dark", "steel", "fairy"
    )

    private val chart: Map<String, Map<String, Double>> = mapOf(
        "normal" to mapOf("rock" to 0.5, "ghost" to 0.0, "steel" to 0.5),
        "fire" to mapOf(
            "fire" to 0.5, "water" to 0.5, "grass" to 2.0, "ice" to 2.0,
            "bug" to 2.0, "rock" to 0.5, "dragon" to 0.5, "steel" to 2.0
        ),
        "water" to mapOf(
            "fire" to 2.0, "water" to 0.5, "grass" to 0.5, "ground" to 2.0,
            "rock" to 2.0, "dragon" to 0.5
        ),
        "electric" to mapOf(
            "water" to 2.0, "electric" to 0.5, "grass" to 0.5,
            "ground" to 0.0, "flying" to 2.0, "dragon" to 0.5
        ),
        "grass" to mapOf(
            "fire" to 0.5, "water" to 2.0, "grass" to 0.5, "poison" to 0.5,
            "ground" to 2.0, "flying" to 0.5, "bug" to 0.5, "rock" to 2.0,
            "dragon" to 0.5, "steel" to 0.5
        ),
        "ice" to mapOf(
            "fire" to 0.5, "water" to 0.5, "grass" to 2.0, "ice" to 0.5,
            "ground" to 2.0, "flying" to 2.0, "dragon" to 2.0, "steel" to 0.5
        ),
        "fighting" to mapOf(
            "normal" to 2.0, "ice" to 2.0, "poison" to 0.5, "flying" to 0.5,
            "psychic" to 0.5, "bug" to 0.5, "rock" to 2.0, "ghost" to 0.0,
            "dark" to 2.0, "steel" to 2.0, "fairy" to 0.5
        ),
        "poison" to mapOf(
            "grass" to 2.0, "poison" to 0.5, "ground" to 0.5, "rock" to 0.5,
            "ghost" to 0.5, "steel" to 0.0, "fairy" to 2.0
        ),
        "ground" to mapOf(
            "fire" to 2.0, "electric" to 2.0, "grass" to 0.5, "poison" to 2.0,
            "flying" to 0.0, "bug" to 0.5, "rock" to 2.0, "steel" to 2.0
        ),
        "flying" to mapOf(
            "electric" to 0.5, "grass" to 2.0, "fighting" to 2.0,
            "bug" to 2.0, "rock" to 0.5, "steel" to 0.5
        ),
        "psychic" to mapOf(
            "fighting" to 2.0, "poison" to 2.0, "psychic" to 0.5,
            "dark" to 0.0, "steel" to 0.5
        ),
        "bug" to mapOf(
            "fire" to 0.5, "grass" to 2.0, "fighting" to 0.5, "poison" to 0.5,
            "flying" to 0.5, "psychic" to 2.0, "ghost" to 0.5, "dark" to 2.0,
            "steel" to 0.5, "fairy" to 0.5
        ),
        "rock" to mapOf(
            "fire" to 2.0, "ice" to 2.0, "fighting" to 0.5, "ground" to 0.5,
            "flying" to 2.0, "bug" to 2.0, "steel" to 0.5
        ),
        "ghost" to mapOf(
            "normal" to 0.0, "psychic" to 2.0, "ghost" to 2.0, "dark" to 0.5
        ),
        "dragon" to mapOf("dragon" to 2.0, "steel" to 0.5, "fairy" to 0.0),
        "dark" to mapOf(
            "fighting" to 0.5, "psychic" to 2.0, "ghost" to 2.0,
            "dark" to 0.5, "fairy" to 0.5
        ),
        "steel" to mapOf(
            "fire" to 0.5, "water" to 0.5, "electric" to 0.5, "ice" to 2.0,
            "rock" to 2.0, "steel" to 0.5, "fairy" to 2.0
        ),
        "fairy" to mapOf(
            "fire" to 0.5, "fighting" to 2.0, "poison" to 0.5,
            "dragon" to 2.0, "dark" to 2.0, "steel" to 0.5
        )
    )

    /** Damage multiplier of an [attacking] move against a defender with [defendingTypes]. */
    fun multiplier(attacking: String, defendingTypes: List<String>): Double =
        defendingTypes.fold(1.0) { acc, defending ->
            acc * (chart[attacking]?.get(defending) ?: 1.0)
        }

    /** Defending types that [attacking] hits super-effectively (2x, single type). */
    fun superEffectiveAgainst(attacking: String): List<String> =
        types.filter { (chart[attacking]?.get(it) ?: 1.0) > 1.0 }
}

/** Localized type name; German names differ quite a bit from the slugs. */
fun typeName(type: String, de: Boolean): String {
    if (!de) return prettify(type)
    return when (type) {
        "normal" -> "Normal"
        "fire" -> "Feuer"
        "water" -> "Wasser"
        "electric" -> "Elektro"
        "grass" -> "Pflanze"
        "ice" -> "Eis"
        "fighting" -> "Kampf"
        "poison" -> "Gift"
        "ground" -> "Boden"
        "flying" -> "Flug"
        "psychic" -> "Psycho"
        "bug" -> "Käfer"
        "rock" -> "Gestein"
        "ghost" -> "Geist"
        "dragon" -> "Drache"
        "dark" -> "Unlicht"
        "steel" -> "Stahl"
        "fairy" -> "Fee"
        else -> prettify(type)
    }
}
