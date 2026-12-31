package com.example.data

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import com.arthenica.ffmpegkit.FFmpegKit
import com.arthenica.ffmpegkit.FFprobeKit
import com.arthenica.ffmpegkit.ReturnCode
import com.example.model.AudioTrackInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/**
 * Copies the user-selected SAF audio URI into app cache and probes full stream
 * metadata (codec, duration, sample rate, bitrate, embedded album art) via FFprobeKit
 * with MediaMetadataRetriever fallback for maximum format coverage.
 */
object AudioMetadataInspector {

    private const val INPUT_CACHE_DIR = "audio_inputs"

    suspend fun inspectAndCache(
        context: Context,
        uri: Uri,
    ): AudioTrackInfo = withContext(Dispatchers.IO) {
        val displayName = queryDisplayName(context, uri) ?: "audio_track"
        val fileSizeFromProvider = queryFileSize(context, uri)
        val extension = displayName.substringAfterLast('.', "").lowercase()

        val cacheDir = File(context.cacheDir, INPUT_CACHE_DIR).apply {
            if (exists()) deleteRecursively()
            mkdirs()
        }
        val safeExt = extension.ifBlank { "bin" }.take(8).filter { it.isLetterOrDigit() }
        val inputFile = File(cacheDir, "input_source.$safeExt")

        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(inputFile).use { output ->
                input.copyTo(output, bufferSize = 64 * 1024)
            }
        } ?: throw IllegalStateException("Could not open the selected audio file.")

        val actualSize = if (fileSizeFromProvider > 0L) fileSizeFromProvider else inputFile.length()

        var title = displayName.substringBeforeLast('.').ifBlank { displayName }
        var artist = ""
        var durationMs = 0L
        var codecName = ""
        var sampleRateHz = 0
        var bitrateKbps = 0
        var embeddedArt: ByteArray? = null

        // 1. Android native retriever (fast for MP3/M4A/FLAC/WAV/OGG)
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(inputFile.absolutePath)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                ?.takeIf { it.isNotBlank() }?.let { title = it.trim() }
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                ?.takeIf { it.isNotBlank() }?.let { artist = it.trim() }
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()?.let { durationMs = it }
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)
                ?.toLongOrNull()?.let { bitrateKbps = (it / 1000L).toInt() }
            embeddedArt = retriever.embeddedPicture
        } catch (_: Exception) {
            // Some exotic formats (WMA, OPUS, APE, etc.) aren't parsed by MediaMetadataRetriever
        } finally {
            runCatching { retriever.release() }
        }

        // 2. FFprobeKit for authoritative codec detection (crucial for -c:a copy) & exotic formats
        try {
            val probeSession = FFprobeKit.getMediaInformation(inputFile.absolutePath)
            val info = probeSession.mediaInformation
            if (info != null) {
                if (durationMs <= 0L) {
                    info.duration?.toDoubleOrNull()?.let { durationMs = (it * 1000.0).toLong() }
                }
                if (bitrateKbps <= 0) {
                    info.bitrate?.toLongOrNull()?.let { bitrateKbps = (it / 1000L).toInt() }
                }
                val tags = info.tags
                if (tags != null) {
                    if (title.isBlank()) {
                        tags.optString("title").takeIf { it.isNotBlank() }?.let { title = it }
                    }
                    if (artist.isBlank()) {
                        tags.optString("artist").takeIf { it.isNotBlank() }?.let { artist = it }
                    }
                }
                val audioStream = info.streams?.firstOrNull {
                    it.type.equals("audio", ignoreCase = true)
                }
                if (audioStream != null) {
                    codecName = audioStream.codec ?: ""
                    audioStream.sampleRate?.toIntOrNull()?.let { sampleRateHz = it }
                    if (bitrateKbps <= 0) {
                        audioStream.bitrate?.toLongOrNull()?.let { bitrateKbps = (it / 1000L).toInt() }
                    }
                }
            }
        } catch (_: Exception) {
            // Continue with retriever info
        }

        // 3. Fallback album art extraction via FFmpeg for containers retriever missed
        if (embeddedArt == null) {
            val artFile = File(cacheDir, "cover_extract.jpg")
            runCatching {
                val cmd = arrayOf(
                    "-y",
                    "-i", inputFile.absolutePath,
                    "-an",
                    "-vframes", "1",
                    artFile.absolutePath,
                )
                val session = FFmpegKit.executeWithArguments(cmd)
                if (ReturnCode.isSuccess(session.returnCode) && artFile.exists() && artFile.length() > 0L) {
                    embeddedArt = artFile.readBytes()
                }
                artFile.delete()
            }
        }

        if (codecName.isBlank()) {
            codecName = when (extension) {
                "m4a", "aac", "mp4" -> "aac"
                "mp3" -> "mp3"
                "flac" -> "flac"
                "wav" -> "pcm"
                "ogg", "oga" -> "vorbis"
                "opus" -> "opus"
                "wma" -> "wma"
                else -> extension
            }
        }

        AudioTrackInfo(
            uri = uri,
            cachedInputPath = inputFile.absolutePath,
            displayName = displayName,
            title = title,
            artist = artist,
            extension = extension,
            codecName = codecName,
            durationMs = durationMs,
            fileSizeBytes = actualSize,
            sampleRateHz = sampleRateHz,
            audioBitrateKbps = bitrateKbps,
            embeddedArtBytes = embeddedArt,
        )
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
        }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/')
    }

    private fun queryFileSize(context: Context, uri: Uri): Long {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getLong(0) else 0L
                }
        }.getOrNull() ?: 0L
    }

    fun clearCache(context: Context) {
        runCatching { File(context.cacheDir, INPUT_CACHE_DIR).deleteRecursively() }
    }
}
