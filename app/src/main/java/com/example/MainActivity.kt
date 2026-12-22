package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Brush
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.MovieCreation
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.MovieCreation
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.auth.signOut
import com.example.firebase.configureAppCheck
import com.example.ui.auth.AuthScreen
import com.example.ui.studio.AiStoryWizardSheet
import com.example.ui.studio.CharactersScreen
import com.example.ui.studio.EditorScreen
import com.example.ui.studio.ProjectsScreen
import com.example.ui.studio.StudioTab
import com.example.ui.studio.StudioViewModel
import com.example.ui.theme.DirectorCoral
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.ToonReelTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure App Check with launch intent before any UI, ViewModel, or Firebase call
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            ToonReelTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    ToonReelAppRoot()
                }
            }
        }
    }
}

@Composable
private fun ToonReelAppRoot() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    if (currentUser == null) {
        AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
    } else {
        val uid = currentUser!!.uid
        val email = currentUser!!.email
        key(uid) {
            StudioShell(userId = uid, userEmail = email)
        }
    }
}

@Composable
private fun StudioShell(
    userId: String,
    userEmail: String?
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }

    val viewModel: StudioViewModel = viewModel(
        key = userId,
        factory = StudioViewModel.provideFactory(userId, context)
    )

    val currentTab by viewModel.currentTab.collectAsStateWithLifecycle()
    val projectsState by viewModel.projectsState.collectAsStateWithLifecycle()
    val scenesState by viewModel.scenesState.collectAsStateWithLifecycle()
    val customCharsState by viewModel.customCharactersState.collectAsStateWithLifecycle()
    val allCharacters by viewModel.allCharacters.collectAsStateWithLifecycle()
    val activeProject by viewModel.activeProject.collectAsStateWithLifecycle()
    val selectedSceneIndex by viewModel.selectedSceneIndex.collectAsStateWithLifecycle()
    val isPlaying by viewModel.isPlaying.collectAsStateWithLifecycle()
    val sceneElapsedMs by viewModel.sceneElapsedMs.collectAsStateWithLifecycle()
    val useDeviceTtsFallback by viewModel.useDeviceTtsFallback.collectAsStateWithLifecycle()
    val isGeneratingScript by viewModel.isGeneratingScript.collectAsStateWithLifecycle()
    val isGeneratingCharacter by viewModel.isGeneratingCharacter.collectAsStateWithLifecycle()
    val isGeneratingBg by viewModel.isGeneratingBg.collectAsStateWithLifecycle()
    val generatingVoiceSceneId by viewModel.generatingVoiceSceneId.collectAsStateWithLifecycle()
    val batchVoiceProgress by viewModel.batchVoiceProgress.collectAsStateWithLifecycle()
    val errorMessage by viewModel.actionError.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusBanner.collectAsStateWithLifecycle()
    val exportState by viewModel.exportState.collectAsStateWithLifecycle()

    var showAiWizard by remember { mutableStateOf(false) }

    androidx.compose.foundation.layout.BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= androidx.compose.ui.unit.Dp(720f)

        val navItems = listOf(
            Triple(StudioTab.Projects, "Projects", Pair(Icons.Rounded.Folder, Icons.Outlined.Folder)),
            Triple(StudioTab.Editor, "Studio", Pair(Icons.Rounded.MovieCreation, Icons.Outlined.MovieCreation)),
            Triple(StudioTab.Characters, "Cast", Pair(Icons.Rounded.Brush, Icons.Outlined.Brush))
        )

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            containerColor = MaterialTheme.colorScheme.background,
            floatingActionButton = {
                if (currentTab == StudioTab.Projects) {
                    FloatingActionButton(
                        onClick = { showAiWizard = true },
                        containerColor = DirectorCoral,
                        contentColor = Color.White,
                        modifier = Modifier.testTag("new_ai_story_fab")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Create new AI story")
                    }
                }
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = StudioSurface,
                        windowInsets = WindowInsets.navigationBars
                    ) {
                        navItems.forEach { (tab, label, icons) ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { viewModel.setTab(tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) icons.first else icons.second,
                                        contentDescription = label
                                    )
                                },
                                label = { Text(label) },
                                modifier = Modifier.testTag("nav_${label.lowercase()}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = StudioSurface,
                        modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)
                    ) {
                        navItems.forEach { (tab, label, icons) ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.setTab(tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) icons.first else icons.second,
                                        contentDescription = label
                                    )
                                },
                                label = { Text(label) }
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    when (currentTab) {
                        StudioTab.Projects -> {
                            ProjectsScreen(
                                userEmail = userEmail,
                                projectsState = projectsState,
                                errorMessage = errorMessage,
                                statusMessage = statusMessage,
                                onDismissError = viewModel::clearError,
                                onDismissStatus = viewModel::clearStatus,
                                onOpenProject = viewModel::openProject,
                                onDeleteProject = viewModel::deleteProject,
                                onOpenAiWizard = { showAiWizard = true },
                                onCreateSample = viewModel::createSampleProject,
                                onSignOut = {
                                    viewModel.stopPlayback()
                                    signOut(credentialManager, scope)
                                }
                            )
                        }
                        StudioTab.Editor -> {
                            EditorScreen(
                                project = activeProject,
                                scenesState = scenesState,
                                characters = allCharacters,
                                selectedSceneIndex = selectedSceneIndex,
                                isPlaying = isPlaying,
                                sceneElapsedMs = sceneElapsedMs,
                                useDeviceTtsFallback = useDeviceTtsFallback,
                                generatingVoiceSceneId = generatingVoiceSceneId,
                                batchVoiceProgress = batchVoiceProgress,
                                isGeneratingBg = isGeneratingBg,
                                exportState = exportState,
                                errorMessage = errorMessage,
                                statusMessage = statusMessage,
                                onBack = { viewModel.setTab(StudioTab.Projects) },
                                onDismissError = viewModel::clearError,
                                onDismissStatus = viewModel::clearStatus,
                                onToggleRatio = { ratio ->
                                    activeProject?.let { viewModel.updateProjectRatio(it.id, ratio) }
                                },
                                onSelectScene = viewModel::selectScene,
                                onTogglePlay = viewModel::togglePlayback,
                                onRestart = viewModel::restartPlayback,
                                onToggleDeviceTts = viewModel::toggleDeviceTtsFallback,
                                onAddScene = viewModel::addScene,
                                onDeleteScene = viewModel::deleteScene,
                                onMoveScene = viewModel::moveScene,
                                onUpdateScene = viewModel::updateSceneField,
                                onPreviewSfx = viewModel::previewSfx,
                                onGenerateVoice = viewModel::generateVoiceForScene,
                                onGenerateAllVoices = viewModel::generateAllVoices,
                                onGenerateAiBg = viewModel::generateAiBackgroundForScene,
                                onExportMp4 = viewModel::exportMp4,
                                onResetExport = viewModel::resetExportState,
                                onOpenAiWizard = { showAiWizard = true }
                            )
                        }
                        StudioTab.Characters -> {
                            CharactersScreen(
                                customCharactersState = customCharsState,
                                isGenerating = isGeneratingCharacter,
                                errorMessage = errorMessage,
                                statusMessage = statusMessage,
                                onDismissError = viewModel::clearError,
                                onDismissStatus = viewModel::clearStatus,
                                onCreateCharacter = viewModel::createCharacter,
                                onRegenerateArt = viewModel::regenerateCharacterArt,
                                onDeleteCharacter = viewModel::deleteCharacter
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAiWizard) {
        AiStoryWizardSheet(
            isGenerating = isGeneratingScript,
            onDismiss = { showAiWizard = false },
            onGenerate = { topic, language, count, ratio ->
                viewModel.generateAiStoryProject(topic, language, count, ratio) {
                    showAiWizard = false
                }
            }
        )
    }
}
