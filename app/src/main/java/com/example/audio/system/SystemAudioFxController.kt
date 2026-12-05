package com.example.audio.system

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.media.audiofx.AudioEffect
import android.media.audiofx.BassBoost
import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.Equalizer
import android.media.audiofx.EnvironmentalReverb
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.PresetReverb
import android.media.audiofx.Virtualizer
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.audio.model.EffectChainState
import com.example.audio.model.ReverbPresetType
import com.example.audio.model.ToneFilterMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.log10
import kotlin.math.roundToInt

data class SystemFxStatus(
    val globalMixAttached: Boolean = false,
    val activeSessionIds: Set<Int> = emptySet(),
    val dynamicsProcessingAvailable: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P,
    val reverbAvailable: Boolean = false,
    val eqAvailable: Boolean = false,
    val bassBoostAvailable: Boolean = false,
    val virtualizerAvailable: Boolean = false,
    val statusDetail: String = "Ready — attaches without Screen Recording"
)

/**
 * Applies Android's native hardware/HAL AudioEffect chain WITHOUT Screen Recording / MediaProjection:
 * - Targets Global Output Mix (session 0) when supported by the device HAL
 * - Also hooks active media playback sessions announced via ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION
 *   and AudioManager.AudioPlaybackCallback (plus Effectdroid's own Studio AudioTrack session).
 */
class SystemAudioFxController(private val context: Context) {

    private class SessionEffectBundle(val sessionId: Int) {
        var presetReverb: PresetReverb? = null
        var envReverb: EnvironmentalReverb? = null
        var bassBoost: BassBoost? = null
        var virtualizer: Virtualizer? = null
        var loudness: LoudnessEnhancer? = null
        var equalizer: Equalizer? = null
        var dynamics: DynamicsProcessing? = null

