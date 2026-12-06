package com.example.viewmodel

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.media.AudioExportFormat
import com.example.media.ClaimRange
import com.example.media.DetectedAudioPattern
import com.example.media.ExportedMediaItem
import com.example.media.MediaAuditReport
import com.example.media.MediaExportRepository
import com.example.media.MediaInfo
import com.example.media.MediaInspector
import com.example.media.MediaType
import com.example.media.ProcessRequest
import com.example.media.ProcessingProgress
import com.example.media.RealAudioAuditScanner
import com.example.media.RealMediaProcessor
import com.example.media.RealWaveformExtractor
import com.example.media.RemovalMode
import com.example.media.TimecodeUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class ExportFilter(val label: String) {
    ALL("All"),
    VIDEO("Videos"),
    AUDIO("Audio")
}

data class StudioUiState(
    val selectedMedia: MediaInfo? = null,
    val isInspecting: Boolean = false,
    val waveform: List<Float> = emptyList(),
    val isExtractingWaveform: Boolean = false,
    val waveformProgress: Float = 0f,
    val auditReport: MediaAuditReport? = null,
    val isAuditing: Boolean = false,
    val auditProgress: Float = 0f,
    val selectedMode: RemovalMode = RemovalMode.MUTE_CLAIMED,
    val audioExportFormat: AudioExportFormat = AudioExportFormat.M4A_AAC,
    val claimRanges: List<ClaimRange> = emptyList(),
    val pendingMarkStartMs: Long? = null,
    val vocalStrength: Float = 0.80f,
    val vocalOnlyInRanges: Boolean = false,
    val replacementAudio: MediaInfo? = null,
    val processingProgress: ProcessingProgress? = null,
    val lastExportedItem: ExportedMediaItem? = null,
    val previewAfterExport: Boolean = false,
    val exports: List<ExportedMediaItem> = emptyList(),
    val exportFilter: ExportFilter = ExportFilter.ALL,
    val activeExportPlaybackItem: ExportedMediaItem? = null,
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

class StudioViewModel(application: Application) : AndroidViewModel(application) {

    private val inspector = MediaInspector(application)
    private val waveformExtractor = RealWaveformExtractor(application)
    private val auditScanner = RealAudioAuditScanner(application)
    private val mediaProcessor = RealMediaProcessor(application)
    val exportRepository = MediaExportRepository(application)

    private val _uiState = MutableStateFlow(StudioUiState())
    val uiState: StateFlow<StudioUiState> = _uiState.asStateFlow()

    private var waveformJob: Job? = null
    private var auditJob: Job? = null
    private var processingJob: Job? = null

    init {
        refreshExports()
    }

    fun refreshExports() {
        viewModelScope.launch {
            val items = exportRepository.listExports()
            _uiState.update { it.copy(exports = items) }
        }
    }

    fun setExportFilter(filter: ExportFilter) {
        _uiState.update { it.copy(exportFilter = filter) }
    }

    fun loadMedia(uri: Uri) {
        waveformJob?.cancel()
        auditJob?.cancel()
        processingJob?.cancel()
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isInspecting = true,
                    errorMessage = null,
                    statusMessage = null,
                    lastExportedItem = null,
                    previewAfterExport = false,
                    claimRanges = emptyList(),
                    pendingMarkStartMs = null,
                    replacementAudio = null,
                    waveform = emptyList(),
                    auditReport = null,
                    isAuditing = false,
                    auditProgress = 0f
                )
            }
            try {
                val info = inspector.inspect(uri)
                val defaultMode = if (info.mediaType == MediaType.VIDEO && !info.hasAudioTrack) {
                    RemovalMode.REPLACE_AUDIO
                } else {
                    RemovalMode.MUTE_CLAIMED
                }
                _uiState.update {
                    it.copy(
                        selectedMedia = info,
                        isInspecting = false,
                        selectedMode = defaultMode,
                        isExtractingWaveform = info.hasAudioTrack,
                        waveformProgress = 0f
                    )
                }
                if (info.hasAudioTrack) {
                    extractWaveformAsync(uri)
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isInspecting = false,
                        errorMessage = "Could not inspect file: ${e.localizedMessage ?: "Unsupported format"}"
                    )
                }
            }
        }
    }

    fun runAudioAudit() {
        val media = _uiState.value.selectedMedia ?: return
        auditJob?.cancel()
        auditJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isAuditing = true,
                    auditProgress = 0f,
                    errorMessage = null
                )
            }
            try {
                val report = auditScanner.auditMedia(media.uri) { p ->
                    _uiState.update { it.copy(auditProgress = p) }
                }
                _uiState.update {
                    it.copy(
                        auditReport = report,
                        isAuditing = false,
                        auditProgress = 1f,
                        statusMessage = "Audit complete: ${report.tags.size} tags · ${report.detectedPatterns.size} music-energy intervals"
                    )
                }
            } catch (_: CancellationException) {
                _uiState.update { it.copy(isAuditing = false) }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isAuditing = false,
                        errorMessage = "Audio audit failed: ${e.localizedMessage ?: "Unsupported track"}"
                    )
                }
            }
        }
    }

    fun applyDetectedPattern(pattern: DetectedAudioPattern) {
        addClaimRange(pattern.startMs, pattern.endMs, label = pattern.patternLabel)
    }

    fun applyAllDetectedPatterns() {
        val report = _uiState.value.auditReport ?: return
        if (report.detectedPatterns.isEmpty()) return
        val newRanges = report.detectedPatterns.map {
            ClaimRange(startMs = it.startMs, endMs = it.endMs, label = it.patternLabel)
        }
        _uiState.update { current ->
            val merged = TimecodeUtils.mergeOverlappingRanges(current.claimRanges + newRanges)
            current.copy(
                claimRanges = merged,
                statusMessage = "Added ${newRanges.size} detected intervals to claim ranges"
            )
        }
    }

    private fun extractWaveformAsync(uri: Uri) {
        waveformJob?.cancel()
        waveformJob = viewModelScope.launch {
            try {
                val peaks = waveformExtractor.extractWaveform(uri, bucketCount = 110) { progress ->
                    _uiState.update { it.copy(waveformProgress = progress) }
                }
                _uiState.update {
                    it.copy(
                        waveform = peaks,
                        isExtractingWaveform = false,
                        waveformProgress = 1f
                    )
                }
            } catch (_: CancellationException) {
                // Cancelled when user picks a different file
            } catch (_: Exception) {
                _uiState.update {
                    it.copy(
                        isExtractingWaveform = false,
                        waveform = emptyList()
                    )
                }
            }
        }
    }

    fun loadReplacementAudio(uri: Uri) {
        viewModelScope.launch {
            try {
                val info = inspector.inspect(uri)
                if (!info.hasAudioTrack) {
                    _uiState.update { it.copy(errorMessage = "Selected replacement file has no audio stream.") }
                    return@launch
                }
                _uiState.update {
                    it.copy(
                        replacementAudio = info,
                        errorMessage = null,
                        statusMessage = "Replacement track loaded: ${info.displayName}"
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(errorMessage = "Failed to load replacement audio: ${e.localizedMessage}")
                }
            }
        }
    }

    fun clearSelectedMedia() {
        waveformJob?.cancel()
        auditJob?.cancel()
        processingJob?.cancel()
        _uiState.update {
            it.copy(
                selectedMedia = null,
                waveform = emptyList(),
                isExtractingWaveform = false,
                auditReport = null,
                isAuditing = false,
                auditProgress = 0f,
                claimRanges = emptyList(),
                pendingMarkStartMs = null,
                replacementAudio = null,
                processingProgress = null,
                lastExportedItem = null,
                previewAfterExport = false,
                errorMessage = null,
                statusMessage = null
            )
        }
    }

    fun selectMode(mode: RemovalMode) {
        _uiState.update { it.copy(selectedMode = mode, errorMessage = null) }
    }

    fun selectAudioExportFormat(format: AudioExportFormat) {
        _uiState.update { it.copy(audioExportFormat = format) }
    }

    fun updateVocalStrength(strength: Float) {
        _uiState.update { it.copy(vocalStrength = strength.coerceIn(0.25f, 1.0f)) }
    }

    fun toggleVocalOnlyInRanges(onlyInRanges: Boolean) {
        _uiState.update { it.copy(vocalOnlyInRanges = onlyInRanges) }
    }

    fun markStartAt(positionMs: Long) {
        val duration = _uiState.value.selectedMedia?.durationMs ?: return
        val clamped = positionMs.coerceIn(0L, duration)
        _uiState.update {
            it.copy(
                pendingMarkStartMs = clamped,
                statusMessage = "Claim start marked at ${TimecodeUtils.formatTimecode(clamped, true)} — seek to end and tap Mark End"
            )
        }
    }

    fun markEndAt(positionMs: Long) {
        val state = _uiState.value
        val duration = state.selectedMedia?.durationMs ?: return
        val start = state.pendingMarkStartMs
        if (start == null) {
            _uiState.update { it.copy(errorMessage = "Tap Mark Start first at the beginning of the claimed segment.") }
            return
        }
        val end = positionMs.coerceIn(0L, duration)
        val finalStart = minOf(start, end)
        val finalEnd = maxOf(start, end)
        if (finalEnd - finalStart < 250L) {
            _uiState.update { it.copy(errorMessage = "Claimed range must be at least 0.25 seconds long.") }
            return
        }
        addClaimRange(finalStart, finalEnd)
        _uiState.update { it.copy(pendingMarkStartMs = null) }
    }

    fun addClaimRange(startMs: Long, endMs: Long, label: String = "") {
        val duration = _uiState.value.selectedMedia?.durationMs ?: return
        val s = startMs.coerceIn(0L, (duration - 250L).coerceAtLeast(0L))
        val e = endMs.coerceIn((s + 250L).coerceAtMost(duration), duration)
        if (e <= s) return
        val newRange = ClaimRange(startMs = s, endMs = e, label = label)
        _uiState.update { current ->
            val updated = (current.claimRanges + newRange).sortedBy { it.startMs }
            current.copy(
                claimRanges = updated,
                errorMessage = null,
                statusMessage = "Added claim range ${TimecodeUtils.formatTimecode(s)} – ${TimecodeUtils.formatTimecode(e)}"
            )
        }
    }

    fun addParsedTimestampRange(rawInput: String): Boolean {
        val duration = _uiState.value.selectedMedia?.durationMs ?: return false
        val parsed = TimecodeUtils.parseTimestampRange(rawInput, duration)
        if (parsed == null) {
            _uiState.update {
                it.copy(errorMessage = "Use format like 0:14 - 0:42 or 01:05 - 01:38 within track duration.")
            }
            return false
        }
        addClaimRange(parsed.first, parsed.second, label = "YouTube Claim")
        return true
    }

    fun removeClaimRange(id: String) {
        _uiState.update { current ->
            current.copy(claimRanges = current.claimRanges.filterNot { it.id == id })
        }
    }

    fun clearAllRanges() {
        _uiState.update { it.copy(claimRanges = emptyList(), pendingMarkStartMs = null) }
    }

    fun setPreviewAfterExport(after: Boolean) {
        if (after && _uiState.value.lastExportedItem == null) return
        _uiState.update { it.copy(previewAfterExport = after) }
    }

    fun startProcessing() {
        val state = _uiState.value
        val source = state.selectedMedia ?: return

        if (state.selectedMode.requiresRanges && state.claimRanges.isEmpty()) {
            _uiState.update {
                it.copy(errorMessage = "Add at least one copyright timestamp range before cleaning.")
            }
            return
        }
        if (state.selectedMode == RemovalMode.REPLACE_AUDIO && state.replacementAudio == null) {
            _uiState.update {
                it.copy(errorMessage = "Select a clean replacement audio file first.")
            }
            return
        }

        processingJob?.cancel()
        processingJob = viewModelScope.launch {
            val outFile = exportRepository.createOutputFile(
                sourceName = source.displayName,
                mediaType = source.mediaType,
                mode = state.selectedMode,
                audioFormat = state.audioExportFormat
            )
            _uiState.update {
                it.copy(
                    processingProgress = ProcessingProgress(
                        fraction = 0.02f,
                        stage = "Initializing media pipeline...",
                        currentStageIndex = 0,
                        totalTimeMs = source.durationMs
                    ),
                    errorMessage = null,
                    statusMessage = null
                )
            }
            try {
                val request = ProcessRequest(
                    source = source,
                    mode = state.selectedMode,
                    claimRanges = state.claimRanges,
                    audioExportFormat = state.audioExportFormat,
                    vocalStrength = state.vocalStrength,
                    vocalOnlyInRanges = state.vocalOnlyInRanges,
                    replacementAudioUri = state.replacementAudio?.uri
                )
                mediaProcessor.process(request, outFile) { progress ->
                    _uiState.update { it.copy(processingProgress = progress) }
                }

                val outMime = if (source.mediaType == MediaType.VIDEO) {
                    "video/mp4"
                } else {
                    state.audioExportFormat.mimeType
                }
                _uiState.update { current ->
                    current.copy(
                        processingProgress = current.processingProgress?.copy(
                            fraction = 0.98f,
                            stage = "Publishing to device gallery & library...",
                            currentStageIndex = 3,
                            etaMs = 0L,
                            outputBytesWritten = outFile.length()
                        )
                    )
                }
                val savedPublic = exportRepository.publishToPublicMediaStore(
                    file = outFile,
                    mediaType = source.mediaType,
                    mimeType = outMime
                )
                val exportedItem = exportRepository.buildExportItem(outFile, savedPublic)
                val allExports = exportRepository.listExports()

                _uiState.update {
                    it.copy(
                        processingProgress = null,
                        lastExportedItem = exportedItem,
                        previewAfterExport = true,
                        exports = allExports,
                        statusMessage = if (savedPublic) {
                            "Cleaned & saved to device library (${exportedItem.displayName})"
                        } else {
                            "Cleaned & saved to ClearCut Library (${exportedItem.displayName})"
                        }
                    )
                }
            } catch (_: CancellationException) {
                if (outFile.exists()) outFile.delete()
                _uiState.update {
                    it.copy(
                        processingProgress = null,
                        statusMessage = "Processing cancelled"
                    )
                }
            } catch (e: Exception) {
                if (outFile.exists()) outFile.delete()
                _uiState.update {
                    it.copy(
                        processingProgress = null,
                        errorMessage = "Processing failed: ${e.localizedMessage ?: "Unknown codec error"}"
                    )
                }
            }
        }
    }

    fun cancelProcessing() {
        processingJob?.cancel()
    }

    fun saveExportCopyToUri(item: ExportedMediaItem, destinationUri: Uri) {
        viewModelScope.launch {
            val ok = exportRepository.copyExportToUri(item.file, destinationUri)
            _uiState.update {
                if (ok) {
                    it.copy(statusMessage = "Saved copy of ${item.displayName}")
                } else {
                    it.copy(errorMessage = "Could not write copy to selected location.")
                }
            }
        }
    }

    fun deleteExport(item: ExportedMediaItem) {
        viewModelScope.launch {
            exportRepository.deleteExport(item.file)
            val updated = exportRepository.listExports()
            _uiState.update { state ->
                val clearLast = state.lastExportedItem?.file?.absolutePath == item.file.absolutePath
                val clearActive = state.activeExportPlaybackItem?.file?.absolutePath == item.file.absolutePath
                state.copy(
                    exports = updated,
                    lastExportedItem = if (clearLast) null else state.lastExportedItem,
                    previewAfterExport = if (clearLast) false else state.previewAfterExport,
                    activeExportPlaybackItem = if (clearActive) null else state.activeExportPlaybackItem,
                    statusMessage = "Deleted ${item.displayName}"
                )
            }
        }
    }

    fun setActiveExportPlayback(item: ExportedMediaItem?) {
        _uiState.update { it.copy(activeExportPlaybackItem = item) }
    }

    fun createShareIntent(item: ExportedMediaItem): Intent = exportRepository.createShareIntent(item)

    fun dismissMessages() {
        _uiState.update { it.copy(errorMessage = null, statusMessage = null) }
    }
}
