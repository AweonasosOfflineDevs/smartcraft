// Draws the Tierras Fracturadas flora textures (16x16 pixel art), run from the repo root:
//   node tools/fractured-flora-textures.cjs
// - Iluhquartz: dark plum shards like the fractured stone, split by glowing red cracks, with snapped glowing tips.
//   block/smart_fractured_crystal_{wide,lean,slim}.png (cross models) and item/smart_fractured_crystal.png.
// - Peepomoss: flat crimson moss spots with gaps between them (two shades), full-bright glowing spores, and the item.
//   block/smart_crimson_moss{,_dark,_glow}.png, item/smart_crimson_moss.png.
// - Curibrotes: curling crimson stems with glowing buds (the buds in a full-bright overlay).
//   block/smart_crimson_sprouts{,_glow}.png, item/smart_crimson_sprouts.png.
const fs = require('fs'), zlib = require('zlib');
const ROOT = 'src/main/resources/assets/smartcraft/textures/';
const hex = h => [parseInt(h.slice(1, 3), 16), parseInt(h.slice(3, 5), 16), parseInt(h.slice(5, 7), 16), 255];
const CLEAR = [0, 0, 0, 0];

// ---- tiny canvas -------------------------------------------------------------------------------------------------
const canvas = () => Array.from({length: 16}, () => Array(16).fill(CLEAR));
const inside = (x, y) => x >= 0 && y >= 0 && x < 16 && y < 16;
let seed = 1;
const rand = () => (seed = (seed * 1103515245 + 12345) & 0x7fffffff) / 0x7fffffff;

// ---- Iluhquartz ---------------------------------------------------------------------------------------------------
const Q = {
    outline: hex('#16040e'), dark: hex('#2b0b20'), mid: hex('#43122f'), face: hex('#5e1c40'), light: hex('#86305a'),
    sheen: hex('#b45482'), crack: hex('#ff2236'), ember: hex('#a50e28'), hot: hex('#ffb0a8'),
    stoneDark: hex('#1c0612'), stone: hex('#30101f'), stoneLight: hex('#46192f'), vein: hex('#d0162a'),
};

/** A shard: base [bx0,bx1] at row by, tip [tx0,tx1] at row ty (it may lean). Painted with its outline over what is behind. */
function shard(px, {bx0, bx1, by, tx0, tx1, ty, crack = true, s = 3}) {
    seed = s;
    const cells = new Set(), rows = {};
    for (let y = ty; y <= by; y++) {
        const t = by === ty ? 1 : (y - ty) / (by - ty);
        const x0 = Math.round(tx0 + (bx0 - tx0) * t), x1 = Math.round(tx1 + (bx1 - tx1) * t);
        rows[y] = [x0, x1];
        for (let x = x0; x <= x1; x++) cells.add(x + ',' + y);
    }
    // Outline ring first, then the body: the shard sits in front of anything drawn before it.
    for (const c of cells) {
        const [x, y] = c.split(',').map(Number);
        for (const [dx, dy] of [[1, 0], [-1, 0], [0, 1], [0, -1]])
            if (!cells.has((x + dx) + ',' + (y + dy)) && inside(x + dx, y + dy) && y + dy <= by) px[y + dy][x + dx] = Q.outline;
    }
    for (let y = ty; y <= by; y++) {
        const [x0, x1] = rows[y], w = x1 - x0;
        for (let x = x0; x <= x1; x++) {
            const t = w === 0 ? 0.5 : (x - x0) / w;
            let c = x === x0 ? Q.light : t < 0.45 ? Q.face : t < 0.75 ? Q.mid : Q.dark;
            if (x === x0 && (y + s) % 4 === 0) c = Q.sheen;          // glints down the lit edge
            if (inside(x, y)) px[y][x] = c;
        }
    }
    // Snapped tip: the break glows hot.
    const [a, b] = rows[ty];
    const mid = Math.round((a + b) / 2);
    for (let x = a; x <= b; x++) if (inside(x, ty)) px[ty][x] = x === mid ? Q.hot : x === a ? Q.sheen : Q.crack;
    // A jagged red crack runs down the body, dimming toward the base.
    if (crack) {
        let x = Math.round((rows[ty + 1][0] + rows[ty + 1][1]) / 2);
        for (let y = ty + 2; y <= by - 1; y++) {
            const [x0, x1] = rows[y];
            if (rand() < 0.45) x += rand() < 0.5 ? -1 : 1;
            x = Math.max(x0 + 1, Math.min(x1 - 1, x));
            if (x1 - x0 < 2) continue;
            // Bright near the snapped tip, then a dim ember line with a few bright flecks.
            px[y][x] = y < ty + 4 || rand() < 0.25 ? Q.crack : Q.ember;
        }
    }
}

