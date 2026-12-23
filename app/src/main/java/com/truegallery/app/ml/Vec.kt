package com.truegallery.app.ml

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

object Vec {
    fun dot(a: FloatArray, b: FloatArray): Float {
        var s = 0f
        for (i in a.indices) s += a[i] * b[i]
        return s
    }

    fun normalize(v: FloatArray): FloatArray {
        val n = sqrt(dot(v, v))
        if (n > 0f) for (i in v.indices) v[i] /= n
        return v
    }

    /** One byte per value: a quarter of the space, with no visible effect on ranking. */
    fun quantize(v: FloatArray): ByteArray {
        val max = v.maxOf { abs(it) }.coerceAtLeast(1e-9f)
        return ByteArray(v.size) { (v[it] / max * 127f).roundToInt().toByte() }
    }

    fun dequantize(b: ByteArray): FloatArray = normalize(FloatArray(b.size) { b[it].toFloat() })

    fun toBytes(v: FloatArray): ByteArray =
        ByteBuffer.allocate(v.size * 4).order(ByteOrder.LITTLE_ENDIAN).apply { v.forEach(::putFloat) }.array()

    fun fromBytes(b: ByteArray): FloatArray {
        val f = ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
        return FloatArray(f.remaining()).also { f.get(it) }
    }
}
