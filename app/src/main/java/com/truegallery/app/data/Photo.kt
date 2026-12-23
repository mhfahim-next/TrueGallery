package com.truegallery.app.data

import android.net.Uri
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

data class Photo(
    val id: Long,
    val uri: Uri,
    val name: String,
    /** When the picture was taken, or last modified if the file does not say. Milliseconds. */
    val date: Long,
    val modified: Long,
    val bucketId: Long,
    val bucketName: String,
    val path: String,
    val width: Int,
    val height: Int,
    val size: Long,
    val mime: String,
) {
    fun day(zone: ZoneId): LocalDate = Instant.ofEpochMilli(date).atZone(zone).toLocalDate()
}

data class Folder(val id: Long, val name: String, val cover: Photo, val count: Int)
