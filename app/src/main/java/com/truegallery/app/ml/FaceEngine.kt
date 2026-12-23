package com.truegallery.app.ml

import ai.onnxruntime.OnnxTensor
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** [box] is a fraction of the picture; [embedding] has length 1. */
class DetectedFace(val box: RectF, val score: Float, val embedding: FloatArray)

/** Finds faces (YuNet) and turns each one into a comparable vector (SFace). */
class FaceEngine(context: Context) : AutoCloseable {
    private val detector = Onnx(context, "yunet.onnx")
    private val embedder = Onnx(context, "sface.onnx")

    private class Candidate(val box: RectF, val points: FloatArray, val score: Float)

    fun find(photo: Bitmap): List<DetectedFace> = detect(photo)
        .filter { min(it.box.width(), it.box.height()) >= MIN_FACE_PX }
        .map { c ->
            val w = photo.width.toFloat()
            val h = photo.height.toFloat()
            DetectedFace(
                RectF(
                    (c.box.left / w).coerceIn(0f, 1f), (c.box.top / h).coerceIn(0f, 1f),
                    (c.box.right / w).coerceIn(0f, 1f), (c.box.bottom / h).coerceIn(0f, 1f),
                ),
                c.score,
                embed(photo, c.points),
            )
        }

    private fun detect(photo: Bitmap): List<Candidate> {
        val scale = min(1f, SIDE.toFloat() / max(photo.width, photo.height))
        val w = (photo.width * scale).roundToInt().coerceIn(1, SIDE)
        val h = (photo.height * scale).roundToInt().coerceIn(1, SIDE)
        val small = Images.shrink(photo, w, h)
        val pixels = IntArray(w * h)
        small.getPixels(pixels, 0, w, 0, 0, w, h)

        // The model wants 640x640 BGR, 0..255. The unused right and bottom edges stay black.
        val plane = SIDE * SIDE
        val input = Images.floats(3 * plane)
        for (y in 0 until h) for (x in 0 until w) {
            val p = pixels[y * w + x]
            val i = y * SIDE + x
            input.put(i, (p and 0xFF).toFloat())
            input.put(plane + i, (p shr 8 and 0xFF).toFloat())
            input.put(2 * plane + i, (p shr 16 and 0xFF).toFloat())
        }
        val found = ArrayList<Candidate>()
        OnnxTensor.createTensor(detector.env, input, longArrayOf(1, 3, SIDE.toLong(), SIDE.toLong())).use { tensor ->
            detector.run(mapOf("input" to tensor)) { out ->
                for (stride in intArrayOf(8, 16, 32)) {
                    val cls = out.floats("cls_$stride")
                    val obj = out.floats("obj_$stride")
                    val box = out.floats("bbox_$stride")
                    val kps = out.floats("kps_$stride")
                    val cols = SIDE / stride
                    for (i in cls.indices) {
                        val score = sqrt(cls[i].coerceIn(0f, 1f) * obj[i].coerceIn(0f, 1f))
                        if (score < MIN_SCORE) continue
                        val col = i % cols
                        val row = i / cols
                        val cx = (col + box[i * 4]) * stride
                        val cy = (row + box[i * 4 + 1]) * stride
                        val bw = exp(box[i * 4 + 2]) * stride
                        val bh = exp(box[i * 4 + 3]) * stride
                        val points = FloatArray(10) {
                            val origin = if (it % 2 == 0) col else row
                            (kps[i * 10 + it] + origin) * stride * photo.width / w
                        }
                        val sx = photo.width / w.toFloat()
                        val sy = photo.height / h.toFloat()
                        found += Candidate(
                            RectF((cx - bw / 2) * sx, (cy - bh / 2) * sy, (cx + bw / 2) * sx, (cy + bh / 2) * sy),
                            points, score,
                        )
                    }
                }
            }
        }
        // The same face fires in neighbouring cells; keep only the strongest.
        val kept = ArrayList<Candidate>()
        for (c in found.sortedByDescending { it.score }) {
            if (kept.none { overlap(it.box, c.box) > 0.3f }) kept += c
        }
        return kept
    }

    private fun embed(photo: Bitmap, points: FloatArray): FloatArray {
        val aligned = Bitmap.createBitmap(FACE, FACE, Bitmap.Config.ARGB_8888)
        val matrix = Matrix().apply { setValues(similarity(points, TEMPLATE)) }
        Canvas(aligned).drawBitmap(photo, matrix, Paint(Paint.FILTER_BITMAP_FLAG))
        val plane = FACE * FACE
        val pixels = IntArray(plane)
        aligned.getPixels(pixels, 0, FACE, 0, 0, FACE, FACE)
        val input = Images.floats(3 * plane) // RGB, 0..255; the model normalises internally
        for (i in 0 until plane) {
            input.put(i, (pixels[i] shr 16 and 0xFF).toFloat())
            input.put(plane + i, (pixels[i] shr 8 and 0xFF).toFloat())
            input.put(2 * plane + i, (pixels[i] and 0xFF).toFloat())
        }
        return OnnxTensor.createTensor(embedder.env, input, longArrayOf(1, 3, FACE.toLong(), FACE.toLong())).use { t ->
            embedder.run(mapOf("data" to t)) { Vec.normalize(it.floats("fc1")) }
        }
    }

    override fun close() {
        detector.close()
        embedder.close()
    }

    companion object {
        private const val SIDE = 640
        private const val FACE = 112
        private const val MIN_SCORE = 0.8f
        /** Smaller faces are too blurry to tell people apart and only create junk groups. */
        private const val MIN_FACE_PX = 40f

        /** Where the eyes, nose and mouth corners must land in the 112x112 crop. */
        private val TEMPLATE = floatArrayOf(
            38.2946f, 51.6963f, 73.5318f, 51.5014f, 56.0252f, 71.7366f, 41.5493f, 92.3655f, 70.7299f, 92.2041f,
        )

        private fun overlap(a: RectF, b: RectF): Float {
            val w = min(a.right, b.right) - max(a.left, b.left)
            val h = min(a.bottom, b.bottom) - max(a.top, b.top)
            if (w <= 0 || h <= 0) return 0f
            val both = w * h
            return both / (a.width() * a.height() + b.width() * b.height() - both)
        }

        /** Least-squares rotate + scale + move from [src] to [dst] (x,y pairs), as a 3x3 matrix. */
        fun similarity(src: FloatArray, dst: FloatArray): FloatArray {
            val n = src.size / 2
            var sx = 0f; var sy = 0f; var dx = 0f; var dy = 0f
            for (i in 0 until n) {
                sx += src[2 * i]; sy += src[2 * i + 1]; dx += dst[2 * i]; dy += dst[2 * i + 1]
            }
            sx /= n; sy /= n; dx /= n; dy /= n
            var a = 0f; var b = 0f; var norm = 0f
            for (i in 0 until n) {
                val px = src[2 * i] - sx; val py = src[2 * i + 1] - sy
                val qx = dst[2 * i] - dx; val qy = dst[2 * i + 1] - dy
                a += px * qx + py * qy
                b += px * qy - py * qx
                norm += px * px + py * py
            }
            norm = norm.coerceAtLeast(1e-6f)
            a /= norm; b /= norm
            return floatArrayOf(a, -b, dx - a * sx + b * sy, b, a, dy - b * sx - a * sy, 0f, 0f, 1f)
        }
    }
}
