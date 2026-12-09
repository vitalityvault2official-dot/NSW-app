package com.story.studio

import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.story.studio.model.PipelineStage
import com.story.studio.ui.StoryStudioViewModel
import com.story.studio.ui.StudioTab
import com.story.studio.ui.screens.ModelsScreen
import com.story.studio.ui.screens.StoryScreen
import com.story.studio.ui.screens.VoiceStudioScreen
import com.story.studio.ui.theme.BengaliStoryStudioTheme
import com.story.studio.ui.theme.SaffronGold
import com.story.studio.ui.theme.StudioObsidian
import com.story.studio.ui.theme.StudioSurface
import com.story.studio.ui.theme.StudioSurfaceElevated
import com.story.studio.ui.theme.TextPrimary
import com.story.studio.ui.theme.TextSecondary

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
        )
        setContent {
            BengaliStoryStudioTheme {
                BengaliStoryStudioApp()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BengaliStoryStudioApp(
    viewModel: StoryStudioViewModel = viewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val config by viewModel.persistedConfig.collectAsStateWithLifecycle()
    val pipelineStatus by viewModel.pipelineStatus.collectAsStateWithLifecycle()
    val voiceState by viewModel.voiceState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    val isBusy = pipelineStatus.stage != PipelineStage.IDLE &&
        pipelineStatus.stage != PipelineStage.COMPLETE &&
        pipelineStatus.stage != PipelineStage.ERROR

    LaunchedEffect(uiState.bannerMessage) {
        val msg = uiState.bannerMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.dismissBanner()
    }

    if (uiState.selectedTab != StudioTab.STORY) {
        BackHandler {
            viewModel.selectTab(StudioTab.STORY)
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = StudioObsidian,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = {
                SnackbarHost(hostState = snackbarHostState) { data ->
                    Snackbar(
                        snackbarData = data,
                        containerColor = StudioSurfaceElevated,
                        contentColor = TextPrimary,
                        actionColor = SaffronGold,
                    )
                }
            },
            topBar = {
                CenterAlignedTopAppBar(
                    title = {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                        )
                    },
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                        containerColor = StudioObsidian,
                        titleContentColor = TextPrimary,
                    ),
                )
            },
            bottomBar = {
                if (!useNavigationRail) {
                    NavigationBar(
                        containerColor = StudioSurface,
                        contentColor = TextPrimary,
                    ) {
                        StudioTab.entries.forEach { tab ->
                            val selected = uiState.selectedTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(tab) },
                                modifier = Modifier.testTag("nav_${tab.name.lowercase()}"),
                                icon = {
                                    Icon(
                                        imageVector = tabIcon(tab, selected),
                                        contentDescription = tab.label,
                                    )
                                },
                                label = { Text(tab.label) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = SaffronGold,
                                    selectedTextColor = SaffronGold,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                    unselectedIconColor = TextSecondary,
                                    unselectedTextColor = TextSecondary,
                                ),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useNavigationRail) {
                    NavigationRail(
                        modifier = Modifier.fillMaxHeight(),
                        containerColor = StudioSurface,
                        contentColor = TextPrimary,
                    ) {
                        StudioTab.entries.forEach { tab ->
                            val selected = uiState.selectedTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(tab) },
                                modifier = Modifier.testTag("rail_${tab.name.lowercase()}"),
                                icon = {
                                    Icon(
                                        imageVector = tabIcon(tab, selected),
                                        contentDescription = tab.label,
                                    )
                                },
                                label = { Text(tab.label) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = SaffronGold,
                                    selectedTextColor = SaffronGold,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                    unselectedIconColor = TextSecondary,
                                    unselectedTextColor = TextSecondary,
                                ),
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    when (uiState.selectedTab) {
                        StudioTab.STORY -> StoryScreen(
                            uiState = uiState,
                            config = config,
                            pipelineStatus = pipelineStatus,
                            voiceState = voiceState,
                            isBusy = isBusy,
                            onPromptChange = viewModel::updatePrompt,
                            onSelectPart = viewModel::selectPart,
                            onSelectScene = viewModel::selectScene,
                            onGenerateClick = viewModel::generateCurrentPart,
                            onCancelGenerate = viewModel::cancelGeneration,
                            onToggleListen = viewModel::toggleListenStory,
                            onNextPartClick = viewModel::generateNextPart,
                            onOpenModelsTab = { viewModel.selectTab(StudioTab.MODELS) },
                        )

                        StudioTab.MODELS -> ModelsScreen(
                            config = config,
                            capabilities = uiState.capabilities,
                            isImporting = uiState.isImportingModel,
                            isBusy = isBusy,
                            onImportLlmUri = viewModel::importLlmModel,
                            onImportSdUri = viewModel::importSdModel,
                            onClearSdModel = viewModel::clearSdModel,
                            onClearSummaries = viewModel::clearContinuitySummaries,
                        )

                        StudioTab.VOICES -> VoiceStudioScreen(
                            voiceState = voiceState,
                            voiceProfiles = uiState.voiceProfiles,
                            playCustomCueEnabled = config.playCustomVoiceCue,
                            onStartRecord = viewModel::startRecordingVoice,
                            onStopRecord = viewModel::stopRecordingVoice,
                            onImportAudioUri = viewModel::importVoiceAudio,
                            onClearCustomVoice = viewModel::clearCustomVoice,
                            onTogglePlayCustomCue = viewModel::setPlayCustomVoiceCue,
                            onUpdateTuning = viewModel::updateVoiceTuning,
                            onPreviewRole = viewModel::previewRoleVoice,
                            onPreviewTtsOnly = viewModel::previewTtsOnly,
                        )
                    }
                }
            }
        }
    }
}

private fun tabIcon(tab: StudioTab, selected: Boolean) = when (tab) {
    StudioTab.STORY -> if (selected) Icons.Filled.AutoStories else Icons.Outlined.AutoStories
    StudioTab.MODELS -> if (selected) Icons.Filled.Memory else Icons.Outlined.Memory
    StudioTab.VOICES -> if (selected) Icons.Filled.GraphicEq else Icons.Outlined.GraphicEq
}
