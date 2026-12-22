package com.example.export

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import com.example.animation.bgDrawableRes
import com.example.model.CanvasRatio
import com.example.model.CustomCharacter
import com.example.model.Emotion
import com.example.model.HairStyle
import com.example.model.Project
import com.example.model.Scene
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

private const val TAG = "VideoExporter"

data class ExportResult(
    val displayName: String,
    val uriString: String,
    val fileSizeBytes: Long
)

object VideoExporter {
    suspend fun exportProjectToMp4(
        context: Context,
        project: Project,
        scenes: List<Scene>,
        characters: List<CustomCharacter>,
        onProgress: (Float) -> Unit
    ): Result<ExportResult> = withContext(Dispatchers.Default) {
        if (scenes.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Add at least one scene before exporting."))
        }
        val ratio = CanvasRatio.fromRaw(project.aspectRatio)
        val width = if (ratio == CanvasRatio.VERTICAL_9_16) 540 else 960
        val height = if (ratio == CanvasRatio.VERTICAL_9_16) 960 else 540
        val fps = 15
        val bitRate = 2_400_000

        val safeFileName = "ToonReel_${project.title.replace(Regex("[^a-zA-Z0-9_]"), "_").take(24)}_${System.currentTimeMillis()}.mp4"
        val tempFile = File(context.cacheDir, safeFileName)

        var encoder: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var muxerStarted = false

        try {
            val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, bitRate)
                setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 2)
            }
            encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
            encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            val inputSurface = encoder.createInputSurface()
            encoder.start()

            muxer = MediaMuxer(tempFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            var trackIndex = -1
            val bufferInfo = MediaCodec.BufferInfo()

            // Pre-decode bitmaps once for smooth encoding
            val bgCache = mutableMapOf<String, Bitmap?>()
            val charCache = mutableMapOf<String, Bitmap?>()
            scenes.forEach { s ->
                val bgKey = if (s.localBgPath.isNotBlank()) s.localBgPath else s.bgKey
                if (!bgCache.containsKey(bgKey)) {
                    bgCache[bgKey] = loadBgBitmap(context, s)
                }
                val ch = characters.firstOrNull { it.id == s.characterId } ?: characters.firstOrNull()
                if (ch != null && !charCache.containsKey(ch.id) && ch.localImagePath.isNotBlank()) {
                    val f = File(ch.localImagePath)
                    charCache[ch.id] = if (f.exists()) BitmapFactory.decodeFile(f.absolutePath) else null
                }
            }

            val totalFrames = scenes.sumOf { ((it.durationMs.coerceIn(1000L, 30000L) / 1000f) * fps).toInt().coerceAtLeast(1) }
            var frameIndex = 0

            val activeEncoder = encoder
            val activeMuxer = muxer

            fun drainEncoder(endOfStream: Boolean) {
                if (endOfStream) activeEncoder.signalEndOfInputStream()
                while (true) {
                    val outIdx = activeEncoder.dequeueOutputBuffer(bufferInfo, 10_000L)
                    when {
                        outIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                            if (!endOfStream) break
                        }
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            if (muxerStarted) throw IllegalStateException("Output format changed twice")
                            trackIndex = activeMuxer.addTrack(activeEncoder.outputFormat)
                            activeMuxer.start()
                            muxerStarted = true
                        }
                        outIdx >= 0 -> {
                            val encoded = activeEncoder.getOutputBuffer(outIdx) ?: continue
                            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) {
                                bufferInfo.size = 0
                            }
                            if (bufferInfo.size > 0 && muxerStarted) {
                                encoded.position(bufferInfo.offset)
                                encoded.limit(bufferInfo.offset + bufferInfo.size)
                                bufferInfo.presentationTimeUs =
                                    ((frameIndex - 1).coerceAtLeast(0) * 1_000_000L) / fps
                                activeMuxer.writeSampleData(trackIndex, encoded, bufferInfo)
                            }
                            activeEncoder.releaseOutputBuffer(outIdx, false)
                            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                        }
                    }
                }
            }

            scenes.forEach { scene ->
                val ch = characters.firstOrNull { it.id == scene.characterId } ?: characters.first()
                val bgKey = if (scene.localBgPath.isNotBlank()) scene.localBgPath else scene.bgKey
                val bgBmp = bgCache[bgKey]
                val charBmp = charCache[ch.id]
                val sceneFrames = ((scene.durationMs.coerceIn(1000L, 30000L) / 1000f) * fps).toInt().coerceAtLeast(1)

                for (sf in 0 until sceneFrames) {
                    val progress = sf.toFloat() / sceneFrames
                    val tSec = sf.toFloat() / fps
                    val canvas = inputSurface.lockCanvas(null)
                    try {
                        drawExportFrame(
                            canvas = canvas,
                            width = width,
                            height = height,
                            scene = scene,
                            character = ch,
                            bgBitmap = bgBmp,
                            charBitmap = charBmp,
                            progress = progress,
                            tSec = tSec
                        )
                    } finally {
                        inputSurface.unlockCanvasAndPost(canvas)
                    }
                    frameIndex++
                    drainEncoder(false)
                    if (frameIndex % 3 == 0 || frameIndex == totalFrames) {
                        onProgress((frameIndex.toFloat() / totalFrames).coerceIn(0f, 1f))
                    }
                }
            }

            drainEncoder(true)
            bgCache.values.forEach { it?.recycle() }
            charCache.values.forEach { it?.recycle() }

            encoder.stop()
            encoder.release()
            encoder = null
            if (muxerStarted) {
                muxer.stop()
                muxerStarted = false
            }
            muxer.release()
            muxer = null

            val uriString = saveToMediaStore(context, tempFile, safeFileName)
            val size = tempFile.length()
            tempFile.delete()
            Result.success(ExportResult(safeFileName, uriString, size))
        } catch (e: Exception) {
            Log.e(TAG, "MP4 export failed", e)
            try {
                encoder?.stop()
            } catch (_: Exception) {
            }
            try {
                encoder?.release()
            } catch (_: Exception) {
            }
            try {
                if (muxerStarted) muxer?.stop()
            } catch (_: Exception) {
            }
            try {
                muxer?.release()
            } catch (_: Exception) {
            }
            tempFile.delete()
            Result.failure(e)
        }
    }

    private fun loadBgBitmap(context: Context, scene: Scene): Bitmap? {
        if (scene.localBgPath.isNotBlank()) {
            val f = File(scene.localBgPath)
            if (f.exists()) return BitmapFactory.decodeFile(f.absolutePath)
        }
        val resId = bgDrawableRes(scene.bgKey) ?: return null
        return BitmapFactory.decodeResource(context.resources, resId)
    }

    private fun saveToMediaStore(context: Context, source: File, displayName: String): String {
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/ToonReel")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
            ?: return source.absolutePath
        resolver.openOutputStream(uri)?.use { out ->
            FileInputStream(source).use { input -> input.copyTo(out) }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            values.clear()
            values.put(MediaStore.Video.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        }
        return uri.toString()
    }

    private fun drawExportFrame(
        canvas: Canvas,
        width: Int,
        height: Int,
        scene: Scene,
        character: CustomCharacter,
        bgBitmap: Bitmap?,
        charBitmap: Bitmap?,
        progress: Float,
        tSec: Float
    ) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val emotion = Emotion.fromRaw(scene.emotion)
        val talkBounce = abs(sin(tSec * 14f))

        // Background
        if (bgBitmap != null) {
            val dst = Rect(0, 0, width, height)
            canvas.drawBitmap(bgBitmap, null, dst, paint)
        } else {
            paint.color = when (scene.bgKey) {
                "speedlines" -> Color.parseColor("#FF8C42")
                "studio_coral" -> Color.parseColor("#FF5A36")
                "park_day" -> Color.parseColor("#6DD5FA")
                else -> Color.parseColor("#1E2235")
            }
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        }

        // Character
        if (charBitmap != null) {
            val targetH = height * 0.78f
            val ratio = charBitmap.width.toFloat() / charBitmap.height.coerceAtLeast(1)
            val targetW = targetH * ratio
            val left = (width - targetW) / 2f
            val top = height - targetH - talkBounce * 14f
            canvas.drawBitmap(charBitmap, null, RectF(left, top, left + targetW, top + targetH), paint)
        } else {
            val unit = min(width, height) * 0.2f
            val cx = width / 2f
            val headCy = height * 0.42f - talkBounce * 10f
            val hoodieColor = try {
                Color.parseColor(character.hoodieColorHex)
            } catch (_: Exception) {
                Color.parseColor("#FF5A36")
            }
            val skinColor = try {
                Color.parseColor(character.skinColorHex)
            } catch (_: Exception) {
                Color.parseColor("#E9B48E")
            }
            val ink = Color.parseColor("#14151C")
            // Torso
            paint.style = Paint.Style.FILL
            paint.color = hoodieColor
            canvas.drawRoundRect(
                RectF(cx - unit * 0.9f, headCy + unit * 0.72f, cx + unit * 0.9f, height.toFloat() + 20f),
                unit * 0.4f, unit * 0.4f, paint
            )
            // Head
            paint.color = skinColor
            canvas.drawOval(
                RectF(cx - unit * 0.75f, headCy - unit * 0.8f, cx + unit * 0.75f, headCy + unit * 0.8f),
                paint
            )
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 6f
            paint.color = ink
            canvas.drawOval(
                RectF(cx - unit * 0.75f, headCy - unit * 0.8f, cx + unit * 0.75f, headCy + unit * 0.8f),
                paint
            )
            // Hair cap
            paint.style = Paint.Style.FILL
            paint.color = Color.parseColor("#231F20")
            val hair = HairStyle.fromRaw(character.hairStyle)
            canvas.drawArc(
                RectF(cx - unit * 0.76f, headCy - unit * 0.92f, cx + unit * 0.76f, headCy - unit * 0.05f),
                180f, 180f, true, paint
            )
            if (hair == HairStyle.BUN) {
                canvas.drawCircle(cx, headCy - unit * 1.0f, unit * 0.34f, paint)
            }
            // Eyes
            paint.color = Color.WHITE
            canvas.drawCircle(cx - unit * 0.28f, headCy - unit * 0.05f, unit * 0.14f, paint)
            canvas.drawCircle(cx + unit * 0.28f, headCy - unit * 0.05f, unit * 0.14f, paint)
            paint.color = ink
            canvas.drawCircle(cx - unit * 0.28f, headCy - unit * 0.05f, unit * 0.08f, paint)
            canvas.drawCircle(cx + unit * 0.28f, headCy - unit * 0.05f, unit * 0.08f, paint)
            // Talking mouth
            val openH = unit * (0.08f + talkBounce * 0.22f)
            paint.color = Color.parseColor("#6B1E1E")
            canvas.drawOval(
                RectF(cx - unit * 0.22f, headCy + unit * 0.28f, cx + unit * 0.22f, headCy + unit * 0.28f + openH),
                paint
            )
            // Dramatic lines on shocked/angry
            if (emotion == Emotion.SHOCKED || emotion == Emotion.ANGRY) {
                paint.color = Color.argb(120, 255, 255, 255)
                paint.strokeWidth = 4f
                for (i in 0 until 16) {
                    val a = i * (2 * PI / 16)
                    canvas.drawLine(
                        (cx + cos(a) * unit * 1.8).toFloat(),
                        (headCy + sin(a) * unit * 1.8).toFloat(),
                        (cx + cos(a) * width).toFloat(),
                        (headCy + sin(a) * width).toFloat(),
                        paint
                    )
                }
            }
        }

        // Subtitle comic box
        val pad = width * 0.04f
        val boxTop = height * 0.78f
        val boxRect = RectF(pad, boxTop, width - pad, height - pad * 0.8f)
        paint.style = Paint.Style.FILL
        paint.color = Color.parseColor("#FFFBF2")
        canvas.drawRoundRect(boxRect, 20f, 20f, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 5f
        paint.color = Color.parseColor("#14151C")
        canvas.drawRoundRect(boxRect, 20f, 20f, paint)

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#14151C")
            textSize = (height * 0.045f).coerceIn(18f, 34f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val visibleChars = (scene.dialogue.length * (progress * 1.3f).coerceIn(0.2f, 1f)).toInt()
        val shown = scene.dialogue.take(visibleChars.coerceAtLeast(1))
        val textX = width / 2f
        val textY = boxRect.centerY() + textPaint.textSize * 0.35f
        canvas.drawText(shown.take(62), textX, textY, textPaint)
    }
}