/** A lump of fractured stone (rows y0..15) with a red vein, the ground the shards grow from. */
function rubble(px, x0, x1, y0, s = 7) {
    seed = s;
    for (let y = y0; y < 16; y++) for (let x = x0; x <= x1; x++) {
        const edge = (y === y0 && (x === x0 || x === x1));
        if (edge) continue;
        const r = rand();
        px[y][x] = y === y0 ? Q.stoneLight : r < 0.25 ? Q.stoneDark : r < 0.8 ? Q.stone : Q.stoneLight;
    }
    for (let x = x0; x <= x1; x++) if (inside(x, y0 - 1) && px[y0 - 1][x][3] === 0) px[y0 - 1][x] = Q.outline;
    px[y0 - 1][x0] = CLEAR; px[y0 - 1][x1] = CLEAR;
    if (inside(x0 - 1, y0)) px[y0][x0] = Q.outline; px[y0][x1] = Q.outline;
    let x = x0 + 2;
    for (let y = y0 + 1; y < 16 && x < x1; y++, x += 2) { px[y][x] = Q.vein; if (x + 1 < x1) px[y][x + 1] = Q.vein; }
}

const iluh = {
    wide: px => {
        shard(px, {bx0: 1, bx1: 4, by: 15, tx0: 0, tx1: 1, ty: 9, s: 11});
        shard(px, {bx0: 11, bx1: 14, by: 15, tx0: 13, tx1: 14, ty: 8, s: 5});
        shard(px, {bx0: 5, bx1: 10, by: 15, tx0: 6, tx1: 8, ty: 5, s: 3});
        shard(px, {bx0: 9, bx1: 11, by: 15, tx0: 10, tx1: 11, ty: 11, crack: false, s: 9});
    },
    lean: px => {
        shard(px, {bx0: 1, bx1: 4, by: 15, tx0: 1, tx1: 2, ty: 10, s: 4});
        shard(px, {bx0: 4, bx1: 8, by: 15, tx0: 10, tx1: 12, ty: 2, s: 8});
        shard(px, {bx0: 9, bx1: 11, by: 15, tx0: 12, tx1: 13, ty: 11, crack: false, s: 2});
    },
    slim: px => {
        shard(px, {bx0: 9, bx1: 12, by: 15, tx0: 11, tx1: 12, ty: 9, s: 6});
        shard(px, {bx0: 5, bx1: 9, by: 15, tx0: 6, tx1: 8, ty: 2, s: 12});
        shard(px, {bx0: 3, bx1: 5, by: 15, tx0: 3, tx1: 4, ty: 12, crack: false, s: 1});
    },
    item: px => {
        rubble(px, 1, 14, 12);
        shard(px, {bx0: 1, bx1: 5, by: 12, tx0: 1, tx1: 3, ty: 6, s: 11});
        shard(px, {bx0: 10, bx1: 14, by: 12, tx0: 12, tx1: 14, ty: 4, s: 5});
        shard(px, {bx0: 5, bx1: 10, by: 12, tx0: 6, tx1: 9, ty: 1, s: 3});
        // The stone's front lip covers the shards' roots.
        for (let x = 2; x <= 13; x++) px[13][x] = x % 5 === 0 ? Q.vein : x % 3 === 0 ? Q.stoneLight : Q.stone;
        for (let x = 1; x <= 14; x++) px[12][x] = px[12][x] === Q.outline || px[12][x][3] === 0 ? Q.stoneLight : px[12][x];
    },
};

// ---- Peepomoss ----------------------------------------------------------------------------------------------------
const M = ['#2c0610', '#480b1a', '#661224', '#84192f', '#a3243c', '#c2364e'].map(hex);
const GLOW = hex('#ff4d63'), GLOW_HOT = hex('#ffc2c8'), GLOW_RIM = hex('#e0203c');

