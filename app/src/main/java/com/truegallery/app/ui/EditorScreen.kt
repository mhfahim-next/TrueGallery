package com.truegallery.app.ui

import android.graphics.Bitmap
import android.graphics.Matrix
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector4D
import androidx.compose.animation.core.TwoWayConverter
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateValueAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Redo
import androidx.compose.material.icons.automirrored.outlined.RotateRight
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Brightness6
import androidx.compose.material.icons.outlined.Contrast
import androidx.compose.material.icons.outlined.Crop
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Details
import androidx.compose.material.icons.outlined.Draw
import androidx.compose.material.icons.outlined.FilterVintage
import androidx.compose.material.icons.outlined.Flip
import androidx.compose.material.icons.outlined.HdrOn
import androidx.compose.material.icons.outlined.InvertColors
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Thermostat
import androidx.compose.material.icons.outlined.Tonality
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Vignette
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.neverEqualPolicy
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import com.truegallery.app.R
import com.truegallery.app.data.Photo
import com.truegallery.app.edit.Adjust
import com.truegallery.app.edit.Crop
import com.truegallery.app.edit.Cropping
import com.truegallery.app.edit.EditHistory
import com.truegallery.app.edit.EditState
import com.truegallery.app.edit.Filter
import com.truegallery.app.edit.Geometry
import com.truegallery.app.edit.Grip
import com.truegallery.app.edit.Mark
import com.truegallery.app.edit.PhotoEditor
import com.truegallery.app.edit.Preview
import com.truegallery.app.edit.draw
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.launch

private enum class Tool(val label: Int, val icon: ImageVector) {
    CropTool(R.string.tool_crop, Icons.Outlined.Crop),
    AdjustTool(R.string.tool_adjust, Icons.Outlined.Tune),
    FilterTool(R.string.tool_filters, Icons.Outlined.FilterVintage),
    MarkupTool(R.string.tool_markup, Icons.Outlined.Draw),
}

private enum class Marker(val label: Int) { Pen(R.string.pen), Highlighter(R.string.highlighter), Text(R.string.text) }

private val Adjust.icon
    get() = when (this) {
        Adjust.Brightness -> Icons.Outlined.Brightness6
        Adjust.Contrast -> Icons.Outlined.Contrast
        Adjust.Hdr -> Icons.Outlined.HdrOn
        Adjust.Tone -> Icons.Outlined.Tonality
        Adjust.Highlights -> Icons.Outlined.LightMode
        Adjust.Shadows -> Icons.Outlined.DarkMode
        Adjust.Saturation -> Icons.Outlined.InvertColors
        Adjust.Warmth -> Icons.Outlined.Thermostat
        Adjust.Tint -> Icons.Outlined.Palette
        Adjust.Sharpness -> Icons.Outlined.Details
        Adjust.Vignette -> Icons.Outlined.Vignette
    }

private val INK = listOf(
    Color.White, Color.Black, Color(0xFFE53935), Color(0xFFFB8C00), Color(0xFFFDD835), Color(0xFF43A047),
    Color(0xFF1E88E5), Color(0xFF8E24AA), Color(0xFFEC407A),
)

private val CropVector = TwoWayConverter<Crop, AnimationVector4D>(
    { AnimationVector4D(it.left, it.top, it.right, it.bottom) }, { Crop(it.v1, it.v2, it.v3, it.v4) },
)

/** Where the picture's frame lies on screen. */
private class Placement(state: EditState, region: Crop, w: Int, h: Int, area: Size, margin: Float) {
    val frameW = state.geometry.frameWidth(w, h).toFloat()
    val frameH = state.geometry.frameHeight(w, h).toFloat()
    val scale = min(
        max(1f, area.width - 2 * margin) / (region.width * frameW),
        max(1f, area.height - 2 * margin) / (region.height * frameH),
    )
    val x = area.width / 2 - (region.left + region.width / 2) * frameW * scale
    val y = area.height / 2 - (region.top + region.height / 2) * frameH * scale

