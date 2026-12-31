@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalSharedTransitionApi::class)
package com.glintwork.app

import android.animation.ValueAnimator
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import androidx.graphics.shapes.RoundedPolygon
import kotlinx.coroutines.delay

val LocalShared = compositionLocalOf<SharedTransitionScope?> { null }
val LocalPage = compositionLocalOf<AnimatedVisibilityScope?> { null }
/** True while a screen is opening for the first time, so its rows spring in once and not again while scrolling. */
val LocalOpening = compositionLocalOf { mutableStateOf(false) as State<Boolean> }

/** A card and the page it opens share a key, so one grows into the other. */
@Composable fun Modifier.growsFrom(key: String): Modifier {
    val shared = LocalShared.current ?: return this
    val page = LocalPage.current ?: return this
    val spec = MaterialTheme.motionScheme.defaultSpatialSpec<androidx.compose.ui.geometry.Rect>()
    return with(shared) { this@growsFrom.sharedBounds(rememberSharedContentState(key), page, boundsTransform = { _, _ -> spec }, clipInOverlayDuringTransition = OverlayClip(RoundedCornerShape(28.dp))) }
}

/** Something two pages both show stays where it is while one turns into the other. */
@Composable fun Modifier.staysPut(key: String): Modifier {
    val shared = LocalShared.current ?: return this; val page = LocalPage.current ?: return this
    val spec = MaterialTheme.motionScheme.defaultSpatialSpec<androidx.compose.ui.geometry.Rect>()
    return with(shared) { this@staysPut.sharedElement(rememberSharedContentState(key), page, boundsTransform = { _, _ -> spec }) }
}

/** Springs into place when the screen opens. */
@Composable fun Modifier.rise(order: Int): Modifier {
    val opening = LocalOpening.current
    val a = remember { Animatable(if (opening.value && ValueAnimator.areAnimatorsEnabled()) 0f else 1f) }
    val spec = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    LaunchedEffect(Unit) { if (a.value < 1f) { delay(order.coerceAtMost(8) * 18L); a.animateTo(1f, spec) } }
    return graphicsLayer { translationY = (1 - a.value) * 44.dp.toPx(); alpha = a.value.coerceIn(0f, 1f) }
}

/** A soft Material shape holding an icon or letter. It spins in, and turns while pressed. */
@Composable fun Blob(shape: RoundedPolygon, size: Dp, color: Color, tint: Color, pressed: Boolean = false, content: @Composable () -> Unit) {
    val opening = LocalOpening.current
    val turnIn = remember { Animatable(if (opening.value && ValueAnimator.areAnimatorsEnabled()) 0f else 1f) }
    val m = MaterialTheme.motionScheme
    val slow = m.slowSpatialSpec<Float>()
    LaunchedEffect(Unit) { if (turnIn.value < 1f) { delay(120); turnIn.animateTo(1f, slow) } }
    val press = animateFloatAsState(if (pressed) 1f else 0f, m.defaultSpatialSpec(), label = "turn")
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Box(Modifier.matchParentSize().graphicsLayer {
            rotationZ = (turnIn.value - 1) * 120 + press.value * 45
            val s = lerp(.4f, 1f, turnIn.value) * lerp(1f, .9f, press.value); scaleX = s; scaleY = s
        }.background(color, shape.toShape()))
        CompositionLocalProvider(LocalContentColor provides tint, content = content)
    }
}

@Composable fun LineIcon(icon: ImageVector, size: Dp = 24.dp) = Icon(icon, null, Modifier.size(size))

/** Shrinks and changes its corners while pressed. */
@Composable fun SpringCard(corners: List<Dp>, color: Color, modifier: Modifier = Modifier, contentColor: Color = MaterialTheme.colorScheme.onSurface,
                           onClick: (() -> Unit)?, content: @Composable (pressed: Boolean) -> Unit) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val fast = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
    val p = animateFloatAsState(if (pressed) 1f else 0f, fast, label = "press")
    val c = corners.map { animateDpAsState(if (pressed) 20.dp else it, MaterialTheme.motionScheme.fastSpatialSpec(), label = "corner").value.coerceAtLeast(0.dp) }
    val shape = RoundedCornerShape(c[0], c[1], c[2], c[3])
    val mod = modifier.graphicsLayer { val s = 1 - .04f * p.value; scaleX = s; scaleY = s }
    if (onClick == null) Surface(mod, shape, color, contentColor) { content(false) }
    else Surface(onClick, mod, true, shape, color, contentColor, interactionSource = src) { content(pressed) }
}

fun segment(i: Int, n: Int): List<Dp> { val t = if (i == 0) 24.dp else 6.dp; val b = if (i == n - 1) 24.dp else 6.dp; return listOf(t, t, b, b) }

