package com.softyfy.app.ui.library

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.MutableState
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import com.softyfy.app.ui.player.fetchQueue

/** Records each newly played track in the local history (no backend calls). */
@Composable
fun HistoryBridge(
    vm: LibraryViewModel,
    controllerState: MutableState<MediaController?>,
) {
    val context = LocalContext.current
    val executor = ContextCompat.getMainExecutor(context)
    val controller = controllerState.value

    DisposableEffect(controller, vm) {
        if (controller == null) {
            onDispose { }
        } else {
            val listener = object : Player.Listener {
                override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                    val videoId = mediaItem?.mediaId ?: return
                    controller.fetchQueue(executor) { snapshot ->
                        val song = snapshot.songs.getOrNull(snapshot.currentIndex)
                            ?: snapshot.songs.firstOrNull { it.videoId == videoId }
                        if (song != null) vm.recordPlay(song)
                    }
                }
            }
            controller.addListener(listener)
            onDispose { controller.removeListener(listener) }
        }
    }
}
