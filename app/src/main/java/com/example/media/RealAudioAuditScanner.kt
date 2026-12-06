package com.example.media

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.nio.ByteOrder
import kotlin.coroutines.coroutineContext
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sqrt

data class MetadataTagEntry(
    val key: String,
    val value: String,
    val isRightsRelated: Boolean = false
)

data class DetectedAudioPattern(
    val id: String,
    val startMs: Long,
    val endMs: Long,
    val peakDb: Float,
    val stereoWidthRatio: Float,
    val patternLabel: String
)

data class MediaAuditReport(
    val tags: List<MetadataTagEntry>,
    val detectedPatterns: List<DetectedAudioPattern>,
    val averageDb: Float,
    val peakDb: Float,
    val isStereo: Boolean
)

/**
 * Real on-device metadata & PCM audio pattern analyzer.
 * Reads embedded container/ID3 metadata via MediaMetadataRetriever and scans decoded PCM
 * energy + stereo side-channel width to flag likely background music intervals.
 */
class RealAudioAuditScanner(private val context: Context) {

    suspend fun auditMedia(
        uri: Uri,
        onProgress: (Float) -> Unit = {}
    ): MediaAuditReport = withContext(Dispatchers.IO) {
        val tags = extractEmbeddedTags(uri)
        val (patterns, avgDb, peakDb, isStereo) = analyzePcmPatterns(uri, onProgress)
        MediaAuditReport(
            tags = tags,
            detectedPatterns = patterns,
            averageDb = avgDb,
            peakDb = peakDb,
            isStereo = isStereo
        )
    }

