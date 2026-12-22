package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class ScriptLanguage(val displayName: String, val hint: String) {
    HINGLISH("Hinglish", "Relatable Hindi-English mix (Not Your Type vibe)"),
    HINDI("Hindi", "Pure Devanagari Hindi comedy narration"),
    ENGLISH("English", "Punchy conversational English storytelling");

    companion object {
        fun fromRaw(raw: String?): ScriptLanguage =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: HINGLISH
    }
}

enum class CanvasRatio(val label: String, val widthRatio: Float, val heightRatio: Float) {
    LANDSCAPE_16_9("16:9 YouTube", 16f, 9f),
    VERTICAL_9_16("9:16 Shorts", 9f, 16f);

    companion object {
        fun fromRaw(raw: String?): CanvasRatio =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: LANDSCAPE_16_9
    }
}

enum class Emotion(val label: String, val badge: String) {
    HAPPY("Happy", "😊"),
    SHOCKED("Shocked", "😱"),
    ANGRY("Angry", "😡"),
    DEADPAN("Deadpan", "😐"),
    CRYING("Crying", "😭"),
    LAUGHING("Laughing", "🤣"),
    SMUG("Smug", "😏"),
    EXPLAINING("Explaining", "🗣️");

    companion object {
        fun fromRaw(raw: String?): Emotion =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: EXPLAINING
    }
}

enum class CameraAction(val label: String) {
    WIDE("Wide Shot"),
    CLOSE_UP("Close Up"),
    DRAMATIC_ZOOM("Drama Zoom"),
    SHAKE("Impact Shake"),
    PAN_LEFT("Pan Left"),
    PAN_RIGHT("Pan Right");

    companion object {
        fun fromRaw(raw: String?): CameraAction =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: WIDE
    }
}

enum class SfxTag(val label: String) {
    NONE("None"),
    VINE_BOOM("Vine Boom"),
    POP("Pop"),
    DING("Idea Ding"),
    WHOOSH("Whoosh"),
    BRUH("Bruh Hit"),
    DRAMA_HIT("Drama Sting"),
    GASP("Shock Gasp");

    companion object {
        fun fromRaw(raw: String?): SfxTag =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: NONE
    }
}

enum class HairStyle(val label: String) {
    SPIKY("Spiky"),
    CURLY("Curly"),
    BUN("Mom Bun"),
    CAP("Back Cap"),
    GLASSES_NERD("Specs"),
    BALD_UNCLE("Uncle"),
    PONYTAIL("Ponytail");

    companion object {
        fun fromRaw(raw: String?): HairStyle =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: SPIKY
    }
}

data class VoiceOption(
    val id: String,
    val label: String,
    val vibe: String,
    val pitchHint: Float,
    val rateHint: Float
)

val VOICE_PRESETS = listOf(
    VoiceOption("Puck", "Puck", "Energetic & funny", 1.08f, 1.08f),
    VoiceOption("Fenrir", "Fenrir", "Dramatic loud guy", 0.88f, 1.04f),
    VoiceOption("Charon", "Charon", "Calm deadpan uncle", 0.78f, 0.96f),
    VoiceOption("Aoede", "Aoede", "Expressive female", 1.18f, 1.02f),
    VoiceOption("Kore", "Kore", "Strict mom / teacher", 1.06f, 0.98f)
)

data class BackgroundPreset(
    val key: String,
    val label: String
)

val BACKGROUND_PRESETS = listOf(
    BackgroundPreset("classroom", "Classroom"),
    BackgroundPreset("chai_tapri", "Chai Tapri"),
    BackgroundPreset("bedroom", "Bedroom"),
    BackgroundPreset("speedlines", "Speed Lines"),
    BackgroundPreset("studio_coral", "Comic Pop"),
    BackgroundPreset("night_drama", "Drama Dark"),
    BackgroundPreset("park_day", "Sunny Park")
)

