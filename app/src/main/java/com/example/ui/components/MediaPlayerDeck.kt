package com.example.ui.components

import android.graphics.SurfaceTexture
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.view.Surface
import android.view.TextureView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Forward5
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay5
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.media.ClaimRange
import com.example.media.MediaType
import com.example.media.TimecodeUtils
import com.example.ui.theme.CleanEmerald
import com.example.ui.theme.SignalCrimson
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurfaceHigh
import kotlinx.coroutines.delay

@Stable
class MediaPlayerController(
    private val context: android.content.Context
) {
    private var mediaPlayer: MediaPlayer? = null
    private var attachedSurface: Surface? = null
    private var currentUri: Uri? = null

    var isPlaying by mutableStateOf(false)
        private set
    var isPrepared by mutableStateOf(false)
        private set
    var currentPositionMs by mutableLongStateOf(0L)
        private set
    var durationMs by mutableLongStateOf(0L)
        private set
    var videoWidth by mutableStateOf(0)
        private set
    var videoHeight by mutableStateOf(0)
        private set

    fun load(uri: Uri) {
        if (currentUri == uri && mediaPlayer != null) return
        releasePlayerOnly()
        currentUri = uri
        isPrepared = false
        isPlaying = false
        currentPositionMs = 0L

        val mp = MediaPlayer()
        mediaPlayer = mp
        try {
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .build()
            )
            mp.setDataSource(context, uri)
            attachedSurface?.let { surface ->
                if (surface.isValid) mp.setSurface(surface)
            }
            mp.setOnPreparedListener { player ->
                isPrepared = true
                durationMs = player.duration.toLong().coerceAtLeast(0L)
                videoWidth = player.videoWidth
                videoHeight = player.videoHeight
            }
            mp.setOnVideoSizeChangedListener { _, w, h ->
                videoWidth = w
                videoHeight = h
            }
            mp.setOnCompletionListener {
                isPlaying = false
                currentPositionMs = durationMs
            }
            mp.setOnErrorListener { _, _, _ ->
                isPlaying = false
                isPrepared = false
                true
            }
            mp.prepareAsync()
        } catch (_: Exception) {
            releasePlayerOnly()
        }
    }

    fun attachSurface(surface: Surface?) {
        attachedSurface?.release()
        attachedSurface = surface
        try {
            mediaPlayer?.setSurface(surface)
        } catch (_: Exception) {
        }
    }

    fun togglePlayPause() {
        val mp = mediaPlayer ?: return
        if (!isPrepared) return
        try {
            if (mp.isPlaying) {
                mp.pause()
                isPlaying = false
            } else {
                if (durationMs > 0L && currentPositionMs >= durationMs - 150L) {
                    mp.seekTo(0)
                    currentPositionMs = 0L
                }
                mp.start()
                isPlaying = true
            }
        } catch (_: Exception) {
            isPlaying = false
        }
    }

    fun pause() {
        val mp = mediaPlayer ?: return
        try {
            if (mp.isPlaying) {
                mp.pause()
                isPlaying = false
            }
        } catch (_: Exception) {
        }
    }

    fun seekTo(ms: Long) {
        val mp = mediaPlayer ?: return
        if (!isPrepared) return
        val clamped = ms.coerceIn(0L, durationMs.coerceAtLeast(0L))
        try {
            mp.seekTo(clamped.toInt())
            currentPositionMs = clamped
        } catch (_: Exception) {
        }
    }

    fun seekBy(deltaMs: Long) {
        seekTo(currentPositionMs + deltaMs)
    }

    fun pollPosition() {
        val mp = mediaPlayer ?: return
        if (isPrepared && isPlaying) {
            try {
                currentPositionMs = mp.currentPosition.toLong().coerceAtLeast(0L)
            } catch (_: Exception) {
            }
        }
    }

    private fun releasePlayerOnly() {
        try {
            mediaPlayer?.stop()
        } catch (_: Exception) {
        }
        try {
            mediaPlayer?.release()
        } catch (_: Exception) {
        }
        mediaPlayer = null
        isPrepared = false
        isPlaying = false
    }

    fun release() {
        releasePlayerOnly()
        attachedSurface?.release()
        attachedSurface = null
        currentUri = null
    }
}

@Composable
fun rememberMediaPlayerController(uri: Uri?): MediaPlayerController {
    val context = LocalContext.current
    val controller = remember { MediaPlayerController(context.applicationContext) }

    LaunchedEffect(uri) {
        if (uri != null) {
            controller.load(uri)
        } else {
            controller.pause()
        }
    }

    LaunchedEffect(controller.isPlaying) {
        while (controller.isPlaying) {
            controller.pollPosition()
            delay(50L)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            controller.release()
        }
    }

    return controller
}

@Composable
fun VideoSurfacePreview(
    controller: MediaPlayerController,
    aspectRatioHint: Float,
    modifier: Modifier = Modifier
) {
    val safeAspect = aspectRatioHint.coerceIn(0.6f, 2.2f)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(StudioObsidian)
            .border(1.dp, StudioOutline, RoundedCornerShape(16.dp)),
        contentAlignment = Alignment.Center
    ) {
        AndroidView(
            factory = { ctx ->
                TextureView(ctx).apply {
                    surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                        override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) {
                            controller.attachSurface(Surface(st))
                        }

                        override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) = Unit

                        override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                            controller.attachSurface(null)
                            return true
                        }

                        override fun onSurfaceTextureUpdated(st: SurfaceTexture) = Unit
                    }
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(safeAspect)
        )
    }
}

