package com.asmr.player.ui.common

import android.os.Build
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.asmr.player.R
import kotlinx.coroutines.launch

internal class PlayerSheetBackdrop {
    private val visibleSheets = mutableStateMapOf<Any, Float>()
    val fraction: Float get() = visibleSheets.values.maxOrNull() ?: 0f

    fun update(key: Any, fraction: Float) { visibleSheets[key] = fraction.coerceIn(0f, 1f) }
    fun remove(key: Any) { visibleSheets.remove(key) }
}

internal val LocalPlayerSheetBackdrop = compositionLocalOf<PlayerSheetBackdrop?> { null }

private const val PlayerModalSheetMaxHeightFraction = 0.75f

internal fun playerModalSheetMaxHeightDp(screenHeightDp: Int): Float =
    screenHeightDp.coerceAtLeast(0) * PlayerModalSheetMaxHeightFraction

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlayerModalSheet(
    onDismissRequest: () -> Unit,
    containerColor: Color = MaterialTheme.colorScheme.background,
    contentColor: Color = MaterialTheme.colorScheme.onBackground,
    content: @Composable (maxHeight: Dp) -> Unit
) {
    val configuration = LocalConfiguration.current
    val maxHeight = playerModalSheetMaxHeightDp(configuration.screenHeightDp).dp
    val shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)

    val blurred = Build.VERSION.SDK_INT >= 31 && LocalView.current.isHardwareAccelerated
    val dark = com.asmr.player.ui.theme.AsmrTheme.colorScheme.isDark
    val tintAlpha = when {
        !blurred -> 0.89f
        dark -> 0.78f
        else -> 0.72f
    }
    val surface = Modifier.liquidGlass(shape, containerColor.copy(alpha = tintAlpha), useBackdrop = false)

    key(configuration.screenWidthDp, configuration.screenHeightDp) {
        val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val scope = rememberCoroutineScope()
        val backdrop = LocalPlayerSheetBackdrop.current
        val sheetKey = remember { Any() }
        DisposableEffect(backdrop, sheetKey) {
            onDispose { backdrop?.remove(sheetKey) }
        }
        ModalBottomSheet(
            onDismissRequest = onDismissRequest,
            sheetMaxWidth = if (LocalTabletLayout.current.isTablet) 560.dp else 640.dp,
            sheetState = state,
            shape = shape,
            containerColor = Color.Transparent,
            dragHandle = null,
            contentColor = contentColor,
            scrimColor = Color.Black.copy(alpha = 0.32f),
            windowInsets = WindowInsets(0, 0, 0, 0)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .onGloballyPositioned { coordinates ->
                        val visibleHeight = coordinates.findRootCoordinates().size.height - coordinates.positionInRoot().y
                        backdrop?.update(sheetKey, visibleHeight / coordinates.size.height.coerceAtLeast(1))
                    }
                    .then(surface)
                    .windowInsetsPadding(StableWindowInsets.navigationBars)
            ) {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    BottomSheetDefaults.DragHandle(
                        modifier = Modifier.clickable(onClickLabel = stringResource(R.string.ui_close)) {
                            scope.launch {
                                state.hide()
                                if (!state.isVisible) onDismissRequest()
                            }
                        }
                    )
                    DiscreetModeButton(Modifier.align(Alignment.CenterEnd))
                }
                Box(Modifier.heightIn(max = maxHeight)) { content(maxHeight) }
            }
        }
    }
}
