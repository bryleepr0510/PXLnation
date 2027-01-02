// One scroll, one step: the page glides to the next place where everything lines up, and never rests halfway.
// What moves with the scroll, like the opening, plays through on the way. On a touch screen the finger stays in charge: see the end.
(() => {
const q = s => document.querySelector(s), film = q('#film'), root = document.documentElement;
if (!film || !film.classList.contains('live')) return; // Reduced motion, very large text or a very low window: scroll as usual.
root.classList.add('snap'); const mouse = matchMedia('(hover:hover) and (pointer:fine)').matches;
const SCENES = [0, 1.25, 2.1, 2.95, 4.1]; // The same numbers as in film.js, in screens.

// Every resting place, from the top of the page to the bottom. Measured when needed, so it's right after any change.
function stops() { const V = innerHeight, top = e => e.getBoundingClientRect().top + scrollY, end = root.scrollHeight - V, out = SCENES.map(u => top(film) + u * q('#stage').clientHeight);
  const add = (a, h, mid, dock = 0) => { const over = h - V; if (over <= V * .2) { out.push(mid ? a + (h - V - dock) / 2 : a); return } const n = Math.ceil(over / (V * .8)); for (let i = 0; i <= n; i++) out.push(a + over * i / n) };
  const block = (...l) => { const r = l.map(q).filter(Boolean).map(e => e.getBoundingClientRect()); if (r.length) { const a = Math.min(...r.map(b => b.top)), z = Math.max(...r.map(b => b.bottom)); const e = q(l[0]).closest('section').getBoundingClientRect(), n = out.length; add(a + scrollY, z - a, true, z - a < V - 150 ? 64 : 0); if (e.height > V) for (let i = n; i < out.length; i++) out[i] = Math.max(out[i], e.top + scrollY) } }, whole = (s, mid) => { const e = q(s); if (e) add(top(e), e.offsetHeight, mid) };
  if (innerWidth > 820) { block('.rec .big', '.rec .rows'); block('.rec .a', '.rec .c'); block('#orbit .t', '#orb'); block('#orbit figure') } else { whole('.rec'); whole('#orbit') }
  for (const s of ['#pill', '#constellation']) { const e = q(s), over = e.offsetHeight - V; over > 0 && over <= V * .2 ? out.push(top(e) + over * .6) : whole(s) } whole('#colors', true); whole('#community', true); whole('#modules');
  for (const s of ['#edge', '#resonance']) out.push(top(q(s)));
  if (root.classList.contains('shows') && innerWidth > 820) document.querySelectorAll('#also li').forEach((e, i) => { const r = e.getBoundingClientRect(), y = r.top + scrollY + r.height / 2 - V / 2; out.push(i ? y : Math.max(y, top(q('#also')))) }); else whole('#also');
  whole('#stowaways', true); whole('.asks'); const f = q('#hole').getBoundingClientRect(); out.push(f.top + scrollY + f.height / 2 - V / 2); whole('.sun'); out.push(end);
  return out.map(y => Math.round(Math.min(end, Math.max(0, y)))).sort((a, b) => a - b).filter((y, i, l) => !i || y - l[i - 1] > 40 || y === end) }

// The glide starts softly, never jerks when it gets a new goal, and lands softly.
let goal = null, lead = 0, y = 0, v = 0, was = 0, from = 0, raf = 0, rest = null;
function glide(to) { root.style.scrollSnapType = 'none'; if (goal === null) { y = lead = scrollY; v = 0; was = performance.now(); raf = requestAnimationFrame(move) } from = y; goal = to; rest = null }
function halt() { cancelAnimationFrame(raf); goal = null; root.style.scrollSnapType = '' }
function move(ms) { if (Math.abs(scrollY - Math.round(y)) > 3 && Math.abs(scrollY - y) > 3) return halt(); // Someone took the scroll bar.
  const dt = Math.min(.05, Math.max(0, (ms - was) / 1000)); was = ms; for (let i = 0; i < 4; i++) { const h = dt / 4, w = 9.5; lead += (goal - lead) * (1 - Math.exp(-13 * h)); v += ((lead - y) * w * w - 2 * w * v) * h; y += v * h }
  if (Math.abs(goal - y) < .6 && Math.abs(v) < 12) { y = goal; scrollTo({ top: y, behavior: 'instant' }); rest = stops().indexOf(goal); halt(); return } scrollTo({ top: y, behavior: 'instant' }); raf = requestAnimationFrame(move) }
function step(dir) { const l = stops(), at = goal ?? scrollY, to = dir > 0 ? l.find(s => s > at + 8) : l.findLast(s => s < at - 8); if (to !== undefined) glide(to); return to !== undefined }
const landing = () => goal === null || Math.abs(goal - y) < Math.abs(goal - from) * .3;

// A wheel sends one event for each notch. A trackpad sends many, and keeps sending weaker ones after the fingers leave: those don't count as a new scroll.
let last = 0, sum = 0, done = false, size = 0, way = 0;
if (mouse) addEventListener('wheel', e => { if (e.ctrlKey || e.metaKey || e.shiftKey || e.defaultPrevented || Math.abs(e.deltaX) > Math.abs(e.deltaY) || !e.deltaY) return; e.preventDefault();
  const d = e.deltaY * (e.deltaMode === 1 ? 33 : e.deltaMode === 2 ? innerHeight : 1), a = Math.abs(d), dir = Math.sign(d), now = e.timeStamp, notch = e.deltaMode === 1 || a >= 90 && Math.abs(a - size) < 1 || a >= 90 && now - last > 160;
  if (now - last > 160 || dir !== way) { sum = 0; done = false; size = 0 } else if (done && landing() && (notch || a > size * 1.5 + 6)) { done = false; sum = 0 } last = now; way = dir; size = notch ? a : size * .6 + a * .4; sum += a;
  if (!done && sum >= 10 && (landing() || Math.sign(goal - y) !== dir)) { done = true; step(dir) } }, { passive: false });

addEventListener('keydown', e => { if (e.defaultPrevented || e.ctrlKey || e.metaKey || e.altKey) return; const t = e.target, space = e.key === ' '; if (t.closest && t.closest('input,textarea,select,video,[contenteditable],[role=slider]') || space && t.closest && t.closest('button,a,label,summary')) return;
  if (e.key === 'Home' || e.key === 'End') { e.preventDefault(); const l = stops(); return glide(e.key === 'Home' ? 0 : l[l.length - 1]) } const dir = e.key === 'ArrowDown' || e.key === 'PageDown' || space && !e.shiftKey ? 1 : e.key === 'ArrowUp' || e.key === 'PageUp' || space ? -1 : 0; if (!dir) return; e.preventDefault(); if (landing() || Math.sign(goal - y) !== dir) step(dir) });

// Links inside the page land on the same places.
const near = t => stops().reduce((a, b) => Math.abs(b - t) < Math.abs(a - t) ? b : a);
document.addEventListener('click', e => { const a = e.target.closest('a[href^="#"]'), to = a && a.hash.length > 1 && document.getElementById(a.hash.slice(1)); if (!to || e.defaultPrevented || e.button || e.ctrlKey || e.metaKey || e.shiftKey) return; e.preventDefault(); history.pushState(null, '', a.hash); glide(near(to.getBoundingClientRect().top + scrollY)); if (!to.hasAttribute('tabindex')) to.tabIndex = -1; to.focus({ preventScroll: true }) });
window.glideTo = t => glide(near(t)); addEventListener('touchstart', halt, { passive: true });
// A new window size keeps the same place on the screen.
let wait; addEventListener('resize', () => { clearTimeout(wait); wait = setTimeout(() => { const l = stops(); if (rest !== null && l[rest] !== undefined && goal === null) scrollTo({ top: l[rest], behavior: 'instant' }) }, 150) });

// Touch: the opening snaps by itself, one scene for each swipe (see .scenes). After it you scroll freely, and only when you stop between two sections does the page finish the move.
if (mouse) return; let finger = false, y0 = scrollY, dir = 1; const arm = () => root.classList.toggle('scenes', film.getBoundingClientRect().bottom > 3); addEventListener('touchstart', () => { finger = true; y0 = scrollY; arm() }, { passive: true }); for (const k of ['touchend', 'touchcancel']) addEventListener(k, e => { finger = e.touches.length > 0 }, { passive: true });
addEventListener('scrollend', () => { if (finger) return; root.classList.remove('scenes'); /* links into the page must not be pulled back */ if (goal !== null) return; const V = q('#stage').clientHeight, y = scrollY, f = film.getBoundingClientRect(); if (Math.abs(y - y0) > 3) dir = Math.sign(y - y0); y0 = y;
  if (f.bottom > 3) { const l = [...SCENES.map(u => f.top + u * V), f.bottom]; if (l.some(t => Math.abs(t) < 4)) return; const to = dir > 0 ? l.find(t => t > -V * .12) : l.findLast(t => t < V * .12); if (to !== undefined) glide(Math.round(y + to)); return }
  for (const e of document.querySelectorAll('body>section:not(.film)')) { const t = e.getBoundingClientRect().top, p = t / innerHeight; if (t < 4 || p > .62) continue; glide(Math.round(p < .3 || dir > 0 ? y + t : y + t - innerHeight)); return } });
})();
