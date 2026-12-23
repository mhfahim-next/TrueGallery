package com.truegallery.app.edit

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** The part of the picture to keep, as fractions of the rotated picture. */
data class Crop(val left: Float = 0f, val top: Float = 0f, val right: Float = 1f, val bottom: Float = 1f) {
    val width get() = right - left
    val height get() = bottom - top
}

/** The picture is turned by quarter [turns], then mirrored if [flip], then tilted by [angle] degrees. */
data class Geometry(
    val turns: Int = 0,
    val flip: Boolean = false,
    val angle: Float = 0f,
    val crop: Crop = Crop(),
) {
    val sideways get() = turns % 2 != 0
    val isPlain get() = this == Geometry()

    /** Size of the picture as seen, before cropping. */
    fun frameWidth(w: Int, h: Int) = if (sideways) h else w
    fun frameHeight(w: Int, h: Int) = if (sideways) w else h

    /** A tilted picture is enlarged just enough to leave no empty corners. */
    fun cover(w: Int, h: Int): Float {
        val a = Math.toRadians(abs(angle).toDouble())
        val ratio = max(w, h) / min(w, h).toFloat()
        return (cos(a) + sin(a) * ratio).toFloat()
    }

    /** Turns what the user sees a quarter clockwise. */
    fun turned() = copy(
        // Mirroring reverses the direction of an earlier turn.
        turns = Math.floorMod(turns + if (flip) -1 else 1, 4),
        crop = Crop(1 - crop.bottom, crop.left, 1 - crop.top, crop.right),
    )

    /** Mirrors what the user sees, left to right. */
    fun flipped() = copy(
        flip = !flip, angle = -angle,
        crop = Crop(1 - crop.right, crop.top, 1 - crop.left, crop.bottom),
    )
}

/** Which part of the crop frame a finger holds. -1 is left/top, 1 is right/bottom, 0 is neither. */
data class Grip(val x: Int, val y: Int) {
    val moves get() = x == 0 && y == 0
}

object Cropping {
    /**
     * Moves the held side(s) by [dx], [dy]. [ratio] is width / height to keep, both measured in the
     * same fractions as [Crop], or null for any shape.
     */
    fun drag(c: Crop, grip: Grip, dx: Float, dy: Float, ratio: Float?, smallest: Float = 0.08f): Crop {
        if (grip.moves) {
            val x = dx.coerceIn(-c.left, 1 - c.right)
            val y = dy.coerceIn(-c.top, 1 - c.bottom)
            return Crop(c.left + x, c.top + y, c.right + x, c.bottom + y)
        }
        if (ratio == null) {
            return Crop(
                if (grip.x < 0) (c.left + dx).coerceIn(0f, c.right - smallest) else c.left,
                if (grip.y < 0) (c.top + dy).coerceIn(0f, c.bottom - smallest) else c.top,
                if (grip.x > 0) (c.right + dx).coerceIn(c.left + smallest, 1f) else c.right,
                if (grip.y > 0) (c.bottom + dy).coerceIn(c.top + smallest, 1f) else c.bottom,
            )
        }
        // With a fixed shape one number decides the size: follow whichever direction moved more.
        val byX = if (grip.x != 0) c.width + dx * grip.x else null
        val byY = if (grip.y != 0) (c.height + dy * grip.y) * ratio else null
        val wanted = when {
            byX == null -> byY!!
            byY == null -> byX
            abs(byX - c.width) > abs(byY - c.width) -> byX
            else -> byY
        }
        // The side opposite the finger stays put; with an edge grip the other axis grows evenly.
        val roomX = when (grip.x) { -1 -> c.right; 1 -> 1 - c.left; else -> 2 * min((c.left + c.right) / 2, 1 - (c.left + c.right) / 2) }
        val roomY = when (grip.y) { -1 -> c.bottom; 1 -> 1 - c.top; else -> 2 * min((c.top + c.bottom) / 2, 1 - (c.top + c.bottom) / 2) }
        val most = min(roomX, roomY * ratio)
        val w = wanted.coerceIn(min(most, max(smallest, smallest * ratio)), most)
        val h = w / ratio
        val left = when (grip.x) { -1 -> c.right - w; 1 -> c.left; else -> (c.left + c.right - w) / 2 }
        val top = when (grip.y) { -1 -> c.bottom - h; 1 -> c.top; else -> (c.top + c.bottom - h) / 2 }
        return Crop(left, top, left + w, top + h)
    }

    /** The largest crop of the given shape around the middle of [c]. */
    fun fit(c: Crop, ratio: Float): Crop {
        val w = min(1f, ratio)
        val h = w / ratio
        val x = ((c.left + c.right) / 2).coerceIn(w / 2, 1 - w / 2)
        val y = ((c.top + c.bottom) / 2).coerceIn(h / 2, 1 - h / 2)
        return Crop(x - w / 2, y - h / 2, x + w / 2, y + h / 2)
    }
}
