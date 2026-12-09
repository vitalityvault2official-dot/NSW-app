package com.story.studio.ui.screens

import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.story.studio.R
import com.story.studio.engine.PersistedStudioConfig
import com.story.studio.model.EngineCapabilities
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
import java.io.File

@Composable
fun ModelsScreen(
    config: PersistedStudioConfig,
    capabilities: EngineCapabilities,
    isImporting: Boolean,
    isBusy: Boolean,
    onImportLlmUri: (android.net.Uri) -> Unit,
    onImportSdUri: (android.net.Uri) -> Unit,
    onClearSdModel: () -> Unit,
    onClearSummaries: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current

    val llmPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) onImportLlmUri(uri)
    }

    val sdPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) onImportSdUri(uri)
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
                    text = "Local Offline Models & NDK",
                    style = MaterialTheme.typography.headlineSmall,
                    color = TextPrimary,
                )
            }

            if (isImporting) {
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = SaffronGold,
                                strokeWidth = 2.5.dp,
                            )
                            Text(
                                text = "Copying model file into private app storage for native C++ mmap access…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextPrimary,
                            )
                        }
                    }
                }
            }

            // Native C++ Engine Status
            item {
                EngineDiagnosticsCard(capabilities = capabilities)
            }

            // LLM GGUF Picker Card
            item {
                val llmFile = config.llmModelPath.takeIf { it.isNotBlank() }?.let(::File)
                val llmExists = llmFile?.exists() == true
                ModelPickerCard(
                    title = "1. Bengali Storyteller LLM (.gguf)",
                    subtitle = "Recommended: bengali-storyteller-3b-Q4_K_M.gguf. Loaded first, unloaded immediately after story generation.",
                    selectedName = config.llmModelName.ifBlank { null },
                    selectedSize = if (llmExists && llmFile != null) {
                        Formatter.formatFileSize(context, llmFile.length())
                    } else null,
                    buttonLabel = stringResource(R.string.select_llm_model),
                    buttonTestTag = "pick_llm_button",
                    enabled = !isImporting && !isBusy,
                    onPickClick = { llmPickerLauncher.launch(arrayOf("*/*")) },
                    onClearClick = null,
                )
            }

            // Stable Diffusion 2D Picker Card
            item {
                val sdFile = config.sdModelPath.takeIf { it.isNotBlank() }?.let(::File)
                val sdExists = sdFile?.exists() == true
                ModelPickerCard(
                    title = "2. 2D Anime Illustration Model (Optional)",
                    subtitle = "Select a local .gguf or .safetensors Stable Diffusion model. Loaded only after LLM RAM is freed.",
                    selectedName = config.sdModelName.ifBlank { null },
                    selectedSize = if (sdExists && sdFile != null) {
                        Formatter.formatFileSize(context, sdFile.length())
                    } else null,
                    buttonLabel = stringResource(R.string.select_sd_model),
                    buttonTestTag = "pick_sd_button",
                    enabled = !isImporting && !isBusy,
                    onPickClick = { sdPickerLauncher.launch(arrayOf("*/*")) },
                    onClearClick = if (config.sdModelPath.isNotBlank()) onClearSdModel else null,
                )
            }

            // Continuity Memory Card
            item {
                ContinuityMemoryCard(
                    config = config,
                    onClearSummaries = onClearSummaries,
                )
            }
        }
    }
}

@Composable
private fun EngineDiagnosticsCard(capabilities: EngineCapabilities) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = StudioSurfaceElevated),
        border = BorderStroke(1.dp, StudioBorder),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Memory,
                    contentDescription = null,
                    tint = SaffronGold,
                )
                Text(
                    text = "ARM64 Native JNI Engine",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                )
            }

            CapabilityRow(
                label = "JNI Library (libstory_native_engine.so)",
                active = capabilities.nativeLibLoaded,
            )
            CapabilityRow(
                label = "llama.cpp GGUF Backend",
                active = capabilities.hasLlamaCpp,
            )
            CapabilityRow(
                label = "stable-diffusion.cpp 2D Backend",
                active = capabilities.hasStableDiffusionCpp,
            )
            Text(
                text = "Target ABI: ${capabilities.arch}",
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted,
            )
            if (!capabilities.loadError.isNullOrBlank()) {
                Text(
                    text = capabilities.loadError,
                    style = MaterialTheme.typography.labelSmall,
                    color = WarmRose,
                )
            }
        }
    }
}

@Composable
private fun CapabilityRow(label: String, active: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
        )
        Icon(
            imageVector = if (active) Icons.Filled.CheckCircle else Icons.Filled.WarningAmber,
            contentDescription = if (active) "Available" else "Not bundled",
            tint = if (active) JadeTeal else SaffronGold,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun ModelPickerCard(
    title: String,
    subtitle: String,
    selectedName: String?,
    selectedSize: String?,
    buttonLabel: String,
    buttonTestTag: String,
    enabled: Boolean,
    onPickClick: () -> Unit,
    onClearClick: (() -> Unit)?,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = StudioSurface),
        border = BorderStroke(1.dp, StudioBorder),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
            )

            if (selectedName != null) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    color = StudioSurfaceElevated,
                    border = BorderStroke(1.dp, JadeTeal.copy(alpha = 0.45f)),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = selectedName,
                                style = MaterialTheme.typography.labelLarge,
                                color = JadeTeal,
                            )
                            if (selectedSize != null) {
                                Text(
                                    text = "Cached size: $selectedSize",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextMuted,
                                )
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = onPickClick,
                    enabled = enabled,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag(buttonTestTag),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SaffronGold,
                        contentColor = StudioObsidian,
                    ),
                ) {
                    Icon(
                        imageVector = Icons.Filled.FolderOpen,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(text = buttonLabel, fontWeight = FontWeight.SemiBold)
                }

                if (onClearClick != null) {
                    OutlinedButton(
                        onClick = onClearClick,
                        enabled = enabled,
                        modifier = Modifier.height(48.dp),
                        border = BorderStroke(1.dp, StudioBorder),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = WarmRose),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DeleteOutline,
                            contentDescription = "Clear 2D model",
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ContinuityMemoryCard(
    config: PersistedStudioConfig,
    onClearSummaries: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = StudioSurface),
        border = BorderStroke(1.dp, StudioBorder),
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
                Text(
                    text = "Part 1–3 Continuity Memory",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                )
                OutlinedButton(
                    onClick = onClearSummaries,
                    modifier = Modifier.height(40.dp),
                    border = BorderStroke(1.dp, StudioBorder),
                ) {
                    Text("Reset", style = MaterialTheme.typography.labelLarge)
                }
            }

            SummaryLine("Part 1", config.part1Summary)
            SummaryLine("Part 2", config.part2Summary)
            SummaryLine("Part 3", config.part3Summary)
        }
    }
}

@Composable
private fun SummaryLine(partLabel: String, summary: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = partLabel,
            style = MaterialTheme.typography.labelSmall,
            color = SaffronGold,
        )
        Text(
            text = summary.ifBlank { "No summary saved yet." },
            style = MaterialTheme.typography.bodyLarge,
            color = if (summary.isBlank()) TextMuted else TextSecondary,
        )
    }
}
