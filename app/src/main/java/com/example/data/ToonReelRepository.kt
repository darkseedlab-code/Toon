package com.example.data

import android.content.Context
import com.example.R
import com.example.firebase.OperationType
import com.example.firebase.handleFirestoreError
import com.example.model.BUILTIN_CHARACTERS
import com.example.model.CameraAction
import com.example.model.CanvasRatio
import com.example.model.CustomCharacter
import com.example.model.Emotion
import com.example.model.GeneratedScriptDraft
import com.example.model.HairStyle
import com.example.model.Project
import com.example.model.Scene
import com.example.model.ScriptLanguage
import com.example.model.SfxTag
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class ToonReelRepository(
    private val db: FirebaseFirestore
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google to save projects.")

    private fun projectsCol(uid: String) =
        db.collection("users").document(uid).collection("projects")

    private fun scenesCol(uid: String, projectId: String) =
        projectsCol(uid).document(projectId).collection("scenes")

    private fun charactersCol(uid: String) =
        db.collection("users").document(uid).collection("characters")

    fun observeProjects(uid: String): Flow<List<Project>> = flow {
        require(uid.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$uid/projects"
        emitAll(
            projectsCol(uid)
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        Project::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(firestoreError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeScenes(uid: String, projectId: String): Flow<List<Scene>> = flow {
        require(uid.isNotBlank() && projectId.isNotBlank())
        val path = "users/$uid/projects/$projectId/scenes"
        emitAll(
            scenesCol(uid, projectId)
                .orderBy("orderIndex", Query.Direction.ASCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        Scene::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(firestoreError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeCharacters(uid: String): Flow<List<CustomCharacter>> = flow {
        require(uid.isNotBlank())
        val path = "users/$uid/characters"
        emitAll(
            charactersCol(uid)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CustomCharacter::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(firestoreError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun createProjectWithScenes(
        draft: GeneratedScriptDraft,
        topic: String,
        language: ScriptLanguage,
        aspectRatio: CanvasRatio,
        availableCharacters: List<CustomCharacter>
    ): Result<String> {
        var path = "users/${auth.currentUser?.uid ?: "unauth"}/projects"
        return try {
            val uid = requireUserId()
            val safeTitle = draft.title.trim().ifBlank { "Untitled Story" }.take(100)
            val safeTopic = topic.trim().take(300)
            val safeBg = draft.defaultBgKey.trim().ifBlank { "bedroom" }.take(60)
            val totalDuration = draft.scenes.sumOf { it.durationMs.coerceIn(1000L, 30000L) }
                .coerceIn(0L, 3600000L)

            val projRef = projectsCol(uid).document()
            path = projRef.path

            val batch = db.batch()
            val projectPayload = mapOf(
                "userId" to uid,
                "title" to safeTitle,
                "topic" to safeTopic,
                "language" to language.name,
                "aspectRatio" to aspectRatio.name,
                "defaultBgKey" to safeBg,
                "sceneCount" to draft.scenes.size.coerceIn(0, 100),
                "totalDurationMs" to totalDuration,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            batch.set(projRef, projectPayload)

            val pool = availableCharacters.ifEmpty { BUILTIN_CHARACTERS }
            draft.scenes.take(100).forEachIndexed { idx, s ->
                val matchedChar = matchCharacter(s.speakerName, pool)
                val sceneRef = scenesCol(uid, projRef.id).document()
                val scenePayload = mapOf(
                    "userId" to uid,
                    "projectId" to projRef.id,
                    "orderIndex" to idx,
                    "speakerName" to s.speakerName.trim().ifBlank { matchedChar.name }.take(60),
                    "characterId" to matchedChar.id.take(128),
                    "dialogue" to s.dialogue.trim().ifBlank { "..." }.take(1000),
                    "emotion" to s.emotion.name,
                    "cameraAction" to s.cameraAction.name,
                    "bgKey" to s.bgKey.trim().ifBlank { safeBg }.take(60),
                    "sfxTag" to s.sfxTag.name,
                    "durationMs" to s.durationMs.coerceIn(1000L, 30000L),
                    "voiceName" to matchedChar.voicePreset.take(60),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                batch.set(sceneRef, scenePayload)
            }

            batch.commit().await()
            Result.success(projRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun createStarterSampleProject(): Result<String> {
        val sample = GeneratedScriptDraft(
            title = "Exam Ki Raat",
            defaultBgKey = "bedroom",
            scenes = listOf(
                com.example.model.GeneratedSceneDraft(
                    speakerName = "Aarav (Host)",
                    dialogue = "Guys, raat ke 11 baje hain aur kal Maths ka exam hai. Full confidence hai!",
                    emotion = Emotion.SMUG,
                    cameraAction = CameraAction.WIDE,
                    bgKey = "bedroom",
                    sfxTag = SfxTag.POP,
                    durationMs = 4200L
                ),
                com.example.model.GeneratedSceneDraft(
                    speakerName = "Chintu (Bro)",
                    dialogue = "Bhai sirf ek problem hai... syllabus mein chapter 1 se 12 aa rahe hain!",
                    emotion = Emotion.SHOCKED,
                    cameraAction = CameraAction.DRAMATIC_ZOOM,
                    bgKey = "speedlines",
                    sfxTag = SfxTag.VINE_BOOM,
                    durationMs = 4400L
                ),
                com.example.model.GeneratedSceneDraft(
                    speakerName = "Mummy Ji",
                    dialogue = "Phone rakho warna chappal udd kar aayegi! Doodh piyo aur padhne baitho!",
                    emotion = Emotion.ANGRY,
                    cameraAction = CameraAction.SHAKE,
                    bgKey = "bedroom",
                    sfxTag = SfxTag.DRAMA_HIT,
                    durationMs = 4400L
                ),
                com.example.model.GeneratedSceneDraft(
                    speakerName = "Sharma Sir",
                    dialogue = "Next day in class... Beta, sirf naam sahi likha hai, baaki sab kahani hai!",
                    emotion = Emotion.DEADPAN,
                    cameraAction = CameraAction.CLOSE_UP,
                    bgKey = "classroom",
                    sfxTag = SfxTag.BRUH,
                    durationMs = 4500L
                )
            )
        )
        return createProjectWithScenes(
            draft = sample,
            topic = "Relatable exam night comedy with friends, mom, and teacher",
            language = ScriptLanguage.HINGLISH,
            aspectRatio = CanvasRatio.LANDSCAPE_16_9,
            availableCharacters = BUILTIN_CHARACTERS
        )
    }

    suspend fun deleteProject(projectId: String): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauth"}/projects/$projectId"
        return try {
            val uid = requireUserId()
            val projRef = projectsCol(uid).document(projectId)
            path = projRef.path
            val scenesSnap = scenesCol(uid, projectId).get().await()
            val batch = db.batch()
            scenesSnap.documents.forEach { batch.delete(it.reference) }
            batch.delete(projRef)
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun addScene(projectId: String, orderIndex: Int, defaultBgKey: String): Result<String> {
        var path = "users/${auth.currentUser?.uid ?: "unauth"}/projects/$projectId/scenes"
        return try {
            val uid = requireUserId()
            val sceneRef = scenesCol(uid, projectId).document()
            path = sceneRef.path
            val payload = mapOf(
                "userId" to uid,
                "projectId" to projectId,
                "orderIndex" to orderIndex.coerceIn(0, 200),
                "speakerName" to "Aarav (Host)",
                "characterId" to "preset_aarav",
                "dialogue" to "Arre bhai suno, yahan plot twist aa gaya!",
                "emotion" to Emotion.EXPLAINING.name,
                "cameraAction" to CameraAction.WIDE.name,
                "bgKey" to defaultBgKey.ifBlank { "bedroom" }.take(60),
                "sfxTag" to SfxTag.POP.name,
                "durationMs" to 3800L,
                "voiceName" to "Puck",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            sceneRef.set(payload).await()
            recomputeProjectStats(uid, projectId)
            Result.success(sceneRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateScene(
        projectId: String,
        sceneId: String,
        speakerName: String? = null,
        characterId: String? = null,
        dialogue: String? = null,
        emotion: String? = null,
        cameraAction: String? = null,
        bgKey: String? = null,
        sfxTag: String? = null,
        durationMs: Long? = null,
        localVoicePath: String? = null,
        localBgPath: String? = null,
        voiceName: String? = null,
        orderIndex: Int? = null
    ): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauth"}/projects/$projectId/scenes/$sceneId"
        return try {
            val uid = requireUserId()
            val ref = scenesCol(uid, projectId).document(sceneId)
            path = ref.path
            val updates = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
            speakerName?.let { updates["speakerName"] = it.trim().ifBlank { "Speaker" }.take(60) }
            characterId?.let { updates["characterId"] = it.take(128) }
            dialogue?.let { updates["dialogue"] = it.trim().ifBlank { "..." }.take(1000) }
            emotion?.let { updates["emotion"] = Emotion.fromRaw(it).name }
            cameraAction?.let { updates["cameraAction"] = CameraAction.fromRaw(it).name }
            bgKey?.let { updates["bgKey"] = it.take(60) }
            sfxTag?.let { updates["sfxTag"] = SfxTag.fromRaw(it).name }
            durationMs?.let { updates["durationMs"] = it.coerceIn(1000L, 30000L) }
            localVoicePath?.let { updates["localVoicePath"] = it.take(500) }
            localBgPath?.let { updates["localBgPath"] = it.take(500) }
            voiceName?.let { updates["voiceName"] = it.take(60) }
            orderIndex?.let { updates["orderIndex"] = it.coerceIn(0, 200) }
            ref.update(updates).await()
            if (durationMs != null) {
                recomputeProjectStats(uid, projectId)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteScene(projectId: String, sceneId: String): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauth"}/projects/$projectId/scenes/$sceneId"
        return try {
            val uid = requireUserId()
            val ref = scenesCol(uid, projectId).document(sceneId)
            path = ref.path
            ref.delete().await()
            val remaining = scenesCol(uid, projectId)
                .orderBy("orderIndex", Query.Direction.ASCENDING)
                .get()
                .await()
            val batch = db.batch()
            remaining.documents.forEachIndexed { idx, doc ->
                batch.update(
                    doc.reference,
                    mapOf("orderIndex" to idx, "updatedAt" to FieldValue.serverTimestamp())
                )
            }
            batch.commit().await()
            recomputeProjectStats(uid, projectId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun swapScenes(projectId: String, first: Scene, second: Scene): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauth"}/projects/$projectId/scenes"
        return try {
            val uid = requireUserId()
            val batch = db.batch()
            val firstRef = scenesCol(uid, projectId).document(first.id)
            val secondRef = scenesCol(uid, projectId).document(second.id)
            batch.update(
                firstRef,
                mapOf("orderIndex" to second.orderIndex, "updatedAt" to FieldValue.serverTimestamp())
            )
            batch.update(
                secondRef,
                mapOf("orderIndex" to first.orderIndex, "updatedAt" to FieldValue.serverTimestamp())
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateProjectMeta(
        projectId: String,
        title: String? = null,
        aspectRatio: CanvasRatio? = null
    ): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauth"}/projects/$projectId"
        return try {
            val uid = requireUserId()
            val ref = projectsCol(uid).document(projectId)
            path = ref.path
            val updates = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
            title?.let { updates["title"] = it.trim().ifBlank { "Untitled Story" }.take(100) }
            aspectRatio?.let { updates["aspectRatio"] = it.name }
            ref.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun saveCustomCharacter(
        name: String,
        stylePrompt: String,
        defaultEmotion: Emotion,
        hoodieColorHex: String,
        skinColorHex: String,
        hairStyle: HairStyle,
        voicePreset: String,
        localImagePath: String
    ): Result<String> {
        var path = "users/${auth.currentUser?.uid ?: "unauth"}/characters"
        return try {
            val uid = requireUserId()
            val ref = charactersCol(uid).document()
            path = ref.path
            val payload = mutableMapOf<String, Any>(
                "userId" to uid,
                "name" to name.trim().ifBlank { "Hero" }.take(60),
                "stylePrompt" to stylePrompt.trim().take(500),
                "defaultEmotion" to defaultEmotion.name,
                "hoodieColorHex" to hoodieColorHex.take(16),
                "skinColorHex" to skinColorHex.take(16),
                "hairStyle" to hairStyle.name,
                "voicePreset" to voicePreset.take(40),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (localImagePath.isNotBlank()) {
                payload["localImagePath"] = localImagePath.take(500)
            }
            ref.set(payload).await()
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateCharacterImage(characterId: String, localImagePath: String): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauth"}/characters/$characterId"
        return try {
            val uid = requireUserId()
            val ref = charactersCol(uid).document(characterId)
            path = ref.path
            ref.update(
                mapOf(
                    "localImagePath" to localImagePath.take(500),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteCharacter(characterId: String): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauth"}/characters/$characterId"
        return try {
            val uid = requireUserId()
            val ref = charactersCol(uid).document(characterId)
            path = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    private suspend fun recomputeProjectStats(uid: String, projectId: String) {
        val snap = scenesCol(uid, projectId).get().await()
        val totalMs = snap.documents.sumOf { doc ->
            (doc.data?.get("durationMs") as? Number)?.toLong() ?: 4000L
        }.coerceIn(0L, 3600000L)
        projectsCol(uid).document(projectId).update(
            mapOf(
                "sceneCount" to snap.size().coerceIn(0, 100),
                "totalDurationMs" to totalMs,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    private fun matchCharacter(speakerName: String, pool: List<CustomCharacter>): CustomCharacter {
        val lower = speakerName.lowercase()
        pool.firstOrNull { it.name.lowercase() == lower || lower.contains(it.name.substringBefore(" (").lowercase()) }
            ?.let { return it }
        return when {
            "mom" in lower || "mummy" in lower || "maa" in lower || "aunty" in lower ->
                pool.firstOrNull { it.id == "preset_mummy" } ?: pool.first()
            "sir" in lower || "teacher" in lower || "papa" in lower || "dad" in lower || "boss" in lower ->
                pool.firstOrNull { it.id == "preset_sharma" } ?: pool.first()
            "bro" in lower || "dost" in lower || "friend" in lower || "chintu" in lower ->
                pool.firstOrNull { it.id == "preset_chintu" } ?: pool.first()
            "priya" in lower || "sis" in lower || "girl" in lower || "crush" in lower ->
                pool.firstOrNull { it.id == "preset_priya" } ?: pool.first()
            else -> pool.first()
        }
    }
}
