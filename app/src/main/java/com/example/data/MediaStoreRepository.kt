package com.example.data

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.example.model.ConvertedVideoItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

/**
 * Handles saving MP4 files directly into Movies/AudioToMP4 via MediaStore
 * (zero broad storage permissions required on Android 10+) and querying/deleting
 * exported gallery videos.
 */
object MediaStoreRepository {

    const val RELATIVE_FOLDER = "Movies/AudioToMP4"
    private const val SUBFOLDER_NAME = "AudioToMP4"

    suspend fun saveMp4ToGallery(
        context: Context,
        sourceFile: File,
        desiredBaseName: String,
    ): Pair<Uri, String> = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val displayName = "${desiredBaseName}.mp4"

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, displayName)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/$SUBFOLDER_NAME")
                put(MediaStore.Video.Media.IS_PENDING, 1)
                put(MediaStore.Video.Media.DATE_ADDED, System.currentTimeMillis() / 1000L)
            }

            val collection = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            val insertedUri = resolver.insert(collection, values)
                ?: throw IllegalStateException("MediaStore failed to create output entry.")

            try {
                resolver.openOutputStream(insertedUri)?.use { out ->
                    FileInputStream(sourceFile).use { input ->
                        input.copyTo(out, bufferSize = 64 * 1024)
                    }
                } ?: throw IllegalStateException("Unable to open MediaStore output stream.")

                val publishValues = ContentValues().apply {
                    put(MediaStore.Video.Media.IS_PENDING, 0)
                }
                resolver.update(insertedUri, publishValues, null, null)

                val finalName = resolver.query(
                    insertedUri,
                    arrayOf(MediaStore.Video.Media.DISPLAY_NAME),
                    null,
                    null,
                    null,
                )?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else displayName
                } ?: displayName

                insertedUri to finalName
            } catch (e: Exception) {
                runCatching { resolver.delete(insertedUri, null, null) }
                throw e
            }
        } else {
            @Suppress("DEPRECATION")
            val moviesDir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES),
                SUBFOLDER_NAME,
            )
            if (!moviesDir.exists() && !moviesDir.mkdirs()) {
                val fallbackDir = File(context.getExternalFilesDir(Environment.DIRECTORY_MOVIES), SUBFOLDER_NAME)
                fallbackDir.mkdirs()
                return@withContext copyLegacyAndScan(context, sourceFile, fallbackDir, desiredBaseName)
            }
            copyLegacyAndScan(context, sourceFile, moviesDir, desiredBaseName)
        }
    }

    private fun copyLegacyAndScan(
        context: Context,
        sourceFile: File,
        targetDir: File,
        baseName: String,
    ): Pair<Uri, String> {
        var candidate = File(targetDir, "$baseName.mp4")
        var counter = 1
        while (candidate.exists()) {
            candidate = File(targetDir, "${baseName}_$counter.mp4")
            counter++
        }
        FileInputStream(sourceFile).use { input ->
            FileOutputStream(candidate).use { out ->
                input.copyTo(out, bufferSize = 64 * 1024)
            }
        }
        MediaScannerConnection.scanFile(
            context,
            arrayOf(candidate.absolutePath),
            arrayOf("video/mp4"),
            null,
        )
        return Uri.fromFile(candidate) to candidate.name
    }

    suspend fun loadConvertedVideos(context: Context): List<ConvertedVideoItem> =
        withContext(Dispatchers.IO) {
            val items = mutableListOf<ConvertedVideoItem>()
            val resolver = context.contentResolver

            val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
            } else {
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            }

            val projection = arrayOf(
                MediaStore.Video.Media._ID,
                MediaStore.Video.Media.DISPLAY_NAME,
                MediaStore.Video.Media.SIZE,
                MediaStore.Video.Media.DURATION,
                MediaStore.Video.Media.WIDTH,
                MediaStore.Video.Media.HEIGHT,
                MediaStore.Video.Media.DATE_ADDED,
            )

            val (selection, selectionArgs) = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                "${MediaStore.Video.Media.RELATIVE_PATH} LIKE ?" to arrayOf("%$SUBFOLDER_NAME%")
            } else {
                @Suppress("DEPRECATION")
                "${MediaStore.Video.Media.DATA} LIKE ?" to arrayOf("%/$SUBFOLDER_NAME/%")
            }

            val sortOrder = "${MediaStore.Video.Media.DATE_ADDED} DESC"

            runCatching {
                resolver.query(collection, projection, selection, selectionArgs, sortOrder)?.use { cursor ->
                    val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                    val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
                    val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
                    val durCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
                    val wCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.WIDTH)
                    val hCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.HEIGHT)
                    val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_ADDED)

                    while (cursor.moveToNext()) {
                        val id = cursor.getLong(idCol)
                        val contentUri = ContentUris.withAppendedId(collection, id)
                        items.add(
                            ConvertedVideoItem(
                                id = id,
                                uri = contentUri,
                                displayName = cursor.getString(nameCol) ?: "export.mp4",
                                sizeBytes = cursor.getLong(sizeCol),
                                durationMs = cursor.getLong(durCol),
                                width = cursor.getInt(wCol),
                                height = cursor.getInt(hCol),
                                dateAddedSeconds = cursor.getLong(dateCol),
                            )
                        )
                    }
                }
            }
            items
        }

    suspend fun deleteVideo(context: Context, uri: Uri): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            if (uri.scheme == "file") {
                uri.path?.let { File(it).delete() } ?: false
            } else {
                context.contentResolver.delete(uri, null, null) > 0
            }
        }.getOrDefault(false)
    }

    suspend fun extractThumbnail(context: Context, uri: Uri): Bitmap? =
        withContext(Dispatchers.IO) {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, uri)
                retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            } catch (_: Exception) {
                null
            } finally {
                runCatching { retriever.release() }
            }
        }
}
