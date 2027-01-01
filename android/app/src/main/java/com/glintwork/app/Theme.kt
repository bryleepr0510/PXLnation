@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalTextApi::class)
package com.glintwork.app

import android.content.Context
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.spring
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight

/** The two choices on the Look screen. They are remembered after a restart. */
class LookChoice private constructor(c: Context) {
    private val prefs = c.getSharedPreferences("look", Context.MODE_PRIVATE)
    private val motionState = mutableIntStateOf(prefs.getInt("motion", EXPRESSIVE).coerceIn(CALM, BOUNCY))
    private val wallpaperState = mutableStateOf(prefs.getBoolean("wallpaper", false))
    var motion: Int
        get() = motionState.intValue
        set(v) { motionState.intValue = v; prefs.edit().putInt("motion", v).apply() }
    private val roomyState = mutableStateOf(prefs.getBoolean("roomy", false))
    /** Everything in the app a size larger, as it was before the compact look. */
    var roomy: Boolean
        get() = roomyState.value
        set(v) { roomyState.value = v; prefs.edit().putBoolean("roomy", v).apply() }
    var wallpaper: Boolean
        get() = wallpaperState.value
        set(v) { wallpaperState.value = v; prefs.edit().putBoolean("wallpaper", v).apply() }
    companion object {
        const val CALM = 0; const val EXPRESSIVE = 1; const val BOUNCY = 2
        /** Shared, so a new choice reaches the capsule at once. */
        @Volatile private var one: LookChoice? = null
        fun get(c: Context) = one ?: synchronized(this) { one ?: LookChoice(c.applicationContext).also { one = it } }
    }
}

/** Our own springs. Colors and fades never bounce. */
private object Bouncy : MotionScheme {
    override fun <T> defaultSpatialSpec(): FiniteAnimationSpec<T> = spring(.5f, 340f)
    override fun <T> fastSpatialSpec(): FiniteAnimationSpec<T> = spring(.42f, 700f)
    override fun <T> slowSpatialSpec(): FiniteAnimationSpec<T> = spring(.6f, 200f)
    override fun <T> defaultEffectsSpec(): FiniteAnimationSpec<T> = spring(1f, 1600f)
    override fun <T> fastEffectsSpec(): FiniteAnimationSpec<T> = spring(1f, 3800f)
    override fun <T> slowEffectsSpec(): FiniteAnimationSpec<T> = spring(1f, 800f)
}

/** Amber always means "on", "lit" or "you are here". */
val Amber = Color(0xFFFFC23D)
val OnAmber = Color(0xFF3A2600)

private val Light = lightColorScheme(
    primary = Color(0xFF0F5A4E), onPrimary = Color.White, primaryContainer = Color(0xFFA9F0DB), onPrimaryContainer = Color(0xFF00201A),
    tertiaryContainer = Color(0xFFD9D6FF), onTertiaryContainer = Color(0xFF1F1A66), secondaryContainer = Color(0xFFC4E6D6), onSecondaryContainer = Color(0xFF0E1F1B),
    background = Color(0xFFE6F2E8), onBackground = Color(0xFF0E1F1B), surface = Color(0xFFE6F2E8), onSurface = Color(0xFF0E1F1B),
    onSurfaceVariant = Color(0xFF3D524B), surfaceContainer = Color(0xFFFBFFFB), surfaceContainerHigh = Color(0xFFD0E3D5), surfaceContainerHighest = Color(0xFFC6DACC), outline = Color(0xFF64786F),
    inverseSurface = Color(0xFF0F3A35), inverseOnSurface = Color(0xFFE3F3E6))
private val Dark = darkColorScheme(
    primary = Color(0xFF8AD8C3), onPrimary = Color(0xFF00382E), primaryContainer = Color(0xFF0F5A4E), onPrimaryContainer = Color(0xFFB9F6E3),
    tertiaryContainer = Color(0xFF3D37A0), onTertiaryContainer = Color(0xFFE4E0FF), secondaryContainer = Color(0xFF2A463E), onSecondaryContainer = Color(0xFFDDEBE4),
    background = Color(0xFF0B1614), onBackground = Color(0xFFDDEBE4), surface = Color(0xFF0B1614), onSurface = Color(0xFFDDEBE4),
    onSurfaceVariant = Color(0xFFA9BFB6), surfaceContainer = Color(0xFF1A2B27), surfaceContainerHigh = Color(0xFF2B413B), surfaceContainerHighest = Color(0xFF2B413B), outline = Color(0xFF869C93),
    inverseSurface = Color(0xFF2B413B), inverseOnSurface = Color(0xFFDDEBE4))

private val Flex = FontFamily(listOf(400, 500, 600, 700, 800).map {
    Font(R.font.google_sans_flex, FontWeight(it), variationSettings = FontVariation.Settings(FontVariation.weight(it)))
})
private fun TextStyle.flex(w: Int) = copy(fontFamily = Flex, fontWeight = FontWeight(w))
private val Type = Typography().run { copy(
    displayMedium = displayMedium.flex(700), headlineMedium = headlineMedium.flex(700), titleLarge = titleLarge.flex(700), titleMedium = titleMedium.flex(600),
    bodyLarge = bodyLarge.flex(400), bodyMedium = bodyMedium.flex(400), labelLarge = labelLarge.flex(700), labelMedium = labelMedium.flex(600)) }

@Composable fun PXLnationTheme(look: LookChoice, dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val c = LocalContext.current
    val target = when {
        look.wallpaper && dark -> dynamicDarkColorScheme(c).let { it.copy(inverseSurface = it.surfaceContainerHighest, inverseOnSurface = it.onSurface) }
        look.wallpaper -> dynamicLightColorScheme(c).let { it.copy(background = it.surfaceContainer, surface = it.surfaceContainer, surfaceContainer = it.surfaceBright) }
        dark -> Dark
        else -> Light
    }
    val motion = when (look.motion) { LookChoice.CALM -> MotionScheme.standard(); LookChoice.BOUNCY -> Bouncy; else -> MotionScheme.expressive() }
    // New colors melt in instead of snapping.
    @Composable fun Color.soft() = animateColorAsState(this, motion.slowEffectsSpec(), label = "color").value
    val scheme = target.copy(
        primary = target.primary.soft(), onPrimary = target.onPrimary.soft(), primaryContainer = target.primaryContainer.soft(), onPrimaryContainer = target.onPrimaryContainer.soft(),
        secondaryContainer = target.secondaryContainer.soft(), onSecondaryContainer = target.onSecondaryContainer.soft(), background = target.background.soft(), onBackground = target.onBackground.soft(),
        surface = target.surface.soft(), onSurface = target.onSurface.soft(), onSurfaceVariant = target.onSurfaceVariant.soft(), surfaceContainer = target.surfaceContainer.soft(),
        surfaceContainerHigh = target.surfaceContainerHigh.soft(), inverseSurface = target.inverseSurface.soft(), inverseOnSurface = target.inverseOnSurface.soft())
    MaterialExpressiveTheme(colorScheme = scheme, motionScheme = motion, typography = Type, content = content)
}
