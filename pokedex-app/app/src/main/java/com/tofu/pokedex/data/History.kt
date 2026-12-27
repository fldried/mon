package com.tofu.pokedex.data

/**
 * Base-stat history, which PokéAPI does not carry. Bulbapedia's
 * "Base stats" section splits species whose stats changed into era
 * subsections ("Generations I-V", "Generation VI onward", …), each with a
 * {{Stats}} / {{BaseStats}} template; species with forms instead get one
 * subsection per form. Only the default form's eras count here — Mega,
 * Gigantamax and regional forms already have their own cards in the
 * Forms section. Type/ability history comes from PokéAPI's
 * past_types / past_abilities (see Models.kt), not from here: the
 * template only carries the current type.
 *
 * Parsing is deliberately forgiving regex/scanner work, like Trivia.kt:
 * anything unparseable is dropped, never a crash.
 */

/**
 * One era of base stats. [label] is the era heading as written on
 * Bulbapedia (e.g. "Generations I-V"); empty when the species has a
 * single, unheaded template. [special] is the Generation I unified
 * Special stat, when the template lists it. [types] are the template's
 * type names as written (may be lowercase).
 */
data class StatEra(
    val label: String,
    val hp: Int,
    val attack: Int,
    val defense: Int,
    val spAtk: Int,
    val spDef: Int,
    val speed: Int,
    val special: Int?,
    val types: List<String>
) {
    val total: Int get() = hp + attack + defense + spAtk + spDef + speed
}

private val headingRegex =
    Regex("""(?m)^(={2,6})[ \t]*(.+?)[ \t]*\1[ \t]*$""")

private val statsTemplateStart =
    Regex("""\{\{\s*(?:Stats|BaseStats)\s*(?=[|}])""")

/**
 * Extracts the default form's stat eras from a Bulbapedia "Base stats"
 * section's wikitext, oldest first. Returns an empty list when no usable
 * template is found.
 *
 * Region rules: templates before any form heading belong to the default
 * form (Clefairy, Butterfree's eras, Pikachu's eras). The first form
 * subsection is the default form (Charizard, Rotom, Aegislash's Shield
 * Forme) — but only if no template was collected before it, so e.g.
 * Partner Pikachu after Pikachu's era templates stays excluded. Every
 * later form subsection is ignored, including era headings nested in it.
 */
fun parseBulbapediaStatHistory(wikitext: String): List<StatEra> {
    val text = wikitext.replace(
        Regex("""<!--.*?-->""", RegexOption.DOT_MATCHES_ALL), ""
    )
    val eras = mutableListOf<StatEra>()
    var baseLevel: Int? = null // level of the ====Base stats==== heading
    var formAllowed = true
    var seenFormHeading = false
    var currentEraLabel = ""

    var pos = 0
    while (pos < text.length) {
        val heading = headingRegex.find(text, pos)
        val template = statsTemplateStart.find(text, pos)
        // Whichever comes first in the text is processed first.
        if (heading != null &&
            (template == null || heading.range.first < template.range.first)
        ) {
            val level = heading.groupValues[1].length
            val title = cleanHeading(heading.groupValues[2])
            pos = heading.range.last + 1
            when {
                baseLevel == null -> baseLevel = level // the section heading
                level <= (baseLevel ?: level) -> return dedupeEras(eras)
                isEraHeading(title) -> {
                    if (formAllowed) currentEraLabel = title
                }
                else -> { // a form subsection
                    val isFirstForm = !seenFormHeading
                    seenFormHeading = true
                    formAllowed = isFirstForm && eras.isEmpty()
                    currentEraLabel = ""
                }
            }
        } else if (template != null) {
            val end = templateEnd(text, template.range.first)
            if (end < 0) break
            val body = text.substring(template.range.first, end)
            pos = end
            if (formAllowed) {
                parseStatsTemplate(body, currentEraLabel)?.let { eras += it }
            }
        } else {
            break
        }
    }
    return dedupeEras(eras)
}

