@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalSharedTransitionApi::class)
package com.glintwork.app

import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import kotlinx.coroutines.launch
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

/** True where things keep their larger size: by choice under Look, or because the text is large. */
val LocalRoomy = compositionLocalOf { false }
/** Icons inside a list row are a little smaller than the ones on cards. */
private val LocalShrink = compositionLocalOf { 1f }
@Composable fun sized(small: Dp, big: Dp) = if (LocalRoomy.current) big else small
/** The height of a wide button. */
@Composable fun tall(big: Dp) = if (LocalRoomy.current) big else if (big > 60.dp) 52.dp else 48.dp

/** A soft Material shape holding an icon or letter. It spins in, and turns while pressed. */
@Composable fun Blob(shape: RoundedPolygon, size: Dp, color: Color, tint: Color, pressed: Boolean = false, content: @Composable () -> Unit) {
    val opening = LocalOpening.current
    val turnIn = remember { Animatable(if (opening.value && ValueAnimator.areAnimatorsEnabled()) 0f else 1f) }
    val m = MaterialTheme.motionScheme
    val slow = m.slowSpatialSpec<Float>()
    LaunchedEffect(Unit) { if (turnIn.value < 1f) { delay(120); turnIn.animateTo(1f, slow) } }
    val press = animateFloatAsState(if (pressed) 1f else 0f, m.defaultSpatialSpec(), label = "turn")
    Box(Modifier.size(size * LocalShrink.current), contentAlignment = Alignment.Center) {
        Box(Modifier.matchParentSize().graphicsLayer {
            rotationZ = (turnIn.value - 1) * 120 + press.value * 45
            val s = lerp(.4f, 1f, turnIn.value) * lerp(1f, .9f, press.value); scaleX = s; scaleY = s
        }.background(color, shape.toShape()))
        CompositionLocalProvider(LocalContentColor provides tint, content = content)
    }
}

@Composable fun LineIcon(icon: ImageVector, size: Dp = 24.dp) = Icon(icon, null, Modifier.size(size * LocalShrink.current.let { if (it < 1f) .88f else 1f }))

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

fun segment(i: Int, n: Int): List<Dp> { val t = if (i == 0) 22.dp else 6.dp; val b = if (i == n - 1) 22.dp else 6.dp; return listOf(t, t, b, b) }