@Composable
fun WaveformTimelineCard(
    waveform: List<Float>,
    isExtracting: Boolean,
    extractionProgress: Float,
    durationMs: Long,
    currentPositionMs: Long,
    claimRanges: List<ClaimRange>,
    pendingMarkStartMs: Long?,
    isPlaying: Boolean,
    isAfterPreview: Boolean,
    onSeek: (Long) -> Unit,
    onTogglePlay: () -> Unit,
    onNudge: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 2.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .border(
                    width = 1.dp,
                    color = if (isAfterPreview) CleanEmerald.copy(alpha = 0.5f) else StudioOutline,
                    shape = RoundedCornerShape(18.dp)
                )
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.GraphicEq,
                        contentDescription = null,
                        tint = if (isAfterPreview) CleanEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = if (isAfterPreview) "CLEANED OUTPUT" else "AUDIO WAVEFORM",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isAfterPreview) CleanEmerald else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = "${TimecodeUtils.formatTimecode(currentPositionMs, true)} / ${TimecodeUtils.formatTimecode(durationMs)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (isExtracting && waveform.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(84.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(StudioObsidian)
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = "Decoding real PCM waveform (${(extractionProgress * 100).toInt()}%)...",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { extractionProgress.coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp)),
                        color = CleanEmerald,
                        trackColor = StudioSurfaceHigh
                    )
                }
            } else {
                WaveformCanvas(
                    waveform = waveform,
                    durationMs = durationMs.coerceAtLeast(1L),
                    currentPositionMs = currentPositionMs,
                    claimRanges = if (isAfterPreview) emptyList() else claimRanges,
                    pendingMarkStartMs = if (isAfterPreview) null else pendingMarkStartMs,
                    accentColor = if (isAfterPreview) CleanEmerald else Color(0xFF7BE8CE),
                    onSeek = onSeek,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(92.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            Brush.verticalGradient(
                                listOf(StudioObsidian, Color(0xFF101520))
                            )
                        )
                        .testTag("waveform_scrubber")
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Transport Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { onNudge(-5000L) },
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

                Spacer(modifier = Modifier.size(16.dp))

                FilledIconButton(
                    onClick = onTogglePlay,
                    modifier = Modifier
                        .size(54.dp)
                        .testTag("play_pause_button"),
                    shape = CircleShape,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = if (isAfterPreview) CleanEmerald else MaterialTheme.colorScheme.primary,
                        contentColor = StudioObsidian
                    )
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        modifier = Modifier.size(30.dp)
                    )
                }

                Spacer(modifier = Modifier.size(16.dp))

                IconButton(
                    onClick = { onNudge(5000L) },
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
            }
        }
    }
}

@Composable
private fun WaveformCanvas(
    waveform: List<Float>,
    durationMs: Long,
    currentPositionMs: Long,
    claimRanges: List<ClaimRange>,
    pendingMarkStartMs: Long?,
    accentColor: Color,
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
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    val frac = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                    onSeek((frac * durationMs).toLong())
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val centerY = h / 2f

            // Subtle console center line
            drawLine(
                color = Color(0xFF232B3B),
                start = Offset(0f, centerY),
                end = Offset(w, centerY),
                strokeWidth = 1.dp.toPx()
            )

            // Claim range crimson regions
            for (range in claimRanges) {
                val startX = ((range.startMs.toFloat() / durationMs) * w).coerceIn(0f, w)
                val endX = ((range.endMs.toFloat() / durationMs) * w).coerceIn(startX, w)
                drawRect(
                    color = SignalCrimson.copy(alpha = 0.24f),
                    topLeft = Offset(startX, 0f),
                    size = Size((endX - startX).coerceAtLeast(2f), h)
                )
                drawLine(
                    color = SignalCrimson,
                    start = Offset(startX, 0f),
                    end = Offset(startX, h),
                    strokeWidth = 1.5.dp.toPx()
                )
                drawLine(
                    color = SignalCrimson,
                    start = Offset(endX, 0f),
                    end = Offset(endX, h),
                    strokeWidth = 1.5.dp.toPx()
                )
            }

            // Pending Mark Start pin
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
                    center = Offset(markX, 8.dp.toPx())
                )
            }

            // Waveform bars (real RMS peaks or flat baseline if silent video)
            val bars = if (waveform.isNotEmpty()) waveform else List(80) { 0.08f }
            val barSpacing = w / bars.size.toFloat()
            val barWidth = (barSpacing * 0.62f).coerceAtLeast(1.5.dp.toPx())
            val progressFrac = (currentPositionMs.toFloat() / durationMs).coerceIn(0f, 1f)

            bars.forEachIndexed { idx, amp ->
                val xCenter = (idx + 0.5f) * barSpacing
                val barTimeMs = ((idx + 0.5f) / bars.size.toFloat() * durationMs).toLong()
                val inClaim = claimRanges.any { barTimeMs in it.startMs..it.endMs }
                val barHeight = (amp.coerceIn(0.05f, 1f) * (h * 0.78f)).coerceAtLeast(4.dp.toPx())
                val isPlayed = (idx.toFloat() / bars.size.toFloat()) <= progressFrac

                val color = when {
                    inClaim -> SignalCrimson
                    isPlayed -> accentColor
                    else -> Color(0xFF475570)
                }

                drawRoundRect(
                    color = color,
                    topLeft = Offset(xCenter - barWidth / 2f, centerY - barHeight / 2f),
                    size = Size(barWidth, barHeight),
                    cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
                )
            }

            // Playhead needle
            val playheadX = (progressFrac * w).coerceIn(0f, w)
            drawLine(
                color = Color.White,
                start = Offset(playheadX, 0f),
                end = Offset(playheadX, h),
                strokeWidth = 2.dp.toPx()
            )
            drawCircle(
                color = Color.White,
                radius = 4.5.dp.toPx(),
                center = Offset(playheadX, h - 6.dp.toPx())
            )
        }
    }
}
