// Converts Blockbench java_block models into optimised Minecraft block models.
// usage: node bb2block.js <assetsDir> <modelName> <emissiveTextureIndexes comma-separated>
const fs = require("fs"), path = require("path");
const [assets, name, emissiveArg, alphaArg] = process.argv.slice(2);
const alpha = new Set((alphaArg || "").split(",").filter(s => s !== "").map(Number));
const bb = JSON.parse(fs.readFileSync(path.join(assets, "textures/models", name + ".bbmodel"), "utf8"));
const emissive = new Set((emissiveArg || "").split(",").filter(s => s !== "").map(Number));
const DIRS = { north: [2, -1], south: [2, 1], west: [0, -1], east: [0, 1], down: [1, -1], up: [1, 1] };

const elements = bb.elements.filter(e => e.export !== false && (e.type || "cube") === "cube");
const used = new Set();
const out = [];
let removed = 0, kept = 0;

// Elements showing a see-through (cutout) texture let what is behind them show: they hide nothing.
function opaque(e) { return !Object.values(e.faces).some(f => f.texture !== null && f.texture !== undefined && alpha.has(f.texture)); }
function inside(p, e, self) {
  return e !== self && opaque(e) && p[0] > e.from[0] && p[0] < e.to[0] && p[1] > e.from[1] && p[1] < e.to[1] && p[2] > e.from[2] && p[2] < e.to[2];
}
// A face is hidden when every point just beyond it lies inside some other element (opaque).
function hidden(e, dir) {
  const [axis, sign] = DIRS[dir];
  const plane = sign > 0 ? e.to[axis] : e.from[axis];
  if (plane === (sign > 0 ? 16 : 0)) { return false; } // on the block boundary: left to cullface
  const a = (axis + 1) % 3, b = (axis + 2) % 3, STEP = 0.25;
  for (let u = e.from[a] + STEP / 2; u < e.to[a]; u += STEP) {
    for (let v = e.from[b] + STEP / 2; v < e.to[b]; v += STEP) {
      const p = []; p[axis] = plane + sign * 0.01; p[a] = u; p[b] = v;
      if (!elements.some(o => inside(p, o, e))) { return false; }
    }
  }
  return true;
}
// Which side's neighbour hides this face: its own side when it faces outward near that boundary,
// else the side whose 2 px shell the element sits in. Fully buried blocks then draw nothing.
function cull(e, dir) {
  const [axis, sign] = DIRS[dir];
  const plane = sign > 0 ? e.to[axis] : e.from[axis];
  if (sign > 0 ? plane >= 14 : plane <= 2) { return dir; }
  let best = null, bestGap = 99;
  for (const [d, [ax, s]] of Object.entries(DIRS)) {
    const gap = s > 0 ? 16 - e.from[ax] : e.to[ax];
    if (gap <= 4 && gap < bestGap) { best = d; bestGap = gap; }
  }
  return best;
}

