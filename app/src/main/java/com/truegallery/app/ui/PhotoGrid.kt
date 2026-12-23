package com.truegallery.app.ui

import android.content.Context
import android.text.format.DateFormat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.layout.LazyLayoutCacheWindow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.truegallery.app.R
import com.truegallery.app.data.Photo
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DecimalStyle
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private sealed interface Cell {
    class Day(val date: LocalDate) : Cell
    class Picture(val photo: Photo) : Cell
}

/** Tells the full-screen viewer where a photo sits in the grid it was opened from. */
class GridHandle(private val state: LazyGridState) {
    internal var origin = Offset.Zero
    internal var indexOf: (Long) -> Int = { -1 }

    fun boundsOf(photoId: Long): Rect? {
        val info = state.layoutInfo
        val item = info.visibleItemsInfo.find { it.key == photoId } ?: return null
        // Item positions start after the top padding, which is what viewportStartOffset measures.
        val at = origin + Offset(item.offset.x.toFloat(), (item.offset.y - info.viewportStartOffset).toFloat())
        return Rect(at, Size(item.size.width.toFloat(), item.size.height.toFloat()))
    }

    /** Scrolls, if needed, until the whole cell shows between the bars. */
    suspend fun reveal(photoId: Long) {
        val info = state.layoutInfo
        val item = info.visibleItemsInfo.find { it.key == photoId }
        val end = info.viewportEndOffset - info.afterContentPadding
        if (item != null && item.offset.y >= 0 && item.offset.y + item.size.height <= end) return
        val index = indexOf(photoId)
        if (index >= 0) state.scrollToItem(index, -(end / 3))
    }
}

