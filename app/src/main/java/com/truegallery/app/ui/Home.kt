package com.truegallery.app.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Photo
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Face
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Photo
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.truegallery.app.R
import com.truegallery.app.data.Photo
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class Tab(val label: Int, val icon: ImageVector, val active: ImageVector) {
    Photos(R.string.tab_photos, Icons.Outlined.Photo, Icons.Filled.Photo),
    Folders(R.string.tab_folders, Icons.Outlined.Folder, Icons.Filled.Folder),
    People(R.string.tab_people, Icons.Outlined.Face, Icons.Filled.Face),
    Search(R.string.tab_search, Icons.Outlined.Search, Icons.Filled.Search),
}

/** False for screens that are kept ready but are not the one in front; they must ignore Back. */
val LocalInFront = staticCompositionLocalOf { true }

/** Tabs at the bottom, folders and people sliding over them, and the photo viewer above it all. */
@Composable
fun Home(vm: GalleryViewModel, onAskAccess: () -> Unit) {
    val viewer = rememberSaveable(saver = ViewerState.Saver) { ViewerState() }
    var tab by rememberSaveable { mutableStateOf(Tab.Photos) }
    var stack by rememberSaveable(stateSaver = listSaver<List<String>, String>({ it }, { it })) { mutableStateOf(emptyList()) }
    val scope = rememberCoroutineScope()
    fun push(page: String) {
        if (stack.lastOrNull() != page) stack = stack + page
    }
    fun person(id: Long) = push("person:$id")
    fun folder(id: Long) = push("folder:$id")
    fun view(source: String): (Photo, GridHandle) -> Unit = { photo, grid -> viewer.open(source, photo, grid) }

    CompositionLocalProvider(LocalViewer provides viewer) {
        Box(Modifier.fillMaxSize()) {
            val away by animateFloatAsState(if (stack.isEmpty()) 0f else 1f, tween(Motion.MEDIUM, easing = Motion.Standard), label = "away")
            BackHandler(stack.isEmpty() && tab != Tab.Photos) { tab = Tab.Photos }
            Box(
                Modifier.fillMaxSize().graphicsLayer { translationX = -0.08f * size.width * away }
                    .drawWithContent { if (away < 1f) drawContent() }, // fully covered: nothing to draw
            ) {
                Tabs(tab, stack.isEmpty() && !viewer.isOpen, { tab = it }) { t, bars ->
                    when (t) {
                        Tab.Photos -> PhotosScreen(vm, bars, onAskAccess, view(GalleryViewModel.ALL))
                        Tab.Folders -> FoldersScreen(vm, bars, ::folder)
                        Tab.People -> PeopleScreen(vm, bars, ::person)
                        Tab.Search -> SearchScreen(vm, bars, view(GalleryViewModel.SEARCH), ::person, ::folder)
                    }
                }
            }

            var back by remember { mutableFloatStateOf(0f) }
            PredictiveBackHandler(stack.isNotEmpty() && !viewer.isOpen) { progress ->
                try {
                    progress.collect { back = it.progress }
                    stack = stack.dropLast(1)
                    scope.launch { Animatable(back).animateTo(0f, tween(Motion.MEDIUM)) { back = value } }
                } catch (e: CancellationException) {
                    back = 0f
                    throw e
                }
            }
            val saved = rememberSaveableStateHolder()
            AnimatedContent(
                stack, contentKey = { it.size to it.lastOrNull() }, label = "pages",
                transitionSpec = { slide(forward = targetState.size >= initialState.size) },
                modifier = Modifier.fillMaxSize().graphicsLayer {
                    if (back > 0f) {
                        val s = 1 - 0.08f * back
                        scaleX = s
                        scaleY = s
                        translationX = back * 24.dp.toPx()
                        shape = RoundedCornerShape(28.dp * back)
                        clip = true
                    }
                },
            ) { pages ->
                val page = pages.lastOrNull() ?: return@AnimatedContent Box(Modifier.fillMaxSize())
                val id = page.substringAfter(':').toLong()
                val front = pages == stack && !viewer.isOpen
                saved.SaveableStateProvider("${pages.size}/$page") {
                    CompositionLocalProvider(LocalInFront provides front) {
                        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                            if (page.startsWith("folder:")) FolderPage(vm, id, { stack = stack.dropLast(1) }, view(page))
                            else PersonScreen(vm, id, { stack = stack.dropLast(1) }, view(page)) { into ->
                                stack = stack.dropLast(1) + "person:$into"
                            }
                        }
                    }
                }
            }
            Viewer(vm, viewer, ::person)
        }
    }
}

