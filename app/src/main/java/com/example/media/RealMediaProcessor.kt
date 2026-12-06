package com.example.media

import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import kotlin.coroutines.coroutineContext

data class ProcessRequest(
    val source: MediaInfo,
    val mode: RemovalMode,
    val claimRanges: List<ClaimRange>,
    val audioExportFormat: AudioExportFormat,
    val vocalStrength: Float,
    val vocalOnlyInRanges: Boolean,
    val replacementAudioUri: Uri?
)

/**
 * 100% real on-device video and audio media processor built on Android MediaExtractor,
 * MediaCodec, MediaMuxer, and AudioDspEngine.
 */
class RealMediaProcessor(private val context: Context) {

    suspend fun process(
        request: ProcessRequest,
        outputFile: File,
        onProgress: (ProcessingProgress) -> Unit
    ): File = withContext(Dispatchers.IO) {
        val mergedRanges = TimecodeUtils.mergeOverlappingRanges(request.claimRanges)

        if (request.mode.requiresRanges && mergedRanges.isEmpty()) {
            throw IllegalArgumentException("Please mark at least one copyright timestamp range first.")
        }

        val tempDir = File(context.cacheDir, "clearcut_work").apply { mkdirs() }
        val tempAudioFile = File(tempDir, "clean_audio_${System.currentTimeMillis()}.m4a")
        val jobStartWallMs = System.currentTimeMillis()
        val totalTimeMs = request.source.durationMs.coerceAtLeast(1000L)
        var lastEmitWallMs = 0L
        var lastStageIdx = -1

        val pipelineDetail = when {
            request.source.mediaType == MediaType.VIDEO && request.mode == RemovalMode.STRIP_ALL_AUDIO ->
                "Video Stream Copy (-c:v copy) · Audio Stripped"
            request.source.mediaType == MediaType.VIDEO && request.mode == RemovalMode.REPLACE_AUDIO ->
                "Video Stream Copy · AAC 192k Replacement Mux"
            request.source.mediaType == MediaType.VIDEO && request.mode == RemovalMode.TRIM_CLAIMED ->
                "Segment Cut · AAC 192k + MP4 Keyframe Stitch"
            request.source.mediaType == MediaType.VIDEO && request.mode == RemovalMode.VOCAL_ISOLATE ->
                "Mid-Side Vocal DSP · AAC 192k + Video Copy"
            request.source.mediaType == MediaType.VIDEO ->
                "PCM Mute Fade DSP · AAC 192k + Video Copy"
            request.audioExportFormat == AudioExportFormat.WAV_PCM ->
                "16-bit PCM DSP · Lossless RIFF/WAV Export"
            else ->
                "16-bit PCM DSP · AAC-LC 192 kbps M4A Export"
        }

        fun emitTelemetry(
            fraction: Float,
            stage: String,
            stageIndex: Int,
            force: Boolean = false
        ) {
            val now = System.currentTimeMillis()
            val clamped = fraction.coerceIn(0f, 1f)
            if (!force && stageIndex == lastStageIdx && (now - lastEmitWallMs) < 90L && clamped < 0.99f) {
                return
            }
            lastEmitWallMs = now
            lastStageIdx = stageIndex

            val elapsedMs = (now - jobStartWallMs).coerceAtLeast(1L)
            val processedMs = (clamped * totalTimeMs).toLong().coerceIn(0L, totalTimeMs)
            val speed = if (elapsedMs >= 200L && processedMs > 0L) {
                (processedMs.toFloat() / elapsedMs.toFloat()).coerceIn(0.1f, 99.9f)
            } else 0f
            val eta = if (clamped >= 0.04f && clamped < 0.99f) {
                ((elapsedMs.toDouble() / clamped.toDouble()) * (1.0 - clamped.toDouble()))
                    .toLong()
                    .coerceAtLeast(0L)
            } else null
            val writtenBytes = (if (outputFile.exists()) outputFile.length() else 0L) +
                (if (tempAudioFile.exists()) tempAudioFile.length() else 0L)

            onProgress(
                ProcessingProgress(
                    fraction = clamped,
                    stage = stage,
                    currentStageIndex = stageIndex,
                    processedTimeMs = processedMs,
                    totalTimeMs = totalTimeMs,
                    elapsedMs = elapsedMs,
                    etaMs = eta,
                    speedMultiplier = speed,
                    outputBytesWritten = writtenBytes,
                    pipelineDetail = pipelineDetail
                )
            )
        }

        try {
            when {
                // 1) VIDEO: Lossless strip entire audio track
                request.source.mediaType == MediaType.VIDEO && request.mode == RemovalMode.STRIP_ALL_AUDIO -> {
                    emitTelemetry(0.05f, "Opening video stream...", 0, force = true)
                    stripVideoAudioLossless(request.source, outputFile) { p ->
                        emitTelemetry(0.05f + p * 0.90f, "Remuxing lossless silent video...", 2)
                    }
                }

                // 2) VIDEO: Replace audio track with clean user audio file
                request.source.mediaType == MediaType.VIDEO && request.mode == RemovalMode.REPLACE_AUDIO -> {
                    val replacementUri = request.replacementAudioUri
                        ?: throw IllegalArgumentException("Select a clean replacement audio file first.")
                    emitTelemetry(0.03f, "Decoding replacement audio track...", 0, force = true)
                    transcodeAudioToCleanAac(
                        sourceUri = replacementUri,
                        outputAacFile = tempAudioFile,
                        mode = null,
                        mergedRanges = emptyList(),
                        vocalStrength = 0f,
                        vocalOnlyInRanges = false,
                        maxDurationUs = request.source.durationMs * 1000L
                    ) { p ->
                        val stageIdx = if (p < 0.25f) 0 else 1
                        emitTelemetry(0.03f + p * 0.60f, "Encoding clean replacement AAC stream...", stageIdx)
                    }
                    emitTelemetry(0.65f, "Muxing lossless video with clean audio...", 2, force = true)
                    muxVideoWithCleanAudio(request.source, tempAudioFile, outputFile) { p ->
                        emitTelemetry(0.65f + p * 0.30f, "Writing MP4 container...", 2)
                    }
                }

                // 3) VIDEO: Cut / Trim out claimed timestamp ranges
                request.source.mediaType == MediaType.VIDEO && request.mode == RemovalMode.TRIM_CLAIMED -> {
                    val durationUs = request.source.durationMs * 1000L
                    val keptIntervals = AudioDspEngine.computeKeptIntervalsUs(durationUs, mergedRanges)
                    if (keptIntervals.isEmpty()) {
                        throw IllegalArgumentException("Claimed ranges cover the entire video. Leave at least one clean segment.")
                    }
                    if (request.source.hasAudioTrack) {
                        emitTelemetry(0.03f, "Decoding & cutting claimed audio ranges...", 0, force = true)
                        transcodeAudioToCleanAac(
                            sourceUri = request.source.uri,
                            outputAacFile = tempAudioFile,
                            mode = RemovalMode.TRIM_CLAIMED,
                            mergedRanges = mergedRanges,
                            vocalStrength = request.vocalStrength,
                            vocalOnlyInRanges = false,
                            maxDurationUs = null
                        ) { p ->
                            val stageIdx = if (p < 0.20f) 0 else 1
                            emitTelemetry(0.03f + p * 0.55f, "Splicing & encoding clean audio...", stageIdx)
                        }
                    }
                    emitTelemetry(0.60f, "Cutting claimed video ranges...", 2, force = true)
                    trimAndMuxVideo(
                        source = request.source,
                        keptIntervalsUs = keptIntervals,
                        trimmedAudioFile = if (request.source.hasAudioTrack && tempAudioFile.exists()) tempAudioFile else null,
                        outputFile = outputFile
                    ) { p ->
                        emitTelemetry(0.60f + p * 0.35f, "Stitching clean MP4 video...", 2)
                    }
                }

                // 4) VIDEO: Mute Claimed Ranges or Vocal Isolation (Keep Speech)
                request.source.mediaType == MediaType.VIDEO -> {
                    if (!request.source.hasAudioTrack) {
                        throw IllegalArgumentException("This video has no audio track to process.")
                    }
                    val dspLabel = if (request.mode == RemovalMode.VOCAL_ISOLATE) {
                        "Applying Mid-Side vocal isolation DSP..."
                    } else {
                        "Muting claimed timestamp ranges..."
                    }
                    emitTelemetry(0.03f, "Decoding audio stream...", 0, force = true)
                    transcodeAudioToCleanAac(
                        sourceUri = request.source.uri,
                        outputAacFile = tempAudioFile,
                        mode = request.mode,
                        mergedRanges = mergedRanges,
                        vocalStrength = request.vocalStrength,
                        vocalOnlyInRanges = request.vocalOnlyInRanges,
                        maxDurationUs = null
                    ) { p ->
                        val stageIdx = if (p < 0.15f) 0 else 1
                        emitTelemetry(0.03f + p * 0.65f, dspLabel, stageIdx)
                    }
                    emitTelemetry(0.70f, "Muxing lossless video with cleaned audio...", 2, force = true)
                    muxVideoWithCleanAudio(request.source, tempAudioFile, outputFile) { p ->
                        emitTelemetry(0.70f + p * 0.25f, "Finalizing clean MP4 container...", 2)
                    }
                }

                // 5) AUDIO (MP3/M4A/WAV/AAC): Output WAV (Lossless PCM)
                request.audioExportFormat == AudioExportFormat.WAV_PCM -> {
                    val stageLabel = when (request.mode) {
                        RemovalMode.MUTE_CLAIMED -> "Muting claimed ranges to WAV..."
                        RemovalMode.VOCAL_ISOLATE -> "Isolating speech to WAV..."
                        RemovalMode.TRIM_CLAIMED -> "Cutting claimed ranges to WAV..."
                        else -> "Processing audio to WAV..."
                    }
                    emitTelemetry(0.03f, "Decoding source audio stream...", 0, force = true)
                    transcodeAudioToCleanWav(
                        sourceUri = request.source.uri,
                        outputWavFile = outputFile,
                        mode = request.mode,
                        mergedRanges = mergedRanges,
                        vocalStrength = request.vocalStrength,
                        vocalOnlyInRanges = request.vocalOnlyInRanges
                    ) { p ->
                        val stageIdx = when {
                            p < 0.15f -> 0
                            p < 0.75f -> 1
                            else -> 2
                        }
                        emitTelemetry(0.03f + p * 0.92f, stageLabel, stageIdx)
                    }
                }

                // 6) AUDIO (MP3/M4A/WAV/AAC): Output M4A (AAC 192 kbps)
                else -> {
                    val stageLabel = when (request.mode) {
                        RemovalMode.MUTE_CLAIMED -> "Muting claimed ranges & encoding M4A..."
                        RemovalMode.VOCAL_ISOLATE -> "Isolating speech & encoding M4A..."
                        RemovalMode.TRIM_CLAIMED -> "Cutting claimed ranges & encoding M4A..."
                        else -> "Encoding clean M4A audio..."
                    }
                    emitTelemetry(0.03f, "Decoding source audio stream...", 0, force = true)
                    transcodeAudioToCleanAac(
                        sourceUri = request.source.uri,
                        outputAacFile = outputFile,
                        mode = request.mode,
                        mergedRanges = mergedRanges,
                        vocalStrength = request.vocalStrength,
                        vocalOnlyInRanges = request.vocalOnlyInRanges,
                        maxDurationUs = null
                    ) { p ->
                        val stageIdx = when {
                            p < 0.15f -> 0
                            p < 0.75f -> 1
                            else -> 2
                        }
                        emitTelemetry(0.03f + p * 0.92f, stageLabel, stageIdx)
                    }
                }
            }

            emitTelemetry(0.96f, "Saving to device library...", 3, force = true)
            outputFile
        } finally {
            if (tempAudioFile.exists()) {
                tempAudioFile.delete()
            }
        }
    }

