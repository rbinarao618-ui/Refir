package com.example.audio.model

import kotlin.math.pow
import kotlin.math.roundToInt

enum class ReverbPresetType(val label: String, val size: Float, val damp: Float, val preDelayMs: Float) {
    ROOM("Room", 0.38f, 0.55f, 12f),
    STUDIO("Studio", 0.55f, 0.45f, 18f),
    HALL("Concert Hall", 0.78f, 0.35f, 32f),
    CATHEDRAL("Cathedral", 0.94f, 0.22f, 55f),
    PLATE("Vintage Plate", 0.68f, 0.18f, 8f),
    UNLIMITED("Unlimited ∞", 1.0f, 0.08f, 75f)
}

enum class MusicalScale(val label: String, val intervals: IntArray) {
    CHROMATIC("Chromatic", intArrayOf(0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11)),
    MAJOR("Major", intArrayOf(0, 2, 4, 5, 7, 9, 11)),
    MINOR("Natural Minor", intArrayOf(0, 2, 3, 5, 7, 8, 10)),
    PENTATONIC_MINOR("Minor Pentatonic", intArrayOf(0, 3, 5, 7, 10)),
    DORIAN("Dorian", intArrayOf(0, 2, 3, 5, 7, 9, 10)),
    HARMONIC_MINOR("Harmonic Minor", intArrayOf(0, 2, 3, 5, 7, 8, 11))
}

enum class ModEffectMode(val label: String) {
    CHORUS("Tape Chorus"),
    FLANGER("Jet Flanger")
}

enum class TremoloWave(val label: String) {
    SINE("Smooth Sine"),
    CHOPPER("Gate Chopper")
}

enum class ToneFilterMode(val label: String) {
    TELEPHONE("Telephone 300-3kHz"),
    RADIO("Vintage AM Radio"),
    UNDERWATER("Underwater Submerge"),
    MEGAPHONE("Street Megaphone"),
    CRYSTAL_AIR("Crystal High Air")
}

enum class AudioSourceMode(val label: String) {
    SYNTH_VOCAL("Vocaloid Synth"),
    SYNTH_AMBIENT("Ambient Pad"),
    SYNTH_GROOVE("Bass & Beat"),
    SYNTH_RHODES("Electric Rhodes"),
    LOCAL_FILE("Local Audio File"),
    MIC_LIVE("Live Mic Input")
}

data class ReverbState(
    val enabled: Boolean = true,
    val roomSize: Float = 0.72f,
    val damping: Float = 0.35f,
    val wetMix: Float = 0.38f,
    val preDelayMs: Float = 24f,
    val unlimitedRoom: Boolean = false,
    val preset: ReverbPresetType = ReverbPresetType.HALL
)

data class AutotuneState(
    val enabled: Boolean = false,
    val scale: MusicalScale = MusicalScale.MINOR,
    val rootNote: Int = 0, // 0 = C, 1 = C#, ... 11 = B
    val retuneSpeed: Float = 0.85f, // 0.05 = subtle, 1.0 = hard T-Pain snap
    val formantPreserve: Float = 0.5f,
    val mix: Float = 1.0f
) {
    val rootNoteName: String
        get() = NOTE_NAMES[rootNote.coerceIn(0, 11)]

    companion object {
        val NOTE_NAMES = arrayOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")
    }
}

data class PhaserState(
    val enabled: Boolean = false,
    val rateHz: Float = 0.75f,
    val depth: Float = 0.80f,
    val feedback: Float = 0.55f,
    val stages: Int = 6, // 4, 6, 8
    val mix: Float = 0.65f
)

