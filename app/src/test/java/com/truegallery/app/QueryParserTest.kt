package com.truegallery.app

import com.truegallery.app.search.Concepts
import com.truegallery.app.search.Query
import com.truegallery.app.search.QueryParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class QueryParserTest {
    private fun known(text: String) = (QueryParser.parse(text) as? Query.Known)?.concept?.id
    private fun free(text: String) = (QueryParser.parse(text) as? Query.Free)?.english

    @Test fun banglaWords() {
        assertEquals("dogs", known("কুকুর"))
        assertEquals("cats", known("বিড়াল"))
        assertEquals("documents", known("ডকুমেন্ট"))
        assertEquals("sea", known("সমুদ্র সৈকত"))
    }

    @Test fun banglaEndingsAndFillerWords() {
        assertEquals("dogs", known("কুকুরের ছবি"))
        assertEquals("cats", known("আমার বিড়ালগুলো দেখাও"))
        assertEquals("cars", known("গাড়ির"))
    }

    /** ড় can be typed as one character or as two; both look the same. */
    @Test fun bothSpellingsOfTheSameLetter() {
        assertEquals("cats", known("বি\u09DCাল"))
        assertEquals("cats", known("বি\u09A1\u09BCাল"))
    }

    @Test fun englishAndLatinBangla() {
        assertEquals("dogs", known("Dog"))
        assertEquals("dogs", known("show me photos of dogs"))
        assertEquals("cats", known("biral"))
        assertEquals("cows", known("goru"))
    }

    @Test fun specificThingsStaySpecific() {
        assertEquals("tiger", free("বাঘ"))
        assertEquals("rose", free("গোলাপ"))
        assertEquals("tiger", free("tiger"))
    }

    @Test fun combinations() {
        assertEquals("red car", free("লাল গাড়ি"))
        assertEquals("black dog", free("কালো কুকুর"))
        assertEquals("red car", free("red car"))
        assertEquals("white cow", free("sada goru"))
    }

    @Test fun unknownWordsAreReported() {
        assertEquals(Query.NotUnderstood(listOf("হুমড়াতুম")), QueryParser.parse("হুমড়াতুম"))
        assertEquals(Query.Free("dog", listOf("হুমড়াতুম")), QueryParser.parse("কুকুর হুমড়াতুম"))
        assertEquals(Query.Empty, QueryParser.parse("  "))
        assertEquals(Query.Empty, QueryParser.parse("আমার ছবি"))
    }

    /** Tapping a category searches for its label, in either language. */
    @Test fun everyLabelFindsItsOwnConcept() {
        for (c in Concepts.all) {
            assertEquals(c.id, known(c.bn))
            assertEquals(c.id, known(c.en))
        }
    }

    @Test fun noWordBelongsToTwoConcepts() {
        val owners = Concepts.all.flatMap { c -> c.words.map { QueryParser.normalize(it) to c.id } }
            .groupBy({ it.first }, { it.second }).filterValues { it.distinct().size > 1 }
        assertTrue(owners.toString(), owners.isEmpty())
        val both = Concepts.dictionary.keys.map(QueryParser::normalize)
            .filter { w -> Concepts.all.any { c -> c.words.any { QueryParser.normalize(it) == w } } }
        assertTrue(both.toString(), both.isEmpty())
    }
}