    private fun extractEmbeddedTags(uri: Uri): List<MetadataTagEntry> {
        val tags = mutableListOf<MetadataTagEntry>()
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            val fields = listOf(
                Triple(MediaMetadataRetriever.METADATA_KEY_TITLE, "Title", true),
                Triple(MediaMetadataRetriever.METADATA_KEY_ARTIST, "Artist", true),
                Triple(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST, "Album Artist", true),
                Triple(MediaMetadataRetriever.METADATA_KEY_ALBUM, "Album", true),
                Triple(MediaMetadataRetriever.METADATA_KEY_AUTHOR, "Author / Rights", true),
                Triple(MediaMetadataRetriever.METADATA_KEY_COMPOSER, "Composer", true),
                Triple(MediaMetadataRetriever.METADATA_KEY_WRITER, "Writer", true),
                Triple(MediaMetadataRetriever.METADATA_KEY_GENRE, "Genre", false),
                Triple(MediaMetadataRetriever.METADATA_KEY_YEAR, "Year", false),
                Triple(MediaMetadataRetriever.METADATA_KEY_MIMETYPE, "Container MIME", false),
                Triple(MediaMetadataRetriever.METADATA_KEY_BITRATE, "Bitrate (bps)", false),
            )
            for ((metaKey, label, isRights) in fields) {
                val value = retriever.extractMetadata(metaKey)?.trim()
                if (!value.isNullOrBlank()) {
                    tags.add(MetadataTagEntry(key = label, value = value, isRightsRelated = isRights))
                }
            }
        } catch (_: Exception) {
            // Best-effort metadata read for unusual containers
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
            }
        }
        return tags
    }

    private data class PcmAnalysisResult(
        val patterns: List<DetectedAudioPattern>,
        val avgDb: Float,
        val peakDb: Float,
        val isStereo: Boolean
    )

    private suspend fun analyzePcmPatterns(
        uri: Uri,
        onProgress: (Float) -> Unit
    ): PcmAnalysisResult {
        val extractor = MediaExtractor()
        var decoder: MediaCodec? = null
        try {
            extractor.setDataSource(context, uri, null)
            var audioIdx = -1
            var audioFmt: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                if (fmt.getString(MediaFormat.KEY_MIME).orEmpty().startsWith("audio/")) {
                    audioIdx = i
                    audioFmt = fmt
                    break
                }
            }
            if (audioIdx < 0 || audioFmt == null) {
                return PcmAnalysisResult(emptyList(), -96f, -96f, false)
            }

            extractor.selectTrack(audioIdx)
            val mime = audioFmt.getString(MediaFormat.KEY_MIME)!!
            val durationUs = if (audioFmt.containsKey(MediaFormat.KEY_DURATION)) {
                audioFmt.getLong(MediaFormat.KEY_DURATION).coerceAtLeast(1_000_000L)
            } else {
                60_000_000L
            }
            var channelCount = if (audioFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                audioFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            } else 2

            // Divide track into 1-second analysis buckets (capped at 180 buckets for speed)
            val durationSec = (durationUs / 1_000_000.0).coerceAtLeast(1.0)
            val bucketCount = durationSec.toInt().coerceIn(8, 180)
            val bucketDurationMs = ((durationUs / 1000L) / bucketCount).coerceAtLeast(250L)

            val bucketRmsSum = DoubleArray(bucketCount)
            val bucketSideSum = DoubleArray(bucketCount)
            val bucketMidSum = DoubleArray(bucketCount)
            val bucketSamples = LongArray(bucketCount)

            decoder = MediaCodec.createDecoderByType(mime)
            decoder.configure(audioFmt, null, null, 0)
            decoder.start()

            val info = MediaCodec.BufferInfo()
            val bucketStepUs = durationUs / bucketCount

            // Fast strided window decoding across all buckets using real PCM samples
            for (b in 0 until bucketCount) {
                coroutineContext.ensureActive()
                extractor.seekTo(b * bucketStepUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
                decoder.flush()

                var frames = 0
                var inputDone = false
                while (frames < 5) {
                    coroutineContext.ensureActive()
                    if (!inputDone) {
                        val inIdx = decoder.dequeueInputBuffer(5_000)
                        if (inIdx >= 0) {
                            val inBuf = decoder.getInputBuffer(inIdx)!!
                            val read = extractor.readSampleData(inBuf, 0)
                            if (read < 0) {
                                decoder.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                decoder.queueInputBuffer(inIdx, 0, read, extractor.sampleTime, 0)
                                extractor.advance()
                            }
                        }
                    }

                    val outIdx = decoder.dequeueOutputBuffer(info, 5_000)
                    when {
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            val outFmt = decoder.outputFormat
                            if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                                channelCount = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                            }
                        }
                        outIdx >= 0 -> {
                            val outBuf = decoder.getOutputBuffer(outIdx)
                            if (outBuf != null && info.size > 0) {
                                outBuf.position(info.offset)
                                outBuf.limit(info.offset + info.size)
                                val shorts = outBuf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                                val totalShorts = shorts.remaining()
                                if (channelCount >= 2) {
                                    var i = 0
                                    while (i + 1 < totalShorts) {
                                        val l = shorts.get(i) / 32768.0
                                        val r = shorts.get(i + 1) / 32768.0
                                        val mid = 0.5 * (l + r)
                                        val side = 0.5 * (l - r)
                                        bucketRmsSum[b] += 0.5 * (l * l + r * r)
                                        bucketMidSum[b] += abs(mid)
                                        bucketSideSum[b] += abs(side)
                                        bucketSamples[b]++
                                        i += channelCount * 2
                                    }
                                } else {
                                    var i = 0
                                    while (i < totalShorts) {
                                        val s = shorts.get(i) / 32768.0
                                        bucketRmsSum[b] += s * s
                                        bucketMidSum[b] += abs(s)
                                        bucketSamples[b]++
                                        i += 2
                                    }
                                }
                                frames++
                            }
                            decoder.releaseOutputBuffer(outIdx, false)
                            if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                        }
                        outIdx == MediaCodec.INFO_TRY_AGAIN_LATER && inputDone -> break
                    }
                }
                onProgress((b + 1).toFloat() / bucketCount)
            }

            // Compute per-bucket dBFS and stereo width ratio
            val bucketDbs = FloatArray(bucketCount)
            val bucketWidths = FloatArray(bucketCount)
            var sumDb = 0.0
            var validBuckets = 0
            var maxDb = -96f

            for (b in 0 until bucketCount) {
                if (bucketSamples[b] > 0L) {
                    val rms = sqrt(bucketRmsSum[b] / bucketSamples[b]).coerceAtLeast(1e-5)
                    val db = (20.0 * log10(rms)).toFloat().coerceIn(-96f, 0f)
                    val width = if (channelCount >= 2) {
                        (bucketSideSum[b] / (bucketMidSum[b] + bucketSideSum[b] + 1e-6)).toFloat()
                    } else 0f
                    bucketDbs[b] = db
                    bucketWidths[b] = width
                    sumDb += db
                    validBuckets++
                    if (db > maxDb) maxDb = db
                } else {
                    bucketDbs[b] = -96f
                    bucketWidths[b] = 0f
                }
            }

            val avgDb = if (validBuckets > 0) (sumDb / validBuckets).toFloat() else -96f
            val isStereo = channelCount >= 2

            // Flag contiguous windows with high stereo music width (stereo) or sustained loud audio (mono)
            val patterns = mutableListOf<DetectedAudioPattern>()
            var runStart = -1
            var runPeakDb = -96f
            var runWidthAcc = 0f
            var runCount = 0

            val dbThreshold = (avgDb - 3f).coerceIn(-32f, -14f)
            val widthThreshold = 0.20f

            for (b in 0..bucketCount) {
                val isFlagged = if (b < bucketCount) {
                    if (isStereo) {
                        bucketDbs[b] >= dbThreshold && bucketWidths[b] >= widthThreshold
                    } else {
                        bucketDbs[b] >= (dbThreshold + 4f)
                    }
                } else false

                if (isFlagged) {
                    if (runStart < 0) {
                        runStart = b
                        runPeakDb = bucketDbs[b]
                        runWidthAcc = bucketWidths[b]
                        runCount = 1
                    } else {
                        if (bucketDbs[b] > runPeakDb) runPeakDb = bucketDbs[b]
                        runWidthAcc += bucketWidths[b]
                        runCount++
                    }
                } else if (runStart >= 0) {
                    val startMs = runStart * bucketDurationMs
                    val endMs = minOf(b * bucketDurationMs, durationUs / 1000L)
                    if (endMs - startMs >= 1500L) {
                        val avgWidth = if (runCount > 0) runWidthAcc / runCount else 0f
                        val label = if (isStereo && avgWidth >= 0.30f) {
                            "Dense Stereo Music Energy"
                        } else if (isStereo) {
                            "Background Music / Stereo Bed"
                        } else {
                            "Sustained High-Energy Audio"
                        }
                        patterns.add(
                            DetectedAudioPattern(
                                id = "pat_${runStart}_$b",
                                startMs = startMs,
                                endMs = endMs,
                                peakDb = runPeakDb,
                                stereoWidthRatio = avgWidth,
                                patternLabel = label
                            )
                        )
                    }
                    runStart = -1
                }
            }

            return PcmAnalysisResult(patterns, avgDb, maxDb, isStereo)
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
