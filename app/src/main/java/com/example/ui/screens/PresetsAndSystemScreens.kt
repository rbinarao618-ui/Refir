package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddToHomeScreen
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.audio.model.EffectChainState
import com.example.audio.model.PresetCatalog
import com.example.audio.system.SystemFxStatus
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldSignal
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarmAmber

@Composable
fun PresetsScreen(
    state: EffectChainState,
    onApplyPreset: (String) -> Unit,
    onResetClean: () -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Instant FX Rigs",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Tap any rig to hot-swap the entire DSP rack in real time",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextMuted
                    )
                }
                OutlinedButton(
                    onClick = onResetClean,
                    modifier = Modifier.testTag("reset_clean_button"),
                    border = BorderStroke(1.dp, StudioBorder)
                ) {
                    Text("Flat Clean", style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        items(PresetCatalog.presets, key = { it.id }) { preset ->
            val isActive = state.activePresetId == preset.id && state.masterEnabled
            val tagColor = when (preset.accentTag) {
                "LO-Q", "CRUSH", "TAPE" -> WarmAmber
                "VOCAL", "MOD" -> NeonViolet
                else -> ElectricCyan
            }
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onApplyPreset(preset.id) }
                    .testTag("preset_${preset.id}"),
                shape = MaterialTheme.shapes.medium,
                color = if (isActive) StudioSurfaceElevated else StudioSurface,
                border = BorderStroke(if (isActive) 1.5.dp else 1.dp, if (isActive) tagColor else StudioBorder)
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = tagColor.copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = preset.accentTag,
                            style = MaterialTheme.typography.labelLarge,
                            color = tagColor,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = preset.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = preset.subtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                    }
                    if (isActive) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = "Active preset",
                            tint = tagColor,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SystemAccessScreen(
    state: EffectChainState,
    systemStatus: SystemFxStatus,
    onToggleGlobalMixFx: (Boolean) -> Unit,
    onTogglePersistentNotification: (Boolean) -> Unit,
    onRequestQuickSettingsTile: () -> Unit,
    tileStatusMessage: String?,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Quick Accessibility Toggle Setup
        item {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = StudioSurfaceElevated,
                border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Bolt,
                            contentDescription = null,
                            tint = ElectricCyan
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "Quick Toggle While Listening",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Text(
                        text = "Toggle all effects ON/OFF instantly from anywhere on Android—no Screen Recording needed.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )

                    // 1. Quick Settings Tile Installer
                    Button(
                        onClick = onRequestQuickSettingsTile,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("add_qs_tile_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ElectricCyan,
                            contentColor = Color(0xFF06090F)
                        )
                    ) {
                        Icon(Icons.Rounded.AddToHomeScreen, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Add Quick Settings Shade Tile", style = MaterialTheme.typography.titleMedium)
                    }

                    if (!tileStatusMessage.isNullOrBlank()) {
                        Text(
                            text = tileStatusMessage,
                            style = MaterialTheme.typography.bodyMedium,
                            color = EmeraldSignal
                        )
                    }

                    // 2. Persistent Notification Toggle
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = StudioSurface,
                        border = BorderStroke(1.dp, StudioBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.NotificationsActive,
                                contentDescription = null,
                                tint = WarmAmber
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Shade Toggle Notification",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Pin Bypass & Next Preset buttons in your notification shade",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextMuted
                                )
                            }
                            Switch(
                                checked = state.persistentToggleNotification,
                                onCheckedChange = onTogglePersistentNotification,
                                modifier = Modifier.testTag("persistent_notif_switch"),
                                colors = SwitchDefaults.colors(checkedTrackColor = WarmAmber)
                            )
                        }
                    }
                }
            }
        }

        // Global System AudioEffect Pipeline (No Screen Recording)
        item {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = StudioSurface,
                border = BorderStroke(1.dp, StudioBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Security,
                            contentDescription = null,
                            tint = EmeraldSignal
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Global System FX (Zero Screen Recording)",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = systemStatus.statusDetail,
                                style = MaterialTheme.typography.bodyMedium,
                                color = EmeraldSignal
                            )
                        }
                        Switch(
                            checked = state.globalSystemFxEnabled,
                            onCheckedChange = onToggleGlobalMixFx,
                            modifier = Modifier.testTag("global_system_fx_switch"),
                            colors = SwitchDefaults.colors(checkedTrackColor = EmeraldSignal)
                        )
                    }

                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Hardware AudioEffect Capabilities",
                        style = MaterialTheme.typography.labelLarge,
                        color = TextSecondary
                    )
                    CapabilityRow("Global Mix / Media Sessions", "${systemStatus.activeSessionIds.size} attached", systemStatus.activeSessionIds.isNotEmpty())
                    CapabilityRow("System Reverb (Env/Preset)", if (systemStatus.reverbAvailable) "Hardware Ready" else "Studio DSP Only", systemStatus.reverbAvailable)
                    CapabilityRow("DynamicsProcessing 10-Band EQ", if (systemStatus.dynamicsProcessingAvailable) "API 28+ Active" else "Standard EQ", systemStatus.eqAvailable)
                    CapabilityRow("Hardware BassBoost & Virtualizer", if (systemStatus.bassBoostAvailable || systemStatus.virtualizerAvailable) "Supported" else "Studio DSP Only", systemStatus.bassBoostAvailable || systemStatus.virtualizerAvailable)

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFF0A101A),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Tune,
                                contentDescription = null,
                                tint = ElectricCyan,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "System Mode routes Reverb, Bass, Spatializer, and Spectral Bitrate Shaping directly through Android's AudioEffect HAL without MediaProjection. For full PCM Autotune, Bitrate Crusher, Phaser, and Vinyl, play any audio file or live synth/mic in the Studio Source bar above.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextMuted
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CapabilityRow(label: String, value: String, supported: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge,
            color = if (supported) EmeraldSignal else TextMuted
        )
    }
}
