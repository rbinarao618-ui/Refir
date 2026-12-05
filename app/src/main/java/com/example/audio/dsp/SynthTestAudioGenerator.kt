package com.example.audio.dsp

import com.example.audio.model.AudioSourceMode
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tanh

/**
 * Generates clean, musical 44.1kHz stereo audio stems mathematically in real time
 * so users can immediately audition every DSP effect (Autotune, Reverb, Phaser, Bitrate Crusher)
 * with zero external downloads or permissions.
 */
class SynthTestAudioGenerator(private val sampleRate: Float = 44100f) {

    companion object {
        private const val TWO_PI = (2.0 * PI).toFloat()
    }

    private var samplePos: Long = 0L
    private var phase1 = 0f
    private var phase2 = 0f
    private var phase3 = 0f
    private var phaseSub = 0f
    private var noiseSeed = 0x517cc1b7
    private var lpFilterL = 0f
    private var lpFilterR = 0f

    fun reset() {
        samplePos = 0L
        phase1 = 0f
        phase2 = 0f
        phase3 = 0f
        phaseSub = 0f
        lpFilterL = 0f
        lpFilterR = 0f
    }

    fun generateBlock(
        outInterleaved: FloatArray,
        frameCount: Int,
        mode: AudioSourceMode,
        speedRate: Float
    ) {
        val effectiveRate = speedRate.coerceIn(0.65f, 1.45f)
        when (mode) {
            AudioSourceMode.SYNTH_VOCAL -> renderVocaloidLead(outInterleaved, frameCount, effectiveRate)
            AudioSourceMode.SYNTH_AMBIENT -> renderAmbientPad(outInterleaved, frameCount, effectiveRate)
            AudioSourceMode.SYNTH_GROOVE -> renderGrooveBeat(outInterleaved, frameCount, effectiveRate)
            AudioSourceMode.SYNTH_RHODES -> renderRhodesArp(outInterleaved, frameCount, effectiveRate)
            else -> outInterleaved.fill(0f, 0, frameCount * 2)
        }
    }

    private fun renderVocaloidLead(out: FloatArray, frames: Int, speed: Float) {
        // Expressive pitch-gliding lead with subtle vibrato & off-pitch bends so Autotune shines!
        val notes = floatArrayOf(261.63f, 305.0f, 349.23f, 385.0f, 311.13f, 293.66f, 233.08f, 261.63f)
        val samplesPerStep = (sampleRate * 0.65f / speed).toLong().coerceAtLeast(1024L)

        for (i in 0 until frames) {
            val step = ((samplePos / samplesPerStep) % notes.size).toInt()
            val stepFrac = (samplePos % samplesPerStep).toFloat() / samplesPerStep.toFloat()
            val nextStep = (step + 1) % notes.size

            // Smooth portamento + slight expressive pitch drift for Autotune to catch & quantize
            val glide = if (stepFrac > 0.78f) ((stepFrac - 0.78f) / 0.22f) else 0f
            val baseFreq = notes[step] * (1f - glide) + notes[nextStep] * glide
            val vibrato = 1f + 0.022f * sin(TWO_PI * 5.2f * samplePos / sampleRate)
            val freq = baseFreq * vibrato

            phase1 = (phase1 + freq / sampleRate) % 1f
            phase2 = (phase2 + (freq * 0.5f) / sampleRate) % 1f

            // Formant-like vocal timbre (fundamental + 2nd/3rd harmonics)
            val voice = 0.52f * sin(TWO_PI * phase1) +
                0.28f * sin(TWO_PI * ((phase1 * 2f) % 1f)) +
                0.15f * sin(TWO_PI * ((phase1 * 3f) % 1f))
            val pad = 0.22f * sin(TWO_PI * phase2)
            val env = (1f - exp(-stepFrac * 18f)) * (1f - 0.25f * stepFrac)

            val s = (voice * env + pad) * 0.45f
            out[i * 2] = s
            out[i * 2 + 1] = s
            samplePos++
        }
    }

