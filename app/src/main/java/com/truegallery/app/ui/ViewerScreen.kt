package com.truegallery.app.ui

import android.text.format.Formatter
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.size.Precision
import com.truegallery.app.R
import com.truegallery.app.data.Photo
import java.time.Instant
import java.time.ZoneId
import java.util.Date
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ViewerScreen(vm: GalleryViewModel, source: String, photoId: Long, onBack: () -> Unit, onPerson: (Long) -> Unit) {
    val flow = remember(source) { vm.source(source) }
    val latest by flow.collectAsStateWithLifecycle(null)
    // A running search briefly has no result; keep showing the photo that is open.
    var photos by remember { mutableStateOf<List<Photo>?>(null) }
    LaunchedEffect(latest) { latest?.let { photos = it } }
    val list = photos ?: return Box(Modifier.fillMaxSize().background(Color.Black))
    if (list.isEmpty()) {
        LaunchedEffect(Unit) { onBack() }
        return
    }

    LightSystemIcons()
    val context = LocalContext.current
    var bars by rememberSaveable { mutableStateOf(true) }
    var details by remember { mutableStateOf(false) }
    var zoomed by remember { mutableStateOf(false) }
    val pager = rememberPagerState(list.indexOfFirst { it.id == photoId }.coerceAtLeast(0)) { photos.orEmpty().size }
    val current = list[pager.currentPage.coerceIn(list.indices)]
    val trash = rememberTrash {}

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        HorizontalPager(
            pager, key = { photos.orEmpty().getOrNull(it)?.id ?: it },
            userScrollEnabled = !zoomed, pageSpacing = 16.dp, modifier = Modifier.fillMaxSize(),
        ) { page ->
            list.getOrNull(page)?.let { photo ->
                ZoomablePhoto(
                    photo, active = page == pager.settledPage,
                    onTap = { bars = !bars }, onZoomed = { if (page == pager.settledPage) zoomed = it },
                )
            }
        }
        CompositionLocalProvider(LocalContentColor provides Color.White) {
            AnimatedVisibility(bars, Modifier.align(Alignment.TopCenter), enter = fadeIn(), exit = fadeOut()) {
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                dayLabel(Instant.ofEpochMilli(current.date).atZone(ZoneId.systemDefault()).toLocalDate()),
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                android.text.format.DateFormat.getTimeFormat(context).format(Date(current.date)),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    },
                    navigationIcon = { BackButton(onBack) },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Scrim, titleContentColor = Color.White,
                        navigationIconContentColor = Color.White,
                    ),
                )
            }
            AnimatedVisibility(bars, Modifier.align(Alignment.BottomCenter), enter = fadeIn(), exit = fadeOut()) {
                Row(
                    Modifier.fillMaxWidth().background(Scrim).navigationBarsPadding().padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    ViewerAction(Icons.Outlined.Share, stringResource(R.string.share)) { share(context, listOf(current)) }
                    ViewerAction(Icons.Outlined.Info, stringResource(R.string.info)) { details = true }
                    ViewerAction(Icons.Outlined.Delete, stringResource(R.string.delete)) { trash(listOf(current)) }
                }
            }
        }
    }
    if (details) DetailsSheet(vm, current, { details = false }, onPerson)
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

private val Scrim = Color(0x99000000)

@Composable
private fun ViewerAction(icon: ImageVector, label: String, onClick: () -> Unit) =
    IconButton(onClick) { Icon(icon, label) }

@Composable
private fun ZoomablePhoto(photo: Photo, active: Boolean, onTap: () -> Unit, onZoomed: (Boolean) -> Unit) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var size by remember { mutableStateOf(Size.Zero) }
    val scope = rememberCoroutineScope()
    val tap by rememberUpdatedState(onTap)
    val zoomedChanged by rememberUpdatedState(onZoomed)

    fun clamp(o: Offset, s: Float): Offset {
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
    LaunchedEffect(active) {
        if (!active) {
            scale = 1f
            offset = Offset.Zero
        }
    }
    LaunchedEffect(scale > 1.01f, active) { if (active) zoomedChanged(scale > 1.01f) }

    val context = LocalContext.current
    val request = remember(photo.uri, photo.modified) {
        ImageRequest.Builder(context).data(photo.uri)
            .memoryCacheKey("full:${photo.uri}:${photo.modified}")
            // The grid's small picture fills in while the full one is being read.
            .placeholderMemoryCacheKey("thumb:${photo.uri}:${photo.modified}")
            .size(3000).precision(Precision.INEXACT).build()
    }
    AsyncImage(
        request, contentDescription = photo.name, contentScale = ContentScale.Fit,
        modifier = Modifier.fillMaxSize().clipToBounds().onSizeChanged { size = it.toSize() }
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { tap() },
                    onDoubleTap = { at ->
                        val from = scale
                        val to = if (scale > 1.01f) 1f else 2.5f
                        scope.launch { Animatable(from).animateTo(to) { zoomTo(value, at) } }
                    },
                )
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        val fingers = event.changes.count { it.pressed }
                        // One finger on an unzoomed photo belongs to the pager.
                        if (fingers > 1 || (fingers == 1 && scale > 1.01f)) {
                            if (fingers > 1) zoomTo(scale * event.calculateZoom(), event.calculateCentroid())
                            offset = clamp(offset + event.calculatePan(), scale)
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                }
            }
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationX = offset.x
                translationY = offset.y
            },
    )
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
