package com.story.studio.engine

import android.content.Context
import com.story.studio.model.PipelineStage
import com.story.studio.model.PipelineStatus
import com.story.studio.model.StoryEpisode
import com.story.studio.model.StoryScene
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import java.io.File

class SequentialEngine(
    private val context: Context,
    private val storageManager: ModelStorageManager,
) {
    private val _status = MutableStateFlow(PipelineStatus())
    val status: StateFlow<PipelineStatus> = _status.asStateFlow()

    private val optimalThreads: Int
        get() = Runtime.getRuntime().availableProcessors().coerceIn(2, 6)

    suspend fun runEpisodePipeline(
        prompt: String,
        partNumber: Int,
        previousSummary: String,
        llmModelPath: String,
        sdModelPath: String?,
        sdSteps: Int = 12,
    ): Result<StoryEpisode> = withContext(Dispatchers.IO) {
        runCatching {
            require(NativeStoryBridge.isLoaded()) {
                "Native C++ library (libstory_native_engine.so) is not loaded on this ABI."
            }
            require(llmModelPath.isNotBlank() && File(llmModelPath).exists()) {
                "Please select a valid .gguf LLM model (e.g. bengali-storyteller-3b-Q4_K_M.gguf)."
            }

            // =========================================================================
            // STEP 1: Load 3B GGUF LLM -> Generate Episode -> Save Summary -> Unload RAM
            // =========================================================================
            _status.value = PipelineStatus(
                stage = PipelineStage.LOADING_LLM,
                detail = "Allocating ${File(llmModelPath).name} on ARM64 NEON ($optimalThreads threads)…",
                activeRamHolder = "3B GGUF LLM",
            )

            val rawGeneratedStory: String
            try {
                val loadResult = NativeStoryBridge.nativeLoadLlm(
                    modelPath = llmModelPath,
                    contextSize = 2048,
                    threads = optimalThreads,
                )
                if (loadResult.startsWith("ERROR:")) {
                    error(loadResult.removePrefix("ERROR:"))
                }

                _status.update {
                    it.copy(
                        stage = PipelineStage.GENERATING_STORY,
                        detail = "Generating Part $partNumber Bengali narrative & scene tags…",
                        streamingText = "",
                    )
                }

                val streamBuffer = StringBuilder()
                val callback = LlmTokenCallback { token ->
                    streamBuffer.append(token)
                    _status.update { current ->
                        current.copy(streamingText = streamBuffer.toString())
                    }
                }

                val generated = NativeStoryBridge.nativeGenerateStory(
                    prompt = prompt,
                    previousSummary = previousSummary,
                    partNumber = partNumber,
                    maxTokens = 850,
                    progressCallback = callback,
                )
                if (generated.startsWith("ERROR:")) {
                    error(generated.removePrefix("ERROR:"))
                }
                rawGeneratedStory = generated
            } finally {
                _status.update {
                    it.copy(
                        stage = PipelineStage.UNLOADING_LLM,
                        detail = "Releasing 3B GGUF weights and KV cache from RAM…",
                    )
                }
                NativeStoryBridge.nativeUnloadLlm()
            }

            val parsedEpisode = StoryTagParser.parseEpisode(
                rawText = rawGeneratedStory,
                partNumber = partNumber,
                fallbackTitle = prompt.take(36).ifBlank { "অফলাইন গল্প" },
            )

            // Persist continuity summary for Part 1 -> Part 2 -> Part 3
            if (parsedEpisode.summary.isNotBlank()) {
                storageManager.savePartSummary(partNumber.coerceIn(1, 3), parsedEpisode.summary)
            }

            // =========================================================================
            // STEP 2: Load SD 2D Model (if selected) -> Generate 512x512 PNGs -> Unload
            // =========================================================================
            val updatedScenes = mutableListOf<StoryScene>()
            val validSdPath = sdModelPath?.takeIf { it.isNotBlank() && File(it).exists() }

            if (validSdPath != null && parsedEpisode.scenes.isNotEmpty()) {
                val scenesDir = File(context.filesDir, "scenes").apply { mkdirs() }
                _status.update {
                    it.copy(
                        stage = PipelineStage.LOADING_SD,
                        detail = "Loading 2D illustration weights (${File(validSdPath).name})…",
                        activeRamHolder = "Stable Diffusion 2D",
                        totalScenes = parsedEpisode.scenes.size,
                    )
                }

                try {
                    val sdLoadResult = NativeStoryBridge.nativeLoadSdModel(
                        modelPath = validSdPath,
                        threads = optimalThreads,
                    )
                    if (sdLoadResult.startsWith("ERROR:")) {
                        error(sdLoadResult.removePrefix("ERROR:"))
                    }

                    parsedEpisode.scenes.forEachIndexed { idx, scene ->
                        _status.update {
                            it.copy(
                                stage = PipelineStage.GENERATING_IMAGES,
                                detail = "Synthesizing 512×512 anime scene ${idx + 1}/${parsedEpisode.scenes.size}…",
                                currentSceneProgress = idx + 1,
                            )
                        }
                        val outPng = File(
                            scenesDir,
                            "part_${partNumber}_scene_${scene.index}_${System.currentTimeMillis()}.png",
                        )
                        val imgResult = NativeStoryBridge.nativeGenerateSceneImage(
                            imagePrompt = scene.prompt,
                            outputPngPath = outPng.absolutePath,
                            width = 512,
                            height = 512,
                            steps = sdSteps,
                            seed = System.currentTimeMillis() + idx * 97L,
                        )
                        if (imgResult == "OK" && outPng.exists()) {
                            updatedScenes += scene.copy(imagePath = outPng.absolutePath)
                        } else {
                            updatedScenes += scene
                        }
                    }
                } finally {
                    _status.update {
                        it.copy(
                            stage = PipelineStage.UNLOADING_SD,
                            detail = "Freeing Stable Diffusion tensors from RAM…",
                        )
                    }
                    NativeStoryBridge.nativeUnloadSdModel()
                }
            } else {
                updatedScenes += parsedEpisode.scenes
            }

            _status.value = PipelineStatus(
                stage = PipelineStage.COMPLETE,
                detail = "Part $partNumber complete. All models unloaded from RAM.",
                activeRamHolder = "None (0 MB model RAM)",
            )

            parsedEpisode.copy(scenes = updatedScenes)
        }.onFailure { err ->
            _status.value = PipelineStatus(
                stage = PipelineStage.ERROR,
                detail = err.message ?: "Unknown native pipeline error",
                activeRamHolder = "None",
            )
        }
    }

    fun cancelGeneration() {
        NativeStoryBridge.nativeCancelGeneration()
    }

    fun resetStatus() {
        _status.value = PipelineStatus()
    }
}
