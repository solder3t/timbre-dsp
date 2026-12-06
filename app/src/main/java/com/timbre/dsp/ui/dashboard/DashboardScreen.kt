package com.timbre.dsp.ui.dashboard

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.BookmarkRemove
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Headset
import androidx.compose.material.icons.filled.ImportExport
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Speaker
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SplitButtonDefaults
import androidx.compose.material3.SplitButtonLayout
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.FilledTonalToggleButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.timbre.dsp.R
import com.timbre.dsp.RoutingStatus
import com.timbre.dsp.model.AutoEqProfile
import com.timbre.dsp.model.DSPSettings
import com.timbre.dsp.model.DeviceProfile
import com.timbre.dsp.model.EQBand
import com.timbre.dsp.model.EQMode
import com.timbre.dsp.model.EQPreset
import com.timbre.dsp.model.OutputDeviceType
import com.timbre.dsp.model.PermissionStatus
import com.timbre.dsp.model.TargetCurve
import com.timbre.dsp.ui.components.AiEqDialog
import com.timbre.dsp.ui.components.AutoEqDialog
import com.timbre.dsp.ui.components.EQCurveVisualizer
import com.timbre.dsp.ui.components.GlassmorphicCard
import com.timbre.dsp.ui.components.ImportExportDialog
import com.timbre.dsp.ui.components.ParametricBandEditorDialog
import com.timbre.dsp.ui.components.SavePresetDialog
import com.timbre.dsp.ui.components.TimbreSlider
import dev.chrisbanes.haze.HazeState
import java.util.Locale

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun DashboardScreen(
    settings: DSPSettings,
    permissionStatus: PermissionStatus,
    routingStatus: RoutingStatus,
    globalMixActive: Boolean,
    presets: List<EQPreset>,
    currentDevice: DeviceProfile?,
    fftMagnitudes: FloatArray?,
    peakLevels: Pair<Float, Float>?,
    onToggleMaster: (Boolean) -> Unit,
    onSetEQMode: (EQMode) -> Unit,
    onBandGainChange: (Int, Float) -> Unit,
    onUpdateParametricBand: (EQBand) -> Unit,
    onAddParametricBand: () -> Unit,
    onDeleteParametricBand: (Int) -> Unit,
    onResetBands: () -> Unit,
    onSelectPreset: (EQPreset) -> Unit,
    onApplyAutoEq: (AutoEqProfile) -> Unit,
    onApplyImportedPreset: (EQPreset, Boolean) -> Unit,
    onSaveCustomPreset: (String) -> Unit,
    onDeleteCustomPreset: (String) -> Unit = {},
    onBindCurrentDevice: () -> Unit,
    onUnbindCurrentDevice: () -> Unit = {},
    onSetTargetCurve: (TargetCurve) -> Unit,
    onNavigateToSetup: () -> Unit,
    onRequestVisualizerPermission: () -> Unit = {},
    onApplyAiSettings: (DSPSettings) -> Unit = {},
    hazeState: HazeState? = null,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    var showAiEqDialog by remember { mutableStateOf(false) }
    var aiInitialPrompt by remember { mutableStateOf("") }
    var showAutoEqDialog by remember { mutableStateOf(false) }
    var showSavePresetDialog by remember { mutableStateOf(false) }
    var showImportExportDialog by remember { mutableStateOf(false) }
    var editingParametricBand by remember { mutableStateOf<EQBand?>(null) }
    var presetToDelete by remember { mutableStateOf<EQPreset?>(null) }

    if (showAiEqDialog) {
        AiEqDialog(
            currentSettings = settings,
            initialPrompt = aiInitialPrompt,
            onDismiss = {
                showAiEqDialog = false
                aiInitialPrompt = ""
            },
            onApplySettings = { newSettings ->
                onApplyAiSettings(newSettings)
            }
        )
    }

    if (showAutoEqDialog) {
        AutoEqDialog(
            onDismiss = { showAutoEqDialog = false },
            onSelectProfile = { profile ->
                onApplyAutoEq(profile)
                showAutoEqDialog = false
            },
            onAiGenerate = { query ->
                showAutoEqDialog = false
                aiInitialPrompt = "Create a calibrated Harman target EQ profile for headphone/speaker: $query"
                showAiEqDialog = true
            }
        )
    }

    if (showSavePresetDialog) {
        SavePresetDialog(
            onDismiss = { showSavePresetDialog = false },
            onSave = { name ->
                onSaveCustomPreset(name)
                showSavePresetDialog = false
            }
        )
    }

    if (showImportExportDialog) {
        val currentPreset = presets.find { it.id == settings.currentPresetId } ?: EQPreset(
            id = settings.currentPresetId,
            name = "Active Preset",
            eqMode = settings.eqMode,
            bands = settings.bands,
            preampGain = settings.preampGain
        )
        ImportExportDialog(
            currentPreset = currentPreset,
            onDismiss = { showImportExportDialog = false },
            onImportPreset = { preset, saveToLibrary ->
                onApplyImportedPreset(preset, saveToLibrary)
                showImportExportDialog = false
            }
        )
    }

    if (presetToDelete != null) {
        AlertDialog(
            onDismissRequest = { presetToDelete = null },
            title = { Text(stringResource(R.string.dialog_delete_preset_title)) },
            text = { Text(stringResource(R.string.dialog_delete_preset_message, presetToDelete?.name ?: "")) },
            confirmButton = {
                Button(
                    onClick = {
                        presetToDelete?.let { onDeleteCustomPreset(it.id) }
                        presetToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text(stringResource(R.string.btn_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { presetToDelete = null }) {
                    Text(stringResource(R.string.btn_cancel))
                }
            }
        )
    }

    if (editingParametricBand != null) {
        ParametricBandEditorDialog(
            band = editingParametricBand!!,
            canDelete = settings.bands.size > 1,
            onDismiss = { editingParametricBand = null },
            onSaveBand = { updatedBand ->
                onUpdateParametricBand(updatedBand)
                editingParametricBand = null
            },
            onDeleteBand = {
                onDeleteParametricBand(editingParametricBand!!.index)
                editingParametricBand = null
            }
        )
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 840.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 14.dp,
                bottom = 112.dp
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. M3 Expressive Master Engine Hero Card
            item {
                val heroColor by animateColorAsState(
                    targetValue = if (settings.isEnabled) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    label = "hero_card_color"
                )
                val iconBgColor by animateColorAsState(
                    targetValue = if (settings.isEnabled) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHighest
                    },
                    label = "hero_icon_bg"
                )

                GlassmorphicCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(28.dp),
                    containerColor = heroColor,
                    hazeState = hazeState
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 18.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(iconBgColor),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.GraphicEq,
                                    contentDescription = null,
                                    tint = if (settings.isEnabled) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f, fill = false)) {
                                Text(
                                    text = if (settings.isEnabled) stringResource(R.string.dsp_engine_active) else stringResource(R.string.dsp_engine_bypassed),
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = if (settings.isEnabled) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val presetName = presets.find { it.id == settings.currentPresetId }?.name
                                    ?: settings.currentPresetId.removePrefix("autoeq_").removePrefix("ai_")
                                        .replace("_", " ")
                                        .replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.ROOT) else it.toString() }
                                Text(
                                    text = stringResource(R.string.dsp_preset_summary, presetName, String.format(Locale.ROOT, "%.1f", settings.preampGain)),
                                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                    color = if (settings.isEnabled) {
                                        MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.82f)
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Switch(
                            checked = settings.isEnabled,
                            onCheckedChange = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onToggleMaster(it)
                            },
                            thumbContent = {
                                Icon(
                                    imageVector = Icons.Default.PowerSettingsNew,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        )
                    }
                }
            }

            // 2. Active Output Device Card with Expressive Split Button
            if (currentDevice != null) {
                item {
                    var showDeviceMenu by remember { mutableStateOf(false) }
                    val isBound = currentDevice.presetId.isNotBlank()
                    val isBoundToCurrent = currentDevice.presetId == settings.currentPresetId && isBound
                    val boundPreset = presets.find { it.id == currentDevice.presetId }

                    GlassmorphicCard(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(22.dp),
                        containerColor = if (boundPreset != null) {
                            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainer
                        },
                        hazeState = hazeState
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    val icon = when (currentDevice.deviceType) {
                                        OutputDeviceType.BLUETOOTH -> Icons.Default.Headphones
                                        OutputDeviceType.USB -> Icons.Default.Usb
                                        OutputDeviceType.WIRED -> Icons.Default.Headset
                                        OutputDeviceType.SPEAKER -> Icons.Default.Speaker
                                        else -> Icons.AutoMirrored.Filled.VolumeUp
                                    }
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }

                                Spacer(modifier = Modifier.width(12.dp))

                                Column(modifier = Modifier.weight(1f, fill = false)) {
                                    Text(
                                        text = currentDevice.deviceName,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (boundPreset != null) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.padding(top = 2.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.CheckCircle,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = stringResource(R.string.device_auto_preset_bound, boundPreset.name),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.primary,
                                                fontWeight = FontWeight.Medium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    } else {
                                        Text(
                                            text = stringResource(R.string.device_auto_routing_active, currentDevice.deviceType.displayName),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }

                            Box {
                                SplitButtonLayout(
                                    leadingButton = {
                                        SplitButtonDefaults.TonalLeadingButton(
                                            onClick = { onBindCurrentDevice() }
                                        ) {
                                            Icon(
                                                imageVector = if (isBoundToCurrent) Icons.Default.Check else Icons.Default.BookmarkBorder,
                                                contentDescription = null,
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Spacer(modifier = Modifier.width(5.dp))
                                            Text(
                                                text = if (isBoundToCurrent) stringResource(R.string.action_linked) else stringResource(R.string.action_link_preset),
                                                style = MaterialTheme.typography.labelSmall,
                                                maxLines = 1
                                            )
                                        }
                                    },
                                    trailingButton = {
                                        SplitButtonDefaults.TonalTrailingButton(
                                            checked = showDeviceMenu,
                                            onCheckedChange = { showDeviceMenu = it }
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.KeyboardArrowDown,
                                                contentDescription = "Device preset options",
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                )

                                DropdownMenu(
                                    expanded = showDeviceMenu,
                                    onDismissRequest = { showDeviceMenu = false }
                                ) {
                                    val currentPresetName = presets.find { it.id == settings.currentPresetId }?.name ?: "Current"
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.action_link_to_preset, currentPresetName), fontWeight = FontWeight.SemiBold) },
                                        leadingIcon = { Icon(Icons.Default.BookmarkAdd, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                                        onClick = {
                                            onBindCurrentDevice()
                                            showDeviceMenu = false
                                        }
                                    )
                                    if (isBound) {
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.action_unbind_device), color = MaterialTheme.colorScheme.error) },
                                            leadingIcon = { Icon(Icons.Default.BookmarkRemove, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                                            onClick = {
                                                onUnbindCurrentDevice()
                                                showDeviceMenu = false
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 3. Routing Status Pill
            item {
                val isOperational = permissionStatus.isEnhancedRoutingReady || globalMixActive || permissionStatus.hasNotificationAccess
                GlassmorphicCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onNavigateToSetup() },
                    shape = RoundedCornerShape(18.dp),
                    containerColor = if (isOperational) {
                        MaterialTheme.colorScheme.surfaceContainerLow
                    } else {
                        MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f)
                    },
                    hazeState = hazeState
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (isOperational) Icons.Default.CheckCircle else Icons.Default.Tune,
                            contentDescription = null,
                            tint = if (isOperational) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.padding(end = 12.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.routing_mode_banner, routingStatus.effectiveMode.name),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (isOperational) stringResource(R.string.routing_manage_operational) else stringResource(R.string.routing_configure_required),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // 4. Interactive Frequency Response Curve & Live FFT Visualizer Card
            item {
                GlassmorphicCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(26.dp),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    hazeState = hazeState
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.acoustic_response_curve),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 8.dp),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                    text = if (settings.eqMode != EQMode.PARAMETRIC) {
                                        stringResource(R.string.mode_graphic_10)
                                    } else {
                                        stringResource(R.string.mode_parametric_n, settings.bands.size)
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    maxLines = 1
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        EQCurveVisualizer(
                            bands = settings.bands,
                            preampGain = settings.preampGain,
                            targetCurve = settings.targetCurve,
                            fftMagnitudes = if (settings.isEnabled && settings.isVisualizerEnabled) fftMagnitudes else null,
                            peakLevels = if (settings.isEnabled && settings.isVisualizerEnabled) peakLevels else null,
                            hasVisualizerPermission = permissionStatus.hasRecordAudioPermission,
                            onRequestVisualizerPermission = onRequestVisualizerPermission,
                            onBandGainChange = { idx, gain ->
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onBandGainChange(idx, gain)
                            },
                            onBandTap = { band ->
                                if (settings.eqMode == EQMode.PARAMETRIC) {
                                    editingParametricBand = band
                                }
                            },
                            onTargetCurveChange = onSetTargetCurve,
                            isInteractive = settings.isEnabled
                        )
                    }
                }
            }

            // 5. Action Row
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilledTonalButton(
                        onClick = { showAiEqDialog = true },
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.action_ai_assistant))
                    }

                    AssistChip(
                        onClick = { showAutoEqDialog = true },
                        label = { Text(stringResource(R.string.action_autoeq_profiles)) },
                        leadingIcon = { Icon(Icons.Default.Headphones, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        shape = RoundedCornerShape(14.dp),
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
                        )
                    )

                    AssistChip(
                        onClick = { showSavePresetDialog = true },
                        label = { Text(stringResource(R.string.action_save_preset)) },
                        leadingIcon = { Icon(Icons.Default.BookmarkAdd, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        shape = RoundedCornerShape(14.dp)
                    )

                    AssistChip(
                        onClick = { showImportExportDialog = true },
                        label = { Text(stringResource(R.string.action_peace_import)) },
                        leadingIcon = { Icon(Icons.Default.ImportExport, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        shape = RoundedCornerShape(14.dp)
                    )

                    AssistChip(
                        onClick = onResetBands,
                        label = { Text(stringResource(R.string.action_reset_flat)) },
                        leadingIcon = { Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        shape = RoundedCornerShape(14.dp)
                    )
                }
            }

            // 6. Preset Library
            item {
                Column {
                    Text(
                        text = stringResource(R.string.preset_library_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(6.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        presets.forEach { preset ->
                            val isSelected = settings.currentPresetId == preset.id
                            FilterChip(
                                selected = isSelected,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.VirtualKey)
                                    onSelectPreset(preset)
                                },
                                shape = RoundedCornerShape(14.dp),
                                label = { Text(preset.name) },
                                leadingIcon = if (isSelected) {
                                    { Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                } else null,
                                trailingIcon = if (preset.isCustom) {
                                    {
                                        IconButton(
                                            onClick = { presetToDelete = preset },
                                            modifier = Modifier.size(18.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Close,
                                                contentDescription = stringResource(R.string.btn_delete),
                                                tint = MaterialTheme.colorScheme.error.copy(alpha = 0.85f),
                                                modifier = Modifier.size(13.dp)
                                            )
                                        }
                                    }
                                } else null
                            )
                        }
                    }
                }
            }

            // 7. M3 Expressive Connected Toggle Button Group for EQ Mode
            item {
                val isParametric = settings.eqMode == EQMode.PARAMETRIC
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)
                ) {
                    FilledTonalToggleButton(
                        checked = !isParametric,
                        onCheckedChange = { checked ->
                            if (checked) {
                                haptic.performHapticFeedback(HapticFeedbackType.VirtualKey)
                                onSetEQMode(EQMode.GRAPHIC_10)
                            }
                        },
                        shapes = ButtonGroupDefaults.connectedLeadingButtonShapes(),
                        modifier = Modifier
                            .weight(1f)
                            .semantics { role = Role.RadioButton }
                    ) {
                        Text(
                            text = stringResource(R.string.mode_graphic_10),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    FilledTonalToggleButton(
                        checked = isParametric,
                        onCheckedChange = { checked ->
                            if (checked) {
                                haptic.performHapticFeedback(HapticFeedbackType.VirtualKey)
                                onSetEQMode(EQMode.PARAMETRIC)
                            }
                        },
                        shapes = ButtonGroupDefaults.connectedTrailingButtonShapes(),
                        modifier = Modifier
                            .weight(1f)
                            .semantics { role = Role.RadioButton }
                    ) {
                        Text(
                            text = stringResource(R.string.mode_parametric),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // 8. Equalizer Controls (Graphic Sliders vs Parametric Band List)
            if (settings.eqMode != EQMode.PARAMETRIC) {
                items(settings.bands.size, key = { idx -> "band_$idx" }) { index ->
                    val band = settings.bands[index]
                    val label = formatFrequency(band.frequency)

                    GlassmorphicCard(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        hazeState = hazeState
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = label,
                                modifier = Modifier
                                    .width(56.dp)
                                    .clickable(enabled = settings.isEnabled) {
                                        haptic.performHapticFeedback(HapticFeedbackType.VirtualKey)
                                        onBandGainChange(index, 0f)
                                    },
                                style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                                fontWeight = FontWeight.SemiBold
                            )

                            TimbreSlider(
                                value = band.gain,
                                onValueChange = {
                                    val snapped = (it * 2).toInt() / 2f
                                    if (snapped == 0f) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onBandGainChange(index, snapped)
                                },
                                valueRange = -15f..15f,
                                enabled = settings.isEnabled,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 4.dp)
                            )

                            Text(
                                text = "${if (band.gain > 0) "+" else ""}${String.format(Locale.ROOT, "%.1f", band.gain)} dB",
                                modifier = Modifier
                                    .width(68.dp)
                                    .clickable(enabled = settings.isEnabled) {
                                        haptic.performHapticFeedback(HapticFeedbackType.VirtualKey)
                                        onBandGainChange(index, 0f)
                                    },
                                style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                                textAlign = TextAlign.End,
                                color = when {
                                    band.gain > 0f -> MaterialTheme.colorScheme.primary
                                    band.gain < 0f -> MaterialTheme.colorScheme.secondary
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                fontWeight = if (band.gain != 0f) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    }
                }
            } else {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.parametric_filters_header, settings.bands.size),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        FilledTonalButton(
                            onClick = onAddParametricBand,
                            enabled = settings.bands.size < 32,
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(stringResource(R.string.action_add_band), maxLines = 1)
                        }
                    }
                }

                items(settings.bands, key = { it.index }) { band ->
                    ParametricBandCard(
                        band = band,
                        isEnabled = settings.isEnabled,
                        onClick = { editingParametricBand = band },
                        hazeState = hazeState
                    )
                }
            }
        }
    }
}

@Composable
private fun ParametricBandCard(
    band: EQBand,
    isEnabled: Boolean,
    onClick: () -> Unit,
    hazeState: HazeState? = null
) {
    GlassmorphicCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = isEnabled, onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        hazeState = hazeState
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (band.enabled) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest,
                    modifier = Modifier.padding(end = 12.dp)
                ) {
                    Text(
                        text = "#${band.index + 1}",
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                        color = if (band.enabled) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${formatFrequency(band.frequency)} • ${band.type.name.replace("_", " ")}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Q: ${String.format(Locale.ROOT, "%.2f", band.q)} • Gain: ${if (band.gain > 0) "+" else ""}${String.format(Locale.ROOT, "%.1f", band.gain)} dB",
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            IconButton(onClick = onClick, enabled = isEnabled) {
                Icon(Icons.Default.Tune, contentDescription = "Edit Band")
            }
        }
    }
}

private fun formatFrequency(freq: Float): String {
    return if (freq >= 1000f) {
        val kHz = freq / 1000f
        if (kHz % 1.0f == 0f) "${kHz.toInt()}k" else "${String.format(Locale.ROOT, "%.1f", kHz)}k"
    } else {
        "${freq.toInt()}Hz"
    }
}
