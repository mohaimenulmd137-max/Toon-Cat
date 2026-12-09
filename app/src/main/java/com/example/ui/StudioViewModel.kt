package com.example.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import androidx.compose.ui.geometry.Offset
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.AiRepository
import com.example.data.ai.PlaceholderAiRepository
import com.example.data.local.ProjectRepository
import com.example.data.local.SettingsDataStore
import com.example.data.local.ToonMotionDatabase
import com.example.domain.model.AnimationProject
import com.example.domain.model.AudioClip
import com.example.domain.model.AudioSourceType
import com.example.domain.model.AudioTrackType
import com.example.domain.model.CameraAnglePreset
import com.example.domain.model.CameraCutClip
import com.example.domain.model.CameraMotionPreset
import com.example.domain.model.CameraMotionType
import com.example.domain.model.CameraNode
import com.example.domain.model.CartoonCharacter
import com.example.domain.model.CharacterPose
import com.example.domain.model.CharacterViewAngle
import com.example.domain.model.EasingType
import com.example.domain.model.ExportAspectRatio
import com.example.domain.model.ExportConfig
import com.example.domain.model.EyeDirection
import com.example.domain.model.FaceClip
import com.example.domain.model.FacialExpression
import com.example.domain.model.InteractionPreset
import com.example.domain.model.Keyframe
import com.example.domain.model.KeyframeTargetType
import com.example.domain.model.LightingMood
import com.example.domain.model.MotionClip
import com.example.domain.model.MotionPreset
import com.example.domain.model.PlannedRealScene
import com.example.domain.model.ProceduralSceneSpec
import com.example.domain.model.PropType
import com.example.domain.model.RealVideoBuildState
import com.example.domain.model.RealVideoMusicMood
import com.example.domain.model.RealVideoQuality
import com.example.domain.model.RigControlMode
import com.example.domain.model.RigJoint
import com.example.domain.model.SavedPose
import com.example.domain.model.SceneBackground
import com.example.domain.model.SceneCharacterInstance
import com.example.domain.model.SceneProp
import com.example.domain.model.SoundAsset
import com.example.domain.model.StudioScene
import com.example.domain.model.StudioSettings
import com.example.domain.model.TimelineTrackKind
import com.example.domain.model.VoiceCharacterType
import com.example.domain.model.VoiceEffectFilter
import com.example.domain.model.VoiceEmotion
import com.example.domain.model.WeatherType
import com.example.engine.AnimationEvaluator
import com.example.engine.AudioEngine
import com.example.engine.AutomationEngine
import com.example.engine.EasyStoryScriptParser
import com.example.engine.ExportResult
import com.example.engine.ProceduralSoundSynthesizer
import com.example.engine.ProceduralVoice
import com.example.engine.ReadyStoryTemplate
import com.example.engine.RigSolver
import com.example.engine.SmartVoiceDirectorEngine
import com.example.engine.SoundLibraryCatalog
import com.example.engine.VideoExportEngine
import com.example.engine.VoiceControlAction
import com.example.engine.VoiceDirectorMode
import com.example.engine.VoiceListenState
import com.example.engine.VoiceRecognitionController
import com.example.ui.components.VoiceDirectorReport
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

enum class StudioDestination(val label: String) {
    HOME("হোম"),
    PROJECTS("প্রজেক্টস"),
    CHARACTER_STUDIO("ক্যারেক্টার"),
    ANIMATION_STUDIO("স্টুডিও"),
    SCENE_STUDIO("দৃশ্য"),
    AUDIO_STUDIO("অডিও"),
    CAMERA_STUDIO("ক্যামেরা"),
    TIMELINE_EDITOR("টাইমলাইন"),
    REAL_VIDEO_STUDIO("রিয়েল ভিডিও"),
    EXPORT_STUDIO("এক্সপোর্ট"),
    SETTINGS("সেটিংস")
}

enum class StageToolMode(val label: String) {
    SELECT_MOVE("নড়াচড়া ও প্রপস"),
    RIG_POSE("রিগ পোজ (IK/FK)"),
    CAMERA_NAV("ক্যামেরা প্যান/জুম")
}

enum class TimelineClipCategory {
    CHARACTER, BODY_MOTION, FACE_EXPR, AUDIO, PROP, CAMERA_CUT
}

data class TimelineClipSelection(
    val category: TimelineClipCategory,
    val id: String
)

sealed interface ExportUiState {
    data object Idle : ExportUiState
    data class Exporting(val progress: Float, val status: String) : ExportUiState
    data class Success(val result: ExportResult) : ExportUiState
    data class Error(val message: String) : ExportUiState
}

sealed interface AiGeneratorUiState {
    data object Idle : AiGeneratorUiState
    data object Generating : AiGeneratorUiState
    data class Ready(val summary: String, val notice: String) : AiGeneratorUiState
    data class Error(val message: String) : AiGeneratorUiState
}

class StudioViewModel(application: Application) : AndroidViewModel(application) {

    private val db = ToonMotionDatabase.getInstance(application)
    private val projectRepo = ProjectRepository(db.studioDao())
    private val settingsStore = SettingsDataStore(application)
    private val aiRepository: AiRepository = PlaceholderAiRepository()
    val audioEngine = AudioEngine(application)

