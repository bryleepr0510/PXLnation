// The navigation pill and the color picker. Shapes, light and glitter are the app's own, from NavPill.kt, redrawn for the browser.
(() => {
const $ = s => document.querySelector(s), calm = matchMedia('(prefers-reduced-motion:reduce)').matches, root = document.documentElement;
const clamp = (x, a = 0, b = 1) => Math.min(b, Math.max(a, x)), smooth = (a, b, x) => { const t = clamp((x - a) / (b - a)); return t * t * (3 - 2 * t) };
const rgb = h => [1, 3, 5].map(i => parseInt(h.slice(i, i + 2), 16)), css = (c, a = 1) => `rgba(${c.map(Math.round)},${a})`, mix = (a, b, f) => a.map((x, i) => x + (b[i] - x) * f), WHITE = [255, 255, 255];
const turn = (c, deg) => { const [r, g, b] = c.map(x => x / 255), hi = Math.max(r, g, b), lo = Math.min(r, g, b), d = hi - lo, l = (hi + lo) / 2; if (d < .03) return mix(c, deg > 50 ? [120, 160, 190] : [190, 200, 205], .6);
  const h = ((hi === r ? (g - b) / d + 6 : hi === g ? (b - r) / d + 2 : (r - g) / d + 4) * 60 + deg) % 360, s = Math.max(.6, d / (1 - Math.abs(2 * l - 1) || 1)), a = s * Math.min(l, 1 - l); return [0, 8, 4].map(n => { const k = (n + h / 30) % 12; return 255 * (l - a * Math.max(-1, Math.min(k - 3, 9 - k, 1))) }) };
const roll = (i, n) => { const x = Math.sin(i * 127.1 + n * 311.7) * 43758.547; return x - Math.floor(x) };

// How the light falls off around the pill: worked out once per color, in half-dp steps, then drawn as a picture.
function glow(kin, c, half, r, far) { const k = 2, w = Math.ceil((half + r + far + 2) * 2 * k), up = (r + far + 2) * k, h = Math.ceil(up + 26 * k), v = document.createElement('canvas'); v.width = w; v.height = h; const x = v.getContext('2d'), im = x.createImageData(w, h), px = im.data;
  for (let j = 0, n = 0; j < h; j++) for (let i = 0; i < w; i++, n += 4) { const qx = Math.max(Math.abs((i + .5 - w / 2) / k) - half, 0); let qy = (j + .5 - up) / k, a = 0, m = 0;
    if (kin) { const l = Math.hypot(qx, qy), len = Math.max(l - r, 0), reach = far * (1 - .45 * smooth(0, 1, Math.max(qy, 0) / Math.max(l, .001))); let e = 1 - clamp(len / reach); e = e * e * (3 - 2 * e); const d = len / 9; a = (.6 * Math.exp(-.75 * d) + .5 * Math.exp(-8 * d)) * e; m = .6 * Math.exp(-11 * d) }
    else { if (qy > 0) qy *= 1.8; const d = Math.max(Math.hypot(qx, qy) - r, 0) / far; a = d >= 1 ? 0 : (.65 * Math.exp(-d * 5) + .35 * Math.exp(-d * d * 7)) * (1 - d) * (1 - d * d) }
    px[n] = c[0] + (255 - c[0]) * m; px[n + 1] = c[1] + (255 - c[1]) * m; px[n + 2] = c[2] + (255 - c[2]) * m; px[n + 3] = clamp(a + (roll(i, j) - .5) / 200 * (a > .004)) * 255 }
  x.putImageData(im, 0, 0); return { v, w: w / k, h: h / k, up: up / k } }

const star = c => { const v = document.createElement('canvas'); v.width = v.height = 48; const x = v.getContext('2d'), d = x.createRadialGradient(24, 24, 0, 24, 24, 9); d.addColorStop(0, '#fff'); d.addColorStop(.4, css(c, .9)); d.addColorStop(1, css(c, 0)); x.fillStyle = d; x.fillRect(0, 0, 48, 48);
  for (const k of [0, 1]) { x.setTransform(k ? 0 : 1, k ? 1 : 0, k ? 1 : 0, k ? 0 : 1, 24, 24); x.scale(1, .06); const e = x.createRadialGradient(0, 0, 0, 0, 0, 23); e.addColorStop(0, css(c, 1)); e.addColorStop(1, css(c, 0)); x.fillStyle = e; x.fillRect(-24, -400, 48, 800) } return v };

const own = [[34, 199, 214], [180, 92, 240], [255, 138, 76]]; // What the app starts with.
let pick = null; const mint = [138, 216, 194];

class Screen {
  constructor(canvas, style, capsule) { this.v = canvas; this.g = canvas.getContext('2d'); this.style = style; this.was = ''; this.fade = 0; this.cap = capsule; this.push = this.speed = 0; this.at = new Float32Array(24); this.t = 3; this.now = null; this.seen = false; this.ring = 0;
    new ResizeObserver(() => { this.size(); this.draw(0) }).observe(canvas); new IntersectionObserver(e => { const on = e[0].isIntersecting; if (on && !this.seen && !calm) { this.seen = true; this.last = performance.now(); requestAnimationFrame(m => this.tick(m)) } this.seen = on && !calm }).observe(canvas) }
  size() { const w = this.v.clientWidth, h = this.v.clientHeight, D = Math.min(devicePixelRatio || 1, 2); this.v.width = w * D; this.v.height = h * D; this.D = D; this.w = w / (this.d = w / 411); this.h = h / this.d }
  tick(ms) { if (!this.seen) return; const dt = Math.min(.05, (ms - this.last) / 1000); this.last = ms; this.t += dt; this.draw(dt); requestAnimationFrame(m => this.tick(m)) }
  set(s) { if (s === this.style) return; this.was = this.style; this.style = s; this.fade = calm ? 0 : 1; this.push = Math.max(this.push, .5); if (calm) this.draw(0) }
  tap() { this.speed = 26; if (calm) this.draw(0) }
  light(key, c, half, r, far) { const id = key + c.map(Math.round) + half.toFixed(0) + r.toFixed(0) + far.toFixed(0); this.kept = this.kept || {}; if (!this.kept[key] || this.kept[key].id !== id) this.kept[key] = Object.assign(glow(key === 'kin', c, half, r, far), { id }); return this.kept[key] }
  stars(c) { const id = '' + c.map(Math.round); if (this.sid !== id) { this.sid = id; this.tinted = star(mix(c, WHITE, .35)); this.white = this.white || star([240, 255, 250]) } }
  draw(dt) { if (!this.w) this.size(); const g = this.g, t = this.t; if (!this.w) return;
    for (let left = dt; left > 0;) { const s = Math.min(left, .006); left -= s; this.speed += (-this.push * 520 - this.speed * 24) * s; this.push += this.speed * s }
    const goal = pick ? [pick, turn(pick, 48), turn(pick, 96)] : own, kin = pick || mint; if (!this.now || calm) this.now = [...goal, kin]; else { const f = 1 - Math.exp(-dt * 7); this.now = this.now.map((c, i) => { const to = i < 3 ? goal[i] : kin; return Math.max(...c.map((x, j) => Math.abs(x - to[j]))) < 1.5 ? to : mix(c, to, f) }) }
    this.fade = Math.max(0, this.fade - dt * 3.4); g.setTransform(this.D * this.d, 0, 0, this.D * this.d, 0, 0); g.globalAlpha = 1; g.clearRect(0, 0, this.w, this.h); if (this.cap) this.capsule(t);
    const more = Math.max(this.push, 0), w = 132 + more * 9, h = 7 + more * 3; this.b = { x: this.w / 2, y: this.h - 15, w, h, l: (this.w - w) / 2, r: (this.w + w) / 2 };
    this.power = 1 - this.fade; this.paint(this.style, t, dt); if (this.fade > 0) { this.power = this.fade; this.paint(this.was, t, 0) } g.globalAlpha = 1 }
  bar(fill) { const g = this.g, b = this.b; g.globalAlpha = this.power; g.fillStyle = fill; g.beginPath(); g.roundRect(b.l, b.y - b.h / 2, b.w, b.h, b.h / 2); g.fill(); g.strokeStyle = 'rgba(0,0,0,.35)'; g.lineWidth = .75; g.beginPath(); g.roundRect(b.l + .4, b.y - b.h / 2 + .4, b.w - .8, b.h - .8, b.h / 2); g.stroke() }
  sweep(t) { const b = this.b, c = this.now, two = b.w * 2, off = t / 9 % 1 * two, l = this.g.createLinearGradient(b.l - two + off, 0, b.l + two + off, 0), order = [0, 1, 2, 1, 0, 1, 2, 1, 0]; order.forEach((n, i) => l.addColorStop(i / 8, css(c[n]))); return l }
  shine(key, c, far, p) { const b = this.b, l = this.light(key, c, b.w / 2 - b.h / 2, b.h / 2, far); this.g.globalAlpha = clamp(p) * this.power; this.g.drawImage(l.v, b.x - l.w / 2, b.y - l.up, l.w, l.h) }
  speck(img, x, y, size, a) { if (a < .02) return; this.g.globalAlpha = clamp(a) * this.power; this.g.drawImage(img, x - size / 2, y - size / 2, size, size) }
  paint(style, t, dt) { const g = this.g, b = this.b, [one, two] = this.now, kin = this.now[3];
    if (style === 'grad') this.bar(this.sweep(t));
    else if (style === 'glow') { this.shine('glow', one, 25, .8 * (.85 + .15 * Math.sin(t * 1.4))); this.bar(css(one)) }
    else if (style === 'glitter') { this.shine('glow', one, 20, .3); this.bar(css(one));
      for (let i = 0; i < 36; i++) { const run = t / (1.8 + 2.4 * roll(i, 1)) + roll(i, 2), n = Math.floor(run) % 997, f = run % 1, x = b.l - 9 + (b.w + 18) * roll(i, n + 3), y = b.y - b.h / 2 - (1 + (4 + 24 * roll(i, n + 5) ** 2) * (.35 + .65 * f)), a = Math.sin(Math.PI * f) * (.55 + .45 * Math.sin(t * (5 + 5 * roll(i, 7)) + i)), r = .5 + 1.1 * roll(i, n + 9); g.globalAlpha = clamp(a) * this.power; g.fillStyle = css([WHITE, mix(one, WHITE, .35), two][i % 3]); g.beginPath();
        if (i % 5) g.arc(x, y, r * .8, 0, 7); else { const s = r * 2.6; g.moveTo(x, y - s); g.quadraticCurveTo(x, y, x + s, y); g.quadraticCurveTo(x, y, x, y + s); g.quadraticCurveTo(x, y, x - s, y); g.quadraticCurveTo(x, y, x, y - s) } g.fill() } }
    else if (style === 'music') { const l = this.sweep(t), n = 24, step = (b.w - b.h) / n, lv = j => .45 + .35 * Math.sin(t * (2.2 + j) + j * 2); g.globalAlpha = this.power; g.fillStyle = l;
      for (let i = 0; i < n; i++) { const f = i * 3 / (n - 1), k = Math.min(Math.floor(f), 2), to = clamp((lv(k) + (lv(k + 1) - lv(k)) * (f - k)) * (.7 + .3 * Math.sin(i * 2.4 + t * 5)) * Math.sqrt(Math.sin(Math.PI * (i + .5) / n)) * 1.1); this.at[i] = calm ? to : this.at[i] + (to - this.at[i]) * (1 - Math.exp(-dt * (to > this.at[i] ? 26 : 9))); const r = step * .34, m = b.l + b.h / 2 + (i + .5) * step, top = b.h / 2 + this.at[i] * 26; g.beginPath(); g.roundRect(m - r, b.y - top, r * 2, top, r); g.fill() } this.bar(l) }
    else if (style === 'battery') { this.bar(css(mix(one, [138, 150, 146], .78))); g.save(); g.beginPath(); g.rect(b.l, b.y - b.h, b.w * .72, b.h * 2); g.clip(); this.bar(css(one)); g.restore() }
    else if (style === 'capsule') { const beat = .35 + .65 * Math.pow(.5 + .5 * Math.sin(t * 1.9), 2); this.shine('kin', kin, 30, .95 * (.8 + .25 * beat)); this.stars(kin);
      const round = b.w * 2 + 90; for (let i = 0; i < 230; i++) { const f = (roll(i, 1) + t * (.03 + .03 * roll(i, 2))) % 1, out = 1 + Math.pow(f, 1.3) * 27, s = roll(i, 3) * round; let x, y; if (s < b.w) { x = b.l + s; y = b.y - b.h / 2 - out } else if (s < b.w * 2) { x = b.l + s - b.w; y = b.y + b.h / 2 + out * .5; if (y > this.h - 1) continue } else { const th = (s - b.w * 2) / 90 * Math.PI * 2, e = b.h / 2 + out; x = b.x + Math.sign(Math.cos(th)) * (b.w / 2 - b.h / 2) + Math.cos(th) * e; y = b.y - Math.abs(Math.sin(th)) * e }
        const wink = Math.pow(.5 + .5 * Math.sin(t * (1.6 + 2.6 * roll(i, 4)) + roll(i, 5) * 40), 5); this.speck(i % 3 ? this.white : this.tinted, x, y, 2.4 + 5.6 * roll(i, 6) ** 3, (.34 + wink) * smooth(1, .5, f) * smooth(0, .06, f)) }
      g.globalAlpha = this.power; g.fillStyle = '#000'; g.beginPath(); g.roundRect(b.l, b.y - b.h / 2, b.w, b.h, b.h / 2); g.fill(); g.strokeStyle = css(kin, .6); g.lineWidth = 1; g.beginPath(); g.roundRect(b.l + .5, b.y - b.h / 2 + .5, b.w - 1, b.h - 1, b.h / 2); g.stroke() }
    else this.bar(css(one)) }
  // The closed capsule, with the camera's light in the same color.
  capsule(t) { const g = this.g, c = this.now[3], x = this.w / 2, y = 42, hw = 92, hh = 25, R = 12, beat = .35 + .65 * Math.pow(.5 + .5 * Math.sin(t * 1.9), 2); this.stars(c); g.save(); g.beginPath(); g.roundRect(x - hw, y - hh, hw * 2, hh * 2, hh); g.fillStyle = '#000'; g.fill(); g.clip(); g.translate(x, y);
    g.save(); g.scale(2.1, 1); const l = g.createRadialGradient(0, 0, 0, 0, 0, hh); l.addColorStop(0, css(c, .7)); l.addColorStop(.45, css(c, .5)); l.addColorStop(.7, css(c, .18)); l.addColorStop(1, css(c, 0)); g.fillStyle = l; g.fillRect(-hh, -hh, hh * 2, hh * 2); g.restore();
    const e = g.createRadialGradient(0, 0, R, 0, 0, R * 1.9); e.addColorStop(0, css(mix(c, WHITE, .75), .95)); e.addColorStop(.18, css(mix(c, WHITE, .3), .55 + .2 * beat)); e.addColorStop(1, css(c, 0)); g.fillStyle = e; g.fillRect(-hh, -hh, hh * 2, hh * 2); g.translate(-x, -y); this.power = 1;
    for (let i = 0; i < 170; i++) { const f = (roll(i, 11) + t * (.012 + .014 * roll(i, 12))) % 1, th = roll(i, 13) * 6.283 + t * .02, q = R + 1.5 + f * 46, sx = x + Math.cos(th) * q * 1.05, sy = y + Math.sin(th) * q * .8, wink = Math.pow(.5 + .5 * Math.sin(t * (1 + 1.5 * roll(i, 14)) + roll(i, 15) * 40), 5); if (Math.hypot(sx - x, sy - y) > R + 1) this.speck(i % 3 ? this.white : this.tinted, sx, sy, 2.2 + 5 * roll(i, 16) ** 3, (.36 + wink) * smooth(1, .55, f) * smooth(0, 6, hh - Math.abs(sy - y))) }
    g.restore(); g.globalAlpha = 1; g.fillStyle = '#000'; g.beginPath(); g.arc(x, y, R, 0, 7); g.fill(); g.fillStyle = css(c); for (let i = 0; i < 4; i++) { const h = 6 + 15 * (.5 + .5 * Math.sin(t * (1.7 + i * .35) + i * 1.9)); g.beginPath(); g.roundRect(x + 56 + i * 6, y - h / 2, 3.2, h, 1.6); g.fill() }
    const s = g.createLinearGradient(x - 78, y - 14, x - 50, y + 14); s.addColorStop(0, '#f0806c'); s.addColorStop(1, '#5b2f63'); g.fillStyle = s; g.beginPath(); for (let i = 0; i <= 72; i++) { const a = i / 72 * 6.2832, q = 14 + .8 * Math.cos(12 * a); g.lineTo(x - 65 + q * Math.cos(a), y + q * Math.sin(a)) } g.fill(); g.fillStyle = '#fff'; g.beginPath(); g.arc(x - 65, y, 4.6, 0, 7); g.fill() }
}

const a = $('#navsky'), b = $('#huesky'); if (!a || !a.getContext || !a.getContext('2d').roundRect) return; root.classList.add('can');
const nav = new Screen(a, 'grad'), both = new Screen(b, 'capsule', true), styles = [...document.querySelectorAll('#styles button')], about = $('#about');
const show = s => { nav.set(s.value); styles.forEach(x => x.setAttribute('aria-pressed', x === s)); about.textContent = s.dataset.say };
// It walks through the styles slowly until someone picks one.
let chosen = calm; styles.forEach(s => s.onclick = () => { chosen = true; show(s) }); setInterval(() => { if (!chosen && nav.seen && !document.hidden) show(styles[(styles.findIndex(x => x.value === nav.style) + 1) % styles.length]) }, 4200);
for (const s of [nav, both]) s.v.addEventListener('pointerdown', e => { const r = s.v.getBoundingClientRect(); if (r.bottom - e.clientY < 46 * s.d) s.tap() });

const dots = [...document.querySelectorAll('#dots button')], mixer = $('#mixer'), name = $('#hue'), flash = $('#flash');
function color(hex, said, from) { pick = rgb(hex); root.style.setProperty('--pick', hex); dots.forEach(d => d.setAttribute('aria-pressed', d === from)); mixer.parentNode.classList.toggle('on', from === mixer); name.textContent = said; flash.classList.remove('go'); void flash.offsetWidth; flash.classList.add('go'); dispatchEvent(new CustomEvent('pick', { detail: pick })); if (calm) { nav.draw(0); both.draw(0) } }
dots.forEach(d => d.onclick = () => color(d.value, `${d.getAttribute('aria-label')}. The capsule at the top of the page has it too.`, d)); mixer.oninput = () => color(mixer.value, 'Your own mix. The capsule at the top of the page has it too.', mixer);
})();
