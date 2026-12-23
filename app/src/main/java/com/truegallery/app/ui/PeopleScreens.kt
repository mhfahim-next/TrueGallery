package com.truegallery.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.Face
import androidx.compose.material.icons.outlined.PersonRemove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.truegallery.app.R
import com.truegallery.app.data.Photo

/** One-off faces are mostly passers-by, so a nameless person needs at least two photos. */
private fun PersonUi.worthShowing() = name != null || photos.size >= 2

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PeopleScreen(vm: GalleryViewModel, outer: PaddingValues, onOpen: (Long) -> Unit) {
    val on by vm.facesOn.collectAsStateWithLifecycle()
    val people by vm.people.collectAsStateWithLifecycle()
    val progress by vm.progress.collectAsStateWithLifecycle()
    var menu by remember { mutableStateOf(false) }
    var showHidden by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val shown = remember(people, showHidden) { people.filter { it.worthShowing() && (showHidden || !it.hidden) } }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.tab_people)) },
                actions = {
                    if (on) {
                        IconButton({ menu = true }) { Icon(Icons.Filled.MoreVert, stringResource(R.string.more)) }
                        DropdownMenu(menu, { menu = false }) {
                            DropdownMenuItem(
                                { Text(stringResource(if (showHidden) R.string.hide_hidden else R.string.show_hidden)) },
                                { menu = false; showHidden = !showHidden },
                            )
                            DropdownMenuItem(
                                { Text(stringResource(R.string.delete_faces), color = MaterialTheme.colorScheme.error) },
                                { menu = false; confirmDelete = true },
                            )
                        }
                    }
                },
            )
        },
    ) { inner ->
        val padding = inner + outer
        when {
            !on -> Message(
                Icons.Outlined.Face, stringResource(R.string.people_intro_body),
                title = stringResource(R.string.people_intro_title),
                button = stringResource(R.string.people_intro_button), padding = padding, onClick = vm::turnOnFaces,
            )
            shown.isEmpty() -> Column(Modifier.padding(padding)) {
                ScanBanner(progress)
                Message(
                    Icons.Outlined.Face,
                    stringResource(if (progress != null) R.string.people_scanning else R.string.people_empty),
                )
            }
            else -> LazyVerticalGrid(
                GridCells.Adaptive(104.dp), contentPadding = padding,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.padding(horizontal = 16.dp),
            ) {
                item(span = { GridItemSpan(maxLineSpan) }) { ScanBanner(progress) }
                items(shown, key = { it.id }) { PersonTile(it) { onOpen(it.id) } }
            }
        }
    }
    if (confirmDelete) {
        Confirm(
            stringResource(R.string.delete_faces_body), stringResource(R.string.delete), { confirmDelete = false },
            title = stringResource(R.string.delete_faces), onYes = vm::deleteFaceData,
        )
    }
}

