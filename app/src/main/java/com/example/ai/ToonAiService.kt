package com.example.ai

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import com.example.model.CameraAction
import com.example.model.CustomCharacter
import com.example.model.Emotion
import com.example.model.GeneratedSceneDraft
import com.example.model.GeneratedScriptDraft
import com.example.model.ScriptLanguage
import com.example.model.SfxTag
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.AspectRatio
import com.google.firebase.ai.type.ImageConfig
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.ImageSize
import com.google.firebase.ai.type.InlineDataPart
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.SpeechConfig
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.Voice
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

private const val TAG = "ToonAiService"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val IMAGE_TIMEOUT_MS = 60_000L
private const val VOICE_TIMEOUT_MS = 45_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

data class GeneratedVoiceResult(
    val filePath: String,
    val estimatedDurationMs: Long
)

class ToonAiService(private val context: Context) {

    private val scriptSchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string(description = "Catchy YouTube storytelling video title (max 50 chars)"),
            "defaultBgKey" to Schema.enumeration(
                values = listOf("classroom", "chai_tapri", "bedroom", "speedlines", "studio_coral", "night_drama", "park_day"),
                description = "Best default background preset for the story"
            ),
            "scenes" to Schema.array(
                description = "Ordered list of punchy comic storyboard scenes",
                items = Schema.obj(
                    properties = mapOf(
                        "speakerName" to Schema.string(description = "Short character name speaking this line"),
                        "dialogue" to Schema.string(description = "Funny, relatable dialogue line (1 to 2 short sentences)"),
                        "emotion" to Schema.enumeration(
                            values = Emotion.entries.map { it.name },
                            description = "Character expression"
                        ),
                        "cameraAction" to Schema.enumeration(
                            values = CameraAction.entries.map { it.name },
                            description = "Dynamic camera motion for comedic timing"
                        ),
                        "bgKey" to Schema.enumeration(
                            values = listOf("classroom", "chai_tapri", "bedroom", "speedlines", "studio_coral", "night_drama", "park_day"),
                            description = "Scene background key"
                        ),
                        "sfxTag" to Schema.enumeration(
                            values = SfxTag.entries.map { it.name },
                            description = "Comic sound effect for this beat"
                        ),
                        "durationMs" to Schema.integer(description = "Estimated duration in milliseconds between 2500 and 7000")
                    )
                )
            )
        )
    )

    private fun scriptConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = scriptSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryScriptModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = scriptConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackScriptModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = scriptConfig(ThinkingLevel.MINIMAL)
        )
    }

    private val characterImageModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-nano-banana-2.1",
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.IMAGE)
            }
        )
    }

    private val backgroundImageModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-nano-banana-2.1",
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.IMAGE)
                imageConfig = ImageConfig.builder()
                    .setAspectRatio(AspectRatio.LANDSCAPE_16x9)
                    .setImageSize(ImageSize.SIZE_1K)
                    .build()
            }
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun generateStoryScript(
        topic: String,
        language: ScriptLanguage,
        sceneCount: Int,
        cast: List<CustomCharacter>
    ): Result<GeneratedScriptDraft> {
        val castNames = cast.take(8).joinToString(", ") { it.name }
        val langInstruction = when (language) {
            ScriptLanguage.HINGLISH -> "Write all dialogues in witty, relatable Hinglish (Roman script Hindi + English slang, like popular Indian 2D storytelling YouTubers such as Not Your Type)."
            ScriptLanguage.HINDI -> "Write all dialogues in lively Devanagari Hindi suitable for comedy storytelling."
            ScriptLanguage.ENGLISH -> "Write all dialogues in punchy, hilarious conversational English."
        }
        val prompt = """
            You are a viral 2D comedy storytelling YouTuber scriptwriter.
            Create a funny, fast-paced, relatable $sceneCount-scene animated story about:
            "$topic"

            $langInstruction
            Prefer using these characters where appropriate: $castNames.
            Keep every scene dialogue punchy (1 to 2 short sentences), great for lip-sync animation.
            Use dramatic zooms, shakes, speedlines, and comic SFX (VINE_BOOM, BRUH, DRAMA_HIT, POP, DING, GASP) on punchlines!
        """.trimIndent()

        return try {
            val jsonText = runWithFallback(primaryScriptModel, fallbackScriptModel) { model ->
                val buffer = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        buffer.append(delta)
                    }
                }
                buffer.toString()
            }
            if (jsonText.isBlank()) {
                return Result.failure(IllegalStateException("AI returned an empty script. Please try again."))
            }
            val root = JSONObject(jsonText)
            val title = root.optString("title", topic.take(40)).ifBlank { "Untitled Story" }
            val defaultBg = root.optString("defaultBgKey", "bedroom").ifBlank { "bedroom" }
            val arr = root.getJSONArray("scenes")
            val scenes = (0 until arr.length()).map { i ->
                val obj = arr.getJSONObject(i)
                GeneratedSceneDraft(
                    speakerName = obj.optString("speakerName", "Aarav").ifBlank { "Aarav" },
                    dialogue = obj.optString("dialogue", "...").ifBlank { "..." },
                    emotion = Emotion.fromRaw(obj.optString("emotion")),
                    cameraAction = CameraAction.fromRaw(obj.optString("cameraAction")),
                    bgKey = obj.optString("bgKey", defaultBg).ifBlank { defaultBg },
                    sfxTag = SfxTag.fromRaw(obj.optString("sfxTag")),
                    durationMs = obj.optLong("durationMs", 4000L).coerceIn(2200L, 8000L)
                )
            }
            if (scenes.isEmpty()) {
                Result.failure(IllegalStateException("No scenes were generated. Please refine your story prompt."))
            } else {
                Result.success(GeneratedScriptDraft(title, defaultBg, scenes))
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Script generation timed out", e)
            Result.failure(Exception("Script generation timed out. Please try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Script generation failed", e)
            Result.failure(e)
        }
    }

    suspend fun generateCharacterArtwork(
        name: String,
        stylePrompt: String,
        emotion: Emotion,
        hoodieColorHex: String
    ): Result<String> {
        val fullPrompt = """
            Expressive 2D cartoon storytelling character illustration of "$name": $stylePrompt.
            Expression: ${emotion.label.lowercase()}.
            Outfit accent color: $hoodieColorHex.
            Art style: bold clean black comic ink outlines, flat bright vector colors, big expressive eyes and eyebrows, Indian YouTube 2D animator doodle style, waist-up centered portrait, clean solid dark slate #1A1C26 studio backdrop with generous padding, NO text, NO speech bubbles, NO watermarks.
        """.trimIndent()

        return try {
            val bitmap: Bitmap? = withTimeout(IMAGE_TIMEOUT_MS) {
                val response = characterImageModel.generateContent(fullPrompt)
                response.candidates.firstOrNull()
                    ?.content?.parts?.filterIsInstance<ImagePart>()
                    ?.firstOrNull()?.image
            }
            if (bitmap == null) {
                return Result.failure(IllegalStateException("No character image was returned by the AI model."))
            }
            val savedPath = saveBitmapToAppStorage(bitmap, "characters", "char_${System.currentTimeMillis()}.png")
            Result.success(savedPath)
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Character generation timed out", e)
            Result.failure(Exception("Character image generation timed out after 60 seconds."))
        } catch (e: QuotaExceededException) {
            Log.e(TAG, "Character generation quota exceeded", e)
            Result.failure(Exception("Image generation quota exceeded. Try again later or check Blaze plan billing."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Character generation failed", e)
            Result.failure(e)
        }
    }

    suspend fun generateBackgroundArtwork(description: String): Result<String> {
        val prompt = """
            Flat 2D cartoon animation background scene: $description.
            Art style: clean thick black comic outlines, vibrant flat vector colors, YouTube storytelling cartoon background, wide 16:9 shot, completely empty with NO characters, NO people, NO text, NO letters, NO watermarks.
        """.trimIndent()

        return try {
            val bitmap: Bitmap? = withTimeout(IMAGE_TIMEOUT_MS) {
                val response = backgroundImageModel.generateContent(prompt)
                response.candidates.firstOrNull()
                    ?.content?.parts?.filterIsInstance<ImagePart>()
                    ?.firstOrNull()?.image
            }
            if (bitmap == null) {
                return Result.failure(IllegalStateException("No background image was returned by the AI model."))
            }
            val savedPath = saveBitmapToAppStorage(bitmap, "backgrounds", "bg_${System.currentTimeMillis()}.png")
            Result.success(savedPath)
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Background generation timed out", e)
            Result.failure(Exception("Background generation timed out after 60 seconds."))
        } catch (e: QuotaExceededException) {
            Result.failure(Exception("Image generation quota exceeded. Try again later."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Background generation failed", e)
            Result.failure(e)
        }
    }

    @OptIn(PublicPreviewAPI::class)
    suspend fun generateVoiceoverAudio(
        dialogue: String,
        emotion: Emotion,
        voicePresetId: String,
        sceneId: String
    ): Result<GeneratedVoiceResult> {
        return try {
            val ttsModel = Firebase.ai.generativeModel(
                modelName = "gemini-3.1-flash-tts-preview",
                generationConfig = generationConfig {
                    responseModalities = listOf(ResponseModality.AUDIO)
                    speechConfig = SpeechConfig(voice = Voice(voicePresetId))
                }
            )
            val directionPrompt = "Read this line aloud in a ${emotion.label.lowercase()}, expressive comedic YouTube storyteller voice without extra commentary: $dialogue"
            val audioPart = withTimeout(VOICE_TIMEOUT_MS) {
                val response = ttsModel.generateContent(content { text(directionPrompt) })
                response.candidates.firstOrNull()
                    ?.content?.parts?.filterIsInstance<InlineDataPart>()
                    ?.firstOrNull()
            }
            if (audioPart == null || audioPart.inlineData.isEmpty()) {
                return Result.failure(IllegalStateException("Voice model returned no audio bytes."))
            }
            val rawBytes = audioPart.inlineData
            val mime = audioPart.mimeType.lowercase()
            val wavBytes = if (mime.contains("wav") || mime.contains("mp3") || mime.contains("ogg")) {
                rawBytes
            } else {
                // Gemini TTS typically returns raw 24kHz 16-bit mono PCM (audio/L16)
                wrapPcmAsWav(rawBytes, sampleRate = 24000, channels = 1, bitsPerSample = 16)
            }
            val ext = if (mime.contains("mp3")) "mp3" else "wav"
            val file = saveBytesToAppStorage(wavBytes, "voices", "voice_${sceneId}_${System.currentTimeMillis()}.$ext")
            val durationMs = if (ext == "wav" && wavBytes.size > 44) {
                val pcmSize = wavBytes.size - 44
                ((pcmSize / (24000.0 * 2.0)) * 1000.0).toLong().coerceIn(1200L, 28000L)
            } else {
                (dialogue.length * 75L).coerceIn(2200L, 12000L)
            }
            Result.success(GeneratedVoiceResult(file.absolutePath, durationMs))
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Voiceover generation timed out", e)
            Result.failure(Exception("AI voiceover generation timed out. Please try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Voiceover generation failed", e)
            Result.failure(e)
        }
    }

    private suspend fun saveBitmapToAppStorage(bitmap: Bitmap, folder: String, fileName: String): String =
        withContext(Dispatchers.IO) {
            val dir = File(context.filesDir, folder).apply { mkdirs() }
            val file = File(dir, fileName)
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 95, out)
            }
            file.absolutePath
        }

    private suspend fun saveBytesToAppStorage(bytes: ByteArray, folder: String, fileName: String): File =
        withContext(Dispatchers.IO) {
            val dir = File(context.filesDir, folder).apply { mkdirs() }
            val file = File(dir, fileName)
            FileOutputStream(file).use { it.write(bytes) }
            file
        }

    private fun wrapPcmAsWav(
        pcmData: ByteArray,
        sampleRate: Int,
        channels: Int,
        bitsPerSample: Int
    ): ByteArray {
        val byteRate = sampleRate * channels * bitsPerSample / 8
        val blockAlign = channels * bitsPerSample / 8
        val totalDataLen = pcmData.size + 36
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt(totalDataLen)
            put("WAVE".toByteArray(Charsets.US_ASCII))
            put("fmt ".toByteArray(Charsets.US_ASCII))
            putInt(16) // PCM chunk size
            putShort(1) // AudioFormat PCM
            putShort(channels.toShort())
            putInt(sampleRate)
            putInt(byteRate)
            putShort(blockAlign.toShort())
            putShort(bitsPerSample.toShort())
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(pcmData.size)
        }.array()
        return ByteArrayOutputStream(44 + pcmData.size).use {
            it.write(header)
            it.write(pcmData)
            it.toByteArray()
        }
    }
}
