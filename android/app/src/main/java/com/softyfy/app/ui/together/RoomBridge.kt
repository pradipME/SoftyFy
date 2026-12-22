package com.softyfy.app.ui.together

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import com.softyfy.app.data.room.RoomPlaybackSnapshot
import com.softyfy.app.data.room.RoomSyncRules
import com.softyfy.app.data.room.songs
import com.softyfy.app.data.room.toSong
import com.softyfy.app.ui.player.applyRoomPlayback
import com.softyfy.app.ui.player.fetchQueue
import kotlin.math.abs

/** Connects the service player to the active room: publishes local changes and applies remote ones. */
@Composable
fun RoomBridge(
    vm: RoomViewModel,
    controllerState: MutableState<MediaController?>,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val executor = remember { ContextCompat.getMainExecutor(context) }
    val controller = controllerState.value
    val roomState by vm.state.collectAsState()

    DisposableEffect(lifecycleOwner, vm) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> vm.setAppForeground(true)
                Lifecycle.Event.ON_STOP -> vm.setAppForeground(false)
                else -> Unit
            }
        }
        vm.setAppForeground(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(vm) {
        vm.remoteEvents.collect { event ->
            val player = controllerState.value ?: return@collect
            val playback = event.playback
            val track = playback.track ?: return@collect
            val songs = playback.songs().ifEmpty { listOf(track.toSong()) }
            val index = songs.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
            val positionMs = (RoomSyncRules.expectedPosition(playback, event.serverTimeMs) * 1_000).toLong()

            // Mark first so the player listener does not echo this change back.
            vm.markRemoteApplied(event)
            player.applyRoomPlayback(songs, index, positionMs, playback.playing)
        }
    }

    // PWA room creation publishes the host's current song immediately. Do the
    // same when a newly-created native room has no playback snapshot yet.
    LaunchedEffect(controller, roomState.room?.code, roomState.room?.playback?.version, roomState.memberId) {
        val room = roomState.room ?: return@LaunchedEffect
        if (controller == null || room.playback != null || room.hostId != roomState.memberId) return@LaunchedEffect
        controller.fetchQueue(executor) { snapshot ->
            val song = snapshot.songs.getOrNull(snapshot.currentIndex) ?: return@fetchQueue
            vm.publish(
                RoomPlaybackSnapshot(
                    track = song,
                    queue = snapshot.songs,
                    position = controller.currentPosition / 1_000.0,
                    playing = controller.isPlaying,
                ),
            )
        }
    }

    DisposableEffect(controller, vm) {
        if (controller == null) {
            onDispose { }
        } else {
            var lastSignature = ""
            var lastPosition = -10.0

            val listener = object : Player.Listener {
                override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) = publishLocal()

                override fun onIsPlayingChanged(isPlaying: Boolean) = publishLocal()

                override fun onPositionDiscontinuity(
                    oldPosition: Player.PositionInfo,
                    newPosition: Player.PositionInfo,
                    reason: Int,
                ) = publishLocal()

                private fun publishLocal() {
                    controller.fetchQueue(executor) { snapshot ->
                        val song = snapshot.songs.getOrNull(snapshot.currentIndex) ?: return@fetchQueue
                        val playing = controller.isPlaying
                        val position = controller.currentPosition / 1_000.0
                        val signature = RoomSyncRules.signature(
                            song.id,
                            snapshot.songs.map { it.id },
                            playing,
                        )
                        if (signature == lastSignature && abs(position - lastPosition) < 1.8) return@fetchQueue
                        lastSignature = signature
                        lastPosition = position
                        if (vm.shouldSuppressPublish(song.id, playing, position)) return@fetchQueue
                        vm.publish(RoomPlaybackSnapshot(song, snapshot.songs, position, playing))
                    }
                }
            }

            controller.addListener(listener)
            onDispose { controller.removeListener(listener) }
        }
    }
}
