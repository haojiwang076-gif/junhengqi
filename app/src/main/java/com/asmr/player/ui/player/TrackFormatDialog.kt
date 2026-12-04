package com.asmr.player.ui.player

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.media3.common.MediaItem
import com.asmr.player.R
import com.asmr.player.i18n.appString
import com.asmr.player.ui.common.rememberAudioMetadata

private val audioExtensions = setOf("mp3", "mp2", "wav", "wave", "flac", "aac", "m4a", "m4b", "mp4", "ogg", "opus", "oga", "aif", "aiff", "alac", "wma", "webm", "mka", "mkv", "ape", "dsf", "dff")

@Composable
internal fun rememberTrackFormat(item: MediaItem?): TrackFormat {
    val config = item?.localConfiguration
    val uri = config?.uri ?: item?.requestMetadata?.mediaUri
    val metadata = rememberAudioMetadata(uri?.toString() ?: item?.mediaId.orEmpty())
    val extension = sequenceOf(uri?.lastPathSegment, item?.mediaMetadata?.title?.toString())
        .filterNotNull()
        .map { it.substringAfterLast('.', "").trim().lowercase() }
        .firstOrNull { it in audioExtensions }
    val codec = when (val mime = (metadata?.mimeType ?: config?.mimeType)?.lowercase()) {
        "audio/mpeg" -> "MPEG Audio"
        "audio/mp4a-latm", "audio/aac" -> "AAC"
        "audio/raw" -> "PCM"
        "audio/flac", "audio/x-flac" -> "FLAC"
        else -> mime?.takeIf { it.startsWith("audio/") }
    }
    return TrackFormat(extension?.uppercase(), codec)
}

internal data class TrackFormat(val extension: String?, val codec: String?)

@Composable
internal fun TrackFormatDialog(format: TrackFormat, onDismiss: () -> Unit) {
    val unknown = appString(R.string.track_format_unknown)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(appString(R.string.track_format_title)) },
        text = {
            Column {
                Text(appString(R.string.track_extension) + " · " + (format.extension ?: unknown))
                Text(appString(R.string.track_codec) + " · " + (format.codec ?: unknown))
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(appString(R.string.ui_close)) } }
    )
}
