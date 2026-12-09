package com.story.studio.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.story.studio.engine.ModelStorageManager
import com.story.studio.engine.NativeStoryBridge
import com.story.studio.engine.PersistedStudioConfig
import com.story.studio.engine.SequentialEngine
import com.story.studio.model.EngineCapabilities
import com.story.studio.model.PipelineStage
import com.story.studio.model.PipelineStatus
import com.story.studio.model.SpeakerRole
import com.story.studio.model.StoryEpisode
import com.story.studio.model.VoiceAssignment
import com.story.studio.voice.VoiceStudioManager
import com.story.studio.voice.VoiceStudioUiState
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class StudioTab(val label: String) {
    STORY("Story"),
    MODELS("Models"),
    VOICES("Voices"),
}

data class StudioMainUiState(
    val selectedTab: StudioTab = StudioTab.STORY,
    val promptInput: String = "",
    val currentPartNumber: Int = 1,
    val episodesByPart: Map<Int, StoryEpisode> = emptyMap(),
    val activeSceneIndex: Int = 0,
    val capabilities: EngineCapabilities = EngineCapabilities(),
    val isImportingModel: Boolean = false,
    val bannerMessage: String? = null,
    val voiceProfiles: Map<SpeakerRole, VoiceAssignment> = SpeakerRole.entries.associateWith {
        VoiceAssignment(role = it)
    },
)

class StoryStudioViewModel(application: Application) : AndroidViewModel(application) {

    private val storageManager = ModelStorageManager(application)
    private val sequentialEngine = SequentialEngine(application, storageManager)
    val voiceStudio = VoiceStudioManager(application)

    private val _uiState = MutableStateFlow(
        StudioMainUiState(capabilities = NativeStoryBridge.getCapabilities()),
    )
    val uiState: StateFlow<StudioMainUiState> = _uiState.asStateFlow()

