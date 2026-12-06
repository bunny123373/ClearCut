package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.media.DetectedAudioPattern
import com.example.media.MediaInfo
import com.example.media.MediaType
import com.example.media.TimecodeUtils
import com.example.ui.theme.CleanEmerald
import com.example.ui.theme.SaasIndigo
import com.example.ui.theme.SaasIndigoBright
import com.example.ui.theme.SaasIndigoDark
import com.example.ui.theme.SignalCrimson
import com.example.ui.theme.SignalCrimsonDark
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioAmberDark
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioOutlineSubtle
import com.example.ui.theme.StudioSurfaceHigh
import com.example.viewmodel.StudioUiState
import java.util.Locale

@Composable
fun AuditScreen(
    state: StudioUiState,
    onPickVideo: () -> Unit,
    onPickAudio: () -> Unit,
    onRunAudit: () -> Unit,
    onApplyPattern: (DetectedAudioPattern) -> Unit,
    onApplyAllPatterns: () -> Unit,
    onGoToWorkspace: () -> Unit,
    modifier: Modifier = Modifier
) {
    val media = state.selectedMedia

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        if (media == null) {
            Column(
                modifier = Modifier
                    .widthIn(max = 520.dp)
                    .fillMaxSize()
                    .padding(horizontal = 28.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(76.dp)
                        .clip(CircleShape)
                        .background(SaasIndigoDark.copy(alpha = 0.7f))
                        .border(1.dp, SaasIndigo.copy(alpha = 0.6f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Radar,
                        contentDescription = null,
                        tint = SaasIndigoBright,
                        modifier = Modifier.size(34.dp)
                    )
                }
                Spacer(modifier = Modifier.height(20.dp))
                Text(
                    text = "Media & Metadata Audit",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Load a real video or MP3 file to inspect embedded rights metadata tags and scan decoded PCM stereo width & loudness for likely background music intervals.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(24.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onPickVideo,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("audit_pick_video_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SaasIndigo,
                            contentColor = Color.White
                        )
                    ) {
                        Icon(Icons.Filled.VideoFile, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Import Video")
                    }
                    OutlinedButton(
                        onClick = onPickAudio,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("audit_pick_audio_button")
                    ) {
                        Icon(Icons.Filled.AudioFile, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Import Audio")
                    }
                }
            }
        } else {
            AuditActiveContent(
                media = media,
                state = state,
                onRunAudit = onRunAudit,
                onApplyPattern = onApplyPattern,
                onApplyAllPatterns = onApplyAllPatterns,
                onGoToWorkspace = onGoToWorkspace
            )
        }
    }
}

@Composable
private fun AuditActiveContent(
    media: MediaInfo,
    state: StudioUiState,
    onRunAudit: () -> Unit,
    onApplyPattern: (DetectedAudioPattern) -> Unit,
    onApplyAllPatterns: () -> Unit,
    onGoToWorkspace: () -> Unit
) {
    val report = state.auditReport

    Column(
        modifier = Modifier
            .widthIn(max = 760.dp)
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // SaaS Audit Header Card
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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "ON-DEVICE SIGNAL & METADATA AUDIT",
                            style = MaterialTheme.typography.labelSmall,
                            color = SaasIndigoBright
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = media.displayName,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(StudioSurfaceHigh)
                            .border(1.dp, StudioOutline, RoundedCornerShape(8.dp))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = if (media.mediaType == MediaType.VIDEO) "VIDEO" else "AUDIO",
                            style = MaterialTheme.typography.labelSmall,
                            color = CleanEmerald
                        )
                    }
                }

                if (state.isAuditing) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Scanning PCM loudness & stereo width...",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "${(state.auditProgress * 100).toInt()}%",
                                style = MaterialTheme.typography.labelMedium,
                                color = SaasIndigoBright
                            )
                        }
                        LinearProgressIndicator(
                            progress = { state.auditProgress.coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            color = SaasIndigoBright,
                            trackColor = StudioSurfaceHigh
                        )
                    }
                } else {
                    Button(
                        onClick = onRunAudit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("run_audio_audit_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SaasIndigo,
                            contentColor = Color.White
                        )
                    ) {
                        Icon(Icons.Filled.Radar, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(if (report == null) "Run Deep Metadata & Signal Audit" else "Re-Scan File")
                    }
                }
            }
        }

        if (report != null) {
            // SaaS Signal Telemetry KPI Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AuditMetricTile(
                    label = "AVG LEVEL",
                    value = String.format(Locale.US, "%.1f dB", report.averageDb),
                    accent = SaasIndigoBright,
                    modifier = Modifier.weight(1f)
                )
                AuditMetricTile(
                    label = "PEAK LEVEL",
                    value = String.format(Locale.US, "%.1f dB", report.peakDb),
                    accent = CleanEmerald,
                    modifier = Modifier.weight(1f)
                )
                AuditMetricTile(
                    label = "CHANNELS",
                    value = if (report.isStereo) "Stereo M/S" else "Mono",
                    accent = StudioAmber,
                    modifier = Modifier.weight(1f)
                )
            }

            // Detected Stereo Music-Energy Patterns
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
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "DETECTED MUSIC-ENERGY INTERVALS",
                                style = MaterialTheme.typography.labelMedium,
                                color = SignalCrimson
                            )
                            Text(
                                text = "On-device PCM stereo width & loudness scan",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (report.detectedPatterns.isNotEmpty()) {
                            TextButton(
                                onClick = {
                                    onApplyAllPatterns()
                                    onGoToWorkspace()
                                },
                                modifier = Modifier.testTag("apply_all_patterns_button")
                            ) {
                                Text("Add All", color = CleanEmerald)
                            }
                        }
                    }

                    if (report.detectedPatterns.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(StudioObsidian)
                                .padding(14.dp)
                        ) {
                            Text(
                                text = "No wide-stereo music spikes exceeded threshold. You can still mark exact YouTube Studio timestamps manually in Workspace.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        report.detectedPatterns.forEachIndexed { index, pattern ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(SignalCrimsonDark.copy(alpha = 0.4f))
                                    .border(1.dp, SignalCrimson.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${TimecodeUtils.formatTimecode(pattern.startMs)} → ${TimecodeUtils.formatTimecode(pattern.endMs)}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Color.White
                                    )
                                    Text(
                                        text = "${pattern.patternLabel} · ${String.format(Locale.US, "%.1f dB", pattern.peakDb)} · ${(pattern.stereoWidthRatio * 100).toInt()}% width",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                FilledTonalButton(
                                    onClick = { onApplyPattern(pattern) },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    modifier = Modifier.testTag("add_pattern_button_$index")
                                ) {
                                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Claim", style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                    }
                }
            }

            // Embedded Container & Rights Metadata Table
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
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Tag,
                            contentDescription = null,
                            tint = StudioAmber,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "EMBEDDED CONTAINER & RIGHTS METADATA",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (report.tags.isEmpty()) {
                        Text(
                            text = "No embedded ID3 or container metadata tags found in this file.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        report.tags.forEachIndexed { idx, tag ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.weight(0.45f)
                                ) {
                                    Text(
                                        text = tag.key,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (tag.isRightsRelated) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(StudioAmberDark)
                                                .padding(horizontal = 5.dp, vertical = 1.dp)
                                        ) {
                                            Text(
                                                text = "ID",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = StudioAmber
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = tag.value,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    textAlign = TextAlign.End,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(0.55f)
                                )
                            }
                            if (idx < report.tags.lastIndex) {
                                HorizontalDivider(color = StudioOutlineSubtle)
                            }
                        }
                    }
                }
            }
        } else {
            // Stream Technical Specs preview before audit runs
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
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.VerifiedUser, contentDescription = null, tint = CleanEmerald, modifier = Modifier.size(18.dp))
                        Text(
                            text = "INSPECTED STREAM SPECS",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    SpecRow("Duration", TimecodeUtils.formatTimecode(media.durationMs, true))
                    SpecRow("File Size", TimecodeUtils.formatFileSize(media.fileSizeBytes))
                    SpecRow("Audio Codec", media.audioMime.ifBlank { "None" })
                    SpecRow("Sample Rate", "${media.audioSampleRate} Hz")
                    SpecRow("Channels", if (media.audioChannelCount == 1) "Mono (1ch)" else "Stereo (${media.audioChannelCount}ch)")
                    if (media.hasVideoTrack) {
                        SpecRow("Resolution", "${media.videoWidth} × ${media.videoHeight}")
                    }
                }
            }
        }

        OutlinedButton(
            onClick = onGoToWorkspace,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("audit_back_to_workspace_button")
        ) {
            Icon(Icons.Filled.GraphicEq, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Back to Mastering Workspace")
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun AuditMetricTile(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, StudioOutline, RoundedCornerShape(14.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SpecRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
