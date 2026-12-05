package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.audio.model.AutotuneState
import com.example.audio.model.BassAndSpaceState
import com.example.audio.model.ChorusFlangerState
import com.example.audio.model.DelayState
import com.example.audio.model.DriveAndLoFiState
import com.example.audio.model.EffectChainState
import com.example.audio.model.LowQualityState
import com.example.audio.model.MasterOutputState
import com.example.audio.model.ModEffectMode
import com.example.audio.model.MusicalScale
import com.example.audio.model.PhaserState
import com.example.audio.model.ReverbPresetType
import com.example.audio.model.ReverbState
import com.example.audio.model.ToneFilterMode
import com.example.audio.model.TremoloWave
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.effectDataStore: DataStore<Preferences> by preferencesDataStore(name = "effectdroid_prefs")

class EffectPreferencesRepository(private val context: Context) {

    private object Keys {
        val MASTER_ENABLED = booleanPreferencesKey("master_enabled")
        val GLOBAL_SYS_FX = booleanPreferencesKey("global_sys_fx")
        val PERSISTENT_NOTIF = booleanPreferencesKey("persistent_notif")
        val PRESET_ID = stringPreferencesKey("preset_id")

        // Reverb
        val REV_ON = booleanPreferencesKey("rev_on")
        val REV_SIZE = floatPreferencesKey("rev_size")
        val REV_DAMP = floatPreferencesKey("rev_damp")
        val REV_WET = floatPreferencesKey("rev_wet")
        val REV_PREDELAY = floatPreferencesKey("rev_predelay")
        val REV_UNLIMITED = booleanPreferencesKey("rev_unlimited")
        val REV_PRESET = stringPreferencesKey("rev_preset")

        // Autotune
        val AT_ON = booleanPreferencesKey("at_on")
        val AT_SCALE = stringPreferencesKey("at_scale")
        val AT_ROOT = intPreferencesKey("at_root")
        val AT_SPEED = floatPreferencesKey("at_speed")
        val AT_MIX = floatPreferencesKey("at_mix")

        // Phaser
        val PH_ON = booleanPreferencesKey("ph_on")
        val PH_RATE = floatPreferencesKey("ph_rate")
        val PH_DEPTH = floatPreferencesKey("ph_depth")
        val PH_FB = floatPreferencesKey("ph_fb")
        val PH_STAGES = intPreferencesKey("ph_stages")
        val PH_MIX = floatPreferencesKey("ph_mix")

        // Low Quality
        val LQ_ON = booleanPreferencesKey("lq_on")
        val LQ_BITRATE = intPreferencesKey("lq_bitrate")
        val LQ_BIT_DEPTH = intPreferencesKey("lq_bit_depth")
        val LQ_SAMPLE_RATE = intPreferencesKey("lq_sample_rate")
        val LQ_ARTIFACTS = floatPreferencesKey("lq_artifacts")
        val LQ_LINKED = booleanPreferencesKey("lq_linked")

        // Delay
        val DEL_ON = booleanPreferencesKey("del_on")
        val DEL_TIME = floatPreferencesKey("del_time")
        val DEL_FB = floatPreferencesKey("del_fb")
        val DEL_MIX = floatPreferencesKey("del_mix")
        val DEL_PP = booleanPreferencesKey("del_pp")

        // Chorus / Flanger
        val MOD_ON = booleanPreferencesKey("mod_on")
        val MOD_MODE = stringPreferencesKey("mod_mode")
        val MOD_RATE = floatPreferencesKey("mod_rate")
        val MOD_DEPTH = floatPreferencesKey("mod_depth")
        val MOD_FB = floatPreferencesKey("mod_fb")
        val MOD_MIX = floatPreferencesKey("mod_mix")

        // Bass & 8D
        val BASS_ON = booleanPreferencesKey("bass_on")
        val BASS_STR = floatPreferencesKey("bass_str")
        val BASS_FREQ = floatPreferencesKey("bass_freq")
        val SPATIAL_ON = booleanPreferencesKey("spatial_on")
        val SPATIAL_W = floatPreferencesKey("spatial_w")
        val ORBIT_8D = booleanPreferencesKey("orbit_8d")
        val ORBIT_RATE = floatPreferencesKey("orbit_rate")