@Composable
private fun PersonTile(person: PersonUi, onClick: () -> Unit) {
    Column(
        Modifier.clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(8.dp)
            .alpha(if (person.hidden) 0.5f else 1f),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        FaceCircle(person.cover, 96.dp, Modifier.aspectRatio(1f))
        Text(
            person.name ?: stringResource(R.string.add_name),
            style = MaterialTheme.typography.titleSmall, maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            color = if (person.name == null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(top = 8.dp),
        )
        Text(
            pluralStringResource(R.plurals.photo_count, person.photos.size, person.photos.size),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PersonScreen(vm: GalleryViewModel, personId: Long, onBack: () -> Unit, onOpen: (Photo, GridHandle) -> Unit, onMerged: (Long) -> Unit) {
    val people by vm.people.collectAsStateWithLifecycle()
    val columns by vm.columns.collectAsStateWithLifecycle()
    val person = people.find { it.id == personId }
    var selected by remember { mutableStateOf(emptySet<Long>()) }
    var menu by remember { mutableStateOf(false) }
    var naming by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf(false) }
    var mergeInto by remember { mutableStateOf<PersonUi?>(null) }
    BackHandler(selected.isNotEmpty() && LocalInFront.current) { selected = emptySet() }

    Scaffold(
        topBar = {
            if (selected.isNotEmpty() && person != null) {
                SelectionBar(person.photos, selected, { selected = it }) {
                    IconButton({
                        vm.notThisPerson(selected.flatMap { person.faces[it].orEmpty() }.map { it.id }, personId)
                        selected = emptySet()
                    }) { Icon(Icons.Outlined.PersonRemove, stringResource(R.string.not_person)) }
                }
            } else {
                TopAppBar(
                    title = {},
                    navigationIcon = { BackButton(onBack) },
                    actions = {
                        if (person != null) {
                            IconButton({ menu = true }) { Icon(Icons.Filled.MoreVert, stringResource(R.string.more)) }
                            DropdownMenu(menu, { menu = false }) {
                                DropdownMenuItem(
                                    { Text(stringResource(if (person.name == null) R.string.add_name else R.string.edit_name)) },
                                    { menu = false; naming = true },
                                )
                                DropdownMenuItem({ Text(stringResource(R.string.merge)) }, { menu = false; picking = true })
                                DropdownMenuItem(
                                    { Text(stringResource(if (person.hidden) R.string.unhide_person else R.string.hide_person)) },
                                    {
                                        menu = false
                                        vm.setHidden(personId, !person.hidden)
                                        if (!person.hidden) onBack()
                                    },
                                )
                            }
                        }
                    },
                )
            }
        },
    ) { padding ->
        if (person != null) {
            PhotoGrid(
                person.photos, columns, vm::setColumns, selected, { selected = it }, onOpen, padding = padding,
                header = {
                    Row(
                        Modifier.fillMaxWidth().clickable { naming = true }.padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        FaceCircle(person.cover, 80.dp)
                        Column {
                            Text(
                                person.name ?: stringResource(R.string.add_name),
                                style = MaterialTheme.typography.headlineSmall,
                                color = if (person.name == null) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                pluralStringResource(R.plurals.photo_count, person.photos.size, person.photos.size),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
            )
        }
    }
    if (person == null) return
    if (naming) NameDialog(person, people, vm, onMerged) { naming = false }
    if (picking) {
        PersonPicker(people.filter { it.id != personId && it.worthShowing() }, { picking = false }) {
            picking = false
            mergeInto = it
        }
    }
    mergeInto?.let { other ->
        Confirm(stringResource(R.string.merge_confirm), stringResource(R.string.merge_yes), { mergeInto = null }) {
            // Keep whichever of the two already has a name.
            val into = if (other.name == null && person.name != null) person else other
            val from = if (into === other) person else other
            vm.merge(from.id, into.id)
            if (into !== person) onMerged(into.id)
        }
    }
}

/** Asks for a name, offering people who already have one in case this is one of them. */
@Composable
fun NameDialog(
    person: PersonUi, people: List<PersonUi>, vm: GalleryViewModel, onMerged: (Long) -> Unit = {}, onClose: () -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(person.name.orEmpty()) }
    val focus = remember { FocusRequester() }
    val others = people.filter {
        it.id != person.id && it.name != null && person.name == null && it.name.contains(name.trim(), ignoreCase = true)
    }
    val save = {
        vm.rename(person.id, name)
        onClose()
    }
    LaunchedEffect(Unit) { focus.requestFocus() }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(if (person.name == null) R.string.add_name else R.string.edit_name)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                OutlinedTextField(
                    name, { name = it }, label = { Text(stringResource(R.string.name_hint)) }, singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions { save() },
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                )
                if (others.isNotEmpty()) {
                    Text(stringResource(R.string.same_person), style = MaterialTheme.typography.bodyMedium)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(others, key = { it.id }) { other ->
                            Column(
                                Modifier.clickable {
                                    vm.merge(person.id, other.id)
                                    onClose()
                                    onMerged(other.id)
                                },
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                FaceCircle(other.cover, 56.dp)
                                Text(other.name.orEmpty(), style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(save) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onClose) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun PersonPicker(people: List<PersonUi>, onClose: () -> Unit, onPick: (PersonUi) -> Unit) = AlertDialog(
    onDismissRequest = onClose,
    title = { Text(stringResource(R.string.merge_title)) },
    text = {
        LazyVerticalGrid(GridCells.Fixed(3), Modifier.heightIn(max = 400.dp)) {
            items(people, key = { it.id }) { PersonTile(it) { onPick(it) } }
        }
    },
    confirmButton = { TextButton(onClose) { Text(stringResource(R.string.cancel)) } },
)

@Composable
private fun Confirm(body: String, yes: String, onClose: () -> Unit, title: String? = null, onYes: () -> Unit) = AlertDialog(
    onDismissRequest = onClose,
    title = title?.let { { Text(it) } },
    text = { Text(body) },
    confirmButton = {
        TextButton({ onClose(); onYes() }) { Text(yes, color = MaterialTheme.colorScheme.error) }
    },
    dismissButton = { TextButton(onClose) { Text(stringResource(R.string.cancel)) } },
)
