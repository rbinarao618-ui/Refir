package com.example.ui

import android.app.Application
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.EffectdroidCoordinator
import com.example.audio.dsp.EngineTelemetry
import com.example.audio.dsp.LocalAudioDecoder
import com.example.audio.model.AudioSourceMode
import com.example.audio.model.EffectChainState
import com.example.audio.system.SystemFxStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class EffectdroidViewModel(application: Application) : AndroidViewModel(application) {

    private val coordinator = EffectdroidCoordinator.getInstance(application)

    val effectState: StateFlow<EffectChainState> = coordinator.effectState
    val telemetry: StateFlow<EngineTelemetry> = coordinator.telemetry
    val systemFxStatus: StateFlow<SystemFxStatus> = coordinator.systemFxStatus

    private val _isDecodingFile = MutableStateFlow(false)
    val isDecodingFile: StateFlow<Boolean> = _isDecodingFile.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _tileMessage = MutableStateFlow<String?>(null)
    val tileMessage: StateFlow<String?> = _tileMessage.asStateFlow()

    fun hasMicPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            getApplication(),
            android.Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun updateEffectState(transform: (EffectChainState) -> EffectChainState) {
        coordinator.updateState(transform)
    }

    fun toggleMasterEnabled() {
        coordinator.toggleMasterEnabled()
    }

    fun applyPreset(presetId: String) {
        coordinator.applyPreset(presetId)
    }

    fun resetClean() {
        coordinator.updateState {
            EffectChainState(
                masterEnabled = true,
                globalSystemFxEnabled = it.globalSystemFxEnabled,
                persistentToggleNotification = it.persistentToggleNotification,
                activePresetId = "clean_flat",
                reverb = it.reverb.copy(enabled = false),
                autotune = it.autotune.copy(enabled = false),
                phaser = it.phaser.copy(enabled = false),
                lowQuality = it.lowQuality.copy(enabled = false),
                delay = it.delay.copy(enabled = false),
                chorusFlanger = it.chorusFlanger.copy(enabled = false),
                bassAndSpace = it.bassAndSpace.copy(bassEnabled = false, spatialEnabled = false, autoOrbit8D = false),
                driveAndLoFi = it.driveAndLoFi.copy(
                    overdriveEnabled = false,
                    tremoloEnabled = false,
                    vinylEnabled = false,
                    filterEnabled = false
                ),
                master = it.master.copy(inputGainDb = 0f, outputGainDb = 0f, speedRate = 1.0f)
            )
        }
    }

    fun togglePlayback() {
        coordinator.togglePlayback(hasMicPermission())
    }

    fun selectSourceMode(mode: AudioSourceMode) {
        coordinator.setSourceMode(mode, hasMicPermission())
        if (mode == AudioSourceMode.MIC_LIVE && hasMicPermission() && !telemetry.value.isPlaying) {
            coordinator.togglePlayback(true)
        }
    }

    fun importAudioFile(uri: Uri) {
        viewModelScope.launch {
            _isDecodingFile.value = true
            _statusBanner.value = null
            val result = LocalAudioDecoder.decodeUri(getApplication(), uri)
            _isDecodingFile.value = false
            result.onSuccess { clip ->
                coordinator.setLoadedClip(clip)
                if (!telemetry.value.isPlaying) {
                    coordinator.togglePlayback(hasMicPermission())
                }
            }.onFailure { err ->
                _statusBanner.value = "Could not decode audio: ${err.localizedMessage ?: "Unsupported format"}"
            }
        }
    }

    fun seekClip(fraction: Float) {
        coordinator.seekClip(fraction)
    }

    fun setPersistentNotification(enabled: Boolean) {
        coordinator.setPersistentNotification(enabled)
    }

    fun setTileMessage(message: String) {
        _tileMessage.value = message
    }

    fun clearStatusBanner() {
        _statusBanner.value = null
    }
}