    private suspend fun stripVideoAudioLossless(
        source: MediaInfo,
        outputFile: File,
        onProgress: (Float) -> Unit
    ) {
        val extractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        try {
            extractor.setDataSource(context, source.uri, null)
            val videoTrackIdx = findTrack(extractor, "video/")
                ?: throw IllegalStateException("No video track found in file.")
            val videoFormat = extractor.getTrackFormat(videoTrackIdx)
            val durationUs = getTrackDurationUs(videoFormat, source.durationMs * 1000L)

            extractor.selectTrack(videoTrackIdx)
            muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            if (source.rotationDegrees != 0) {
                muxer.setOrientationHint(source.rotationDegrees)
            }
            val muxVideoTrack = muxer.addTrack(videoFormat)
            muxer.start()

            val maxInput = getMaxBufferSize(videoFormat, 2 * 1024 * 1024)
            val buffer = ByteBuffer.allocateDirect(maxInput)
            val info = MediaCodec.BufferInfo()

            while (true) {
                coroutineContext.ensureActive()
                val sampleSize = extractor.readSampleData(buffer, 0)
                if (sampleSize < 0) break
                info.offset = 0
                info.size = sampleSize
                info.presentationTimeUs = extractor.sampleTime
                info.flags = mapExtractorFlags(extractor.sampleFlags)
                muxer.writeSampleData(muxVideoTrack, buffer, info)
                onProgress((info.presentationTimeUs.toFloat() / durationUs).coerceIn(0f, 1f))
                extractor.advance()
            }
            onProgress(1f)
        } finally {
            try {
                muxer?.stop()
            } catch (_: Exception) {
            }
            try {
                muxer?.release()
            } catch (_: Exception) {
            }
            extractor.release()
        }
    }

