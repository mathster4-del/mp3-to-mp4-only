package com.example.model

import android.net.Uri
import androidx.compose.runtime.Immutable

enum class AppDestination {
    STUDIO,
    LIBRARY,
    ABOUT,
}

enum class OutputResolution(
    val width: Int,
    val height: Int,
    val label: String,
    val subtitle: String,
) {
    HD_720P(1280, 720, "720p HD", "1280×720 • Fastest"),
    FHD_1080P(1920, 1080, "1080p FHD", "1920×1080 • Crisp"),
}

enum class AudioBitrateOption(
    val kbps: Int?,
    val label: String,
    val detail: String,
) {
    AUTO_COPY(null, "Auto Copy", "Lossless pass-through for AAC"),
    KBPS_128(128, "128k", "Compact AAC"),
    KBPS_192(192, "192k", "Balanced AAC"),
    KBPS_256(256, "256k", "High Quality"),
    KBPS_320(320, "320k", "Studio AAC"),
}

enum class BackgroundMode(val label: String) {
    ALBUM_ART("Album Art"),
    CUSTOM_IMAGE("Custom Image"),
    SOLID_COLOR("Solid Color"),
}

@Immutable
data class SolidColorPreset(
    val id: String,
    val name: String,
    val colorLong: Long,
) {
    companion object {
        val Presets: List<SolidColorPreset> = listOf(
            SolidColorPreset("black", "Pure Black", 0xFF000000L),
            SolidColorPreset("obsidian", "Obsidian", 0xFF0D1117L),
            SolidColorPreset("midnight", "Midnight", 0xFF101935L),
            SolidColorPreset("emerald", "Deep Pine", 0xFF06251EL),
            SolidColorPreset("crimson", "Noir Wine", 0xFF280C16L),
            SolidColorPreset("slate", "Graphite", 0xFF1E2633L),
            SolidColorPreset("amber", "Umber", 0xFF2A1C07L),
        )

        fun byId(id: String): SolidColorPreset =
            Presets.firstOrNull { it.id == id } ?: Presets.first()
    }
}

@Immutable
data class AudioTrackInfo(
    val uri: Uri,
    val cachedInputPath: String,
    val displayName: String,
    val title: String,
    val artist: String,
    val extension: String,
    val codecName: String,
    val durationMs: Long,
    val fileSizeBytes: Long,
    val sampleRateHz: Int,
    val audioBitrateKbps: Int,
    val embeddedArtBytes: ByteArray?,
) {
    val isStreamCopyCompatible: Boolean
        get() = codecName.equals("aac", ignoreCase = true)

    val formattedCodec: String
        get() = codecName.uppercase().ifBlank { extension.uppercase().ifBlank { "AUDIO" } }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is AudioTrackInfo) return false
        return uri == other.uri &&
            cachedInputPath == other.cachedInputPath &&
            displayName == other.displayName &&
            codecName == other.codecName &&
            durationMs == other.durationMs &&
            fileSizeBytes == other.fileSizeBytes &&
            (embeddedArtBytes?.contentEquals(other.embeddedArtBytes ?: ByteArray(0))
                ?: (other.embeddedArtBytes == null))
    }

    override fun hashCode(): Int {
        var result = uri.hashCode()
        result = 31 * result + cachedInputPath.hashCode()
        result = 31 * result + durationMs.hashCode()
        result = 31 * result + (embeddedArtBytes?.contentHashCode() ?: 0)
        return result
    }
}

sealed interface ConversionState {
    data object Idle : ConversionState
    data class Preparing(val message: String) : ConversionState
    data class Converting(
        val progress: Float,
        val elapsedMs: Long,
        val processedMs: Long,
        val totalMs: Long,
        val speedMultiplier: Double,
        val audioStrategyLabel: String,
    ) : ConversionState
    data class Completed(
        val outputUri: Uri,
        val outputFileName: String,
        val outputSizeBytes: Long,
        val elapsedMs: Long,
        val usedStreamCopy: Boolean,
        val resolutionLabel: String,
    ) : ConversionState
    data object Cancelled : ConversionState
    data class Error(val message: String) : ConversionState
}

@Immutable
data class ConvertedVideoItem(
    val id: Long,
    val uri: Uri,
    val displayName: String,
    val sizeBytes: Long,
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val dateAddedSeconds: Long,
)

@Immutable
data class ConverterUiState(
    val currentDestination: AppDestination = AppDestination.STUDIO,
    val selectedTrack: AudioTrackInfo? = null,
    val isInspectingAudio: Boolean = false,
    val inspectError: String? = null,
    val backgroundMode: BackgroundMode = BackgroundMode.ALBUM_ART,
    val customImageUri: Uri? = null,
    val solidColorPreset: SolidColorPreset = SolidColorPreset.Presets.first(),
    val resolution: OutputResolution = OutputResolution.HD_720P,
    val bitrateOption: AudioBitrateOption = AudioBitrateOption.AUTO_COPY,
    val outputFilename: String = "",
    val conversionState: ConversionState = ConversionState.Idle,
    val libraryItems: List<ConvertedVideoItem> = emptyList(),
    val isLoadingLibrary: Boolean = false,
) {
    val willUseStreamCopy: Boolean
        get() = bitrateOption == AudioBitrateOption.AUTO_COPY &&
            (selectedTrack?.isStreamCopyCompatible == true)
}

object FormatUtils {
    fun formatDuration(ms: Long): String {
        if (ms <= 0L) return "0:00"
        val totalSeconds = ms / 1000L
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            "%d:%02d:%02d".format(hours, minutes, seconds)
        } else {
            "%d:%02d".format(minutes, seconds)
        }
    }

    fun formatElapsed(ms: Long): String {
        val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
        val tenths = ((ms % 1000L) / 100L).coerceIn(0L, 9L)
        val minutes = totalSeconds / 60L
        val seconds = totalSeconds % 60L
        return "%02d:%02d.%d".format(minutes, seconds, tenths)
    }

    fun formatFileSize(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        val units = arrayOf("B", "KB", "MB", "GB")
        var value = bytes.toDouble()
        var idx = 0
        while (value >= 1024.0 && idx < units.lastIndex) {
            value /= 1024.0
            idx++
        }
        return if (idx == 0) "${bytes} B" else "%.1f %s".format(value, units[idx])
    }

    fun sanitizeFilename(raw: String, fallbackBase: String = "audio_export"): String {
        val stripped = raw.trim()
            .removeSuffix(".mp4")
            .removeSuffix(".MP4")
            .replace(Regex("""[\\/:*?"<>|\u0000-\u001F]"""), "_")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .trim('.')
            .take(80)
        return stripped.ifBlank { fallbackBase }
    }
}
