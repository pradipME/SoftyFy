package com.softyfy.app.ui.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.session.MediaController
import com.softyfy.app.R
import com.softyfy.app.data.local.PrefsDataStore
import com.softyfy.app.data.local.StreamingQuality
import com.softyfy.app.player.HapticsController
import com.softyfy.app.ui.components.CoverImage
import com.softyfy.app.ui.components.PwaIcon
import com.softyfy.app.ui.theme.SoftyFyColors
import com.softyfy.app.ui.player.playNextTrack
import com.softyfy.app.ui.player.playPreviousTrack
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NowPlayingScreen(
    ui: PlayerUiState,
    controller: MediaController?,
    onCollapse: () -> Unit,
    onOpenQueue: () -> Unit,
    isFavorite: Boolean = false,
    onToggleFavorite: () -> Unit = {},
) {
    val context = LocalContext.current
    val prefs = remember { PrefsDataStore(context) }
    val scope = rememberCoroutineScope()
    val quality = remember { mutableStateOf(StreamingQuality.AUTO) }
    val hapticsEnabled = remember { mutableStateOf(false) }
    val hapticsMode = remember { HapticsController.mode(context) }
    val hapticsSupported = hapticsMode != com.softyfy.app.player.HapticsPolicy.Mode.UNSUPPORTED
    val showOptions = remember { mutableStateOf(false) }
    val density = LocalDensity.current
    val collapseThresholdPx = with(density) { 90.dp.toPx() }
    val trackSwipeThresholdPx = with(density) { 68.dp.toPx() }
    // Direct state follows the finger 1:1 with zero lag; on release an
    // Animatable springs the sheet back (or glides it away) smoothly instead
    // of snapping abruptly.
    val collapsing = remember { mutableStateOf(false) }
    val collapseDragY = remember { mutableFloatStateOf(0f) }
    val collapseReleaseY = remember { Animatable(0f) }
    val trackDragging = remember { mutableStateOf(false) }
    val trackDragX = remember { mutableFloatStateOf(0f) }
    val trackReleaseX = remember { Animatable(0f) }

    fun settleTrackOffset() {
        trackDragging.value = false
        scope.launch {
            trackReleaseX.snapTo(trackDragX.floatValue)
            trackReleaseX.animateTo(
                0f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMedium,
                ),
            )
            trackDragX.floatValue = 0f
        }
    }

    // Horizontal swipe on the artwork/title skips tracks; the seek Slider and
    // control buttons are outside this modifier so they never conflict.
    val horizontalTrackSwipe = Modifier.pointerInput(controller, trackSwipeThresholdPx) {
        var totalDx = 0f
        var fired = false
        detectHorizontalDragGestures(
            onDragStart = {
                totalDx = 0f
                fired = false
                trackDragging.value = true
            },
            onHorizontalDrag = { change, dragAmount ->
                if (fired) return@detectHorizontalDragGestures
                totalDx += dragAmount
                trackDragX.floatValue = (trackDragX.floatValue + dragAmount).coerceIn(-56f, 56f)
                change.consume()
            },
            onDragEnd = {
                settleTrackOffset()
                if (!fired && totalDx <= -trackSwipeThresholdPx) {
                    fired = true
                    controller?.playNextTrack()
                } else if (!fired && totalDx >= trackSwipeThresholdPx) {
                    fired = true
                    controller?.playPreviousTrack()
                }
            },
            onDragCancel = { settleTrackOffset() },
        )
    }

    LaunchedEffect(Unit) {
        prefs.streamingQuality.collect { quality.value = it }
    }
    LaunchedEffect(Unit) {
        prefs.musicHapticsEnabled.collect { hapticsEnabled.value = it }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0A0A0C))
            .background(
                Brush.verticalGradient(
                    listOf(Color(0x17FF4E45), Color(0x00000000), Color(0x00000000)),
                )
            )
            .pointerInput(onCollapse, collapseThresholdPx) {
                var downward = 0f
                var upward = 0f
                detectVerticalDragGestures(
                    onDragStart = {
                        downward = 0f
                        upward = 0f
                        collapsing.value = true
                    },
                    onVerticalDrag = { change, dragAmount ->
                        if (dragAmount > 0f) {
                            downward += dragAmount
                            upward = 0f
                        } else {
                            upward += -dragAmount
                            if (upward > 8f) downward = 0f
                        }
                        collapseDragY.floatValue = downward.coerceIn(0f, 180f)
                        change.consume()
                    },
                    onDragEnd = {
                        collapsing.value = false
                        if (downward >= collapseThresholdPx) {
                            scope.launch {
                                collapseReleaseY.snapTo(collapseDragY.floatValue)
                                collapseReleaseY.animateTo(260f, animationSpec = tween(160))
                                onCollapse()
                            }
                        } else {
                            scope.launch {
                                collapseReleaseY.snapTo(collapseDragY.floatValue)
                                collapseReleaseY.animateTo(
                                    0f,
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioNoBouncy,
                                        stiffness = Spring.StiffnessMedium,
                                    ),
                                )
                                collapseDragY.floatValue = 0f
                            }
                        }
                    },
                    onDragCancel = {
                        collapsing.value = false
                        scope.launch {
                            collapseReleaseY.snapTo(collapseDragY.floatValue)
                            collapseReleaseY.animateTo(
                                0f,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                    stiffness = Spring.StiffnessMedium,
                                ),
                            )
                            collapseDragY.floatValue = 0f
                        }
                    },
                )
            },
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 12.dp)
                .graphicsLayer {
                    val offset = if (collapsing.value) collapseDragY.floatValue else collapseReleaseY.value
                    translationY = offset * 0.28f
                    alpha = 1f - (offset / 520f).coerceIn(0f, 0.28f)
                },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onCollapse),
                    contentAlignment = Alignment.Center,
                ) {
                    PwaIcon(
                        R.drawable.ic_chevron_down,
                        contentDescription = "Close",
                        tint = SoftyFyColors.Muted,
                        size = 22.dp,
                    )
                }
                Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        "NOW PLAYING",
                        color = SoftyFyColors.Fg,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.6.sp,
                    )
                    Text("SoftyFy Mix", color = SoftyFyColors.Muted, fontSize = 11.sp)
                }
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onOpenQueue),
                    contentAlignment = Alignment.Center,
                ) {
                    PwaIcon(
                        R.drawable.ic_queue,
                        contentDescription = "Queue",
                        tint = SoftyFyColors.Fg,
                        size = 21.dp,
                    )
                }
            }

            Spacer(modifier = Modifier.weight(1f))

            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(horizontalTrackSwipe),
                contentAlignment = Alignment.Center,
            ) {
                val artSize = minOf(maxWidth * 0.74f, 330.dp, maxHeight * 0.36f)
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.graphicsLayer {
                        val offset = if (trackDragging.value) trackDragX.floatValue else trackReleaseX.value
                        translationX = offset * 0.45f
                    },
                ) {
                    Box(
                        modifier = Modifier
                            .size(artSize + 16.dp)
                            .border(
                                BorderStroke(1.dp, Color(0x29FF4E45)),
                                RoundedCornerShape(24.dp),
                            ),
                    )
                    CoverImage(
                        uri = ui.artworkUri,
                        size = artSize,
                        corner = 16.dp,
                    )
                }
            }

            // Center artwork between the header and the lower playback block.
            Spacer(modifier = Modifier.weight(1f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .then(horizontalTrackSwipe)
                        .graphicsLayer {
                            val offset = if (trackDragging.value) trackDragX.floatValue else trackReleaseX.value
                            translationX = offset * 0.35f
                        },
                ) {
                    Text(
                        text = ui.title.ifBlank { "Nothing playing" },
                        color = SoftyFyColors.Fg,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.7).sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = ui.artist,
                        color = SoftyFyColors.Muted,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (ui.hasTrack) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    val context = context
                                    val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(android.content.Intent.EXTRA_TEXT, "${ui.title} — ${ui.artist}")
                                    }
                                    context.startActivity(
                                        android.content.Intent.createChooser(intent, "Share song")
                                    )
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            PwaIcon(
                                R.drawable.ic_share,
                                contentDescription = "Share song",
                                tint = Color(0xFFDEDEDE),
                                size = 22.dp,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(onClick = onToggleFavorite),
                            contentAlignment = Alignment.Center,
                        ) {
                            PwaIcon(
                                if (isFavorite) R.drawable.ic_heart_filled else R.drawable.ic_heart,
                                contentDescription = if (isFavorite) "Remove from liked songs" else "Like song",
                                tint = if (isFavorite) SoftyFyColors.Liked else Color(0xFFDEDEDE),
                                size = 23.dp,
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            val duration = ui.durationMs.takeIf { it > 0 } ?: 1L
            Slider(
                value = ui.positionMs.coerceIn(0L, duration).toFloat(),
                onValueChange = { controller?.seekTo(it.toLong()) },
                valueRange = 0f..duration.toFloat(),
                enabled = ui.durationMs > 0,
                colors = SliderDefaults.colors(
                    thumbColor = SoftyFyColors.Accent,
                    activeTrackColor = SoftyFyColors.Accent,
                    inactiveTrackColor = SoftyFyColors.Elevated,
                    disabledThumbColor = SoftyFyColors.Accent,
                    disabledActiveTrackColor = SoftyFyColors.Accent,
                    disabledInactiveTrackColor = SoftyFyColors.Elevated,
                ),
                modifier = Modifier.fillMaxWidth().height(30.dp),
            )
            Row(modifier = Modifier.fillMaxWidth()) {
                Text(formatTime(ui.positionMs), color = SoftyFyColors.Muted, fontSize = 12.sp)
                Spacer(modifier = Modifier.weight(1f))
                Text(formatTime(ui.durationMs), color = SoftyFyColors.Muted, fontSize = 12.sp)
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                NowControlButton(
                    icon = R.drawable.ic_shuffle,
                    label = "Shuffle",
                    active = ui.shuffle,
                    size = 38.dp,
                    onClick = { controller?.toggleShuffle() },
                )
                NowControlButton(
                    icon = R.drawable.ic_skip_back,
                    label = "Previous",
                    size = 44.dp,
                    onClick = { controller?.playPreviousTrack() },
                )
                Row(
                    modifier = Modifier
                        .height(56.dp)
                        .weight(1f, fill = false)
                        .clip(RoundedCornerShape(50))
                        .background(SoftyFyColors.PlaySurface)
                        .clickable {
                            if (ui.isPlaying) controller?.pause() else controller?.play()
                        }
                        .padding(horizontal = 22.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    if (ui.isLoading) {
                        CircularProgressIndicator(color = SoftyFyColors.OnPlaySurface, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                    } else {
                        PwaIcon(
                            if (ui.isPlaying) R.drawable.ic_pause else R.drawable.ic_play,
                            contentDescription = if (ui.isPlaying) "Pause" else "Play",
                            tint = SoftyFyColors.OnPlaySurface,
                            size = 22.dp,
                        )
                    }
                    Spacer(modifier = Modifier.size(8.dp))
                    Text(
                        if (ui.isLoading) "Loading" else if (ui.isPlaying) "Pause" else "Play",
                        color = SoftyFyColors.OnPlaySurface,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                NowControlButton(
                    icon = R.drawable.ic_skip_forward,
                    label = "Next",
                    size = 44.dp,
                    onClick = { controller?.playNextTrack() },
                )
                Box(contentAlignment = Alignment.TopEnd) {
                    NowControlButton(
                        icon = R.drawable.ic_repeat,
                        label = "Repeat",
                        active = ui.repeat != androidx.media3.common.Player.REPEAT_MODE_OFF,
                        size = 38.dp,
                        onClick = { controller?.cycleRepeat() },
                    )
                    if (ui.repeat == androidx.media3.common.Player.REPEAT_MODE_ONE) {
                        Text(
                            "1",
                            color = Color.Black,
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .padding(top = 4.dp, end = 2.dp)
                                .size(12.dp)
                                .clip(CircleShape)
                                .background(SoftyFyColors.Accent),
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                NowToolButton(
                    icon = if (ui.muted) R.drawable.ic_volume_mute else R.drawable.ic_volume,
                    label = if (ui.muted) "Unmute" else "Mute",
                    active = ui.muted,
                    onClick = {
                        if (ui.muted) controller?.setVolume(1f) else controller?.setVolume(0f)
                    },
                )
                NowToolButton(
                    icon = R.drawable.ic_queue,
                    label = "Queue",
                    active = false,
                    onClick = onOpenQueue,
                )
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(SoftyFyColors.PlaySurface)
                        .clickable { showOptions.value = true },
                    contentAlignment = Alignment.Center,
                ) {
                    PwaIcon(
                        R.drawable.ic_more,
                        contentDescription = "Playback options",
                        tint = SoftyFyColors.OnPlaySurface,
                        size = 22.dp,
                    )
                }
            }
        }
    }

    if (showOptions.value) {
        androidx.compose.material3.ModalBottomSheet(
            onDismissRequest = { showOptions.value = false },
            containerColor = Color(0xFF181818),
            contentColor = SoftyFyColors.Fg,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(
                    "Playback options",
                    color = SoftyFyColors.Fg,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(SoftyFyColors.SurfaceAlt)
                        .padding(start = 12.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Music Haptics", color = SoftyFyColors.Fg, fontSize = 13.sp)
                        Text(
                            when (hapticsMode) {
                                com.softyfy.app.player.HapticsPolicy.Mode.AUDIO_COUPLED -> "Vibration follows the music"
                                com.softyfy.app.player.HapticsPolicy.Mode.AUDIO_REACTIVE_FALLBACK -> "Audio-reactive vibration (device has no audio-coupled haptics)"
                                com.softyfy.app.player.HapticsPolicy.Mode.UNSUPPORTED -> "Haptics unavailable on this device"
                            },
                            color = SoftyFyColors.Muted,
                            fontSize = 10.sp,
                        )
                    }
                    Switch(
                        checked = hapticsEnabled.value && hapticsSupported,
                        enabled = hapticsSupported,
                        onCheckedChange = { enabled ->
                            hapticsEnabled.value = enabled
                            scope.launch { prefs.setMusicHapticsEnabled(enabled) }
                        },
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(SoftyFyColors.SurfaceAlt)
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "Streaming quality",
                        color = SoftyFyColors.Fg,
                        fontSize = 13.sp,
                        modifier = Modifier.weight(1f),
                    )
                    listOf(StreamingQuality.AUTO, StreamingQuality.HIGH, StreamingQuality.LOW).forEach { option ->
                        val selected = quality.value == option
                        TextButton(
                            onClick = {
                                quality.value = option
                                scope.launch { prefs.setStreamingQuality(option) }
                            },
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 7.dp, vertical = 0.dp),
                        ) {
                            Text(
                                option.name.lowercase().replaceFirstChar { it.uppercase() },
                                color = if (selected) SoftyFyColors.Accent else Color(0xFF9C9C9C),
                                fontSize = 11.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(SoftyFyColors.SurfaceAlt)
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    PwaIcon(
                        if (ui.muted) R.drawable.ic_volume_mute else R.drawable.ic_volume,
                        contentDescription = "Volume",
                        tint = SoftyFyColors.Fg,
                        size = 20.dp,
                    )
                    androidx.compose.material3.Slider(
                        value = ui.volume,
                        onValueChange = { controller?.setVolume(it) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun NowControlButton(
    icon: Int,
    label: String,
    size: androidx.compose.ui.unit.Dp,
    active: Boolean = false,
    onClick: () -> Unit,
) {
    val large = size >= 44.dp
    Box(
        modifier = Modifier
            .size(size, if (large) 48.dp else 40.dp)
            .clip(if (large) CircleShape else RoundedCornerShape(12.dp))
            .background(
                when {
                    large -> SoftyFyColors.Elevated
                    active -> SoftyFyColors.Accent.copy(alpha = 0.1f)
                    else -> Color.Transparent
                }
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        PwaIcon(
            icon,
            contentDescription = label,
            tint = when {
                active -> SoftyFyColors.Accent
                large -> SoftyFyColors.Fg
                else -> Color(0xFFAAA7B0)
            },
            size = if (large) 21.dp else 19.dp,
        )
    }
}

@Composable
private fun NowToolButton(
    icon: Int,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(46.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(SoftyFyColors.SurfaceAlt)
            .border(
                BorderStroke(1.dp, if (active) SoftyFyColors.Accent else Color(0xFF333333)),
                RoundedCornerShape(12.dp),
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        PwaIcon(
            icon,
            contentDescription = label,
            tint = if (active) SoftyFyColors.Accent else Color(0xFFE6E6E6),
            size = 22.dp,
        )
    }
}
