package com.example.media

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 2nd-order Biquad IIR filter (RBJ Audio EQ Cookbook) for real PCM speech bandpass filtering.
 */
class BiquadFilter(
    private val b0: Double,
    private val b1: Double,
    private val b2: Double,
    private val a1: Double,
    private val a2: Double
) {
    private var z1 = 0.0
    private var z2 = 0.0

    fun process(input: Double): Double {
        val out = input * b0 + z1
        z1 = input * b1 + z2 - a1 * out
        z2 = input * b2 - a2 * out
        return out
    }

    fun reset() {
        z1 = 0.0
        z2 = 0.0
    }

    companion object {
        fun highPass(sampleRate: Int, cutoffHz: Double, q: Double = 0.7071): BiquadFilter {
            val sr = sampleRate.coerceAtLeast(8000).toDouble()
            val fc = cutoffHz.coerceIn(20.0, sr * 0.45)
            val w0 = 2.0 * PI * fc / sr
            val cosW0 = cos(w0)
            val alpha = sin(w0) / (2.0 * q)
            val a0 = 1.0 + alpha
            return BiquadFilter(
                b0 = ((1.0 + cosW0) / 2.0) / a0,
                b1 = (-(1.0 + cosW0)) / a0,
                b2 = ((1.0 + cosW0) / 2.0) / a0,
                a1 = (-2.0 * cosW0) / a0,
                a2 = (1.0 - alpha) / a0
            )
        }

        fun lowPass(sampleRate: Int, cutoffHz: Double, q: Double = 0.7071): BiquadFilter {
            val sr = sampleRate.coerceAtLeast(8000).toDouble()
            val fc = cutoffHz.coerceIn(100.0, sr * 0.45)
            val w0 = 2.0 * PI * fc / sr
            val cosW0 = cos(w0)
            val alpha = sin(w0) / (2.0 * q)
            val a0 = 1.0 + alpha
            return BiquadFilter(
                b0 = ((1.0 - cosW0) / 2.0) / a0,
                b1 = (1.0 - cosW0) / a0,
                b2 = ((1.0 - cosW0) / 2.0) / a0,
                a1 = (-2.0 * cosW0) / a0,
                a2 = (1.0 - alpha) / a0
            )
        }
    }
}

/**
 * Real-time PCM DSP processor for muting claimed ranges, center-channel vocal isolation
 * (removing stereo background music while preserving speech), and splice-free trimming.
 */
