package com.glintwork.app

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

private fun line(path: String) = ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
    .addPath(addPathNodes(path), stroke = SolidColor(Color.Black), strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round).build()

/** PXLnation's own line icons. */
object Icons {
    val battery = line("M5 8h12a2 2 0 0 1 2 2v4a2 2 0 0 1 -2 2h-12a2 2 0 0 1 -2 -2v-4a2 2 0 0 1 2 -2zM21.5 11v2M7 11v2M10.5 11v2")
    val signal = line("M5 19v-3M10 19v-7M15 19v-10M20 19v-14")
    val plane = line("M12 3a1.6 1.6 0 0 1 1.6 1.6V9.5l7 4v2l-7 -2v4.5l2 1.5v1.5l-3.600 -1l-3.600 1v-1.500l2 -1.500v-4.500l-7 2v-2l7 -4V4.600a1.600 1.600 0 0 1 1.600 -1.600z")
    val blue = line("M7 8l10 8l-5 4v-16l5 4l-10 8")
    val phones = line("M4 15v-3a8 8 0 0 1 16 0v3M4 15a2 2 0 0 1 2 -1h1v6h-1a2 2 0 0 1 -2 -2zM20 15a2 2 0 0 0 -2 -1h-1v6h1a2 2 0 0 0 2 -2z")
    val spot = line("M10.500 13a1.500 1.500 0 1 0 3 0a1.500 1.500 0 1 0 -3 0zM8.500 16.500a5 5 0 1 1 7 0M6 19a8.500 8.500 0 1 1 12 0")
    val cast = line("M4 9v-2a2 2 0 0 1 2 -2h12a2 2 0 0 1 2 2v10a2 2 0 0 1 -2 2h-4M4 12.500a6.500 6.500 0 0 1 6.500 6.500M4 16a3 3 0 0 1 3 3")
    val home = line("M4 11l8-7 8 7v8a1 1 0 0 1-1 1h-4v-6H9v6H5a1 1 0 0 1-1-1z")
    val lock = line("M7 11h10a2 2 0 0 1 2 2v5a2 2 0 0 1 -2 2h-10a2 2 0 0 1 -2 -2v-5a2 2 0 0 1 2 -2zM8 11V8a4 4 0 0 1 8 0v3")
    val light = line("M8.5 12a3.5 3.5 0 1 0 7 0a3.5 3.5 0 1 0 -7 0zM12 3v2M12 19v2M3 12h2M19 12h2M5.6 5.6L7 7M17 17l1.4 1.4M18.4 5.6L17 7M7 17l-1.4 1.4")
    val pill = line("M7 8h10a4 4 0 0 1 4 4v0a4 4 0 0 1 -4 4h-10a4 4 0 0 1 -4 -4v-0a4 4 0 0 1 4 -4zM15.5 12a1 1 0 1 0 2 0a1 1 0 1 0 -2 0z")
    val swipe = line("M4 4v16M9 12h11M16 8l4 4-4 4")
    val swipeLeft = line("M20 4v16M15 12H4M8 8l-4 4 4 4")
    val sound = line("M4 10v4h4l5 4V6l-5 4zM17 9a4 4 0 0 1 0 6")
    val shield = line("M12 3l7 3v5c0 5-3 8-7 10-4-2-7-5-7-10V6z")
    val loop = line("M5 12a7 7 0 0 1 12-5l2 2M19 5v4h-4M19 12a7 7 0 0 1-12 5l-2-2M5 19v-4h4")
    val day = line("M6 6h12a2 2 0 0 1 2 2v10a2 2 0 0 1 -2 2h-12a2 2 0 0 1 -2 -2v-10a2 2 0 0 1 2 -2zM4 11h16M8 4v4M16 4v4")
    val grid = line("M6 4h3a2 2 0 0 1 2 2v3a2 2 0 0 1 -2 2h-3a2 2 0 0 1 -2 -2v-3a2 2 0 0 1 2 -2zM16.5 4h0a3.5 3.5 0 0 1 3.5 3.5v0a3.5 3.5 0 0 1 -3.5 3.5h-0a3.5 3.5 0 0 1 -3.5 -3.5v-0a3.5 3.5 0 0 1 3.5 -3.5zM7.5 13h0a3.5 3.5 0 0 1 3.5 3.5v0a3.5 3.5 0 0 1 -3.5 3.5h-0a3.5 3.5 0 0 1 -3.5 -3.5v-0a3.5 3.5 0 0 1 3.5 -3.5zM15 13h3a2 2 0 0 1 2 2v3a2 2 0 0 1 -2 2h-3a2 2 0 0 1 -2 -2v-3a2 2 0 0 1 2 -2z")
    val gear = line("M10.40 5.60L10.59 3.11L13.41 3.11L13.60 5.60L15.40 6.34L17.29 4.72L19.28 6.71L17.66 8.60L18.40 10.40L20.89 10.59L20.89 13.41L18.40 13.60L17.66 15.40L19.28 17.29L17.29 19.28L15.40 17.66L13.60 18.40L13.41 20.89L10.59 20.89L10.40 18.40L8.60 17.66L6.71 19.28L4.72 17.29L6.34 15.40L5.60 13.60L3.11 13.41L3.11 10.59L5.60 10.40L6.34 8.60L4.72 6.71L6.71 4.72L8.60 6.34zM9.2 12a2.8 2.8 0 1 0 5.6 0a2.8 2.8 0 1 0 -5.6 0z")
    val drop = line("M12 3c4 5 6 7.500 6 11a6 6 0 0 1-12 0c0-3.500 2-6 6-11z")
    val heart = line("M12 20C5 15 3 12 3 9a4.500 4.500 0 0 1 9-1 4.500 4.500 0 0 1 9 1c0 3-2 6-9 11z")
    val back = line("M19 12H5M11 6l-6 6 6 6")
    val share = line("M8.700 10.700l6.600-3.800M8.700 13.300l6.600 3.800M6 9a3 3 0 1 0 0 6 3 3 0 0 0 0-6zM18 3a3 3 0 1 0 0 6 3 3 0 0 0 0-6zM18 15a3 3 0 1 0 0 6 3 3 0 0 0 0-6z")
    val next = line("M9 5l7 7-7 7")
    val dots = line("M12 5.5a.6 .6 0 1 0 .01 0M12 11.5a.6 .6 0 1 0 .01 0M12 17.5a.6 .6 0 1 0 .01 0")
    val sweep = line("M9 6h11M6.5 12h11M4 18h11")
    val cards = line("M6 11h12a2 2 0 0 1 2 2v4a2 2 0 0 1 -2 2h-12a2 2 0 0 1 -2 -2v-4a2 2 0 0 1 2 -2zM6.5 8h11M8.5 5h7")
    val check = line("M5 12.500l4.500 4.500L19 7.500")
    val search = line("M5 11a6 6 0 1 0 12 0a6 6 0 1 0 -12 0zM16 16l4 4")
    val wifi = line("M3 9a13 13 0 0 1 18 0M6 13a8 8 0 0 1 12 0M9.500 16.500a4 4 0 0 1 5 0M11.4 20a0.6 0.6 0 1 0 1.2 0a0.6 0.6 0 1 0 -1.2 0z")
    val bell = line("M6 17V11a6 6 0 0 1 12 0v6l1.500 1.500h-15zM10 21h4")
    val user = line("M8 8a4 4 0 1 0 8 0a4 4 0 1 0 -8 0zM4 20c1-4 4-6 8-6s7 2 8 6")
    val bolt = line("M13 3L5 14h6l-1 7 8-11h-6z")
    val timer = line("M5 13a7 7 0 1 0 14 0a7 7 0 1 0 -14 0zM12 9.500V13l2.500 1.500M10 3h4")
    val note = line("M9 17.500V6l10-2v11.500M4 17.500a2.500 2.500 0 1 0 5 0a2.500 2.500 0 1 0 -5 0zM14 15.500a2.500 2.500 0 1 0 5 0a2.500 2.500 0 1 0 -5 0z")
    val play = line("M8 5.500l11 6.500-11 6.500z")
    val pause = line("M8 6v12M16 6v12")
    val previous = line("M18 6l-9 6 9 6zM6 6v12")
    val send = line("M4 12l16-7-5 15-4-6zM11 14l9-9")
    val following = line("M6 6l9 6-9 6zM18 6v12")
    val up = line("M12 19V5M6 11l6-6 6 6")
    val down = line("M12 5v14M6 13l6 6 6-6")
    val mic = line("M9 6a3 3 0 0 1 6 0v5a3 3 0 0 1-6 0zM6 11a6 6 0 0 0 12 0M12 17v4")
    val camera = line("M4 8h3l2-3h6l2 3h3v11H4zM9 13a3 3 0 1 0 6 0a3 3 0 1 0-6 0")
    val record = line("M4 12a8 8 0 1 0 16 0a8 8 0 1 0 -16 0zM9 12a3 3 0 1 0 6 0a3 3 0 1 0 -6 0")
    val call = line("M6 4h3l2 5-2.500 1.500a11 11 0 0 0 5 5L15 13l5 2v3a2 2 0 0 1-2 2A16 16 0 0 1 4 6a2 2 0 0 1 2-2z")
    val mute = line("M4 9.500v5h3.500l4.500 4V5.500L7.500 9.500zM16 10l4 4M20 10l-4 4")
    val text = line("M5 6h14M5 11h14M5 16h9")
    val code = line("M4 4h6v6H4zM14 4h6v6h-6zM4 14h6v6H4zM14 14h2v2M20 14v2M14 20h2M20 20h-1.500")
    val moon = line("M20 14A8 8 0 0 1 10 4a8 8 0 1 0 10 10z")
}
