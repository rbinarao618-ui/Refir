package com.example.ui

import android.Manifest
import android.app.StatusBarManager
import android.content.ComponentName
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.SettingsApplications
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.audio.dsp.EngineTelemetry
import com.example.audio.model.AudioSourceMode
import com.example.audio.model.EffectChainState
import com.example.service.EffectdroidTileService
import com.example.ui.components.StudioSpectrumAnalyzer
import com.example.ui.screens.PresetsScreen
import com.example.ui.screens.RackScreen
import com.example.ui.screens.SystemAccessScreen
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldSignal
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarmAmber

enum class EffectdroidTab(val label: String) {
    RACK("FX Rack"),
    PRESETS("Presets"),
    ACCESS("Quick Toggle")
}

@Composable
fun EffectdroidApp(
    viewModel: EffectdroidViewModel = viewModel()
) {
    val context = LocalContext.current
    val effectState by viewModel.effectState.collectAsStateWithLifecycle()
    val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()
    val systemStatus by viewModel.systemFxStatus.collectAsStateWithLifecycle()
    val isDecoding by viewModel.isDecodingFile.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()
    val tileMessage by viewModel.tileMessage.collectAsStateWithLifecycle()

    var currentTab by rememberSaveable { mutableStateOf(EffectdroidTab.RACK) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(statusBanner) {
        val msg = statusBanner
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusBanner()
        }
    }

    val audioFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importAudioFile(uri)
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.selectSourceMode(AudioSourceMode.MIC_LIVE)
        }
    }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.setPersistentNotification(true)
        }
    }

    fun handleToggleNotification(enable: Boolean) {
        if (!enable) {
            viewModel.setPersistentNotification(false)
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (granted) {
                viewModel.setPersistentNotification(true)
            } else {
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        } else {
            viewModel.setPersistentNotification(true)
        }
    }

    fun handleRequestQuickSettingsTile() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val sbm = context.getSystemService(StatusBarManager::class.java)
            sbm?.requestAddTileService(
                ComponentName(context, EffectdroidTileService::class.java),
                context.getString(R.string.qs_tile_label),
                Icon.createWithResource(context, R.drawable.ic_qs_fx_tile),
                ContextCompat.getMainExecutor(context)
            ) { resultCode ->
                val msg = when (resultCode) {
                    StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED ->
                        "Added Effectdroid FX tile to your Quick Settings shade."
                    StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED ->
                        "Effectdroid FX tile is already in your Quick Settings shade."
                    else ->
                        "Swipe down twice on your status bar -> Edit to drag 'Effectdroid FX' into Quick Settings."
                }
                viewModel.setTileMessage(msg)
            }
        } else {
            viewModel.setTileMessage(
                "Swipe down twice on your status bar, tap the pencil Edit icon, and drag 'Effectdroid FX' into Quick Settings."
            )
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(StudioObsidian)
    ) {
        val isWideScreen = maxWidth >= 720.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = StudioObsidian,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!isWideScreen) {
                    NavigationBar(
                        containerColor = StudioSurface,
                        contentColor = ElectricCyan,
                        modifier = Modifier.navigationBarsPadding()
                    ) {
                        EffectdroidTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            val icon = when (tab) {
                                EffectdroidTab.RACK -> Icons.Rounded.Tune
                                EffectdroidTab.PRESETS -> Icons.Rounded.AutoAwesome
                                EffectdroidTab.ACCESS -> Icons.Rounded.SettingsApplications
                            }
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = { Icon(icon, contentDescription = tab.label) },
                                label = { Text(tab.label, style = MaterialTheme.typography.labelLarge) },
                                modifier = Modifier.testTag("nav_${tab.name.lowercase()}"),
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = ElectricCyan,
                                    selectedTextColor = ElectricCyan,
                                    indicatorColor = ElectricCyan.copy(alpha = 0.16f),
                                    unselectedIconColor = TextMuted,
                                    unselectedTextColor = TextMuted
                                )
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (isWideScreen) {
                    NavigationRail(
                        containerColor = StudioSurface,
                        modifier = Modifier
                            .fillMaxHeight()
                            .statusBarsPadding()
                            .navigationBarsPadding()
                    ) {
                        Spacer(Modifier.height(16.dp))
                        EffectdroidTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            val icon = when (tab) {
                                EffectdroidTab.RACK -> Icons.Rounded.Tune
                                EffectdroidTab.PRESETS -> Icons.Rounded.AutoAwesome
                                EffectdroidTab.ACCESS -> Icons.Rounded.SettingsApplications
                            }
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = { Icon(icon, contentDescription = tab.label) },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag("nav_${tab.name.lowercase()}"),
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = ElectricCyan,
                                    selectedTextColor = ElectricCyan,
                                    indicatorColor = ElectricCyan.copy(alpha = 0.16f),
                                    unselectedIconColor = TextMuted,
                                    unselectedTextColor = TextMuted
                                )
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 840.dp)
                    ) {
                        MasterConsoleHeader(
                            state = effectState,
                            telemetry = telemetry,
                            isDecodingFile = isDecoding,
                            onToggleMaster = { viewModel.toggleMasterEnabled() },
                            onTogglePlay = { viewModel.togglePlayback() },
                            onSelectSource = { mode ->
                                when (mode) {
                                    AudioSourceMode.LOCAL_FILE -> {
                                        audioFileLauncher.launch(arrayOf("audio/*"))
                                    }
                                    AudioSourceMode.MIC_LIVE -> {
                                        if (viewModel.hasMicPermission()) {
                                            viewModel.selectSourceMode(AudioSourceMode.MIC_LIVE)
                                        } else {
                                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                        }
                                    }
                                    else -> viewModel.selectSourceMode(mode)
                                }
                            }
                        )

                        Box(modifier = Modifier.weight(1f)) {
                            when (currentTab) {
                                EffectdroidTab.RACK -> RackScreen(
                                    state = effectState,
                                    telemetry = telemetry,
                                    onUpdateState = { viewModel.updateEffectState(it) }
                                )
                                EffectdroidTab.PRESETS -> PresetsScreen(
                                    state = effectState,
                                    onApplyPreset = { viewModel.applyPreset(it) },
                                    onResetClean = { viewModel.resetClean() }
                                )
                                EffectdroidTab.ACCESS -> SystemAccessScreen(
                                    state = effectState,
                                    systemStatus = systemStatus,
                                    onToggleGlobalMixFx = { on ->
                                        viewModel.updateEffectState { it.copy(globalSystemFxEnabled = on) }
                                    },
                                    onTogglePersistentNotification = ::handleToggleNotification,
                                    onRequestQuickSettingsTile = ::handleRequestQuickSettingsTile,
                                    tileStatusMessage = tileMessage
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MasterConsoleHeader(
    state: EffectChainState,
    telemetry: EngineTelemetry,
    isDecodingFile: Boolean,
    onToggleMaster: () -> Unit,
    onTogglePlay: () -> Unit,
    onSelectSource: (AudioSourceMode) -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = StudioSurface,
        border = BorderStroke(1.dp, StudioBorder)
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            // Generated anodized brushed aluminum rack texture backdrop
            Image(
                painter = painterResource(id = R.drawable.img_studio_rack_header_1796440008800),
                contentDescription = stringResource(R.string.cd_studio_header),
                contentScale = ContentScale.Crop,
                alpha = 0.28f,
                modifier = Modifier.matchParentSize()
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0xCC080B11),
                                Color(0xDD101622)
                            )
                        )
                    )
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Top Brand + Real-Time Master Power Toggle Switch
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "EFFECTDROID",
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Spacer(Modifier.width(8.dp))
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = if (state.masterEnabled) ElectricCyan.copy(alpha = 0.16f) else Color(0xFF1F2736)
                            ) {
                                Text(
                                    text = if (state.masterEnabled) "${state.activeModuleCount()} FX ON" else "BYPASS",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (state.masterEnabled) ElectricCyan else TextMuted,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                )
                            }
                        }
                        Text(
                            text = state.activeSummary(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (state.masterEnabled) TextSecondary else TextMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // Tactile Real-Time Master Toggle Pill
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = if (state.masterEnabled) ElectricCyan.copy(alpha = 0.18f) else StudioSurfaceElevated,
                        border = BorderStroke(
                            1.5.dp,
                            if (state.masterEnabled) ElectricCyan else StudioBorder
                        ),
                        modifier = Modifier
                            .clickable(onClick = onToggleMaster)
                            .minimumInteractiveComponentSize()
                            .testTag("master_fx_toggle")
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 12.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PowerSettingsNew,
                                contentDescription = stringResource(R.string.cd_master_toggle),
                                tint = if (state.masterEnabled) ElectricCyan else TextMuted,
                                modifier = Modifier.size(18.dp)
                            )
                            Switch(
                                checked = state.masterEnabled,
                                onCheckedChange = { onToggleMaster() },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = StudioObsidian,
                                    checkedTrackColor = ElectricCyan,
                                    uncheckedThumbColor = TextSecondary,
                                    uncheckedTrackColor = Color(0xFF1D2638)
                                )
                            )
                        }
                    }
                }

                // Live Spectrum Analyzer + VU Bars
                StudioSpectrumAnalyzer(
                    bars = telemetry.spectrumBars,
                    inputRms = telemetry.inputRms,
                    outputRms = telemetry.outputRms,
                    masterEnabled = state.masterEnabled,
                    isPlaying = telemetry.isPlaying
                )

                // Audition Transport + Audio Source Strip
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Play / Pause DSP Engine Button
                    Surface(
                        shape = CircleShape,
                        color = if (telemetry.isPlaying) WarmAmber else ElectricCyan,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onTogglePlay)
                            .testTag("studio_play_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (isDecodingFile) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(22.dp),
                                    color = StudioObsidian,
                                    strokeWidth = 2.5.dp
                                )
                            } else {
                                Icon(
                                    imageVector = if (telemetry.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = stringResource(R.string.cd_play_pause),
                                    tint = StudioObsidian,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                        }
                    }

                    // Horizontal Source Selector Chips
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AudioSourceMode.entries.forEach { mode ->
                            val selected = telemetry.sourceMode == mode
                            val icon = when (mode) {
                                AudioSourceMode.SYNTH_VOCAL -> Icons.Rounded.GraphicEq
                                AudioSourceMode.SYNTH_AMBIENT -> Icons.AutoMirrored.Rounded.QueueMusic
                                AudioSourceMode.SYNTH_GROOVE -> Icons.Rounded.GraphicEq
                                AudioSourceMode.SYNTH_RHODES -> Icons.AutoMirrored.Rounded.QueueMusic
                                AudioSourceMode.LOCAL_FILE -> Icons.Rounded.AudioFile
                                AudioSourceMode.MIC_LIVE -> Icons.Rounded.Mic
                            }
                            val labelText = if (mode == AudioSourceMode.LOCAL_FILE && telemetry.loadedFileName != null) {
                                telemetry.loadedFileName!!
                            } else mode.label

                            FilterChip(
                                selected = selected,
                                onClick = { onSelectSource(mode) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = {
                                    Text(
                                        text = labelText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                },
                                modifier = Modifier.testTag("source_${mode.name.lowercase()}"),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = EmeraldSignal.copy(alpha = 0.2f),
                                    selectedLabelColor = EmeraldSignal,
                                    selectedLeadingIconColor = EmeraldSignal,
                                    containerColor = Color(0xCC111722),
                                    labelColor = TextSecondary,
                                    iconColor = TextMuted
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = selected,
                                    borderColor = StudioBorder,
                                    selectedBorderColor = EmeraldSignal
                                )
                            )
                        }
                    }
                }

                if (telemetry.sourceMode == AudioSourceMode.LOCAL_FILE && telemetry.loadedFileName != null) {
                    LinearProgressIndicator(
                        progress = { telemetry.playbackProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp)),
                        color = EmeraldSignal,
                        trackColor = Color(0xFF1A2232)
                    )
                }
            }
        }
    }
}
