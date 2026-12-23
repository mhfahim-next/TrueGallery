package com.truegallery.app.ui

import android.graphics.Bitmap
import android.graphics.Rect
import android.net.Uri
import android.util.Size
import coil3.ImageLoader
import coil3.asImage
import coil3.decode.DataSource
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.ImageFetchResult
import coil3.key.Keyer
import coil3.request.Options
import com.truegallery.app.data.FaceBox
import com.truegallery.app.data.Photo
import com.truegallery.app.ml.Images
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Copies the pixels to the GPU now, on this background thread, instead of in the middle of a scroll. */
private fun Bitmap.onGpu(): Bitmap = copy(Bitmap.Config.HARDWARE, false) ?: this

/** Small picture for grids. Android keeps these ready-made, so they load far faster than the photo. */
data class Thumb(val uri: Uri, val modified: Long) {
    val cacheKey get() = "thumb:$uri:$modified"
}

val Photo.thumb get() = Thumb(uri, modified)

class ThumbFetcher(private val data: Thumb, private val options: Options) : Fetcher {
    override suspend fun fetch(): FetchResult = withContext(Dispatchers.IO) {
        val bitmap = options.context.contentResolver.loadThumbnail(data.uri, Size(512, 512), null)
        ImageFetchResult(bitmap.onGpu().asImage(), isSampled = true, dataSource = DataSource.DISK)
    }

    class Factory : Fetcher.Factory<Thumb> {
        override fun create(data: Thumb, options: Options, imageLoader: ImageLoader) = ThumbFetcher(data, options)
    }

    class Key : Keyer<Thumb> {
        override fun key(data: Thumb, options: Options) = data.cacheKey
    }
}

/** A square crop around one face. */
data class FaceThumb(val photo: Thumb, val face: FaceBox)

class FaceThumbFetcher(private val data: FaceThumb, private val options: Options) : Fetcher {
    override suspend fun fetch(): FetchResult = withContext(Dispatchers.IO) {
        val photo = Images.decode(options.context.contentResolver, data.photo.uri, 1280)
        val f = data.face
        val w = photo.width
        val h = photo.height
        val side = (max((f.right - f.left) * w, (f.bottom - f.top) * h) * 1.5f).roundToInt()
            .coerceIn(1, minOf(w, h))
        val x = ((f.left + f.right) / 2 * w - side / 2f).roundToInt().coerceIn(0, w - side)
        val y = ((f.top + f.bottom) / 2 * h - side / 2f).roundToInt().coerceIn(0, h - side)
        val crop = Rect(x, y, x + side, y + side)
        val out = Bitmap.createBitmap(photo, crop.left, crop.top, crop.width(), crop.height())
        ImageFetchResult(out.onGpu().asImage(), isSampled = true, dataSource = DataSource.DISK)
    }

    class Factory : Fetcher.Factory<FaceThumb> {
        override fun create(data: FaceThumb, options: Options, imageLoader: ImageLoader) =
            FaceThumbFetcher(data, options)
    }

    class Key : Keyer<FaceThumb> {
        override fun key(data: FaceThumb, options: Options) =
            "face:${data.face.id}:${data.photo.uri}:${data.photo.modified}"
    }
}
