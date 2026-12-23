package com.truegallery.app.data

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class Access { None, Partial, Full }

class MediaRepository(private val context: Context, scope: CoroutineScope) {
    private val _photos = MutableStateFlow<List<Photo>?>(null)

    /** Newest first. Null until the first load finishes. */
    val photos: StateFlow<List<Photo>?> = _photos.asStateFlow()

    private val refreshes = Channel<Unit>(Channel.CONFLATED)

    init {
        context.contentResolver.registerContentObserver(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI, true,
            object : ContentObserver(Handler(Looper.getMainLooper())) {
                override fun onChange(selfChange: Boolean) = refresh()
            },
        )
        scope.launch {
            for (unused in refreshes) {
                if (access() != Access.None) {
                    try {
                        _photos.value = query()
                    } catch (e: RuntimeException) {
                        // Permission can be revoked mid-query; the next refresh recovers.
                        Log.w("MediaRepository", "Could not read photos", e)
                    }
                }
                delay(400) // a burst of new files should cause one reload, not hundreds
            }
        }
    }

    fun refresh() {
        refreshes.trySend(Unit)
    }

    fun access(): Access {
        fun has(p: String) =
            ContextCompat.checkSelfPermission(context, p) == PackageManager.PERMISSION_GRANTED
        return when {
            Build.VERSION.SDK_INT < 33 ->
                if (has(Manifest.permission.READ_EXTERNAL_STORAGE)) Access.Full else Access.None
            has(Manifest.permission.READ_MEDIA_IMAGES) -> Access.Full
            Build.VERSION.SDK_INT >= 34 &&
                has(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED) -> Access.Partial
            else -> Access.None
        }
    }

    suspend fun query(): List<Photo> = withContext(Dispatchers.IO) {
        val collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        val columns = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.DATE_TAKEN,
            MediaStore.Images.Media.DATE_MODIFIED,
            MediaStore.Images.Media.BUCKET_ID,
            MediaStore.Images.Media.BUCKET_DISPLAY_NAME,
            MediaStore.Images.Media.RELATIVE_PATH,
            MediaStore.Images.Media.WIDTH,
            MediaStore.Images.Media.HEIGHT,
            MediaStore.Images.Media.SIZE,
            MediaStore.Images.Media.MIME_TYPE,
        )
        val out = ArrayList<Photo>()
        context.contentResolver.query(collection, columns, null, null, null)?.use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0)
                val taken = c.getLong(2)
                val modified = c.getLong(3)
                val path = c.getString(6).orEmpty()
                out += Photo(
                    id = id,
                    uri = ContentUris.withAppendedId(collection, id),
                    name = c.getString(1).orEmpty(),
                    date = if (taken > 0) taken else modified * 1000,
                    modified = modified,
                    bucketId = c.getLong(4),
                    // Files at the storage root have no bucket name.
                    bucketName = c.getString(5) ?: path.trim('/').substringAfterLast('/').ifEmpty { "/" },
                    path = path,
                    width = c.getInt(7),
                    height = c.getInt(8),
                    size = c.getLong(9),
                    mime = c.getString(10) ?: "image/*",
                )
            }
        }
        out.sortWith(compareByDescending<Photo> { it.date }.thenByDescending { it.id })
        out
    }
}
