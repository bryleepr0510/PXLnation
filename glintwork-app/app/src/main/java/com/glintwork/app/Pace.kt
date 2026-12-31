package com.glintwork.app

import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.delay

/** Runs [draw] [fps] times a second at most. Everything that asks for the same speed gets the same frames, so together they never add up to more. */
suspend fun paced(fps: Int = 60, draw: (Long) -> Unit) {
    val slot = 1_000_000_000L / fps; var last = -1L
    while (true) { withFrameNanos { val now = (it + 2_000_000) / slot; if (now != last) { last = now; draw(it) } }; delay(slot / 2_000_000) }
}