    private fun renderAmbientPad(out: FloatArray, frames: Int, speed: Float) {
        val chords = arrayOf(
            floatArrayOf(220f, 261.63f, 329.63f), // Am
            floatArrayOf(174.61f, 220f, 261.63f), // F
            floatArrayOf(196f, 246.94f, 293.66f), // G
            floatArrayOf(164.81f, 196f, 246.94f)  // Em
        )
        val chordSamples = (sampleRate * 2.2f / speed).toLong().coerceAtLeast(4096L)

        for (i in 0 until frames) {
            val chordIdx = ((samplePos / chordSamples) % chords.size).toInt()
            val chord = chords[chordIdx]
            val f1 = chord[0]
            val f2 = chord[1]
            val f3 = chord[2]

            phase1 = (phase1 + f1 / sampleRate) % 1f
            phase2 = (phase2 + f2 * 1.003f / sampleRate) % 1f
            phase3 = (phase3 + f3 * 0.997f / sampleRate) % 1f

            val rawL = (saw(phase1) * 0.35f + saw(phase2) * 0.32f + sin(TWO_PI * phase3) * 0.35f)
            val rawR = (saw(phase1 * 0.999f) * 0.35f + sin(TWO_PI * phase2) * 0.35f + saw(phase3) * 0.32f)

            lpFilterL += (rawL - lpFilterL) * 0.08f
            lpFilterR += (rawR - lpFilterR) * 0.08f

            out[i * 2] = lpFilterL * 0.45f
            out[i * 2 + 1] = lpFilterR * 0.45f
            samplePos++
        }
    }

    private fun renderGrooveBeat(out: FloatArray, frames: Int, speed: Float) {
        val bpm = 118f * speed
        val beatSamples = (sampleRate * 60f / bpm).toLong().coerceAtLeast(1024L)
        val sixteenthSamples = (beatSamples / 4L).coerceAtLeast(256L)
        val bassNotes = floatArrayOf(55f, 55f, 65.41f, 55f, 73.42f, 55f, 82.41f, 65.41f)

        for (i in 0 until frames) {
            val step = ((samplePos / sixteenthSamples) % 16L).toInt()
            val stepPos = (samplePos % sixteenthSamples).toFloat() / sampleRate
            val beatPos = (samplePos % beatSamples).toFloat() / sampleRate

            // Kick on 0, 4, 8, 12
            val kickFreq = 46f + 125f * exp(-beatPos * 28f)
            phase1 = (phase1 + kickFreq / sampleRate) % 1f
            val kick = sin(TWO_PI * phase1) * exp(-beatPos * 9f) * 0.65f

            // Snare on 4, 12
            noiseSeed = noiseSeed * 1664525 + 1013904223
            val noise = (((noiseSeed ushr 16) and 0xFFFF) / 65535f - 0.5f) * 2f
            val snareTrigger = step == 4 || step == 12
            val snare = if (snareTrigger) noise * exp(-stepPos * 22f) * 0.42f else 0f

            // Crisp hi-hat on odd 16ths
            val hat = if (step % 2 == 1) noise * exp(-stepPos * 45f) * 0.18f else 0f

            // Pluck bassline
            val bassFreq = bassNotes[step % bassNotes.size]
            phaseSub = (phaseSub + bassFreq / sampleRate) % 1f
            val bassEnv = exp(-stepPos * 7f)
            val bass = tanh((saw(phaseSub) * 1.4f).toDouble()).toFloat() * bassEnv * 0.35f

            val mix = (kick + snare + hat + bass) * 0.85f
            out[i * 2] = mix
            out[i * 2 + 1] = mix
            samplePos++
        }
    }

    private fun renderRhodesArp(out: FloatArray, frames: Int, speed: Float) {
        val arpNotes = floatArrayOf(261.63f, 329.63f, 392.00f, 493.88f, 392.00f, 329.63f, 293.66f, 349.23f)
        val noteSamples = (sampleRate * 0.36f / speed).toLong().coerceAtLeast(1024L)

        for (i in 0 until frames) {
            val idx = ((samplePos / noteSamples) % arpNotes.size).toInt()
            val t = (samplePos % noteSamples).toFloat() / sampleRate
            val freq = arpNotes[idx]

            phase1 = (phase1 + freq / sampleRate) % 1f
            phase2 = (phase2 + (freq * 2f) / sampleRate) % 1f
            val bell = sin(TWO_PI * phase2) * exp(-t * 14f) * 0.25f
            val body = sin(TWO_PI * phase1) * exp(-t * 3.8f) * 0.65f
            val s = (body + bell) * 0.55f

            out[i * 2] = s
            out[i * 2 + 1] = s * 0.96f
            samplePos++
        }
    }

    private fun saw(phase: Float): Float = 2f * (phase - 0.5f)
}
