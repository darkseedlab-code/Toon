package com.example.animation

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.CameraAction
import com.example.model.CanvasRatio
import com.example.model.CustomCharacter
import com.example.model.Emotion
import com.example.model.HairStyle
import com.example.model.Scene
import com.example.model.SfxTag
import com.example.ui.theme.ComicInk
import com.example.ui.theme.ComicMarigold
import com.example.ui.theme.ComicPaper
import com.example.ui.theme.DirectorCoral
import com.example.ui.theme.FredokaFamily
import com.example.ui.theme.VoiceTeal
import java.io.File
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

fun parseHexColor(hex: String, fallback: Color = DirectorCoral): Color {
    return try {
        Color(android.graphics.Color.parseColor(hex))
    } catch (_: Exception) {
        fallback
    }
}

fun bgDrawableRes(bgKey: String): Int? = when (bgKey) {
    "classroom" -> R.drawable.img_bg_classroom_1797951505224
    "chai_tapri" -> R.drawable.img_bg_chai_tapri_1797951503468
    "bedroom" -> R.drawable.img_bg_bedroom_1797951504272
    else -> null
}

@Composable
fun AnimationStageView(
    scene: Scene,
    character: CustomCharacter,
    aspectRatio: CanvasRatio,
    elapsedMs: Long,
    isPlaying: Boolean,
    showSubtitles: Boolean = true,
    modifier: Modifier = Modifier
) {
    val emotion = Emotion.fromRaw(scene.emotion)
    val camera = CameraAction.fromRaw(scene.cameraAction)
    val sfx = SfxTag.fromRaw(scene.sfxTag)

    val charBitmap: Bitmap? = remember(character.localImagePath) {
        if (character.localImagePath.isNotBlank() && File(character.localImagePath).exists()) {
            try {
                BitmapFactory.decodeFile(character.localImagePath)
            } catch (_: Exception) {
                null
            }
        } else null
    }

    val customBgBitmap: Bitmap? = remember(scene.localBgPath) {
        if (scene.localBgPath.isNotBlank() && File(scene.localBgPath).exists()) {
            try {
                BitmapFactory.decodeFile(scene.localBgPath)
            } catch (_: Exception) {
                null
            }
        } else null
    }

    // Time-based animation factors
    val tSec = elapsedMs / 1000f
    val sceneProgress = (elapsedMs.toFloat() / scene.durationMs.coerceAtLeast(1000L)).coerceIn(0f, 1f)

    val cameraScale = when (camera) {
        CameraAction.WIDE -> 1.0f
        CameraAction.CLOSE_UP -> 1.24f
        CameraAction.DRAMATIC_ZOOM -> 1.0f + (sceneProgress * 0.32f)
        CameraAction.SHAKE -> 1.08f
        CameraAction.PAN_LEFT, CameraAction.PAN_RIGHT -> 1.16f
    }
    val shakeX = if (isPlaying && (camera == CameraAction.SHAKE || emotion == Emotion.ANGRY)) {
        sin(tSec * 42f) * (if (camera == CameraAction.SHAKE) 10f else 3f)
    } else 0f
    val shakeY = if (isPlaying && camera == CameraAction.SHAKE) {
        cos(tSec * 36f) * 6f
    } else 0f
    val panX = when (camera) {
        CameraAction.PAN_LEFT -> (0.5f - sceneProgress) * 48f
        CameraAction.PAN_RIGHT -> (sceneProgress - 0.5f) * 48f
        else -> 0f
    }

    val isTalking = isPlaying && sceneProgress < 0.92f
    val talkBounce = if (isTalking) kotlin.math.abs(sin(tSec * 14f)) else 0f
    val isBlinking = (tSec % 3.4f) > 3.24f

    val stageRatio = aspectRatio.widthRatio / aspectRatio.heightRatio

    Box(
        modifier = modifier
            .aspectRatio(stageRatio)
            .clip(RoundedCornerShape(18.dp))
            .border(2.5.dp, ComicInk, RoundedCornerShape(18.dp))
            .background(Color(0xFF1A1C26))
            .clipToBounds()
    ) {
        // 1. Background layer with camera transform
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = cameraScale
                    scaleY = cameraScale
                    translationX = panX + shakeX
                    translationY = shakeY
                }
        ) {
            when {
                customBgBitmap != null -> {
                    Image(
                        bitmap = customBgBitmap.asImageBitmap(),
                        contentDescription = "AI generated scene background",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                bgDrawableRes(scene.bgKey) != null -> {
                    Image(
                        painter = painterResource(bgDrawableRes(scene.bgKey)!!),
                        contentDescription = "${scene.bgKey} cartoon background",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                else -> {
                    ProceduralBackgroundCanvas(bgKey = scene.bgKey, tSec = tSec)
                }
            }

            // Dramatic speed lines overlay on Shocked/Angry/Drama Zoom
            if (emotion == Emotion.SHOCKED || emotion == Emotion.ANGRY || camera == CameraAction.DRAMATIC_ZOOM) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawComicSpeedLines(tSec, if (emotion == Emotion.ANGRY) DirectorCoral else Color.White)
                }
            }

            // 2. Character Layer (either AI-generated Bitmap or Expressive Vector Doodle Rig!)
            if (charBitmap != null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = 18.dp),
                    contentAlignment = Alignment.BottomCenter
                ) {
                    Image(
                        bitmap = charBitmap.asImageBitmap(),
                        contentDescription = character.name,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize(if (aspectRatio == CanvasRatio.VERTICAL_9_16) 0.72f else 0.86f)
                            .graphicsLayer {
                                translationY = -talkBounce * 18f
                                rotationZ = if (isTalking) sin(tSec * 9f) * 2.5f else 0f
                                scaleX = 1f + (if (isTalking) talkBounce * 0.045f else 0f)
                                scaleY = 1f - (if (isTalking) talkBounce * 0.03f else 0f)
                            }
                    )
                }
            } else {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = 12.dp)
                ) {
                    drawDoodleCharacter(
                        character = character,
                        emotion = emotion,
                        talkPhase = if (isTalking) talkBounce else 0f,
                        isBlinking = isBlinking,
                        tSec = tSec
                    )
                }
            }
        }

        // 3. Top-left speaker tag + emotion pill + SFX pop badge
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                color = ComicInk.copy(alpha = 0.84f),
                shape = RoundedCornerShape(99.dp),
                modifier = Modifier.border(1.5.dp, ComicMarigold, RoundedCornerShape(99.dp))
            ) {
                Text(
                    text = "${emotion.badge} ${scene.speakerName}",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = FredokaFamily,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    ),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (sfx != SfxTag.NONE && sceneProgress < 0.45f) {
                Spacer(modifier = Modifier.width(6.dp))
                val sfxScale = if (isPlaying) 1f + (1f - (sceneProgress / 0.45f)) * 0.2f else 1f
                Surface(
                    color = DirectorCoral,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .graphicsLayer {
                            scaleX = sfxScale
                            scaleY = sfxScale
                            rotationZ = -4f
                        }
                        .border(1.5.dp, ComicInk, RoundedCornerShape(8.dp))
                ) {
                    Text(
                        text = sfx.label.uppercase() + "!",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 9.sp
                        ),
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
        }

        // 4. Comic Speech / Subtitle Bubble at bottom (YouTube storytelling style!)
        if (showSubtitles && scene.dialogue.isNotBlank()) {
            val visibleChars = if (isPlaying) {
                (scene.dialogue.length * (sceneProgress * 1.35f).coerceIn(0.15f, 1f)).toInt()
            } else scene.dialogue.length
            val shownText = scene.dialogue.take(visibleChars.coerceAtLeast(1))

            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Surface(
                    color = ComicPaper.copy(alpha = 0.96f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .offset { IntOffset(0, if (isTalking) (-talkBounce * 3).toInt() else 0) }
                        .border(2.5.dp, ComicInk, RoundedCornerShape(14.dp))
                ) {
                    Text(
                        text = shownText,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontFamily = FredokaFamily,
                            fontWeight = FontWeight.SemiBold,
                            color = ComicInk,
                            fontSize = if (aspectRatio == CanvasRatio.VERTICAL_9_16) 13.sp else 14.sp,
                            lineHeight = 18.sp
                        ),
                        textAlign = TextAlign.Center,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ProceduralBackgroundCanvas(bgKey: String, tSec: Float) {
    Canvas(modifier = Modifier.fillMaxSize()) {
        when (bgKey) {
            "speedlines" -> {
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0xFFFFE066), Color(0xFFFF6B35)),
                        center = center,
                        radius = size.maxDimension * 0.7f
                    )
                )
                drawComicSpeedLines(tSec, Color(0xFFFFFFFF))
            }
            "studio_coral" -> {
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(Color(0xFFFF825E), Color(0xFFFF4D2D))
                    )
                )
                // Comic halftone dots
                val step = size.width / 14f
                for (x in 0..14) {
                    for (y in 0..8) {
                        drawCircle(
                            color = Color.White.copy(alpha = 0.16f),
                            radius = 5f,
                            center = Offset(x * step, y * step)
                        )
                    }
                }
            }
            "night_drama" -> {
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(Color(0xFF14182D), Color(0xFF2B1C42))
                    )
                )
                drawCircle(
                    color = ComicMarigold.copy(alpha = 0.2f),
                    radius = size.minDimension * 0.45f,
                    center = Offset(size.width * 0.5f, size.height * 0.36f)
                )
            }
            "park_day" -> {
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(Color(0xFF6DD5FA), Color(0xFFCCF2FF)),
                        endY = size.height * 0.65f
                    )
                )
                // Sun
                drawCircle(
                    color = Color(0xFFFFD93D),
                    radius = size.minDimension * 0.11f,
                    center = Offset(size.width * 0.82f, size.height * 0.2f)
                )
                // Rolling hills
                drawOval(
                    color = Color(0xFF6CCB64),
                    topLeft = Offset(-size.width * 0.2f, size.height * 0.58f),
                    size = Size(size.width * 0.9f, size.height * 0.6f)
                )
                drawOval(
                    color = Color(0xFF4CA84A),
                    topLeft = Offset(size.width * 0.3f, size.height * 0.62f),
                    size = Size(size.width * 0.95f, size.height * 0.6f)
                )
            }
            else -> {
                drawRect(color = Color(0xFF262A3E))
            }
        }
    }
}

