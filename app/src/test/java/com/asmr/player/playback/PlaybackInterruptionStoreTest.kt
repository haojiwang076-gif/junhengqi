package com.asmr.player.playback

import android.content.Context
import androidx.media3.common.Player
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, application = com.asmr.player.LocalizedTestApplication::class, sdk = [34])
class PlaybackInterruptionStoreTest {
    @Test
    fun lastInterruptionSurvivesStoreRecreation() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = PlaybackInterruptionStore(context)
        assertNull(store.latest.value)
        store.record(PlaybackInterruptionReason.SleepTimer)
        store.record(PlaybackInterruptionReason.NetworkRecoveryFailed)

        val restored = PlaybackInterruptionStore(context).latest.value
        assertNotNull(restored)
        assertEquals(PlaybackInterruptionReason.NetworkRecoveryFailed, restored?.reason)
        assertEquals(store.latest.value, restored)
    }

    @Test
    fun manualPauseAndTrackEndAreNotInterruptions() {
        assertNull(interruptionReasonForAutomaticPause(Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST))
        assertNull(interruptionReasonForAutomaticPause(Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM))
        assertNull(interruptionReasonForAutomaticPause(Player.PLAY_WHEN_READY_CHANGE_REASON_REMOTE))
        assertEquals(
            PlaybackInterruptionReason.AudioOutputDisconnected,
            interruptionReasonForAutomaticPause(Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY)
        )
    }
}
