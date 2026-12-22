package com.example.ui.studio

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.animation.CharacterAvatarThumbnail
import com.example.animation.parseHexColor
import com.example.model.BUILTIN_CHARACTERS
import com.example.model.CustomCharacter
import com.example.model.Emotion
import com.example.model.HairStyle
import com.example.model.VOICE_PRESETS
import com.example.ui.components.StudioErrorBanner
import com.example.ui.theme.ComicInk
import com.example.ui.theme.ComicMarigold
import com.example.ui.theme.DirectorCoral
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.VoiceTeal

private val HOODIE_SWATCHES = listOf("#FF5A36", "#2CE0B8", "#FFC83D", "#5D8BFF", "#B37CFF", "#FF5C8A")
private val SKIN_SWATCHES = listOf("#F5CBA7", "#E9B48E", "#DDA17A", "#C6865B", "#A5673F")

@Composable
fun CharactersScreen(
    customCharactersState: DataUiState<List<CustomCharacter>>,
    isGenerating: Boolean,
    errorMessage: String?,
    statusMessage: String?,
    onDismissError: () -> Unit,
    onDismissStatus: () -> Unit,
    onCreateCharacter: (
        name: String,
        stylePrompt: String,
        emotion: Emotion,
        hoodieHex: String,
        skinHex: String,
        hair: HairStyle,
        voicePreset: String,
        generateAiArt: Boolean,
        onDone: () -> Unit
    ) -> Unit,
    onRegenerateArt: (CustomCharacter) -> Unit,
    onDeleteCharacter: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var showCreateSheet by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "Character Cast",
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Generate unique 2D cartoon characters with AI",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if (!errorMessage.isNullOrBlank()) {
            item { StudioErrorBanner(errorMessage, onDismissError) }
        }
        if (!statusMessage.isNullOrBlank()) {
            item {
                Surface(
                    color = VoiceTeal.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onDismissStatus() }
                ) {
                    Text(
                        text = statusMessage,
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                        color = VoiceTeal,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }

        // Generate AI Character CTA
        item {
            Button(
                onClick = { showCreateSheet = true },
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = DirectorCoral, contentColor = Color.White),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("open_ai_character_sheet_button")
            ) {
                Icon(Icons.Rounded.Brush, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Create AI Cartoon Character", style = MaterialTheme.typography.labelLarge)
            }
        }

        if (isGenerating) {
            item {
                Surface(
                    color = ComicMarigold.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, ComicMarigold.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(
                            color = ComicMarigold,
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = "Drawing your 2D character with Gemini Nano Banana (30–60s)...",
                            style = MaterialTheme.typography.bodySmall,
                            color = ComicMarigold
                        )
                    }
                }
            }
        }

        // User's Custom AI Characters
        val customList = (customCharactersState as? DataUiState.Success)?.data.orEmpty()
        if (customList.isNotEmpty()) {
            item {
                Text(
                    text = "Your Custom Cast (${customList.size})",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
            items(customList, key = { it.id }) { ch ->
                CharacterCard(
                    character = ch,
                    isCustom = true,
                    isBusy = isGenerating,
                    onRegenerate = { onRegenerateArt(ch) },
                    onDelete = { onDeleteCharacter(ch.id) }
                )
            }
        }

        // Built-in Starter Cast
        item {
            Text(
                text = "Built-in Starter Doodles",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(top = 6.dp)
            )
        }
        items(BUILTIN_CHARACTERS, key = { it.id }) { ch ->
            CharacterCard(
                character = ch,
                isCustom = false,
                isBusy = false,
                onRegenerate = {},
                onDelete = {}
            )
        }

        item { Spacer(modifier = Modifier.height(72.dp)) }
    }

    if (showCreateSheet) {
        CreateCharacterSheet(
            isGenerating = isGenerating,
            onDismiss = { showCreateSheet = false },
            onSubmit = { name, prompt, emotion, hoodieHex, skinHex, hair, voice, genAi ->
                onCreateCharacter(name, prompt, emotion, hoodieHex, skinHex, hair, voice, genAi) {
                    showCreateSheet = false
                }
            }
        )
    }
}

@Composable
private fun CharacterCard(
    character: CustomCharacter,
    isCustom: Boolean,
    isBusy: Boolean,
    onRegenerate: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        color = StudioSurfaceElevated,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CharacterAvatarThumbnail(
                character = character,
                modifier = Modifier.size(64.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = character.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (character.localImagePath.isNotBlank()) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Surface(
                            color = ComicMarigold.copy(alpha = 0.2f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = "AI ART",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = ComicMarigold,
                                    fontWeight = FontWeight.Bold
                                ),
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = character.stylePrompt.ifBlank { "Procedural animated doodle rig" },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        color = VoiceTeal.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.Mic, null, tint = VoiceTeal, modifier = Modifier.size(12.dp))
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = character.voicePreset,
                                style = MaterialTheme.typography.labelSmall.copy(color = VoiceTeal)
                            )
                        }
                    }
                    Text(
                        text = Emotion.fromRaw(character.defaultEmotion).badge + " " +
                            Emotion.fromRaw(character.defaultEmotion).label,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (isCustom) {
                Column {
                    IconButton(
                        onClick = onRegenerate,
                        enabled = !isBusy
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Regenerate AI art for ${character.name}",
                            tint = ComicMarigold,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(onClick = onDelete) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Delete ${character.name}",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun CreateCharacterSheet(
    isGenerating: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (
        name: String,
        prompt: String,
        emotion: Emotion,
        hoodieHex: String,
        skinHex: String,
        hair: HairStyle,
        voice: String,
        generateAiArt: Boolean
    ) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var name by remember { mutableStateOf("") }
    var prompt by remember { mutableStateOf("funny Indian college student with messy hair and headphones") }
    var emotion by remember { mutableStateOf(Emotion.HAPPY) }
    var hoodieHex by remember { mutableStateOf(HOODIE_SWATCHES.first()) }
    var skinHex by remember { mutableStateOf(SKIN_SWATCHES[1]) }
    var hair by remember { mutableStateOf(HairStyle.SPIKY) }
    var voice by remember { mutableStateOf(VOICE_PRESETS.first().id) }
    var generateAiArt by remember { mutableStateOf(true) }

    val previewChar = remember(name, emotion, hoodieHex, skinHex, hair) {
        CustomCharacter(
            id = "preview",
            name = name,
            defaultEmotion = emotion.name,
            hoodieColorHex = hoodieHex,
            skinColorHex = skinHex,
            hairStyle = hair.name
        )
    }

    ModalBottomSheet(
        onDismissRequest = { if (!isGenerating) onDismiss() },
        sheetState = sheetState,
        containerColor = StudioSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CharacterAvatarThumbnail(character = previewChar, modifier = Modifier.size(64.dp))
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = "New Cartoon Character",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Live rig preview + optional Gemini AI artwork",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Character name") },
                placeholder = { Text("e.g., Bunty, Boss Ji, Crush") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("character_name_input")
            )

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = prompt,
                onValueChange = { prompt = it },
                label = { Text("AI look description") },
                minLines = 2,
                maxLines = 3,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("character_prompt_input")
            )

            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Generate AI Artwork", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Uses Gemini Nano Banana 2.1 (30–60s). Turn off for instant doodle rig.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = generateAiArt,
                    onCheckedChange = { generateAiArt = it },
                    modifier = Modifier.testTag("toggle_ai_art_switch")
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
            Text("Outfit Color", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                HOODIE_SWATCHES.forEach { hex ->
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(parseHexColor(hex))
                            .border(
                                width = if (hoodieHex == hex) 3.dp else 1.5.dp,
                                color = if (hoodieHex == hex) Color.White else ComicInk,
                                shape = CircleShape
                            )
                            .clickable { hoodieHex = hex }
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Text("Skin Tone", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SKIN_SWATCHES.forEach { hex ->
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(parseHexColor(hex))
                            .border(
                                width = if (skinHex == hex) 3.dp else 1.5.dp,
                                color = if (skinHex == hex) Color.White else ComicInk,
                                shape = CircleShape
                            )
                            .clickable { skinHex = hex }
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Text("Hair Rig", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                HairStyle.entries.forEach { h ->
                    FilterChip(
                        selected = hair == h,
                        onClick = { hair = h },
                        label = { Text(h.label) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Text("Default AI Voice", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(modifier = Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                VOICE_PRESETS.forEach { v ->
                    FilterChip(
                        selected = voice == v.id,
                        onClick = { voice = v.id },
                        label = { Text("${v.label} · ${v.vibe}", style = MaterialTheme.typography.bodySmall) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))
            Button(
                onClick = { onSubmit(name, prompt, emotion, hoodieHex, skinHex, hair, voice, generateAiArt) },
                enabled = !isGenerating && name.isNotBlank(),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = DirectorCoral, contentColor = Color.White),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("submit_create_character_button")
            ) {
                if (isGenerating) {
                    CircularProgressIndicator(color = Color.White, strokeWidth = 2.5.dp, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Generating character...")
                } else {
                    Icon(
                        if (generateAiArt) Icons.Rounded.AutoAwesome else Icons.Rounded.Brush,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        if (generateAiArt) "Generate AI Character" else "Save Doodle Character",
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}
