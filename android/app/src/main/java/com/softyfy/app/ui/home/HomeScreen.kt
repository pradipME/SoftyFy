package com.softyfy.app.ui.home

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.material.pullrefresh.PullRefreshIndicator
import androidx.compose.material.pullrefresh.pullRefresh
import androidx.compose.material.pullrefresh.rememberPullRefreshState
import androidx.compose.runtime.key
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import androidx.media3.session.MediaController
import com.softyfy.app.BuildConfig
import com.softyfy.app.R
import com.softyfy.app.data.api.CategoriesDto
import com.softyfy.app.data.api.ChartsDto
import com.softyfy.app.data.api.NewReleasesDto
import com.softyfy.app.data.api.VersionDto
import com.softyfy.app.data.local.HomeAlbumShelfCache
import com.softyfy.app.data.local.HomeFeedCache
import com.softyfy.app.data.local.HomeFeedSnapshot
import com.softyfy.app.data.local.HomeRecommendationCache
import com.softyfy.app.data.local.PrefsDataStore
import com.softyfy.app.data.model.Song
import com.softyfy.app.data.repository.MusicRepository
import com.softyfy.app.ui.components.CoverImage
import com.softyfy.app.ui.components.EyebrowText
import com.softyfy.app.ui.components.EqualizerBars
import com.softyfy.app.ui.components.HorizontalMediaRow
import com.softyfy.app.ui.components.HorizontalSongRow
import com.softyfy.app.ui.components.MetroChip
import com.softyfy.app.ui.components.MetroQuickItem
import com.softyfy.app.ui.components.MetroSectionHeading
import com.softyfy.app.ui.components.ShelfSkeleton
import com.softyfy.app.ui.components.SongListSkeleton
import com.softyfy.app.ui.components.PwaIcon
import com.softyfy.app.ui.components.PwaPrimaryButton
import com.softyfy.app.ui.components.albumCard
import com.softyfy.app.ui.components.artistCard
import com.softyfy.app.ui.components.playlistCard
import com.softyfy.app.ui.navigation.DetailTarget
import com.softyfy.app.ui.player.playSong
import com.softyfy.app.ui.theme.SoftyFyColors
import com.softyfy.app.util.ApkUpdater
import kotlinx.coroutines.launch
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

private val HOME_FILTERS = listOf(
    "For you", "Trending", "Bollywood", "Lofi", "New", "DHH", "English",
)

private val FILTER_TAGS = mapOf(
    "Trending" to "trending",
    "Bollywood" to "bollywood",
    "Lofi" to "lofi",
    "New" to "new",
    "DHH" to "dhh",
    "English" to "english",
)

private val HERO_TAG_ORDER = listOf("trending", "bollywood", "new", "dhh", "lofi", "english")

private data class HomeRecommendation(
    val id: String,
    val eyebrow: String,
    val title: String,
    val tag: String,
    val songs: List<Song>,
)

private data class HomeAlbumShelf(
    val id: String,
    val eyebrow: String,
    val title: String,
    val tag: String,
    val albums: List<com.softyfy.app.data.api.AlbumRefDto>,
)

/** Drop blank/duplicate entries before a song list reaches Home or the queue. */
private fun List<Song>.homeSongs(): List<Song> = HomeFeedLogic.cleanSongs(this)

private val HOME_RECOMMENDATION_QUERIES = listOf(
    "yt-trending" to Triple("Trending now", "Trending in India", "trending"),
    "yt-new" to Triple("Fresh drops", "New music", "new"),
    "yt-bollywood" to Triple("Bollywood", "New Bollywood trending", "bollywood"),
    "yt-dhh" to Triple("Desi Hip Hop", "DHH on the rise", "dhh"),
    "yt-lofi" to Triple("Take it slow", "Lofi for the moment", "lofi"),
    "yt-english" to Triple("Global", "Trending English hits", "english"),
)

private val HOME_ALBUM_QUERIES = listOf(
    "albums-hindi" to Triple("Made for Hindi music", "Popular Hindi albums", "bollywood"),
    "albums-lofi" to Triple("Slow it down", "Hindi lofi albums", "lofi"),
    "albums-rap" to Triple("Desi hip hop", "Rap albums", "dhh"),
)

