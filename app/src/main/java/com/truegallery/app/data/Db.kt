package com.truegallery.app.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/** What has been worked out about one photo so far. */
@Entity(tableName = "scan", indices = [Index("indexedAt")])
class ScanRow(
    @PrimaryKey val photoId: Long,
    val modified: Long,
    /** Quantised picture embedding used by search. Null if the file could not be decoded. */
    val clip: ByteArray?,
    /** Increases with every write, so the search index can load only what is new. */
    val indexedAt: Long,
    val faceDone: Boolean,
    /** When the photo disappeared (trash, removed SD card). 0 while it is present. */
    val missingSince: Long = 0,
)

@Entity(tableName = "face", indices = [Index("photoId"), Index("personId")])
class FaceRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val photoId: Long,
    val personId: Long,
    // Position as a fraction of the upright picture.
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val score: Float,
    val embedding: ByteArray,
)

@Entity(tableName = "person")
data class PersonRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String? = null,
    val hidden: Boolean = false,
)

/** The user said this face is not this person. */
@Entity(tableName = "rejection", primaryKeys = ["faceId", "personId"])
data class RejectionRow(val faceId: Long, val personId: Long)

data class ScanState(val photoId: Long, val modified: Long, val faceDone: Boolean, val missingSince: Long)
class ClipRow(val photoId: Long, val clip: ByteArray, val indexedAt: Long)
data class FaceBox(
    val id: Long,
    val photoId: Long,
    val personId: Long,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val score: Float,
)
class FaceVector(val id: Long, val photoId: Long, val personId: Long, val embedding: ByteArray)

@Dao
interface GalleryDao {
    @Query("SELECT photoId, modified, faceDone, missingSince FROM scan")
    suspend fun scanStates(): List<ScanState>

    @Query("SELECT COALESCE(MAX(indexedAt), 0) FROM scan")
    suspend fun lastIndexed(): Long

    @Query("SELECT photoId, clip, indexedAt FROM scan WHERE clip IS NOT NULL AND indexedAt > :after")
    suspend fun clipsAfter(after: Long): List<ClipRow>

    @Query("SELECT clip FROM scan WHERE photoId = :photoId")
    suspend fun clip(photoId: Long): ByteArray?

    @Upsert suspend fun putScan(row: ScanRow)

    @Query("UPDATE scan SET missingSince = :since WHERE photoId IN (:ids)")
    suspend fun setMissing(ids: List<Long>, since: Long)

    @Query("DELETE FROM scan WHERE missingSince > 0 AND missingSince < :before")
    suspend fun dropLongMissing(before: Long)

    @Query("DELETE FROM face WHERE photoId NOT IN (SELECT photoId FROM scan)")
    suspend fun dropOrphanFaces()

    @Query("DELETE FROM rejection WHERE faceId NOT IN (SELECT id FROM face)")
    suspend fun dropOrphanRejections()

    @Query("DELETE FROM person WHERE name IS NULL AND id NOT IN (SELECT personId FROM face)")
    suspend fun dropEmptyPeople()

    @Transaction
    suspend fun prune(before: Long) {
        dropLongMissing(before)
        dropOrphanFaces()
        dropOrphanRejections()
        dropEmptyPeople()
    }

    @Query("SELECT id, photoId, personId, `left`, top, `right`, bottom, score FROM face")
    fun faceBoxes(): Flow<List<FaceBox>>

    @Query("SELECT id, photoId, personId, embedding FROM face")
    suspend fun faceVectors(): List<FaceVector>

    @Insert suspend fun addFace(row: FaceRow): Long

    @Query("DELETE FROM face WHERE photoId = :photoId")
    suspend fun deleteFacesOf(photoId: Long)

    @Query("UPDATE face SET personId = :to WHERE personId = :from")
    suspend fun moveFaces(from: Long, to: Long)

    @Query("UPDATE face SET personId = :to WHERE id = :faceId")
    suspend fun moveFace(faceId: Long, to: Long)

    @Query("SELECT * FROM person") fun people(): Flow<List<PersonRow>>
    @Query("SELECT * FROM person") suspend fun peopleNow(): List<PersonRow>
    @Insert suspend fun addPerson(row: PersonRow): Long

    @Query("UPDATE person SET name = :name WHERE id = :id")
    suspend fun rename(id: Long, name: String?)

    @Query("UPDATE person SET hidden = :hidden WHERE id = :id")
    suspend fun setHidden(id: Long, hidden: Boolean)

    @Query("DELETE FROM person WHERE id = :id") suspend fun deletePerson(id: Long)

    @Query("SELECT * FROM rejection") suspend fun rejections(): List<RejectionRow>
    @Upsert suspend fun reject(row: RejectionRow)

    @Query("UPDATE OR REPLACE rejection SET personId = :to WHERE personId = :from")
    suspend fun moveRejections(from: Long, to: Long)

    @Query("DELETE FROM rejection WHERE personId = :personId AND faceId IN (SELECT id FROM face WHERE personId = :personId)")
    suspend fun dropContradictions(personId: Long)

    /** Folds person [from] into [into], keeping the name of [into]. */
    @Transaction
    suspend fun mergePeople(from: Long, into: Long) {
        moveFaces(from, into)
        moveRejections(from, into)
        dropContradictions(into)
        deletePerson(from)
    }

    @Query("DELETE FROM face") suspend fun deleteAllFaces()
    @Query("DELETE FROM person") suspend fun deleteAllPeople()
    @Query("DELETE FROM rejection") suspend fun deleteAllRejections()
    @Query("UPDATE scan SET faceDone = 0") suspend fun forgetFaceScans()

    @Transaction
    suspend fun deleteFaceData() {
        deleteAllFaces()
        deleteAllPeople()
        deleteAllRejections()
        forgetFaceScans()
    }
}

@Database(
    entities = [ScanRow::class, FaceRow::class, PersonRow::class, RejectionRow::class],
    version = 1,
)
abstract class GalleryDb : RoomDatabase() {
    abstract fun dao(): GalleryDao
}
