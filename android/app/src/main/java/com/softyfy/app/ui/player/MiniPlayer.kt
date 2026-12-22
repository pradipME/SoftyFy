package com.softyfy.app.ui.player

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.session.MediaController
import com.softyfy.app.R
import com.softyfy.app.ui.components.CoverImage
import com.softyfy.app.ui.components.PwaIcon
import com.softyfy.app.ui.theme.SoftyFyColors
import com.softyfy.app.ui.player.playNextTrack
import androidx.compose.material3.Text
import androidx.compose.material3.CircularProgressIndicator

@Composable
fun MiniPlayer(
    ui: PlayerUiState,
    controller: MediaController?,
    onExpand: () -> Unit,
    isFavorite: Boolean = false,
    onToggleFavorite: () -> Unit = {},
) {
    if (!ui.hasTrack) return

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(
                Brush.linearGradient(
                    listOf(
                        SoftyFyColors.MiniStart,
                        SoftyFyColors.MiniMid,
                        SoftyFyColors.MiniEnd,
                    )
                )
            )
            .border(BorderStroke(1.dp, Color(0x20FFFFFF)), RoundedCornerShape(18.dp)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 7.dp, end = 10.dp, top = 7.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clickable(onClick = onExpand)
                    .padding(end = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CoverImage(
                    uri = ui.artworkUri,
                    size = 46.dp,
                    corner = 10.dp,
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        ui.title,
                        color = Color(0xFFF5F4F7),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.1).sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        ui.artist,
                        color = Color(0xFFAAA7B0),
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 34.dp, height = 38.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { controller?.playNextTrack() },
                    contentAlignment = Alignment.Center,
                ) {
                    PwaIcon(R.drawable.ic_skip_forward, contentDescription = "Next", tint = Color(0xFFD6D3DC), size = 20.dp)
                }
                Box(
                    modifier = Modifier
                        .size(width = 30.dp, height = 38.dp)
                        .clickable(onClick = onToggleFavorite),
                    contentAlignment = Alignment.Center,
                ) {
                    PwaIcon(
                        if (isFavorite) R.drawable.ic_heart_filled else R.drawable.ic_heart,
                        contentDescription = if (isFavorite) "Remove from liked songs" else "Like song",
                        tint = if (isFavorite) SoftyFyColors.Liked else Color(0xFFD6D3DC),
                        size = 19.dp,
                    )
                }
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(SoftyFyColors.Accent)
                        .clickable {
                            if (ui.isPlaying) controller?.pause() else controller?.play()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    if (ui.isLoading) {
                        CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(19.dp))
                    } else {
                        PwaIcon(
                            if (ui.isPlaying) R.drawable.ic_pause else R.drawable.ic_play,
                            contentDescription = if (ui.isPlaying) "Pause" else "Play",
                            tint = Color.White,
                            size = 18.dp,
                        )
                    }
                }
            }
        }

        val duration = ui.durationMs
        val progress = if (duration > 0) (ui.positionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f) else 0f
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 0.dp)
                .height(3.dp)
                .clip(RoundedCornerShape(50))
                .background(Color(0x1CFFFFFF)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(progress)
                    .height(3.dp)
                    .background(
                        Brush.horizontalGradient(listOf(Color(0xFFFF7185), Color(0xFFFF3F67)))
                    ),
            )
        }
        Spacer(modifier = Modifier.height(3.dp))
    }
}
