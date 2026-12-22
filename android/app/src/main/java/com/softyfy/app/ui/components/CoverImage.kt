package com.softyfy.app.ui.components

import android.net.Uri
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.softyfy.app.R

@Composable
fun CoverImage(
    uri: Uri?,
    size: Dp,
    modifier: Modifier = Modifier,
    corner: Dp = 10.dp,
    circle: Boolean = false,
    contentDescription: String? = null,
) {
    AsyncImage(
        model = uri ?: R.drawable.ic_launcher_foreground,
        contentDescription = contentDescription,
        modifier = modifier
            .size(size)
            .clip(if (circle) CircleShape else RoundedCornerShape(corner)),
        placeholder = painterResource(R.drawable.ic_launcher_foreground),
        error = painterResource(R.drawable.ic_launcher_foreground),
        contentScale = ContentScale.Crop,
    )
}
