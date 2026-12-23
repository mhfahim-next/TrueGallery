package com.truegallery.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.ImageSearch
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.truegallery.app.R
import com.truegallery.app.data.Photo
import com.truegallery.app.search.Query

@Composable
fun SearchScreen(
    vm: GalleryViewModel, outer: PaddingValues,
    onOpen: (Photo, GridHandle) -> Unit, onPerson: (Long) -> Unit, onFolder: (Long) -> Unit,
) {
    val text by vm.searchText.collectAsStateWithLifecycle()
    val result by vm.search.collectAsStateWithLifecycle()
    val columns by vm.columns.collectAsStateWithLifecycle()
    val progress by vm.progress.collectAsStateWithLifecycle()
    var selected by remember(text) { mutableStateOf(emptySet<Long>()) }
    val focus = LocalFocusManager.current
    BackHandler(text.isNotEmpty() && LocalInFront.current) { vm.searchText.value = "" }
    BackHandler(selected.isNotEmpty() && LocalInFront.current) { selected = emptySet() }

    Scaffold(
        topBar = {
            if (selected.isNotEmpty()) {
                SelectionBar(result?.photos.orEmpty(), selected, { selected = it })
            } else {
                TextField(
                    text, { vm.searchText.value = it }, singleLine = true, shape = CircleShape,
                    placeholder = { Text(stringResource(R.string.search_hint)) },
                    leadingIcon = { Icon(Icons.Outlined.Search, null) },
                    trailingIcon = {
                        if (text.isNotEmpty()) {
                            IconButton({ vm.searchText.value = "" }) {
                                Icon(Icons.Filled.Close, stringResource(R.string.search_clear))
                            }
                        }
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions { focus.clearFocus() },
                    colors = TextFieldDefaults.colors(
                        focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ),
                    modifier = Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
        },
    ) { inner ->
        val padding = inner + outer
        val r = result
        when {
            text.isBlank() -> Categories(vm, padding)
            r == null || r.text != text && r.photos.isEmpty() -> Unit // still looking
            r.photos.isEmpty() && r.people.isEmpty() && r.folders.isEmpty() -> Column(Modifier.padding(padding)) {
                ScanBanner(progress)
                val query = r.query
                Message(
                    Icons.Outlined.ImageSearch,
                    when {
                        r.failed -> stringResource(R.string.search_failed)
                        query is Query.NotUnderstood ->
                            stringResource(R.string.search_unknown, query.words.joinToString(" "))
                        else -> stringResource(R.string.search_none)
                    },
                )
            }
            else -> PhotoGrid(
                r.photos, columns, vm::setColumns, selected, { selected = it },
                onOpen = { photo, grid -> focus.clearFocus(); onOpen(photo, grid) },
                byDate = false, padding = padding, header = { ResultHeader(r, onPerson, onFolder) },
            )
        }
    }
}

@Composable
private fun ResultHeader(result: SearchResult, onPerson: (Long) -> Unit, onFolder: (Long) -> Unit) =
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        if (result.people.isNotEmpty() || result.folders.isNotEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(result.people, key = { "p${it.id}" }) {
                    AssistChip(
                        { onPerson(it.id) }, { Text(it.name.orEmpty()) }, leadingIcon = { FaceCircle(it.cover, 24.dp) },
                    )
                }
                items(result.folders, key = { "f${it.id}" }) {
                    AssistChip({ onFolder(it.id) }, { Text(it.name) }, leadingIcon = { Icon(Icons.Outlined.Folder, null) })
                }
            }
        }
        Text(
            pluralStringResource(R.plurals.photo_count, result.photos.size, result.photos.size),
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        )
        val left = (result.query as? Query.Free)?.unknown.orEmpty()
        if (left.isNotEmpty()) {
            Text(
                stringResource(R.string.search_partly, left.joinToString(" ")),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }
    }

/** What the app already found, so the search tab is useful before typing anything. */
@Composable
private fun Categories(vm: GalleryViewModel, padding: PaddingValues) {
    val categories by vm.categories.collectAsStateWithLifecycle()
    val progress by vm.progress.collectAsStateWithLifecycle()
    val bangla = LocalConfiguration.current.locales[0].language == "bn"
    if (categories.isEmpty()) {
        Column(Modifier.padding(padding)) {
            ScanBanner(progress)
            Message(Icons.Outlined.ImageSearch, stringResource(R.string.search_preparing))
        }
        return
    }
    LazyVerticalGrid(
        GridCells.Adaptive(156.dp), contentPadding = padding,
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column {
                ScanBanner(progress)
                Text(
                    stringResource(R.string.search_browse), style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
        items(categories, key = { it.concept.id }) { c ->
            val label = if (bangla) c.concept.bn else c.concept.en
            Box(
                Modifier.fillMaxWidth().aspectRatio(1.4f).clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .clickable { vm.searchText.value = label },
            ) {
                AsyncImage(c.cover.thumb, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                Column(
                    Modifier.align(Alignment.BottomStart).fillMaxWidth()
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xB3000000))))
                        .padding(start = 12.dp, end = 12.dp, top = 32.dp, bottom = 8.dp),
                ) {
                    Text(label, style = MaterialTheme.typography.titleSmall, color = Color.White)
                    Text(
                        pluralStringResource(R.plurals.photo_count, c.count, c.count),
                        style = MaterialTheme.typography.bodySmall, color = Color.White,
                    )
                }
            }
        }
    }
}
