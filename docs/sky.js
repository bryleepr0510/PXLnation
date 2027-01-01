// One light travels through the page: Orbit's strip on the window's edge, Flare around the window, Resonance along its bottom, and the black hole at the end.
// The shapes, light and glitter follow the app's own (Match.kt and Halo.kt), redrawn for the browser.
(() => {
const $ = s => document.querySelector(s), root = document.documentElement, calm = matchMedia('(prefers-reduced-motion:reduce)').matches;
const clamp = (x, a = 0, b = 1) => Math.min(b, Math.max(a, x)), ss = (a, b, x) => { const t = clamp((x - a) / (b - a)); return t * t * (3 - 2 * t) };

/* Headings appear as light passes over them. Without script they are simply there. */
if (!calm && 'IntersectionObserver' in window) { root.classList.add('moves');
  const io = new IntersectionObserver(a => a.forEach(e => { if (e.isIntersecting) { e.target.classList.add('lit'); io.unobserve(e.target) } }), { rootMargin: '0px 0px -12% 0px', threshold: .01 });
  document.querySelectorAll('section:not(.film) h2, .also li, dl > dt, dl > dd, .steps li').forEach(e => { e.classList.add('sweep'); io.observe(e) });
  if (!CSS.supports('animation-timeline: view()')) document.querySelectorAll('.rise').forEach(e => { e.classList.add('wait'); io.observe(e) }) }

const film = $('#film'), edge = $('#edge'), wave = $('#resonance'), end = $('#install'), dock = $('#dock'), note = $('#note'), phones = [...document.querySelectorAll('.phones figure')], depth = [0, -.09, .07];
const notes = [['Mia', 'I\'m outside, come down!', [63, 214, 180]], ['Parcel', 'Your package has arrived', [255, 185, 60]], ['Calendar', 'Dinner at 7, in 30 minutes', [140, 150, 255]]];
let W = 0, H = 0, tint = [63, 214, 180], stretch = .6, strong = 1, liquid = 0, shown = -1, turn = -1, since = -99, clock = 20, bulge = 0, y0 = scrollY, lv = [0, 0, 0, 0];
addEventListener('pick', e => tint = e.detail);
const slide = (id, out, f) => { const i = $(id); if (i) i.oninput = () => { i.style.setProperty('--v', (i.value - i.min) / (i.max - i.min)); $(out).textContent = i.value + '%'; f(+i.value / 100); if (calm) paint() } };
slide('#around', '#aroundSays', v => stretch = v); slide('#power', '#powerSays', v => strong = v);
document.querySelectorAll('#edges button').forEach(b => b.onclick = () => { liquid = +b.value; document.querySelectorAll('#edges button').forEach(x => x.setAttribute('aria-pressed', x === b)); since = clock; if (calm) paint() });

/* The light itself */
const v = $('#sky2'), g = v && v.getContext('2d'), live = !!(g && g.roundRect && g.createConicGradient), TAU = Math.PI * 2; let q = Math.min(devicePixelRatio || 1, 1.5); if (live) root.classList.add('sky');
function size() { W = v.clientWidth; H = v.clientHeight; v.width = Math.round(W * q); v.height = Math.round(H * q); rims.clear() }
const roll = (i, n) => { const x = Math.sin(i * 127.1 + n * 311.7) * 43758.547; return x - Math.floor(x) }, css = (c, a, k = 0) => `rgba(${c.map(x => Math.round(x + (255 - x) * k))},${a.toFixed(3)})`, toward = (c, d, k) => c.map((x, i) => x + (d[i] - x) * k), wink = i => Math.pow(.5 + .5 * Math.sin(clock * (.9 + 1.5 * roll(i, 4)) + roll(i, 5) * 40), 5);
const made = (w, h, f) => { const c = document.createElement('canvas'); c.width = w; c.height = h; f(c.getContext('2d'), c); return c };
// A soft spot of light per color, and one speck of glitter with its four fine rays. Drawn once, then only copied.
const spots = new Map(), spot = c => { const k = c.map(Math.round).join(); if (!spots.has(k)) { if (spots.size > 12) spots.clear(); spots.set(k, made(128, 128, x => { const d = x.createRadialGradient(64, 64, 0, 64, 64, 64); for (let i = 0; i <= 12; i++) { const t = i / 12; d.addColorStop(t, css(c, Math.exp(-4.2 * t) * (1 - t) ** 1.4, .25 * (1 - t) ** 3)) } x.fillStyle = d; x.fillRect(0, 0, 128, 128) })) } return spots.get(k) };
const star = made(64, 64, x => { const d = x.createRadialGradient(32, 32, 0, 32, 32, 12); d.addColorStop(0, '#fff'); d.addColorStop(.35, 'rgba(240,255,250,.95)'); d.addColorStop(1, 'rgba(240,255,250,0)'); x.fillStyle = d; x.fillRect(0, 0, 64, 64); for (const k of [0, 1]) { x.setTransform(k ? 0 : 1, k ? 1 : 0, k ? 1 : 0, k ? 0 : 1, 32, 32); x.scale(1, .055); const e = x.createRadialGradient(0, 0, 0, 0, 0, 31); e.addColorStop(0, 'rgba(240,255,250,1)'); e.addColorStop(.4, 'rgba(240,255,250,.4)'); e.addColorStop(1, 'rgba(240,255,250,0)'); x.fillStyle = e; x.fillRect(-32, -560, 64, 1120) } });
const speck = (i, x, y, a, big = 1) => { if (a < .02) return; const w = wink(i), z = (3.5 + 9 * roll(i, 6) ** 3 + 5 * w) * big; g.globalAlpha = clamp(a * (.3 + w)); g.drawImage(star, x - z / 2, y - z / 2, z, z) };

// Flare. The fade is worked out once in a small picture and stretched, so it is perfectly even.
const rims = new Map(), rim = (c, far) => { const key = c + '|' + far; if (!rims.has(key)) { if (rims.size > 8) rims.clear(); const k = 5, w = Math.ceil(W / k), h = Math.ceil(H / k), R = 34; rims.set(key, made(w, h, x => { const im = x.createImageData(w, h), d = im.data; for (let y = 0, o = 0; y < h; y++) for (let X = 0; X < w; X++, o += 4) { const ax = Math.abs((X + .5) * k - W / 2) - (W / 2 - R), ay = Math.abs((y + .5) * k - H / 2) - (H / 2 - R), len = Math.max(0, R - Math.hypot(Math.max(ax, 0), Math.max(ay, 0)) - Math.min(Math.max(ax, ay), 0)), t = Math.min(1, len / far), e = (1 - t) ** 2 * (1 + 2 * t), a = (.62 * Math.exp(-3 * t) + .32 * Math.exp(-15 * t)) * e, wh = .5 * Math.exp(-16 * t); d[o] = c[0] + (255 - c[0]) * wh; d[o + 1] = c[1] + (255 - c[1]) * wh; d[o + 2] = c[2] + (255 - c[2]) * wh; d[o + 3] = 255 * a + roll(o, 9) * .9 } x.putImageData(im, 0, 0) })) } return rims.get(key) };
// A point on the window's edge: [x, y, and which way is inward], d pixels from the bottom middle, to the right.
const around = (d, R) => { const a = W / 2 - R, c = R * TAU / 4, s = H - 2 * R; if (d < a) return [W / 2 + d, H, 0, -1]; d -= a; if (d < c) { const n = d / R; return [W - R + Math.sin(n) * R, H - R + Math.cos(n) * R, -Math.sin(n), -Math.cos(n)] } d -= c; if (d < s) return [W, H - R - d, -1, 0]; d -= s; if (d < c) { const n = d / R; return [W - R + Math.cos(n) * R, R - Math.sin(n) * R, -Math.cos(n), Math.sin(n)] } return [W - R - (d - c), 0, 0, 1] };
let small; function flare(c, run, a, deep) {
  const mask = (x, w, h) => { if (run >= 1.28) return; const k = x.createConicGradient(-TAU / 4, w / 2, h / 2), e = clamp(run / 2, 0, .5); for (const [p, o] of [[0, 1], [Math.max(0, e - .09), 1], [e, 0], [1 - e, 0], [Math.min(1, 1 - e + .09), 1], [1, 1]]) k.addColorStop(p, `rgba(0,0,0,${o})`); x.globalCompositeOperation = 'destination-in'; x.fillStyle = k; x.fillRect(0, 0, w, h); x.globalCompositeOperation = 'source-over' };
  const tex = rim(c, deep); small = small || made(1, 1, () => 0); small.width = tex.width; small.height = tex.height; const x = small.getContext('2d'); x.drawImage(tex, 0, 0); mask(x, small.width, small.height); g.globalAlpha = a; g.imageSmoothingQuality = 'high'; g.drawImage(small, 0, 0, W, H);
  const R = 30, all = W / 2 - R + R * TAU / 2 + H - 2 * R + W / 2 - R, seen = f => ss(run, run - .18, 1 - f); g.globalCompositeOperation = 'lighter';
  for (let i = 0; i < 260; i++) { const f = roll(i, 1), r = (roll(i, 2) + clock * (.02 + .03 * roll(i, 3))) % 1, [X, Y, nx, ny] = around(f * all, R), o = 3 + r * deep * .95, m = i % 2 ? 1 : -1; speck(i, W / 2 + m * (X + nx * o - W / 2), Y + ny * o, a * seen(f) * (1 - r) * Math.min(1, r * 9), 1.15) } g.globalCompositeOperation = 'source-over';
  if (liquid) { const P = []; for (let i = 0; i <= 260; i++) { const f = i / 260, [X, Y, nx, ny] = around(f * all, R), h = seen(f) * (9 + 4 * Math.sin(f * 30 - clock * 1.9) + 2.6 * Math.sin(f * 67 + clock * 2.4)); P.push([X + nx * h, Y + ny * h]) } const all2 = [...P, ...P.slice(1, -1).reverse().map(([X, Y]) => [W - X, Y])], inner = new Path2D(); all2.forEach(([X, Y], i) => i ? inner.lineTo(X, Y) : inner.moveTo(X, Y)); inner.closePath(); const body = new Path2D(inner); body.rect(-9, -9, W + 18, H + 18); g.globalAlpha = Math.min(1, a * 1.2); g.fillStyle = '#000'; g.fill(body, 'evenodd'); g.strokeStyle = css(c, 1, .3); g.lineWidth = 1.6; g.stroke(inner) } g.globalAlpha = 1 }

// Resonance, with the app's proportions. Both halves are one line, mirrored, from the bottom middle to a tip on the side.
function surf(a) { const u = W > 820 ? 2.1 : 1.3, own = 26, R = own + (Math.max(own, Math.min(W * .15, H * .3)) - own) * clamp(stretch * 3), low = W / 2 - R, c = R * TAU / 4, reach = low + c * .7 + stretch * (c * .3 + Math.max(0, H - 2 * R) * .66), tall = Math.min(H * .27, 260), N = 130, loud = Math.min(1.5, .25 + .75 * strong);
  const line = (big, busy, ph) => { const P = []; for (let i = 0; i <= N; i++) { const f = i / N, d = f * reach, [x, y, nx, ny] = around(d, R), e = 1 - ss(.55, 1, f), Q = Math.sqrt((d / (38 * u)) ** 2 + 1.2) - 1.095, k = Math.min(2, Math.floor(f * 3)), l = lv[k] + (lv[k + 1] - lv[k]) * ss(0, 1, f * 3 - k), move = .64 + (.24 * Math.sin(Q * 1.25 * busy - clock * 1.7 + ph) + .1 * Math.sin(Q * 2.3 * busy - clock * 2.4 + ph)) * Math.min(1.25, strong) * e, raw = (l * .95 * strong + .08) * move, side = 1 + (Math.min(1, R * .27 / tall) - 1) * ss(low * .45, low, d); P.push([x, y, nx, ny, tall * big * raw / Math.sqrt(1 + raw * raw * .7) * side * e * e + 2.5 * u * e - 6 * u * (1 - e), e]) } return P };
  const at = (p, m, o = 0) => { const h = p[4] + o, x = p[0] + p[2] * h; return [m ? W - x : x, p[1] + p[3] * h] }, shape = P => { const s = new Path2D(), r = P.slice().reverse(); r.forEach((p, i) => i ? s.lineTo(...at(p, 1)) : s.moveTo(...at(p, 1))); P.forEach(p => s.lineTo(...at(p, 0))); const t = P[N]; s.lineTo(W + 9, t[1]); s.lineTo(W + 9, H + 9); s.lineTo(-9, H + 9); s.lineTo(-9, t[1]); s.closePath(); return s };
  const cool = toward(tint, [90, 150, 255], .4), P = line(1, 1, 0), glow = spot(tint);
  for (const [big, busy, ph, o, col] of [[1.5, .8, 1.4, .34, cool], [1.28, 1.1, 3.1, .42, tint]]) { const B = line(big, busy, ph), top = Math.max(...B.map(p => p[4])), f = g.createLinearGradient(0, H - top - 8, 0, H); f.addColorStop(0, css(col, o * Math.min(1, loud))); f.addColorStop(1, css(col, .05)); g.globalAlpha = a; g.fillStyle = f; g.fill(shape(B)) }
  g.globalCompositeOperation = 'lighter'; const far = (30 + 26 * lv[0] * Math.min(strong, 1.3)) * u; for (let i = 0; i <= N; i += 2) for (const m of [0, 1]) { const e = P[i][5] * loud; if (e < .03) continue; const [x, y] = at(P[i], m); g.globalAlpha = Math.min(1, .2 * e * a * Math.min(1, reach / N / 7)); g.drawImage(glow, x - far, y - far, far * 2, far * 2) } g.globalCompositeOperation = 'source-over';
  g.globalAlpha = a; g.fillStyle = '#000'; g.fill(shape(P)); g.strokeStyle = css(tint, 1, .3); g.lineWidth = 1.7; for (const m of [0, 1]) for (let i = 1; i <= N; i++) { const e = P[i][5]; if (e < .02) continue; g.globalAlpha = Math.min(1, e * 1.2) * a; g.beginPath(); g.moveTo(...at(P[i - 1], m)); g.lineTo(...at(P[i], m)); g.stroke() }
  g.globalCompositeOperation = 'lighter'; const n = Math.round((W > 820 ? 420 : 200) * Math.min(1.5, .2 + .8 * strong)); for (let i = 0; i < n; i++) { const r = (roll(i, 1) + clock * (.03 + .04 * roll(i, 2))) % 1, p = P[Math.floor(roll(i, 3) * N)], [x, y] = at(p, i % 2, 3 + Math.pow(r, 1.2) * far * 1.5 * (.4 + .6 * p[5])); speck(i, x, y, a * (1 - r) * Math.min(1, r * 10) * p[5] * 1.1, 1.2) } g.globalCompositeOperation = 'source-over'; g.globalAlpha = 1 }

// The black hole. Nothing is ever drawn inside it.
const lanes = Array.from({ length: 34 }, (_, i) => ({ k: 1 + Math.floor(roll(i, 50) * 3), b: .25 + .75 * roll(i, 90), f: roll(i, 13) * 6.28, h: roll(i, 17) * 6.28, w: .3 / (1 + i * .07), l: .6 + roll(i, 25) * 1.7 }));
function fall(x, y, R, a) { const reach = R * 1.9; g.save(); const out = new Path2D(); out.rect(0, 0, W, H); out.arc(x, y, R, 0, TAU); g.clip(out, 'evenodd'); g.globalCompositeOperation = 'lighter'; g.globalAlpha = a;
  const c = g.createRadialGradient(x, y, R, x, y, R * 1.34); c.addColorStop(0, css(tint, .95, .85)); c.addColorStop(.05, css(tint, .62, .45)); c.addColorStop(.2, css(tint, .3, .1)); c.addColorStop(.5, css(tint, .09)); c.addColorStop(1, css(tint, 0)); g.fillStyle = c; g.fillRect(x - reach, y - reach, reach * 2, reach * 2);
  lanes.forEach((o, i) => { const d = .018 + i * (.011 + i * .0006), rad = R * (1 + d * (1 + .05 * Math.sin(clock * .5))), m = (Math.exp(-9 * d) + .6 * Math.exp(-2.4 * d)) * o.b * (1 - d / .9); if (m < .02) return; const k = g.createConicGradient(0, x, y), N = 24; for (let j = 0; j <= N; j++) { const th = j / N * TAU, w = th - o.w * clock + i * .13; k.addColorStop(j / N, css(tint, clamp(m * (.46 + .34 * Math.sin(o.k * w + o.f) + .2 * Math.sin((o.k + 2) * w + o.h))), .3 + .4 * Math.exp(-6 * d))) } g.strokeStyle = k; g.lineWidth = o.l * 1.5; g.beginPath(); g.arc(x, y, rad, 0, TAU); g.stroke() });
  // Glitter spirals in and is gone at the edge.
  for (let i = 0; i < 420; i++) { const d = 1 - (roll(i, 1) + clock * (.014 + .02 * roll(i, 2))) % 1, r = R * (1.01 + .95 * Math.pow(d, 1.5)), th = roll(i, 3) * TAU + clock * .05 + (1 - d) * 1.7; speck(i, x + Math.cos(th) * r, y + Math.sin(th) * r, a * ss(1, .6, d) * ss(0, .05, d) * 1.1, 1.3) } g.restore(); g.globalAlpha = 1 }

// Orbit's strip on the window's edge, with its round lens while the page moves.
function strip(y, l, a) { const tall = 58, w = X => { let h = 6 * Math.sqrt(Math.max(0, 1 - Math.max(0, (Math.abs(X) - tall + 6) / 6) ** 2)); if (l > .01) { const r = 6 + 17 * l, e = Math.abs(X), c = e < r ? Math.sqrt(r * r - e * e) : 0, k = 9; h = Math.max(h, c) + k * Math.exp(-(((e - r * .92) / (r * .5)) ** 2)) * l * .35 } return h }, P = new Path2D(); P.moveTo(W + 2, y - tall); for (let X = -tall; X <= tall; X += 1.5) P.lineTo(W - w(X), y + X); P.lineTo(W + 2, y + tall); P.closePath();
  const s = spot(tint); g.globalCompositeOperation = 'lighter'; g.globalAlpha = a * .75; g.drawImage(s, W - 46, y - tall * 1.55, 92, tall * 3.1); if (l > .02) { g.globalAlpha = a * l * .8; g.drawImage(s, W - 62, y - 62, 124, 124) } for (let i = 0; i < 46; i++) { const r = (roll(i, 1) + clock * (.03 + .04 * roll(i, 2))) % 1, X = (roll(i, 3) * 2 - 1) * tall; speck(i, W - w(X) - 2 - r * 40, y + X, a * (1 - r) * Math.min(1, r * 8)) } g.globalCompositeOperation = 'source-over'; g.globalAlpha = a; g.fillStyle = '#000'; g.fill(P); g.strokeStyle = css(tint, .95, .3); g.lineWidth = 1.2; g.stroke(P); g.globalAlpha = 1 }

const box = e => e.getBoundingClientRect(), held = b => ss(H * .55, 0, b.top) * ss(H * .45, H * .95, b.bottom);
function say(i) { if (i === shown) return; shown = i; const n = notes[i]; dock.classList.toggle('big', i >= 0); if (n) { note.style.setProperty('--n', `rgb(${n[2]})`); note.children[1].innerHTML = `<b>${n[0]}</b>${n[1]}` } }
let worked = true;
function paint() {
  if (!W) return; if (live && worked) { g.setTransform(1, 0, 0, 1, 0, 0); g.clearRect(0, 0, v.width, v.height) } g.setTransform(q, 0, 0, q, 0, 0); worked = false;
  const B = end && box(end), E = edge && box(edge), R = wave && box(wave), big = W > 820;
  // Flare: something arrives, and its light runs from the camera down both sides and meets at the bottom.
  const here = E ? held(E) : 0;
  if (here > .5 && (since < clock - 7.6)) { turn = (turn + 1) % notes.length; since = clock } if (here < .05) since = -99;
  const t = clock - since, run = calm ? 1.3 : ss(0, 1.9, t) * 1.3, glow = calm ? 1 : ss(0, .5, t) * (1 - ss(4.6, 6.4, t)); say(here > .5 && turn >= 0 && (calm || t < 5.4) ? turn : -1);
  if (live && here * glow > .01) { worked = true; flare(notes[Math.max(turn, 0)][2], run, here * glow, big ? 120 : 70) }
  // Resonance: a made-up beat, bass in the middle and high notes towards the ends.
  const at = R ? held(R) : 0;
  if (live && at > .01) { const b = clock, want = [.3 + .62 * Math.pow(.5 + .5 * Math.sin(b * 1.9), 2), .28 + .4 * (.5 + .5 * Math.sin(b * 1.4 + 1)), .3 + .36 * (.5 + .5 * Math.sin(b * 2.1 + 2)), .24 + .36 * (.5 + .5 * Math.sin(b * 2.7 + 4))]; lv = want; worked = true; surf(at) }
  // The end: everything falls back into the hole that holds the button.
  const hole = $('#hole'); if (live && B && B.top < H && B.bottom > 0) { const h = box(hole), r = h.width / 2, x = h.left + r, y = h.top + r; worked = true; fall(x, y, r, ss(H * .95, H * .35, B.top)) }
  // Orbit's strip marks how far you are. Scrolling bulges it, like a finger would.
  const far = scrollY / Math.max(1, root.scrollHeight - innerHeight), past = film ? ss(0, -H * .5, box(film).bottom - H * 1.2) : 1, rest = past * (B ? ss(H * .2, H * .9, B.top) : 1) * (1 - at) * (1 - here);
  if (live && big && !calm && rest > .01) { const y = 120 + far * (H - 240); worked = true; strip(y, clamp(bulge), rest) }
  if (dock) dock.classList.toggle('on', past > .5 && !(B && B.top < H * .35));
  if (!calm && big) phones.forEach((f, i) => { const b = box(f.parentNode); if (b.bottom > -200 && b.top < H + 200) f.style.transform = `translateY(${((b.top + b.height / 2 - H / 2) * depth[i]).toFixed(1)}px)` }) }

if (!v) return; size(); new ResizeObserver(() => { size(); paint() }).observe(v); addEventListener('resize', size);
if (calm) { addEventListener('scroll', () => requestAnimationFrame(paint), { passive: true }); paint(); return }
let was = 0, slow = 0, n = 0;
const tick = ms => { const dt = Math.min(.05, (ms - was) / 1000 || .016); was = ms; clock += dt; const speed = Math.abs(scrollY - y0) / dt; y0 = scrollY; const goal = clamp(speed / 900); bulge += (goal - bulge) * (1 - Math.exp(-dt * (goal > bulge ? 12 : 4))); paint();
  if (worked) { slow += dt > .028 ? 1 : 0; if (++n === 60) { if (slow > 24 && q > .95) { q *= .75; size() } n = slow = 0 } } requestAnimationFrame(tick) };
requestAnimationFrame(tick);
window.sky = { paint, get q() { return q } };
})();
