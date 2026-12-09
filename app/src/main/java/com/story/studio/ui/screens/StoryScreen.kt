package com.story.studio.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.story.studio.R
import com.story.studio.engine.PersistedStudioConfig
import com.story.studio.model.PipelineStage
import com.story.studio.model.PipelineStatus
import com.story.studio.model.SpeakerRole
import com.story.studio.model.StoryEpisode
import com.story.studio.model.StoryScene
import com.story.studio.model.StorySegment
import com.story.studio.ui.StudioMainUiState
import com.story.studio.ui.theme.JadeTeal
import com.story.studio.ui.theme.SaffronGold
import com.story.studio.ui.theme.SkyIndigo
import com.story.studio.ui.theme.StudioBorder
import com.story.studio.ui.theme.StudioObsidian
import com.story.studio.ui.theme.StudioSurface
import com.story.studio.ui.theme.StudioSurfaceElevated
import com.story.studio.ui.theme.TextMuted
import com.story.studio.ui.theme.TextPrimary
import com.story.studio.ui.theme.TextSecondary
import com.story.studio.ui.theme.VioletLavender
import com.story.studio.ui.theme.WarmRose
import com.story.studio.voice.VoiceStudioUiState
import java.io.File

@Composable
fun StoryScreen(
    uiState: StudioMainUiState,
    config: PersistedStudioConfig,
    pipelineStatus: PipelineStatus,
    voiceState: VoiceStudioUiState,
    isBusy: Boolean,
    onPromptChange: (String) -> Unit,
    onSelectPart: (Int) -> Unit,
    onSelectScene: (Int) -> Unit,
    onGenerateClick: () -> Unit,
    onCancelGenerate: () -> Unit,
    onToggleListen: () -> Unit,
    onNextPartClick: () -> Unit,
    onOpenModelsTab: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val activeEpisode = uiState.episodesByPart[uiState.currentPartNumber]
    val listState = rememberLazyListState()

    // Auto-scroll active spoken dialogue into view
    LaunchedEffect(voiceState.activeSegmentId, activeEpisode?.partNumber) {
        val activeId = voiceState.activeSegmentId ?: return@LaunchedEffect
        val segments = activeEpisode?.segments ?: return@LaunchedEffect
        val segIndex = segments.indexOfFirst { it.id == activeId }
        if (segIndex >= 0) {
            // Offset by header items above segments
            listState.animateScrollToItem((segIndex + 4).coerceAtMost(listState.layoutInfo.totalItemsCount - 1))
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .drawBehind {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0x26F5A623),
                            Color.Transparent,
                        ),
                        center = Offset(size.width * 0.25f, 120f),
                        radius = size.width * 0.85f,
                    ),
                )
            },
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // 1. Model & RAM Telemetry Strip
            item(key = "telemetry_strip") {
                StudioTelemetryHeader(
                    config = config,
                    pipelineStatus = pipelineStatus,
                    onOpenModelsTab = onOpenModelsTab,
                )
            }

            // 2. 2D Scene Stage (Synced with dialogue playback)
            item(key = "scene_stage") {
                SceneIllustrationStage(
                    episode = activeEpisode,
                    activeSceneIndex = uiState.activeSceneIndex,
                    onSelectScene = onSelectScene,
                )
            }

            // 3. Prompt Composer & Part Selector
            item(key = "composer_card") {
                StoryComposerCard(
                    promptInput = uiState.promptInput,
                    currentPart = uiState.currentPartNumber,
                    pipelineStatus = pipelineStatus,
                    isBusy = isBusy,
                    onPromptChange = onPromptChange,
                    onSelectPart = onSelectPart,
                    onGenerateClick = onGenerateClick,
                    onCancelGenerate = onCancelGenerate,
                )
            }

            // 4. Live Streaming Output Card while generating
            if (isBusy && pipelineStatus.streamingText.isNotBlank()) {
                item(key = "streaming_card") {
                    StreamingTokensCard(streamingText = pipelineStatus.streamingText)
                }
            }

            // 5. Episode Action Header ("Listen (শুনুন)" + "Next Part (পরবর্তী পর্ব)")
            if (activeEpisode != null) {
                item(key = "episode_header") {
                    EpisodeActionHeader(
                        episode = activeEpisode,
                        isPlaying = voiceState.isPlayingStory,
                        isBusy = isBusy,
                        onToggleListen = onToggleListen,
                        onNextPartClick = onNextPartClick,
                    )
                }

                // 6. Synchronized Multi-Speaker Dialogue Script
                items(
                    items = activeEpisode.segments,
                    key = { it.id },
                ) { segment ->
                    val isActive = voiceState.activeSegmentId == segment.id
                    DialogueSegmentCard(
                        segment = segment,
                        isActive = isActive,
                        onClick = { onSelectScene(segment.sceneIndex) },
                    )
                }

                // 7. Continuity Summary Footer
                if (activeEpisode.summary.isNotBlank()) {
                    item(key = "episode_summary") {
                        ContinuitySummaryCard(
                            partNumber = activeEpisode.partNumber,
                            summary = activeEpisode.summary,
                        )
                    }
                }
            } else if (!isBusy) {
                item(key = "empty_story_hint") {
                    EmptyStoryGuideCard(
                        hasLlm = config.llmModelPath.isNotBlank(),
                        onOpenModelsTab = onOpenModelsTab,
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun StudioTelemetryHeader(
    config: PersistedStudioConfig,
    pipelineStatus: PipelineStatus,
    onOpenModelsTab: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            modifier = Modifier
                .weight(1f)
                .clickable(onClick = onOpenModelsTab),
            shape = RoundedCornerShape(12.dp),
            color = StudioSurfaceElevated,
            border = BorderStroke(1.dp, StudioBorder),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Memory,
                    contentDescription = "Active LLM Model",
                    tint = if (config.llmModelPath.isNotBlank()) JadeTeal else SaffronGold,
                    modifier = Modifier.size(18.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (config.llmModelName.isNotBlank()) config.llmModelName else "Select .gguf LLM",
                        style = MaterialTheme.typography.labelLarge,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (config.sdModelName.isNotBlank()) "2D: ${config.sdModelName}" else "2D Model: Optional (None)",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(12.dp),
            color = if (pipelineStatus.activeRamHolder.startsWith("None")) {
                StudioSurfaceElevated
            } else {
                MaterialTheme.colorScheme.primaryContainer
            },
            border = BorderStroke(1.dp, StudioBorder),
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.End,
            ) {
                Text(
                    text = "RAM",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted,
                )
                Text(
                    text = if (pipelineStatus.activeRamHolder.startsWith("None")) "Free" else pipelineStatus.activeRamHolder,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (pipelineStatus.activeRamHolder.startsWith("None")) JadeTeal else SaffronGold,
                )
            }
        }
    }
}

@Composable
private fun SceneIllustrationStage(
    episode: StoryEpisode?,
    activeSceneIndex: Int,
    onSelectScene: (Int) -> Unit,
) {
    val scenes: List<StoryScene> = episode?.scenes.orEmpty()
    val currentScene = scenes.getOrNull(activeSceneIndex) ?: scenes.firstOrNull()

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = StudioSurface),
        border = BorderStroke(1.dp, StudioBorder),
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .background(StudioObsidian),
            ) {
                Crossfade(
                    targetState = currentScene?.imagePath,
                    animationSpec = tween(450),
                    label = "scene_crossfade",
                ) { imagePath ->
                    if (!imagePath.isNullOrBlank() && File(imagePath).exists()) {
                        AsyncImage(
                            model = File(imagePath),
                            contentDescription = currentScene?.prompt ?: "Generated 2D story scene",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop,
                        )
                    } else {
                        Image(
                            painter = painterResource(id = R.drawable.studio_hero_backdrop_1796816504608),
                            contentDescription = "Bengali Story Studio illustration backdrop",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop,
                        )
                    }
                }

                // Bottom gradient scrim with scene tag
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, Color(0xD90B0F14)),
                            ),
                        )
                        .padding(14.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (currentScene != null) {
                                    "SCENE ${currentScene.index + 1} / ${scenes.size}"
                                } else {
                                    "OFFLINE 2D STAGE • 512×512 ANIME"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = SaffronGold,
                            )
                            Text(
                                text = currentScene?.prompt ?: "Your Bengali story's 2D illustrations will sync here during playback.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextPrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            if (scenes.size > 1) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    scenes.forEachIndexed { idx, scene ->
                        val selected = idx == (currentScene?.index ?: 0)
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectScene(idx) },
                            label = {
                                Text(
                                    text = "Scene ${idx + 1}",
                                    style = MaterialTheme.typography.labelSmall,
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.Image,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp),
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = SaffronGold,
                                selectedLeadingIconColor = SaffronGold,
                            ),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StoryComposerCard(
    promptInput: String,
    currentPart: Int,
    pipelineStatus: PipelineStatus,
    isBusy: Boolean,
    onPromptChange: (String) -> Unit,
    onSelectPart: (Int) -> Unit,
    onGenerateClick: () -> Unit,
    onCancelGenerate: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = StudioSurface),
        border = BorderStroke(1.dp, StudioBorder),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Episode Continuity",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(1, 2, 3).forEach { part ->
                        FilterChip(
                            selected = currentPart == part,
                            onClick = { if (!isBusy) onSelectPart(part) },
                            label = { Text("Part $part") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = SaffronGold,
                            ),
                        )
                    }
                }
            }

            OutlinedTextField(
                value = promptInput,
                onValueChange = onPromptChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("story_prompt_input"),
                enabled = !isBusy,
                minLines = 2,
                maxLines = 4,
                label = { Text("Story Premise (বাংলা বা ইংরেজিতে লিখুন)") },
                placeholder = {
                    Text(
                        text = stringResource(R.string.prompt_hint),
                        color = TextMuted,
                    )
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = SaffronGold,
                    unfocusedBorderColor = StudioBorder,
                    focusedLabelColor = SaffronGold,
                    cursorColor = SaffronGold,
                ),
            )

            AnimatedVisibility(visible = pipelineStatus.stage != PipelineStage.IDLE) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "${pipelineStatus.stage.label} • ${pipelineStatus.stage.bengaliLabel}",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (pipelineStatus.stage == PipelineStage.ERROR) {
                                MaterialTheme.colorScheme.error
                            } else {
                                JadeTeal
                            },
                        )
                        if (pipelineStatus.totalScenes > 0 && pipelineStatus.stage == PipelineStage.GENERATING_IMAGES) {
                            Text(
                                text = "${pipelineStatus.currentSceneProgress}/${pipelineStatus.totalScenes}",
                                style = MaterialTheme.typography.labelSmall,
                                color = SaffronGold,
                            )
                        }
                    }
                    if (isBusy) {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(CircleShape),
                            color = SaffronGold,
                            trackColor = StudioBorder,
                        )
                    }
                    if (pipelineStatus.detail.isNotBlank()) {
                        Text(
                            text = pipelineStatus.detail,
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary,
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = onGenerateClick,
                    enabled = !isBusy,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("generate_story_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SaffronGold,
                        contentColor = StudioObsidian,
                    ),
                ) {
                    Icon(
                        imageVector = Icons.Filled.AutoAwesome,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.btn_generate_story),
                        fontWeight = FontWeight.Bold,
                    )
                }

                if (isBusy) {
                    IconButton(
                        onClick = onCancelGenerate,
                        modifier = Modifier
                            .size(48.dp)
                            .border(1.dp, StudioBorder, RoundedCornerShape(12.dp)),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Cancel generation",
                            tint = WarmRose,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StreamingTokensCard(streamingText: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = StudioSurfaceElevated),
        border = BorderStroke(1.dp, JadeTeal.copy(alpha = 0.45f)),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = "LIVE BENGALI TOKEN STREAM",
                style = MaterialTheme.typography.labelSmall,
                color = JadeTeal,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = streamingText.takeLast(600),
                style = MaterialTheme.typography.bodyLarge,
                color = TextPrimary,
            )
        }
    }
}

