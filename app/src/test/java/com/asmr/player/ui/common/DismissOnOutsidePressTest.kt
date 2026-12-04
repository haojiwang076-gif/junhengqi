package com.asmr.player.ui.common

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.asmr.player.ui.createEaraComposeRule
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DismissOnOutsidePressTest {
    @get:Rule val compose = createEaraComposeRule()

    @Test
    fun outsidePressDismissesVolumeControlsAndStillClicksPlayback() {
        var dismissals = 0
        var volumeClicks = 0
        var playbackClicks = 0

        compose.setContent {
            var protectedBounds by remember { mutableStateOf<Rect?>(null) }
            var volumeExpanded by remember { mutableStateOf(true) }
            Row(
                Modifier.dismissOnOutsidePress(
                    protectedBounds = protectedBounds.takeIf { volumeExpanded },
                    onDismiss = {
                        dismissals++
                        volumeExpanded = false
                    }
                )
            ) {
                Box(
                    Modifier.size(48.dp)
                        .onGloballyPositioned { protectedBounds = it.boundsInRoot() }
                        .clickable { volumeClicks++ }
                        .testTag("volume")
                )
                Box(Modifier.size(48.dp).clickable { playbackClicks++ }.testTag("playback"))
            }
        }

        compose.onNodeWithTag("volume").performTouchInput { click() }
        assertEquals(1, volumeClicks)
        assertEquals(0, dismissals)

        compose.onNodeWithTag("playback").performTouchInput { click() }
        assertEquals(1, dismissals)
        assertEquals(1, playbackClicks)
    }
}
