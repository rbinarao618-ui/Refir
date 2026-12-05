package com.example.audio.dsp

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.ByteOrder
import kotlin.math.min

data class DecodedAudioClip(
    val title: String,
    val stereoInterleaved: FloatArray,
    val sampleRate: Int,
    val durationSeconds: Float
)

/**
 * Decodes user-selected audio tracks (MP3, WAV, M4A, OGG, FLAC, AAC) via MediaExtractor + MediaCodec
 * into 44.1kHz stereo PCM floats for real-time DSP processing, requiring zero storage permissions via SAF.
 */
object LocalAudioDecoder {

    private const val TARGET_SAMPLE_RATE = 44100
    // Cap decoded PCM at ~90 seconds of 44.1kHz stereo (~31 MB) to keep RAM usage predictable
    private const val MAX_OUTPUT_FRAMES = TARGET_SAMPLE_RATE * 90

    suspend fun decodeUri(context: Context, uri: Uri): Result<DecodedAudioClip> = withContext(Dispatchers.IO) {
        runCatching {
            val title = queryDisplayName(context, uri) ?: "Imported Audio"
            val extractor = MediaExtractor()
            extractor.setDataSource(context, uri, null)

            var audioTrackIndex = -1
            var inputFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME) ?: ""
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    inputFormat = fmt
                    break
                }
            }
            require(audioTrackIndex >= 0 && inputFormat != null) { "No audio track found in file." }

            extractor.selectTrack(audioTrackIndex)
            val mime = inputFormat.getString(MediaFormat.KEY_MIME) ?: error("Missing MIME type")
            var sourceRate = if (inputFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                inputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            } else TARGET_SAMPLE_RATE
            var channels = if (inputFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                inputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            } else 2

            val codec = MediaCodec.createDecoderByType(mime)
            codec.configure(inputFormat, null, null, 0)
            codec.start()

            val chunks = ArrayList<FloatArray>()
            var totalSourceFrames = 0
            val maxSourceFrames = (MAX_OUTPUT_FRAMES.toLong() * sourceRate / TARGET_SAMPLE_RATE).toInt()
            val bufferInfo = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false

            try {
                while (!outputDone && totalSourceFrames < maxSourceFrames) {
                    if (!inputDone) {
                        val inIdx = codec.dequeueInputBuffer(10_000)
                        if (inIdx >= 0) {
                            val inBuf = codec.getInputBuffer(inIdx)
                            if (inBuf != null) {
                                val size = extractor.readSampleData(inBuf, 0)
                                if (size < 0) {
                                    codec.queueInputBuffer(
                                        inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM
                                    )
                                    inputDone = true
                                } else {
                                    codec.queueInputBuffer(inIdx, 0, size, extractor.sampleTime, 0)
                                    extractor.advance()
                                }
                            }
                        }
                    }

                    val outIdx = codec.dequeueOutputBuffer(bufferInfo, 10_000)
                    when {
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            val outFmt = codec.outputFormat
                            if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                                sourceRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                            }
                            if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                                channels = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                            }
                        }
                        outIdx >= 0 -> {
                            val outBuf = codec.getOutputBuffer(outIdx)
                            if (outBuf != null && bufferInfo.size > 0) {
                                outBuf.position(bufferInfo.offset)
                                outBuf.limit(bufferInfo.offset + bufferInfo.size)
                                val shortBuf = outBuf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                                val shortCount = shortBuf.remaining()
                                val frameCount = shortCount / channels.coerceAtLeast(1)
                                if (frameCount > 0) {
                                    val stereo = FloatArray(frameCount * 2)
                                    for (f in 0 until frameCount) {
                                        val base = f * channels
                                        val l = shortBuf.get(base) / 32768f
                                        val r = if (channels >= 2) shortBuf.get(base + 1) / 32768f else l
                                        stereo[f * 2] = l
                                        stereo[f * 2 + 1] = r
                                    }
                                    chunks.add(stereo)
                                    totalSourceFrames += frameCount
                                }
                            }
                            codec.releaseOutputBuffer(outIdx, false)
                            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                outputDone = true
                            }
                        }
                    }
                }
            } finally {
                codec.stop()
                codec.release()
                extractor.release()
            }

            require(totalSourceFrames > 0) { "Audio stream was empty." }

            // Concatenate source stereo frames
            val sourceStereo = FloatArray(totalSourceFrames * 2)
            var offset = 0
            for (c in chunks) {
                val toCopy = min(c.size, sourceStereo.size - offset)
                if (toCopy <= 0) break
                c.copyInto(sourceStereo, offset, 0, toCopy)
                offset += toCopy
            }

            // Resample linearly to 44.1kHz if needed
            val finalStereo = if (sourceRate == TARGET_SAMPLE_RATE) {
                sourceStereo
            } else {
                val outFrames = ((totalSourceFrames.toDouble() * TARGET_SAMPLE_RATE) / sourceRate)
                    .toInt().coerceIn(1, MAX_OUTPUT_FRAMES)
                val resampled = FloatArray(outFrames * 2)
                val ratio = sourceRate.toDouble() / TARGET_SAMPLE_RATE
                for (i in 0 until outFrames) {
                    val srcPos = i * ratio
                    val idx0 = srcPos.toInt().coerceIn(0, totalSourceFrames - 1)
                    val idx1 = (idx0 + 1).coerceIn(0, totalSourceFrames - 1)
                    val frac = (srcPos - idx0).toFloat()
                    resampled[i * 2] = sourceStereo[idx0 * 2] * (1f - frac) + sourceStereo[idx1 * 2] * frac
                    resampled[i * 2 + 1] = sourceStereo[idx0 * 2 + 1] * (1f - frac) + sourceStereo[idx1 * 2 + 1] * frac
                }
                resampled
            }

            val finalFrames = finalStereo.size / 2
            DecodedAudioClip(
                title = title,
                stereoInterleaved = finalStereo,
                sampleRate = TARGET_SAMPLE_RATE,
                durationSeconds = finalFrames.toFloat() / TARGET_SAMPLE_RATE
            )
        }
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) cursor.getString(idx) else null
                    } else null
                }
        }.getOrNull()
    }
}
