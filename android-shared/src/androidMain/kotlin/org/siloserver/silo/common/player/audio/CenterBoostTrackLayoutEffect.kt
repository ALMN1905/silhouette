package org.siloserver.silo.common.player.audio

import androidx.annotation.OptIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.media3.common.util.UnstableApi

/** Tells the boost the layout of the track that plays, again on every track change. */
@OptIn(UnstableApi::class)
@Composable
fun CenterBoostTrackLayoutEffect(processor: CenterBoostAudioProcessor, layout: String?) {
    LaunchedEffect(processor, layout) { processor.setTrackLayout(layout) }
}
