package com.truegallery.app.ui

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts.StartIntentSenderForResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import com.truegallery.app.R
import com.truegallery.app.data.Photo

fun share(context: Context, photos: List<Photo>) {
    if (photos.isEmpty()) return
    val uris = ArrayList(photos.map { it.uri })
    val type = photos.map { it.mime }.distinct().singleOrNull() ?: "image/*"
    val intent = if (uris.size == 1) {
        Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris[0])
    } else {
        Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
    }.setType(type).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    intent.clipData = ClipData.newUri(context.contentResolver, null, uris[0]).apply {
        uris.drop(1).forEach { addItem(ClipData.Item(it)) }
    }
    try {
        context.startActivity(Intent.createChooser(intent, null))
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, R.string.no_app_to_share, Toast.LENGTH_SHORT).show()
    }
}

/**
 * Moves photos to Android's trash, where they stay for 30 days. Android itself asks the user to
 * confirm. Large selections are split because the system limits the size of one request.
 */
@Composable
fun rememberTrash(onDone: () -> Unit): (List<Photo>) -> Unit {
    val resolver = LocalContext.current.contentResolver
    val done by rememberUpdatedState(onDone)
    val queue = remember { ArrayDeque<List<Uri>>() }
    val launchNext = remember { arrayOfNulls<() -> Unit>(1) }
    val launcher = rememberLauncherForActivityResult(StartIntentSenderForResult()) { result ->
        when {
            result.resultCode != Activity.RESULT_OK -> queue.clear()
            queue.isEmpty() -> done()
            else -> launchNext[0]?.invoke()
        }
    }
    launchNext[0] = {
        queue.removeFirstOrNull()?.let {
            val request = MediaStore.createTrashRequest(resolver, it, true)
            launcher.launch(IntentSenderRequest.Builder(request.intentSender).build())
        }
    }
    return remember {
        { photos ->
            queue.clear()
            photos.map { it.uri }.chunked(1000).forEach(queue::addLast)
            launchNext[0]?.invoke()
        }
    }
}
