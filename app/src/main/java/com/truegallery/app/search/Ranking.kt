package com.truegallery.app.search

/**
 * Decides which photos really show something. A raw similarity means little on its own, so a photo
 * counts as a match only when the query describes it about as well as the best of all the other
 * things the app knows.
 */
object Ranking {
    /** Below this, nothing in the picture resembles the query. */
    const val FLOOR = 0.20f
    /** How far a match may trail behind an unrelated description, and behind a related one. */
    const val UNRELATED = 0.016f
    const val RELATED = 0.03f

    /**
     * Null when it is not a match; otherwise higher is better. [others] is how well every known
     * description fits the photo, and [allowance] how far the query may trail each of them.
     */
    inline fun score(similarity: Float, others: FloatArray, allowance: (Int) -> Float): Float? {
        if (similarity < FLOOR) return null
        var best = 0f
        for (i in others.indices) {
            val lag = others[i] - similarity
            if (lag > allowance(i)) return null
            if (others[i] > best && allowance(i) != Float.POSITIVE_INFINITY) best = others[i]
        }
        return 2 * similarity - best
    }
}
