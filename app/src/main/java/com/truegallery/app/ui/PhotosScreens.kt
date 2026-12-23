package com.truegallery.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.truegallery.app.R
import com.truegallery.app.data.Access
import com.truegallery.app.data.Photo

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PhotosScreen(vm: GalleryViewModel, outer: PaddingValues, onAskAccess: () -> Unit, onOpen: (Photo, GridHandle) -> Unit) {
    val photos by vm.photos.collectAsStateWithLifecycle()
    val access by vm.access.collectAsStateWithLifecycle()
    GridScreen(vm, photos, stringResource(R.string.app_name), outer, onOpen, header = if (access != Access.Partial) null else {
        {
            Row(
                Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.secondaryContainer)
                    .padding(start = 16.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(R.string.partial_body), Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
                TextButton(onAskAccess) { Text(stringResource(R.string.partial_button)) }
            }
        }
    })
}

/** A titled grid of photos with selection. Shared by the Photos tab and single folders. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GridScreen(
    vm: GalleryViewModel,
    photos: List<Photo>?,
    title: String,
    outer: PaddingValues,
    onOpen: (Photo, GridHandle) -> Unit,
    onBack: (() -> Unit)? = null,
    header: (@Composable () -> Unit)? = null,
) {
    val columns by vm.columns.collectAsStateWithLifecycle()
    var selected by remember { mutableStateOf(emptySet<Long>()) }
    BackHandler(selected.isNotEmpty() && LocalInFront.current) { selected = emptySet() }
    Scaffold(
        topBar = {
            if (selected.isNotEmpty()) SelectionBar(photos.orEmpty(), selected, { selected = it })
            else TopAppBar(title = { OneLine(title) }, navigationIcon = { if (onBack != null) BackButton(onBack) })
        },
    ) { inner ->
        val padding = inner + outer
        when {
            photos == null -> Unit // the first load takes a moment; an empty message would flash
            photos.isEmpty() ->
                Column(Modifier.padding(padding)) {
                    header?.invoke()
                    Message(Icons.Outlined.PhotoLibrary, stringResource(R.string.empty_photos))
                }
            else -> PhotoGrid(
                photos, columns, vm::setColumns, selected, { selected = it }, onOpen,
                padding = padding, header = header,
            )
        }
    }
}

/** Room for this screen's top bar plus the app's bottom bar. */
operator fun PaddingValues.plus(outer: PaddingValues) = PaddingValues(
    start = calculateStartPadding(LayoutDirection.Ltr),
    end = calculateEndPadding(LayoutDirection.Ltr),
    top = calculateTopPadding(),
    bottom = maxOf(calculateBottomPadding(), outer.calculateBottomPadding()),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FoldersScreen(vm: GalleryViewModel, outer: PaddingValues, onOpen: (Long) -> Unit) {
    val folders by vm.folders.collectAsStateWithLifecycle()
    val photos by vm.photos.collectAsStateWithLifecycle()
    Scaffold(topBar = { TopAppBar(title = { Text(stringResource(R.string.tab_folders)) }) }) { inner ->
        val padding = inner + outer
        if (photos?.isEmpty() == true) {
            Message(Icons.Outlined.PhotoLibrary, stringResource(R.string.empty_photos), padding = padding)
        }
        LazyVerticalGrid(
            GridCells.Adaptive(156.dp),
            contentPadding = padding + PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
            modifier = Modifier.padding(horizontal = 16.dp),
        ) {
            items(folders, key = { it.id }) { folder ->
                Column(Modifier.clip(RoundedCornerShape(16.dp)).clickable { onOpen(folder.id) }) {
                    AsyncImage(
                        folder.cover.thumb, contentDescription = null, contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                    )
                    Text(
                        folder.name, style = MaterialTheme.typography.titleSmall, maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = 4.dp, top = 8.dp),
                    )
                    Text(
                        pluralStringResource(R.plurals.photo_count, folder.count, folder.count),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 4.dp, bottom = 4.dp),
                    )
                }
            }
        }
    }
}
