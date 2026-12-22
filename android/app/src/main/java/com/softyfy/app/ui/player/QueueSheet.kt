package com.softyfy.app.ui.player

import android.content.Context
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import com.softyfy.app.R
import com.softyfy.app.data.model.Song
import com.softyfy.app.ui.components.CoverImage
import com.softyfy.app.ui.components.PwaHeaderAction
import com.softyfy.app.ui.components.PwaIcon
import com.softyfy.app.ui.theme.SoftyFyColors
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@UnstableApi
@Composable
fun QueueSheet(
    controller: MediaController?,
    onDismiss: () -> Unit,
) {
    val context: Context = LocalContext.current
    val snapshot = remember { mutableStateOf<QueueSnapshot?>(null) }
    val executor = remember { ContextCompat.getMainExecutor(context) }

    fun refreshQueue() {
        controller?.fetchQueue(executor) { loaded -> snapshot.value = loaded }
    }

    DisposableEffect(controller) {
        if (controller == null) {
            snapshot.value = null
            onDispose { }
        } else {
            val listener = object : Player.Listener {
                override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                    refreshQueue()
                }
            }
            controller.addListener(listener)
            refreshQueue()
            onDispose { controller.removeListener(listener) }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF161616),
        contentColor = SoftyFyColors.Fg,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 15.dp, vertical = 4.dp)
                .padding(bottom = 20.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Up next",
                    color = SoftyFyColors.Accent,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                PwaHeaderAction(
                    iconRes = R.drawable.ic_close,
                    label = "Close queue",
                    onClick = onDismiss,
                )
            }

            val songs = snapshot.value?.songs.orEmpty()
            val current = snapshot.value?.currentIndex ?: -1

            if (songs.isEmpty()) {
                Text(
                    "No more songs in the queue.",
                    color = SoftyFyColors.Muted,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(vertical = 14.dp),
                )
            } else {
                Text(
                    "Long-press the handle to drag and reorder.",
                    color = SoftyFyColors.Muted,
                    fontSize = 10.sp,
                    modifier = Modifier.padding(bottom = 8.dp),
                )

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    itemsIndexed(songs, key = { index, song -> "${song.id}#$index" }) { index, song ->
                        QueueRow(
                            song = song,
                            index = index,
                            currentIndex = current,
                            songCount = songs.size,
                            onDragTo = { from, to ->
                                controller?.moveQueueItem(from, to)
                                snapshot.value = snapshot.value?.let { it.copy(songs = moveLocal(it.songs, from, to), currentIndex = adjustCurrent(it.currentIndex, from, to)) }
                            },
                            onPlay = {
                                controller?.playAt(index)
                                refreshQueue()
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QueueRow(
    song: Song,
    index: Int,
    currentIndex: Int,
    songCount: Int,
    onDragTo: (Int, Int) -> Unit,
    onPlay: () -> Unit,
) {
    val dragOffset = remember { mutableStateOf(0f) }
    val isCurrent = index == currentIndex

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (isCurrent) SoftyFyColors.Accent.copy(alpha = 0.1f) else Color.Transparent)
            .padding(vertical = 5.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(RoundedCornerShape(8.dp))
                .pointerInput(index, songCount) {
                    detectDragGesturesAfterLongPress(
                        onDragEnd = { dragOffset.value = 0f },
                        onDragCancel = { dragOffset.value = 0f },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            dragOffset.value += dragAmount.y
                            val threshold = 70f
                            if (abs(dragOffset.value) < threshold) return@detectDragGesturesAfterLongPress

                            val to = when {
                                dragOffset.value < 0f -> (index - 1).coerceAtLeast(0)
                                else -> (index + 1).coerceAtMost(songCount - 1)
                            }
                            if (to != index) {
                                dragOffset.value = 0f
                                onDragTo(index, to)
                            }
                        },
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            PwaIcon(R.drawable.ic_drag, tint = SoftyFyColors.Muted, size = 18.dp)
        }

        CoverImage(
            uri = song.coverUrl?.let(Uri::parse),
            size = 38.dp,
            corner = 4.dp,
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                song.title,
                color = if (isCurrent) SoftyFyColors.Accent else SoftyFyColors.Fg,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                song.artist,
                color = SoftyFyColors.Muted,
                fontSize = 9.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .clickable(onClick = onPlay),
            contentAlignment = Alignment.Center,
        ) {
            PwaIcon(
                R.drawable.ic_play,
                contentDescription = if (isCurrent) "Playing" else "Play",
                tint = if (isCurrent) SoftyFyColors.Accent else SoftyFyColors.Fg,
                size = 18.dp,
            )
        }
    }
}

private fun moveLocal(items: List<Song>, from: Int, to: Int): List<Song> {
    if (from == to || from !in items.indices || to !in items.indices) return items
    return items.toMutableList().apply { add(to, removeAt(from)) }.toList()
}

private fun adjustCurrent(current: Int, from: Int, to: Int): Int = when (current) {
    from -> to
    in (from + 1)..to -> current - 1
    in to..(from - 1) -> current + 1
    else -> current
}