class AudioDspEngine(
    private val sampleRate: Int,
    private val channelCount: Int,
    private val mergedRanges: List<ClaimRange>,
    private val vocalStrength: Float = 0.80f,
    private val vocalOnlyInRanges: Boolean = false
) {
    private val fadeMs = 40.0
    private val hpf = BiquadFilter.highPass(sampleRate, 185.0, 0.7071)
    private val lpf = BiquadFilter.lowPass(sampleRate, 4200.0, 0.7071)
    private val hpfPresence = BiquadFilter.highPass(sampleRate, 260.0, 0.7071)

    // Envelope trackers for stereo Mid-Side music suppression
    private var midEnv = 0.0
    private var sideEnv = 0.0
    private val envAttack = 1.0 - kotlin.math.exp(-1.0 / (sampleRate * 0.006))
    private val envRelease = 1.0 - kotlin.math.exp(-1.0 / (sampleRate * 0.045))

    /**
     * Returns wet blend weight in [0.0, 1.0] for whether a timestamp is inside a claimed range,
     * smoothly ramped over 40ms using a cosine curve to avoid clicks/pops.
     */
    private fun claimRangeBlend(timeMs: Double): Double {
        if (mergedRanges.isEmpty()) return 0.0
        var maxBlend = 0.0
        for (range in mergedRanges) {
            val start = range.startMs.toDouble()
            val end = range.endMs.toDouble()
            val blend = when {
                timeMs in start..end -> 1.0
                timeMs in (start - fadeMs)..start -> {
                    val t = ((timeMs - (start - fadeMs)) / fadeMs).coerceIn(0.0, 1.0)
                    0.5 - 0.5 * cos(PI * t)
                }
                timeMs in end..(end + fadeMs) -> {
                    val t = ((timeMs - end) / fadeMs).coerceIn(0.0, 1.0)
                    0.5 + 0.5 * cos(PI * t)
                }
                else -> 0.0
            }
            if (blend > maxBlend) maxBlend = blend
        }
        return maxBlend
    }

    /**
     * Mutes all samples inside claimed ranges with smooth cosine fades.
     * Modifies [pcmBytes] in place and returns the same array.
     */
    fun processMuteInPlace(pcmBytes: ByteArray, length: Int, startFrameIndex: Long): ByteArray {
        val shortCount = length / 2
        val channels = channelCount.coerceAtLeast(1)
        val frameCount = shortCount / channels
        val buf = ByteBuffer.wrap(pcmBytes, 0, length).order(ByteOrder.LITTLE_ENDIAN)

        for (f in 0 until frameCount) {
            val timeMs = ((startFrameIndex + f) * 1000.0) / sampleRate
            val muteBlend = claimRangeBlend(timeMs)
            if (muteBlend > 0.0) {
                val gain = 1.0 - muteBlend
                for (c in 0 until channels) {
                    val bytePos = (f * channels + c) * 2
                    val sample = buf.getShort(bytePos).toDouble()
                    val out = (sample * gain).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                    buf.putShort(bytePos, out.toShort())
                }
            }
        }
        return pcmBytes
    }

    /**
     * Suppresses wide stereo background music and bass/treble percussion while preserving
     * center-panned spoken vocals via Mid-Side center dominance gating + voice bandpass EQ.
     */
    fun processVocalIsolateInPlace(pcmBytes: ByteArray, length: Int, startFrameIndex: Long): ByteArray {
        val shortCount = length / 2
        val channels = channelCount.coerceAtLeast(1)
        val frameCount = shortCount / channels
        val buf = ByteBuffer.wrap(pcmBytes, 0, length).order(ByteOrder.LITTLE_ENDIAN)
        val strength = vocalStrength.coerceIn(0.2f, 1.0f).toDouble()

        for (f in 0 until frameCount) {
            val timeMs = ((startFrameIndex + f) * 1000.0) / sampleRate
            val wet = if (vocalOnlyInRanges && mergedRanges.isNotEmpty()) {
                claimRangeBlend(timeMs)
            } else {
                1.0
            }

            if (channels >= 2) {
                val basePos = f * channels * 2
                val left = buf.getShort(basePos) / 32768.0
                val right = buf.getShort(basePos + 2) / 32768.0

                val mid = 0.5 * (left + right)
                val side = 0.5 * (left - right)

                val absMid = abs(mid)
                val absSide = abs(side)
                midEnv += if (absMid > midEnv) (absMid - midEnv) * envAttack else (absMid - midEnv) * envRelease
                sideEnv += if (absSide > sideEnv) (absSide - sideEnv) * envAttack else (absSide - sideEnv) * envRelease

                // Center-channel dominance mask: strong attenuation whenever stereo music energy dominates
                val suppressionFactor = 1.4 + strength * 3.2
                val ratio = midEnv / (midEnv + sideEnv * suppressionFactor + 1e-5)
                val centerGate = ratio.pow(1.1 + strength * 0.9)

                val bandPassed = lpf.process(hpf.process(mid))
                val voiceBoost = hpfPresence.process(bandPassed) * 0.25
                val isolated = ((bandPassed + voiceBoost) * centerGate * (1.15 + strength * 0.2)).coerceIn(-0.98, 0.98)

                if (wet > 0.001) {
                    val outL = (left * (1.0 - wet) + isolated * wet).coerceIn(-1.0, 1.0)
                    val outR = (right * (1.0 - wet) + isolated * wet).coerceIn(-1.0, 1.0)
                    buf.putShort(basePos, (outL * 32767.0).toInt().toShort())
                    buf.putShort(basePos + 2, (outR * 32767.0).toInt().toShort())
                }
            } else {
                val bytePos = f * 2
                val sample = buf.getShort(bytePos) / 32768.0
                val filtered = lpf.process(hpf.process(sample))
                val absVal = abs(filtered)
                midEnv += if (absVal > midEnv) (absVal - midEnv) * envAttack else (absVal - midEnv) * envRelease
                val gate = if (midEnv < 0.015 * strength) (midEnv / (0.015 * strength + 1e-6)).pow(1.4) else 1.0
                val isolated = (filtered * gate * 1.15).coerceIn(-0.98, 0.98)
                if (wet > 0.001) {
                    val out = (sample * (1.0 - wet) + isolated * wet).coerceIn(-1.0, 1.0)
                    buf.putShort(bytePos, (out * 32767.0).toInt().toShort())
                }
            }
        }
        return pcmBytes
    }

    /**
     * Filters out frames inside claimed ranges (TRIM_CLAIMED), applying a short 12ms fade at cut edges
     * to prevent audible clicks at splice boundaries. Returns only the kept PCM bytes.
     */
    fun filterKeepFrames(pcmBytes: ByteArray, length: Int, startFrameIndex: Long): ByteArray {
        val channels = channelCount.coerceAtLeast(1)
        val bytesPerFrame = channels * 2
        val frameCount = length / bytesPerFrame
        val out = ByteArray(length)
        val inBuf = ByteBuffer.wrap(pcmBytes, 0, length).order(ByteOrder.LITTLE_ENDIAN)
        val outBuf = ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN)
        val edgeFadeMs = 12.0
        var outFrame = 0

        for (f in 0 until frameCount) {
            val timeMs = ((startFrameIndex + f) * 1000.0) / sampleRate
            var drop = false
            var edgeGain = 1.0
            for (range in mergedRanges) {
                val start = range.startMs.toDouble()
                val end = range.endMs.toDouble()
                if (timeMs >= start && timeMs <= end) {
                    drop = true
                    break
                }
                if (timeMs >= start - edgeFadeMs && timeMs < start) {
                    edgeGain = minOf(edgeGain, ((start - timeMs) / edgeFadeMs).coerceIn(0.0, 1.0))
                } else if (timeMs > end && timeMs <= end + edgeFadeMs) {
                    edgeGain = minOf(edgeGain, ((timeMs - end) / edgeFadeMs).coerceIn(0.0, 1.0))
                }
            }
            if (!drop) {
                for (c in 0 until channels) {
                    val sample = inBuf.getShort((f * channels + c) * 2).toDouble()
                    val scaled = (sample * edgeGain).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                    outBuf.putShort((outFrame * channels + c) * 2, scaled.toShort())
                }
                outFrame++
            }
        }
        return out.copyOf(outFrame * bytesPerFrame)
    }

    companion object {
        fun computeKeptIntervalsUs(durationUs: Long, mergedRanges: List<ClaimRange>): List<Pair<Long, Long>> {
            if (mergedRanges.isEmpty()) return listOf(0L to durationUs)
            val kept = mutableListOf<Pair<Long, Long>>()
            var cursorUs = 0L
            for (range in mergedRanges) {
                val startUs = (range.startMs * 1000L).coerceIn(0L, durationUs)
                val endUs = (range.endMs * 1000L).coerceIn(startUs, durationUs)
                if (startUs > cursorUs + 50_000L) {
                    kept.add(cursorUs to startUs)
                }
                cursorUs = maxOf(cursorUs, endUs)
            }
            if (durationUs > cursorUs + 50_000L) {
                kept.add(cursorUs to durationUs)
            }
            return kept
        }
    }
}

