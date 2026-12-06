package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Forward5
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay5
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.media.ClaimRange
import com.example.media.MediaInfo
import com.example.media.MediaType
import com.example.media.RemovalMode
import com.example.media.TimecodeUtils
import com.example.ui.theme.CleanEmerald
import com.example.ui.theme.CleanEmeraldDark
import com.example.ui.theme.SaasIndigo
import com.example.ui.theme.SaasIndigoBright
import com.example.ui.theme.SaasIndigoDark
import com.example.ui.theme.SignalCrimson
import com.example.ui.theme.SignalCrimsonDark
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioAmberDark
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurfaceHigh

enum class PreviewModeOption {
    ORIGINAL,
    LIVE_EDITS,
    CLEANED_EXPORT
}

/**
 * Unified in-app video & audio edit-preview player that renders:
 * - Real TextureView video surface with live copyright/edit HUD badges
 * - Real-time pre-export edit simulation (live muting, auto-skipping cut segments, audio strip, replacement audio)
 * - Dual-layer visual timeline (real PCM waveform + dedicated copyright segment lane + timecode ruler)
 * - Interactive drag scrubbing with live tooltip + Prev/Next Claim audition jumps
 */
@Composable
fun EditPreviewVideoPlayer(
    media: MediaInfo,
    controller: MediaPlayerController,
    waveform: List<Float>,
    isExtractingWaveform: Boolean,
    waveformProgress: Float,
    claimRanges: List<ClaimRange>,
    pendingMarkStartMs: Long?,
    removalMode: RemovalMode,
    vocalStrength: Float,
    replacementAudio: MediaInfo?,
    hasExportedFile: Boolean,
    previewAfterExport: Boolean,
    onSetPreviewAfterExport: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    var livePreviewEnabled by remember(media.uri) { mutableStateOf(true) }
    var isScrubbing by remember { mutableStateOf(false) }

    val activePreviewMode = when {
        previewAfterExport && hasExportedFile -> PreviewModeOption.CLEANED_EXPORT
        livePreviewEnabled -> PreviewModeOption.LIVE_EDITS
        else -> PreviewModeOption.ORIGINAL
    }

    // Load secondary replacement audio track when in REPLACE_AUDIO + Live Edit Preview mode
    val useSecondaryAudio = activePreviewMode == PreviewModeOption.LIVE_EDITS &&
        removalMode == RemovalMode.REPLACE_AUDIO &&
        replacementAudio != null

    LaunchedEffect(useSecondaryAudio, replacementAudio?.uri) {
        controller.loadSecondaryAudio(if (useSecondaryAudio) replacementAudio?.uri else null)
    }

    // Continuously apply real-time live edit preview rules while playhead moves or settings change
    LaunchedEffect(
        controller.currentPositionMs,
        controller.isPlaying,
        activePreviewMode,
        removalMode,
        claimRanges,
        useSecondaryAudio
    ) {
        controller.applyLiveEditPreview(
            enabled = activePreviewMode == PreviewModeOption.LIVE_EDITS,
            mode = removalMode,
            claimRanges = claimRanges,
            hasReplacementAudio = useSecondaryAudio
        )
    }

    val effectiveDurationMs = if (activePreviewMode == PreviewModeOption.CLEANED_EXPORT) {
        controller.durationMs.takeIf { it > 0L } ?: media.durationMs
    } else {
        media.durationMs
    }.coerceAtLeast(1000L)

    val mergedRanges = remember(claimRanges) { TimecodeUtils.mergeOverlappingRanges(claimRanges) }
    val activeClaimIndex = remember(controller.currentPositionMs, mergedRanges, activePreviewMode) {
        if (activePreviewMode == PreviewModeOption.CLEANED_EXPORT) -1
        else mergedRanges.indexOfFirst { controller.currentPositionMs in it.startMs..it.endMs }
    }
    val isInClaimSegment = activeClaimIndex >= 0

    // Determine live HUD badge copy and color
    val hudBadge = remember(activePreviewMode, removalMode, isInClaimSegment, activeClaimIndex, vocalStrength, useSecondaryAudio) {
        when (activePreviewMode) {
            PreviewModeOption.CLEANED_EXPORT -> Triple("CLEANED EXPORT", CleanEmerald, CleanEmeraldDark)
            PreviewModeOption.ORIGINAL -> Triple(
                if (isInClaimSegment) "ORIGINAL · IN CLAIM #${activeClaimIndex + 1}" else "ORIGINAL SOURCE",
                if (isInClaimSegment) SignalCrimson else Color.White,
                if (isInClaimSegment) SignalCrimsonDark else StudioSurfaceHigh
            )
            PreviewModeOption.LIVE_EDITS -> when {
                removalMode == RemovalMode.STRIP_ALL_AUDIO ->
                    Triple("LIVE PREVIEW · AUDIO STRIPPED", CleanEmerald, CleanEmeraldDark)
                removalMode == RemovalMode.REPLACE_AUDIO && useSecondaryAudio ->
                    Triple("LIVE PREVIEW · NEW AUDIO SYNCED", CleanEmerald, CleanEmeraldDark)
                removalMode == RemovalMode.MUTE_CLAIMED && isInClaimSegment ->
                    Triple("LIVE PREVIEW · MUTING CLAIM #${activeClaimIndex + 1}", SignalCrimson, SignalCrimsonDark)
                removalMode == RemovalMode.TRIM_CLAIMED && isInClaimSegment ->
                    Triple("LIVE PREVIEW · SKIPPING CUT #${activeClaimIndex + 1}", SignalCrimson, SignalCrimsonDark)
                removalMode == RemovalMode.VOCAL_ISOLATE ->
                    Triple("LIVE PREVIEW · VOICE DSP ${(vocalStrength * 100).toInt()}%", StudioAmber, StudioAmberDark)
                else ->
                    Triple("LIVE EDIT PREVIEW", SaasIndigoBright, SaasIndigoDark)
            }
        }
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("edit_preview_player_card"),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .border(
                    width = 1.dp,
                    color = when {
                        activePreviewMode == PreviewModeOption.CLEANED_EXPORT -> CleanEmerald.copy(alpha = 0.6f)
                        isInClaimSegment -> SignalCrimson.copy(alpha = 0.75f)
                        else -> StudioOutline
                    },
                    shape = RoundedCornerShape(20.dp)
                )
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Preview Mode Switcher Bar (Original | Live Edit Preview | Cleaned Export)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(StudioObsidian)
                    .border(1.dp, StudioOutline, RoundedCornerShape(12.dp))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                PreviewModePill(
                    label = "Original",
                    selected = activePreviewMode == PreviewModeOption.ORIGINAL,
                    accentColor = Color.White,
                    bgColor = StudioSurfaceHigh,
                    onClick = {
                        livePreviewEnabled = false
                        onSetPreviewAfterExport(false)
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("preview_mode_original")
                )
                PreviewModePill(
                    label = "Live Preview",
                    selected = activePreviewMode == PreviewModeOption.LIVE_EDITS,
                    accentColor = SaasIndigoBright,
                    bgColor = SaasIndigoDark,
                    onClick = {
                        livePreviewEnabled = true
                        onSetPreviewAfterExport(false)
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("preview_mode_live_edits")
                )
                if (hasExportedFile) {
                    PreviewModePill(
                        label = "Exported",
                        selected = activePreviewMode == PreviewModeOption.CLEANED_EXPORT,
                        accentColor = CleanEmerald,
                        bgColor = CleanEmeraldDark,
                        onClick = { onSetPreviewAfterExport(true) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("preview_mode_exported")
                    )
                }
            }

            // 2. Real Video Surface Viewport with Live Edit HUD Overlay (for Video files)
            if (media.mediaType == MediaType.VIDEO) {
                val rotated = media.rotationDegrees == 90 || media.rotationDegrees == 270
                val w = if (rotated) media.videoHeight else media.videoWidth
                val h = if (rotated) media.videoWidth else media.videoHeight
                val aspect = if (w > 0 && h > 0) w.toFloat() / h.toFloat() else 16f / 9f

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { controller.togglePlayPause(useSecondaryAudio) }
                ) {
                    VideoSurfacePreview(
                        controller = controller,
                        aspectRatioHint = aspect
                    )

                    // Top HUD gradient overlay
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(64.dp)
                            .align(Alignment.TopCenter)
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color(0xCC080A0F), Color.Transparent)
                                )
                            )
                    )

                    // Top-left Live Edit Status Pill
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(10.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(hudBadge.third.copy(alpha = 0.90f))
                            .border(1.dp, hudBadge.second.copy(alpha = 0.65f), RoundedCornerShape(999.dp))
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Icon(
                            imageVector = if (controller.currentVolume < 0.05f && !useSecondaryAudio) {
                                Icons.Filled.VolumeOff
                            } else {
                                Icons.Filled.Visibility
                            },
                            contentDescription = null,
                            tint = hudBadge.second,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = hudBadge.first,
                            style = MaterialTheme.typography.labelSmall,
                            color = hudBadge.second,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // Top-right Live Monospace Timecode Badge
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(10.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xCC080A0F))
                            .border(1.dp, StudioOutline, RoundedCornerShape(8.dp))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = TimecodeUtils.formatTimecode(controller.currentPositionMs, includeTenths = true),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White
                        )
                    }

                    // Center play indicator when paused
                    androidx.compose.animation.AnimatedVisibility(
                        visible = !controller.isPlaying,
                        enter = fadeIn(),
                        exit = fadeOut(),
                        modifier = Modifier.align(Alignment.Center)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(Color(0xBB080A0F))
                                .border(1.5.dp, CleanEmerald, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PlayArrow,
                                contentDescription = "Play video",
                                tint = CleanEmerald,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                    }
                }
            } else {
                // Audio-only live status strip
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(hudBadge.third.copy(alpha = 0.85f))
                            .border(1.dp, hudBadge.second.copy(alpha = 0.55f), RoundedCornerShape(999.dp))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.GraphicEq,
                            contentDescription = null,
                            tint = hudBadge.second,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = hudBadge.first,
                            style = MaterialTheme.typography.labelSmall,
                            color = hudBadge.second
                        )
                    }
                    Text(
                        text = "${TimecodeUtils.formatTimecode(controller.currentPositionMs, true)} / ${TimecodeUtils.formatTimecode(effectiveDurationMs)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White
                    )
                }
            }

            // 3. Dual-Layer Interactive Copyright Timeline (Waveform + Segment Lane + Ruler)
            if (isExtractingWaveform && waveform.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(106.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(StudioObsidian)
                        .border(1.dp, StudioOutline, RoundedCornerShape(14.dp))
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = "Decoding real audio waveform (${(waveformProgress * 100).toInt()}%)...",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { waveformProgress.coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp)),
                        color = CleanEmerald,
                        trackColor = StudioSurfaceHigh
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    // Scrubbing header / live readout
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isScrubbing) {
                                "SCRUBBING · ${TimecodeUtils.formatTimecode(controller.currentPositionMs, true)}"
                            } else if (mergedRanges.isNotEmpty() && activePreviewMode != PreviewModeOption.CLEANED_EXPORT) {
                                "${mergedRanges.size} COPYRIGHT SEGMENT${if (mergedRanges.size == 1) "" else "S"} ON TIMELINE"
                            } else {
                                "TIMELINE SCRUBBER"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = when {
                                isScrubbing -> CleanEmerald
                                mergedRanges.isNotEmpty() && activePreviewMode != PreviewModeOption.CLEANED_EXPORT -> SignalCrimson
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                        Text(
                            text = "${TimecodeUtils.formatTimecode(controller.currentPositionMs, true)} / ${TimecodeUtils.formatTimecode(effectiveDurationMs)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    SegmentedCopyrightTimelineCanvas(
                        waveform = waveform,
                        durationMs = effectiveDurationMs,
                        currentPositionMs = controller.currentPositionMs,
                        claimRanges = if (activePreviewMode == PreviewModeOption.CLEANED_EXPORT) emptyList() else mergedRanges,
                        pendingMarkStartMs = if (activePreviewMode == PreviewModeOption.CLEANED_EXPORT) null else pendingMarkStartMs,
                        removalMode = removalMode,
                        isLivePreview = activePreviewMode == PreviewModeOption.LIVE_EDITS,
                        accentColor = if (activePreviewMode == PreviewModeOption.CLEANED_EXPORT) CleanEmerald else Color(0xFF7BE8CE),
                        onScrubStart = { isScrubbing = true },
                        onScrubEnd = { isScrubbing = false },
                        onSeek = { ms -> controller.seekTo(ms) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(114.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                Brush.verticalGradient(
                                    listOf(StudioObsidian, Color(0xFF0E131E))
                                )
                            )
                            .border(1.dp, StudioOutline, RoundedCornerShape(14.dp))
                            .testTag("waveform_scrubber")
                    )

                    // Timecode Ruler labels (0%, 25%, 50%, 75%, 100%)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        for (tick in 0..4) {
                            val tickMs = (effectiveDurationMs * tick) / 4L
                            Text(
                                text = TimecodeUtils.formatTimecode(tickMs),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // 4. Transport & Claim-Jump Audition Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Jump to 1.5s before previous copyright segment to audition transition
                IconButton(
                    onClick = {
                        val prev = mergedRanges.lastOrNull { it.startMs < controller.currentPositionMs - 2000L }
                            ?: mergedRanges.lastOrNull()
                        if (prev != null) {
                            controller.seekTo((prev.startMs - 1500L).coerceAtLeast(0L))
                        }
                    },
                    enabled = mergedRanges.isNotEmpty() && activePreviewMode != PreviewModeOption.CLEANED_EXPORT,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("jump_prev_claim_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.SkipPrevious,
                        contentDescription = "Previous claim segment",
                        tint = if (mergedRanges.isNotEmpty()) SignalCrimson else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                    )
                }

                IconButton(
                    onClick = { controller.seekBy(-5000L) },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("seek_back_5s_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Replay5,
                        contentDescription = "Back 5 seconds",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }

                FilledIconButton(
                    onClick = { controller.togglePlayPause(useSecondaryAudio) },
                    modifier = Modifier
                        .size(54.dp)
                        .testTag("play_pause_button"),
                    shape = CircleShape,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = when (activePreviewMode) {
                            PreviewModeOption.CLEANED_EXPORT -> CleanEmerald
                            PreviewModeOption.LIVE_EDITS -> SaasIndigo
                            PreviewModeOption.ORIGINAL -> CleanEmerald
                        },
                        contentColor = if (activePreviewMode == PreviewModeOption.LIVE_EDITS) Color.White else StudioObsidian
                    )
                ) {
                    Icon(
                        imageVector = if (controller.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = if (controller.isPlaying) "Pause" else "Play",
                        modifier = Modifier.size(30.dp)
                    )
                }

                IconButton(
                    onClick = { controller.seekBy(5000L) },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("seek_forward_5s_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Forward5,
                        contentDescription = "Forward 5 seconds",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }

                // Jump to 1.5s before next copyright segment to audition transition
                IconButton(
                    onClick = {
                        val next = mergedRanges.firstOrNull { it.startMs > controller.currentPositionMs + 500L }
                            ?: mergedRanges.firstOrNull()
                        if (next != null) {
                            controller.seekTo((next.startMs - 1500L).coerceAtLeast(0L))
                        }
                    },
                    enabled = mergedRanges.isNotEmpty() && activePreviewMode != PreviewModeOption.CLEANED_EXPORT,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("jump_next_claim_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.SkipNext,
                        contentDescription = "Next claim segment",
                        tint = if (mergedRanges.isNotEmpty()) SignalCrimson else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                    )
                }
            }
        }
    }
}

@Composable
private fun PreviewModePill(
    label: String,
    selected: Boolean,
    accentColor: Color,
    bgColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(9.dp))
            .background(if (selected) bgColor else Color.Transparent)
            .border(
                width = if (selected) 1.dp else 0.dp,
                color = if (selected) accentColor.copy(alpha = 0.7f) else Color.Transparent,
                shape = RoundedCornerShape(9.dp)
            )
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SegmentedCopyrightTimelineCanvas(
    waveform: List<Float>,
    durationMs: Long,
    currentPositionMs: Long,
    claimRanges: List<ClaimRange>,
    pendingMarkStartMs: Long?,
    removalMode: RemovalMode,
    isLivePreview: Boolean,
    accentColor: Color,
    onScrubStart: () -> Unit,
    onScrubEnd: () -> Unit,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .pointerInput(durationMs) {
                detectTapGestures { offset ->
                    val frac = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                    onSeek((frac * durationMs).toLong())
                }
            }
            .pointerInput(durationMs) {
                detectHorizontalDragGestures(
                    onDragStart = { onScrubStart() },
                    onDragEnd = { onScrubEnd() },
                    onDragCancel = { onScrubEnd() },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        val frac = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                        onSeek((frac * durationMs).toLong())
                    }
                )
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val segmentLaneHeight = 20.dp.toPx()
            val waveHeight = h - segmentLaneHeight
            val waveCenterY = waveHeight / 2f

            // Subtle divider between waveform lane and copyright segment lane
            drawLine(
                color = Color(0xFF1F2738),
                start = Offset(0f, waveHeight),
                end = Offset(w, waveHeight),
                strokeWidth = 1.dp.toPx()
            )
            drawLine(
                color = Color(0xFF192030),
                start = Offset(0f, waveCenterY),
                end = Offset(w, waveCenterY),
                strokeWidth = 1.dp.toPx()
            )

            // Copyright claim vertical regions + bottom dedicated segment lane bars
            for (range in claimRanges) {
                val startX = ((range.startMs.toFloat() / durationMs) * w).coerceIn(0f, w)
                val endX = ((range.endMs.toFloat() / durationMs) * w).coerceIn(startX, w)
                val segW = (endX - startX).coerceAtLeast(4.dp.toPx())

                val regionColor = when {
                    isLivePreview && removalMode == RemovalMode.VOCAL_ISOLATE -> StudioAmber
                    else -> SignalCrimson
                }

                // Shaded region across waveform
                drawRect(
                    color = regionColor.copy(alpha = 0.22f),
                    topLeft = Offset(startX, 0f),
                    size = Size(segW, waveHeight)
                )

                // Dedicated solid pill in bottom segment lane
                drawRoundRect(
                    color = regionColor,
                    topLeft = Offset(startX, waveHeight + 4.dp.toPx()),
                    size = Size(segW, segmentLaneHeight - 8.dp.toPx()),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                )

                // Crisp start/end boundary ticks
                drawLine(
                    color = regionColor,
                    start = Offset(startX, 0f),
                    end = Offset(startX, waveHeight),
                    strokeWidth = 1.5.dp.toPx()
                )
                drawLine(
                    color = regionColor,
                    start = Offset(endX, 0f),
                    end = Offset(endX, waveHeight),
                    strokeWidth = 1.5.dp.toPx()
                )
            }

            // Pending Mark Start amber indicator
            if (pendingMarkStartMs != null) {
                val markX = ((pendingMarkStartMs.toFloat() / durationMs) * w).coerceIn(0f, w)
                drawLine(
                    color = StudioAmber,
                    start = Offset(markX, 0f),
                    end = Offset(markX, h),
                    strokeWidth = 2.dp.toPx()
                )
                drawCircle(
                    color = StudioAmber,
                    radius = 4.dp.toPx(),
                    center = Offset(markX, 7.dp.toPx())
                )
            }

            // Real RMS waveform bars (visually attenuated inside muted/cut segments when Live Preview is ON!)
            val bars = if (waveform.isNotEmpty()) waveform else List(80) { 0.08f }
            val barSpacing = w / bars.size.toFloat()
            val barWidth = (barSpacing * 0.62f).coerceAtLeast(1.5.dp.toPx())
            val progressFrac = (currentPositionMs.toFloat() / durationMs).coerceIn(0f, 1f)

            bars.forEachIndexed { idx, amp ->
                val xCenter = (idx + 0.5f) * barSpacing
                val barTimeMs = ((idx + 0.5f) / bars.size.toFloat() * durationMs).toLong()
                val inClaim = claimRanges.any { barTimeMs in it.startMs..it.endMs }
                val isPlayed = (idx.toFloat() / bars.size.toFloat()) <= progressFrac

                val effectiveAmp = when {
                    isLivePreview && removalMode == RemovalMode.STRIP_ALL_AUDIO -> 0.05f
                    isLivePreview && inClaim && (removalMode == RemovalMode.MUTE_CLAIMED || removalMode == RemovalMode.TRIM_CLAIMED) -> 0.08f
                    else -> amp.coerceIn(0.05f, 1f)
                }

                val barH = (effectiveAmp * (waveHeight * 0.78f)).coerceAtLeast(3.dp.toPx())

                val color = when {
                    isLivePreview && removalMode == RemovalMode.STRIP_ALL_AUDIO -> Color(0xFF334155)
                    inClaim && isLivePreview && removalMode == RemovalMode.VOCAL_ISOLATE -> StudioAmber
                    inClaim -> SignalCrimson
                    isPlayed -> accentColor
                    else -> Color(0xFF475570)
                }

                drawRoundRect(
                    color = color,
                    topLeft = Offset(xCenter - barWidth / 2f, waveCenterY - barH / 2f),
                    size = Size(barWidth, barH),
                    cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
                )
            }

            // Luminous playhead needle + top scrubber handle
            val playheadX = (progressFrac * w).coerceIn(0f, w)
            drawLine(
                color = Color.White,
                start = Offset(playheadX, 0f),
                end = Offset(playheadX, h),
                strokeWidth = 2.dp.toPx()
            )
            drawCircle(
                color = Color.White,
                radius = 5.dp.toPx(),
                center = Offset(playheadX, 6.dp.toPx())
            )
            drawCircle(
                color = SaasIndigo,
                radius = 2.5.dp.toPx(),
                center = Offset(playheadX, 6.dp.toPx())
            )
        }
    }
}
