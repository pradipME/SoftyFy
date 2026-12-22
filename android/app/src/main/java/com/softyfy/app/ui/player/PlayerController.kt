package com.softyfy.app.ui.player

import android.content.ComponentName
import android.os.Bundle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionToken
import com.softyfy.app.data.api.ApiClient
import com.softyfy.app.data.model.Song
import com.softyfy.app.player.PlaybackService
import com.softyfy.app.player.QueueManager
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import java.util.concurrent.Executor

data class QueueSnapshot(
    val songs: List<Song> = emptyList(),
    val currentIndex: Int = -1,
    val shuffle: Boolean = false,
    val repeat: QueueManager.RepeatMode = QueueManager.RepeatMode.OFF,
)

@UnstableApi
@Composable
fun rememberMediaController(): MutableState<MediaController?> {
    val context = LocalContext.current
    val controller = remember { mutableStateOf<MediaController?>(null) }

    DisposableEffect(context) {
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()

        future.addListener(
            { controller.value = runCatching { future.get() }.getOrNull() },
            ContextCompat.getMainExecutor(context),
        )

        onDispose {
            controller.value = null
            MediaController.releaseFuture(future)
        }
    }

    return controller
}

@UnstableApi
fun MediaController.playSong(song: Song, queue: List<Song>, startIndex: Int, recommendationQueue: Boolean = false) {
    val args = Bundle().apply {
        putString(PlaybackService.EXTRA_VIDEO_ID, song.videoId)
        putString(PlaybackService.EXTRA_QUEUE_JSON, ApiClient.json.encodeToString(queue))
        putInt(PlaybackService.EXTRA_START_INDEX, startIndex)
        putBoolean(PlaybackService.EXTRA_RECOMMENDATION_QUEUE, recommendationQueue)
    }
    sendCustomCommand(
        SessionCommand(PlaybackService.COMMAND_PLAY_SONG, Bundle()),
        args,
    )
}

@UnstableApi
fun MediaController.toggleShuffle() {
    sendCustomCommand(
        SessionCommand(PlaybackService.COMMAND_TOGGLE_SHUFFLE, Bundle()),
        Bundle(),
    )
}

@UnstableApi
fun MediaController.cycleRepeat() {
    sendCustomCommand(
        SessionCommand(PlaybackService.COMMAND_CYCLE_REPEAT, Bundle()),
        Bundle(),
    )
}

@UnstableApi
fun MediaController.playNextTrack() {
    sendCustomCommand(SessionCommand(PlaybackService.COMMAND_NEXT_TRACK, Bundle()), Bundle())
}

@UnstableApi
fun MediaController.playPreviousTrack() {
    sendCustomCommand(SessionCommand(PlaybackService.COMMAND_PREVIOUS_TRACK, Bundle()), Bundle())
}

@UnstableApi
fun MediaController.moveQueueItem(from: Int, to: Int) {
    sendCustomCommand(
        SessionCommand(PlaybackService.COMMAND_MOVE_QUEUE, Bundle()),
        Bundle().apply {
            putInt(PlaybackService.EXTRA_FROM_INDEX, from)
            putInt(PlaybackService.EXTRA_TO_INDEX, to)
        },
    )
}

@UnstableApi
fun MediaController.playAt(index: Int) {
    sendCustomCommand(
        SessionCommand(PlaybackService.COMMAND_PLAY_AT, Bundle()),
        Bundle().apply { putInt(PlaybackService.EXTRA_INDEX, index) },
    )
}

@UnstableApi
fun MediaController.applyRoomPlayback(
    queue: List<Song>,
    startIndex: Int,
    positionMs: Long,
    playing: Boolean,
) {
    val args = Bundle().apply {
        putString(PlaybackService.EXTRA_QUEUE_JSON, ApiClient.json.encodeToString(queue))
        putInt(PlaybackService.EXTRA_START_INDEX, startIndex)
        putLong(PlaybackService.EXTRA_POSITION_MS, positionMs)
        putBoolean(PlaybackService.EXTRA_PLAYING, playing)
    }
    sendCustomCommand(
        SessionCommand(PlaybackService.COMMAND_APPLY_ROOM_PLAYBACK, Bundle()),
        args,
    )
}

@UnstableApi
fun MediaController.fetchQueue(
    executor: Executor,
    onResult: (QueueSnapshot) -> Unit,
) {
    val future = sendCustomCommand(
        SessionCommand(PlaybackService.COMMAND_GET_QUEUE, Bundle()),
        Bundle(),
    )
    future.addListener(
        {
            val extras = runCatching { future.get() }.getOrNull()?.extras ?: Bundle()
            val songs = runCatching {
                ApiClient.json.decodeFromString<List<Song>>(
                    extras.getString(PlaybackService.EXTRA_QUEUE_JSON).orEmpty(),
                )
            }.getOrDefault(emptyList())
            val repeat = QueueManager.RepeatMode.entries.getOrElse(
                extras.getInt(PlaybackService.EXTRA_REPEAT, 0),
            ) { QueueManager.RepeatMode.OFF }

            onResult(
                QueueSnapshot(
                    songs = songs,
                    currentIndex = extras.getInt(PlaybackService.EXTRA_START_INDEX, -1),
                    shuffle = extras.getBoolean(PlaybackService.EXTRA_SHUFFLE, false),
                    repeat = repeat,
                ),
            )
        },
        executor,
    )
}
