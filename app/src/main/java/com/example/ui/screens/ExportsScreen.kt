package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.media.ExportedMediaItem
import com.example.media.MediaType
import com.example.media.TimecodeUtils
import com.example.ui.components.VideoSurfacePreview
import com.example.ui.components.rememberMediaPlayerController
import com.example.ui.theme.CleanEmerald
import com.example.ui.theme.SaasIndigo
import com.example.ui.theme.SaasIndigoBright
import com.example.ui.theme.SaasIndigoDark
import com.example.ui.theme.SignalCrimson
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurfaceHigh
import com.example.viewmodel.ExportFilter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ExportsScreen(
    exports: List<ExportedMediaItem>,
    selectedFilter: ExportFilter,
    activePlaybackItem: ExportedMediaItem?,
    onSelectFilter: (ExportFilter) -> Unit,
    onSelectPlayback: (ExportedMediaItem?) -> Unit,
    onShare: (ExportedMediaItem) -> Unit,
    onSaveCopy: (ExportedMediaItem) -> Unit,
    onDelete: (ExportedMediaItem) -> Unit,
    onGoToStudio: () -> Unit,
    modifier: Modifier = Modifier
) {
    var pendingDelete by remember { mutableStateOf<ExportedMediaItem?>(null) }
    val playerController = rememberMediaPlayerController(activePlaybackItem?.shareUri)

    val filteredExports = remember(exports, selectedFilter) {
        when (selectedFilter) {
            ExportFilter.ALL -> exports
            ExportFilter.VIDEO -> exports.filter { it.mediaType == MediaType.VIDEO }
            ExportFilter.AUDIO -> exports.filter { it.mediaType == MediaType.AUDIO }
        }
    }
    val totalSize = remember(exports) { exports.sumOf { it.sizeBytes } }
    val videoCount = remember(exports) { exports.count { it.mediaType == MediaType.VIDEO } }
    val audioCount = remember(exports) { exports.count { it.mediaType == MediaType.AUDIO } }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        if (exports.isEmpty()) {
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
                        .background(StudioSurfaceHigh)
                        .border(1.dp, StudioOutline, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.FolderOpen,
                        contentDescription = null,
                        tint = CleanEmerald,
                        modifier = Modifier.size(34.dp)
                    )
                }
                Spacer(modifier = Modifier.height(20.dp))
                Text(
                    text = stringResource(R.string.exports_empty_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = stringResource(R.string.exports_empty_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(24.dp))
                FilledTonalButton(
                    onClick = onGoToStudio,
                    modifier = Modifier.testTag("empty_exports_open_studio_button")
                ) {
                    Text("Open Workspace")
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .widthIn(max = 760.dp)
                    .fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // SaaS Library Summary Header & Filter Pills
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Bottom
                        ) {
                            Column {
                                Text(
                                    text = "EXPORT LIBRARY",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CleanEmerald
                                )
                                Text(
                                    text = "${exports.size} cleaned asset${if (exports.size == 1) "" else "s"}",
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(StudioSurfaceHigh)
                                    .border(1.dp, StudioOutline, RoundedCornerShape(8.dp))
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = TimecodeUtils.formatFileSize(totalSize),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = SaasIndigoBright
                                )
                            }
                        }

                        // Segmented SaaS Filter Pills
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainer)
                                .border(1.dp, StudioOutline, RoundedCornerShape(12.dp))
                                .padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            ExportFilter.entries.forEach { filter ->
                                val count = when (filter) {
                                    ExportFilter.ALL -> exports.size
                                    ExportFilter.VIDEO -> videoCount
                                    ExportFilter.AUDIO -> audioCount
                                }
                                val selected = filter == selectedFilter
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(9.dp))
                                        .background(if (selected) SaasIndigoDark else Color.Transparent)
                                        .border(
                                            width = if (selected) 1.dp else 0.dp,
                                            color = if (selected) SaasIndigo else Color.Transparent,
                                            shape = RoundedCornerShape(9.dp)
                                        )
                                        .clickable { onSelectFilter(filter) }
                                        .padding(vertical = 8.dp)
                                        .testTag("export_filter_${filter.name.lowercase()}"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "${filter.label} ($count)",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }

                // Inline real preview player for whichever export the user tapped
                item {
                    AnimatedVisibility(visible = activePlaybackItem != null) {
                        val item = activePlaybackItem ?: return@AnimatedVisibility
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, CleanEmerald.copy(alpha = 0.5f), RoundedCornerShape(18.dp))
                                    .padding(14.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "NOW PREVIEWING",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = CleanEmerald
                                        )
                                        Text(
                                            text = item.displayName,
                                            style = MaterialTheme.typography.titleMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            playerController.pause()
                                            onSelectPlayback(null)
                                        },
                                        modifier = Modifier.testTag("close_export_player_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Close,
                                            contentDescription = "Close preview"
                                        )
                                    }
                                }

                                if (item.mediaType == MediaType.VIDEO) {
                                    Spacer(modifier = Modifier.height(10.dp))
                                    val ratio = if (playerController.videoWidth > 0 && playerController.videoHeight > 0) {
                                        playerController.videoWidth.toFloat() / playerController.videoHeight.toFloat()
                                    } else {
                                        16f / 9f
                                    }
                                    VideoSurfacePreview(
                                        controller = playerController,
                                        aspectRatioHint = ratio
                                    )
                                }

                                Spacer(modifier = Modifier.height(10.dp))
                                val safeDur = playerController.durationMs.coerceAtLeast(item.durationMs).coerceAtLeast(1L)
                                Slider(
                                    value = (playerController.currentPositionMs.toFloat() / safeDur).coerceIn(0f, 1f),
                                    onValueChange = { frac ->
                                        playerController.seekTo((frac * safeDur).toLong())
                                    },
                                    colors = SliderDefaults.colors(
                                        thumbColor = CleanEmerald,
                                        activeTrackColor = CleanEmerald
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${TimecodeUtils.formatTimecode(playerController.currentPositionMs)} / ${TimecodeUtils.formatTimecode(safeDur)}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    FilledTonalButton(
                                        onClick = { playerController.togglePlayPause() },
                                        modifier = Modifier.testTag("export_player_toggle_button")
                                    ) {
                                        Text(if (playerController.isPlaying) "Pause" else "Play")
                                    }
                                }
                            }
                        }
                    }
                }

                if (filteredExports.isEmpty()) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainer)
                                .border(1.dp, StudioOutline, RoundedCornerShape(16.dp))
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "No ${selectedFilter.label.lowercase()} exports yet.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    items(filteredExports, key = { it.file.absolutePath }) { item ->
                        ExportItemCard(
                            item = item,
                            isSelectedForPlay = activePlaybackItem?.file?.absolutePath == item.file.absolutePath,
                            onPlay = { onSelectPlayback(item) },
                            onShare = { onShare(item) },
                            onSaveCopy = { onSaveCopy(item) },
                            onDelete = { pendingDelete = item }
                        )
                    }
                }

                item {
                    Spacer(modifier = Modifier.height(24.dp))
                }
            }
        }
    }

    pendingDelete?.let { itemToDelete ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Delete exported file?") },
            text = { Text("Remove ${itemToDelete.displayName} from ClearCut Library?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDelete(itemToDelete)
                        pendingDelete = null
                    },
                    modifier = Modifier.testTag("confirm_delete_export_button")
                ) {
                    Text("Delete", color = SignalCrimson)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun ExportItemCard(
    item: ExportedMediaItem,
    isSelectedForPlay: Boolean,
    onPlay: () -> Unit,
    onShare: () -> Unit,
    onSaveCopy: () -> Unit,
    onDelete: () -> Unit
) {
    val dateLabel = remember(item.createdAtMs) {
        SimpleDateFormat("MMM d · HH:mm", Locale.getDefault()).format(Date(item.createdAtMs))
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("export_item_card"),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .border(
                    width = 1.dp,
                    color = if (isSelectedForPlay) CleanEmerald else StudioOutline,
                    shape = RoundedCornerShape(16.dp)
                )
                .padding(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (item.mediaType == MediaType.VIDEO) {
                                CleanEmerald.copy(alpha = 0.14f)
                            } else {
                                SaasIndigo.copy(alpha = 0.18f)
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (item.mediaType == MediaType.VIDEO) {
                            Icons.Filled.VideoFile
                        } else {
                            Icons.Filled.AudioFile
                        },
                        contentDescription = null,
                        tint = if (item.mediaType == MediaType.VIDEO) CleanEmerald else SaasIndigoBright,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = "${TimecodeUtils.formatTimecode(item.durationMs)}  ·  ${TimecodeUtils.formatFileSize(item.sizeBytes)}  ·  $dateLabel",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilledTonalButton(
                    onClick = onPlay,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("export_play_button"),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Preview", maxLines = 1)
                }

                OutlinedButton(
                    onClick = onShare,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("export_share_button"),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Share,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Share", maxLines = 1)
                }

                IconButton(
                    onClick = onSaveCopy,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(StudioSurfaceHigh)
                        .testTag("export_save_copy_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Download,
                        contentDescription = "Save Copy",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }

                IconButton(
                    onClick = onDelete,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(StudioObsidian)
                        .testTag("export_delete_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Delete,
                        contentDescription = "Delete",
                        tint = SignalCrimson
                    )
                }
            }
        }
    }
}
