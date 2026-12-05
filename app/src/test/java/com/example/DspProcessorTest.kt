package com.example

import com.example.audio.dsp.RealTimeDspProcessor
import com.example.audio.dsp.SynthTestAudioGenerator
import com.example.audio.model.AudioSourceMode
import com.example.audio.model.AutotuneState
import com.example.audio.model.EffectChainState
import com.example.audio.model.LowQualityState
import com.example.audio.model.MusicalScale
import com.example.audio.model.PhaserState
import com.example.audio.model.ReverbState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class DspProcessorTest {

    @Test
    fun bypassLeavesAudioBufferUnchanged() {
        val processor = RealTimeDspProcessor(44100f)
        val generator = SynthTestAudioGenerator(44100f)
        val buffer = FloatArray(512 * 2)
        generator.generateBlock(buffer, 512, AudioSourceMode.SYNTH_VOCAL, 1.0f)
        val original = buffer.copyOf()

        val bypassed = EffectChainState(
            masterEnabled = false,
            reverb = ReverbState(enabled = true),
            lowQuality = LowQualityState(enabled = true).withBitrate(8)
        )
        processor.processBlock(buffer, 512, bypassed)

        for (i in buffer.indices) {
            assertEquals(original[i], buffer[i], 1e-6f)
        }
    }

    @Test
    fun lowQualityBitrateScalingProducesFiniteQuantizedOutput() {
        val processor = RealTimeDspProcessor(44100f)
        val generator = SynthTestAudioGenerator(44100f)
        val buffer = FloatArray(512 * 2)
        generator.generateBlock(buffer, 512, AudioSourceMode.SYNTH_GROOVE, 1.0f)

        val lqState = EffectChainState(
            masterEnabled = true,
            reverb = ReverbState(enabled = false),
            lowQuality = LowQualityState(enabled = true, linkParamsToBitrate = true).withBitrate(8)
        )
        assertTrue(lqState.lowQuality.sampleRateHz < 8000)
        assertTrue(lqState.lowQuality.bitDepth <= 5)

        processor.processBlock(buffer, 512, lqState)
        assertTrue(buffer.all { it.isFinite() && abs(it) <= 1.0f })
    }

    @Test
    fun stackedEffectsChainRemainsBoundedAndFinite() {
        val processor = RealTimeDspProcessor(44100f)
        val generator = SynthTestAudioGenerator(44100f)
        val buffer = FloatArray(512 * 2)

        val heavyState = EffectChainState(
            masterEnabled = true,
            reverb = ReverbState(enabled = true, roomSize = 0.9f, wetMix = 0.7f),
            autotune = AutotuneState(enabled = true, scale = MusicalScale.MINOR, rootNote = 0, retuneSpeed = 1.0f),
            phaser = PhaserState(enabled = true, stages = 8, depth = 0.9f, feedback = 0.75f, mix = 0.8f),
            lowQuality = LowQualityState(enabled = true).withBitrate(24)
        )

        repeat(10) {
            generator.generateBlock(buffer, 512, AudioSourceMode.SYNTH_VOCAL, 1.0f)
            processor.processBlock(buffer, 512, heavyState)
            assertTrue(buffer.all { it.isFinite() && abs(it) <= 1.0f })
        }
    }

    @Test
    fun unlimitedRoomReverbSustainsTailAndRemainsBounded() {
        val processor = RealTimeDspProcessor(44100f)
        val generator = SynthTestAudioGenerator(44100f)
        val buffer = FloatArray(512 * 2)

        val unlimitedState = EffectChainState(
            masterEnabled = true,
            reverb = ReverbState(
                enabled = true,
                roomSize = 1.0f,
                damping = 0.08f,
                wetMix = 0.80f,
                preDelayMs = 20f,
                unlimitedRoom = true
            )
        )

        // Feed audio blocks to charge the unlimited tank
        repeat(12) {
            generator.generateBlock(buffer, 512, AudioSourceMode.SYNTH_AMBIENT, 1.0f)
            processor.processBlock(buffer, 512, unlimitedState)
        }

        // Feed silent blocks; reverb tail should remain alive and finite
        repeat(20) {
            buffer.fill(0f)
            processor.processBlock(buffer, 512, unlimitedState)
            assertTrue(buffer.all { it.isFinite() && abs(it) <= 1.0f })
        }
        val tailEnergy = buffer.sumOf { (it * it).toDouble() }
        assertTrue("Expected sustained reverb tail energy, got $tailEnergy", tailEnergy > 0.01)
    }
}