@Keep
@IgnoreExtraProperties
data class Project(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val topic: String = "",
    val language: String = ScriptLanguage.HINGLISH.name,
    val aspectRatio: String = CanvasRatio.LANDSCAPE_16_9.name,
    val defaultBgKey: String = "bedroom",
    val sceneCount: Long = 0L,
    val totalDurationMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Scene(
    @DocumentId val id: String = "",
    val userId: String = "",
    val projectId: String = "",
    val orderIndex: Long = 0L,
    val speakerName: String = "Aarav",
    val characterId: String = "preset_aarav",
    val dialogue: String = "",
    val emotion: String = Emotion.EXPLAINING.name,
    val cameraAction: String = CameraAction.WIDE.name,
    val bgKey: String = "bedroom",
    val sfxTag: String = SfxTag.NONE.name,
    val durationMs: Long = 4000L,
    val localVoicePath: String = "",
    val localBgPath: String = "",
    val voiceName: String = "Puck",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CustomCharacter(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val stylePrompt: String = "",
    val defaultEmotion: String = Emotion.HAPPY.name,
    val hoodieColorHex: String = "#FF5A36",
    val skinColorHex: String = "#F5C7A9",
    val hairStyle: String = HairStyle.SPIKY.name,
    val voicePreset: String = "Puck",
    val localImagePath: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

// Built-in starter cast so creators can animate immediately without waiting
val BUILTIN_CHARACTERS = listOf(
    CustomCharacter(
        id = "preset_aarav",
        name = "Aarav (Host)",
        stylePrompt = "Funny Indian YouTube storyteller in coral hoodie with spiky hair",
        defaultEmotion = Emotion.EXPLAINING.name,
        hoodieColorHex = "#FF5A36",
        skinColorHex = "#E9B48E",
        hairStyle = HairStyle.SPIKY.name,
        voicePreset = "Puck"
    ),
    CustomCharacter(
        id = "preset_chintu",
        name = "Chintu (Bro)",
        stylePrompt = "Chaotic best friend with curly hair and bright teal tee",
        defaultEmotion = Emotion.LAUGHING.name,
        hoodieColorHex = "#2CE0B8",
        skinColorHex = "#DDA17A",
        hairStyle = HairStyle.CURLY.name,
        voicePreset = "Fenrir"
    ),
    CustomCharacter(
        id = "preset_mummy",
        name = "Mummy Ji",
        stylePrompt = "Strict yet hilarious Indian mom with bun and marigold dupatta",
        defaultEmotion = Emotion.ANGRY.name,
        hoodieColorHex = "#FFC83D",
        skinColorHex = "#E6B08A",
        hairStyle = HairStyle.BUN.name,
        voicePreset = "Kore"
    ),
    CustomCharacter(
        id = "preset_sharma",
        name = "Sharma Sir",
        stylePrompt = "Deadpan school teacher with glasses and blue shirt",
        defaultEmotion = Emotion.DEADPAN.name,
        hoodieColorHex = "#5D8BFF",
        skinColorHex = "#D89E79",
        hairStyle = HairStyle.GLASSES_NERD.name,
        voicePreset = "Charon"
    ),
    CustomCharacter(
        id = "preset_priya",
        name = "Priya",
        stylePrompt = "Witty college friend with ponytail and purple hoodie",
        defaultEmotion = Emotion.SMUG.name,
        hoodieColorHex = "#B37CFF",
        skinColorHex = "#EEBD99",
        hairStyle = HairStyle.PONYTAIL.name,
        voicePreset = "Aoede"
    )
)

data class GeneratedSceneDraft(
    val speakerName: String,
    val dialogue: String,
    val emotion: Emotion,
    val cameraAction: CameraAction,
    val bgKey: String,
    val sfxTag: SfxTag,
    val durationMs: Long
)

data class GeneratedScriptDraft(
    val title: String,
    val defaultBgKey: String,
    val scenes: List<GeneratedSceneDraft>
)
