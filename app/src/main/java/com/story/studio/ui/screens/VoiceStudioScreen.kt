package com.story.studio.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.story.studio.model.SpeakerRole
import com.story.studio.model.VoiceAssignment
import com.story.studio.ui.theme.JadeTeal
import com.story.studio.ui.theme.SaffronGold
import com.story.studio.ui.theme.StudioBorder
import com.story.studio.ui.theme.StudioObsidian
import com.story.studio.ui.theme.StudioSurface
import com.story.studio.ui.theme.StudioSurfaceElevated
import com.story.studio.ui.theme.TextMuted
import com.story.studio.ui.theme.TextPrimary
import com.story.studio.ui.theme.TextSecondary
import com.story.studio.ui.theme.WarmRose
import com.story.studio.voice.VoiceStudioUiState

@Composable
fun VoiceStudioScreen(
    voiceState: VoiceStudioUiState,
    voiceProfiles: Map<SpeakerRole, VoiceAssignment>,
    playCustomCueEnabled: Boolean,
    onStartRecord: (SpeakerRole) -> Unit,
    onStopRecord: (SpeakerRole) -> Unit,
    onImportAudioUri: (android.net.Uri, SpeakerRole) -> Unit,
    onClearCustomVoice: (SpeakerRole) -> Unit,
    onTogglePlayCustomCue: (Boolean) -> Unit,
    onUpdateTuning: (SpeakerRole, Float, Float) -> Unit,
    onPreviewRole: (SpeakerRole) -> Unit,
    onPreviewTtsOnly: (SpeakerRole) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var pendingRecordRole by remember { mutableStateOf<SpeakerRole?>(null) }
    var pendingUploadRole by remember { mutableStateOf<SpeakerRole>(SpeakerRole.MALE_1) }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        val role = pendingRecordRole
        pendingRecordRole = null
        if (granted && role != null) {
            onStartRecord(role)
        }
    }

    val audioFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            onImportAudioUri(uri, pendingUploadRole)
        }
    }

    val startMicWithPermission = { role: SpeakerRole ->
        val hasMic = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
        if (hasMic) {
            onStartRecord(role)
        } else {
            pendingRecordRole = role
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Text(
                    text = "Bengali Voice Studio",
                    style = MaterialTheme.typography.headlineSmall,
                    color = TextPrimary,
                )
            }

            // TTS Engine Status & Custom Cue Toggle
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = StudioSurfaceElevated),
                    border = BorderStroke(1.dp, StudioBorder),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.RecordVoiceOver,
                                contentDescription = null,
                                tint = if (voiceState.ttsReady) JadeTeal else SaffronGold,
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = voiceState.statusMessage,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary,
                                )
                                Text(
                                    text = "Distinct male/female Bengali pitch & voice profiles mapped to story tags.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary,
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Play Custom Audio Cue in Story",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = TextPrimary,
                                )
                                Text(
                                    text = "Plays assigned mic/WAV/MP3 clip before MALE_1 & FEMALE_1 dialogue",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextMuted,
                                )
                            }
                            Switch(
                                checked = playCustomCueEnabled,
                                onCheckedChange = onTogglePlayCustomCue,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = StudioObsidian,
                                    checkedTrackColor = SaffronGold,
                                ),
                            )
                        }
                    }
                }
            }

            // Custom Voice Studio Cards for MALE_1 and FEMALE_1
            items(
                items = listOf(SpeakerRole.MALE_1, SpeakerRole.FEMALE_1),
                key = { "custom_${it.name}" },
            ) { role ->
                val assignment = voiceProfiles[role] ?: VoiceAssignment(role)
                val isRecordingThis = voiceState.recordingRole == role
                CustomVoiceAssignmentCard(
                    role = role,
                    assignment = assignment,
                    isRecording = isRecordingThis,
                    micAmplitude = if (isRecordingThis) voiceState.micAmplitudeNormalized else 0f,
                    onToggleRecord = {
                        if (isRecordingThis) onStopRecord(role) else startMicWithPermission(role)
                    },
                    onUploadClick = {
                        pendingUploadRole = role
                        audioFileLauncher.launch(arrayOf("audio/*"))
                    },
                    onPreviewClick = { onPreviewRole(role) },
                    onClearClick = { onClearCustomVoice(role) },
                )
            }

            item {
                Text(
                    text = "Multi-Speaker TTS Profiles",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                )
            }

            // Pitch & Rate sliders for all 5 speaker tags
            items(
                items = SpeakerRole.entries,
                key = { "tts_${it.name}" },
            ) { role ->
                val assignment = voiceProfiles[role] ?: VoiceAssignment(role)
                SpeakerTtsProfileCard(
                    role = role,
                    assignment = assignment,
                    onUpdateTuning = { pitch, rate -> onUpdateTuning(role, pitch, rate) },
                    onTestTts = { onPreviewTtsOnly(role) },
                )
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun CustomVoiceAssignmentCard(
    role: SpeakerRole,
    assignment: VoiceAssignment,
    isRecording: Boolean,
    micAmplitude: Float,
    onToggleRecord: () -> Unit,
    onUploadClick: () -> Unit,
    onPreviewClick: () -> Unit,
    onClearClick: () -> Unit,
) {
    val accent = speakerColor(role)
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = StudioSurface),
        border = BorderStroke(1.dp, if (isRecording) WarmRose else StudioBorder),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = "${role.bengaliLabel} • ${role.tag}",
                        style = MaterialTheme.typography.titleMedium,
                        color = accent,
                    )
                    Text(
                        text = assignment.customAudioLabel ?: "Using built-in Bengali TTS voice",
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (assignment.customAudioPath != null) JadeTeal else TextSecondary,
                    )
                }

                if (assignment.customAudioPath != null) {
                    Row {
                        IconButton(
                            onClick = onPreviewClick,
                            modifier = Modifier.size(48.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PlayArrow,
                                contentDescription = "Play custom voice",
                                tint = JadeTeal,
                            )
                        }
                        IconButton(
                            onClick = onClearClick,
                            modifier = Modifier.size(48.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DeleteOutline,
                                contentDescription = "Clear custom voice",
                                tint = WarmRose,
                            )
                        }
                    }
                }
            }

            if (isRecording) {
                MicLevelBar(amplitude = micAmplitude)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = onToggleRecord,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("record_${role.name.lowercase()}_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isRecording) WarmRose else MaterialTheme.colorScheme.primaryContainer,
                        contentColor = if (isRecording) StudioObsidian else SaffronGold,
                    ),
                ) {
                    Icon(
                        imageVector = if (isRecording) Icons.Filled.Stop else Icons.Filled.Mic,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isRecording) "Stop Rec" else "Record Mic",
                        fontWeight = FontWeight.SemiBold,
                    )
                }

                OutlinedButton(
                    onClick = onUploadClick,
                    enabled = !isRecording,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("upload_${role.name.lowercase()}_button"),
                    border = BorderStroke(1.dp, StudioBorder),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = TextPrimary),
                ) {
                    Icon(
                        imageVector = Icons.Filled.AudioFile,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Upload .wav/.mp3")
                }
            }
        }
    }
}