        fun release() {
            runCatching { presetReverb?.release() }
            runCatching { envReverb?.release() }
            runCatching { bassBoost?.release() }
            runCatching { virtualizer?.release() }
            runCatching { loudness?.release() }
            runCatching { equalizer?.release() }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                runCatching { dynamics?.release() }
            }
        }
    }

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val bundles = LinkedHashMap<Int, SessionEffectBundle>()
    private var lastState: EffectChainState = EffectChainState()
    private var studioTrackSessionId: Int = 0
    private var started = false

    private val _status = MutableStateFlow(SystemFxStatus())
    val status: StateFlow<SystemFxStatus> = _status.asStateFlow()

    private val sessionReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            val action = intent?.action ?: return
            val sessionId = intent.getIntExtra(AudioEffect.EXTRA_AUDIO_SESSION, AudioEffect.ERROR)
            if (sessionId <= 0) return
            when (action) {
                AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION -> {
                    attachSession(sessionId)
                    applyState(lastState)
                }
                AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION -> {
                    if (sessionId != studioTrackSessionId) {
                        releaseSession(sessionId)
                    }
                }
            }
        }
    }

    private val playbackCallback: AudioManager.AudioPlaybackCallback? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            object : AudioManager.AudioPlaybackCallback() {
                override fun onPlaybackConfigChanged(configs: MutableList<AudioPlaybackConfiguration>?) {
                    if (lastState.globalSystemFxEnabled) {
                        if (!bundles.containsKey(0)) {
                            attachSession(0)
                        }
                        applyState(lastState)
                    }
                }
            }
        } else null

    fun start() {
        if (started) return
        started = true
        val filter = IntentFilter().apply {
            addAction(AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION)
            addAction(AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION)
        }
        ContextCompat.registerReceiver(
            context,
            sessionReceiver,
            filter,
            ContextCompat.RECEIVER_EXPORTED
        )
        val cb = playbackCallback
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && cb != null) {
            runCatching { audioManager.registerAudioPlaybackCallback(cb, null) }
        }
        attachSession(0)
        applyState(lastState)
    }

    fun stop() {
        if (!started) return
        started = false
        runCatching { context.unregisterReceiver(sessionReceiver) }
        val cb = playbackCallback
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && cb != null) {
            runCatching { audioManager.unregisterAudioPlaybackCallback(cb) }
        }
        bundles.values.forEach { it.release() }
        bundles.clear()
        refreshStatus()
    }

    fun setStudioSessionId(sessionId: Int) {
        if (sessionId == studioTrackSessionId) return
        if (studioTrackSessionId > 0) {
            releaseSession(studioTrackSessionId)
        }
        studioTrackSessionId = sessionId
        if (sessionId > 0 && lastState.globalSystemFxEnabled) {
            attachSession(sessionId)
            applyState(lastState)
        }
    }

    fun applyState(state: EffectChainState) {
        lastState = state
        if (!state.globalSystemFxEnabled) {
            bundles.values.forEach { disableBundle(it) }
            _status.value = _status.value.copy(
                statusDetail = "System Mix FX paused — Studio Engine active"
            )
            return
        }

        if (bundles.isEmpty()) {
            attachSession(0)
        }

        val active = state.masterEnabled
        for (bundle in bundles.values) {
            applyToBundle(bundle, state, active)
        }
        refreshStatus()
    }

    private fun attachSession(sessionId: Int) {
        if (bundles.containsKey(sessionId)) return
        val bundle = SessionEffectBundle(sessionId)

        // 1. Reverb (EnvironmentalReverb preferred for granular control, PresetReverb fallback)
        bundle.envReverb = runCatching { EnvironmentalReverb(1, sessionId) }.getOrNull()
        if (bundle.envReverb == null) {
            bundle.presetReverb = runCatching { PresetReverb(1, sessionId) }.getOrNull()
        }

        // 2. BassBoost & Virtualizer
        bundle.bassBoost = runCatching { BassBoost(1, sessionId) }.getOrNull()
        bundle.virtualizer = runCatching { Virtualizer(1, sessionId) }.getOrNull()

        // 3. LoudnessEnhancer
        bundle.loudness = runCatching { LoudnessEnhancer(sessionId) }.getOrNull()

        // 4. DynamicsProcessing (API 28+) for multi-band spectral Lo-Quality / Phaser / EQ / Limiter
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            bundle.dynamics = runCatching {
                val cfg = DynamicsProcessing.Config.Builder(
                    DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
                    2,
                    true, 10,
                    true, 4,
                    true, 10,
                    true
                ).build()
                DynamicsProcessing(1, sessionId, cfg)
            }.getOrNull()
        }

        // 5. Fallback Equalizer if DynamicsProcessing unavailable
        if (bundle.dynamics == null) {
            bundle.equalizer = runCatching { Equalizer(1, sessionId) }.getOrNull()
        }

        val anyAttached = bundle.envReverb != null || bundle.presetReverb != null ||
            bundle.bassBoost != null || bundle.virtualizer != null ||
            bundle.dynamics != null || bundle.equalizer != null

        if (anyAttached) {
            bundles[sessionId] = bundle
        } else {
            bundle.release()
        }
        refreshStatus()
    }

    private fun releaseSession(sessionId: Int) {
        bundles.remove(sessionId)?.release()
        refreshStatus()
    }

    private fun disableBundle(bundle: SessionEffectBundle) {
        runCatching { bundle.envReverb?.enabled = false }
        runCatching { bundle.presetReverb?.enabled = false }
        runCatching { bundle.bassBoost?.enabled = false }
        runCatching { bundle.virtualizer?.enabled = false }
        runCatching { bundle.loudness?.enabled = false }
        runCatching { bundle.equalizer?.enabled = false }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching { bundle.dynamics?.enabled = false }
        }
    }

    private fun applyToBundle(bundle: SessionEffectBundle, state: EffectChainState, masterActive: Boolean) {
        if (!masterActive) {
            disableBundle(bundle)
            return
        }

        // Skip duplicating DSP on Effectdroid's own Studio AudioTrack session (which already runs full Kotlin PCM DSP)
        if (bundle.sessionId == studioTrackSessionId && studioTrackSessionId > 0) {
            disableBundle(bundle)
            return
        }

        // 1. Reverb
        bundle.envReverb?.let { rev ->
            runCatching {
                rev.enabled = state.reverb.enabled
                if (state.reverb.enabled) {
                    val isUnlimited = state.reverb.unlimitedRoom || state.reverb.preset == ReverbPresetType.UNLIMITED
                    val wetMb = if (isUnlimited) {
                        (-1200 + (state.reverb.wetMix * 2200)).roundToInt().coerceAtMost(1000).toShort()
                    } else {
                        (-2400 + (state.reverb.wetMix * 2400)).roundToInt().toShort()
                    }
                    val decayMs = if (isUnlimited) 20000 else (400 + state.reverb.roomSize * 4600).roundToInt()
                    val hfRatio = (1000 - state.reverb.damping * 800).roundToInt().toShort()
                    rev.roomLevel = if (isUnlimited) 0 else (-1000 + state.reverb.roomSize * 1000).roundToInt().toShort()
                    rev.reverbLevel = wetMb
                    rev.decayTime = decayMs
                    rev.decayHFRatio = hfRatio
                    rev.density = if (isUnlimited) 1000 else 900
                    rev.diffusion = if (isUnlimited) 1000 else 950
                }
            }
        }
        bundle.presetReverb?.let { prev ->
            runCatching {
                prev.enabled = state.reverb.enabled
                if (state.reverb.enabled) {
                    prev.preset = when (state.reverb.preset) {
                        ReverbPresetType.ROOM -> PresetReverb.PRESET_SMALLROOM
                        ReverbPresetType.STUDIO -> PresetReverb.PRESET_MEDIUMROOM
                        ReverbPresetType.HALL -> PresetReverb.PRESET_LARGEHALL
                        ReverbPresetType.CATHEDRAL -> PresetReverb.PRESET_LARGEHALL
                        ReverbPresetType.PLATE -> PresetReverb.PRESET_PLATE
                        ReverbPresetType.UNLIMITED -> PresetReverb.PRESET_LARGEHALL
                    }
                }
            }
        }

        // 2. BassBoost
        bundle.bassBoost?.let { bb ->
            runCatching {
                bb.enabled = state.bassAndSpace.bassEnabled
                if (state.bassAndSpace.bassEnabled && bb.strengthSupported) {
                    bb.setStrength((state.bassAndSpace.bassStrength * 1000f).roundToInt().toShort())
                }
            }
        }

        // 3. Virtualizer
        bundle.virtualizer?.let { virt ->
            runCatching {
                val spatialOn = state.bassAndSpace.spatialEnabled || state.bassAndSpace.autoOrbit8D
                virt.enabled = spatialOn
                if (spatialOn && virt.strengthSupported) {
                    virt.setStrength((state.bassAndSpace.spatialWidth * 1000f).roundToInt().toShort())
                }
            }
        }

        // 4. Loudness / Drive
        bundle.loudness?.let { loud ->
            runCatching {
                val extraMb = ((state.master.outputGainDb * 100f) +
                    if (state.driveAndLoFi.overdriveEnabled) state.driveAndLoFi.drive * 600f else 0f).roundToInt()
                val needLoud = extraMb != 0
                loud.enabled = needLoud
                if (needLoud) {
                    loud.setTargetGain(extraMb.coerceIn(-1500, 1500))
                }
            }
        }

        // 5. Spectral EQ / Low-Quality Bitrate Bandwidth Emulation / Phaser Notches via DynamicsProcessing or Equalizer
        val needSpectral = state.lowQuality.enabled || state.driveAndLoFi.filterEnabled ||
            state.phaser.enabled || state.autotune.enabled || state.master.limiterEnabled

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && bundle.dynamics != null) {
            val dp = bundle.dynamics!!
            runCatching {
                dp.enabled = needSpectral
                if (needSpectral) {
                    val freqs = floatArrayOf(45f, 90f, 180f, 360f, 750f, 1400f, 2600f, 4800f, 9000f, 15000f)
                    val gains = FloatArray(10) { 0f }

                    // Low Quality bitrate bandwidth roll-off (4..320 kbps) on global system audio
                    if (state.lowQuality.enabled) {
                        val nyquist = state.lowQuality.sampleRateHz * 0.45f
                        for (b in freqs.indices) {
                            if (freqs[b] > nyquist) {
                                val octavesOver = log10(freqs[b] / nyquist) / log10(2f)
                                gains[b] -= (octavesOver * 18f).coerceAtMost(28f)
                            }
                            if (freqs[b] < 160f && state.lowQuality.targetBitrateKbps < 48) {
                                gains[b] -= 8f
                            }
                        }
                        // Add nasal low-bitrate codec mid peak around 1.4kHz
                        gains[5] += (1f - state.lowQuality.targetBitrateKbps / 320f) * 4.5f
                    }

                    // Tone Filter shaping
                    if (state.driveAndLoFi.filterEnabled) {
                        for (b in freqs.indices) {
                            gains[b] += when (state.driveAndLoFi.filterMode) {
                                ToneFilterMode.TELEPHONE -> if (freqs[b] in 400f..3000f) 4f else -20f
                                ToneFilterMode.RADIO -> if (freqs[b] in 350f..4800f) 3f else -16f
                                ToneFilterMode.UNDERWATER -> if (freqs[b] <= 400f) 4f else -22f
                                ToneFilterMode.MEGAPHONE -> if (freqs[b] in 1000f..3500f) 7f else -14f
                                ToneFilterMode.CRYSTAL_AIR -> if (freqs[b] >= 2600f) 6f else -2f
                            }
                        }
                    }

                    // Phaser comb notches / Autotune bright presence
                    if (state.phaser.enabled) {
                        gains[3] -= 6f * state.phaser.depth
                        gains[6] -= 7f * state.phaser.depth
                        gains[8] += 4f * state.phaser.depth
                    }
                    if (state.autotune.enabled) {
                        gains[6] += 3.5f
                        gains[7] += 4.5f
                    }

                    for (b in 0 until 10) {
                        val band = DynamicsProcessing.EqBand(true, freqs[b], gains[b].coerceIn(-28f, 15f))
                        dp.setPreEqBandAllChannelsTo(b, band)
                    }
                }
            }
        } else {
            bundle.equalizer?.let { eq ->
                runCatching {
                    eq.enabled = needSpectral
                    if (needSpectral) {
                        val bands = eq.numberOfBands.toInt()
                        val minLevel = eq.bandLevelRange[0]
                        val maxLevel = eq.bandLevelRange[1]
                        for (b in 0 until bands) {
                            val centerHz = eq.getCenterFreq(b.toShort()) / 1000f
                            var gainMb = 0
                            if (state.lowQuality.enabled && centerHz > state.lowQuality.sampleRateHz * 0.45f) {
                                gainMb -= 1200
                            }
                            if (state.driveAndLoFi.filterEnabled && state.driveAndLoFi.filterMode == ToneFilterMode.UNDERWATER && centerHz > 500f) {
                                gainMb -= 1400
                            }
                            eq.setBandLevel(b.toShort(), gainMb.coerceIn(minLevel.toInt(), maxLevel.toInt()).toShort())
                        }
                    }
                }
            }
        }
    }

    private fun refreshStatus() {
        val globalBundle = bundles[0]
        val hasGlobal = globalBundle != null
        val hasReverb = bundles.values.any { it.envReverb != null || it.presetReverb != null }
        val hasEq = bundles.values.any { it.dynamics != null || it.equalizer != null }
        val hasBass = bundles.values.any { it.bassBoost != null }
        val hasVirt = bundles.values.any { it.virtualizer != null }

        val detail = when {
            !lastState.globalSystemFxEnabled -> "System Mix FX paused — Studio Engine active"
            hasGlobal -> "Global Mix (Session 0) + ${bundles.size - 1} app session(s) active • No Screen Recording"
            bundles.isNotEmpty() -> "${bundles.size} media session(s) attached • No Screen Recording"
            else -> "Waiting for active media session (Studio Engine ready)"
        }

        _status.value = SystemFxStatus(
            globalMixAttached = hasGlobal,
            activeSessionIds = bundles.keys.toSet(),
            dynamicsProcessingAvailable = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
                bundles.values.any { it.dynamics != null },
            reverbAvailable = hasReverb,
            eqAvailable = hasEq,
            bassBoostAvailable = hasBass,
            virtualizerAvailable = hasVirt,
            statusDetail = detail
        )
    }
}