/** One row of a segmented list. */
@Composable fun SegmentRow(i: Int, n: Int, title: String, sub: String, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null,
                           trailing: @Composable () -> Unit = { if (onClick != null) LineIcon(Icons.next, 20.dp) }, lead: @Composable (pressed: Boolean) -> Unit) {
    SpringCard(segment(i, n), MaterialTheme.colorScheme.surfaceContainer, modifier.fillMaxWidth(), onClick = onClick) { pressed ->
        Row(Modifier.heightIn(min = sized(56.dp, 72.dp)).padding(sized(14.dp, 16.dp), sized(7.dp, 12.dp)), Arrangement.spacedBy(sized(12.dp, 16.dp)), Alignment.CenterVertically) {
            CompositionLocalProvider(LocalShrink provides if (LocalRoomy.current) 1f else .8f) { lead(pressed) }
            Column(Modifier.weight(1f), Arrangement.spacedBy(sized(0.dp, 2.dp))) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                if (sub.isNotEmpty()) Text(sub, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            trailing()
        }
    }
}

@Composable fun Heading(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier.padding(start = 8.dp, top = sized(14.dp, 20.dp), bottom = sized(7.dp, 12.dp)).semantics { heading() }, MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)

/** The name of the page we are on, so a screen reader can say what its switch is for. */
val LocalTitle = compositionLocalOf { "" }

/** The main switch of a page. It sits beside the title, so it is always in reach. [alert] says what is still missing. */
class Flip(val on: Boolean, val alert: String = "", val enabled: Boolean = true, val change: (Boolean) -> Unit)

/** The parts of a long page. Each keeps its own place in its list. */
class Tabs(val names: List<String>, private val at: MutableIntState) {
    var now by at
    /** The part being listed at this moment, which is not always the one in front: both show while one slides into the other. */
    internal var listing = at.intValue
    fun on(name: String) = names[listing] == name
}
@Composable fun rememberTabs(vararg names: String, start: String? = null): Tabs { val at = rememberSaveable { mutableIntStateOf(names.indexOf(start).coerceAtLeast(0)) }; return remember { Tabs(names.toList(), at) } }

/** The same words one size smaller, for the app's own pages only. */
private fun Typography.small() = copy(headlineMedium = headlineMedium.copy(fontSize = 23.sp, lineHeight = 29.sp), titleLarge = titleLarge.copy(fontSize = 18.sp, lineHeight = 22.sp), titleMedium = titleMedium.copy(fontSize = 15.sp, lineHeight = 20.sp),
    bodyLarge = bodyLarge.copy(fontSize = 15.sp, lineHeight = 21.sp), bodyMedium = bodyMedium.copy(fontSize = 13.5.sp, lineHeight = 18.sp))

/**
 * A page. Its name, switch, preview ([pin]) and parts ([tabs]) stay in place, and only the options scroll, so you always see what you change.
 * [group] holds the options the preview shows. With it, holding Compare shows how it looked before the last change.
 */
@Composable fun Page(title: String, back: (() -> Unit)?, modifier: Modifier = Modifier, foot: (@Composable () -> Unit)? = null, action: (@Composable () -> Unit)? = null, flip: Flip? = null, sub: String = "",
                     tabs: Tabs? = null, group: Group? = null, pin: (@Composable () -> Unit)? = null, content: LazyListScope.() -> Unit) {
    val dens = LocalDensity.current; val roomy = LookChoice.get(LocalContext.current).roomy || dens.fontScale >= 1.3f
    var opened by rememberSaveable { mutableStateOf(false) }
    val opening = remember { derivedStateOf { !opened } }
    LaunchedEffect(Unit) { delay(250); opened = true }
    // Below the capsule too, where it reaches past the status bar. Otherwise it would cover the page's name.
    val ctx = LocalContext.current; val bar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val eye = remember(dens, androidx.compose.ui.platform.LocalConfiguration.current) { ctx.getSystemService(android.hardware.display.DisplayManager::class.java).getDisplay(android.view.Display.DEFAULT_DISPLAY)?.cutout?.let { cut ->
        val r = android.graphics.RectF(); cut.cutoutPath?.computeBounds(r, true); if (r.isEmpty) r.set(cut.boundingRectTop); if (r.isEmpty || kotlin.math.abs(r.centerX() - ctx.getSystemService(android.view.WindowManager::class.java).maximumWindowMetrics.bounds.width() / 2f) > with(dens) { 40.dp.toPx() }) null else with(dens) { r.centerY().toDp() to r.height().toDp() } } }
    // Ends where the capsule ends: around the camera, or at its fixed spot on a phone without one in the middle. See CapsuleService.spot().
    val top = if (Capsule.get(ctx).showing) CapLook.get(ctx).let { maxOf(bar, (if (eye != null) eye.first + (eye.second + 16.dp).coerceIn(36.dp, 54.dp) * (it.tall / 200f) else 4.dp + 40.dp * (it.tall / 100f)) + it.dy.dp + 2.dp) } else bar
    // The three main pages have the bar at the bottom, and nothing to go back to.
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + if (back == null) 72.dp else 0.dp
    val window = androidx.compose.ui.platform.LocalWindowInfo.current.containerSize; val low = with(dens) { window.height.toDp() } < 480.dp
    val bg = MaterialTheme.colorScheme.background; val type = MaterialTheme.typography; val m = MaterialTheme.motionScheme
    val lists = List(tabs?.names?.size ?: 1) { key(it) { rememberLazyListState() } }
    Surface(modifier.fillMaxSize(), color = bg, contentColor = MaterialTheme.colorScheme.onBackground) {
        MaterialTheme(typography = remember(type, roomy) { if (roomy) type else type.small() }) { CompositionLocalProvider(LocalOpening provides opening, LocalTitle provides title, LocalRoomy provides roomy) { Column(Modifier.fillMaxSize().then(if (group != null) notices else Modifier).padding(top = top)) {
            Row(Modifier.fillMaxWidth().heightIn(min = sized(56.dp, 72.dp)).padding(horizontal = 16.dp, vertical = 4.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                if (back != null) FilledTonalIconButton(onClick = back, modifier = Modifier.size(sized(48.dp, 56.dp), sized(40.dp, 48.dp)), shapes = IconButtonDefaults.shapes()) { Icon(Icons.back, "Back", Modifier.size(22.dp)) }
                Column(Modifier.weight(1f).padding(start = if (back == null) 6.dp else 0.dp)) {
                    val big = if (back == null) (if (roomy) 32.sp else 28.sp) else if (roomy) 26.sp else 23.sp
                    Text(title, Modifier.semantics { heading() }, maxLines = if (dens.fontScale > 1.2f) 2 else 1, overflow = TextOverflow.Ellipsis, style = type.headlineMedium.copy(fontSize = big, lineHeight = big * 1.16f), autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(if (dens.fontScale > 1.2f) 14.sp else 16.sp, big, .5.sp))
                    val say = flip?.alert.orEmpty().ifEmpty { sub }
                    if (say.isNotEmpty()) Text(say, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                }
                action?.invoke()
                if (flip != null) TitleSwitch(flip, title)
            }
            val parts: (@Composable () -> Unit)? = tabs?.let { { TabRow(it) } }
            val list: @Composable (Modifier) -> Unit = { mod ->
                Box(mod) {
                    if (tabs == null) Items(lists[0], bottom + if (foot != null) tall(64.dp) + 32.dp else 32.dp, if (pin != null) 10.dp else 4.dp, content)
                    else AnimatedContent(tabs.now, transitionSpec = { val way = if (targetState > initialState) 1 else -1
                        slideInHorizontally(m.defaultSpatialSpec()) { it / 7 * way } + fadeIn(m.defaultEffectsSpec()) togetherWith slideOutHorizontally(m.defaultSpatialSpec()) { -it / 7 * way } + fadeOut(m.fastEffectsSpec()) }, label = "part") { at ->
                        Items(lists[at], bottom + 32.dp, 2.dp) { tabs.listing = at; content() } }
                    if (foot != null) Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(bg).padding(16.dp, 12.dp, 16.dp, bottom + 12.dp)) { foot() }
                }
            }
            val stand: (@Composable () -> Unit)? = pin?.let { { Box { it(); if (group != null) Compare(group, Modifier.align(Alignment.BottomEnd)) } } }
            // On a low window, such as a phone on its side, the preview stands beside the options.
            if (low && stand != null) Row(Modifier.weight(1f).padding(start = 16.dp)) { Box(Modifier.weight(.42f).padding(bottom = bottom)) { stand() }; Column(Modifier.weight(.58f)) { parts?.invoke(); list(Modifier.weight(1f)) } }
            else { if (stand != null) Box(Modifier.padding(16.dp, 4.dp, 16.dp, 0.dp)) { stand() }; parts?.invoke(); list(Modifier.weight(1f)) }
        } } }
    }
}

/** The scrolling part. It fades out under what stays in place, instead of being cut off. */
@Composable private fun Items(list: LazyListState, below: Dp, gap: Dp, content: LazyListScope.() -> Unit) { val bg = MaterialTheme.colorScheme.background
    LazyColumn(Modifier.fillMaxSize().imePadding().drawWithContent { drawContent(); val tall = 14.dp.toPx()
        val f = if (list.firstVisibleItemIndex > 0) 1f else (list.firstVisibleItemScrollOffset / tall).coerceIn(0f, 1f)
        if (f > 0f) drawRect(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(bg.copy(alpha = f), bg.copy(alpha = 0f)), 0f, tall), size = Size(size.width, tall)) },
        list, PaddingValues(16.dp, gap, 16.dp, below), content = content) }

@Composable private fun TitleSwitch(f: Flip, title: String) { val buzz = androidx.compose.ui.platform.LocalHapticFeedback.current
    Box(Modifier.defaultMinSize(56.dp, 48.dp).clip(CircleShape).toggleable(f.on, enabled = f.enabled, role = Role.Switch) { f.change(it); buzz.performHapticFeedback(if (it) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff) }
        .semantics { contentDescription = listOf(title, f.alert).filter { it.isNotEmpty() }.joinToString(". ") }, Alignment.Center) { AmberSwitch(f.on, f.enabled) } }

@Composable private fun TabRow(t: Tabs) {
    val at = rememberScrollState(); val spring = MaterialTheme.motionScheme.defaultSpatialSpec<Float>(); val spots = remember { mutableStateMapOf<Int, Int>() }
    // The chosen part moves to the middle, so its neighbors on both sides can be seen.
    LaunchedEffect(t.now, spots[t.now], at.maxValue) { spots[t.now]?.let { if (at.maxValue in 1..100_000) at.animateScrollTo((it - at.viewportSize / 2).coerceIn(0, at.maxValue), spring) } }
    Row(Modifier.fillMaxWidth().horizontalScroll(at).padding(16.dp, 4.dp, 16.dp, 0.dp).selectableGroup(), Arrangement.spacedBy(4.dp)) {
        t.names.forEachIndexed { i, name -> val on = t.now == i
            ToggleButton(on, { t.now = i }, Modifier.onPlaced { c -> spots[i] = (c.positionInParent().x + c.size.width / 2).toInt() }.heightIn(min = sized(40.dp, 48.dp)).semantics { role = Role.Tab }, contentPadding = PaddingValues(sized(14.dp, 18.dp), 6.dp)) { Text(name, maxLines = 1, style = MaterialTheme.typography.labelLarge) } } }
}

/** When a finger last came down on a page, so one drag counts as one change, however slow it is. */
private object Finger { var at = 0L }
private val notices = Modifier.pointerInput(Unit) { awaitEachGesture { awaitFirstDown(false, androidx.compose.ui.input.pointer.PointerEventPass.Initial); Finger.at = android.os.SystemClock.uptimeMillis() } }

/** Shows how it looked before the last change, for as long as it is held. */
@Composable private fun Compare(g: Group, modifier: Modifier) {
    var old by remember(g) { mutableStateOf<String?>(null) }; var last by remember(g) { mutableStateOf(g.write().toString()) }; var held by remember(g) { mutableStateOf(false) }; val m = MaterialTheme.motionScheme; val scope = rememberCoroutineScope()
    LaunchedEffect(g) { var at = -1L; snapshotFlow { g.write().toString() }.collect { now -> if (!held && now != last) { if (Finger.at != at) old = last; at = Finger.at; last = now } } }
    fun hold() { old?.let { held = true; g.read(org.json.JSONObject(it)) } }
    fun free() { if (held) { g.read(org.json.JSONObject(last)); held = false } }
    DisposableEffect(g) { onDispose { free() } }
    AnimatedVisibility(old != null && old != last, modifier, enter = scaleIn(m.fastSpatialSpec()) + fadeIn(m.defaultEffectsSpec()), exit = scaleOut(m.fastSpatialSpec()) + fadeOut(m.fastEffectsSpec())) {
        Box(Modifier.pointerInput(g) { detectTapGestures(onPress = { hold(); try { awaitRelease() } catch (_: androidx.compose.foundation.gestures.GestureCancellationException) { } finally { free() } }) }
            .semantics(mergeDescendants = true) { role = Role.Button; onClick("Show how it looked before") { scope.launch { hold(); delay(1500); free() }; true } }.padding(8.dp)) {
            Text(if (held) "Before" else "Hold to compare", Modifier.background(Color(if (held) 0xFFFFC23D else 0xCC0C1614), CircleShape).padding(12.dp, 7.dp), Color(if (held) 0xFF2B1D00 else 0xFFD9FBEF), style = MaterialTheme.typography.labelMedium)
        } }
}
