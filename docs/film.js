// The opening: one black shape with the camera's light inside. It starts as the whole screen and becomes the capsule.
// The light and glitter are the app's own, from Halo.kt and Liquid.kt, redrawn for the browser.
(() => {
const $ = s => document.querySelector(s), calm = matchMedia('(prefers-reduced-motion:reduce)').matches;
const blob = (n, d, r = 78) => { let s = ''; for (let i = 0; i <= 180; i++) { const t = i / 90 * Math.PI, q = r + d * Math.cos(n * t); s += (i ? 'L' : 'M') + (100 + q * Math.cos(t)).toFixed(1) + ' ' + (100 + q * Math.sin(t)).toFixed(1) } return s + 'z' };
$('#ck').setAttribute('d', blob(9, 7)); $('#fl').setAttribute('d', blob(7, 9)); $('#cl').setAttribute('d', blob(4, 18));
document.querySelectorAll('.ap').forEach(a => a.setAttribute('d', blob(12, 5, 92)));

const film = $('#film'), stage = $('#stage'), canvas = $('#sky'), cap = $('#cap'), timer = $('#timer'), bar = $('.bar'), beats = ['.b0', '.b1', '.b2', '.b3'].map($), shut = $('.shut'), open = $('#cap .open'), status = $('.status'), walls = [...document.querySelectorAll('.wall svg')];
const g = canvas.getContext('2d');
const clamp = (x, a = 0, b = 1) => Math.min(b, Math.max(a, x)), ss = (a, b, x) => { const t = clamp((x - a) / (b - a)); return t * t * (3 - 2 * t) }, mix = (a, b, t) => a + (b - a) * t;
const LAST = 4.6; let W = 0, H = 0, D = 1, q = 1, P = {}, live = false, words = [0, 0, 0, 0];

// All places on the stage, in pixels.
function measure() {
  W = stage.clientWidth; H = live ? stage.clientHeight : innerHeight; const phone = W <= 820; D = Math.min(devicePixelRatio || 1, 2) * q; canvas.width = Math.round(W * D); canvas.height = Math.round(H * D);
  const top = phone ? 26 : Math.max(24, H * .045), cw = Math.min(W * .86, 820, H * .9), ch = cw * .235, ow = Math.min(W * .93, 680, H * (phone ? .6 : .68)), oh = ow * .55;
  P = { phone, top, dp: phone ? 2.1 : 2.7, ow, oh, cw,
    hero: { l: -90, t: -90, r: W + 90, b: H + 90, c: 0, x: phone ? W * .5 : W * .735, y: phone ? H * .25 : H * .4, R: phone ? Math.min(W * .17, H * .1) : Math.min(H * .2, W * .13) },
    shut: { l: (W - cw) / 2, t: top, r: (W + cw) / 2, b: top + ch, c: ch / 2, x: W / 2, y: top + ch / 2, R: ch * .29 },
    open: { l: (W - ow) / 2, t: top, r: (W + ow) / 2, b: top + oh, c: ow * .1, x: W / 2, y: top + oh * .135, R: ow * .034 } };
  const b = beats[0].getBoundingClientRect(), s = stage.getBoundingClientRect(), h = beats[0].querySelector('h1').getBoundingClientRect(); words = [-200, h.top - s.top, phone ? W + 200 : Math.max(...[...beats[0].children].map(c => c.getBoundingClientRect().right)) + 10, H + 200]; if (phone) { const room = h.top - s.top; P.hero.y = Math.min(P.hero.y, room / 2 + 20); P.hero.R = Math.min(P.hero.R, (room - 70) * .3) } return b.height }

const put = (el, x, y, w, h, o) => { el.style.cssText = `transform:translate(${Math.round(x)}px,${Math.round(y)}px);width:${Math.round(w)}px;height:${Math.round(h)}px;opacity:${o.toFixed(3)};--u:${(w / 100).toFixed(2)}px;visibility:${o < .01 ? 'hidden' : 'visible'}` };
const say = (el, a, b, u, c, d) => { const i = a < 0 ? 1 : ss(a, b, u), o = c ? ss(c, d, u) : 0; el.style.opacity = (i * (1 - o)).toFixed(3); el.style.transform = `translateY(${Math.round((1 - i) * 42 - o * 42)}px)`; el.style.pointerEvents = i * (1 - o) > .6 ? 'auto' : 'none' };

// The page's own colors, until someone picks another one further down.
let T = null; const C3 = (base, f, a) => { const c = T ? T.map(x => Math.round(f < 1 ? x * f : x + (255 - x) * (f - 1))) : base; return `rgba(${c},${a})` };
let hand = [0, 0], bend = 0, touched = -9, aim = [0, 0], lean = [0, 0], last = [0, 0], stir = 0, lit = 0, clock = 20, home = null;
function draw(u) {
  const A = P.hero, B = P.shut, C = P.open, a = ss(.12, .95, u), o = ss(1.5, 2.05, u), s = { }; for (const k in A) s[k] = mix(mix(A[k], B[k], a), C[k], o);
  const neb = ss(3.25, 3.8, u), drop = neb * (P.phone ? H * .17 : 38), grow = 1 + neb * (Math.min(1.32, W * .94 / P.ow) - 1); // Nebula is the big moment.
  s.l = W / 2 - (W / 2 - s.l) * grow; s.r = W - s.l; s.b = s.t + (s.b - s.t) * grow; s.y = s.t + (s.y - s.t) * grow; s.R *= grow; s.t += drop; s.b += drop; s.y += drop;
  const sp = ss(2.3, 2.85, u) * (1 - ss(3.05, 3.5, u)), th = P.ow * .385, gap = P.ow * .022, ty = s.b + gap - (1 - sp) * (th + gap + 8), ins = (1 - sp) * P.ow * .05;
  const t = clock, bass = .35 + .65 * Math.pow(.5 + .5 * Math.sin(t * 1.9), 2), high = .45 + .55 * (.5 + .3 * Math.sin(t * 1.3 + 1) + .2 * Math.sin(t * 2.3));
  g.setTransform(D, 0, 0, D, 0, 0); g.globalAlpha = 1; g.clearRect(0, 0, W, H); const amp = neb * P.ow * .05;
  if (amp > .2) for (const [c, x, ph] of [[C3([63, 143, 125], .62, .6), 1.6, 1.9], [T ? C3(T, 1.12, .88) : '#6ba8ffe0', 1.45, 1.1], [C3([201, 255, 240], 1.72, 1), .5, .5]]) { g.fillStyle = c; g.fill(outline(s, amp, bass, high, x, ph, t)) }
  const body = outline(s, amp, bass, high, 0, 0, t); g.fillStyle = '#000';
  if (sp > 0) { const l = s.l + ins, rr = s.r - ins, c = P.ow * .1; body.roundRect(l, ty, rr - l, th, c); const d = ty - s.b; if (d > 0 && sp < .999) { const nw = P.ow * .4 * Math.pow(1 - d / gap, .7), x = W / 2; body.moveTo(x - nw - 26, s.b - 1); body.quadraticCurveTo(x - nw, s.b + d / 2, x - nw - 26, ty + 1); body.lineTo(x + nw + 26, ty + 1); body.quadraticCurveTo(x + nw, s.b + d / 2, x + nw + 26, s.b - 1); body.closePath() } }
  g.fill(body); light(s, body, t, neb, a, o, ss(.1, .4, u), 1 + .25 * bass * neb);
  if (!live) return;
  const w = s.r - s.l, shown = ss(.8, .98, u); put(cap, s.l, s.t, w, s.b - s.t, shown); shut.style.opacity = 1 - ss(1.55, 1.78, u); open.style.opacity = ss(1.82, 2.1, u); cap.tabIndex = shown > .6 ? 0 : -1;
  put(timer, s.l, ty, w, th, ss(.55, .95, sp)); say(beats[0], -1, 0, u, .1, .42); say(bar, -1, 0, u, .1, .42); say(beats[1], .78, 1.02, u, 2.14, 2.34); say(beats[2], 2.35, 2.6, u, 3.05, 3.28); say(beats[3], 3.4, 3.7, u);
  status.style.opacity = ss(.8, 1, u) * (1 - ss(3.2, 3.5, u)); const go = ss(3.1, 3.7, u); [[-60, -10], [70, 14], [-80, 20]].forEach(([x, y], i) => { walls[i].style.transform = `translate(${(x * go).toFixed(2)}vw,${(mix(8 + i * 5, -6 - i * 3, clamp(u / 3.4)) + y * go).toFixed(2)}vh) rotate(${(u * (6 + i * 3)).toFixed(2)}deg)` }) }

// The black shape. With [amp] its long edges swell outward, the same on both sides of the camera, and never inward.
const swell = (k, ph, t, u = k * k / (k + .16)) => ss(.8, .42, k) * (.5 + .27 * Math.sin(u * 7.5 - t * .9 + ph) + .23 * Math.sin(u * 14 + t * .7 + ph * 2.3));
function outline(s, amp, bass, high, more, ph, t) {
  const f = new Path2D(), { l, t: y, r, b } = s, c = Math.min(s.c, (b - y) / 2); if (amp < .2) { f.roundRect(l, y, r - l, b - y, c); return f }
  const half = (r - l) / 2, x0 = l + half, up = (x, top) => { const k = Math.abs(x - x0) / half, a = amp * (top ? bass : high), q = top ? 2.1 : 0; return a * (swell(k, q, t) + more * swell(k, q + ph, t)) };
  f.moveTo(l + c, y); for (let x = l + c; x <= r - c; x += 4) f.lineTo(x, y - up(x, 1)); f.lineTo(r - c, y); f.arcTo(r, y, r, y + c, c); f.lineTo(r, b - c); f.arcTo(r, b, r - c, b, c);
  for (let x = r - c; x >= l + c; x -= 4) f.lineTo(x, b + up(x, 0)); f.lineTo(l + c, b); f.arcTo(l, b, l, b - c, c); f.lineTo(l, y + c); f.arcTo(l, y, l + c, y, c); f.closePath(); return f }

const rnd = n => { const x = Math.sin(n * 127.1 + 11.7) * 43758.5453; return x - Math.floor(x) };
// One speck of glitter with its four fine rays, in white and in the theme's colors.
const star = rgb => { const c = document.createElement('canvas'), n = c.width = c.height = 64, x = c.getContext('2d'); const d = x.createRadialGradient(32, 32, 0, 32, 32, 13); d.addColorStop(0, '#fff'); d.addColorStop(.35, `rgba(${rgb},.95)`); d.addColorStop(1, `rgba(${rgb},0)`); x.fillStyle = d; x.fillRect(0, 0, n, n);
  for (const k of [0, 1]) { x.setTransform(k ? 0 : 1, k ? 1 : 0, k ? 1 : 0, k ? 0 : 1, 32, 32); x.scale(1, .055); const e = x.createRadialGradient(0, 0, 0, 0, 0, 31); e.addColorStop(0, `rgba(${rgb},1)`); e.addColorStop(.4, `rgba(${rgb},.45)`); e.addColorStop(1, `rgba(${rgb},0)`); x.fillStyle = e; x.fillRect(-32, -560, 64, 1120) } return c };
const white = star('240,255,250'), hues = ['92,240,196', '112,172,255', '240,170,255', '255,193,66', '240,255,250'].map(star);
const specks = Array.from({ length: 620 }, (_, i) => ({ a: rnd(i) * 6.2832, d: rnd(i + 900), s: .5 + Math.pow(rnd(i + 1800), 3) * 1.5, v: .006 + rnd(i + 2700) * .012, w: .7 + rnd(i + 3600) * 1.3, f: rnd(i + 4500) * 40, x: rnd(i + 5400) * 6.283, y: rnd(i + 6300) * 6.283, deep: .25 + rnd(i + 7200) * .9 }));
const lanes = Array.from({ length: 44 }, (_, i) => ({ k: 1 + Math.floor(rnd(i + 50) * 3), g: .2 + .8 * rnd(i + 90), f: rnd(i + 130) * 6.28, h: rnd(i + 170) * 6.28, w: .34 / (1 + i * .07), o: rnd(i + 210) * .05, l: .5 + rnd(i + 250) * 1.6 }));

function light(s, body, t, neb, a, o, away, pulse) {
  const R = s.R, x = Math.round(s.x * D) / D, y = Math.round(s.y * D) / D, wide = Math.max(x - s.l, s.r - x), up = y - s.t, down = s.b - y, N = 40; g.save(); g.clip(body); g.translate(x, y);
  // How far the light may reach in each direction, so it has always faded out before the edge.
  const edge = Array.from({ length: N + 1 }, (_, i) => { const c = Math.cos(i / N * 6.2832), v = Math.sin(i / N * 6.2832), h = (v < 0 ? up : down) * .98; return 1 / Math.hypot(c / wide, v / h) });
  const tall = Math.max(R * 1.3, Math.min(up, down)), full = 1 - a, far = Math.min(wide, R * (4.2 + full * 2));
  g.globalCompositeOperation = 'lighter';
  for (const v of [-1, 1]) { const h = Math.min(v < 0 ? up : down, far * .8); g.save(); g.beginPath(); g.rect(-W * 2, v < 0 ? -H * 2 : 0, W * 4, H * 2); g.clip(); g.scale(far, h); const c = g.createRadialGradient(0, 0, 0, 0, 0, 1), k = R / far; c.addColorStop(0, C3([96, 190, 166], .86, .5 * lit)); c.addColorStop(Math.min(.9, k), C3([96, 190, 166], .86, .42 * lit)); c.addColorStop(Math.min(.95, k + (1 - k) * .35), C3([60, 140, 122], .62, .13 * lit)); c.addColorStop(1, C3([40, 110, 96], .5, 0)); g.fillStyle = c; g.fillRect(-1, v < 0 ? -1 : 0, 2, 1); g.restore() }
  // Fine rings. Each turns at its own pace, the inner ones faster.
  const dim = Math.max(.7, R / 60); for (let i = 0; i < lanes.length; i++) { const q = lanes[i], d = .035 + i * (.03 + i * .0016) + q.o * .5, rad = R * (1 + d * pulse), m = lit * 1.15 * (Math.exp(-4.6 * d) + .8 * Math.exp(-.95 * d)) * q.g; if (m < .012 || rad > wide) continue;
    const c = g.createConicGradient(0, 0, 0); let any = false; for (let j = 0; j <= N; j++) { const th = j / N * 6.2832, w = th - q.w * t + i * .13, b = .46 + .34 * Math.sin(q.k * w + q.f) + .2 * Math.sin((q.k + 2) * w + q.h), al = clamp(m * b * ss(1, .35, rad / edge[j % N])), z = Math.round(150 + 100 * Math.exp(-2.2 * d)); any = any || al > .01; c.addColorStop(j / N, T ? C3(T, 1 + z / 340, al.toFixed(3)) : `rgba(${z},255,${Math.min(255, z + 78)},${al.toFixed(3)})`) }
    if (!any) continue; g.strokeStyle = c; g.lineWidth = q.l * dim * (1 + d * .5); g.beginPath(); g.arc(0, 0, rad, 0, 6.2832); g.stroke() }
  // The bright rim that touches the camera.
  const out = Math.min(R * 1.55, Math.max(tall, R * 1.3)), c = g.createRadialGradient(0, 0, R, 0, 0, out); c.addColorStop(0, C3([238, 255, 250], 1.9, .95 * lit)); c.addColorStop(.12, C3([180, 246, 224], 1.45, .6 * lit)); c.addColorStop(.45, C3([110, 205, 180], .95, .2 * lit)); c.addColorStop(1, C3([80, 170, 150], .7, 0)); g.fillStyle = c; g.beginPath(); g.arc(0, 0, out, 0, 6.2832); g.fill(); g.restore();
  // Glitter: white at rest. When the phone or pointer tilts it, each speck catches the light in its own color.
  g.save(); g.globalCompositeOperation = 'lighter'; const size = mix(P.phone ? 15 : 21, P.phone ? 9 : 13, a), span = mix(Math.hypot(W, H) * .8, wide * 1.02, a), n = Math.round(mix(P.phone ? 380 : 620, 300, a));
  for (let i = 0; i < n; i++) { const q = specks[i], d = (q.d + t * q.v) % 1, rad = R * 1.06 + Math.pow(d, mix(1.25, 1.5, a)) * span; let px = x + Math.cos(q.a + t * .006) * rad - lean[0] * 34 * q.deep, py = y + Math.sin(q.a + t * .006) * rad - lean[1] * 26 * q.deep;
    if (bend > 1) { const ex = px - hand[0], ey = py - hand[1], e = Math.hypot(ex, ey) || 1, z = Math.sqrt(e * e + bend * bend) / e; px = hand[0] + ex * z; py = hand[1] + ey * z } if (Math.hypot(px - x, py - y) < R * 1.04 + 1) continue; const ox = Math.max(s.l - px, px - s.r, 0), oy = Math.max(s.t - py, py - s.b, 0), past = Math.hypot(ox, oy); let al = past > 0 ? neb * clamp(1 - past / 46) * .9 : 1; if (al < .01) continue;
    const mx = Math.sin(q.x + lean[0] * 8), my = Math.sin(q.y + lean[1] * 8 + q.x), f = Math.exp(-(mx * mx + my * my) * 3), wink = Math.pow(.5 + .5 * Math.sin(t * q.w + q.f), 5) + f * stir; al *= Math.min(1, .2 + wink) * ss(0, .03, d) * ss(1, .55, d) * lit;
    if (past === 0) al *= mix(1, ss(0, 7, Math.min(px - s.l, s.r - px, py - s.t, s.b - py)), a); // Nothing stops hard at the edge.
    if (py > words[1] - 30 && px < words[2]) al *= mix(.22, 1, away);
    if (o > 0) { const w = s.r - s.l, h = s.b - s.t; al *= 1 - o * .92 * ss(s.l - 10, s.l + 20, px) * ss(s.l + w * .68, s.l + w * .56, px) * ss(s.t + h * .3, s.t + h * .36, py) * ss(s.t + h * .66, s.t + h * .6, py) } // Words stay clean.
    if (al < .012) continue;
    const z = size * q.s * (1 + .5 * f * stir) * (.75 + .5 * wink), e = stir * .95, hue = hues[Math.floor(Math.abs(q.x * .8 + px * .004 + py * .006 + lean[0] * 6 + lean[1] * 4)) % 5]; if (e < .97) { g.globalAlpha = Math.min(1, al * (1 - e)); g.drawImage(white, px - z / 2, py - z / 2, z, z) } if (e > .03) { g.globalAlpha = Math.min(1, al * e * 1.25); g.drawImage(hue, px - z / 2, py - z / 2, z, z) } }
  g.restore(); g.globalAlpha = 1; g.fillStyle = '#000'; g.beginPath(); g.arc(x, y, R, 0, 6.2832); g.fill(); // The camera itself always stays dark.
}

addEventListener('pick', e => { T = e.detail; if (!live) draw(0) });
const here = () => clamp(-film.getBoundingClientRect().top / H, 0, LAST + .6);
if (g && g.createConicGradient && g.roundRect) {
  live = !calm; if (live) film.classList.add('live'); film.style.height = live ? `${(LAST + 1) * 100}svh` : '';
  const tall = measure(); if (live && (tall > H * .8 || beats.slice(1).some(b => b.offsetHeight > H * .52))) { live = false; film.classList.remove('live'); film.style.height = ''; measure() } // Very large text or a very low window gets the plain page.
  if (live) { for (const [id, n] of [['capsule', 1.25], ['nebula', 4.1]]) { document.getElementById(id).removeAttribute('id'); const m = document.createElement('span'); m.className = 'mark'; m.id = id; m.style.top = `${n * 100}svh`; film.append(m) } for (const n of [0, 2.1, 2.95]) { const m = document.createElement('span'); m.className = 'mark'; m.style.top = `${n * 100}svh`; film.append(m) } if (/^#(capsule|nebula)$/.test(location.hash)) document.getElementById(location.hash.slice(1)).scrollIntoView({ behavior: 'instant' }) }
  let u = live ? here() : 0, was = 0, run = false, slow = 0, n = 0;
  const tick = ms => { if (!run) return; const dt = Math.min(.05, (ms - was) / 1000 || .016); was = ms; clock += dt; lit = Math.min(1, lit + dt / 1.5); const go = 1 - Math.exp(-dt * 11), to = here(); u += (to - u) * go; if (Math.abs(to - u) < .0006) u = to;
    if (clock - touched > 2.5) { const k = ss(3.5, 3.9, u); aim = [Math.sin(clock * .8) * .42 * k, Math.cos(clock * .55) * .3 * k] } // Nobody is tilting it, so Nebula shows it by itself, slowly.
    for (const i of [0, 1]) { lean[i] += (aim[i] - lean[i]) * (1 - Math.exp(-dt * 5)) } const v = Math.hypot(lean[0] - last[0], lean[1] - last[1]) / dt; last = [...lean]; stir += (clamp(v * 3.2) - stir) * (1 - Math.exp(-dt * (v * 3.2 > stir ? 6 : .9)));
    bend += ((clock - touched < 1.6 ? 92 * (1 - ss(.3, 1, u) * .6) : 0) - bend) * (1 - Math.exp(-dt * 4)); draw(u); slow += dt > .03 ? 1 : 0; if (++n === 50) { if (slow > 25 && q > .5) { q *= .72; measure() } n = slow = 0 } requestAnimationFrame(tick) };
  if (live) { new IntersectionObserver(e => { const on = e[0].isIntersecting; if (on && !run) { run = true; was = performance.now(); u = here(); requestAnimationFrame(tick) } run = on }).observe(stage);
    addEventListener('pointermove', e => { if (e.pointerType === 'mouse') hand = [e.clientX, e.clientY - stage.getBoundingClientRect().top], touched = clock, aim = [e.clientX / W - .5, e.clientY / H - .5].map(x => x * 1.3) }, { passive: true });
    addEventListener('deviceorientation', e => { if (e.gamma == null) return; home = home || [e.gamma, e.beta]; home[0] += (e.gamma - home[0]) * .004; home[1] += (e.beta - home[1]) * .004; touched = clock; aim = [clamp((e.gamma - home[0]) / 32, -1, 1), clamp((e.beta - home[1]) / 32, -1, 1)] });
    cap.onclick = () => { const to = film.offsetTop + H * (u < 1.8 ? 2.1 : u < 2.9 ? 2.95 : 1.25); window.glideTo ? glideTo(to) : scrollTo({ top: to, behavior: 'smooth' }) }; beats[0].addEventListener('focusin', () => { if (here() > .2) scrollTo({ top: 0 }) });
    let sec = 1495; setInterval(() => { if (!run) return; sec = sec > 1 ? sec - 1 : 1495; $('#left').textContent = `${Math.floor(sec / 60)}:${String(sec % 60).padStart(2, '0')}` }, 1000) }
  else { lit = 1; draw(0) }
  let w0 = W; new ResizeObserver(() => { if (stage.clientWidth === w0 && (!live || stage.clientHeight === H)) return; w0 = stage.clientWidth; measure(); if (!live) draw(0) }).observe(stage); document.fonts && document.fonts.ready.then(() => { measure(); if (!live) draw(0) });
} else canvas.remove();

// The edge light comes up as its part fills the screen and goes out again after it.
const edge = $('#edge'), rim = () => { const b = edge.getBoundingClientRect(), v = innerHeight; if (b.bottom > -v && b.top < v * 2) edge.style.setProperty('--g', (ss(v * .7, 0, b.top) * ss(v * .35, v * .95, b.bottom)).toFixed(3)) };
if (!calm) { addEventListener('scroll', rim, { passive: true }); rim() }
const io = new IntersectionObserver(a => a.forEach(({ isIntersecting: i, target: v }) => i ? v.play().catch(() => { v.controls = true }) : v.pause()), { threshold: .2 }); document.querySelectorAll('video').forEach(v => { if (calm) v.controls = true; else io.observe(v) });
// Straight to the newest file. Without an answer, the buttons open the release page.
fetch('https://api.github.com/repos/bryleepr0510/PXLnation/releases/latest').then(r => r.json()).then(r => { const a = r.assets.find(a => a.name.endsWith('.apk')); if (a) document.querySelectorAll('.get').forEach(b => { b.href = a.browser_download_url; if (!b.matches('.go')) b.textContent = 'Download ' + r.tag_name.slice(1) + ' for Pixel' }) }).catch(() => {});
})();
