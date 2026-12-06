package com.timbre.dsp.ui.sessions

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.FilledTonalToggleButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.timbre.dsp.DSPEngine
import com.timbre.dsp.R
import com.timbre.dsp.audio.InstalledAppItem
import com.timbre.dsp.model.AppProfile
import com.timbre.dsp.model.AudioSessionInfo
import com.timbre.dsp.model.EQPreset
import com.timbre.dsp.ui.components.AddAppProfileDialog
import com.timbre.dsp.ui.components.GlassmorphicCard
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

private enum class TestSignalType {
    CHORD,
    BASS_PULSE,
    PINK_NOISE,
    SWEEP
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SessionsScreen(
    activeSessions: List<AudioSessionInfo>,
    appProfiles: List<AppProfile>,
    installedApps: List<InstalledAppItem>,
    presets: List<EQPreset>,
    isDspEnabled: Boolean = true,
    onToggleDsp: (Boolean) -> Unit = {},
    onRescan: () -> Unit,
    onBindAppPreset: (packageName: String, appName: String, presetId: String) -> Unit,
    onToggleAppProfile: (packageName: String, isEnabled: Boolean) -> Unit,
    onUpdateAppProfile: (packageName: String, presetId: String, isEnabled: Boolean) -> Unit,
    onRemoveAppProfile: (packageName: String) -> Unit,
    hazeState: HazeState? = null,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    var isTestPlaying by remember { mutableStateOf(false) }
    var selectedSignal by remember { mutableStateOf(TestSignalType.CHORD) }
    var playbackJob by remember { mutableStateOf<Job?>(null) }
    var audioTrack by remember { mutableStateOf<AudioTrack?>(null) }
    var showAddAppDialog by remember { mutableStateOf(false) }

    fun stopTestAudio() {
        playbackJob?.cancel()
        playbackJob = null
        try {
            audioTrack?.stop()
            audioTrack?.release()
        } catch (_: Exception) {
        }
        audioTrack = null
        isTestPlaying = false
    }

    if (showAddAppDialog) {
        AddAppProfileDialog(
            installedApps = installedApps,
            presets = presets,
            onDismiss = { showAddAppDialog = false },
            onAddProfile = { pkg, name, presetId ->
                onBindAppPreset(pkg, name, presetId)
                showAddAppDialog = false
            }
        )
    }

    DisposableEffect(Unit) {
        onDispose {
            stopTestAudio()
        }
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
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = stringResource(R.string.sessions_header_title),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = stringResource(R.string.sessions_count_format, activeSessions.size),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onRescan) {
                        Icon(Icons.Default.Refresh, contentDescription = stringResource(R.string.sessions_rescan))
                    }
                }
            }

            // 1. In-App Audio Test Studio Card
            item {
                GlassmorphicCard(
                    modifier = Modifier.fillMaxWidth(),
                    hazeState = hazeState,
                    shape = RoundedCornerShape(26.dp),
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Text(
                            text = stringResource(R.string.sessions_studio_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.sessions_studio_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(
                                TestSignalType.CHORD to stringResource(R.string.sessions_signal_chord),
                                TestSignalType.BASS_PULSE to stringResource(R.string.sessions_signal_bass),
                                TestSignalType.PINK_NOISE to stringResource(R.string.sessions_signal_pink),
                                TestSignalType.SWEEP to stringResource(R.string.sessions_signal_sweep)
                            ).forEach { (signal, label) ->
                                FilterChip(
                                    selected = selectedSignal == signal,
                                    onClick = { selectedSignal = signal },
                                    label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                                    shape = RoundedCornerShape(12.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    if (isTestPlaying) {
                                        stopTestAudio()
                                    } else {
                                        isTestPlaying = true
                                        playbackJob = scope.launch(Dispatchers.IO) {
                                            val sampleRate = 48000
                                            DSPEngine.setSampleRate(sampleRate.toFloat())
                                            val bufferSize = AudioTrack.getMinBufferSize(
                                                sampleRate,
                                                AudioFormat.CHANNEL_OUT_STEREO,
                                                AudioFormat.ENCODING_PCM_FLOAT
                                            ).coerceAtLeast(4096)

                                            val track = AudioTrack.Builder()
                                                .setAudioAttributes(
                                                    AudioAttributes.Builder()
                                                        .setUsage(AudioAttributes.USAGE_MEDIA)
                                                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                                                        .build()
                                                )
                                                .setAudioFormat(
                                                    AudioFormat.Builder()
                                                        .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                                                        .setSampleRate(sampleRate)
                                                        .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                                                        .build()
                                                )
                                                .setBufferSizeInBytes(bufferSize * 4)
                                                .setTransferMode(AudioTrack.MODE_STREAM)
                                                .build()

                                            audioTrack = track
                                            track.play()

                                            val numFrames = 1024
                                            val buffer = FloatArray(numFrames * 2)
                                            var phase1 = 0.0
                                            var phase2 = 0.0
                                            var phase3 = 0.0
                                            var phaseSweep = 0.0
                                            var sweepPos = 0.0
                                            var lfoPhase = 0.0
                                            // Pink noise Paul Kellet filter state
                                            var b0 = 0.0
                                            var b1 = 0.0
                                            var b2 = 0.0
                                            var b3 = 0.0
                                            var b4 = 0.0
                                            var b5 = 0.0
                                            var b6 = 0.0

                                            try {
                                                while (isActive && isTestPlaying) {
                                                    val mode = selectedSignal
                                                    for (i in 0 until numFrames) {
                                                        val sampleL: Float
                                                        val sampleR: Float
                                                        when (mode) {
                                                            TestSignalType.CHORD -> {
                                                                val base = (sin(phase1) * 0.22 + sin(phase2) * 0.16 + sin(phase3) * 0.14).toFloat()
                                                                sampleL = base
                                                                sampleR = (sin(phase1 + 0.15) * 0.22 + sin(phase2 - 0.1) * 0.16 + sin(phase3 + 0.25) * 0.14).toFloat()
                                                                phase1 += 2.0 * PI * 220.0 / sampleRate
                                                                phase2 += 2.0 * PI * 277.18 / sampleRate
                                                                phase3 += 2.0 * PI * 329.63 / sampleRate
                                                            }
                                                            TestSignalType.BASS_PULSE -> {
                                                                val env = (0.5 + 0.5 * sin(lfoPhase)).toFloat()
                                                                val s = ((sin(phase1) * 0.35 + sin(phase2) * 0.18) * env).toFloat()
                                                                sampleL = s
                                                                sampleR = s
                                                                phase1 += 2.0 * PI * 48.0 / sampleRate
                                                                phase2 += 2.0 * PI * 96.0 / sampleRate
                                                                lfoPhase += 2.0 * PI * 1.8 / sampleRate
                                                            }
                                                            TestSignalType.PINK_NOISE -> {
                                                                val white = Random.nextDouble(-1.0, 1.0)
                                                                b0 = 0.99886 * b0 + white * 0.0555179
                                                                b1 = 0.99332 * b1 + white * 0.0750759
                                                                b2 = 0.96900 * b2 + white * 0.1538520
                                                                b3 = 0.86650 * b3 + white * 0.3104856
                                                                b4 = 0.55000 * b4 + white * 0.5329522
                                                                b5 = -0.7616 * b5 - white * 0.0168980
                                                                val pink = ((b0 + b1 + b2 + b3 + b4 + b5 + b6 + white * 0.5362) * 0.05).toFloat()
                                                                b6 = white * 0.115926
                                                                sampleL = pink
                                                                sampleR = pink
                                                            }
                                                            TestSignalType.SWEEP -> {
                                                                val norm = (sweepPos / (sampleRate * 6.0)) % 1.0
                                                                val freq = 25.0 * (16000.0 / 25.0).pow(norm)
                                                                val s = (sin(phaseSweep) * 0.28).toFloat()
                                                                sampleL = s
                                                                sampleR = s
                                                                phaseSweep += 2.0 * PI * freq / sampleRate
                                                                sweepPos += 1.0
                                                            }
                                                        }
                                                        buffer[i * 2] = sampleL
                                                        buffer[i * 2 + 1] = sampleR
                                                    }

                                                    DSPEngine.processInterleavedStereo(buffer, numFrames)
                                                    track.write(buffer, 0, buffer.size, AudioTrack.WRITE_BLOCKING)
                                                }
                                            } catch (_: Exception) {
                                            }
                                        }
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isTestPlaying) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                                ),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = if (isTestPlaying) Icons.Default.Stop else Icons.Default.PlayArrow,
                                    contentDescription = null
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (isTestPlaying) stringResource(R.string.sessions_studio_stop) else stringResource(R.string.sessions_studio_play),
                                    maxLines = 1
                                )
                            }

                            FilledTonalToggleButton(
                                checked = isDspEnabled,
                                onCheckedChange = onToggleDsp
                            ) {
                                Text(
                                    text = if (isDspEnabled) "DSP ON" else "BYPASS",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            // 2. Discovered Active Player Sessions List
            item {
                Text(
                    text = stringResource(R.string.sessions_active_header, activeSessions.size),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            if (activeSessions.isEmpty()) {
                item {
                    GlassmorphicCard(
                        modifier = Modifier.fillMaxWidth(),
                        hazeState = hazeState,
                        shape = RoundedCornerShape(22.dp),
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                Icons.Default.MusicNote,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .size(32.dp)
                                    .padding(bottom = 8.dp)
                            )
                            Text(
                                text = stringResource(R.string.sessions_no_active_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = stringResource(R.string.sessions_no_active_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                    }
                }
            } else {
                val groupedSessions = activeSessions.groupBy { it.packageName }.values.toList()
                items(groupedSessions, key = { it.first().packageName }) { sessionsForApp ->
                    val primarySession = sessionsForApp.first()
                    SessionItemCard(
                        session = primarySession,
                        sessionCount = sessionsForApp.size,
                        presets = presets,
                        hazeState = hazeState,
                        onBindPreset = { presetId ->
                            onBindAppPreset(primarySession.packageName, primarySession.appName, presetId)
                        }
                    )
                }
            }

            // 3. Per-App Auto-Profiles List
            item {
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Apps, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.sessions_configure_app_profiles_title, appProfiles.size),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    OutlinedButton(
                        onClick = { showAddAppDialog = true },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = stringResource(R.string.sessions_add_rule),
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1
                        )
                    }
                }
            }

            items(appProfiles, key = { it.packageName }) { profile ->
                ConfigureAppProfileCard(
                    profile = profile,
                    presets = presets,
                    hazeState = hazeState,
                    onToggleEnabled = { onToggleAppProfile(profile.packageName, it) },
                    onSelectPreset = { onUpdateAppProfile(profile.packageName, it, profile.isEnabled) },
                    onDelete = { onRemoveAppProfile(profile.packageName) }
                )
            }
        }
    }
}

@Composable
private fun ConfigureAppProfileCard(
    profile: AppProfile,
    presets: List<EQPreset>,
    hazeState: HazeState? = null,
    onToggleEnabled: (Boolean) -> Unit,
    onSelectPreset: (String) -> Unit,
    onDelete: () -> Unit
) {
    var dropdownExpanded by remember { mutableStateOf(false) }
    val currentPresetName = remember(profile.presetId, presets) {
        presets.find { it.id == profile.presetId }?.name
            ?: profile.presetId.replace("_", " ").replaceFirstChar { it.titlecase(Locale.ROOT) }
    }

    GlassmorphicCard(
        modifier = Modifier.fillMaxWidth(),
        hazeState = hazeState,
        shape = RoundedCornerShape(18.dp),
        containerColor = if (profile.isEnabled) {
            MaterialTheme.colorScheme.surfaceContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerLowest
        }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = profile.appName,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = if (profile.isEnabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = profile.packageName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(6.dp))

                Box {
                    OutlinedButton(
                        onClick = { dropdownExpanded = true },
                        modifier = Modifier.height(32.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(currentPresetName, style = MaterialTheme.typography.labelSmall)
                    }

                    DropdownMenu(
                        expanded = dropdownExpanded,
                        onDismissRequest = { dropdownExpanded = false }
                    ) {
                        presets.forEach { preset ->
                            DropdownMenuItem(
                                text = { Text(preset.name) },
                                onClick = {
                                    onSelectPreset(preset.id)
                                    dropdownExpanded = false
                                }
                            )
                        }
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Switch(
                    checked = profile.isEnabled,
                    onCheckedChange = onToggleEnabled
                )
                IconButton(onClick = onDelete) {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = stringResource(R.string.sessions_delete_profile),
                        tint = MaterialTheme.colorScheme.error.copy(alpha = 0.85f)
                    )
                }
            }
        }
    }
}

@Composable
private fun SessionItemCard(
    session: AudioSessionInfo,
    sessionCount: Int = 1,
    presets: List<EQPreset>,
    hazeState: HazeState? = null,
    onBindPreset: (String) -> Unit
) {
    var dropdownExpanded by remember { mutableStateOf(false) }

    GlassmorphicCard(
        modifier = Modifier.fillMaxWidth(),
        hazeState = hazeState,
        shape = RoundedCornerShape(18.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainer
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
                Icon(Icons.Default.MusicNote, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = session.appName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val streamText = if (sessionCount > 1) {
                        stringResource(R.string.sessions_stream_count, sessionCount)
                    } else {
                        stringResource(R.string.sessions_stream_single, session.sessionId)
                    }
                    Text(
                        text = "${session.packageName} • $streamText",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Box {
                OutlinedButton(
                    onClick = { dropdownExpanded = true },
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.sessions_auto_profile_tag))
                }

                DropdownMenu(
                    expanded = dropdownExpanded,
                    onDismissRequest = { dropdownExpanded = false }
                ) {
                    presets.forEach { preset ->
                        DropdownMenuItem(
                            text = { Text(preset.name) },
                            onClick = {
                                onBindPreset(preset.id)
                                dropdownExpanded = false
                            }
                        )
                    }
                }
            }
        }
    }
}