    val persistedConfig: StateFlow<PersistedStudioConfig> = storageManager.configFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), PersistedStudioConfig())

    val pipelineStatus: StateFlow<PipelineStatus> = sequentialEngine.status
    val voiceState: StateFlow<VoiceStudioUiState> = voiceStudio.state

    private var generationJob: Job? = null
    private var playbackJob: Job? = null

    init {
        voiceStudio.initialize()
        viewModelScope.launch {
            storageManager.configFlow.collect { cfg ->
                _uiState.update { current ->
                    val updatedProfiles = current.voiceProfiles.toMutableMap()
                    updatedProfiles[SpeakerRole.MALE_1] = (updatedProfiles[SpeakerRole.MALE_1] ?: VoiceAssignment(SpeakerRole.MALE_1)).copy(
                        customAudioPath = cfg.male1AudioPath,
                        customAudioLabel = cfg.male1AudioLabel,
                        playCueBeforeSpeech = cfg.playCustomVoiceCue,
                    )
                    updatedProfiles[SpeakerRole.FEMALE_1] = (updatedProfiles[SpeakerRole.FEMALE_1] ?: VoiceAssignment(SpeakerRole.FEMALE_1)).copy(
                        customAudioPath = cfg.female1AudioPath,
                        customAudioLabel = cfg.female1AudioLabel,
                        playCueBeforeSpeech = cfg.playCustomVoiceCue,
                    )
                    current.copy(voiceProfiles = updatedProfiles)
                }
            }
        }
    }

    fun selectTab(tab: StudioTab) {
        _uiState.update { it.copy(selectedTab = tab) }
    }

    fun updatePrompt(text: String) {
        _uiState.update { it.copy(promptInput = text) }
    }

    fun selectPart(partNumber: Int) {
        _uiState.update {
            it.copy(
                currentPartNumber = partNumber.coerceIn(1, 3),
                activeSceneIndex = 0,
            )
        }
    }

    fun selectScene(sceneIndex: Int) {
        _uiState.update { it.copy(activeSceneIndex = sceneIndex) }
    }

    fun dismissBanner() {
        _uiState.update { it.copy(bannerMessage = null) }
    }

    fun importLlmModel(uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isImportingModel = true, bannerMessage = null) }
            val result = storageManager.importModelFromUri(uri, "llm_models")
            result.onSuccess { info ->
                storageManager.saveLlmModel(info)
                _uiState.update {
                    it.copy(
                        isImportingModel = false,
                        bannerMessage = "LLM model ready: ${info.displayName}",
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isImportingModel = false,
                        bannerMessage = "Failed to import GGUF model: ${err.message}",
                    )
                }
            }
        }
    }

    fun importSdModel(uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isImportingModel = true, bannerMessage = null) }
            val result = storageManager.importModelFromUri(uri, "sd_models")
            result.onSuccess { info ->
                storageManager.saveSdModel(info)
                _uiState.update {
                    it.copy(
                        isImportingModel = false,
                        bannerMessage = "2D model ready: ${info.displayName}",
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isImportingModel = false,
                        bannerMessage = "Failed to import 2D model: ${err.message}",
                    )
                }
            }
        }
    }

    fun clearSdModel() {
        viewModelScope.launch {
            storageManager.saveSdModel(null)
            _uiState.update { it.copy(bannerMessage = "2D image model cleared (text-only mode).") }
        }
    }

    fun generateCurrentPart() {
        val state = _uiState.value
        val cfg = persistedConfig.value
        val prompt = state.promptInput.trim()

        if (prompt.isEmpty()) {
            _uiState.update { it.copy(bannerMessage = "Please enter a story prompt first.") }
            return
        }
        if (cfg.llmModelPath.isBlank()) {
            _uiState.update {
                it.copy(
                    selectedTab = StudioTab.MODELS,
                    bannerMessage = "Select your local .gguf LLM model first (e.g. bengali-storyteller-3b-Q4_K_M.gguf).",
                )
            }
            return
        }

        val part = state.currentPartNumber
        val previousSummary = when (part) {
            2 -> state.episodesByPart[1]?.summary.orEmpty().ifBlank { cfg.part1Summary }
            3 -> state.episodesByPart[2]?.summary.orEmpty().ifBlank { cfg.part2Summary }
            else -> ""
        }

        voiceStudio.stopPlayback()
        generationJob?.cancel()
        generationJob = viewModelScope.launch {
            val result = sequentialEngine.runEpisodePipeline(
                prompt = prompt,
                partNumber = part,
                previousSummary = previousSummary,
                llmModelPath = cfg.llmModelPath,
                sdModelPath = cfg.sdModelPath.ifBlank { null },
            )
            result.onSuccess { episode ->
                _uiState.update { current ->
                    current.copy(
                        episodesByPart = current.episodesByPart + (part to episode),
                        activeSceneIndex = 0,
                        bannerMessage = "Part $part generated (${episode.segments.size} segments, ${episode.scenes.size} scenes).",
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(bannerMessage = err.message ?: "Story generation failed.")
                }
            }
        }
    }

    fun generateNextPart() {
        val nextPart = (_uiState.value.currentPartNumber + 1).coerceAtMost(3)
        _uiState.update { it.copy(currentPartNumber = nextPart, activeSceneIndex = 0) }
        generateCurrentPart()
    }

    fun cancelGeneration() {
        sequentialEngine.cancelGeneration()
        generationJob?.cancel()
        sequentialEngine.resetStatus()
    }

    fun toggleListenStory() {
        if (voiceState.value.isPlayingStory) {
            playbackJob?.cancel()
            voiceStudio.stopPlayback()
            return
        }

        val state = _uiState.value
        val episode = state.episodesByPart[state.currentPartNumber] ?: return
        playbackJob?.cancel()
        playbackJob = viewModelScope.launch {
            voiceStudio.playEpisodeSequentially(
                segments = episode.segments,
                voiceAssignments = state.voiceProfiles,
                onSegmentChanged = { segment ->
                    _uiState.update { it.copy(activeSceneIndex = segment.sceneIndex) }
                },
                onComplete = {},
            )
        }
    }

    fun startRecordingVoice(role: SpeakerRole) {
        voiceStudio.startRecording(role, viewModelScope)
    }

    fun stopRecordingVoice(role: SpeakerRole) {
        val recordedFile = voiceStudio.stopRecording()
        if (recordedFile != null) {
            viewModelScope.launch {
                storageManager.saveCustomVoice(
                    role = role,
                    path = recordedFile.absolutePath,
                    label = "Mic Recording (${role.displayLabel})",
                )
            }
        }
    }

    fun importVoiceAudio(uri: Uri, role: SpeakerRole) {
        viewModelScope.launch {
            voiceStudio.importAudioFile(uri, role)
                .onSuccess { (path, label) ->
                    storageManager.saveCustomVoice(role, path, label)
                    _uiState.update { it.copy(bannerMessage = "Assigned $label to ${role.displayLabel}") }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(bannerMessage = "Audio import failed: ${err.message}") }
                }
        }
    }

    fun clearCustomVoice(role: SpeakerRole) {
        viewModelScope.launch {
            storageManager.saveCustomVoice(role, null, null)
        }
    }

    fun setPlayCustomVoiceCue(enabled: Boolean) {
        viewModelScope.launch {
            storageManager.setPlayCustomVoiceCue(enabled)
        }
    }

    fun updateVoiceTuning(role: SpeakerRole, pitch: Float, rate: Float) {
        _uiState.update { current ->
            val map = current.voiceProfiles.toMutableMap()
            val prev = map[role] ?: VoiceAssignment(role)
            map[role] = prev.copy(pitch = pitch, speechRate = rate)
            current.copy(voiceProfiles = map)
        }
    }

    fun previewRoleVoice(role: SpeakerRole) {
        val assignment = _uiState.value.voiceProfiles[role]
        val customPath = assignment?.customAudioPath
        if (!customPath.isNullOrBlank()) {
            voiceStudio.previewCustomAudio(role, customPath)
        } else {
            voiceStudio.previewTtsRole(role, assignment)
        }
    }

    fun previewTtsOnly(role: SpeakerRole) {
        voiceStudio.previewTtsRole(role, _uiState.value.voiceProfiles[role])
    }

    fun clearContinuitySummaries() {
        viewModelScope.launch {
            storageManager.clearSummaries()
            _uiState.update {
                it.copy(
                    episodesByPart = emptyMap(),
                    currentPartNumber = 1,
                    bannerMessage = "Cleared Part 1–3 continuity memory.",
                )
            }
        }
    }

    fun isPipelineBusy(): Boolean {
        val stage = pipelineStatus.value.stage
        return stage != PipelineStage.IDLE &&
            stage != PipelineStage.COMPLETE &&
            stage != PipelineStage.ERROR
    }

    override fun onCleared() {
        super.onCleared()
        voiceStudio.release()
    }
}