@Composable
private fun MicLevelBar(amplitude: Float) {
    val barCount = 18
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(28.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(StudioSurfaceElevated)
            .padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for (i in 0 until barCount) {
            val weightFactor = 1f - (kotlin.math.abs(i - barCount / 2f) / (barCount / 2f)) * 0.55f
            val h by animateFloatAsState(
                targetValue = (0.18f + amplitude * weightFactor * 0.82f).coerceIn(0.15f, 1f),
                label = "mic_bar_$i",
            )
            Box(
                modifier = Modifier
                    .width(5.dp)
                    .height((20 * h).dp)
                    .clip(CircleShape)
                    .background(WarmRose),
            )
        }
    }
}

@Composable
private fun SpeakerTtsProfileCard(
    role: SpeakerRole,
    assignment: VoiceAssignment,
    onUpdateTuning: (Float, Float) -> Unit,
    onTestTts: () -> Unit,
) {
    val accent = speakerColor(role)
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = StudioSurface),
        border = BorderStroke(1.dp, StudioBorder),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = "${role.bengaliLabel} (${role.displayLabel})",
                        style = MaterialTheme.typography.titleMedium,
                        color = accent,
                    )
                    Text(
                        text = "${role.tag} • Pitch ${"%.2f".format(assignment.pitch)} • Rate ${"%.2f".format(assignment.speechRate)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted,
                    )
                }
                FilledTonalButton(
                    onClick = onTestTts,
                    modifier = Modifier.height(40.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = StudioSurfaceElevated,
                        contentColor = accent,
                    ),
                ) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = "Test voice",
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Test")
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "Pitch",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                    modifier = Modifier.width(42.dp),
                )
                Slider(
                    value = assignment.pitch,
                    onValueChange = { onUpdateTuning(it, assignment.speechRate) },
                    valueRange = 0.6f..1.5f,
                    modifier = Modifier.weight(1f),
                    colors = SliderDefaults.colors(
                        thumbColor = accent,
                        activeTrackColor = accent,
                    ),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "Speed",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                    modifier = Modifier.width(42.dp),
                )
                Slider(
                    value = assignment.speechRate,
                    onValueChange = { onUpdateTuning(assignment.pitch, it) },
                    valueRange = 0.7f..1.35f,
                    modifier = Modifier.weight(1f),
                    colors = SliderDefaults.colors(
                        thumbColor = accent,
                        activeTrackColor = accent,
                    ),
                )
            }
        }
    }
}