/**
 * Writes standard 16-bit PCM RIFF/WAVE files with valid headers backpatched on close.
 */
class WavFileWriter(
    file: File,
    private val sampleRate: Int,
    private val channelCount: Int
) : AutoCloseable {
    private val raf = RandomAccessFile(file, "rw")
    private var totalAudioBytes = 0L

    init {
        raf.setLength(0L)
        // Reserve 44-byte WAV header
        raf.write(ByteArray(44))
    }

    fun writePcm(data: ByteArray, offset: Int = 0, length: Int = data.size) {
        if (length <= 0) return
        raf.write(data, offset, length)
        totalAudioBytes += length
    }

    override fun close() {
        val bitsPerSample = 16
        val byteRate = sampleRate * channelCount * bitsPerSample / 8
        val blockAlign = channelCount * bitsPerSample / 8
        val dataSize = totalAudioBytes.coerceAtMost(Int.MAX_VALUE.toLong() - 36L).toInt()
        val riffChunkSize = 36 + dataSize

        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        header.put("RIFF".toByteArray(Charsets.US_ASCII))
        header.putInt(riffChunkSize)
        header.put("WAVE".toByteArray(Charsets.US_ASCII))
        header.put("fmt ".toByteArray(Charsets.US_ASCII))
        header.putInt(16) // PCM fmt chunk size
        header.putShort(1) // PCM format tag
        header.putShort(channelCount.toShort())
        header.putInt(sampleRate)
        header.putInt(byteRate)
        header.putShort(blockAlign.toShort())
        header.putShort(bitsPerSample.toShort())
        header.put("data".toByteArray(Charsets.US_ASCII))
        header.putInt(dataSize)

        raf.seek(0L)
        raf.write(header.array())
        raf.close()
    }
}