@Composable
private fun EpisodeActionHeader(
    episode: StoryEpisode,
    isPlaying: Boolean,
    isBusy: Boolean,
    onToggleListen: () -> Unit,
    onNextPartClick: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = StudioSurfaceElevated),
        border = BorderStroke(1.dp, StudioBorder),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = episode.title,
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${episode.segments.size} dialogue lines • ${episode.scenes.size} 2D scenes",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                    )
                }

                Spacer(modifier = Modifier.width(10.dp))

                FilledTonalButton(
                    onClick = onToggleListen,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("listen_story_button"),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = if (isPlaying) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = if (isPlaying) WarmRose else JadeTeal,
                    ),
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isPlaying) stringResource(R.string.btn_stop_listening) else stringResource(R.string.btn_listen_bengali),
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            if (episode.partNumber < 3) {
                OutlinedButton(
                    onClick = onNextPartClick,
                    enabled = !isBusy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("next_part_button"),
                    border = BorderStroke(1.dp, SaffronGold.copy(alpha = 0.6f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = SaffronGold),
                ) {
                    Text(
                        text = stringResource(R.string.btn_next_part_bengali),
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun DialogueSegmentCard(
    segment: StorySegment,
    isActive: Boolean,
    onClick: () -> Unit,
) {
    val roleColor = speakerColor(segment.role)
    val containerColor by animateColorAsState(
        targetValue = if (isActive) roleColor.copy(alpha = 0.14f) else StudioSurface,
        label = "segment_bg",
    )
    val borderColor by animateColorAsState(
        targetValue = if (isActive) roleColor else StudioBorder,
        label = "segment_border",
    )

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("dialogue_card_${segment.role.name.lowercase()}"),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(if (isActive) 1.5.dp else 1.dp, borderColor),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(42.dp)
                    .clip(CircleShape)
                    .background(roleColor),
            )

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "${segment.role.bengaliLabel} (${segment.role.displayLabel})",
                        style = MaterialTheme.typography.labelLarge,
                        color = roleColor,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (isActive) {
                            Icon(
                                imageVector = Icons.Filled.GraphicEq,
                                contentDescription = "Currently speaking",
                                tint = roleColor,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                        Text(
                            text = "Scene ${segment.sceneIndex + 1}",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted,
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = segment.text,
                    style = MaterialTheme.typography.bodyLarge,
                    color = TextPrimary,
                )
            }
        }
    }
}

@Composable
private fun ContinuitySummaryCard(partNumber: Int, summary: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = StudioSurfaceElevated),
        border = BorderStroke(1.dp, StudioBorder),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = "PART $partNumber CONTINUITY SUMMARY",
                style = MaterialTheme.typography.labelSmall,
                color = SaffronGold,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = summary,
                style = MaterialTheme.typography.bodyLarge,
                color = TextSecondary,
            )
        }
    }
}

