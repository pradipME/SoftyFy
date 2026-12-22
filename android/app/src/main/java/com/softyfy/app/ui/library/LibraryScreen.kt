package com.softyfy.app.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.softyfy.app.data.model.Song
import com.softyfy.app.ui.components.EyebrowText
import com.softyfy.app.ui.components.PwaChip
import com.softyfy.app.ui.components.PwaEmptyState
import com.softyfy.app.ui.components.PwaHeaderAction
import com.softyfy.app.ui.components.PwaIcon
import com.softyfy.app.ui.components.SongRow
import com.softyfy.app.ui.player.playSong
import com.softyfy.app.ui.theme.SoftyFyColors

private val LikedGradient = Brush.linearGradient(
    listOf(Color(0xFFE34C83), Color(0xFF7945CF), Color(0xFF252050)),
)

private enum class LibraryView { Home, Favorites, History }

@Composable
fun LibraryScreen(
    vm: LibraryViewModel,
    controllerState: androidx.compose.runtime.MutableState<MediaController?>,
    currentTrackId: String = "",
    loadingTrackId: String = "",
    isPlaying: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val favorites by vm.favorites.collectAsState()
    val history by vm.history.collectAsState()
    val view = remember { mutableStateOf(LibraryView.Home) }
    val sortKey = remember { mutableStateOf("Title") }
    val ascending = remember { mutableStateOf(true) }

    fun sortedFavorites(): List<Song> {
        val base = when (sortKey.value) {
            "Artist" -> favorites.sortedBy { it.artist.lowercase() }
            "Duration" -> favorites.sortedBy { it.durationSec }
            else -> favorites.sortedBy { it.title.lowercase() }
        }
        return if (ascending.value) base else base.reversed()
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 15.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        when (view.value) {
            LibraryView.Home -> {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        EyebrowText("Your collection")
                        Text(
                            "Your Library",
                            color = SoftyFyColors.Fg,
                            fontSize = 27.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-1.0).sp,
                        )
                        Text(
                            "${favorites.size} liked ${if (favorites.size == 1) "song" else "songs"} saved here.",
                            color = Color(0xFF99A49C),
                            fontSize = 13.sp,
                        )
                    }
                }
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        LibraryTile(
                            title = "Liked Songs",
                            subtitle = "${favorites.size} songs",
                            icon = R.drawable.ic_heart,
                            gradient = LikedGradient,
                            modifier = Modifier.weight(1f),
                            onClick = { view.value = LibraryView.Favorites },
                        )
                        LibraryTile(
                            title = "Recently played",
                            subtitle = "${history.size} songs",
                            icon = R.drawable.ic_history,
                            gradient = Brush.linearGradient(
                                listOf(Color(0xFF2A3540), Color(0xFF192021), Color(0xFF14191A)),
                            ),
                            modifier = Modifier.weight(1f),
                            onClick = { view.value = LibraryView.History },
                        )
                        Box(modifier = Modifier.weight(1f))
                    }
                }
            }

            LibraryView.Favorites -> {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PwaHeaderAction(
                            iconRes = R.drawable.ic_arrow_left,
                            label = "Back to library",
                            onClick = { view.value = LibraryView.Home },
                        )
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
                item {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(220.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(LikedGradient),
                            contentAlignment = Alignment.Center,
                        ) {
                            PwaIcon(
                                R.drawable.ic_heart,
                                tint = Color.White,
                                size = 74.dp,
                            )
                            Text(
                                "Liked Songs",
                                color = Color(0xFFF7EEE0),
                                fontSize = 22.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .fillMaxWidth()
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(Color.Transparent, Color(0xED451309))
                                        )
                                    )
                                    .padding(start = 12.dp, end = 12.dp, top = 30.dp, bottom = 12.dp),
                            )
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            "Liked Songs",
                            color = SoftyFyColors.Fg,
                            fontSize = 32.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = (-1.0).sp,
                        )
                        Text(
                            "Your personal collection",
                            color = SoftyFyColors.Accent,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            "${favorites.size} songs",
                            color = SoftyFyColors.Muted,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(62.dp)
                                    .clip(CircleShape)
                                    .background(SoftyFyColors.Accent)
                                    .clickable(enabled = favorites.isNotEmpty()) {
                                        val list = sortedFavorites()
                                        controllerState.value?.playSong(list[0], list, 0)
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                PwaIcon(R.drawable.ic_play, tint = Color.White, size = 26.dp)
                            }
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(SoftyFyColors.Elevated),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    if (ascending.value) "↑" else "↓",
                                    color = SoftyFyColors.Fg,
                                    fontSize = 20.sp,
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .clickable { ascending.value = !ascending.value },
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                )
                            }
                        }
                    }
                }
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF121212), RoundedCornerShape(12.dp))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        Text("ORDER BY", color = SoftyFyColors.Dim, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                        listOf("Title", "Artist", "Duration").forEach { key ->
                            Box(
                                modifier = Modifier
                                    .height(32.dp)
                                    .clip(CircleShape)
                                    .border(
                                        androidx.compose.foundation.BorderStroke(
                                            1.dp,
                                            if (sortKey.value == key) Color(0x8AFF4E45) else Color(0x1AFFFFFF),
                                        ),
                                        CircleShape,
                                    )
                                    .background(if (sortKey.value == key) Color(0x1AFF4E45) else Color.Transparent)
                                    .clickable { sortKey.value = key }
                                    .padding(horizontal = 12.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    key,
                                    color = if (sortKey.value == key) SoftyFyColors.Accent else SoftyFyColors.Fg,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }
                if (favorites.isEmpty()) {
                    item {
                        PwaEmptyState(
                            title = "No liked songs yet",
                            subtitle = "Tap the heart in the player to save a song here.",
                        )
                    }
                } else {
                    val list = sortedFavorites()
                    list.forEachIndexed { index, song ->
                        item {
                            SongRow(
                                song = song,
                                onPlay = { controllerState.value?.playSong(song, list, index) },
                                isFavorite = true,
                                onToggleFavorite = { vm.toggleFavorite(song) },
                                isCurrent = song.videoId == currentTrackId || song.id == currentTrackId || song.videoId == loadingTrackId,
                                isLoading = song.videoId == loadingTrackId || song.id == loadingTrackId,
                                isPlaying = isPlaying && (song.videoId == currentTrackId || song.id == currentTrackId) && loadingTrackId.isBlank(),
                            )
                        }
                    }
                }
            }

            LibraryView.History -> {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PwaHeaderAction(
                            iconRes = R.drawable.ic_arrow_left,
                            label = "Back to library",
                            onClick = { view.value = LibraryView.Home },
                        )
                        Text(
                            "Recently played",
                            color = SoftyFyColors.Fg,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                if (history.isNotEmpty()) {
                    item {
                        PwaChip(
                            label = "Clear history",
                            selected = false,
                            onClick = { vm.clearHistory() },
                        )
                    }
                    history.forEachIndexed { index, song ->
                        item {
                            SongRow(
                                song = song,
                                onPlay = { controllerState.value?.playSong(song, history, index) },
                                isFavorite = favorites.any { it.id == song.id },
                                onToggleFavorite = { vm.toggleFavorite(song) },
                                isCurrent = song.videoId == currentTrackId || song.id == currentTrackId || song.videoId == loadingTrackId,
                                isLoading = song.videoId == loadingTrackId || song.id == loadingTrackId,
                                isPlaying = isPlaying && (song.videoId == currentTrackId || song.id == currentTrackId) && loadingTrackId.isBlank(),
                            )
                        }
                    }
                } else {
                    item {
                        PwaEmptyState(
                            title = "Nothing played yet",
                            subtitle = "Songs you play will appear here.",
                        )
                    }
                }
            }
        }
        item { Spacer(modifier = Modifier.height(8.dp)) }
    }
}

@Composable
private fun LibraryTile(
    title: String,
    subtitle: String,
    icon: Int,
    gradient: Brush,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(6.dp))
            .background(gradient)
            .clickable(onClick = onClick),
    ) {
        PwaIcon(
            icon,
            tint = Color.White.copy(alpha = 0.88f),
            size = 44.dp,
            modifier = Modifier.align(Alignment.Center),
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xD9000000))))
                .padding(start = 7.dp, end = 7.dp, top = 30.dp, bottom = 7.dp),
        ) {
            Text(
                title,
                color = Color(0xFFFFF8E7),
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                subtitle,
                color = Color(0xFFAAAAAA),
                fontSize = 8.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
