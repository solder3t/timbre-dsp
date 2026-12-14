package com.timbre.dsp.ui.main

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.ShortNavigationBarItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.timbre.dsp.R
import com.timbre.dsp.ui.dashboard.DashboardScreen
import com.timbre.dsp.ui.effects.EffectsScreen
import com.timbre.dsp.ui.sessions.SessionsScreen
import com.timbre.dsp.ui.settings.SettingsScreen
import com.timbre.dsp.ui.utils.WindowWidthClass
import com.timbre.dsp.ui.utils.rememberWindowWidthClass
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.materials.ExperimentalHazeMaterialsApi
import dev.chrisbanes.haze.materials.HazeMaterials

data class NavTabItem(
    val title: String,
    val icon: ImageVector
)

@OptIn(ExperimentalHazeMaterialsApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MainScreen(
    modifier: Modifier = Modifier,
    viewModel: MainScreenViewModel = viewModel()
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var showVisualizerRationale by remember { mutableStateOf(false) }
    val hazeState = remember { HazeState() }
    val haptic = LocalHapticFeedback.current
    val windowWidthClass = rememberWindowWidthClass()
    val isCompact = windowWidthClass == WindowWidthClass.COMPACT

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshPermissions()
    }

    val recordAudioLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        viewModel.refreshPermissions()
    }

    if (showVisualizerRationale) {
        AlertDialog(
            onDismissRequest = { showVisualizerRationale = false },
            icon = {
                Icon(
                    imageVector = Icons.Default.GraphicEq,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            title = {
                Text(stringResource(R.string.visualizer_permission_rationale_title))
            },
            text = {
                Text(stringResource(R.string.visualizer_permission_rationale_desc))
            },
            confirmButton = {
                Button(
                    onClick = {
                        showVisualizerRationale = false
                        recordAudioLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                ) {
                    Text(stringResource(R.string.visualizer_grant_access))
                }
            },
            dismissButton = {
                TextButton(onClick = { showVisualizerRationale = false }) {
                    Text(stringResource(R.string.btn_cancel))
                }
            }
        )
    }

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val permissionStatus by viewModel.permissionStatus.collectAsStateWithLifecycle()
    val routingStatus by viewModel.routingStatus.collectAsStateWithLifecycle()
    val globalMixActive by viewModel.globalMixActive.collectAsStateWithLifecycle()
    val activeSessions by viewModel.activeSessions.collectAsStateWithLifecycle()
    val presets by viewModel.presets.collectAsStateWithLifecycle()
    val currentDevice by viewModel.currentDevice.collectAsStateWithLifecycle()
    val fftMagnitudes by viewModel.fftMagnitudes.collectAsStateWithLifecycle()
    val peakLevels by viewModel.peakLevels.collectAsStateWithLifecycle()
    val appProfiles by viewModel.appProfiles.collectAsStateWithLifecycle()
    val installedApps by viewModel.installedApps.collectAsStateWithLifecycle()
    val irProfiles by viewModel.irProfiles.collectAsStateWithLifecycle()
    val isSleepTimerRunning by viewModel.isSleepTimerRunning.collectAsStateWithLifecycle()
    val sleepTimerSeconds by viewModel.sleepTimerSeconds.collectAsStateWithLifecycle()
    val themeSettings by viewModel.themeSettings.collectAsStateWithLifecycle()

    val navTabs = listOf(
        NavTabItem(stringResource(R.string.nav_equalizer), Icons.Default.GraphicEq),
        NavTabItem(stringResource(R.string.nav_effects), Icons.Default.Tune),
        NavTabItem(stringResource(R.string.nav_sessions), Icons.Default.MusicNote),
        NavTabItem(stringResource(R.string.nav_settings), Icons.Default.Settings)
    )

    val primary = MaterialTheme.colorScheme.primary
    val primaryContainer = MaterialTheme.colorScheme.primaryContainer
    val onPrimaryContainer = MaterialTheme.colorScheme.onPrimaryContainer
    val onSurface = MaterialTheme.colorScheme.onSurface
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant

    @Composable
    fun TabContent() {
        AnimatedContent(
            targetState = selectedTab,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "main_tab_transition"
        ) { tabIndex ->
            when (tabIndex) {
                0 -> DashboardScreen(
                    settings = settings,
                    permissionStatus = permissionStatus,
                    routingStatus = routingStatus,
                    globalMixActive = globalMixActive,
                    presets = presets,
                    currentDevice = currentDevice,
                    fftMagnitudes = fftMagnitudes,
                    peakLevels = peakLevels,
                    onToggleMaster = { viewModel.toggleMaster(it) },
                    onSetEQMode = { viewModel.setEQMode(it) },
                    onBandGainChange = { index, gain -> viewModel.setBandGain(index, gain) },
                    onUpdateParametricBand = { viewModel.updateParametricBand(it) },
                    onAddParametricBand = { viewModel.addParametricBand() },
                    onDeleteParametricBand = { viewModel.deleteParametricBand(it) },
                    onResetBands = { viewModel.resetBands() },
                    onSelectPreset = { viewModel.selectPreset(it) },
                    onApplyAutoEq = { viewModel.applyAutoEq(it) },
                    onApplyImportedPreset = { preset, saveToLibrary -> viewModel.applyImportedPreset(preset, saveToLibrary) },
                    onSaveCustomPreset = { viewModel.saveCustomPreset(it) },
                    onDeleteCustomPreset = { viewModel.deleteCustomPreset(it) },
                    onBindCurrentDevice = { viewModel.bindPresetToCurrentDevice(settings.currentPresetId) },
                    onUnbindCurrentDevice = { viewModel.unbindCurrentDevice() },
                    onSetTargetCurve = { viewModel.setTargetCurve(it) },
                    onNavigateToSetup = { selectedTab = 3 },
                    onRequestVisualizerPermission = { showVisualizerRationale = true },
                    onApplyAiSettings = { viewModel.applyAiSettings(it) },
                    hazeState = hazeState
                )
                1 -> EffectsScreen(
                    settings = settings,
                    irProfiles = irProfiles,
                    onPreampGainChange = { viewModel.setPreampGain(it) },
                    onAutoPreampChange = { viewModel.setAutoPreamp(it) },
                    onChannelBalanceChange = { viewModel.setChannelBalance(it) },
                    onMonoChange = { viewModel.setMono(it) },
                    onLimiterChange = { viewModel.setLimiter(it) },
                    onBassBoostChange = { enabled, gain, cutoff -> viewModel.setBassBoost(enabled, gain, cutoff) },
                    onCrossfeedChange = { enabled, strength -> viewModel.setCrossfeed(enabled, strength) },
                    onVirtualizerChange = { enabled, strength -> viewModel.setVirtualizer(enabled, strength) },
                    onClarityChange = { enabled, gain -> viewModel.setClarity(enabled, gain) },
                    onConvolutionChange = { enabled, profileId, wetDry -> viewModel.setConvolution(enabled, profileId, wetDry) },
                    onImportCustomIR = { uri, name -> viewModel.importCustomIR(uri, name) },
                    onApplyHearingAudiogram = { audiogram, preset -> viewModel.applyHearingAudiogram(audiogram, preset) },
                    onResetHearingAudiogram = { viewModel.resetHearingAudiogram() },
                    hazeState = hazeState
                )
                2 -> SessionsScreen(
                    activeSessions = activeSessions,
                    appProfiles = appProfiles,
                    installedApps = installedApps,
                    presets = presets,
                    isDspEnabled = settings.isEnabled,
                    onToggleDsp = { viewModel.toggleMaster(it) },
                    onRescan = {
                        viewModel.rescanSessions()
                        viewModel.refreshInstalledApps()
                    },
                    onBindAppPreset = { pkg, name, presetId -> viewModel.bindAppToPreset(pkg, name, presetId) },
                    onToggleAppProfile = { pkg, enabled -> viewModel.toggleAppProfile(pkg, enabled) },
                    onUpdateAppProfile = { pkg, presetId, enabled -> viewModel.updateAppProfile(pkg, presetId, enabled) },
                    onRemoveAppProfile = { pkg -> viewModel.removeAppProfile(pkg) },
                    hazeState = hazeState
                )
                3 -> SettingsScreen(
                    settings = settings,
                    themeSettings = themeSettings,
                    permissionStatus = permissionStatus,
                    isSleepTimerRunning = isSleepTimerRunning,
                    sleepTimerSeconds = sleepTimerSeconds,
                    onSetThemeMode = { viewModel.setThemeMode(it) },
                    onSetDynamicColor = { viewModel.setDynamicColor(it) },
                    onSetSeedColor = { viewModel.setSeedColor(it) },
                    onSetRoutingMode = { viewModel.setRoutingMode(it) },
                    onSetGlobalMix = { viewModel.setGlobalMixEnabled(it) },
                    onToggleLimiter = { viewModel.toggleLimiter(it) },
                    onToggleVisualizer = { viewModel.toggleVisualizer(it) },
                    onRequestShizuku = { viewModel.requestShizukuPermission() },
                    onGrantDumpShizuku = { viewModel.grantDumpViaShizuku() },
                    onOpenShizukuOrStore = { viewModel.openShizukuOrStore() },
                    onRequestVisualizerPermission = { showVisualizerRationale = true },
                    onOpenNotificationSettings = { viewModel.openNotificationSettings() },
                    onOpenBatterySettings = { viewModel.openBatteryOptimizationSettings() },
                    onStartSleepTimer = { viewModel.startSleepTimer(it) },
                    onCancelSleepTimer = { viewModel.cancelSleepTimer() },
                    onExportBackup = { viewModel.exportFullBackup(it) },
                    onImportBackup = { viewModel.importFullBackup(it) },
                    hazeState = hazeState
                )
            }
        }
    }

    if (isCompact) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .hazeSource(state = hazeState)
            ) {
                TabContent()
            }

            // Floating M3 Expressive Frosted Pill Navigation Bar
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(30.dp))
                    .hazeEffect(
                        state = hazeState,
                        style = HazeMaterials.ultraThin()
                    ),
                shape = RoundedCornerShape(30.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.65f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
                shadowElevation = 8.dp
            ) {
                // Box breaks Surface's propagateMinConstraints so ShortNavigationBar gets minWidth = 0
                // instead of forcing every item to full bar width in EqualWeightContentMeasurePolicy.
                Box(modifier = Modifier.fillMaxWidth()) {
                    ShortNavigationBar(
                        containerColor = Color.Transparent,
                        contentColor = onSurface,
                        windowInsets = WindowInsets(0, 0, 0, 0)
                    ) {
                        navTabs.forEachIndexed { index, tab ->
                            val isSelected = selectedTab == index
                            val scale by animateFloatAsState(
                                targetValue = if (isSelected) 1.12f else 1.0f,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioMediumBouncy,
                                    stiffness = Spring.StiffnessMedium
                                ),
                                label = "tab_icon_scale"
                            )

                            ShortNavigationBarItem(
                                selected = isSelected,
                                onClick = {
                                    if (selectedTab != index) {
                                        haptic.performHapticFeedback(HapticFeedbackType.VirtualKey)
                                        selectedTab = index
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = tab.icon,
                                        contentDescription = tab.title,
                                        modifier = Modifier
                                            .size(22.dp)
                                            .graphicsLayer {
                                                scaleX = scale
                                                scaleY = scale
                                            }
                                    )
                                },
                                label = {
                                    Text(
                                        text = tab.title,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                colors = ShortNavigationBarItemDefaults.colors(
                                    selectedIconColor = onPrimaryContainer,
                                    selectedTextColorTopIconPosition = primary,
                                    selectedIndicatorColor = primaryContainer,
                                    unselectedIconColor = onSurfaceVariant.copy(alpha = 0.78f),
                                    unselectedTextColor = onSurfaceVariant.copy(alpha = 0.72f)
                                )
                            )
                        }
                    }
                }
            }
        }
    } else {
        Row(
            modifier = modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            NavigationRail(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                contentColor = onSurface,
                header = {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(vertical = 16.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.GraphicEq,
                                contentDescription = stringResource(R.string.app_brand_title),
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }
                },
                modifier = Modifier
                    .width(92.dp)
                    .fillMaxHeight()
                    .drawBehind {
                        drawLine(
                            color = onSurface.copy(alpha = 0.08f),
                            start = Offset(size.width, 0f),
                            end = Offset(size.width, size.height),
                            strokeWidth = 1.dp.toPx()
                        )
                    }
            ) {
                Spacer(modifier = Modifier.height(12.dp))
                navTabs.forEachIndexed { index, tab ->
                    val isSelected = selectedTab == index
                    val scale by animateFloatAsState(
                        targetValue = if (isSelected) 1.12f else 1.0f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessMedium
                        ),
                        label = "rail_tab_icon_scale"
                    )

                    NavigationRailItem(
                        selected = isSelected,
                        onClick = {
                            if (selectedTab != index) {
                                haptic.performHapticFeedback(HapticFeedbackType.VirtualKey)
                                selectedTab = index
                            }
                        },
                        icon = {
                            Icon(
                                imageVector = tab.icon,
                                contentDescription = tab.title,
                                modifier = Modifier
                                    .size(24.dp)
                                    .graphicsLayer {
                                        scaleX = scale
                                        scaleY = scale
                                    }
                            )
                        },
                        label = {
                            Text(
                                text = tab.title,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1
                            )
                        },
                        alwaysShowLabel = true,
                        colors = NavigationRailItemDefaults.colors(
                            selectedIconColor = onPrimaryContainer,
                            selectedTextColor = primary,
                            indicatorColor = primaryContainer,
                            unselectedIconColor = onSurfaceVariant.copy(alpha = 0.78f),
                            unselectedTextColor = onSurfaceVariant.copy(alpha = 0.72f)
                        )
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            ) {
                TabContent()
            }
        }
    }
}