/** One row of a segmented list. */
@Composable fun SegmentRow(i: Int, n: Int, title: String, sub: String, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null,
                           trailing: @Composable () -> Unit = { if (onClick != null) LineIcon(Icons.next, 20.dp) }, lead: @Composable (pressed: Boolean) -> Unit) {
    SpringCard(segment(i, n), MaterialTheme.colorScheme.surfaceContainer, modifier.fillMaxWidth(), onClick = onClick) { pressed ->
        Row(Modifier.heightIn(min = 72.dp).padding(horizontal = 16.dp, vertical = 12.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
            lead(pressed)
            Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                if (sub.isNotEmpty()) Text(sub, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            trailing()
        }
    }
}

@Composable fun Heading(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier.padding(start = 8.dp, top = 20.dp, bottom = 12.dp).semantics { heading() }, MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)

/** The name of the page we are on, so a screen reader can say what its switch is for. */
val LocalTitle = compositionLocalOf { "" }

/** A page whose large title shrinks as you scroll. */
@Composable fun Page(title: String, back: (() -> Unit)?, modifier: Modifier = Modifier, foot: (@Composable () -> Unit)? = null, action: (@Composable () -> Unit)? = null, content: LazyListScope.() -> Unit) {
    var opened by rememberSaveable { mutableStateOf(false) }
    val opening = remember { derivedStateOf { !opened } }
    LaunchedEffect(Unit) { delay(250); opened = true }
    val list = rememberLazyListState()
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bar = 64.dp
    // Every page has the same title size. A long one takes a second line, and the space above the page grows with it.
    val style = if (back != null) MaterialTheme.typography.displayMedium.copy(fontSize = 36.sp, lineHeight = 42.sp) else MaterialTheme.typography.displayMedium
    val dens = LocalDensity.current; val room = androidx.compose.ui.platform.LocalWindowInfo.current.containerSize.width - with(dens) { (if (action != null) 112.dp else 48.dp).roundToPx() }
    val measure = androidx.compose.ui.text.rememberTextMeasurer(); val titleTall = remember(title, style, room, dens.fontScale) { with(dens) { measure.measure(title, style, maxLines = 2, constraints = androidx.compose.ui.unit.Constraints(maxWidth = room.coerceAtLeast(1))).size.height.toDp() } }
    val full = (if (back != null) 64.dp else 40.dp) + titleTall + 16.dp; val small = minOf(if (back != null) .62f else .55f, (bar - 8.dp) / titleTall)
    val range = with(LocalDensity.current) { (full - bar).toPx() }
    // 0 = large title, 1 = small title. Read only while drawing, so scrolling stays smooth.
    val f = { if (list.firstVisibleItemIndex > 0) 1f else (list.firstVisibleItemScrollOffset / range).coerceIn(0f, 1f) }
    val bg = MaterialTheme.colorScheme.background
    Surface(modifier.fillMaxSize(), color = bg, contentColor = MaterialTheme.colorScheme.onBackground) { Box { // Surface stretches its direct children, so the header needs its own Box.
        CompositionLocalProvider(LocalOpening provides opening, LocalTitle provides title) {
            LazyColumn(Modifier.fillMaxSize().imePadding(), list, PaddingValues(16.dp, top + full + 4.dp, 16.dp, bottom + if (foot != null) 112.dp else 32.dp), content = content)
        }
        if (foot != null) Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(bg).padding(16.dp, 12.dp, 16.dp, bottom + 12.dp)) { foot() }
        Box(Modifier.fillMaxWidth().height(top + full).drawBehind { drawRect(bg, size = Size(size.width, size.height - range * f())) }) {
            if (back != null) FilledTonalIconButton(onClick = back, modifier = Modifier.padding(start = 16.dp, top = top + 8.dp).size(56.dp, 48.dp), shapes = IconButtonDefaults.shapes()) {
                Icon(Icons.back, "Back")
            }
            if (action != null) Box(Modifier.align(Alignment.TopEnd).padding(end = 16.dp, top = top + 8.dp)) { action() }
            Text(title, Modifier.align(Alignment.BottomStart).padding(start = 24.dp, end = if (action != null) 88.dp else 24.dp, bottom = 8.dp).fillMaxWidth().semantics { heading() }.graphicsLayer {
                val p = f()
                transformOrigin = TransformOrigin(0f, .5f)
                val s = lerp(1f, small, p); scaleX = s; scaleY = s
                // From the large spot to the middle of the small bar.
                translationY = -p * (full - 8.dp - titleTall / 2 - bar / 2).toPx()
                if (back != null) translationX = p * 60.dp.toPx()
            }, maxLines = 2, overflow = TextOverflow.Ellipsis, style = style)
        }
    } }
}
