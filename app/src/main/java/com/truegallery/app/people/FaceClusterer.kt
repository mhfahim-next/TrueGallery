package com.truegallery.app.people

import com.truegallery.app.ml.Vec
import kotlin.math.sqrt

/**
 * Groups face vectors into people. Pure logic: ids are chosen by the caller and nothing is stored here.
 *
 * A face joins the closest group whose average face is similar enough. Faces arrive in arbitrary
 * order, so one person can start out as several groups; [consolidate] joins those afterwards.
 */
class FaceClusterer(
    private val joinAt: Float = 0.42f,
    private val mergeAt: Float = 0.50f,
) {
    private class Group(val id: Long, var named: Boolean) {
        val sum = FloatArray(DIM)
        var count = 0
        val photos = HashSet<Long>()
        /** People the user said these faces are not. */
        val rejected = HashSet<Long>()

        fun similarity(v: FloatArray): Float = Vec.dot(sum, v) / length()
        fun length() = sqrt(Vec.dot(sum, sum)).coerceAtLeast(1e-6f)
        fun add(photoId: Long, v: FloatArray) {
            for (i in sum.indices) sum[i] += v[i]
            count++
            photos += photoId
        }
    }

    private val groups = LinkedHashMap<Long, Group>()

    fun addGroup(id: Long, named: Boolean) {
        groups.getOrPut(id) { Group(id, named) }.named = named
    }

    fun setNamed(id: Long, named: Boolean) {
        groups[id]?.named = named
    }

    fun add(personId: Long, photoId: Long, v: FloatArray) {
        groups.getOrPut(personId) { Group(personId, false) }.add(photoId, v)
    }

    fun reject(groupId: Long, personId: Long) {
        if (groupId != personId) groups[groupId]?.rejected?.add(personId)
    }

    /**
     * Picks a person for each face of one photo, or null for someone new. Two faces in the same
     * photo never get the same person.
     */
    fun match(faces: List<FloatArray>): List<Long?> {
        val pairs = ArrayList<Triple<Int, Long, Float>>()
        faces.forEachIndexed { i, v ->
            for (g in groups.values) {
                if (g.count == 0) continue
                val s = g.similarity(v)
                if (s >= joinAt) pairs += Triple(i, g.id, s)
            }
        }
        val out = arrayOfNulls<Long>(faces.size)
        val used = HashSet<Long>()
        for ((face, person, _) in pairs.sortedByDescending { it.third }) {
            if (out[face] == null && used.add(person)) out[face] = person
        }
        return out.toList()
    }

    /** Joins groups that turned out to be the same person. Returns (from, into) in the order to apply. */
    fun consolidate(): List<Pair<Long, Long>> {
        val merged = ArrayList<Pair<Long, Long>>()
        while (true) {
            val list = groups.values.filter { it.count > 0 }
            val centers = list.map { g -> val l = g.length(); FloatArray(DIM) { g.sum[it] / l } }
            val pairs = ArrayList<Triple<Group, Group, Float>>()
            for (i in list.indices) for (j in i + 1 until list.size) {
                val s = Vec.dot(centers[i], centers[j])
                if (s >= mergeAt && canMerge(list[i], list[j])) pairs += Triple(list[i], list[j], s)
            }
            if (pairs.isEmpty()) return merged
            // Each group changes at most once per round, so every similarity used is still true.
            val touched = HashSet<Long>()
            for ((a, b, _) in pairs.sortedByDescending { it.third }) {
                if (a.id in touched || b.id in touched) continue
                touched += a.id
                touched += b.id
                val into = if (a.named || (!b.named && a.count >= b.count)) a else b
                val from = if (into === a) b else a
                merge(from.id, into.id)
                merged += from.id to into.id
            }
        }
    }

    fun merge(from: Long, into: Long) {
        val a = groups.remove(from) ?: return
        val b = groups.getOrPut(into) { Group(into, false) }
        for (i in b.sum.indices) b.sum[i] += a.sum[i]
        b.count += a.count
        b.photos += a.photos
        b.rejected += a.rejected
        b.rejected -= setOf(from, into)
        for (g in groups.values) if (g.rejected.remove(from) && g.id != into) g.rejected += into
    }

    private fun canMerge(a: Group, b: Group): Boolean {
        if (a.named && b.named) return false
        if (b.id in a.rejected || a.id in b.rejected) return false
        val (small, large) = if (a.photos.size < b.photos.size) a to b else b to a
        return small.photos.none { it in large.photos } // seen side by side: two different people
    }

    companion object {
        const val DIM = 128
    }
}
