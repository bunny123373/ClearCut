package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.media.ProcessingProgress
import com.example.media.TimecodeUtils
import com.example.ui.theme.CleanEmerald
import com.example.ui.theme.CleanEmeraldDark
import com.example.ui.theme.SaasIndigo
import com.example.ui.theme.SaasIndigoBright
import com.example.ui.theme.SaasIndigoDark
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurfaceHigh
import java.util.Locale

private val PipelineStages = listOf("Decode", "Clean DSP", "Mux / Encode", "Save")

/**
 * Broadcast/SaaS real-time media export progress component displaying smooth animated
 * gradient progress, a 4-stage pipeline tracker, live speed/ETA/timecode/size telemetry,
 * and stream operation summary.
 */
@Composable
fun ExportProgressCard(
    progress: ProcessingProgress,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val animatedFraction by animateFloatAsState(
        targetValue = progress.fraction.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 180, easing = LinearEasing),
        label = "export_progress_fraction"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "export_shimmer")
    val shimmerPhase by infiniteTransition.animateFloat(
        initialValue = -0.35f,
        targetValue = 1.35f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmer_phase"
    )
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 750, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_alpha"
    )

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("export_progress_card"),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .border(1.5.dp, CleanEmerald.copy(alpha = 0.65f), RoundedCornerShape(20.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header: Live pulsing badge + stage title + big percentage
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(CleanEmerald.copy(alpha = pulseAlpha))
                        )
                        Text(
                            text = "EXPORT PIPELINE ACTIVE",
                            style = MaterialTheme.typography.labelSmall,
                            color = CleanEmerald
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = progress.stage,
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "${(animatedFraction * 100f).toInt()}%",
                    style = MaterialTheme.typography.headlineMedium,
                    color = CleanEmerald,
                    modifier = Modifier.testTag("export_progress_percent")
                )
            }

            // Custom Smooth Gradient + Shimmer Progress Bar
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(14.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(StudioObsidian)
                    .border(1.dp, StudioOutline, RoundedCornerShape(7.dp))
                    .testTag("export_progress_bar")
            ) {
                val w = size.width
                val h = size.height
                val fillW = (w * animatedFraction).coerceIn(0f, w)
                val radius = CornerRadius(h / 2f, h / 2f)

                if (fillW > 2f) {
                    drawRoundRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(SaasIndigo, SaasIndigoBright, CleanEmerald),
                            startX = 0f,
                            endX = w.coerceAtLeast(1f)
                        ),
                        topLeft = Offset.Zero,
                        size = Size(fillW, h),
                        cornerRadius = radius
                    )

                    // Subtle moving specular shimmer inside the filled bar
                    val shimmerCenterX = fillW * shimmerPhase
                    val shimmerWidth = (w * 0.28f).coerceAtLeast(36f)
                    drawRoundRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color.White.copy(alpha = 0.28f),
                                Color.Transparent
                            ),
                            startX = shimmerCenterX - shimmerWidth / 2f,
                            endX = shimmerCenterX + shimmerWidth / 2f
                        ),
                        topLeft = Offset.Zero,
                        size = Size(fillW, h),
                        cornerRadius = radius
                    )

                    // Luminous leading-edge indicator
                    drawCircle(
                        color = Color.White,
                        radius = (h * 0.34f),
                        center = Offset((fillW - h * 0.45f).coerceAtLeast(h * 0.4f), h / 2f)
                    )
                }
            }

            // 4-Stage Pipeline Stepper
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                PipelineStages.forEachIndexed { idx, label ->
                    val completed = idx < progress.currentStageIndex || progress.fraction >= 0.99f
                    val active = idx == progress.currentStageIndex && progress.fraction < 0.99f
                    StageNode(
                        label = label,
                        index = idx + 1,
                        completed = completed,
                        active = active,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Real-Time Encoding Telemetry Grid (2x2 clean monospace tiles)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val timecodeText = if (progress.totalTimeMs > 0L) {
                        "${TimecodeUtils.formatTimecode(progress.processedTimeMs)} / ${TimecodeUtils.formatTimecode(progress.totalTimeMs)}"
                    } else {
                        TimecodeUtils.formatTimecode(progress.elapsedMs)
                    }
                    TelemetryCell(
                        label = "TIMECODE",
                        value = timecodeText,
                        accent = Color.White,
                        modifier = Modifier.weight(1f)
                    )
                    TelemetryCell(
                        label = "SPEED",
                        value = if (progress.speedMultiplier > 0.05f) {
                            String.format(Locale.US, "%.1fx", progress.speedMultiplier)
                        } else {
                            "Warming..."
                        },
                        accent = CleanEmerald,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TelemetryCell(
                        label = "EST. REMAINING",
                        value = when {
                            progress.fraction >= 0.96f -> "Finalizing..."
                            progress.etaMs != null -> TimecodeUtils.formatTimecode(progress.etaMs)
                            else -> "Calculating..."
                        },
                        accent = SaasIndigoBright,
                        modifier = Modifier.weight(1f)
                    )
                    TelemetryCell(
                        label = "OUTPUT WRITTEN",
                        value = if (progress.outputBytesWritten > 0L) {
                            TimecodeUtils.formatFileSize(progress.outputBytesWritten)
                        } else {
                            "Allocating..."
                        },
                        accent = Color.White,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Stream Detail & Cancel Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (progress.pipelineDetail.isNotBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(StudioObsidian)
                            .border(1.dp, StudioOutline, RoundedCornerShape(10.dp))
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Memory,
                            contentDescription = null,
                            tint = SaasIndigoBright,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = progress.pipelineDetail,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                }

                OutlinedButton(
                    onClick = onCancel,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    modifier = Modifier
                        .height(44.dp)
                        .testTag("cancel_processing_button")
                ) {
                    Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Cancel")
                }
            }
        }
    }
}

@Composable
private fun StageNode(
    label: String,
    index: Int,
    completed: Boolean,
    active: Boolean,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(22.dp)
                .clip(CircleShape)
                .background(
                    when {
                        completed -> CleanEmerald
                        active -> SaasIndigoDark
                        else -> StudioSurfaceHigh
                    }
                )
                .border(
                    width = if (active) 1.5.dp else 1.dp,
                    color = when {
                        completed -> CleanEmerald
                        active -> SaasIndigoBright
                        else -> StudioOutline
                    },
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            if (completed) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    tint = StudioObsidian,
                    modifier = Modifier.size(13.dp)
                )
            } else {
                Text(
                    text = index.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (active) SaasIndigoBright else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = when {
                completed -> CleanEmerald
                active -> Color.White
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun TelemetryCell(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(StudioObsidian)
            .border(1.dp, StudioOutline, RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            color = accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
