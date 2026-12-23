package com.truegallery.app.edit

import android.app.ActivityManager
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorSpace
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.provider.MediaStore
import androidx.exifinterface.media.ExifInterface
import com.truegallery.app.data.Photo
import java.io.IOException
import java.time.Instant
import java.time.ZoneId
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext

/** The picture being edited, small enough to redraw while a slider moves. */
class Preview(val original: Bitmap) {
    val width = original.width
    val height = original.height
    private val source = IntArray(width * height).also { original.getPixels(it, 0, width, 0, 0, width, height) }
    private val result = IntArray(source.size)
    val light = LightMap.of(source, width, height)
    // Drawn one at a time in turns, so the one on screen is never being written to.
    private val pages = arrayOfNulls<Bitmap>(3)
    private var next = 0

    suspend fun render(state: EditState): Bitmap = withContext(Dispatchers.Default) {
        if (state.look.isPlain) return@withContext original
        paintRows(LookPainter(state.look, light, width, height, state.cropOnPicture()), source, result, width, height)
        val page = pages[next] ?: Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { pages[next] = it }
        next = (next + 1) % pages.size
        page.setPixels(result, 0, width, 0, 0, width, height)
        page
    }

    /** What each filter would do, for the filter list. */
    suspend fun samples(): Map<Filter, Bitmap> = withContext(Dispatchers.Default) {
        val scale = 160f / minOf(width, height)
        val w = (width * scale).roundToInt()
        val h = (height * scale).roundToInt()
        val small = Bitmap.createScaledBitmap(original, w, h, true)
        val px = IntArray(w * h).also { small.getPixels(it, 0, w, 0, 0, w, h) }
        Filter.entries.associateWith { f ->
            val out = IntArray(px.size)
            paintRows(LookPainter(Look(filter = f), light, w, h), px, out, w, h)
            Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
        }
    }
}

private suspend fun paintRows(painter: LookPainter, src: IntArray, out: IntArray, w: Int, h: Int) = coroutineScope {
    val parts = Runtime.getRuntime().availableProcessors().coerceIn(1, 8)
    List(parts) { part ->
        async(Dispatchers.Default) {
            for (y in h * part / parts until h * (part + 1) / parts) {
                painter.row(y, src, max(0, y - 1) * w, y * w, minOf(h - 1, y + 1) * w, out, y * w)
            }
        }
    }.awaitAll()
}

/** The crop in terms of the unturned picture, so the vignette is centred on what is kept. */
private fun EditState.cropOnPicture(): Crop {
    val c = geometry.crop
    val inverse = Matrix().also { toFrame(1000, 1000).invert(it) }
    val p = floatArrayOf(c.left * 1000, c.top * 1000, c.right * 1000, c.bottom * 1000)
    inverse.mapPoints(p)
    fun lo(a: Float, b: Float) = minOf(a, b) / 1000
    fun hi(a: Float, b: Float) = maxOf(a, b) / 1000
    val out = Crop(lo(p[0], p[2]), lo(p[1], p[3]), hi(p[0], p[2]), hi(p[1], p[3]))
    return if (out.width < 0.01f || out.height < 0.01f) Crop() else out
}

