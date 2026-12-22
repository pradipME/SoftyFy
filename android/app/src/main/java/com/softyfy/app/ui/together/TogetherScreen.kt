package com.softyfy.app.ui.together

import android.content.Intent
import android.content.ClipData
import android.content.ClipboardManager
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.softyfy.app.R
import com.softyfy.app.data.api.ListeningRoomDto
import com.softyfy.app.ui.components.CoverImage
import com.softyfy.app.ui.components.EyebrowText
import com.softyfy.app.ui.components.EqualizerBars
import com.softyfy.app.ui.components.PwaIcon
import com.softyfy.app.ui.components.PwaPrimaryButton
import com.softyfy.app.ui.components.PwaSecondaryButton
import com.softyfy.app.ui.components.PwaSurface
import com.softyfy.app.ui.components.SongListSkeleton
import com.softyfy.app.ui.theme.SoftyFyColors

@Composable
fun TogetherScreen(
    vm: RoomViewModel,
    modifier: Modifier = Modifier,
) {
    val state by vm.state.collectAsState()
    val codeInput = remember { mutableStateOf("") }
    val room = state.room
    val context = LocalContext.current

    LaunchedEffect(room?.code) {
        if (room != null) codeInput.value = ""
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 15.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Column(modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(Color(0x2EFF4E45), Color(0x0AFF4E45))
                            )
                        )
                        .border(BorderStroke(1.dp, Color(0x4DFF4E45)), RoundedCornerShape(16.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    PwaIcon(R.drawable.ic_people, tint = SoftyFyColors.Fg, size = 23.dp)
                }
                Spacer(modifier = Modifier.height(15.dp))
                EyebrowText("Listen together")
                Text(
                    "A room for two.",
                    color = SoftyFyColors.Fg,
                    fontSize = 36.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-1.2).sp,
                )
                Text(
                    "Press play from either phone and stay in sync, wherever you are.",
                    color = SoftyFyColors.Muted,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }

        state.error?.let { message ->
            item {
                Text(message, color = Color(0xFFFF8C91), fontSize = 12.sp)
            }
        }
        if (state.loading) {
            item { SongListSkeleton(2) }
        }

        if (room == null) {
            item {
                PwaSurface {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    Brush.linearGradient(
                                        listOf(Color(0x2EFF4E45), Color(0x0AFF4E45))
                                    )
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            PwaIcon(R.drawable.ic_people, tint = SoftyFyColors.Fg, size = 20.dp)
                        }
                        EyebrowText("Start a room")
                        Text(
                            "Make it a shared listen.",
                            color = SoftyFyColors.Fg,
                            fontSize = 21.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.6).sp,
                        )
                        Text(
                            "Create a private room for two. We'll make a five-digit code to send to your person.",
                            color = SoftyFyColors.Muted,
                            fontSize = 12.sp,
                            lineHeight = 18.sp,
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        PwaPrimaryButton(
                            text = if (state.loading) "Creating room…" else "Create a room",
                            iconRes = R.drawable.ic_people,
                            enabled = !state.loading,
                            onClick = { vm.createRoom() },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            item {
                PwaSurface {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0x0AFFFFFF))
                                .border(BorderStroke(1.dp, Color(0xFF26302E)), RoundedCornerShape(14.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            PwaIcon(R.drawable.ic_music, tint = Color(0xFFC9D5CE), size = 20.dp)
                        }
                        EyebrowText("Join your person")
                        Text(
                            "Have a room code?",
                            color = SoftyFyColors.Fg,
                            fontSize = 21.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.6).sp,
                        )
                        Text(
                            "Enter the five digits they shared with you.",
                            color = SoftyFyColors.Muted,
                            fontSize = 12.sp,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0xFF040708))
                                .border(
                                    BorderStroke(1.dp, if (codeInput.value.length == 5) SoftyFyColors.Accent else Color(0xFF26302E)),
                                    RoundedCornerShape(14.dp),
                                )
                                .padding(horizontal = 14.dp),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            BasicTextField(
                                value = codeInput.value,
                                onValueChange = {
                                    codeInput.value = it.filter(Char::isDigit).take(5)
                                    vm.clearError()
                                },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                textStyle = TextStyle(
                                    color = SoftyFyColors.Fg,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 3.sp,
                                ),
                                cursorBrush = SolidColor(SoftyFyColors.Accent),
                                modifier = Modifier.fillMaxWidth(),
                                decorationBox = { inner ->
                                    if (codeInput.value.isEmpty()) {
                                        Text("12345", color = SoftyFyColors.Dim, fontSize = 18.sp, letterSpacing = 3.sp)
                                    }
                                    inner()
                                },
                            )
                        }
                        PwaSecondaryButton(
                            text = if (state.loading) "Joining…" else "Join room",
                            enabled = codeInput.value.length == 5 && !state.loading,
                            onClick = { vm.joinRoom(codeInput.value) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        } else {
            item { RoomCard(
                room = room,
                connected = state.connected,
                isHost = room.hostId == state.memberId,
                onCopyCode = {
                    val clipboard = context.getSystemService(ClipboardManager::class.java)
                    clipboard?.setPrimaryClip(ClipData.newPlainText("SoftyFy room code", room.code))
                    Toast.makeText(context, "Room code copied.", Toast.LENGTH_SHORT).show()
                },
                onShare = {
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, "Join my SoftyFy listening room with code ${room.code}")
                }
                context.startActivity(Intent.createChooser(intent, "Share invite"))
                },
                onLeave = { vm.leaveRoom() },
            ) }
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(1.dp)
                        .background(Color(0x1AFFFFFF)),
                )
                Text(
                    "Two phones. One queue. One moment.",
                    color = SoftyFyColors.Dim,
                    fontSize = 10.sp,
                    textAlign = TextAlign.Center,
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(1.dp)
                        .background(Color(0x1AFFFFFF)),
                )
            }
        }
    }
}

