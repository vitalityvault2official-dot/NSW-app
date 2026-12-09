package com.story.studio.voice

import android.content.Context
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import com.story.studio.model.SpeakerRole
import com.story.studio.model.StorySegment
import com.story.studio.model.VoiceAssignment
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import kotlin.coroutines.resume

data class VoiceStudioUiState(
    val ttsReady: Boolean = false,
    val bengaliVoicesAvailable: Int = 0,
    val isPlayingStory: Boolean = false,
    val activeSegmentId: String? = null,
    val activeRole: SpeakerRole? = null,
    val recordingRole: SpeakerRole? = null,
    val micAmplitudeNormalized: Float = 0f,
    val previewingRole: SpeakerRole? = null,
    val statusMessage: String = "Initializing Bengali TTS…",
)

class VoiceStudioManager(private val context: Context) {

    private val _state = MutableStateFlow(VoiceStudioUiState())
    val state: StateFlow<VoiceStudioUiState> = _state.asStateFlow()

    private var tts: TextToSpeech? = null
    private var mediaRecorder: MediaRecorder? = null
    private var mediaPlayer: MediaPlayer? = null
    private var amplitudeJob: Job? = null
    private var currentRecordingFile: File? = null

    private var maleVoices: List<Voice> = emptyList()
    private var femaleVoices: List<Voice> = emptyList()
    private var defaultBengaliVoice: Voice? = null

