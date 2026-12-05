package com.example.audio.dsp

import android.annotation.SuppressLint
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import com.example.audio.model.AudioSourceMode
import com.example.audio.model.EffectChainState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sqrt

data class EngineTelemetry(
    val isPlaying: Boolean = false,
    val sourceMode: AudioSourceMode = AudioSourceMode.SYNTH_VOCAL,
    val loadedFileName: String? = null,
    val playbackProgress: Float = 0f,
    val inputRms: Float = 0f,
    val outputRms: Float = 0f,
    val spectrumBars: List<Float> = List(20) { 0.05f },
    val detectedNote: String = "--",
    val detectedHz: Float = 0f,
    val targetHz: Float = 0f,
    val audioSessionId: Int = 0
)

/**
 * Real-time low-latency PCM audio engine driving:
 * - Built-in synthesizer audition loops
 * - User-imported local audio files (with real-time speed/pitch for Slowed+Reverb / Nightcore)
 * - Optional live microphone monitor (when RECORD_AUDIO is granted)
 *
 * Outputs via AudioTrack MODE_STREAM and exposes live RMS + 20-band visual meter telemetry.
 */
class StudioAudioEngine {

    companion object {
        const val SAMPLE_RATE = 44100
        private const val BLOCK_FRAMES = 512
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val dspProcessor = RealTimeDspProcessor(SAMPLE_RATE.toFloat())
    private val synthGenerator = SynthTestAudioGenerator(SAMPLE_RATE.toFloat())

    private val _telemetry = MutableStateFlow(EngineTelemetry())
    val telemetry: StateFlow<EngineTelemetry> = _telemetry.asStateFlow()

    @Volatile
    private var currentChainState: EffectChainState = EffectChainState()

    @Volatile
    private var currentSourceMode: AudioSourceMode = AudioSourceMode.SYNTH_VOCAL

    @Volatile
    private var loadedClip: DecodedAudioClip? = null

    @Volatile
    private var clipReadHead: Double = 0.0

    @Volatile
    private var micPermissionGranted: Boolean = false

    private var playbackJob: Job? = null
    private val smoothedBars = FloatArray(20) { 0.05f }

    fun updateEffectState(state: EffectChainState) {
        currentChainState = state
    }

    fun setSourceMode(mode: AudioSourceMode, hasMicPermission: Boolean) {
        micPermissionGranted = hasMicPermission
        currentSourceMode = mode
        synthGenerator.reset()
        _telemetry.value = _telemetry.value.copy(sourceMode = mode)
        if (_telemetry.value.isPlaying && mode == AudioSourceMode.MIC_LIVE && !hasMicPermission) {
            stop()
        }
    }

    fun setLoadedClip(clip: DecodedAudioClip) {
        loadedClip = clip
        clipReadHead = 0.0
        currentSourceMode = AudioSourceMode.LOCAL_FILE
        _telemetry.value = _telemetry.value.copy(
            sourceMode = AudioSourceMode.LOCAL_FILE,
            loadedFileName = clip.title,
            playbackProgress = 0f
        )
    }

    fun seekClip(fraction: Float) {
        val clip = loadedClip ?: return
        val totalFrames = clip.stereoInterleaved.size / 2
        clipReadHead = (fraction.coerceIn(0f, 0.999f) * totalFrames).toDouble()
    }

    @SuppressLint("MissingPermission")
    fun start(hasMicPermission: Boolean) {
        micPermissionGranted = hasMicPermission
        if (playbackJob?.isActive == true) return
        if (currentSourceMode == AudioSourceMode.MIC_LIVE && !hasMicPermission) return

        dspProcessor.reset()
        synthGenerator.reset()

        playbackJob = scope.launch {
            val minOutBytes = AudioTrack.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_OUT_STEREO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(BLOCK_FRAMES * 4 * 4)

            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                        .build()
                )
                .setBufferSizeInBytes(minOutBytes)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()

            var audioRecord: AudioRecord? = null
            val micShorts = ShortArray(BLOCK_FRAMES)
            val floatBuf = FloatArray(BLOCK_FRAMES * 2)
            val pcmOut = ShortArray(BLOCK_FRAMES * 2)

            try {
                track.play()
                _telemetry.value = _telemetry.value.copy(
                    isPlaying = true,
                    audioSessionId = track.audioSessionId
                )

                var uiTick = 0
                while (isActive) {
                    val state = currentChainState
                    val mode = currentSourceMode

                    if (mode == AudioSourceMode.MIC_LIVE && micPermissionGranted) {
                        if (audioRecord == null) {
                            val minIn = AudioRecord.getMinBufferSize(
                                SAMPLE_RATE,
                                AudioFormat.CHANNEL_IN_MONO,
                                AudioFormat.ENCODING_PCM_16BIT
                            ).coerceAtLeast(BLOCK_FRAMES * 4)
                            audioRecord = AudioRecord(
                                MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                                SAMPLE_RATE,
                                AudioFormat.CHANNEL_IN_MONO,
                                AudioFormat.ENCODING_PCM_16BIT,
                                minIn
                            )
                            if (audioRecord.state == AudioRecord.STATE_INITIALIZED) {
                                audioRecord.startRecording()
                            } else {
                                audioRecord.release()
                                audioRecord = null
                            }
                        }
                        val read = audioRecord?.read(micShorts, 0, BLOCK_FRAMES) ?: 0
                        if (read > 0) {
                            for (i in 0 until BLOCK_FRAMES) {
                                val s = if (i < read) micShorts[i] / 32768f else 0f
                                floatBuf[i * 2] = s
                                floatBuf[i * 2 + 1] = s
                            }
                        } else {
                            floatBuf.fill(0f)
                        }
                    } else {
                        if (audioRecord != null) {
                            runCatching { audioRecord?.stop(); audioRecord?.release() }
                            audioRecord = null
                        }
                        if (mode == AudioSourceMode.LOCAL_FILE && loadedClip != null) {
                            fillFromLoadedClip(loadedClip!!, floatBuf, BLOCK_FRAMES, state.master.speedRate)
                        } else {
                            synthGenerator.generateBlock(
                                outInterleaved = floatBuf,
                                frameCount = BLOCK_FRAMES,
                                mode = if (mode == AudioSourceMode.LOCAL_FILE || mode == AudioSourceMode.MIC_LIVE) {
                                    AudioSourceMode.SYNTH_VOCAL
                                } else mode,
                                speedRate = state.master.speedRate
                            )
                        }
                    }

                    val inRms = computeRms(floatBuf, BLOCK_FRAMES)

                    // Run real-time DSP effects chain
                    dspProcessor.processBlock(floatBuf, BLOCK_FRAMES, state)

                    val outRms = computeRms(floatBuf, BLOCK_FRAMES)

                    // Convert float [-1, 1] to 16-bit PCM
                    for (i in floatBuf.indices) {
                        val s = (floatBuf[i].coerceIn(-1f, 1f) * 32767f).toInt()
                        pcmOut[i] = s.toShort()
                    }
                    track.write(pcmOut, 0, pcmOut.size)

                    uiTick++
                    if (uiTick % 2 == 0) {
                        updateSpectrumBars(floatBuf, BLOCK_FRAMES)
                        val progress = loadedClip?.let {
                            val total = (it.stereoInterleaved.size / 2).coerceAtLeast(1)
                            (clipReadHead / total).toFloat().coerceIn(0f, 1f)
                        } ?: 0f

                        _telemetry.value = _telemetry.value.copy(
                            isPlaying = true,
                            sourceMode = mode,
                            playbackProgress = progress,
                            inputRms = inRms,
                            outputRms = outRms,
                            spectrumBars = smoothedBars.toList(),
                            detectedNote = dspProcessor.detectedNoteName,
                            detectedHz = dspProcessor.detectedPitchHz,
                            targetHz = dspProcessor.targetPitchHz,
                            audioSessionId = track.audioSessionId
                        )
                    }
                }
            } finally {
                runCatching { audioRecord?.stop(); audioRecord?.release() }
                runCatching { track.stop(); track.release() }
                _telemetry.value = _telemetry.value.copy(
                    isPlaying = false,
                    inputRms = 0f,
                    outputRms = 0f,
                    audioSessionId = 0
                )
            }
        }
    }

