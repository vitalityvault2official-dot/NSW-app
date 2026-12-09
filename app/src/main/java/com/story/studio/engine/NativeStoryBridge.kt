package com.story.studio.engine

import androidx.annotation.Keep
import com.story.studio.model.EngineCapabilities
import org.json.JSONObject

@Keep
fun interface LlmTokenCallback {
    fun onToken(token: String)
}

object NativeStoryBridge {

    private var nativeLoaded: Boolean = false
    private var nativeLoadError: String? = null

    init {
        try {
            System.loadLibrary("story_native_engine")
            nativeLoaded = true
        } catch (t: UnsatisfiedLinkError) {
            nativeLoaded = false
            nativeLoadError = t.message ?: "UnsatisfiedLinkError loading libstory_native_engine.so"
        }
    }

    fun getCapabilities(): EngineCapabilities {
        if (!nativeLoaded) {
            return EngineCapabilities(
                hasLlamaCpp = false,
                hasStableDiffusionCpp = false,
                arch = System.getProperty("os.arch") ?: "unknown",
                nativeLibLoaded = false,
                loadError = nativeLoadError,
            )
        }
        return try {
            val raw = nativeGetEngineCapabilities()
            val json = JSONObject(raw)
            EngineCapabilities(
                hasLlamaCpp = json.optBoolean("hasLlamaCpp", false),
                hasStableDiffusionCpp = json.optBoolean("hasStableDiffusionCpp", false),
                arch = json.optString("arch", "arm64-v8a"),
                nativeLibLoaded = true,
                loadError = null,
            )
        } catch (t: Throwable) {
            EngineCapabilities(
                nativeLibLoaded = nativeLoaded,
                loadError = t.message,
            )
        }
    }

    fun isLoaded(): Boolean = nativeLoaded

    external fun nativeGetEngineCapabilities(): String

    external fun nativeLoadLlm(modelPath: String, contextSize: Int, threads: Int): String

    external fun nativeGenerateStory(
        prompt: String,
        previousSummary: String,
        partNumber: Int,
        maxTokens: Int,
        progressCallback: LlmTokenCallback?,
    ): String

    external fun nativeUnloadLlm()

    external fun nativeLoadSdModel(modelPath: String, threads: Int): String

    external fun nativeGenerateSceneImage(
        imagePrompt: String,
        outputPngPath: String,
        width: Int,
        height: Int,
        steps: Int,
        seed: Long,
    ): String

    external fun nativeUnloadSdModel()

    external fun nativeCancelGeneration()
}