    fun rect(c: Crop) = Rect(
        x + c.left * frameW * scale, y + c.top * frameH * scale, x + c.right * frameW * scale, y + c.bottom * frameH * scale,
    )

    /** From the screen to the units marks are stored in. */
    fun toMarks(state: EditState, w: Int, h: Int) = Matrix().also { inverse ->
        val unit = max(w, h) / Mark.UNITS
        val all = Matrix().apply {
            setScale(unit, unit)
            postConcat(state.toFrame(w, h))
            postScale(scale, scale)
            postTranslate(x, y)
        }
        all.invert(inverse)
    }
}

/** Basic editing. The original photo is never changed; saving makes a new one. */
@Composable
fun EditorScreen(photo: Photo, onClose: () -> Unit, onSaved: (Long) -> Unit) = GalleryTheme(dark = true) {
    val context = LocalContext.current
    val editor = remember { PhotoEditor(context.applicationContext) }
    var preview by remember { mutableStateOf<Preview?>(null) }
    LaunchedEffect(Unit) {
        try {
            preview = editor.open(photo)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("Editor", "Could not open the photo", e)
            Toast.makeText(context, R.string.open_failed, Toast.LENGTH_SHORT).show()
            onClose()
        }
    }
    val p = preview
    if (p == null) {
        BackHandler(onBack = onClose)
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
    } else {
        Editor(photo, editor, p, onClose, onSaved)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Editor(photo: Photo, editor: PhotoEditor, preview: Preview, onClose: () -> Unit, onSaved: (Long) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val history = remember { EditHistory() }
    val state = history.state
    var tool by remember { mutableStateOf(Tool.CropTool) }
    var picture by remember { mutableStateOf(preview.original, neverEqualPolicy()) }
    var saving by remember { mutableStateOf(false) }
    var asking by remember { mutableStateOf(false) }

    // Crop
    var ratio by remember { mutableStateOf<Float?>(null) }
    val spin = remember { Animatable(0f) }
    // Adjust
    var adjust by remember { mutableStateOf(Adjust.Brightness) }
    // Markup
    var marker by remember { mutableStateOf(Marker.Pen) }
    var ink by remember { mutableIntStateOf(2) }
    var thickness by remember { mutableFloatStateOf(0.3f) }
    var live by remember { mutableStateOf<Mark?>(null) }
    var chosen by remember { mutableStateOf<Int?>(null) }
    var writing by remember { mutableStateOf(false) }
    var area by remember { mutableStateOf(Size.Zero) }

    LaunchedEffect(preview) {
        // While one version is being worked out newer slider positions replace each other.
        snapshotFlow { history.state.look to history.state.geometry }.conflate().collect { picture = preview.render(history.state) }
    }
    val leave = { if (history.changed) asking = true else onClose() }
    BackHandler { if (!saving) leave() }

    val cropping by animateFloatAsState(if (tool == Tool.CropTool) 1f else 0f, tween(Motion.MEDIUM), label = "cropping")
    val region by animateValueAsState(
        if (tool == Tool.CropTool) Crop() else state.geometry.crop, CropVector, tween(Motion.MEDIUM, easing = Motion.Standard), label = "region",
    )
    val margin = with(LocalDensity.current) { 24.dp.toPx() }
    fun placement() = Placement(history.state, region, preview.width, preview.height, area, margin)

    fun changeText(change: (Mark.Text) -> Mark.Text, commit: Boolean = true) {
        val i = chosen ?: return
        val old = history.state.marks.getOrNull(i) as? Mark.Text ?: return
        val next = history.state.copy(marks = history.state.marks.toMutableList().also { it[i] = change(old) })
        if (commit) history.commit(next) else history.preview(next)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {},
                navigationIcon = { IconButton(leave, enabled = !saving) { Icon(Icons.Filled.Close, stringResource(R.string.close)) } },
                actions = {
                    IconButton({ history.undo(); chosen = null }, enabled = history.canUndo && !saving) {
                        Icon(Icons.AutoMirrored.Outlined.Undo, stringResource(R.string.undo))
                    }
                    IconButton({ history.redo(); chosen = null }, enabled = history.canRedo && !saving) {
                        Icon(Icons.AutoMirrored.Outlined.Redo, stringResource(R.string.redo))
                    }
                    Button(
                        {
                            saving = true
                            scope.launch {
                                try {
                                    val id = editor.saveCopy(photo, history.state, preview.light)
                                    Toast.makeText(context, R.string.saved_copy, Toast.LENGTH_SHORT).show()
                                    onSaved(id)
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Throwable) {
                                    Log.e("Editor", "Could not save", e)
                                    Toast.makeText(context, R.string.save_failed, Toast.LENGTH_LONG).show()
                                } finally {
                                    saving = false
                                }
                            }
                        },
                        enabled = history.changed && !saving, modifier = Modifier.padding(horizontal = 8.dp),
                    ) {
                        if (saving) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                        else Text(stringResource(R.string.save_copy))
                    }
                },
            )
        },
        bottomBar = {
            NavigationBar {
                for (t in Tool.entries) {
                    NavigationBarItem(
                        t == tool, { tool = t; chosen = null }, enabled = !saving, icon = { Icon(t.icon, null) },
                        label = { Text(stringResource(t.label)) },
                    )
                }
            }
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            val background = MaterialTheme.colorScheme.background
            val currentRatio by rememberUpdatedState(ratio)
            val currentMarker by rememberUpdatedState(marker)
            Canvas(
                Modifier.weight(1f).fillMaxWidth().systemGestureExclusion().onSizeChanged { area = it.toSize() }
                    .pointerInput(tool, saving) {
                        if (saving) return@pointerInput
                        when (tool) {
                            Tool.CropTool -> cropGestures(history, { currentRatio }, ::placement)
                            Tool.MarkupTool -> awaitEachGesture {
                                val down = awaitFirstDown()
                                val toMarks = placement().toMarks(history.state, preview.width, preview.height)
                                fun at(o: Offset) = floatArrayOf(o.x, o.y).also(toMarks::mapPoints)
                                if (currentMarker == Marker.Text) {
                                    val start = at(down.position)
                                    val marks = history.state.marks
                                    val hit = marks.indices.lastOrNull { i ->
                                        (marks[i] as? Mark.Text)?.let { hypot(it.x - start[0], it.y - start[1]) < it.reach() } == true
                                    }
                                    chosen = hit
                                    if (hit == null) return@awaitEachGesture
                                    val first = marks[hit] as Mark.Text
                                    do {
                                        val event = awaitPointerEvent()
                                        val change = event.changes.first()
                                        if (change.pressed && change.positionChange() != Offset.Zero) {
                                            val p = at(change.position)
                                            changeText({ it.copy(x = first.x + p[0] - start[0], y = first.y + p[1] - start[1]) }, commit = false)
                                            change.consume()
                                        }
                                    } while (event.changes.any { it.pressed })
                                    history.commit()
                                } else {
                                    val points = ArrayList<Float>()
                                    val highlight = currentMarker == Marker.Highlighter
                                    fun stroke() = Mark.Stroke(
                                        points.toList(), INK[ink].toArgb(), (3 + thickness * 30) * if (highlight) 2.5f else 1f, highlight,
                                    )
                                    at(down.position).forEach(points::add)
                                    live = stroke()
                                    do {
                                        val event = awaitPointerEvent()
                                        val change = event.changes.first()
                                        if (change.pressed) {
                                            // Fast fingers report several positions per frame; use them all.
                                            for (h in change.historical) at(h.position).forEach(points::add)
                                            at(change.position).forEach(points::add)
                                            live = stroke()
                                            change.consume()
                                        }
                                    } while (event.changes.any { it.pressed })
                                    history.commit(history.state.copy(marks = history.state.marks + stroke()))
                                    live = null
                                }
                            }
                            else -> Unit
                        }
                    },
            ) {
                val s = history.state
                val place = Placement(s, region, preview.width, preview.height, size, margin)
                drawIntoCanvas { c ->
                    val canvas = c.nativeCanvas
                    canvas.save()
                    if (spin.value != 0f) {
                        // Turning: start from how the picture looked before and rotate into place.
                        val turned = s.copy(geometry = s.geometry.copy(turns = s.geometry.turns + 1))
                        val before = Placement(turned, region, preview.width, preview.height, size, margin).scale / place.scale
                        val k = 1 + (before - 1) * abs(spin.value) / 90
                        canvas.scale(k, k, size.width / 2, size.height / 2)
                        canvas.rotate(spin.value, size.width / 2, size.height / 2)
                    }
                    val all = place.rect(Crop())
                    canvas.clipRect(all.left, all.top, all.right, all.bottom)
                    canvas.translate(place.x, place.y)
                    canvas.scale(place.scale, place.scale)
                    s.draw(canvas, picture, live)
                    canvas.restore()
                }
                if (spin.value == 0f) cropFrame(place.rect(s.geometry.crop), background, cropping)
                val text = chosen?.let { s.marks.getOrNull(it) } as? Mark.Text
                if (text != null) {
                    val m = Matrix().also { place.toMarks(s, preview.width, preview.height).invert(it) }
                    val at = floatArrayOf(text.x, text.y).also(m::mapPoints)
                    val reach = Size(m.mapRadius(text.reach()) * 2 + 24.dp.toPx(), m.mapRadius(text.size) * 1.2f * text.text.lines().size + 16.dp.toPx())
                    drawRoundRect(
                        Color.White, Offset(at[0] - reach.width / 2, at[1] - reach.height / 2), reach,
                        cornerRadius = CornerRadius(8.dp.toPx()), style = Stroke(1.5.dp.toPx()),
                    )
                }
            }

            AnimatedContent(
                tool, label = "panel", contentAlignment = Alignment.BottomCenter,
                transitionSpec = { fadeIn(tween(200, 80)) togetherWith fadeOut(tween(80)) },
            ) { t ->
                Column(Modifier.fillMaxWidth().height(152.dp), verticalArrangement = Arrangement.Center) {
                    when (t) {
                        Tool.CropTool -> CropPanel(
                            history, ratio, preview,
                            onRatio = { ratio = it },
                            onTurn = {
                                ratio = ratio?.let { 1 / it }
                                history.commit(state.copy(geometry = state.geometry.turned()))
                                scope.launch {
                                    spin.snapTo(-90f)
                                    spin.animateTo(0f, tween(Motion.MEDIUM, easing = Motion.Standard))
                                }
                            },
                        )
                        Tool.AdjustTool -> AdjustPanel(history, adjust) { adjust = it }
                        Tool.FilterTool -> FilterPanel(history, preview)
                        Tool.MarkupTool -> MarkupPanel(
                            marker, { marker = it; chosen = null; if (it == Marker.Text) writing = true },
                            ink, { ink = it; changeText({ m -> m.copy(color = INK[it].toArgb()) }) },
                            thickness, { thickness = it; changeText({ m -> m.copy(size = textSize(it)) }, commit = false) },
                            onThicknessDone = { history.commit() },
                        )
                    }
                }
            }
        }
    }

    if (writing) {
        WriteDialog({ writing = false }) { words ->
            writing = false
            val s = history.state
            val g = s.geometry
            val at = floatArrayOf(area.width / 2, area.height / 2)
            placement().toMarks(s, preview.width, preview.height).mapPoints(at)
            val upright = (if (g.flip) 90f else -90f) * g.turns - g.angle
            chosen = s.marks.size
            history.commit(s.copy(marks = s.marks + Mark.Text(words, at[0], at[1], textSize(thickness), INK[ink].toArgb(), upright, g.flip)))
        }
    }
    if (asking) {
        AlertDialog(
            onDismissRequest = { asking = false },
            title = { Text(stringResource(R.string.discard_title)) },
            confirmButton = { TextButton(onClose) { Text(stringResource(R.string.discard), color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton({ asking = false }) { Text(stringResource(R.string.keep_editing)) } },
        )
    }
}

private fun textSize(thickness: Float) = 30 + 130 * thickness

private suspend fun PointerInputScope.cropGestures(
    history: EditHistory, ratio: () -> Float?, placement: () -> Placement,
) {
    val reach = 36.dp.toPx()
    var grip: Grip? = null
    detectDragGestures(
        onDragStart = { at ->
            val r = placement().rect(history.state.geometry.crop)
            fun side(v: Float, low: Float, high: Float) = when {
                abs(v - low) < reach && abs(v - low) <= abs(v - high) -> -1
                abs(v - high) < reach -> 1
                else -> 0
            }
            grip = if (r.inflate(reach).contains(at)) Grip(side(at.x, r.left, r.right), side(at.y, r.top, r.bottom)) else null
        },
        onDragEnd = { history.commit() },
        onDragCancel = { history.commit() },
    ) { change, move ->
        val g = grip ?: return@detectDragGestures
        change.consume()
        val p = placement()
        val s = history.state
        val crop = Cropping.drag(
            s.geometry.crop, g, move.x / (p.frameW * p.scale), move.y / (p.frameH * p.scale), ratio()?.let { it * p.frameH / p.frameW },
        )
        history.preview(s.copy(geometry = s.geometry.copy(crop = crop)))
    }
}

/** Dims what will be cut off. Outside the crop tool it is hidden completely. */
private fun DrawScope.cropFrame(r: Rect, background: Color, strength: Float) {
    val dim = background.copy(alpha = 1 - 0.35f * strength)
    drawRect(dim, Offset.Zero, Size(size.width, r.top.coerceAtLeast(0f)))
    drawRect(dim, Offset(0f, r.bottom), Size(size.width, (size.height - r.bottom).coerceAtLeast(0f)))
    drawRect(dim, Offset(0f, r.top), Size(r.left.coerceAtLeast(0f), r.height))
    drawRect(dim, Offset(r.right, r.top), Size((size.width - r.right).coerceAtLeast(0f), r.height))
    if (strength == 0f) return
    val line = Color.White.copy(alpha = strength)
    val faint = Color.White.copy(alpha = 0.4f * strength)
    for (i in 1..2) {
        drawLine(faint, Offset(r.left + r.width * i / 3, r.top), Offset(r.left + r.width * i / 3, r.bottom), 1.dp.toPx())
        drawLine(faint, Offset(r.left, r.top + r.height * i / 3), Offset(r.right, r.top + r.height * i / 3), 1.dp.toPx())
    }
    drawRect(line, r.topLeft, r.size, style = Stroke(1.dp.toPx()))
    val arm = 20.dp.toPx()
    val thick = 4.dp.toPx()
    for (x in listOf(r.left to 1, r.right to -1)) for (y in listOf(r.top to 1, r.bottom to -1)) {
        val corner = Offset(x.first, y.first)
        drawLine(line, corner, corner + Offset(arm * x.second, 0f), thick, StrokeCap.Round)
        drawLine(line, corner, corner + Offset(0f, arm * y.second), thick, StrokeCap.Round)
    }
}

@Composable
private fun CropPanel(history: EditHistory, ratio: Float?, preview: Preview, onRatio: (Float?) -> Unit, onTurn: () -> Unit) {
    val s = history.state
    val frameW = s.geometry.frameWidth(preview.width, preview.height).toFloat()
    val frameH = s.geometry.frameHeight(preview.width, preview.height).toFloat()
    fun pick(r: Float?) {
        onRatio(r)
        if (r != null) history.commit(s.copy(geometry = s.geometry.copy(crop = Cropping.fit(s.geometry.crop, r * frameH / frameW))))
    }
    LabeledSlider(
        stringResource(R.string.straighten), "${s.geometry.angle.roundToInt()}°", s.geometry.angle, -45f..45f,
        // Level is what people usually want back, so it is easy to hit.
        { v -> history.preview(s.copy(geometry = s.geometry.copy(angle = if (abs(v) < 0.8f) 0f else v))) }, { history.commit() },
    )
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        item { IconButton(onTurn) { Icon(Icons.AutoMirrored.Outlined.RotateRight, stringResource(R.string.rotate)) } }
        item {
            IconButton({ history.commit(s.copy(geometry = s.geometry.flipped())) }) { Icon(Icons.Outlined.Flip, stringResource(R.string.flip)) }
        }
        item { FilterChip(ratio == null, { pick(null) }, { Text(stringResource(R.string.ratio_free)) }) }
        val original = frameW / frameH
        item { FilterChip(ratio == original, { pick(original) }, { Text(stringResource(R.string.ratio_original)) }) }
        item { FilterChip(ratio == 1f, { pick(1f) }, { Text(stringResource(R.string.ratio_square)) }) }
        items(listOf("4:5" to 4 / 5f, "3:4" to 3 / 4f, "9:16" to 9 / 16f, "4:3" to 4 / 3f, "16:9" to 16 / 9f)) { (name, r) ->
            FilterChip(ratio == r, { pick(r) }, { Text(name) })
        }
        item {
            TextButton({ onRatio(null); history.commit(s.copy(geometry = Geometry())) }, enabled = !s.geometry.isPlain) {
                Text(stringResource(R.string.reset))
            }
        }
    }
}

@Composable
private fun AdjustPanel(history: EditHistory, adjust: Adjust, onAdjust: (Adjust) -> Unit) {
    val s = history.state
    val value = s.look[adjust]
    LabeledSlider(
        stringResource(adjust.label), signed(value), value, (if (adjust.oneSided) 0f else -1f)..1f,
        { v -> history.preview(s.copy(look = s.look.with(adjust, if (abs(v) < 0.02f) 0f else v))) }, { history.commit() },
    )
    LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        items(Adjust.entries) { a ->
            val on = a == adjust
            val v = s.look[a]
            Column(
                Modifier.width(76.dp).clip(RoundedCornerShape(16.dp)).selectable(on, role = Role.Tab) { onAdjust(a) }.padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                val colors = MaterialTheme.colorScheme
                Box(
                    Modifier.size(48.dp).background(if (on) colors.secondaryContainer else colors.surfaceContainerHigh, CircleShape)
                        .then(if (v != 0f) Modifier.border(2.dp, colors.primary, CircleShape) else Modifier),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(a.icon, null, tint = if (on) colors.onSecondaryContainer else colors.onSurfaceVariant)
                }
                Text(stringResource(a.label), style = MaterialTheme.typography.labelSmall, maxLines = 1, textAlign = TextAlign.Center)
            }
        }
    }
}