    val projects: StateFlow<List<AnimationProject>> = projectRepo.projectsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val characters: StateFlow<List<CartoonCharacter>> = projectRepo.charactersFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val sceneTemplates: StateFlow<List<StudioScene>> = projectRepo.sceneTemplatesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val settings: StateFlow<StudioSettings> = settingsStore.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), StudioSettings())

    private val _currentDestination = MutableStateFlow(StudioDestination.HOME)
    val currentDestination: StateFlow<StudioDestination> = _currentDestination.asStateFlow()

    private val _activeProject = MutableStateFlow<AnimationProject?>(null)
    val activeProject: StateFlow<AnimationProject?> = _activeProject.asStateFlow()

    private val _playheadMs = MutableStateFlow(0L)
    val playheadMs: StateFlow<Long> = _playheadMs.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _loopPlayback = MutableStateFlow(true)
    val loopPlayback: StateFlow<Boolean> = _loopPlayback.asStateFlow()

    private val _playbackSpeed = MutableStateFlow(1.0f)
    val playbackSpeed: StateFlow<Float> = _playbackSpeed.asStateFlow()

    private val _stageToolMode = MutableStateFlow(StageToolMode.SELECT_MOVE)
    val stageToolMode: StateFlow<StageToolMode> = _stageToolMode.asStateFlow()

    private val _rigControlMode = MutableStateFlow(RigControlMode.IK_DRAG)
    val rigControlMode: StateFlow<RigControlMode> = _rigControlMode.asStateFlow()

    private val _selectedCharInstanceId = MutableStateFlow<String?>(null)
    val selectedCharInstanceId: StateFlow<String?> = _selectedCharInstanceId.asStateFlow()

    private val _selectedPropId = MutableStateFlow<String?>(null)
    val selectedPropId: StateFlow<String?> = _selectedPropId.asStateFlow()

    private val _selectedJoint = MutableStateFlow(RigJoint.HAND_R)
    val selectedJoint: StateFlow<RigJoint> = _selectedJoint.asStateFlow()

    private val _selectedCameraId = MutableStateFlow<String?>(null)
    val selectedCameraId: StateFlow<String?> = _selectedCameraId.asStateFlow()

    private val _selectedAudioClipId = MutableStateFlow<String?>(null)
    val selectedAudioClipId: StateFlow<String?> = _selectedAudioClipId.asStateFlow()

    private val _selectedTimelineClip = MutableStateFlow<TimelineClipSelection?>(null)
    val selectedTimelineClip: StateFlow<TimelineClipSelection?> = _selectedTimelineClip.asStateFlow()

    private val _timelineZoom = MutableStateFlow(1.0f)
    val timelineZoom: StateFlow<Float> = _timelineZoom.asStateFlow()

    private val _panelCollapsed = MutableStateFlow(false)
    val panelCollapsed: StateFlow<Boolean> = _panelCollapsed.asStateFlow()

    private val _isRecordingVoice = MutableStateFlow(false)
    val isRecordingVoice: StateFlow<Boolean> = _isRecordingVoice.asStateFlow()

    private val _editingCharacter = MutableStateFlow<CartoonCharacter?>(null)
    val editingCharacter: StateFlow<CartoonCharacter?> = _editingCharacter.asStateFlow()

    private val _customBgBitmap = MutableStateFlow<Bitmap?>(null)
    val customBgBitmap: StateFlow<Bitmap?> = _customBgBitmap.asStateFlow()

    private val _customCharacterBitmaps = MutableStateFlow<Map<String, Bitmap>>(emptyMap())
    val customCharacterBitmaps: StateFlow<Map<String, Bitmap>> = _customCharacterBitmaps.asStateFlow()

    private val _exportState = MutableStateFlow<ExportUiState>(ExportUiState.Idle)
    val exportState: StateFlow<ExportUiState> = _exportState.asStateFlow()

    private val _realVideoState = MutableStateFlow<RealVideoBuildState>(RealVideoBuildState.Idle)
    val realVideoState: StateFlow<RealVideoBuildState> = _realVideoState.asStateFlow()

    private val _aiState = MutableStateFlow<AiGeneratorUiState>(AiGeneratorUiState.Idle)
    val aiState: StateFlow<AiGeneratorUiState> = _aiState.asStateFlow()

    private val voiceController = VoiceRecognitionController(application) { spoken ->
        executeVoiceDirectorInput(spoken, autoPlayStory = true)
    }
    val voiceListenState: StateFlow<VoiceListenState> = voiceController.state

    private val _voiceDirectorMode = MutableStateFlow(VoiceDirectorMode.AUTO_SMART)
    val voiceDirectorMode: StateFlow<VoiceDirectorMode> = _voiceDirectorMode.asStateFlow()

    private val _lastDirectorReport = MutableStateFlow<VoiceDirectorReport?>(null)
    val lastDirectorReport: StateFlow<VoiceDirectorReport?> = _lastDirectorReport.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val undoStack = ArrayDeque<AnimationProject>()
    private val redoStack = ArrayDeque<AnimationProject>()
    private val _canUndo = MutableStateFlow(false)
    val canUndo: StateFlow<Boolean> = _canUndo.asStateFlow()
    private val _canRedo = MutableStateFlow(false)
    val canRedo: StateFlow<Boolean> = _canRedo.asStateFlow()

    private var playbackJob: Job? = null
    private var exportJob: Job? = null
    private var realVideoJob: Job? = null
    private var autosaveJob: Job? = null

    init {
        viewModelScope.launch {
            projectRepo.ensureSeeded()
            projects.collect { list ->
                if (_activeProject.value == null && list.isNotEmpty()) {
                    loadProjectIntoEditor(list.first())
                }
            }
        }
        viewModelScope.launch {
            characters.collect { list ->
                if (_editingCharacter.value == null && list.isNotEmpty()) {
                    _editingCharacter.value = list.first()
                }
                refreshCustomCharacterBitmaps(list)
            }
        }
    }

    private fun refreshCustomCharacterBitmaps(list: List<CartoonCharacter>) {
        val withPaths = list.filter { !it.customSpritePath.isNullOrBlank() }
        if (withPaths.isEmpty()) {
            if (_customCharacterBitmaps.value.isNotEmpty()) {
                _customCharacterBitmaps.value = emptyMap()
            }
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val loaded = buildMap {
                for (ch in withPaths) {
                    val path = ch.customSpritePath ?: continue
                    val existing = _customCharacterBitmaps.value[ch.id]
                    if (existing != null && !existing.isRecycled) {
                        put(ch.id, existing)
                    } else {
                        runCatching { BitmapFactory.decodeFile(path) }.getOrNull()?.let { put(ch.id, it) }
                    }
                }
            }
            _customCharacterBitmaps.value = loaded
        }
    }

    override fun onCleared() {
        super.onCleared()
        audioEngine.release()
        voiceController.release()
    }

    fun navigateTo(dest: StudioDestination) {
        if (_isPlaying.value && dest !in listOf(
                StudioDestination.ANIMATION_STUDIO,
                StudioDestination.SCENE_STUDIO,
                StudioDestination.CAMERA_STUDIO,
                StudioDestination.AUDIO_STUDIO,
                StudioDestination.TIMELINE_EDITOR
            )
        ) {
            pausePlayback()
        }
        _currentDestination.value = dest
    }

    fun clearStatusBanner() {
        _statusBanner.value = null
    }

    fun showNotice(msg: String) {
        _statusBanner.value = msg
    }

    fun togglePanelCollapsed() {
        _panelCollapsed.value = !_panelCollapsed.value
    }

    fun setStageToolMode(mode: StageToolMode) {
        _stageToolMode.value = mode
    }

    fun setRigControlMode(mode: RigControlMode) {
        _rigControlMode.value = mode
    }

    fun selectCharacterInstance(id: String?) {
        _selectedCharInstanceId.value = id
        if (id != null) _selectedPropId.value = null
    }

    fun selectProp(id: String?) {
        _selectedPropId.value = id
        if (id != null) _selectedCharInstanceId.value = null
    }

    fun selectJoint(joint: RigJoint) {
        _selectedJoint.value = joint
    }

    fun selectCamera(id: String) {
        _selectedCameraId.value = id
    }

    fun selectAudioClip(id: String?) {
        _selectedAudioClipId.value = id
    }

    fun setTimelineZoom(zoom: Float) {
        _timelineZoom.value = zoom.coerceIn(0.5f, 3.0f)
    }

    // --- Project Lifecycle & Undo/Redo ---

    fun loadProjectIntoEditor(project: AnimationProject) {
        pausePlayback()
        undoStack.clear()
        redoStack.clear()
        _canUndo.value = false
        _canRedo.value = false
        _activeProject.value = project
        _playheadMs.value = 0L
        val scene = project.activeScene
        _selectedCharInstanceId.value = scene?.characters?.firstOrNull()?.id
        _selectedPropId.value = scene?.props?.firstOrNull()?.id
        _selectedCameraId.value = scene?.cameras?.firstOrNull()?.id
        _selectedAudioClipId.value = scene?.audioClips?.firstOrNull()?.id
        loadCustomBgFromUri(scene?.customBackgroundUri)
    }

    private fun updateActiveProject(recordUndo: Boolean = true, transform: (AnimationProject) -> AnimationProject) {
        val current = _activeProject.value ?: return
        val next = transform(current)
        if (next == current) return
        if (recordUndo) {
            undoStack.addLast(current)
            if (undoStack.size > 40) undoStack.removeFirst()
            redoStack.clear()
            _canUndo.value = undoStack.isNotEmpty()
            _canRedo.value = false
        }
        _activeProject.value = next
        scheduleAutosave(next)
    }

    private fun updateActiveScene(recordUndo: Boolean = true, transform: (StudioScene) -> StudioScene) {
        updateActiveProject(recordUndo) { proj ->
            val idx = proj.activeSceneIndex.coerceIn(0, proj.scenes.lastIndex.coerceAtLeast(0))
            if (proj.scenes.isEmpty()) return@updateActiveProject proj
            val updatedScenes = proj.scenes.toMutableList()
            updatedScenes[idx] = transform(updatedScenes[idx])
            proj.copy(scenes = updatedScenes)
        }
    }

    private fun scheduleAutosave(project: AnimationProject) {
        if (!settings.value.autosaveEnabled) return
        autosaveJob?.cancel()
        autosaveJob = viewModelScope.launch {
            delay(450L)
            projectRepo.saveProject(project)
        }
    }

    fun undo() {
        val prev = undoStack.removeLastOrNull() ?: return
        _activeProject.value?.let { redoStack.addLast(it) }
        _activeProject.value = prev
        _canUndo.value = undoStack.isNotEmpty()
        _canRedo.value = redoStack.isNotEmpty()
        scheduleAutosave(prev)
    }

    fun redo() {
        val next = redoStack.removeLastOrNull() ?: return
        _activeProject.value?.let { undoStack.addLast(it) }
        _activeProject.value = next
        _canUndo.value = undoStack.isNotEmpty()
        _canRedo.value = redoStack.isNotEmpty()
        scheduleAutosave(next)
    }

    fun getUndoDepth(): Int = undoStack.size

    fun restoreSceneSnapshot(
        snapshot: StudioScene,
        targetUndoDepth: Int? = null,
        notice: String? = "বাতিল করা হয়েছে — আগের অবস্থায় ফিরে গেছে"
    ) {
        if (targetUndoDepth != null) {
            while (undoStack.size > targetUndoDepth) {
                undoStack.removeLastOrNull()
            }
            redoStack.clear()
            _canUndo.value = undoStack.isNotEmpty()
            _canRedo.value = false
        }
        updateActiveScene(recordUndo = false) { snapshot }
        loadCustomBgFromUri(snapshot.customBackgroundUri)
        if (!notice.isNullOrBlank()) showNotice(notice)
    }

    fun commitStagedSceneEdit(
        beforeSnapshot: StudioScene,
        targetUndoDepth: Int,
        notice: String? = "ওকে — পরিবর্তন সংরক্ষিত হয়েছে"
    ) {
        val currentProj = _activeProject.value ?: return
        val currentScene = currentProj.activeScene ?: return
        while (undoStack.size > targetUndoDepth) {
            undoStack.removeLastOrNull()
        }
        if (currentScene != beforeSnapshot) {
            val idx = currentProj.activeSceneIndex.coerceIn(0, currentProj.scenes.lastIndex.coerceAtLeast(0))
            val scenesBefore = currentProj.scenes.toMutableList()
            if (scenesBefore.isNotEmpty()) {
                scenesBefore[idx] = beforeSnapshot
                undoStack.addLast(currentProj.copy(scenes = scenesBefore))
                if (undoStack.size > 40) undoStack.removeFirst()
                redoStack.clear()
            }
            scheduleAutosave(currentProj)
        }
        _canUndo.value = undoStack.isNotEmpty()
        _canRedo.value = redoStack.isNotEmpty()
        if (!notice.isNullOrBlank()) showNotice(notice)
    }

    fun createNewProject(name: String, background: SceneBackground = SceneBackground.PARK) {
        viewModelScope.launch {
            val starterChar = characters.value.firstOrNull()
            val inst = starterChar?.let {
                SceneCharacterInstance(
                    id = UUID.randomUUID().toString(),
                    characterId = it.id,
                    name = it.name.substringBefore(" ("),
                    x = 0.45f,
                    y = 0.77f
                )
            }
            val newScene = StudioScene(
                id = UUID.randomUUID().toString(),
                name = "দৃশ্য ১",
                background = background,
                durationMs = 8000L,
                characters = listOfNotNull(inst),
                cameras = listOf(CameraNode("cam1", "ক্যামেরা ১: প্রধান"))
            )
            val proj = AnimationProject(
                id = UUID.randomUUID().toString(),
                name = name.ifBlank { "নতুন কার্টুন প্রজেক্ট" },
                fps = settings.value.defaultFps,
                scenes = listOf(newScene)
            )
            projectRepo.saveProject(proj)
            loadProjectIntoEditor(proj)
            _currentDestination.value = StudioDestination.ANIMATION_STUDIO
            showNotice("\"${proj.name}\" প্রজেক্ট তৈরি হয়েছে")
        }
    }

    fun saveProjectNow() {
        val proj = _activeProject.value ?: return
        viewModelScope.launch {
            projectRepo.saveProject(proj)
            showNotice("প্রজেক্ট ফোনে সংরক্ষণ করা হয়েছে")
        }
    }

    fun saveProjectAs(newName: String) {
        val proj = _activeProject.value ?: return
        viewModelScope.launch {
            val copy = proj.copy(
                id = UUID.randomUUID().toString(),
                name = newName.ifBlank { "${proj.name} কপি" },
                createdAtMs = System.currentTimeMillis()
            )
            projectRepo.saveProject(copy)
            loadProjectIntoEditor(copy)
            showNotice("\"${copy.name}\" নামে সংরক্ষণ করা হয়েছে")
        }
    }

    fun renameProject(project: AnimationProject, newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            val renamed = project.copy(name = trimmed)
            projectRepo.saveProject(renamed)
            if (_activeProject.value?.id == renamed.id) {
                _activeProject.value = renamed
            }
        }
    }

    fun duplicateProject(project: AnimationProject) {
        viewModelScope.launch {
            val copy = projectRepo.duplicateProject(project)
            showNotice("\"${copy.name}\" কপি তৈরি হয়েছে")
        }
    }

    fun deleteProject(projectId: String) {
        viewModelScope.launch {
            projectRepo.deleteProject(projectId)
            if (_activeProject.value?.id == projectId) {
                val remaining = projects.value.firstOrNull { it.id != projectId }
                if (remaining != null) loadProjectIntoEditor(remaining)
            }
        }
    }

    // --- Scene Management ---

    fun addSceneToProject(name: String, background: SceneBackground) {
        val char1 = characters.value.firstOrNull()
        val inst = char1?.let {
            SceneCharacterInstance(UUID.randomUUID().toString(), it.id, it.name.substringBefore(" ("), 0.45f, 0.77f)
        }
        val scene = StudioScene(
            id = UUID.randomUUID().toString(),
            name = name.ifBlank { "দৃশ্য ${(_activeProject.value?.scenes?.size ?: 0) + 1}" },
            background = background,
            characters = listOfNotNull(inst),
            cameras = listOf(CameraNode("cam1", "ক্যামেরা ১: প্রধান"))
        )
        updateActiveProject { proj ->
            proj.copy(scenes = proj.scenes + scene, activeSceneIndex = proj.scenes.size)
        }
        _playheadMs.value = 0L
        _selectedCharInstanceId.value = inst?.id
    }

    fun switchActiveScene(index: Int) {
        pausePlayback()
        updateActiveProject(recordUndo = false) { proj ->
            val safe = index.coerceIn(0, proj.scenes.lastIndex.coerceAtLeast(0))
            proj.copy(activeSceneIndex = safe)
        }
        _playheadMs.value = 0L
        val scene = _activeProject.value?.activeScene
        _selectedCharInstanceId.value = scene?.characters?.firstOrNull()?.id
        loadCustomBgFromUri(scene?.customBackgroundUri)
    }

    fun saveCurrentSceneAsTemplate() {
        val scene = _activeProject.value?.activeScene ?: return
        viewModelScope.launch {
            projectRepo.saveSceneTemplate(scene)
            showNotice("\"${scene.name}\" টেমপ্লেট হিসেবে সংরক্ষিত হয়েছে")
        }
    }

    fun applySceneTemplate(template: StudioScene) {
        val cloned = template.copy(id = UUID.randomUUID().toString())
        updateActiveProject { proj ->
            proj.copy(scenes = proj.scenes + cloned, activeSceneIndex = proj.scenes.size)
        }
        _currentDestination.value = StudioDestination.SCENE_STUDIO
        showNotice("টেমপ্লেট থেকে নতুন দৃশ্য যোগ করা হয়েছে")
    }

    fun duplicateActiveScene() {
        val proj = _activeProject.value ?: return
        val scene = proj.activeScene ?: return
        val cloned = scene.copy(
            id = UUID.randomUUID().toString(),
            name = "${scene.name} (কপি)"
        )
        val insertIdx = (proj.activeSceneIndex + 1).coerceIn(0, proj.scenes.size)
        val nextScenes = proj.scenes.toMutableList().apply { add(insertIdx, cloned) }
        updateActiveProject { it.copy(scenes = nextScenes, activeSceneIndex = insertIdx) }
        _playheadMs.value = 0L
        _selectedCharInstanceId.value = cloned.characters.firstOrNull()?.id
        showNotice("নতুন দৃশ্য \"${cloned.name}\" যোগ হয়েছে")
    }

    fun deleteSceneAt(index: Int) {
        val proj = _activeProject.value ?: return
        if (proj.scenes.size <= 1) {
            showNotice("কমপক্ষে ১টি দৃশ্য থাকতে হবে")
            return
        }
        if (index !in proj.scenes.indices) return
        val nextScenes = proj.scenes.toMutableList().apply { removeAt(index) }
        val nextIdx = proj.activeSceneIndex.coerceIn(0, nextScenes.lastIndex)
        updateActiveProject { it.copy(scenes = nextScenes, activeSceneIndex = nextIdx) }
        _playheadMs.value = 0L
        val active = nextScenes[nextIdx]
        _selectedCharInstanceId.value = active.characters.firstOrNull()?.id
        loadCustomBgFromUri(active.customBackgroundUri)
        showNotice("দৃশ্য মুছে ফেলা হয়েছে")
    }

    fun applyReadyStoryTemplate(template: ReadyStoryTemplate) {
        viewModelScope.launch {
            val proj = template.toAnimationProject(characters.value, settings.value.defaultFps)
            projectRepo.saveProject(proj)
            loadProjectIntoEditor(proj)
            _currentDestination.value = StudioDestination.ANIMATION_STUDIO
            showNotice("\"${template.title}\" রেডিমেট টেমপ্লেট চালু হয়েছে")
        }
    }

    fun appendReadySceneFromTemplate(template: ReadyStoryTemplate) {
        val built = template.scenesBuilder(characters.value.associateBy { it.id }).firstOrNull() ?: return
        val cloned = built.copy(id = UUID.randomUUID().toString())
        updateActiveProject { proj ->
            proj.copy(scenes = proj.scenes + cloned, activeSceneIndex = proj.scenes.size)
        }
        _playheadMs.value = 0L
        _selectedCharInstanceId.value = cloned.characters.firstOrNull()?.id
        loadCustomBgFromUri(cloned.customBackgroundUri)
        showNotice("\"${template.title}\" থেকে নতুন দৃশ্য যোগ হয়েছে")
    }

    fun applyEasySceneEnvironment(
        background: SceneBackground,
        lighting: LightingMood,
        weather: WeatherType,
        autoCamera: Boolean
    ) {
        updateActiveScene { s ->
            val updated = s.copy(
                background = background,
                lighting = lighting,
                weather = weather
            )
            if (autoCamera) AutomationEngine.generateAutoCameraCuts(updated) else updated
        }
        showNotice("দৃশ্যের পরিবেশ ও ক্যামেরা আপডেট হয়েছে")
    }

    fun scheduleCharacterActionBeat(
        characterInstanceId: String,
        preset: MotionPreset,
        startMs: Long,
        endMs: Long,
        direction: Int = 1,
        silentTalk: Boolean = false,
        focusCamera: Boolean = false
    ) {
        val start = startMs.coerceIn(0L, 358_000L)
        val end = endMs.coerceIn(start + 500L, 360_000L)
        val dur = end - start
        updateActiveScene { s ->
            val baseScene = when (preset) {
                MotionPreset.WALK, MotionPreset.WALK_TOWARD, MotionPreset.WALK_AWAY ->
                    AutomationEngine.applyWalkAutomation(s, characterInstanceId, start, dur, 1.0f, direction, true, preset)
                MotionPreset.DRINK ->
                    AutomationEngine.applyTeaDrinkAutomation(s, characterInstanceId, start, dur)
                MotionPreset.TALK_ON_PHONE ->
                    AutomationEngine.applyPhoneCallAutomation(s, characterInstanceId, start, dur)
                MotionPreset.DRIVE_CAR ->
                    AutomationEngine.applyDriveVehicleAutomation(s, characterInstanceId, isRickshaw = false, startTimeMs = start, durationMs = dur, direction = direction)
                MotionPreset.RIDE_RICKSHAW ->
                    AutomationEngine.applyDriveVehicleAutomation(s, characterInstanceId, isRickshaw = true, startTimeMs = start, durationMs = dur, direction = direction)
                MotionPreset.CAST_FISHING_NET ->
                    AutomationEngine.applyFishingNetAutomation(s, characterInstanceId, start, dur)
                else -> {
                    val freeRow = findFreeRow(
                        existing = s.motionClips.map { Triple(it.trackRow, it.startTimeMs, it.endTimeMs) },
                        startMs = start,
                        endMs = end
                    )
                    val clip = MotionClip(
                        id = UUID.randomUUID().toString(),
                        characterInstanceId = characterInstanceId,
                        preset = preset,
                        startTimeMs = start,
                        endTimeMs = end,
                        direction = direction,
                        autoFootsteps = preset.hasFootsteps,
                        trackRow = freeRow
                    )
                    _selectedTimelineClip.value = TimelineClipSelection(TimelineClipCategory.BODY_MOTION, clip.id)
                    val extraProp = autoPropForDailyMotion(s, characterInstanceId, preset, start, end)
                    s.copy(
                        motionClips = s.motionClips + clip,
                        props = if (extraProp != null) s.props + extraProp else s.props
                    )
                }
            }
            var next = baseScene
            if (silentTalk && preset != MotionPreset.TALK_SILENT && preset != MotionPreset.TALK_ON_PHONE) {
                val talkRow = findFreeRow(
                    existing = next.motionClips.map { Triple(it.trackRow, it.startTimeMs, it.endTimeMs) },
                    startMs = start,
                    endMs = end
                )
                next = next.copy(
                    motionClips = next.motionClips + MotionClip(
                        id = UUID.randomUUID().toString(),
                        characterInstanceId = characterInstanceId,
                        preset = MotionPreset.TALK_SILENT,
                        startTimeMs = start,
                        endTimeMs = end,
                        direction = direction,
                        trackRow = talkRow
                    )
                )
            }
            if (focusCamera) {
                val camId = _selectedCameraId.value ?: next.cameras.firstOrNull()?.id ?: "cam1"
                val camRow = findFreeRow(
                    existing = next.cameraCuts.map { Triple(it.trackRow, it.startTimeMs, it.endTimeMs) },
                    startMs = start,
                    endMs = end
                )
                val cut = CameraCutClip(
                    id = UUID.randomUUID().toString(),
                    cameraId = camId,
                    startTimeMs = start,
                    endTimeMs = end,
                    motionType = CameraMotionType.SMOOTH_TRANSITION,
                    targetCharacterId = characterInstanceId,
                    targetZoom = 1.45f,
                    trackRow = camRow
                )
                next = next.copy(cameraCuts = (next.cameraCuts + cut).sortedBy { it.startTimeMs })
            }
            next.copy(durationMs = maxOf(next.durationMs, end + 500L).coerceAtMost(600_000L))
        }
        _selectedCharInstanceId.value = characterInstanceId
        _playheadMs.value = start
        showNotice("${preset.label} অ্যাকশন (${start / 1000L}সে.–${end / 1000L}সে.) যুক্ত হয়েছে")
    }

    fun updateSceneEnvironment(
        background: SceneBackground? = null,
        lighting: LightingMood? = null,
        weather: WeatherType? = null,
        durationMs: Long? = null,
        skyColorHex: Long? = null,
        groundColorHex: Long? = null,
        proceduralSpec: ProceduralSceneSpec? = null
    ) {
        updateActiveScene { s ->
            val nextBg = when {
                proceduralSpec != null -> SceneBackground.DYNAMIC_PROCEDURAL
                background != null -> background
                else -> s.background
            }
            val nextSpec = when {
                proceduralSpec != null -> proceduralSpec
                background != null && background != SceneBackground.DYNAMIC_PROCEDURAL -> null
                else -> s.proceduralSpec
            }
            s.copy(
                background = nextBg,
                proceduralSpec = nextSpec,
                lighting = lighting ?: s.lighting,
                weather = weather ?: s.weather,
                durationMs = durationMs?.coerceIn(2000L, 600_000L) ?: s.durationMs,
                customSkyHex = skyColorHex ?: s.customSkyHex,
                customGroundHex = groundColorHex ?: s.customGroundHex
            )
        }
    }

    fun synthesizeCustomProceduralBackground(description: String) {
        val trimmed = description.trim()
        if (trimmed.isBlank()) return
        val scene = _activeProject.value?.activeScene ?: return
        val spec = com.example.engine.ProceduralSceneSynthesizer.synthesizeFromDescription(trimmed, scene.lighting)
        updateSceneEnvironment(
            background = SceneBackground.DYNAMIC_PROCEDURAL,
            proceduralSpec = spec
        )
        showNotice("অফলাইন AI '${spec.themeLabel}' দৃশ্যটি নিজেই এঁকে ফেলেছে!")
    }

    fun importCustomBackgroundUri(uri: Uri) {
        viewModelScope.launch {
            val savedPath = withContext(Dispatchers.IO) {
                runCatching {
                    val dir = File(getApplication<Application>().filesDir, "backgrounds").apply { mkdirs() }
                    val file = File(dir, "bg_${UUID.randomUUID()}.jpg")
                    getApplication<Application>().contentResolver.openInputStream(uri)?.use { input ->
                        file.outputStream().use { out -> input.copyTo(out) }
                    }
                    file.absolutePath
                }.getOrNull()
            }
            if (savedPath != null) {
                updateActiveScene { s ->
                    s.copy(background = SceneBackground.CUSTOM_IMAGE, customBackgroundUri = savedPath)
                }
                loadCustomBgFromUri(savedPath)
                showNotice("কাস্টম ব্যাকগ্রাউন্ড ছবি ইম্পোর্ট হয়েছে")
            }
        }
    }

    private fun loadCustomBgFromUri(path: String?) {
        if (path.isNullOrBlank()) {
            _customBgBitmap.value = null
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val bmp = runCatching { BitmapFactory.decodeFile(path) }.getOrNull()
            _customBgBitmap.value = bmp
        }
    }

    // --- Playback Controls ---

    fun togglePlayback() {
        if (_isPlaying.value) pausePlayback() else startPlayback()
    }

    fun startPlayback() {
        val scene = _activeProject.value?.activeScene ?: return
        if (_isPlaying.value) return
        _isPlaying.value = true
        val startMs = if (_playheadMs.value >= scene.durationMs) 0L else _playheadMs.value
        _playheadMs.value = startMs

        audioEngine.playSceneMixFrom(scene, startMs, settings.value.masterVolume)

        playbackJob?.cancel()
        playbackJob = viewModelScope.launch {
            var lastWall = System.currentTimeMillis()
            while (isActive && _isPlaying.value) {
                val proj = _activeProject.value ?: break
                val activeScene = proj.activeScene ?: break
                val now = System.currentTimeMillis()
                val dt = ((now - lastWall) * _playbackSpeed.value).toLong()
                lastWall = now
                val nextMs = _playheadMs.value + dt
                if (nextMs >= activeScene.durationMs) {
                    val hasNextScene = proj.activeSceneIndex < proj.scenes.lastIndex
                    if (hasNextScene) {
                        val nextIdx = proj.activeSceneIndex + 1
                        val nextScene = proj.scenes[nextIdx]
                        _activeProject.value = proj.copy(activeSceneIndex = nextIdx)
                        _playheadMs.value = 0L
                        _selectedCharInstanceId.value = nextScene.characters.firstOrNull()?.id
                        loadCustomBgFromUri(nextScene.customBackgroundUri)
                        audioEngine.stopPlayback()
                        audioEngine.playSceneMixFrom(nextScene, 0L, settings.value.masterVolume)
                    } else if (_loopPlayback.value) {
                        val firstScene = proj.scenes.firstOrNull() ?: activeScene
                        if (proj.activeSceneIndex != 0) {
                            _activeProject.value = proj.copy(activeSceneIndex = 0)
                            _selectedCharInstanceId.value = firstScene.characters.firstOrNull()?.id
                            loadCustomBgFromUri(firstScene.customBackgroundUri)
                        }
                        _playheadMs.value = 0L
                        audioEngine.stopPlayback()
                        audioEngine.playSceneMixFrom(firstScene, 0L, settings.value.masterVolume)
                    } else {
                        _playheadMs.value = activeScene.durationMs
                        pausePlayback()
                        break
                    }
                } else {
                    _playheadMs.value = nextMs
                }
                val frameDelay = if (settings.value.performanceMode) 33L else 16L
                delay(frameDelay)
            }
        }
    }

    fun pausePlayback() {
        _isPlaying.value = false
        playbackJob?.cancel()
        playbackJob = null
        audioEngine.stopPlayback()
    }

    fun stopPlayback() {
        pausePlayback()
        _playheadMs.value = 0L
    }

    fun seekTo(timeMs: Long) {
        val dur = _activeProject.value?.activeScene?.durationMs ?: 8000L
        _playheadMs.value = timeMs.coerceIn(0L, dur)
    }

    fun stepFrame(deltaFrames: Int) {
        pausePlayback()
        val fps = (_activeProject.value?.fps ?: 24).coerceAtLeast(1)
        val stepMs = (1000L / fps).coerceAtLeast(16L)
        seekTo(_playheadMs.value + deltaFrames * stepMs)
    }

    fun toggleLoop() {
        _loopPlayback.value = !_loopPlayback.value
    }

    fun cyclePlaybackSpeed() {
        _playbackSpeed.value = when (_playbackSpeed.value) {
            0.5f -> 1.0f
            1.0f -> 1.5f
            1.5f -> 2.0f
            else -> 0.5f
        }
    }

    // --- Character Creator Studio ---

    fun selectCharacterToEdit(character: CartoonCharacter) {
        _editingCharacter.value = character
    }

    fun createBlankCharacter() {
        val fresh = CartoonCharacter(
            id = UUID.randomUUID().toString(),
            name = "নতুন চরিত্র ${(characters.value.size + 1)}",
            isTemplate = false
        )
        _editingCharacter.value = fresh
        viewModelScope.launch { projectRepo.saveCharacter(fresh) }
    }

    fun saveCharacterEdits(updated: CartoonCharacter) {
        _editingCharacter.value = updated
        viewModelScope.launch {
            projectRepo.saveCharacter(updated)
            // Keep existing scene instances matching this character ID synced with updated display name
            updateActiveScene(recordUndo = false) { s ->
                val shortName = updated.name.substringBefore(" (").ifBlank { updated.name }
                s.copy(characters = s.characters.map { inst ->
                    if (inst.characterId == updated.id) inst.copy(name = shortName) else inst
                })
            }
            showNotice("\"${updated.name}\" সংরক্ষিত হয়েছে")
        }
    }

    fun updateEditingCharacter(transform: (CartoonCharacter) -> CartoonCharacter) {
        val current = _editingCharacter.value ?: return
        val next = transform(current)
        _editingCharacter.value = next
        viewModelScope.launch { projectRepo.saveCharacter(next) }
    }

    fun duplicateCharacter(character: CartoonCharacter) {
        viewModelScope.launch {
            val copy = character.copy(
                id = UUID.randomUUID().toString(),
                name = "${character.name} (কপি)",
                isTemplate = false
            )
            projectRepo.saveCharacter(copy)
            _editingCharacter.value = copy
            showNotice("${copy.name} কপি করা হয়েছে")
        }
    }

    fun deleteCharacter(character: CartoonCharacter) {
        if (characters.value.size <= 1) return
        viewModelScope.launch {
            projectRepo.deleteCharacter(character.id)
            if (_editingCharacter.value?.id == character.id) {
                _editingCharacter.value = characters.value.firstOrNull { it.id != character.id }
            }
        }
    }

    fun importCustomCharacterUri(
        uri: Uri,
        name: String? = null,
        alsoAddToScene: Boolean = true,
        attachToEditingCharacter: Boolean = false
    ) {
        viewModelScope.launch {
            val savedPath = withContext(Dispatchers.IO) {
                runCatching {
                    val dir = File(getApplication<Application>().filesDir, "characters").apply { mkdirs() }
                    val file = File(dir, "char_${UUID.randomUUID()}.png")
                    val resolver = getApplication<Application>().contentResolver
                    val rawBmp = resolver.openInputStream(uri)?.use { input ->
                        BitmapFactory.decodeStream(input)
                    } ?: return@runCatching null
                    val maxDim = 960
                    val scaled = if (rawBmp.width > maxDim || rawBmp.height > maxDim) {
                        val ratio = minOf(maxDim.toFloat() / rawBmp.width, maxDim.toFloat() / rawBmp.height)
                        val w = (rawBmp.width * ratio).toInt().coerceAtLeast(1)
                        val h = (rawBmp.height * ratio).toInt().coerceAtLeast(1)
                        Bitmap.createScaledBitmap(rawBmp, w, h, true).also {
                            if (it != rawBmp) rawBmp.recycle()
                        }
                    } else rawBmp
                    file.outputStream().use { out ->
                        scaled.compress(Bitmap.CompressFormat.PNG, 100, out)
                    }
                    file.absolutePath to scaled
                }.getOrNull()
            }
            if (savedPath == null) {
                showNotice("নির্বাচিত ক্যারেক্টারের ছবি লোড করা যায়নি")
                return@launch
            }
            val (absPath, decodedBmp) = savedPath
            val editing = _editingCharacter.value
            val targetChar = if (attachToEditingCharacter && editing != null) {
                editing.copy(customSpritePath = absPath)
            } else {
                val cleanName = name?.trim().takeIf { !it.isNullOrEmpty() }
                    ?: "ইম্পোর্ট #${characters.value.size + 1}"
                CartoonCharacter(
                    id = UUID.randomUUID().toString(),
                    name = cleanName,
                    customSpritePath = absPath,
                    isTemplate = false
                )
            }
            _customCharacterBitmaps.value = _customCharacterBitmaps.value + (targetChar.id to decodedBmp)
            projectRepo.saveCharacter(targetChar)
            _editingCharacter.value = targetChar
            if (alsoAddToScene) {
                addCharacterToActiveScene(targetChar)
            } else {
                showNotice("\"${targetChar.name}\" ক্যারেক্টার ইম্পোর্ট হয়েছে")
            }
        }
    }

    fun clearCustomSprite(characterId: String) {
        val target = characters.value.find { it.id == characterId } ?: _editingCharacter.value ?: return
        val updated = target.copy(customSpritePath = null)
        _customCharacterBitmaps.value = _customCharacterBitmaps.value - characterId
        if (_editingCharacter.value?.id == characterId) {
            _editingCharacter.value = updated
        }
        viewModelScope.launch {
            projectRepo.saveCharacter(updated)
            showNotice("${updated.name} পুনরায় ২৪-জয়েন্ট কার্টুন রিগে ফিরেছে")
        }
    }

    fun addCharacterToActiveScene(character: CartoonCharacter) {
        val scene = _activeProject.value?.activeScene ?: return
        val offsetIdx = scene.characters.size
        val needsClone = character.isTemplate || scene.characters.any { it.characterId == character.id }
        val baseLabel = character.name.substringBefore(" (").ifBlank { character.name }
        val existingSameNameCount = scene.characters.count { it.name.startsWith(baseLabel) }
        val instanceLabel = if (existingSameNameCount > 0) "$baseLabel ${existingSameNameCount + 1}" else baseLabel

        val resolvedCharacter = if (needsClone) {
            val cloned = character.copy(
                id = UUID.randomUUID().toString(),
                name = instanceLabel,
                isTemplate = false
            )
            _customCharacterBitmaps.value[character.id]?.let { bmp ->
                _customCharacterBitmaps.value = _customCharacterBitmaps.value + (cloned.id to bmp)
            }
            viewModelScope.launch { projectRepo.saveCharacter(cloned) }
            cloned
        } else character

        val start = if (scene.characters.isEmpty()) 0L else _playheadMs.value.coerceIn(0L, (scene.durationMs - 500L).coerceAtLeast(0L))
        val end = if (scene.characters.isEmpty()) scene.durationMs else (start + 4000L).coerceAtMost(scene.durationMs)
        val freeRow = findFreeRow(
            existing = scene.characters.map { Triple(it.trackRow, it.startTimeMs, it.endTimeMs ?: scene.durationMs) },
            startMs = start,
            endMs = end
        )
        val inst = SceneCharacterInstance(
            id = UUID.randomUUID().toString(),
            characterId = resolvedCharacter.id,
            name = instanceLabel,
            x = (0.25f + (offsetIdx * 0.16f)).coerceIn(0.15f, 0.85f),
            y = 0.77f,
            facingRight = offsetIdx % 2 == 0,
            zOrder = 2 + offsetIdx,
            startTimeMs = start,
            endTimeMs = end,
            trackRow = freeRow
        )
        updateActiveScene { s -> s.copy(characters = s.characters + inst) }
        _selectedCharInstanceId.value = inst.id
        _editingCharacter.value = resolvedCharacter
        _selectedTimelineClip.value = TimelineClipSelection(TimelineClipCategory.CHARACTER, inst.id)
        showNotice("স্বতন্ত্র ক্যারেক্টার \"${inst.name}\" ও তার নিজস্ব লেয়ার যোগ হয়েছে")
    }

    fun removeCharacterFromScene(instanceId: String) {
        updateActiveScene { s ->
            s.copy(
                characters = s.characters.filterNot { it.id == instanceId },
                motionClips = s.motionClips.filterNot { it.characterInstanceId == instanceId },
                faceClips = s.faceClips.filterNot { it.characterInstanceId == instanceId }
            )
        }
    }

    // --- Stage Touch Manipulation (Move Cast/Props, IK/FK Rig Drag, Camera Touch) ---

    fun handleStageDrag(
        dragDeltaNormX: Float,
        dragDeltaNormY: Float,
        touchNormPos: Offset,
        stageWidthPx: Float,
        stageHeightPx: Float
    ) {
        val scene = _activeProject.value?.activeScene ?: return
        when (_stageToolMode.value) {
            StageToolMode.SELECT_MOVE -> {
                val selCharId = _selectedCharInstanceId.value
                val selPropId = _selectedPropId.value
                if (selCharId != null) {
                    updateActiveScene(recordUndo = false) { s ->
                        s.copy(characters = s.characters.map { c ->
                            if (c.id == selCharId) {
                                c.copy(
                                    x = (c.x + dragDeltaNormX).coerceIn(0.02f, 0.98f),
                                    y = (c.y + dragDeltaNormY).coerceIn(0.12f, 0.98f)
                                )
                            } else c
                        })
                    }
                } else if (selPropId != null) {
                    updateActiveScene(recordUndo = false) { s ->
                        s.copy(props = s.props.map { p ->
                            if (p.id == selPropId) {
                                p.copy(
                                    x = (p.x + dragDeltaNormX).coerceIn(0.02f, 0.98f),
                                    y = (p.y + dragDeltaNormY).coerceIn(0.06f, 0.98f),
                                    attachedCharacterId = null
                                )
                            } else p
                        })
                    }
                }
            }
            StageToolMode.RIG_POSE -> {
                val charId = _selectedCharInstanceId.value ?: return
                val inst = scene.characters.find { it.id == charId } ?: return
                val charModel = characters.value.find { it.id == inst.characterId } ?: return
                val currentPose = inst.poseOverride ?: CharacterPose()
                val joint = _selectedJoint.value

                if (_rigControlMode.value == RigControlMode.FK_ROTATE) {
                    val deltaDeg = (dragDeltaNormX - dragDeltaNormY) * 180f
                    val nextPose = currentPose.withJointAngle(joint, currentPose.angleOf(joint) + deltaDeg)
                    updateCharacterPose(charId, nextPose)
                } else {
                    // IK Drag for limbs, FK fallback for torso/head
                    val rootPx = Offset(inst.x * stageWidthPx, inst.y * stageHeightPx)
                    val rig = RigSolver.solveRig(
                        rootGroundPos = rootPx,
                        baseHeightPx = stageHeightPx * 0.46f * inst.scale,
                        body = charModel.body,
                        headSizeScale = charModel.face.headSize,
                        pose = currentPose,
                        facingRight = inst.facingRight
                    )
                    val targetPx = Offset(touchNormPos.x * stageWidthPx, touchNormPos.y * stageHeightPx)
                    val nextPose = when (joint) {
                        RigJoint.HAND_R, RigJoint.LOWER_ARM_R, RigJoint.FINGERS_R -> {
                            val shoulder = rig.joints[RigJoint.SHOULDER_R] ?: return
                            val (u, l) = RigSolver.solveTwoBoneIK(shoulder, targetPx, rig.upperArmLen, rig.lowerArmLen, 1f, inst.facingRight)
                            currentPose.withJointAngle(RigJoint.UPPER_ARM_R, u).withJointAngle(RigJoint.LOWER_ARM_R, l)
                        }
                        RigJoint.HAND_L, RigJoint.LOWER_ARM_L, RigJoint.FINGERS_L -> {
                            val shoulder = rig.joints[RigJoint.SHOULDER_L] ?: return
                            val (u, l) = RigSolver.solveTwoBoneIK(shoulder, targetPx, rig.upperArmLen, rig.lowerArmLen, -1f, inst.facingRight)
                            currentPose.withJointAngle(RigJoint.UPPER_ARM_L, u).withJointAngle(RigJoint.LOWER_ARM_L, l)
                        }
                        RigJoint.FOOT_R, RigJoint.LOWER_LEG_R, RigJoint.KNEE_R -> {
                            val hip = rig.joints[RigJoint.UPPER_LEG_R] ?: return
                            val (u, l) = RigSolver.solveTwoBoneIK(hip, targetPx, rig.upperLegLen, rig.lowerLegLen, 1f, inst.facingRight)
                            currentPose.withJointAngle(RigJoint.UPPER_LEG_R, u).withJointAngle(RigJoint.LOWER_LEG_R, l)
                        }
                        RigJoint.FOOT_L, RigJoint.LOWER_LEG_L, RigJoint.KNEE_L -> {
                            val hip = rig.joints[RigJoint.UPPER_LEG_L] ?: return
                            val (u, l) = RigSolver.solveTwoBoneIK(hip, targetPx, rig.upperLegLen, rig.lowerLegLen, -1f, inst.facingRight)
                            currentPose.withJointAngle(RigJoint.UPPER_LEG_L, u).withJointAngle(RigJoint.LOWER_LEG_L, l)
                        }
                        else -> {
                            val deltaDeg = (dragDeltaNormX - dragDeltaNormY) * 180f
                            currentPose.withJointAngle(joint, currentPose.angleOf(joint) + deltaDeg)
                        }
                    }
                    updateCharacterPose(charId, nextPose)
                }
            }
            StageToolMode.CAMERA_NAV -> {
                val camId = _selectedCameraId.value ?: scene.cameras.firstOrNull()?.id ?: return
                updateActiveScene(recordUndo = false) { s ->
                    s.copy(cameras = s.cameras.map { cam ->
                        if (cam.id == camId) {
                            val (cPanX, cPanY, cZoom) = AnimationEvaluator.clampCameraToBounds(
                                panX = cam.panX - dragDeltaNormX,
                                panY = cam.panY - dragDeltaNormY,
                                zoom = cam.zoom,
                                rotationDeg = cam.rotationDeg
                            )
                            cam.copy(
                                panX = cPanX,
                                panY = cPanY,
                                zoom = cZoom,
                                followCharacterId = null
                            )
                        } else cam
                    })
                }
            }
        }
    }

    fun handleStagePinchRotate(zoomFactor: Float, rotationDeltaDeg: Float) {
        val scene = _activeProject.value?.activeScene ?: return
        when (_stageToolMode.value) {
            StageToolMode.SELECT_MOVE -> {
                val selCharId = _selectedCharInstanceId.value
                val selPropId = _selectedPropId.value
                if (selCharId != null) {
                    updateActiveScene(recordUndo = false) { s ->
                        s.copy(characters = s.characters.map { c ->
                            if (c.id == selCharId) {
                                c.copy(
                                    scale = (c.scale * zoomFactor).coerceIn(0.30f, 3.20f),
                                    rotationDeg = (c.rotationDeg + rotationDeltaDeg).coerceIn(-180f, 180f)
                                )
                            } else c
                        })
                    }
                } else if (selPropId != null) {
                    updateActiveScene(recordUndo = false) { s ->
                        s.copy(props = s.props.map { p ->
                            if (p.id == selPropId) {
                                p.copy(
                                    scale = (p.scale * zoomFactor).coerceIn(0.25f, 3.50f),
                                    rotationDeg = (p.rotationDeg + rotationDeltaDeg).coerceIn(-180f, 180f)
                                )
                            } else p
                        })
                    }
                }
            }
            StageToolMode.CAMERA_NAV -> {
                val camId = _selectedCameraId.value ?: scene.cameras.firstOrNull()?.id ?: return
                updateActiveScene(recordUndo = false) { s ->
                    s.copy(cameras = s.cameras.map { cam ->
                        if (cam.id == camId) {
                            val nextRot = (cam.rotationDeg + rotationDeltaDeg).coerceIn(-35f, 35f)
                            val (cPanX, cPanY, cZoom) = AnimationEvaluator.clampCameraToBounds(
                                panX = cam.panX,
                                panY = cam.panY,
                                zoom = (cam.zoom * zoomFactor).coerceIn(1.0f, 2.8f),
                                rotationDeg = nextRot
                            )
                            cam.copy(
                                panX = cPanX,
                                panY = cPanY,
                                zoom = cZoom,
                                rotationDeg = nextRot
                            )
                        } else cam
                    })
                }
            }
            StageToolMode.RIG_POSE -> Unit
        }
    }

    fun selectNearestStageTarget(normPos: Offset, stageW: Float, stageH: Float) {
        val scene = _activeProject.value?.activeScene ?: return
        val eval = AnimationEvaluator.evaluateScene(scene, _playheadMs.value)

        if (_stageToolMode.value == StageToolMode.RIG_POSE) {
            val charId = _selectedCharInstanceId.value ?: eval.characters.firstOrNull()?.instance?.id ?: return
            val evalChar = eval.characters.find { it.instance.id == charId } ?: return
            val charModel = characters.value.find { it.id == evalChar.instance.characterId } ?: return
            val rig = RigSolver.solveRig(
                rootGroundPos = Offset(evalChar.x * stageW, evalChar.y * stageH),
                baseHeightPx = stageH * 0.46f * evalChar.scale,
                body = charModel.body,
                headSizeScale = charModel.face.headSize,
                pose = evalChar.pose,
                facingRight = evalChar.facingRight
            )
            val touchPx = Offset(normPos.x * stageW, normPos.y * stageH)
            val nearest = rig.joints.minByOrNull { (_, pos) -> (pos - touchPx).getDistance() }
            if (nearest != null) {
                _selectedJoint.value = nearest.key
            }
            return
        }

        val nearestChar = eval.characters.minByOrNull { c ->
            kotlin.math.hypot(c.x - normPos.x, (c.y - 0.16f * c.scale) - normPos.y)
        }
        val charDist = nearestChar?.let {
            kotlin.math.hypot(it.x - normPos.x, (it.y - 0.16f * it.scale) - normPos.y)
        } ?: 99f

        val nearestProp = eval.props.minByOrNull { p ->
            kotlin.math.hypot(p.x - normPos.x, p.y - normPos.y)
        }
        val propDist = nearestProp?.let { kotlin.math.hypot(it.x - normPos.x, it.y - normPos.y) } ?: 99f

        if (propDist < charDist && propDist < 0.14f && nearestProp != null) {
            selectProp(nearestProp.prop.id)
        } else if (charDist < 0.30f && nearestChar != null) {
            selectCharacterInstance(nearestChar.instance.id)
        }
    }

    fun updateCharacterPose(instanceId: String, pose: CharacterPose) {
        updateActiveScene { s ->
            s.copy(characters = s.characters.map { c ->
                if (c.id == instanceId) c.copy(poseOverride = pose) else c
            })
        }
    }

    fun updateJointAngle(angleDeg: Float) {
        val charId = _selectedCharInstanceId.value ?: return
        val inst = _activeProject.value?.activeScene?.characters?.find { it.id == charId } ?: return
        val joint = _selectedJoint.value
        val next = (inst.poseOverride ?: CharacterPose()).withJointAngle(joint, angleDeg)
        updateCharacterPose(charId, next)
    }

    fun resetSelectedCharacterPose() {
        val charId = _selectedCharInstanceId.value ?: return
        updateActiveScene { s ->
            s.copy(characters = s.characters.map { c ->
                if (c.id == charId) c.copy(poseOverride = CharacterPose(), rotationDeg = 0f) else c
            })
        }
    }

    fun applyQuickHumanPosture(preset: MotionPreset) {
        val charId = _selectedCharInstanceId.value ?: return
        val poseAndRot: Pair<CharacterPose, Float?> = when (preset) {
            MotionPreset.SIT -> CharacterPose(
                jointAngles = mapOf(
                    RigJoint.UPPER_LEG_L.name to 82f,
                    RigJoint.LOWER_LEG_L.name to -82f,
                    RigJoint.UPPER_LEG_R.name to 78f,
                    RigJoint.LOWER_LEG_R.name to -78f,
                    RigJoint.TORSO.name to -5f,
                    RigJoint.UPPER_ARM_L.name to 18f,
                    RigJoint.LOWER_ARM_L.name to -42f,
                    RigJoint.UPPER_ARM_R.name to -18f,
                    RigJoint.LOWER_ARM_R.name to 42f
                ),
                hipOffsetY = 0.12f
            ) to 0f
            MotionPreset.SIT_FLOOR -> CharacterPose(
                jointAngles = mapOf(
                    RigJoint.UPPER_LEG_L.name to 88f,
                    RigJoint.LOWER_LEG_L.name to -14f,
                    RigJoint.UPPER_LEG_R.name to 84f,
                    RigJoint.LOWER_LEG_R.name to -10f,
                    RigJoint.TORSO.name to -6f,
                    RigJoint.HEAD.name to 4f,
                    RigJoint.UPPER_ARM_L.name to 24f,
                    RigJoint.LOWER_ARM_L.name to -32f,
                    RigJoint.UPPER_ARM_R.name to -24f,
                    RigJoint.LOWER_ARM_R.name to 32f
                ),
                hipOffsetY = 0.25f
            ) to 0f
            MotionPreset.LIE_DOWN -> CharacterPose(
                jointAngles = mapOf(
                    RigJoint.HEAD.name to -6f,
                    RigJoint.UPPER_ARM_L.name to 14f,
                    RigJoint.LOWER_ARM_L.name to -18f,
                    RigJoint.UPPER_ARM_R.name to -14f,
                    RigJoint.LOWER_ARM_R.name to 18f,
                    RigJoint.UPPER_LEG_L.name to 8f,
                    RigJoint.LOWER_LEG_L.name to -10f
                ),
                hipOffsetY = 0.14f
            ) to 88f
            else -> CharacterPose() to 0f
        }
        updateActiveScene { s ->
            s.copy(characters = s.characters.map { c ->
                if (c.id == charId) {
                    c.copy(
                        poseOverride = poseAndRot.first,
                        rotationDeg = poseAndRot.second ?: c.rotationDeg
                    )
                } else c
            })
        }
        showNotice("ভঙ্গি প্রয়োগ হয়েছে: ${preset.label}")
    }

    fun saveSelectedPoseToCharacter(poseName: String) {
        val charId = _selectedCharInstanceId.value ?: return
        val inst = _activeProject.value?.activeScene?.characters?.find { it.id == charId } ?: return
        val pose = inst.poseOverride ?: CharacterPose()
        val charModel = characters.value.find { it.id == inst.characterId } ?: return
        val saved = SavedPose(UUID.randomUUID().toString(), poseName.ifBlank { "কাস্টম পোজ" }, pose)
        val updated = charModel.copy(savedPoses = charModel.savedPoses + saved)
        viewModelScope.launch {
            projectRepo.saveCharacter(updated)
            showNotice("\"${saved.name}\" পোজ ${charModel.name}-এ সংরক্ষিত হয়েছে")
        }
    }

    fun updateSelectedCharacterTransform(
        scale: Float? = null,
        rotationDeg: Float? = null,
        facingRight: Boolean? = null,
        zOrder: Int? = null,
        isSpeaking: Boolean? = null,
        viewAngle: CharacterViewAngle? = null
    ) {
        val charId = _selectedCharInstanceId.value ?: return
        updateActiveScene { s ->
            s.copy(characters = s.characters.map { c ->
                if (c.id == charId) {
                    c.copy(
                        scale = scale?.coerceIn(0.30f, 3.20f) ?: c.scale,
                        rotationDeg = rotationDeg ?: c.rotationDeg,
                        facingRight = facingRight ?: c.facingRight,
                        zOrder = zOrder ?: c.zOrder,
                        isSpeaking = isSpeaking ?: c.isSpeaking,
                        viewAngle = viewAngle ?: c.viewAngle
                    )
                } else c
            })
        }
    }

    fun scaleSelectedCharacterBy(factor: Float) {
        val charId = _selectedCharInstanceId.value ?: return
        val cur = _activeProject.value?.activeScene?.characters?.find { it.id == charId } ?: return
        updateSelectedCharacterTransform(scale = (cur.scale * factor).coerceIn(0.30f, 3.20f))
    }

    fun setSelectedCharacterViewAngle(angle: CharacterViewAngle) {
        updateSelectedCharacterTransform(viewAngle = angle)
        showNotice("দিক / কোণ: ${angle.label}")
    }

    // --- Motions, Face, Interactions & Automation ---

    fun addMotionClip(
        preset: MotionPreset,
        durationMs: Long = preset.defaultDurationMs,
        speed: Float = 1.0f,
        intensity: Float = 1.0f,
        direction: Int = 1,
        repeatCount: Int = 1,
        autoFootsteps: Boolean = preset.hasFootsteps
    ) {
        val charId = _selectedCharInstanceId.value ?: _activeProject.value?.activeScene?.characters?.firstOrNull()?.id ?: return
        val start = _playheadMs.value
        val totalDur = durationMs * repeatCount.coerceAtLeast(1)

        updateActiveScene { s ->
            var updated = when {
                (preset == MotionPreset.WALK || preset == MotionPreset.WALK_TOWARD || preset == MotionPreset.WALK_AWAY) && autoFootsteps ->
                    AutomationEngine.applyWalkAutomation(s, charId, start, totalDur, speed, direction, true, preset = preset)
                preset == MotionPreset.EAT ->
                    AutomationEngine.applyEatAutomation(s, charId, start)
                preset == MotionPreset.DRINK ->
                    AutomationEngine.applyTeaDrinkAutomation(s, charId, start, totalDur)
                preset == MotionPreset.TALK_ON_PHONE ->
                    AutomationEngine.applyPhoneCallAutomation(s, charId, start, totalDur)
                preset == MotionPreset.DRIVE_CAR ->
                    AutomationEngine.applyDriveVehicleAutomation(s, charId, isRickshaw = false, startTimeMs = start, durationMs = totalDur, direction = direction)
                preset == MotionPreset.RIDE_RICKSHAW ->
                    AutomationEngine.applyDriveVehicleAutomation(s, charId, isRickshaw = true, startTimeMs = start, durationMs = totalDur, direction = direction)
                preset == MotionPreset.CAST_FISHING_NET ->
                    AutomationEngine.applyFishingNetAutomation(s, charId, start, totalDur)
                else -> {
                    val freeRow = findFreeRow(
                        existing = s.motionClips.map { Triple(it.trackRow, it.startTimeMs, it.endTimeMs) },
                        startMs = start,
                        endMs = start + totalDur
                    )
                    val clip = MotionClip(
                        id = UUID.randomUUID().toString(),
                        characterInstanceId = charId,
                        preset = preset,
                        startTimeMs = start,
                        endTimeMs = start + totalDur,
                        speed = speed,
                        intensity = intensity,
                        direction = direction,
                        repeatCount = repeatCount,
                        autoFootsteps = autoFootsteps,
                        trackRow = freeRow
                    )
                    _selectedTimelineClip.value = TimelineClipSelection(TimelineClipCategory.BODY_MOTION, clip.id)
                    val extraProp = autoPropForDailyMotion(s, charId, preset, start, start + totalDur)
                    s.copy(
                        motionClips = s.motionClips + clip,
                        props = if (extraProp != null) s.props + extraProp else s.props
                    )
                }
            }
            if (start + totalDur > updated.durationMs) {
                updated = updated.copy(durationMs = (start + totalDur + 500L).coerceAtMost(360_000L))
            }
            updated
        }
        showNotice("${preset.label} অ্যানিমেশন যোগ করা হয়েছে")
    }

    private fun autoPropForDailyMotion(
        scene: StudioScene,
        charId: String,
        preset: MotionPreset,
        startMs: Long,
        endMs: Long
    ): SceneProp? {
        val actor = scene.characters.find { it.id == charId } ?: return null
        val propType = when (preset) {
            MotionPreset.WEIGH_GOODS -> PropType.WEIGHING_SCALE
            MotionPreset.PACK_INTO_BAG -> PropType.BAG
            MotionPreset.PAY_MONEY -> PropType.MONEY_NOTE
            MotionPreset.POUR_TEA -> PropType.TEA_KETTLE
            MotionPreset.TEACH_BOARD -> if (scene.props.none { it.type == PropType.BLACKBOARD }) PropType.BLACKBOARD else return null
            else -> return null
        }
        val isStaticBoard = propType == PropType.BLACKBOARD
        return SceneProp(
            id = UUID.randomUUID().toString(),
            type = propType,
            label = propType.label,
            x = actor.x,
            y = if (isStaticBoard) 0.48f else actor.y,
            scale = if (isStaticBoard) 1.35f else 0.95f,
            zOrder = if (isStaticBoard) 1 else 5,
            attachedCharacterId = if (isStaticBoard) null else charId,
            attachJoint = RigJoint.HAND_R,
            startTimeMs = startMs,
            endTimeMs = if (isStaticBoard) maxOf(scene.durationMs, endMs + 1000L) else endMs
        )
    }

    fun setCharacterFaceState(expression: FacialExpression, eyeDirection: EyeDirection, autoBlink: Boolean) {
        val charId = _selectedCharInstanceId.value ?: return
        val start = _playheadMs.value
        val end = (start + 2500L).coerceAtMost(360_000L)
        updateActiveScene { s ->
            val existingOverlap = s.faceClips.firstOrNull { fc ->
                fc.characterInstanceId == charId && start <= (fc.endTimeMs + 250L) && end >= (fc.startTimeMs - 250L)
            }
            if (existingOverlap != null) {
                val updatedClip = existingOverlap.copy(
                    expression = expression,
                    eyeDirection = eyeDirection,
                    autoBlink = autoBlink
                )
                _selectedTimelineClip.value = TimelineClipSelection(TimelineClipCategory.FACE_EXPR, updatedClip.id)
                s.copy(faceClips = s.faceClips.map { if (it.id == updatedClip.id) updatedClip else it })
            } else {
                val freeRow = findFreeRow(
                    existing = s.faceClips.map { Triple(it.trackRow, it.startTimeMs, it.endTimeMs) },
                    startMs = start,
                    endMs = end
                )
                val clip = FaceClip(
                    id = UUID.randomUUID().toString(),
                    characterInstanceId = charId,
                    expression = expression,
                    eyeDirection = eyeDirection,
                    autoBlink = autoBlink,
                    startTimeMs = start,
                    endTimeMs = end,
                    trackRow = freeRow
                )
                _selectedTimelineClip.value = TimelineClipSelection(TimelineClipCategory.FACE_EXPR, clip.id)
                s.copy(
                    faceClips = s.faceClips + clip,
                    durationMs = maxOf(s.durationMs, end + 300L).coerceAtMost(360_000L)
                )
            }
        }
    }

    fun applyMultiCharacterInteraction(partnerId: String, preset: InteractionPreset) {
        val actorAId = _selectedCharInstanceId.value ?: return
        if (actorAId == partnerId) return
        val start = _playheadMs.value
        updateActiveScene { s ->
            AutomationEngine.applyInteractionPreset(s, actorAId, partnerId, preset, start)
        }
        showNotice("${preset.label} মিথস্ক্রিয়া প্রয়োগ করা হয়েছে")
    }

    // --- Props ---

    fun addPropToScene(type: PropType) {
        val scene = _activeProject.value?.activeScene ?: return
        val start = _playheadMs.value.coerceIn(0L, (scene.durationMs - 500L).coerceAtLeast(0L))
        val end = (start + 3500L).coerceAtMost(scene.durationMs.coerceAtLeast(start + 1500L))
        val freeRow = findFreeRow(
            existing = scene.props.map { Triple(it.trackRow, it.startTimeMs, it.endTimeMs ?: scene.durationMs) },
            startMs = start,
            endMs = end
        )
        val prop = SceneProp(
            id = UUID.randomUUID().toString(),
            type = type,
            label = type.label,
            x = 0.5f,
            y = 0.72f,
            zOrder = 1 + scene.props.size,
            startTimeMs = start,
            endTimeMs = end,
            trackRow = freeRow
        )
        updateActiveScene { s -> s.copy(props = s.props + prop) }
        selectProp(prop.id)
        _selectedTimelineClip.value = TimelineClipSelection(TimelineClipCategory.PROP, prop.id)
    }

    fun updateSelectedProp(
        scale: Float? = null,
        rotationDeg: Float? = null,
        zOrder: Int? = null,
        colorHex: Long? = null,
        attachedCharacterId: String? = null,
        clearAttachment: Boolean = false
    ) {
        val pid = _selectedPropId.value ?: return
        updateActiveScene { s ->
            s.copy(props = s.props.map { p ->
                if (p.id == pid) {
                    p.copy(
                        scale = scale?.coerceIn(0.35f, 2.8f) ?: p.scale,
                        rotationDeg = rotationDeg ?: p.rotationDeg,
                        zOrder = zOrder ?: p.zOrder,
                        colorHex = colorHex ?: p.colorHex,
                        attachedCharacterId = if (clearAttachment) null else (attachedCharacterId ?: p.attachedCharacterId)
                    )
                } else p
            })
        }
    }

    fun deleteSelectedProp() {
        val pid = _selectedPropId.value ?: return
        updateActiveScene { s -> s.copy(props = s.props.filterNot { it.id == pid }) }
        _selectedPropId.value = null
    }

    // --- Camera Studio ---

    fun applyCameraAnglePreset(preset: CameraAnglePreset) {
        val scene = _activeProject.value?.activeScene ?: return
        val camId = _selectedCameraId.value ?: scene.cameras.firstOrNull()?.id ?: return
        val (cPanX, cPanY, cZoom) = AnimationEvaluator.clampCameraToBounds(
            panX = preset.panX,
            panY = preset.panY,
            zoom = preset.zoom,
            rotationDeg = preset.rotationDeg
        )
        updateActiveScene { s ->
            s.copy(cameras = s.cameras.map { cam ->
                if (cam.id == camId) {
                    cam.copy(
                        panX = cPanX,
                        panY = cPanY,
                        zoom = cZoom,
                        tiltDeg = preset.tiltDeg,
                        rotationDeg = preset.rotationDeg,
                        anglePreset = preset
                    )
                } else cam
            })
        }
    }

    fun addCameraNode(name: String, angle: CameraAnglePreset, followCharId: String? = null) {
        val (cPanX, cPanY, cZoom) = AnimationEvaluator.clampCameraToBounds(
            panX = angle.panX,
            panY = angle.panY,
            zoom = angle.zoom,
            rotationDeg = angle.rotationDeg
        )
        val cam = CameraNode(
            id = UUID.randomUUID().toString(),
            name = name.ifBlank { "ক্যামেরা ${(_activeProject.value?.activeScene?.cameras?.size ?: 0) + 1}" },
            panX = cPanX,
            panY = cPanY,
            zoom = cZoom,
            tiltDeg = angle.tiltDeg,
            rotationDeg = angle.rotationDeg,
            anglePreset = angle,
            followCharacterId = followCharId
        )
        updateActiveScene { s -> s.copy(cameras = s.cameras + cam) }
        _selectedCameraId.value = cam.id
    }

    fun updateCameraNode(cameraId: String, transform: (CameraNode) -> CameraNode) {
        updateActiveScene(recordUndo = false) { s ->
            s.copy(cameras = s.cameras.map { cam ->
                if (cam.id == cameraId) {
                    val raw = transform(cam)
                    val safeRot = raw.rotationDeg.coerceIn(-35f, 35f)
                    val (cPanX, cPanY, cZoom) = AnimationEvaluator.clampCameraToBounds(
                        panX = raw.panX,
                        panY = raw.panY,
                        zoom = raw.zoom,
                        rotationDeg = safeRot
                    )
                    raw.copy(panX = cPanX, panY = cPanY, zoom = cZoom, rotationDeg = safeRot)
                } else cam
            })
        }
    }

    fun addCameraCutAtPlayhead(
        cameraId: String,
        motionType: CameraMotionType,
        durationMs: Long = 2200L,
        targetCharacterId: String? = null,
        targetZoom: Float? = null
    ) {
        val start = _playheadMs.value
        val end = (start + durationMs).coerceAtMost(360_000L)
        val autoTargetChar = targetCharacterId ?: if (
            motionType == CameraMotionType.FOLLOW || motionType == CameraMotionType.TRACKING
        ) {
            _selectedCharInstanceId.value
        } else null
        updateActiveScene { s ->
            val freeRow = findFreeRow(
                existing = s.cameraCuts.map { Triple(it.trackRow, it.startTimeMs, it.endTimeMs) },
                startMs = start,
                endMs = end
            )
            val cut = CameraCutClip(
                id = UUID.randomUUID().toString(),
                cameraId = cameraId,
                startTimeMs = start,
                endTimeMs = end,
                motionType = motionType,
                targetCharacterId = autoTargetChar,
                targetZoom = targetZoom?.coerceIn(1.0f, 2.8f),
                trackRow = freeRow
            )
            _selectedTimelineClip.value = TimelineClipSelection(TimelineClipCategory.CAMERA_CUT, cut.id)
            s.copy(
                cameraCuts = (s.cameraCuts + cut).sortedBy { it.startTimeMs },
                durationMs = maxOf(s.durationMs, end + 300L).coerceAtMost(360_000L)
            )
        }
        showNotice("${motionType.label} ক্যামেরা কাট যোগ হয়েছে")
    }

    fun focusCameraOnCharacter(
        characterInstanceId: String,
        createCutAtPlayhead: Boolean = true,
        smoothPan: Boolean = true,
        zoomLevel: Float = 1.55f
    ) {
        val scene = _activeProject.value?.activeScene ?: return
        val inst = scene.characters.find { it.id == characterInstanceId } ?: return
        selectCharacterInstance(characterInstanceId)

        val camId = _selectedCameraId.value ?: scene.cameras.firstOrNull()?.id ?: "cam1"
        val start = _playheadMs.value
        val charEnd = inst.endTimeMs ?: scene.durationMs
        val cutEnd = maxOf(start + 2400L, minOf(charEnd, scene.durationMs)).coerceAtMost(360_000L)
        val safeZoom = zoomLevel.coerceIn(1.0f, 2.6f)

        updateActiveScene { s ->
            val updatedCameras = s.cameras.ifEmpty { listOf(CameraNode("cam1", "Cam 1: Main")) }.map { c ->
                if (c.id == camId) {
                    val (cPanX, cPanY, cZoom) = AnimationEvaluator.clampCameraToBounds(
                        panX = inst.x - 0.5f,
                        panY = inst.y - 0.66f,
                        zoom = safeZoom,
                        rotationDeg = c.rotationDeg
                    )
                    c.copy(
                        panX = cPanX,
                        panY = cPanY,
                        zoom = cZoom,
                        followCharacterId = characterInstanceId
                    )
                } else c
            }

            if (!createCutAtPlayhead) {
                return@updateActiveScene s.copy(cameras = updatedCameras)
            }

            // If a camera cut already starts at nearly the same playhead time, update it cleanly
            val existingSameTime = s.cameraCuts.find { kotlin.math.abs(it.startTimeMs - start) <= 200L }
            val nextCuts = if (existingSameTime != null) {
                val updatedCut = existingSameTime.copy(
                    cameraId = camId,
                    endTimeMs = maxOf(existingSameTime.endTimeMs, start + 2200L).coerceAtMost(360_000L),
                    motionType = if (smoothPan) CameraMotionType.SMOOTH_TRANSITION else CameraMotionType.FOLLOW,
                    targetCharacterId = characterInstanceId,
                    targetZoom = safeZoom
                )
                _selectedTimelineClip.value = TimelineClipSelection(TimelineClipCategory.CAMERA_CUT, updatedCut.id)
                s.cameraCuts.map { if (it.id == updatedCut.id) updatedCut else it }
            } else {
                // Trim any currently running cut right at playhead so the new character cut takes over cleanly
                val trimmed = s.cameraCuts.map { c ->
                    if (c.startTimeMs < start && c.endTimeMs > start && (start - c.startTimeMs) >= 250L) {
                        c.copy(endTimeMs = start)
                    } else c
                }
                val freeRow = findFreeRow(
                    existing = trimmed.map { Triple(it.trackRow, it.startTimeMs, it.endTimeMs) },
                    startMs = start,
                    endMs = cutEnd
                )
                val newCut = CameraCutClip(
                    id = UUID.randomUUID().toString(),
                    cameraId = camId,
                    startTimeMs = start,
                    endTimeMs = cutEnd,
                    motionType = if (smoothPan) CameraMotionType.SMOOTH_TRANSITION else CameraMotionType.FOLLOW,
                    targetCharacterId = characterInstanceId,
                    targetZoom = safeZoom,
                    trackRow = freeRow
                )
                _selectedTimelineClip.value = TimelineClipSelection(TimelineClipCategory.CAMERA_CUT, newCut.id)
                (trimmed + newCut).sortedBy { it.startTimeMs }
            }

            s.copy(
                cameras = updatedCameras,
                cameraCuts = nextCuts,
                durationMs = maxOf(s.durationMs, cutEnd).coerceAtMost(360_000L)
            )
        }
        showNotice("ক্যামেরা ${inst.name}-এর দিকে ঘুরানো হয়েছে")
    }

    fun resetCameraToWideView(createCutAtPlayhead: Boolean = true) {
        val scene = _activeProject.value?.activeScene ?: return
        val camId = _selectedCameraId.value ?: scene.cameras.firstOrNull()?.id ?: "cam1"
        val start = _playheadMs.value
        val cutEnd = (start + 2200L).coerceAtMost(360_000L)
        updateActiveScene { s ->
            val updatedCameras = s.cameras.ifEmpty { listOf(CameraNode("cam1", "ক্যামেরা ১: প্রধান")) }.map { c ->
                if (c.id == camId) {
                    c.copy(panX = 0f, panY = 0f, zoom = 1.0f, rotationDeg = 0f, tiltDeg = 0f, followCharacterId = null)
                } else c
            }
            if (!createCutAtPlayhead) {
                return@updateActiveScene s.copy(cameras = updatedCameras)
            }
            val trimmed = s.cameraCuts.map { c ->
                if (c.startTimeMs < start && c.endTimeMs > start && (start - c.startTimeMs) >= 250L) {
                    c.copy(endTimeMs = start)
                } else c
            }
            val freeRow = findFreeRow(
                existing = trimmed.map { Triple(it.trackRow, it.startTimeMs, it.endTimeMs) },
                startMs = start,
                endMs = cutEnd
            )
            val wideCut = CameraCutClip(
                id = UUID.randomUUID().toString(),
                cameraId = camId,
                startTimeMs = start,
                endTimeMs = cutEnd,
                motionType = CameraMotionType.SMOOTH_TRANSITION,
                targetCharacterId = null,
                targetZoom = 1.0f,
                trackRow = freeRow
            )
            _selectedTimelineClip.value = TimelineClipSelection(TimelineClipCategory.CAMERA_CUT, wideCut.id)
            s.copy(
                cameras = updatedCameras,
                cameraCuts = (trimmed + wideCut).sortedBy { it.startTimeMs },
                durationMs = maxOf(s.durationMs, cutEnd).coerceAtMost(360_000L)
            )
        }
        showNotice("ক্যামেরা পুরো দৃশ্যে (ওয়াইড) রিসেট হয়েছে")
    }

    fun applyCameraMotionPreset(preset: CameraMotionPreset) {
        val scene = _activeProject.value?.activeScene ?: return
        val camId = _selectedCameraId.value ?: scene.cameras.firstOrNull()?.id ?: return
        applyCameraAnglePreset(preset.angle)
        addCameraCutAtPlayhead(camId, preset.motionType, 2400L)
    }

    fun setSelectedCameraFollow(charInstanceId: String?) {
        val scene = _activeProject.value?.activeScene ?: return
        val camId = _selectedCameraId.value ?: scene.cameras.firstOrNull()?.id ?: return
        val targetChar = charInstanceId?.let { id -> scene.characters.find { it.id == id } }
        updateActiveScene { s ->
            s.copy(cameras = s.cameras.map { c ->
                if (c.id == camId) {
                    val (cPanX, cPanY, cZoom) = AnimationEvaluator.clampCameraToBounds(
                        panX = targetChar?.let { it.x - 0.5f } ?: c.panX,
                        panY = targetChar?.let { it.y - 0.66f } ?: c.panY,
                        zoom = c.zoom,
                        rotationDeg = c.rotationDeg
                    )
                    c.copy(
                        followCharacterId = charInstanceId,
                        panX = cPanX,
                        panY = cPanY,
                        zoom = cZoom
                    )
                } else c
            })
        }
    }

    fun runAiAutoCamera() {
        val scene = _activeProject.value?.activeScene ?: return
        viewModelScope.launch {
            val res = aiRepository.suggestAutoCamera(scene)
            updateActiveScene { res.scene }
            _selectedCameraId.value = res.scene.cameras.firstOrNull()?.id
            showNotice("${res.summary} (${res.noticeMessage})")
        }
    }

    // --- Audio & Voice Studio ---

    fun previewBuiltInSound(asset: SoundAsset) {
        viewModelScope.launch(Dispatchers.IO) {
            val wav = ProceduralSoundSynthesizer.ensureWavFile(getApplication(), asset)
            val samples = ProceduralSoundSynthesizer.readWavSamples(wav)
            val peaks = ProceduralSoundSynthesizer.extractWaveformPeaks(samples, 64)
            val tmpClip = AudioClip(
                id = "preview",
                title = asset.title,
                trackType = AudioTrackType.SFX,
                sourceType = AudioSourceType.BUILTIN,
                assetId = asset.id,
                filePath = wav.absolutePath,
                trimEndMs = asset.durationMs,
                originalDurationMs = asset.durationMs,
                waveformPeaks = peaks
            )
            audioEngine.playPreviewClip(tmpClip)
        }
    }

    fun addBuiltInSoundToTimeline(asset: SoundAsset) {
        val start = _playheadMs.value
        val trackType = when (asset.category) {
            com.example.domain.model.SoundCategory.BACKGROUND_MUSIC -> AudioTrackType.MUSIC
            com.example.domain.model.SoundCategory.CHARACTER_SOUNDS -> AudioTrackType.VOICE
            else -> AudioTrackType.SFX
        }
        viewModelScope.launch {
            val peaks = withContext(Dispatchers.IO) {
                val wav = ProceduralSoundSynthesizer.ensureWavFile(getApplication(), asset)
                val samples = ProceduralSoundSynthesizer.readWavSamples(wav)
                ProceduralSoundSynthesizer.extractWaveformPeaks(samples, 64)
            }
            val existingRow = _activeProject.value?.activeScene?.audioClips
                ?.filter { it.trackType == trackType }
                ?.map { Triple(it.trackRow, it.startTimeMs, it.endTimeMs) }
                ?: emptyList()
            val freeRow = findFreeRow(existingRow, start, start + asset.durationMs)
            val clip = AudioClip(
                id = UUID.randomUUID().toString(),
                title = asset.title,
                trackType = trackType,
                sourceType = AudioSourceType.BUILTIN,
                assetId = asset.id,
                characterInstanceId = if (trackType == AudioTrackType.VOICE) _selectedCharInstanceId.value else null,
                startTimeMs = start,
                trimStartMs = 0L,
                trimEndMs = asset.durationMs,
                originalDurationMs = asset.durationMs,
                volume = if (trackType == AudioTrackType.MUSIC) 0.35f else 0.85f,
                loop = asset.isLoopable && trackType == AudioTrackType.MUSIC,
                waveformPeaks = peaks,
                trackRow = freeRow
            )
            updateActiveScene { s -> s.copy(audioClips = s.audioClips + clip) }
            _selectedAudioClipId.value = clip.id
            _selectedTimelineClip.value = TimelineClipSelection(TimelineClipCategory.AUDIO, clip.id)
            showNotice("\"${asset.title}\" — ${trackType.label} ট্র্যাকে যোগ হয়েছে")
        }
    }

    fun suggestVoiceEmotionAtPlayhead(charInstanceId: String?): VoiceEmotion {
        val scene = _activeProject.value?.activeScene ?: return VoiceEmotion.NORMAL
        val t = _playheadMs.value
        val targetId = charInstanceId ?: _selectedCharInstanceId.value ?: return VoiceEmotion.NORMAL
        val activeMotion = scene.motionClips.lastOrNull { it.characterInstanceId == targetId && t in it.startTimeMs..it.endTimeMs }
        if (activeMotion != null) {
            return when (activeMotion.preset) {
                MotionPreset.RUN, MotionPreset.SPRINT, MotionPreset.JOG -> VoiceEmotion.ACTION_RUN
                MotionPreset.EMOTION_HAPPY, MotionPreset.HAPPY_DANCE, MotionPreset.FUNNY_DANCE -> VoiceEmotion.HAPPY
                MotionPreset.EMOTION_EXCITED, MotionPreset.JUMP, MotionPreset.DOUBLE_JUMP -> VoiceEmotion.EXCITED
                MotionPreset.EMOTION_ANGRY -> VoiceEmotion.ANGRY
                MotionPreset.EMOTION_SAD, MotionPreset.FALL -> VoiceEmotion.SAD
                MotionPreset.EMOTION_SCARED -> VoiceEmotion.SCARED
                MotionPreset.EMOTION_SURPRISED -> VoiceEmotion.SURPRISED
                else -> VoiceEmotion.NORMAL
            }
        }
        val activeFace = scene.faceClips.lastOrNull { it.characterInstanceId == targetId && t in it.startTimeMs..it.endTimeMs }
        return when (activeFace?.expression) {
            FacialExpression.LAUGH, FacialExpression.SMILE -> VoiceEmotion.HAPPY
            FacialExpression.ANGRY -> VoiceEmotion.ANGRY
            FacialExpression.CRY, FacialExpression.SAD -> VoiceEmotion.SAD
            FacialExpression.SHOCKED -> VoiceEmotion.SCARED
            FacialExpression.SURPRISED -> VoiceEmotion.SURPRISED
            else -> VoiceEmotion.NORMAL
        }
    }

    fun previewVoice(
        text: String,
        voiceCharacter: VoiceCharacterType,
        voiceEmotion: VoiceEmotion,
        pitch: Float = 1.0f,
        speed: Float = 1.0f
    ) {
        audioEngine.previewCustomVoice(text, voiceCharacter, voiceEmotion, pitch, speed)
    }

    fun isBengaliTtsAvailable(): Boolean = audioEngine.isBengaliTtsAvailable()

    fun applyVoiceEffectToClip(
        clipId: String,
        effect: VoiceEffectFilter,
        customPitch: Float = 1.0f,
        customSpeed: Float = 1.0f
    ) {
        val clip = _activeProject.value?.activeScene?.audioClips?.find { it.id == clipId } ?: return
        viewModelScope.launch {
            val updated = audioEngine.applyVoiceEffectToClip(clip, effect, customPitch, customSpeed)
            updateActiveScene { s ->
                s.copy(audioClips = s.audioClips.map { if (it.id == clipId) updated else it })
            }
            audioEngine.playPreviewClip(updated)
            showNotice("ভয়েস এফেক্ট প্রয়োগ হয়েছে: ${effect.label}")
        }
    }

    fun generateDialogueClip(
        text: String,
        pitch: Float = 1.0f,
        speed: Float = 1.0f,
        voiceCharacter: VoiceCharacterType = VoiceCharacterType.MALE_ADULT,
        voiceEmotion: VoiceEmotion = VoiceEmotion.NORMAL,
        syncExpression: Boolean = true,
        syncMotion: Boolean = false
    ) {
        val charId = _selectedCharInstanceId.value ?: _activeProject.value?.activeScene?.characters?.firstOrNull()?.id ?: return
        val start = _playheadMs.value
        val needsMicHint = ProceduralVoice.containsBengaliScript(text) && !audioEngine.isBengaliTtsAvailable()
        viewModelScope.launch {
            val rawClip = audioEngine.synthesizeDialogueToClip(
                characterInstanceId = charId,
                text = text,
                startTimeMs = start,
                pitch = pitch,
                speed = speed,
                voiceCharacter = voiceCharacter,
                voiceEmotion = voiceEmotion
            )
            val currentScene = _activeProject.value?.activeScene
            val existingDialogue = currentScene?.audioClips
                ?.filter { it.trackType == rawClip.trackType }
                ?.map { Triple(it.trackRow, it.startTimeMs, it.endTimeMs) }
                ?: emptyList()
            val freeRow = findFreeRow(existingDialogue, start, rawClip.endTimeMs)
            val clip = rawClip.copy(trackRow = freeRow)
            updateActiveScene { s ->
                var nextScene = s.copy(
                    audioClips = s.audioClips + clip,
                    durationMs = maxOf(s.durationMs, clip.endTimeMs + 300L).coerceAtMost(360_000L)
                )
                if (syncExpression) {
                    val faceRow = findFreeRow(
                        nextScene.faceClips.map { Triple(it.trackRow, it.startTimeMs, it.endTimeMs) },
                        start,
                        clip.endTimeMs
                    )
                    nextScene = nextScene.copy(
                        faceClips = nextScene.faceClips + FaceClip(
                            id = UUID.randomUUID().toString(),
                            characterInstanceId = charId,
                            expression = voiceEmotion.defaultExpression,
                            eyeDirection = EyeDirection.CENTER,
                            autoBlink = true,
                            startTimeMs = start,
                            endTimeMs = clip.endTimeMs,
                            trackRow = faceRow
                        )
                    )
                }
                val linkedMotion = voiceEmotion.linkedMotion
                if (syncMotion && linkedMotion != null) {
                    val motionRow = findFreeRow(
                        nextScene.motionClips.map { Triple(it.trackRow, it.startTimeMs, it.endTimeMs) },
                        start,
                        clip.endTimeMs
                    )
                    nextScene = nextScene.copy(
                        motionClips = nextScene.motionClips + MotionClip(
                            id = UUID.randomUUID().toString(),
                            characterInstanceId = charId,
                            preset = linkedMotion,
                            startTimeMs = start,
                            endTimeMs = clip.endTimeMs,
                            trackRow = motionRow
                        )
                    )
                }
                nextScene
            }
            _selectedAudioClipId.value = clip.id
            _selectedTimelineClip.value = TimelineClipSelection(TimelineClipCategory.AUDIO, clip.id)
            audioEngine.playPreviewClip(clip)
            if (needsMicHint) {
                showNotice("লিপ-সিঙ্ক যুক্ত হয়েছে। আসল বাংলা কণ্ঠের জন্য 'মাইক রেকর্ড + ফ্রি ভয়েস এফেক্ট' ব্যবহার করুন!")
            } else {
                showNotice("${voiceCharacter.label.substringBefore(" ")} (${voiceEmotion.label}) ভয়েস ও লিপ-সিঙ্ক যুক্ত হয়েছে")
            }
        }
    }

    fun startVoiceRecording() {
        try {
            audioEngine.startMicRecording()
            _isRecordingVoice.value = true
        } catch (e: Exception) {
            Log.e("StudioVM", "Mic record start failed", e)
            showNotice("মাইক্রোফোন ত্রুটি: ${e.localizedMessage}")
        }
    }

    fun stopVoiceRecording() {
        _isRecordingVoice.value = false
        val charId = _selectedCharInstanceId.value
        val start = _playheadMs.value
        viewModelScope.launch(Dispatchers.IO) {
            val rawClip = audioEngine.stopMicRecording(charId, start)
            if (rawClip != null) {
                val existingRows = _activeProject.value?.activeScene?.audioClips
                    ?.filter { it.trackType == rawClip.trackType }
                    ?.map { Triple(it.trackRow, it.startTimeMs, it.endTimeMs) }
                    ?: emptyList()
                val freeRow = findFreeRow(existingRows, start, rawClip.endTimeMs)
                val clip = rawClip.copy(trackRow = freeRow)
                updateActiveScene { s -> s.copy(audioClips = s.audioClips + clip, durationMs = maxOf(s.durationMs, clip.endTimeMs).coerceAtMost(360_000L)) }
                _selectedAudioClipId.value = clip.id
                _selectedTimelineClip.value = TimelineClipSelection(TimelineClipCategory.AUDIO, clip.id)
                showNotice("ভয়েস রেকর্ড হয়েছে (${clip.effectiveDurationMs} মি.সে.)")
            } else {
                showNotice("রেকর্ডিং খুব ছোট বা খালি")
            }
        }
    }

    fun importAudioUri(uri: Uri, trackType: AudioTrackType) {
        val scene = _activeProject.value?.activeScene
        val charId = if (trackType == AudioTrackType.DIALOGUE || trackType == AudioTrackType.VOICE) {
            _selectedCharInstanceId.value ?: scene?.characters?.firstOrNull()?.id
        } else null
        val start = _playheadMs.value
        viewModelScope.launch {
            val rawClip = audioEngine.importAudioFromUri(uri, "ইম্পোর্ট (${trackType.label})", trackType, charId, start)
            if (rawClip != null) {
                val existingRows = _activeProject.value?.activeScene?.audioClips
                    ?.filter { it.trackType == rawClip.trackType }
                    ?.map { Triple(it.trackRow, it.startTimeMs, it.endTimeMs) }
                    ?: emptyList()
                val freeRow = findFreeRow(existingRows, start, rawClip.endTimeMs)
                val clip = rawClip.copy(trackRow = freeRow)
                updateActiveScene { s ->
                    s.copy(
                        audioClips = s.audioClips + clip,
                        durationMs = maxOf(s.durationMs, clip.endTimeMs + 300L).coerceAtMost(360_000L)
                    )
                }
                _selectedAudioClipId.value = clip.id
                _selectedTimelineClip.value = TimelineClipSelection(TimelineClipCategory.AUDIO, clip.id)
                audioEngine.playPreviewClip(clip)
                if (charId != null) {
                    val charName = scene?.characters?.find { it.id == charId }?.name ?: "চরিত্র"
                    showNotice("$charName-এর সাথে অডিও অটো-সিঙ্ক হয়েছে (${"%.1f".format(clip.effectiveDurationMs / 1000f)} সে.)")
                } else {
                    showNotice("অডিও ইম্পোর্ট হয়েছে (${"%.1f".format(clip.effectiveDurationMs / 1000f)} সে.)")
                }
            } else {
                showNotice("নির্বাচিত অডিও ফাইলটি ডিকোড করা যায়নি")
            }
        }
    }

    fun importExternalVoiceForCharacter(uri: Uri, characterInstanceId: String?) {
        val scene = _activeProject.value?.activeScene ?: return
        val targetCharId = characterInstanceId ?: _selectedCharInstanceId.value ?: scene.characters.firstOrNull()?.id
        val charName = scene.characters.find { it.id == targetCharId }?.name ?: "চরিত্র"
        val start = _playheadMs.value
        viewModelScope.launch {
            val rawClip = audioEngine.importAudioFromUri(
                uri = uri,
                title = "$charName-এর ভয়েস",
                trackType = AudioTrackType.VOICE,
                characterInstanceId = targetCharId,
                startTimeMs = start
            )
            if (rawClip != null) {
                val existingRows = _activeProject.value?.activeScene?.audioClips
                    ?.filter { it.characterInstanceId == targetCharId }
                    ?.map { Triple(it.trackRow, it.startTimeMs, it.endTimeMs) }
                    ?: emptyList()
                val freeRow = findFreeRow(existingRows, start, rawClip.endTimeMs)
                val clip = rawClip.copy(trackRow = freeRow)
                updateActiveScene { s ->
                    s.copy(
                        audioClips = s.audioClips + clip,
                        durationMs = maxOf(s.durationMs, clip.endTimeMs + 300L).coerceAtMost(360_000L)
                    )
                }
                if (targetCharId != null) _selectedCharInstanceId.value = targetCharId
                _selectedAudioClipId.value = clip.id
                _selectedTimelineClip.value = TimelineClipSelection(TimelineClipCategory.AUDIO, clip.id)
                audioEngine.playPreviewClip(clip)
                showNotice("$charName-এর সাথে বাইরের ভয়েস অটো-সিঙ্ক হয়েছে (${"%.1f".format(clip.effectiveDurationMs / 1000f)} সে.)!")
            } else {
                showNotice("বাইরের ভয়েস ফাইলটি লোড করা যায়নি (MP3/WAV/M4A ব্যবহার করুন)")
            }
        }
    }

    fun updateAudioClip(clipId: String, transform: (AudioClip) -> AudioClip) {
        updateActiveScene { s ->
            s.copy(audioClips = s.audioClips.map { if (it.id == clipId) transform(it) else it })
        }
    }

    fun splitAudioClipAtPlayhead(clipId: String) {
        val t = _playheadMs.value
        val scene = _activeProject.value?.activeScene ?: return
        val clip = scene.audioClips.find { it.id == clipId } ?: return
        if (t <= clip.startTimeMs + 150L || t >= clip.endTimeMs - 150L) {
            showNotice("ভাগ করতে প্লেহেড ক্লিপের ভেতরে রাখুন")
            return
        }
        val splitOffset = ((t - clip.startTimeMs) * clip.playbackSpeed).toLong()
        val splitPoint = (clip.trimStartMs + splitOffset).coerceIn(clip.trimStartMs + 100L, clip.trimEndMs - 100L)
        val firstHalf = clip.copy(trimEndMs = splitPoint)
        val secondHalf = clip.copy(
            id = UUID.randomUUID().toString(),
            title = "${clip.title} (অংশ ২)",
            startTimeMs = t,
            trimStartMs = splitPoint
        )
        updateActiveScene { s ->
            s.copy(audioClips = s.audioClips.flatMap { if (it.id == clipId) listOf(firstHalf, secondHalf) else listOf(it) })
        }
    }

    fun duplicateAudioClip(clipId: String) {
        val scene = _activeProject.value?.activeScene ?: return
        val clip = scene.audioClips.find { it.id == clipId } ?: return
        val nextStart = clip.endTimeMs + 100L
        val nextEnd = (nextStart + clip.effectiveDurationMs).coerceAtMost(360_000L)
        val freeRow = findFreeRow(
            scene.audioClips.filter { it.trackType == clip.trackType }.map { Triple(it.trackRow, it.startTimeMs, it.endTimeMs) },
            nextStart, nextEnd
        )
        val copy = clip.copy(
            id = UUID.randomUUID().toString(),
            title = "${clip.title} কপি",
            startTimeMs = nextStart,
            trackRow = freeRow
        )
        updateActiveScene { s -> s.copy(audioClips = s.audioClips + copy, durationMs = maxOf(s.durationMs, copy.endTimeMs)) }
        _selectedAudioClipId.value = copy.id
        _selectedTimelineClip.value = TimelineClipSelection(TimelineClipCategory.AUDIO, copy.id)
    }

    fun deleteAudioClip(clipId: String) {
        updateActiveScene { s -> s.copy(audioClips = s.audioClips.filterNot { it.id == clipId }) }
        if (_selectedAudioClipId.value == clipId) _selectedAudioClipId.value = null
        if (_selectedTimelineClip.value?.id == clipId) _selectedTimelineClip.value = null
    }

    // --- Timeline & Keyframes ---

    fun addKeyframeAtPlayhead(
        targetType: KeyframeTargetType,
        easing: EasingType = EasingType.EASE_IN_OUT,
        stringValue: String? = null
    ) {
        val scene = _activeProject.value?.activeScene ?: return
        val t = _playheadMs.value
        val (targetId, value, jointName) = when (targetType) {
            KeyframeTargetType.CHAR_POS_X -> {
                val c = scene.characters.find { it.id == _selectedCharInstanceId.value } ?: return
                Triple(c.id, c.x, null)
            }
            KeyframeTargetType.CHAR_POS_Y -> {
                val c = scene.characters.find { it.id == _selectedCharInstanceId.value } ?: return
                Triple(c.id, c.y, null)
            }
            KeyframeTargetType.CHAR_SCALE -> {
                val c = scene.characters.find { it.id == _selectedCharInstanceId.value } ?: return
                Triple(c.id, c.scale, null)
            }
            KeyframeTargetType.CHAR_ROTATION -> {
                val c = scene.characters.find { it.id == _selectedCharInstanceId.value } ?: return
                Triple(c.id, c.rotationDeg, null)
            }
            KeyframeTargetType.JOINT_ANGLE -> {
                val c = scene.characters.find { it.id == _selectedCharInstanceId.value } ?: return
                val j = _selectedJoint.value
                val angle = (c.poseOverride ?: CharacterPose()).angleOf(j)
                Triple(c.id, angle, j.name)
            }
            KeyframeTargetType.FACE_EXPRESSION, KeyframeTargetType.EYE_DIR, KeyframeTargetType.MOUTH_VISEME -> {
                val c = scene.characters.find { it.id == _selectedCharInstanceId.value } ?: return
                Triple(c.id, 0f, null)
            }
            KeyframeTargetType.CHAR_VIEW_ANGLE -> {
                val c = scene.characters.find { it.id == _selectedCharInstanceId.value } ?: return
                Triple(c.id, 0f, null)
            }
            KeyframeTargetType.PROP_POS_X -> {
                val p = scene.props.find { it.id == _selectedPropId.value } ?: return
                Triple(p.id, p.x, null)
            }
            KeyframeTargetType.PROP_POS_Y -> {
                val p = scene.props.find { it.id == _selectedPropId.value } ?: return
                Triple(p.id, p.y, null)
            }
            KeyframeTargetType.PROP_SCALE -> {
                val p = scene.props.find { it.id == _selectedPropId.value } ?: return
                Triple(p.id, p.scale, null)
            }
            KeyframeTargetType.PROP_ROTATION -> {
                val p = scene.props.find { it.id == _selectedPropId.value } ?: return
                Triple(p.id, p.rotationDeg, null)
            }
            KeyframeTargetType.CAM_PAN_X -> {
                val cam = scene.cameras.find { it.id == _selectedCameraId.value } ?: scene.cameras.firstOrNull() ?: return
                Triple(cam.id, cam.panX, null)
            }
            KeyframeTargetType.CAM_PAN_Y -> {
                val cam = scene.cameras.find { it.id == _selectedCameraId.value } ?: scene.cameras.firstOrNull() ?: return
                Triple(cam.id, cam.panY, null)
            }
            KeyframeTargetType.CAM_ZOOM -> {
                val cam = scene.cameras.find { it.id == _selectedCameraId.value } ?: scene.cameras.firstOrNull() ?: return
                Triple(cam.id, cam.zoom, null)
            }
            KeyframeTargetType.CAM_ROTATION -> {
                val cam = scene.cameras.find { it.id == _selectedCameraId.value } ?: scene.cameras.firstOrNull() ?: return
                Triple(cam.id, cam.rotationDeg, null)
            }
            KeyframeTargetType.AUDIO_VOLUME -> {
                val a = scene.audioClips.find { it.id == _selectedAudioClipId.value } ?: return
                Triple(a.id, a.volume, null)
            }
        }
        val resolvedStringValue = if (targetType == KeyframeTargetType.CHAR_VIEW_ANGLE && stringValue == null) {
            scene.characters.find { it.id == targetId }?.viewAngle?.name
        } else stringValue
        val kf = Keyframe(
            id = UUID.randomUUID().toString(),
            targetId = targetId,
            targetType = targetType,
            jointName = jointName,
            timeMs = t,
            value = value,
            stringValue = resolvedStringValue,
            easing = easing
        )
        updateActiveScene { s ->
            val filtered = s.keyframes.filterNot {
                it.targetId == targetId && it.targetType == targetType && it.jointName == jointName && kotlin.math.abs(it.timeMs - t) < 60L
            }
            s.copy(keyframes = (filtered + kf).sortedBy { it.timeMs })
        }
        showNotice("${"%.1f".format(t / 1000f)} সে. সময়ে কিফ্রেম যুক্ত হয়েছে (${targetType.label})")
    }

    fun deleteKeyframe(kfId: String) {
        updateActiveScene { s -> s.copy(keyframes = s.keyframes.filterNot { it.id == kfId }) }
    }

    fun deleteMotionClip(clipId: String) {
        updateActiveScene { s -> s.copy(motionClips = s.motionClips.filterNot { it.id == clipId }) }
    }

    fun trimMotionClipEnd(clipId: String, deltaMs: Long) {
        updateActiveScene { s ->
            s.copy(motionClips = s.motionClips.map { c ->
                if (c.id == clipId) {
                    val newEnd = (c.endTimeMs + deltaMs).coerceAtLeast(c.startTimeMs + 300L)
                    c.copy(endTimeMs = newEnd)
                } else c
            })
        }
    }

    fun deleteCameraCut(cutId: String) {
        updateActiveScene { s -> s.copy(cameraCuts = s.cameraCuts.filterNot { it.id == cutId }) }
    }

    // --- Offline Smart Voice & AI Director ---

    fun setVoiceDirectorMode(mode: VoiceDirectorMode) {
        _voiceDirectorMode.value = mode
    }

    fun updateVoiceTranscriptDraft(text: String) {
        voiceController.updateTranscriptDraft(text)
    }

    fun startVoiceListening(append: Boolean = false) {
        if (_isPlaying.value) pausePlayback()
        val existing = if (append) voiceListenState.value.recognizedText else ""
        voiceController.startListening(existing)
    }

    fun stopVoiceListening() {
        voiceController.stopListening()
    }

    fun executeVoiceDirectorInput(
        spokenText: String,
        overrideMode: VoiceDirectorMode? = null,
        autoPlayStory: Boolean = true
    ) {
        val clean = spokenText.trim()
        if (clean.isBlank()) return
        voiceController.updateTranscriptDraft(clean)

        val mode = overrideMode ?: _voiceDirectorMode.value
        val fps = _activeProject.value?.fps ?: settings.value.defaultFps
        val action = SmartVoiceDirectorEngine.interpretVoiceInput(
            spokenText = clean,
            mode = mode,
            availableCharacters = characters.value,
            activeScene = _activeProject.value?.activeScene,
            fps = fps
        )
        applyVoiceControlAction(action, autoPlayStory)
    }

    private fun applyVoiceControlAction(action: VoiceControlAction, autoPlayStory: Boolean) {
        when (action) {
            is VoiceControlAction.PlaybackCommand -> {
                when (action.op) {
                    VoiceControlAction.PlaybackOp.PLAY -> {
                        if (_activeProject.value != null) {
                            if (_currentDestination.value == StudioDestination.HOME) {
                                navigateTo(StudioDestination.ANIMATION_STUDIO)
                            }
                            startPlayback()
                            reportVoiceAction("প্লেব্যাক চালু", "ভিডিও প্লে করা হয়েছে")
                        }
                    }
                    VoiceControlAction.PlaybackOp.PAUSE -> {
                        pausePlayback()
                        reportVoiceAction("প্লেব্যাক থামানো", "ভিডিও পজ করা হয়েছে")
                    }
                    VoiceControlAction.PlaybackOp.STOP -> {
                        stopPlayback()
                        reportVoiceAction("প্লেব্যাক বন্ধ", "ভিডিও শুরুতে নিয়ে যাওয়া হয়েছে")
                    }
                    VoiceControlAction.PlaybackOp.RESTART -> {
                        seekTo(0L)
                        startPlayback()
                        reportVoiceAction("প্রথম থেকে চালু", "দৃশ্যের শুরু থেকে চালু হয়েছে")
                    }
                    VoiceControlAction.PlaybackOp.TOGGLE_LOOP -> {
                        toggleLoop()
                        val st = if (_loopPlayback.value) "চালু" else "বন্ধ"
                        reportVoiceAction("লুপ মোড $st", "লুপ প্লেব্যাক $st করা হয়েছে")
                    }
                    VoiceControlAction.PlaybackOp.SPEED_DOWN -> {
                        _playbackSpeed.value = (_playbackSpeed.value - 0.25f).coerceIn(0.5f, 2.0f)
                        reportVoiceAction("গতি কমানো হয়েছে", "প্লেব্যাক গতি ${_playbackSpeed.value}x")
                    }
                    VoiceControlAction.PlaybackOp.SPEED_UP -> {
                        _playbackSpeed.value = (_playbackSpeed.value + 0.25f).coerceIn(0.5f, 2.0f)
                        reportVoiceAction("গতি বাড়ানো হয়েছে", "প্লেব্যাক গতি ${_playbackSpeed.value}x")
                    }
                    VoiceControlAction.PlaybackOp.STEP_FORWARD -> {
                        stepFrame(1)
                        reportVoiceAction("পরের ফ্রেম", "১ ফ্রেম সামনে নেওয়া হয়েছে")
                    }
                    VoiceControlAction.PlaybackOp.STEP_BACK -> {
                        stepFrame(-1)
                        reportVoiceAction("আগের ফ্রেম", "১ ফ্রেম পিছনে নেওয়া হয়েছে")
                    }
                }
            }
            is VoiceControlAction.TimelineEditCommand -> {
                when (action.op) {
                    VoiceControlAction.EditOp.UNDO -> {
                        undo()
                        reportVoiceAction("আনডু", "আগের ধাপে ফিরে যাওয়া হয়েছে")
                    }
                    VoiceControlAction.EditOp.REDO -> {
                        redo()
                        reportVoiceAction("রিডু", "পরের ধাপে নেওয়া হয়েছে")
                    }
                    VoiceControlAction.EditOp.SPLIT -> {
                        splitOrTrimAtPlayhead()
                        reportVoiceAction("ক্লিপ ভাগ", "প্লেহেড অবস্থানে ক্লিপ কাটা হয়েছে")
                    }
                    VoiceControlAction.EditOp.DELETE -> {
                        deleteActiveSelectionAtPlayhead()
                        reportVoiceAction("মুছে ফেলা", "নির্বাচিত আইটেম মুছে ফেলা হয়েছে")
                    }
                    VoiceControlAction.EditOp.DUPLICATE -> {
                        duplicateActiveSelection()
                        reportVoiceAction("কপি করা", "নির্বাচিত ক্লিপ কপি করা হয়েছে")
                    }
                }
            }
            is VoiceControlAction.NavigateCommand -> {
                navigateTo(action.destination)
                reportVoiceAction("স্ক্রিন পরিবর্তন", "${action.destination.label} খোলা হয়েছে")
            }
            is VoiceControlAction.ThemeCommand -> {
                updateSettings { it.copy(darkMode = action.darkMode) }
                val lbl = if (action.darkMode) "ডার্ক মোড" else "লাইট মোড"
                reportVoiceAction("থিম পরিবর্তন", "$lbl চালু হয়েছে")
            }
            is VoiceControlAction.CameraCommand -> {
                val scene = _activeProject.value?.activeScene
                val camId = _selectedCameraId.value ?: scene?.cameras?.firstOrNull()?.id ?: "cam1"
                when (action.op) {
                    VoiceControlAction.CameraOp.AUTO_CAMERA -> {
                        runAiAutoCamera()
                        reportVoiceAction("অটো ক্যামেরা", "দৃশ্য অনুযায়ী ক্যামেরা শট সাজানো হয়েছে")
                    }
                    VoiceControlAction.CameraOp.WIDE_RESET -> {
                        resetCameraToWideView(createCutAtPlayhead = true)
                        reportVoiceAction("ওয়াইড ক্যামেরা", "ক্যামেরা পুরো দৃশ্যে রিসেট হয়েছে")
                    }
                    VoiceControlAction.CameraOp.ZOOM_IN -> {
                        val hinted = resolveVoiceCharacterInstance(action.characterHint)
                        if (hinted != null) {
                            focusCameraOnCharacter(hinted.id, createCutAtPlayhead = true, smoothPan = true, zoomLevel = 1.65f)
                        } else {
                            updateCameraNode(camId) { cam -> cam.copy(zoom = (cam.zoom + 0.35f).coerceIn(1.0f, 2.6f)) }
                        }
                        reportVoiceAction("ক্যামেরা জুম ইন", "ক্যামেরা কাছে আনা হয়েছে")
                    }
                    VoiceControlAction.CameraOp.ZOOM_OUT -> {
                        updateCameraNode(camId) { cam -> cam.copy(zoom = (cam.zoom - 0.35f).coerceIn(1.0f, 2.6f)) }
                        reportVoiceAction("ক্যামেরা জুম আউট", "ক্যামেরা দূরে সরানো হয়েছে")
                    }
                    VoiceControlAction.CameraOp.PAN_LEFT -> {
                        updateCameraNode(camId) { cam -> cam.copy(panX = cam.panX - 0.14f, followCharacterId = null) }
                        reportVoiceAction("ক্যামেরা বামে", "ক্যামেরা বামে সরানো হয়েছে")
                    }
                    VoiceControlAction.CameraOp.PAN_RIGHT -> {
                        updateCameraNode(camId) { cam -> cam.copy(panX = cam.panX + 0.14f, followCharacterId = null) }
                        reportVoiceAction("ক্যামেরা ডানে", "ক্যামেরা ডানে সরানো হয়েছে")
                    }
                    VoiceControlAction.CameraOp.FOCUS_CHARACTER -> {
                        val hinted = resolveVoiceCharacterInstance(action.characterHint)
                        if (hinted != null) {
                            focusCameraOnCharacter(hinted.id, createCutAtPlayhead = true, smoothPan = true, zoomLevel = 1.55f)
                            reportVoiceAction("ক্যামেরা ফোকাস", "${hinted.name}-এর দিকে ক্যামেরা ঘোরানো হয়েছে")
                        }
                    }
                }
            }
            is VoiceControlAction.EnvironmentCommand -> {
                updateSceneEnvironment(
                    background = action.background,
                    lighting = action.lighting,
                    weather = action.weather,
                    proceduralSpec = action.proceduralSpec
                )
                val changes = listOfNotNull(
                    action.proceduralSpec?.themeLabel ?: action.background?.label,
                    action.lighting?.label,
                    action.weather?.label
                ).joinToString(" • ")
                reportVoiceAction("পরিবেশ আপডেট", changes.ifBlank { "দৃশ্যের পরিবেশ আপডেট হয়েছে" })
            }
            is VoiceControlAction.AddPropCommand -> {
                addPropToScene(action.propType)
                reportVoiceAction("প্রপস যুক্ত", "${action.propType.label} দৃশ্যে যোগ করা হয়েছে")
            }
            is VoiceControlAction.AddCharacterCommand -> {
                viewModelScope.launch {
                    val savedChar = action.character
                    if (!savedChar.isTemplate) {
                        projectRepo.saveCharacter(savedChar)
                    }
                    addCharacterToActiveScene(savedChar)
                    action.actionHint?.let { preset ->
                        addMotionClip(preset = preset)
                    }
                    reportVoiceAction(
                        "নতুন চরিত্র যুক্ত",
                        "${savedChar.name} (${savedChar.clothing.topStyle.label}) স্বতন্ত্র লেয়ারসহ দৃশ্যে যোগ হয়েছে"
                    )
                }
            }
            is VoiceControlAction.DirectCharacterActionCommand -> {
                val target = resolveVoiceCharacterInstance(action.targetHint)
                if (target != null) {
                    selectCharacterInstance(target.id)
                    if (action.facingRight != null || action.viewAngle != null || action.scaleMultiplier != null) {
                        updateSelectedCharacterTransform(
                            facingRight = action.facingRight,
                            viewAngle = action.viewAngle,
                            scale = action.scaleMultiplier?.let { (target.scale * it).coerceIn(0.35f, 3.0f) }
                        )
                    }
                    action.expression?.let { expr ->
                        setCharacterFaceState(expr, action.eyeDirection ?: EyeDirection.CENTER, true)
                    }
                    action.preset?.let { preset ->
                        addMotionClip(preset = preset, durationMs = action.durationMs, speed = action.speed)
                    }
                    action.propType?.let { p ->
                        addPropToScene(p)
                    }
                    val desc = action.preset?.label ?: action.expression?.label ?: "রূপান্তর"
                    reportVoiceAction("চরিত্র নির্দেশ", "${target.name}: $desc প্রয়োগ করা হয়েছে")
                } else {
                    reportVoiceAction("চরিত্র পাওয়া যায়নি", "দৃশ্যে আগে একটি চরিত্র যোগ করুন")
                }
            }
            is VoiceControlAction.ExportCommand -> {
                navigateTo(StudioDestination.EXPORT_STUDIO)
                if (action.startImmediately) {
                    startVideoExport(
                        ExportConfig(
                            resolution = settings.value.defaultResolution,
                            fps = _activeProject.value?.fps ?: settings.value.defaultFps,
                            aspectRatio = _activeProject.value?.aspectRatio ?: ExportAspectRatio.LANDSCAPE_16_9,
                            exportFullMovie = true
                        )
                    )
                    reportVoiceAction("ভিডিও এক্সপোর্ট শুরু", "MP4 ভিডিও রেন্ডারিং শুরু হয়েছে")
                } else {
                    reportVoiceAction("এক্সপোর্ট স্টুডিও", "ভিডিও এক্সপোর্ট স্ক্রিন খোলা হয়েছে")
                }
            }
            is VoiceControlAction.BuildStoryMovieCommand -> {
                applyBuiltStoryResult(action.result, autoPlayStory)
            }
        }
    }

    private fun resolveVoiceCharacterInstance(hint: String?): SceneCharacterInstance? {
        val scene = _activeProject.value?.activeScene ?: return null
        if (scene.characters.isEmpty()) return null
        if (hint.isNullOrBlank()) {
            return scene.characters.find { it.id == _selectedCharInstanceId.value } ?: scene.characters.firstOrNull()
        }
        if (hint == "প্রথম") return scene.characters.firstOrNull()
        if (hint == "দ্বিতীয়") return scene.characters.getOrNull(1) ?: scene.characters.lastOrNull()
        return scene.characters.find { it.name.contains(hint, ignoreCase = true) }
            ?: scene.characters.find { it.id == _selectedCharInstanceId.value }
            ?: scene.characters.firstOrNull()
    }

    private fun reportVoiceAction(title: String, summary: String, steps: List<String> = emptyList()) {
        _lastDirectorReport.value = VoiceDirectorReport(title, summary, steps)
        showNotice("$title: $summary")
    }

    private suspend fun synthesizePendingDialogueVoices(scene: StudioScene): StudioScene {
        var changed = false
        val updatedClips = scene.audioClips.map { clip ->
            val txt = clip.dialogueText
            if (clip.trackType == AudioTrackType.DIALOGUE &&
                clip.filePath.isNullOrBlank() &&
                !txt.isNullOrBlank()
            ) {
                changed = true
                val targetCharId = clip.characterInstanceId ?: scene.characters.firstOrNull()?.id ?: ""
                val synth = audioEngine.synthesizeDialogueToClip(
                    characterInstanceId = targetCharId,
                    text = txt,
                    startTimeMs = clip.startTimeMs,
                    pitch = clip.pitch,
                    speed = clip.playbackSpeed,
                    voiceCharacter = clip.voiceCharacter,
                    voiceEmotion = clip.voiceEmotion
                )
                val availDur = (scene.durationMs - clip.startTimeMs).coerceAtLeast(500L)
                val cappedDur = synth.originalDurationMs.coerceIn(450L, availDur)
                clip.copy(
                    filePath = synth.filePath,
                    trimEndMs = cappedDur,
                    originalDurationMs = synth.originalDurationMs,
                    waveformPeaks = synth.waveformPeaks
                )
            } else {
                clip
            }
        }
        return if (changed) scene.copy(audioClips = updatedClips) else scene
    }

    private fun applyBuiltStoryResult(built: com.example.engine.VoiceStoryBuildResult, autoPlay: Boolean) {
        viewModelScope.launch {
            _aiState.value = AiGeneratorUiState.Generating
            built.createdCharacters.forEach { customChar ->
                projectRepo.saveCharacter(customChar)
            }
            val initialScenes = built.project.scenes.toMutableList()
            if (initialScenes.isNotEmpty()) {
                initialScenes[0] = synthesizePendingDialogueVoices(initialScenes[0])
            }
            val readyProject = built.project.copy(scenes = initialScenes)
            projectRepo.saveProject(readyProject)
            loadProjectIntoEditor(readyProject)
            _currentDestination.value = StudioDestination.ANIMATION_STUDIO
            _aiState.value = AiGeneratorUiState.Ready(
                summary = built.summary,
                notice = "অ্যাপের নিজস্ব অফলাইন স্মার্ট ভয়েস AI দ্বারা তৈরি (প্রতিটি চরিত্রের নিজস্ব ফ্রি ভয়েসসহ)"
            )
            _lastDirectorReport.value = VoiceDirectorReport(
                title = "স্মার্ট AI গল্প ও ভয়েস তৈরি সম্পন্ন",
                summary = built.summary,
                steps = built.breakdownSteps
            )
            showNotice("ভিডিও ও ফ্রি ভয়েস তৈরি সম্পন্ন: ${built.summary}")
            if (autoPlay) {
                startPlayback()
            }

            // Synthesize remaining scenes' dialogues seamlessly in background so playback stays instant
            if (initialScenes.size > 1) {
                for (idx in 1 until initialScenes.size) {
                    val updatedSc = synthesizePendingDialogueVoices(initialScenes[idx])
                    if (updatedSc !== initialScenes[idx]) {
                        initialScenes[idx] = updatedSc
                        val cur = _activeProject.value
                        if (cur != null && cur.id == readyProject.id) {
                            val patchedList = cur.scenes.toMutableList()
                            if (idx in patchedList.indices) {
                                patchedList[idx] = updatedSc
                                _activeProject.value = cur.copy(scenes = patchedList)
                            }
                        }
                    }
                }
                _activeProject.value?.takeIf { it.id == readyProject.id }?.let { finalProj ->
                    projectRepo.saveProject(finalProj)
                }
            }
        }
    }

    // --- Smart Offline Story & Scene Generator ---

    fun generateSceneFromText(prompt: String) {
        if (prompt.isBlank()) return
        val fps = _activeProject.value?.fps ?: settings.value.defaultFps
        val built = SmartVoiceDirectorEngine.buildStoryProjectFromVoice(
            spokenStory = prompt,
            availableCharacters = characters.value,
            fps = fps
        )
        applyBuiltStoryResult(built, autoPlay = true)
    }

    // --- Video Export Studio ---

    fun startVideoExport(config: ExportConfig) {
        val proj = _activeProject.value ?: return
        val scene = proj.activeScene ?: return
        pausePlayback()
        exportJob?.cancel()
        exportJob = viewModelScope.launch {
            _exportState.value = ExportUiState.Exporting(0.01f, "H.264 ও AAC এনকোডার প্রস্তুত হচ্ছে...")
            try {
                val charMap = characters.value.associateBy { it.id }
                val targetScenes = if (config.exportFullMovie && proj.scenes.isNotEmpty()) {
                    proj.scenes
                } else {
                    listOf(scene)
                }
                val res = VideoExportEngine.exportScenesToMp4(
                    context = getApplication(),
                    scenes = targetScenes,
                    characterLibrary = charMap,
                    audioEngine = audioEngine,
                    config = config,
                    customBgBitmap = _customBgBitmap.value,
                    projectName = proj.name,
                    onProgress = { pct, msg ->
                        _exportState.value = ExportUiState.Exporting(pct, msg)
                    }
                )
                _exportState.value = ExportUiState.Success(res)
            } catch (e: CancellationException) {
                _exportState.value = ExportUiState.Idle
                showNotice("ভিডিও এক্সপোর্ট বাতিল করা হয়েছে")
            } catch (e: Exception) {
                Log.e("StudioVM", "Export error", e)
                _exportState.value = ExportUiState.Error(e.localizedMessage ?: "ভিডিও এক্সপোর্ট ব্যর্থ হয়েছে")
            }
        }
    }

    fun cancelVideoExport() {
        exportJob?.cancel()
        exportJob = null
        _exportState.value = ExportUiState.Idle
    }

    fun resetExportState() {
        _exportState.value = ExportUiState.Idle
    }

    // --- Settings ---

    fun updateSettings(transform: (StudioSettings) -> StudioSettings) {
        viewModelScope.launch {
            settingsStore.updateSettings(transform)
        }
    }

    fun clearCachedExportsAndAudio() {
        viewModelScope.launch(Dispatchers.IO) {
            File(getApplication<Application>().filesDir, "sound_cache").deleteRecursively()
            File(getApplication<Application>().filesDir, "exports").deleteRecursively()
            showNotice("অস্থায়ী রেন্ডার ও সাউন্ড ক্যাশ পরিষ্কার করা হয়েছে")
        }
    }

    fun setProjectFpsAndAspect(fps: Int, aspectRatio: ExportAspectRatio) {
        updateActiveProject { it.copy(fps = fps, aspectRatio = aspectRatio) }
    }

    private fun findFreeRow(
        existing: List<Triple<Int, Long, Long>>,
        startMs: Long,
        endMs: Long
    ): Int {
        var row = 0
        while (row < 8) {
            val overlaps = existing.any { (r, s, e) ->
                r == row && startMs < e && endMs > s
            }
            if (!overlaps) return row
            row++
        }
        return row
    }

    fun selectTimelineClip(selection: TimelineClipSelection?) {
        _selectedTimelineClip.value = selection
        val scene = _activeProject.value?.activeScene
        when (selection?.category) {
            TimelineClipCategory.CHARACTER -> selectCharacterInstance(selection.id)
            TimelineClipCategory.BODY_MOTION -> {
                val ownerId = scene?.motionClips?.find { it.id == selection.id }?.characterInstanceId
                if (ownerId != null) selectCharacterInstance(ownerId)
            }
            TimelineClipCategory.FACE_EXPR -> {
                val ownerId = scene?.faceClips?.find { it.id == selection.id }?.characterInstanceId
                if (ownerId != null) selectCharacterInstance(ownerId)
            }
            TimelineClipCategory.PROP -> selectProp(selection.id)
            TimelineClipCategory.AUDIO -> {
                _selectedAudioClipId.value = selection.id
                val ownerId = scene?.audioClips?.find { it.id == selection.id }?.characterInstanceId
                if (ownerId != null) selectCharacterInstance(ownerId)
            }
            else -> Unit
        }
    }

    fun moveTimelineClip(
        category: TimelineClipCategory,
        clipId: String,
        targetStartMs: Long,
        deltaRow: Int = 0
    ) {
        val clampedStart = targetStartMs.coerceAtLeast(0L)
        updateActiveScene { s ->
            var maxEnd = s.durationMs
            val nextScene = when (category) {
                TimelineClipCategory.CHARACTER -> s.copy(
                    characters = s.characters.map { c ->
                        if (c.id == clipId) {
                            val curEnd = c.endTimeMs ?: s.durationMs
                            val dur = (curEnd - c.startTimeMs).coerceAtLeast(300L)
                            val newEnd = (clampedStart + dur).coerceAtMost(360_000L)
                            maxEnd = maxOf(maxEnd, newEnd)
                            c.copy(
                                startTimeMs = clampedStart,
                                endTimeMs = newEnd,
                                trackRow = (c.trackRow + deltaRow).coerceIn(0, 6)
                            )
                        } else c
                    }
                )
                TimelineClipCategory.BODY_MOTION -> s.copy(
                    motionClips = s.motionClips.map { m ->
                        if (m.id == clipId) {
                            val dur = (m.endTimeMs - m.startTimeMs).coerceAtLeast(300L)
                            val newEnd = (clampedStart + dur).coerceAtMost(360_000L)
                            maxEnd = maxOf(maxEnd, newEnd)
                            m.copy(
                                startTimeMs = clampedStart,
                                endTimeMs = newEnd,
                                trackRow = (m.trackRow + deltaRow).coerceIn(0, 6)
                            )
                        } else m
                    }
                )
                TimelineClipCategory.FACE_EXPR -> s.copy(
                    faceClips = s.faceClips.map { f ->
                        if (f.id == clipId) {
                            val dur = (f.endTimeMs - f.startTimeMs).coerceAtLeast(300L)
                            val newEnd = (clampedStart + dur).coerceAtMost(360_000L)
                            maxEnd = maxOf(maxEnd, newEnd)
                            f.copy(
                                startTimeMs = clampedStart,
                                endTimeMs = newEnd,
                                trackRow = (f.trackRow + deltaRow).coerceIn(0, 6)
                            )
                        } else f
                    }
                )
                TimelineClipCategory.AUDIO -> s.copy(
                    audioClips = s.audioClips.map { a ->
                        if (a.id == clipId) {
                            val newEnd = (clampedStart + a.effectiveDurationMs).coerceAtMost(360_000L)
                            maxEnd = maxOf(maxEnd, newEnd)
                            a.copy(
                                startTimeMs = clampedStart,
                                trackRow = (a.trackRow + deltaRow).coerceIn(0, 6)
                            )
                        } else a
                    }
                )
                TimelineClipCategory.PROP -> s.copy(
                    props = s.props.map { p ->
                        if (p.id == clipId) {
                            val curEnd = p.endTimeMs ?: s.durationMs
                            val dur = (curEnd - p.startTimeMs).coerceAtLeast(300L)
                            val newEnd = (clampedStart + dur).coerceAtMost(360_000L)
                            maxEnd = maxOf(maxEnd, newEnd)
                            p.copy(
                                startTimeMs = clampedStart,
                                endTimeMs = newEnd,
                                trackRow = (p.trackRow + deltaRow).coerceIn(0, 6)
                            )
                        } else p
                    }
                )
                TimelineClipCategory.CAMERA_CUT -> s.copy(
                    cameraCuts = s.cameraCuts.map { c ->
                        if (c.id == clipId) {
                            val dur = (c.endTimeMs - c.startTimeMs).coerceAtLeast(300L)
                            val newEnd = (clampedStart + dur).coerceAtMost(360_000L)
                            maxEnd = maxOf(maxEnd, newEnd)
                            c.copy(
                                startTimeMs = clampedStart,
                                endTimeMs = newEnd,
                                trackRow = (c.trackRow + deltaRow).coerceIn(0, 6)
                            )
                        } else c
                    }
                )
            }
            nextScene.copy(durationMs = maxEnd)
        }
    }

    fun resizeTimelineClip(
        category: TimelineClipCategory,
        clipId: String,
        newStartMs: Long,
        newEndMs: Long
    ) {
        val safeStart = newStartMs.coerceIn(0L, 359_500L)
        val safeEnd = newEndMs.coerceIn(safeStart + 250L, 360_000L)
        updateActiveScene { s ->
            val updated = when (category) {
                TimelineClipCategory.CHARACTER -> s.copy(
                    characters = s.characters.map { c ->
                        if (c.id == clipId) c.copy(startTimeMs = safeStart, endTimeMs = safeEnd) else c
                    }
                )
                TimelineClipCategory.BODY_MOTION -> s.copy(
                    motionClips = s.motionClips.map { m ->
                        if (m.id == clipId) m.copy(startTimeMs = safeStart, endTimeMs = safeEnd) else m
                    }
                )
                TimelineClipCategory.FACE_EXPR -> s.copy(
                    faceClips = s.faceClips.map { f ->
                        if (f.id == clipId) f.copy(startTimeMs = safeStart, endTimeMs = safeEnd) else f
                    }
                )
                TimelineClipCategory.AUDIO -> s.copy(
                    audioClips = s.audioClips.map { a ->
                        if (a.id == clipId) {
                            val newDur = ((safeEnd - safeStart) * a.playbackSpeed).toLong().coerceAtLeast(200L)
                            val deltaStart = ((safeStart - a.startTimeMs) * a.playbackSpeed).toLong()
                            val nextTrimStart = (a.trimStartMs + deltaStart).coerceAtLeast(0L)
                            val nextTrimEnd = nextTrimStart + newDur
                            a.copy(
                                startTimeMs = safeStart,
                                trimStartMs = nextTrimStart,
                                trimEndMs = nextTrimEnd,
                                loop = a.loop || nextTrimEnd > a.originalDurationMs
                            )
                        } else a
                    }
                )
                TimelineClipCategory.PROP -> s.copy(
                    props = s.props.map { p ->
                        if (p.id == clipId) p.copy(startTimeMs = safeStart, endTimeMs = safeEnd) else p
                    }
                )
                TimelineClipCategory.CAMERA_CUT -> s.copy(
                    cameraCuts = s.cameraCuts.map { c ->
                        if (c.id == clipId) c.copy(startTimeMs = safeStart, endTimeMs = safeEnd) else c
                    }
                )
            }
            updated.copy(durationMs = maxOf(updated.durationMs, safeEnd))
        }
    }

    fun moveTimelineClipVertically(category: TimelineClipCategory, clipId: String, deltaRow: Int) {
        updateActiveScene { s ->
            when (category) {
                TimelineClipCategory.CHARACTER -> s.copy(
                    characters = s.characters.map { c ->
                        if (c.id == clipId) {
                            val nextZ = (c.zOrder - deltaRow).coerceAtLeast(1)
                            c.copy(trackRow = (c.trackRow + deltaRow).coerceIn(0, 6), zOrder = nextZ)
                        } else c
                    }
                )
                TimelineClipCategory.BODY_MOTION -> s.copy(
                    motionClips = s.motionClips.map { m ->
                        if (m.id == clipId) m.copy(trackRow = (m.trackRow + deltaRow).coerceIn(0, 6)) else m
                    }
                )
                TimelineClipCategory.FACE_EXPR -> s.copy(
                    faceClips = s.faceClips.map { f ->
                        if (f.id == clipId) f.copy(trackRow = (f.trackRow + deltaRow).coerceIn(0, 6)) else f
                    }
                )
                TimelineClipCategory.AUDIO -> s.copy(
                    audioClips = s.audioClips.map { a ->
                        if (a.id == clipId) a.copy(trackRow = (a.trackRow + deltaRow).coerceIn(0, 6)) else a
                    }
                )
                TimelineClipCategory.PROP -> s.copy(
                    props = s.props.map { p ->
                        if (p.id == clipId) {
                            val nextZ = (p.zOrder - deltaRow).coerceAtLeast(1)
                            p.copy(trackRow = (p.trackRow + deltaRow).coerceIn(0, 6), zOrder = nextZ)
                        } else p
                    }
                )
                TimelineClipCategory.CAMERA_CUT -> s.copy(
                    cameraCuts = s.cameraCuts.map { c ->
                        if (c.id == clipId) c.copy(trackRow = (c.trackRow + deltaRow).coerceIn(0, 6)) else c
                    }
                )
            }
        }
    }

    fun moveLayerOrder(kind: TimelineTrackKind, delta: Int) {
        updateActiveScene { s ->
            val currentOrder = s.trackOrder.ifEmpty { TimelineTrackKind.entries }.toMutableList()
            val idx = currentOrder.indexOf(kind)
            if (idx == -1) return@updateActiveScene s
            val targetIdx = (idx + delta).coerceIn(0, currentOrder.lastIndex)
            if (idx == targetIdx) return@updateActiveScene s
            currentOrder.removeAt(idx)
            currentOrder.add(targetIdx, kind)
            s.copy(trackOrder = currentOrder)
        }
    }

    fun splitTimelineClipAtPlayhead(category: TimelineClipCategory, clipId: String) {
        val scene = _activeProject.value?.activeScene ?: return
        val t = _playheadMs.value
        when (category) {
            TimelineClipCategory.AUDIO -> splitAudioClipAtPlayhead(clipId)
            TimelineClipCategory.BODY_MOTION -> {
                val clip = scene.motionClips.find { it.id == clipId } ?: return
                if (t <= clip.startTimeMs + 150L || t >= clip.endTimeMs - 150L) {
                    showNotice("ভাগ করতে প্লেহেড ক্লিপের ভেতরে রাখুন")
                    return
                }
                val first = clip.copy(endTimeMs = t)
                val second = clip.copy(id = UUID.randomUUID().toString(), startTimeMs = t)
                updateActiveScene { s ->
                    s.copy(motionClips = s.motionClips.flatMap { if (it.id == clipId) listOf(first, second) else listOf(it) })
                }
            }
            TimelineClipCategory.FACE_EXPR -> {
                val clip = scene.faceClips.find { it.id == clipId } ?: return
                if (t <= clip.startTimeMs + 150L || t >= clip.endTimeMs - 150L) {
                    showNotice("ভাগ করতে প্লেহেড ক্লিপের ভেতরে রাখুন")
                    return
                }
                val first = clip.copy(endTimeMs = t)
                val second = clip.copy(id = UUID.randomUUID().toString(), startTimeMs = t)
                updateActiveScene { s ->
                    s.copy(faceClips = s.faceClips.flatMap { if (it.id == clipId) listOf(first, second) else listOf(it) })
                }
            }
            TimelineClipCategory.CHARACTER -> {
                val inst = scene.characters.find { it.id == clipId } ?: return
                val curEnd = inst.endTimeMs ?: scene.durationMs
                if (t <= inst.startTimeMs + 150L || t >= curEnd - 150L) {
                    showNotice("ভাগ করতে প্লেহেড ক্যারেক্টার ক্লিপের ভেতরে রাখুন")
                    return
                }
                val first = inst.copy(endTimeMs = t)
                val second = inst.copy(id = UUID.randomUUID().toString(), startTimeMs = t, endTimeMs = curEnd)
                updateActiveScene { s ->
                    s.copy(characters = s.characters.flatMap { if (it.id == clipId) listOf(first, second) else listOf(it) })
                }
            }
            TimelineClipCategory.PROP -> {
                val prop = scene.props.find { it.id == clipId } ?: return
                val curEnd = prop.endTimeMs ?: scene.durationMs
                if (t <= prop.startTimeMs + 150L || t >= curEnd - 150L) {
                    showNotice("ভাগ করতে প্লেহেড প্রপ ক্লিপের ভেতরে রাখুন")
                    return
                }
                val first = prop.copy(endTimeMs = t)
                val second = prop.copy(id = UUID.randomUUID().toString(), startTimeMs = t, endTimeMs = curEnd)
                updateActiveScene { s ->
                    s.copy(props = s.props.flatMap { if (it.id == clipId) listOf(first, second) else listOf(it) })
                }
            }
            TimelineClipCategory.CAMERA_CUT -> {
                val cut = scene.cameraCuts.find { it.id == clipId } ?: return
                if (t <= cut.startTimeMs + 150L || t >= cut.endTimeMs - 150L) {
                    showNotice("ভাগ করতে প্লেহেড ক্যামেরা কাটের ভেতরে রাখুন")
                    return
                }
                val first = cut.copy(endTimeMs = t)
                val second = cut.copy(id = UUID.randomUUID().toString(), startTimeMs = t)
                updateActiveScene { s ->
                    s.copy(cameraCuts = s.cameraCuts.flatMap { if (it.id == clipId) listOf(first, second) else listOf(it) })
                }
            }
        }
    }

    fun duplicateTimelineClip(category: TimelineClipCategory, clipId: String) {
        val scene = _activeProject.value?.activeScene ?: return
        when (category) {
            TimelineClipCategory.AUDIO -> duplicateAudioClip(clipId)
            TimelineClipCategory.CHARACTER -> {
                val inst = scene.characters.find { it.id == clipId } ?: return
                val curEnd = inst.endTimeMs ?: scene.durationMs
                val dur = (curEnd - inst.startTimeMs).coerceAtLeast(1000L)
                val nextStart = if (curEnd + 300L <= scene.durationMs) curEnd + 100L else inst.startTimeMs
                val nextEnd = (nextStart + dur).coerceAtMost(360_000L)
                val freeRow = findFreeRow(
                    scene.characters.map { Triple(it.trackRow, it.startTimeMs, it.endTimeMs ?: scene.durationMs) },
                    nextStart, nextEnd
                )
                val copy = inst.copy(
                    id = UUID.randomUUID().toString(),
                    name = "${inst.name} #2",
                    x = (inst.x + 0.10f).coerceIn(0.15f, 0.85f),
                    zOrder = inst.zOrder + 1,
                    startTimeMs = nextStart,
                    endTimeMs = nextEnd,
                    trackRow = freeRow
                )
                updateActiveScene { s -> s.copy(characters = s.characters + copy, durationMs = maxOf(s.durationMs, nextEnd)) }
                selectTimelineClip(TimelineClipSelection(TimelineClipCategory.CHARACTER, copy.id))
            }
            TimelineClipCategory.BODY_MOTION -> {
                val clip = scene.motionClips.find { it.id == clipId } ?: return
                val dur = (clip.endTimeMs - clip.startTimeMs).coerceAtLeast(300L)
                val nextStart = clip.endTimeMs + 80L
                val nextEnd = (nextStart + dur).coerceAtMost(360_000L)
                val freeRow = findFreeRow(
                    scene.motionClips.map { Triple(it.trackRow, it.startTimeMs, it.endTimeMs) },
                    nextStart, nextEnd
                )
                val copy = clip.copy(id = UUID.randomUUID().toString(), startTimeMs = nextStart, endTimeMs = nextEnd, trackRow = freeRow)
                updateActiveScene { s -> s.copy(motionClips = s.motionClips + copy, durationMs = maxOf(s.durationMs, nextEnd)) }
                selectTimelineClip(TimelineClipSelection(TimelineClipCategory.BODY_MOTION, copy.id))
            }
            TimelineClipCategory.FACE_EXPR -> {
                val clip = scene.faceClips.find { it.id == clipId } ?: return
                val dur = (clip.endTimeMs - clip.startTimeMs).coerceAtLeast(300L)
                val nextStart = clip.endTimeMs + 80L
                val nextEnd = (nextStart + dur).coerceAtMost(360_000L)
                val freeRow = findFreeRow(
                    scene.faceClips.map { Triple(it.trackRow, it.startTimeMs, it.endTimeMs) },
                    nextStart, nextEnd
                )
                val copy = clip.copy(id = UUID.randomUUID().toString(), startTimeMs = nextStart, endTimeMs = nextEnd, trackRow = freeRow)
                updateActiveScene { s -> s.copy(faceClips = s.faceClips + copy, durationMs = maxOf(s.durationMs, nextEnd)) }
                selectTimelineClip(TimelineClipSelection(TimelineClipCategory.FACE_EXPR, copy.id))
            }
            TimelineClipCategory.PROP -> {
                val prop = scene.props.find { it.id == clipId } ?: return
                val curEnd = prop.endTimeMs ?: scene.durationMs
                val dur = (curEnd - prop.startTimeMs).coerceAtLeast(500L)
                val nextStart = curEnd + 80L
                val nextEnd = (nextStart + dur).coerceAtMost(360_000L)
                val freeRow = findFreeRow(
                    scene.props.map { Triple(it.trackRow, it.startTimeMs, it.endTimeMs ?: scene.durationMs) },
                    nextStart, nextEnd
                )
                val copy = prop.copy(
                    id = UUID.randomUUID().toString(),
                    x = (prop.x + 0.08f).coerceIn(0.05f, 0.95f),
                    startTimeMs = nextStart,
                    endTimeMs = nextEnd,
                    trackRow = freeRow
                )
                updateActiveScene { s -> s.copy(props = s.props + copy, durationMs = maxOf(s.durationMs, nextEnd)) }
                selectTimelineClip(TimelineClipSelection(TimelineClipCategory.PROP, copy.id))
            }
            TimelineClipCategory.CAMERA_CUT -> {
                val cut = scene.cameraCuts.find { it.id == clipId } ?: return
                val dur = (cut.endTimeMs - cut.startTimeMs).coerceAtLeast(300L)
                val nextStart = cut.endTimeMs + 80L
                val nextEnd = (nextStart + dur).coerceAtMost(360_000L)
                val freeRow = findFreeRow(
                    scene.cameraCuts.map { Triple(it.trackRow, it.startTimeMs, it.endTimeMs) },
                    nextStart, nextEnd
                )
                val copy = cut.copy(id = UUID.randomUUID().toString(), startTimeMs = nextStart, endTimeMs = nextEnd, trackRow = freeRow)
                updateActiveScene { s -> s.copy(cameraCuts = s.cameraCuts + copy, durationMs = maxOf(s.durationMs, nextEnd)) }
                selectTimelineClip(TimelineClipSelection(TimelineClipCategory.CAMERA_CUT, copy.id))
            }
        }
    }

    fun deleteTimelineClip(category: TimelineClipCategory, clipId: String) {
        when (category) {
            TimelineClipCategory.CHARACTER -> removeCharacterFromScene(clipId)
            TimelineClipCategory.BODY_MOTION -> deleteMotionClip(clipId)
            TimelineClipCategory.FACE_EXPR -> updateActiveScene { s -> s.copy(faceClips = s.faceClips.filterNot { it.id == clipId }) }
            TimelineClipCategory.AUDIO -> deleteAudioClip(clipId)
            TimelineClipCategory.PROP -> {
                updateActiveScene { s -> s.copy(props = s.props.filterNot { it.id == clipId }) }
                if (_selectedPropId.value == clipId) _selectedPropId.value = null
            }
            TimelineClipCategory.CAMERA_CUT -> deleteCameraCut(clipId)
        }
        if (_selectedTimelineClip.value?.id == clipId) {
            _selectedTimelineClip.value = null
        }
    }

    fun splitOrTrimAtPlayhead() {
        val sel = _selectedTimelineClip.value
        if (sel != null) {
            splitTimelineClipAtPlayhead(sel.category, sel.id)
            return
        }
        val scene = _activeProject.value?.activeScene ?: return
        val t = _playheadMs.value
        val selectedAudio = scene.audioClips.find { it.id == _selectedAudioClipId.value }
            ?: scene.audioClips.firstOrNull { t in (it.startTimeMs + 150L)..(it.endTimeMs - 150L) }
        if (selectedAudio != null && t in (selectedAudio.startTimeMs + 150L)..(selectedAudio.endTimeMs - 150L)) {
            splitAudioClipAtPlayhead(selectedAudio.id)
            showNotice("${"%.1f".format(t / 1000f)} সে. সময়ে অডিও ক্লিপ ভাগ হয়েছে")
            return
        }
        val activeMotion = scene.motionClips.firstOrNull { t in (it.startTimeMs + 200L)..(it.endTimeMs - 200L) }
        if (activeMotion != null) {
            splitTimelineClipAtPlayhead(TimelineClipCategory.BODY_MOTION, activeMotion.id)
            showNotice("${"%.1f".format(t / 1000f)} সে. সময়ে মোশন ক্লিপ ভাগ হয়েছে")
            return
        }
        showNotice("ক্লিপে ট্যাপ করে প্লেহেড ভেতরে রেখে কাটুন")
    }

    fun deleteActiveSelectionAtPlayhead() {
        val sel = _selectedTimelineClip.value
        if (sel != null) {
            deleteTimelineClip(sel.category, sel.id)
            showNotice("নির্বাচিত ক্লিপ মুছে ফেলা হয়েছে")
            return
        }
        val scene = _activeProject.value?.activeScene ?: return
        val t = _playheadMs.value
        val nearKf = scene.keyframes.firstOrNull { kotlin.math.abs(it.timeMs - t) <= 150L }
        if (nearKf != null) {
            deleteKeyframe(nearKf.id)
            showNotice("কিফ্রেম মুছে ফেলা হয়েছে")
            return
        }
        val selAudioId = _selectedAudioClipId.value
        if (selAudioId != null && scene.audioClips.any { it.id == selAudioId }) {
            deleteAudioClip(selAudioId)
            showNotice("অডিও ক্লিপ মুছে ফেলা হয়েছে")
            return
        }
        val selPropId = _selectedPropId.value
        if (selPropId != null && scene.props.any { it.id == selPropId }) {
            deleteSelectedProp()
            showNotice("প্রপস মুছে ফেলা হয়েছে")
            return
        }
        val activeMotion = scene.motionClips.firstOrNull { t in it.startTimeMs..it.endTimeMs } ?: scene.motionClips.lastOrNull()
        if (activeMotion != null) {
            deleteMotionClip(activeMotion.id)
            showNotice("${activeMotion.displayName} ক্লিপ মুছে ফেলা হয়েছে")
            return
        }
        showNotice("মুছতে যেকোনো ক্লিপ বা কিফ্রেমে ট্যাপ করুন")
    }

    fun duplicateActiveSelection() {
        val sel = _selectedTimelineClip.value
        if (sel != null) {
            duplicateTimelineClip(sel.category, sel.id)
            showNotice("ক্লিপ কপি করা হয়েছে")
            return
        }
        val scene = _activeProject.value?.activeScene ?: return
        val selAudioId = _selectedAudioClipId.value
        if (selAudioId != null && scene.audioClips.any { it.id == selAudioId }) {
            duplicateAudioClip(selAudioId)
            showNotice("অডিও ক্লিপ কপি করা হয়েছে")
            return
        }
        val selCharId = _selectedCharInstanceId.value
        if (selCharId != null && scene.characters.any { it.id == selCharId }) {
            duplicateTimelineClip(TimelineClipCategory.CHARACTER, selCharId)
            showNotice("ক্যারেক্টার ক্লিপ কপি করা হয়েছে")
            return
        }
        showNotice("কপি করতে যেকোনো ক্লিপে ট্যাপ করুন")
    }

    // --- Real Stock Video Auto-Editor Mode ---

    fun searchAndPrepareRealVideo(
        script: String,
        quality: RealVideoQuality,
        aspectRatio: ExportAspectRatio,
        musicMood: RealVideoMusicMood,
        requestedDurationSec: Int?,
        autoStitchImmediately: Boolean
    ) {
        realVideoJob?.cancel()
        realVideoJob = viewModelScope.launch {
            try {
                _realVideoState.value = RealVideoBuildState.Searching(0.05f, "স্ক্রিপ্ট বিশ্লেষণ ও দৃশ্য পরিকল্পনা হচ্ছে...")
                val planned = com.example.engine.RealVideoScriptPlanner.planScenesFromScript(
                    rawScript = script,
                    requestedTotalDurationMs = requestedDurationSec?.let { it * 1000L }
                )
                val resolved = mutableListOf<PlannedRealScene>()
                planned.forEachIndexed { idx, scene ->
                    val pct = 0.10f + 0.80f * (idx.toFloat() / planned.size.coerceAtLeast(1))
                    _realVideoState.value = RealVideoBuildState.Searching(
                        progress = pct,
                        status = "দৃশ্য ${idx + 1}/${planned.size}: '${scene.searchQueryEn}' ফ্রি ভিডিও খোঁজা হচ্ছে..."
                    )
                    val clips = com.example.engine.StockVideoRepository.searchStockMediaForScene(
                        primaryQuery = scene.searchQueryEn,
                        fallbackQueries = scene.fallbackQueriesEn,
                        quality = quality,
                        aspectRatio = aspectRatio
                    )
                    resolved += scene.copy(candidates = clips, selectedIndex = 0)
                }

                val matchedCount = resolved.count { it.candidates.isNotEmpty() }
                if (matchedCount == 0) {
                    _realVideoState.value = RealVideoBuildState.Error(
                        message = "অনলাইন থেকে এই মুহূর্তে কোনো ফ্রি ভিডিও পাওয়া যায়নি। ইন্টারনেট সংযোগ বা অন্য দৃশ্যের বর্ণনা দিয়ে চেষ্টা করুন।",
                        scenes = resolved
                    )
                    return@launch
                }

                if (autoStitchImmediately) {
                    runRealVideoAssembly(
                        scenes = resolved,
                        quality = quality,
                        aspectRatio = aspectRatio,
                        musicMood = musicMood,
                        projectTitle = script.take(28)
                    )
                } else {
                    _realVideoState.value = RealVideoBuildState.ReadyToStitch(
                        scenes = resolved,
                        infoText = "${resolved.size}টি দৃশ্যের মধ্যে ${matchedCount}টির জন্য ফ্রি স্টক ভিডিও পাওয়া গেছে!"
                    )
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                _realVideoState.value = RealVideoBuildState.Idle
            } catch (e: Exception) {
                _realVideoState.value = RealVideoBuildState.Error(
                    message = e.localizedMessage ?: "রিয়েল ভিডিও খোঁজায় সমস্যা হয়েছে"
                )
            }
        }
    }

    fun cycleRealSceneCandidate(sceneIdx: Int) {
        val current = _realVideoState.value
        if (current is RealVideoBuildState.ReadyToStitch) {
            val updated = current.scenes.mapIndexed { idx, sc ->
                if (idx == sceneIdx && sc.candidates.isNotEmpty()) {
                    sc.copy(selectedIndex = (sc.selectedIndex + 1) % sc.candidates.size)
                } else sc
            }
            _realVideoState.value = current.copy(scenes = updated)
        }
    }

    fun stitchPreparedRealVideo(
        scenes: List<PlannedRealScene>,
        quality: RealVideoQuality,
        aspectRatio: ExportAspectRatio,
        musicMood: RealVideoMusicMood,
        title: String
    ) {
        realVideoJob?.cancel()
        realVideoJob = viewModelScope.launch {
            runRealVideoAssembly(scenes, quality, aspectRatio, musicMood, title)
        }
    }

    private suspend fun runRealVideoAssembly(
        scenes: List<PlannedRealScene>,
        quality: RealVideoQuality,
        aspectRatio: ExportAspectRatio,
        musicMood: RealVideoMusicMood,
        projectTitle: String
    ) {
        try {
            _realVideoState.value = RealVideoBuildState.Assembling(
                progress = 0.05f,
                status = "ভিডিও ডাউনলোড শুরু হচ্ছে...",
                scenes = scenes
            )
            val result = com.example.engine.RealVideoAssemblerEngine.assembleAndExportRealVideo(
                context = getApplication(),
                scenes = scenes,
                quality = quality,
                aspectRatio = aspectRatio,
                musicMood = musicMood,
                projectTitle = projectTitle
            ) { pct, msg ->
                _realVideoState.value = RealVideoBuildState.Assembling(pct, msg, scenes)
            }
            _realVideoState.value = RealVideoBuildState.Completed(scenes, result)
            showNotice("রিয়েল ভিডিও সফলভাবে তৈরি ও গ্যালারিতে সেভ হয়েছে!")
        } catch (e: kotlinx.coroutines.CancellationException) {
            _realVideoState.value = RealVideoBuildState.ReadyToStitch(scenes, "জোড়া লাগানো বাতিল করা হয়েছে")
        } catch (e: Exception) {
            _realVideoState.value = RealVideoBuildState.Error(
                message = e.localizedMessage ?: "রিয়েল ভিডিও এডিট করতে সমস্যা হয়েছে",
                scenes = scenes
            )
        }
    }

    fun saveRealVideoToGalleryNow(result: com.example.engine.ExportResult) {
        viewModelScope.launch(Dispatchers.IO) {
            val uri = com.example.engine.VideoExportEngine.saveMp4ToDeviceGallery(getApplication(), result.localFile)
            if (uri != null) {
                showNotice("ভিডিও ডিভাইসের গ্যালারিতে (Movies/ToonMotion Studio) ডাউনলোড হয়েছে!")
            } else {
                showNotice("ফাইলটি অ্যাপ স্টোরেজে (${result.localFile.name}) সেভ আছে; শেয়ার বাটনেও নিতে পারেন।")
            }
        }
    }

    fun cancelRealVideoJob() {
        realVideoJob?.cancel()
        _realVideoState.value = RealVideoBuildState.Idle
        showNotice("রিয়েল ভিডিও প্রক্রিয়া বাতিল হয়েছে")
    }

    fun resetRealVideoState() {
        realVideoJob?.cancel()
        _realVideoState.value = RealVideoBuildState.Idle
    }
}
