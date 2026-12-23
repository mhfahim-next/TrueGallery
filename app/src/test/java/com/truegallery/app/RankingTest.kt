package com.truegallery.app

import com.truegallery.app.search.Ranking
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RankingTest {
    private fun score(similarity: Float, vararg others: Float) =
        Ranking.score(similarity, others) { Ranking.UNRELATED }

    @Test fun bestDescriptionMatches() = assertNotNull(score(0.28f, 0.20f, 0.18f))
    @Test fun nearTieMatches() = assertNotNull(score(0.27f, 0.28f))
    @Test fun clearlyBetterDescriptionWins() = assertNull(score(0.24f, 0.29f))
    @Test fun weakResemblanceIsNotAMatch() = assertNull(score(0.15f, 0.10f))
    @Test fun clearerPhotosComeFirst() = assertTrue(score(0.30f, 0.20f)!! > score(0.25f, 0.24f)!!)
}
