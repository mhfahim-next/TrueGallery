package com.truegallery.app.search

import android.content.Context
import com.truegallery.app.data.GalleryDao
import com.truegallery.app.ml.ClipText
import com.truegallery.app.ml.Vec
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Finds photos by what is in them, entirely in memory on this phone. */
class SearchEngine(private val context: Context, private val dao: GalleryDao) {
    /** How similar the photo is to every known concept, then to [Concepts.nothingSpecial]. */
    private class Entry(val vector: FloatArray, val concepts: FloatArray)

    private val lock = Mutex()
    private val index = ConcurrentHashMap<Long, Entry>()
    private var loadedUpTo = 0L
    private var text: ClipText? = null
    private var conceptVectors: List<FloatArray>? = null

    /** Photo ids, best match first. */
    suspend fun find(query: Query): List<Long> = withContext(Dispatchers.Default) {
        when (query) {
            is Query.Known -> {
                refresh()
                rank(query.concept)
            }
            is Query.Free -> {
                refresh()
                val q = query.english
                val vector = lock.withLock { model().embed(listOf("a photo of $q", "a photo of a $q", q)) }
                rank { e -> Ranking.score(Vec.dot(e.vector, vector), e.concepts) { Ranking.UNRELATED } }
            }
            else -> emptyList()
        }
    }

    /** Every category with at least one photo, best match first. */
    suspend fun categories(): Map<Concept, List<Long>> = withContext(Dispatchers.Default) {
        refresh()
        Concepts.all.filter { it.category }.associateWith(::rank).filterValues { it.isNotEmpty() }
    }

    private fun rank(concept: Concept): List<Long> {
        val self = Concepts.all.indexOf(concept)
        return rank { e ->
            Ranking.score(e.concepts[self], e.concepts) { i ->
                when {
                    i == self -> Float.POSITIVE_INFINITY
                    Concepts.all.getOrNull(i)?.family == concept.family -> Ranking.RELATED
                    else -> Ranking.UNRELATED
                }
            }
        }
    }

    private inline fun rank(score: (Entry) -> Float?): List<Long> =
        index.entries.mapNotNull { (id, e) -> score(e)?.let { id to it } }
            .sortedByDescending { it.second }.map { it.first }

    /** Loads photos scanned since the last call. */
    private suspend fun refresh() = lock.withLock {
        val rows = dao.clipsAfter(loadedUpTo)
        if (rows.isEmpty()) return@withLock
        val concepts = concepts()
        coroutineScope {
            rows.chunked(1000).map { chunk ->
                async {
                    for (row in chunk) {
                        val v = Vec.dequantize(row.clip)
                        index[row.photoId] = Entry(v, FloatArray(concepts.size) { Vec.dot(v, concepts[it]) })
                    }
                }
            }.awaitAll()
        }
        loadedUpTo = rows.maxOf { it.indexedAt }
    }

    private fun model() = text ?: ClipText(context).also { text = it }

    /** The vectors for [Concepts] never change for a given list, so they are worked out only once. */
    private fun concepts(): List<FloatArray> = conceptVectors ?: run {
        val prompts = Concepts.all.map { it.prompts } + Concepts.nothingSpecial.map { listOf(it) }
        val file = File(context.filesDir, "concepts-${prompts.hashCode()}.bin")
        val size = ClipText.DIM * 4
        val cached = file.takeIf { it.length() == size.toLong() * prompts.size }?.readBytes()
        val vectors = if (cached != null) {
            prompts.indices.map { Vec.fromBytes(cached.copyOfRange(it * size, (it + 1) * size)) }
        } else {
            prompts.map { model().embed(it) }.also { list ->
                context.filesDir.listFiles { f -> f.name.startsWith("concepts-") }?.forEach { it.delete() }
                val temp = File(context.filesDir, "concepts.tmp")
                temp.outputStream().use { out -> list.forEach { out.write(Vec.toBytes(it)) } }
                temp.renameTo(file)
            }
        }
        conceptVectors = vectors
        vectors
    }

    /** Gives back the text model's memory; it is loaded again when needed. */
    suspend fun release() = lock.withLock {
        text?.close()
        text = null
    }
}
