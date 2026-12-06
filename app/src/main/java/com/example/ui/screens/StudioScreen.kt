package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.media.AudioExportFormat
import com.example.media.ExportedMediaItem
import com.example.media.MediaInfo
import com.example.media.MediaType
import com.example.media.RemovalMode
import com.example.media.TimecodeUtils
import com.example.ui.components.AudioFormatSelectorCard
import com.example.ui.components.ClaimRangesCard
import com.example.ui.components.PasteTimestampDialog
import com.example.ui.components.RemovalModeSelector
import com.example.ui.components.ReplacementAudioCard
import com.example.ui.components.VideoSurfacePreview
import com.example.ui.components.VocalIsolationControlsCard
import com.example.ui.components.WaveformTimelineCard
import com.example.ui.components.rememberMediaPlayerController
import com.example.ui.theme.CleanEmerald
import com.example.ui.theme.CleanEmeraldDark
import com.example.ui.theme.SaasIndigo
import com.example.ui.theme.SaasIndigoBright
import com.example.ui.theme.SaasIndigoDark
import com.example.ui.theme.SignalCrimson
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurfaceHigh
import com.example.viewmodel.StudioUiState

@Composable
fun StudioScreen(
    state: StudioUiState,
    onPickVideo: () -> Unit,
    onPickAudio: () -> Unit,
    onBrowseAllFiles: () -> Unit,
    onOpenYouTubeStudio: () -> Unit,
    onOpenAudit: () -> Unit,
    onOpenLibrary: () -> Unit,
    onClearMedia: () -> Unit,
    onSelectMode: (RemovalMode) -> Unit,
    onSelectAudioFormat: (AudioExportFormat) -> Unit,
    onUpdateVocalStrength: (Float) -> Unit,
    onToggleVocalOnlyInRanges: (Boolean) -> Unit,
    onMarkStart: (Long) -> Unit,
    onMarkEnd: (Long) -> Unit,
    onAddParsedRange: (String) -> Boolean,
    onRemoveRange: (String) -> Unit,
    onClearRanges: () -> Unit,
    onPickReplacementAudio: () -> Unit,
    onStartProcessing: () -> Unit,
    onCancelProcessing: () -> Unit,
    onSetPreviewAfter: (Boolean) -> Unit,
    onShareExport: (ExportedMediaItem) -> Unit,
    onSaveCopyExport: (ExportedMediaItem) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        when {
            state.isInspecting -> {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    CircularProgressIndicator(color = CleanEmerald)
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "Inspecting media tracks & streams...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            state.selectedMedia == null -> {
                SaasWorkspaceDashboard(
                    exports = state.exports,
                    onPickVideo = onPickVideo,
                    onPickAudio = onPickAudio,
                    onBrowseAllFiles = onBrowseAllFiles,
                    onOpenYouTubeStudio = onOpenYouTubeStudio,
                    onOpenLibrary = onOpenLibrary
                )
            }

            else -> {
                StudioEditorView(
                    state = state,
                    media = state.selectedMedia,
                    onClearMedia = onClearMedia,
                    onOpenAudit = onOpenAudit,
                    onSelectMode = onSelectMode,
                    onSelectAudioFormat = onSelectAudioFormat,
                    onUpdateVocalStrength = onUpdateVocalStrength,
                    onToggleVocalOnlyInRanges = onToggleVocalOnlyInRanges,
                    onMarkStart = onMarkStart,
                    onMarkEnd = onMarkEnd,
                    onAddParsedRange = onAddParsedRange,
                    onRemoveRange = onRemoveRange,
                    onClearRanges = onClearRanges,
                    onPickReplacementAudio = onPickReplacementAudio,
                    onStartProcessing = onStartProcessing,
                    onCancelProcessing = onCancelProcessing,
                    onSetPreviewAfter = onSetPreviewAfter,
                    onShareExport = onShareExport,
                    onSaveCopyExport = onSaveCopyExport
                )
            }
        }
    }
}

