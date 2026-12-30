package com.softyfy.app.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.softyfy.app.ui.theme.SoftyFyColors
import coil.compose.rememberAsyncImagePainter

/** Small vector icon matching the PWA's 24px outline icon set. */
@Composable
fun PwaIcon(
    res: Int,
    contentDescription: String? = null,
    tint: Color = SoftyFyColors.Fg,
    size: androidx.compose.ui.unit.Dp = 20.dp,
    modifier: Modifier = Modifier,
) {
    Icon(
        painter = painterResource(res),
        contentDescription = contentDescription,
        tint = tint,
        modifier = modifier.size(size),
    )
}

@Composable
fun EyebrowText(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text.uppercase(),
        color = SoftyFyColors.Muted,
        fontSize = 9.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.8.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

/** Metro-style section heading matching .metro-section-heading */
@Composable
fun MetroSectionHeading(
    title: String,
    eyebrow: String? = null,
    onMore: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            if (eyebrow != null) {
                EyebrowText(eyebrow, modifier = Modifier.padding(bottom = 4.dp))
            }
            Text(
                title,
                color = SoftyFyColors.Fg,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.8).sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (onMore != null) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(Color.Transparent)
                    .clickable(onClick = onMore),
                contentAlignment = Alignment.Center,
            ) {
                Text("…", color = SoftyFyColors.Fg, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun PwaHeaderAction(iconRes: Int, label: String, onClick: () -> Unit, active: Boolean = false) =
    MetroHeaderAction(iconRes = iconRes, label = label, onClick = onClick, active = active)

@Composable
fun PwaChip(label: String, selected: Boolean, onClick: () -> Unit) =
    MetroChip(label = label, selected = selected, onClick = onClick)

@Composable
fun PwaEmptyState(title: String, subtitle: String) =
    MetroEmptyState(title = title, subtitle = subtitle)

@Composable
fun PwaPrimaryButton(
    text: String,
    iconRes: Int? = null,
    enabled: Boolean = true,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.height(48.dp).clip(RoundedCornerShape(12.dp))
            .background(if (enabled) SoftyFyColors.Accent else SoftyFyColors.Accent.copy(alpha = .45f))
            .clickable(enabled = enabled, onClick = onClick).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (iconRes != null) PwaIcon(iconRes, tint = SoftyFyColors.Base, size = 18.dp)
        Text(text, color = SoftyFyColors.Base, fontSize = 14.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = if (iconRes == null) 0.dp else 8.dp))
    }
}

@Composable
fun PwaSecondaryButton(
    text: String,
    iconRes: Int? = null,
    enabled: Boolean = true,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.height(44.dp).clip(RoundedCornerShape(12.dp))
            .background(SoftyFyColors.Elevated).clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (iconRes != null) PwaIcon(iconRes, size = 18.dp)
        Text(text, color = SoftyFyColors.Fg, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(start = if (iconRes == null) 0.dp else 8.dp))
    }
}

@Composable
fun PwaSurface(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) =
    MetroSurface(content = content)

@Composable
fun SectionHeading(title: String) = MetroSectionHeading(title = title)