@Composable
private fun EmptyStoryGuideCard(
    hasLlm: Boolean,
    onOpenModelsTab: () -> Unit,
) {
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
                    imageVector = Icons.Outlined.RecordVoiceOver,
                    contentDescription = null,
                    tint = SaffronGold,
                )
                Text(
                    text = "Offline Sequential Storytelling",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                )
            }
            Text(
                text = "1. Load bengali-storyteller-3b-Q4_K_M.gguf in the Models tab.\n2. Enter a premise above and tap Generate Story.\n3. Tap Listen (শুনুন) for synchronized multi-voice Bengali playback & 2D scene switching.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
            )
            if (!hasLlm) {
                OutlinedButton(
                    onClick = onOpenModelsTab,
                    modifier = Modifier.height(48.dp),
                    border = BorderStroke(1.dp, SaffronGold),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = SaffronGold),
                ) {
                    Text("Configure Local Models")
                }
            }
        }
    }
}

fun speakerColor(role: SpeakerRole): Color = when (role) {
    SpeakerRole.NARRATOR -> SaffronGold
    SpeakerRole.MALE_1 -> JadeTeal
    SpeakerRole.FEMALE_1 -> WarmRose
    SpeakerRole.MALE_2 -> SkyIndigo
    SpeakerRole.FEMALE_2 -> VioletLavender
}
