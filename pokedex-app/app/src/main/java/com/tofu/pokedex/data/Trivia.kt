package com.tofu.pokedex.data

/**
 * Real trivia (fun facts), which PokéAPI does not carry:
 *  - German: the Trivia list on bisafans.de's Pokédex page for the species.
 *  - English: the Trivia section of the species' Bulbapedia article,
 *    fetched as wikitext via the MediaWiki API and cleaned to plain text.
 *
 * Parsing is deliberately forgiving regex work: a bullet that comes out
 * slightly awkward is fine, a crash is not. Anything unparseable is
 * dropped, and the caller falls back / hides the list gracefully.
 */

/** [source] is the attribution label, e.g. "Bisafans" or "Bulbapedia". */
data class TriviaResult(val items: List<String>, val source: String)

// ------------------------------------------------------------- Bisafans ---

/**
 * Extracts the `<li>` items of the `<ul>` following `<h3>Trivia</h3>` on a
 * bisafans Pokédex page. Returns an empty list if the section is absent.
 */
fun parseBisafansTrivia(html: String): List<String> {
    val heading = Regex("""<h3>\s*Trivia\s*</h3>""", RegexOption.IGNORE_CASE)
        .find(html) ?: return emptyList()
    val rest = html.substring(heading.range.last + 1)
    val list = Regex("""<ul[^>]*>(.*?)</ul>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        .find(rest) ?: return emptyList()
    return Regex("""<li[^>]*>(.*?)</li>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        .findAll(list.groupValues[1])
        .map { cleanHtml(it.groupValues[1]) }
        .filter { it.isNotBlank() }
        .toList()
}

/** Strips tags (links, type-icon images, sup markers) and decodes entities. */
private fun cleanHtml(fragment: String): String {
    var text = fragment
        .replace(Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE), " ")
        // Type icons carry their meaning in alt text: keep it, e.g.
        // "(<img alt="Pflanze"> <img alt="Gift">)" -> "(Pflanze Gift)".
        .replace(
            Regex("""<img[^>]*\balt="([^"]*)"[^>]*>""", RegexOption.IGNORE_CASE)
        ) { it.groupValues[1] }
        .replace(Regex("""<[^>]+>"""), "")
    text = decodeHtmlEntities(text)
    return text.replace(Regex("""\s+"""), " ")
        .replace("( )", "")
        .replace(" .", ".")
        .replace(" ,", ",")
        .trim()
}

private fun decodeHtmlEntities(text: String): String {
    var result = text
        .replace("&nbsp;", " ")
        .replace("&amp;", "&")
        .replace("&quot;", "\"")
        .replace("&apos;", "'")
        .replace("&#39;", "'")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&ndash;", "–")
        .replace("&mdash;", "—")
        .replace("&hellip;", "…")
        .replace("&auml;", "ä").replace("&Auml;", "Ä")
        .replace("&ouml;", "ö").replace("&Ouml;", "Ö")
        .replace("&uuml;", "ü").replace("&Uuml;", "Ü")
        .replace("&szlig;", "ß")
        .replace("&eacute;", "é").replace("&Eacute;", "É")
    // Numeric entities: &#228; and &#xE4;
    result = Regex("""&#(\d+);""").replace(result) { match ->
        match.groupValues[1].toIntOrNull()?.let { code ->
            runCatching { code.toChar().toString() }.getOrNull()
        } ?: match.value
    }
    result = Regex("""&#[xX]([0-9a-fA-F]+);""").replace(result) { match ->
        match.groupValues[1].toIntOrNull(16)?.let { code ->
            runCatching { code.toChar().toString() }.getOrNull()
        } ?: match.value
    }
    return result
}

// ------------------------------------------------------------ Bulbapedia ---

/**
 * Extracts bullets from a Bulbapedia Trivia section's wikitext. Stops at
 * the next heading (===Cultural impact=== etc. is not trivia). Sub-bullets
 * ("** ") are flattened in with an en-dash prefix.
 */
fun parseBulbapediaTrivia(wikitext: String): List<String> {
    val items = mutableListOf<String>()
    for (rawLine in wikitext.lineSequence()) {
        val line = rawLine.trim()
        when {
            line.startsWith("===") -> break // next subsection: done
            line.startsWith("==") -> continue // the ==Trivia== heading itself
            line.startsWith("**") -> {
                val text = cleanWikitext(line.removePrefix("**").trim())
                if (text.isNotBlank()) items += "– $text"
            }
            line.startsWith("*") -> {
                val text = cleanWikitext(line.removePrefix("*").trim())
                if (text.isNotBlank()) items += text
            }
            // Non-bullet lines (blank, stray markup) are ignored.
        }
    }
    return items
}

