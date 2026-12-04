package com.asmr.player.playback

import androidx.media3.common.Player
import java.lang.reflect.Proxy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Test

class FadingPlayerTest {
    @Test
    fun audioFocusDuckingPreservesUserVolumeAndFadeProgress() {
        var outputVolume = 1f
        val underlying = Proxy.newProxyInstance(
            Player::class.java.classLoader,
            arrayOf(Player::class.java),
        ) { _, method, arguments ->
            when (method.name) {
                "addListener" -> null
                "setVolume" -> {
                    outputVolume = arguments.single() as Float
                    null
                }
                else -> error("Unexpected player method: ${method.name}")
            }
        } as Player
        val player = FadingPlayer(underlying, VolumeFader(CoroutineScope(Dispatchers.Unconfined)), 0, 0, 0, 0)
        player.setBaseVolume(0.8f)
        player.volume = 0.5f
        assertEquals(0.4f, outputVolume, 0.001f)

        player.setAudioFocusVolumeMultiplier(0.2f)
        assertEquals(0.08f, outputVolume, 0.001f)
        player.volume = 0.75f
        player.setBaseVolume(0.6f)
        assertEquals(0.09f, outputVolume, 0.001f)

        player.setAudioFocusVolumeMultiplier(1f)
        assertEquals(0.45f, outputVolume, 0.001f)
        assertEquals(0.75f, player.volume, 0.001f)
    }
}
