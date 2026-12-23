package com.truegallery.app.search

import java.text.Normalizer

sealed interface Query {
    data class Known(val concept: Concept) : Query
    /** [english] is ready for the model; [unknown] are words that had to be left out. */
    data class Free(val english: String, val unknown: List<String>) : Query
    data class NotUnderstood(val words: List<String>) : Query
    data object Empty : Query
}

/** Understands English, Bangla, and common Bangla words typed with Latin letters. */
object QueryParser {
    private val concepts: Map<String, Concept> = buildMap {
        for (c in Concepts.all) for (w in c.words) putIfAbsent(normalize(w), c)
    }
    private val words = Concepts.dictionary.entries.associate { normalize(it.key) to it.value }

    private val ignored = """
        ছবি ছবিগুলো ফটো পিকচার আমার আমাদের সব সকল দেখাও দেখান খুঁজো খোঁজো একটা একটি এর ও এবং আর কোনো যেখানে আছে
        photo photos picture pictures pic pics image images show me my all of the a an find chobi
    """.trim().split(Regex("\\s+")).map(::normalize).toSet()

    private val endings = listOf(
        "গুলোর", "গুলোতে", "গুলো", "গুলা", "গুলি", "দের", "টার", "টির", "টা", "টি", "য়ের", "ের", "য়", "তে", "কে", "রা", "র", "ে",
    ).map(::normalize)

    fun normalize(text: String): String = Normalizer.normalize(text, Normalizer.Form.NFC).lowercase()
        .replace(Regex("[^\\p{L}\\p{M}\\p{N}]+"), " ").trim()

    fun parse(raw: String): Query {
        val text = normalize(raw)
        if (text.isEmpty()) return Query.Empty
        lookup(text)?.let { (concept, _) -> if (concept != null) return Query.Known(concept) }

        val tokens = text.split(' ')
        val english = ArrayList<String>()
        val hits = ArrayList<Concept?>()
        val unknown = ArrayList<String>()
        var i = 0
        while (i < tokens.size) {
            // Prefer the longest phrase: "সমুদ্র সৈকত" is one thing, not two.
            val length = (minOf(3, tokens.size - i) downTo 1).firstOrNull { n ->
                lookup(tokens.subList(i, i + n).joinToString(" ")) != null
            }
            val phrase = tokens.subList(i, i + (length ?: 1)).joinToString(" ")
            i += length ?: 1
            if (phrase in ignored) continue
            val hit = lookup(phrase)
            when {
                // Keep the exact English word: "puppy" says more than the concept "dogs".
                phrase.all { it.code < 128 } && (hit == null || hit.first?.isEnglish(phrase) == true) -> {
                    english += phrase
                    hits += hit?.first
                }
                hit != null -> {
                    english += hit.second
                    hits += hit.first
                }
                else -> unknown += phrase
            }
        }
        return when {
            english.isEmpty() && unknown.isEmpty() -> Query.Empty
            english.isEmpty() -> Query.NotUnderstood(unknown)
            english.size == 1 && unknown.isEmpty() && hits[0] != null -> Query.Known(hits[0]!!)
            else -> Query.Free(english.joinToString(" "), unknown)
        }
    }

    /** The concept and/or English text for a phrase, trying it without Bangla endings too. */
    private fun lookup(phrase: String): Pair<Concept?, String>? {
        val forms = sequence {
            yield(phrase)
            for (e in endings) if (phrase.length > e.length + 1 && phrase.endsWith(e)) yield(phrase.removeSuffix(e))
        }
        for (form in forms) {
            words[form]?.let { return concepts[form] to it }
            concepts[form]?.let { return it to it.englishWord(form) }
        }
        return null
    }

    private fun Concept.isEnglish(phrase: String) = phrase == id || phrase in englishWords(this)

    /** Turns "গরু" into "cow": the first English word listed for the concept, or its id. */
    private fun Concept.englishWord(form: String): String =
        if (isEnglish(form)) form else words.firstOrNull { it in englishWords(this) } ?: id

    /** The Latin words before the first Bangla word are English; the ones after it are transliterations. */
    private fun englishWords(c: Concept): List<String> =
        c.words.takeWhile { w -> w.all { it.code < 128 } }
}
