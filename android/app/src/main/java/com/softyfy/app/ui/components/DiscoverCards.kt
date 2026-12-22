package com.softyfy.app.ui.components

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.softyfy.app.R
import com.softyfy.app.data.api.AlbumRefDto
import com.softyfy.app.data.api.ArtistRefDto
import com.softyfy.app.data.api.PlaylistRefDto
import com.softyfy.app.data.api.firstUrl
import com.softyfy.app.data.model.Song
import com.softyfy.app.ui.navigation.DetailTarget
import com.softyfy.app.ui.theme.SoftyFyColors

data class MediaCardItem(
    val id: String,
    val title: String,
    val subtitle: String? = null,
    val imageUrl: String? = null,
    val target: DetailTarget? = null,
    val circle: Boolean = false,
)

fun artistCard(artist: ArtistRefDto): MediaCardItem? {
    val id = artist.stableId ?: return null
    return MediaCardItem(
        id = id,
        title = artist.displayName,
        subtitle = artist.subscribers?.takeIf { it.isNotBlank() },
        imageUrl = artist.thumbnails.firstUrl(),
        target = DetailTarget.Artist(id, artist.displayName),
        circle = true,
    )
}

fun albumCard(album: AlbumRefDto): MediaCardItem? {
    val id = album.stableId ?: return null
    return MediaCardItem(
        id = id,
        title = album.title,
        subtitle = listOfNotNull(album.type, album.year?.takeIf { it.isNotBlank() })
            .joinToString(" · ")
            .takeIf { it.isNotBlank() },
        imageUrl = album.cover,
        target = DetailTarget.Album(id, album.title),
    )
}

fun playlistCard(playlist: PlaylistRefDto): MediaCardItem? {
    val id = playlist.stableId ?: return null
    return MediaCardItem(
        id = id,
        title = playlist.title,
        imageUrl = playlist.cover,
        target = DetailTarget.Playlist(id, playlist.title),
    )
}

@Composable
fun SongRow(
    song: Song,
    onPlay: () -> Unit,
    modifier: Modifier = Modifier,
    isFavorite: Boolean = false,
    onToggleFavorite: (() -> Unit)? = null,
    isCurrent: Boolean = false,
    isPlaying: Boolean = false,
    isLoading: Boolean = false,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onPlay)
            .padding(horizontal = 4.dp, vertical = 6.dp)
            .then(modifier),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box {
            CoverImage(
                uri = song.coverUrl?.let(Uri::parse),
                size = 46.dp,
                corner = 8.dp,
            )
            if (isCurrent && isLoading) {
                CircularProgressIndicator(
                    color = SoftyFyColors.Accent,
                    strokeWidth = 2.dp,
                    modifier = Modifier.align(Alignment.Center).size(20.dp),
                )
            } else if (isCurrent && isPlaying) {
                EqualizerBars(
                    active = true,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(4.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(SoftyFyColors.Base.copy(alpha = 0.75f))
                        .padding(horizontal = 4.dp, vertical = 3.dp),
                )
            }
        }
        Spacer(modifier = Modifier.width(11.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                song.title,
                color = if (isCurrent) SoftyFyColors.Accent else SoftyFyColors.Fg,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                song.artist,
                color = SoftyFyColors.Muted,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (onToggleFavorite != null) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onToggleFavorite),
                contentAlignment = Alignment.Center,
            ) {
                PwaIcon(
                    if (isFavorite) R.drawable.ic_heart_filled else R.drawable.ic_heart,
                    contentDescription = if (isFavorite) "Remove from liked songs" else "Like song",
                    tint = if (isFavorite) SoftyFyColors.Liked else Color(0xFFA9A5AE),
                    size = 19.dp,
                )
            }
        }
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .clickable(onClick = onPlay),
            contentAlignment = Alignment.Center,
        ) {
            if (isCurrent && isLoading) {
                CircularProgressIndicator(color = SoftyFyColors.Accent, strokeWidth = 2.dp, modifier = Modifier.size(17.dp))
            } else {
                PwaIcon(
                    if (isCurrent && isPlaying) R.drawable.ic_pause else R.drawable.ic_play,
                    contentDescription = if (isCurrent && isPlaying) "Pause" else "Play",
                    tint = if (isCurrent) SoftyFyColors.Accent else SoftyFyColors.Fg,
                    size = 18.dp,
                )
            }
        }
    }
}

@Composable
fun MediaCard(
    item: MediaCardItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .width(145.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
    ) {
        CoverImage(
            uri = item.imageUrl?.let(Uri::parse),
            size = 145.dp,
            corner = 8.dp,
            circle = item.circle,
        )
        Spacer(modifier = Modifier.height(7.dp))
        Text(
            item.title,
            color = SoftyFyColors.Fg,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        item.subtitle?.let { subtitle ->
            Text(
                subtitle,
                color = SoftyFyColors.Muted,
                fontSize = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun HorizontalMediaRow(
    title: String,
    items: List<MediaCardItem>,
    onOpen: (DetailTarget) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) return

    Column(modifier = modifier) {
        SectionHeading(title = title)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            items(items, key = { it.id }) { item ->
                MediaCard(
                    item = item,
                    onClick = { item.target?.let(onOpen) },
                )
            }
        }
    }
}

@Composable
fun HorizontalSongRow(
    songs: List<Song>,
    onPlay: (Int) -> Unit,
    modifier: Modifier = Modifier,
    currentSongId: String? = null,
    isPlaying: Boolean = false,
    loadingSongId: String = "",
    playingSongId: String = "",
) {
    if (songs.isEmpty()) return
    LazyRow(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(13.dp)) {
        itemsIndexed(songs, key = { _, song -> song.videoId.ifBlank { song.id } }) { index, song ->
            val isCurrent = song.id == currentSongId || song.videoId == currentSongId || song.id == loadingSongId || song.videoId == loadingSongId
            val isLoading = song.id == loadingSongId || song.videoId == loadingSongId
            val isActive = song.id == playingSongId || song.videoId == playingSongId || (isCurrent && isPlaying && !isLoading)
            Column(
                modifier = Modifier
                    .width(145.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onPlay(index) },
            ) {
                Box {
                    CoverImage(
                        uri = song.coverUrl?.let(Uri::parse),
                        size = 145.dp,
                        corner = 7.dp,
                    )
                    if (isLoading) {
                        CircularProgressIndicator(color = SoftyFyColors.Accent, strokeWidth = 2.dp, modifier = Modifier.align(Alignment.Center).size(22.dp))
                    } else if (isActive) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(8.dp)
                        ) { EqualizerBars(active = true, color = SoftyFyColors.Accent, sizeScale = 1f) }
                    }
                }
                Spacer(modifier = Modifier.height(7.dp))
                Text(
                    song.title,
                    color = if (isCurrent) SoftyFyColors.Accent else SoftyFyColors.Fg,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    song.artist,
                    color = SoftyFyColors.Muted,
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Start,
                )
            }
        }
    }
}
