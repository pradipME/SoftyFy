package com.softyfy.app.ui.navigation

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.window.Dialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarDefaults
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.softyfy.app.R
import com.softyfy.app.data.model.Song
import com.softyfy.app.ui.components.PwaHeaderAction
import com.softyfy.app.ui.components.PwaIcon
import com.softyfy.app.ui.detail.DetailScreen
import com.softyfy.app.ui.home.HomeScreen
import com.softyfy.app.ui.library.HistoryBridge
import com.softyfy.app.ui.library.LibraryScreen
import com.softyfy.app.ui.library.LibraryViewModel
import com.softyfy.app.ui.player.MiniPlayer
import com.softyfy.app.ui.player.NowPlayingScreen
import com.softyfy.app.ui.player.QueueSheet
import com.softyfy.app.ui.player.rememberMediaController
import com.softyfy.app.ui.player.rememberPlayerUi
import com.softyfy.app.ui.search.SearchScreen
import com.softyfy.app.ui.theme.SoftyFyColors
import com.softyfy.app.ui.together.RoomBridge
import com.softyfy.app.ui.together.RoomViewModel
import com.softyfy.app.ui.together.TogetherScreen

private data class BottomTab(
    val label: String,
    val iconRes: Int,
    val screen: Int,
)

private val BOTTOM_TABS = listOf(
    BottomTab("Home", R.drawable.ic_home, 0),
    BottomTab("Search", R.drawable.ic_search, 1),
    BottomTab("Library", R.drawable.ic_list_music, 2),
)

