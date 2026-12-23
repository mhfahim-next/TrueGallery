package com.truegallery.app.ui

import android.text.format.Formatter
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.BitmapImage
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.compose.AsyncImagePainter
import coil3.memory.MemoryCache
import coil3.request.ImageRequest
import coil3.size.Precision
import com.truegallery.app.R
import com.truegallery.app.data.Photo
import java.time.ZoneId
import java.util.Date
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class Phase { Opening, Open, Closing }

private fun fullKey(photo: Photo) = "full:${photo.uri}:${photo.modified}"

private fun fullRequest(context: android.content.Context, photo: Photo) =
    ImageRequest.Builder(context).data(photo.uri).memoryCacheKey(fullKey(photo))
        // The grid's small picture fills in while the full one is being read.
        .placeholderMemoryCacheKey(photo.thumb.cacheKey)
        .size(2400).precision(Precision.INEXACT).build()

/** How one photo is zoomed and panned. */
@Stable
private class ZoomState {
    var scale by mutableFloatStateOf(1f)
    var offset by mutableStateOf(Offset.Zero)
    var size = Size.Zero
    val zoomed get() = scale > 1.01f

    fun clamp(o: Offset, s: Float = scale): Offset {
        val x = size.width * (s - 1) / 2
        val y = size.height * (s - 1) / 2
        return Offset(o.x.coerceIn(-x, x), o.y.coerceIn(-y, y))
    }

    /** Changes the zoom while the point under [at] stays where it is. */
    fun zoomTo(target: Float, at: Offset) {
        val s = target.coerceIn(1f, 8f)
        val fromCenter = at - Offset(size.width / 2, size.height / 2)
        offset = clamp(fromCenter - (fromCenter - offset) * (s / scale), s)
        scale = s
    }

    fun reset() {
        scale = 1f
        offset = Offset.Zero
    }
}

/** The photo following a finger (or the back gesture) on its way out. */
@Stable
private class Pull {
    val offset = Animatable(Offset.Zero, Offset.VectorConverter)
    var back by mutableFloatStateOf(0f)