@Composable
private fun FolderPage(vm: GalleryViewModel, id: Long, onBack: () -> Unit, onOpen: (Photo, GridHandle) -> Unit) {
    val folders by vm.folders.collectAsStateWithLifecycle()
    val all by vm.photos.collectAsStateWithLifecycle()
    val photos = remember(all, id) { all?.filter { it.bucketId == id } }
    GridScreen(vm, photos, folders.find { it.id == id }?.name.orEmpty(), PaddingValues(), onOpen, onBack)
}

private fun slide(forward: Boolean): ContentTransform {
    val time = Motion.MEDIUM
    return if (forward) {
        ContentTransform(
            slideInHorizontally(tween(time, easing = Motion.Enter)) { it / 3 } + fadeIn(tween(time / 2)),
            fadeOut(tween(time)), targetContentZIndex = 1f, sizeTransform = null as SizeTransform?,
        )
    } else {
        ContentTransform(
            fadeIn(tween(1)), slideOutHorizontally(tween(time, easing = Motion.Standard)) { it / 3 } + fadeOut(tween(time * 2 / 3)),
            targetContentZIndex = -1f, sizeTransform = null as SizeTransform?,
        )
    }
}

/**
 * Tabs that were visited stay ready, so returning to one is instant and keeps its place. Switching
 * fades through while both slide a little in the direction of the move.
 */
@Composable
private fun Tabs(tab: Tab, inFront: Boolean, onTab: (Tab) -> Unit, content: @Composable (Tab, PaddingValues) -> Unit) {
    var ready by remember { mutableStateOf(setOf(tab)) }
    var shown by remember { mutableStateOf(tab) }
    var leaving by remember { mutableStateOf<Tab?>(null) }
    var direction by remember { mutableIntStateOf(1) }
    val move = remember { Animatable(1f) }
    val focus = LocalFocusManager.current

    LaunchedEffect(tab) {
        if (tab != shown) {
            focus.clearFocus() // the search keyboard should not follow to another tab
            move.snapTo(0f)
            direction = if (tab.ordinal > shown.ordinal) 1 else -1
            leaving = shown
            shown = tab
            ready = ready + tab
            move.animateTo(1f, tween(Motion.MEDIUM, easing = Motion.Standard))
            leaving = null
        }
    }
    LaunchedEffect(Unit) {
        // Prepare the light tabs once the first screen has settled, so the first visit is smooth too.
        delay(1200)
        for (t in listOf(Tab.Folders, Tab.People)) {
            ready = ready + t
            delay(300)
        }
    }

    Scaffold(
        bottomBar = {
            NavigationBar {
                for (t in Tab.entries) {
                    NavigationBarItem(
                        selected = t == tab, onClick = { onTab(t) },
                        icon = { Icon(if (t == tab) t.active else t.icon, null) },
                        label = { Text(stringResource(t.label)) },
                    )
                }
            }
        },
    ) { bars ->
        for (t in Tab.entries) {
            if (t !in ready) continue
            val visible = t == shown || t == leaving
            Box(
                Modifier.fillMaxSize()
                    .layout { measurable, constraints ->
                        val placeable = measurable.measure(constraints)
                        // Not placed means not drawn, not touchable and not read by screen readers.
                        layout(placeable.width, placeable.height) { if (visible) placeable.place(0, 0) }
                    }
                    .graphicsLayer {
                        val p = move.value
                        val slide = 32.dp.toPx() * direction
                        if (t == shown) {
                            alpha = ((p - 0.2f) / 0.6f).coerceIn(0f, 1f)
                            translationX = slide * (1 - p)
                        } else {
                            alpha = (1 - p / 0.35f).coerceIn(0f, 1f)
                            translationX = -slide * p
                        }
                    },
            ) {
                CompositionLocalProvider(LocalInFront provides (inFront && t == tab)) { content(t, bars) }
            }
        }
    }
}
