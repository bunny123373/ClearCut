package com.example.media

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MediaExportRepository(private val context: Context) {

    private val exportsDir: File
        get() {
            val base = context.getExternalFilesDir("ClearCutExports") ?: File(context.filesDir, "ClearCutExports")
            if (!base.exists()) base.mkdirs()
            return base
        }

    fun createOutputFile(
        sourceName: String,
        mediaType: MediaType,
        mode: RemovalMode,
        audioFormat: AudioExportFormat
    ): File {
        val cleanBase = sourceName
            .substringBeforeLast('.')
            .replace(Regex("[^A-Za-z0-9_-]"), "_")
            .take(28)
            .ifBlank { "media" }
        val modeTag = when (mode) {
            RemovalMode.MUTE_CLAIMED -> "muted"
            RemovalMode.VOCAL_ISOLATE -> "voice"
            RemovalMode.TRIM_CLAIMED -> "trimmed"
            RemovalMode.STRIP_ALL_AUDIO -> "silent"
            RemovalMode.REPLACE_AUDIO -> "replaced"
        }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val ext = if (mediaType == MediaType.VIDEO) "mp4" else audioFormat.extension
        return File(exportsDir, "${cleanBase}_${modeTag}_${stamp}.${ext}")
    }

    /**
     * Publishes a copy of the cleaned export to the public Android Gallery/Music library
     * via MediaStore (API 29+) with zero storage permissions required.
     */
    suspend fun publishToPublicMediaStore(
        file: File,
        mediaType: MediaType,
        mimeType: String
    ): Boolean = withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return@withContext false
        }
        try {
            val resolver = context.contentResolver
            val collection = if (mediaType == MediaType.VIDEO) {
                MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            } else {
                MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            }
            val relativePath = if (mediaType == MediaType.VIDEO) {
                "${Environment.DIRECTORY_MOVIES}/ClearCut"
            } else {
                "${Environment.DIRECTORY_MUSIC}/ClearCut"
            }

            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, file.name)
                put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }

            val itemUri = resolver.insert(collection, values) ?: return@withContext false
            resolver.openOutputStream(itemUri)?.use { outStream ->
                file.inputStream().use { inStream ->
                    inStream.copyTo(outStream)
                }
            }
            values.clear()
            values.put(MediaStore.MediaColumns.IS_PENDING, 0)
            resolver.update(itemUri, values, null, null)
            true
        } catch (_: Exception) {
            false
        }
    }

    suspend fun copyExportToUri(sourceFile: File, targetUri: Uri): Boolean = withContext(Dispatchers.IO) {
        try {
            context.contentResolver.openOutputStream(targetUri)?.use { out ->
                sourceFile.inputStream().use { input ->
                    input.copyTo(out)
                }
            } != null
        } catch (_: Exception) {
            false
        }
    }

    suspend fun listExports(): List<ExportedMediaItem> = withContext(Dispatchers.IO) {
        val files = exportsDir.listFiles()
            ?.filter { it.isFile && it.length() > 0L }
            ?.sortedByDescending { it.lastModified() }
            ?: emptyList()

        files.map { file -> buildExportItem(file, publicGallerySaved = false) }
    }

    suspend fun buildExportItem(file: File, publicGallerySaved: Boolean): ExportedMediaItem =
        withContext(Dispatchers.IO) {
            val ext = file.extension.lowercase(Locale.US)
            val isVideo = ext == "mp4" || ext == "mov" || ext == "mkv"
            val mimeType = when (ext) {
                "mp4" -> "video/mp4"
                "wav" -> "audio/wav"
                "m4a" -> "audio/mp4"
                else -> if (isVideo) "video/mp4" else "audio/mp4"
            }
            var durationMs = 0L
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(file.absolutePath)
                durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull() ?: 0L
            } catch (_: Exception) {
            } finally {
                try {
                    retriever.release()
                } catch (_: Exception) {
                }
            }

            val shareUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )

            ExportedMediaItem(
                file = file,
                shareUri = shareUri,
                displayName = file.name,
                mediaType = if (isVideo) MediaType.VIDEO else MediaType.AUDIO,
                mimeType = mimeType,
                sizeBytes = file.length(),
                durationMs = durationMs,
                createdAtMs = file.lastModified(),
                publicGallerySaved = publicGallerySaved
            )
        }

    suspend fun deleteExport(file: File): Boolean = withContext(Dispatchers.IO) {
        try {
            file.delete()
        } catch (_: Exception) {
            false
        }
    }

    fun createShareIntent(item: ExportedMediaItem): Intent {
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = item.mimeType
            putExtra(Intent.EXTRA_STREAM, item.shareUri)
            putExtra(Intent.EXTRA_SUBJECT, item.displayName)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(sendIntent, "Share cleaned media")
    }
}