    fun amount(height: Float) = max(back * 0.5f, (abs(offset.value.y) / (height * 0.45f)).coerceIn(0f, 1f))
    fun scale(height: Float) = 1 - 0.3f * amount(height)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Viewer(vm: GalleryViewModel, state: ViewerState, onPerson: (Long) -> Unit) {
    val source = state.source ?: return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val memory = remember { SingletonImageLoader.get(context).memoryCache }
    fun cached(key: String): ImageBitmap? {
        val image = memory?.get(MemoryCache.Key(key))?.image as? BitmapImage
        return image?.bitmap?.takeIf { !it.isRecycled }?.asImageBitmap()
    }

    val latest by remember(source) { vm.source(source) }.collectAsStateWithLifecycle(null)
    // A running search briefly has no result; keep showing the photo that is open.
    var photos by remember { mutableStateOf<List<Photo>?>(null) }
    LaunchedEffect(latest) { latest?.let { photos = it } }

    // Without a tapped photo this is a restored screen (after rotating the phone): nothing to animate.
    var phase by remember { mutableStateOf(if (state.tapped == null) Phase.Open else Phase.Opening) }
    var screen by remember { mutableStateOf(Size.Zero) }
    val flight = remember { Animatable(0f) }
    var from by remember { mutableStateOf<Rect?>(null) }
    var to by remember { mutableStateOf(Rect.Zero) }
    var small by remember { mutableStateOf<ImageBitmap?>(null) }
    var large by remember { mutableStateOf<ImageBitmap?>(null) }
    var backgroundFrom by remember { mutableFloatStateOf(1f) }
    var covered by remember { mutableStateOf(false) } // the pager shows the photo itself by now
    val zoom = remember { ZoomState() }
    val pull = remember { Pull() }
    val bars = remember { Animatable(if (state.tapped == null) 1f else 0f) }
    var barsWanted by rememberSaveable { mutableStateOf(true) }
    var details by remember { mutableStateOf(false) }

    fun fitted(photo: Photo, picture: ImageBitmap?): Rect {
        // Stored sizes can ignore rotation, so trust the picture for which way round it is.
        var w = photo.width.toFloat()
        var h = photo.height.toFloat()
        if (picture != null) {
            if (w <= 0 || h <= 0) { w = picture.width.toFloat(); h = picture.height.toFloat() }
            if ((w > h) != (picture.width > picture.height)) w = h.also { h = w }
        }
        if (w <= 0 || h <= 0) return Rect(Offset.Zero, screen)
        val s = min(screen.width / w, screen.height / h)
        val size = Size(w * s, h * s)
        return Rect(Offset((screen.width - size.width) / 2, (screen.height - size.height) / 2), size)
    }

    LaunchedEffect(screen) {
        val photo = state.tapped
        if (phase != Phase.Opening || screen == Size.Zero || photo == null) return@LaunchedEffect
        SingletonImageLoader.get(context).enqueue(fullRequest(context, photo))
        small = cached(photo.thumb.cacheKey)
        from = state.grid?.boundsOf(photo.id)
        to = fitted(photo, small)
        if (small != null && from != null) state.flying = photo.id
        flight.animateTo(1f, tween(340, easing = Motion.Standard))
        phase = Phase.Open
        state.flying = null
    }
    LaunchedEffect(phase, barsWanted) {
        val show = phase == Phase.Open && barsWanted
        bars.animateTo(if (show) 1f else 0f, tween(if (show) 200 else 120))
    }

    fun close() {
        if (phase == Phase.Closing || screen == Size.Zero) return
        val photo = photos?.find { it.id == state.photoId } ?: state.tapped
        val cell = photo?.let { state.grid?.boundsOf(it.id) }
        val thumb = photo?.let { cached(it.thumb.cacheKey) }
        val middle = Offset(screen.width / 2, screen.height / 2)
        if (phase == Phase.Open && photo != null) {
            // Start from exactly where the photo is now: zoomed, dragged, or resting.
            val r = fitted(photo, thumb)
            val p = pull.scale(screen.height)
            fun place(o: Offset) = middle + ((o - middle) * zoom.scale + zoom.offset) * p + pull.offset.value
            to = Rect(place(r.topLeft), place(r.bottomRight))
            backgroundFrom = 1 - pull.amount(screen.height)
        }
        small = thumb
        large = photo?.let { cached(fullKey(it)) }
        from = cell
        if (cell != null && (small != null || large != null)) state.flying = photo.id
        phase = Phase.Closing
        scope.launch {
            // If the opening was still under way this simply turns around.
            if (flight.value == 0f) flight.snapTo(1f)
            flight.animateTo(0f, tween(300, easing = Motion.Standard))
            state.closed()
        }
    }

    PredictiveBackHandler(!state.editing) { progress ->
        try {
            progress.collect { pull.back = it.progress }
            close()
        } catch (e: CancellationException) {
            pull.back = 0f
            throw e
        }
    }
    if (phase != Phase.Closing) LightSystemIcons()

    Box(Modifier.fillMaxSize().onSizeChanged { screen = it.toSize() }) {
        // Background, and the photo while it is in flight. Drawing only: no layout, no recomposition.
        Canvas(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { } }) {
            val t = flight.value
            val dim = when (phase) {
                Phase.Open -> 1 - pull.amount(size.height)
                Phase.Opening -> t
                Phase.Closing -> t * backgroundFrom
            }
            drawRect(Color.Black, alpha = dim.coerceIn(0f, 1f))
            if (phase == Phase.Open && (covered || pull.amount(size.height) > 0f)) return@Canvas
            val start = from
            if (start != null) {
                val r = if (phase == Phase.Open) to else lerp(start, to, t)
                small?.let { flyingPhoto(it, r, 1f) }
                if (phase == Phase.Closing) large?.let { flyingPhoto(it, r, ((t - 0.1f) / 0.4f).coerceIn(0f, 1f)) }
            } else {
                // Its cell is not on screen, so there is nowhere to fly to: shrink a little and fade.
                val r = Rect(to.center - Offset(to.width, to.height) * (0.45f + 0.05f * t), Size(to.width, to.height) * (0.9f + 0.1f * t))
                (large ?: small)?.let { flyingPhoto(it, r, t) }
            }
        }

        val list = photos
        if (phase == Phase.Open && list != null) {
            if (list.isEmpty()) {
                LaunchedEffect(Unit) { state.closed() }
                return@Box
            }
            val pager = rememberPagerState(list.indexOfFirst { it.id == state.photoId }.coerceAtLeast(0)) { photos.orEmpty().size }
            val current = list[pager.currentPage.coerceIn(list.indices)]
            val trash = rememberTrash {}
            LaunchedEffect(pager) {
                snapshotFlow { photos.orEmpty().getOrNull(pager.settledPage)?.id }.collect { id ->
                    if (id == null) return@collect
                    if (id != state.photoId) zoom.reset()
                    state.photoId = id
                    state.grid?.reveal(id) // so the photo has a place to return to
                }
            }
            LaunchedEffect(state.awaiting, list) {
                val index = list.indexOfFirst { it.id == state.awaiting }
                if (index >= 0) {
                    state.awaiting = null
                    pager.scrollToPage(index)
                }
            }

            LaunchedEffect(state.awaiting) {
                // A search or a person's photos may never include the new copy; do not jump to it much later.
                delay(5000)
                state.awaiting = null
            }

            HorizontalPager(
                pager, key = { photos.orEmpty().getOrNull(it)?.id ?: it }, beyondViewportPageCount = 1,
                userScrollEnabled = !zoom.zoomed, pageSpacing = 16.dp,
                modifier = Modifier.fillMaxSize().graphicsLayer {
                    val s = pull.scale(size.height)
                    scaleX = s
                    scaleY = s
                    translationX = pull.offset.value.x
                    translationY = pull.offset.value.y
                },
            ) { page ->
                val photo = list.getOrNull(page) ?: return@HorizontalPager
                val active = page == pager.settledPage
                ZoomablePhoto(
                    photo, if (active) zoom else remember { ZoomState() }, pull,
                    onTap = { barsWanted = !barsWanted }, onLoaded = { if (active) covered = true }, onDismiss = ::close,
                )
            }
            ViewerBars(
                current, { bars.value * (1 - 3 * pull.amount(screen.height)).coerceIn(0f, 1f) },
                onBack = ::close, onDetails = { details = true }, onEdit = { state.editing = true },
                onDelete = { trash(listOf(current)) },
            )
            if (details) {
                DetailsSheet(vm, current, { details = false }) {
                    details = false
                    state.closed()
                    onPerson(it)
                }
            }
            AnimatedVisibility(state.editing, enter = fadeIn(tween(220)), exit = fadeOut(tween(220))) {
                EditorScreen(current, onClose = { state.editing = false }) { saved ->
                    state.editing = false
                    state.awaiting = saved
                }
            }
        }
    }
}

