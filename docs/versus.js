// The same job twice: brightness the usual way, and with Orbit. Both phones run on one clock and are drawn here, in the app's own look.
(() => {
const box = document.querySelector('#versus'), views = [...box.querySelectorAll('canvas')], calm = matchMedia('(prefers-reduced-motion:reduce)').matches, LONG = 9.6, TAU = Math.PI * 2;
let hue = [138, 216, 194];
const css = (a, c = hue) => `rgba(${c.map(Math.round)},${a})`, roll = (i, n) => { const x = Math.sin(i * 127.1 + n * 311.7) * 43758.547; return x - Math.floor(x) };
const ease = (t, a, b) => { const x = Math.min(1, Math.max(0, (t - a) / (b - a))); return x * x * (3 - 2 * x) }, mix = (a, b, x) => a + (b - a) * x, LOW = .16, HIGH = .92;
const color = () => { const s = getComputedStyle(document.documentElement).getPropertyValue('--pick').trim(); if (/^#[0-9a-f]{6}$/i.test(s)) hue = [1, 3, 5].map(i => parseInt(s.slice(i, i + 2), 16)) };
const pad = (g, x, y, w, h, r) => { g.beginPath(); g.roundRect(x, y, w, h, r) };
function phone(g, lv, inside) {
  pad(g, 4, 4, 292, 640, 50); g.fillStyle = '#000'; g.fill(); g.strokeStyle = '#33463f'; g.lineWidth = 2; g.stroke(); g.fillStyle = '#5f7b72'; g.fillRect(296, 176, 4, 92);
  g.save(); pad(g, 13, 13, 274, 622, 42); g.clip(); g.fillStyle = '#17463f'; g.fillRect(0, 0, 300, 640);
  const blob = (c, ...p) => { g.fillStyle = c; g.beginPath(); for (const [x, y, r] of p) { g.moveTo(x + r, y); g.arc(x, y, r, 0, TAU) } g.fill() };
  blob('#8ad8c2', [222, 40, 52], [278, 66, 50], [172, 20, 34]); blob('#ffc13b', [30, 372, 58], [84, 396, 50], [22, 440, 60]); blob('#f0806c', [272, 424, 62], [214, 462, 46]);
  g.fillStyle = `rgba(0,0,0,${(1 - lv) * .8})`; g.fillRect(0, 0, 300, 640); inside(); g.restore(); g.fillStyle = '#000'; g.beginPath(); g.arc(150, 34, 9, 0, TAU); g.fill() }
function finger(g, x, y, a, down = 1) { if (a <= 0) return; const r = 15 + (1 - down) * 6; g.globalAlpha = a; g.fillStyle = `rgba(255,255,255,${.16 + .26 * down})`; g.strokeStyle = 'rgba(255,255,255,.9)'; g.lineWidth = 1.8; g.beginPath(); g.arc(x, y, r, 0, TAU); g.fill(); g.stroke(); g.globalAlpha = 1 }
function trail(g, x, y0, y1, a) { if (a <= 0 || Math.abs(y1 - y0) < 4) return; const f = g.createLinearGradient(0, y0, 0, y1); f.addColorStop(0, 'rgba(255,255,255,0)'); f.addColorStop(1, `rgba(255,255,255,${.34 * a})`); g.strokeStyle = f; g.lineWidth = 20; g.lineCap = 'round'; g.beginPath(); g.moveTo(x, y0); g.lineTo(x, y1); g.stroke() }
// Android's way: pull down, pull down again, slide the bar, close. Kept plain and gray, like any phone.
function usual(g, t) { const back = ease(t, 9, 9.5), lv = mix(mix(LOW, HIGH, ease(t, 4.3, 5.6)), LOW, back), shut = ease(t, 6.5, 7.2), one = ease(t, .9, 1.6), two = ease(t, 2.5, 3.2), deep = (one * 176 + two * 190) * (1 - shut);
  phone(g, lv, () => { if (deep < 2) return; g.save(); g.fillStyle = `rgba(0,0,0,${.35 * (1 - shut) * one})`; g.fillRect(0, 0, 300, 640); g.beginPath(); g.rect(0, 0, 300, 13 + deep); g.clip();
    pad(g, 13, -40, 274, 53 + deep, 30); g.fillStyle = '#1b2422'; g.fill(); const dy = deep - (one * 176 + two * 190), bar = two; g.translate(0, dy);
    g.globalAlpha = bar; pad(g, 30, 66, 240, 34, 17); g.fillStyle = '#3a4643'; g.fill(); pad(g, 30, 66, Math.max(34, 240 * lv), 34, 17); g.fillStyle = '#c3cecb'; g.fill(); sun(g, 47, 83, 5, '#26302e'); g.globalAlpha = 1;
    const top = mix(64, 116, two); for (let n = 0; n < 8; n++) { const a = n < 4 ? 1 : two; g.globalAlpha = a; pad(g, 30 + n % 2 * 123, top + (n >> 1) * 50, 117, 42, n % 3 ? 14 : 21); g.fillStyle = n % 3 ? '#323d3a' : '#7f918b'; g.fill(); pad(g, 46 + n % 2 * 123, top + (n >> 1) * 50 + 18, 52 - n % 3 * 9, 6, 3); g.fillStyle = n % 3 ? '#71807b' : '#26302e'; g.fill() } g.globalAlpha = 1; g.restore() });
  const y1 = mix(24, 200, one), y2 = mix(110, 350, two), gone = ease(t, 6.5, 7.1);
  trail(g, 150, 24, y1, 1 - ease(t, 1.5, 1.9)); if (t > 2.2) trail(g, 150, 110, y2, 1 - ease(t, 3.1, 3.5));
  if (t < 2.1) finger(g, 150, y1, ease(t, .5, .8) * (1 - ease(t, 1.7, 2)), ease(t, .6, .9) - ease(t, 1.6, 1.8));
  else if (t < 3.7) finger(g, 150, y2, ease(t, 2.1, 2.4) * (1 - ease(t, 3.3, 3.6)), ease(t, 2.2, 2.5) - ease(t, 3.2, 3.4));
  else if (t < 6.1) finger(g, 30 + 240 * lv, 83, ease(t, 3.8, 4.1) * (1 - ease(t, 5.7, 6)), ease(t, 4, 4.3) - ease(t, 5.6, 5.8));
  else { trail(g, 150, 330, mix(330, 120, gone), 1 - ease(t, 7, 7.4)); finger(g, 150, mix(330, 120, gone), ease(t, 6.1, 6.4) * (1 - ease(t, 7.1, 7.4)), ease(t, 6.2, 6.5) - ease(t, 7, 7.2)) } }
function sun(g, x, y, r, c, far = 3) { g.fillStyle = g.strokeStyle = c; g.lineWidth = 1.8; g.lineCap = 'round'; g.beginPath(); g.arc(x, y, r * .7, 0, TAU); g.fill(); g.beginPath(); for (let n = 0; n < 8; n++) { const a = n * TAU / 8; g.moveTo(x + Math.cos(a) * (r + 1), y + Math.sin(a) * (r + 1)); g.lineTo(x + Math.cos(a) * (r + far), y + Math.sin(a) * (r + far)) } g.stroke() }
// Orbit's strip: the strip and a circle around the finger, melted into one shape.
const X = 266, Y = 222, H = 72, W = 5, R = 16, M = R * .62;
const dist = (x, y, f, k) => { const a = Math.hypot(x, Math.max(Math.abs(y - Y) - (H - W), 0)) - W; if (k < .02) return a; const b = Math.hypot(x, y - f) - W - (R - W) * k, h = Math.max(M * k - Math.abs(a - b), 0) / (M * k); return Math.min(a, b) - h * h * M * k / 4 };
const half = (y, f, k) => { if (dist(0, y, f, k) >= 0) return 0; let a = 0, b = 40; for (let n = 0; n < 13; n++) { const m = (a + b) / 2; dist(m, y, f, k) < 0 ? a = m : b = m } return a };
function orbit(g, t, k, clock) { const lv = mix(mix(LOW, HIGH, ease(t, 1.1, 2.4)), LOW, ease(t, 9, 9.5)), on = ease(t, .7, 1) * (1 - ease(t, 2.7, 3.1)), f = Y + H * 2 * (.5 - lv) * .9;
  phone(g, lv, () => { const edge = []; for (let y = Y - H - 24; y <= Y + H + 24; y++) { const w = half(y, f, on); if (w > .3) edge.push([y, w]) }
    const strip = new Path2D(); edge.forEach(([y, w], i) => i ? strip.lineTo(X + w, y) : strip.moveTo(X + w, y)); edge.slice().reverse().forEach(([y, w]) => strip.lineTo(X - w, y)); strip.closePath();
    g.fillStyle = '#000'; for (const [b, a] of [[28, .6], [12, .9]]) { g.shadowColor = css(a); g.shadowBlur = b * k; g.fill(strip) } g.shadowBlur = 0;
    for (let i = 0; i < 110; i++) { const run = (roll(i, 1) + clock * (i % 2 ? 1 : 2) / LONG) % 1, [y, w] = edge[Math.floor(roll(i, 3) * edge.length)], out = 1 + Math.pow(run, 1.3) * 22, wink = Math.pow(.5 + .5 * Math.sin(TAU * (clock / LONG * (3 + i % 5) + roll(i, 5))), 5); g.globalAlpha = Math.min(1, (.34 + wink) * Math.min(1, run * 16) * Math.min(1, (1 - run) * 2)); g.fillStyle = i % 3 ? '#fff' : css(1, hue.map(c => c + (255 - c) * .35)); g.beginPath(); g.arc(X + (i % 2 ? 1 : -1) * (w + out), y + (roll(i, 7) - .5) * 8, .35 + .9 * roll(i, 6) ** 3, 0, TAU); g.fill() }
    g.globalAlpha = 1; g.fillStyle = '#000'; g.fill(strip); g.strokeStyle = css(1); g.lineWidth = 1.2; g.stroke(strip);
    if (on > 0) { g.globalAlpha = on; g.translate((1 - on) * 14, 0); g.shadowColor = css(.7); g.shadowBlur = 10 * k; pad(g, 174, 132, 50, 180, 21); g.fillStyle = '#000'; g.fill(); g.shadowBlur = 0; g.strokeStyle = css(1); g.stroke(); g.fillStyle = '#fff'; g.font = '700 14px "Google Sans Flex","Google Sans",system-ui,sans-serif'; g.textAlign = 'center'; g.fillText(Math.round(lv * 100) + '%', 199, 155);
      g.save(); pad(g, 182, 165, 34, 138, 15); g.clip(); g.fillStyle = css(.16); g.fillRect(182, 165, 34, 138); g.fillStyle = css(1); g.fillRect(182, 303 - 138 * lv, 34, 138 * lv); g.restore(); sun(g, 199, 288, 4.5, 138 * lv > 18 ? '#0b1f1a' : '#dce8e4', 2 + 2 * lv); g.globalAlpha = 1 } });
  finger(g, X + 5, f, ease(t, .4, .7) * (1 - ease(t, 2.6, 2.9)), ease(t, .6, .9) - ease(t, 2.5, 2.7)) }
const draw = t => views.forEach((v, i) => { const g = v.getContext('2d'), k = v.width / 300; g.setTransform(k, 0, 0, k, 0, 0); g.clearRect(0, 0, 300, 460); i ? orbit(g, t, k, t) : usual(g, t) });
// With motion off, both stand still in the middle of the slide.
const still = () => views.forEach((v, i) => { const g = v.getContext('2d'), k = v.width / 300; g.setTransform(k, 0, 0, k, 0, 0); g.clearRect(0, 0, 300, 460); i ? orbit(g, 1.9, k, 1.9) : usual(g, 5.1) });
let seen = false, from = 0, last = 0;
const size = () => { color(); views.forEach(v => { v.width = Math.round(v.clientWidth * Math.min(devicePixelRatio || 1, 2)); v.height = Math.round(v.width * 460 / 300) }); calm ? still() : draw(last) };
const go = t => { if (!seen) { from = 0; return } from ||= t - last * 1000; last = (t - from) / 1000 % LONG; draw(last); requestAnimationFrame(go) };
new ResizeObserver(size).observe(box); document.fonts?.ready.then(size); new MutationObserver(size).observe(document.documentElement, { attributes: true, attributeFilter: ['style'] });
if (!calm) new IntersectionObserver(([e]) => { const was = seen; seen = e.isIntersecting; if (seen && !was) requestAnimationFrame(go) }, { threshold: .05 }).observe(box);
box.show = t => { seen = false; last = t; draw(t) };
})();
