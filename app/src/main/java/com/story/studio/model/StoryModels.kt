package com.story.studio.model

enum class SpeakerRole(
    val tag: String,
    val displayLabel: String,
    val bengaliLabel: String,
    val defaultPitch: Float,
    val defaultRate: Float,
) {
    NARRATOR("[NARRATOR]", "Narrator", "কথক", 1.0f, 0.94f),
    MALE_1("[MALE_1]", "Male 1", "পুরুষ কণ্ঠ ১", 0.82f, 1.0f),
    FEMALE_1("[FEMALE_1]", "Female 1", "নারী কণ্ঠ ১", 1.22f, 1.02f),
    MALE_2("[MALE_2]", "Male 2", "পুরুষ কণ্ঠ ২", 0.74f, 0.96f),
    FEMALE_2("[FEMALE_2]", "Female 2", "নারী কণ্ঠ ২", 1.32f, 1.04f),
}

data class StoryScene(
    val index: Int,
    val prompt: String,
    val imagePath: String? = null,
)

data class StorySegment(
    val id: String,
    val role: SpeakerRole,
    val text: String,
    val sceneIndex: Int,
)

data class StoryEpisode(
    val partNumber: Int,
    val title: String,
    val rawText: String,
    val segments: List<StorySegment>,
    val scenes: List<StoryScene>,
    val summary: String,
)

enum class PipelineStage(val label: String, val bengaliLabel: String) {
    IDLE("Ready", "প্রস্তুত"),
    LOADING_LLM("Loading 3B GGUF LLM into RAM", "জিইউএফ মডেল লোড হচ্ছে…"),
    GENERATING_STORY("Writing Bengali Story Episode", "বাংলা গল্প তৈরি হচ্ছে…"),
    UNLOADING_LLM("Unloading LLM & Freeing RAM", "র‍্যাম খালি করা হচ্ছে…"),
    LOADING_SD("Loading 2D Anime Diffusion Model", "২ডি চিত্র মডেল লোড হচ্ছে…"),
    GENERATING_IMAGES("Rendering 512×512 Scene Art", "দৃশ্যপট আঁকা হচ্ছে…"),
    UNLOADING_SD("Unloading Diffusion Model", "চিত্র মডেল মুক্ত করা হচ্ছে…"),
    COMPLETE("Episode Ready", "পর্ব সম্পূর্ণ"),
    ERROR("Pipeline Error", "ত্রুটি হয়েছে"),
}

data class PipelineStatus(
    val stage: PipelineStage = PipelineStage.IDLE,
    val detail: String = "",
    val streamingText: String = "",
    val currentSceneProgress: Int = 0,
    val totalScenes: Int = 0,
    val activeRamHolder: String = "None",
)

data class EngineCapabilities(
    val hasLlamaCpp: Boolean = false,
    val hasStableDiffusionCpp: Boolean = false,
    val arch: String = "arm64-v8a",
    val nativeLibLoaded: Boolean = false,
    val loadError: String? = null,
)

data class ModelFileInfo(
    val displayName: String,
    val localPath: String,
    val sizeBytes: Long,
)

data class VoiceAssignment(
    val role: SpeakerRole,
    val customAudioPath: String? = null,
    val customAudioLabel: String? = null,
    val playCueBeforeSpeech: Boolean = true,
    val pitch: Float = role.defaultPitch,
    val speechRate: Float = role.defaultRate,
)
