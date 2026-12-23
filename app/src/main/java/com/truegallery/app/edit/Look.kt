package com.truegallery.app.edit

import com.truegallery.app.R
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** One slider. Values run from -1 (or 0 when [oneSided]) to 1, and 0 changes nothing. */
enum class Adjust(val label: Int, val oneSided: Boolean = false) {
    Brightness(R.string.adjust_brightness),
    Contrast(R.string.adjust_contrast),
    Hdr(R.string.adjust_hdr, oneSided = true),
    Tone(R.string.adjust_tone),
    Highlights(R.string.adjust_highlights),
    Shadows(R.string.adjust_shadows),
    Saturation(R.string.adjust_saturation),
    Warmth(R.string.adjust_warmth),
    Tint(R.string.adjust_tint),
    Sharpness(R.string.adjust_sharpness, oneSided = true),
    Vignette(R.string.adjust_vignette, oneSided = true),
}

/** A ready-made look: a 3x4 colour matrix (last column is an offset, 1 = full brightness). */
enum class Filter(val label: Int, val matrix: FloatArray) {
    None(R.string.filter_none, IDENTITY),
    Vivid(R.string.filter_vivid, contrast(1.08f) * saturation(1.35f)),
    Warm(R.string.filter_warm, gains(1.10f, 1.02f, 0.86f) * saturation(1.08f)),
    Cool(R.string.filter_cool, gains(0.90f, 1.0f, 1.12f) * saturation(1.02f)),
    Golden(R.string.filter_golden, offset(0.03f, 0.01f, -0.03f) * gains(1.12f, 1.0f, 0.78f) * contrast(1.05f)),
    Fade(R.string.filter_fade, offset(0.10f, 0.10f, 0.11f) * gains(0.84f, 0.84f, 0.84f) * saturation(0.80f)),
    Film(R.string.filter_film, offset(0.05f, 0.03f, 0.06f) * gains(0.97f, 0.93f, 0.86f) * contrast(1.06f) * saturation(0.88f)),
    Teal(R.string.filter_teal, offset(-0.02f, 0.02f, 0.05f) * gains(1.08f, 0.98f, 0.94f) * contrast(1.05f)),
    Mono(R.string.filter_mono, saturation(0f)),
    Noir(R.string.filter_noir, contrast(1.35f) * saturation(0f)),
    Sepia(R.string.filter_sepia, offset(0.03f, 0.0f, -0.02f) * gains(1.08f, 0.94f, 0.74f) * saturation(0f)),
}

private val IDENTITY = floatArrayOf(1f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 1f, 0f)
private const val R_WEIGHT = 0.299f
private const val G_WEIGHT = 0.587f
private const val B_WEIGHT = 0.114f

private fun gains(r: Float, g: Float, b: Float) = floatArrayOf(r, 0f, 0f, 0f, 0f, g, 0f, 0f, 0f, 0f, b, 0f)
private fun offset(r: Float, g: Float, b: Float) = floatArrayOf(1f, 0f, 0f, r, 0f, 1f, 0f, g, 0f, 0f, 1f, b)
private fun contrast(k: Float) = ((1 - k) / 2).let { floatArrayOf(k, 0f, 0f, it, 0f, k, 0f, it, 0f, 0f, k, it) }
private fun saturation(s: Float): FloatArray {
    val r = (1 - s) * R_WEIGHT; val g = (1 - s) * G_WEIGHT; val b = (1 - s) * B_WEIGHT
    return floatArrayOf(r + s, g, b, 0f, r, g + s, b, 0f, r, g, b + s, 0f)
}

/** Applies the right-hand matrix first. */
private operator fun FloatArray.times(o: FloatArray) = FloatArray(12) { i ->
    val row = i / 4; val col = i % 4
    var v = if (col == 3) this[row * 4 + 3] else 0f
    for (k in 0..2) v += this[row * 4 + k] * o[k * 4 + col]
    v
}

data class Look(
    val values: Map<Adjust, Float> = emptyMap(),
    val filter: Filter = Filter.None,
    val strength: Float = 1f,
) {
    operator fun get(a: Adjust) = values[a] ?: 0f
    fun with(a: Adjust, v: Float) = copy(values = if (v == 0f) values - a else values + (a to v))
    val isPlain get() = values.isEmpty() && (filter == Filter.None || strength == 0f)
}

