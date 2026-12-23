package com.truegallery.app

import android.app.Application
import androidx.room.Room
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.request.crossfade
import com.truegallery.app.data.GalleryDb
import com.truegallery.app.data.MediaRepository
import com.truegallery.app.people.PeopleRepository
import com.truegallery.app.scan.Scanner
import com.truegallery.app.search.SearchEngine
import com.truegallery.app.ui.FaceThumbFetcher
import com.truegallery.app.ui.ThumbFetcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class App : Application(), SingletonImageLoader.Factory {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val db by lazy { Room.databaseBuilder(this, GalleryDb::class.java, "gallery.db").build() }
    val settings by lazy { Settings(this) }
    val media by lazy { MediaRepository(this, scope) }
    val people by lazy { PeopleRepository(db) }
    val scanner by lazy { Scanner(this, media, db.dao(), people, settings) }
    val search by lazy { SearchEngine(this, db.dao()) }

    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .components {
                add(ThumbFetcher.Factory())
                add(ThumbFetcher.Key())
                add(FaceThumbFetcher.Factory())
                add(FaceThumbFetcher.Key())
            }
            .diskCache(null) // everything is already on this phone
            .crossfade(120)
            .build()
}
