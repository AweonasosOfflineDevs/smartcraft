// Draws the cuy food sprites (16x16 pixel art), run from the repo root:
//   node tools/cuy-food-textures.cjs [previewDir]
// Both are a whole cuy seen from the side, head to the left, lying with its little feet tucked under it (like the
// Andean dish, served whole):
// - item/cuy_meat.png: raw, pink skin with pale fat marbling.
// - item/cooked_cuy.png: roasted golden-brown with crackled, glossy skin and a closed eye.
// With previewDir, also writes 16x scaled copies there to look at.
const fs = require('fs'), zlib = require('zlib'), path = require('path');
const ROOT = 'src/main/resources/assets/smartcraft/textures/item/';
const hex = h => [parseInt(h.slice(1, 3), 16), parseInt(h.slice(3, 5), 16), parseInt(h.slice(5, 7), 16), 255];
const CLEAR = [0, 0, 0, 0];

// ---- silhouette ---------------------------------------------------------------------------------------------------
// Kinds: B body, E ear, F foot, Y eye, N nose. Outline and shading are worked out from the body mask.
const inEll = (x, y, cx, cy, rx, ry) => ((x - cx) / rx) ** 2 + ((y - cy) / ry) ** 2 <= 1;
function silhouette() {
    const k = Array.from({length: 16}, () => Array(16).fill(null));
    for (let y = 0; y < 16; y++) for (let x = 0; x < 16; x++) {
        if (inEll(x, y, 9.4, 8.2, 6.0, 4.5)) k[y][x] = 'B';          // round loaf of a body (no tail: cuyes have none)
        else if (inEll(x, y, 4.0, 8.8, 3.5, 3.0)) k[y][x] = 'B';     // head
    }
    for (const [x, y] of [[4, 4], [3, 5], [4, 5], [5, 5]]) k[y][x] = 'E';            // ear, up on the crown
    for (const [x, y] of [[4, 12], [5, 12], [11, 13], [12, 13]]) k[y][x] = 'F';     // tucked feet
    k[8][2] = 'Y';
    k[9][1] = 'N';
    return k;
}

// ---- painter ------------------------------------------------------------------------------------------------------
function paint(P, extra) {
    const k = silhouette(), px = Array.from({length: 16}, () => Array(16).fill(CLEAR));
    const filled = (x, y) => x >= 0 && y >= 0 && x < 16 && y < 16 && k[y][x] !== null;
    const edge = (x, y) => [[1, 0], [-1, 0], [0, 1], [0, -1]].some(([dx, dy]) => !filled(x + dx, y + dy));
    for (let y = 0; y < 16; y++) for (let x = 0; x < 16; x++) {
        const c = k[y][x];
        if (c === null) continue;
        if (c === 'E') { px[y][x] = x === 4 && y === 5 ? P.earInner : P.ear; continue; }
        if (c === 'F') { px[y][x] = x === 4 || x === 11 ? P.foot : P.footDark; continue; }
        if (c === 'Y') { px[y][x] = P.eye; continue; }
        if (c === 'N') { px[y][x] = P.nose; continue; }
        if (edge(x, y)) { px[y][x] = P.outline; continue; }
        // light comes from the upper left: rows just under the top edge shine, rows over the bottom edge fall dark
        const up = !filled(x, y - 2) || edge(x, y - 1), down = !filled(x, y + 2) || edge(x, y + 1);
        const up2 = !filled(x, y - 3), down2 = !filled(x, y + 3);
        let tone = P.base;
        if (up) tone = x < 11 ? P.highlight : P.light;
        else if (down) tone = P.shade;
        else if (up2) tone = P.light;
        else if (down2) tone = x > 6 ? P.mid : P.base;
        if (!edge(x, y) && !filled(x + 2, y) && !up) tone = P.shade;   // round off the rump
        px[y][x] = tone;
    }
    extra(px, k);
    return px;
}
const set = (px, list, c) => list.forEach(([x, y]) => px[y][x] = c);

