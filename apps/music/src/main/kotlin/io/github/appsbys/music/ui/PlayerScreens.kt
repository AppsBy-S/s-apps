package io.github.appsbys.music.ui

import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import io.github.appsbys.music.R
import io.github.appsbys.music.data.Song

// ---------- Mini player (above the navigation bar) ----------

@Composable
fun MiniPlayer(
    state: PlayerState,
    song: Song?,
    positionMs: Long,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit,
    onOpen: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onOpen),
    ) {
        Column {
            LinearProgressIndicator(
                progress = { if (state.durationMs > 0) (positionMs.toFloat() / state.durationMs).coerceIn(0f, 1f) else 0f },
                trackColor = Color.Transparent,
                modifier = Modifier.fillMaxWidth().height(2.dp),
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            ) {
                AlbumArt(song?.albumId, Modifier.size(44.dp), corner = 6.dp)
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(
                        state.title.ifEmpty { song?.title ?: stringResource(R.string.nothing_playing) },
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        state.artist.ifEmpty { song?.artist.orEmpty() },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(onClick = onTogglePlay) {
                    Icon(
                        if (state.isPlaying) MusicIcons.Pause else MusicIcons.Play,
                        contentDescription = stringResource(if (state.isPlaying) R.string.action_pause else R.string.action_play),
                    )
                }
                IconButton(onClick = onNext) {
                    Icon(MusicIcons.Next, contentDescription = stringResource(R.string.action_next))
                }
            }
        }
    }
}

// ---------- Now playing (full screen) ----------

@Composable
fun NowPlayingScreen(
    state: PlayerState,
    song: Song?,
    positionMs: Long,
    player: PlayerViewModel,
    onCollapse: () -> Unit,
    onOpenQueue: () -> Unit,
) {
    Surface(Modifier.fillMaxSize()) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 24.dp, vertical = 8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                IconButton(onClick = onCollapse) {
                    Icon(MusicIcons.Collapse, contentDescription = stringResource(R.string.collapse))
                }
                Text(
                    stringResource(R.string.now_playing),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                )
                IconButton(onClick = onOpenQueue) {
                    Icon(MusicIcons.Queue, contentDescription = stringResource(R.string.queue))
                }
            }

            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                AlbumArt(
                    song?.albumId,
                    Modifier.widthIn(max = 480.dp).fillMaxWidth().aspectRatio(1f),
                    size = ArtSize.Large,
                    corner = 24.dp,
                )
            }

            Text(
                state.title.ifEmpty { song?.title ?: stringResource(R.string.nothing_playing) },
                style = MaterialTheme.typography.headlineSmall,
                maxLines = 1,
                modifier = Modifier.fillMaxWidth().basicMarquee(),
            )
            Text(
                state.artist.ifEmpty { song?.artist.orEmpty() },
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            )

            SeekBar(
                positionMs = positionMs,
                durationMs = state.durationMs,
                onSeek = player::seekTo,
                modifier = Modifier.padding(top = 16.dp),
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 24.dp),
            ) {
                ToggleIcon(
                    icon = MusicIcons.Shuffle,
                    active = state.shuffle,
                    description = stringResource(R.string.action_shuffle),
                    onClick = player::toggleShuffle,
                )
                IconButton(onClick = player::previous, modifier = Modifier.size(56.dp)) {
                    Icon(
                        MusicIcons.Previous,
                        contentDescription = stringResource(R.string.action_previous),
                        modifier = Modifier.size(36.dp),
                    )
                }
                FilledIconButton(
                    onClick = player::togglePlay,
                    modifier = Modifier.size(76.dp),
                    colors = IconButtonDefaults.filledIconButtonColors(),
                ) {
                    Icon(
                        if (state.isPlaying) MusicIcons.Pause else MusicIcons.Play,
                        contentDescription = stringResource(if (state.isPlaying) R.string.action_pause else R.string.action_play),
                        modifier = Modifier.size(40.dp),
                    )
                }
                IconButton(onClick = player::next, modifier = Modifier.size(56.dp)) {
                    Icon(
                        MusicIcons.Next,
                        contentDescription = stringResource(R.string.action_next),
                        modifier = Modifier.size(36.dp),
                    )
                }
                ToggleIcon(
                    icon = if (state.repeatMode == Player.REPEAT_MODE_ONE) MusicIcons.RepeatOne else MusicIcons.Repeat,
                    active = state.repeatMode != Player.REPEAT_MODE_OFF,
                    description = stringResource(
                        when (state.repeatMode) {
                            Player.REPEAT_MODE_ALL -> R.string.action_repeat_all
                            Player.REPEAT_MODE_ONE -> R.string.action_repeat_one
                            else -> R.string.action_repeat_off
                        },
                    ),
                    onClick = player::cycleRepeat,
                )
            }
        }
    }
}

@Composable
private fun SeekBar(positionMs: Long, durationMs: Long, onSeek: (Long) -> Unit, modifier: Modifier = Modifier) {
    // While dragging, show the finger's position instead of the player's.
    var dragging by remember { mutableStateOf<Float?>(null) }
    val max = durationMs.coerceAtLeast(1L).toFloat()
    val value = (dragging ?: positionMs.toFloat()).coerceIn(0f, max)
    Column(modifier.fillMaxWidth()) {
        Slider(
            value = value,
            valueRange = 0f..max,
            enabled = durationMs > 0,
            onValueChange = { dragging = it },
            onValueChangeFinished = {
                dragging?.let { onSeek(it.toLong()) }
                dragging = null
            },
        )
        Row(Modifier.fillMaxWidth()) {
            Text(
                formatDuration(value.toLong()),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.weight(1f))
            Text(
                formatDuration(durationMs),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ToggleIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    active: Boolean,
    description: String,
    onClick: () -> Unit,
) {
    IconButton(onClick = onClick) {
        Icon(
            icon,
            contentDescription = description,
            tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
        )
    }
}

// ---------- Queue ----------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QueueScreen(
    state: PlayerState,
    songsById: Map<Long, Song>,
    player: PlayerViewModel,
    onClose: () -> Unit,
) {
    val listState = rememberLazyListState()
    LaunchedEffect(Unit) {
        if (state.currentIndex > 0) listState.scrollToItem(state.currentIndex)
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.queue)) },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(MusicIcons.Back, contentDescription = stringResource(R.string.back))
                    }
                },
            )
        },
    ) { padding ->
        if (state.queue.isEmpty()) {
            EmptyState(stringResource(R.string.queue_empty), Modifier.padding(padding))
            return@Scaffold
        }
        LazyColumn(state = listState, contentPadding = padding, modifier = Modifier.fillMaxSize()) {
            itemsIndexed(state.queue) { index, entry ->
                val song = entry.songId?.let { songsById[it] }
                val current = index == state.currentIndex
                ListItem(
                    headlineContent = {
                        Text(
                            entry.title.ifEmpty { song?.title.orEmpty() },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = if (current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        )
                    },
                    supportingContent = {
                        Text(entry.artist.ifEmpty { song?.artist.orEmpty() }, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    },
                    leadingContent = { AlbumArt(song?.albumId, Modifier.size(48.dp)) },
                    trailingContent = {
                        if (!current) {
                            IconButton(onClick = { player.removeFromQueue(index) }) {
                                Icon(MusicIcons.Close, contentDescription = stringResource(R.string.remove_from_queue))
                            }
                        }
                    },
                    colors = if (current) {
                        ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
                    } else {
                        ListItemDefaults.colors()
                    },
                    modifier = Modifier.clickable { player.skipToQueueItem(index) },
                )
            }
        }
    }
}
