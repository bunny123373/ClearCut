package com.example

import com.example.media.AudioDspEngine
import com.example.media.ClaimRange
import com.example.media.TimecodeUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs

class AudioDspEngineTest {

    @Test
    fun parseYouTubeTimestampRanges_parsesCommonFormats() {
        val r1 = TimecodeUtils.parseTimestampRange("0:14 - 0:42", 120_000L)
        assertNotNull(r1)
        assertEquals(14_000L, r1!!.first)
        assertEquals(42_000L, r1.second)

        val r2 = TimecodeUtils.parseTimestampRange("01:05–01:38", 180_000L)
        assertNotNull(r2)
        assertEquals(65_000L, r2!!.first)
        assertEquals(98_000L, r2.second)
    }

    @Test
    fun muteInPlace_silencesInsideClaimedRangeAndPreservesOutside() {
        val sampleRate = 1000 // 1 frame = 1ms for clean test math
        val channels = 2
        val totalFrames = 500
        val pcm = ByteArray(totalFrames * channels * 2)
        val buf = ByteBuffer.wrap(pcm).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until totalFrames * channels) {
            buf.putShort(i * 2, 16000)
        }

        val dsp = AudioDspEngine(
            sampleRate = sampleRate,
            channelCount = channels,
            mergedRanges = listOf(ClaimRange(startMs = 200L, endMs = 300L))
        )
        dsp.processMuteInPlace(pcm, pcm.size, startFrameIndex = 0L)

        // Frame 50 (50ms) is well outside [200..300] -> untouched
        assertEquals(16000.toShort(), buf.getShort(50 * channels * 2))
        // Frame 250 (250ms) is inside [200..300] -> silenced to 0
        assertEquals(0.toShort(), buf.getShort(250 * channels * 2))
        // Frame 450 (450ms) is well after [200..300] -> untouched
        assertEquals(16000.toShort(), buf.getShort(450 * channels * 2))
    }

    @Test
    fun vocalIsolate_suppressesPureStereoSideSignal() {
        val sampleRate = 44100
        val channels = 2
        val frames = 2000
        val pcm = ByteArray(frames * channels * 2)
        val buf = ByteBuffer.wrap(pcm).order(ByteOrder.LITTLE_ENDIAN)
        // Out-of-phase pure side signal (L = +12000, R = -12000) -> mid is 0
        for (f in 0 until frames) {
            buf.putShort((f * 2) * 2, 12000)
            buf.putShort((f * 2 + 1) * 2, (-12000).toShort())
        }

        val dsp = AudioDspEngine(
            sampleRate = sampleRate,
            channelCount = channels,
            mergedRanges = emptyList(),
            vocalStrength = 0.9f,
            vocalOnlyInRanges = false
        )
        dsp.processVocalIsolateInPlace(pcm, pcm.size, 0L)

        // Pure side signal should collapse near zero
        val sampleAfter = abs(buf.getShort((1500 * 2) * 2).toInt())
        assertTrue("Expected stereo side signal to be suppressed, got $sampleAfter", sampleAfter < 200)
    }

    @Test
    fun filterKeepFrames_removesClaimedInterval() {
        val sampleRate = 1000
        val channels = 1
        val totalFrames = 500
        val pcm = ByteArray(totalFrames * 2)
        val buf = ByteBuffer.wrap(pcm).order(ByteOrder.LITTLE_ENDIAN)
        for (f in 0 until totalFrames) {
            buf.putShort(f * 2, 10000)
        }

        val dsp = AudioDspEngine(
            sampleRate = sampleRate,
            channelCount = channels,
            mergedRanges = listOf(ClaimRange(startMs = 100L, endMs = 300L))
        )
        val kept = dsp.filterKeepFrames(pcm, pcm.size, 0L)
        val keptFrames = kept.size / 2
        // Removed 201ms [100..300], should keep ~299 frames
        assertTrue("Expected ~299 kept frames, got $keptFrames", keptFrames in 295..302)
    }
}
