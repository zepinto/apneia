// The page is a dive: the scroll position is the depth. Drawn like the game's Painter.kt, in metres, 9.5 to a screen.
(() => {
'use strict';
const cv = document.getElementById('lake'), c = cv.getContext('2d');
if (!c) return;
const still = matchMedia('(prefers-reduced-motion: reduce)');
const {sin, cos, PI, abs, hypot, atan2, min, max, exp, random, floor} = Math;
const clamp = (v, a, b) => max(a, min(b, v)), mixf = (a, b, k) => a + (b - a) * k;
const hash = (i, k) => { const v = sin(i * 12.9898 + k * 78.233) * 43758.547; return v - floor(v); };

// ---- colours: blue where it is dark, green where the light comes in ----
const AT = [0, 6, 44, 70, 104, 150, 196, 255], RR = [1, 2, 5, 8, 17, 58, 138, 230], GG = [6, 12, 42, 68, 104, 156, 208, 252], BB = [12, 19, 64, 90, 116, 146, 182, 238];
const grey = (v, a = 1) => {
  v = clamp(v, 0, 255); let i = 0; while (i < 6 && v > AT[i + 1]) i++;
  const f = (v - AT[i]) / (AT[i + 1] - AT[i]), m = q => (q[i] + (q[i + 1] - q[i]) * f) | 0;
  return 'rgba(' + m(RR) + ',' + m(GG) + ',' + m(BB) + ',' + clamp(a, 0, 1) + ')';
};
const BLACK = grey(4), INK = 'rgb(2,18,22)';
const sprite = (n, stops) => { const b = document.createElement('canvas'); b.width = b.height = n; const g = b.getContext('2d'), r = g.createRadialGradient(n / 2, n / 2, 0, n / 2, n / 2, n / 2); stops.forEach(s => r.addColorStop(s[0], s[1])); g.fillStyle = r; g.fillRect(0, 0, n, n); return b; };
const glow = sprite(128, [[0, grey(255)], [.25, grey(255, .35)], [.6, grey(255, .09)], [1, grey(255, 0)]]);
const cloud = sprite(64, [[0, 'rgba(74,176,150,1)'], [.5, 'rgba(74,176,150,.47)'], [1, 'rgba(74,176,150,0)']]);
const grainTile = (() => { const b = document.createElement('canvas'); b.width = b.height = 256; const g = b.getContext('2d'), d = g.createImageData(256, 256); for (let i = 0; i < d.data.length; i += 4) { d.data[i] = d.data[i + 1] = d.data[i + 2] = random() * 256; d.data[i + 3] = 20; } g.putImageData(d, 0, 0); return b; })();
const grain = c.createPattern(grainTile, 'repeat');

// ---- the lake, measured from the page ----
let W, H, dpr, scale, half, narrow, surfPx, bed, top = 0, bottom = 0, t = 0, shore = 0;
let ledges = [], trees = [], plants = [], sections = [], apples = [];
const depthOf = px => (px - surfPx) / scale;
function layout() {
  W = cv.clientWidth; H = cv.clientHeight; dpr = min(devicePixelRatio || 1, 1.5);
  cv.width = W * dpr; cv.height = H * dpr;
  scale = H / 9.5; half = W / scale / 2; narrow = W < 720; surfPx = H * .62;
  const page = document.documentElement.scrollHeight;
  bed = depthOf(page) - 1.1; shore = narrow ? half * .15 : -half * .12;
  sections = [...document.querySelectorAll('[data-side]')].map(e => { const r = e.getBoundingClientRect(); return {y: depthOf(r.top + scrollY + r.height / 2), side: +e.dataset.side, name: e.id}; });
  ledges = [...document.querySelectorAll('[data-ledge]')].map((e, i) => { const r = e.getBoundingClientRect(); return {y: depthOf(r.bottom + scrollY) + 1.2, side: +e.dataset.ledge, w: half * (narrow ? .75 : .62), seed: i * 7 + 3, grove: e.dataset.grove === '1'}; });
  plants = []; trees = []; apples = [];
  const sow = (x0, x1, yAt, far) => { for (let x = x0, i = 0; x < x1; i++) { const k = i * 3.7 + x0 * 5 + yAt(x0) * 2; const q = hash(i, k);
    plants.push({x, y: yAt(x) + .15, kind: q < .42 ? 0 : q < .65 ? 1 : 2, len: q < .42 ? 1.4 + hash(i, k + 1) * 3 : .5 + hash(i, k + 2) * 1.2, ph: hash(i, k + 3) * 6, far: hash(i, k + 4)}); x += .22 + hash(i, k + 5) * .5; } };
  for (const l of ledges) {
    const a = l.side < 0 ? -half - .5 : half - l.w, b = l.side < 0 ? -half + l.w : half + .5;
    sow(a + .3, b - .3, () => l.y, 0);
    if (l.grove) for (let k = 0; k < 2; k++) grow(l.side * (half - l.w * (.3 + .5 * k)), l.y + .1, 1.9 - k * .4, .16, l.seed + k, true);
  }
  sow(-half - .5, half + .5, bedAt, 0);
  // Bare trees on the shore.
  for (let k = 0; k < (narrow ? 2 : 4); k++) { const x = -half + (shore + half) * (.06 + .27 * k) - (narrow ? .1 : 0); grow(x, landAt(x) + .2, narrow ? 1.35 : 1.6 + hash(k, 5) * .5, .15, k + 40, false); }
  if (child.dry) { child.x = childShore(); child.y = landAt(child.x) - .42; }
  cat.home = null;
}
const childShore = () => mixf(-half, shore, narrow ? .66 : .72);
const landAt = x => { const u = (x + half) / (shore + half); return u < 1 ? -1.75 * (1 - u) ** 1.1 + sin(x * 1.9) * .06 * (1 - u) : (u - 1) * half * .9 + (u - 1) ** 2 * 4; };
const bedAt = x => bed + sin(x * .5) * .18 + sin(x * 1.3 + 1) * .08;
function grow(x0, y0, len, th, seed, fruit) {
  let s = seed * 31; const r = () => hash(++s, seed), segs = [];
  const branch = (x, y, a, l, w, n) => { const x1 = x + cos(a) * l, y1 = y + sin(a) * l; segs.push([x, y, x1, y1, w]);
    if (n > 0) for (let k = 2 + (r() < .55 ? 1 : 0); k--;) branch(x1, y1, a + (r() - .5) * 1.7, l * (.58 + r() * .24), w * .6, n - 1);
    else if (fruit && r() < .09) apples.push({x: x1, y: y1, ph: r() * 6}); };
  branch(x0, y0, -PI / 2 + (r() - .5) * .3, len, th, 5);
  trees.push({y0: y0 - len * 3.5, y1: y0, segs});
}

// ---- water ----
const ripples = [];
const swell = x => { let y = 0; for (const r of ripples) { const d = abs(x - r.x) - r.age * 1.6; y -= cos(d * 4) * exp(-d * d * 1.6) * r.s * exp(-r.age * 1.3); } return y; };
const wave = x => sin(x * 1.1 + t * 1.1) * .045 + sin(x * 2.7 - t * 1.7) * .022 + swell(x);
function background() {
  if (top < 0) { const g = c.createLinearGradient(0, -6, 0, 0); g.addColorStop(0, grey(50)); g.addColorStop(.6, grey(112)); g.addColorStop(1, grey(172)); c.fillStyle = g; c.fillRect(-half, top, half * 2, -top + .2);
    c.fillStyle = grey(140, .55); hill(.9, 1.3, 3); c.fillStyle = grey(112, .5); hill(.5, 2.1, 7); }
  const g = c.createLinearGradient(0, 0, 0, bed);
  [[0, 168], [2.2 / bed, 128], [6 / bed, 98], [.42, 72], [.7, 46], [1, 20]].sort((a, b) => a[0] - b[0]).forEach(s => g.addColorStop(clamp(s[0], 0, 1), grey(s[1])));
  c.fillStyle = g; c.beginPath(); c.moveTo(-half, max(top, 0));
  if (top < .5) for (let x = -half; x <= half + .2; x += .2) c.lineTo(x, wave(x)); else { c.lineTo(-half, top); c.lineTo(half, top); }
  c.lineTo(half + .2, bottom); c.lineTo(-half, bottom); c.fill();
}
function hill(h, f, s) { c.beginPath(); c.moveTo(-half, .1); for (let x = -half; x <= half + .3; x += .3) c.lineTo(x, -h - sin(x * .25 * f + s) * .35 - sin(x * .11 * f + s * 2) * .45); c.lineTo(half + .3, .1); c.fill(); }
function shafts() {
  if (top > 13) return;
  const g = c.createLinearGradient(0, 0, 0, 13); g.addColorStop(0, grey(255, .17)); g.addColorStop(1, grey(255, 0)); c.fillStyle = g;
  for (let i = 0; i < 6; i++) { const x = -half + (i + .5) * half / 3 + sin(t * .13 + i * 2) * .8, w = .35 + hash(i, 2) * .7; c.globalAlpha = .55 + .45 * sin(t * .35 + i * 1.7); c.beginPath(); c.moveTo(x, 0); c.lineTo(x + w, 0); c.lineTo(x + w * 2.4 + 3.2, 13); c.lineTo(x + 2.2, 13); c.fill(); }
  c.globalAlpha = 1;
}
function mist() { for (let i = 0; i < 5; i++) { const wide = half * 2 + 16, x = -wide / 2 + (hash(i, 11) * wide + t * (.12 + .05 * i)) % wide, r = 3.5 + 3 * hash(i, 12), span = 15, y = top + (((hash(i, 13) * span - top * .4) % span) + span) % span - 3; c.globalAlpha = .13 + .05 * sin(t * .17 + i * 2); c.drawImage(cloud, x - r * 1.7, y - r * .7, r * 3.4, r * 1.4); } c.globalAlpha = 1; }
/** Rock walls on both sides; the far ones slide slower. */
function walls(par, ink, inset, amp, seed) {
  const mid = (top + bottom) / 2, off = mid * (1 - par); c.fillStyle = ink;
  for (const s of [-1, 1]) { c.beginPath(); c.moveTo(s * (half + 1), max(top, par === 1 ? .2 : 1.5) - .1);
    for (let y = max(top - .5, par === 1 ? .2 : 1.5); y < bottom + .5; y += .3) { const v = y - off, grow = clamp((y - 1.5) / 5, 0, 1); c.lineTo(s * (half - grow * max(0, inset + (sin(v * .43 + seed * s) * .6 + sin(v * 1.17 + seed) * .25 + sin(v * 3.1 + s) * .07) * amp)), y); }
    c.lineTo(s * (half + 1), bottom + .5); c.fill(); }
}
function ground() {
  c.fillStyle = BLACK;
  if (top < 16) { c.beginPath(); c.moveTo(-half - 1, 9); c.lineTo(-half - 1, landAt(-half)); for (let x = -half; x < shore + half * .5; x += .12) c.lineTo(x, landAt(x)); const xe = shore + half * .5, ye = landAt(xe); c.bezierCurveTo(xe + .5, ye + 1.5, -half + 1.2, ye + 2, -half - .2, ye + 8); c.lineTo(-half - 1, ye + 8); c.fill();
    c.strokeStyle = BLACK; c.lineWidth = .035; c.beginPath(); for (let x = -half, i = 0; x < shore - .1; x += .11, i++) { const h = .12 + hash(i, 9) * .28; c.moveTo(x, landAt(x) + .05); c.quadraticCurveTo(x, landAt(x) - h * .6, x + sin(t * .9 + x) * .04 + (hash(i, 4) - .5) * .18, landAt(x) - h); } c.stroke();
    shoes(mixf(-half, shore, .86), true); shoes(mixf(-half, shore, .92), false); }
  for (const l of ledges) if (l.y < bottom + 1 && l.y > top - 3) { const e = half - l.w; c.beginPath(); c.moveTo(l.side * (half + 1), l.y);
    for (let x = half; x > e; x -= .2) c.lineTo(l.side * x, l.y + sin(x * 3 + l.seed) * .05);
    c.quadraticCurveTo(l.side * (e - .25), l.y + .3, l.side * (e + .3), l.y + .7); c.quadraticCurveTo(l.side * (e + l.w * .5), l.y + 1, l.side * (half + .25), l.y + 2.6); c.lineTo(l.side * (half + 1), l.y + 2.6); c.fill();
    for (let k = 0; k < 6; k++) { const x = e + .2 + hash(k, l.seed) * (l.w - .3), r = .1 + hash(k, l.seed + 1) * .16; c.beginPath(); c.ellipse(l.side * x, l.y + .03, r * 1.3, r, 0, 0, 7); c.fill(); } }
  if (bottom > bed - 1) { c.beginPath(); c.moveTo(-half - 1, bottom + 1); for (let x = -half - .2; x < half + .3; x += .2) c.lineTo(x, bedAt(x)); c.lineTo(half + 1, bottom + 1); c.fill(); }
}
function shoes(x, frost) { const s = frost ? 1.25 : 1; c.fillStyle = frost ? grey(205) : BLACK; for (const k of [0, .24]) { const a = x + k * s, y = landAt(a) + .03; c.beginPath(); c.moveTo(a, y); c.lineTo(a, y - .2 * s); c.lineTo(a + .09 * s, y - .2 * s); c.quadraticCurveTo(a + .11 * s, y - .09 * s, a + .2 * s, y - .08 * s); c.lineTo(a + .2 * s, y); c.fill(); } }
function wood() {
  c.strokeStyle = BLACK; c.lineCap = 'round';
  for (const q of trees) if (q.y0 < bottom && q.y1 > top) for (const s of q.segs) { c.lineWidth = s[4]; c.beginPath(); c.moveTo(s[0], s[1]); c.lineTo(s[2], s[3]); c.stroke(); }
  for (const a of apples) if (a.y > top - 1 && a.y < bottom + 1) { const x = a.x + sin(t * .8 + a.ph) * .05, y = a.y - .22; c.strokeStyle = BLACK; c.lineWidth = .02; c.beginPath(); c.moveTo(a.x, a.y); c.lineTo(x, y); c.stroke(); halo(x, y, .5, .3); c.fillStyle = grey(208); c.beginPath(); c.arc(x, y, .1, 0, 7); c.fill(); }
}
function weed() {
  for (const p of plants) { if (p.y < top || p.y - p.len > bottom) continue;
    const ink = 'rgba(' + [(4 + 8 * p.far) | 0, (30 + 40 * p.far) | 0, (34 + 36 * p.far) | 0, .9 - .4 * p.far] + ')', bend = s => sin(t * .7 + p.ph + p.x * .2 - s * .8) * .09 * s + sin(p.ph) * .08 * s;
    c.strokeStyle = c.fillStyle = ink; c.beginPath();
    if (p.kind === 0) { c.moveTo(p.x, p.y); for (let s = 0; s < p.len;) { s += .34; c.lineTo(p.x + bend(s), p.y - s); } c.lineWidth = .055; c.stroke(); c.beginPath();
      for (let s = .3, k = 1; s < p.len; s += .24, k = -k) { const x = p.x + bend(s), y = p.y - s, l = .7 * (1 - .5 * s / p.len), f = sin(t * 1.1 + p.ph + s * 2) * .07; c.moveTo(x, y); c.quadraticCurveTo(x + k * l * .45, y - .34 + f, x + k * l, y - .26 + f * 2); c.quadraticCurveTo(x + k * l * .5, y + f, x, y); } c.fill(); }
    else if (p.kind === 1) { for (let k = -4; k < 5; k++) { const a = k * .24 + sin(t * .6 + p.ph) * .05, l = p.len * (1 - .05 * abs(k)); c.moveTo(p.x, p.y); c.quadraticCurveTo(p.x + sin(a) * l * .4, p.y - l * .6, p.x + sin(a) * l, p.y - cos(a) * l); } c.lineWidth = .045; c.stroke(); }
    else { for (let k = 0; k < 7; k++) { const l = p.len * (.6 + .4 * hash(k, p.x | 0)), x = p.x + (k - 3) * .09, e = x + bend(l) * 1.6 + (k - 3) * .07; c.moveTo(x - .035, p.y); c.quadraticCurveTo(x - .035, p.y - l * .6, e, p.y - l); c.quadraticCurveTo(x + .035, p.y - l * .6, x + .035, p.y); } c.fill(); } }
}
function fish(near) {
  const wide = half * 2 + 12, gap = near ? 5.5 : 4;
  for (let i = max(0, floor((top - 3) / gap)); i * gap < min(bottom + 3, bed - 2); i++) {
    const id = i + (near ? 100 : 0), dir = hash(id, 1) < .5 ? -1 : 1, v = dir * (.35 + .5 * hash(id, 2)); let u = (hash(id, 3) * wide + t * v) % wide; if (u < 0) u += wide;
    const alone = near && i % 4 === 2, n = alone ? 1 : 8 + floor(hash(id, 4) * 9), cx = -wide / 2 + u, cy = 2.4 + i * gap + hash(id, 5) * 2 + sin(t * .25 + i) * .4, size = alone ? .5 : near ? .15 + .08 * hash(id, 6) : .1 + .05 * hash(id, 6);
    c.beginPath();
    for (let k = 0; k < n; k++) { let x = cx + (alone ? 0 : (hash(k, id) - .5) * 4 + sin(t * .5 + k * 1.3) * .25), y = cy + (alone ? 0 : (hash(k, id + 40) - .5) * 1.6 + sin(t * .8 + k * 2.1) * .12);
      if (near) { const dx = x - child.x, dy = y - child.y, d = hypot(dx, dy) + .05, a = 1.5 * exp(-d * d / 3); x += dx / d * a; y += dy / d * a; }
      if (y < .4) continue;
      const s = size * (.8 + .4 * hash(k, id + 80)), q = sin(t * (alone ? 4 : 9) + k * 1.9) * s * .22;
      c.moveTo(x + dir * s, y); c.quadraticCurveTo(x + dir * s * .2, y - s * .52, x - dir * s * .7, y + q * .4); c.lineTo(x - dir * s * 1.25, y - s * .36 + q); c.lineTo(x - dir * s * 1.08, y + q); c.lineTo(x - dir * s * 1.25, y + s * .36 + q); c.lineTo(x - dir * s * .7, y + q * .4); c.quadraticCurveTo(x + dir * s * .2, y + s * .46, x + dir * s, y); }
    const dim = clamp(1 - cy / bed, .25, 1); c.fillStyle = !near ? 'rgba(5,54,64,.6)' : i % 2 ? 'rgba(128,206,184,' + .6 * dim + ')' : 'rgba(3,30,38,.85)'; c.fill(); }
}
const halo = (x, y, r, a) => { c.globalAlpha = clamp(a, 0, 1); c.drawImage(glow, x - r, y - r, r * 2, r * 2); c.globalAlpha = 1; };

// ---- the village on the lake bed; one window is still lit ----
function village() {
  if (bottom < bed - 6) return;
  const n = narrow ? 2 : 5;
  for (let k = 0; k < n; k++) { const x = -half + (k + .5) * 2 * half / n + (hash(k, 3) - .5) * .5, w = narrow ? 1.7 : 2.5 + hash(k, 4) * .6, h = 1.7 + hash(k, 5) * .9, y = bed + .3;
    c.fillStyle = grey(9); c.beginPath(); c.moveTo(x - w / 2, y); c.lineTo(x - w / 2, y - h); c.lineTo(x - w / 2 - .25, y - h); c.lineTo(x, y - h - 1.25); c.lineTo(x + w / 2 + .25, y - h); c.lineTo(x + w / 2, y - h); c.lineTo(x + w / 2, y); c.fill();
    for (const s of [-1, 1]) { const lit = k === n - 1 && s < 0, a = x + s * w * .24, b = y - h * .72; if (lit) halo(a, b, 1.6, .5 + .06 * sin(t * 2.1)); c.fillStyle = lit ? grey(226) : grey(38); c.fillRect(a - .2, b - .24, .4, .48); c.strokeStyle = grey(9); c.lineWidth = .045; c.beginPath(); c.moveTo(a, b - .24); c.lineTo(a, b + .24); c.moveTo(a - .2, b); c.lineTo(a + .2, b); c.stroke(); } }
}

// ---- bubbles: somebody below lets them go ----
let big = [], beads = [], motes = Array.from({length: 60}, () => ({x: random(), y: random(), z: .4 + random() * .9, s: .008 + random() * .014}));
const trail = y => (narrow ? half * .55 : half * .5) + sin(y * .3) * half * .12;
function bubbleAt(x, y, r, a = 1) {
  halo(x, y, r * 2.8 + .2, .42 * a); const q = sin(t * 5.3 + x * 3) * .05;
  c.beginPath(); c.ellipse(x, y, r * (1.05 + q), r * (.95 - q), 0, 0, 7); c.fillStyle = grey(225, .24 * a); c.fill(); c.strokeStyle = grey(252, .95 * a); c.lineWidth = .02 + r * .05; c.stroke();
  c.beginPath(); c.arc(x, y, r * .78, 3.4, 4.49); c.lineWidth = .02 + r * .1; c.stroke(); c.beginPath(); c.arc(x + r * .38, y + r * .42, r * .08, 0, 7); c.fillStyle = grey(255, .8 * a); c.fill();
}
const puff = (x, y, n) => { for (let i = 0; i < n; i++) beads.push({x: x + (random() - .5) * .4, y: y + (random() - .5) * .4, r: .02 + random() * .05, life: 3}); };

// ---- the child ----
const child = {x: 0, y: -1, vx: 0, vy: 0, ang: -PI / 2, kick: 0, face: 1, lungs: 1, dry: true, air: false, scarf: null, hug: null};
const aim = {x: 0, y: 0, until: 0};
function steer(dt) {
  const mid = (top + bottom) / 2;
  if (child.dry) {
    child.y = landAt(child.x) - .42; child.ang = -PI / 2; child.kick += dt * .6;
    if (scrollY > H * .06) { child.dry = false; child.air = true; child.vx = (shore + .9 - child.x) * 1.15; child.vy = -3; }
    else return;
  }
  if (child.air) { // the leap from the shore
    child.vy += 8 * dt; child.x += child.vx * dt; child.y += child.vy * dt; child.ang = atan2(child.vy, child.vx); child.kick += dt * 6;
    if (child.y > wave(child.x) && child.vy > 0 && child.x > shore) { child.air = false; ripples.push({x: child.x, s: .3, age: 0}); puff(child.x, .4, 16); play('splash'); }
    else if (child.y > landAt(child.x) - .3 && child.x < shore) child.y = landAt(child.x) - .3;
    if (child.x > shore + 2) child.vx *= .9;
    if (top > 2) child.air = false;
    return;
  }
  let gx, gy;
  if (performance.now() < aim.until) { gx = aim.x / scale - half; gy = top + aim.y / scale; }
  else { let s = {side: -1}, d = 1e9; for (const q of sections) if (abs(q.y - mid) < d) { d = abs(q.y - mid); s = q; }
    gx = narrow ? sin(t * .25) * half * .5 : -s.side * half * .42 + sin(t * .31) * .9; gy = mid + (narrow ? 2.5 : .3) + sin(t * .47) * .6; }
  if (child.dodge > 0) { child.dodge -= dt; gy -= 2.5; }
  gx = clamp(gx, -half + .7, half - .7); gy = clamp(gy, .12, bed - .5);
  const dx = gx - child.x, dy = gy - child.y, d = hypot(dx, dy), v = min(d * 1.5, 5.5 + max(0, d - 5) * 2);
  const k = 1 - exp(-dt * 3); child.vx += ((d > .25 ? dx / d * v : 0) - child.vx) * k; child.vy += ((d > .25 ? dy / d * v : 0) - child.vy) * k;
  const was = child.y; child.x += child.vx * dt; child.y += child.vy * dt;
  child.y = clamp(child.y, max(.1, top - .3), max(bottom + .3, .2)); if (was > .5 && child.y <= .5) { ripples.push({x: child.x, s: .16, age: 0}); play('splash', .5); }
  const speed = hypot(child.vx, child.vy); if (abs(child.vx) > .25) child.face = child.vx > 0 ? 1 : -1;
  let a = (speed > .35 ? atan2(child.vy, child.vx) : -PI / 2 + child.face * .35) - child.ang; while (a > PI) a -= 2 * PI; while (a < -PI) a += 2 * PI;
  child.ang += a * (1 - exp(-dt * (speed > .35 ? 6 : 1.8))); child.kick += dt * (1.6 + min(speed, 4) * 3.4);
  // breath
  if (child.y < .45) child.lungs = min(1, child.lungs + dt * .7);
  else if (child.hug) { const b = child.hug; child.lungs = min(1, child.lungs + dt * .22); b.r -= dt * .055; if (b.r < .1) { puff(b.x, b.y, 4); child.hug = null; } }
  else child.lungs = max(.04, child.lungs - dt / 22);
  if (child.lungs < .28 && !child.hug && !big.some(b => b.kind)) big.push({x: clamp(child.x + 1, -half + .5, half - .5), y: min(bottom + .6, bed), r: .4, ph: 0, kind: true});
}
function figure() {
  const dry = child.dry, ang = child.ang, dx = cos(ang), dy = sin(ang), side = abs(dx) > .12 ? (dx > 0 ? 1 : -1) : child.face, bx = -dy * side, by = dx * side, ox = child.x, oy = child.y, light = .35 + .65 * child.lungs, moving = hypot(child.vx, child.vy), kick = child.kick;
  const X = (f, s) => ox + dx * f + bx * s, Y = (f, s) => oy + dy * f + by * s, seg = (a, b, e, f, w) => { c.lineWidth = w; c.beginPath(); c.moveTo(a, b); c.lineTo(e, f); c.stroke(); };
  const hug = child.hug; if (hug) { hug.x = X(.42, .42); hug.y = Y(.42, .42); halo(hug.x, hug.y, 3.4, .4); bubbleAt(hug.x, hug.y, hug.r); }
  halo(X(.45, .08), Y(.45, .08), 1.7, .34 * light);
  c.strokeStyle = c.fillStyle = BLACK; c.lineCap = c.lineJoin = 'round';
  const nx = X(.27, -.04), ny = Y(.27, -.04), S = child.scarf || (child.scarf = Array.from({length: 8}, (_, i) => [nx, ny + i * .1])); S[0] = [nx, ny];
  for (let i = 1; i < 8; i++) { S[i][0] += sin(t * 2.4 + i * .8) * .0025 - child.face * .0015; S[i][1] += dry ? .03 : .002; const ex = S[i][0] - S[i - 1][0], ey = S[i][1] - S[i - 1][1], e = hypot(ex, ey); if (e > .1) { S[i][0] = S[i - 1][0] + ex / e * .1; S[i][1] = S[i - 1][1] + ey / e * .1; } }
  c.lineWidth = .075; c.beginPath(); S.forEach((p, i) => i ? c.lineTo(p[0], p[1]) : c.moveTo(p[0], p[1])); c.stroke();
  for (let leg = 0; leg < 2; leg++) { const p = kick * 1.9 + leg * PI, a = dry ? (leg ? .06 : -.06) : sin(p) * .3 + .1, kf = -.2 - cos(a) * .25, ks = sin(a) * .25, b = dry ? a : a - (.25 + .35 * max(0, sin(p - 1.1))), ff = kf - cos(b) * .25, fs = ks + sin(b) * .25;
    seg(X(-.17, 0), Y(-.17, 0), X(kf, ks), Y(kf, ks), .115); seg(X(kf, ks), Y(kf, ks), X(ff, fs), Y(ff, fs), .085); const tf = dry ? .02 : -.13, ts = dry ? .11 : -.03; seg(X(ff, fs), Y(ff, fs), X(ff + tf, fs + ts), Y(ff + tf, fs + ts), .07); }
  c.beginPath(); c.moveTo(X(.3, -.07), Y(.3, -.07)); c.lineTo(X(.3, .08), Y(.3, .08)); c.quadraticCurveTo(X(.05, .16), Y(.05, .16), X(-.27, .17), Y(-.27, .17)); c.lineTo(X(-.24, -.15), Y(-.24, -.15)); c.quadraticCurveTo(X(.05, -.14), Y(.05, -.14), X(.3, -.07), Y(.3, -.07)); c.fill();
  const sx = X(.22, .02), sy = Y(.22, .02);
  for (let arm = 0; arm < 2; arm++) if (hug) { const a = atan2(sy - hug.y, sx - hug.x) + (arm ? -.9 : .9), hx = hug.x + cos(a) * hug.r, hy = hug.y + sin(a) * hug.r, ex = (sx + hx) / 2 + bx * .08, ey = (sy + hy) / 2 + by * .08 + .05; seg(sx, sy, ex, ey, .085); seg(ex, ey, hx, hy, .07); }
    else { const a = dry ? PI + (arm ? .08 : -.08) : 1.5 + cos(kick * .75 + arm * .5) * (moving > .4 ? 1.15 : .4), ef = .22 + cos(a) * .2, es = .02 + sin(a) * .2, b = a - (dry ? .25 : .5), hf = ef + cos(b) * .2, hs = es + sin(b) * .2; seg(sx, sy, X(ef, es), Y(ef, es), .085); seg(X(ef, es), Y(ef, es), X(hf, hs), Y(hf, hs), .07); }
  const hx = X(.45, .03), hy = Y(.45, .03); c.fillStyle = BLACK; c.beginPath(); c.arc(hx, hy, .185, 0, 7); c.fill();
  for (let i = 0; i < 4; i++) { const a = i * .16 - .24, s = sin(t * 2 + i) * .03; seg(hx - bx * .1, hy - by * .1, hx + dx * a - bx * (.24 + s), hy + dy * a - by * (.24 + s), .05); }
  const mf = dry || abs(dy) > .9 ? .02 : .09, mx = hx + dx * mf + bx * .1, my = hy + dy * mf + by * .1; halo(mx, my, .5, .75 * light); c.fillStyle = grey(70 + 185 * light); c.beginPath(); c.ellipse(mx, my, .115, .088, ang, 0, 7); c.fill();
}

// ---- the catfish: blind, but it hears ----
const cat = {home: null, x: 0, y: 0, face: -1, mood: 'rest', alarm: 0, timer: 0, tx: 0, ty: 0, vx: 0};
const girth = [.34, .62, .82, .9, .84, .7, .54, .4, .28, .18];
function prowl(dt) {
  const s = sections.find(q => q.name === 'catfish'); if (!s) return;
  if (cat.home === null) { cat.home = s.y + (narrow ? .2 : 2.6); cat.x = restX(); cat.y = cat.home; cat.mood = 'rest'; cat.face = -1; }
  if (cat.mood === 'alert') { cat.alarm = min(1, cat.alarm + dt * 1.1); cat.timer -= dt; if (cat.timer < 0) { cat.mood = 'charge'; cat.face = cat.tx < cat.x ? -1 : 1; play('rush'); if (hypot(child.x - cat.tx, child.y - cat.ty) < 3) child.dodge = 1.2; } }
  else if (cat.mood === 'charge') { cat.vx += cat.face * 26 * dt; cat.x += cat.vx * dt; cat.y += (cat.ty - cat.y) * (1 - exp(-dt * 4)); if (abs(cat.x) > half + 11) { puff(cat.tx, cat.ty, 14); cat.mood = 'away'; cat.timer = 3; cat.vx = 0; } }
  else if (cat.mood === 'away') { cat.alarm = 0; cat.timer -= dt; if (cat.timer < 0) { cat.face = -1; cat.x = half + 10; cat.y = cat.home; cat.mood = 'back'; } }
  else if (cat.mood === 'back') { cat.vx = -1.6; cat.x += cat.vx * dt; if (cat.x <= restX()) { cat.mood = 'rest'; cat.vx = 0; } }
}
const restX = () => narrow ? -half * .1 : -half * .05;
function heard(x, y) { if (cat.home !== null && cat.mood === 'rest' && cat.y > top - 1 && cat.y < bottom + 1) { cat.mood = 'alert'; cat.timer = 1.1; cat.tx = x; cat.ty = y; play('growl'); } }
function catfish() {
  if (cat.home === null || cat.y < top - 4 || cat.y > bottom + 4) return;
  const k = narrow ? .62 : 1, f = cat.face, v = abs(cat.vx), amp = .05 + min(.1, v * .012), rate = 1.1 + v * .9, breath = 1 + sin(t * 1.2) * .025, sx = i => f * .8 - f * i * .78, sy = i => sin(t * rate - i * .55) * amp * i + .1;
  halo(cat.x - f * 2.5 * k, cat.y - .5, 7 * k, .3);
  if (cat.mood === 'alert') { const far = hypot(cat.x - cat.tx, cat.y - cat.ty); for (let i = 0; i < 4; i++) { const q = (t * .9 + i * .25) % 1; c.strokeStyle = grey(235, .6 * cat.alarm * (1 - q * .7)); c.lineWidth = .05; c.beginPath(); c.arc(cat.tx, cat.ty, .5 + q * far, 0, 7); c.stroke(); } }
  c.save(); c.translate(cat.x, cat.y); c.scale(k, k); c.fillStyle = BLACK; c.beginPath(); c.moveTo(sx(0) + f * .25, sy(0) + .1);
  const l = girth.length - 1, back = (i, s) => c.quadraticCurveTo(sx(i), sy(i) + s * girth[i] * breath, (sx(i) + sx(i - s)) / 2, (sy(i) + s * girth[i] * breath + sy(i - s) + s * girth[i - s] * breath) / 2); for (let i = 0; i < l; i++) back(i, -1); c.lineTo(sx(l), sy(l) - girth[l]);  const tail = sin(t * rate - l * .55 - .8) * amp * l * 1.4;
  c.lineTo(sx(l) - f * 1.3, -.75 + tail); c.quadraticCurveTo(sx(l) - f, tail, sx(l) - f * 1.35, .85 + tail); c.lineTo(sx(l), sy(l) + girth[l]); for (let i = l; i > 0; i--) back(i, 1); c.quadraticCurveTo(sx(0), sy(0) + girth[0], sx(0) + f * .25, sy(0) + .1); c.fill();
  c.beginPath(); c.moveTo(sx(3), sy(3) - .7); c.quadraticCurveTo(sx(4), sy(4) - 1.05, sx(4) - f * .5, sy(4) - 1.4); c.quadraticCurveTo(sx(5), sy(5) - .8, sx(5) - f * .3, sy(5) - .5); c.fill(); c.beginPath(); c.moveTo(sx(2), sy(2) + .6); c.quadraticCurveTo(sx(3), sy(3) + 1.3 + sin(t) * .1, sx(4), sy(4) + 1.2 + sin(t) * .1); c.quadraticCurveTo(sx(4) + f * .1, sy(4) + .8, sx(3) - f * .3, sy(3) + .5); c.fill();
  const gape = cat.mood === 'charge' ? .34 : .03 + .05 * cat.alarm; c.fillStyle = grey(150, .35 + .4 * cat.alarm); c.beginPath(); c.moveTo(sx(0) + f * .24, sy(0) + .1 - gape); c.lineTo(sx(1) + f * .1, sy(1) + .2); c.lineTo(sx(0) + f * .14, sy(0) + .14 + gape); c.fill();
  c.fillStyle = grey(225, .35 + .5 * cat.alarm); c.beginPath(); c.arc(sx(1), sy(1) - .38, .065, 0, 7); c.fill();
  c.strokeStyle = BLACK; c.lineWidth = .07; for (let i = 0; i < 4; i++) { const up = (i < 2 ? -1 : .65) * (.45 + cat.alarm * .8), len = i < 2 ? 3 : 1.7, q = sin(t * (1 + cat.alarm * 9) + i) * (.18 + .1 * cat.alarm); c.beginPath(); c.moveTo(sx(0), sy(0) + (i < 2 ? -.15 : .3)); c.quadraticCurveTo(sx(0) + f * len * .5, sy(0) + up * 1.2 + q, sx(0) + f * (len + i * .25), sy(0) + up * .7 + .35 - q * 1.6); c.stroke(); }
  c.restore();
}

// ---- time ----
let nextBig = 0, nextBead = 0, beat = 0;
function update(dt) {
  t += dt; steer(dt); prowl(dt);
  for (const r of ripples) r.age += dt; while (ripples.length && ripples[0].age > 4) ripples.shift();
  nextBig -= dt; if (nextBig < 0 && bottom > 1.5) { nextBig = 7; big.push({y: min(bottom + .8, bed - 1), r: .2 + random() * .16, ph: random() * 6}); }
  nextBead -= dt; if (nextBead < 0 && bottom > 1) { nextBead = .5 + random() * .5; const y = min(bottom + .3, bed - 1); beads.push({x: trail(y) + (random() - .5) * .3, y, r: .03 + random() * .05, life: 14}); }
  for (const b of big) { b.y -= dt * (b.kind ? 1.9 : .85); if (b.kind) { b.x += (child.x - b.x) * (1 - exp(-dt * 2)); if (b.y < child.y) b.y += (child.y - b.y) * min(1, dt * 5); } else b.x = trail(b.y) + sin(t * .9 + b.ph) * .22;
    if (!child.hug && !child.dry && !child.air && child.lungs < .9 && hypot(b.x - child.x, b.y - child.y) < b.r + .55) { child.hug = {x: b.x, y: b.y, r: b.r}; b.gone = true; play('hug'); }
    if (b.y < .15) { b.gone = true; ripples.push({x: b.x, s: .07, age: 0}); play('pop', .4); } if (b.y < top - 6 || b.y > bottom + 8) b.gone = true; }
  big = big.filter(b => !b.gone);
  for (const b of beads) { b.y -= dt * (.7 + b.r * 6); b.x += sin(t * 4 + b.y * 3) * dt * .12; b.life -= dt; } beads = beads.filter(b => b.life > 0 && b.y > .05 && b.y > top - 2).slice(-160);
  if (child.lungs < .4 && !child.dry) { beat -= dt; if (beat < 0) { beat = .75 + child.lungs; play('heart', 1 - child.lungs * 1.6); } }
  sound(dt);
}
function draw() {
  top = depthOf(scrollY); bottom = top + 9.5;
  const m = dpr * scale; c.setTransform(m, 0, 0, m, half * m, -top * m);
  background(); walls(.45, 'rgba(0,30,40,.3)', half * .34, 1.5, 2); walls(.7, 'rgba(0,26,36,.45)', half * .2, 1.2, 5); mist(); shafts(); village(); fish(false);
  wood(); weed(); walls(1, BLACK, narrow ? .12 : .55, narrow ? .3 : .8, 9); ground(); fish(true); catfish();
  c.fillStyle = grey(235, .55); for (const b of beads) { c.globalAlpha = min(1, b.life); c.beginPath(); c.arc(b.x, b.y, b.r, 0, 7); c.fill(); } c.globalAlpha = 1;
  for (const b of big) bubbleAt(b.x, b.y, b.r);
  figure();
  if (top < .5) { c.beginPath(); for (let x = shore; x <= half + .2; x += .1) x === shore ? c.moveTo(x, wave(x)) : c.lineTo(x, wave(x)); c.strokeStyle = grey(255, .16); c.lineWidth = .28; c.stroke(); c.strokeStyle = grey(250, .85); c.lineWidth = .045; c.stroke(); }
  // silt
  for (const p of motes) { const y = (((p.y * 10.5 - top * p.z + t * .05) % 10.5) + 10.5) % 10.5 + top - .5; if (y < .3) continue; c.globalAlpha = .35 * p.z; c.fillStyle = grey(220); c.beginPath(); c.arc((p.x * 2 - 1) * half + sin(t * .2 + p.x * 9) * .3, y, p.s * p.z * 1.6, 0, 7); c.fill(); } c.globalAlpha = 1;
  // the dark closes in when breath runs low
  c.setTransform(dpr, 0, 0, dpr, 0, 0);
  const low = child.dry ? 0 : 1 - clamp(child.lungs / .5, 0, 1), r = hypot(W, H) * (.72 - .28 * low + (low ? sin(t * (5 + low * 4)) * .02 * low : 0)), px = mixf(W / 2, (child.x + half) * scale, low), py = mixf(H / 2, (child.y - top) * scale, low);
  const g = c.createRadialGradient(px, py, 0, px, py, r); g.addColorStop(0, grey(0, 0)); g.addColorStop(.45, grey(0, .08)); g.addColorStop(.9, grey(0, .82)); g.addColorStop(1, grey(0, .92)); c.fillStyle = g; c.fillRect(0, 0, W, H);
  const ox = (random() * 256) | 0, oy = (random() * 256) | 0; c.save(); c.translate(-ox, -oy); c.fillStyle = grain; c.fillRect(ox, oy, W, H); c.restore();
}

// ---- the game's own sound, only when asked for ----
const btn = document.getElementById('sound'); let ac = null, on = false, loops = {}, clips = {}, mix = 0, far = 14;
const AC = window.AudioContext || window.webkitAudioContext;
const load = n => fetch('audio/' + n + '.mp3').then(r => { if (!r.ok) throw new Error(n); return r.arrayBuffer(); }).then(b => new Promise((ok, no) => ac.decodeAudioData(b, ok, no)));
function play(n, v = 1) { if (!on || !clips[n]) return; const s = ac.createBufferSource(), g = ac.createGain(); s.buffer = clips[n]; s.playbackRate.value = .94 + random() * .12; g.gain.value = clamp(v, 0, 1) * .8; s.connect(g).connect(ac.destination); s.start(); }
function sound(dt) { if (!on) return; mix += (clamp(top + 5, 0, 1) - mix) * (1 - exp(-dt * 5)); const set = (n, v) => { if (loops[n]) loops[n].gain.value = v; }; set('shore', (1 - mix) * .8); set('under', mix); set('music', .35 + .5 * mix); far -= dt; if (far < 0) { far = 20 + random() * 12; play('bell', .25 + .6 * clamp(top / bed, 0, 1)); } }
if (!AC) btn.hidden = true;
btn.addEventListener('click', () => {
  on = !on; btn.setAttribute('aria-pressed', on);
  if (!ac) { ac = new AC(); for (const n of ['shore', 'under', 'music']) load(n).then(b => { const s = ac.createBufferSource(), g = ac.createGain(); s.buffer = b; s.loop = true; g.gain.value = 0; s.connect(g).connect(ac.destination); s.start(); loops[n] = g; }).catch(() => {}); for (const n of ['splash', 'hug', 'pop', 'heart', 'exhale', 'growl', 'rush', 'bell']) load(n).then(b => { clips[n] = b; }).catch(() => {}); }
  on ? ac.resume() : ac.suspend();
});

// ---- hands ----
addEventListener('pointermove', e => { if (e.pointerType === 'mouse') { aim.x = e.clientX; aim.y = e.clientY; aim.until = performance.now() + 6000; } }, {passive: true});
addEventListener('click', e => {
  if (still.matches || e.target.closest('a,button') || String(getSelection())) return;
  aim.x = e.clientX; aim.y = e.clientY; aim.until = performance.now() + 5000;
  if (child.dry || child.air || child.y < .5) return;
  puff(child.x + cos(child.ang) * .6, child.y + sin(child.ang) * .6, 7); child.lungs = max(.04, child.lungs - .08); play('exhale'); heard(child.x, child.y);
});

let last = 0, raf = 0;
function frame(now) { raf = requestAnimationFrame(frame); const dt = min(.05, (now - last) / 1000 || 0); last = now; top = depthOf(scrollY); bottom = top + 9.5; update(dt); draw(); }
function pose() { // no movement wanted: a still picture for each depth
  top = depthOf(scrollY); bottom = top + 9.5; const deep = top > -4; child.dry = !deep; child.lungs = 1; child.air = false; child.scarf = null;
  if (deep) { const mid = (top + bottom) / 2; let s = {side: -1}, d = 1e9; for (const q of sections) if (abs(q.y - mid) < d) { d = abs(q.y - mid); s = q; } child.x = -s.side * half * .42; child.y = clamp(mid + 1, .5, bed - .6); child.vx = child.face = s.side; child.ang = s.side > 0 ? .3 : PI - .3; }
  else { child.x = childShore(); child.y = landAt(child.x) - .42; child.ang = -PI / 2; child.face = 1; child.vx = 0; }
  prowl(0); draw();
}
function run() { cancelAnimationFrame(raf); if (still.matches) pose(); else if (!document.hidden) { last = performance.now(); raf = requestAnimationFrame(frame); } }
layout(); run();
addEventListener('scroll', () => { if (still.matches) pose(); }, {passive: true});
document.addEventListener('visibilitychange', () => { if (ac && on) document.hidden ? ac.suspend() : ac.resume(); run(); });
still.addEventListener && still.addEventListener('change', run);
new ResizeObserver(() => { layout(); if (still.matches) pose(); }).observe(document.body);
addEventListener('resize', () => { layout(); if (still.matches) pose(); });
})();