/** Photos in a grid; pinch to change how many fit in a row, long-press to start selecting. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PhotoGrid(
    photos: List<Photo>,
    columns: Int,
    onColumns: (Int) -> Unit,
    selected: Set<Long>,
    onSelected: (Set<Long>) -> Unit,
    onOpen: (Photo, GridHandle) -> Unit,
    modifier: Modifier = Modifier,
    byDate: Boolean = true,
    padding: PaddingValues = PaddingValues(0.dp),
    header: (@Composable () -> Unit)? = null,
) {
    // Prepares a screenful ahead, so photos are usually ready before they scroll into view.
    val state = rememberLazyGridState(cacheWindow = remember { LazyLayoutCacheWindow(aheadFraction = 1f, behindFraction = 0.5f) })
    val handle = remember(state) { GridHandle(state) }
    val zone = remember { ZoneId.systemDefault() }
    val cells = remember(photos, byDate) {
        var last: LocalDate? = null
        buildList(photos.size + photos.size / 8) {
            for (p in photos) {
                if (byDate) {
                    val day = p.day(zone)
                    if (day != last) add(Cell.Day(day))
                    last = day
                }
                add(Cell.Picture(p))
            }
        }
    }
    val headers = if (header != null) 1 else 0
    SideEffect {
        handle.indexOf = { id ->
            cells.indexOfFirst { it is Cell.Picture && it.photo.id == id }.let { if (it < 0) it else it + headers }
        }
    }
    val haptics = LocalHapticFeedback.current
    val currentColumns by rememberUpdatedState(columns)
    val currentSelection by rememberUpdatedState(selected)
    val open by rememberUpdatedState(onOpen)
    val select by rememberUpdatedState(onSelected)
    val days = rememberDays()
    val viewer = LocalViewer.current

    Box(modifier.fillMaxSize()) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            state = state,
            contentPadding = padding,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.fillMaxSize().onGloballyPositioned { handle.origin = it.positionInRoot() }.pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    var zoom = 1f
                    do {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (event.changes.count { it.pressed } > 1) {
                            zoom *= event.calculateZoom()
                            event.changes.forEach { it.consume() }
                            if (zoom > 1.3f && currentColumns > 2) {
                                onColumns(currentColumns - 1)
                                zoom = 1f
                            } else if (zoom < 0.77f && currentColumns < 7) {
                                onColumns(currentColumns + 1)
                                zoom = 1f
                            }
                        }
                    } while (event.changes.any { it.pressed })
                }
            },
        ) {
            if (header != null) item(key = "header", span = { GridItemSpan(maxLineSpan) }) { header() }
            items(
                cells,
                key = { if (it is Cell.Picture) it.photo.id else "day" + (it as Cell.Day).date.toEpochDay() },
                span = { GridItemSpan(if (it is Cell.Day) maxLineSpan else 1) },
                contentType = { it is Cell.Day },
            ) { cell ->
                when (cell) {
                    is Cell.Day -> Text(
                        days.day(cell.date),
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.animateItem().padding(start = 16.dp, top = 20.dp, bottom = 8.dp)
                            .semantics { heading() },
                    )
                    is Cell.Picture -> {
                        val photo = cell.photo
                        PhotoCell(
                            photo, photo.id in selected, selecting = selected.isNotEmpty(), viewer = viewer,
                            // Only read by screen readers, so nothing is formatted while scrolling.
                            label = { days.day(photo.day(zone)) + ", " + photo.name },
                            modifier = Modifier.animateItem().combinedClickable(
                                onClick = {
                                    val s = currentSelection
                                    if (s.isEmpty()) open(photo, handle)
                                    else select(if (photo.id in s) s - photo.id else s + photo.id)
                                },
                                onLongClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    select(currentSelection + photo.id)
                                },
                            ),
                        )
                    }
                }
            }
        }
        if (byDate) {
            FastScroller(state, padding, cells.size) { index ->
                when (val c = cells.getOrNull((index - headers).coerceIn(0, cells.lastIndex.coerceAtLeast(0)))) {
                    is Cell.Day -> days.month(c.date)
                    is Cell.Picture -> days.month(c.photo.day(zone))
                    null -> ""
                }
            }
        }
    }
}

@Composable
private fun PhotoCell(
    photo: Photo, selected: Boolean, selecting: Boolean, viewer: ViewerState, label: () -> String, modifier: Modifier,
) {
    val empty = MaterialTheme.colorScheme.surfaceContainerHigh
    Box(
        modifier.aspectRatio(1f).semantics {
            contentDescription = label()
            if (selecting) this.selected = selected
        }.drawWithContent {
            // While the photo is flying to or from the viewer its place in the grid is empty.
            if (viewer.flying != photo.id) {
                drawRect(empty)
                drawContent()
            }
        },
    ) {
        if (selecting) {
            val inset by animateDpAsState(if (selected) 12.dp else 0.dp, label = "selected")
            Thumbnail(photo, Modifier.fillMaxSize().padding(inset).clip(RoundedCornerShape(inset)))
            if (selected) {
                Icon(
                    Icons.Filled.CheckCircle, null, tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(4.dp).size(24.dp)
                        .background(MaterialTheme.colorScheme.surface, CircleShape),
                )
            }
        } else {
            Thumbnail(photo, Modifier.fillMaxSize())
        }
    }
}

@Composable
private fun Thumbnail(photo: Photo, modifier: Modifier) =
    AsyncImage(photo.thumb, contentDescription = null, contentScale = ContentScale.Crop, modifier = modifier)

/** A handle on the right edge for jumping through years of photos. */
@Composable
private fun FastScroller(state: LazyGridState, padding: PaddingValues, count: Int, labelAt: (Int) -> String) {
    var dragging by remember { mutableStateOf(false) }
    var dragTo by remember { mutableFloatStateOf(0f) }
    var visible by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    fun fraction(): Float {
        val info = state.layoutInfo
        val range = info.totalItemsCount - info.visibleItemsInfo.size
        return if (range <= 0) 0f else (state.firstVisibleItemIndex / range.toFloat()).coerceIn(0f, 1f)
    }
    val long by remember(count) {
        derivedStateOf { state.layoutInfo.let { it.totalItemsCount > it.visibleItemsInfo.size * 3 } }
    }
    LaunchedEffect(state.isScrollInProgress, dragging) {
        if (state.isScrollInProgress || dragging) visible = true
        else {
            delay(1200)
            visible = false
        }
    }
    AnimatedVisibility(visible && long, enter = fadeIn(), exit = fadeOut()) {
        BoxWithConstraints(
            Modifier.fillMaxSize().padding(
                top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding(),
                end = padding.calculateEndPadding(LocalLayoutDirection.current),
            ),
        ) {
            val handle = 56.dp
            val track = with(LocalDensity.current) { (maxHeight - handle).toPx() }.coerceAtLeast(1f)
            Row(
                // Reading the scroll position here, not while composing, keeps scrolling cheap.
                Modifier.align(Alignment.TopEnd)
                    .offset { IntOffset(0, ((if (dragging) dragTo else fraction()) * track).roundToInt()) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (dragging) {
                    val label by remember(count) { derivedStateOf { labelAt(state.firstVisibleItemIndex) } }
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer, shape = CircleShape,
                        modifier = Modifier.padding(end = 16.dp),
                    ) {
                        Text(
                            label, style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                    }
                }
                Box(
                    Modifier.size(width = 32.dp, height = handle).pointerInput(track, count) {
                        detectVerticalDragGestures(
                            onDragStart = { dragTo = fraction(); dragging = true },
                            onDragEnd = { dragging = false },
                            onDragCancel = { dragging = false },
                        ) { change, amount ->
                            change.consume()
                            dragTo = (dragTo + amount / track).coerceIn(0f, 1f)
                            scope.launch {
                                state.scrollToItem((dragTo * (state.layoutInfo.totalItemsCount - 1)).roundToInt().coerceAtLeast(0))
                            }
                        }
                    },
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    Box(
                        Modifier.padding(end = 4.dp).width(if (dragging) 8.dp else 6.dp).fillMaxHeight()
                            .background(MaterialTheme.colorScheme.primary, CircleShape),
                    )
                }
            }
        }
    }
}

/** Writes dates the way the phone's language does. Setting up a format is slow, so it is done once. */
class Days(context: Context, locale: Locale) {
    private val today = LocalDate.now()
    private val special = mapOf(
        today to context.getString(R.string.today), today.minusDays(1) to context.getString(R.string.yesterday),
    )
    private val thisYear = format(locale, "EEEdMMMM")
    private val otherYear = format(locale, "dMMMMyyyy")
    private val month = format(locale, "MMMMyyyy")

    private fun format(locale: Locale, skeleton: String) =
        DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, skeleton), locale)
            .withDecimalStyle(DecimalStyle.of(locale))

    fun day(d: LocalDate): String = special[d] ?: d.format(if (d.year == today.year) thisYear else otherYear)
    fun month(d: LocalDate): String = d.format(month)
}

@Composable
fun rememberDays(): Days {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val date = LocalDate.now() // made again after midnight, when "today" is another day
    return remember(context, locale, date) { Days(context, locale) }
}