    fun stop() {
        playbackJob?.cancel()
        playbackJob = null
        _telemetry.value = _telemetry.value.copy(
            isPlaying = false,
            inputRms = 0f,
            outputRms = 0f
        )
    }

    private fun fillFromLoadedClip(
        clip: DecodedAudioClip,
        out: FloatArray,
        frames: Int,
        speedRate: Float
    ) {
        val data = clip.stereoInterleaved
        val totalFrames = data.size / 2
        if (totalFrames <= 1) {
            out.fill(0f)
            return
        }
        val step = speedRate.coerceIn(0.65f, 1.45f).toDouble()
        for (i in 0 until frames) {
            val idx0 = clipReadHead.toInt() % totalFrames
            val idx1 = (idx0 + 1) % totalFrames
            val frac = (clipReadHead - clipReadHead.toInt()).toFloat()
            out[i * 2] = data[idx0 * 2] * (1f - frac) + data[idx1 * 2] * frac
            out[i * 2 + 1] = data[idx0 * 2 + 1] * (1f - frac) + data[idx1 * 2 + 1] * frac
            clipReadHead += step
            if (clipReadHead >= totalFrames) {
                clipReadHead -= totalFrames
            }
        }
    }

    private fun computeRms(buf: FloatArray, frames: Int): Float {
        var sum = 0f
        val count = min(frames * 2, buf.size)
        for (i in 0 until count step 4) {
            val s = buf[i]
            sum += s * s
        }
        return sqrt(sum / (count / 4f).coerceAtLeast(1f)).coerceIn(0f, 1f)
    }

    private fun updateSpectrumBars(buf: FloatArray, frames: Int) {
        // Group signal sub-blocks & zero-crossings / energy into 20 lively responsive analyzer bars
        val bars = smoothedBars.size
        val step = (frames / bars).coerceAtLeast(1)
        for (b in 0 until bars) {
            var peak = 0f
            var diffSum = 0f
            val start = b * step
            val end = min(frames - 1, start + step)
            var prev = buf[start * 2]
            for (f in start until end) {
                val v = abs(buf[f * 2])
                if (v > peak) peak = v
                diffSum += abs(buf[f * 2] - prev)
                prev = buf[f * 2]
            }
            val energy = if (b < 5) peak else (peak * 0.65f + (diffSum / step) * (0.45f + b * 0.04f))
            val target = energy.coerceIn(0.04f, 1f)
            smoothedBars[b] = smoothedBars[b] * 0.55f + target * 0.45f
        }
    }
}