/** Turns one wikitext bullet into readable plain text. */
private fun cleanWikitext(text: String): String {
    var result = text
    // References and comments first, they can contain anything.
    result = result.replace(
        Regex("""<ref[^>]*/>""", RegexOption.IGNORE_CASE), ""
    )
    result = result.replace(
        Regex("""<ref[^>]*>.*?</ref>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), ""
    )
    result = result.replace(
        Regex("""<!--.*?-->""", RegexOption.DOT_MATCHES_ALL), ""
    )
    // Templates, innermost first so nesting resolves over a few passes.
    val template = Regex("""\{\{([^{}]*)\}\}""")
    repeat(8) {
        if (!template.containsMatchIn(result)) return@repeat
        result = template.replace(result) { match ->
            renderTemplate(match.groupValues[1])
        }
    }
    // Any template that never resolved (deep nesting) is dropped.
    result = result.replace(Regex("""\{\{.*?\}\}""", RegexOption.DOT_MATCHES_ALL), "")
    // Internal links: [[target|label]] -> label, [[target]] -> target.
    result = Regex("""\[\[([^\]|]+)\|([^\]]+)\]\]""").replace(result) { it.groupValues[2] }
    result = Regex("""\[\[([^\]]+)\]\]""").replace(result) { it.groupValues[1] }
    // External links: [https://… label] -> label, bare [https://…] -> gone.
    result = Regex("""\[https?://\S+\s+([^\]]+)\]""").replace(result) { it.groupValues[1] }
    result = result.replace(Regex("""\[https?://[^\]]*\]"""), "")
    // Remaining HTML tags and bold/italic markup.
    result = result
        .replace(Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE), " ")
        .replace(Regex("""<[^>]+>"""), "")
        .replace("'''", "")
        .replace("''", "")
    result = decodeHtmlEntities(result)
    // Tidy punctuation spacing left behind by removed markup.
    result = result
        .replace(Regex("""\s+"""), " ")
        .replace(" .", ".")
        .replace(" ,", ",")
        .replace("( ", "(")
        .replace(" )", ")")
        .trim()
    return result
}

/**
 * Renders one `{{name|param|…}}` template (without the braces) as text.
 * Covers the templates Bulbapedia trivia actually uses; unknown templates
 * fall back to their last parameter, which is usually the display text.
 */
private fun renderTemplate(body: String): String {
    val parts = body.split("|").map { it.trim() }
    val name = parts.firstOrNull()?.lowercase().orEmpty()
    var params = parts.drop(1).filter { !it.contains("=") } // drop named params
    // A trailing lone "s" is Bulbapedia's plural marker: {{game|Red and Blue|s}}
    if (params.size > 1 && params.last() == "s") params = params.dropLast(1)
    val first = params.firstOrNull().orEmpty()
    return when (name) {
        // {{p|Bulbasaur}}, {{m|Charm}}, {{a|Blaze}}, {{i|Potion}}, {{wp|Niue}}
        "p", "m", "a", "i", "wp", "pkmn", "cat" -> first
        // {{t|Grass|type}} -> "Grass type", {{type|Poison}} -> "Poison"
        "t", "type" -> params.joinToString(" ")
        // {{game|Red and Blue}}, {{g|Sun and Moon}} -> "Pokémon Red and Blue"
        "game", "g" ->
            if (first.contains("Pokémon")) first else "Pokémon $first"
        // {{game2|Red|Green|Blue}} -> "Pokémon Red, Green and Blue"
        "game2" -> "Pokémon " + when (params.size) {
            0 -> ""
            1 -> params[0]
            else -> params.dropLast(1).joinToString(", ") + " and " + params.last()
        }
        // {{gen|IV}} -> "Generation IV"
        "gen" -> "Generation $first"
        // {{egg|Grass}} / {{egg2|Monster}} -> "Grass Egg Group"
        "egg", "egg2" -> "$first Egg Group"
        // {{pmin|Brazil|Brazilian Portuguese}} -> display text is last
        else -> params.lastOrNull().orEmpty()
    }
}
