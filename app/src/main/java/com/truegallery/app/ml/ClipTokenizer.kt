package com.truegallery.app.ml

/** The byte-pair tokenizer CLIP was trained with. [merges] is the content of merges.txt. */
class ClipTokenizer(merges: Sequence<String>) {
    private val byteChars = byteAlphabet()
    private val ids = HashMap<String, Int>(100_000)
    private val ranks = HashMap<Pair<String, String>, Int>(100_000)
    private val start: Int
    private val end: Int

    init {
        val order = (33..126).toList() + (161..172) + (174..255)
        val alphabet = (order + (0..255).filter { it !in order }).map { byteChars[it].toString() }
        alphabet.forEach { ids[it] = ids.size }
        alphabet.forEach { ids["$it</w>"] = ids.size }
        merges.drop(1).filter { it.isNotBlank() }.forEach { line ->
            val (a, b) = line.trim().split(' ')
            ranks[a to b] = ranks.size
            ids[a + b] = ids.size
        }
        start = ids.size
        end = start + 1
    }

    val vocabularySize get() = end + 1

    fun encode(text: String): LongArray {
        val out = ArrayList<Long>()
        out += start.toLong()
        for (match in WORDS.findAll(text.lowercase().trim())) {
            val word = match.value.toByteArray().map { byteChars[it.toInt() and 0xFF].toString() }
            for (piece in merge(word)) out += (ids[piece] ?: continue).toLong()
        }
        return (out.take(MAX_TOKENS - 1) + end.toLong()).toLongArray()
    }

    private fun merge(chars: List<String>): List<String> {
        var parts = chars.dropLast(1) + (chars.last() + "</w>")
        while (parts.size > 1) {
            val best = parts.zipWithNext().minBy { ranks[it] ?: Int.MAX_VALUE }
            if (best !in ranks) break
            val next = ArrayList<String>(parts.size)
            var i = 0
            while (i < parts.size) {
                if (i + 1 < parts.size && parts[i] == best.first && parts[i + 1] == best.second) {
                    next += best.first + best.second
                    i += 2
                } else {
                    next += parts[i++]
                }
            }
            parts = next
        }
        return parts
    }

    companion object {
        const val MAX_TOKENS = 77
        private val WORDS = Regex("""'s|'t|'re|'ve|'m|'ll|'d|\p{L}+|\p{N}|[^\s\p{L}\p{N}]+""")

        /** Gives every byte a printable character, as in the original GPT-2 tokenizer. */
        private fun byteAlphabet(): CharArray {
            var next = 256
            return CharArray(256) {
                if (it in 33..126 || it in 161..172 || it in 174..255) it.toChar() else (next++).toChar()
            }
        }
    }
}