private fun signed(v: Float) = (v * 100).roundToInt().let { if (it > 0) "+$it" else "$it" }

@Composable
private fun FilterPanel(history: EditHistory, preview: Preview) {
    val s = history.state
    var samples by remember { mutableStateOf<Map<Filter, Bitmap>>(emptyMap()) }
    LaunchedEffect(preview) { samples = preview.samples() }
    if (s.look.filter != Filter.None) {
        LabeledSlider(
            stringResource(R.string.strength), "${(s.look.strength * 100).roundToInt()}", s.look.strength, 0f..1f,
            { history.preview(s.copy(look = s.look.copy(strength = it))) }, { history.commit() },
        )
    }
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(Filter.entries) { f ->
            val on = f == s.look.filter
            Column(
                Modifier.clip(RoundedCornerShape(12.dp))
                    .selectable(on, role = Role.Tab) { history.commit(s.copy(look = s.look.copy(filter = f, strength = 1f))) },
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                val shape = RoundedCornerShape(12.dp)
                val box = Modifier.size(64.dp).clip(shape).background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .then(if (on) Modifier.border(3.dp, MaterialTheme.colorScheme.primary, shape) else Modifier)
                val sample = samples[f]
                if (sample != null) Image(sample.asImageBitmap(), null, box, contentScale = ContentScale.Crop) else Box(box)
                Text(
                    stringResource(f.label), style = MaterialTheme.typography.labelSmall,
                    color = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun MarkupPanel(
    marker: Marker, onMarker: (Marker) -> Unit, ink: Int, onInk: (Int) -> Unit,
    thickness: Float, onThickness: (Float) -> Unit, onThicknessDone: () -> Unit,
) {
    Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (m in Marker.entries) FilterChip(m == marker, { onMarker(m) }, { Text(stringResource(m.label)) })
    }
    LazyRow(contentPadding = PaddingValues(horizontal = 12.dp)) {
        itemsIndexed(INK) { i, color ->
            val label = stringResource(R.string.color, i + 1)
            Box(
                Modifier.size(44.dp).clip(CircleShape).selectable(i == ink, role = Role.RadioButton) { onInk(i) }
                    .semantics { contentDescription = label },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier.size(if (i == ink) 34.dp else 26.dp).background(color, CircleShape)
                        .border(if (i == ink) 3.dp else 1.dp, if (i == ink) MaterialTheme.colorScheme.primary else Color.Gray, CircleShape),
                )
            }
        }
    }
    LabeledSlider(stringResource(R.string.size), "", thickness, 0f..1f, onThickness, onThicknessDone)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LabeledSlider(
    label: String, value: String, position: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit, onDone: () -> Unit,
) = Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
    Text(label, Modifier.width(88.dp), style = MaterialTheme.typography.labelLarge, maxLines = 1)
    Slider(
        position, onChange, Modifier.weight(1f).semantics { contentDescription = label }, valueRange = range, onValueChangeFinished = onDone,
        track = {
            // Sliders that go both ways fill from the middle, so "no change" looks empty.
            if (range.start < 0f) MiddleTrack(position / range.endInclusive) else SliderDefaults.Track(it)
        },
    )
    if (value.isNotEmpty()) {
        Text(value, Modifier.width(48.dp), style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.End)
    }
}

/** Looks like Material's own track, but [position] (-1 to 1) is measured from the middle. */
@Composable
private fun MiddleTrack(position: Float) {
    val filled = MaterialTheme.colorScheme.primary
    val empty = MaterialTheme.colorScheme.secondaryContainer
    Canvas(Modifier.fillMaxWidth().height(16.dp)) {
        val middle = size.width / 2
        val thumb = middle + middle * position
        val gap = 8.dp.toPx() // the thumb and the space Material leaves around it
        fun bar(color: Color, from: Float, to: Float) {
            if (to <= from) return
            val round = min(size.height / 2, (to - from) / 2)
            drawRoundRect(color, Offset(from, 0f), Size(to - from, size.height), CornerRadius(round))
        }
        bar(empty, 0f, thumb - gap)
        bar(empty, thumb + gap, size.width)
        if (position > 0) bar(filled, middle, thumb - gap) else bar(filled, thumb + gap, middle)
    }
}

@Composable
private fun WriteDialog(onClose: () -> Unit, onDone: (String) -> Unit) {
    var words by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.text)) },
        text = {
            OutlinedTextField(
                words, { words = it }, placeholder = { Text(stringResource(R.string.text_hint)) },
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
        },
        confirmButton = { TextButton({ onDone(words.trim()) }, enabled = words.isNotBlank()) { Text(stringResource(R.string.add)) } },
        dismissButton = { TextButton(onClose) { Text(stringResource(R.string.cancel)) } },
    )
}
