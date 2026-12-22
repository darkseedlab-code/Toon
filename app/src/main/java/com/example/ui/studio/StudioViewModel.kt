package com.example.ui.studio

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.ai.ToonAiService
import com.example.audio.StudioAudioEngine
import com.example.data.ToonReelRepository
import com.example.export.ExportResult
import com.example.export.VideoExporter
import com.example.model.BUILTIN_CHARACTERS
import com.example.model.CameraAction
import com.example.model.CanvasRatio
import com.example.model.CustomCharacter
import com.example.model.Emotion
import com.example.model.HairStyle
import com.example.model.Project
import com.example.model.Scene
import com.example.model.ScriptLanguage
import com.example.model.SfxTag
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val TAG = "StudioViewModel"

sealed interface DataUiState<out T> {
    data object Loading : DataUiState<Nothing>
    data class Success<T>(val data: T) : DataUiState<T>
    data class Error(val message: String) : DataUiState<Nothing>
}

sealed interface StudioTab {
    data object Projects : StudioTab
    data object Editor : StudioTab
    data object Characters : StudioTab
}

sealed interface ExportUiState {
    data object Idle : ExportUiState
    data class Exporting(val progress: Float) : ExportUiState
    data class Done(val result: ExportResult) : ExportUiState
    data class Error(val message: String) : ExportUiState
}