/** Fills [r] with the picture, cropping what does not fit, exactly like the grid does. */
private fun DrawScope.flyingPhoto(picture: ImageBitmap, r: Rect, alpha: Float) {
    if (alpha <= 0f || r.width <= 0f || r.height <= 0f) return
    val s = max(r.width / picture.width, r.height / picture.height)
    val w = picture.width * s
    val h = picture.height * s
    clipRect(r.left, r.top, r.right, r.bottom) {
        drawImage(
            picture, srcOffset = IntOffset.Zero, srcSize = IntSize(picture.width, picture.height),
            dstOffset = IntOffset((r.center.x - w / 2).roundToInt(), (r.center.y - h / 2).roundToInt()),
            dstSize = IntSize(w.roundToInt(), h.roundToInt()), alpha = alpha, filterQuality = FilterQuality.Medium,
        )
    }
}

/** The viewer is always black, so the clock and battery must be white even in the light theme. */
@Composable
private fun LightSystemIcons() {
    val window = LocalActivity.current?.window ?: return
    DisposableEffect(window) {
        val bars = WindowCompat.getInsetsController(window, window.decorView)
        val before = bars.isAppearanceLightStatusBars
        bars.isAppearanceLightStatusBars = false
        onDispose { bars.isAppearanceLightStatusBars = before }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ViewerBars(
    photo: Photo, alpha: () -> Float, onBack: () -> Unit, onDetails: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit,
) {
    val context = LocalContext.current
    val days = rememberDays()
    val shown by remember { derivedStateOf { alpha() > 0.01f } }
    if (!shown) return
    CompositionLocalProvider(LocalContentColor provides Color.White) {
        Box(Modifier.fillMaxSize().graphicsLayer { this.alpha = alpha() }) {
            TopAppBar(
                title = {
                    Column {
                        Text(days.day(photo.day(ZoneId.systemDefault())), style = MaterialTheme.typography.titleMedium)
                        Text(
                            android.text.format.DateFormat.getTimeFormat(context).format(Date(photo.date)),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                },
                navigationIcon = { BackButton(onBack) },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Scrim, titleContentColor = Color.White, navigationIconContentColor = Color.White,
                ),
            )
            Row(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Scrim).navigationBarsPadding()
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                ViewerAction(Icons.Outlined.Share, R.string.share) { share(context, listOf(photo)) }
                ViewerAction(Icons.Outlined.Tune, R.string.edit, onEdit)
                ViewerAction(Icons.Outlined.Info, R.string.info, onDetails)
                ViewerAction(Icons.Outlined.Delete, R.string.delete, onDelete)
            }
        }
    }
}

private val Scrim = Color(0x99000000)

@Composable
private fun ViewerAction(icon: ImageVector, label: Int, onClick: () -> Unit) = Column(
    Modifier.clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button, onClick = onClick)
        .padding(horizontal = 12.dp, vertical = 8.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(4.dp),
) {
    Icon(icon, null)
    Text(stringResource(label), style = MaterialTheme.typography.labelMedium)
}

@Composable
private fun ZoomablePhoto(
    photo: Photo, zoom: ZoomState, pull: Pull, onTap: () -> Unit, onLoaded: () -> Unit, onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val tap by rememberUpdatedState(onTap)
    val dismiss by rememberUpdatedState(onDismiss)
    val current by rememberUpdatedState(zoom)
    val context = LocalContext.current
    val fast = with(LocalDensity.current) { 900.dp.toPx() }
    var moving by remember { mutableStateOf<Job?>(null) }
    val request = remember(photo.uri, photo.modified) { fullRequest(context, photo) }

    Box(
        Modifier.fillMaxSize().onSizeChanged { current.size = it.toSize() }
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { tap() },
                    onDoubleTap = { at ->
                        moving?.cancel()
                        moving = scope.launch {
                            Animatable(current.scale).animateTo(if (current.zoomed) 1f else 2.5f, tween(280, easing = Motion.Standard)) {
                                current.zoomTo(value, at)
                            }
                        }
                    },
                )
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    moving?.cancel()
                    val z = current
                    z.size = size.toSize()
                    val speed = VelocityTracker().apply { addPointerInputChange(down) }
                    var travelled = Offset.Zero
                    var pulling = false
                    var decided = z.zoomed
                    var pinched = false
                    do {
                        val event = awaitPointerEvent()
                        val fingers = event.changes.count { it.pressed }
                        if (fingers > 1 && !pulling) {
                            pinched = true
                            decided = true
                            z.zoomTo(z.scale * event.calculateZoom(), event.calculateCentroid())
                            z.offset = z.clamp(z.offset + event.calculatePan())
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        } else if (fingers == 1) {
                            val change = event.changes.first { it.pressed }
                            speed.addPointerInputChange(change)
                            val move = change.positionChange()
                            if (!decided) {
                                travelled += move
                                if (travelled.getDistance() > viewConfiguration.touchSlop) {
                                    decided = true
                                    // Sideways belongs to the pager, up and down closes the photo.
                                    pulling = !change.isConsumed && abs(travelled.y) > abs(travelled.x) * 1.2f
                                }
                            }
                            if (pulling) {
                                change.consume()
                                scope.launch { pull.offset.snapTo(pull.offset.value + move) }
                            } else if (z.zoomed) {
                                z.offset = z.clamp(z.offset + move)
                                change.consume()
                            }
                        }
                    } while (event.changes.any { it.pressed })

                    val v = speed.calculateVelocity()
                    if (pulling) {
                        val y = pull.offset.value.y
                        if (abs(y) > size.height * 0.12f || (abs(v.y) > fast && v.y * y > 0)) dismiss()
                        else scope.launch { pull.offset.animateTo(Offset.Zero, spring(stiffness = 500f), Offset(v.x, v.y)) }
                    } else if (z.zoomed && !pinched) {
                        moving = scope.launch { z.glide(v) }
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        val placed = Modifier.fillMaxSize().graphicsLayer {
            scaleX = zoom.scale
            scaleY = zoom.scale
            translationX = zoom.offset.x
            translationY = zoom.offset.y
        }
        AsyncImage(
            request, contentDescription = photo.name, contentScale = ContentScale.Fit, modifier = placed,
            onState = { if (it is AsyncImagePainter.State.Success || it is AsyncImagePainter.State.Error) onLoaded() },
        )
        if (zoom.scale > 1.6f) {
            // Closer in, read the photo again with more detail and lay it on top.
            val sharp = remember(photo.uri, photo.modified) {
                ImageRequest.Builder(context).data(photo.uri).memoryCacheKey("sharp:${photo.uri}:${photo.modified}")
                    .size(4096).precision(Precision.INEXACT).build()
            }
            AsyncImage(sharp, contentDescription = null, contentScale = ContentScale.Fit, modifier = placed)
        }
    }
}

/** Keeps a zoomed photo sliding after a flick. */
private suspend fun ZoomState.glide(v: Velocity) {
    Animatable(offset, Offset.VectorConverter).animateDecay(Offset(v.x, v.y), exponentialDecay(frictionMultiplier = 1.6f)) {
        offset = clamp(value)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DetailsSheet(vm: GalleryViewModel, photo: Photo, onClose: () -> Unit, onPerson: (Long) -> Unit) {
    val context = LocalContext.current
    val people by vm.people.collectAsStateWithLifecycle()
    val here = remember(people, photo) { people.filter { photo.id in it.faces } }
    var naming by remember { mutableStateOf<PersonUi?>(null) }
    ModalBottomSheet(onClose) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(photo.name, style = MaterialTheme.typography.titleMedium)
            val date = java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.LONG, java.text.DateFormat.SHORT)
            val lines = listOfNotNull(
                date.format(Date(photo.date)),
                photo.path.trimEnd('/').ifEmpty { null },
                (if (photo.width > 0) "${photo.width} × ${photo.height}  ·  " else "") +
                    Formatter.formatShortFileSize(context, photo.size),
            )
            for (line in lines) {
                Text(
                    line, style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (here.isNotEmpty()) {
                Text(
                    stringResource(R.string.people_in_photo), style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(top = 24.dp, bottom = 4.dp),
                )
                for (person in here) {
                    Row(
                        Modifier.fillMaxWidth().clickable {
                            if (person.name == null) naming = person else onPerson(person.id)
                        }.padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        FaceCircle(FaceThumb(photo.thumb, person.faces.getValue(photo.id)[0]), 48.dp)
                        Text(
                            person.name ?: stringResource(R.string.add_name),
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (person.name == null) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }
    }
    naming?.let { NameDialog(it, people, vm) { naming = null } }
}
