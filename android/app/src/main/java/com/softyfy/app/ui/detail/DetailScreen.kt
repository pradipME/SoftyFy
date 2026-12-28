package com.softyfy.app.ui.detail

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import com.softyfy.app.data.repository.MusicRepository
import com.softyfy.app.ui.components.CoverImage
import com.softyfy.app.ui.components.EyebrowText
import com.softyfy.app.ui.components.HorizontalMediaRow
import com.softyfy.app.ui.components.MediaCardItem
import com.softyfy.app.ui.components.PwaHeaderAction
import com.softyfy.app.ui.components.PwaIcon
import com.softyfy.app.ui.components.SongRow
import com.softyfy.app.ui.components.DetailLoadingSkeleton
import com.softyfy.app.ui.components.albumCard
import com.softyfy.app.ui.components.artistCard
import com.softyfy.app.ui.navigation.DetailTarget
import com.softyfy.app.ui.player.playSong
import com.softyfy.app.ui.theme.SoftyFyColors
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch

private data class DetailSection(
    val title: String,
    val items: List<MediaCardItem>,
)

private data class DetailUi(
    val title: String,
    val subtitle: String? = null,
    val cover: String? = null,
    val tracks: List<Song> = emptyList(),
    val sections: List<DetailSection> = emptyList(),
    val description: String? = null,
    val albumBrowseIds: List<String> = emptyList(),
)

