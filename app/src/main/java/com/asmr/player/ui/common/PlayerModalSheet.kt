package com.asmr.player.ui.common

import android.os.Build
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

private const val PlayerModalSheetMaxHeightFraction = 0.75f

internal fun playerModalSheetMaxHeightDp(screenHeightDp: Int): Float =
    screenHeightDp.coerceAtLeast(0) * PlayerModalSheetMaxHeightFraction

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlayerModalSheet(
    onDismissRequest: () -> Unit,
    glass: Boolean = false,
    containerColor: Color = MaterialTheme.colorScheme.background,
    contentColor: Color = MaterialTheme.colorScheme.onBackground,
    content: @Composable (maxHeight: Dp) -> Unit
) {
    val configuration = LocalConfiguration.current
    val maxHeight = playerModalSheetMaxHeightDp(configuration.screenHeightDp).dp
    val shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)

    val blurred = Build.VERSION.SDK_INT >= 31 && LocalView.current.isHardwareAccelerated
    val surface = if (glass) {
        Modifier.liquidGlass(shape, containerColor.copy(alpha = if (blurred) 0.57f else 0.86f), useBackdrop = false)
    } else Modifier

    key(configuration.screenWidthDp, configuration.screenHeightDp) {
        val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val scope = rememberCoroutineScope()
        ModalBottomSheet(
            onDismissRequest = onDismissRequest,
            sheetMaxWidth = if (LocalTabletLayout.current.isTablet) 560.dp else 640.dp,
            sheetState = state,
            shape = shape,
            containerColor = if (glass) Color.Transparent else containerColor,
            dragHandle = if (glass) null else ({ BottomSheetDefaults.DragHandle() }),
            contentColor = contentColor,
            scrimColor = Color.Black.copy(alpha = 0.32f),
            windowInsets = WindowInsets(0, 0, 0, 0)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .then(surface)
                    .windowInsetsPadding(StableWindowInsets.navigationBars)
            ) {
                if (glass) {
                    BottomSheetDefaults.DragHandle(
                        modifier = Modifier.clickable(onClickLabel = stringResource(R.string.ui_close)) {
                            scope.launch {
                                state.hide()
                                if (!state.isVisible) onDismissRequest()
                            }
                        }
                    )
                }
                Box(Modifier.heightIn(max = maxHeight)) { content(maxHeight) }
            }
        }
    }
}