@Composable
private fun SaasWorkspaceDashboard(
    exports: List<ExportedMediaItem>,
    onPickVideo: () -> Unit,
    onPickAudio: () -> Unit,
    onBrowseAllFiles: () -> Unit,
    onOpenYouTubeStudio: () -> Unit,
    onOpenLibrary: () -> Unit
) {
    val totalBytes = remember(exports) { exports.sumOf { it.sizeBytes } }
    val totalDurationMs = remember(exports) { exports.sumOf { it.durationMs } }

    Column(
        modifier = Modifier
            .widthIn(max = 760.dp)
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // SaaS KPI Telemetry Strip (100% real data from device exports)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SaasKpiCard(
                label = "CLEANED FILES",
                value = exports.size.toString(),
                accent = CleanEmerald,
                modifier = Modifier.weight(1f)
            )
            SaasKpiCard(
                label = "LIBRARY SIZE",
                value = TimecodeUtils.formatFileSize(totalBytes),
                accent = SaasIndigoBright,
                modifier = Modifier.weight(1f)
            )
            SaasKpiCard(
                label = "CLEAN RUNTIME",
                value = TimecodeUtils.formatTimecode(totalDurationMs),
                accent = Color.White,
                modifier = Modifier.weight(1f)
            )
        }

        // SaaS Hero Upload / Dropzone Panel
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surfaceContainer
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, StudioOutline, RoundedCornerShape(22.dp))
            ) {
                // Visual Banner Header
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(148.dp)
                        .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_studio_hero_1796521939201),
                        contentDescription = "ClearCut Mastering Console",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        Color(0x44080A0F),
                                        Color(0xCC080A0F),
                                        Color(0xFF10141D)
                                    )
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(horizontal = 18.dp, vertical = 14.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(SaasIndigoDark.copy(alpha = 0.85f))
                                .border(1.dp, SaasIndigo.copy(alpha = 0.6f), RoundedCornerShape(999.dp))
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(CleanEmerald)
                            )
                            Text(
                                text = stringResource(R.string.hero_badge),
                                style = MaterialTheme.typography.labelSmall,
                                color = SaasIndigoBright
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = stringResource(R.string.hero_title),
                            style = MaterialTheme.typography.headlineSmall,
                            color = Color.White
                        )
                    }
                }

                // Interactive Dashed SaaS Dropzone
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                ) {
                    Canvas(modifier = Modifier.matchParentSize()) {
                        drawRoundRect(
                            color = SaasIndigo.copy(alpha = 0.55f),
                            cornerRadius = CornerRadius(16.dp.toPx(), 16.dp.toPx()),
                            style = Stroke(
                                width = 1.5.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(16f, 12f), 0f)
                            )
                        )
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(StudioObsidian.copy(alpha = 0.65f))
                            .padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(SaasIndigoDark)
                                .border(1.dp, SaasIndigo.copy(alpha = 0.5f), RoundedCornerShape(14.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CloudUpload,
                                contentDescription = null,
                                tint = SaasIndigoBright,
                                modifier = Modifier.size(24.dp)
                            )
                        }

                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "Start a New Cleaning Job",
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "100% local MediaCodec & PCM DSP. Zero uploads, zero quality loss on video.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = onPickVideo,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("pick_video_button"),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = CleanEmerald,
                                    contentColor = StudioObsidian
                                ),
                                contentPadding = PaddingValues(horizontal = 10.dp)
                            ) {
                                Icon(Icons.Filled.VideoFile, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Import Video", maxLines = 1)
                            }
                            Button(
                                onClick = onPickAudio,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("pick_audio_button"),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = SaasIndigo,
                                    contentColor = Color.White
                                ),
                                contentPadding = PaddingValues(horizontal = 10.dp)
                            ) {
                                Icon(Icons.Filled.AudioFile, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Import MP3", maxLines = 1)
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = onBrowseAllFiles,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("browse_files_button"),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp)
                            ) {
                                Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Browse Files", maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = onOpenYouTubeStudio,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("open_youtube_studio_button"),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("YT Studio", maxLines = 1)
                            }
                        }
                    }
                }
            }
        }

        // 3-Step SaaS Pipeline Overview
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceContainer
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, StudioOutline, RoundedCornerShape(18.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "PRODUCTION WORKFLOW",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PipelineStepPill(
                        step = "01",
                        title = "Import",
                        subtitle = "MP4 or MP3",
                        accent = SaasIndigoBright,
                        modifier = Modifier.weight(1f)
                    )
                    PipelineStepPill(
                        step = "02",
                        title = "Audit & Mark",
                        subtitle = "Timestamps / DSP",
                        accent = SignalCrimson,
                        modifier = Modifier.weight(1f)
                    )
                    PipelineStepPill(
                        step = "03",
                        title = "Export",
                        subtitle = "Clean Media",
                        accent = CleanEmerald,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Recent Real Exports Quick Access (only rendered if real files exist)
        if (exports.isNotEmpty()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainer
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, StudioOutline, RoundedCornerShape(18.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "RECENT CLEANED EXPORTS",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        TextButton(onClick = onOpenLibrary) {
                            Text("View All", color = CleanEmerald)
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = null,
                                tint = CleanEmerald,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    exports.take(3).forEach { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(StudioObsidian)
                                .clickable(onClick = onOpenLibrary)
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (item.mediaType == MediaType.VIDEO) Icons.Filled.VideoFile else Icons.Filled.AudioFile,
                                contentDescription = null,
                                tint = if (item.mediaType == MediaType.VIDEO) CleanEmerald else SaasIndigoBright,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.displayName,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${TimecodeUtils.formatTimecode(item.durationMs)} · ${TimecodeUtils.formatFileSize(item.sizeBytes)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))
    }
}

@Composable
private fun SaasKpiCard(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, StudioOutline, RoundedCornerShape(16.dp))
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun PipelineStepPill(
    step: String,
    title: String,
    subtitle: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(StudioObsidian)
            .border(1.dp, StudioOutline, RoundedCornerShape(12.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Text(
            text = step,
            style = MaterialTheme.typography.labelSmall,
            color = accent
        )
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = Color.White,
            maxLines = 1
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun JobStepperBar(
    isConfigured: Boolean,
    isExported: Boolean
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .border(1.dp, StudioOutline, RoundedCornerShape(14.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        StepperNode("1", "Source", completed = true, active = false)
        StepperNode("2", "Configure", completed = isExported, active = !isExported && isConfigured)
        StepperNode("3", "Exported", completed = isExported, active = isExported)
    }
}

@Composable
private fun StepperNode(
    number: String,
    label: String,
    completed: Boolean,
    active: Boolean
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(22.dp)
                .clip(CircleShape)
                .background(
                    when {
                        completed -> CleanEmerald
                        active -> SaasIndigo
                        else -> StudioSurfaceHigh
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            if (completed) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    tint = StudioObsidian,
                    modifier = Modifier.size(14.dp)
                )
            } else {
                Text(
                    text = number,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White
                )
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = when {
                completed -> CleanEmerald
                active -> Color.White
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            }
        )
    }
}

@Composable
private fun StudioEditorView(
    state: StudioUiState,
    media: MediaInfo,
    onClearMedia: () -> Unit,
    onOpenAudit: () -> Unit,
    onSelectMode: (RemovalMode) -> Unit,
    onSelectAudioFormat: (AudioExportFormat) -> Unit,
    onUpdateVocalStrength: (Float) -> Unit,
    onToggleVocalOnlyInRanges: (Boolean) -> Unit,
    onMarkStart: (Long) -> Unit,
    onMarkEnd: (Long) -> Unit,
    onAddParsedRange: (String) -> Boolean,
    onRemoveRange: (String) -> Unit,
    onClearRanges: () -> Unit,
    onPickReplacementAudio: () -> Unit,
    onStartProcessing: () -> Unit,
    onCancelProcessing: () -> Unit,
    onSetPreviewAfter: (Boolean) -> Unit,
    onShareExport: (ExportedMediaItem) -> Unit,
    onSaveCopyExport: (ExportedMediaItem) -> Unit
) {
    var showPasteDialog by remember { mutableStateOf(false) }

    val activePlaybackUri = if (state.previewAfterExport && state.lastExportedItem != null) {
        state.lastExportedItem.shareUri
    } else {
        media.uri
    }
    val playerController = rememberMediaPlayerController(activePlaybackUri)
    val effectiveDurationMs = if (state.previewAfterExport && state.lastExportedItem != null) {
        playerController.durationMs.takeIf { it > 0L } ?: state.lastExportedItem.durationMs.coerceAtLeast(1000L)
    } else {
        media.durationMs
    }

    val isConfigured = when (state.selectedMode) {
        RemovalMode.MUTE_CLAIMED, RemovalMode.TRIM_CLAIMED -> state.claimRanges.isNotEmpty()
        RemovalMode.REPLACE_AUDIO -> state.replacementAudio != null
        RemovalMode.VOCAL_ISOLATE, RemovalMode.STRIP_ALL_AUDIO -> true
    }

    Column(
        modifier = Modifier
            .widthIn(max = 760.dp)
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // SaaS 3-Step Job Progress Bar
        JobStepperBar(
            isConfigured = isConfigured,
            isExported = state.lastExportedItem != null
        )

        // Inspected File Header with Audit Quick-Action
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainer
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, StudioOutline, RoundedCornerShape(16.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .background(
                                if (media.mediaType == MediaType.VIDEO) CleanEmerald.copy(alpha = 0.14f)
                                else SaasIndigo.copy(alpha = 0.18f)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (media.mediaType == MediaType.VIDEO) Icons.Filled.VideoFile else Icons.Filled.AudioFile,
                            contentDescription = null,
                            tint = if (media.mediaType == MediaType.VIDEO) CleanEmerald else SaasIndigoBright
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = media.displayName,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val specText = buildString {
                            append(TimecodeUtils.formatTimecode(media.durationMs))
                            if (media.fileSizeBytes > 0L) {
                                append(" · ${TimecodeUtils.formatFileSize(media.fileSizeBytes)}")
                            }
                            if (media.mediaType == MediaType.VIDEO && media.videoWidth > 0) {
                                append(" · ${media.videoWidth}×${media.videoHeight}")
                            } else if (media.hasAudioTrack) {
                                val ch = if (media.audioChannelCount == 1) "Mono" else "Stereo"
                                append(" · ${media.audioSampleRate / 1000}kHz $ch")
                            }
                        }
                        Text(
                            text = specText,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(
                        onClick = onOpenAudit,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("editor_open_audit_button"),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = SaasIndigoDark,
                            contentColor = SaasIndigoBright
                        ),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Icon(Icons.Filled.Radar, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Audit & Scan Audio", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = {
                            playerController.pause()
                            onClearMedia()
                        },
                        modifier = Modifier.testTag("change_file_button"),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Text("New File")
                    }
                }
            }
        }

        // Before / After Comparison & Quick Share Banner once cleaned
        state.lastExportedItem?.let { exported ->
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = CleanEmeraldDark.copy(alpha = 0.45f)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, CleanEmerald.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = null,
                            tint = CleanEmerald,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "Cleaned & ready (${TimecodeUtils.formatFileSize(exported.sizeBytes)})",
                            style = MaterialTheme.typography.titleSmall,
                            color = CleanEmerald
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(StudioObsidian)
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (!state.previewAfterExport) StudioSurfaceHigh else Color.Transparent)
                                .clickable { onSetPreviewAfter(false) }
                                .padding(vertical = 8.dp)
                                .testTag("preview_before_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Before (Original)",
                                style = MaterialTheme.typography.labelLarge,
                                color = if (!state.previewAfterExport) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (state.previewAfterExport) CleanEmerald else Color.Transparent)
                                .clickable { onSetPreviewAfter(true) }
                                .padding(vertical = 8.dp)
                                .testTag("preview_after_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "After (Cleaned)",
                                style = MaterialTheme.typography.labelLarge,
                                color = if (state.previewAfterExport) StudioObsidian else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            onClick = { onShareExport(exported) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("share_cleaned_button")
                        ) {
                            Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Share")
                        }
                        OutlinedButton(
                            onClick = { onSaveCopyExport(exported) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("save_copy_cleaned_button")
                        ) {
                            Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Save Copy")
                        }
                    }
                }
            }
        }

        // Real Video Preview Surface when editing Video
        if (media.mediaType == MediaType.VIDEO) {
            val rotated = media.rotationDegrees == 90 || media.rotationDegrees == 270
            val w = if (rotated) media.videoHeight else media.videoWidth
            val h = if (rotated) media.videoWidth else media.videoHeight
            val aspect = if (w > 0 && h > 0) w.toFloat() / h.toFloat() else 16f / 9f
            VideoSurfacePreview(
                controller = playerController,
                aspectRatioHint = aspect
            )
        }

        // Real Interactive Waveform + Transport Controls
        WaveformTimelineCard(
            waveform = state.waveform,
            isExtracting = state.isExtractingWaveform,
            extractionProgress = state.waveformProgress,
            durationMs = effectiveDurationMs,
            currentPositionMs = playerController.currentPositionMs,
            claimRanges = state.claimRanges,
            pendingMarkStartMs = state.pendingMarkStartMs,
            isPlaying = playerController.isPlaying,
            isAfterPreview = state.previewAfterExport && state.lastExportedItem != null,
            onSeek = { ms -> playerController.seekTo(ms) },
            onTogglePlay = { playerController.togglePlayPause() },
            onNudge = { delta -> playerController.seekBy(delta) }
        )

        // Removal Mode Engine Selector
        RemovalModeSelector(
            mediaType = media.mediaType,
            selectedMode = state.selectedMode,
            onSelectMode = onSelectMode
        )

        // Mode-Specific Controls
        if (state.selectedMode == RemovalMode.MUTE_CLAIMED ||
            state.selectedMode == RemovalMode.TRIM_CLAIMED ||
            state.selectedMode == RemovalMode.VOCAL_ISOLATE
        ) {
            ClaimRangesCard(
                ranges = state.claimRanges,
                pendingStartMs = state.pendingMarkStartMs,
                currentPositionMs = playerController.currentPositionMs,
                durationMs = media.durationMs,
                isRequired = state.selectedMode.requiresRanges,
                onMarkStart = { onMarkStart(playerController.currentPositionMs) },
                onMarkEnd = { onMarkEnd(playerController.currentPositionMs) },
                onOpenPasteDialog = { showPasteDialog = true },
                onSeekTo = { ms ->
                    onSetPreviewAfter(false)
                    playerController.seekTo(ms)
                },
                onRemoveRange = onRemoveRange,
                onClearAll = onClearRanges
            )
        }

        if (state.selectedMode == RemovalMode.VOCAL_ISOLATE) {
            VocalIsolationControlsCard(
                strength = state.vocalStrength,
                onlyInClaimRanges = state.vocalOnlyInRanges,
                hasRanges = state.claimRanges.isNotEmpty(),
                onStrengthChange = onUpdateVocalStrength,
                onToggleOnlyInRanges = onToggleVocalOnlyInRanges
            )
        }

        if (state.selectedMode == RemovalMode.REPLACE_AUDIO) {
            ReplacementAudioCard(
                replacementAudio = state.replacementAudio,
                onPickReplacement = onPickReplacementAudio
            )
        }

        if (media.mediaType == MediaType.AUDIO) {
            AudioFormatSelectorCard(
                selectedFormat = state.audioExportFormat,
                onSelectFormat = onSelectAudioFormat
            )
        }

        // Live Processing Progress OR Primary Clean & Export Button
        val progress = state.processingProgress
        if (progress != null) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainer
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, CleanEmerald, RoundedCornerShape(18.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = progress.stage,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "${(progress.fraction * 100).toInt()}%",
                            style = MaterialTheme.typography.labelMedium,
                            color = CleanEmerald
                        )
                    }
                    LinearProgressIndicator(
                        progress = { progress.fraction.coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = CleanEmerald,
                        trackColor = StudioSurfaceHigh
                    )
                    OutlinedButton(
                        onClick = onCancelProcessing,
                        modifier = Modifier
                            .align(Alignment.End)
                            .testTag("cancel_processing_button")
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Cancel")
                    }
                }
            }
        } else {
            Button(
                onClick = {
                    playerController.pause()
                    onStartProcessing()
                },
                enabled = isConfigured,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .testTag("clean_export_button"),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = CleanEmerald,
                    contentColor = StudioObsidian,
                    disabledContainerColor = StudioSurfaceHigh,
                    disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
            ) {
                Icon(
                    imageVector = Icons.Filled.AutoFixHigh,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (media.mediaType == MediaType.VIDEO) {
                        "Clean & Export MP4 Video"
                    } else {
                        "Clean & Export ${state.audioExportFormat.extension.uppercase()}"
                    },
                    style = MaterialTheme.typography.titleMedium
                )
            }
        }

        Spacer(modifier = Modifier.height(20.dp))
    }

    if (showPasteDialog) {
        PasteTimestampDialog(
            durationMs = media.durationMs,
            onDismiss = { showPasteDialog = false },
            onConfirm = onAddParsedRange
        )
    }
}