/** Index just past the closing "}}" matching the "{{" at [start], or -1. */
private fun templateEnd(text: String, start: Int): Int {
    var depth = 0
    var i = start
    while (i < text.length - 1) {
        when {
            text[i] == '{' && text[i + 1] == '{' -> { depth++; i += 2 }
            text[i] == '}' && text[i + 1] == '}' -> {
                depth--; i += 2
                if (depth == 0) return i
            }
            else -> i++
        }
    }
    return -1
}

/**
 * Parses one {{Stats|type=Bug|type2=Flying|HP=60|…}} template. All six
 * stats must be present and numeric, otherwise the template is dropped.
 */
private fun parseStatsTemplate(body: String, label: String): StatEra? {
    val params = HashMap<String, String>()
    // Split on top-level pipes only; nested templates keep their pipes.
    var depth = 0
    var partStart = 0
    val parts = mutableListOf<String>()
    var i = 0
    while (i < body.length - 1) {
        when {
            body[i] == '{' && body[i + 1] == '{' -> { depth++; i += 2 }
            body[i] == '}' && body[i + 1] == '}' -> { depth--; i += 2 }
            body[i] == '|' && depth == 1 -> {
                parts += body.substring(partStart, i)
                i++
                partStart = i
            }
            else -> i++
        }
    }
    parts += body.substring(partStart)
    for (part in parts.drop(1)) { // first part is "{{Stats"
        val eq = part.indexOf('=')
        if (eq <= 0) continue
        val key = part.substring(0, eq).trim().lowercase()
        val value = part.substring(eq + 1)
            .replace(Regex("""\{\{[^{}]*\}\}"""), "")
            .replace(Regex("""<[^>]+>"""), "")
            .trim()
        if (value.isNotEmpty()) params[key] = value
    }
    fun stat(key: String): Int? =
        params[key]?.let { Regex("""\d+""").find(it)?.value?.toIntOrNull() }
    val hp = stat("hp") ?: return null
    val attack = stat("attack") ?: return null
    val defense = stat("defense") ?: return null
    val spAtk = stat("spatk") ?: return null
    val spDef = stat("spdef") ?: return null
    val speed = stat("speed") ?: return null
    val types = listOfNotNull(params["type"], params["type2"])
        .map { it.trim() }
        .filter { it.isNotEmpty() && !it.equals("none", ignoreCase = true) }
    return StatEra(
        label = label,
        hp = hp,
        attack = attack,
        defense = defense,
        spAtk = spAtk,
        spDef = spDef,
        speed = speed,
        special = stat("special"),
        types = types
    )
}

/** Era headings mention generations; anything else is a form heading. */
private fun isEraHeading(title: String): Boolean =
    title.contains("generation", ignoreCase = true) ||
        Regex("""(?i)^gens?\b""").containsMatchIn(title)

/**
 * "[[Generation I|Generations I]]-{{gen|V}}" -> "Generations I-V".
 * Links keep their label; {{gen|V}} in a heading is just the numeral.
 */
private fun cleanHeading(raw: String): String {
    var result = raw
    result = Regex("""\[\[([^\]|]+)\|([^\]]+)\]\]""")
        .replace(result) { it.groupValues[2] }
    result = Regex("""\[\[([^\]]+)\]\]""").replace(result) { it.groupValues[1] }
    result = Regex("""\{\{\s*gen\s*\|\s*([^|}]+)[^}]*\}\}""", RegexOption.IGNORE_CASE)
        .replace(result) { it.groupValues[1].trim() }
    result = result.replace(Regex("""\{\{[^{}]*\}\}"""), "")
    result = result.replace("'''", "").replace("''", "")
    return result.replace(Regex("""\s+"""), " ").trim()
}

/**
 * Drops consecutive eras with identical stats/types (duplicate templates
 * happen), keeping the first label.
 */
private fun dedupeEras(eras: List<StatEra>): List<StatEra> {
    val result = mutableListOf<StatEra>()
    for (era in eras) {
        val prev = result.lastOrNull()
        val sameAsPrev = prev != null &&
            prev.hp == era.hp && prev.attack == era.attack &&
            prev.defense == era.defense && prev.spAtk == era.spAtk &&
            prev.spDef == era.spDef && prev.speed == era.speed &&
            prev.special == era.special &&
            prev.types.map { it.lowercase() } == era.types.map { it.lowercase() }
        if (!sameAsPrev) result += era
    }
    return result
}
