package com.example.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaPlayer
import android.speech.tts.TextToSpeech
import android.util.Log
import com.example.model.SfxTag
import com.example.model.VOICE_PRESETS
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

private const val TAG = "StudioAudioEngine"
private const val SAMPLE_RATE = 24000

class StudioAudioEngine(private val context: Context) {
    private var mediaPlayer: MediaPlayer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false

    init {
        try {
            tts = TextToSpeech(context.applicationContext) { status ->
                ttsReady = status == TextToSpeech.SUCCESS
                if (ttsReady) {
                    val indianLocale = Locale.forLanguageTag("en-IN")
                    val res = tts?.setLanguage(indianLocale)
                    if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                        tts?.setLanguage(Locale.US)
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Device TTS unavailable: ${e.message}")
        }
    }

    fun playVoiceover(
        localVoicePath: String,
        fallbackText: String,
        voicePresetId: String,
        useDeviceTtsFallback: Boolean,
        onDurationKnown: (Long) -> Unit = {},
        onComplete: () -> Unit = {}
    ) {
        stopVoiceover()
        if (localVoicePath.isNotBlank() && File(localVoicePath).exists()) {
            try {
                mediaPlayer = MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .build()
                    )
                    setDataSource(localVoicePath)
                    setOnPreparedListener { mp ->
                        onDurationKnown(mp.duration.toLong().coerceAtLeast(1000L))
                        mp.start()
                    }
                    setOnCompletionListener { onComplete() }
                    setOnErrorListener { _, what, extra ->
                        Log.w(TAG, "MediaPlayer error $what/$extra")
                        onComplete()
                        true
                    }
                    prepareAsync()
                }
                return
            } catch (e: Exception) {
                Log.e(TAG, "Failed to play voice WAV: ${e.message}", e)
            }
        }

        if (useDeviceTtsFallback && ttsReady && fallbackText.isNotBlank()) {
            val preset = VOICE_PRESETS.firstOrNull { it.id.equals(voicePresetId, ignoreCase = true) }
                ?: VOICE_PRESETS.first()
            tts?.setPitch(preset.pitchHint)
            tts?.setSpeechRate(preset.rateHint)
            tts?.speak(fallbackText, TextToSpeech.QUEUE_FLUSH, null, "scene_${System.currentTimeMillis()}")
        }
    }

    fun stopVoiceover() {
        try {
            mediaPlayer?.stop()
        } catch (_: Exception) {
        }
        try {
            mediaPlayer?.release()
        } catch (_: Exception) {
        }
        mediaPlayer = null
        try {
            tts?.stop()
        } catch (_: Exception) {
        }
    }

    suspend fun playSfx(tag: SfxTag) = withContext(Dispatchers.Default) {
        if (tag == SfxTag.NONE) return@withContext
        val samples = synthesizeSfx(tag) ?: return@withContext
        try {
            val bufferSize = maxOf(
                samples.size * 2,
                AudioTrack.getMinBufferSize(
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                )
            )
            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(SAMPLE_RATE)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(bufferSize)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
            track.write(samples, 0, samples.size)
            track.play()
            Thread.sleep(((samples.size.toFloat() / SAMPLE_RATE) * 1000L).toLong() + 40L)
            track.stop()
            track.release()
        } catch (e: Exception) {
            Log.w(TAG, "SFX playback error: ${e.message}")
        }
    }

    fun release() {
        stopVoiceover()
        try {
            tts?.shutdown()
        } catch (_: Exception) {
        }
        tts = null
    }

    private fun synthesizeSfx(tag: SfxTag): ShortArray? {
        val durationSec = when (tag) {
            SfxTag.VINE_BOOM -> 0.65f
            SfxTag.POP -> 0.12f
            SfxTag.DING -> 0.48f
            SfxTag.WHOOSH -> 0.30f
            SfxTag.BRUH -> 0.42f
            SfxTag.DRAMA_HIT -> 0.55f
            SfxTag.GASP -> 0.28f
            SfxTag.NONE -> return null
        }
        val count = (SAMPLE_RATE * durationSec).toInt()
        val pcm = ShortArray(count)
        var phase = 0.0
        for (i in 0 until count) {
            val t = i.toFloat() / SAMPLE_RATE
            val progress = i.toFloat() / count
            val v = when (tag) {
                SfxTag.VINE_BOOM -> {
                    val freq = 140.0 * exp(-t * 4.5) + 42.0
                    phase += 2.0 * PI * freq / SAMPLE_RATE
                    val env = exp(-t * 4.0)
                    (sin(phase) * 0.9 + sin(phase * 0.5) * 0.35) * env
                }
                SfxTag.POP -> {
                    val freq = 260.0 + progress * 520.0
                    phase += 2.0 * PI * freq / SAMPLE_RATE
                    val env = (1.0 - progress).coerceIn(0.0, 1.0)
                    sin(phase) * env * 0.75
                }
                SfxTag.DING -> {
                    val env = exp(-t * 6.0)
                    (sin(2.0 * PI * 1175.0 * t) * 0.6 + sin(2.0 * PI * 2350.0 * t) * 0.25) * env
                }
                SfxTag.WHOOSH -> {
                    val noise = (Random.nextDouble() * 2.0 - 1.0)
                    val env = sin(progress * PI)
                    noise * env * 0.45
                }
                SfxTag.BRUH -> {
                    val freq = 175.0 - progress * 75.0
                    phase += 2.0 * PI * freq / SAMPLE_RATE
                    val env = exp(-t * 3.2)
                    (sin(phase) + 0.35 * sin(phase * 2.0)) * env * 0.65
                }
                SfxTag.DRAMA_HIT -> {
                    val env = exp(-t * 4.5)
                    val chord = sin(2.0 * PI * 220.0 * t) +
                        sin(2.0 * PI * 233.08 * t) +
                        sin(2.0 * PI * 110.0 * t)
                    chord * 0.32 * env
                }
                SfxTag.GASP -> {
                    val freq = 320.0 + progress * 480.0
                    phase += 2.0 * PI * freq / SAMPLE_RATE
                    val env = sin(progress * PI) * 0.55
                    (sin(phase) * 0.5 + (Random.nextDouble() * 2.0 - 1.0) * 0.3) * env
                }
                SfxTag.NONE -> 0.0
            }
            pcm[i] = (v.coerceIn(-1.0, 1.0) * Short.MAX_VALUE).toInt().toShort()
        }
        return pcm
    }
}
