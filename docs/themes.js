// Community: three looks people can really open in the app. A new look grows out of the camera.
// Shapes, light and glitter follow the app's own, from Halo.kt, NavPill.kt and SongBar.kt, redrawn for the browser.
(() => {
const sec = document.querySelector('#community'), box = sec && sec.querySelector('canvas'); if (!box || !CanvasRenderingContext2D.prototype.roundRect) return;
const g = box.getContext('2d'), calm = matchMedia('(prefers-reduced-motion:reduce)').matches, TAU = Math.PI * 2, R = 12.5, HW = 92, HH = 25;
const cl = (v, a = 0, b = 1) => Math.min(b, Math.max(a, v)), soft = v => { v = cl(v); return v * v * (3 - 2 * v) }, rnd = (i, n) => { const x = Math.sin(i * 127.1 + n * 311.7) * 43758.547; return x - Math.floor(x) };
const rgb = h => [1, 3, 5].map(i => parseInt(h.slice(i, i + 2), 16)), mix = (a, b, f) => a.map((x, i) => x + (b[i] - x) * f), css = (c, a = 1) => `rgba(${c.map(Math.round)},${cl(a)})`, WHITE = [255, 255, 255], BLACK = [0, 0, 0];

// The same values as in the looks themselves.
const LOOKS = {
  andromeda: { hue: rgb('#b18cff'), ink: rgb('#1b0f33'), back: ['#050309', '#120a22'], part: 'rings', power: 1.05, glit: .9, song: 'shower', dust: 1 },
  polar: { hue: rgb('#b6f23c'), ink: BLACK, back: ['#070b02', '#131d04'], part: 'glow', power: .95, glit: .35, song: 'wave', tide: true, dust: .35 },
  cherry: { hue: rgb('#f0509a'), ink: WHITE, back: ['#8a5566', '#c98fa2'], part: 'band', power: 1, glit: .2, song: 'beam', pale: true, dust: 0 },
};

/* The camera's light, on its own small canvas: fine lanes that circle at their own speeds, and glitter that slowly falls in. */
const LW = 184, LH = 50, lens = document.createElement('canvas'), q = lens.getContext('2d');
const star = c => { const v = document.createElement('canvas'); v.width = v.height = 48; const x = v.getContext('2d'), d = x.createRadialGradient(24, 24, 0, 24, 24, 9); d.addColorStop(0, css(c)); d.addColorStop(.4, css(c, .9)); d.addColorStop(1, css(c, 0)); x.fillStyle = d; x.fillRect(0, 0, 48, 48);
  for (const k of [0, 1]) { x.setTransform(k ? 0 : 1, k ? 1 : 0, k ? 1 : 0, k ? 0 : 1, 24, 24); x.scale(1, .06); const e = x.createRadialGradient(0, 0, 0, 0, 0, 23); e.addColorStop(0, css(c)); e.addColorStop(1, css(c, 0)); x.fillStyle = e; x.fillRect(-24, -400, 48, 800) } return v }, white = star(WHITE);
// How bright one lane is along its way around.
const LANES = [...Array(44)].map((_, j) => { const v = rnd(j, 3), k = 1 + Math.floor(v * 3), f = x => x - Math.floor(x); return { w: 1.15 / (1 + j * .1), a: [...Array(25)].map((_, i) => { const a = i / 24 * TAU; return (.25 + .75 * f(v * 17.31)) * (.5 + .32 * Math.sin(k * a + f(v * 91.7) * TAU) + .18 * Math.sin((k + 2) * a + f(v * 233.1) * TAU)) }) } });
let lit = null, litAt = -1; function light(k, x, y, beat) { if (lit === k && !next && t >= litAt && t - litAt < .05) return void g.drawImage(lens, x - LW / 2, y - LH / 2, LW, LH); lit = k; litAt = t; const S = lens.width / LW, reach = 1 + .35 * beat, hot = mix(k.hue, k.pale ? mix(k.hue, BLACK, .72) : WHITE, .85), halo = (pow, c0) => { const l = q.createRadialGradient(0, 0, R, 0, 0, R * 7.4); for (let i = 0; i <= 14; i++) { const u = (i / 14) ** 1.7, d = u * 6.4; l.addColorStop(u, css(c0(d), pow(d))) } q.fillStyle = l; q.fillRect(-LW / 2, -LH / 2, LW, LH) };
  q.setTransform(1, 0, 0, 1, 0, 0); q.globalCompositeOperation = 'source-over'; q.globalAlpha = 1; q.clearRect(0, 0, lens.width, lens.height); q.setTransform(S, 0, 0, S, lens.width / 2, lens.height / 2);
  const rings = k.part === 'rings', band = k.part === 'band', heat = (d, f) => mix(k.hue, hot, Math.exp(-f * d));
  if (rings) halo(d => (Math.exp(-4.6 * d / reach) + .09 * Math.exp(-.95 * d)) * k.power, d => heat(d, 4.5)); else if (band) halo(d => (.62 * Math.exp(-8 * d / reach) + .16 * Math.exp(-.75 * d)) * k.power, d => heat(d, 8)); else halo(d => (.6 * Math.exp(-.75 * d) * reach + .5 * Math.exp(-8 * d)) * k.power * .8, d => heat(d, 7));
  if (rings || band) { const step = R / (band ? 13 : 9); q.lineWidth = step * 1.25; for (let j = 0; j < (band ? 26 : 44); j++) { const o = R + (j + .5) * step, d = o / R - 1, e = band ? 1.05 * Math.exp(-(((d - .4) / .2) ** 2)) + .34 * Math.exp(-.75 * d) : 1.25 * Math.exp(-.95 * d / reach), n = LANES[j], c = q.createConicGradient(n.w * t % TAU, 0, 0), ink = heat(d, band ? 2.4 : 1.5); n.a.forEach((a, i) => c.addColorStop(i / 24, css(ink, a * e * k.power))); q.strokeStyle = c; q.beginPath(); q.arc(0, 0, o, 0, TAU); q.stroke() } }
  k.star = k.star || (k.pale ? star(mix(k.hue, BLACK, .5)) : white); const kin = k.kin = k.kin || star(mix(k.hue, k.pale ? BLACK : WHITE, .3));
  for (let i = 0; i < 300 * k.glit; i++) { const f = (rnd(i, 1) - t * (.012 + .014 * rnd(i, 2)) + 1000) % 1, o = R + 1.5 + f * 62, a = rnd(i, 3) * TAU + t * (.08 + .1 * rnd(i, 5)) * (1.3 - f), wink = Math.pow(.5 + .5 * Math.sin(t * (1.6 + 2.6 * rnd(i, 4)) + i * 9), 5), s = 2 + 5 * rnd(i, 6) ** 3; q.globalAlpha = cl((.3 + wink) * soft(f / .05) * soft((1 - f) / .4)); q.drawImage(i % 3 ? k.star : kin, Math.cos(a) * o - s / 2, Math.sin(a) * o - s / 2, s, s) }
  // It reaches wide to the sides, and only as far as the capsule goes up and down.
  q.globalAlpha = 1; q.globalCompositeOperation = 'destination-in'; q.scale(2.9, 1); const m = q.createRadialGradient(0, 0, 0, 0, 0, LH / 2); for (let i = 0; i <= 10; i++) m.addColorStop(i / 10, `rgba(0,0,0,${soft((1 - i / 10) / .62)})`); q.fillStyle = m; q.fillRect(-LW, -LH, LW * 2, LH * 2); g.drawImage(lens, x - LW / 2, y - LH / 2, LW, LH) }

const pill = (x, y, w, h, fill, a = 1) => { if (w <= 0) return; g.globalAlpha = a; g.fillStyle = fill; g.beginPath(); g.roundRect(x, y - h / 2, w, h, h / 2); g.fill(); g.globalAlpha = 1 };
const pool = (x, y, rx, ry, c, a) => { g.save(); g.translate(x, y); g.scale(rx / ry, 1); const s = g.createRadialGradient(0, 0, 0, 0, 0, ry); for (let i = 0; i <= 8; i++) { const u = i / 8; s.addColorStop(u, css(c, a * Math.exp(-3.2 * u * u) * (1 - u * u))) } g.fillStyle = s; g.fillRect(-ry, -ry, ry * 2, ry * 2); g.restore() };
// Glitter inside light only: [see] says how much light there is at a place.
function dust(n, seed, much, place) { for (let i = 0; i < n * much; i++) { const [x, y, see] = place(rnd(i, seed), rnd(i, seed + 1), rnd(i, seed + 2)), wink = Math.pow(.5 + .5 * Math.sin(t * (1.6 + 2.6 * rnd(i, seed + 3)) + i * 9), 5), a = (.3 + wink) * see; if (a < .03) continue; const s = 2.2 + 5 * rnd(i, seed + 4) ** 3; g.globalAlpha = cl(a); g.drawImage(white, x - s / 2, y - s / 2, s, s) } g.globalAlpha = 1 }

/* The edge light is the same picture until the size changes, so it's only drawn once for each look. */
const rims = new Map(); function rim(k) { if (rims.has(k)) return rims.get(k); const v = document.createElement('canvas'), q = .5; v.width = Math.max(1, W * q); v.height = Math.max(1, H * q); const x = v.getContext('2d'), im = x.createImageData(v.width, v.height), p = im.data, r = 21, far = 46;
  for (let j = 0, n = 0; j < v.height; j++) for (let i = 0; i < v.width; i++, n += 4) { const px = (i + .5) / q, py = (j + .5) / q, qx = Math.abs(px - W / 2) - W / 2 + r, qy = Math.abs(py - H / 2) - H / 2 + r, d = -(Math.min(Math.max(qx, qy), 0) + Math.hypot(Math.max(qx, 0), Math.max(qy, 0)) - r), u = cl(d / far); p[n] = k.hue[0]; p[n + 1] = k.hue[1]; p[n + 2] = k.hue[2]; p[n + 3] = 255 * cl((.5 * Math.exp(-u * 3.2) + .4 * Math.exp(-u * 13)) * (1 - u) * (1 - u) + (rnd(i, j) - .5) / 130) * (u < 1) } x.putImageData(im, 0, 0); rims.set(k, v); return v }

// Three waves that swell outward only, the same on both sides. Bass lifts the top edge, voices and highs the bottom one.
function tide(k, x, y) { const inks = [mix(k.hue, [20, 120, 40], .62), mix(k.hue, [60, 190, 70], .35), mix(k.hue, WHITE, .7)]; inks.forEach((c, n) => { for (const way of [-1, 1]) { const f = way < 0 ? 1 : 1.9, lift = (way < 0 ? .6 + .4 * Math.sin(t * 2.1) : .6 + .3 * Math.sin(t * 3.3 + 1)) * (9.5 - n * 2.9); g.beginPath(); const L = HW - 3; g.moveTo(x - L, y); for (let i = -48; i <= 48; i++) { const u = Math.abs(i) / 48, e = soft((1 - u) / .5), in1 = Math.max(0, u * L - HW + HH); g.lineTo(x + i / 48 * L, y + way * (Math.sqrt(HH * HH - in1 * in1) - 1.5 + e * lift * (.55 + .45 * Math.sin(u * 7 * f - t * (1.5 + n * .4) + n * 1.3)))) } g.lineTo(x + L, y); g.closePath(); g.fillStyle = css(c); g.fill() } }) }

function song(k, x0, x1, y) { const c = k.pale ? mix(k.hue, BLACK, .04) : k.hue, at = x0 + (x1 - x0) * (.52 + .1 * Math.sin(t * .11)), rest = k.pale ? 'rgba(255,255,255,.55)' : css(mix(k.hue, [40, 60, 56], .72), .8);
  if (k.song === 'wave') { const p = new Path2D(); for (let x = x0; x <= at - 7; x += 1.5) { const y1 = y + 4 * soft((x - x0) / 10) * soft((at - 5 - x) / 9) * Math.sin(x / 5.2 - t * 1.8); x === x0 ? p.moveTo(x, y1) : p.lineTo(x, y1) } g.lineCap = 'round'; g.strokeStyle = css(c, .16); g.lineWidth = 9; g.stroke(p); g.strokeStyle = css(c); g.lineWidth = 3.4; g.stroke(p); pill(at - 1.7, y, 3.4, 15, css(c)); pill(at + 7, y, x1 - at - 7, 3.4, rest); return }
  if (k.song === 'beam') { pill(x0, y, at - x0 - 5, 3.8, css(c)); pill(at - 1.7, y, 3.4, 15, css(c)); pill(at + 6, y, x1 - at - 6, 3.8, rest); return }
  // One drop, round in front and brightest inside. Small pieces break off and fall behind.
  const drop = (x, y, w, len, a) => { const l = g.createLinearGradient(x - len, 0, x, 0); l.addColorStop(0, css(k.hue, 0)); l.addColorStop(.6, css(k.hue, .35 * a)); l.addColorStop(.88, css(mix(k.hue, WHITE, .45), .9 * a)); l.addColorStop(1, css(WHITE, a)); pool(x - w, y, w * 5, w * 4.2, k.hue, .5 * a); g.fillStyle = l; g.beginPath(); g.moveTo(x - len, y); g.quadraticCurveTo(x - len * .35, y - w * .55, x - w * 1.2, y - w); g.arc(x - w, y, w, -Math.PI / 2, Math.PI / 2); g.quadraticCurveTo(x - len * .35, y + w * .55, x - len, y); g.fill() };
  for (let i = 0; i < 7; i++) { const f = (t * (.16 + .05 * rnd(i, 51)) + rnd(i, 52)) % 1, side = i % 2 ? 1 : -1, a = soft(f / .12) * (1 - f) ** 1.4; drop(at - 6 - f * 74, y + side * (2 + 8.5 * Math.sqrt(f) * (.5 + .5 * rnd(i, 53))), .9 + 1.1 * rnd(i, 54), 9 + 12 * rnd(i, 55), a) } drop(at, y, 4.2, at - x0, 1); pill(at + 8, y, x1 - at - 8, 3, rest) }

let next = null, W = 1, H = 1, D = 1, t = 7;
function scene(k) { const x = W / 2, hole = 40, beat = .35 + .65 * Math.pow(.5 + .5 * Math.sin(t * 1.9), 2), fore = k.pale ? [42, 24, 32] : WHITE, face = css(k.ink);
  const b = g.createLinearGradient(0, H, W, 0); b.addColorStop(0, k.back[0]); b.addColorStop(1, k.back[1]); if (k.pale) { b.addColorStop(.5, '#a87084') } g.fillStyle = b; g.fillRect(0, 0, W, H);
  const flare = .62 + .38 * Math.sin(t * .8); g.globalAlpha = flare * (k.pale ? .8 : .9); g.drawImage(rim(k), 0, 0, W, H); g.globalAlpha = 1;
  if (k.dust) dust(W * .55, 200, k.dust, (a, b, c) => { const s = a * (W + H) * 2, far = 2 + 40 * c * c; let px, py; if (s < W) { px = s; py = far } else if (s < W * 2) { px = s - W; py = H - far } else if (s < W * 2 + H) { px = far; py = s - W * 2 } else { px = W - far; py = b * H } return [px, py, (1 - far / 46) * flare * .9] });
  // Orbit, with its bulge sliding along.
  { const ox = W - 18, oy = H * .5, l = Math.min(46, H * .24), w = 4, m = oy + l * .55 * Math.sin(t * .55), p = new Path2D(), side = (y, s) => p.lineTo(ox + s * (w + 5.2 * Math.exp(-(((y - m) / 10.5) ** 2))), y); p.arc(ox, oy - l + w, w, Math.PI, 0); for (let y = oy - l + w; y <= oy + l - w; y += 1.5) side(y, 1); p.arc(ox, oy + l - w, w, 0, Math.PI); for (let y = oy + l - w; y >= oy - l + w; y -= 1.5) side(y, -1); p.closePath();
    pool(ox, oy, 24, l + 22, k.hue, .5); pool(ox, m, 26, 30, k.hue, .55); g.fillStyle = face; g.fill(p) }
  // Skyline and its light.
  { const y = H - 15; pool(x + 12 * Math.sin(t * .43), y, 150, 34, k.hue, .75 * (.85 + .15 * Math.sin(t * .7))); pool(x, y, 84, 15, mix(k.hue, k.pale ? k.hue : WHITE, .3), .6); if (k.dust) dust(70, 300, k.dust, (a, b) => { const u = (a - .5) * 2, r = b * 30; return [x + u * 130, y - 4 - r, (1 - Math.abs(u)) * (1 - r / 30)] }); pill(x - 66, y, 132, 7, face) }
  // The card.
  { const w = 184, h = 54, l = x - w / 2, top = 108; g.save(); g.beginPath(); g.roundRect(l, top, w, h, 17); g.fillStyle = face; g.fill(); g.clip(); pool(x, top + h + 3, 92, 34, k.hue, k.pale ? .5 : .62); if (k.dust) dust(26, 400, k.dust, (a, b) => [l + a * w, top + h * (.3 + .7 * b), b * .8]); g.restore(); g.strokeStyle = css(fore, .09); g.lineWidth = .8; g.beginPath(); g.roundRect(l + .4, top + .4, w - .8, h - .8, 17); g.stroke();
    g.fillStyle = css(k.hue); g.beginPath(); g.arc(l + 24, top + 23, 11, 0, TAU); g.fill(); g.fillStyle = k.pale ? '#fff' : css(mix(k.ink, BLACK, .4)); g.beginPath(); g.roundRect(l + 18.6, top + 18.4, 10.8, 7.6, 2.6); g.moveTo(l + 20.4, top + 25); g.lineTo(l + 20.4, top + 29); g.lineTo(l + 24.6, top + 25.6); g.fill(); g.textBaseline = 'alphabetic'; g.fillStyle = css(fore, .96); g.font = '600 10.5px "Google Sans Flex","Google Sans",system-ui,sans-serif'; g.fillText('Mia', l + 42, top + 20.5); g.fillStyle = css(fore, .7); g.font = '400 9.4px "Google Sans Flex","Google Sans",system-ui,sans-serif'; g.fillText('Your phone looks amazing!', l + 42, top + 34) }
  song(k, x - HW, x + HW, 87);
  // Event Horizon.
  if (k.tide) tide(k, x, hole); g.save(); g.beginPath(); g.roundRect(x - HW, hole - HH, HW * 2, HH * 2, HH); g.fillStyle = face; g.fill(); g.clip(); light(k, x, hole, beat); g.restore(); g.strokeStyle = css(fore, .08); g.lineWidth = .8; g.beginPath(); g.roundRect(x - HW + .4, hole - HH + .4, HW * 2 - .8, HH * 2 - .8, HH); g.stroke(); g.fillStyle = '#000'; g.beginPath(); g.arc(x, hole, R, 0, TAU); g.fill();
  g.fillStyle = css(k.hue); for (let i = 0; i < 4; i++) { const h = 6 + 14 * (.5 + .5 * Math.sin(t * (1.7 + i * .35) + i * 1.9)); g.beginPath(); g.roundRect(x + 54 + i * 6, hole - h / 2, 3.2, h, 1.6); g.fill() }
  { const s = g.createLinearGradient(x - 79, hole - 14, x - 51, hole + 14); s.addColorStop(0, css(mix(k.hue, WHITE, .35))); s.addColorStop(1, css(mix(k.hue, [50, 20, 70], .6))); g.fillStyle = s; g.beginPath(); for (let i = 0; i <= 72; i++) { const a = i / 72 * TAU, q = 14 + .8 * Math.cos(12 * a); g.lineTo(x - 65 + q * Math.cos(a), hole + q * Math.sin(a)) } g.fill(); g.fillStyle = '#fff'; g.beginPath(); g.arc(x - 65, hole, 4.6, 0, TAU); g.fill() } }

/* A new look: its light climbs out from behind the camera and carries the rest with it. */
let now = LOOKS.andromeda, went = 0, d = 1, run = false, was = 0; const SPREAD = 1.5;
function draw() { g.setTransform(D * d, 0, 0, D * d, 0, 0); scene(now); if (!next) return; const u = cl(went / SPREAD), full = Math.hypot(W / 2, H) + 60, r = R + full * u * u * (1.9 - .9 * u); g.save(); g.beginPath(); g.arc(W / 2, 40, r, 0, TAU); g.clip(); scene(next); g.restore();
  const a = soft(u / .1) * (1 - soft((u - .35) / .65)), c = g.createRadialGradient(W / 2, 40, Math.max(0, r - 90), W / 2, 40, r + 34); for (let i = 0; i <= 12; i++) { const v = i / 12, x = v < .73 ? v / .73 : (1 - v) / .27; c.addColorStop(v, css(mix(next.hue, WHITE, .18), .5 * a * soft(x))) } g.fillStyle = c; g.fillRect(0, 0, W, H);
  dust(90, 500, 1, (p, q) => { const th = p * TAU, o = r - 30 + 44 * q; return [W / 2 + Math.cos(th) * o, 40 + Math.sin(th) * o, a * (1 - Math.abs(q - .5) * 1.6)] }) }
function size() { const w = box.clientWidth, h = box.clientHeight; if (!w || !h) return; d = Math.min(h / 196, w / 262); D = Math.min(devicePixelRatio || 1, 2, 1900 / w); box.width = w * D; box.height = h * D; W = w / d; H = h / d; lens.width = Math.round(LW * d * D); lens.height = Math.round(LH * d * D); rims.clear(); lit = null; draw() }
const tick = ms => { if (!run) return; const dt = Math.min(.034, (ms - was) / 1000 || .016); was = ms; t += dt; if (next && (went += dt) >= SPREAD) { now = next; next = null } draw(); requestAnimationFrame(tick) };

const keys = [...sec.querySelectorAll('button[value]')], say = sec.querySelector('#about-look'); let chosen = calm, seen = false;
function pick(b) { const k = LOOKS[b.value]; keys.forEach(x => x.setAttribute('aria-pressed', x === b)); say.textContent = b.dataset.say; sec.style.setProperty('--look', css(k.hue)); if (calm || !run) { now = k; next = null; return draw() } if (next) now = next; if (k === now) { next = null; return } next = k; went = 0 }
keys.forEach(b => b.onclick = () => { chosen = true; say.setAttribute('aria-live', 'polite'); pick(b) });
// It walks through them until someone picks one.
setInterval(() => { if (!chosen && seen && !document.hidden) pick(keys[(keys.findIndex(b => b.getAttribute('aria-pressed') === 'true') + 1) % keys.length]) }, 6500);
new ResizeObserver(size).observe(box); document.fonts && document.fonts.ready.then(draw);
new IntersectionObserver(e => { const on = e[0].isIntersecting; seen = e[0].intersectionRatio > .5; if (on && !run && !calm) { run = true; was = performance.now(); requestAnimationFrame(tick) } run = on && !calm }, { threshold: [0, .5] }).observe(box);
})();
