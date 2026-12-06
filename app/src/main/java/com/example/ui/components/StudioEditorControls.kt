package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.media.AudioExportFormat
import com.example.media.ClaimRange
import com.example.media.MediaInfo
import com.example.media.MediaType
import com.example.media.RemovalMode
import com.example.media.TimecodeUtils
import com.example.ui.theme.CleanEmerald
import com.example.ui.theme.CleanEmeraldDark
import com.example.ui.theme.SignalCrimson
import com.example.ui.theme.SignalCrimsonDark
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurfaceHigh

@Composable
fun RemovalModeSelector(
    mediaType: MediaType,
    selectedMode: RemovalMode,
    onSelectMode: (RemovalMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val availableModes = remember(mediaType) {
        RemovalMode.entries.filter { mode ->
            if (mediaType == MediaType.VIDEO) mode.supportsVideo else mode.supportsAudio
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = "REMOVAL ENGINE",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            availableModes.forEach { mode ->
                val isSelected = mode == selectedMode
                val accent = when (mode) {
                    RemovalMode.MUTE_CLAIMED, RemovalMode.TRIM_CLAIMED -> SignalCrimson
                    RemovalMode.VOCAL_ISOLATE -> StudioAmber
                    RemovalMode.STRIP_ALL_AUDIO, RemovalMode.REPLACE_AUDIO -> CleanEmerald
                }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (isSelected) accent.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .width(136.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .border(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = if (isSelected) accent else StudioOutline,
                            shape = RoundedCornerShape(14.dp)
                        )
                        .clickable { onSelectMode(mode) }
                        .testTag("mode_card_${mode.name.lowercase()}")
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = modeIcon(mode),
                            contentDescription = null,
                            tint = if (isSelected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = mode.shortTitle,
                            style = MaterialTheme.typography.titleSmall,
                            color = if (isSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = selectedMode.description,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private fun modeIcon(mode: RemovalMode): ImageVector = when (mode) {
    RemovalMode.MUTE_CLAIMED -> Icons.Filled.VolumeOff
    RemovalMode.VOCAL_ISOLATE -> Icons.Filled.RecordVoiceOver
    RemovalMode.TRIM_CLAIMED -> Icons.Filled.ContentCut
    RemovalMode.STRIP_ALL_AUDIO -> Icons.Filled.VolumeOff
    RemovalMode.REPLACE_AUDIO -> Icons.Filled.LibraryMusic
}

@Composable
fun ClaimRangesCard(
    ranges: List<ClaimRange>,
    pendingStartMs: Long?,
    currentPositionMs: Long,
    durationMs: Long,
    isRequired: Boolean,
    onMarkStart: () -> Unit,
    onMarkEnd: () -> Unit,
    onOpenPasteDialog: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onRemoveRange: (String) -> Unit,
    onClearAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, StudioOutline, RoundedCornerShape(18.dp))
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "COPYRIGHT CLAIM SEGMENTS",
                        style = MaterialTheme.typography.labelMedium,
                        color = SignalCrimson
                    )
                    Text(
                        text = if (isRequired) {
                            "Mark exact timestamps from YouTube Studio"
                        } else {
                            "Optional: limit DSP to claimed timestamps"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (ranges.isNotEmpty()) {
                    TextButton(
                        onClick = onClearAll,
                        modifier = Modifier.testTag("clear_ranges_button")
                    ) {
                        Text("Clear", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Live capture buttons at playhead
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilledTonalButton(
                    onClick = onMarkStart,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("mark_start_button"),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = if (pendingStartMs != null) StudioAmber.copy(alpha = 0.22f) else StudioSurfaceHigh,
                        contentColor = if (pendingStartMs != null) StudioAmber else MaterialTheme.colorScheme.onSurface
                    ),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Flag,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (pendingStartMs != null) {
                            "In: ${TimecodeUtils.formatTimecode(pendingStartMs)}"
                        } else {
                            "Mark Start"
                        },
                        maxLines = 1
                    )
                }

                FilledTonalButton(
                    onClick = onMarkEnd,
                    enabled = pendingStartMs != null,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("mark_end_button"),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = SignalCrimsonDark,
                        contentColor = SignalCrimson
                    ),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Mark End", maxLines = 1)
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            OutlinedButton(
                onClick = onOpenPasteDialog,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("paste_timestamp_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.ContentPaste,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Enter / Paste YouTube Timestamp (e.g. 0:14 - 0:42)")
            }

            if (ranges.isNotEmpty()) {
                Spacer(modifier = Modifier.height(12.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ranges.forEachIndexed { index, range ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(SignalCrimsonDark.copy(alpha = 0.55f))
                                .border(1.dp, SignalCrimson.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                                .clickable { onSeekTo(range.startMs) }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "CLAIM #${index + 1}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SignalCrimson
                                )
                                Text(
                                    text = "${TimecodeUtils.formatTimecode(range.startMs, true)}  →  ${TimecodeUtils.formatTimecode(range.endMs, true)}  (${TimecodeUtils.formatTimecode(range.durationMs)})",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            IconButton(
                                onClick = { onRemoveRange(range.id) },
                                modifier = Modifier
                                    .size(36.dp)
                                    .testTag("remove_range_button_$index")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Remove claim range",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            } else {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Playhead at ${TimecodeUtils.formatTimecode(currentPositionMs, true)} / ${TimecodeUtils.formatTimecode(durationMs)}. Tap Mark Start, scrub to the end of the claimed song, then tap Mark End.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun VocalIsolationControlsCard(
    strength: Float,
    onlyInClaimRanges: Boolean,
    hasRanges: Boolean,
    onStrengthChange: (Float) -> Unit,
    onToggleOnlyInRanges: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, StudioAmber.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "MUSIC SUPPRESSION DSP",
                    style = MaterialTheme.typography.labelMedium,
                    color = StudioAmber
                )
                Text(
                    text = "${(strength * 100).toInt()}%",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Slider(
                value = strength,
                onValueChange = onStrengthChange,
                valueRange = 0.25f..1.0f,
                colors = SliderDefaults.colors(
                    thumbColor = StudioAmber,
                    activeTrackColor = StudioAmber
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("vocal_strength_slider")
            )
            Text(
                text = "Uses Mid-Side stereo cancellation + 185Hz–4.2kHz speech bandpass filter to attenuate stereo background music while preserving center voice.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Apply only inside claimed segments",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (onlyInClaimRanges && !hasRanges) {
                            "Add a claim range above, or toggle off for full track"
                        } else if (onlyInClaimRanges) {
                            "Original stereo audio preserved outside claimed ranges"
                        } else {
                            "Voice isolation applied across the full track"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Switch(
                    checked = onlyInClaimRanges,
                    onCheckedChange = onToggleOnlyInRanges,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = StudioObsidian,
                        checkedTrackColor = StudioAmber
                    ),
                    modifier = Modifier.testTag("vocal_only_in_ranges_switch")
                )
            }
        }
    }
}

@Composable
fun ReplacementAudioCard(
    replacementAudio: MediaInfo?,
    onPickReplacement: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, CleanEmerald.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
                .padding(16.dp)
        ) {
            Text(
                text = "REPLACEMENT AUDIO TRACK",
                style = MaterialTheme.typography.labelMedium,
                color = CleanEmerald
            )
            Spacer(modifier = Modifier.height(8.dp))
            if (replacementAudio != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(CleanEmeraldDark.copy(alpha = 0.45f))
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.AudioFile,
                        contentDescription = null,
                        tint = CleanEmerald,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = replacementAudio.displayName,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${TimecodeUtils.formatTimecode(replacementAudio.durationMs)} · ${replacementAudio.audioSampleRate / 1000} kHz",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
            }
            OutlinedButton(
                onClick = onPickReplacement,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("pick_replacement_audio_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.LibraryMusic,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(if (replacementAudio == null) "Select Clean Audio File (MP3/M4A/WAV)" else "Change Replacement Track")
            }
        }
    }
}

@Composable
fun AudioFormatSelectorCard(
    selectedFormat: AudioExportFormat,
    onSelectFormat: (AudioExportFormat) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, StudioOutline, RoundedCornerShape(18.dp))
                .padding(16.dp)
        ) {
            Text(
                text = "CLEAN AUDIO EXPORT FORMAT",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AudioExportFormat.entries.forEach { fmt ->
                    val selected = fmt == selectedFormat
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (selected) CleanEmeraldDark.copy(alpha = 0.55f) else StudioSurfaceHigh)
                            .border(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) CleanEmerald else StudioOutline,
                                shape = RoundedCornerShape(12.dp)
                            )
                            .clickable { onSelectFormat(fmt) }
                            .padding(12.dp)
                            .testTag("audio_format_${fmt.extension}")
                    ) {
                        Column {
                            Text(
                                text = fmt.label,
                                style = MaterialTheme.typography.titleSmall,
                                color = if (selected) CleanEmerald else MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = fmt.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PasteTimestampDialog(
    durationMs: Long,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Boolean
) {
    var input by remember { mutableStateOf("") }
    var invalidHint by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Copyright Timestamp Range") },
        text = {
            Column {
                Text(
                    text = "Paste a YouTube Studio claim interval (track length ${TimecodeUtils.formatTimecode(durationMs)}).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = input,
                    onValueChange = {
                        input = it
                        invalidHint = false
                    },
                    placeholder = { Text("0:14 - 0:42") },
                    singleLine = true,
                    isError = invalidHint,
                    supportingText = if (invalidHint) {
                        { Text("Enter valid start - end time inside track length") }
                    } else null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("timestamp_range_input")
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (onConfirm(input)) {
                        onDismiss()
                    } else {
                        invalidHint = true
                    }
                },
                modifier = Modifier.testTag("confirm_timestamp_range_button")
            ) {
                Text("Add Range", color = CleanEmerald)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
