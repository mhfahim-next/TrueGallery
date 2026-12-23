package com.truegallery.app.edit

import android.graphics.BlendMode
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.math.max

/**
 * Something drawn on the picture. Positions are on the original picture, whose long side counts as
 * [UNITS], so marks stay in place when it is cropped or turned later.
 */
sealed interface Mark {
    fun draw(canvas: Canvas)

    class Stroke(points: List<Float>, private val color: Int, private val width: Float, private val highlight: Boolean) : Mark {
        private val path = smooth(points)

        override fun draw(canvas: Canvas) {
            canvas.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = this@Stroke.width
                strokeJoin = Paint.Join.ROUND
                strokeCap = if (highlight) Paint.Cap.SQUARE else Paint.Cap.ROUND
                color = this@Stroke.color
                if (highlight) {
                    alpha = 150
                    blendMode = BlendMode.MULTIPLY // like a real marker: text underneath stays readable
                }
            })
        }
    }

    /** [angle] and [flip] undo the picture's own rotation at the time of writing, so text is upright. */
    data class Text(
        val text: String, val x: Float, val y: Float, val size: Float, val color: Int, val angle: Float, val flip: Boolean,
    ) : Mark {
        private fun paint() = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size
            color = this@Text.color
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
            setShadowLayer(size * 0.06f, 0f, size * 0.03f, 0x80000000.toInt())
        }

        override fun draw(canvas: Canvas) {
            val p = paint()
            canvas.save()
            canvas.translate(x, y)
            if (flip) canvas.scale(-1f, 1f)
            canvas.rotate(angle)
            val lines = text.lines()
            lines.forEachIndexed { i, line ->
                canvas.drawText(line, 0f, (i - (lines.size - 1) / 2f) * size * 1.2f + size * 0.35f, p)
            }
            canvas.restore()
        }

        fun reach() = max(size, paint().measureText(text.lines().maxBy { it.length }) / 2)
    }

    companion object {
        const val UNITS = 1000f

        private fun smooth(p: List<Float>) = Path().apply {
            moveTo(p[0], p[1])
            if (p.size == 2) lineTo(p[0] + 0.01f, p[1])
            for (i in 2 until p.size - 2 step 2) {
                quadTo(p[i], p[i + 1], (p[i] + p[i + 2]) / 2, (p[i + 1] + p[i + 3]) / 2)
            }
            if (p.size > 2) lineTo(p[p.size - 2], p[p.size - 1])
        }
    }
}

data class EditState(
    val geometry: Geometry = Geometry(),
    val look: Look = Look(),
    val marks: List<Mark> = emptyList(),
) {
    /** From picture pixels to the turned, tilted frame that [Crop] refers to. */
    fun toFrame(w: Int, h: Int): Matrix {
        val g = geometry
        return Matrix().apply {
            postTranslate(-w / 2f, -h / 2f)
            postRotate(90f * g.turns)
            if (g.flip) postScale(-1f, 1f)
            postRotate(g.angle)
            val s = g.cover(w, h)
            postScale(s, s)
            postTranslate(g.frameWidth(w, h) / 2f, g.frameHeight(w, h) / 2f)
        }
    }
}

/** Undo and redo. Moving a slider makes many changes but only [commit] makes a step. */
class EditHistory {
    var state by mutableStateOf(EditState())
        private set
    private var steps by mutableStateOf(listOf(EditState()))
    private var at by mutableStateOf(0)

    val canUndo get() = at > 0
    val canRedo get() = at < steps.lastIndex
    val changed get() = state != EditState()

    fun preview(s: EditState) {
        state = s
    }

    fun commit(s: EditState = state) {
        state = s
        if (s != steps[at]) {
            steps = steps.take(at + 1) + s
            at = steps.lastIndex
        }
    }

    fun undo() {
        if (canUndo) state = steps[--at]
    }

    fun redo() {
        if (canRedo) state = steps[++at]
    }
}
