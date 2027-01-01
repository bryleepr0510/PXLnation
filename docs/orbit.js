// Orbit in the browser: the strip, its lens, light and glitter, drawn the way the app's own programs do it (Edges.kt).
// The strip is a real slider underneath. Until someone uses it, it moves slowly by itself.
(() => {
const box = document.querySelector('#orb'), r = box.querySelector('input'), v = box.querySelector('canvas'), g = v.getContext('2d'), calm = matchMedia('(prefers-reduced-motion:reduce)').matches;
const roll = (i, n) => { const x = Math.sin(i * 127.1 + n * 311.7) * 43758.547; return x - Math.floor(x) }, TAU = Math.PI * 2;
let mine = false, seen = false, from = 0, lv = .8, hue = [138, 216, 194], last = 0;
const css = (a, c = hue) => `rgba(${c.map(Math.round)},${a})`;
const show = x => { lv = x; box.style.setProperty('--lv', x); r.setAttribute('aria-valuetext', Math.round(x * 100) + '%') };
const color = () => { const s = getComputedStyle(document.documentElement).getPropertyValue('--pick').trim(); hue = /^#[0-9a-f]{6}$/i.test(s) ? [1, 3, 5].map(i => parseInt(s.slice(i, i + 2), 16)) : [138, 216, 194] };
// All sizes on a 420 by 560 sheet. Half the strip's width at a height: the strip and a circle around the finger, melted into one shape.
const X = 352, Y = 280, H = 116, W = 9, R = 27, M = R * .62;
const far = (x, y, f) => { const a = Math.hypot(x, Math.max(Math.abs(y - Y) - (H - W), 0)) - W, b = Math.hypot(x, y - f) - R, h = Math.max(M - Math.abs(a - b), 0) / M; return Math.min(a, b) - h * h * M / 4 };
const half = (y, f) => { if (far(0, y, f) >= 0) return 0; let a = 0, b = 60; for (let n = 0; n < 14; n++) { const m = (a + b) / 2; far(m, y, f) < 0 ? a = m : b = m } return a };
function draw(t) { const k = v.width / 420, f = Y + H * 2 * (.5 - lv) * .92; g.setTransform(k, 0, 0, k, 0, 0); g.clearRect(0, 0, 420, 560);
  const edge = []; for (let y = Y - H - 40; y <= Y + H + 40; y += 1) { const w = half(y, f); if (w > .4) edge.push([y, w]) }
  const strip = new Path2D(); edge.forEach(([y, w], i) => i ? strip.lineTo(X + w, y) : strip.moveTo(X + w, y)); edge.slice().reverse().forEach(([y, w]) => strip.lineTo(X - w, y)); strip.closePath();
  g.fillStyle = '#000'; for (const [b, a] of [[46, .55], [20, .8], [7, 1]]) { g.shadowColor = css(a); g.shadowBlur = b * k; g.fill(strip) } g.shadowBlur = 0;
  for (let i = 0; i < 190; i++) { const run = (roll(i, 1) + t * (.03 + .03 * roll(i, 2))) % 1, [y, w] = edge[Math.floor(roll(i, 3) * edge.length)], side = i % 2 ? 1 : -1, out = 2 + Math.pow(run, 1.3) * 34, wink = Math.pow(.5 + .5 * Math.sin(t * (1.6 + 2.6 * roll(i, 4)) + roll(i, 5) * 40), 5), a = (.34 + wink) * Math.min(1, run * 16) * Math.min(1, (1 - run) * 2), s = .45 + 1.3 * roll(i, 6) ** 3;
    g.globalAlpha = Math.min(1, a); g.fillStyle = i % 3 ? '#fff' : css(1, hue.map(c => c + (255 - c) * .35)); g.beginPath(); g.arc(X + side * (w + out), y + (roll(i, 7) - .5) * 10, s, 0, TAU); g.fill() }
  g.globalAlpha = 1; g.fillStyle = '#000'; g.fill(strip); g.strokeStyle = css(1); g.lineWidth = 1.5; g.stroke(strip);
  // The level beside the finger.
  const pad = (x, y, w, h, q) => { g.beginPath(); g.roundRect(x, y, w, h, q) }; g.shadowColor = css(.7); g.shadowBlur = 16 * k; pad(206, 136, 78, 288, 31); g.fillStyle = '#000'; g.fill(); g.shadowBlur = 0; g.strokeStyle = css(1); g.stroke();
  g.fillStyle = '#fff'; g.font = '700 21px "Google Sans Flex","Google Sans",system-ui,sans-serif'; g.textAlign = 'center'; g.fillText(Math.round(lv * 100) + '%', 245, 173);
  g.save(); pad(219, 190, 52, 221, 21); g.clip(); g.fillStyle = css(.16); g.fillRect(219, 190, 52, 221); g.fillStyle = css(1); g.fillRect(219, 411 - 221 * lv, 52, 221 * lv); g.restore();
  g.strokeStyle = g.fillStyle = 221 * lv > 24 ? '#0b1f1a' : '#dce8e4'; g.lineWidth = 2.4; g.lineCap = 'round'; g.beginPath(); g.arc(245, 387, 5, 0, TAU); g.fill(); g.beginPath(); for (let n = 0; n < 8; n++) { const a = n * TAU / 8, o = 9.5 + 3.5 * lv; g.moveTo(245 + Math.cos(a) * 8.5, 387 + Math.sin(a) * 8.5); g.lineTo(245 + Math.cos(a) * o, 387 + Math.sin(a) * o) } g.stroke() }
const size = () => { v.width = Math.round(v.clientWidth * Math.min(devicePixelRatio || 1, 2)); v.height = Math.round(v.width * 4 / 3); color(); draw(last) };
r.addEventListener('input', () => { mine = true; show(r.value / 100); if (calm) draw(0) }); r.addEventListener('pointerdown', () => { mine = true });
const go = t => { if (!seen) { from = 0; return } from ||= t; last = t / 1000; if (!mine) { const w = .5 + .5 * Math.cos((t - from) / 1000 * TAU / 7), x = .12 + .8 * w * w * (3 - 2 * w); r.value = x * 100; show(x) } draw(last); requestAnimationFrame(go) };
show(r.value / 100); new ResizeObserver(size).observe(v); document.fonts?.ready.then(size); new MutationObserver(size).observe(document.documentElement, { attributes: true, attributeFilter: ['style'] });
if (!calm) new IntersectionObserver(([e]) => { const was = seen; seen = e.isIntersecting; if (seen && !was) requestAnimationFrame(go) }, { threshold: .05 }).observe(box);
})();