@Composable
fun AppNav(nowPlayingRequest: Int = 0) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val bottomBarHeight = remember { mutableStateOf(0.dp) }
    val detailBottomPadding by animateDpAsState(
        targetValue = if (bottomBarHeight.value > 0.dp) bottomBarHeight.value else 150.dp,
        animationSpec = tween(180),
        label = "detailBottomPadding",
    )
    val controllerState = rememberMediaController()
    val playerUi = rememberPlayerUi(controllerState)
    val roomVm: RoomViewModel = viewModel()
    val libraryVm: LibraryViewModel = viewModel()
    val favorites by libraryVm.favorites.collectAsState()
    RoomBridge(vm = roomVm, controllerState = controllerState)
    HistoryBridge(vm = libraryVm, controllerState = controllerState)

    val selectedTab = remember { mutableStateOf(0) }
    val showNowPlaying = remember { mutableStateOf(false) }
    val showQueue = remember { mutableStateOf(false) }
    val showAbout = remember { mutableStateOf(false) }
    val detail = remember { mutableStateOf<DetailTarget?>(null) }
    val onOpenDetail: (DetailTarget) -> Unit = remember { { target -> detail.value = target } }

    BackHandler(enabled = true) {
        when {
            showQueue.value -> showQueue.value = false
            showNowPlaying.value -> showNowPlaying.value = false
            showAbout.value -> showAbout.value = false
            detail.value != null -> detail.value = null
            selectedTab.value != 0 -> {
                selectedTab.value = 0
                detail.value = null
            }
            else -> Unit // Stay on Home instead of exiting on the first back press.
        }
    }

    LaunchedEffect(nowPlayingRequest) {
        if (nowPlayingRequest > 0) {
            detail.value = null
            showNowPlaying.value = true
        }
    }

    fun openTab(screen: Int) {
        selectedTab.value = screen
        detail.value = null
    }

    // Target SDK 35 draws edge-to-edge by default. Keep app content below the
    // Android status bar (clock, signal and battery) on every device.
    Box(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
        Scaffold(
            topBar = {
                if (selectedTab.value != 1) {
                    val title = when (selectedTab.value) {
                        0 -> "Home"
                        2 -> "Library"
                        3 -> "Listen Together"
                        else -> "SoftyFy"
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(SoftyFyColors.Base)
                            .padding(start = 15.dp, end = 6.dp, top = 10.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            title,
                            color = SoftyFyColors.Fg,
                            fontSize = 26.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = (-1.0).sp,
                            modifier = Modifier.weight(1f),
                        )
                        if (selectedTab.value != 0) {
                            PwaHeaderAction(
                                iconRes = R.drawable.ic_history,
                                label = "History",
                                onClick = { openTab(2) },
                            )
                            PwaHeaderAction(
                                iconRes = R.drawable.ic_trending,
                                label = "Explore",
                                onClick = { openTab(1) },
                            )
                        }
                        PwaHeaderAction(
                            iconRes = R.drawable.ic_people,
                            label = "Listen together",
                            onClick = { openTab(3) },
                            active = selectedTab.value == 3,
                        )
                        PwaHeaderAction(
                            iconRes = R.drawable.ic_user,
                            label = "Profile",
                            onClick = { showAbout.value = true },
                        )
                    }
                }
            },
            bottomBar = {
                Column(
                    modifier = Modifier
                        .background(SoftyFyColors.Base)
                        .onSizeChanged { size -> bottomBarHeight.value = with(density) { size.height.toDp() } },
                ) {
                    Box(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                        val mediaId = playerUi.mediaId
                        val currentSong = Song(
                            id = "yt:$mediaId",
                            videoId = mediaId,
                            title = playerUi.title,
                            artist = playerUi.artist,
                            coverUrl = playerUi.artworkUri?.toString(),
                            durationSec = (playerUi.durationMs / 1_000).toInt(),
                        )
                        val isFavorite = mediaId.isNotBlank() &&
                            favorites.any { it.videoId == mediaId || it.id == currentSong.id }
                        MiniPlayer(
                            ui = playerUi,
                            controller = controllerState.value,
                            onExpand = { showNowPlaying.value = true },
                            isFavorite = isFavorite,
                            onToggleFavorite = { libraryVm.toggleFavorite(currentSong) },
                        )
                    }
                    NavigationBar(
                        containerColor = SoftyFyColors.Base,
                        contentColor = SoftyFyColors.Muted,
                        tonalElevation = 0.dp,
                        windowInsets = NavigationBarDefaults.windowInsets,
                    ) {
                        BOTTOM_TABS.forEach { tab ->
                            val active = selectedTab.value == tab.screen
                            NavigationBarItem(
                                selected = active,
                                onClick = { openTab(tab.screen) },
                                icon = {
                                    Box(
                                        modifier = Modifier
                                            .size(width = 56.dp, height = 32.dp)
                                            .clip(RoundedCornerShape(50))
                                            .background(if (active) SoftyFyColors.Elevated else Color.Transparent),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = when (tab.screen) { 0 -> "⌂"; 1 -> "⌕"; else -> "♫" },
                                            color = if (active) SoftyFyColors.Accent else SoftyFyColors.Muted,
                                            fontSize = 24.sp,
                                            fontWeight = FontWeight.Medium,
                                        )
                                    }
                                },
                                label = {
                                    Text(
                                        tab.label,
                                        color = if (active) SoftyFyColors.Accent else SoftyFyColors.Muted,
                                        fontSize = 11.sp,
                                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = SoftyFyColors.Accent,
                                    selectedTextColor = SoftyFyColors.Accent,
                                    unselectedIconColor = SoftyFyColors.Muted,
                                    unselectedTextColor = SoftyFyColors.Muted,
                                    indicatorColor = Color.Transparent,
                                ),
                            )
                        }
                    }
                }
            },
            containerColor = SoftyFyColors.Base,
        ) { padding ->
            when (selectedTab.value) {
                0 -> HomeScreen(
                    controllerState = controllerState,
                    onOpenDetail = onOpenDetail,
                    currentTrackId = playerUi.mediaId,
                    loadingTrackId = if (playerUi.isLoading) playerUi.mediaId else "",
                    isPlaying = playerUi.isPlaying,
                    modifier = Modifier.padding(padding),
                )
                1 -> SearchScreen(
                    controllerState = controllerState,
                    onOpenDetail = onOpenDetail,
                    currentTrackId = playerUi.mediaId,
                    loadingTrackId = if (playerUi.isLoading) playerUi.mediaId else "",
                    isPlaying = playerUi.isPlaying,
                    modifier = Modifier.padding(padding),
                )
                2 -> LibraryScreen(
                    vm = libraryVm,
                    controllerState = controllerState,
                    currentTrackId = playerUi.mediaId,
                    loadingTrackId = if (playerUi.isLoading) playerUi.mediaId else "",
                    isPlaying = playerUi.isPlaying,
                    modifier = Modifier.padding(padding),
                )
                3 -> TogetherScreen(
                    vm = roomVm,
                    modifier = Modifier.padding(padding),
                )
            }
        }

        if (showNowPlaying.value) {
            val mediaId = playerUi.mediaId
            val currentSong = Song(
                id = "yt:$mediaId",
                videoId = mediaId,
                title = playerUi.title,
                artist = playerUi.artist,
                coverUrl = playerUi.artworkUri?.toString(),
                durationSec = (playerUi.durationMs / 1_000).toInt(),
            )
            val isFavorite = mediaId.isNotBlank() &&
                favorites.any { it.videoId == mediaId || it.id == currentSong.id }

            NowPlayingScreen(
                ui = playerUi,
                controller = controllerState.value,
                onCollapse = { showNowPlaying.value = false },
                onOpenQueue = { showQueue.value = true },
                isFavorite = isFavorite,
                onToggleFavorite = { libraryVm.toggleFavorite(currentSong) },
            )
        }

        if (showQueue.value) {
            QueueSheet(
                controller = controllerState.value,
                onDismiss = { showQueue.value = false },
            )
        }

        if (showAbout.value) {
            Dialog(onDismissRequest = { showAbout.value = false }) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(28.dp))
                        .background(Color(0xEE0C0C10))
                        .border(BorderStroke(1.dp, Color(0x22FFFFFF)), RoundedCornerShape(28.dp))
                        .padding(horizontal = 24.dp, vertical = 26.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(9.dp),
                ) {
                    Box(
                        modifier = Modifier.size(56.dp).clip(RoundedCornerShape(18.dp))
                            .background(SoftyFyColors.Accent.copy(alpha = .15f))
                            .border(BorderStroke(1.dp, SoftyFyColors.Accent.copy(alpha = .3f)), RoundedCornerShape(18.dp)),
                        contentAlignment = Alignment.Center,
                    ) { PwaIcon(R.drawable.ic_music, tint = SoftyFyColors.Accent, size = 28.dp) }
                    Text("About Pradip", color = SoftyFyColors.Fg, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                    Text("Made by Pradip Sonawane", color = SoftyFyColors.Fg, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    Text(
                        "SoftyFy, a personal music player built from scratch.",
                        color = SoftyFyColors.Muted,
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                    )
                    TextButton(onClick = {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://pradip-portfolio-7xhn.onrender.com")))
                        }
                    }) {
                        Text("View my work  ↗", color = SoftyFyColors.Accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                    TextButton(onClick = { showAbout.value = false }) {
                        Text("Got it", color = SoftyFyColors.Fg, fontSize = 13.sp)
                    }
                }
            }
        }

        // Detail sits over the tabs, ending exactly where the measured bottomBar
        // (MiniPlayer + NavigationBar) begins, so starting playback from an album
        // never covers or clips the MiniPlayer.
        detail.value?.let { target ->
            DetailScreen(
                target = target,
                controllerState = controllerState,
                onClose = { detail.value = null },
                onOpenDetail = onOpenDetail,
                currentTrackId = playerUi.mediaId,
                loadingTrackId = if (playerUi.isLoading) playerUi.mediaId else "",
                isPlaying = playerUi.isPlaying,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = detailBottomPadding)
                    .background(SoftyFyColors.Base),
            )
        }
    }
}
