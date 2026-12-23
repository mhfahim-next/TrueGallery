package com.truegallery.app.scan

import android.content.Context
import android.os.Process
import android.util.Log
import com.truegallery.app.Interaction
import com.truegallery.app.Settings
import com.truegallery.app.data.Access
import com.truegallery.app.data.GalleryDao
import com.truegallery.app.data.MediaRepository
import com.truegallery.app.data.Photo
import com.truegallery.app.data.ScanRow
import com.truegallery.app.data.ScanState
import com.truegallery.app.ml.ClipImage
import com.truegallery.app.ml.FaceEngine
import com.truegallery.app.ml.Images
import com.truegallery.app.ml.Vec
import com.truegallery.app.people.PeopleRepository
import java.io.IOException
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext

data class ScanProgress(val done: Int, val total: Int)

/** Looks at every new photo once: what is in it, and who is in it. */
class Scanner(
    private val context: Context,
    private val media: MediaRepository,
    private val dao: GalleryDao,
    private val people: PeopleRepository,
    private val settings: Settings,
) {
    private val running = Mutex()
    private val _progress = MutableStateFlow<ScanProgress?>(null)

    /** Null while nothing is being scanned. */
    val progress: StateFlow<ScanProgress?> = _progress.asStateFlow()

    /**
     * Low priority, so drawing the screen always goes first. The model's own worker threads are
     * started from this one and inherit that.
     */
    private val background = Executors.newSingleThreadExecutor { task ->
        Thread({
            Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND)
            task.run()
        }, "photo-scan")
    }.asCoroutineDispatcher()

    suspend fun run() = withContext(background) {
        if (!running.tryLock()) return@withContext
        try {
            markMissing()
            // Photos can arrive, or face grouping can be switched on, while a pass is running.
            val failed = HashSet<Long>()
            while (scanPending(failed)) coroutineContext.ensureActive()
        } finally {
            _progress.value = null
            withContext(kotlinx.coroutines.NonCancellable) { people.release() }
            running.unlock()
        }
    }

    private suspend fun scanPending(failed: MutableSet<Long>): Boolean {
        val known = dao.scanStates().associateBy { it.photoId }
        val pending = media.query().filter { it.id !in failed && needsWork(it, known[it.id]) }
        if (pending.isEmpty()) return false

        val withFaces = settings.faces.value
        var stamp = dao.lastIndexed()
        _progress.value = ScanProgress(0, pending.size)
        ClipImage(context).use { clip ->
            (if (withFaces) FaceEngine(context) else null).use { faces ->
                pending.forEachIndexed { i, photo ->
                    coroutineContext.ensureActive()
                    Interaction.awaitQuiet()
                    if (settings.faces.value != withFaces) return true // start over with the new setting
                    try {
                        scan(photo, known[photo.id], clip, faces, ++stamp)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        // Could not be stored; leave it for the next run instead of looping on it.
                        Log.w(TAG, "Skipped a photo", e)
                        failed += photo.id
                    }
                    _progress.value = ScanProgress(i + 1, pending.size)
                    if (faces != null && (i + 1) % 200 == 0) people.consolidate()
                }
            }
        }
        if (withFaces) people.consolidate()
        return true
    }

    private fun needsWork(photo: Photo, state: ScanState?) =
        state == null || state.modified != photo.modified || (settings.faces.value && !state.faceDone)

    private suspend fun scan(photo: Photo, state: ScanState?, clip: ClipImage, faces: FaceEngine?, stamp: Long) {
        val unchanged = state != null && state.modified == photo.modified
        val oldClip = if (unchanged) dao.clip(photo.id) else null
        val bitmap = try {
            Images.decode(context.contentResolver, photo.uri, MAX_SIDE)
        } catch (e: IOException) {
            Log.w(TAG, "Unreadable image", e)
            null // recorded as done below, so a broken file is not retried on every scan
        }
        val embedding = oldClip ?: bitmap?.let { Vec.quantize(clip.embed(it)) }
        if (faces != null) {
            people.savePhotoFaces(photo.id, replacing = state != null, bitmap?.let(faces::find).orEmpty())
        }
        dao.putScan(
            ScanRow(
                photoId = photo.id, modified = photo.modified, clip = embedding,
                indexedAt = stamp, faceDone = faces != null,
            ),
        )
        bitmap?.recycle()
    }

    /**
     * Keeps names and faces for a month after a photo disappears: it may be in the trash or on a
     * memory card that is out of the phone.
     */
    private suspend fun markMissing() {
        if (media.access() != Access.Full) return
        val present = media.query().mapTo(HashSet()) { it.id }
        val states = dao.scanStates()
        val now = System.currentTimeMillis()
        states.filter { it.missingSince == 0L && it.photoId !in present }
            .chunked(500) { rows -> rows.map { it.photoId } }.forEach { dao.setMissing(it, now) }
        states.filter { it.missingSince != 0L && it.photoId in present }
            .chunked(500) { rows -> rows.map { it.photoId } }.forEach { dao.setMissing(it, 0) }
        people.prune(now - TimeUnit.DAYS.toMillis(31))
    }

    private companion object {
        const val TAG = "Scanner"
        const val MAX_SIDE = 1280
    }
}
