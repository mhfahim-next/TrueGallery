package com.truegallery.app.ui

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import com.truegallery.app.data.Photo

/**
 * The full-screen photo lies on top of the grid, which stays in place underneath. That is what makes
 * opening and closing smooth: nothing has to be rebuilt.
 */
@Stable
class ViewerState {
    /** Which list of photos to page through; null while closed. */
    var source by mutableStateOf<String?>(null)
        private set
    var photoId by mutableStateOf(0L)
    /** The photo whose grid cell is left empty while it is in flight. */
    var flying by mutableStateOf<Long?>(null)
    /** The photo that was tapped, needed before the list has loaded. */
    var tapped: Photo? = null
        private set
    var grid: GridHandle? = null
        private set
    var editing by mutableStateOf(false)
    /** A photo that was just saved, to be shown as soon as the gallery knows about it. */
    var awaiting by mutableStateOf<Long?>(null)

    val isOpen get() = source != null

    fun open(source: String, photo: Photo, grid: GridHandle) {
        if (isOpen) return
        this.grid = grid
        tapped = photo
        photoId = photo.id
        this.source = source
    }

    fun closed() {
        source = null
        flying = null
        tapped = null
        grid = null
        editing = false
        awaiting = null
    }

    companion object {
        val Saver = listSaver<ViewerState, Any>(
            save = { s -> s.source?.let { listOf(it, s.photoId) } ?: emptyList() },
            restore = { v ->
                ViewerState().apply {
                    if (v.size == 2) {
                        source = v[0] as String
                        photoId = v[1] as Long
                    }
                }
            },
        )
    }
}

val LocalViewer = staticCompositionLocalOf { ViewerState() }
