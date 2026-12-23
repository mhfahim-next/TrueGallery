package com.truegallery.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.truegallery.app.R
import com.truegallery.app.data.Photo
import com.truegallery.app.scan.ScanProgress

@Composable
fun BackButton(onClick: () -> Unit) = IconButton(onClick) {
    Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back))
}

/** Replaces the normal top bar while photos are selected. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SelectionBar(
    photos: List<Photo>,
    selected: Set<Long>,
    onSelected: (Set<Long>) -> Unit,
    extra: @Composable () -> Unit = {},
) {
    val context = LocalContext.current
    val trash = rememberTrash { onSelected(emptySet()) }
    val chosen = remember(photos, selected) { photos.filter { it.id in selected } }
    TopAppBar(
        title = { Text(stringResource(R.string.selected_count, selected.size)) },
        navigationIcon = {
            IconButton({ onSelected(emptySet()) }) { Icon(Icons.Filled.Close, stringResource(R.string.close)) }
        },
        actions = {
            extra()
            IconButton({ share(context, chosen) }) { Icon(Icons.Outlined.Share, stringResource(R.string.share)) }
            IconButton({ trash(chosen) }) { Icon(Icons.Outlined.Delete, stringResource(R.string.delete)) }
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            titleContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        ),
    )
}

@Composable
fun ScanBanner(progress: ScanProgress?, modifier: Modifier = Modifier) {
    // A handful of new photos is done in seconds; a banner would only flicker.
    AnimatedVisibility(progress != null && progress.total > 10, modifier) {
        val p = progress ?: return@AnimatedVisibility
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
            Text(
                stringResource(R.string.scanning, p.done, p.total),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            LinearProgressIndicator(
                progress = { p.done / p.total.toFloat() },
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            )
        }
    }
}

@Composable
fun Message(
    icon: ImageVector,
    body: String,
    modifier: Modifier = Modifier,
    title: String? = null,
    button: String? = null,
    padding: PaddingValues = PaddingValues(0.dp),
    onClick: () -> Unit = {},
) {
    Box(modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
        Column(
            Modifier.widthIn(max = 420.dp).padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Box(
                Modifier.size(80.dp).background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, null, Modifier.size(36.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
            }
            if (title != null) {
                Text(title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
            }
            Text(
                body, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (button != null) Button(onClick, Modifier.padding(top = 8.dp)) { Text(button) }
        }
    }
}

@Composable
fun FaceCircle(face: FaceThumb, size: Dp, modifier: Modifier = Modifier) = AsyncImage(
    face, contentDescription = null, contentScale = ContentScale.Crop,
    modifier = modifier.size(size).clip(CircleShape)
        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
)

@Composable
fun OneLine(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier, maxLines = 1, overflow = TextOverflow.Ellipsis)
