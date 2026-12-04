package com.asmr.player.ui.common

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned

/** Observe presses on the surrounding content without stealing its touch events. */
@Composable
internal fun Modifier.dismissOnOutsidePress(
    protectedBounds: Rect?,
    onDismiss: () -> Unit,
): Modifier {
    if (protectedBounds == null || protectedBounds.isEmpty) return this

    val latestBounds = rememberUpdatedState(protectedBounds)
    val latestDismiss = rememberUpdatedState(onDismiss)
    val coordinates = remember { arrayOfNulls<LayoutCoordinates>(1) }
    return onGloballyPositioned { coordinates[0] = it }
        .pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                val layout = coordinates[0]?.takeIf { it.isAttached } ?: return@awaitEachGesture
                if (!latestBounds.value.contains(layout.localToRoot(down.position))) {
                    // Keep the observer attached until the underlying control handles release.
                    do {
                        val event = awaitPointerEvent(PointerEventPass.Final)
                    } while (event.changes.any { it.pressed })
                    latestDismiss.value()
                }
            }
        }
}