/**
 * How bright each area of a picture is, ignoring detail. Shadows, highlights and HDR act on areas,
 * which keeps the texture inside them. It is tiny, so the preview and the full-size file use the
 * very same one and come out alike.
 */
class LightMap private constructor(val width: Int, val height: Int, val data: FloatArray) {
    companion object {
        private const val SIDE = 128

        fun of(pixels: IntArray, w: Int, h: Int): LightMap {
            val scale = min(1f, SIDE / max(w, h).toFloat())
            val mw = max(1, (w * scale).toInt())
            val mh = max(1, (h * scale).toInt())
            val sum = FloatArray(mw * mh)
            val count = IntArray(mw * mh)
            val step = max(1, max(w, h) / 512)
            for (y in 0 until h step step) for (x in 0 until w step step) {
                val i = (y * mh / h) * mw + x * mw / w
                sum[i] += luma(pixels[y * w + x])
                count[i]++
            }
            for (i in sum.indices) sum[i] /= max(1, count[i])
            var data = sum
            repeat(3) { data = blur(data, mw, mh, 4) }
            return LightMap(mw, mh, data)
        }

        private fun blur(src: FloatArray, w: Int, h: Int, radius: Int): FloatArray {
            val across = FloatArray(src.size)
            for (y in 0 until h) for (x in 0 until w) {
                var s = 0f
                for (k in -radius..radius) s += src[y * w + (x + k).coerceIn(0, w - 1)]
                across[y * w + x] = s / (2 * radius + 1)
            }
            val out = FloatArray(src.size)
            for (y in 0 until h) for (x in 0 until w) {
                var s = 0f
                for (k in -radius..radius) s += across[(y + k).coerceIn(0, h - 1) * w + x]
                out[y * w + x] = s / (2 * radius + 1)
            }
            return out
        }

        fun luma(p: Int) =
            ((p shr 16 and 0xFF) * R_WEIGHT + (p shr 8 and 0xFF) * G_WEIGHT + (p and 0xFF) * B_WEIGHT) / 255f
    }
}

/** Applies a [Look] row by row to a picture of [width] x [height]. Safe to use from many threads. */
class LookPainter(look: Look, private val light: LightMap, private val width: Int, private val height: Int, crop: Crop = Crop()) {
    private val areaGain = FloatArray(256)
    private val curve = FloatArray(1025)
    private val detail = 0.5f * look[Adjust.Hdr]
    private val sharpen = 1.2f * look[Adjust.Sharpness]
    private val saturation = look[Adjust.Saturation].let { if (it > 0) 1 + it else 1 + it }
    private val red = 1 + 0.18f * look[Adjust.Warmth] + 0.06f * look[Adjust.Tint]
    private val green = 1 - 0.12f * look[Adjust.Tint]
    private val blue = 1 - 0.18f * look[Adjust.Warmth] + 0.06f * look[Adjust.Tint]
    private val vignette = 0.85f * look[Adjust.Vignette]
    private val m = FloatArray(12) { IDENTITY[it] + (look.filter.matrix[it] - IDENTITY[it]) * look.strength }

    private val centerX = (crop.left + crop.right) / 2 * width
    private val centerY = (crop.top + crop.bottom) / 2 * height
    private val radiusX = (crop.right - crop.left) / 2 * width
    private val radiusY = (crop.bottom - crop.top) / 2 * height

    // Where each column falls in the light map.
    private val mapX = IntArray(width)
    private val mapFraction = FloatArray(width)

    init {
        val hdr = look[Adjust.Hdr]
        val shadows = look[Adjust.Shadows] + 0.55f * hdr
        val highlights = look[Adjust.Highlights] - 0.45f * hdr
        for (i in areaGain.indices) {
            val x = i / 255f
            val dark = (1 - x).pow(2.5f) * sqrt(x) * 0.75f
            val bright = x * x * 0.32f
            areaGain[i] = if (i == 0) 1f + shadows.coerceAtLeast(0f)
            else ((x + shadows * dark + highlights * bright) / x).coerceIn(0.2f, 3.5f)
        }
        val b = look[Adjust.Brightness]
        val gain = 2f.pow(1.4f * b)
        val c = look[Adjust.Contrast]
        val gamma = 2f.pow(-0.8f * look[Adjust.Tone])
        for (i in curve.indices) {
            var x = i / 1024f
            // Brighter bends towards white without clipping it; darker dims everything.
            x = if (b >= 0) gain * x / (1 + (gain - 1) * x) else x * (1 + 0.65f * b)
            // Tone moves the middle greys and leaves black and white alone.
            x = x.coerceIn(0f, 1f).pow(gamma)
            x = if (c >= 0) x - c * 0.16f * sin(2 * PI.toFloat() * x) * (0.4f + 0.6f * c)
            else 0.5f + (x - 0.5f) * (1 + 0.6f * c)
            curve[i] = x.coerceIn(0f, 1f)
        }
        for (x in 0 until width) {
            val p = ((x + 0.5f) * light.width / width - 0.5f).coerceIn(0f, light.width - 1f)
            mapX[x] = p.toInt().coerceAtMost(max(0, light.width - 2))
            mapFraction[x] = p - mapX[x]
        }
    }

