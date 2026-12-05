package com.example.audio.dsp

import com.example.audio.model.EffectChainState
import com.example.audio.model.ModEffectMode
import com.example.audio.model.ToneFilterMode
import com.example.audio.model.TremoloWave
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * Pure-Kotlin real-time stereo PCM DSP effects chain at 44,100 Hz.
 * Zero per-sample heap allocations in [processBlock] for smooth, glitch-free audio.
 */
class RealTimeDspProcessor(private val sampleRate: Float = 44100f) {

    companion object {
        private const val TWO_PI = (2.0 * PI).toFloat()
    }

    // ---- Telemetry for UI meters & autotune pitch readout ----
    @Volatile
    var detectedPitchHz: Float = 0f
        private set

    @Volatile
    var targetPitchHz: Float = 0f
        private set

    @Volatile
    var detectedNoteName: String = "--"
        private set

    // ---- 1. Autotune DSP (YIN-style autocorrelation + dual-head granular pitch shifter) ----
    private val autotuneWindowSize = 1024
    private val autotuneBuf = FloatArray(autotuneWindowSize)
    private var autotuneWriteIdx = 0
    private var autotuneSampleCounter = 0
    private var currentPitchRatio = 1.0f

    private val pitchDelaySize = 4096
    private val pitchDelayMask = pitchDelaySize - 1
    private val pitchDelayL = FloatArray(pitchDelaySize)
    private val pitchDelayR = FloatArray(pitchDelaySize)
    private var pitchWriteIdx = 0
    private var pitchPhase = 0f

    // ---- 2. Phaser DSP (up to 8 cascaded 1st-order all-pass filters per channel) ----
    private val phaserMaxStages = 8
    private val phaserX1L = FloatArray(phaserMaxStages)
    private val phaserY1L = FloatArray(phaserMaxStages)
    private val phaserX1R = FloatArray(phaserMaxStages)
    private val phaserY1R = FloatArray(phaserMaxStages)
    private var phaserLastL = 0f
    private var phaserLastR = 0f
    private var phaserLfoPhase = 0f

    // ---- 3. Low-Quality / Bitrate Crusher DSP ----
    private var holdCounter = 0f
    private var heldL = 0f
    private var heldR = 0f
    private var lqLp1L = 0f
    private var lqLp2L = 0f
    private var lqLp1R = 0f
    private var lqLp2R = 0f
    private var lqPreEchoL = 0f
    private var lqPreEchoR = 0f

    // ---- 4. Chorus / Flanger Modulated Delay ----
    private val modBufSize = 4096
    private val modBufMask = modBufSize - 1
    private val modBufL = FloatArray(modBufSize)
    private val modBufR = FloatArray(modBufSize)
    private var modWriteIdx = 0
    private var modLfoPhase = 0f

    // ---- 5. Stereo Ping-Pong Delay ----
    private val delayBufSize = 65536 // ~1.48s at 44.1kHz
    private val delayBufMask = delayBufSize - 1
    private val delayBufL = FloatArray(delayBufSize)
    private val delayBufR = FloatArray(delayBufSize)
    private var delayWriteIdx = 0
    private var delayDampL = 0f
    private var delayDampR = 0f

    // ---- 6. Schroeder Stereo Reverb (4 expanded comb + 2 allpass per channel + predelay) ----
    private val preDelaySize = 16384 // up to ~370ms at 44.1kHz
    private val preDelayMask = preDelaySize - 1
    private val preDelayL = FloatArray(preDelaySize)
    private val preDelayR = FloatArray(preDelaySize)
    private var preDelayIdx = 0

    private val baseCombLengthsL = intArrayOf(1116, 1188, 1277, 1356)
    private val baseCombLengthsR = intArrayOf(1116 + 23, 1188 + 23, 1277 + 23, 1356 + 23)
    private val maxCombCap = 4096 // allows 2.8x larger chamber lengths for Unlimited Room mode
    private val combBufsL = Array(4) { FloatArray(maxCombCap) }
    private val combBufsR = Array(4) { FloatArray(maxCombCap) }
    private val combIdxL = IntArray(4)
    private val combIdxR = IntArray(4)
    private val combFilterL = FloatArray(4)
    private val combFilterR = FloatArray(4)

    private val apLengthsL = intArrayOf(556, 441)
    private val apLengthsR = intArrayOf(556 + 23, 441 + 23)
    private val apBufsL = Array(2) { FloatArray(apLengthsL[it]) }
    private val apBufsR = Array(2) { FloatArray(apLengthsR[it]) }
    private val apIdxL = IntArray(2)
    private val apIdxR = IntArray(2)

