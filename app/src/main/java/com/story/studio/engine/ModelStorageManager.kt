package com.story.studio.engine

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.story.studio.model.ModelFileInfo
import com.story.studio.model.SpeakerRole
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

private val Context.studioDataStore: DataStore<Preferences> by preferencesDataStore(name = "bengali_story_studio_prefs")

data class PersistedStudioConfig(
    val llmModelName: String = "",
    val llmModelPath: String = "",
    val sdModelName: String = "",
    val sdModelPath: String = "",
    val male1AudioPath: String? = null,
    val male1AudioLabel: String? = null,
    val female1AudioPath: String? = null,
    val female1AudioLabel: String? = null,
    val playCustomVoiceCue: Boolean = true,
    val part1Summary: String = "",
    val part2Summary: String = "",
    val part3Summary: String = "",
)

class ModelStorageManager(private val context: Context) {

    private object Keys {
        val LLM_NAME = stringPreferencesKey("llm_name")
        val LLM_PATH = stringPreferencesKey("llm_path")
        val SD_NAME = stringPreferencesKey("sd_name")
        val SD_PATH = stringPreferencesKey("sd_path")
        val MALE1_PATH = stringPreferencesKey("male1_audio_path")
        val MALE1_LABEL = stringPreferencesKey("male1_audio_label")
        val FEMALE1_PATH = stringPreferencesKey("female1_audio_path")
        val FEMALE1_LABEL = stringPreferencesKey("female1_audio_label")
        val PLAY_VOICE_CUE = booleanPreferencesKey("play_voice_cue")
        val PART_1_SUMMARY = stringPreferencesKey("part_1_summary")
        val PART_2_SUMMARY = stringPreferencesKey("part_2_summary")
        val PART_3_SUMMARY = stringPreferencesKey("part_3_summary")
    }

    val configFlow: Flow<PersistedStudioConfig> = context.studioDataStore.data.map { prefs ->
        PersistedStudioConfig(
            llmModelName = prefs[Keys.LLM_NAME].orEmpty(),
            llmModelPath = prefs[Keys.LLM_PATH].orEmpty(),
            sdModelName = prefs[Keys.SD_NAME].orEmpty(),
            sdModelPath = prefs[Keys.SD_PATH].orEmpty(),
            male1AudioPath = prefs[Keys.MALE1_PATH],
            male1AudioLabel = prefs[Keys.MALE1_LABEL],
            female1AudioPath = prefs[Keys.FEMALE1_PATH],
            female1AudioLabel = prefs[Keys.FEMALE1_LABEL],
            playCustomVoiceCue = prefs[Keys.PLAY_VOICE_CUE] ?: true,
            part1Summary = prefs[Keys.PART_1_SUMMARY].orEmpty(),
            part2Summary = prefs[Keys.PART_2_SUMMARY].orEmpty(),
            part3Summary = prefs[Keys.PART_3_SUMMARY].orEmpty(),
        )
    }

    suspend fun importModelFromUri(uri: Uri, subFolder: String): Result<ModelFileInfo> =
        withContext(Dispatchers.IO) {
            runCatching {
                val (displayName, reportedSize) = queryUriMetadata(uri)
                val safeName = displayName.replace(Regex("[^A-Za-z0-9._-]"), "_")
                val modelsDir = File(context.filesDir, subFolder).apply { mkdirs() }
                val targetFile = File(modelsDir, safeName)

                // Avoid re-copying multi-gigabyte GGUF models if an identical size file already exists
                if (!targetFile.exists() || (reportedSize > 0L && targetFile.length() != reportedSize)) {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        FileOutputStream(targetFile).use { output ->
                            val buffer = ByteArray(1024 * 1024)
                            while (true) {
                                val read = input.read(buffer)
                                if (read <= 0) break
                                output.write(buffer, 0, read)
                            }
                            output.flush()
                        }
                    } ?: error("Unable to open selected model stream.")
                }

                ModelFileInfo(
                    displayName = displayName,
                    localPath = targetFile.absolutePath,
                    sizeBytes = targetFile.length(),
                )
            }
        }

    suspend fun saveLlmModel(info: ModelFileInfo) {
        context.studioDataStore.edit { prefs ->
            prefs[Keys.LLM_NAME] = info.displayName
            prefs[Keys.LLM_PATH] = info.localPath
        }
    }

    suspend fun saveSdModel(info: ModelFileInfo?) {
        context.studioDataStore.edit { prefs ->
            if (info == null) {
                prefs.remove(Keys.SD_NAME)
                prefs.remove(Keys.SD_PATH)
            } else {
                prefs[Keys.SD_NAME] = info.displayName
                prefs[Keys.SD_PATH] = info.localPath
            }
        }
    }

    suspend fun saveCustomVoice(role: SpeakerRole, path: String?, label: String?) {
        context.studioDataStore.edit { prefs ->
            when (role) {
                SpeakerRole.MALE_1 -> {
                    if (path == null) {
                        prefs.remove(Keys.MALE1_PATH)
                        prefs.remove(Keys.MALE1_LABEL)
                    } else {
                        prefs[Keys.MALE1_PATH] = path
                        prefs[Keys.MALE1_LABEL] = label ?: "Custom Male 1"
                    }
                }
                SpeakerRole.FEMALE_1 -> {
                    if (path == null) {
                        prefs.remove(Keys.FEMALE1_PATH)
                        prefs.remove(Keys.FEMALE1_LABEL)
                    } else {
                        prefs[Keys.FEMALE1_PATH] = path
                        prefs[Keys.FEMALE1_LABEL] = label ?: "Custom Female 1"
                    }
                }
                else -> Unit
            }
        }
    }

    suspend fun setPlayCustomVoiceCue(enabled: Boolean) {
        context.studioDataStore.edit { prefs ->
            prefs[Keys.PLAY_VOICE_CUE] = enabled
        }
    }

    suspend fun savePartSummary(partNumber: Int, summary: String) {
        context.studioDataStore.edit { prefs ->
            when (partNumber) {
                1 -> prefs[Keys.PART_1_SUMMARY] = summary
                2 -> prefs[Keys.PART_2_SUMMARY] = summary
                3 -> prefs[Keys.PART_3_SUMMARY] = summary
            }
        }
    }

    suspend fun clearSummaries() {
        context.studioDataStore.edit { prefs ->
            prefs.remove(Keys.PART_1_SUMMARY)
            prefs.remove(Keys.PART_2_SUMMARY)
            prefs.remove(Keys.PART_3_SUMMARY)
        }
    }

    private fun queryUriMetadata(uri: Uri): Pair<String, Long> {
        var name = "model_${System.currentTimeMillis()}.gguf"
        var size = -1L
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (nameIndex >= 0) {
                    name = cursor.getString(nameIndex) ?: name
                }
                if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) {
                    size = cursor.getLong(sizeIndex)
                }
            }
        }
        return name to size
    }
}