/** Value noise that wraps every 16 px, so neighbouring moss blocks join without a seam. */
function tilingNoise(s, cell) {
    seed = s;
    const n = 16 / cell, grid = Array.from({length: n}, () => Array.from({length: n}, rand));
    return (x, y) => {
        const gx = x / cell, gy = y / cell, i = Math.floor(gx), j = Math.floor(gy), fx = gx - i, fy = gy - j;
        const g = (a, b) => grid[((b % n) + n) % n][((a % n) + n) % n], sm = t => t * t * (3 - 2 * t);
        const top = g(i, j) + (g(i + 1, j) - g(i, j)) * sm(fx), bot = g(i, j + 1) + (g(i + 1, j + 1) - g(i, j + 1)) * sm(fx);
        return top + (bot - top) * sm(fy);
    };
}
function mossCarpet() {
    const big = tilingNoise(21, 4), small = tilingNoise(5, 2);
    seed = 99;
    const px = canvas();
    for (let y = 0; y < 16; y++) for (let x = 0; x < 16; x++) {
        const v = big(x, y) * 0.6 + small(x, y) * 0.3 + rand() * 0.25;   // clumps + fuzz
        px[y][x] = M[Math.max(0, Math.min(5, Math.floor(v * 5.4 - 0.6)))];
    }
    return px;
}
/** Only the luminous spores: everything else is clear. Drawn full-bright over the carpet. */
function mossGlow() {
    const px = canvas();
    for (const [x, y, big] of [[3, 2, 1], [11, 4, 0], [6, 9, 1], [14, 11, 0], [1, 13, 0], [10, 14, 1], [8, 5, 0]]) {
        px[y][x] = big ? GLOW_HOT : GLOW;
        if (big) for (const [dx, dy] of [[1, 0], [-1, 0], [0, 1], [0, -1]]) px[(y + dy + 16) % 16][(x + dx + 16) % 16] = GLOW_RIM;
    }
    return px;
}
/** The item: broken spots of moss lying flat on the ground, gaps of bare ground between them, a few glowing spores. */
function mossItem() {
    const carpet = mossCarpet(), px = canvas();
    // Flat spots seen slightly from above: [centre x, centre y, half width, half height].
    const spots = [[3.5, 6.5, 2.8, 1.5], [11, 5.5, 3.2, 1.6], [7, 10.5, 3, 1.5], [13.2, 10.5, 2, 1.3], [2.2, 12.8, 1.6, 1.1], [9.5, 13.8, 1.8, 1]];
    for (const [cx, cy, rx, ry] of spots) for (let y = 0; y < 16; y++) for (let x = 0; x < 16; x++) {
        const dx = (x - cx) / rx, dy = (y - cy) / ry;
        if (dx * dx + dy * dy > 1) continue;
        const edge = ((x - cx) / rx) ** 2 + ((y + 1 - cy) / ry) ** 2 > 1;   // the thin front edge of the mat
        px[y][x] = edge ? M[1] : M[Math.max(2, M.indexOf(carpet[y][x]))];
    }
    for (const [x, y, hot] of [[3, 6, 1], [11, 5, 1], [7, 10, 0], [13, 10, 0], [9, 13, 0]]) {
        px[y][x] = hot ? GLOW_HOT : GLOW;
        if (hot) for (const [dx, dy] of [[1, 0], [-1, 0]]) if (px[y + dy][x + dx][3]) px[y + dy][x + dx] = GLOW_RIM;
    }
    const out = px.map(r => r.slice());
    for (let y = 0; y < 16; y++) for (let x = 0; x < 16; x++) if (!px[y][x][3])
        if ([[1, 0], [-1, 0], [0, 1], [0, -1]].some(([dx, dy]) => inside(x + dx, y + dy) && px[y + dy][x + dx][3])) out[y][x] = hex('#1a0309');
    return out;
}
/** Darker moss for some of the spots (older, in shade). */
function mossDark() { return mossCarpet().map(r => r.map(c => M[Math.max(0, M.indexOf(c) - 2)])); }

// ---- Curibrotes ---------------------------------------------------------------------------------------------------
// Thin crimson stems fanning up from the ground and curling at the top, each ending in a glowing bud. The buds go in a
// separate texture drawn full-bright over the same planes.
const S = {stemDark: hex('#4a0c20'), stem: hex('#86142e'), stemLight: hex('#b2213c'), leaf: hex('#d0344e'),
    bud: hex('#ff3a52'), budHot: hex('#ffb4bc'), budRim: hex('#c81830')};