@Composable
private fun RoomCard(
    room: ListeningRoomDto,
    connected: Boolean,
    isHost: Boolean,
    onCopyCode: () -> Unit,
    onShare: () -> Unit,
    onLeave: () -> Unit,
) {
    PwaSurface {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(RoundedCornerShape(50))
                    .background(if (connected) Color(0xFF5CE0A4) else Color(0xFFE8B867)),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    if (connected) "ROOM LIVE" else "RECONNECTING",
                    color = if (connected) Color(0xFF5CE0A4) else Color(0xFFE8B867),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.2.sp,
                )
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    "${room.members.size} / ${room.capacity} listening",
                    color = SoftyFyColors.Muted,
                    fontSize = 11.sp,
                )
            }

            Text(
                "YOUR ROOM CODE",
                color = SoftyFyColors.Muted,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.6.sp,
            )
            Row(
                modifier = Modifier.clickable(onClick = onCopyCode),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                room.code.take(5).forEach { digit ->
                    Box(
                        modifier = Modifier
                            .size(width = 48.dp, height = 62.dp)
                            .clip(RoundedCornerShape(15.dp))
                            .background(Color(0x0CFFFFFF))
                            .border(BorderStroke(1.dp, Color(0x1AFFFFFF)), RoundedCornerShape(15.dp))
                            .clickable(onClick = onCopyCode),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            digit.toString(),
                            color = SoftyFyColors.Fg,
                            fontSize = 30.sp,
                            fontWeight = FontWeight.ExtraBold,
                        )
                    }
                }
            }
            Text(
                if (room.members.size > 1) "You're both here. Pick a song and listen together."
                else "Share the code and your person can join.",
                color = SoftyFyColors.Muted,
                fontSize = 11.sp,
                textAlign = TextAlign.Center,
            )

            val track = room.playback?.track
            if (track != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF101516))
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(11.dp),
                ) {
                    CoverImage(uri = track.coverSrc?.let(Uri::parse), size = 54.dp, corner = 6.dp)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            if (room.playback?.playing == true) "PLAYING IN YOUR ROOM" else "READY IN YOUR ROOM",
                            color = SoftyFyColors.Accent,
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.2.sp,
                        )
                        Text(
                            track.title,
                            color = SoftyFyColors.Fg,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                        Text(
                            track.artist,
                            color = SoftyFyColors.Muted,
                            fontSize = 10.sp,
                            maxLines = 1,
                        )
                    }
                    EqualizerBars(active = room.playback?.playing == true, sizeScale = 1.2f)
                }
            } else {
                Text(
                    "No playback synced yet — play a song on either device.",
                    color = SoftyFyColors.Muted,
                    fontSize = 11.sp,
                    textAlign = TextAlign.Center,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                PwaPrimaryButton(
                    text = "Share invite",
                    iconRes = R.drawable.ic_share,
                    onClick = onShare,
                    modifier = Modifier.weight(1f),
                )
                PwaSecondaryButton(
                    text = if (isHost) "End room" else "Leave room",
                    onClick = onLeave,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}