/** Metro chip matching .metro-chip - pill shaped filter chips */
@Composable
fun MetroChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .height(36.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(
                if (selected) SoftyFyColors.Accent
                else SoftyFyColors.MetroCardBg
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 15.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            color = if (selected) SoftyFyColors.Base else SoftyFyColors.Fg,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

/** Metro primary button matching .metro-album-play-all */
@Composable
fun MetroPrimaryButton(
    text: String = "",
    iconRes: Int? = null,
    enabled: Boolean = true,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: androidx.compose.ui.unit.Dp = 70.dp,
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(if (enabled) SoftyFyColors.Accent else SoftyFyColors.Accent.copy(alpha = 0.45f))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (iconRes != null) {
            PwaIcon(iconRes, tint = SoftyFyColors.Base, size = 28.dp)
        } else {
            Text(text, color = SoftyFyColors.Base, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
    }
}

/** Metro secondary button matching .metro-album-like, .metro-album-more */
@Composable
fun MetroSecondaryButton(
    iconRes: Int,
    enabled: Boolean = true,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: androidx.compose.ui.unit.Dp = 48.dp,
    background: Color = SoftyFyColors.Elevated,
    tint: Color = SoftyFyColors.Fg,
    active: Boolean = false,
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(if (active) SoftyFyColors.Accent.copy(alpha = 0.15f) else background)
            .border(
                BorderStroke(1.dp, if (active) SoftyFyColors.Accent else Color.Transparent),
                CircleShape
            )
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        PwaIcon(
            res = iconRes,
            tint = if (active) SoftyFyColors.Accent else tint,
            size = 22.dp,
        )
    }
}

/** Metro surface card matching .glass-card / .metro-album-tile */
@Composable
fun MetroSurface(
    modifier: Modifier = Modifier,
    corner: androidx.compose.ui.unit.Dp = 12.dp,
    background: Color = SoftyFyColors.SurfaceAlt,
    borderColor: Color = SoftyFyColors.Line,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(corner))
            .background(background)
            .border(BorderStroke(1.dp, borderColor), RoundedCornerShape(corner)),
        content = content,
    )
}

/** Metro search field matching .sonic-search-box (mobile) */
@Composable
fun MetroSearchField(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    placeholder: String = "Songs, artists, lyrics...",
    onSubmit: () -> Unit = {},
    onClear: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .height(50.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(SoftyFyColors.Surface)
            .border(BorderStroke(1.dp, SoftyFyColors.Line), RoundedCornerShape(12.dp))
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PwaIcon(
            com.softyfy.app.R.drawable.ic_search,
            tint = SoftyFyColors.Accent,
            size = 19.dp,
        )
        Spacer(modifier = Modifier.width(12.dp))
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = TextStyle(color = SoftyFyColors.Fg, fontSize = 16.sp),
            cursorBrush = SolidColor(SoftyFyColors.Accent),
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.None,
                autoCorrectEnabled = false,
                imeAction = ImeAction.Search,
            ),
            keyboardActions = KeyboardActions(onSearch = { onSubmit() }),
            modifier = Modifier.weight(1f),
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (value.text.isEmpty()) {
                        Text(placeholder, color = Color(0xFF53605A), fontSize = 14.sp)
                    }
                    inner()
                }
            },
        )
        if (value.text.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Color.Transparent)
                    .clickable(onClick = onClear),
                contentAlignment = Alignment.Center,
            ) {
                PwaIcon(com.softyfy.app.R.drawable.ic_close, tint = Color(0xFFAAAAAA), size = 20.dp)
            }
        }
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(SoftyFyColors.Accent)
                .clickable(onClick = onSubmit),
            contentAlignment = Alignment.Center,
        ) {
            PwaIcon(com.softyfy.app.R.drawable.ic_search, tint = SoftyFyColors.Base, size = 18.dp)
        }
    }
}

/** Metro header action matching .metro-mobile-actions a/button */
@Composable
fun MetroHeaderAction(
    iconRes: Int,
    label: String,
    onClick: () -> Unit,
    tint: Color = SoftyFyColors.Fg,
    active: Boolean = false,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(if (active) SoftyFyColors.Elevated else Color.Transparent)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        PwaIcon(
            res = iconRes,
            contentDescription = label,
            tint = if (active) SoftyFyColors.Accent else tint,
            size = 20.dp,
        )
    }
}

/** Metro empty state matching .sonic-empty */
@Composable
fun MetroEmptyState(
    title: String,
    subtitle: String,
    iconRes: Int = com.softyfy.app.R.drawable.ic_music,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth().padding(vertical = 28.dp, horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(54.dp)
                .clip(RoundedCornerShape(17.dp))
                .background(SoftyFyColors.Surface)
                .border(BorderStroke(1.dp, SoftyFyColors.Accent.copy(alpha = 0.15f)), RoundedCornerShape(17.dp)),
            contentAlignment = Alignment.Center,
        ) {
            PwaIcon(iconRes, tint = SoftyFyColors.Accent, size = 23.dp)
        }
        Spacer(modifier = Modifier.height(12.dp))
        Text(title, color = SoftyFyColors.Fg, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            subtitle,
            color = SoftyFyColors.Muted,
            fontSize = 12.sp,
            textAlign = TextAlign.Center,
        )
    }
}

