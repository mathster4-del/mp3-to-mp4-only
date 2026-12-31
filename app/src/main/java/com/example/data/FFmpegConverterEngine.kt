package com.example.data

import com.arthenica.ffmpegkit.FFmpegKit
import com.arthenica.ffmpegkit.FFmpegSession
import com.arthenica.ffmpegkit.ReturnCode
import com.example.model.AudioBitrateOption
import com.example.model.AudioTrackInfo
import java.io.File
import java.util.concurrent.atomic.AtomicLong

/**
 * Ultra-fast FFmpegKit conversion engine.
 * - Uses `-c:a copy` when the input is already AAC/MP4-compatible and Auto Copy is selected.
 * - Uses `-loop 1 -framerate 1 -tune stillimage -preset ultrafast -r 1` for rapid static-frame MP4 creation.
 */
class FFmpegConverterEngine {

    private val activeSessionId = AtomicLong(-1L)

    data class ConversionRequest(
        val track: AudioTrackInfo,
        val backgroundImageFile: File,
        val tempOutputFile: File,
        val bitrateOption: AudioBitrateOption,
    )

    interface Listener {
        fun onProgress(processedMs: Long, speedMultiplier: Double)
        fun onSuccess(tempOutputFile: File, usedStreamCopy: Boolean)
        fun onCancelled()
        fun onError(errorMessage: String)
    }

    fun startConversion(request: ConversionRequest, listener: Listener): Long {
        val useStreamCopy = request.bitrateOption == AudioBitrateOption.AUTO_COPY &&
            request.track.isStreamCopyCompatible
        val targetBitrateKbps = request.bitrateOption.kbps ?: 192

        val args = buildList {
            add("-y")
            add("-loop"); add("1")
            add("-framerate"); add("1")
            add("-i"); add(request.backgroundImageFile.absolutePath)
            add("-i"); add(request.track.cachedInputPath)
            add("-map"); add("0:v:0")
            add("-map"); add("1:a:0")
            add("-c:v"); add("libx264")
            add("-tune"); add("stillimage")
            add("-preset"); add("ultrafast")
            add("-crf"); add("28")
            add("-pix_fmt"); add("yuv420p")
            add("-r"); add("1")
            if (useStreamCopy) {
                add("-c:a"); add("copy")
            } else {
                add("-c:a"); add("aac")
                add("-b:a"); add("${targetBitrateKbps}k")
                add("-ac"); add("2")
            }
            add("-movflags"); add("+faststart")
            add("-shortest")
            add(request.tempOutputFile.absolutePath)
        }.toTypedArray()

        val logTail = ArrayDeque<String>(12)

        val session: FFmpegSession = FFmpegKit.executeWithArgumentsAsync(
            args,
            { completedSession ->
                activeSessionId.set(-1L)
                val returnCode = completedSession.returnCode
                when {
                    ReturnCode.isSuccess(returnCode) -> {
                        if (request.tempOutputFile.exists() && request.tempOutputFile.length() > 0L) {
                            listener.onSuccess(request.tempOutputFile, useStreamCopy)
                        } else {
                            listener.onError("FFmpeg finished without writing an MP4 file.")
                        }
                    }
                    ReturnCode.isCancel(returnCode) -> {
                        runCatching { request.tempOutputFile.delete() }
                        listener.onCancelled()
                    }
                    else -> {
                        runCatching { request.tempOutputFile.delete() }
                        val hint = synchronized(logTail) {
                            logTail.lastOrNull { it.isNotBlank() }?.trim()
                        } ?: "Conversion failed (code ${returnCode?.value})."
                        listener.onError(hint.take(200))
                    }
                }
            },
            { log ->
                val line = log.message ?: return@executeWithArgumentsAsync
                synchronized(logTail) {
                    if (logTail.size >= 12) logTail.removeFirst()
                    logTail.addLast(line)
                }
            },
            { stats ->
                val timeMs = stats.time.toLong().coerceAtLeast(0L)
                listener.onProgress(timeMs, stats.speed)
            },
        )

        activeSessionId.set(session.sessionId)
        return session.sessionId
    }

    fun cancelActive() {
        val id = activeSessionId.getAndSet(-1L)
        if (id > 0L) {
            FFmpegKit.cancel(id)
        } else {
            FFmpegKit.cancel()
        }
    }
}
