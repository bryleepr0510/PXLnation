package com.glintwork.app

import android.graphics.RectF
import android.graphics.RuntimeShader
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import kotlinx.coroutines.delay
import kotlin.math.max

/**
 * Light that seems to come out of the camera. It is brightest exactly at the edge of the hole and has faded to nothing
 * by the time it reaches the capsule's own edge, so there is neither a gap around the camera nor a cut at the border.
 */
private const val HALO = """
uniform float2 at; uniform float r; uniform float3 far; uniform float power; uniform float time; uniform float glit; uniform float grit; uniform float dp; layout(color) uniform half4 tint;
float rnd(float2 v) { return fract(sin(dot(v, float2(127.1, 311.7))) * 43758.5453); }
// One layer of glitter. Each speck lives in a cell of a wheel around the camera, and the wheel's rings slowly move outward.
float specks(float2 q, float len, float turn, float n, float ring, float speed, float seed, float small) {
    float out1 = (len - r) / ring - time * speed; float2 cell = float2(floor(turn * n), floor(out1));
    float2 pick = float2(rnd(cell + seed), rnd(cell + seed + 17.0)); float on = step(1.0 - 0.75 * glit, rnd(cell + seed + 31.0));
    float a = (cell.x + 0.2 + 0.6 * pick.x) / n * 6.2831853; float l = r + (cell.y + 0.2 + 0.6 * pick.y + time * speed) * ring;
    float2 v = abs(q - l * float2(cos(a), sin(a))) / (dp * grit * small * (0.55 + 0.75 * rnd(cell + seed + 47.0)));
    // Every speck twinkles at its own pace, mostly dim with a short flash.
    float wink = pow(0.5 + 0.5 * sin(time * (1.6 + 2.6 * pick.y) + pick.x * 40.0), 5.0);
    float spot = exp(-dot(v, v) * 2.2); float ray = exp(-v.x * 7.0 - v.y * 1.1) + exp(-v.y * 7.0 - v.x * 1.1);
    return on * (spot * (0.18 + wink) + ray * 0.55 * wink * wink) * step(r, l);
}
half4 main(float2 p) {
    float2 q = p - at; float len = max(length(q), 0.001); float2 n = q / len;
    // How far the light reaches this way: wide to the sides, only as far as the capsule goes up and down.
    float tall = q.y < 0.0 ? far.y : far.z;
    float edge = 1.0 / sqrt(n.x * n.x / (far.x * far.x) + n.y * n.y / (tall * tall));
    float t = clamp((len - r) / max(edge - r, 1.0), 0.0, 1.0);
    float ease = 1.0 - t; ease = ease * ease * (3.0 - 2.0 * ease);
    // A wide soft glow, plus a tight bright rim that touches the camera.
    float d = max(len - r, 0.0) / r;
    float light = (0.60 * exp(-0.75 * d) + 0.50 * exp(-8.0 * d)) * ease * power;
    // Hotter close to the source, the way real light looks.
    float3 c = mix(float3(tint.rgb), float3(1.0), 0.6 * exp(-11.0 * d) * min(power, 1.0));
    if (glit > 0.0) { float turn = fract(atan(q.y, q.x) / 6.2831853 + 1.0);
        float s = specks(q, len, turn, 22.0, 7.0 * dp, 0.34, 3.0, 1.0) + specks(q, len, turn, 47.0, 3.6 * dp, 0.42, 71.0, 0.6) + specks(q, len, turn, 71.0, 2.4 * dp, 0.5, 143.0, 0.42) * 0.85;
        s *= smoothstep(0.0, 0.45, ease) * step(r, len) * min(power * 1.25, 1.3); float hue = rnd(float2(floor(turn * 22.0), 5.0));
        c = mix(c, mix(float3(1.0), float3(tint.rgb), 0.35 * hue), clamp(s * 1.4, 0.0, 1.0)); light = max(light, min(s, 1.0)) ; }
    // A touch of noise hides the steps dark gradients would show.
    float grain = (fract(sin(dot(p, float2(12.9898, 78.233))) * 43758.5453) - 0.5) / 160.0;
    float a = clamp(light + grain * step(0.004, light), 0.0, 1.0);
    return half4(half3(c * a), half(a));
}
"""

