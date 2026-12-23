package com.truegallery.app.ml

import ai.onnxruntime.OnnxTensor
import android.content.Context
import android.graphics.Bitmap
import java.nio.LongBuffer
import kotlin.math.min
import kotlin.math.roundToInt

/** Turns a picture into a vector that can be compared with [ClipText] vectors. */
class ClipImage(context: Context) : AutoCloseable {
    private val model = Onnx(context, "clip_image.onnx")

    fun embed(photo: Bitmap): FloatArray {
        val scale = SIDE.toFloat() / min(photo.width, photo.height)
        val w = (photo.width * scale).roundToInt().coerceAtLeast(SIDE)
        val h = (photo.height * scale).roundToInt().coerceAtLeast(SIDE)
        val small = Images.shrink(photo, w, h)
        val pixels = IntArray(SIDE * SIDE)
        small.getPixels(pixels, 0, SIDE, (w - SIDE) / 2, (h - SIDE) / 2, SIDE, SIDE)
        val plane = SIDE * SIDE
        val input = Images.floats(3 * plane)
        for (i in 0 until plane) for (c in 0..2) {
            val value = (pixels[i] shr (16 - 8 * c) and 0xFF) / 255f
            input.put(c * plane + i, (value - MEAN[c]) / STD[c])
        }
        return OnnxTensor.createTensor(model.env, input, longArrayOf(1, 3, SIDE.toLong(), SIDE.toLong())).use { t ->
            model.run(mapOf("pixel_values" to t)) { Vec.normalize(it.floats("image_embeds")) }
        }
    }

    override fun close() = model.close()

    private companion object {
        const val SIDE = 224
        val MEAN = floatArrayOf(0.48145466f, 0.4578275f, 0.40821073f)
        val STD = floatArrayOf(0.26862954f, 0.26130258f, 0.27577711f)
    }
}

class ClipText(context: Context) : AutoCloseable {
    private val model = Onnx(context, "clip_text.onnx")
    private val tokenizer = context.assets.open("models/merges.txt").bufferedReader().useLines { ClipTokenizer(it) }

    /** The average of several phrasings is steadier than any single one. */
    fun embed(prompts: List<String>): FloatArray {
        val sum = FloatArray(DIM)
        for (p in prompts) embed(p).forEachIndexed { i, v -> sum[i] += v }
        return Vec.normalize(sum)
    }

    private fun embed(prompt: String): FloatArray {
        val ids = tokenizer.encode(prompt)
        val shape = longArrayOf(1, ids.size.toLong())
        return OnnxTensor.createTensor(model.env, LongBuffer.wrap(ids), shape).use { idTensor ->
            OnnxTensor.createTensor(model.env, LongBuffer.wrap(LongArray(ids.size) { 1 }), shape).use { mask ->
                model.run(mapOf("input_ids" to idTensor, "attention_mask" to mask)) {
                    Vec.normalize(it.floats("text_embeds"))
                }
            }
        }
    }

    override fun close() = model.close()

    companion object {
        const val DIM = 512
    }
}
