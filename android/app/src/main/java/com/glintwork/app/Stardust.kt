@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
package com.glintwork.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp

/** Where Stardust can show. Each one keeps its own switch, all share the colors, strength and reach. */
private val Places = listOf("cap" to "Event Horizon", "deck" to "Constellation")

@Composable fun StardustScreen(route: String, open: (String) -> Unit, back: () -> Unit) { val x = LocalContext.current; val k = CapLook.get(x); val deck = DeckLook.get(x); val cap = Capsule.get(x)
    var seen by rememberSaveable { mutableStateOf(if (route.endsWith("/cards")) "deck" else "cap") }
    val on = k.shimmer != "off"; val none = !k.dustHere && !deck.dust
    val flip = Flip(on && cap.live, if (!cap.live) "Needs a quick setup first" else if (on && none) "Choose where it shows" else "") { if (it) { k.shimmer = k.dustWas; if (none) { k.dustHere = true; deck.dust = true } } else { k.dustWas = k.shimmer; k.shimmer = "off" }; if (!cap.live) open("capsetup/card") }
    Page("Stardust", back, Modifier.growsFrom(route), flip = flip, sub = "Glitter that changes color as you tilt", pin = { DustStage(k, seen) { seen = it } }) {
        item { Column { Heading("Where it shows"); Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Toggle(0, 2, "Event Horizon", if (!cap.showing) "Event Horizon is off" else "On the open capsule, out from the camera", Icons.pill, k.dustHere) { k.dustHere = it; seen = "cap" }
            Toggle(1, 2, "Constellation", if (!isOn("constellation")) "Constellation is off" else "On the card in front, up from Skyline", Icons.cards, deck.dust) { deck.dust = it; seen = "deck" } }
            if (on && none) Note("Turn on at least one, or there is nothing to see.", whole = true) } }
        item { Column { Heading("Colors"); val now = if (on) k.shimmer else k.dustWas; Choices(Shimmers.filter { it.first != "off" }, now) { k.dustWas = it; k.shimmer = it } } }
        if ((if (on) k.shimmer else k.dustWas) == "ours") item { Column { Heading("Colors from"); Choices(EdgePaints, k.shimmerPaint) { k.shimmerPaint = it } } }
        item { Sliders { Amount("Strength", k.shimmerForce, 20..200, "${k.shimmerForce}%") { k.shimmerForce = it }
            Amount("Reach", k.shimmerReach, 0..200, if (k.shimmerReach == 0) "Close to the light" else if (k.shimmerReach == 200) "Everywhere" else "${k.shimmerReach}%") { k.shimmerReach = it } } }
        item { Note("Hold still and the colors fade out again. The preview sways by itself. Rests in Battery Saver and when Android's animations are off.", whole = true) }
        ours("How you tilt the phone, only while the capsule or the cards are open. Nothing is saved or sent.")
    }
}

/** The real capsule or the real cards, swaying as if someone held them. */
@Composable private fun DustStage(k: CapLook, seen: String, next: (String) -> Unit) = Surface(Modifier.rise(0).fillMaxWidth().height(sized(236.dp, 270.dp)), RoundedCornerShape(30.dp), Color(0xFF0C2621)) { Box {
    Box(Modifier.fillMaxSize().clearAndSetSemantics {}) { if (seen == "deck") DeckPreview(Modifier.fillMaxSize(), .82f, if (LocalRoomy.current) 320.dp else 280.dp)
        else { val show = remember { examples()[0].second }; CapTheme(k, show.song) { Island(show, k, true, true, 18.dp, 44.dp * (k.tall / 100f), Hands({}, {}, {}, {}), out0 = true) }; Box(Modifier.align(Alignment.TopCenter).padding(top = 33.dp).size(14.dp).background(Color(0xFF26302E), CircleShape))
            Box(Modifier.matchParentSize().clickable(remember { MutableInteractionSource() }, null) {}) } }
    Box(Modifier.align(Alignment.BottomStart).clip(RoundedCornerShape(20.dp)).clickable(role = Role.Button, onClickLabel = "Show the next one") { next(Places[(Places.indexOfFirst { it.first == seen } + 1) % Places.size].first) }.padding(8.dp)) { Row(Modifier.background(Color(0xCC0C1614), CircleShape).padding(12.dp, 7.dp, 8.dp, 7.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
        Text(Places.first { it.first == seen }.second, color = Color(0xFFD9FBEF), style = MaterialTheme.typography.labelMedium); CompositionLocalProvider(LocalContentColor provides Color(0xFFD9FBEF)) { LineIcon(Icons.next, 12.dp) } } } } }
