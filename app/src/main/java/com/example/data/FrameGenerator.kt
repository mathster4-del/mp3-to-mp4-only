package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.net.Uri
import com.example.model.BackgroundMode
import com.example.model.OutputResolution
import com.example.model.SolidColorPreset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Generates an exact-dimension still image frame matching target MP4 resolution
 * so FFmpeg skips expensive per-frame scaling and finishes in seconds.
 */
object FrameGenerator {

    suspend fun generateBackgroundFrame(
        context: Context,
        mode: BackgroundMode,
        resolution: OutputResolution,
        embeddedArtBytes: ByteArray?,
        customImageUri: Uri?,
        solidColorPreset: SolidColorPreset,
        outputFile: File,
    ): File = withContext(Dispatchers.IO) {
        val width = resolution.width
        val height = resolution.height

        val sourceBitmap: Bitmap? = when (mode) {
            BackgroundMode.ALBUM_ART -> embeddedArtBytes?.let { decodeSampledBytes(it, width, height) }
            BackgroundMode.CUSTOM_IMAGE -> customImageUri?.let { decodeSampledUri(context, it, width, height) }
            BackgroundMode.SOLID_COLOR -> null
        }

        val frameBitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(frameBitmap)

        if (sourceBitmap != null) {
            drawFramedArtwork(canvas, sourceBitmap, width, height)
            sourceBitmap.recycle()
        } else {
            val baseColor = if (mode == BackgroundMode.SOLID_COLOR) {
                solidColorPreset.colorLong.toInt()
            } else {
                Color.BLACK
            }
            canvas.drawColor(baseColor)
        }

        val usePng = sourceBitmap == null && mode == BackgroundMode.SOLID_COLOR
        val actualFile = File(
            outputFile.parentFile,
            if (usePng) "bg_frame.png" else "bg_frame.jpg",
        )
        actualFile.parentFile?.mkdirs()
        FileOutputStream(actualFile).use { stream ->
            if (usePng) {
                frameBitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
            } else {
                frameBitmap.compress(Bitmap.CompressFormat.JPEG, 92, stream)
            }
        }
        frameBitmap.recycle()
        actualFile
    }

    private fun drawFramedArtwork(canvas: Canvas, src: Bitmap, targetW: Int, targetH: Int) {
        // 1. Soft atmospheric stretched backdrop via downscale-upscale blur (fast on CPU, API 24+)
        val blurW = 48
        val blurH = 27
        val tiny = Bitmap.createScaledBitmap(src, blurW, blurH, true)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(tiny, null, RectF(0f, 0f, targetW.toFloat(), targetH.toFloat()), paint)
        tiny.recycle()

        // Dark studio scrim over blurred backdrop for high contrast
        val scrimPaint = Paint().apply {
            shader = LinearGradient(
                0f, 0f, 0f, targetH.toFloat(),
                Color.argb(145, 5, 7, 11),
                Color.argb(190, 5, 7, 11),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, targetW.toFloat(), targetH.toFloat(), scrimPaint)

        // 2. Centered sharp foreground artwork respecting original aspect ratio
        val srcRatio = src.width.toFloat() / src.height.toFloat().coerceAtLeast(1f)
        val tgtRatio = targetW.toFloat() / targetH.toFloat()

        // Fill edge-to-edge cleanly if image already matches landscape widescreen closely
        val isWideLandscape = srcRatio >= tgtRatio * 0.85f && srcRatio <= tgtRatio * 1.15f
        val dstRect = if (isWideLandscape) {
            val scale = maxOf(targetW.toFloat() / src.width, targetH.toFloat() / src.height)
            val drawW = src.width * scale
            val drawH = src.height * scale
            val left = (targetW - drawW) / 2f
            val top = (targetH - drawH) / 2f
            RectF(left, top, left + drawW, top + drawH)
        } else {
            val pad = min(targetW, targetH) * 0.08f
            val maxW = targetW - pad * 2f
            val maxH = targetH - pad * 2f
            val scale = min(maxW / src.width, maxH / src.height)
            val drawW = src.width * scale
            val drawH = src.height * scale
            val left = (targetW - drawW) / 2f
            val top = (targetH - drawH) / 2f
            // Subtle drop shadow behind floating album art
            val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(130, 0, 0, 0)
            }
            val shadowRect = RectF(left + 8f, top + 14f, left + drawW + 8f, top + drawH + 14f)
            canvas.drawRoundRect(shadowRect, 20f, 20f, shadowPaint)
            RectF(left, top, left + drawW, top + drawH)
        }

        if (isWideLandscape) {
            canvas.drawBitmap(src, null, dstRect, paint)
        } else {
            canvas.save()
            val clipPath = android.graphics.Path().apply {
                addRoundRect(dstRect, 18f, 18f, android.graphics.Path.Direction.CW)
            }
            canvas.clipPath(clipPath)
            canvas.drawBitmap(src, null, dstRect, paint)
            canvas.restore()

            val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 2f
                color = Color.argb(55, 255, 255, 255)
            }
            canvas.drawRoundRect(dstRect, 18f, 18f, strokePaint)
        }
    }

    private fun decodeSampledBytes(bytes: ByteArray, reqW: Int, reqH: Int): Bitmap? {
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            val opts = BitmapFactory.Options().apply {
                inSampleSize = calculateInSampleSize(bounds, reqW, reqH)
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        }.getOrNull()
    }

    private fun decodeSampledUri(context: Context, uri: Uri, reqW: Int, reqH: Int): Bitmap? {
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
            val opts = BitmapFactory.Options().apply {
                inSampleSize = calculateInSampleSize(bounds, reqW, reqH)
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, opts)
            }
        }.getOrNull()
    }

    private fun calculateInSampleSize(options: BitmapFactory.Options, reqW: Int, reqH: Int): Int {
        val (height, width) = options.outHeight to options.outWidth
        var inSampleSize = 1
        if (height > reqH * 2 || width > reqW * 2) {
            val halfH = (height / 2f).roundToInt()
            val halfW = (width / 2f).roundToInt()
            while (halfH / inSampleSize >= reqH && halfW / inSampleSize >= reqW) {
                inSampleSize *= 2
            }
        }
        return inSampleSize.coerceAtLeast(1)
    }
}