    // ---- 7. Sub-Bass Low-Shelf + Haas Spatial + 8D Orbit ----
    private var bassLpL = 0f
    private var bassLpR = 0f
    private val haasSize = 2048
    private val haasMask = haasSize - 1
    private val haasBufR = FloatArray(haasSize)
    private var haasIdx = 0
    private var orbitPhase = 0f

    // ---- 8. Drive / Filter / Tremolo / Vinyl ----
    private var driveToneL = 0f
    private var driveToneR = 0f
    private var tremoloPhase = 0f
    private var vinylSeed = 0x1234567
    private var vinylPink = 0f
    private var vinylCrackleEnv = 0f
    private var wowPhase = 0f
    private val wowBufSize = 2048
    private val wowBufMask = wowBufSize - 1
    private val wowBufL = FloatArray(wowBufSize)
    private val wowBufR = FloatArray(wowBufSize)
    private var wowWriteIdx = 0

    // Biquad filter states
    private var bqX1L = 0f; private var bqX2L = 0f; private var bqY1L = 0f; private var bqY2L = 0f
    private var bqX1R = 0f; private var bqX2R = 0f; private var bqY1R = 0f; private var bqY2R = 0f

    fun reset() {
        autotuneBuf.fill(0f)
        pitchDelayL.fill(0f)
        pitchDelayR.fill(0f)
        phaserX1L.fill(0f); phaserY1L.fill(0f); phaserX1R.fill(0f); phaserY1R.fill(0f)
        phaserLastL = 0f; phaserLastR = 0f
        modBufL.fill(0f); modBufR.fill(0f)
        delayBufL.fill(0f); delayBufR.fill(0f)
        preDelayL.fill(0f); preDelayR.fill(0f)
        combBufsL.forEach { it.fill(0f) }; combBufsR.forEach { it.fill(0f) }
        combFilterL.fill(0f); combFilterR.fill(0f)
        apBufsL.forEach { it.fill(0f) }; apBufsR.forEach { it.fill(0f) }
        haasBufR.fill(0f)
        wowBufL.fill(0f); wowBufR.fill(0f)
        heldL = 0f; heldR = 0f; lqLp1L = 0f; lqLp2L = 0f; lqLp1R = 0f; lqLp2R = 0f
        bassLpL = 0f; bassLpR = 0f
        bqX1L = 0f; bqX2L = 0f; bqY1L = 0f; bqY2L = 0f
        bqX1R = 0f; bqX2R = 0f; bqY1R = 0f; bqY2R = 0f
        detectedPitchHz = 0f
        targetPitchHz = 0f
        detectedNoteName = "--"
    }

