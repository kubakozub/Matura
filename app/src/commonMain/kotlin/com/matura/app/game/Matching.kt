package com.matura.app.game

import com.matura.app.model.Entry

/**
 * Answer normalisation and prefix matching.
 *
 * The in-game keyboard drawn in the design document has only A-Z, space, backspace
 * and cursor keys — no Polish diacritics. A player therefore cannot literally type
 * "zręczny", so matching has to be diacritic-insensitive or the game is unplayable
 * with its own keyboard. Comparison is also case-insensitive and tolerant of
 * repeated whitespace.
 */
object Matching {

    private val FOLD: Map<Char, Char> = mapOf(
        'ą' to 'a', 'ć' to 'c', 'ę' to 'e', 'ł' to 'l', 'ń' to 'n',
        'ó' to 'o', 'ś' to 's', 'ź' to 'z', 'ż' to 'z',
        'á' to 'a', 'à' to 'a', 'â' to 'a', 'ä' to 'a', 'ã' to 'a', 'å' to 'a',
        'é' to 'e', 'è' to 'e', 'ê' to 'e', 'ë' to 'e',
        'í' to 'i', 'ì' to 'i', 'î' to 'i', 'ï' to 'i',
        'ò' to 'o', 'ô' to 'o', 'ö' to 'o', 'õ' to 'o', 'ø' to 'o',
        'ú' to 'u', 'ù' to 'u', 'û' to 'u', 'ü' to 'u',
        'ý' to 'y', 'ÿ' to 'y', 'ñ' to 'n', 'ç' to 'c', 'š' to 's', 'ž' to 'z',
        'đ' to 'd', 'ð' to 'd', 'þ' to 't', 'ı' to 'i',
    )

    /** Lowercase, strip diacritics, drop non-alphanumerics to single spaces, trim. */
    fun normalize(raw: String): String {
        val sb = StringBuilder(raw.length)
        var lastWasSpace = true
        for (ch in raw.lowercase()) {
            val folded = FOLD[ch] ?: ch
            when {
                folded.isLetterOrDigit() -> {
                    sb.append(folded); lastWasSpace = false
                }
                else -> if (!lastWasSpace) {
                    sb.append(' '); lastWasSpace = true
                }
            }
        }
        return sb.toString().trim()
    }

    private val GLOSY_W_NAWIASIE = Regex("\\([^)]*\\)")
    private val APOSTROFY = Regex("['\u2019\u02BC`]")

    /**
     * Splits a definition cell into every answer that should be accepted.
     *
     * "konsorcjum, syndykat (związek przedsiębiorstw)" accepts:
     *   - the whole cell,
     *   - "konsorcjum",
     *   - "syndykat (związek przedsiębiorstw)" and "syndykat" without the gloss.
     *
     * A parenthetical is treated as an optional gloss rather than part of the answer,
     * because a player typing on the restricted keyboard will not type brackets.
     */
    fun acceptedAnswers(definition: String): List<String> {
        val out = LinkedHashSet<String>()
        fun add(s: String) {
            val n = normalize(s)
            if (n.isNotEmpty()) out.add(n)
        }
        add(definition)
        add(APOSTROFY.replace(definition, ""))
        for (part in definition.split(',', ';', '/')) {
            add(part)
            add(APOSTROFY.replace(part, ""))
            val withoutGloss = GLOSY_W_NAWIASIE.replace(part, " ")
            add(withoutGloss)
            // Hasła wielowyrazowe z apostrofem ("can't stand", "dry cleaner's", "five o'clock"):
            // normalize zamienia apostrof na spację ("can t stand"), a klawiatura gry nie ma "'",
            // więc gracz wpisuje naturalnie "cant stand" / "dry cleaners".
            add(APOSTROFY.replace(withoutGloss, ""))
        }
        // Hasła z łącznikiem i wielowyrazowe: "open-minded" zalicza się także jako
        // "open minded" i "openminded" — normalizacja zamienia łącznik na spację,
        // a tu dokładamy wariant zupełnie bez odstępów.
        for (variant in out.toList()) {
            if (variant.contains(' ')) out.add(variant.replace(" ", ""))
        }
        return out.toList()
    }

    /**
     * Wszystkie akceptowane odpowiedzi dla PYTANIA o tresci [prompt]: suma
     * [acceptedAnswers] po stronie odpowiedzi KAZDEGO wiersza, ktorego strona
     * pytania normalizuje sie tak samo jak [prompt]. Przy haslach wieloznacznych
     * ("reka" -> arm/hand) zaden poprawny wariant nie zostanie wtedy uznany za
     * falsz ani uzyty jako dystraktor.
     */
    fun answersForPrompt(entries: List<Entry>, prompt: String, termToDef: Boolean): Set<String> {
        val key = normalize(prompt)
        if (key.isEmpty()) return emptySet()
        val out = LinkedHashSet<String>()
        for (e in entries) {
            val promptSide = if (termToDef) e.term else e.definition
            if (normalize(promptSide) == key) {
                out += acceptedAnswers(if (termToDef) e.definition else e.term)
            }
        }
        return out
    }

    /** True when [typed] is a prefix of any accepted answer. Empty input matches nothing. */
    fun isPrefixOfAny(typed: String, answers: List<String>): Boolean {
        val t = normalize(typed)
        if (t.isEmpty()) return false
        return answers.any { it.startsWith(t) }
    }

    /** True when [typed] equals one of the accepted answers. */
    fun isExactMatch(typed: String, answers: List<String>): Boolean {
        val t = normalize(typed)
        if (t.isEmpty()) return false
        return answers.any { it == t }
    }
}
