package com.asmr.player.playback

import android.content.Context
import androidx.annotation.StringRes
import androidx.media3.common.Player
import com.asmr.player.R
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class PlaybackInterruptionReason(@StringRes val label: Int) {
    AudioOutputDisconnected(R.string.playback_interruption_output),
    AudioFocus(R.string.playback_interruption_focus),
    Rebuffering(R.string.playback_rebuffering),
    SleepTimer(R.string.playback_interruption_timer),
    NetworkRecoveryFailed(R.string.playback_interruption_network),
    Unknown(R.string.playback_interruption_unknown)
}

data class PlaybackInterruption(val reason: PlaybackInterruptionReason, val timestampMs: Long)

internal fun interruptionReasonForAutomaticPause(reason: Int): PlaybackInterruptionReason? = when (reason) {
    Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY -> PlaybackInterruptionReason.AudioOutputDisconnected
    Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS -> PlaybackInterruptionReason.AudioFocus
    Player.PLAY_WHEN_READY_CHANGE_REASON_SUPPRESSED_TOO_LONG -> PlaybackInterruptionReason.Unknown
    else -> null
}

@Singleton
class PlaybackInterruptionStore @Inject constructor(@ApplicationContext context: Context) {
    private val preferences = context.getSharedPreferences("playback_interruption", Context.MODE_PRIVATE)
    private val current = MutableStateFlow(
        preferences.getLong("timestamp", 0L).takeIf { it > 0 }?.let { timestamp ->
            val reason = PlaybackInterruptionReason.entries.firstOrNull {
                it.name == preferences.getString("reason", null)
            } ?: PlaybackInterruptionReason.Unknown
            PlaybackInterruption(reason, timestamp)
        }
    )
    val latest = current.asStateFlow()

    fun record(reason: PlaybackInterruptionReason) {
        val timestamp = System.currentTimeMillis()
        preferences.edit().putString("reason", reason.name).putLong("timestamp", timestamp).apply()
        current.value = PlaybackInterruption(reason, timestamp)
    }
}