    /**
     * Processes interleaved stereo floats `[L0, R0, L1, R1, ...]` in place.
     */
    fun processBlock(interleaved: FloatArray, frameCount: Int, state: EffectChainState) {
        if (!state.masterEnabled) {
            detectedPitchHz = 0f
            targetPitchHz = 0f
            detectedNoteName = "BYPASS"
            return
        }

        val inputGain = dbToLinear(state.master.inputGainDb)
        val outputGain = dbToLinear(state.master.outputGainDb)

        // Precompute block coefficients for Biquad Filter
        var b0 = 1f; var b1 = 0f; var b2 = 0f; var a1 = 0f; var a2 = 0f
        if (state.driveAndLoFi.filterEnabled) {
            val res = state.driveAndLoFi.filterResonance.coerceIn(0f, 1f)
            when (state.driveAndLoFi.filterMode) {
                ToneFilterMode.TELEPHONE -> {
                    val f0 = 1250f
                    val q = 1.1f + res * 2.4f
                    val w0 = TWO_PI * f0 / sampleRate
                    val alpha = sin(w0) / (2f * q)
                    val a0 = 1f + alpha
                    b0 = alpha / a0 * 2.1f
                    b1 = 0f
                    b2 = -alpha / a0 * 2.1f
                    a1 = (-2f * cos(w0)) / a0
                    a2 = (1f - alpha) / a0
                }
                ToneFilterMode.RADIO -> {
                    val f0 = 1750f
                    val q = 0.85f + res * 1.8f
                    val w0 = TWO_PI * f0 / sampleRate
                    val alpha = sin(w0) / (2f * q)
                    val a0 = 1f + alpha
                    b0 = alpha / a0 * 1.9f
                    b1 = 0f
                    b2 = -alpha / a0 * 1.9f
                    a1 = (-2f * cos(w0)) / a0
                    a2 = (1f - alpha) / a0
                }
                ToneFilterMode.UNDERWATER -> {
                    val f0 = 420f
                    val q = 0.707f + res * 2.2f
                    val w0 = TWO_PI * f0 / sampleRate
                    val cosW = cos(w0)
                    val alpha = sin(w0) / (2f * q)
                    val a0 = 1f + alpha
                    b0 = ((1f - cosW) * 0.5f) / a0 * 1.25f
                    b1 = (1f - cosW) / a0 * 1.25f
                    b2 = ((1f - cosW) * 0.5f) / a0 * 1.25f
                    a1 = (-2f * cosW) / a0
                    a2 = (1f - alpha) / a0
                }
                ToneFilterMode.MEGAPHONE -> {
                    val f0 = 1950f
                    val q = 1.6f + res * 3.0f
                    val w0 = TWO_PI * f0 / sampleRate
                    val alpha = sin(w0) / (2f * q)
                    val a0 = 1f + alpha
                    b0 = alpha / a0 * 2.6f
                    b1 = 0f
                    b2 = -alpha / a0 * 2.6f
                    a1 = (-2f * cos(w0)) / a0
                    a2 = (1f - alpha) / a0
                }
                ToneFilterMode.CRYSTAL_AIR -> {
                    val f0 = 3200f
                    val q = 0.7f + res * 1.4f
                    val w0 = TWO_PI * f0 / sampleRate
                    val cosW = cos(w0)
                    val alpha = sin(w0) / (2f * q)
                    val a0 = 1f + alpha
                    b0 = ((1f + cosW) * 0.5f) / a0
                    b1 = -(1f + cosW) / a0
                    b2 = ((1f + cosW) * 0.5f) / a0
                    a1 = (-2f * cosW) / a0
                    a2 = (1f - alpha) / a0
                }
            }
        }

        // Precompute Low-Quality coefficients
        val lqEnabled = state.lowQuality.enabled
        val lqHoldStep = if (lqEnabled) {
            (sampleRate / state.lowQuality.sampleRateHz.coerceIn(2200, 44100)).coerceAtLeast(1f)
        } else 1f
        val lqLevels = if (lqEnabled) {
            (1 shl (state.lowQuality.bitDepth.coerceIn(2, 16) - 1)).toFloat()
        } else 32768f
        val lqCutoffNorm = if (lqEnabled) {
            val nyq = state.lowQuality.sampleRateHz * 0.44f
            (1f - exp(-TWO_PI * nyq / sampleRate)).coerceIn(0.04f, 0.98f)
        } else 1f
        val lqArtifacts = state.lowQuality.codecArtifacts.coerceIn(0f, 1f)

        // Precompute Phaser LFO step
        val phaserStages = state.phaser.stages.coerceIn(4, 8)
        val phaserLfoInc = TWO_PI * state.phaser.rateHz.coerceIn(0.05f, 10f) / sampleRate

        // Precompute ModDelay (Chorus/Flanger)
        val isFlanger = state.chorusFlanger.mode == ModEffectMode.FLANGER
        val modBaseMs = if (isFlanger) 1.6f else 14.0f
        val modSwingMs = if (isFlanger) 4.2f else 9.0f
        val modLfoInc = TWO_PI * state.chorusFlanger.rateHz.coerceIn(0.05f, 8f) / sampleRate

        // Precompute Delay
        val delaySamples = ((state.delay.timeMs.coerceIn(40f, 1200f) / 1000f) * sampleRate).toInt()
            .coerceIn(64, delayBufSize - 2)
        val delayFb = state.delay.feedback.coerceIn(0f, 0.88f)
        val delayMix = state.delay.mix.coerceIn(0f, 1f)

        // Precompute Reverb (standard room vs unlimited infinite cosmic room)
        val reverbEnabled = state.reverb.enabled
        val unlimitedRoom = state.reverb.unlimitedRoom
        val roomNorm = state.reverb.roomSize.coerceIn(0f, 1f)
        val reverbRoom = if (unlimitedRoom) {
            0.9945f + roomNorm * 0.0050f // up to 0.9995f virtually infinite tail
        } else {
            0.68f + roomNorm * 0.28f
        }
        val combScale = if (unlimitedRoom) (1.75f + roomNorm * 0.95f) else 1.0f
        val reverbDamp = state.reverb.damping.coerceIn(0f, 1f) * if (unlimitedRoom) 0.35f else 0.72f
        val reverbWet = state.reverb.wetMix.coerceIn(0f, 1f) * if (unlimitedRoom) 0.95f else 0.85f
        val preDelaySamples = ((state.reverb.preDelayMs.coerceIn(0f, 250f) / 1000f) * sampleRate)
            .toInt().coerceIn(0, preDelaySize - 2)

        // Precompute Bass & 8D
        val bassAlpha = (1f - exp(-TWO_PI * state.bassAndSpace.bassFreqHz.coerceIn(40f, 140f) / sampleRate))
            .coerceIn(0.005f, 0.15f)
        val bassGain = state.bassAndSpace.bassStrength.coerceIn(0f, 1f) * 1.45f
        val orbitInc = TWO_PI * state.bassAndSpace.orbitRateHz.coerceIn(0.05f, 1.2f) / sampleRate

        // Precompute Tremolo & Vinyl
        val tremInc = TWO_PI * state.driveAndLoFi.tremoloRateHz.coerceIn(0.5f, 20f) / sampleRate
        val wowInc = TWO_PI * 1.35f / sampleRate

        for (i in 0 until frameCount) {
            val idxL = i * 2
            val idxR = idxL + 1
            var l = interleaved[idxL] * inputGain
            var r = interleaved[idxR] * inputGain

            // 1. AUTOTUNE (Pitch detect + granular scale-snap shifter)
            if (state.autotune.enabled) {
                val mono = 0.5f * (l + r)
                autotuneBuf[autotuneWriteIdx] = mono
                autotuneWriteIdx = (autotuneWriteIdx + 1) % autotuneWindowSize
                autotuneSampleCounter++
                if (autotuneSampleCounter >= 256) {
                    autotuneSampleCounter = 0
                    val f0 = detectFundamentalFreq()
                    if (f0 in 65f..950f) {
                        val target = snapFrequencyToScale(
                            freqHz = f0,
                            scaleIntervals = state.autotune.scale.intervals,
                            rootNote = state.autotune.rootNote
                        )
                        detectedPitchHz = f0
                        targetPitchHz = target
                        val desiredRatio = (target / f0).coerceIn(0.5f, 2.0f)
                        val speed = 0.08f + state.autotune.retuneSpeed.coerceIn(0f, 1f) * 0.88f
                        currentPitchRatio += (desiredRatio - currentPitchRatio) * speed
                    } else {
                        currentPitchRatio += (1.0f - currentPitchRatio) * 0.08f
                    }
                }

                // Dual-tap crossfaded delay-line pitch shifter
                pitchDelayL[pitchWriteIdx] = l
                pitchDelayR[pitchWriteIdx] = r
                val windowLen = 1024f
                val phaseRate = (1f - currentPitchRatio) / windowLen
                pitchPhase = (pitchPhase + phaseRate)
                if (pitchPhase >= 1f) pitchPhase -= 1f
                if (pitchPhase < 0f) pitchPhase += 1f

                val p1 = pitchPhase
                val p2 = if (p1 >= 0.5f) p1 - 0.5f else p1 + 0.5f
                val w1 = 1f - abs(2f * p1 - 1f)
                val w2 = 1f - abs(2f * p2 - 1f)

                val d1 = p1 * windowLen
                val d2 = p2 * windowLen
                val shiftedL = readLinear(pitchDelayL, pitchWriteIdx, d1, pitchDelayMask) * w1 +
                    readLinear(pitchDelayL, pitchWriteIdx, d2, pitchDelayMask) * w2
                val shiftedR = readLinear(pitchDelayR, pitchWriteIdx, d1, pitchDelayMask) * w1 +
                    readLinear(pitchDelayR, pitchWriteIdx, d2, pitchDelayMask) * w2
                pitchWriteIdx = (pitchWriteIdx + 1) and pitchDelayMask

                val wet = state.autotune.mix.coerceIn(0f, 1f)
                l = l * (1f - wet) + shiftedL * wet
                r = r * (1f - wet) + shiftedR * wet
            } else {
                detectedPitchHz = 0f
                targetPitchHz = 0f
                detectedNoteName = "--"
            }

            // 2. TUBE OVERDRIVE / SATURATION
            if (state.driveAndLoFi.overdriveEnabled) {
                val drive = 1f + state.driveAndLoFi.drive.coerceIn(0f, 1f) * 9.0f
                val satL = tanh((l * drive + 0.04f).toDouble()).toFloat() - 0.03f
                val satR = tanh((r * drive + 0.04f).toDouble()).toFloat() - 0.03f
                val tone = state.driveAndLoFi.tone.coerceIn(0f, 1f)
                val lpAlpha = 0.08f + tone * 0.78f
                driveToneL += (satL - driveToneL) * lpAlpha
                driveToneR += (satR - driveToneR) * lpAlpha
                val norm = 1f / tanh(drive.toDouble()).toFloat().coerceAtLeast(0.4f)
                l = driveToneL * norm * 0.85f
                r = driveToneR * norm * 0.85f
            }

            // 3. TONE / BANDPASS FILTER (Telephone / Radio / Underwater / Megaphone)
            if (state.driveAndLoFi.filterEnabled) {
                val yL = b0 * l + b1 * bqX1L + b2 * bqX2L - a1 * bqY1L - a2 * bqY2L
                bqX2L = bqX1L; bqX1L = l; bqY2L = bqY1L; bqY1L = yL
                val yR = b0 * r + b1 * bqX1R + b2 * bqX2R - a1 * bqY1R - a2 * bqY2R
                bqX2R = bqX1R; bqX1R = r; bqY2R = bqY1R; bqY1R = yR
                l = yL
                r = yR
            }

            // 4. PHASER (4..8 stage all-pass cascade with stereo phase offset)
            if (state.phaser.enabled) {
                phaserLfoPhase += phaserLfoInc
                if (phaserLfoPhase >= TWO_PI) phaserLfoPhase -= TWO_PI

                val lfoL = 0.5f * (1f + sin(phaserLfoPhase))
                val lfoR = 0.5f * (1f + sin(phaserLfoPhase + 1.35f))
                val depth = state.phaser.depth.coerceIn(0f, 1f)
                val fb = state.phaser.feedback.coerceIn(0f, 0.9f)

                val minFreq = 220f
                val maxFreq = 220f + depth * 3200f
                val freqL = minFreq + (maxFreq - minFreq) * lfoL * lfoL
                val freqR = minFreq + (maxFreq - minFreq) * lfoR * lfoR
                val tanL = (PI * freqL / sampleRate).toFloat().coerceIn(0.01f, 1.2f)
                val tanR = (PI * freqR / sampleRate).toFloat().coerceIn(0.01f, 1.2f)
                val coeffL = (1f - tanL) / (1f + tanL)
                val coeffR = (1f - tanR) / (1f + tanR)

                var apL = l + phaserLastL * fb
                var apR = r + phaserLastR * fb
                for (s in 0 until phaserStages) {
                    val outL = coeffL * apL + phaserX1L[s] - coeffL * phaserY1L[s]
                    phaserX1L[s] = apL
                    phaserY1L[s] = outL
                    apL = outL

                    val outR = coeffR * apR + phaserX1R[s] - coeffR * phaserY1R[s]
                    phaserX1R[s] = apR
                    phaserY1R[s] = outR
                    apR = outR
                }
                phaserLastL = apL.coerceIn(-1.5f, 1.5f)
                phaserLastR = apR.coerceIn(-1.5f, 1.5f)

                val wet = state.phaser.mix.coerceIn(0f, 1f)
                l = l * (1f - wet * 0.5f) + apL * wet * 0.7f
                r = r * (1f - wet * 0.5f) + apR * wet * 0.7f
            }

            // 5. CHORUS / JET FLANGER
            if (state.chorusFlanger.enabled) {
                modLfoPhase += modLfoInc
                if (modLfoPhase >= TWO_PI) modLfoPhase -= TWO_PI

                val modDepth = state.chorusFlanger.depth.coerceIn(0f, 1f)
                val modFb = if (isFlanger) state.chorusFlanger.feedback.coerceIn(0f, 0.85f) else 0.12f
                val delayMsL = modBaseMs + modSwingMs * modDepth * (0.5f + 0.5f * sin(modLfoPhase))
                val delayMsR = modBaseMs + modSwingMs * modDepth * (0.5f + 0.5f * cos(modLfoPhase))
                val dSamL = (delayMsL / 1000f * sampleRate).coerceIn(1f, (modBufSize - 4).toFloat())
                val dSamR = (delayMsR / 1000f * sampleRate).coerceIn(1f, (modBufSize - 4).toFloat())

                val delayedL = readLinear(modBufL, modWriteIdx, dSamL, modBufMask)
                val delayedR = readLinear(modBufR, modWriteIdx, dSamR, modBufMask)
                modBufL[modWriteIdx] = (l + delayedL * modFb).coerceIn(-1.5f, 1.5f)
                modBufR[modWriteIdx] = (r + delayedR * modFb).coerceIn(-1.5f, 1.5f)
                modWriteIdx = (modWriteIdx + 1) and modBufMask

                val wet = state.chorusFlanger.mix.coerceIn(0f, 1f)
                l = l * (1f - wet * 0.4f) + delayedL * wet
                r = r * (1f - wet * 0.4f) + delayedR * wet
            }

            // 6. VINYL LO-FI & TAPE WOW/FLUTTER
            if (state.driveAndLoFi.vinylEnabled) {
                wowPhase += wowInc
                if (wowPhase >= TWO_PI) wowPhase -= TWO_PI
                wowBufL[wowWriteIdx] = l
                wowBufR[wowWriteIdx] = r
                val wowDepthSamples = 2f + state.driveAndLoFi.tapeWow.coerceIn(0f, 1f) * 34f
                val wowOffset = 40f + wowDepthSamples * (0.65f * sin(wowPhase) + 0.35f * sin(wowPhase * 2.7f))
                l = readLinear(wowBufL, wowWriteIdx, wowOffset, wowBufMask)
                r = readLinear(wowBufR, wowWriteIdx, wowOffset, wowBufMask)
                wowWriteIdx = (wowWriteIdx + 1) and wowBufMask

                // Deterministic sparse vinyl crackle + warm pink hiss
                vinylSeed = vinylSeed * 1664525 + 1013904223
                val rand = ((vinylSeed ushr 16) and 0xFFFF) / 65535f - 0.5f
                vinylPink = vinylPink * 0.94f + rand * 0.06f
                val crackle = state.driveAndLoFi.vinylCrackle.coerceIn(0f, 1f)
                if (abs(rand) > (0.4975f - crackle * 0.004f)) {
                    vinylCrackleEnv = (0.12f + crackle * 0.22f) * sign(rand)
                } else {
                    vinylCrackleEnv *= 0.88f
                }
                val noise = vinylPink * 0.03f * crackle + vinylCrackleEnv
                l += noise
                r += noise * 0.92f
            }

            // 7. LOW-QUALITY / BITRATE CRUSHER (4 kbps .. 320 kbps)
            if (lqEnabled) {
                // 2-pole anti-nyquist lowpass modeling low-bitrate spectral truncation
                lqLp1L += (l - lqLp1L) * lqCutoffNorm
                lqLp2L += (lqLp1L - lqLp2L) * lqCutoffNorm
                lqLp1R += (r - lqLp1R) * lqCutoffNorm
                lqLp2R += (lqLp1R - lqLp2R) * lqCutoffNorm

                // Sample-and-hold decimation
                holdCounter += 1f
                if (holdCounter >= lqHoldStep) {
                    holdCounter -= lqHoldStep
                    // Optional u-law-style companding + quantization
                    val qL = quantizeSample(lqLp2L, lqLevels, lqArtifacts)
                    val qR = quantizeSample(lqLp2R, lqLevels, lqArtifacts)
                    // Subtle codec pre-echo / metallic ringing at very low bitrates
                    heldL = qL * (1f - 0.18f * lqArtifacts) + lqPreEchoL * (0.18f * lqArtifacts)
                    heldR = qR * (1f - 0.18f * lqArtifacts) + lqPreEchoR * (0.18f * lqArtifacts)
                    lqPreEchoL = qL
                    lqPreEchoR = qR
                }
                l = heldL
                r = heldR
            }

            // 8. TREMOLO / GATE CHOPPER
            if (state.driveAndLoFi.tremoloEnabled) {
                tremoloPhase += tremInc
                if (tremoloPhase >= TWO_PI) tremoloPhase -= TWO_PI
                val depth = state.driveAndLoFi.tremoloDepth.coerceIn(0f, 1f)
                val mod = when (state.driveAndLoFi.tremoloWave) {
                    TremoloWave.SINE -> 1f - depth * 0.5f * (1f - sin(tremoloPhase))
                    TremoloWave.CHOPPER -> {
                        val sq = if (sin(tremoloPhase) >= 0f) 1f else 0.08f
                        1f - depth * (1f - sq)
                    }
                }
                l *= mod
                r *= mod
            }

            // 9. SUB-BASS BOOST & 3D SPATIAL / 8D ORBIT
            if (state.bassAndSpace.bassEnabled) {
                bassLpL += (l - bassLpL) * bassAlpha
                bassLpR += (r - bassLpR) * bassAlpha
                l += bassLpL * bassGain
                r += bassLpR * bassGain
            }

            if (state.bassAndSpace.spatialEnabled || state.bassAndSpace.autoOrbit8D) {
                haasBufR[haasIdx] = r
                val haasDelay = if (state.bassAndSpace.spatialEnabled) {
                    (state.bassAndSpace.spatialWidth * 420f).toInt().coerceIn(8, haasSize - 2)
                } else 180
                val readIdx = (haasIdx - haasDelay) and haasMask
                val delayedR = haasBufR[readIdx]
                haasIdx = (haasIdx + 1) and haasMask

                val mid = 0.5f * (l + delayedR)
                val side = 0.5f * (l - delayedR) * (1f + state.bassAndSpace.spatialWidth * 0.85f)
                l = mid + side
                r = mid - side

                if (state.bassAndSpace.autoOrbit8D) {
                    orbitPhase += orbitInc
                    if (orbitPhase >= TWO_PI) orbitPhase -= TWO_PI
                    val pan = sin(orbitPhase) // -1..+1
                    val gainL = sqrt(0.5f * (1f - pan * 0.78f))
                    val gainR = sqrt(0.5f * (1f + pan * 0.78f))
                    l *= gainL * 1.15f
                    r *= gainR * 1.15f
                }
            }

            // 10. PING-PONG / STEREO DELAY
            if (state.delay.enabled) {
                val readPos = (delayWriteIdx - delaySamples) and delayBufMask
                val dL = delayBufL[readPos]
                val dR = delayBufR[readPos]
                delayDampL = delayDampL * 0.35f + dL * 0.65f
                delayDampR = delayDampR * 0.35f + dR * 0.65f
                if (state.delay.pingPong) {
                    delayBufL[delayWriteIdx] = (l + delayDampR * delayFb).coerceIn(-1.5f, 1.5f)
                    delayBufR[delayWriteIdx] = (r * 0.65f + delayDampL * delayFb).coerceIn(-1.5f, 1.5f)
                } else {
                    delayBufL[delayWriteIdx] = (l + delayDampL * delayFb).coerceIn(-1.5f, 1.5f)
                    delayBufR[delayWriteIdx] = (r + delayDampR * delayFb).coerceIn(-1.5f, 1.5f)
                }
                delayWriteIdx = (delayWriteIdx + 1) and delayBufMask
                l += dL * delayMix
                r += dR * delayMix
            }

            // 11. SCHROEDER STEREO REVERB (supports Unlimited Room infinite tank)
            if (reverbEnabled) {
                preDelayL[preDelayIdx] = l
                preDelayR[preDelayIdx] = r
                val pdRead = (preDelayIdx - preDelaySamples) and preDelayMask
                val driveScale = if (unlimitedRoom) 0.22f else 0.28f
                val inL = preDelayL[pdRead] * driveScale
                val inR = preDelayR[pdRead] * driveScale
                preDelayIdx = (preDelayIdx + 1) and preDelayMask

                var accL = 0f
                var accR = 0f
                for (c in 0 until 4) {
                    val lenL = (baseCombLengthsL[c] * combScale).toInt().coerceIn(256, maxCombCap - 1)
                    val idxC = combIdxL[c] % lenL
                    val outCL = combBufsL[c][idxC]
                    combFilterL[c] = outCL * (1f - reverbDamp) + combFilterL[c] * reverbDamp
                    val nextL = inL + combFilterL[c] * reverbRoom
                    combBufsL[c][idxC] = if (unlimitedRoom) tanh(nextL.toDouble()).toFloat() else nextL
                    combIdxL[c] = (idxC + 1) % lenL
                    accL += outCL

                    val lenR = (baseCombLengthsR[c] * combScale).toInt().coerceIn(256, maxCombCap - 1)
                    val idxCR = combIdxR[c] % lenR
                    val outCR = combBufsR[c][idxCR]
                    combFilterR[c] = outCR * (1f - reverbDamp) + combFilterR[c] * reverbDamp
                    val nextR = inR + combFilterR[c] * reverbRoom
                    combBufsR[c][idxCR] = if (unlimitedRoom) tanh(nextR.toDouble()).toFloat() else nextR
                    combIdxR[c] = (idxCR + 1) % lenR
                    accR += outCR
                }

                for (a in 0 until 2) {
                    val iAL = apIdxL[a]
                    val bufAL = apBufsL[a][iAL]
                    val outAL = -accL + bufAL
                    apBufsL[a][iAL] = accL + bufAL * 0.5f
                    apIdxL[a] = (iAL + 1) % apLengthsL[a]
                    accL = outAL

                    val iAR = apIdxR[a]
                    val bufAR = apBufsR[a][iAR]
                    val outAR = -accR + bufAR
                    apBufsR[a][iAR] = accR + bufAR * 0.5f
                    apIdxR[a] = (iAR + 1) % apLengthsR[a]
                    accR = outAR
                }

                val dryGain = (1f - state.reverb.wetMix.coerceIn(0f, 1f) * 0.65f).coerceIn(0.25f, 1f)
                l = l * dryGain + accL * reverbWet
                r = r * dryGain + accR * reverbWet
            }

            // 12. MASTER GAIN + SOFT LIMITER + NaN GUARD
            l *= outputGain
            r *= outputGain
            if (state.master.limiterEnabled) {
                l = softLimit(l)
                r = softLimit(r)
            } else {
                l = l.coerceIn(-1f, 1f)
                r = r.coerceIn(-1f, 1f)
            }

            interleaved[idxL] = if (l.isFinite()) l else 0f
            interleaved[idxR] = if (r.isFinite()) r else 0f
        }
    }