function sprouts() {
    const plant = canvas(), glow = canvas();
    // Each stem: points from the root up; the last one is the bud.
    const stems = [
        [[7, 15], [7, 12], [6, 9], [5, 6], [4, 4], [5, 3]],
        [[8, 15], [8, 11], [9, 8], [9, 5], [10, 2], [11, 2]],
        [[6, 15], [5, 13], [3, 11], [2, 9], [2, 8]],
        [[9, 15], [10, 13], [12, 11], [13, 8], [13, 7]],
        [[8, 15], [7, 13], [8, 10], [7, 8], [7, 7]],
        [[10, 15], [11, 14], [14, 13], [14, 12]],
        [[5, 15], [4, 14], [1, 14], [1, 13]],
    ];
    for (const st of stems) {
        for (let i = 0; i + 1 < st.length; i++) {
            const [x0, y0] = st[i], [x1, y1] = st[i + 1], n = Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0));
            for (let k = 0; k <= n; k++) {
                const x = Math.round(x0 + (x1 - x0) * k / n), y = Math.round(y0 + (y1 - y0) * k / n);
                plant[y][x] = y > 12 ? S.stemDark : y > 8 ? S.stem : S.stemLight;
                if (y > 13 && inside(x + 1, y) && !plant[y][x + 1][3]) plant[y][x + 1] = S.stemDark;   // thicker at the root
            }
        }
        // A leaflet halfway up.
        const [lx, ly] = st[Math.floor(st.length / 2)];
        if (inside(lx + 1, ly) && !plant[ly][lx + 1][3]) plant[ly][lx + 1] = S.leaf;
        const [bx, by] = st[st.length - 1];
        plant[by][bx] = CLEAR;
        glow[by][bx] = S.budHot;
        // A small bud: hot core, glowing cap, darker rim where it meets the stem.
        if (inside(bx, by - 1)) { glow[by - 1][bx] = S.bud; plant[by - 1][bx] = CLEAR; }
        const side = bx < 8 ? 1 : -1;
        if (inside(bx + side, by)) { glow[by][bx + side] = S.budRim; plant[by][bx + side] = CLEAR; }
    }
    return {plant, glow};
}

// ---- output -------------------------------------------------------------------------------------------------------
const T = Array.from({length: 256}, (_, n) => { let c = n; for (let k = 0; k < 8; k++) c = c & 1 ? 0xedb88320 ^ (c >>> 1) : c >>> 1; return c >>> 0; });
const crc = b => { let c = 0xffffffff; for (const x of b) c = T[(c ^ x) & 255] ^ (c >>> 8); return (c ^ 0xffffffff) >>> 0; };
const chunk = (t, d) => { const l = Buffer.alloc(4); l.writeUInt32BE(d.length); const td = Buffer.concat([Buffer.from(t), d]); const c = Buffer.alloc(4); c.writeUInt32BE(crc(td)); return Buffer.concat([l, td, c]); };
function write(file, px) {
    const raw = Buffer.alloc(65 * 16);
    for (let y = 0; y < 16; y++) for (let x = 0; x < 16; x++) px[y][x].forEach((v, i) => raw[y * 65 + 1 + x * 4 + i] = v);
    const ihdr = Buffer.alloc(13); ihdr.writeUInt32BE(16, 0); ihdr.writeUInt32BE(16, 4); ihdr[8] = 8; ihdr[9] = 6;
    fs.writeFileSync(ROOT + file, Buffer.concat([Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]), chunk('IHDR', ihdr), chunk('IDAT', zlib.deflateSync(raw)), chunk('IEND', Buffer.alloc(0))]));
    console.log('wrote ' + ROOT + file);
}
for (const kind of ['wide', 'lean', 'slim']) { const px = canvas(); iluh[kind](px); write(`block/smart_fractured_crystal_${kind}.png`, px); }
{ const px = canvas(); iluh.item(px); write('item/smart_fractured_crystal.png', px); }
write('block/smart_crimson_moss.png', mossCarpet());
write('block/smart_crimson_moss_glow.png', mossGlow());
write('item/smart_crimson_moss.png', mossItem());
write('block/smart_crimson_moss_dark.png', mossDark());
{ const {plant, glow} = sprouts(); write('block/smart_crimson_sprouts.png', plant); write('block/smart_crimson_sprouts_glow.png', glow);
  const both = plant.map((r, y) => r.map((c, x) => glow[y][x][3] ? glow[y][x] : c)); write('item/smart_crimson_sprouts.png', both); }