// ---- raw ----------------------------------------------------------------------------------------------------------
const RAW = {
    outline: hex('#7d2f36'), shade: hex('#b9535c'), mid: hex('#cf6c72'), base: hex('#e28a8c'), light: hex('#efa9a6'),
    highlight: hex('#fbcdc4'), ear: hex('#a4464f'), earInner: hex('#e7a29e'), foot: hex('#e7a29e'), footDark: hex('#a4464f'),
    eye: hex('#3a1418'), nose: hex('#9c3a45'), fat: hex('#f8e4d8'),
};
const raw = paint(RAW, px => {
    set(px, [[8, 8], [9, 8], [12, 9], [7, 10], [10, 11], [11, 11]], RAW.fat);   // marbling
    set(px, [[3, 9]], RAW.light);                                              // cheek
});

// ---- roasted ------------------------------------------------------------------------------------------------------
const COOKED = {
    outline: hex('#4a2210'), shade: hex('#8a4219'), mid: hex('#a5561f'), base: hex('#bf6c28'), light: hex('#dc9038'),
    highlight: hex('#f3bd5e'), ear: hex('#5e2c10'), earInner: hex('#a5561f'), foot: hex('#a5561f'), footDark: hex('#5e2c10'),
    eye: hex('#2e1408'), nose: hex('#5e2c10'), crackle: hex('#97491b'), gloss: hex('#fde3a0'),
};
const cooked = paint(COOKED, px => {
    set(px, [[2, 8]], COOKED.outline);                                         // closed eye...
    set(px, [[8, 9], [11, 8], [6, 10], [10, 10], [13, 10], [8, 11]], COOKED.crackle);   // crisp, blistered skin
    set(px, [[7, 6], [8, 6], [3, 7]], COOKED.gloss);                           // shine of the fat on the back
});

// ---- png ----------------------------------------------------------------------------------------------------------
const T = Array.from({length: 256}, (_, n) => { let c = n; for (let k = 0; k < 8; k++) c = c & 1 ? 0xedb88320 ^ (c >>> 1) : c >>> 1; return c >>> 0; });
const crc = b => { let c = 0xffffffff; for (const x of b) c = T[(c ^ x) & 255] ^ (c >>> 8); return (c ^ 0xffffffff) >>> 0; };
const chunk = (t, d) => { const l = Buffer.alloc(4); l.writeUInt32BE(d.length); const td = Buffer.concat([Buffer.from(t), d]); const c = Buffer.alloc(4); c.writeUInt32BE(crc(td)); return Buffer.concat([l, td, c]); };
function png(file, px, s = 1) {
    const W = 16 * s, raw = Buffer.alloc((W * 4 + 1) * W);
    for (let y = 0; y < W; y++) for (let x = 0; x < W; x++) {
        let c = px[Math.floor(y / s)][Math.floor(x / s)];
        if (s > 1 && c[3] === 0) c = ((x >> 3) + (y >> 3)) & 1 ? [200, 200, 200, 255] : [160, 160, 160, 255];
        c.forEach((v, i) => raw[y * (W * 4 + 1) + 1 + x * 4 + i] = v);
    }
    const ihdr = Buffer.alloc(13); ihdr.writeUInt32BE(W, 0); ihdr.writeUInt32BE(W, 4); ihdr[8] = 8; ihdr[9] = 6;
    fs.writeFileSync(file, Buffer.concat([Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]), chunk('IHDR', ihdr), chunk('IDAT', zlib.deflateSync(raw)), chunk('IEND', Buffer.alloc(0))]));
    console.log('wrote ' + file);
}
png(ROOT + 'cuy_meat.png', raw);
png(ROOT + 'cooked_cuy.png', cooked);
if (process.argv[2]) {
    png(path.join(process.argv[2], 'cuy_meat_x16.png'), raw, 16);
    png(path.join(process.argv[2], 'cooked_cuy_x16.png'), cooked, 16);
}