    private fun readLinear(buf: FloatArray, writeIdx: Int, delaySamples: Float, mask: Int): Float {
        val intDelay = delaySamples.toInt()
        val frac = delaySamples - intDelay
        val idxA = (writeIdx - intDelay) and mask
        val idxB = (writeIdx - intDelay - 1) and mask
        return buf[idxA] * (1f - frac) + buf[idxB] * frac
    }

    private fun quantizeSample(x: Float, levels: Float, artifactMix: Float): Float {
        val clamped = x.coerceIn(-1f, 1f)
        // Blend linear quantization with mu-law nonlinear companding for genuine codec grit
        val mu = 48f
        val compressed = sign(clamped) * (ln(1f + mu * abs(clamped)) / ln(1f + mu))
        val mixed = clamped * (1f - artifactMix * 0.65f) + compressed * (artifactMix * 0.65f)
        val q = (mixed * levels).roundToInt().toFloat() / levels
        return if (artifactMix > 0.1f) {
            val expVal = sign(q) * ((1f + mu).pow(abs(q)) - 1f) / mu
            q * (1f - artifactMix * 0.55f) + expVal * (artifactMix * 0.55f)
        } else q
    }

    private fun detectFundamentalFreq(): Float {
        val minLag = (sampleRate / 900f).toInt().coerceAtLeast(32)
        val maxLag = (sampleRate / 70f).toInt().coerceAtMost(autotuneWindowSize / 2 - 1)

        // Check signal energy first so silence doesn't track noise
        var energy = 0f
        for (i in 0 until autotuneWindowSize step 2) {
            val s = autotuneBuf[i]
            energy += s * s
        }
        if (energy < 0.04f) {
            detectedNoteName = "--"
            return 0f
        }

        var bestLag = -1
        var bestCorr = 0f
        var zeroLagEnergy = 0f
        for (i in 0 until autotuneWindowSize / 2 step 2) {
            val s = autotuneBuf[(autotuneWriteIdx + i) % autotuneWindowSize]
            zeroLagEnergy += s * s
        }
        if (zeroLagEnergy < 1e-5f) return 0f

        for (lag in minLag..maxLag step 2) {
            var corr = 0f
            for (i in 0 until autotuneWindowSize / 2 step 2) {
                val a = autotuneBuf[(autotuneWriteIdx + i) % autotuneWindowSize]
                val b = autotuneBuf[(autotuneWriteIdx + i + lag) % autotuneWindowSize]
                corr += a * b
            }
            val normalized = corr / zeroLagEnergy
            if (normalized > bestCorr) {
                bestCorr = normalized
                bestLag = lag
            }
        }
        if (bestLag <= 0 || bestCorr < 0.42f) return 0f
        return sampleRate / bestLag.toFloat()
    }

