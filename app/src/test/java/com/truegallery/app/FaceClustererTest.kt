package com.truegallery.app

import com.truegallery.app.ml.FaceEngine
import com.truegallery.app.ml.Vec
import com.truegallery.app.people.FaceClusterer
import java.util.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FaceClustererTest {
    private val random = Random(7)
    private fun gaussian() = Vec.normalize(FloatArray(FaceClusterer.DIM) { random.nextGaussian().toFloat() })

    /** A picture of the same person: similar to [of], not identical. */
    private fun like(of: FloatArray, noise: Float = 0.8f): FloatArray {
        val n = gaussian()
        return Vec.normalize(FloatArray(of.size) { of[it] + noise * n[it] })
    }

    private fun FaceClusterer.addPhoto(photo: Long, faces: List<FloatArray>, newId: () -> Long): List<Long> =
        match(faces).mapIndexed { i, id -> (id ?: newId()).also { add(it, photo, faces[i]) } }

    @Test fun groupsPeopleCorrectly() {
        val people = List(8) { gaussian() }
        val c = FaceClusterer()
        var next = 1L
        val truth = ArrayList<Pair<Int, Long>>()
        for (photo in 0L until 200L) {
            val who = people.indices.shuffled(random).take(1 + random.nextInt(3))
            val ids = c.addPhoto(photo, who.map { like(people[it]) }) { next++ }
            truth += who.zip(ids)
        }
        val moved = c.consolidate().toMap()
        fun final(id: Long): Long = moved[id]?.let(::final) ?: id
        val groups = truth.groupBy({ final(it.second) }, { it.first })
        assertTrue("mixed groups", groups.values.all { it.distinct().size == 1 })
        assertEquals(8, groups.size)
    }

    @Test fun oneFacePerPersonInAPhoto() {
        val c = FaceClusterer()
        val a = gaussian()
        c.add(1, 1, a)
        val result = c.match(listOf(like(a, 0.3f), like(a, 0.1f)))
        assertEquals(1, result.count { it == 1L })
    }

    @Test fun namedPeopleAreNeverJoined() {
        val a = gaussian()
        val c = FaceClusterer()
        c.addGroup(1, true); c.addGroup(2, true)
        c.add(1, 1, a); c.add(2, 2, like(a, 0.1f))
        assertTrue(c.consolidate().isEmpty())
    }

    @Test fun joiningKeepsTheNamedPerson() {
        val a = gaussian()
        val c = FaceClusterer()
        c.addGroup(1, false); c.addGroup(2, true)
        c.add(1, 1, a); c.add(1, 3, like(a, 0.1f)); c.add(2, 2, like(a, 0.1f))
        assertEquals(listOf(1L to 2L), c.consolidate())
    }

    @Test fun correctionsAreRespected() {
        val a = gaussian()
        val c = FaceClusterer()
        c.add(1, 1, a); c.add(2, 2, like(a, 0.1f))
        c.reject(2, 1)
        assertTrue(c.consolidate().isEmpty())
    }

    @Test fun peopleSeenTogetherStayApart() {
        val a = gaussian()
        val c = FaceClusterer()
        c.add(1, 1, a); c.add(2, 1, like(a, 0.1f))
        assertTrue(c.consolidate().isEmpty())
    }

    @Test fun strangerIsNew() {
        val c = FaceClusterer()
        c.add(1, 1, gaussian())
        assertNull(c.match(listOf(gaussian()))[0])
    }

    @Test fun faceAlignmentUndoesRotationScaleAndMove() {
        val target = floatArrayOf(38f, 51f, 73f, 51f, 56f, 71f, 41f, 92f, 70f, 92f)
        val angle = 0.5
        val source = FloatArray(10)
        for (i in 0 until 5) {
            val x = target[2 * i] * 3.0; val y = target[2 * i + 1] * 3.0
            source[2 * i] = (x * Math.cos(angle) - y * Math.sin(angle) + 400).toFloat()
            source[2 * i + 1] = (x * Math.sin(angle) + y * Math.cos(angle) + 150).toFloat()
        }
        val m = FaceEngine.similarity(source, target)
        for (i in 0 until 5) {
            assertEquals(target[2 * i], m[0] * source[2 * i] + m[1] * source[2 * i + 1] + m[2], 0.05f)
            assertEquals(target[2 * i + 1], m[3] * source[2 * i] + m[4] * source[2 * i + 1] + m[5], 0.05f)
        }
    }

    @Test fun storedVectorsSurvive() {
        val v = gaussian()
        assertEquals(1f, Vec.dot(v, Vec.fromBytes(Vec.toBytes(v))), 1e-5f)
        assertEquals(1f, Vec.dot(v, Vec.dequantize(Vec.quantize(v))), 1e-3f)
        assertNotEquals(1f, Vec.dot(v, gaussian()), 0.5f)
    }
}
