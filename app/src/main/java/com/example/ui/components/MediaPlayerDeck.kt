package com.example.ui.components

import android.content.Context
import android.graphics.SurfaceTexture
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.view.Surface
import android.view.TextureView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.media.ClaimRange
import com.example.media.RemovalMode
import com.example.media.TimecodeUtils
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.StudioOutline
import kotlinx.coroutines.delay

@Stable
class MediaPlayerController(
    private val context: Context
) {
    private var mediaPlayer: MediaPlayer? = null
    private var secondaryAudioPlayer: MediaPlayer? = null
    private var attachedSurface: Surface? = null
    private var currentUri: Uri? = null
    private var currentSecondaryUri: Uri? = null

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
    var currentVolume by mutableFloatStateOf(1f)
        private set
    var lastSkipTimestampMs by mutableLongStateOf(0L)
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
                player.setVolume(currentVolume, currentVolume)
            }
            mp.setOnVideoSizeChangedListener { _, w, h ->
                videoWidth = w
                videoHeight = h
            }
            mp.setOnCompletionListener {
                isPlaying = false
                currentPositionMs = durationMs
                pauseSecondary()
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

    /**
     * Loads a synchronized secondary audio track for real-time REPLACE_AUDIO edit preview
     * before the user commits to a full MP4 export.
     */
    fun loadSecondaryAudio(uri: Uri?) {
        if (uri == currentSecondaryUri) return
        releaseSecondaryOnly()
        currentSecondaryUri = uri
        if (uri == null) return

        val mp = MediaPlayer()
        secondaryAudioPlayer = mp
        try {
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .build()
            )
            mp.setDataSource(context, uri)
            mp.setOnPreparedListener { secondary ->
                try {
                    val pos = currentPositionMs.toInt().coerceIn(0, secondary.duration.coerceAtLeast(1) - 1)
                    secondary.seekTo(pos)
                    if (isPlaying) secondary.start()
                } catch (_: Exception) {
                }
            }
            mp.setOnErrorListener { _, _, _ -> true }
            mp.prepareAsync()
        } catch (_: Exception) {
            releaseSecondaryOnly()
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

    fun setVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        if (kotlin.math.abs(currentVolume - clamped) < 0.01f) return
        currentVolume = clamped
        try {
            mediaPlayer?.setVolume(clamped, clamped)
        } catch (_: Exception) {
        }
    }

    fun togglePlayPause(useSecondaryAudio: Boolean = false) {
        val mp = mediaPlayer ?: return
        if (!isPrepared) return
        try {
            if (mp.isPlaying) {
                mp.pause()
                pauseSecondary()
                isPlaying = false
            } else {
                if (durationMs > 0L && currentPositionMs >= durationMs - 150L) {
                    mp.seekTo(0)
                    currentPositionMs = 0L
                }
                mp.start()
                if (useSecondaryAudio) {
                    syncAndStartSecondary(currentPositionMs)
                }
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
        pauseSecondary()
    }

    fun seekTo(ms: Long) {
        val mp = mediaPlayer ?: return
        if (!isPrepared) return
        val clamped = ms.coerceIn(0L, durationMs.coerceAtLeast(0L))
        try {
            mp.seekTo(clamped.toInt())
            currentPositionMs = clamped
            secondaryAudioPlayer?.let { sec ->
                if (sec.duration > 0) {
                    sec.seekTo(clamped.toInt().coerceIn(0, sec.duration - 1))
                }
            }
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

    /**
     * Applies real-time pre-export edit simulation on the live MediaPlayer:
     * - MUTE_CLAIMED: smoothly fades & mutes real volume inside claimed segments
     * - TRIM_CLAIMED: jumps playback seamlessly past cut-out segments
     * - STRIP_ALL_AUDIO: silences video audio live
     * - REPLACE_AUDIO: mutes original video audio and plays synchronized replacement track
     */
    fun applyLiveEditPreview(
        enabled: Boolean,
        mode: RemovalMode,
        claimRanges: List<ClaimRange>,
        hasReplacementAudio: Boolean
    ) {
        if (!enabled) {
            setVolume(1f)
            pauseSecondary()
            return
        }

        val pos = currentPositionMs
        val merged = TimecodeUtils.mergeOverlappingRanges(claimRanges)

        when (mode) {
            RemovalMode.STRIP_ALL_AUDIO -> {
                setVolume(0f)
                pauseSecondary()
            }

            RemovalMode.REPLACE_AUDIO -> {
                if (hasReplacementAudio) {
                    setVolume(0f)
                    if (isPlaying) {
                        ensureSecondaryRunning(pos)
                    } else {
                        pauseSecondary()
                    }
                } else {
                    setVolume(1f)
                    pauseSecondary()
                }
            }

            RemovalMode.MUTE_CLAIMED -> {
                pauseSecondary()
                val fadeMs = 60L
                var targetVol = 1f
                for (range in merged) {
                    when {
                        pos in range.startMs..range.endMs -> {
                            targetVol = 0f
                            break
                        }
                        pos in (range.startMs - fadeMs)..range.startMs -> {
                            targetVol = ((range.startMs - pos).toFloat() / fadeMs).coerceIn(0f, 1f)
                        }
                        pos in range.endMs..(range.endMs + fadeMs) -> {
                            targetVol = ((pos - range.endMs).toFloat() / fadeMs).coerceIn(0f, 1f)
                        }
                    }
                }
                setVolume(targetVol)
            }

            RemovalMode.TRIM_CLAIMED -> {
                pauseSecondary()
                setVolume(1f)
                if (isPlaying) {
                    val inside = merged.firstOrNull { pos in it.startMs until (it.endMs - 40L) }
                    if (inside != null) {
                        val jumpTarget = inside.endMs.coerceAtMost(durationMs)
                        if (jumpTarget >= durationMs - 80L) {
                            pause()
                            seekTo(durationMs)
                        } else {
                            seekTo(jumpTarget)
                        }
                        lastSkipTimestampMs = System.currentTimeMillis()
                    }
                }
            }

            RemovalMode.VOCAL_ISOLATE -> {
                pauseSecondary()
                setVolume(1f)
            }
        }
    }

    private fun syncAndStartSecondary(posMs: Long) {
        val sec = secondaryAudioPlayer ?: return
        try {
            if (sec.duration > 0) {
                sec.seekTo(posMs.toInt().coerceIn(0, sec.duration - 1))
            }
            if (!sec.isPlaying) sec.start()
        } catch (_: Exception) {
        }
    }

    private fun ensureSecondaryRunning(posMs: Long) {
        val sec = secondaryAudioPlayer ?: return
        try {
            if (!sec.isPlaying && sec.duration > 0 && posMs < sec.duration) {
                sec.seekTo(posMs.toInt().coerceIn(0, sec.duration - 1))
                sec.start()
            }
        } catch (_: Exception) {
        }
    }

    private fun pauseSecondary() {
        try {
            secondaryAudioPlayer?.let { if (it.isPlaying) it.pause() }
        } catch (_: Exception) {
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

    private fun releaseSecondaryOnly() {
        try {
            secondaryAudioPlayer?.stop()
        } catch (_: Exception) {
        }
        try {
            secondaryAudioPlayer?.release()
        } catch (_: Exception) {
        }
        secondaryAudioPlayer = null
        currentSecondaryUri = null
    }

    fun release() {
        releasePlayerOnly()
        releaseSecondaryOnly()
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
            delay(40L)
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
