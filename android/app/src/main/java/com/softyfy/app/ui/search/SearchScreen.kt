package com.softyfy.app.ui.search

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.session.MediaController
import com.softyfy.app.R
import com.softyfy.app.data.api.SearchAllDto
import com.softyfy.app.data.model.Song
import com.softyfy.app.data.repository.MusicRepository
import com.softyfy.app.ui.components.HorizontalMediaRow
import com.softyfy.app.ui.components.MetroChip
import com.softyfy.app.ui.components.MetroEmptyState
import com.softyfy.app.ui.components.MetroQuickItem
import com.softyfy.app.ui.components.MetroSearchField
import com.softyfy.app.ui.components.MetroSectionHeading
import com.softyfy.app.ui.components.PwaIcon
import com.softyfy.app.ui.components.SongRow
import com.softyfy.app.ui.components.SongListSkeleton
import com.softyfy.app.ui.components.albumCard
import com.softyfy.app.ui.components.artistCard
import com.softyfy.app.ui.components.playlistCard
import com.softyfy.app.ui.navigation.DetailTarget
import com.softyfy.app.ui.player.playSong
import com.softyfy.app.ui.theme.SoftyFyColors
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.serialization.json.Json

private data class MoodCard(
    val title: String,
    val detail: String,
    val icon: Int,
    val query: String,
    val start: Color,
    val end: Color,
)

private val MOODS = listOf(
    MoodCard(
        "Bollywood", "Big screen energy", R.drawable.ic_fire,
        "bollywood trending songs",
        Color(0xFF49272A), Color(0xFF241A22),
    ),
    MoodCard(
        "Hip-hop", "Bars on repeat", R.drawable.ic_music,
        "punjabi dhh hits",
        Color(0xFF342641), Color(0xFF1E1B25),
    ),
    MoodCard(
        "Indie", "A little offbeat", R.drawable.ic_trending,
        "indie hindi songs",
        Color(0xFF1F3C37), Color(0xFF191F25),
    ),
    MoodCard(
        "Punjabi", "Turn it all the way up", R.drawable.ic_music,
        "punjabi pop hits 2026",
        Color(0xFF25324B), Color(0xFF1B1D28),
    ),
)