data class LowQualityState(
    val enabled: Boolean = false,
    val targetBitrateKbps: Int = 24, // 4 kbps to 320 kbps
    val bitDepth: Int = 6, // 2 to 16 bits
    val sampleRateHz: Int = 8000, // 2200 Hz to 44100 Hz
    val codecArtifacts: Float = 0.55f, // 0..1 μ-law / pre-echo grit
    val linkParamsToBitrate: Boolean = true
) {
    fun withBitrate(kbps: Int): LowQualityState {
        val clamped = kbps.coerceIn(4, 320)
        if (!linkParamsToBitrate) return copy(targetBitrateKbps = clamped)
        val norm = ((clamped - 4f) / (320f - 4f)).coerceIn(0f, 1f)
        val curved = norm.pow(0.75f)
        val derivedSampleRate = (2400f + curved * (44100f - 2400f)).roundToInt().coerceIn(2400, 44100)
        val derivedBitDepth = (2.5f + norm.pow(0.55f) * 13.5f).roundToInt().coerceIn(2, 16)
        val derivedArtifacts = (1f - norm.pow(0.45f)).coerceIn(0f, 0.95f)
        return copy(
            targetBitrateKbps = clamped,
            sampleRateHz = derivedSampleRate,
            bitDepth = derivedBitDepth,
            codecArtifacts = derivedArtifacts
        )
    }
}

data class DelayState(
    val enabled: Boolean = false,
    val timeMs: Float = 280f,
    val feedback: Float = 0.42f,
    val mix: Float = 0.32f,
    val pingPong: Boolean = true
)

data class ChorusFlangerState(
    val enabled: Boolean = false,
    val mode: ModEffectMode = ModEffectMode.CHORUS,
    val rateHz: Float = 0.9f,
    val depth: Float = 0.65f,
    val feedback: Float = 0.35f,
    val mix: Float = 0.48f
)

data class BassAndSpaceState(
    val bassEnabled: Boolean = false,
    val bassStrength: Float = 0.65f,
    val bassFreqHz: Float = 75f,
    val spatialEnabled: Boolean = false,
    val spatialWidth: Float = 0.70f,
    val autoOrbit8D: Boolean = false,
    val orbitRateHz: Float = 0.22f
)

data class DriveAndLoFiState(
    val overdriveEnabled: Boolean = false,
    val drive: Float = 0.45f,
    val tone: Float = 0.55f,
    val tremoloEnabled: Boolean = false,
    val tremoloRateHz: Float = 5.5f,
    val tremoloDepth: Float = 0.65f,
    val tremoloWave: TremoloWave = TremoloWave.SINE,
    val vinylEnabled: Boolean = false,
    val vinylCrackle: Float = 0.40f,
    val tapeWow: Float = 0.45f,
    val filterEnabled: Boolean = false,
    val filterMode: ToneFilterMode = ToneFilterMode.TELEPHONE,
    val filterResonance: Float = 0.45f
)

data class MasterOutputState(
    val inputGainDb: Float = 0f,
    val outputGainDb: Float = 0f,
    val limiterEnabled: Boolean = true,
    val speedRate: Float = 1.0f // 0.70f (Slowed) to 1.35f (Nightcore)
)

data class EffectChainState(
    val masterEnabled: Boolean = true,
    val globalSystemFxEnabled: Boolean = true,
    val persistentToggleNotification: Boolean = false,
    val activePresetId: String = "studio_reverb",
    val reverb: ReverbState = ReverbState(),
    val autotune: AutotuneState = AutotuneState(),
    val phaser: PhaserState = PhaserState(),
    val lowQuality: LowQualityState = LowQualityState(),
    val delay: DelayState = DelayState(),
    val chorusFlanger: ChorusFlangerState = ChorusFlangerState(),
    val bassAndSpace: BassAndSpaceState = BassAndSpaceState(),
    val driveAndLoFi: DriveAndLoFiState = DriveAndLoFiState(),
    val master: MasterOutputState = MasterOutputState()
) {
    fun activeModuleCount(): Int {
        var count = 0
        if (reverb.enabled) count++
        if (autotune.enabled) count++
        if (phaser.enabled) count++
        if (lowQuality.enabled) count++
        if (delay.enabled) count++
        if (chorusFlanger.enabled) count++
        if (bassAndSpace.bassEnabled) count++
        if (bassAndSpace.spatialEnabled || bassAndSpace.autoOrbit8D) count++
        if (driveAndLoFi.overdriveEnabled) count++
        if (driveAndLoFi.tremoloEnabled) count++
        if (driveAndLoFi.vinylEnabled) count++
        if (driveAndLoFi.filterEnabled) count++
        return count
    }

    fun activeSummary(): String {
        if (!masterEnabled) return "Bypassed (Clean Signal)"
        val tags = buildList {
            if (reverb.enabled) add(if (reverb.unlimitedRoom) "Unlimited Reverb" else "Reverb")
            if (autotune.enabled) add("Autotune ${autotune.rootNoteName}")
            if (phaser.enabled) add("Phaser")
            if (lowQuality.enabled) add("${lowQuality.targetBitrateKbps} kbps Lo-Fi")
            if (delay.enabled) add("Delay")
            if (chorusFlanger.enabled) add(chorusFlanger.mode.label)
            if (bassAndSpace.bassEnabled) add("Sub Bass")
            if (bassAndSpace.autoOrbit8D) add("8D Orbit") else if (bassAndSpace.spatialEnabled) add("Spatial")
            if (driveAndLoFi.overdriveEnabled) add("Drive")
            if (driveAndLoFi.tremoloEnabled) add("Tremolo")
            if (driveAndLoFi.vinylEnabled) add("Vinyl")
            if (driveAndLoFi.filterEnabled) add(driveAndLoFi.filterMode.label.substringBefore(' '))
        }
        return if (tags.isEmpty()) "All Modules Off" else tags.joinToString(" • ")
    }
}

