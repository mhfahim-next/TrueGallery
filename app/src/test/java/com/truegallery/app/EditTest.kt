package com.truegallery.app

import com.truegallery.app.edit.Adjust
import com.truegallery.app.edit.Crop
import com.truegallery.app.edit.Cropping
import com.truegallery.app.edit.Filter
import com.truegallery.app.edit.Geometry
import com.truegallery.app.edit.Grip
import com.truegallery.app.edit.LightMap
import com.truegallery.app.edit.Look
import com.truegallery.app.edit.LookPainter
import kotlin.math.abs
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EditTest {
    private val w = 64
    private val h = 48

    /** Grey ramp from left to right with some colour going down. */
    private val picture = IntArray(w * h) { i ->
        val x = i % w * 255 / (w - 1)
        val y = i / w * 255 / (h - 1)
        rgb(x, (x + y) / 2, 255 - y)
    }
    private val greys = IntArray(w * h) { i -> (i % w * 255 / (w - 1)).let { rgb(it, it, it) } }

    private fun rgb(r: Int, g: Int, b: Int) = (0xFF shl 24) or (r shl 16) or (g shl 8) or b

    private fun paint(src: IntArray, look: Look): IntArray {
        val painter = LookPainter(look, LightMap.of(src, w, h), w, h)
        val out = IntArray(src.size)
        for (y in 0 until h) painter.row(y, src, maxOf(0, y - 1) * w, y * w, minOf(h - 1, y + 1) * w, out, y * w)
        return out
    }

    private fun mean(p: IntArray, columns: IntRange = 0 until w) =
        p.indices.filter { it % w in columns }.map { LightMap.luma(p[it]) }.average()

    private fun channels(p: Int) = listOf(p shr 16 and 255, p shr 8 and 255, p and 255)

    @Test fun plainLookChangesNothing() {
        val out = paint(picture, Look())
        for (i in picture.indices) for ((a, b) in channels(picture[i]).zip(channels(out[i]))) assertTrue("$a $b", abs(a - b) <= 1)
    }

    @Test fun everySliderStaysInRangeAndDoesSomething() {
        for (a in Adjust.entries) for (v in if (a.oneSided) listOf(1f) else listOf(-1f, 1f)) {
            val out = paint(picture, Look().with(a, v))
            assertTrue("$a $v", picture.indices.any { abs(LightMap.luma(out[it]) - LightMap.luma(picture[it])) > .01f || out[it] != picture[it] })
            assertTrue(out.all { it ushr 24 == 255 })
        }
    }

    @Test fun brightnessAndToneFollowTheSlider() {
        for (a in listOf(Adjust.Brightness, Adjust.Tone)) {
            assertTrue("$a", mean(paint(greys, Look().with(a, .5f))) > mean(greys) + .03)
            assertTrue("$a", mean(paint(greys, Look().with(a, -.5f))) < mean(greys) - .03)
        }
    }

    @Test fun slidersNeverReverseLightAndDark() {
        for (a in listOf(Adjust.Brightness, Adjust.Contrast, Adjust.Tone, Adjust.Shadows, Adjust.Highlights)) {
            for (v in listOf(-1f, 1f)) {
                val row = paint(greys, Look().with(a, v)).take(w).map(LightMap::luma)
                for (x in 1 until w) assertTrue("$a $v at $x: ${row[x - 1]} ${row[x]}", row[x] >= row[x - 1] - .012f)
            }
        }
    }

    @Test fun shadowsMostlyLiftDarkAreas() {
        val out = paint(greys, Look().with(Adjust.Shadows, 1f))
        val dark = 6..20
        val bright = 52 until w
        assertTrue(mean(out, dark) - mean(greys, dark) > .05)
        assertTrue(abs(mean(out, bright) - mean(greys, bright)) < .02)
    }

    @Test fun highlightsMostlyChangeBrightAreas() {
        val out = paint(greys, Look().with(Adjust.Highlights, -1f))
        assertTrue(mean(greys, 48..60) - mean(out, 48..60) > .08)
        assertTrue(abs(mean(out, 2..12) - mean(greys, 2..12)) < .02)
    }

    @Test fun monoHasNoColour() {
        for (p in paint(picture, Look(filter = Filter.Mono))) channels(p).let { assertTrue(it.max() - it.min() <= 1) }
        for (p in paint(picture, Look().with(Adjust.Saturation, -1f))) channels(p).let { assertTrue(it.max() - it.min() <= 1) }
    }

    @Test fun filterAtZeroStrengthIsPlain() {
        assertTrue(Look(filter = Filter.Noir, strength = 0f).isPlain)
        assertArrayEquals(paint(picture, Look()), paint(picture, Look(filter = Filter.Noir, strength = 0f)))
    }

    @Test fun turningFourTimesAndFlippingTwiceReturn() {
        for (flip in listOf(false, true)) {
            val start = Geometry(flip = flip, angle = 10f, crop = Crop(.1f, .2f, .7f, .9f))
            assertSame(start, start.turned().turned().turned().turned())
            assertSame(start, start.flipped().flipped())
        }
    }

    @Test fun fixedShapeSurvivesAnyDrag() {
        val ratio = .75f
        val start = Cropping.fit(Crop(), ratio)
        for (gx in -1..1) for (gy in -1..1) for (dx in listOf(-2f, -.2f, .1f, 2f)) for (dy in listOf(-2f, -.1f, .3f, 2f)) {
            val c = Cropping.drag(start, Grip(gx, gy), dx, dy, ratio)
            assertInside(c)
            assertEquals("$gx $gy $dx $dy", ratio, c.width / c.height, .001f)
        }
    }

    @Test fun freeDragStaysInsideAndKeepsASize() {
        for (gx in -1..1) for (gy in -1..1) for (d in listOf(-3f, 3f)) {
            val c = Cropping.drag(Crop(.2f, .2f, .8f, .8f), Grip(gx, gy), d, d, null)
            assertInside(c)
            assertTrue(c.width >= .079f && c.height >= .079f)
        }
    }

    @Test fun fitStaysInsideForWideAndTallShapes() {
        for (r in listOf(.2f, .5f, 1f, 1.8f, 4f)) {
            val c = Cropping.fit(Crop(.6f, .6f, 1f, 1f), r)
            assertInside(c)
            assertEquals(r, c.width / c.height, .001f)
        }
    }

    private fun assertInside(c: Crop) =
        assertTrue("$c", c.left >= -1e-4f && c.top >= -1e-4f && c.right <= 1.0001f && c.bottom <= 1.0001f && c.width > 0 && c.height > 0)

    private fun assertSame(a: Geometry, b: Geometry) {
        assertEquals(a.turns, b.turns)
        assertEquals(a.flip, b.flip)
        assertEquals(a.angle, b.angle, 1e-4f)
        assertEquals(a.crop.left, b.crop.left, 1e-4f)
        assertEquals(a.crop.top, b.crop.top, 1e-4f)
        assertEquals(a.crop.right, b.crop.right, 1e-4f)
        assertEquals(a.crop.bottom, b.crop.bottom, 1e-4f)
    }
}
