package com.asmr.player.ui.common

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconToggleButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.asmr.player.R
import com.asmr.player.i18n.appString
import com.asmr.player.ui.theme.AsmrTheme

internal val LocalSetDiscreetMode = staticCompositionLocalOf<((Boolean) -> Unit)?> { null }

@Composable
internal fun DiscreetModeButton(modifier: Modifier = Modifier) {
    val setMode = LocalSetDiscreetMode.current ?: return
    val checked = LocalHideArtwork.current
    val colors = AsmrTheme.colorScheme
    IconToggleButton(checked, setMode, modifier.size(44.dp)) {
        Box(
            Modifier.size(34.dp).liquidGlass(
                CircleShape,
                if (checked) colors.primary else colors.surface.copy(alpha = 0.52f),
                useBackdrop = false
            ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                if (checked) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                appString(R.string.ui_privacy_mode),
                Modifier.size(19.dp),
                tint = if (checked) colors.onPrimary else colors.onSurface
            )
        }
    }
}