@Composable
fun DetailScreen(
    target: DetailTarget,
    controllerState: androidx.compose.runtime.MutableState<MediaController?>,
    onClose: () -> Unit,
    onOpenDetail: (DetailTarget) -> Unit,
    currentTrackId: String = "",
    loadingTrackId: String = "",
    isPlaying: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val repository = remember { MusicRepository() }
    val scope = rememberCoroutineScope()
    val detail = remember { mutableStateOf<DetailUi?>(null) }
    val error = remember { mutableStateOf<String?>(null) }
    val loading = remember { mutableStateOf(true) }

    LaunchedEffect(target) {
        loading.value = true
        error.value = null
        runCatching {
            when (target) {
                is DetailTarget.Artist -> {
                    val artist = repository.artist(target.browseId)
                    DetailUi(
                        title = artist.name,
                        subtitle = listOfNotNull(
                            "Artist",
                            artist.subscribers?.takeIf { it.isNotBlank() },
                        ).joinToString(" · "),
                        cover = artist.cover,
                        tracks = artist.topSongs.map(Song::from),
                        sections = listOf(
                            DetailSection(
                                "Albums",
                                artist.albums.mapNotNull(::albumCard),
                            ),
                            DetailSection(
                                "Singles",
                                artist.singles.mapNotNull(::albumCard),
                            ),
                            DetailSection(
                                "Related artists",
                                artist.relatedArtists.mapNotNull(::artistCard),
                            ),
                        ).filter { it.items.isNotEmpty() },
                        albumBrowseIds = artist.albums.mapNotNull { it.browseId }.distinct(),
                        description = artist.description?.takeIf { it.isNotBlank() },
                    )
                }

                is DetailTarget.Album -> {
                    val album = repository.album(target.browseId)
                    DetailUi(
                        title = album.title,
                        subtitle = listOfNotNull(
                            album.artistText,
                            album.year?.takeIf { it.isNotBlank() },
                            album.type?.takeIf { it.isNotBlank() },
                        ).joinToString(" · "),
                        cover = album.cover,
                        tracks = album.tracks.map(Song::from),
                        description = album.description?.takeIf { it.isNotBlank() },
                    )
                }

                is DetailTarget.Playlist -> {
                    val playlist = repository.playlist(target.browseId)
                    DetailUi(
                        title = playlist.title,
                        subtitle = listOfNotNull(
                            "Playlist",
                            playlist.duration?.takeIf { it.isNotBlank() },
                        ).joinToString(" · "),
                        cover = playlist.cover,
                        tracks = playlist.tracks.map(Song::from),
                        description = playlist.description?.takeIf { it.isNotBlank() },
                    )
                }
            }
        }.onSuccess { detail.value = it }
            .onFailure { error.value = it.message ?: "Could not load details" }
        loading.value = false
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 15.dp, vertical = 6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PwaHeaderAction(
                iconRes = R.drawable.ic_arrow_left,
                label = "Back",
                onClick = onClose,
            )
            EyebrowText(
                if (target is DetailTarget.Artist) "Artist profile" else target.label,
                modifier = Modifier.weight(1f),
            )
        }

        when {
            loading.value -> DetailLoadingSkeleton()
            error.value != null -> Text(
                error.value.orEmpty(),
                color = Color(0xFFFF8C91),
                fontSize = 12.sp,
                modifier = Modifier.padding(top = 16.dp),
            )
            detail.value != null -> {
                val data = requireNotNull(detail.value)
                val isArtist = target is DetailTarget.Artist

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(19.dp))
                                .background(
                                    Brush.linearGradient(
                                        listOf(Color(0xFF242029), Color(0xFF17181E), Color(0xFF161A1C))
                                    )
                                )
                                .border(BorderStroke(1.dp, Color(0x17FFFFFF)), RoundedCornerShape(19.dp))
                                .padding(14.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(13.dp),
                            ) {
                                CoverImage(
                                    uri = data.cover?.let(Uri::parse),
                                    size = 92.dp,
                                    corner = 12.dp,
                                    circle = isArtist,
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    EyebrowText(if (isArtist) "Artist" else (target as DetailTarget).label)
                                    Text(
                                        data.title,
                                        color = SoftyFyColors.Fg,
                                        fontSize = 22.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = (-0.6).sp,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    data.subtitle?.let { subtitle ->
                                        Text(
                                            subtitle,
                                            color = SoftyFyColors.Muted,
                                            fontSize = 11.sp,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.padding(top = 4.dp),
                                        )
                                    }
                                }
                            }
                            data.description?.let { description ->
                                Text(
                                    description,
                                    color = Color(0xFFB4AEB8),
                                    fontSize = 11.sp,
                                    lineHeight = 16.sp,
                                    maxLines = 4,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(top = 12.dp),
                                )
                            }
                            if (data.tracks.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(14.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(
                                        modifier = Modifier
                                            .height(36.dp)
                                            .clip(CircleShape)
                                            .background(SoftyFyColors.Accent)
                                            .clickable {
                                                scope.launch {
                                                    val albumTracks = if (isArtist) kotlinx.coroutines.coroutineScope {
                                                        data.albumBrowseIds.map { id -> async {
                                                            runCatching { repository.album(id).tracks.map(Song::from) }.getOrDefault(emptyList())
                                                        } }.awaitAll().flatten()
                                                    } else emptyList()
                                                    val queue = (data.tracks + albumTracks).distinctBy { it.videoId }
                                                    controllerState.value?.playSong(queue.first(), queue, 0)
                                                }
                                            }
                                            .padding(horizontal = 14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        PwaIcon(R.drawable.ic_play, tint = Color.White, size = 16.dp)
                                        Text(
                                            "Play all tracks",
                                            color = Color.White,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                    Row(
                                        modifier = Modifier
                                            .height(36.dp)
                                            .clip(CircleShape)
                                            .border(BorderStroke(1.dp, Color(0x1AFFFFFF)), CircleShape)
                                            .background(Color(0xFF141416))
                                            .clickable {
                                                val shuffled = data.tracks.shuffled()
                                                if (shuffled.isEmpty()) return@clickable
                                                controllerState.value?.playSong(
                                                    shuffled.first(),
                                                    shuffled,
                                                    0,
                                                )
                                            }
                                            .padding(horizontal = 14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        PwaIcon(R.drawable.ic_shuffle, tint = SoftyFyColors.Fg, size = 16.dp)
                                        Text(
                                            "Shuffle",
                                            color = SoftyFyColors.Fg,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (data.tracks.isNotEmpty()) {
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    if (isArtist) "Top Songs" else "All tracks",
                                    color = SoftyFyColors.Fg,
                                    fontSize = 23.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = (-0.7).sp,
                                )
                                Text(
                                    "${data.tracks.size} songs",
                                    color = SoftyFyColors.Muted,
                                    fontSize = 10.sp,
                                )
                            }
                        }
                        data.tracks.forEachIndexed { index, song ->
                            item {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (index % 2 == 0) Color(0x08FFFFFF) else Color.Transparent),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 8.dp, end = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            "${index + 1}",
                                            color = SoftyFyColors.Muted,
                                            fontSize = 11.sp,
                                            modifier = Modifier.width(24.dp),
                                        )
                                        SongRow(
                                            song = song,
                                            onPlay = {
                                                controllerState.value?.playSong(
                                                    song,
                                                    data.tracks,
                                                    index,
                                                    recommendationQueue = isArtist,
                                                )
                                            },
                                            isCurrent = song.videoId == currentTrackId || song.id == currentTrackId || song.videoId == loadingTrackId,
                                            isLoading = song.videoId == loadingTrackId || song.id == loadingTrackId,
                                            isPlaying = isPlaying && (song.videoId == currentTrackId || song.id == currentTrackId) && loadingTrackId.isBlank(),
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    data.sections.forEach { section ->
                        item {
                            HorizontalMediaRow(
                                title = section.title,
                                items = section.items,
                                onOpen = onOpenDetail,
                            )
                        }
                    }
                    item { Spacer(modifier = Modifier.height(12.dp)) }
                }
            }
        }
    }
}
