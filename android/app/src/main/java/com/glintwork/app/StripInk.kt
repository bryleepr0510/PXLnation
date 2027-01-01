package com.glintwork.app

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RuntimeShader

/**
 * A strip and a round lens, melted into one shape. [ball] is where the lens sits along the strip and how big it is. It is drawn as a shape,
 * not as a bent picture, so it stays a circle at the very ends too, where there is no strip left to bend.
 */
internal const val MELT = """float melt(float2 q, float half1, float r, float2 ball) { float a = length(float2(max(abs(q.x) - half1, 0.0), q.y)) - r; if (ball.y <= r) return a;
    float b = length(q - float2(ball.x, 0.0)) - ball.y; float k = 0.62 * ball.y * clamp((ball.y - r) / r, 0.0, 1.0) + 0.01; float h = max(k - abs(a - b), 0.0) / k; return min(a, b) - h * h * k * 0.25; }
"""
private const val BODY = """uniform float half_; uniform float r; uniform float2 ball; uniform float dp; uniform float glow; uniform float seen; layout(color) uniform half4 body; layout(color) uniform half4 line;
""" + MELT + """half4 main(float2 q) { float d = melt(q, half_, r, ball); float inside = clamp(0.5 - d, 0.0, 1.0); float rim = inside * clamp(d + dp + 0.5, 0.0, 1.0) * line.a;
    half3 c = mix(body.rgb, line.rgb, half(rim)); float out1 = glow * exp(-max(d, 0.0) / (3.2 * dp)) * (1.0 - inside) * smoothstep(14.0 * dp, 6.0 * dp, d); float a = inside * body.a; return half4((c * half(a) + line.rgb * half(out1)) * half(seen), half((a + out1) * seen)); }"""

/** Draws an Orbit strip: light, glitter, body, rim and lens. The real strips and every picture of them use this, so they can't look different. */
internal class StripInk(private val x: Extras, private val nav: NavLook, private val cap: CapLook) {
    private val light = RuntimeShader(KIN); private val body = RuntimeShader(BODY); private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    /** How big the lens is at [force], 0 to 100, on a strip that is [thick] wide. */
    fun round(thick: Float, force: Int, d: Float) = thick / 2 + (3 + 10 * force.coerceIn(0, 100) / 100f) * d
    /** [wide] is the strip's width, [long] its length, [finger] how far from its middle the lens is, and [lens] its radius, or 0. */
    fun draw(g: Canvas, at: Float, mid: Float, right: Boolean, wide: Float, long: Float, finger: Float, lens: Float, d: Float, seen: Float, match: Boolean, glitter: Boolean, hue: Int, moves: Boolean) {
        val half = ((long - wide) / 2).coerceAtLeast(0f); val to = finger.coerceIn(-half, half) * if (right) -1 else 1; val gap = if (right) g.width - at else at
        g.save(); g.translate(at, mid); g.rotate(if (right) -90f else 90f) // Up is toward the middle of the screen now.
        if (glitter) { light.setFloatUniform("mid", 0f, 0f); light.setFloatUniform("half_", half); light.setFloatUniform("r", wide / 2); light.setFloatUniform("ball", to, lens); light.setFloatUniform("hole", 9f * d); light.setFloatUniform("far", (10f + cap.halo * .34f).coerceIn(16f, 44f) * d)
            light.setFloatUniform("power", (cap.haloLevel / 100f).coerceIn(.3f, 1f) * .75f * (.5f + .5f * seen)); light.setFloatUniform("time", if (moves) android.os.SystemClock.uptimeMillis() % 600_000 / 1000f else 1f); light.setFloatUniform("glit", (if (cap.glitter > 0) cap.glitter else 60) / 100f)
            light.setFloatUniform("grit", cap.glitterSize.coerceAtLeast(1) / 100f); light.setFloatUniform("dp", d); light.setFloatUniform("spin", if (cap.haloStyle == "hole") cap.holeSpin / 100f else 0f); light.setFloatUniform("cut", 1f); light.setFloatUniform("pale", if (match && bright(x.stripBody(nav))) 1f else 0f); light.setColorUniform("tint", hue)
            p.shader = light; g.drawRect(-g.height / 2f, -g.width.toFloat(), g.height / 2f, gap, p) }
        body.setFloatUniform("half_", half); body.setFloatUniform("r", wide / 2); body.setFloatUniform("ball", to, lens); body.setFloatUniform("dp", d); body.setFloatUniform("glow", if (match && !glitter) .8f else 0f); body.setFloatUniform("seen", seen)
        body.setColorUniform("body", if (match) x.stripBody(nav) else hue); body.setColorUniform("line", if (match) androidx.core.graphics.ColorUtils.setAlphaComponent(hue, 217) else 0)
        p.shader = body; g.drawRect(-g.height / 2f, -g.width.toFloat(), g.height / 2f, gap, p); p.shader = null; g.restore() }
}
