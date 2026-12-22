package com.example.ui.studio

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.animation.AnimationStageView
import com.example.animation.CharacterAvatarThumbnail
import com.example.animation.bgDrawableRes
import com.example.model.BACKGROUND_PRESETS
import com.example.model.BUILTIN_CHARACTERS
import com.example.model.CameraAction
import com.example.model.CanvasRatio
import com.example.model.CustomCharacter
import com.example.model.Emotion
import com.example.model.Project
import com.example.model.Scene
import com.example.model.SfxTag
import com.example.model.VOICE_PRESETS
import com.example.ui.components.StudioEmptyState
import com.example.ui.components.StudioErrorBanner
import com.example.ui.components.formatTimecode
import com.example.ui.theme.ComicInk
import com.example.ui.theme.ComicMarigold
import com.example.ui.theme.DirectorCoral
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.VoiceTeal
import java.io.File

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditorScreen(
    project: Project?,
    scenesState: DataUiState<List<Scene>>,
    characters: List<CustomCharacter>,
    selectedSceneIndex: Int,
    isPlaying: Boolean,
    sceneElapsedMs: Long,
    useDeviceTtsFallback: Boolean,
    generatingVoiceSceneId: String?,
    batchVoiceProgress: String?,
    isGeneratingBg: Boolean,
    exportState: ExportUiState,
    errorMessage: String?,
    statusMessage: String?,
    onBack: () -> Unit,
    onDismissError: () -> Unit,
    onDismissStatus: () -> Unit,
    onToggleRatio: (CanvasRatio) -> Unit,
    onSelectScene: (Int) -> Unit,
    onTogglePlay: (List<Scene>) -> Unit,
    onRestart: (List<Scene>) -> Unit,
    onToggleDeviceTts: () -> Unit,
    onAddScene: (Project, Int) -> Unit,
    onDeleteScene: (String, String, Int) -> Unit,
    onMoveScene: (String, List<Scene>, Int, Int) -> Unit,
    onUpdateScene: (
        projectId: String,
        sceneId: String,
        speakerName: String?,
        characterId: String?,
        dialogue: String?,
        emotion: Emotion?,
        cameraAction: CameraAction?,
        bgKey: String?,
        sfxTag: SfxTag?,
        durationMs: Long?,
        voiceName: String?
    ) -> Unit,
    onPreviewSfx: (SfxTag) -> Unit,
    onGenerateVoice: (String, Scene) -> Unit,
    onGenerateAllVoices: (String, List<Scene>) -> Unit,
    onGenerateAiBg: (String, String, String) -> Unit,
    onExportMp4: (Project, List<Scene>) -> Unit,
    onResetExport: () -> Unit,
    onOpenAiWizard: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onBack() }

    if (project == null) {
        Box(modifier = modifier.fillMaxSize().padding(20.dp), contentAlignment = Alignment.Center) {
            StudioEmptyState(
                icon = Icons.Rounded.Videocam,
                title = "No Project Open",
                subtitle = "Create a new AI story or open one from your Projects tab.",
                primaryLabel = "Create AI Story",
                onPrimaryClick = onOpenAiWizard,
                secondaryLabel = "Go to Projects",
                onSecondaryClick = onBack
            )
        }
        return
    }

    val scenes = (scenesState as? DataUiState.Success)?.data.orEmpty()
    val safeIndex = selectedSceneIndex.coerceIn(0, (scenes.size - 1).coerceAtLeast(0))
    val currentScene = scenes.getOrNull(safeIndex)
    val currentRatio = CanvasRatio.fromRaw(project.aspectRatio)
    val charPool = characters.ifEmpty { BUILTIN_CHARACTERS }
    val activeChar = currentScene?.let { sc ->
        charPool.firstOrNull { it.id == sc.characterId }
            ?: charPool.firstOrNull { it.name.equals(sc.speakerName, ignoreCase = true) }
    } ?: charPool.first()

    var inspectorTab by remember { mutableIntStateOf(0) }
    var dialogueDraft by remember(currentScene?.id) { mutableStateOf(currentScene?.dialogue.orEmpty()) }
    var bgPrompt by remember { mutableStateOf("") }

    LaunchedEffect(currentScene?.dialogue) {
        if (currentScene != null && !isPlaying && currentScene.dialogue != dialogueDraft) {
            dialogueDraft = currentScene.dialogue
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 84.dp)
    ) {
        // 1. Compact Editor Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("editor_back_button")
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back to projects")
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = project.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${scenes.size} scenes · ${formatTimecode(scenes.sumOf { it.durationMs })}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Surface(
                color = StudioSurfaceElevated,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .clickable {
                        onToggleRatio(
                            if (currentRatio == CanvasRatio.LANDSCAPE_16_9) CanvasRatio.VERTICAL_9_16
                            else CanvasRatio.LANDSCAPE_16_9
                        )
                    }
                    .testTag("toggle_ratio_button")
            ) {
                Text(
                    text = if (currentRatio == CanvasRatio.VERTICAL_9_16) "9:16" else "16:9",
                    style = MaterialTheme.typography.labelSmall.copy(color = ComicMarigold, fontWeight = FontWeight.Bold),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)
                )
            }
            Spacer(modifier = Modifier.width(4.dp))
            Button(
                onClick = { onExportMp4(project, scenes) },
                enabled = scenes.isNotEmpty() && exportState !is ExportUiState.Exporting,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = VoiceTeal, contentColor = ComicInk),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                modifier = Modifier
                    .height(40.dp)
                    .testTag("export_mp4_button")
            ) {
                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("MP4", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
            }
        }

        // Banners
        if (!errorMessage.isNullOrBlank()) {
            StudioErrorBanner(
                message = errorMessage,
                onDismiss = onDismissError,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
            )
        }
        if (!statusMessage.isNullOrBlank()) {
            Surface(
                color = VoiceTeal.copy(alpha = 0.14f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 4.dp)
                    .clickable { onDismissStatus() }
            ) {
                Text(
                    text = statusMessage,
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                    color = VoiceTeal,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }
        if (batchVoiceProgress != null) {
            Surface(
                color = ComicMarigold.copy(alpha = 0.16f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 4.dp)
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(
                        color = ComicMarigold,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(batchVoiceProgress, style = MaterialTheme.typography.bodySmall, color = ComicMarigold)
                }
            }
        }

        // 2. Animation Stage Viewport
        if (currentScene != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                AnimationStageView(
                    scene = currentScene,
                    character = activeChar,
                    aspectRatio = currentRatio,
                    elapsedMs = sceneElapsedMs,
                    isPlaying = isPlaying,
                    modifier = if (currentRatio == CanvasRatio.VERTICAL_9_16) {
                        Modifier.width(210.dp)
                    } else {
                        Modifier.fillMaxWidth()
                    }
                )
            }

            // 3. Transport Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { onRestart(scenes) },
                        modifier = Modifier.testTag("restart_playback_button")
                    ) {
                        Icon(Icons.Rounded.Replay, contentDescription = "Restart from scene 1")
                    }
                    Surface(
                        color = DirectorCoral,
                        shape = CircleShape,
                        modifier = Modifier
                            .size(48.dp)
                            .clickable { onTogglePlay(scenes) }
                            .testTag("play_pause_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (isPlaying) "Pause preview" else "Play preview",
                                tint = Color.White,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "${formatTimecode(sceneElapsedMs)} / ${formatTimecode(currentScene.durationMs)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Scene ${safeIndex + 1} of ${scenes.size}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    FilterChip(
                        selected = useDeviceTtsFallback,
                        onClick = onToggleDeviceTts,
                        label = { Text("TTS", style = MaterialTheme.typography.labelSmall) },
                        leadingIcon = {
                            Icon(
                                Icons.AutoMirrored.Rounded.VolumeUp,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        modifier = Modifier.testTag("toggle_device_tts_chip")
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    IconButton(
                        onClick = { onGenerateAllVoices(project.id, scenes) },
                        enabled = generatingVoiceSceneId == null,
                        modifier = Modifier.testTag("generate_all_voices_button")
                    ) {
                        Icon(
                            Icons.Rounded.GraphicEq,
                            contentDescription = "Generate AI voiceovers for all scenes",
                            tint = VoiceTeal
                        )
                    }
                }
            }
        } else {
            Box(modifier = Modifier.padding(16.dp)) {
                StudioEmptyState(
                    icon = Icons.Rounded.Add,
                    title = "Add Your First Scene",
                    subtitle = "Tap below to drop a doodle character onto the stage.",
                    primaryLabel = "Add Scene",
                    onPrimaryClick = { onAddScene(project, 0) }
                )
            }
        }

        // 4. Storyboard Timeline Strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Storyboard Timeline",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            TextButton(
                onClick = { onAddScene(project, scenes.size) },
                modifier = Modifier.testTag("add_scene_button")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Add Scene")
            }
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            itemsIndexed(scenes, key = { _, s -> s.id }) { idx, scene ->
                val isSelected = idx == safeIndex
                val hasVoice = scene.localVoicePath.isNotBlank() && File(scene.localVoicePath).exists()
                Surface(
                    color = if (isSelected) DirectorCoral.copy(alpha = 0.2f) else StudioSurfaceElevated,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .width(122.dp)
                        .border(
                            width = if (isSelected) 2.dp else 1.dp,
                            color = if (isSelected) DirectorCoral else MaterialTheme.colorScheme.outlineVariant,
                            shape = RoundedCornerShape(12.dp)
                        )
                        .clickable { onSelectScene(idx) }
                        .testTag("timeline_scene_$idx")
                ) {
                    Column(modifier = Modifier.padding(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "#${idx + 1} ${Emotion.fromRaw(scene.emotion).badge}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = if (isSelected) ComicMarigold else MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                            if (hasVoice) {
                                Icon(
                                    Icons.Rounded.CheckCircle,
                                    contentDescription = "AI voice ready",
                                    tint = VoiceTeal,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = scene.dialogue,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "${scene.speakerName.substringBefore(" (")} · ${formatTimecode(scene.durationMs)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // 5. Scene Inspector Tabs
        if (currentScene != null) {
            Spacer(modifier = Modifier.height(10.dp))
            TabRow(
                selectedTabIndex = inspectorTab,
                containerColor = StudioSurface,
                contentColor = DirectorCoral
            ) {
                Tab(
                    selected = inspectorTab == 0,
                    onClick = { inspectorTab = 0 },
                    text = { Text("Script & Voice", maxLines = 1) },
                    icon = { Icon(Icons.Rounded.Subtitles, null, modifier = Modifier.size(18.dp)) }
                )
                Tab(
                    selected = inspectorTab == 1,
                    onClick = { inspectorTab = 1 },
                    text = { Text("Action & SFX", maxLines = 1) },
                    icon = { Icon(Icons.Rounded.Tune, null, modifier = Modifier.size(18.dp)) }
                )
                Tab(
                    selected = inspectorTab == 2,
                    onClick = { inspectorTab = 2 },
                    text = { Text("Background", maxLines = 1) },
                    icon = { Icon(Icons.Rounded.Image, null, modifier = Modifier.size(18.dp)) }
                )
            }

            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                when (inspectorTab) {
                    0 -> {
                        // Reorder & Delete Row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = { onMoveScene(project.id, scenes, safeIndex, safeIndex - 1) },
                                    enabled = safeIndex > 0
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Move scene earlier")
                                }
                                IconButton(
                                    onClick = { onMoveScene(project.id, scenes, safeIndex, safeIndex + 1) },
                                    enabled = safeIndex < scenes.lastIndex
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.ArrowForward, "Move scene later")
                                }
                            }
                            TextButton(
                                onClick = {
                                    onDeleteScene(project.id, currentScene.id, (safeIndex - 1).coerceAtLeast(0))
                                }
                            ) {
                                Icon(Icons.Rounded.DeleteOutline, null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Delete Scene", color = MaterialTheme.colorScheme.error)
                            }
                        }

                        // Dialogue editor
                        OutlinedTextField(
                            value = dialogueDraft,
                            onValueChange = { dialogueDraft = it },
                            label = { Text("Dialogue / Narration") },
                            minLines = 2,
                            maxLines = 4,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("scene_dialogue_input")
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    onUpdateScene(project.id, currentScene.id, null, null, dialogueDraft, null, null, null, null, null, null)
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("save_dialogue_button")
                            ) {
                                Text("Save Line")
                            }
                            Button(
                                onClick = {
                                    val updated = currentScene.copy(dialogue = dialogueDraft)
                                    onUpdateScene(project.id, currentScene.id, null, null, dialogueDraft, null, null, null, null, null, null)
                                    onGenerateVoice(project.id, updated)
                                },
                                enabled = generatingVoiceSceneId != currentScene.id,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = VoiceTeal, contentColor = ComicInk),
                                modifier = Modifier
                                    .weight(1.3f)
                                    .height(48.dp)
                                    .testTag("generate_scene_voice_button")
                            ) {
                                if (generatingVoiceSceneId == currentScene.id) {
                                    CircularProgressIndicator(color = ComicInk, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Voicing...")
                                } else {
                                    Icon(Icons.Rounded.Mic, null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("AI Voiceover")
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))
                        Text("Speaking Character", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            charPool.forEach { ch ->
                                val selected = ch.id == activeChar.id
                                Surface(
                                    color = if (selected) DirectorCoral.copy(alpha = 0.22f) else StudioSurfaceElevated,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .border(
                                            if (selected) 2.dp else 1.dp,
                                            if (selected) DirectorCoral else MaterialTheme.colorScheme.outlineVariant,
                                            RoundedCornerShape(12.dp)
                                        )
                                        .clickable {
                                            onUpdateScene(
                                                project.id,
                                                currentScene.id,
                                                ch.name,
                                                ch.id,
                                                null, null, null, null, null, null,
                                                ch.voicePreset
                                            )
                                        }
                                        .padding(horizontal = 10.dp, vertical = 8.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        CharacterAvatarThumbnail(ch, Modifier.size(30.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = ch.name.substringBefore(" ("),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        Text("AI Voice Preset", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            VOICE_PRESETS.forEach { vp ->
                                FilterChip(
                                    selected = currentScene.voiceName.equals(vp.id, ignoreCase = true),
                                    onClick = {
                                        onUpdateScene(project.id, currentScene.id, null, null, null, null, null, null, null, null, vp.id)
                                    },
                                    label = { Text("${vp.label} (${vp.vibe.substringBefore(" ")})") }
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "Scene Duration: ${formatTimecode(currentScene.durationMs)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Slider(
                            value = currentScene.durationMs.toFloat().coerceIn(1500f, 12000f),
                            onValueChange = { ms ->
                                onUpdateScene(project.id, currentScene.id, null, null, null, null, null, null, null, ms.toLong(), null)
                            },
                            valueRange = 1500f..12000f,
                            steps = 20
                        )
                    }

                    1 -> {
                        Text("Character Emotion", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(modifier = Modifier.height(6.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Emotion.entries.forEach { em ->
                                FilterChip(
                                    selected = Emotion.fromRaw(currentScene.emotion) == em,
                                    onClick = {
                                        onUpdateScene(project.id, currentScene.id, null, null, null, em, null, null, null, null, null)
                                    },
                                    label = { Text("${em.badge} ${em.label}") }
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))
                        Text("Camera Action", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(modifier = Modifier.height(6.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CameraAction.entries.forEach { cam ->
                                FilterChip(
                                    selected = CameraAction.fromRaw(currentScene.cameraAction) == cam,
                                    onClick = {
                                        onUpdateScene(project.id, currentScene.id, null, null, null, null, cam, null, null, null, null)
                                    },
                                    label = { Text(cam.label) }
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))
                        Text("Comic Sound Effect (tap to preview!)", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(modifier = Modifier.height(6.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SfxTag.entries.forEach { tag ->
                                FilterChip(
                                    selected = SfxTag.fromRaw(currentScene.sfxTag) == tag,
                                    onClick = {
                                        onUpdateScene(project.id, currentScene.id, null, null, null, null, null, null, tag, null, null)
                                        onPreviewSfx(tag)
                                    },
                                    label = { Text(tag.label) }
                                )
                            }
                        }
                    }

                    2 -> {
                        Text("Built-in Cartoon Sets", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(modifier = Modifier.height(8.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            BACKGROUND_PRESETS.forEach { bg ->
                                val selected = currentScene.bgKey == bg.key
                                val res = bgDrawableRes(bg.key)
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = StudioSurfaceElevated,
                                    modifier = Modifier
                                        .width(106.dp)
                                        .border(
                                            if (selected) 2.5.dp else 1.dp,
                                            if (selected) ComicMarigold else MaterialTheme.colorScheme.outlineVariant,
                                            RoundedCornerShape(12.dp)
                                        )
                                        .clickable {
                                            onUpdateScene(project.id, currentScene.id, null, null, null, null, null, bg.key, null, null, null)
                                        }
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        if (res != null) {
                                            Image(
                                                painter = painterResource(res),
                                                contentDescription = bg.label,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(54.dp)
                                                    .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
                                            )
                                        } else {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(54.dp)
                                                    .background(
                                                        when (bg.key) {
                                                            "speedlines" -> ComicMarigold
                                                            "studio_coral" -> DirectorCoral
                                                            "park_day" -> Color(0xFF6DD5FA)
                                                            else -> Color(0xFF1F2237)
                                                        }
                                                    )
                                            )
                                        }
                                        Text(
                                            text = bg.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.padding(vertical = 5.dp),
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))
                        Text("Or Generate Custom AI Background", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(modifier = Modifier.height(6.dp))
                        OutlinedTextField(
                            value = bgPrompt,
                            onValueChange = { bgPrompt = it },
                            placeholder = { Text("e.g., busy Indian railway station platform") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Button(
                            onClick = { onGenerateAiBg(project.id, currentScene.id, bgPrompt) },
                            enabled = !isGeneratingBg && bgPrompt.isNotBlank(),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = DirectorCoral, contentColor = Color.White),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                        ) {
                            if (isGeneratingBg) {
                                CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Drawing background (30–60s)...")
                            } else {
                                Icon(Icons.Rounded.AutoAwesome, null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Generate 16:9 AI Background")
                            }
                        }
                    }
                }
            }
        }
    }

    // Export Dialog
    when (exportState) {
        is ExportUiState.Exporting -> {
            AlertDialog(
                onDismissRequest = {},
                title = { Text("Rendering MP4 Video...") },
                text = {
                    Column {
                        Text("Encoding animation frames to video (${(exportState.progress * 100).toInt()}%)")
                        Spacer(modifier = Modifier.height(12.dp))
                        LinearProgressIndicator(
                            progress = { exportState.progress },
                            color = VoiceTeal,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                },
                confirmButton = {}
            )
        }
        is ExportUiState.Done -> {
            AlertDialog(
                onDismissRequest = onResetExport,
                title = { Text("Video Exported!") },
                text = {
                    Text("Saved \"${exportState.result.displayName}\" (${exportState.result.fileSizeBytes / 1024} KB) to Movies/ToonReel on your device.")
                },
                confirmButton = {
                    Button(onClick = onResetExport) { Text("Awesome!") }
                }
            )
        }
        is ExportUiState.Error -> {
            AlertDialog(
                onDismissRequest = onResetExport,
                title = { Text("Export Failed") },
                text = { Text(exportState.message) },
                confirmButton = {
                    Button(onClick = onResetExport) { Text("OK") }
                }
            )
        }
        ExportUiState.Idle -> {}
    }
}
