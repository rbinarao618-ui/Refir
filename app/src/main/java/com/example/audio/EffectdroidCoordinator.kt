package com.example.audio

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.service.quicksettings.TileService
import androidx.core.content.ContextCompat
import com.example.audio.dsp.DecodedAudioClip
import com.example.audio.dsp.EngineTelemetry
import com.example.audio.dsp.StudioAudioEngine
import com.example.audio.model.AudioSourceMode
import com.example.audio.model.EffectChainState
import com.example.audio.model.PresetCatalog
import com.example.audio.system.SystemAudioFxController
import com.example.audio.system.SystemFxStatus
import com.example.data.EffectPreferencesRepository
import com.example.service.EffectdroidForegroundService
import com.example.service.EffectdroidTileService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Process-wide singleton coordinator synchronizing:
 * - EffectChainState (persisted in DataStore)
 * - StudioAudioEngine (real-time PCM DSP player & mic monitor)
 * - SystemAudioFxController (global Android AudioEffect pipeline without Screen Recording)
 * - Quick Settings TileService & Persistent Foreground Notification Toggle
 */
class EffectdroidCoordinator private constructor(private val appContext: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val repository = EffectPreferencesRepository(appContext)
    private val studioEngine = StudioAudioEngine()
    private val systemFx = SystemAudioFxController(appContext)

    private val _effectState = MutableStateFlow(EffectChainState())
    val effectState: StateFlow<EffectChainState> = _effectState.asStateFlow()

    val telemetry: StateFlow<EngineTelemetry> = studioEngine.telemetry
    val systemFxStatus: StateFlow<SystemFxStatus> = systemFx.status

    private var saveJob: Job? = null
    private var initialized = false

    init {
        scope.launch {
            val initial = repository.loadInitial()
            _effectState.value = initial
            studioEngine.updateEffectState(initial)
            systemFx.start()
            systemFx.applyState(initial)
            initialized = true
            requestTileRefresh()
        }
        scope.launch {
            studioEngine.telemetry.collect { t ->
                systemFx.setStudioSessionId(t.audioSessionId)
            }
        }
    }

    fun updateState(transform: (EffectChainState) -> EffectChainState) {
        val next = transform(_effectState.value)
        _effectState.value = next
        studioEngine.updateEffectState(next)
        systemFx.applyState(next)
        requestTileRefresh()

        if (next.persistentToggleNotification) {
            EffectdroidForegroundService.syncNotification(appContext)
        }

        if (initialized) {
            saveJob?.cancel()
            saveJob = scope.launch {
                delay(180)
                repository.save(next)
            }
        }
    }

    fun toggleMasterEnabled(): Boolean {
        val nextEnabled = !_effectState.value.masterEnabled
        updateState { it.copy(masterEnabled = nextEnabled) }
        return nextEnabled
    }

    fun applyPreset(presetId: String) {
        val preset = PresetCatalog.presets.find { it.id == presetId } ?: return
        updateState { preset.transform(it) }
    }

    fun cycleNextPreset() {
        val list = PresetCatalog.presets
        val idx = list.indexOfFirst { it.id == _effectState.value.activePresetId }
        val next = list[(idx + 1) % list.size]
        applyPreset(next.id)
    }

    fun setPersistentNotification(enabled: Boolean) {
        updateState { it.copy(persistentToggleNotification = enabled) }
        if (enabled) {
            val intent = Intent(appContext, EffectdroidForegroundService::class.java).apply {
                action = EffectdroidForegroundService.ACTION_START_OR_SYNC
            }
            ContextCompat.startForegroundService(appContext, intent)
        } else if (!studioEngine.telemetry.value.isPlaying) {
            appContext.stopService(Intent(appContext, EffectdroidForegroundService::class.java))
        }
    }

    fun setSourceMode(mode: AudioSourceMode, hasMicPermission: Boolean) {
        studioEngine.setSourceMode(mode, hasMicPermission)
    }

    fun setLoadedClip(clip: DecodedAudioClip) {
        studioEngine.setLoadedClip(clip)
    }

    fun seekClip(fraction: Float) {
        studioEngine.seekClip(fraction)
    }

    fun togglePlayback(hasMicPermission: Boolean) {
        if (studioEngine.telemetry.value.isPlaying) {
            studioEngine.stop()
            if (!_effectState.value.persistentToggleNotification) {
                appContext.stopService(Intent(appContext, EffectdroidForegroundService::class.java))
            } else {
                EffectdroidForegroundService.syncNotification(appContext)
            }
        } else {
            studioEngine.start(hasMicPermission)
            if (_effectState.value.persistentToggleNotification) {
                val intent = Intent(appContext, EffectdroidForegroundService::class.java).apply {
                    action = EffectdroidForegroundService.ACTION_START_OR_SYNC
                }
                ContextCompat.startForegroundService(appContext, intent)
            }
        }
    }

    private fun requestTileRefresh() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            runCatching {
                TileService.requestListeningState(
                    appContext,
                    ComponentName(appContext, EffectdroidTileService::class.java)
                )
            }
        }
    }

    companion object {
        @Volatile
        private var instance: EffectdroidCoordinator? = null

        fun getInstance(context: Context): EffectdroidCoordinator {
            return instance ?: synchronized(this) {
                instance ?: EffectdroidCoordinator(context.applicationContext).also { instance = it }
            }
        }
    }
}