    /**
     * Renders picture row [y]. [here] is where that row starts in [src]; [above] and [below] are
     * its neighbours, or the row itself at the edges.
     */
    fun row(y: Int, src: IntArray, above: Int, here: Int, below: Int, out: IntArray, outAt: Int) {
        val my = ((y + 0.5f) * light.height / height - 0.5f).coerceIn(0f, light.height - 1f)
        val y0 = my.toInt().coerceAtMost(max(0, light.height - 2))
        val fy = my - y0
        val rowA = y0 * light.width
        val rowB = min(y0 + 1, light.height - 1) * light.width
        val dy = (y + 0.5f - centerY) / radiusY
        val nextX = if (light.width > 1) 1 else 0
        val map = light.data

        for (x in 0 until width) {
            val p = src[here + x]
            var r = (p shr 16 and 0xFF) / 255f
            var g = (p shr 8 and 0xFF) / 255f
            var b = (p and 0xFF) / 255f
            val lum = r * R_WEIGHT + g * G_WEIGHT + b * B_WEIGHT

            val mx = mapX[x]
            val fx = mapFraction[x]
            val top = map[rowA + mx] + (map[rowA + mx + nextX] - map[rowA + mx]) * fx
            val bottom = map[rowB + mx] + (map[rowB + mx + nextX] - map[rowB + mx]) * fx
            val area = top + (bottom - top) * fy
            val gain = areaGain[(area * 255f + 0.5f).toInt().coerceIn(0, 255)]

            var l = lum * gain + (lum - area) * detail
            if (sharpen > 0f) {
                val left = src[here + max(0, x - 1)]
                val right = src[here + min(width - 1, x + 1)]
                val around = (LightMap.luma(left) + LightMap.luma(right) +
                    LightMap.luma(src[above + x]) + LightMap.luma(src[below + x])) / 4
                l += (lum - around) * sharpen
            }
            val at = l.coerceIn(0f, 1f) * 1024f
            val i = min(at.toInt(), 1023)
            l = curve[i] + (curve[i + 1] - curve[i]) * (at - i)

            // Scaling all channels alike keeps the hue. Near black there is no hue to keep.
            if (lum > 0.004f) {
                val k = l / lum
                r *= k; g *= k; b *= k
            } else {
                r = l; g = l; b = l
            }
            val peak = max(r, max(g, b))
            if (peak > 1f && peak > l) { // too bright to show: fade to white instead of shifting hue
                val k = ((1 - l) / (peak - l)).coerceIn(0f, 1f)
                r = l + (r - l) * k; g = l + (g - l) * k; b = l + (b - l) * k
            }

            r *= red; g *= green; b *= blue
            val grey = r * R_WEIGHT + g * G_WEIGHT + b * B_WEIGHT
            r = grey + (r - grey) * saturation
            g = grey + (g - grey) * saturation
            b = grey + (b - grey) * saturation

            var r2 = m[0] * r + m[1] * g + m[2] * b + m[3]
            var g2 = m[4] * r + m[5] * g + m[6] * b + m[7]
            var b2 = m[8] * r + m[9] * g + m[10] * b + m[11]
            if (vignette > 0f) {
                val dx = (x + 0.5f - centerX) / radiusX
                val d = ((dx * dx + dy * dy) * 0.5f).coerceAtMost(1f)
                val k = 1 - vignette * d * d * (3 - 2 * d)
                r2 *= k; g2 *= k; b2 *= k
            }
            out[outAt + x] = (p and 0xFF000000.toInt()) or (byte(r2) shl 16) or (byte(g2) shl 8) or byte(b2)
        }
    }

    private fun byte(v: Float) = (v * 255f + 0.5f).toInt().coerceIn(0, 255)
}
