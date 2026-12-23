package com.truegallery.app.ui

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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.truegallery.app.R
import com.truegallery.app.data.Photo
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DecimalStyle
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private sealed interface Cell {
    class Day(val date: LocalDate) : Cell
    class Picture(val photo: Photo) : Cell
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
    onOpen: (Photo) -> Unit,
    modifier: Modifier = Modifier,
    byDate: Boolean = true,
    padding: PaddingValues = PaddingValues(0.dp),
    state: LazyGridState = rememberLazyGridState(),
    header: (@Composable () -> Unit)? = null,
) {
    val cells = remember(photos, byDate) {
        val zone = ZoneId.systemDefault()
        var last: LocalDate? = null
        buildList {
            for (p in photos) {
                val day = p.day(zone)
                if (byDate && day != last) add(Cell.Day(day))
                last = day
                add(Cell.Picture(p))
            }
        }
    }
    val haptics = LocalHapticFeedback.current
    val currentColumns by rememberUpdatedState(columns)

    Box(modifier.fillMaxSize()) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            state = state,
            contentPadding = padding,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.fillMaxSize().pointerInput(Unit) {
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
                        dayLabel(cell.date),
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.padding(start = 16.dp, top = 20.dp, bottom = 8.dp)
                            .semantics { heading() },
                    )
                    is Cell.Picture -> {
                        val id = cell.photo.id
                        PhotoCell(
                            cell.photo, id in selected, selecting = selected.isNotEmpty(),
                            Modifier.combinedClickable(
                                onClick = {
                                    if (selected.isEmpty()) onOpen(cell.photo)
                                    else onSelected(if (id in selected) selected - id else selected + id)
                                },
                                onLongClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onSelected(selected + id)
                                },
                            ),
                        )
                    }
                }
            }
        }
        if (byDate) {
            FastScroller(state, padding, cells.size) { index ->
                val offset = if (header != null) 1 else 0
                when (val c = cells.getOrNull((index - offset).coerceIn(0, cells.lastIndex.coerceAtLeast(0)))) {
                    is Cell.Day -> c.date
                    is Cell.Picture -> c.photo.day(ZoneId.systemDefault())
                    null -> null
                }
            }
        }
    }
}

@Composable
private fun PhotoCell(photo: Photo, selected: Boolean, selecting: Boolean, modifier: Modifier) {
    val inset by animateDpAsState(if (selected) 10.dp else 0.dp, label = "selected")
    val label = dayLabel(photo.day(ZoneId.systemDefault())) + ", " + photo.name
    Box(
        Modifier.aspectRatio(1f).background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .then(modifier)
            .semantics {
                contentDescription = label
                if (selecting) this.selected = selected
            },
    ) {
        AsyncImage(
            photo.thumb, contentDescription = null, contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().padding(inset).clip(RoundedCornerShape(inset)),
        )
        if (selected) {
            Icon(
                Icons.Filled.CheckCircle, null, tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(4.dp).size(24.dp)
                    .background(MaterialTheme.colorScheme.surface, CircleShape),
            )
        }
    }
}

/** A handle on the right edge for jumping through years of photos. */
@Composable
private fun FastScroller(state: LazyGridState, padding: PaddingValues, count: Int, dateAt: (Int) -> LocalDate?) {
    var dragging by remember { mutableStateOf(false) }
    var dragTo by remember { mutableFloatStateOf(0f) }
    var visible by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val fraction by remember(count) {
        derivedStateOf {
            val info = state.layoutInfo
            val range = info.totalItemsCount - info.visibleItemsInfo.size
            if (range <= 0) 0f else (state.firstVisibleItemIndex / range.toFloat()).coerceIn(0f, 1f)
        }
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
            val handle = 48.dp
            val track = with(LocalDensity.current) { (maxHeight - handle).toPx() }.coerceAtLeast(1f)
            val y = (if (dragging) dragTo else fraction) * track
            Row(
                Modifier.align(Alignment.TopEnd).offset { androidx.compose.ui.unit.IntOffset(0, y.roundToInt()) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (dragging) {
                    dateAt(state.firstVisibleItemIndex)?.let {
                        Surface(
                            color = MaterialTheme.colorScheme.primary, shape = CircleShape,
                            modifier = Modifier.padding(end = 16.dp),
                        ) {
                            Text(
                                monthLabel(it), style = MaterialTheme.typography.labelLarge,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            )
                        }
                    }
                }
                Box(
                    Modifier.size(width = 32.dp, height = handle).pointerInput(track, count) {
                        detectVerticalDragGestures(
                            onDragStart = { dragTo = fraction; dragging = true },
                            onDragEnd = { dragging = false },
                            onDragCancel = { dragging = false },
                        ) { change, amount ->
                            change.consume()
                            dragTo = (dragTo + amount / track).coerceIn(0f, 1f)
                            scope.launch { state.scrollToItem((dragTo * (state.layoutInfo.totalItemsCount - 1)).roundToInt().coerceAtLeast(0)) }
                        }
                    },
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    Box(
                        Modifier.padding(end = 4.dp).width(6.dp).fillMaxHeight()
                            .background(MaterialTheme.colorScheme.primary, CircleShape),
                    )
                }
            }
        }
    }
}

@Composable
private fun formatter(skeleton: String): DateTimeFormatter {
    val locale = LocalConfiguration.current.locales[0]
    return remember(locale, skeleton) {
        DateTimeFormatter.ofPattern(android.text.format.DateFormat.getBestDateTimePattern(locale, skeleton), locale)
            .withDecimalStyle(DecimalStyle.of(locale))
    }
}

@Composable
fun dayLabel(date: LocalDate): String {
    val today = LocalDate.now()
    return when {
        date == today -> stringResource(R.string.today)
        date == today.minusDays(1) -> stringResource(R.string.yesterday)
        date.year == today.year -> date.format(formatter("EEEdMMMM"))
        else -> date.format(formatter("dMMMMyyyy"))
    }
}

@Composable
private fun monthLabel(date: LocalDate): String = date.format(formatter("MMMMyyyy"))