/** [cam] is the camera hole in the window, [left] and [top] say where this box sits in it. Both are only read while drawing. */
@Composable fun Modifier.cameraLight(k: CapLook, color: Color, cam: RectF, left: () -> Float, top: () -> Float, music: Boolean, real: Boolean): Modifier {
    val m = androidx.compose.material3.MaterialTheme.motionScheme
    @Composable fun ease(v: Int, name: String) = androidx.compose.animation.core.animateFloatAsState(v.toFloat(), m.defaultEffectsSpec(), label = name)
    val big = ease(k.halo, "halo"); val level = ease(k.haloLevel, "level"); val fit = ease(k.haloFit, "fit"); val specks = ease(k.glitter, "glitter"); val grain = ease(k.glitterSize, "grain"); val ink = androidx.compose.animation.animateColorAsState(color, m.defaultEffectsSpec(), label = "ink")
    val gone by remember { derivedStateOf { big.value < .05f } }; if (k.halo == 0 && gone) return this
    val shader = remember { RuntimeShader(HALO) }; val beat = remember { mutableFloatStateOf(0f) }
    val moves = remember { android.animation.ValueAnimator.areAnimatorsEnabled() }; val follow = music && k.haloBeats && moves
    val time = remember { mutableFloatStateOf(0f) }; val saver = LocalContext.current.getSystemService(android.os.PowerManager::class.java); val glitter = k.glitter > 0 && moves
    // Specks drift slowly, so 30 pictures a second look smooth. With the bass it is 60, and both move in the same frame. They rest in Battery Saver.
    LaunchedEffect(follow, glitter) { if (!follow) beat.floatValue = 0f; if (!follow && !glitter) return@LaunchedEffect; var last = 0L
        fun step(it: Long) { if (glitter && last != 0L) time.floatValue = (time.floatValue + ((it - last) / 1e9f).coerceAtMost(.1f)) % 600f; last = it
            if (follow) { val to = max(Sound.level(0), Sound.level(1) * .7f); beat.floatValue += (to - beat.floatValue) * if (to > beat.floatValue) .64f else .19f } }
        while (saver.isPowerSaveMode) { withFrameNanos(::step); delay(if (follow) 60 else 3000) }
        paced(if (follow) 60 else 30, ::step) }
    val dp = LocalDensity.current.density
    return drawBehind {
        val b = if (follow) beat.floatValue else 0f; val r = cam.width() / 2 * fit.value / 100f; val at = Offset(cam.centerX() - left(), cam.centerY() - top())
        val wide = r + size.height.coerceAtMost(r * 3) * (.5f + big.value / 28f) * (1 + b * .25f)
        shader.setFloatUniform("at", at.x, at.y); shader.setFloatUniform("r", r)
        shader.setFloatUniform("far", wide.coerceAtMost(max(at.x, size.width - at.x)).coerceAtLeast(r + 1), at.y.coerceIn(r + 1, wide.coerceAtLeast(r + 1)), (size.height - at.y).coerceIn(r + 1, wide.coerceAtLeast(r + 1)))
        shader.setFloatUniform("power", level.value / 100f * (big.value / 3f).coerceIn(0f, 1f) * (if (follow) .7f + .6f * b else 1f)); shader.setFloatUniform("time", time.floatValue); shader.setFloatUniform("glit", specks.value / 100f); shader.setFloatUniform("grit", grain.value / 100f); shader.setFloatUniform("dp", dp); shader.setColorUniform("tint", ink.value.toArgb())
        // A new brush each time, because Compose keeps the old picture when it sees the same one.
        drawRect(ShaderBrush(shader))
        if (!real) drawCircle(Color.Black, r, at)
    }
}
