package com.truegallery.app.ui

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.truegallery.app.App
import com.truegallery.app.data.Access
import com.truegallery.app.data.FaceBox
import com.truegallery.app.data.Folder
import com.truegallery.app.data.Photo
import com.truegallery.app.scan.ScanWorker
import com.truegallery.app.search.Concept
import com.truegallery.app.search.Query
import com.truegallery.app.search.QueryParser
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class PersonUi(
    val id: Long,
    val name: String?,
    val hidden: Boolean,
    val photos: List<Photo>,
    /** This person's face in each photo, by photo id. */
    val faces: Map<Long, List<FaceBox>>,
    val cover: FaceThumb,
)

data class SearchResult(
    val text: String,
    val query: Query,
    val photos: List<Photo>,
    val people: List<PersonUi>,
    val folders: List<Folder>,
    val failed: Boolean = false,
)

data class Category(val concept: Concept, val cover: Photo, val count: Int)

@OptIn(ExperimentalCoroutinesApi::class)
class GalleryViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as App
    private val settings = app.settings

    val access = MutableStateFlow(app.media.access())
    val photos: StateFlow<List<Photo>?> = app.media.photos
    val progress = app.scanner.progress
    val facesOn = settings.faces
    val columns = settings.columns

    val folders: StateFlow<List<Folder>> = photos.filterNotNull().map { all ->
        // Photos are newest first, so the first one in each folder is its cover.
        all.groupBy { it.bucketId }.map { (id, list) -> Folder(id, list[0].bucketName, list[0], list.size) }
    }.flowOn(Dispatchers.Default).keep(emptyList())

    /** Everyone found so far: named people first, then whoever appears most. */
    val people: StateFlow<List<PersonUi>> =
        combine(app.people.people, app.people.faces, photos.filterNotNull()) { rows, faces, all ->
            val photoById = all.associateBy { it.id }
            val byPerson = faces.filter { it.photoId in photoById }.groupBy { it.personId }
            rows.mapNotNull { row ->
                val own = byPerson[row.id] ?: return@mapNotNull null
                val byPhoto = own.groupBy { it.photoId }
                val best = own.maxBy { it.score * (it.right - it.left) * (it.bottom - it.top) }
                PersonUi(
                    row.id, row.name, row.hidden,
                    byPhoto.keys.map(photoById::getValue).sortedByDescending { it.date },
                    byPhoto, FaceThumb(photoById.getValue(best.photoId).thumb, best),
                )
            }.sortedWith(compareBy<PersonUi> { it.name == null }.thenByDescending { it.photos.size })
        }.conflate().onEach { delay(400.milliseconds) } // a scan changes this many times a second
            .flowOn(Dispatchers.Default).keep(emptyList())

    val searchText = MutableStateFlow("")

    /** Null while the current text is still being searched for. */
    val search: StateFlow<SearchResult?> =
        combine(searchText, photos.filterNotNull(), people, folders, scanStep()) { text, all, people, folders, _ ->
            Inputs(text, all, people, folders)
        }.mapLatest { input ->
            delay(250.milliseconds) // wait for a pause in typing
            find(input)
        }.flowOn(Dispatchers.Default).keep(null)

    val categories: StateFlow<List<Category>> =
        combine(photos.filterNotNull(), scanStep()) { all, _ -> all }.mapLatest { all ->
            val byId = all.associateBy { it.id }
            try {
                app.search.categories().mapNotNull { (concept, ids) ->
                    val found = ids.mapNotNull(byId::get)
                    found.firstOrNull()?.let { Category(concept, it, found.size) }
                }.sortedByDescending { it.count }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Categories failed", e)
                emptyList()
            }
        }.flowOn(Dispatchers.Default).keep(emptyList())

    init {
        refresh()
        viewModelScope.launch { photos.filterNotNull().collect { ScanWorker.start(app) } }
    }

    fun refresh() {
        access.value = app.media.access()
        if (access.value != Access.None) app.media.refresh()
    }

    /** Photos behind a screen: "all", "search", "folder:<id>" or "person:<id>". Null while loading. */
    fun source(key: String): Flow<List<Photo>?> = when {
        key == SEARCH -> search.map { it?.photos }
        key.startsWith("folder:") -> {
            val id = key.substringAfter(':').toLong()
            photos.map { all -> all?.filter { it.bucketId == id } }
        }
        key.startsWith("person:") -> {
            val id = key.substringAfter(':').toLong()
            people.map { list -> list.find { it.id == id }?.photos }
        }
        else -> photos
    }

    fun setColumns(count: Int) = settings.setColumns(count)

    fun turnOnFaces() {
        settings.setFaces(true)
        ScanWorker.start(app)
    }

    // These must finish even if the screen that asked for them is closed.
    fun rename(personId: Long, name: String) = edit { app.people.rename(personId, name) }
    fun merge(from: Long, into: Long) = edit { app.people.merge(from, into) }
    fun setHidden(personId: Long, hidden: Boolean) = edit { app.people.setHidden(personId, hidden) }
    fun notThisPerson(faceIds: List<Long>, personId: Long) = edit { app.people.notThisPerson(faceIds, personId) }
    fun deleteFaceData() {
        settings.setFaces(false)
        edit { app.people.deleteEverything() }
    }

    private fun edit(block: suspend () -> Unit) {
        app.scope.launch { block() }
    }

    private class Inputs(
        val text: String, val photos: List<Photo>, val people: List<PersonUi>, val folders: List<Folder>,
    )

    private suspend fun find(input: Inputs): SearchResult {
        val query = QueryParser.parse(input.text)
        val typed = QueryParser.normalize(input.text)
        fun matches(name: String?) = name != null && typed.length >= 2 && typed in QueryParser.normalize(name)
        val people = input.people.filter { !it.hidden && matches(it.name) }
        val folders = input.folders.filter { matches(it.name) }
        return try {
            val byId = input.photos.associateBy { it.id }
            // A name is a request for that person. The picture model does not know names and would
            // only add strangers, unless the word also means something, like "Rose".
            val nameOnly = people.isNotEmpty() && query !is Query.Known
            val found = if (nameOnly) emptyList() else app.search.find(query).mapNotNull(byId::get)
            val named = people.flatMap { it.photos }.distinctBy { it.id }.sortedByDescending { it.date }
            SearchResult(input.text, query, (named + found).distinctBy { it.id }, people, folders)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Search failed", e)
            SearchResult(input.text, query, emptyList(), people, folders, failed = true)
        }
    }

    /** Changes every 100 scanned photos and when a scan ends, to pick up new results. */
    private fun scanStep(): Flow<Int?> = progress.map { it?.done?.div(100) }.distinctUntilChanged()

    private fun <T> Flow<T>.keep(initial: T) =
        stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initial)

    companion object {
        const val ALL = "all"
        const val SEARCH = "search"
        private const val TAG = "GalleryViewModel"
    }
}