    private suspend fun muxVideoWithCleanAudio(
        source: MediaInfo,
        cleanAudioFile: File,
        outputFile: File,
        onProgress: (Float) -> Unit
    ) {
        val videoExtractor = MediaExtractor()
        val audioExtractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        try {
            videoExtractor.setDataSource(context, source.uri, null)
            val videoTrackIdx = findTrack(videoExtractor, "video/")
                ?: throw IllegalStateException("No video track found.")
            val videoFormat = videoExtractor.getTrackFormat(videoTrackIdx)
            val videoDurationUs = getTrackDurationUs(videoFormat, source.durationMs * 1000L)

            audioExtractor.setDataSource(cleanAudioFile.absolutePath)
            val audioTrackIdx = findTrack(audioExtractor, "audio/")
                ?: throw IllegalStateException("Clean audio encoding produced no audio track.")
            val audioFormat = audioExtractor.getTrackFormat(audioTrackIdx)

            muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            if (source.rotationDegrees != 0) {
                muxer.setOrientationHint(source.rotationDegrees)
            }
            val outVideoTrack = muxer.addTrack(videoFormat)
            val outAudioTrack = muxer.addTrack(audioFormat)
            muxer.start()

            // Write video track losslessly
            videoExtractor.selectTrack(videoTrackIdx)
            val videoBuf = ByteBuffer.allocateDirect(getMaxBufferSize(videoFormat, 2 * 1024 * 1024))
            val info = MediaCodec.BufferInfo()
            while (true) {
                coroutineContext.ensureActive()
                val size = videoExtractor.readSampleData(videoBuf, 0)
                if (size < 0) break
                info.offset = 0
                info.size = size
                info.presentationTimeUs = videoExtractor.sampleTime
                info.flags = mapExtractorFlags(videoExtractor.sampleFlags)
                muxer.writeSampleData(outVideoTrack, videoBuf, info)
                onProgress(((info.presentationTimeUs.toFloat() / videoDurationUs) * 0.65f).coerceIn(0f, 0.65f))
                videoExtractor.advance()
            }

            // Write clean AAC audio track
            audioExtractor.selectTrack(audioTrackIdx)
            val audioBuf = ByteBuffer.allocateDirect(getMaxBufferSize(audioFormat, 512 * 1024))
            var lastAudioPts = -1L
            while (true) {
                coroutineContext.ensureActive()
                val size = audioExtractor.readSampleData(audioBuf, 0)
                if (size < 0) break
                val pts = audioExtractor.sampleTime
                if (pts > videoDurationUs + 100_000L) break
                if (pts >= lastAudioPts) {
                    info.offset = 0
                    info.size = size
                    info.presentationTimeUs = pts
                    info.flags = mapExtractorFlags(audioExtractor.sampleFlags)
                    muxer.writeSampleData(outAudioTrack, audioBuf, info)
                    lastAudioPts = pts
                }
                onProgress(0.65f + ((pts.toFloat() / videoDurationUs) * 0.35f).coerceIn(0f, 0.35f))
                audioExtractor.advance()
            }
            onProgress(1f)
        } finally {
            try {
                muxer?.stop()
            } catch (_: Exception) {
            }
            try {
                muxer?.release()
            } catch (_: Exception) {
            }
            videoExtractor.release()
            audioExtractor.release()
        }
    }

