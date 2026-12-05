package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.CellTower
import androidx.compose.material.icons.rounded.DiscFull
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.SpatialAudioOff
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SurroundSound
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material.icons.rounded.Whatshot
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.audio.dsp.EngineTelemetry
import com.example.audio.model.AutotuneState
import com.example.audio.model.EffectChainState
import com.example.audio.model.ModEffectMode
import com.example.audio.model.MusicalScale
import com.example.audio.model.ReverbPresetType
import com.example.audio.model.ToneFilterMode
import com.example.audio.model.TremoloWave
import com.example.ui.components.EffectRackModuleCard
import com.example.ui.components.RackChipSelector
import com.example.ui.components.RackParameterSlider
import com.example.ui.theme.CrimsonClip
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldSignal
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarmAmber
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RackScreen(
    state: EffectChainState,
    telemetry: EngineTelemetry,
    onUpdateState: ((EffectChainState) -> EffectChainState) -> Unit,
    modifier: Modifier = Modifier
) {
    var expandedId by rememberSaveable { mutableStateOf("reverb") }
    fun toggleExpand(id: String) {
        expandedId = if (expandedId == id) "" else id
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. REVERB
        item(key = "reverb") {
            val revUnlimited = state.reverb.unlimitedRoom
            EffectRackModuleCard(
                title = "Studio Reverb",
                subtitle = if (revUnlimited) {
                    "Unlimited Room ∞ • Wet ${(state.reverb.wetMix * 100).roundToInt()}%"
                } else {
                    "${state.reverb.preset.label} • Wet ${(state.reverb.wetMix * 100).roundToInt()}%"
                },
                badgeText = if (revUnlimited) "∞ UNLIMITED" else state.reverb.preset.name,
                icon = Icons.Rounded.SurroundSound,
                accentColor = ElectricCyan,
                enabled = state.reverb.enabled,
                expanded = expandedId == "reverb",
                masterEnabled = state.masterEnabled,
                testTagPrefix = "reverb",
                onToggleEnabled = { on -> onUpdateState { it.copy(reverb = it.reverb.copy(enabled = on)) } },
                onToggleExpand = { toggleExpand("reverb") }
            ) {
                RackChipSelector(
                    label = "Space Acoustic",
                    options = ReverbPresetType.entries,
                    selected = state.reverb.preset,
                    accentColor = ElectricCyan,
                    labelProvider = { it.label },
                    onSelect = { preset ->
                        onUpdateState {
                            it.copy(
                                reverb = it.reverb.copy(
                                    enabled = true,
                                    preset = preset,
                                    roomSize = preset.size,
                                    damping = preset.damp,
                                    preDelayMs = preset.preDelayMs,
                                    unlimitedRoom = preset == ReverbPresetType.UNLIMITED
                                )
                            )
                        }
                    }
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Unlimited Room (∞ Decay)",
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (revUnlimited) ElectricCyan else TextSecondary
                        )
                        Text(
                            text = "Expands chamber tanks 2.7x with infinite feedback sustain",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }
                    Switch(
                        checked = revUnlimited,
                        onCheckedChange = { on ->
                            onUpdateState {
                                it.copy(
                                    reverb = it.reverb.copy(
                                        enabled = true,
                                        unlimitedRoom = on,
                                        preset = if (on) ReverbPresetType.UNLIMITED else it.reverb.preset
                                    )
                                )
                            }
                        },
                        modifier = Modifier.testTag("reverb_unlimited_switch"),
                        colors = SwitchDefaults.colors(checkedTrackColor = ElectricCyan)
                    )
                }
                RackParameterSlider(
                    label = if (revUnlimited) "Unlimited Chamber Depth" else "Room Size",
                    valueText = if (revUnlimited) "∞ (${(state.reverb.roomSize * 100).roundToInt()}%)" else "${(state.reverb.roomSize * 100).roundToInt()}%",
                    value = state.reverb.roomSize,
                    accentColor = ElectricCyan,
                    testTag = "reverb_size_slider",
                    onValueChange = { v -> onUpdateState { it.copy(reverb = it.reverb.copy(roomSize = v)) } }
                )
                RackParameterSlider(
                    label = "Wet / Dry Mix",
                    valueText = "${(state.reverb.wetMix * 100).roundToInt()}%",
                    value = state.reverb.wetMix,
                    accentColor = ElectricCyan,
                    testTag = "reverb_wet_slider",
                    onValueChange = { v -> onUpdateState { it.copy(reverb = it.reverb.copy(wetMix = v)) } }
                )
                RackParameterSlider(
                    label = "High-Freq Damping",
                    valueText = "${(state.reverb.damping * 100).roundToInt()}%",
                    value = state.reverb.damping,
                    accentColor = ElectricCyan,
                    testTag = "reverb_damp_slider",
                    onValueChange = { v -> onUpdateState { it.copy(reverb = it.reverb.copy(damping = v)) } }
                )
                RackParameterSlider(
                    label = "Pre-Delay",
                    valueText = "${state.reverb.preDelayMs.roundToInt()} ms",
                    value = state.reverb.preDelayMs,
                    valueRange = 0f..250f,
                    accentColor = ElectricCyan,
                    testTag = "reverb_predelay_slider",
                    onValueChange = { v -> onUpdateState { it.copy(reverb = it.reverb.copy(preDelayMs = v)) } }
                )
            }
        }

        // 2. AUTOTUNE
        item(key = "autotune") {
            val pitchBadge = if (state.autotune.enabled && telemetry.detectedHz > 0f) {
                "${telemetry.detectedNote} (${telemetry.detectedHz.roundToInt()}Hz)"
            } else {
                "${state.autotune.rootNoteName} ${state.autotune.scale.label}"
            }
            EffectRackModuleCard(
                title = "Autotune Pitch Snap",
                subtitle = "${state.autotune.rootNoteName} ${state.autotune.scale.label} • Speed ${(state.autotune.retuneSpeed * 100).roundToInt()}%",
                badgeText = pitchBadge,
                icon = Icons.Rounded.AutoFixHigh,
                accentColor = NeonViolet,
                enabled = state.autotune.enabled,
                expanded = expandedId == "autotune",
                masterEnabled = state.masterEnabled,
                testTagPrefix = "autotune",
                onToggleEnabled = { on -> onUpdateState { it.copy(autotune = it.autotune.copy(enabled = on)) } },
                onToggleExpand = { toggleExpand("autotune") }
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFF1A1230),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Detected Note: ${telemetry.detectedNote}",
                            style = MaterialTheme.typography.labelLarge,
                            color = NeonViolet
                        )
                        Text(
                            text = if (telemetry.detectedHz > 0f) {
                                "${telemetry.detectedHz.roundToInt()} -> ${telemetry.targetHz.roundToInt()} Hz"
                            } else "Waiting for pitch...",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }
                }
                RackChipSelector(
                    label = "Musical Scale",
                    options = MusicalScale.entries,
                    selected = state.autotune.scale,
                    accentColor = NeonViolet,
                    labelProvider = { it.label },
                    onSelect = { sc -> onUpdateState { it.copy(autotune = it.autotune.copy(scale = sc)) } }
                )
                RackChipSelector(
                    label = "Root Key",
                    options = (0..11).toList(),
                    selected = state.autotune.rootNote,
                    accentColor = NeonViolet,
                    labelProvider = { AutotuneState.NOTE_NAMES[it] },
                    onSelect = { note -> onUpdateState { it.copy(autotune = it.autotune.copy(rootNote = note)) } }
                )
                RackParameterSlider(
                    label = "Retune Speed (Natural -> Hard Snap)",
                    valueText = "${(state.autotune.retuneSpeed * 100).roundToInt()}%",
                    value = state.autotune.retuneSpeed,
                    accentColor = NeonViolet,
                    testTag = "autotune_speed_slider",
                    onValueChange = { v -> onUpdateState { it.copy(autotune = it.autotune.copy(retuneSpeed = v)) } }
                )
                RackParameterSlider(
                    label = "Autotune Mix",
                    valueText = "${(state.autotune.mix * 100).roundToInt()}%",
                    value = state.autotune.mix,
                    accentColor = NeonViolet,
                    testTag = "autotune_mix_slider",
                    onValueChange = { v -> onUpdateState { it.copy(autotune = it.autotune.copy(mix = v)) } }
                )
            }
        }

        // 3. LOW QUALITY / BITRATE CRUSHER (4 - 320 kbps)
        item(key = "low_quality") {
            val lq = state.lowQuality
            EffectRackModuleCard(
                title = "Low Quality / Bitrate Crusher",
                subtitle = "${lq.targetBitrateKbps} kbps • ${lq.sampleRateHz} Hz • ${lq.bitDepth}-bit",
                badgeText = "${lq.targetBitrateKbps} kbps",
                icon = Icons.Rounded.CellTower,
                accentColor = WarmAmber,
                enabled = lq.enabled,
                expanded = expandedId == "low_quality",
                masterEnabled = state.masterEnabled,
                testTagPrefix = "low_quality",
                onToggleEnabled = { on -> onUpdateState { it.copy(lowQuality = it.lowQuality.copy(enabled = on)) } },
                onToggleExpand = { toggleExpand("low_quality") }
            ) {
                RackParameterSlider(
                    label = "Target Bitrate",
                    valueText = "${lq.targetBitrateKbps} kbps",
                    value = lq.targetBitrateKbps.toFloat(),
                    valueRange = 4f..320f,
                    accentColor = WarmAmber,
                    testTag = "lq_bitrate_slider",
                    onValueChange = { v ->
                        onUpdateState { it.copy(lowQuality = it.lowQuality.withBitrate(v.roundToInt())) }
                    }
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(4, 8, 16, 32, 64, 128, 320).forEach { kbps ->
                        val selected = lq.targetBitrateKbps == kbps
                        FilterChip(
                            selected = selected,
                            onClick = {
                                onUpdateState {
                                    it.copy(
                                        lowQuality = it.lowQuality.copy(enabled = true, linkParamsToBitrate = true)
                                            .withBitrate(kbps)
                                    )
                                }
                            },
                            label = { Text("$kbps kbps", style = MaterialTheme.typography.labelLarge) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = WarmAmber.copy(alpha = 0.22f),
                                selectedLabelColor = WarmAmber,
                                containerColor = StudioSurface,
                                labelColor = TextSecondary
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = selected,
                                borderColor = StudioBorder,
                                selectedBorderColor = WarmAmber
                            )
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Auto-Link Sample Rate, Bit Depth & Grit",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                    Switch(
                        checked = lq.linkParamsToBitrate,
                        onCheckedChange = { linked ->
                            onUpdateState {
                                val updated = it.lowQuality.copy(linkParamsToBitrate = linked)
                                it.copy(
                                    lowQuality = if (linked) updated.withBitrate(updated.targetBitrateKbps) else updated
                                )
                            }
                        },
                        colors = SwitchDefaults.colors(checkedTrackColor = WarmAmber)
                    )
                }
                RackParameterSlider(
                    label = "Sample Rate Downsample",
                    valueText = "${lq.sampleRateHz} Hz",
                    value = lq.sampleRateHz.toFloat(),
                    valueRange = 2400f..44100f,
                    accentColor = WarmAmber,
                    testTag = "lq_samplerate_slider",
                    onValueChange = { v ->
                        onUpdateState {
                            it.copy(lowQuality = it.lowQuality.copy(linkParamsToBitrate = false, sampleRateHz = v.roundToInt()))
                        }
                    }
                )
                RackParameterSlider(
                    label = "Bit Depth Quantization",
                    valueText = "${lq.bitDepth}-bit",
                    value = lq.bitDepth.toFloat(),
                    valueRange = 2f..16f,
                    accentColor = WarmAmber,
                    testTag = "lq_bitdepth_slider",
                    onValueChange = { v ->
                        onUpdateState {
                            it.copy(lowQuality = it.lowQuality.copy(linkParamsToBitrate = false, bitDepth = v.roundToInt()))
                        }
                    }
                )
                RackParameterSlider(
                    label = "Codec Compression Artifacts",
                    valueText = "${(lq.codecArtifacts * 100).roundToInt()}%",
                    value = lq.codecArtifacts,
                    accentColor = WarmAmber,
                    testTag = "lq_artifacts_slider",
                    onValueChange = { v ->
                        onUpdateState {
                            it.copy(lowQuality = it.lowQuality.copy(linkParamsToBitrate = false, codecArtifacts = v))
                        }
                    }
                )
            }
        }

        // 4. PHASER
        item(key = "phaser") {
            EffectRackModuleCard(
                title = "Stereo Phaser",
                subtitle = "${state.phaser.stages}-Stage All-Pass • ${String.format("%.2f", state.phaser.rateHz)} Hz",
                badgeText = "${state.phaser.stages}-STAGE",
                icon = Icons.Rounded.Waves,
                accentColor = ElectricCyan,
                enabled = state.phaser.enabled,
                expanded = expandedId == "phaser",
                masterEnabled = state.masterEnabled,
                testTagPrefix = "phaser",
                onToggleEnabled = { on -> onUpdateState { it.copy(phaser = it.phaser.copy(enabled = on)) } },
                onToggleExpand = { toggleExpand("phaser") }
            ) {
                RackChipSelector(
                    label = "All-Pass Stages",
                    options = listOf(4, 6, 8),
                    selected = state.phaser.stages,
                    accentColor = ElectricCyan,
                    labelProvider = { "$it Stages" },
                    onSelect = { s -> onUpdateState { it.copy(phaser = it.phaser.copy(stages = s)) } }
                )
                RackParameterSlider(
                    label = "Sweep Rate",
                    valueText = "${String.format("%.2f", state.phaser.rateHz)} Hz",
                    value = state.phaser.rateHz,
                    valueRange = 0.08f..8.0f,
                    accentColor = ElectricCyan,
                    testTag = "phaser_rate_slider",
                    onValueChange = { v -> onUpdateState { it.copy(phaser = it.phaser.copy(rateHz = v)) } }
                )
                RackParameterSlider(
                    label = "Notch Sweep Depth",
                    valueText = "${(state.phaser.depth * 100).roundToInt()}%",
                    value = state.phaser.depth,
                    accentColor = ElectricCyan,
                    testTag = "phaser_depth_slider",
                    onValueChange = { v -> onUpdateState { it.copy(phaser = it.phaser.copy(depth = v)) } }
                )
                RackParameterSlider(
                    label = "Resonance Feedback",
                    valueText = "${(state.phaser.feedback * 100).roundToInt()}%",
                    value = state.phaser.feedback,
                    valueRange = 0f..0.88f,
                    accentColor = ElectricCyan,
                    testTag = "phaser_feedback_slider",
                    onValueChange = { v -> onUpdateState { it.copy(phaser = it.phaser.copy(feedback = v)) } }
                )
                RackParameterSlider(
                    label = "Phaser Mix",
                    valueText = "${(state.phaser.mix * 100).roundToInt()}%",
                    value = state.phaser.mix,
                    accentColor = ElectricCyan,
                    testTag = "phaser_mix_slider",
                    onValueChange = { v -> onUpdateState { it.copy(phaser = it.phaser.copy(mix = v)) } }
                )
            }
        }

        // 5. PING-PONG DELAY
        item(key = "delay") {
            EffectRackModuleCard(
                title = "Ping-Pong Echo Delay",
                subtitle = "${state.delay.timeMs.roundToInt()} ms • Feedback ${(state.delay.feedback * 100).roundToInt()}%",
                badgeText = if (state.delay.pingPong) "PING-PONG" else "STEREO",
                icon = Icons.Rounded.Repeat,
                accentColor = EmeraldSignal,
                enabled = state.delay.enabled,
                expanded = expandedId == "delay",
                masterEnabled = state.masterEnabled,
                testTagPrefix = "delay",
                onToggleEnabled = { on -> onUpdateState { it.copy(delay = it.delay.copy(enabled = on)) } },
                onToggleExpand = { toggleExpand("delay") }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Stereo Ping-Pong Bounce", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                    Switch(
                        checked = state.delay.pingPong,
                        onCheckedChange = { pp -> onUpdateState { it.copy(delay = it.delay.copy(pingPong = pp)) } },
                        colors = SwitchDefaults.colors(checkedTrackColor = EmeraldSignal)
                    )
                }
                RackParameterSlider(
                    label = "Delay Time",
                    valueText = "${state.delay.timeMs.roundToInt()} ms",
                    value = state.delay.timeMs,
                    valueRange = 50f..900f,
                    accentColor = EmeraldSignal,
                    testTag = "delay_time_slider",
                    onValueChange = { v -> onUpdateState { it.copy(delay = it.delay.copy(timeMs = v)) } }
                )
                RackParameterSlider(
                    label = "Feedback Repeats",
                    valueText = "${(state.delay.feedback * 100).roundToInt()}%",
                    value = state.delay.feedback,
                    valueRange = 0f..0.85f,
                    accentColor = EmeraldSignal,
                    testTag = "delay_fb_slider",
                    onValueChange = { v -> onUpdateState { it.copy(delay = it.delay.copy(feedback = v)) } }
                )
                RackParameterSlider(
                    label = "Echo Mix",
                    valueText = "${(state.delay.mix * 100).roundToInt()}%",
                    value = state.delay.mix,
                    accentColor = EmeraldSignal,
                    testTag = "delay_mix_slider",
                    onValueChange = { v -> onUpdateState { it.copy(delay = it.delay.copy(mix = v)) } }
                )
            }
        }

        // 6. CHORUS / JET FLANGER
        item(key = "chorus_flanger") {
            EffectRackModuleCard(
                title = "Chorus & Jet Flanger",
                subtitle = "${state.chorusFlanger.mode.label} • ${String.format("%.2f", state.chorusFlanger.rateHz)} Hz",
                badgeText = state.chorusFlanger.mode.name,
                icon = Icons.Rounded.BlurOn,
                accentColor = NeonViolet,
                enabled = state.chorusFlanger.enabled,
                expanded = expandedId == "chorus_flanger",
                masterEnabled = state.masterEnabled,
                testTagPrefix = "mod_delay",
                onToggleEnabled = { on -> onUpdateState { it.copy(chorusFlanger = it.chorusFlanger.copy(enabled = on)) } },
                onToggleExpand = { toggleExpand("chorus_flanger") }
            ) {
                RackChipSelector(
                    label = "Modulation Engine",
                    options = ModEffectMode.entries,
                    selected = state.chorusFlanger.mode,
                    accentColor = NeonViolet,
                    labelProvider = { it.label },
                    onSelect = { m -> onUpdateState { it.copy(chorusFlanger = it.chorusFlanger.copy(mode = m)) } }
                )
                RackParameterSlider(
                    label = "LFO Rate",
                    valueText = "${String.format("%.2f", state.chorusFlanger.rateHz)} Hz",
                    value = state.chorusFlanger.rateHz,
                    valueRange = 0.08f..6.0f,
                    accentColor = NeonViolet,
                    testTag = "mod_rate_slider",
                    onValueChange = { v -> onUpdateState { it.copy(chorusFlanger = it.chorusFlanger.copy(rateHz = v)) } }
                )
                RackParameterSlider(
                    label = "Modulation Depth",
                    valueText = "${(state.chorusFlanger.depth * 100).roundToInt()}%",
                    value = state.chorusFlanger.depth,
                    accentColor = NeonViolet,
                    testTag = "mod_depth_slider",
                    onValueChange = { v -> onUpdateState { it.copy(chorusFlanger = it.chorusFlanger.copy(depth = v)) } }
                )
                RackParameterSlider(
                    label = "Flanger Feedback",
                    valueText = "${(state.chorusFlanger.feedback * 100).roundToInt()}%",
                    value = state.chorusFlanger.feedback,
                    valueRange = 0f..0.85f,
                    accentColor = NeonViolet,
                    testTag = "mod_fb_slider",
                    onValueChange = { v -> onUpdateState { it.copy(chorusFlanger = it.chorusFlanger.copy(feedback = v)) } }
                )
                RackParameterSlider(
                    label = "Wet Mix",
                    valueText = "${(state.chorusFlanger.mix * 100).roundToInt()}%",
                    value = state.chorusFlanger.mix,
                    accentColor = NeonViolet,
                    testTag = "mod_mix_slider",
                    onValueChange = { v -> onUpdateState { it.copy(chorusFlanger = it.chorusFlanger.copy(mix = v)) } }
                )
            }
        }

        // 7. SUB BASS & 8D SPATIAL ORBIT
        item(key = "bass_spatial") {
            val bassSpaceActive = state.bassAndSpace.bassEnabled || state.bassAndSpace.spatialEnabled || state.bassAndSpace.autoOrbit8D
            EffectRackModuleCard(
                title = "Sub Bass & 8D Orbit",
                subtitle = buildString {
                    if (state.bassAndSpace.bassEnabled) append("Sub ${(state.bassAndSpace.bassStrength * 100).roundToInt()}%")
                    else append("Bass Flat")
                    append(" • ")
                    if (state.bassAndSpace.autoOrbit8D) append("8D Orbit Active")
                    else if (state.bassAndSpace.spatialEnabled) append("3D Wide")
                    else append("Stereo Normal")
                },
                badgeText = if (state.bassAndSpace.autoOrbit8D) "8D + SUB" else "SPACE",
                icon = Icons.Rounded.SpatialAudioOff,
                accentColor = ElectricCyan,
                enabled = bassSpaceActive,
                expanded = expandedId == "bass_spatial",
                masterEnabled = state.masterEnabled,
                testTagPrefix = "bass_spatial",
                onToggleEnabled = { on ->
                    onUpdateState {
                        it.copy(
                            bassAndSpace = it.bassAndSpace.copy(
                                bassEnabled = on,
                                spatialEnabled = on
                            )
                        )
                    }
                },
                onToggleExpand = { toggleExpand("bass_spatial") }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Sub-Bass Punch", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                    Switch(
                        checked = state.bassAndSpace.bassEnabled,
                        onCheckedChange = { on -> onUpdateState { it.copy(bassAndSpace = it.bassAndSpace.copy(bassEnabled = on)) } },
                        colors = SwitchDefaults.colors(checkedTrackColor = ElectricCyan)
                    )
                }
                RackParameterSlider(
                    label = "Bass Boost Strength",
                    valueText = "${(state.bassAndSpace.bassStrength * 100).roundToInt()}%",
                    value = state.bassAndSpace.bassStrength,
                    accentColor = ElectricCyan,
                    testTag = "bass_strength_slider",
                    onValueChange = { v -> onUpdateState { it.copy(bassAndSpace = it.bassAndSpace.copy(bassStrength = v, bassEnabled = true)) } }
                )
                RackParameterSlider(
                    label = "Sub Crossover Frequency",
                    valueText = "${state.bassAndSpace.bassFreqHz.roundToInt()} Hz",
                    value = state.bassAndSpace.bassFreqHz,
                    valueRange = 45f..130f,
                    accentColor = ElectricCyan,
                    testTag = "bass_freq_slider",
                    onValueChange = { v -> onUpdateState { it.copy(bassAndSpace = it.bassAndSpace.copy(bassFreqHz = v)) } }
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("3D Haas Stereo Widener", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                    Switch(
                        checked = state.bassAndSpace.spatialEnabled,
                        onCheckedChange = { on -> onUpdateState { it.copy(bassAndSpace = it.bassAndSpace.copy(spatialEnabled = on)) } },
                        colors = SwitchDefaults.colors(checkedTrackColor = ElectricCyan)
                    )
                }
                RackParameterSlider(
                    label = "Stereo Width",
                    valueText = "${(state.bassAndSpace.spatialWidth * 100).roundToInt()}%",
                    value = state.bassAndSpace.spatialWidth,
                    accentColor = ElectricCyan,
                    testTag = "spatial_width_slider",
                    onValueChange = { v -> onUpdateState { it.copy(bassAndSpace = it.bassAndSpace.copy(spatialWidth = v, spatialEnabled = true)) } }
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("8D 360° Head Orbit Auto-Pan", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                    Switch(
                        checked = state.bassAndSpace.autoOrbit8D,
                        onCheckedChange = { on -> onUpdateState { it.copy(bassAndSpace = it.bassAndSpace.copy(autoOrbit8D = on)) } },
                        colors = SwitchDefaults.colors(checkedTrackColor = ElectricCyan)
                    )
                }
                if (state.bassAndSpace.autoOrbit8D) {
                    RackParameterSlider(
                        label = "Orbit Speed",
                        valueText = "${String.format("%.2f", state.bassAndSpace.orbitRateHz)} Hz",
                        value = state.bassAndSpace.orbitRateHz,
                        valueRange = 0.06f..0.9f,
                        accentColor = ElectricCyan,
                        testTag = "orbit_rate_slider",
                        onValueChange = { v -> onUpdateState { it.copy(bassAndSpace = it.bassAndSpace.copy(orbitRateHz = v)) } }
                    )
                }
            }
        }

        // 8. TUBE OVERDRIVE / SATURATION
        item(key = "overdrive") {
            EffectRackModuleCard(
                title = "Analog Tube Overdrive",
                subtitle = "Warm Saturation • Drive ${(state.driveAndLoFi.drive * 100).roundToInt()}%",
                badgeText = "WARMTH",
                icon = Icons.Rounded.Whatshot,
                accentColor = CrimsonClip,
                enabled = state.driveAndLoFi.overdriveEnabled,
                expanded = expandedId == "overdrive",
                masterEnabled = state.masterEnabled,
                testTagPrefix = "overdrive",
                onToggleEnabled = { on -> onUpdateState { it.copy(driveAndLoFi = it.driveAndLoFi.copy(overdriveEnabled = on)) } },
                onToggleExpand = { toggleExpand("overdrive") }
            ) {
                RackParameterSlider(
                    label = "Tube Drive",
                    valueText = "${(state.driveAndLoFi.drive * 100).roundToInt()}%",
                    value = state.driveAndLoFi.drive,
                    accentColor = CrimsonClip,
                    testTag = "drive_amount_slider",
                    onValueChange = { v -> onUpdateState { it.copy(driveAndLoFi = it.driveAndLoFi.copy(drive = v)) } }
                )
                RackParameterSlider(
                    label = "Tone Brightness",
                    valueText = "${(state.driveAndLoFi.tone * 100).roundToInt()}%",
                    value = state.driveAndLoFi.tone,
                    accentColor = CrimsonClip,
                    testTag = "drive_tone_slider",
                    onValueChange = { v -> onUpdateState { it.copy(driveAndLoFi = it.driveAndLoFi.copy(tone = v)) } }
                )
            }
        }

        // 9. TONE / MEGAPHONE / UNDERWATER FILTER
        item(key = "tone_filter") {
            EffectRackModuleCard(
                title = "Character Tone Filter",
                subtitle = state.driveAndLoFi.filterMode.label,
                badgeText = "EQ-FX",
                icon = Icons.Rounded.Hearing,
                accentColor = WarmAmber,
                enabled = state.driveAndLoFi.filterEnabled,
                expanded = expandedId == "tone_filter",
                masterEnabled = state.masterEnabled,
                testTagPrefix = "tone_filter",
                onToggleEnabled = { on -> onUpdateState { it.copy(driveAndLoFi = it.driveAndLoFi.copy(filterEnabled = on)) } },
                onToggleExpand = { toggleExpand("tone_filter") }
            ) {
                RackChipSelector(
                    label = "Filter Character",
                    options = ToneFilterMode.entries,
                    selected = state.driveAndLoFi.filterMode,
                    accentColor = WarmAmber,
                    labelProvider = { it.label },
                    onSelect = { m -> onUpdateState { it.copy(driveAndLoFi = it.driveAndLoFi.copy(filterMode = m, filterEnabled = true)) } }
                )
                RackParameterSlider(
                    label = "Resonance Peak",
                    valueText = "${(state.driveAndLoFi.filterResonance * 100).roundToInt()}%",
                    value = state.driveAndLoFi.filterResonance,
                    accentColor = WarmAmber,
                    testTag = "filter_res_slider",
                    onValueChange = { v -> onUpdateState { it.copy(driveAndLoFi = it.driveAndLoFi.copy(filterResonance = v)) } }
                )
            }
        }

        // 10. VINYL CRACKLE & TAPE WOW
        item(key = "vinyl") {
            EffectRackModuleCard(
                title = "Vinyl Crackle & Tape Wow",
                subtitle = "Crackle ${(state.driveAndLoFi.vinylCrackle * 100).roundToInt()}% • Flutter ${(state.driveAndLoFi.tapeWow * 100).roundToInt()}%",
                badgeText = "ANALOG",
                icon = Icons.Rounded.DiscFull,
                accentColor = WarmAmber,
                enabled = state.driveAndLoFi.vinylEnabled,
                expanded = expandedId == "vinyl",
                masterEnabled = state.masterEnabled,
                testTagPrefix = "vinyl",
                onToggleEnabled = { on -> onUpdateState { it.copy(driveAndLoFi = it.driveAndLoFi.copy(vinylEnabled = on)) } },
                onToggleExpand = { toggleExpand("vinyl") }
            ) {
                RackParameterSlider(
                    label = "Vinyl Dust & Crackle",
                    valueText = "${(state.driveAndLoFi.vinylCrackle * 100).roundToInt()}%",
                    value = state.driveAndLoFi.vinylCrackle,
                    accentColor = WarmAmber,
                    testTag = "vinyl_crackle_slider",
                    onValueChange = { v -> onUpdateState { it.copy(driveAndLoFi = it.driveAndLoFi.copy(vinylCrackle = v)) } }
                )
                RackParameterSlider(
                    label = "Tape Pitch Wow & Flutter",
                    valueText = "${(state.driveAndLoFi.tapeWow * 100).roundToInt()}%",
                    value = state.driveAndLoFi.tapeWow,
                    accentColor = WarmAmber,
                    testTag = "vinyl_wow_slider",
                    onValueChange = { v -> onUpdateState { it.copy(driveAndLoFi = it.driveAndLoFi.copy(tapeWow = v)) } }
                )
            }
        }

        // 11. TREMOLO & GATE CHOPPER
        item(key = "tremolo") {
            EffectRackModuleCard(
                title = "Tremolo & Gate Chopper",
                subtitle = "${state.driveAndLoFi.tremoloWave.label} • ${String.format("%.1f", state.driveAndLoFi.tremoloRateHz)} Hz",
                badgeText = "PULSE",
                icon = Icons.Rounded.GraphicEq,
                accentColor = EmeraldSignal,
                enabled = state.driveAndLoFi.tremoloEnabled,
                expanded = expandedId == "tremolo",
                masterEnabled = state.masterEnabled,
                testTagPrefix = "tremolo",
                onToggleEnabled = { on -> onUpdateState { it.copy(driveAndLoFi = it.driveAndLoFi.copy(tremoloEnabled = on)) } },
                onToggleExpand = { toggleExpand("tremolo") }
            ) {
                RackChipSelector(
                    label = "Modulation Shape",
                    options = TremoloWave.entries,
                    selected = state.driveAndLoFi.tremoloWave,
                    accentColor = EmeraldSignal,
                    labelProvider = { it.label },
                    onSelect = { w -> onUpdateState { it.copy(driveAndLoFi = it.driveAndLoFi.copy(tremoloWave = w)) } }
                )
                RackParameterSlider(
                    label = "Pulse Speed",
                    valueText = "${String.format("%.1f", state.driveAndLoFi.tremoloRateHz)} Hz",
                    value = state.driveAndLoFi.tremoloRateHz,
                    valueRange = 1f..18f,
                    accentColor = EmeraldSignal,
                    testTag = "tremolo_rate_slider",
                    onValueChange = { v -> onUpdateState { it.copy(driveAndLoFi = it.driveAndLoFi.copy(tremoloRateHz = v)) } }
                )
                RackParameterSlider(
                    label = "Pulse Depth",
                    valueText = "${(state.driveAndLoFi.tremoloDepth * 100).roundToInt()}%",
                    value = state.driveAndLoFi.tremoloDepth,
                    accentColor = EmeraldSignal,
                    testTag = "tremolo_depth_slider",
                    onValueChange = { v -> onUpdateState { it.copy(driveAndLoFi = it.driveAndLoFi.copy(tremoloDepth = v)) } }
                )
            }
        }

        // 12. MASTER SPEED (SLOWED / NIGHTCORE) & OUTPUT LIMITER
        item(key = "master_speed") {
            EffectRackModuleCard(
                title = "Speed, Gain & Limiter",
                subtitle = "${String.format("%.2fx", state.master.speedRate)} Speed • Out ${String.format("%+.1f", state.master.outputGainDb)} dB",
                badgeText = if (state.master.speedRate < 0.95f) "SLOWED" else if (state.master.speedRate > 1.05f) "NIGHTCORE" else "MASTER",
                icon = Icons.Rounded.Speed,
                accentColor = ElectricCyan,
                enabled = true,
                expanded = expandedId == "master_speed",
                masterEnabled = state.masterEnabled,
                testTagPrefix = "master_speed",
                onToggleEnabled = { /* Master stage always active when Master Power is on */ },
                onToggleExpand = { toggleExpand("master_speed") }
            ) {
                RackParameterSlider(
                    label = "Playback Speed (Slowed <-> Nightcore)",
                    valueText = String.format("%.2fx", state.master.speedRate),
                    value = state.master.speedRate,
                    valueRange = 0.70f..1.35f,
                    accentColor = ElectricCyan,
                    testTag = "master_speed_slider",
                    onValueChange = { v -> onUpdateState { it.copy(master = it.master.copy(speedRate = v)) } }
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0.82f to "0.82x Slowed", 1.0f to "1.00x Normal", 1.24f to "1.24x Nightcore").forEach { (spd, lbl) ->
                        FilterChip(
                            selected = kotlin.math.abs(state.master.speedRate - spd) < 0.02f,
                            onClick = { onUpdateState { it.copy(master = it.master.copy(speedRate = spd)) } },
                            label = { Text(lbl, style = MaterialTheme.typography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = ElectricCyan.copy(alpha = 0.2f),
                                selectedLabelColor = ElectricCyan
                            )
                        )
                    }
                }
                RackParameterSlider(
                    label = "Output Gain",
                    valueText = "${String.format("%+.1f", state.master.outputGainDb)} dB",
                    value = state.master.outputGainDb,
                    valueRange = -12f..12f,
                    accentColor = ElectricCyan,
                    testTag = "master_gain_slider",
                    onValueChange = { v -> onUpdateState { it.copy(master = it.master.copy(outputGainDb = v)) } }
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Soft-Knee Brickwall Limiter", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                    Switch(
                        checked = state.master.limiterEnabled,
                        onCheckedChange = { on -> onUpdateState { it.copy(master = it.master.copy(limiterEnabled = on)) } },
                        colors = SwitchDefaults.colors(checkedTrackColor = ElectricCyan)
                    )
                }
            }
        }
    }
}
