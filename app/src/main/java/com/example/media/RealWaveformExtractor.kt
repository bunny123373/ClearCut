package com.example.media

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.nio.ByteOrder
import kotlin.coroutines.coroutineContext
import kotlin.math.sqrt

/**
 * Extracts real RMS audio waveform amplitudes from any local video or MP3/M4A/WAV file
 * using Android's MediaExtractor + MediaCodec PCM decoder.
 */
class RealWaveformExtractor(private val context: Context) {

    suspend fun extractWaveform(
        uri: Uri,
        bucketCount: Int = 120,
        onProgress: (Float) -> Unit = {}
    ): List<Float> = withContext(Dispatchers.IO) {
        val extractor = MediaExtractor()
        var decoder: MediaCodec? = null
        try {
            extractor.setDataSource(context, uri, null)
            var audioTrackIndex = -1
            var audioFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    audioFormat = fmt
                    break
                }
            }
            if (audioTrackIndex < 0 || audioFormat == null) {
                return@withContext List(bucketCount) { 0f }
            }

            extractor.selectTrack(audioTrackIndex)
            val mime = audioFormat.getString(MediaFormat.KEY_MIME)!!
            val durationUs = if (audioFormat.containsKey(MediaFormat.KEY_DURATION)) {
                audioFormat.getLong(MediaFormat.KEY_DURATION).coerceAtLeast(1_000_000L)
            } else {
                60_000_000L
            }

            decoder = MediaCodec.createDecoderByType(mime)
            decoder.configure(audioFormat, null, null, 0)
            decoder.start()

            val bucketSquares = DoubleArray(bucketCount)
            val bucketCounts = LongArray(bucketCount)
            val bufferInfo = MediaCodec.BufferInfo()

            // For long files (> 90s), sample real audio windows across every bucket using fast seeking
            if (durationUs > 90_000_000L) {
                val bucketStepUs = durationUs / bucketCount
                for (b in 0 until bucketCount) {
                    coroutineContext.ensureActive()
                    val targetUs = b * bucketStepUs
                    extractor.seekTo(targetUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
                    decoder.flush()

                    var framesDecoded = 0
                    var inputDone = false
                    var sumSq = 0.0
                    var sampleCount = 0L

                    while (framesDecoded < 6) {
                        coroutineContext.ensureActive()
                        if (!inputDone) {
                            val inIdx = decoder.dequeueInputBuffer(5_000)
                            if (inIdx >= 0) {
                                val inBuf = decoder.getInputBuffer(inIdx)!!
                                val readSize = extractor.readSampleData(inBuf, 0)
                                if (readSize < 0) {
                                    decoder.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                    inputDone = true
                                } else {
                                    decoder.queueInputBuffer(inIdx, 0, readSize, extractor.sampleTime, 0)
                                    extractor.advance()
                                }
                            }
                        }

                        val outIdx = decoder.dequeueOutputBuffer(bufferInfo, 5_000)
                        if (outIdx >= 0) {
                            val outBuf = decoder.getOutputBuffer(outIdx)
                            if (outBuf != null && bufferInfo.size > 0) {
                                outBuf.position(bufferInfo.offset)
                                outBuf.limit(bufferInfo.offset + bufferInfo.size)
                                val shortBuf = outBuf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                                val count = shortBuf.remaining()
                                for (s in 0 until count step 2) {
                                    val norm = shortBuf.get(s) / 32768.0
                                    sumSq += norm * norm
                                    sampleCount++
                                }
                                framesDecoded++
                            }
                            decoder.releaseOutputBuffer(outIdx, false)
                            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                        } else if (outIdx == MediaCodec.INFO_TRY_AGAIN_LATER && inputDone) {
                            break
                        }
                    }

                    bucketSquares[b] = sumSq
                    bucketCounts[b] = sampleCount
                    onProgress((b + 1).toFloat() / bucketCount)
                }
            } else {
                // Full sequential real PCM decode for clips <= 90s
                var inputDone = false
                var outputDone = false
                var lastProgressReported = 0f

                while (!outputDone) {
                    coroutineContext.ensureActive()
                    if (!inputDone) {
                        val inIdx = decoder.dequeueInputBuffer(10_000)
                        if (inIdx >= 0) {
                            val inBuf = decoder.getInputBuffer(inIdx)!!
                            val readSize = extractor.readSampleData(inBuf, 0)
                            if (readSize < 0) {
                                decoder.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                val pts = extractor.sampleTime
                                decoder.queueInputBuffer(inIdx, 0, readSize, pts, 0)
                                extractor.advance()
                                val p = (pts.toFloat() / durationUs.toFloat()).coerceIn(0f, 0.99f)
                                if (p - lastProgressReported >= 0.04f) {
                                    lastProgressReported = p
                                    onProgress(p)
                                }
                            }
                        }
                    }

                    val outIdx = decoder.dequeueOutputBuffer(bufferInfo, 10_000)
                    if (outIdx >= 0) {
                        val outBuf = decoder.getOutputBuffer(outIdx)
                        if (outBuf != null && bufferInfo.size > 0) {
                            val bucketIdx = (((bufferInfo.presentationTimeUs.coerceAtLeast(0L)) * bucketCount) / durationUs)
                                .toInt()
                                .coerceIn(0, bucketCount - 1)

                            outBuf.position(bufferInfo.offset)
                            outBuf.limit(bufferInfo.offset + bufferInfo.size)
                            val shortBuf = outBuf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                            val count = shortBuf.remaining()
                            var sumSq = 0.0
                            var samples = 0L
                            for (s in 0 until count step 4) {
                                val norm = shortBuf.get(s) / 32768.0
                                sumSq += norm * norm
                                samples++
                            }
                            bucketSquares[bucketIdx] += sumSq
                            bucketCounts[bucketIdx] += samples
                        }
                        decoder.releaseOutputBuffer(outIdx, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputDone = true
                        }
                    }
                }
                onProgress(1f)
            }

            val rawRms = FloatArray(bucketCount) { i ->
                if (bucketCounts[i] > 0L) {
                    sqrt(bucketSquares[i] / bucketCounts[i]).toFloat()
                } else {
                    0f
                }
            }
            val peak = rawRms.maxOrNull()?.coerceAtLeast(0.01f) ?: 0.01f
            rawRms.map { (it / peak).coerceIn(0.04f, 1f) }
        } finally {
            try {
                decoder?.stop()
            } catch (_: Exception) {
            }
            try {
                decoder?.release()
            } catch (_: Exception) {
            }
            extractor.release()
        }
    }
}
