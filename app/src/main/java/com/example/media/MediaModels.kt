package com.example.media

import android.graphics.Bitmap
import android.net.Uri
import java.io.File
import java.util.Locale
import java.util.UUID

enum class MediaType {
    VIDEO,
    AUDIO
}

enum class RemovalMode(
    val title: String,
    val shortTitle: String,
    val description: String,
    val supportsVideo: Boolean,
    val supportsAudio: Boolean,
    val requiresRanges: Boolean
) {
    MUTE_CLAIMED(
        title = "Mute Claimed Ranges",
        shortTitle = "Mute",
        description = "Silences copyright-claimed segments with smooth 40ms fades. Video stays lossless.",
        supportsVideo = true,
        supportsAudio = true,
        requiresRanges = true
    ),
    VOCAL_ISOLATE(
        title = "Remove Music (Keep Voice)",
        shortTitle = "Voice Only",
        description = "Center-channel vocal isolation & speech bandpass DSP suppresses stereo background music.",
        supportsVideo = true,
        supportsAudio = true,
        requiresRanges = false
    ),
    TRIM_CLAIMED(
        title = "Cut Out Claimed Ranges",
        shortTitle = "Cut Out",
        description = "Physically removes copyrighted timestamp segments and stitches clean parts together.",
        supportsVideo = true,
        supportsAudio = true,
        requiresRanges = true
    ),
    STRIP_ALL_AUDIO(
        title = "Strip Entire Audio Track",
        shortTitle = "Strip Audio",
        description = "Lossless instant remux removing the full audio stream to produce a clean silent video.",
        supportsVideo = true,
        supportsAudio = false,
        requiresRanges = false
    ),
    REPLACE_AUDIO(
        title = "Replace Audio Track",
        shortTitle = "Replace",
        description = "Swaps copyrighted audio with your own clean MP3/M4A/WAV track while keeping original video.",
        supportsVideo = true,
        supportsAudio = false,
        requiresRanges = false
    )
}

enum class AudioExportFormat(
    val label: String,
    val extension: String,
    val mimeType: String,
    val subtitle: String
) {
    M4A_AAC(
        label = "M4A (AAC 192k)",
        extension = "m4a",
        mimeType = "audio/mp4",
        subtitle = "Compact, universal YouTube & mobile audio"
    ),
    WAV_PCM(
        label = "WAV (Lossless PCM)",
        extension = "wav",
        mimeType = "audio/wav",
        subtitle = "Uncompressed 16-bit studio audio"
    )
}

data class ClaimRange(
    val id: String = UUID.randomUUID().toString(),
    val startMs: Long,
    val endMs: Long,
    val label: String = ""
) {
    val durationMs: Long get() = (endMs - startMs).coerceAtLeast(0L)
}

data class MediaInfo(
    val uri: Uri,
    val displayName: String,
    val mimeType: String,
    val mediaType: MediaType,
    val fileSizeBytes: Long,
    val durationMs: Long,
    val hasVideoTrack: Boolean,
    val hasAudioTrack: Boolean,
    val videoWidth: Int = 0,
    val videoHeight: Int = 0,
    val rotationDegrees: Int = 0,
    val audioSampleRate: Int = 44100,
    val audioChannelCount: Int = 2,
    val audioBitrate: Int = 0,
    val audioMime: String = "",
    val thumbnail: Bitmap? = null
)

data class ExportedMediaItem(
    val file: File,
    val shareUri: Uri,
    val displayName: String,
    val mediaType: MediaType,
    val mimeType: String,
    val sizeBytes: Long,
    val durationMs: Long,
    val createdAtMs: Long,
    val publicGallerySaved: Boolean = false
)

data class ProcessingProgress(
    val fraction: Float,
    val stage: String,
    val currentStageIndex: Int = 0,
    val processedTimeMs: Long = 0L,
    val totalTimeMs: Long = 0L,
    val elapsedMs: Long = 0L,
    val etaMs: Long? = null,
    val speedMultiplier: Float = 0f,
    val outputBytesWritten: Long = 0L,
    val pipelineDetail: String = ""
)

object TimecodeUtils {
    fun formatTimecode(ms: Long, includeTenths: Boolean = false): String {
        val safe = ms.coerceAtLeast(0L)
        val totalSeconds = safe / 1000L
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        val tenths = (safe % 1000L) / 100L
        return when {
            hours > 0 && includeTenths ->
                String.format(Locale.US, "%d:%02d:%02d.%d", hours, minutes, seconds, tenths)
            hours > 0 ->
                String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
            includeTenths ->
                String.format(Locale.US, "%02d:%02d.%d", minutes, seconds, tenths)
            else ->
                String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    fun formatFileSize(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024.0) return String.format(Locale.US, "%.2f MB", mb)
        val gb = mb / 1024.0
        return String.format(Locale.US, "%.2f GB", gb)
    }

    /**
     * Parses YouTube Studio style timestamp strings such as:
     * "0:14 - 0:42", "01:05–01:38", "0:00:12 to 0:00:45", "1:10-2:05"
     */
    fun parseTimestampRange(input: String, maxDurationMs: Long): Pair<Long, Long>? {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return null
        val regex = Regex(
            """(\d{1,2}:\d{2}(?::\d{2})?(?:\.\d{1,2})?)\s*(?:-|–|—|to)\s*(\d{1,2}:\d{2}(?::\d{2})?(?:\.\d{1,2})?)""",
            RegexOption.IGNORE_CASE
        )
        val match = regex.find(trimmed) ?: return null
        val startMs = parseSingleTimecode(match.groupValues[1]) ?: return null
        val endMs = parseSingleTimecode(match.groupValues[2]) ?: return null
        if (endMs <= startMs) return null
        val clampedStart = startMs.coerceIn(0L, (maxDurationMs - 200L).coerceAtLeast(0L))
        val clampedEnd = endMs.coerceIn((clampedStart + 200L).coerceAtMost(maxDurationMs), maxDurationMs)
        if (clampedEnd <= clampedStart) return null
        return clampedStart to clampedEnd
    }

    fun parseSingleTimecode(token: String): Long? {
        val parts = token.trim().split(":")
        return try {
            when (parts.size) {
                2 -> {
                    val mins = parts[0].toLong()
                    val secs = parts[1].toDouble()
                    ((mins * 60.0 + secs) * 1000.0).toLong()
                }
                3 -> {
                    val hrs = parts[0].toLong()
                    val mins = parts[1].toLong()
                    val secs = parts[2].toDouble()
                    (((hrs * 3600.0) + (mins * 60.0) + secs) * 1000.0).toLong()
                }
                else -> null
            }
        } catch (_: NumberFormatException) {
            null
        }
    }

    fun mergeOverlappingRanges(ranges: List<ClaimRange>): List<ClaimRange> {
        if (ranges.isEmpty()) return emptyList()
        val sorted = ranges.filter { it.endMs > it.startMs }.sortedBy { it.startMs }
        if (sorted.isEmpty()) return emptyList()
        val merged = mutableListOf(sorted.first())
        for (i in 1 until sorted.size) {
            val current = sorted[i]
            val last = merged.last()
            if (current.startMs <= last.endMs) {
                merged[merged.lastIndex] = last.copy(endMs = maxOf(last.endMs, current.endMs))
            } else {
                merged.add(current)
            }
        }
        return merged
    }
}