/** Draws the finished picture. [canvas] must already map frame pixels to where they belong. */
fun EditState.draw(canvas: Canvas, picture: Bitmap, extra: Mark? = null) {
    canvas.save()
    canvas.concat(toFrame(picture.width, picture.height))
    canvas.drawBitmap(picture, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
    val unit = max(picture.width, picture.height) / Mark.UNITS
    canvas.scale(unit, unit)
    marks.forEach { it.draw(canvas) }
    extra?.draw(canvas)
    canvas.restore()
}

class PhotoEditor(private val context: Context) {
    suspend fun open(photo: Photo): Preview = withContext(Dispatchers.IO) { Preview(decode(photo, PREVIEW_PIXELS)) }

    /** Saves the result next to the original, which is never touched. Returns the new photo's id. */
    suspend fun saveCopy(photo: Photo, state: EditState, light: LightMap): Long = withContext(Dispatchers.Default) {
        val memory = ActivityManager.MemoryInfo()
        context.getSystemService(ActivityManager::class.java).getMemoryInfo(memory)
        val pixels = if (memory.totalMem < 5L shl 30) 12_000_000 else 24_000_000
        val result = try {
            renderFull(photo, state, light, pixels)
        } catch (_: OutOfMemoryError) {
            renderFull(photo, state, light, pixels / 4)
        }
        try {
            withContext(Dispatchers.IO) { store(photo, result) }
        } finally {
            result.recycle()
        }
    }

    private fun decode(photo: Photo, maxPixels: Int): Bitmap =
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, photo.uri)) { d, info, _ ->
            d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            d.isMutableRequired = true
            d.setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB))
            val scale = sqrt(maxPixels / (info.size.width.toFloat() * info.size.height))
            if (scale < 1f) {
                d.setTargetSize(
                    (info.size.width * scale).toInt().coerceAtLeast(1), (info.size.height * scale).toInt().coerceAtLeast(1),
                )
            }
        }.let { if (it.config == Bitmap.Config.ARGB_8888) it else it.copy(Bitmap.Config.ARGB_8888, true) }

    private suspend fun renderFull(photo: Photo, state: EditState, light: LightMap, pixels: Int): Bitmap {
        val picture = decode(photo, pixels)
        val w = picture.width
        val h = picture.height
        if (!state.look.isPlain) paintInPlace(picture, LookPainter(state.look, light, w, h, state.cropOnPicture()))
        if (state.geometry.isPlain && state.marks.isEmpty()) return picture

        val g = state.geometry
        val fw = g.frameWidth(w, h)
        val fh = g.frameHeight(w, h)
        val out = Bitmap.createBitmap(
            (g.crop.width * fw).roundToInt().coerceAtLeast(1), (g.crop.height * fh).roundToInt().coerceAtLeast(1),
            Bitmap.Config.ARGB_8888,
        )
        val canvas = Canvas(out)
        canvas.translate(-g.crop.left * fw, -g.crop.top * fh)
        state.draw(canvas, picture)
        picture.recycle()
        return out
    }

    /** Works in strips: a full-size photo as one array would not fit in the app's memory. */
    private suspend fun paintInPlace(picture: Bitmap, painter: LookPainter) = coroutineScope {
        val w = picture.width
        val h = picture.height
        val rows = 128
        val src = IntArray(w * (rows + 2)) // one extra row above and below, for sharpening
        val out = IntArray(w * rows)
        for (top in 0 until h step rows) {
            val count = minOf(rows, h - top)
            // The row above was already changed in the picture; its original is still at the end of src.
            if (top > 0) System.arraycopy(src, w * rows, src, 0, w)
            val read = minOf(count + 1, h - top)
            picture.getPixels(src, w, w, 0, top, w, read)
            val parts = Runtime.getRuntime().availableProcessors().coerceIn(1, 8)
            List(parts) { part ->
                async(Dispatchers.Default) {
                    for (i in count * part / parts until count * (part + 1) / parts) {
                        val y = top + i
                        val here = w * (i + 1)
                        painter.row(y, src, if (y == 0) here else here - w, here, if (y == h - 1) here else here + w, out, w * i)
                    }
                }
            }.awaitAll()
            picture.setPixels(out, 0, w, 0, top, w, count)
        }
    }

    private fun store(photo: Photo, result: Bitmap): Long {
        val resolver = context.contentResolver
        val png = photo.mime == "image/png"
        // Apps may only add pictures to these two folders.
        val folder = photo.path.takeIf { it.startsWith("DCIM/") || it.startsWith("Pictures/") } ?: "Pictures/True Gallery/"
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, photo.name.substringBeforeLast('.') + "_edited" + if (png) ".png" else ".jpg")
            put(MediaStore.Images.Media.MIME_TYPE, if (png) "image/png" else "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, folder)
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), values)
            ?: throw IOException("Could not create a new photo")
        try {
            val written = resolver.openOutputStream(uri)?.use {
                result.compress(if (png) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG, 95, it)
            }
            if (written != true) throw IOException("Could not write the photo")
            if (!png) copyDetails(photo, uri)
            resolver.update(uri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
        } catch (e: Throwable) {
            resolver.delete(uri, null, null)
            throw e
        }
        return ContentUris.parseId(uri)
    }

    /** Keeps the date and camera, so the copy sits next to the original in the gallery. */
    private fun copyDetails(photo: Photo, to: android.net.Uri) {
        try {
            val from = context.contentResolver.openInputStream(photo.uri)?.use { ExifInterface(it) } ?: return
            context.contentResolver.openFileDescriptor(to, "rw")?.use { fd ->
                val exif = ExifInterface(fd.fileDescriptor)
                for (tag in TAGS) from.getAttribute(tag)?.let { exif.setAttribute(tag, it) }
                if (exif.getAttribute(ExifInterface.TAG_OFFSET_TIME_ORIGINAL) == null) {
                    // Without a time zone Android ignores the date of a file that was written just now.
                    val zone = ZoneId.systemDefault().rules.getOffset(Instant.ofEpochMilli(photo.date))
                    exif.setAttribute(ExifInterface.TAG_OFFSET_TIME_ORIGINAL, zone.id.replace("Z", "+00:00"))
                }
                exif.saveAttributes()
            }
        } catch (e: IOException) {
            android.util.Log.w("PhotoEditor", "Saved without camera details", e)
        }
    }

    private companion object {
        const val PREVIEW_PIXELS = 1_300_000
        val TAGS = listOf(
            ExifInterface.TAG_DATETIME_ORIGINAL, ExifInterface.TAG_OFFSET_TIME_ORIGINAL, ExifInterface.TAG_SUBSEC_TIME_ORIGINAL,
            ExifInterface.TAG_DATETIME, ExifInterface.TAG_MAKE, ExifInterface.TAG_MODEL, ExifInterface.TAG_F_NUMBER,
            ExifInterface.TAG_EXPOSURE_TIME, ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY, ExifInterface.TAG_FOCAL_LENGTH,
        )
    }
}
