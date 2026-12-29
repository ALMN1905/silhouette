package org.siloserver.silo.common.player

import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.flow.StateFlow
import org.siloserver.silo.common.R
import org.siloserver.silo.common.player.audio.AudioPassthroughPreference

/**
 * Whether passthrough is turned off but this track still goes out as a
 * bitstream because the app has no decoder for it. A track the app can decode
 * may still be on passthrough right after the switch is flipped, until the
 * track changes; that is not reported.
 */
internal fun passthroughFallback(
    passthroughDisabled: Boolean,
    output: AudioOutput?,
    canDecode: (String) -> Boolean,
): Boolean {
    val mimeType = output?.inputMimeType ?: return false
    return passthroughDisabled && output.path == AudioOutputPath.Passthrough && !canDecode(mimeType)
}

/**
 * Says once per title and format that a track stayed on passthrough.
 * [mediaKey] names the title that is playing.
 */
@Composable
fun PassthroughFallbackNotice(
    preference: AudioPassthroughPreference,
    audioOutput: StateFlow<AudioOutput?>,
    mediaKey: () -> Any?,
) {
    val context = LocalContext.current
    val output by audioOutput.collectAsState()
    val told = remember { mutableSetOf<String>() }
    // Keyed on the output only: flipping the switch must not report the track already playing.
    LaunchedEffect(output) {
        val current = output ?: return@LaunchedEffect
        if (passthroughFallback(preference.passthroughDisabled.value, current, FfmpegAudioSupport::supportsMimeType) &&
            told.add("${mediaKey()}|${current.inputMimeType}")
        ) {
            Toast.makeText(context, R.string.player_audioPassthrough_cannotDecode, Toast.LENGTH_LONG).show()
        }
    }
}