data class EffectPreset(
    val id: String,
    val name: String,
    val subtitle: String,
    val accentTag: String,
    val transform: (EffectChainState) -> EffectChainState
)

object PresetCatalog {
    val presets: List<EffectPreset> = listOf(
        EffectPreset(
            id = "studio_reverb",
            name = "Cathedral Hall",
            subtitle = "Lush wide reverb + subtle stereo air",
            accentTag = "SPACE"
        ) { base ->
            base.copy(
                masterEnabled = true,
                activePresetId = "studio_reverb",
                reverb = ReverbState(enabled = true, roomSize = 0.84f, damping = 0.28f, wetMix = 0.45f, preDelayMs = 30f, preset = ReverbPresetType.CATHEDRAL),
                autotune = base.autotune.copy(enabled = false),
                phaser = base.phaser.copy(enabled = false),
                lowQuality = base.lowQuality.copy(enabled = false),
                delay = DelayState(enabled = true, timeMs = 310f, feedback = 0.30f, mix = 0.20f, pingPong = true),
                chorusFlanger = base.chorusFlanger.copy(enabled = false),
                bassAndSpace = BassAndSpaceState(bassEnabled = false, spatialEnabled = true, spatialWidth = 0.65f, autoOrbit8D = false),
                driveAndLoFi = DriveAndLoFiState(),
                master = MasterOutputState()
            )
        },
        EffectPreset(
            id = "unlimited_void",
            name = "Unlimited Room ∞",
            subtitle = "Infinite cosmic decay tank + wide 3D wash",
            accentTag = "∞"
        ) { base ->
            base.copy(
                masterEnabled = true,
                activePresetId = "unlimited_void",
                reverb = ReverbState(
                    enabled = true,
                    roomSize = 1.0f,
                    damping = 0.10f,
                    wetMix = 0.72f,
                    preDelayMs = 68f,
                    unlimitedRoom = true,
                    preset = ReverbPresetType.UNLIMITED
                ),
                autotune = base.autotune.copy(enabled = false),
                phaser = base.phaser.copy(enabled = false),
                lowQuality = base.lowQuality.copy(enabled = false),
                delay = DelayState(enabled = false),
                chorusFlanger = ChorusFlangerState(enabled = true, mode = ModEffectMode.CHORUS, rateHz = 0.35f, depth = 0.45f, feedback = 0.15f, mix = 0.25f),
                bassAndSpace = BassAndSpaceState(bassEnabled = false, spatialEnabled = true, spatialWidth = 0.85f, autoOrbit8D = false),
                driveAndLoFi = DriveAndLoFiState(),
                master = MasterOutputState()
            )
        },
        EffectPreset(
            id = "cyber_autotune",
            name = "Cyber Autotune",
            subtitle = "Hard scale pitch snap + chorus shimmer",
            accentTag = "VOCAL"
        ) { base ->
            base.copy(
                masterEnabled = true,
                activePresetId = "cyber_autotune",
                reverb = ReverbState(enabled = true, roomSize = 0.58f, damping = 0.40f, wetMix = 0.28f, preDelayMs = 15f, preset = ReverbPresetType.STUDIO),
                autotune = AutotuneState(enabled = true, scale = MusicalScale.MINOR, rootNote = 0, retuneSpeed = 0.96f, formantPreserve = 0.55f, mix = 1.0f),
                phaser = base.phaser.copy(enabled = false),
                lowQuality = base.lowQuality.copy(enabled = false),
                delay = DelayState(enabled = true, timeMs = 220f, feedback = 0.35f, mix = 0.22f, pingPong = true),
                chorusFlanger = ChorusFlangerState(enabled = true, mode = ModEffectMode.CHORUS, rateHz = 1.1f, depth = 0.55f, feedback = 0.25f, mix = 0.35f),
                bassAndSpace = BassAndSpaceState(),
                driveAndLoFi = DriveAndLoFiState(),
                master = MasterOutputState()
            )
        },
        EffectPreset(
            id = "potato_16kbps",
            name = "16 kbps Potato",
            subtitle = "Ultra-low bitrate crunch & codec grit",
            accentTag = "LO-Q"
        ) { base ->
            base.copy(
                masterEnabled = true,
                activePresetId = "potato_16kbps",
                reverb = base.reverb.copy(enabled = false),
                autotune = base.autotune.copy(enabled = false),
                phaser = base.phaser.copy(enabled = false),
                lowQuality = LowQualityState(enabled = true, linkParamsToBitrate = true).withBitrate(16),
                delay = base.delay.copy(enabled = false),
                chorusFlanger = base.chorusFlanger.copy(enabled = false),
                bassAndSpace = BassAndSpaceState(),
                driveAndLoFi = DriveAndLoFiState(overdriveEnabled = true, drive = 0.25f, tone = 0.4f),
                master = MasterOutputState()
            )
        },
        EffectPreset(
            id = "walkie_4kbps",
            name = "4 kbps Walkie",
            subtitle = "Extreme 4 kbps radio bandwidth + megaphone",
            accentTag = "CRUSH"
        ) { base ->
            base.copy(
                masterEnabled = true,
                activePresetId = "walkie_4kbps",
                reverb = base.reverb.copy(enabled = false),
                autotune = base.autotune.copy(enabled = false),
                phaser = base.phaser.copy(enabled = false),
                lowQuality = LowQualityState(enabled = true, linkParamsToBitrate = true).withBitrate(6),
                delay = base.delay.copy(enabled = false),
                chorusFlanger = base.chorusFlanger.copy(enabled = false),
                bassAndSpace = BassAndSpaceState(),
                driveAndLoFi = DriveAndLoFiState(filterEnabled = true, filterMode = ToneFilterMode.TELEPHONE, filterResonance = 0.60f, overdriveEnabled = true, drive = 0.38f),
                master = MasterOutputState()
            )
        },
        EffectPreset(
            id = "jet_phaser",
            name = "Psychedelic Phaser",
            subtitle = "8-stage swirling phaser + jet flanger",
            accentTag = "MOD"
        ) { base ->
            base.copy(
                masterEnabled = true,
                activePresetId = "jet_phaser",
                reverb = ReverbState(enabled = true, roomSize = 0.68f, damping = 0.30f, wetMix = 0.32f, preDelayMs = 20f, preset = ReverbPresetType.PLATE),
                autotune = base.autotune.copy(enabled = false),
                phaser = PhaserState(enabled = true, rateHz = 0.65f, depth = 0.90f, feedback = 0.68f, stages = 8, mix = 0.78f),
                lowQuality = base.lowQuality.copy(enabled = false),
                delay = DelayState(enabled = true, timeMs = 340f, feedback = 0.45f, mix = 0.28f, pingPong = true),
                chorusFlanger = ChorusFlangerState(enabled = true, mode = ModEffectMode.FLANGER, rateHz = 0.35f, depth = 0.60f, feedback = 0.45f, mix = 0.35f),
                bassAndSpace = BassAndSpaceState(spatialEnabled = true, spatialWidth = 0.75f),
                driveAndLoFi = DriveAndLoFiState(),
                master = MasterOutputState()
            )
        },
        EffectPreset(
            id = "slowed_reverb",
            name = "Slowed + Reverb",
            subtitle = "0.84x tape speed + warm sub + hall tail",
            accentTag = "CHILL"
        ) { base ->
            base.copy(
                masterEnabled = true,
                activePresetId = "slowed_reverb",
                reverb = ReverbState(enabled = true, roomSize = 0.90f, damping = 0.45f, wetMix = 0.52f, preDelayMs = 40f, preset = ReverbPresetType.HALL),
                autotune = base.autotune.copy(enabled = false),
                phaser = base.phaser.copy(enabled = false),
                lowQuality = base.lowQuality.copy(enabled = false),
                delay = base.delay.copy(enabled = false),
                chorusFlanger = ChorusFlangerState(enabled = true, mode = ModEffectMode.CHORUS, rateHz = 0.45f, depth = 0.40f, feedback = 0.15f, mix = 0.25f),
                bassAndSpace = BassAndSpaceState(bassEnabled = true, bassStrength = 0.55f, bassFreqHz = 65f, spatialEnabled = true, spatialWidth = 0.70f),
                driveAndLoFi = DriveAndLoFiState(vinylEnabled = true, vinylCrackle = 0.25f, tapeWow = 0.40f),
                master = MasterOutputState(speedRate = 0.84f)
            )
        },
        EffectPreset(
            id = "orbit_8d",
            name = "8D Orbit Club",
            subtitle = "360° auto-panning orbit + sub punch",
            accentTag = "3D"
        ) { base ->
            base.copy(
                masterEnabled = true,
                activePresetId = "orbit_8d",
                reverb = ReverbState(enabled = true, roomSize = 0.65f, damping = 0.32f, wetMix = 0.30f, preDelayMs = 18f, preset = ReverbPresetType.STUDIO),
                autotune = base.autotune.copy(enabled = false),
                phaser = PhaserState(enabled = true, rateHz = 0.30f, depth = 0.45f, feedback = 0.35f, stages = 4, mix = 0.35f),
                lowQuality = base.lowQuality.copy(enabled = false),
                delay = base.delay.copy(enabled = false),
                chorusFlanger = base.chorusFlanger.copy(enabled = false),
                bassAndSpace = BassAndSpaceState(bassEnabled = true, bassStrength = 0.72f, bassFreqHz = 70f, spatialEnabled = true, spatialWidth = 0.92f, autoOrbit8D = true, orbitRateHz = 0.22f),
                driveAndLoFi = DriveAndLoFiState(),
                master = MasterOutputState()
            )
        },
        EffectPreset(
            id = "vinyl_lofi",
            name = "Vinyl Tape Lo-Fi",
            subtitle = "64 kbps warmth + crackle + tape flutter",
            accentTag = "TAPE"
        ) { base ->
            base.copy(
                masterEnabled = true,
                activePresetId = "vinyl_lofi",
                reverb = ReverbState(enabled = true, roomSize = 0.45f, damping = 0.65f, wetMix = 0.25f, preDelayMs = 10f, preset = ReverbPresetType.ROOM),
                autotune = base.autotune.copy(enabled = false),
                phaser = base.phaser.copy(enabled = false),
                lowQuality = LowQualityState(enabled = true, linkParamsToBitrate = true).withBitrate(64),
                delay = base.delay.copy(enabled = false),
                chorusFlanger = base.chorusFlanger.copy(enabled = false),
                bassAndSpace = BassAndSpaceState(bassEnabled = true, bassStrength = 0.38f, bassFreqHz = 80f),
                driveAndLoFi = DriveAndLoFiState(vinylEnabled = true, vinylCrackle = 0.55f, tapeWow = 0.62f, overdriveEnabled = true, drive = 0.18f),
                master = MasterOutputState()
            )
        }
    )
}
