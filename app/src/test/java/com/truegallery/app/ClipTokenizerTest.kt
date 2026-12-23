package com.truegallery.app

import com.truegallery.app.ml.ClipTokenizer
import java.io.File
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class ClipTokenizerTest {
    private val tokenizer = File("src/main/assets/models/merges.txt").useLines { ClipTokenizer(it) }

    @Test fun vocabularyHasTheSizeTheModelExpects() = assertEquals(49408, tokenizer.vocabularySize)

    /** Ids published with the original CLIP. */
    @Test fun matchesTheOriginalTokenizer() {
        assertArrayEquals(longArrayOf(49406, 320, 1125, 539, 320, 2368, 49407), tokenizer.encode("a photo of a cat"))
        assertArrayEquals(longArrayOf(49406, 320, 1125, 539, 320, 1929, 49407), tokenizer.encode("  A photo of a DOG "))
    }

    @Test fun longOrOddTextStillEndsProperly() {
        val ids = tokenizer.encode("কুকুর 🐶 " + "word ".repeat(200))
        assertEquals(ClipTokenizer.MAX_TOKENS, ids.size)
        assertEquals(49407L, ids.last())
    }
}