@Composable
fun SearchScreen(
    controllerState: MutableState<MediaController?>,
    onOpenDetail: (DetailTarget) -> Unit,
    currentTrackId: String = "",
    loadingTrackId: String = "",
    isPlaying: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val repository = remember { MusicRepository() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val prefs = remember(context) { context.getSharedPreferences("softyfy_search", android.content.Context.MODE_PRIVATE) }

    val query = remember { mutableStateOf(TextFieldValue("")) }
    val results = remember { mutableStateOf<SearchAllDto?>(null) }
    val error = remember { mutableStateOf<String?>(null) }
    val loading = remember { mutableStateOf(false) }
    val requestGeneration = remember { mutableStateOf(0) }
    val recent = remember { mutableStateOf(prefs.getString("recent", "").orEmpty().split("\n").filter { it.isNotBlank() }.take(8)) }

    fun performSearch(term: String) {
        val clean = term.trim()
        if (clean.isBlank()) return
        val generation = ++requestGeneration.value
        scope.launch {
            loading.value = true
            error.value = null
            runCatching { repository.searchAll(clean) }
                .onSuccess { if (generation == requestGeneration.value) results.value = it }
                .onFailure { if (generation == requestGeneration.value) error.value = it.message ?: "Search failed" }
            if (generation == requestGeneration.value) loading.value = false
        }
    }

    // Typing never rewrites the text field: trimming query.value (or replacing
    // it with a String on every debounce) deletes trailing spaces and resets the
    // cursor to the start, which made letters appear backwards.
    LaunchedEffect(query.value.text) {
        val generationAtStart = requestGeneration.value
        val term = query.value.text.trim()
        if (term.isBlank()) {
            requestGeneration.value++
            results.value = null
            error.value = null
            loading.value = false
        } else {
            delay(220)
            if (generationAtStart == requestGeneration.value && query.value.text.trim() == term) {
                performSearch(term)
            }
        }
    }

    fun selectTerm(term: String) {
        val clean = term.trim()
        if (clean.isBlank()) return
        keyboardController?.hide()
        // Invalidate any pending live-search debounce before setting the field.
        requestGeneration.value++
        query.value = TextFieldValue(clean, TextRange(clean.length))
        recent.value = (listOf(clean) + recent.value.filterNot { it.equals(clean, true) }).take(8)
        prefs.edit().putString("recent", recent.value.joinToString("\n")).apply()
        performSearch(clean)
    }

    fun playQueue(queue: List<Song>, index: Int) {
        val controller = controllerState.value ?: return
        if (queue.isEmpty()) return
        keyboardController?.hide()
        val safe = index.coerceIn(queue.indices)
        controller.playSong(queue[safe], queue, safe, recommendationQueue = false)
    }

    val openDetailAndHide: (DetailTarget) -> Unit = { target ->
        keyboardController?.hide()
        onOpenDetail(target)
    }
    val hideKeyboardOnScroll = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && available.y != 0f) {
                    keyboardController?.hide()
                }
                return Offset.Zero
            }
        }
    }

    val songs = results.value?.songs?.map(Song::from).orEmpty()
    val artistCards = results.value?.artists?.mapNotNull(::artistCard).orEmpty()
    val albumCards = results.value?.albums?.mapNotNull(::albumCard).orEmpty()
    val playlistCards = results.value?.playlists?.mapNotNull(::playlistCard).orEmpty()
    val hasQuery = query.value.text.trim().isNotEmpty()

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(SoftyFyColors.Base)
            .padding(horizontal = 15.dp, vertical = 4.dp)
            .nestedScroll(hideKeyboardOnScroll)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) { keyboardController?.hide() },
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            MetroSearchField(
                value = query.value,
                onValueChange = { query.value = it },
                placeholder = "Songs, artists, lyrics...",
                onSubmit = { selectTerm(query.value.text) },
                onClear = {
                    requestGeneration.value++
                    query.value = TextFieldValue("")
                    results.value = null
                    error.value = null
                    loading.value = false
                },
            )
        }

        if (!hasQuery) {
            if (recent.value.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("RECENT SEARCHES", color = SoftyFyColors.Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            Text("Clear", color = SoftyFyColors.Accent, fontSize = 11.sp, modifier = Modifier.clickable {
                                keyboardController?.hide()
                                recent.value = emptyList()
                                prefs.edit().remove("recent").apply()
                            }.padding(8.dp))
                        }
                        recent.value.take(5).forEach { term ->
                            Row(
                                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                                    .clickable { selectTerm(term) }.padding(horizontal = 8.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                PwaIcon(R.drawable.ic_history, tint = SoftyFyColors.Muted, size = 17.dp)
                                Text(term, color = SoftyFyColors.Fg, fontSize = 13.sp, modifier = Modifier.padding(start = 12.dp))
                            }
                        }
                    }
                }
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "EXPLORE YOUR MOOD",
                        color = SoftyFyColors.Muted,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.6.sp,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            "Start somewhere",
                            color = SoftyFyColors.Fg,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.8).sp,
                        )
                    }
                }
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    MOODS.chunked(2).forEach { pair ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            pair.forEach { mood ->
                                MetroMoodCard(
                                    mood = mood,
                                    modifier = Modifier.weight(1f),
                                    onClick = { selectTerm(mood.query) },
                                )
                            }
                        }
                    }
                }
            }
        } else {
            val suggestions = (results.value?.artists.orEmpty().map { it.displayName } + songs.map { it.title })
                .distinctBy { it.lowercase() }.take(5)
            if (suggestions.isNotEmpty() && !loading.value) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("SUGGESTIONS", color = SoftyFyColors.Muted, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                        suggestions.forEach { suggestion ->
                            Row(
                                modifier = Modifier.fillMaxWidth().clickable { selectTerm(suggestion) }
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                PwaIcon(R.drawable.ic_search, tint = SoftyFyColors.Accent, size = 17.dp)
                                Text(suggestion, color = SoftyFyColors.Fg, fontSize = 13.sp, modifier = Modifier.padding(start = 10.dp).weight(1f))
                                Text("›", color = SoftyFyColors.Muted, fontSize = 20.sp)
                            }
                        }
                    }
                }
            }
            if (loading.value) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        Text("SEARCHING", color = SoftyFyColors.Muted, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
                        SongListSkeleton(5)
                    }
                }
            }
            error.value?.let { message ->
                item {
                    Text(
                        "Search could not finish: $message",
                        color = SoftyFyColors.Accent,
                        fontSize = 11.sp,
                    )
                }
            }
            if (songs.isNotEmpty()) {
                item {
                    MetroSectionHeading(title = "Songs", eyebrow = "Results")
                }
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(SoftyFyColors.Surface)
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    ) {
                        songs.forEachIndexed { index, song ->
                            SongRow(
                                song = song,
                                onPlay = { playQueue(songs, index) },
                                isCurrent = song.videoId == currentTrackId || song.id == currentTrackId || song.videoId == loadingTrackId,
                                isLoading = song.videoId == loadingTrackId || song.id == loadingTrackId,
                                isPlaying = isPlaying && (song.videoId == currentTrackId || song.id == currentTrackId) && loadingTrackId.isBlank(),
                            )
                        }
                    }
                }
            }
            if (results.value != null && !loading.value && songs.isEmpty()) {
                item {
                    MetroEmptyState(
                        title = "No matches found",
                        subtitle = "Try another song title or singer.",
                    )
                }
            }
            if (artistCards.isNotEmpty()) {
                item { HorizontalMediaRow("Artists", artistCards, openDetailAndHide) }
            }
            if (albumCards.isNotEmpty()) {
                item { HorizontalMediaRow("Albums", albumCards, openDetailAndHide) }
            }
            if (playlistCards.isNotEmpty()) {
                item { HorizontalMediaRow("Playlists", playlistCards, openDetailAndHide) }
            }
        }
        item { Spacer(modifier = Modifier.height(8.dp)) }
    }
}

@Composable
private fun MetroMoodCard(
    mood: MoodCard,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(7.dp))
            .background(Brush.linearGradient(listOf(mood.start, mood.end)))
            .clickable(onClick = onClick)
            .padding(13.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(Color(0x14FFFFFF))
                    .border(BorderStroke(1.dp, Color(0x29FFFFFF)), RoundedCornerShape(11.dp)),
                contentAlignment = Alignment.Center,
            ) {
                PwaIcon(mood.icon, tint = Color(0xFFFFE3DF), size = 17.dp)
            }
            Column {
                Text(
                    mood.title,
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    mood.detail,
                    color = Color(0xA8EFEAF1),
                    fontSize = 9.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