    private fun snapFrequencyToScale(freqHz: Float, scaleIntervals: IntArray, rootNote: Int): Float {
        val midiFloat = 69f + 12f * (ln(freqHz / 440f) / ln(2f))
        val baseOctave = (midiFloat / 12f).toInt() - 1
        var bestMidi = midiFloat.roundToInt()
        var bestDist = Float.MAX_VALUE

        for (oct in (baseOctave - 1)..(baseOctave + 2)) {
            for (interval in scaleIntervals) {
                val candidateMidi = oct * 12 + rootNote + interval
                val dist = abs(midiFloat - candidateMidi)
                if (dist < bestDist) {
                    bestDist = dist
                    bestMidi = candidateMidi
                }
            }
        }

        val noteIdx = ((bestMidi % 12) + 12) % 12
        val octave = (bestMidi / 12) - 1
        detectedNoteName = "${com.example.audio.model.AutotuneState.NOTE_NAMES[noteIdx]}$octave"
        return 440f * 2f.pow((bestMidi - 69f) / 12f)
    }

    private fun dbToLinear(db: Float): Float = 10f.pow(db / 20f)

    private fun softLimit(x: Float): Float {
        val ax = abs(x)
        return if (ax <= 0.82f) x else sign(x) * (0.82f + 0.16f * tanh(((ax - 0.82f) * 4f).toDouble()).toFloat())
    }
}