@OptIn(ExperimentalCoroutinesApi::class)
class StudioViewModel(
    private val userId: String,
    private val repository: ToonReelRepository,
    private val aiService: ToonAiService,
    private val audioEngine: StudioAudioEngine,
    private val appContext: Context
) : ViewModel() {

    private val _currentTab = MutableStateFlow<StudioTab>(StudioTab.Projects)
    val currentTab: StateFlow<StudioTab> = _currentTab.asStateFlow()

    private val _selectedProjectId = MutableStateFlow<String?>(null)
    val selectedProjectId: StateFlow<String?> = _selectedProjectId.asStateFlow()

    private val _selectedSceneIndex = MutableStateFlow(0)
    val selectedSceneIndex: StateFlow<Int> = _selectedSceneIndex.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _sceneElapsedMs = MutableStateFlow(0L)
    val sceneElapsedMs: StateFlow<Long> = _sceneElapsedMs.asStateFlow()

    private val _useDeviceTtsFallback = MutableStateFlow(true)
    val useDeviceTtsFallback: StateFlow<Boolean> = _useDeviceTtsFallback.asStateFlow()

    private val _isGeneratingScript = MutableStateFlow(false)
    val isGeneratingScript: StateFlow<Boolean> = _isGeneratingScript.asStateFlow()

    private val _isGeneratingCharacter = MutableStateFlow(false)
    val isGeneratingCharacter: StateFlow<Boolean> = _isGeneratingCharacter.asStateFlow()

    private val _isGeneratingBg = MutableStateFlow(false)
    val isGeneratingBg: StateFlow<Boolean> = _isGeneratingBg.asStateFlow()

    private val _generatingVoiceSceneId = MutableStateFlow<String?>(null)
    val generatingVoiceSceneId: StateFlow<String?> = _generatingVoiceSceneId.asStateFlow()

    private val _batchVoiceProgress = MutableStateFlow<String?>(null)
    val batchVoiceProgress: StateFlow<String?> = _batchVoiceProgress.asStateFlow()

    private val _actionError = MutableStateFlow<String?>(null)
    val actionError: StateFlow<String?> = _actionError.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _exportState = MutableStateFlow<ExportUiState>(ExportUiState.Idle)
    val exportState: StateFlow<ExportUiState> = _exportState.asStateFlow()

    private var playbackJob: Job? = null

    val projectsState: StateFlow<DataUiState<List<Project>>> =
        repository.observeProjects(userId)
            .map<List<Project>, DataUiState<List<Project>>> { DataUiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                emit(DataUiState.Error((firestoreError ?: error).message ?: "Failed to load projects"))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), DataUiState.Loading)

    val customCharactersState: StateFlow<DataUiState<List<CustomCharacter>>> =
        repository.observeCharacters(userId)
            .map<List<CustomCharacter>, DataUiState<List<CustomCharacter>>> { DataUiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                emit(DataUiState.Error((firestoreError ?: error).message ?: "Failed to load characters"))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), DataUiState.Loading)

    val allCharacters: StateFlow<List<CustomCharacter>> =
        customCharactersState.map { state ->
            val custom = (state as? DataUiState.Success)?.data.orEmpty()
            custom + BUILTIN_CHARACTERS
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), BUILTIN_CHARACTERS)

    val scenesState: StateFlow<DataUiState<List<Scene>>> =
        _selectedProjectId.flatMapLatest { pid ->
            if (pid.isNullOrBlank()) {
                flowOf(DataUiState.Success(emptyList()))
            } else {
                repository.observeScenes(userId, pid)
                    .map<List<Scene>, DataUiState<List<Scene>>> { DataUiState.Success(it) }
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        emit(DataUiState.Error((firestoreError ?: error).message ?: "Failed to load scenes"))
                    }
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), DataUiState.Success(emptyList()))

    val activeProject: StateFlow<Project?> = combine(projectsState, _selectedProjectId) { state, pid ->
        val list = (state as? DataUiState.Success)?.data.orEmpty()
        list.firstOrNull { it.id == pid } ?: list.firstOrNull()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    fun setTab(tab: StudioTab) {
        if (tab != StudioTab.Editor) stopPlayback()
        _currentTab.value = tab
    }

    fun openProject(projectId: String) {
        stopPlayback()
        _selectedProjectId.value = projectId
        _selectedSceneIndex.value = 0
        _sceneElapsedMs.value = 0L
        _currentTab.value = StudioTab.Editor
    }

    fun clearError() {
        _actionError.value = null
    }

    fun clearStatus() {
        _statusBanner.value = null
    }

    fun resetExportState() {
        _exportState.value = ExportUiState.Idle
    }

    fun toggleDeviceTtsFallback() {
        _useDeviceTtsFallback.value = !_useDeviceTtsFallback.value
    }

    fun selectScene(index: Int) {
        _selectedSceneIndex.value = index.coerceAtLeast(0)
        _sceneElapsedMs.value = 0L
        if (_isPlaying.value) {
            startPlaybackFrom(index)
        }
    }

    fun createSampleProject() {
        viewModelScope.launch {
            _actionError.value = null
            repository.createStarterSampleProject()
                .onSuccess { pid ->
                    _statusBanner.value = "Sample story ready! Hit Play to watch it."
                    openProject(pid)
                }
                .onFailure { _actionError.value = it.localizedMessage ?: "Could not create sample story." }
        }
    }

    fun generateAiStoryProject(
        topic: String,
        language: ScriptLanguage,
        sceneCount: Int,
        aspectRatio: CanvasRatio,
        onDone: () -> Unit
    ) {
        if (topic.isBlank()) {
            _actionError.value = "Please enter a story idea first."
            return
        }
        viewModelScope.launch {
            _isGeneratingScript.value = true
            _actionError.value = null
            try {
                val result = aiService.generateStoryScript(
                    topic = topic,
                    language = language,
                    sceneCount = sceneCount,
                    cast = allCharacters.value
                )
                result.onSuccess { draft ->
                    repository.createProjectWithScenes(
                        draft = draft,
                        topic = topic,
                        language = language,
                        aspectRatio = aspectRatio,
                        availableCharacters = allCharacters.value
                    ).onSuccess { pid ->
                        _statusBanner.value = "AI created \"${draft.title}\" (${draft.scenes.size} scenes)!"
                        onDone()
                        openProject(pid)
                    }.onFailure { err ->
                        _actionError.value = err.localizedMessage ?: "Failed to save generated story."
                    }
                }.onFailure { err ->
                    _actionError.value = err.localizedMessage ?: "AI script generation failed."
                }
            } catch (e: CancellationException) {
                throw e
            } finally {
                _isGeneratingScript.value = false
            }
        }
    }

    fun deleteProject(projectId: String) {
        viewModelScope.launch {
            if (_selectedProjectId.value == projectId) {
                stopPlayback()
                _selectedProjectId.value = null
                _currentTab.value = StudioTab.Projects
            }
            repository.deleteProject(projectId)
                .onFailure { _actionError.value = it.localizedMessage ?: "Failed to delete project." }
        }
    }

    fun updateProjectRatio(projectId: String, ratio: CanvasRatio) {
        viewModelScope.launch {
            repository.updateProjectMeta(projectId = projectId, aspectRatio = ratio)
                .onFailure { _actionError.value = it.localizedMessage ?: "Failed to update ratio." }
        }
    }

    fun addScene(project: Project, currentCount: Int) {
        viewModelScope.launch {
            repository.addScene(project.id, currentCount, project.defaultBgKey)
                .onSuccess { _selectedSceneIndex.value = currentCount }
                .onFailure { _actionError.value = it.localizedMessage ?: "Could not add scene." }
        }
    }

    fun deleteScene(projectId: String, sceneId: String, newIndex: Int) {
        stopPlayback()
        viewModelScope.launch {
            repository.deleteScene(projectId, sceneId)
                .onSuccess { _selectedSceneIndex.value = newIndex.coerceAtLeast(0) }
                .onFailure { _actionError.value = it.localizedMessage ?: "Could not delete scene." }
        }
    }

    fun moveScene(projectId: String, scenes: List<Scene>, fromIndex: Int, toIndex: Int) {
        if (toIndex !in scenes.indices || fromIndex == toIndex) return
        viewModelScope.launch {
            repository.swapScenes(projectId, scenes[fromIndex], scenes[toIndex])
                .onSuccess { _selectedSceneIndex.value = toIndex }
                .onFailure { _actionError.value = it.localizedMessage ?: "Could not reorder scenes." }
        }
    }

    fun updateSceneField(
        projectId: String,
        sceneId: String,
        speakerName: String? = null,
        characterId: String? = null,
        dialogue: String? = null,
        emotion: Emotion? = null,
        cameraAction: CameraAction? = null,
        bgKey: String? = null,
        sfxTag: SfxTag? = null,
        durationMs: Long? = null,
        voiceName: String? = null
    ) {
        viewModelScope.launch {
            repository.updateScene(
                projectId = projectId,
                sceneId = sceneId,
                speakerName = speakerName,
                characterId = characterId,
                dialogue = dialogue,
                emotion = emotion?.name,
                cameraAction = cameraAction?.name,
                bgKey = bgKey,
                sfxTag = sfxTag?.name,
                durationMs = durationMs,
                voiceName = voiceName
            ).onFailure { _actionError.value = it.localizedMessage ?: "Failed to save scene edit." }
        }
    }

    fun previewSfx(tag: SfxTag) {
        viewModelScope.launch {
            audioEngine.playSfx(tag)
        }
    }

    fun generateVoiceForScene(projectId: String, scene: Scene) {
        viewModelScope.launch {
            _generatingVoiceSceneId.value = scene.id
            _actionError.value = null
            try {
                val res = aiService.generateVoiceoverAudio(
                    dialogue = scene.dialogue,
                    emotion = Emotion.fromRaw(scene.emotion),
                    voicePresetId = scene.voiceName.ifBlank { "Puck" },
                    sceneId = scene.id
                )
                res.onSuccess { voice ->
                    repository.updateScene(
                        projectId = projectId,
                        sceneId = scene.id,
                        localVoicePath = voice.filePath,
                        durationMs = voice.estimatedDurationMs.coerceIn(1500L, 25000L)
                    ).onSuccess {
                        _statusBanner.value = "AI Voiceover ready for ${scene.speakerName}!"
                        audioEngine.playVoiceover(
                            localVoicePath = voice.filePath,
                            fallbackText = "",
                            voicePresetId = scene.voiceName,
                            useDeviceTtsFallback = false
                        )
                    }.onFailure { _actionError.value = it.localizedMessage }
                }.onFailure { err ->
                    _actionError.value = err.localizedMessage ?: "AI Voiceover failed."
                }
            } catch (e: CancellationException) {
                throw e
            } finally {
                _generatingVoiceSceneId.value = null
            }
        }
    }

    fun generateAllVoices(projectId: String, scenes: List<Scene>) {
        if (scenes.isEmpty()) return
        viewModelScope.launch {
            _actionError.value = null
            try {
                scenes.forEachIndexed { idx, scene ->
                    _batchVoiceProgress.value = "Generating voice ${idx + 1}/${scenes.size}..."
                    _generatingVoiceSceneId.value = scene.id
                    val res = aiService.generateVoiceoverAudio(
                        dialogue = scene.dialogue,
                        emotion = Emotion.fromRaw(scene.emotion),
                        voicePresetId = scene.voiceName.ifBlank { "Puck" },
                        sceneId = scene.id
                    )
                    res.onSuccess { voice ->
                        repository.updateScene(
                            projectId = projectId,
                            sceneId = scene.id,
                            localVoicePath = voice.filePath,
                            durationMs = voice.estimatedDurationMs.coerceIn(1500L, 25000L)
                        )
                    }.onFailure { err ->
                        _actionError.value = "Stopped at scene ${idx + 1}: ${err.localizedMessage ?: "Voiceover failed."}"
                        return@launch
                    }
                }
                _statusBanner.value = "All ${scenes.size} AI voiceovers generated!"
            } catch (e: CancellationException) {
                throw e
            } finally {
                _generatingVoiceSceneId.value = null
                _batchVoiceProgress.value = null
            }
        }
    }

    fun generateAiBackgroundForScene(projectId: String, sceneId: String, prompt: String) {
        if (prompt.isBlank()) {
            _actionError.value = "Enter a background description first."
            return
        }
        viewModelScope.launch {
            _isGeneratingBg.value = true
            _actionError.value = null
            try {
                val res = aiService.generateBackgroundArtwork(prompt)
                res.onSuccess { path ->
                    repository.updateScene(
                        projectId = projectId,
                        sceneId = sceneId,
                        localBgPath = path
                    ).onSuccess {
                        _statusBanner.value = "AI Background applied!"
                    }.onFailure { _actionError.value = it.localizedMessage }
                }.onFailure { err ->
                    _actionError.value = err.localizedMessage ?: "AI Background generation failed."
                }
            } catch (e: CancellationException) {
                throw e
            } finally {
                _isGeneratingBg.value = false
            }
        }
    }

    fun createCharacter(
        name: String,
        stylePrompt: String,
        defaultEmotion: Emotion,
        hoodieColorHex: String,
        skinColorHex: String,
        hairStyle: HairStyle,
        voicePreset: String,
        generateAiArt: Boolean,
        onDone: () -> Unit
    ) {
        if (name.isBlank()) {
            _actionError.value = "Please enter a character name."
            return
        }
        viewModelScope.launch {
            _isGeneratingCharacter.value = true
            _actionError.value = null
            try {
                var imagePath = ""
                if (generateAiArt) {
                    val imgRes = aiService.generateCharacterArtwork(
                        name = name,
                        stylePrompt = stylePrompt.ifBlank { "cheerful Indian cartoon storyteller doodle" },
                        emotion = defaultEmotion,
                        hoodieColorHex = hoodieColorHex
                    )
                    imgRes.onSuccess { path -> imagePath = path }
                        .onFailure { err ->
                            _actionError.value = err.localizedMessage ?: "AI character image generation failed."
                            return@launch
                        }
                }
                repository.saveCustomCharacter(
                    name = name,
                    stylePrompt = stylePrompt,
                    defaultEmotion = defaultEmotion,
                    hoodieColorHex = hoodieColorHex,
                    skinColorHex = skinColorHex,
                    hairStyle = hairStyle,
                    voicePreset = voicePreset,
                    localImagePath = imagePath
                ).onSuccess {
                    _statusBanner.value = if (generateAiArt) "AI Character \"$name\" created!" else "Character \"$name\" saved!"
                    onDone()
                }.onFailure { _actionError.value = it.localizedMessage ?: "Failed to save character." }
            } catch (e: CancellationException) {
                throw e
            } finally {
                _isGeneratingCharacter.value = false
            }
        }
    }

    fun regenerateCharacterArt(character: CustomCharacter) {
        viewModelScope.launch {
            _isGeneratingCharacter.value = true
            _actionError.value = null
            try {
                val res = aiService.generateCharacterArtwork(
                    name = character.name,
                    stylePrompt = character.stylePrompt.ifBlank { "funny cartoon storyteller doodle" },
                    emotion = Emotion.fromRaw(character.defaultEmotion),
                    hoodieColorHex = character.hoodieColorHex
                )
                res.onSuccess { path ->
                    repository.updateCharacterImage(character.id, path)
                        .onSuccess { _statusBanner.value = "Updated AI artwork for ${character.name}!" }
                }.onFailure { _actionError.value = it.localizedMessage ?: "AI artwork failed." }
            } catch (e: CancellationException) {
                throw e
            } finally {
                _isGeneratingCharacter.value = false
            }
        }
    }

    fun deleteCharacter(characterId: String) {
        viewModelScope.launch {
            repository.deleteCharacter(characterId)
                .onFailure { _actionError.value = it.localizedMessage ?: "Failed to delete character." }
        }
    }

    fun togglePlayback(scenes: List<Scene>) {
        if (_isPlaying.value) {
            stopPlayback()
        } else {
            if (scenes.isEmpty()) return
            val startIdx = if (_selectedSceneIndex.value >= scenes.size) 0 else _selectedSceneIndex.value
            startPlaybackFrom(startIdx)
        }
    }

    fun restartPlayback(scenes: List<Scene>) {
        if (scenes.isEmpty()) return
        startPlaybackFrom(0)
    }

    private fun startPlaybackFrom(startIndex: Int) {
        stopPlayback()
        playbackJob = viewModelScope.launch {
            val currentScenes = (scenesState.value as? DataUiState.Success)?.data.orEmpty()
            if (currentScenes.isEmpty()) return@launch
            _isPlaying.value = true

            for (idx in startIndex.coerceIn(0, currentScenes.lastIndex)..currentScenes.lastIndex) {
                val scene = currentScenes[idx]
                _selectedSceneIndex.value = idx
                _sceneElapsedMs.value = 0L

                val sfx = SfxTag.fromRaw(scene.sfxTag)
                if (sfx != SfxTag.NONE) {
                    launch { audioEngine.playSfx(sfx) }
                }
                audioEngine.playVoiceover(
                    localVoicePath = scene.localVoicePath,
                    fallbackText = scene.dialogue,
                    voicePresetId = scene.voiceName,
                    useDeviceTtsFallback = _useDeviceTtsFallback.value
                )

                val duration = scene.durationMs.coerceIn(1000L, 30000L)
                var elapsed = 0L
                val tickMs = 33L
                while (elapsed < duration) {
                    delay(tickMs)
                    elapsed += tickMs
                    _sceneElapsedMs.value = elapsed.coerceAtMost(duration)
                }
            }
            audioEngine.stopVoiceover()
            _isPlaying.value = false
            _sceneElapsedMs.value = 0L
        }
    }

    fun stopPlayback() {
        playbackJob?.cancel()
        playbackJob = null
        audioEngine.stopVoiceover()
        _isPlaying.value = false
    }

    fun exportMp4(project: Project, scenes: List<Scene>) {
        stopPlayback()
        viewModelScope.launch {
            _exportState.value = ExportUiState.Exporting(0f)
            val result = VideoExporter.exportProjectToMp4(
                context = appContext,
                project = project,
                scenes = scenes,
                characters = allCharacters.value,
                onProgress = { progress ->
                    _exportState.value = ExportUiState.Exporting(progress)
                }
            )
            result.onSuccess { export ->
                _exportState.value = ExportUiState.Done(export)
            }.onFailure { err ->
                Log.e(TAG, "Export failed", err)
                _exportState.value = ExportUiState.Error(err.localizedMessage ?: "Export failed.")
            }
        }
    }

    override fun onCleared() {
        stopPlayback()
        audioEngine.release()
        super.onCleared()
    }

    companion object {
        fun provideFactory(userId: String, context: Context): ViewModelProvider.Factory =
            viewModelFactory {
                initializer {
                    val appCtx = context.applicationContext
                    StudioViewModel(
                        userId = userId,
                        repository = ToonReelRepository(appCtx),
                        aiService = ToonAiService(appCtx),
                        audioEngine = StudioAudioEngine(appCtx),
                        appContext = appCtx
                    )
                }
            }
    }
}
