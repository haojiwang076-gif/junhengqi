package com.asmr.player.ui.player

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import com.asmr.player.R
import com.asmr.player.i18n.appString
import com.asmr.player.playback.PlaybackInterruption
import java.util.Date

@Composable
internal fun PlaybackInterruptionDialog(interruption: PlaybackInterruption?, onDismiss: () -> Unit) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(appString(R.string.playback_interruption_title)) },
        text = {
            if (interruption == null) {
                Text(appString(R.string.playback_interruption_empty))
            } else {
                val time = Date(interruption.timestampMs)
                val dateText = android.text.format.DateFormat.getDateFormat(context).format(time)
                val timeText = android.text.format.DateFormat.getTimeFormat(context).format(time)
                Column {
                    Text(appString(interruption.reason.label))
                    Text(appString(R.string.playback_interruption_timestamp, dateText, timeText))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(appString(R.string.ui_close)) }
        }
    )
}
