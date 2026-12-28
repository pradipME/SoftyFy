package com.softyfy.app.ui.player

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.media3.common.C
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import kotlinx.coroutines.delay
import com.softyfy.app.data.model.Song
import com.softyfy.app.player.QueueManager

object PlayerQueueModeUi {
    var shuffle by mutableStateOf(false)
    var repeat by mutableStateOf(androidx.media3.common.Player.REPEAT_MODE_OFF)
    fun update(shuffleEnabled: Boolean, mode: QueueManager.RepeatMode) {
        shuffle = shuffleEnabled
        repeat = when (mode) {
            QueueManager.RepeatMode.OFF -> androidx.media3.common.Player.REPEAT_MODE_OFF
            QueueManager.RepeatMode.ALL -> androidx.media3.common.Player.REPEAT_MODE_ALL
            QueueManager.RepeatMode.ONE -> androidx.media3.common.Player.REPEAT_MODE_ONE
        }
    }
}

object PendingPlayerSelection {
    var song by mutableStateOf<Song?>(null)
}

data class PlayerUiState(
    val mediaId: String = "",
    val title: String = "",
    val artist: String = "",
    val artworkUri: Uri? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val hasTrack: Boolean = false,
    val shuffle: Boolean = false,
    val repeat: Int = Player.REPEAT_MODE_OFF,
    val muted: Boolean = false,
    val volume: Float = 1f,
    val isLoading: Boolean = false,
)

@Composable
fun rememberPlayerUi(controllerState: MutableState<MediaController?>): PlayerUiState {
    val controller = controllerState.value
    val ui = remember { mutableStateOf(PlayerUiState()) }
    // The service keeps repeat/shuffle in QueueManager (ExoPlayer holds one
    // item), so its repeatMode never changes and Player.Listener would never
    // fire for repeat taps. Observe the service's mode state directly.
    val modeShuffle = PlayerQueueModeUi.shuffle
    val modeRepeat = PlayerQueueModeUi.repeat

    LaunchedEffect(controller, modeShuffle, modeRepeat) {
        ui.value = ui.value.copy(
            shuffle = modeShuffle || controller?.shuffleModeEnabled ?: false,
            repeat = modeRepeat,
        )
    }

    DisposableEffect(controller) {
        if (controller == null) {
            ui.value = PlayerUiState()
            onDispose { }
        } else {
            fun sync() {
                val item = controller.currentMediaItem
                val metadata: MediaMetadata = item?.mediaMetadata ?: controller.mediaMetadata
                ui.value = PlayerUiState(
                    mediaId = controller.currentMediaItem?.mediaId.orEmpty(),
                    title = metadata.title?.toString().orEmpty(),
                    artist = metadata.artist?.toString().orEmpty(),
                    artworkUri = metadata.artworkUri,
                    isPlaying = controller.isPlaying,
                    positionMs = controller.currentPosition,
                    durationMs = controller.duration.takeIf { it != C.TIME_UNSET } ?: 0L,
                    // The queue item can exist briefly before metadata callbacks finish.
                    // Keep the MiniPlayer mounted for album/search selections during that gap.
                    hasTrack = item != null || !metadata.title?.toString().isNullOrBlank(),
                    shuffle = PlayerQueueModeUi.shuffle || controller.shuffleModeEnabled,
                    repeat = PlayerQueueModeUi.repeat,
                    muted = controller.volume == 0f,
                    volume = controller.volume.coerceIn(0f, 1f),
                    isLoading = controller.playbackState == Player.STATE_BUFFERING,
                )
            }

            val listener = object : Player.Listener {
                override fun onIsPlayingChanged(isPlaying: Boolean) = sync()
                override fun onMediaMetadataChanged(mediaMetadata: MediaMetadata) = sync()
                override fun onPlaybackStateChanged(playbackState: Int) = sync()
                override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) = sync()
                override fun onRepeatModeChanged(repeatMode: Int) = sync()
                override fun onVolumeChanged(volume: Float) = sync()
            }

            controller.addListener(listener)
            sync()
            onDispose { controller.removeListener(listener) }
        }
    }

    LaunchedEffect(controller, ui.value.isPlaying) {
        while (ui.value.isPlaying) {
            delay(500)
            ui.value = ui.value.copy(positionMs = controller?.currentPosition ?: 0L)
        }
    }

    val pending = PendingPlayerSelection.song
    return if (pending == null) ui.value else ui.value.copy(
        mediaId = pending.videoId,
        title = pending.title,
        artist = pending.artist,
        artworkUri = pending.coverUrl?.let(Uri::parse),
        hasTrack = true,
        isLoading = true,
        isPlaying = false,
    )
}

fun formatTime(ms: Long): String {
    if (ms <= 0) return "0:00"
    val totalSeconds = ms / 1000
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "$minutes:${seconds.toString().padStart(2, '0')}"
}
