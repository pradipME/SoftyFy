package com.softyfy.app.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Composable
fun LoadingBlock(modifier: Modifier = Modifier, radius: Int = 8) {
    val transition = rememberInfiniteTransition(label = "skeleton")
    val alpha = transition.animateFloat(
        initialValue = 0.38f,
        targetValue = 0.78f,
        animationSpec = infiniteRepeatable(tween(850), RepeatMode.Reverse),
        label = "skeleton-alpha",
    )
    Box(
        modifier = modifier.clip(RoundedCornerShape(radius.dp))
            .background(Color(0xFF55515C).copy(alpha = alpha.value)),
    )
}

@Composable
fun SongListSkeleton(count: Int = 5) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        repeat(count) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                LoadingBlock(Modifier.size(48.dp), 8)
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    LoadingBlock(Modifier.fillMaxWidth(.72f).height(12.dp), 5)
                    LoadingBlock(Modifier.fillMaxWidth(.44f).height(9.dp), 5)
                }
                LoadingBlock(Modifier.size(28.dp), 14)
            }
        }
    }
}

@Composable
fun ShelfSkeleton(titleWidth: Int = 132) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        LoadingBlock(Modifier.width((titleWidth / 2).dp).height(7.dp), 4)
        LoadingBlock(Modifier.width(titleWidth.dp).height(19.dp), 5)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(4) {
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    LoadingBlock(Modifier.size(142.dp), 8)
                    LoadingBlock(Modifier.width(120.dp).height(9.dp), 4)
                    LoadingBlock(Modifier.width(78.dp).height(7.dp), 4)
                }
            }
        }
    }
}

@Composable
fun DetailLoadingSkeleton() {
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            LoadingBlock(Modifier.size(100.dp), 14)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                LoadingBlock(Modifier.width(70.dp).height(8.dp), 4)
                LoadingBlock(Modifier.fillMaxWidth().height(24.dp), 6)
                LoadingBlock(Modifier.fillMaxWidth(.68f).height(12.dp), 5)
            }
        }
        repeat(5) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                LoadingBlock(Modifier.size(44.dp), 8)
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    LoadingBlock(Modifier.fillMaxWidth(.7f).height(11.dp), 4)
                    LoadingBlock(Modifier.fillMaxWidth(.43f).height(8.dp), 4)
                }
            }
        }
    }
}