        // Drive & Lo-Fi extras
        val DRV_ON = booleanPreferencesKey("drv_on")
        val DRV_AMT = floatPreferencesKey("drv_amt")
        val DRV_TONE = floatPreferencesKey("drv_tone")
        val TREM_ON = booleanPreferencesKey("trem_on")
        val TREM_RATE = floatPreferencesKey("trem_rate")
        val TREM_DEPTH = floatPreferencesKey("trem_depth")
        val TREM_WAVE = stringPreferencesKey("trem_wave")
        val VINYL_ON = booleanPreferencesKey("vinyl_on")
        val VINYL_CRACKLE = floatPreferencesKey("vinyl_crackle")
        val VINYL_WOW = floatPreferencesKey("vinyl_wow")
        val FLT_ON = booleanPreferencesKey("flt_on")
        val FLT_MODE = stringPreferencesKey("flt_mode")
        val FLT_RES = floatPreferencesKey("flt_res")

        // Master
        val IN_GAIN = floatPreferencesKey("in_gain")
        val OUT_GAIN = floatPreferencesKey("out_gain")
        val LIMITER = booleanPreferencesKey("limiter")
        val SPEED_RATE = floatPreferencesKey("speed_rate")
    }

    val stateFlow: Flow<EffectChainState> = context.effectDataStore.data.map { prefs ->
        fromPreferences(prefs)
    }

    suspend fun loadInitial(): EffectChainState {
        return fromPreferences(context.effectDataStore.data.first())
    }

    suspend fun save(state: EffectChainState) {
        context.effectDataStore.edit { p ->
            p[Keys.MASTER_ENABLED] = state.masterEnabled
            p[Keys.GLOBAL_SYS_FX] = state.globalSystemFxEnabled
            p[Keys.PERSISTENT_NOTIF] = state.persistentToggleNotification
            p[Keys.PRESET_ID] = state.activePresetId

            p[Keys.REV_ON] = state.reverb.enabled
            p[Keys.REV_SIZE] = state.reverb.roomSize
            p[Keys.REV_DAMP] = state.reverb.damping
            p[Keys.REV_WET] = state.reverb.wetMix
            p[Keys.REV_PREDELAY] = state.reverb.preDelayMs
            p[Keys.REV_UNLIMITED] = state.reverb.unlimitedRoom
            p[Keys.REV_PRESET] = state.reverb.preset.name

            p[Keys.AT_ON] = state.autotune.enabled
            p[Keys.AT_SCALE] = state.autotune.scale.name
            p[Keys.AT_ROOT] = state.autotune.rootNote
            p[Keys.AT_SPEED] = state.autotune.retuneSpeed
            p[Keys.AT_MIX] = state.autotune.mix

            p[Keys.PH_ON] = state.phaser.enabled
            p[Keys.PH_RATE] = state.phaser.rateHz
            p[Keys.PH_DEPTH] = state.phaser.depth
            p[Keys.PH_FB] = state.phaser.feedback
            p[Keys.PH_STAGES] = state.phaser.stages
            p[Keys.PH_MIX] = state.phaser.mix

            p[Keys.LQ_ON] = state.lowQuality.enabled
            p[Keys.LQ_BITRATE] = state.lowQuality.targetBitrateKbps
            p[Keys.LQ_BIT_DEPTH] = state.lowQuality.bitDepth
            p[Keys.LQ_SAMPLE_RATE] = state.lowQuality.sampleRateHz
            p[Keys.LQ_ARTIFACTS] = state.lowQuality.codecArtifacts
            p[Keys.LQ_LINKED] = state.lowQuality.linkParamsToBitrate

            p[Keys.DEL_ON] = state.delay.enabled
            p[Keys.DEL_TIME] = state.delay.timeMs
            p[Keys.DEL_FB] = state.delay.feedback
            p[Keys.DEL_MIX] = state.delay.mix
            p[Keys.DEL_PP] = state.delay.pingPong

            p[Keys.MOD_ON] = state.chorusFlanger.enabled
            p[Keys.MOD_MODE] = state.chorusFlanger.mode.name
            p[Keys.MOD_RATE] = state.chorusFlanger.rateHz
            p[Keys.MOD_DEPTH] = state.chorusFlanger.depth
            p[Keys.MOD_FB] = state.chorusFlanger.feedback
            p[Keys.MOD_MIX] = state.chorusFlanger.mix

            p[Keys.BASS_ON] = state.bassAndSpace.bassEnabled
            p[Keys.BASS_STR] = state.bassAndSpace.bassStrength
            p[Keys.BASS_FREQ] = state.bassAndSpace.bassFreqHz
            p[Keys.SPATIAL_ON] = state.bassAndSpace.spatialEnabled
            p[Keys.SPATIAL_W] = state.bassAndSpace.spatialWidth
            p[Keys.ORBIT_8D] = state.bassAndSpace.autoOrbit8D
            p[Keys.ORBIT_RATE] = state.bassAndSpace.orbitRateHz

            p[Keys.DRV_ON] = state.driveAndLoFi.overdriveEnabled
            p[Keys.DRV_AMT] = state.driveAndLoFi.drive
            p[Keys.DRV_TONE] = state.driveAndLoFi.tone
            p[Keys.TREM_ON] = state.driveAndLoFi.tremoloEnabled
            p[Keys.TREM_RATE] = state.driveAndLoFi.tremoloRateHz
            p[Keys.TREM_DEPTH] = state.driveAndLoFi.tremoloDepth
            p[Keys.TREM_WAVE] = state.driveAndLoFi.tremoloWave.name
            p[Keys.VINYL_ON] = state.driveAndLoFi.vinylEnabled
            p[Keys.VINYL_CRACKLE] = state.driveAndLoFi.vinylCrackle
            p[Keys.VINYL_WOW] = state.driveAndLoFi.tapeWow
            p[Keys.FLT_ON] = state.driveAndLoFi.filterEnabled
            p[Keys.FLT_MODE] = state.driveAndLoFi.filterMode.name
            p[Keys.FLT_RES] = state.driveAndLoFi.filterResonance

            p[Keys.IN_GAIN] = state.master.inputGainDb
            p[Keys.OUT_GAIN] = state.master.outputGainDb
            p[Keys.LIMITER] = state.master.limiterEnabled
            p[Keys.SPEED_RATE] = state.master.speedRate
        }
    }