// 1. Visible faces (not buried inside other elements), as flat records.
const recs = [];
for (const e of elements) {
  for (const [dir, f] of Object.entries(e.faces)) {
    if (f.texture === null || f.texture === undefined) { continue; }
    if (hidden(e, dir)) { removed++; continue; }
    const [axis, sign] = DIRS[dir];
    recs.push({ e, dir, axis, plane: sign > 0 ? e.to[axis] : e.from[axis], from: e.from.slice(), to: e.to.slice(), f });
  }
}
// 2. Coplanar faces facing the same way would z-fight: the larger keeps the overlap, the others are
// cut around it (UVs re-mapped, so every visible pixel keeps its texture).
function area(r) { const a = (r.axis + 1) % 3, b = (r.axis + 2) % 3; return (r.to[a] - r.from[a]) * (r.to[b] - r.from[b]); }
function pieceUv(r, from, to) {
  const [u1, v1, u2, v2] = r.f.uv, F = r.from, T = r.to;
  const lin = (lo, hi, a, b) => [lo + (hi - lo) * a, lo + (hi - lo) * b];
  const fr = (v, lo, hi) => (v - lo) / (hi - lo);
  let tu0, tu1, tv0, tv1;
  switch (r.dir) {
    case "down": tu0 = fr(from[0], F[0], T[0]); tu1 = fr(to[0], F[0], T[0]); tv0 = fr(T[2] - to[2] + F[2], F[2], T[2]); tv1 = fr(T[2] - from[2] + F[2], F[2], T[2]); break;
    case "up": tu0 = fr(from[0], F[0], T[0]); tu1 = fr(to[0], F[0], T[0]); tv0 = fr(from[2], F[2], T[2]); tv1 = fr(to[2], F[2], T[2]); break;
    case "north": tu0 = fr(T[0] - to[0] + F[0], F[0], T[0]); tu1 = fr(T[0] - from[0] + F[0], F[0], T[0]); tv0 = fr(T[1] - to[1] + F[1], F[1], T[1]); tv1 = fr(T[1] - from[1] + F[1], F[1], T[1]); break;
    case "south": tu0 = fr(from[0], F[0], T[0]); tu1 = fr(to[0], F[0], T[0]); tv0 = fr(T[1] - to[1] + F[1], F[1], T[1]); tv1 = fr(T[1] - from[1] + F[1], F[1], T[1]); break;
    case "west": tu0 = fr(from[2], F[2], T[2]); tu1 = fr(to[2], F[2], T[2]); tv0 = fr(T[1] - to[1] + F[1], F[1], T[1]); tv1 = fr(T[1] - from[1] + F[1], F[1], T[1]); break;
    case "east": tu0 = fr(T[2] - to[2] + F[2], F[2], T[2]); tu1 = fr(T[2] - from[2] + F[2], F[2], T[2]); tv0 = fr(T[1] - to[1] + F[1], F[1], T[1]); tv1 = fr(T[1] - from[1] + F[1], F[1], T[1]); break;
  }
  const [a0, a1] = lin(u1, u2, tu0, tu1), [b0, b1] = lin(v1, v2, tv0, tv1);
  const round = x => Math.round(x * 1000) / 1000;
  return [round(a0), round(b0), round(a1), round(b1)];
}
// rectangle subtraction in the face plane: returns pieces of r not covered by c
function subtract(pieces, c, axis) {
  const a = (axis + 1) % 3, b = (axis + 2) % 3, outp = [];
  for (const p of pieces) {
    const lo = [Math.max(p.from[a], c.from[a]), Math.max(p.from[b], c.from[b])], hi = [Math.min(p.to[a], c.to[a]), Math.min(p.to[b], c.to[b])];
    if (hi[0] - lo[0] <= 1e-6 || hi[1] - lo[1] <= 1e-6) { outp.push(p); continue; }
    const mk = (fa, ta, fb, tb) => { const f = p.from.slice(), t = p.to.slice(); f[a] = fa; t[a] = ta; f[b] = fb; t[b] = tb; return { from: f, to: t }; };
    if (p.from[a] < lo[0]) outp.push(mk(p.from[a], lo[0], p.from[b], p.to[b]));
    if (hi[0] < p.to[a]) outp.push(mk(hi[0], p.to[a], p.from[b], p.to[b]));
    if (p.from[b] < lo[1]) outp.push(mk(lo[0], hi[0], p.from[b], lo[1]));
    if (hi[1] < p.to[b]) outp.push(mk(lo[0], hi[0], hi[1], p.to[b]));
  }
  return outp;
}
// Overlaps that draw the very same pixels (same texture, same UV mapping there) cannot flicker visibly:
// keep them whole rather than splitting faces into slivers.
function samePixels(r, c) {
  if (r.f.texture !== c.f.texture) { return false; }
  const a = (r.axis + 1) % 3, b = (r.axis + 2) % 3;
  const lo = r.from.slice(), hi = r.to.slice();
  lo[a] = Math.max(r.from[a], c.from[a]); hi[a] = Math.min(r.to[a], c.to[a]);
  lo[b] = Math.max(r.from[b], c.from[b]); hi[b] = Math.min(r.to[b], c.to[b]);
  if (hi[a] <= lo[a] || hi[b] <= lo[b]) { return true; }
  const x = pieceUv(r, lo, hi), y = pieceUv(c, lo, hi);
  return x.every((v, i) => Math.abs(v - y[i]) < 0.01);
}
recs.sort((x, y) => area(y) - area(x));
const accepted = [];
let cut = 0;
for (const r of recs) {
  let pieces = [{ from: r.from, to: r.to }];
  for (const c of accepted) {
    if (c.dir !== r.dir || c.plane !== r.plane) { continue; }
    if (samePixels(r, c)) { continue; }
    const before = pieces.length; pieces = subtract(pieces, c, r.axis); if (pieces.length !== before) { cut++; }
  }
  accepted.push(r);
  for (const p of pieces) {
    const from = p.from.slice(), to = p.to.slice(); from[r.axis] = r.plane; to[r.axis] = r.plane;
    const face = { uv: pieceUv(r, p.from, p.to), texture: "#t" + r.f.texture };
    const c = cull(r.e, r.dir); if (c) { face.cullface = c; }
    if (emissive.has(r.f.texture)) { face.forge_data = { block_light: 15, sky_light: 15, ambient_occlusion: false }; }
    used.add(r.f.texture); kept++;
    out.push({ from, to, faces: { [r.dir]: face } });
  }
}
const fights = cut;

const textures = {};
let cutout = false;
const texDir = path.join(assets, "textures/block/relief");
fs.mkdirSync(texDir, { recursive: true });
for (const index of used) {
  const t = bb.textures[index];
  const file = name + "_" + t.name.replace(/^smart_rune_bricks_?|^rune_02_|^resonator_/, "") ;
  const clean = (file.endsWith("_") ? file + "base" : file).replace(/_+$/, "");
  const png = Buffer.from(t.source.split(",")[1], "base64");
  fs.writeFileSync(path.join(texDir, clean + ".png"), png);
  textures["t" + index] = "smartcraft:block/relief/" + clean;
  // PNG colour type 6 = RGBA; transparency handled by the caller's alpha report.
}
textures.particle = textures["t0"] || Object.values(textures)[0];
const model = { parent: "minecraft:block/block", textures, elements: out };
if (process.env.CUTOUT === "1") { model.render_type = "minecraft:cutout"; }
fs.writeFileSync(path.join(assets, "models/block", name + ".json"), JSON.stringify(model, null, 1));
console.log(name + ": quads " + out.length + " from " + elements.length + " elements, faces kept " + kept + ", hidden removed " + removed + ", overlaps cut " + fights + ", textures " + JSON.stringify(textures));
