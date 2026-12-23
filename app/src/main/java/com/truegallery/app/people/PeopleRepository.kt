package com.truegallery.app.people

import androidx.room.withTransaction
import com.truegallery.app.data.FaceBox
import com.truegallery.app.data.FaceRow
import com.truegallery.app.data.GalleryDb
import com.truegallery.app.data.PersonRow
import com.truegallery.app.data.RejectionRow
import com.truegallery.app.ml.DetectedFace
import com.truegallery.app.ml.Vec
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class PeopleRepository(private val db: GalleryDb) {
    private val dao = db.dao()
    private val lock = Mutex()
    /** Mirrors the database while a scan runs. Null when it has to be rebuilt from there. */
    private var clusterer: FaceClusterer? = null

    val people: Flow<List<PersonRow>> = dao.people()
    val faces: Flow<List<FaceBox>> = dao.faceBoxes()

    private suspend fun clusterer(): FaceClusterer = clusterer ?: FaceClusterer().also { c ->
        dao.peopleNow().forEach { c.addGroup(it.id, it.name != null) }
        val owner = HashMap<Long, Long>()
        dao.faceVectors().forEach {
            c.add(it.personId, it.photoId, Vec.fromBytes(it.embedding))
            owner[it.id] = it.personId
        }
        dao.rejections().forEach { r -> owner[r.faceId]?.let { c.reject(it, r.personId) } }
        clusterer = c
    }

    /** Replaces everything known about the faces in one photo. */
    suspend fun savePhotoFaces(photoId: Long, replacing: Boolean, found: List<DetectedFace>) = lock.withLock {
        if (replacing) {
            dao.deleteFacesOf(photoId)
            clusterer = null
        }
        if (found.isEmpty()) return@withLock
        val c = clusterer()
        val matches = c.match(found.map { it.embedding })
        try {
            db.withTransaction {
                found.forEachIndexed { i, f ->
                    val person = matches[i] ?: dao.addPerson(PersonRow())
                    dao.addFace(
                        FaceRow(
                            photoId = photoId, personId = person,
                            left = f.box.left, top = f.box.top, right = f.box.right, bottom = f.box.bottom,
                            score = f.score, embedding = Vec.toBytes(f.embedding),
                        ),
                    )
                    c.add(person, photoId, f.embedding)
                }
            }
        } catch (e: Throwable) {
            clusterer = null // memory may be ahead of the rolled-back database
            throw e
        }
    }

    suspend fun consolidate() = lock.withLock {
        val merges = clusterer().consolidate()
        try {
            db.withTransaction { merges.forEach { (from, into) -> dao.mergePeople(from, into) } }
        } catch (e: Throwable) {
            clusterer = null
            throw e
        }
    }

    suspend fun rename(personId: Long, name: String) = lock.withLock {
        val clean = name.trim().ifEmpty { null }
        dao.rename(personId, clean)
        clusterer?.setNamed(personId, clean != null)
    }

    suspend fun setHidden(personId: Long, hidden: Boolean) = dao.setHidden(personId, hidden)

    suspend fun merge(from: Long, into: Long) = lock.withLock {
        if (from == into) return@withLock
        dao.mergePeople(from, into)
        clusterer = null
    }

    /** The user says these faces are someone else. Each becomes its own person until it matches again. */
    suspend fun notThisPerson(faceIds: List<Long>, personId: Long) = lock.withLock {
        db.withTransaction {
            for (id in faceIds) {
                dao.reject(RejectionRow(id, personId))
                dao.moveFace(id, dao.addPerson(PersonRow()))
            }
            dao.dropEmptyPeople()
        }
        clusterer = null
    }

    suspend fun prune(before: Long) = lock.withLock {
        dao.prune(before)
        clusterer = null
    }

    suspend fun deleteEverything() = lock.withLock {
        dao.deleteFaceData()
        clusterer = null
    }

    /** Frees the memory used while scanning. */
    suspend fun release() = lock.withLock { clusterer = null }
}