private fun DrawScope.drawComicSpeedLines(tSec: Float, lineColor: Color) {
    val cx = size.width / 2f
    val cy = size.height * 0.45f
    val outer = size.maxDimension * 0.9f
    val inner = size.minDimension * 0.34f
    val lineCount = 24
    val offsetAngle = (tSec * 1.4f) % (2 * PI.toFloat() / lineCount)
    for (i in 0 until lineCount) {
        val angle = (i.toFloat() / lineCount) * 2f * PI.toFloat() + offsetAngle
        val dx = cos(angle)
        val dy = sin(angle)
        val start = Offset(cx + dx * (inner + (i % 3) * 14f), cy + dy * (inner + (i % 3) * 14f))
        val end = Offset(cx + dx * outer, cy + dy * outer)
        drawLine(
            color = lineColor.copy(alpha = if (i % 2 == 0) 0.45f else 0.22f),
            start = start,
            end = end,
            strokeWidth = if (i % 2 == 0) 5f else 2.5f,
            cap = StrokeCap.Round
        )
    }
}

fun DrawScope.drawDoodleCharacter(
    character: CustomCharacter,
    emotion: Emotion,
    talkPhase: Float,
    isBlinking: Boolean,
    tSec: Float
) {
    val hoodie = parseHexColor(character.hoodieColorHex, DirectorCoral)
    val skin = parseHexColor(character.skinColorHex, Color(0xFFE9B48E))
    val hair = HairStyle.fromRaw(character.hairStyle)
    val ink = Color(0xFF14151C)
    val strokeW = (size.minDimension * 0.022f).coerceIn(3f, 9f)

    val unit = size.minDimension * 0.22f
    val cx = size.width * 0.5f
    val bounceY = -talkPhase * unit * 0.11f
    val bodyBottom = size.height * 1.04f
    val headCy = size.height * 0.44f + bounceY
    val tiltDeg = when (emotion) {
        Emotion.SMUG -> 5f
        Emotion.SHOCKED -> sin(tSec * 28f) * 2f
        Emotion.ANGRY -> -3f
        Emotion.EXPLAINING -> sin(tSec * 5f) * 4f
        Emotion.LAUGHING -> sin(tSec * 16f) * 6f
        else -> 0f
    }

    // Shoulders & hoodie torso
    val torsoTop = headCy + unit * 0.72f
    val torsoPath = Path().apply {
        moveTo(cx - unit * 1.02f, bodyBottom)
        quadraticTo(cx - unit * 0.92f, torsoTop, cx, torsoTop - unit * 0.08f)
        quadraticTo(cx + unit * 0.92f, torsoTop, cx + unit * 1.02f, bodyBottom)
        close()
    }
    drawPath(torsoPath, color = hoodie)
    drawPath(torsoPath, color = ink, style = Stroke(width = strokeW, join = StrokeJoin.Round))

    // Hoodie strings / collar
    drawLine(
        color = Color.White,
        start = Offset(cx - unit * 0.18f, torsoTop + unit * 0.15f),
        end = Offset(cx - unit * 0.18f, torsoTop + unit * 0.65f),
        strokeWidth = strokeW * 0.6f,
        cap = StrokeCap.Round
    )
    drawLine(
        color = Color.White,
        start = Offset(cx + unit * 0.18f, torsoTop + unit * 0.15f),
        end = Offset(cx + unit * 0.18f, torsoTop + unit * 0.65f),
        strokeWidth = strokeW * 0.6f,
        cap = StrokeCap.Round
    )

    // Expressive hand gesture on Explaining / Shocked / Angry
    if (emotion == Emotion.EXPLAINING || emotion == Emotion.SHOCKED || emotion == Emotion.HAPPY) {
        val waveY = sin(tSec * 8f) * unit * 0.1f
        val handCenter = Offset(cx + unit * 1.08f, torsoTop + unit * 0.35f + waveY)
        drawCircle(skin, radius = unit * 0.24f, center = handCenter)
        drawCircle(ink, radius = unit * 0.24f, center = handCenter, style = Stroke(strokeW * 0.85f))
    }

    // Neck
    drawRect(
        color = skin,
        topLeft = Offset(cx - unit * 0.2f, headCy + unit * 0.5f),
        size = Size(unit * 0.4f, unit * 0.32f)
    )

    // Head with tilt
    withTransform({
        rotate(degrees = tiltDeg, pivot = Offset(cx, headCy))
    }) {
        // Ears
        drawCircle(skin, unit * 0.2f, Offset(cx - unit * 0.78f, headCy + unit * 0.05f))
        drawCircle(ink, unit * 0.2f, Offset(cx - unit * 0.78f, headCy + unit * 0.05f), style = Stroke(strokeW))
        drawCircle(skin, unit * 0.2f, Offset(cx + unit * 0.78f, headCy + unit * 0.05f))
        drawCircle(ink, unit * 0.2f, Offset(cx + unit * 0.78f, headCy + unit * 0.05f), style = Stroke(strokeW))

        // Face oval
        drawOval(
            color = skin,
            topLeft = Offset(cx - unit * 0.78f, headCy - unit * 0.82f),
            size = Size(unit * 1.56f, unit * 1.62f)
        )
        drawOval(
            color = ink,
            topLeft = Offset(cx - unit * 0.78f, headCy - unit * 0.82f),
            size = Size(unit * 1.56f, unit * 1.62f),
            style = Stroke(strokeW)
        )

        // Hair style
        val hairColor = Color(0xFF231F20)
        when (hair) {
            HairStyle.SPIKY -> {
                val p = Path().apply {
                    moveTo(cx - unit * 0.76f, headCy - unit * 0.2f)
                    lineTo(cx - unit * 0.85f, headCy - unit * 0.85f)
                    lineTo(cx - unit * 0.35f, headCy - unit * 0.7f)
                    lineTo(cx - unit * 0.1f, headCy - unit * 1.25f)
                    lineTo(cx + unit * 0.2f, headCy - unit * 0.8f)
                    lineTo(cx + unit * 0.58f, headCy - unit * 1.15f)
                    lineTo(cx + unit * 0.78f, headCy - unit * 0.2f)
                    quadraticTo(cx, headCy - unit * 0.65f, cx - unit * 0.76f, headCy - unit * 0.2f)
                    close()
                }
                drawPath(p, hairColor)
                drawPath(p, ink, style = Stroke(strokeW * 0.8f, join = StrokeJoin.Round))
            }
            HairStyle.CURLY -> {
                listOf(-0.55f to -0.68f, -0.25f to -0.86f, 0.1f to -0.9f, 0.45f to -0.78f, 0.68f to -0.5f, -0.7f to -0.42f).forEach { (ox, oy) ->
                    val c = Offset(cx + unit * ox, headCy + unit * oy)
                    drawCircle(hairColor, unit * 0.3f, c)
                    drawCircle(ink, unit * 0.3f, c, style = Stroke(strokeW * 0.75f))
                }
            }
            HairStyle.BUN -> {
                // Mom bun on top + bindi!
                drawCircle(hairColor, unit * 0.38f, Offset(cx, headCy - unit * 1.05f))
                drawCircle(ink, unit * 0.38f, Offset(cx, headCy - unit * 1.05f), style = Stroke(strokeW * 0.8f))
                drawArc(
                    color = hairColor,
                    startAngle = 180f,
                    sweepAngle = 180f,
                    useCenter = true,
                    topLeft = Offset(cx - unit * 0.78f, headCy - unit * 0.86f),
                    size = Size(unit * 1.56f, unit * 0.95f)
                )
                drawCircle(Color(0xFFD92626), unit * 0.06f, Offset(cx, headCy - unit * 0.22f))
            }
            HairStyle.CAP -> {
                drawArc(
                    color = Color(0xFF2874FF),
                    startAngle = 180f,
                    sweepAngle = 180f,
                    useCenter = true,
                    topLeft = Offset(cx - unit * 0.82f, headCy - unit * 0.98f),
                    size = Size(unit * 1.64f, unit * 1.15f)
                )
                drawRoundRect(
                    color = Color(0xFF1A52C4),
                    topLeft = Offset(cx - unit * 1.1f, headCy - unit * 0.44f),
                    size = Size(unit * 1.05f, unit * 0.2f),
                    cornerRadius = CornerRadius(12f, 12f)
                )
            }
            HairStyle.PONYTAIL -> {
                drawOval(
                    color = hairColor,
                    topLeft = Offset(cx + unit * 0.5f, headCy - unit * 0.6f),
                    size = Size(unit * 0.52f, unit * 0.9f)
                )
                drawArc(
                    color = hairColor,
                    startAngle = 180f,
                    sweepAngle = 180f,
                    useCenter = true,
                    topLeft = Offset(cx - unit * 0.78f, headCy - unit * 0.88f),
                    size = Size(unit * 1.56f, unit * 0.98f)
                )
            }
            HairStyle.BALD_UNCLE -> {
                drawCircle(hairColor, unit * 0.22f, Offset(cx - unit * 0.72f, headCy - unit * 0.22f))
                drawCircle(hairColor, unit * 0.22f, Offset(cx + unit * 0.72f, headCy - unit * 0.22f))
                // Mustache!
                drawRoundRect(
                    color = hairColor,
                    topLeft = Offset(cx - unit * 0.34f, headCy + unit * 0.2f),
                    size = Size(unit * 0.68f, unit * 0.14f),
                    cornerRadius = CornerRadius(10f, 10f)
                )
            }
            HairStyle.GLASSES_NERD -> {
                drawArc(
                    color = hairColor,
                    startAngle = 180f,
                    sweepAngle = 180f,
                    useCenter = true,
                    topLeft = Offset(cx - unit * 0.78f, headCy - unit * 0.9f),
                    size = Size(unit * 1.56f, unit * 0.9f)
                )
            }
        }

        // Cheeks blush
        drawOval(
            color = Color(0xFFFF7A7A).copy(alpha = 0.45f),
            topLeft = Offset(cx - unit * 0.56f, headCy + unit * 0.14f),
            size = Size(unit * 0.28f, unit * 0.15f)
        )
        drawOval(
            color = Color(0xFFFF7A7A).copy(alpha = 0.45f),
            topLeft = Offset(cx + unit * 0.28f, headCy + unit * 0.14f),
            size = Size(unit * 0.28f, unit * 0.15f)
        )

        // Eyes
        val leftEye = Offset(cx - unit * 0.3f, headCy - unit * 0.04f)
        val rightEye = Offset(cx + unit * 0.3f, headCy - unit * 0.04f)
        if (isBlinking || emotion == Emotion.LAUGHING) {
            listOf(leftEye, rightEye).forEach { e ->
                drawLine(ink, Offset(e.x - unit * 0.14f, e.y), Offset(e.x + unit * 0.14f, e.y), strokeW * 0.9f, StrokeCap.Round)
            }
        } else {
            val eyeRadius = if (emotion == Emotion.SHOCKED) unit * 0.19f else unit * 0.14f
            listOf(leftEye, rightEye).forEach { e ->
                drawCircle(Color.White, eyeRadius, e)
                drawCircle(ink, eyeRadius, e, style = Stroke(strokeW * 0.75f))
                val pupilR = if (emotion == Emotion.SHOCKED) eyeRadius * 0.35f else eyeRadius * 0.58f
                drawCircle(ink, pupilR, e)
                drawCircle(Color.White, pupilR * 0.35f, Offset(e.x - pupilR * 0.3f, e.y - pupilR * 0.3f))
            }
        }

        // Nerd glasses overlay
        if (hair == HairStyle.GLASSES_NERD) {
            drawRoundRect(
                color = ink,
                topLeft = Offset(leftEye.x - unit * 0.22f, leftEye.y - unit * 0.2f),
                size = Size(unit * 0.44f, unit * 0.38f),
                cornerRadius = CornerRadius(10f, 10f),
                style = Stroke(strokeW * 0.8f)
            )
            drawRoundRect(
                color = ink,
                topLeft = Offset(rightEye.x - unit * 0.22f, rightEye.y - unit * 0.2f),
                size = Size(unit * 0.44f, unit * 0.38f),
                cornerRadius = CornerRadius(10f, 10f),
                style = Stroke(strokeW * 0.8f)
            )
            drawLine(ink, Offset(leftEye.x + unit * 0.22f, leftEye.y), Offset(rightEye.x - unit * 0.22f, rightEye.y), strokeW * 0.8f)
        }

        // Crying tears
        if (emotion == Emotion.CRYING) {
            drawRoundRect(
                color = Color(0xFF4CC9F0),
                topLeft = Offset(leftEye.x - unit * 0.08f, leftEye.y + unit * 0.1f),
                size = Size(unit * 0.16f, unit * 0.45f),
                cornerRadius = CornerRadius(16f, 16f)
            )
            drawRoundRect(
                color = Color(0xFF4CC9F0),
                topLeft = Offset(rightEye.x - unit * 0.08f, rightEye.y + unit * 0.1f),
                size = Size(unit * 0.16f, unit * 0.45f),
                cornerRadius = CornerRadius(16f, 16f)
            )
        }

        // Eyebrows driven by emotion
        val browY = headCy - unit * 0.29f
        when (emotion) {
            Emotion.ANGRY -> {
                drawLine(ink, Offset(leftEye.x - unit * 0.18f, browY - unit * 0.08f), Offset(leftEye.x + unit * 0.16f, browY + unit * 0.08f), strokeW * 0.9f, StrokeCap.Round)
                drawLine(ink, Offset(rightEye.x - unit * 0.16f, browY + unit * 0.08f), Offset(rightEye.x + unit * 0.18f, browY - unit * 0.08f), strokeW * 0.9f, StrokeCap.Round)
            }
            Emotion.SHOCKED -> {
                drawLine(ink, Offset(leftEye.x - unit * 0.18f, browY - unit * 0.12f), Offset(leftEye.x + unit * 0.18f, browY - unit * 0.14f), strokeW * 0.85f, StrokeCap.Round)
                drawLine(ink, Offset(rightEye.x - unit * 0.18f, browY - unit * 0.14f), Offset(rightEye.x + unit * 0.18f, browY - unit * 0.12f), strokeW * 0.85f, StrokeCap.Round)
            }
            Emotion.CRYING -> {
                drawLine(ink, Offset(leftEye.x - unit * 0.18f, browY + unit * 0.06f), Offset(leftEye.x + unit * 0.16f, browY - unit * 0.08f), strokeW * 0.85f, StrokeCap.Round)
                drawLine(ink, Offset(rightEye.x - unit * 0.16f, browY - unit * 0.08f), Offset(rightEye.x + unit * 0.18f, browY + unit * 0.06f), strokeW * 0.85f, StrokeCap.Round)
            }
            Emotion.SMUG -> {
                drawLine(ink, Offset(leftEye.x - unit * 0.18f, browY), Offset(leftEye.x + unit * 0.16f, browY), strokeW * 0.85f, StrokeCap.Round)
                drawLine(ink, Offset(rightEye.x - unit * 0.16f, browY + unit * 0.02f), Offset(rightEye.x + unit * 0.18f, browY - unit * 0.1f), strokeW * 0.85f, StrokeCap.Round)
            }
            else -> {
                drawLine(ink, Offset(leftEye.x - unit * 0.16f, browY), Offset(leftEye.x + unit * 0.16f, browY), strokeW * 0.8f, StrokeCap.Round)
                drawLine(ink, Offset(rightEye.x - unit * 0.16f, browY), Offset(rightEye.x + unit * 0.16f, browY), strokeW * 0.8f, StrokeCap.Round)
            }
        }

        // Animated Talking Mouth
        val mouthCy = headCy + unit * 0.36f
        val openH = (unit * 0.08f + talkPhase * unit * 0.24f)
        when {
            emotion == Emotion.SHOCKED -> {
                drawOval(
                    color = Color(0xFF5A1818),
                    topLeft = Offset(cx - unit * 0.18f, mouthCy - openH * 0.6f),
                    size = Size(unit * 0.36f, (openH * 1.4f).coerceAtLeast(unit * 0.24f))
                )
                drawOval(
                    color = ink,
                    topLeft = Offset(cx - unit * 0.18f, mouthCy - openH * 0.6f),
                    size = Size(unit * 0.36f, (openH * 1.4f).coerceAtLeast(unit * 0.24f)),
                    style = Stroke(strokeW * 0.8f)
                )
            }
            emotion == Emotion.DEADPAN && talkPhase < 0.15f -> {
                drawLine(
                    ink,
                    Offset(cx - unit * 0.22f, mouthCy),
                    Offset(cx + unit * 0.22f, mouthCy),
                    strokeW * 0.85f,
                    StrokeCap.Round
                )
            }
            emotion == Emotion.ANGRY || emotion == Emotion.CRYING -> {
                drawOval(
                    color = Color(0xFF5A1818),
                    topLeft = Offset(cx - unit * 0.24f, mouthCy - openH * 0.35f),
                    size = Size(unit * 0.48f, (openH * 1.05f).coerceAtLeast(unit * 0.14f))
                )
                drawOval(
                    color = ink,
                    topLeft = Offset(cx - unit * 0.24f, mouthCy - openH * 0.35f),
                    size = Size(unit * 0.48f, (openH * 1.05f).coerceAtLeast(unit * 0.14f)),
                    style = Stroke(strokeW * 0.8f)
                )
            }
            else -> {
                if (talkPhase > 0.2f || emotion == Emotion.LAUGHING) {
                    drawArc(
                        color = Color(0xFF6B1E1E),
                        startAngle = 0f,
                        sweepAngle = 180f,
                        useCenter = true,
                        topLeft = Offset(cx - unit * 0.26f, mouthCy - unit * 0.12f),
                        size = Size(unit * 0.52f, (unit * 0.18f + openH).coerceAtLeast(unit * 0.2f))
                    )
                    drawArc(
                        color = ink,
                        startAngle = 0f,
                        sweepAngle = 180f,
                        useCenter = true,
                        topLeft = Offset(cx - unit * 0.26f, mouthCy - unit * 0.12f),
                        size = Size(unit * 0.52f, (unit * 0.18f + openH).coerceAtLeast(unit * 0.2f)),
                        style = Stroke(strokeW * 0.8f)
                    )
                } else {
                    drawArc(
                        color = ink,
                        startAngle = 15f,
                        sweepAngle = 150f,
                        useCenter = false,
                        topLeft = Offset(cx - unit * 0.24f, mouthCy - unit * 0.16f),
                        size = Size(unit * 0.48f, unit * 0.28f),
                        style = Stroke(strokeW * 0.85f, cap = StrokeCap.Round)
                    )
                }
            }
        }
    }
}

@Composable
fun CharacterAvatarThumbnail(
    character: CustomCharacter,
    modifier: Modifier = Modifier
) {
    val bitmap: Bitmap? = remember(character.localImagePath) {
        if (character.localImagePath.isNotBlank() && File(character.localImagePath).exists()) {
            try {
                BitmapFactory.decodeFile(character.localImagePath)
            } catch (_: Exception) {
                null
            }
        } else null
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(parseHexColor(character.hoodieColorHex, DirectorCoral).copy(alpha = 0.22f))
            .border(1.5.dp, ComicInk, RoundedCornerShape(14.dp)),
        contentAlignment = Alignment.Center
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = character.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawDoodleCharacter(
                    character = character,
                    emotion = Emotion.fromRaw(character.defaultEmotion),
                    talkPhase = 0f,
                    isBlinking = false,
                    tSec = 0f
                )
            }
        }
    }
}