/** Equalizer bars for now playing / mini player */
@Composable
fun EqualizerBars(
    active: Boolean,
    color: Color = SoftyFyColors.Accent,
    sizeScale: Float = 1f,
    modifier: Modifier = Modifier,
) {
    val barWidth = (2 * sizeScale).dp
    val transition = rememberInfiniteTransition(label = "playing-equalizer")
    val barScales = listOf(0, 140, 280).mapIndexed { index, delayMs ->
        if (active) {
            transition.animateFloat(
                initialValue = 0.28f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 430, delayMillis = delayMs),
                    repeatMode = RepeatMode.Reverse,
                ),
                label = "equalizer-bar-$index",
            ).value
        } else {
            0.55f
        }
    }
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy((2 * sizeScale).dp),
    ) {
        val heights = listOf(14f, 14f, 14f)
        heights.forEachIndexed { index, h ->
            Box(
                modifier = Modifier
                    .width(barWidth)
                    .height((h * sizeScale * barScales[index]).dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(color),
            )
        }
    }
}

/** Metro quick item (song/album card) matching .metro-quick-item / .metro-song-card */
@Composable
fun MetroQuickItem(
    title: String,
    subtitle: String,
    coverUrl: String? = null,
    onClick: () -> Unit,
    isCurrent: Boolean = false,
    isPlaying: Boolean = false,
    isLoading: Boolean = false,
    modifier: Modifier = Modifier,
    showPlayIcon: Boolean = true,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(7.dp))
            .background(if (isCurrent) Color(0xFF2A1A1A) else SoftyFyColors.Surface)
            .clickable(onClick = onClick),
    ) {
        // Cover art
        if (coverUrl != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(7.dp)),
            ) {
                androidx.compose.foundation.Image(
                    painter = rememberAsyncImagePainter(coverUrl),
                    contentDescription = "",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        // Overlay with text
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 7.dp),
            contentAlignment = Alignment.BottomStart,
        ) {
            Column {
                Text(
                    title,
                    color = SoftyFyColors.Fg,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    subtitle,
                    color = SoftyFyColors.Muted,
                    fontSize = 8.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        // Playing indicator
        if (isLoading) {
            CircularProgressIndicator(
                color = SoftyFyColors.Accent,
                strokeWidth = 2.dp,
                modifier = Modifier.align(Alignment.TopEnd).padding(7.dp).size(19.dp),
            )
        } else if (isPlaying) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(7.dp),
            ) {
                EqualizerBars(active = true, sizeScale = 0.8f)
            }
        }

        // Play icon
        if (showPlayIcon && !isPlaying) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(6.dp)
                    .size(15.dp),
                contentAlignment = Alignment.Center,
            ) {
                PwaIcon(
                    com.softyfy.app.R.drawable.ic_play,
                    tint = SoftyFyColors.Muted,
                    size = 15.dp,
                )
            }
        }
    }
}

/** Metro album tile matching .metro-album-tile */
@Composable
fun MetroAlbumTile(
    title: String,
    subtitle: String,
    coverUrl: String? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(8.dp))
            .background(SoftyFyColors.Base)
            .clickable(onClick = onClick),
    ) {
        if (coverUrl != null) {
            androidx.compose.foundation.Image(
                painter = rememberAsyncImagePainter(coverUrl),
                contentDescription = "",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Transparent, Color(0xD9000000))
                    )
                )
                .padding(horizontal = 10.dp, vertical = 7.dp),
            contentAlignment = Alignment.BottomStart,
        ) {
            Column {
                Text(
                    title,
                    color = SoftyFyColors.Fg,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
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
}