@OptIn(ExperimentalMaterialApi::class)
@Composable
fun HomeScreen(
    controllerState: MutableState<MediaController?>,
    onOpenDetail: (DetailTarget) -> Unit,
    currentTrackId: String = "",
    loadingTrackId: String = "",
    isPlaying: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val repository = remember { MusicRepository() }
    val context = LocalContext.current
    val prefs = remember { PrefsDataStore(context) }
    val homeFeedCache = remember { HomeFeedCache(context) }
    val scope = rememberCoroutineScope()
    val refreshToken = remember { mutableIntStateOf(0) }
    val refreshing = remember { mutableStateOf(false) }
    val feedLoading = remember { mutableStateOf(true) }
    val albumLoading = remember { mutableStateOf(true) }
    val listState = rememberLazyListState()

    val filter = remember { mutableStateOf("For you") }
    val songs = remember { mutableStateOf<List<Song>>(emptyList()) }
    val charts = remember { mutableStateOf<ChartsDto?>(null) }
    val releases = remember { mutableStateOf<NewReleasesDto?>(null) }
    val categories = remember { mutableStateOf<CategoriesDto?>(null) }
    val serverStatus = remember { mutableStateOf("Checking server...") }
    val updateNote = remember { mutableStateOf<String?>(null) }
    val updateVersion = remember { mutableStateOf<VersionDto?>(null) }
    val updateDownloading = remember { mutableStateOf(false) }
    val updateStatus = remember { mutableStateOf<String?>(null) }
    val error = remember { mutableStateOf<String?>(null) }
    val loading = remember { mutableStateOf(false) }
    val recommendations = remember { mutableStateOf<List<HomeRecommendation>>(emptyList()) }
    val albumShelves = remember { mutableStateOf<List<HomeAlbumShelf>>(emptyList()) }

    fun refreshHome() {
        if (refreshing.value) return
        refreshing.value = true
        songs.value = emptyList()
        error.value = null
        // Like a browser/PWA reload: keep the current mix visible until fresh
        // songs arrive, then replace it in one shot. Rotating queries already
        // bypass the 5-minute cache, so no need to wipe cached endpoints.
        feedLoading.value = true
        albumLoading.value = true
        filter.value = "For you"
        refreshToken.intValue++
    }

    val pullRefreshState = rememberPullRefreshState(
        refreshing = refreshing.value,
        onRefresh = ::refreshHome,
    )

    LaunchedEffect(refreshToken.intValue) {
        val isRefresh = refreshToken.intValue > 0
        val generation = refreshToken.intValue
        fun active(): Boolean = generation == refreshToken.intValue
        val memory = prefs.getHomeRefreshMemory()
        // Cold start: show the last saved Home songs immediately, then refresh.
        if (!isRefresh) {
            homeFeedCache.loadFresh()?.let { snapshot ->
                charts.value = snapshot.charts
                releases.value = snapshot.releases
                categories.value = snapshot.categories
                recommendations.value = snapshot.recommendations.mapIndexed { index, it ->
                    val id = HOME_RECOMMENDATION_QUERIES.getOrNull(index)?.first ?: "rec-$index"
                    HomeRecommendation(id, it.eyebrow, it.title, it.tag, it.songs.homeSongs())
                }
                albumShelves.value = snapshot.albumShelves.mapIndexed { index, it ->
                    val id = HOME_ALBUM_QUERIES.getOrNull(index)?.first ?: "albums-$index"
                    HomeAlbumShelf(id, it.eyebrow, it.title, it.tag, it.albums)
                }
                feedLoading.value = false
                albumLoading.value = false
            }
        }
        launch {
            // /health uses the same tunnel; check it after the first songs land.
            delay(3_000L)
            if (!active()) return@launch
            serverStatus.value = runCatching { repository.health() }
                .map { health ->
                    "Server: ${health.status ?: "unknown"} · version: ${health.version ?: "-"}"
                }
                .getOrElse { "Server off: ${it.message ?: "unknown error"}" }
        }
        // Cap parallel tunnel requests to 3 so the Home feed stays responsive.
        // Semaphore(3) is FIFO, so launching hero shelves first makes them win
        // the first permits; their results are published progressively instead
        // of waiting for all ~10 requests to finish.
        val gate = Semaphore(3)
        launch {
            try {
                val chartsDeferred = async { runCatching { repository.charts() }.getOrNull() }
                val releasesDeferred = async { runCatching { repository.newReleases() }.getOrNull() }
                val recDeferreds = HOME_RECOMMENDATION_QUERIES.map { (id, meta) -> async {
                    gate.withPermit {
                        val (eyebrow, title, tag) = meta
                        val term = HomeFeedLogic.nextQuery(
                            tag, HomeFeedLogic.TOPIC_QUERIES[tag].orEmpty(), memory,
                        )
                        runCatching { repository.search(term, 30) }.getOrNull()
                            ?.takeIf { it.isNotEmpty() }
                            ?.let { HomeRecommendation(id, eyebrow, title, tag, it) }
                    }
                } }
                val albumDeferreds = HOME_ALBUM_QUERIES.map { (id, meta) -> async {
                    gate.withPermit {
                        val (eyebrow, title, tag) = meta
                        val term = HomeFeedLogic.nextQuery(
                            id, HomeFeedLogic.ALBUM_TOPIC_QUERIES[id].orEmpty(), memory,
                        )
                        runCatching { repository.searchAll(term, 16).albums }.getOrNull()
                            ?.distinctBy { it.browseId }?.take(12)?.takeIf { it.isNotEmpty() }
                            ?.let { HomeAlbumShelf(id, eyebrow, title, tag, it) }
                    }
                } }
                val categoriesDeferred = async { runCatching { repository.categories() }.getOrNull() }

                // PWA-equivalent selection: chart songs first (global dedupe), then
                // topic shelves in relevance order with fresh-first memory.
                val seen = mutableSetOf<String>()
                val selectedSections = mutableListOf<HomeRecommendation>()
                var firstBatchShown = false

                fun publishSections() {
                    if (!active()) return
                    recommendations.value = selectedSections.toList()
                    feedLoading.value = false
                    if (!firstBatchShown) {
                        firstBatchShown = true
                        refreshing.value = false
                    }
                }

                // Stage 1 (charts + first 3 shelves): ~2-5 s to first songs.
                val loadedCharts = chartsDeferred.await()
                if (active() && loadedCharts != null) {
                    charts.value = loadedCharts
                    val chartSongs = HomeFeedLogic.selectHomeSongs(
                        "yt-charts",
                        loadedCharts.trending.orEmpty().map(Song::from) +
                            loadedCharts.topSongs.orEmpty().map(Song::from) +
                            loadedCharts.viral.orEmpty().map(Song::from),
                        memory,
                        seen,
                    )
                    if (chartSongs.isNotEmpty()) {
                        selectedSections.add(
                            HomeRecommendation("yt-charts", "Trending charts", "Top music right now", "trending", chartSongs),
                        )
                    }
                    publishSections()
                }

                recDeferreds.forEach { deferred ->
                    val section = deferred.await() ?: return@forEach
                    if (!active()) return@launch
                    val selected = HomeFeedLogic.selectHomeSongs(section.id, section.songs, memory, seen)
                    if (selected.isNotEmpty()) selectedSections.add(section.copy(songs = selected))
                    publishSections()
                }

                // Stage 2: album shelves and browsing categories fill in quietly.
                val loadedAlbums = albumDeferreds.awaitAll().filterNotNull()
                if (active() && loadedAlbums.isNotEmpty()) {
                    albumShelves.value = loadedAlbums
                    albumLoading.value = false
                }
                releasesDeferred.await()?.let { if (active()) releases.value = it }
                categoriesDeferred.await()?.let { if (active()) categories.value = it }
                if (!active()) return@launch
                albumLoading.value = false
                if (isRefresh || loadedCharts != null || selectedSections.isNotEmpty()) {
                    prefs.saveHomeRefreshMemory(memory)
                }
                if (loadedCharts != null || selectedSections.isNotEmpty()) {
                    homeFeedCache.save(
                        HomeFeedSnapshot(
                            charts = loadedCharts ?: charts.value,
                            releases = releases.value,
                            categories = categories.value,
                            recommendations = (selectedSections.ifEmpty {
                                recommendations.value
                            }).map { HomeRecommendationCache(it.eyebrow, it.title, it.tag, it.songs) },
                            albumShelves = (loadedAlbums.ifEmpty {
                                albumShelves.value
                            }).map { HomeAlbumShelfCache(it.eyebrow, it.title, it.tag, it.albums) },
                        ),
                    )
                }
            } finally {
                if (active()) {
                    refreshing.value = false
                    feedLoading.value = false
                    albumLoading.value = false
                }
            }
        }
        launch {
            val latest = runCatching { repository.checkVersion() }.getOrNull()
            if (latest != null && latest.versionCode > BuildConfig.VERSION_CODE) {
                updateVersion.value = latest
                updateNote.value = "Update available: ${latest.versionName ?: "new version"}. " +
                    (latest.notes ?: "Install the latest APK.")
            }
        }
    }

    fun selectFilter(next: String) {
        filter.value = next
        songs.value = emptyList()
        error.value = null
        val tag = FILTER_TAGS[next] ?: return
        scope.launch {
            val memory = prefs.getHomeRefreshMemory()
            val term = HomeFeedLogic.nextQuery(tag, HomeFeedLogic.TOPIC_QUERIES[tag].orEmpty(), memory)
            prefs.saveHomeRefreshMemory(memory)
            loading.value = true
            runCatching { repository.search(term, 30) }
                .onSuccess { songs.value = it.homeSongs() }
                .onFailure { error.value = it.message ?: "Search failed" }
            loading.value = false
        }
    }

    fun playQueue(queue: List<Song>, index: Int) {
        val controller = controllerState.value ?: return
        val clean = queue.homeSongs()
        if (clean.isEmpty()) return
        // Play the actual Home list so Next/Prev follow the visible songs
        // instead of discarding the queue and depending on /radio.
        controller.playSong(clean[index.coerceIn(clean.indices)], clean, index.coerceIn(clean.indices), recommendationQueue = false)
    }

    fun installUpdate() {
        val latest = updateVersion.value ?: return
        if (!ApkUpdater.canInstallPackages(context)) {
            updateStatus.value = "Allow SoftyFy to install updates, then tap Update app again."
            ApkUpdater.openInstallPermission(context)
            return
        }

        if (updateDownloading.value) return
        updateDownloading.value = true
        updateStatus.value = "Starting update download…"
        scope.launch {
            try {
                ApkUpdater.downloadAndOpenInstaller(
                    context = context,
                    apkUrl = latest.apkUrl?.takeIf(String::isNotBlank) ?: ApkUpdater.DEFAULT_APK_URL,
                    onProgress = { updateStatus.value = it },
                )
            } catch (error: Exception) {
                updateStatus.value = error.message ?: "Could not download the update."
            } finally {
                updateDownloading.value = false
            }
        }
    }

    val topSongs = charts.value?.topSongs?.map(Song::from).orEmpty().homeSongs()
    val topSongIds = topSongs.map { it.videoId }.toSet()
    val trending = charts.value?.trending?.map(Song::from).orEmpty()
        .homeSongs().filterNot { it.videoId in topSongIds }
    val viral = charts.value?.viral?.map(Song::from).orEmpty()
        .homeSongs().filterNot { it.videoId in topSongIds }
    val artistCards = charts.value?.topArtists?.mapNotNull(::artistCard).orEmpty()
    val releaseCards = releases.value?.albums?.mapNotNull(::albumCard).orEmpty()
    val categoryCards = categories.value?.categories?.mapNotNull { category ->
        val playlist = category.playlists.firstOrNull() ?: return@mapNotNull null
        playlistCard(playlist)?.copy(
            title = category.title,
            subtitle = "${category.playlists.size} playlists",
            imageUrl = category.cover ?: playlist.cover,
        )
    }.orEmpty()

    val showCharts = filter.value == "For you" || filter.value == "Trending" || filter.value == "New"
    val showMediaRows = filter.value == "For you" || filter.value == "New"
    val heroSongs = if (filter.value == "For you") {
        val pools = HERO_TAG_ORDER.map { tag ->
            recommendations.value.filter { it.tag == tag }.map { it.songs }
        }.map { HomeFeedLogic.interleaveHomeSongs(it, 90) }
        HomeFeedLogic.interleaveHomeSongs(pools, 9)
    } else {
        val tag = FILTER_TAGS[filter.value]
        val matching = recommendations.value.filter { it.tag == tag }.flatMap { it.songs }
        HomeFeedLogic.interleaveHomeSongs(listOf(matching, songs.value), 9)
    }

    Box(modifier = modifier.fillMaxSize()) {
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().padding(horizontal = 15.dp, vertical = 8.dp)
            .pullRefresh(pullRefreshState),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                HOME_FILTERS.forEach { label ->
                    MetroChip(
                        label = label,
                        selected = filter.value == label,
                        onClick = { if (label != filter.value) selectFilter(label) },
                    )
                }
            }
        }

        updateNote.value?.let { note ->
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0x1AFF4E45))
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(note, color = SoftyFyColors.Fg, fontSize = 11.sp)
                    updateStatus.value?.let { status ->
                        Text(status, color = SoftyFyColors.Muted, fontSize = 10.sp)
                    }
                    PwaPrimaryButton(
                        text = if (updateDownloading.value) "Downloading update…" else "Update app",
                        iconRes = R.drawable.ic_download,
                        enabled = !updateDownloading.value,
                        onClick = ::installUpdate,
                    )
                }
            }
        }

        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(Color(0xFF211F27), Color(0xFF17171B), Color(0xFF201B26))
                        )
                    )
                    .padding(14.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(SoftyFyColors.Accent.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        EqualizerBars(active = true, sizeScale = 1.4f)
                    }
                    Spacer(modifier = Modifier.width(13.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        EyebrowText("Your home mix")
                        Text(
                            if (feedLoading.value) "Curating a mix for you" else "Your mix is ready",
                            color = SoftyFyColors.Fg,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.5).sp,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(top = 4.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(5.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(SoftyFyColors.Accent),
                            )
                            Text(
                                if (feedLoading.value) "Finding your next favorites" else "Fresh picks for you",
                                color = SoftyFyColors.Muted,
                                fontSize = 10.sp,
                            )
                        }
                    }
                }
            }
        }

        if (loading.value) {
            item { SongListSkeleton(3) }
        }
        error.value?.let { message ->
            item { Text(message, color = SoftyFyColors.Accent, fontSize = 12.sp) }
        }

        if (filter.value != "For you" && songs.value.isNotEmpty()) {
            item {
                MetroSectionHeading(
                    title = "${filter.value} picks",
                    eyebrow = "Fresh search",
                    onMore = { songs.value = emptyList() },
                )
            }
            item {
                HorizontalSongRow(
                    songs = songs.value,
                    onPlay = { playQueue(songs.value, it) },
                    currentSongId = controllerState.value?.currentMediaItem?.mediaId,
                    loadingSongId = loadingTrackId,
                    playingSongId = if (isPlaying) currentTrackId else "",
                )
            }
        }

        if (heroSongs.isNotEmpty()) {
            item {
                MetroSectionHeading(
                    title = if (filter.value == "For you") "Trending for you" else filter.value,
                    eyebrow = "Quick picks",
                )
            }
            item {
                MetroQuickPicksGrid(
                    songs = heroSongs,
                    onPlay = { playQueue(heroSongs, it) },
                    isCurrent = { song ->
                        currentTrackId == song.videoId || currentTrackId == song.id
                    },
                    isLoading = { song -> loadingTrackId == song.videoId || loadingTrackId == song.id },
                    isPlaying = isPlaying,
                )
            }
        }

        if (feedLoading.value && recommendations.value.isEmpty()) {
            item { ShelfSkeleton(148) }
            item { ShelfSkeleton(116) }
        }
        if (albumLoading.value && albumShelves.value.isEmpty()) {
            item { ShelfSkeleton(160) }
        }

        albumShelves.value.filter { filter.value == "For you" || it.tag.equals(filter.value, true) }
            .forEach { shelf ->
                item {
                    HorizontalMediaRow(
                        title = shelf.title,
                        items = shelf.albums.mapNotNull(::albumCard),
                        onOpen = onOpenDetail,
                    )
                }
            }

        if (showCharts && (topSongs.isNotEmpty() || trending.isNotEmpty())) {
            if (topSongs.isNotEmpty()) {
                item { MetroSectionHeading(title = "Top songs", eyebrow = "Charts") }
                item {
                    HorizontalSongRow(
                        songs = topSongs.take(10),
                        onPlay = { playQueue(topSongs, it) },
                        currentSongId = controllerState.value?.currentMediaItem?.mediaId,
                        loadingSongId = loadingTrackId,
                        playingSongId = if (isPlaying) currentTrackId else "",
                    )
                }
            }
            if (trending.isNotEmpty()) {
                item { MetroSectionHeading(title = "Trending", eyebrow = "Charts") }
                item {
                    HorizontalSongRow(
                        songs = trending.take(10),
                        onPlay = { playQueue(trending, it) },
                        currentSongId = controllerState.value?.currentMediaItem?.mediaId,
                        loadingSongId = loadingTrackId,
                        playingSongId = if (isPlaying) currentTrackId else "",
                    )
                }
            }
        }

        recommendations.value.filter { filter.value == "For you" || it.tag.equals(filter.value, true) }
            .forEach { recommendation ->
                val shelfSongs = recommendation.songs.homeSongs()
                if (shelfSongs.isNotEmpty()) {
                    item { MetroSectionHeading(title = recommendation.title, eyebrow = recommendation.eyebrow) }
                    item {
                        HorizontalSongRow(
                            songs = shelfSongs,
                            onPlay = { playQueue(shelfSongs, it) },
                            currentSongId = controllerState.value?.currentMediaItem?.mediaId,
                            loadingSongId = loadingTrackId,
                            playingSongId = if (isPlaying) currentTrackId else "",
                        )
                    }
                }
            }

        if (showMediaRows) {
            item {
                HorizontalMediaRow(
                    title = "New releases",
                    items = releaseCards,
                    onOpen = onOpenDetail,
                )
            }
            item {
                HorizontalMediaRow(
                    title = "Top artists",
                    items = artistCards,
                    onOpen = onOpenDetail,
                )
            }
            item {
                HorizontalMediaRow(
                    title = "Categories",
                    items = categoryCards,
                    onOpen = onOpenDetail,
                )
            }
        }

        item {
            Text(
                serverStatus.value,
                color = SoftyFyColors.Dim,
                fontSize = 9.sp,
                modifier = Modifier.padding(bottom = 8.dp),
            )
        }
    }
    PullRefreshIndicator(
        refreshing = refreshing.value,
        state = pullRefreshState,
        modifier = Modifier.align(Alignment.TopCenter),
        backgroundColor = SoftyFyColors.Elevated,
        contentColor = SoftyFyColors.Accent,
    )
    }
}

@Composable
private fun MetroQuickPicksGrid(
    songs: List<Song>,
    onPlay: (Int) -> Unit,
    isCurrent: (Song) -> Boolean,
    isLoading: (Song) -> Boolean,
    isPlaying: Boolean,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        songs.chunked(3).forEachIndexed { rowIndex, row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEachIndexed { colIndex, song ->
                    val index = rowIndex * 3 + colIndex
                    val current = isCurrent(song)
                    MetroQuickItem(
                        title = song.title,
                        subtitle = song.artist,
                        coverUrl = song.coverUrl,
                        onClick = { onPlay(index) },
                        isCurrent = current,
                        isPlaying = current && isPlaying,
                        isLoading = isLoading(song),
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}
