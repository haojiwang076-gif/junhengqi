package com.asmr.player.ui.common

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.performClick
import com.asmr.player.ui.createEaraComposeRule
import com.asmr.player.ui.theme.AsmrPlayerTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DiscreetModeButtonTest {
    @get:Rule val compose = createEaraComposeRule()

    @Test
    fun quickToggleWritesSharedStateAndTracksExternalChanges() {
        val enabled = mutableStateOf(false)
        compose.setContent {
            CompositionLocalProvider(
                LocalHideArtwork provides enabled.value,
                LocalSetDiscreetMode provides { enabled.value = it }
            ) {
                AsmrPlayerTheme { DiscreetModeButton() }
            }
        }
        compose.onNode(isToggleable()).assertIsOff().performClick().assertIsOn()
        compose.runOnIdle { enabled.value = false }
        compose.onNode(isToggleable()).assertIsOff()
    }
}