    private fun fromPreferences(p: Preferences): EffectChainState {
        val default = EffectChainState()
        return EffectChainState(
            masterEnabled = p[Keys.MASTER_ENABLED] ?: default.masterEnabled,
            globalSystemFxEnabled = p[Keys.GLOBAL_SYS_FX] ?: default.globalSystemFxEnabled,
            persistentToggleNotification = p[Keys.PERSISTENT_NOTIF] ?: default.persistentToggleNotification,
            activePresetId = p[Keys.PRESET_ID] ?: default.activePresetId,
            reverb = ReverbState(
                enabled = p[Keys.REV_ON] ?: default.reverb.enabled,
                roomSize = p[Keys.REV_SIZE] ?: default.reverb.roomSize,
                damping = p[Keys.REV_DAMP] ?: default.reverb.damping,
                wetMix = p[Keys.REV_WET] ?: default.reverb.wetMix,
                preDelayMs = p[Keys.REV_PREDELAY] ?: default.reverb.preDelayMs,
                unlimitedRoom = p[Keys.REV_UNLIMITED] ?: default.reverb.unlimitedRoom,
                preset = enumByName(p[Keys.REV_PRESET], default.reverb.preset)
            ),
            autotune = AutotuneState(
                enabled = p[Keys.AT_ON] ?: default.autotune.enabled,
                scale = enumByName(p[Keys.AT_SCALE], default.autotune.scale),
                rootNote = p[Keys.AT_ROOT] ?: default.autotune.rootNote,
                retuneSpeed = p[Keys.AT_SPEED] ?: default.autotune.retuneSpeed,
                mix = p[Keys.AT_MIX] ?: default.autotune.mix
            ),
            phaser = PhaserState(
                enabled = p[Keys.PH_ON] ?: default.phaser.enabled,
                rateHz = p[Keys.PH_RATE] ?: default.phaser.rateHz,
                depth = p[Keys.PH_DEPTH] ?: default.phaser.depth,
                feedback = p[Keys.PH_FB] ?: default.phaser.feedback,
                stages = p[Keys.PH_STAGES] ?: default.phaser.stages,
                mix = p[Keys.PH_MIX] ?: default.phaser.mix
            ),
            lowQuality = LowQualityState(
                enabled = p[Keys.LQ_ON] ?: default.lowQuality.enabled,
                targetBitrateKbps = p[Keys.LQ_BITRATE] ?: default.lowQuality.targetBitrateKbps,
                bitDepth = p[Keys.LQ_BIT_DEPTH] ?: default.lowQuality.bitDepth,
                sampleRateHz = p[Keys.LQ_SAMPLE_RATE] ?: default.lowQuality.sampleRateHz,
                codecArtifacts = p[Keys.LQ_ARTIFACTS] ?: default.lowQuality.codecArtifacts,
                linkParamsToBitrate = p[Keys.LQ_LINKED] ?: default.lowQuality.linkParamsToBitrate
            ),
            delay = DelayState(
                enabled = p[Keys.DEL_ON] ?: default.delay.enabled,
                timeMs = p[Keys.DEL_TIME] ?: default.delay.timeMs,
                feedback = p[Keys.DEL_FB] ?: default.delay.feedback,
                mix = p[Keys.DEL_MIX] ?: default.delay.mix,
                pingPong = p[Keys.DEL_PP] ?: default.delay.pingPong
            ),
            chorusFlanger = ChorusFlangerState(
                enabled = p[Keys.MOD_ON] ?: default.chorusFlanger.enabled,
                mode = enumByName(p[Keys.MOD_MODE], default.chorusFlanger.mode),
                rateHz = p[Keys.MOD_RATE] ?: default.chorusFlanger.rateHz,
                depth = p[Keys.MOD_DEPTH] ?: default.chorusFlanger.depth,
                feedback = p[Keys.MOD_FB] ?: default.chorusFlanger.feedback,
                mix = p[Keys.MOD_MIX] ?: default.chorusFlanger.mix
            ),
            bassAndSpace = BassAndSpaceState(
                bassEnabled = p[Keys.BASS_ON] ?: default.bassAndSpace.bassEnabled,
                bassStrength = p[Keys.BASS_STR] ?: default.bassAndSpace.bassStrength,
                bassFreqHz = p[Keys.BASS_FREQ] ?: default.bassAndSpace.bassFreqHz,
                spatialEnabled = p[Keys.SPATIAL_ON] ?: default.bassAndSpace.spatialEnabled,
                spatialWidth = p[Keys.SPATIAL_W] ?: default.bassAndSpace.spatialWidth,
                autoOrbit8D = p[Keys.ORBIT_8D] ?: default.bassAndSpace.autoOrbit8D,
                orbitRateHz = p[Keys.ORBIT_RATE] ?: default.bassAndSpace.orbitRateHz
            ),
            driveAndLoFi = DriveAndLoFiState(
                overdriveEnabled = p[Keys.DRV_ON] ?: default.driveAndLoFi.overdriveEnabled,
                drive = p[Keys.DRV_AMT] ?: default.driveAndLoFi.drive,
                tone = p[Keys.DRV_TONE] ?: default.driveAndLoFi.tone,
                tremoloEnabled = p[Keys.TREM_ON] ?: default.driveAndLoFi.tremoloEnabled,
                tremoloRateHz = p[Keys.TREM_RATE] ?: default.driveAndLoFi.tremoloRateHz,
                tremoloDepth = p[Keys.TREM_DEPTH] ?: default.driveAndLoFi.tremoloDepth,
                tremoloWave = enumByName(p[Keys.TREM_WAVE], default.driveAndLoFi.tremoloWave),
                vinylEnabled = p[Keys.VINYL_ON] ?: default.driveAndLoFi.vinylEnabled,
                vinylCrackle = p[Keys.VINYL_CRACKLE] ?: default.driveAndLoFi.vinylCrackle,
                tapeWow = p[Keys.VINYL_WOW] ?: default.driveAndLoFi.tapeWow,
                filterEnabled = p[Keys.FLT_ON] ?: default.driveAndLoFi.filterEnabled,
                filterMode = enumByName(p[Keys.FLT_MODE], default.driveAndLoFi.filterMode),
                filterResonance = p[Keys.FLT_RES] ?: default.driveAndLoFi.filterResonance
            ),
            master = MasterOutputState(
                inputGainDb = p[Keys.IN_GAIN] ?: default.master.inputGainDb,
                outputGainDb = p[Keys.OUT_GAIN] ?: default.master.outputGainDb,
                limiterEnabled = p[Keys.LIMITER] ?: default.master.limiterEnabled,
                speedRate = p[Keys.SPEED_RATE] ?: default.master.speedRate
            )
        )
    }

    private inline fun <reified T : Enum<T>> enumByName(raw: String?, fallback: T): T {
        if (raw == null) return fallback
        return runCatching { enumValueOf<T>(raw) }.getOrDefault(fallback)
    }
}