    fun initialize() {
        if (tts != null) return
        tts = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val engine = tts ?: return@TextToSpeech
                val bdLocale = Locale("bn", "BD")
                val inLocale = Locale("bn", "IN")
                val resBd = engine.setLanguage(bdLocale)
                if (resBd == TextToSpeech.LANG_MISSING_DATA || resBd == TextToSpeech.LANG_NOT_SUPPORTED) {
                    engine.setLanguage(inLocale)
                }

                val bengaliVoices = runCatching {
                    engine.voices.orEmpty().filter { it.locale.language.equals("bn", ignoreCase = true) }
                }.getOrDefault(emptyList())

                defaultBengaliVoice = bengaliVoices.firstOrNull()
                maleVoices = bengaliVoices.filter {
                    val lower = it.name.lowercase()
                    lower.contains("male") || lower.contains("-m-") || lower.contains("bn-bd-x-bdu") || lower.contains("bn-in-x-bnd")
                }
                femaleVoices = bengaliVoices.filter {
                    val lower = it.name.lowercase()
                    lower.contains("female") || lower.contains("-f-") || lower.contains("bn-bd-x-bdb") || lower.contains("bn-in-x-bnf")
                }

                _state.update {
                    it.copy(
                        ttsReady = true,
                        bengaliVoicesAvailable = bengaliVoices.size,
                        statusMessage = if (bengaliVoices.isNotEmpty()) {
                            "Bengali TTS ready (${bengaliVoices.size} voices detected)"
                        } else {
                            "TTS ready (using pitch/rate profiles for Bengali)"
                        },
                    )
                }
            } else {
                _state.update {
                    it.copy(
                        ttsReady = false,
                        statusMessage = "TextToSpeech engine unavailable on this device",
                    )
                }
            }
        }
    }

    suspend fun playEpisodeSequentially(
        segments: List<StorySegment>,
        voiceAssignments: Map<SpeakerRole, VoiceAssignment>,
        onSegmentChanged: (StorySegment) -> Unit,
        onComplete: () -> Unit,
    ) {
        if (segments.isEmpty()) return
        stopPlayback()

        _state.update { it.copy(isPlayingStory = true) }
        try {
            for (segment in segments) {
                if (!kotlinx.coroutines.currentCoroutineContext().isActive) break
                _state.update {
                    it.copy(
                        activeSegmentId = segment.id,
                        activeRole = segment.role,
                    )
                }
                onSegmentChanged(segment)

                val assignment = voiceAssignments[segment.role]
                if (assignment != null &&
                    assignment.playCueBeforeSpeech &&
                    !assignment.customAudioPath.isNullOrBlank() &&
                    File(assignment.customAudioPath).exists()
                ) {
                    playAudioFileSuspend(assignment.customAudioPath)
                }

                speakSegmentSuspend(segment, assignment)
            }
        } catch (_: CancellationException) {
            // Normal cancellation
        } finally {
            tts?.stop()
            stopMediaPlayer()
            _state.update {
                it.copy(
                    isPlayingStory = false,
                    activeSegmentId = null,
                    activeRole = null,
                )
            }
            onComplete()
        }
    }

    private suspend fun speakSegmentSuspend(
        segment: StorySegment,
        assignment: VoiceAssignment?,
    ) = suspendCancellableCoroutine<Unit> { cont ->
        val engine = tts
        if (engine == null || !_state.value.ttsReady) {
            if (cont.isActive) cont.resume(Unit)
            return@suspendCancellableCoroutine
        }

        val utteranceId = "utt_${segment.id}_${System.nanoTime()}"
        applyVoiceProfile(engine, segment.role, assignment)

        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String?) = Unit

            override fun onDone(id: String?) {
                if (id == utteranceId && cont.isActive) {
                    cont.resume(Unit)
                }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(id: String?) {
                if (id == utteranceId && cont.isActive) {
                    cont.resume(Unit)
                }
            }

            override fun onError(id: String?, errorCode: Int) {
                if (id == utteranceId && cont.isActive) {
                    cont.resume(Unit)
                }
            }
        })

        cont.invokeOnCancellation {
            engine.stop()
        }

        val params = Bundle().apply {
            putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, utteranceId)
        }
        val queued = engine.speak(segment.text, TextToSpeech.QUEUE_FLUSH, params, utteranceId)
        if (queued == TextToSpeech.ERROR && cont.isActive) {
            cont.resume(Unit)
        }
    }

    private fun applyVoiceProfile(
        engine: TextToSpeech,
        role: SpeakerRole,
        assignment: VoiceAssignment?,
    ) {
        val pitch = assignment?.pitch ?: role.defaultPitch
        val rate = assignment?.speechRate ?: role.defaultRate
        engine.setPitch(pitch)
        engine.setSpeechRate(rate)

        val selectedVoice = when (role) {
            SpeakerRole.NARRATOR -> defaultBengaliVoice
            SpeakerRole.MALE_1 -> maleVoices.getOrNull(0) ?: defaultBengaliVoice
            SpeakerRole.MALE_2 -> maleVoices.getOrNull(1) ?: maleVoices.getOrNull(0) ?: defaultBengaliVoice
            SpeakerRole.FEMALE_1 -> femaleVoices.getOrNull(0) ?: defaultBengaliVoice
            SpeakerRole.FEMALE_2 -> femaleVoices.getOrNull(1) ?: femaleVoices.getOrNull(0) ?: defaultBengaliVoice
        }
        if (selectedVoice != null) {
            runCatching { engine.voice = selectedVoice }
        }
    }

    fun startRecording(role: SpeakerRole, scope: kotlinx.coroutines.CoroutineScope): Result<Unit> {
        return runCatching {
            stopRecordingInternal()
            stopPlayback()

            val voicesDir = File(context.filesDir, "voices").apply { mkdirs() }
            val outFile = File(voicesDir, "${role.name.lowercase()}_recorded_${System.currentTimeMillis()}.m4a")
            currentRecordingFile = outFile

            val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            recorder.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioSamplingRate(44100)
                setAudioEncodingBitRate(128000)
                setOutputFile(outFile.absolutePath)
                prepare()
                start()
            }
            mediaRecorder = recorder

            _state.update {
                it.copy(
                    recordingRole = role,
                    micAmplitudeNormalized = 0f,
                    statusMessage = "Recording custom voice for ${role.displayLabel}…",
                )
            }

            amplitudeJob = scope.launch(Dispatchers.Default) {
                while (isActive && mediaRecorder != null) {
                    val amp = runCatching { mediaRecorder?.maxAmplitude ?: 0 }.getOrDefault(0)
                    val normalized = (amp / 16000f).coerceIn(0f, 1f)
                    _state.update { it.copy(micAmplitudeNormalized = normalized) }
                    delay(60L)
                }
            }
        }.onFailure { err ->
            _state.update {
                it.copy(
                    recordingRole = null,
                    statusMessage = "Microphone error: ${err.message}",
                )
            }
        }
    }

    fun stopRecording(): File? {
        val file = stopRecordingInternal()
        _state.update {
            it.copy(
                recordingRole = null,
                micAmplitudeNormalized = 0f,
                statusMessage = if (file != null) "Saved custom voice clip" else it.statusMessage,
            )
        }
        return file
    }

    private fun stopRecordingInternal(): File? {
        amplitudeJob?.cancel()
        amplitudeJob = null
        val recorder = mediaRecorder ?: return null
        mediaRecorder = null
        return try {
            recorder.stop()
            recorder.release()
            currentRecordingFile?.takeIf { it.exists() && it.length() > 0L }
        } catch (_: Throwable) {
            runCatching { recorder.release() }
            null
        }
    }

    suspend fun importAudioFile(uri: Uri, role: SpeakerRole): Result<Pair<String, String>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val displayName = resolveDisplayName(uri)
                val ext = displayName.substringAfterLast('.', "wav").lowercase()
                val voicesDir = File(context.filesDir, "voices").apply { mkdirs() }
                val dest = File(voicesDir, "${role.name.lowercase()}_imported_${System.currentTimeMillis()}.$ext")

                context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(dest).use { output ->
                        input.copyTo(output)
                    }
                } ?: error("Cannot read selected audio file.")

                dest.absolutePath to displayName
            }
        }

    fun previewCustomAudio(role: SpeakerRole, path: String) {
        stopPlayback()
        runCatching {
            val player = MediaPlayer().apply {
                setDataSource(path)
                prepare()
                setOnCompletionListener {
                    stopMediaPlayer()
                    _state.update { it.copy(previewingRole = null) }
                }
                start()
            }
            mediaPlayer = player
            _state.update { it.copy(previewingRole = role) }
        }.onFailure { err ->
            _state.update { it.copy(statusMessage = "Audio preview failed: ${err.message}") }
        }
    }

    fun previewTtsRole(role: SpeakerRole, assignment: VoiceAssignment?) {
        val engine = tts ?: return
        if (!_state.value.ttsReady) return
        stopPlayback()
        applyVoiceProfile(engine, role, assignment)
        val sampleText = when (role) {
            SpeakerRole.NARRATOR -> "গভীর রাতের নদীর ধারে নীরবতা নেমে এসেছে।"
            SpeakerRole.MALE_1 -> "শুনছো? ওই দূরের আলোটা যেন আমাদের দিকেই এগিয়ে আসছে!"
            SpeakerRole.FEMALE_1 -> "ভয় পেয়ো না, আমরা একসাথেই এই রহস্যের সমাধান করব।"
            SpeakerRole.MALE_2 -> "সাবধানে পা ফেলো, সামনের পথটা বেশ পিচ্ছিল।"
            SpeakerRole.FEMALE_2 -> "অপেক্ষা করো, আমি লণ্ঠনটা নিয়ে আসছি।"
        }
        val uttId = "preview_${role.name}_${System.currentTimeMillis()}"
        engine.speak(sampleText, TextToSpeech.QUEUE_FLUSH, null, uttId)
    }

    private suspend fun playAudioFileSuspend(path: String) =
        suspendCancellableCoroutine<Unit> { cont ->
            runCatching {
                stopMediaPlayer()
                val player = MediaPlayer().apply {
                    setDataSource(path)
                    prepare()
                    setOnCompletionListener {
                        stopMediaPlayer()
                        if (cont.isActive) cont.resume(Unit)
                    }
                    setOnErrorListener { _, _, _ ->
                        stopMediaPlayer()
                        if (cont.isActive) cont.resume(Unit)
                        true
                    }
                    start()
                }
                mediaPlayer = player
                cont.invokeOnCancellation { stopMediaPlayer() }
            }.onFailure {
                if (cont.isActive) cont.resume(Unit)
            }
        }

    fun stopPlayback() {
        tts?.stop()
        stopMediaPlayer()
        _state.update {
            it.copy(
                isPlayingStory = false,
                activeSegmentId = null,
                activeRole = null,
                previewingRole = null,
            )
        }
    }

    private fun stopMediaPlayer() {
        val player = mediaPlayer ?: return
        mediaPlayer = null
        runCatching {
            if (player.isPlaying) player.stop()
            player.release()
        }
    }

    private fun resolveDisplayName(uri: Uri): String {
        var name = "voice_sample.wav"
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) name = cursor.getString(idx) ?: name
            }
        }
        return name
    }

    fun release() {
        stopPlayback()
        stopRecordingInternal()
        tts?.shutdown()
        tts = null
    }
}
