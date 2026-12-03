package com.asmr.player.ui.common

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.asmr.player.R
import com.asmr.player.ui.theme.AsmrTheme

@Composable
fun DiscPlaceholder(
    modifier: Modifier = Modifier,
    cornerRadius: Int = 6
) {
    val shape = RoundedCornerShape(cornerRadius.dp)
    val colors = AsmrTheme.colorScheme
    if (LocalHideArtwork.current) {
        Box(modifier.background(colors.surfaceVariant, shape))
        return
    }
    val placeholderRes = if (colors.isDark) {
        R.drawable.image_empty_dark
    } else {
        R.drawable.image_empty_light
    }
    val cachedBitmap = DiscPlaceholderBitmapCache.get(placeholderRes)
    val placeholderPainter = if (cachedBitmap != null) {
        remember(cachedBitmap) { BitmapPainter(cachedBitmap) }
    } else {
        painterResource(placeholderRes)
    }

    Box(
        modifier = modifier
            .clip(shape)
    ) {
        Image(
            painter = placeholderPainter,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
    }
}

