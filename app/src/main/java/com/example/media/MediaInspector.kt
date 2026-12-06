package com.example.media

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class MediaInspector(private val context: Context) {

    suspend fun inspect(uri: Uri): MediaInfo = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        var displayName = "media_file"
        var fileSizeBytes = 0L

        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0 && !cursor.isNull(nameIdx)) {
                        displayName = cursor.getString(nameIdx)
                    }
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                        fileSizeBytes = cursor.getLong(sizeIdx)
                    }
                }
            }

        val resolvedMime = resolver.getType(uri) ?: guessMimeFromName(displayName)

        var hasVideoTrack = false
        var hasAudioTrack = false
        var videoWidth = 0
        var videoHeight = 0
        var rotationDegrees = 0
        var audioSampleRate = 44100
        var audioChannelCount = 2
        var audioBitrate = 0
        var audioMime = ""
        var extractorDurationMs = 0L

        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(context, uri, null)
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
                if (format.containsKey(MediaFormat.KEY_DURATION)) {
                    val durMs = format.getLong(MediaFormat.KEY_DURATION) / 1000L
                    if (durMs > extractorDurationMs) extractorDurationMs = durMs
                }
                if (mime.startsWith("video/") && !hasVideoTrack) {
                    hasVideoTrack = true
                    videoWidth = format.getIntOrDefault(MediaFormat.KEY_WIDTH, 0)
                    videoHeight = format.getIntOrDefault(MediaFormat.KEY_HEIGHT, 0)
                    rotationDegrees = format.getIntOrDefault(MediaFormat.KEY_ROTATION, 0)
                } else if (mime.startsWith("audio/") && !hasAudioTrack) {
                    hasAudioTrack = true
                    audioMime = mime
                    audioSampleRate = format.getIntOrDefault(MediaFormat.KEY_SAMPLE_RATE, 44100)
                    audioChannelCount = format.getIntOrDefault(MediaFormat.KEY_CHANNEL_COUNT, 2)
                    audioBitrate = format.getIntOrDefault(MediaFormat.KEY_BIT_RATE, 0)
                }
            }
        } finally {
            extractor.release()
        }

        var durationMs = extractorDurationMs
        var thumbnail: Bitmap? = null
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            val metaDuration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
            if (metaDuration != null && metaDuration > 0L) {
                durationMs = metaDuration
            }
            if (hasVideoTrack) {
                if (videoWidth == 0) {
                    videoWidth = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
                }
                if (videoHeight == 0) {
                    videoHeight = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
                }
                if (rotationDegrees == 0) {
                    rotationDegrees = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
                }
                thumbnail = retriever.getFrameAtTime(
                    (durationMs * 1000L / 4L).coerceAtLeast(0L),
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC
                )
            }
            if (audioBitrate == 0) {
                audioBitrate = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toIntOrNull() ?: 0
            }
        } catch (_: Exception) {
            // Keep values from MediaExtractor if retriever fails on unusual containers
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
            }
        }

        val mediaType = if (hasVideoTrack || resolvedMime.startsWith("video/")) {
            MediaType.VIDEO
        } else {
            MediaType.AUDIO
        }

        MediaInfo(
            uri = uri,
            displayName = displayName,
            mimeType = resolvedMime,
            mediaType = mediaType,
            fileSizeBytes = fileSizeBytes,
            durationMs = durationMs.coerceAtLeast(1000L),
            hasVideoTrack = hasVideoTrack,
            hasAudioTrack = hasAudioTrack,
            videoWidth = videoWidth,
            videoHeight = videoHeight,
            rotationDegrees = rotationDegrees,
            audioSampleRate = audioSampleRate,
            audioChannelCount = audioChannelCount,
            audioBitrate = audioBitrate,
            audioMime = audioMime,
            thumbnail = thumbnail
        )
    }

    private fun MediaFormat.getIntOrDefault(key: String, default: Int): Int {
        return if (containsKey(key)) getInteger(key) else default
    }

    private fun guessMimeFromName(name: String): String {
        return when (name.substringAfterLast('.', "").lowercase()) {
            "mp4", "m4v" -> "video/mp4"
            "mov" -> "video/quicktime"
            "mkv" -> "video/x-matroska"
            "webm" -> "video/webm"
            "mp3" -> "audio/mpeg"
            "m4a", "aac" -> "audio/mp4"
            "wav" -> "audio/wav"
            "ogg" -> "audio/ogg"
            "flac" -> "audio/flac"
            else -> "application/octet-stream"
        }
    }
}