    private suspend fun trimAndMuxVideo(
        source: MediaInfo,
        keptIntervalsUs: List<Pair<Long, Long>>,
        trimmedAudioFile: File?,
        outputFile: File,
        onProgress: (Float) -> Unit
    ) {
        val videoExtractor = MediaExtractor()
        val audioExtractor = if (trimmedAudioFile != null) MediaExtractor() else null
        var muxer: MediaMuxer? = null
        try {
            videoExtractor.setDataSource(context, source.uri, null)
            val videoTrackIdx = findTrack(videoExtractor, "video/")
                ?: throw IllegalStateException("No video track found.")
            val videoFormat = videoExtractor.getTrackFormat(videoTrackIdx)
            val totalKeptUs = keptIntervalsUs.sumOf { (it.second - it.first).coerceAtLeast(0L) }.coerceAtLeast(1L)

            muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            if (source.rotationDegrees != 0) {
                muxer.setOrientationHint(source.rotationDegrees)
            }
            val outVideoTrack = muxer.addTrack(videoFormat)

            var outAudioTrack = -1
            var audioTrackIdx = -1
            var audioFormat: MediaFormat? = null
            if (audioExtractor != null && trimmedAudioFile != null) {
                audioExtractor.setDataSource(trimmedAudioFile.absolutePath)
                audioTrackIdx = findTrack(audioExtractor, "audio/") ?: -1
                if (audioTrackIdx >= 0) {
                    audioFormat = audioExtractor.getTrackFormat(audioTrackIdx)
                    outAudioTrack = muxer.addTrack(audioFormat)
                }
            }

            muxer.start()

            videoExtractor.selectTrack(videoTrackIdx)
            val videoBuf = ByteBuffer.allocateDirect(getMaxBufferSize(videoFormat, 2 * 1024 * 1024))
            val info = MediaCodec.BufferInfo()
            var accumulatedOffsetUs = 0L
            var lastWrittenVideoPts = -1L

            for ((segStartUs, segEndUs) in keptIntervalsUs) {
                coroutineContext.ensureActive()
                videoExtractor.seekTo(segStartUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
                var segmentFirstPts = -1L
                var segmentLastOriginalPts = segStartUs

                while (true) {
                    coroutineContext.ensureActive()
                    val size = videoExtractor.readSampleData(videoBuf, 0)
                    if (size < 0) break
                    val samplePts = videoExtractor.sampleTime
                    if (samplePts > segEndUs) break

                    if (segmentFirstPts < 0L) {
                        segmentFirstPts = samplePts
                    }
                    val rebasedPts = (samplePts - segmentFirstPts) + accumulatedOffsetUs
                    val safePts = if (rebasedPts <= lastWrittenVideoPts) lastWrittenVideoPts + 1000L else rebasedPts

                    info.offset = 0
                    info.size = size
                    info.presentationTimeUs = safePts
                    info.flags = mapExtractorFlags(videoExtractor.sampleFlags)
                    muxer.writeSampleData(outVideoTrack, videoBuf, info)
                    lastWrittenVideoPts = safePts
                    segmentLastOriginalPts = samplePts

                    onProgress(((safePts.toFloat() / totalKeptUs) * 0.70f).coerceIn(0f, 0.70f))
                    videoExtractor.advance()
                }
                if (segmentFirstPts >= 0L) {
                    accumulatedOffsetUs += (segmentLastOriginalPts - segmentFirstPts).coerceAtLeast(33_333L) + 33_333L
                }
            }

            // Copy trimmed clean AAC audio stream
            if (audioExtractor != null && outAudioTrack >= 0 && audioFormat != null) {
                audioExtractor.selectTrack(audioTrackIdx)
                val audioBuf = ByteBuffer.allocateDirect(getMaxBufferSize(audioFormat, 512 * 1024))
                var lastAudioPts = -1L
                while (true) {
                    coroutineContext.ensureActive()
                    val size = audioExtractor.readSampleData(audioBuf, 0)
                    if (size < 0) break
                    val pts = audioExtractor.sampleTime
                    if (lastWrittenVideoPts > 0L && pts > lastWrittenVideoPts + 150_000L) break
                    if (pts >= lastAudioPts) {
                        info.offset = 0
                        info.size = size
                        info.presentationTimeUs = pts
                        info.flags = mapExtractorFlags(audioExtractor.sampleFlags)
                        muxer.writeSampleData(outAudioTrack, audioBuf, info)
                        lastAudioPts = pts
                    }
                    onProgress(0.70f + ((pts.toFloat() / totalKeptUs) * 0.30f).coerceIn(0f, 0.30f))
                    audioExtractor.advance()
                }
            }
            onProgress(1f)
        } finally {
            try {
                muxer?.stop()
            } catch (_: Exception) {
            }
            try {
                muxer?.release()
            } catch (_: Exception) {
            }
            videoExtractor.release()
            audioExtractor?.release()
        }
    }

    /**
     * Decodes any Android-supported audio stream (MP3, AAC, M4A, WAV, OGG, FLAC, video audio)
     * to 16-bit PCM, applies real AudioDspEngine processing, and writes an uncompressed WAV file.
     */
    private suspend fun transcodeAudioToCleanWav(
        sourceUri: Uri,
        outputWavFile: File,
        mode: RemovalMode?,
        mergedRanges: List<ClaimRange>,
        vocalStrength: Float,
        vocalOnlyInRanges: Boolean,
        onProgress: (Float) -> Unit
    ) {
        val extractor = MediaExtractor()
        var decoder: MediaCodec? = null
        var wavWriter: WavFileWriter? = null
        try {
            extractor.setDataSource(context, sourceUri, null)
            val audioTrackIdx = findTrack(extractor, "audio/")
                ?: throw IllegalStateException("No audio track found in selected file.")
            val inputFormat = extractor.getTrackFormat(audioTrackIdx)
            val mime = inputFormat.getString(MediaFormat.KEY_MIME)!!
            val durationUs = getTrackDurationUs(inputFormat, 60_000_000L)

            var sampleRate = inputFormat.getIntOrDefault(MediaFormat.KEY_SAMPLE_RATE, 44100)
            var channelCount = inputFormat.getIntOrDefault(MediaFormat.KEY_CHANNEL_COUNT, 2)

            extractor.selectTrack(audioTrackIdx)
            decoder = MediaCodec.createDecoderByType(mime)
            decoder.configure(inputFormat, null, null, 0)
            decoder.start()

            var dsp: AudioDspEngine? = null
            var totalDecodedFrames = 0L
            var inputDone = false
            var outputDone = false
            val info = MediaCodec.BufferInfo()

            while (!outputDone) {
                coroutineContext.ensureActive()
                if (!inputDone) {
                    val inIdx = decoder.dequeueInputBuffer(10_000)
                    if (inIdx >= 0) {
                        val inBuf = decoder.getInputBuffer(inIdx)!!
                        val read = extractor.readSampleData(inBuf, 0)
                        if (read < 0) {
                            decoder.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            val pts = extractor.sampleTime
                            decoder.queueInputBuffer(inIdx, 0, read, pts, 0)
                            extractor.advance()
                            onProgress((pts.toFloat() / durationUs).coerceIn(0f, 0.99f))
                        }
                    }
                }

                val outIdx = decoder.dequeueOutputBuffer(info, 10_000)
                when {
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val fmt = decoder.outputFormat
                        sampleRate = fmt.getIntOrDefault(MediaFormat.KEY_SAMPLE_RATE, sampleRate)
                        channelCount = fmt.getIntOrDefault(MediaFormat.KEY_CHANNEL_COUNT, channelCount)
                    }
                    outIdx >= 0 -> {
                        val outBuf = decoder.getOutputBuffer(outIdx)
                        if (outBuf != null && info.size > 0) {
                            if (wavWriter == null) {
                                wavWriter = WavFileWriter(outputWavFile, sampleRate, channelCount)
                                dsp = AudioDspEngine(sampleRate, channelCount, mergedRanges, vocalStrength, vocalOnlyInRanges)
                            }
                            outBuf.position(info.offset)
                            outBuf.limit(info.offset + info.size)
                            val chunk = ByteArray(info.size)
                            outBuf.get(chunk)

                            val processed = applyDsp(dsp!!, mode, chunk, chunk.size, totalDecodedFrames)
                            val framesInChunk = chunk.size / (channelCount * 2).coerceAtLeast(2)
                            totalDecodedFrames += framesInChunk

                            if (processed.isNotEmpty()) {
                                wavWriter.writePcm(processed)
                            }
                        }
                        decoder.releaseOutputBuffer(outIdx, false)
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputDone = true
                        }
                    }
                }
            }
            onProgress(1f)
        } finally {
            try {
                wavWriter?.close()
            } catch (_: Exception) {
            }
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

    /**
     * Decodes any Android-supported audio stream to 16-bit PCM, applies real AudioDspEngine
     * processing, and encodes to clean AAC (.m4a) via hardware/software MediaCodec + MediaMuxer.
     */
    private suspend fun transcodeAudioToCleanAac(
        sourceUri: Uri,
        outputAacFile: File,
        mode: RemovalMode?,
        mergedRanges: List<ClaimRange>,
        vocalStrength: Float,
        vocalOnlyInRanges: Boolean,
        maxDurationUs: Long?,
        onProgress: (Float) -> Unit
    ) {
        val extractor = MediaExtractor()
        var decoder: MediaCodec? = null
        var encoder: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var muxerStarted = false

        try {
            extractor.setDataSource(context, sourceUri, null)
            val audioTrackIdx = findTrack(extractor, "audio/")
                ?: throw IllegalStateException("No audio track found in selected file.")
            val inputFormat = extractor.getTrackFormat(audioTrackIdx)
            val mime = inputFormat.getString(MediaFormat.KEY_MIME)!!
            val sourceDurationUs = getTrackDurationUs(inputFormat, 60_000_000L)
            val targetDurationUs = if (maxDurationUs != null) minOf(sourceDurationUs, maxDurationUs) else sourceDurationUs

            var sampleRate = inputFormat.getIntOrDefault(MediaFormat.KEY_SAMPLE_RATE, 44100)
            var channelCount = inputFormat.getIntOrDefault(MediaFormat.KEY_CHANNEL_COUNT, 2).coerceIn(1, 2)

            extractor.selectTrack(audioTrackIdx)
            decoder = MediaCodec.createDecoderByType(mime)
            decoder.configure(inputFormat, null, null, 0)
            decoder.start()

            var dsp: AudioDspEngine? = null
            var outAudioTrack = -1
            var totalDecodedFrames = 0L
            var totalEncodedFrames = 0L

            var decoderInputDone = false
            var decoderOutputDone = false
            var encoderInputEosQueued = false
            var encoderOutputDone = false

            val decInfo = MediaCodec.BufferInfo()
            val encInfo = MediaCodec.BufferInfo()

            // Pending PCM byte queue to feed encoder cleanly in any buffer size
            val pendingPcm = ArrayDeque<ByteArray>()
            var headOffset = 0

            fun ensureEncoderInitialized() {
                if (encoder != null) return
                val encFormat = MediaFormat.createAudioFormat(
                    MediaFormat.MIMETYPE_AUDIO_AAC,
                    sampleRate,
                    channelCount
                ).apply {
                    setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                    setInteger(MediaFormat.KEY_BIT_RATE, 192_000)
                    setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16 * 1024)
                }
                encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC).apply {
                    configure(encFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                    start()
                }
                muxer = MediaMuxer(outputAacFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
                dsp = AudioDspEngine(sampleRate, channelCount, mergedRanges, vocalStrength, vocalOnlyInRanges)
            }

            fun drainEncoderOutput(nonBlocking: Boolean) {
                val enc = encoder ?: return
                val timeoutUs = if (nonBlocking) 0L else 5_000L
                while (true) {
                    val outIdx = enc.dequeueOutputBuffer(encInfo, timeoutUs)
                    when {
                        outIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> break
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            val m = muxer!!
                            if (!muxerStarted) {
                                outAudioTrack = m.addTrack(enc.outputFormat)
                                m.start()
                                muxerStarted = true
                            }
                        }
                        outIdx >= 0 -> {
                            val outBuf = enc.getOutputBuffer(outIdx)
                            if (outBuf != null && encInfo.size > 0 &&
                                (encInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 &&
                                muxerStarted
                            ) {
                                outBuf.position(encInfo.offset)
                                outBuf.limit(encInfo.offset + encInfo.size)
                                muxer!!.writeSampleData(outAudioTrack, outBuf, encInfo)
                            }
                            enc.releaseOutputBuffer(outIdx, false)
                            if ((encInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                encoderOutputDone = true
                                break
                            }
                        }
                    }
                }
            }

            fun feedEncoderFromPending() {
                val enc = encoder ?: return
                val bytesPerFrame = (channelCount * 2).coerceAtLeast(2)
                while (pendingPcm.isNotEmpty()) {
                    val inIdx = enc.dequeueInputBuffer(2_000)
                    if (inIdx < 0) {
                        drainEncoderOutput(nonBlocking = true)
                        break
                    }
                    val inBuf = enc.getInputBuffer(inIdx)!!
                    inBuf.clear()
                    var written = 0
                    val maxWritable = (inBuf.capacity() / bytesPerFrame) * bytesPerFrame

                    while (pendingPcm.isNotEmpty() && written < maxWritable) {
                        val head = pendingPcm.first()
                        val avail = head.size - headOffset
                        val toCopy = minOf(avail, maxWritable - written)
                        inBuf.put(head, headOffset, toCopy)
                        headOffset += toCopy
                        written += toCopy
                        if (headOffset >= head.size) {
                            pendingPcm.removeFirst()
                            headOffset = 0
                        }
                    }

                    val ptsUs = (totalEncodedFrames * 1_000_000L) / sampleRate
                    totalEncodedFrames += (written / bytesPerFrame)
                    enc.queueInputBuffer(inIdx, 0, written, ptsUs, 0)
                    drainEncoderOutput(nonBlocking = true)
                }

                if (decoderOutputDone && pendingPcm.isEmpty() && !encoderInputEosQueued) {
                    val inIdx = enc.dequeueInputBuffer(5_000)
                    if (inIdx >= 0) {
                        val ptsUs = (totalEncodedFrames * 1_000_000L) / sampleRate
                        enc.queueInputBuffer(inIdx, 0, 0, ptsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        encoderInputEosQueued = true
                    }
                }
            }

            while (!encoderOutputDone) {
                coroutineContext.ensureActive()

                // 1) Feed decoder
                if (!decoderInputDone && pendingPcm.size < 16) {
                    val inIdx = decoder.dequeueInputBuffer(5_000)
                    if (inIdx >= 0) {
                        val inBuf = decoder.getInputBuffer(inIdx)!!
                        val read = extractor.readSampleData(inBuf, 0)
                        val pts = extractor.sampleTime
                        if (read < 0 || (maxDurationUs != null && pts > maxDurationUs)) {
                            decoder.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            decoderInputDone = true
                        } else {
                            decoder.queueInputBuffer(inIdx, 0, read, pts, 0)
                            extractor.advance()
                            onProgress((pts.toFloat() / targetDurationUs).coerceIn(0f, 0.98f))
                        }
                    }
                }

                // 2) Drain decoder into DSP -> pendingPcm queue
                if (!decoderOutputDone) {
                    val outIdx = decoder.dequeueOutputBuffer(decInfo, 5_000)
                    when {
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            val fmt = decoder.outputFormat
                            sampleRate = fmt.getIntOrDefault(MediaFormat.KEY_SAMPLE_RATE, sampleRate)
                            channelCount = fmt.getIntOrDefault(MediaFormat.KEY_CHANNEL_COUNT, channelCount).coerceIn(1, 2)
                        }
                        outIdx >= 0 -> {
                            val outBuf = decoder.getOutputBuffer(outIdx)
                            if (outBuf != null && decInfo.size > 0) {
                                ensureEncoderInitialized()
                                outBuf.position(decInfo.offset)
                                outBuf.limit(decInfo.offset + decInfo.size)
                                val rawChunk = ByteArray(decInfo.size)
                                outBuf.get(rawChunk)

                                val processed = applyDsp(dsp!!, mode, rawChunk, rawChunk.size, totalDecodedFrames)
                                val framesInChunk = rawChunk.size / (channelCount * 2).coerceAtLeast(2)
                                totalDecodedFrames += framesInChunk

                                if (processed.isNotEmpty()) {
                                    pendingPcm.addLast(processed)
                                }
                            }
                            decoder.releaseOutputBuffer(outIdx, false)
                            if ((decInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                decoderOutputDone = true
                                ensureEncoderInitialized()
                            }
                        }
                    }
                }

                // 3) Feed & drain encoder
                feedEncoderFromPending()
                drainEncoderOutput(nonBlocking = !decoderOutputDone)
            }

            onProgress(1f)
        } finally {
            try {
                if (muxerStarted) muxer?.stop()
            } catch (_: Exception) {
            }
            try {
                muxer?.release()
            } catch (_: Exception) {
            }
            try {
                encoder?.stop()
            } catch (_: Exception) {
            }
            try {
                encoder?.release()
            } catch (_: Exception) {
            }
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

    private fun applyDsp(
        dsp: AudioDspEngine,
        mode: RemovalMode?,
        chunk: ByteArray,
        length: Int,
        startFrameIndex: Long
    ): ByteArray {
        return when (mode) {
            RemovalMode.MUTE_CLAIMED -> dsp.processMuteInPlace(chunk, length, startFrameIndex)
            RemovalMode.VOCAL_ISOLATE -> dsp.processVocalIsolateInPlace(chunk, length, startFrameIndex)
            RemovalMode.TRIM_CLAIMED -> dsp.filterKeepFrames(chunk, length, startFrameIndex)
            else -> chunk
        }
    }

    private fun findTrack(extractor: MediaExtractor, mimePrefix: String): Int? {
        for (i in 0 until extractor.trackCount) {
            val mime = extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME).orEmpty()
            if (mime.startsWith(mimePrefix)) return i
        }
        return null
    }

    private fun getTrackDurationUs(format: MediaFormat, fallbackUs: Long): Long {
        return if (format.containsKey(MediaFormat.KEY_DURATION)) {
            format.getLong(MediaFormat.KEY_DURATION).coerceAtLeast(1_000_000L)
        } else {
            fallbackUs.coerceAtLeast(1_000_000L)
        }
    }

    private fun getMaxBufferSize(format: MediaFormat, defaultSize: Int): Int {
        return if (format.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
            format.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE).coerceIn(64 * 1024, 4 * 1024 * 1024)
        } else {
            defaultSize
        }
    }

    private fun MediaFormat.getIntOrDefault(key: String, default: Int): Int {
        return if (containsKey(key)) getInteger(key) else default
    }

    private fun mapExtractorFlags(sampleFlags: Int): Int {
        var flags = 0
        if ((sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
            flags = flags or MediaCodec.BUFFER_FLAG_KEY_FRAME
        }
        if ((sampleFlags and MediaExtractor.SAMPLE_FLAG_PARTIAL_FRAME) != 0) {
            flags = flags or MediaCodec.BUFFER_FLAG_PARTIAL_FRAME
        }
        return flags
    }
}
