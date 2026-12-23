// Draws the Offlinepedia (Matiasmanco's encyclopedia screen): worn parchment in a purple leather cover, and every
// plate, frame, ribbon and button on its pages. Run: node tools/matias-book-textures.cjs
// The atlas is 1024x512; each piece's place in it is listed at the end, and MatiasEncyclopediaScreen blits from there.
const fs = require('fs'), path = require('path'), zlib = require('zlib');
const OUT = path.join(__dirname, '..', 'src/main/resources/assets/smartcraft/textures/gui/matias_encyclopedia.png');
const W = 1024, H = 512, px = Buffer.alloc(W * H * 4);

// ------------------------------------------------------------------ helpers
const rgb = h => [0, 2, 4].map(i => parseInt(h.slice(i, i + 2), 16));
const clamp = (v, a = 0, b = 1) => Math.max(a, Math.min(b, v));
const smooth = t => t * t * (3 - 2 * t);
const step = (a, b, v) => smooth(clamp((v - a) / (b - a)));
const hash = (x, y, s) => { let h = Math.imul(x * 374761393 + y * 668265263 + s * 97, 1274126177); h ^= h >>> 13; return ((Math.imul(h, 1103515245) ^ h) >>> 0) / 4294967296; };
function value(x, y, s) {
    const i = Math.floor(x), j = Math.floor(y), u = smooth(x - i), v = smooth(y - j);
    return (hash(i, j, s) * (1 - u) + hash(i + 1, j, s) * u) * (1 - v) + (hash(i, j + 1, s) * (1 - u) + hash(i + 1, j + 1, s) * u) * v;
}
const fbm = (x, y, s) => value(x, y, s) * .55 + value(x * 2.1, y * 2.1, s + 1) * .3 + value(x * 4.3, y * 4.3, s + 2) * .15;
/** A ramp of few colours, dark to light, with a little dither between neighbours: it keeps the pixel art look. */
const ramp = (colours, t, x, y, dither = .35) => rgb(colours[clamp(Math.floor(t * colours.length + (((x + y) & 1) - .5) * dither), 0, colours.length - 1)]);
function set(x, y, c, a = 255) {
    if (x < 0 || y < 0 || x >= W || y >= H) return;
    const i = (y * W + x) * 4;
    px[i] = c[0]; px[i + 1] = c[1]; px[i + 2] = c[2]; px[i + 3] = a;
}
/** Calls paint(x, y) -> null, [r,g,b] or [r,g,b,a] for every pixel of a piece. */
function piece(x0, y0, w, h, paint) {
    for (let y = 0; y < h; y++) for (let x = 0; x < w; x++) { const c = paint(x, y); if (c) set(x0 + x, y0 + y, c, c[3] === undefined ? 255 : c[3]); }
}
const mix = (a, b, t) => a.map((v, i) => Math.round(v + (b[i] - v) * t));

// ------------------------------------------------------------------ materials
const PAPER = ['8a6238', 'a87c4c', 'c0945f', 'd2a974', 'ddb985', 'e6c594', 'eccfa1', 'f0d6ab', 'f3dcb5'];
const LEATHER = ['150a24', '1f0f36', '2a1549', '371c5e', '452574', '55308c', '6a41a8'];
const VIOLET = ['2a1249', '371a5e', '452274', '532b89', '63369e', '7646b4'];
const GREYS = ['4c4947', '5c5956', '6c6865', '7c7874', '8c8883', '9c9892'];

// ------------------------------------------------------------------ the spread (412x262; the pages' own 0,0 is at 6,6)
/** How far the top of the book sinks towards the spine, where the pages curve in. */
const dip = x => 6 * Math.exp(-Math.pow((x - 200) / 9, 2)) - 1.5 * Math.exp(-Math.pow((Math.abs(x - 200) - 26) / 14, 2));
/** The bite taken out of a torn edge at t along it. */
function torn(t, s, deep = 1) {
    let d = value(t / 9, 0, s) * 2.2 + value(t / 2.3, 5, s + 1) * 1.3;
    const k = Math.floor(t / 23), at = k * 23 + 4 + hash(k, 1, s) * 15, size = hash(k, 2, s) > .45 ? 2 + hash(k, 3, s) * 2.5 : 0;
    d += Math.max(0, size - Math.abs(t - at) * .9);
    return d * deep;
}
/** Signed distance inside a page's outline (positive = paper); grow moves every edge out, for the sheets below. */
function sheet(x, y, left, seed, grow) {
    const out = left ? x - (13 - grow) - torn(y, seed) : 387 + grow - x - torn(y, seed);
    const top = y - (10 - grow * .6) - dip(x) - torn(x, seed + 10, .55), bottom = 238 + grow * .8 - y - torn(x, seed + 20, .7);
    const corner = Math.min(left ? x - 13 + grow : 387 + grow - x, 999) + Math.min(y - 10 + grow, 238 + grow - y) - 4 - 3 * hash(seed, 9, 1);
    return Math.min(out, top, bottom, corner);
}
function parchment(x, y, edge, spine, seed) {
    let t = .80 + (fbm(x / 34, y / 30, seed) - .5) * .32 + (hash(x, y, seed) - .5) * .07 + (value(x / 14, y / 1.6, seed + 4) - .5) * .06;
    t -= .62 * Math.pow(1 - step(0, 9 + 7 * value(x / 12, y / 12, seed + 7), edge), 1.6); // burnt, darker rims
    t -= .5 * Math.pow(1 - clamp(spine / 17), 2);
    for (let i = 0; i < 5; i++) { // old stains
        const cx = 25 + hash(i, 1, seed) * 150, cy = 25 + hash(i, 2, seed) * 200, r = 6 + hash(i, 3, seed) * 9, d = Math.hypot(x % 200 - cx, y - cy) + value(x / 4, y / 4, seed + 9) * 3;
        if (d < r) t -= d > r - 2 ? .06 : .025;
    }
    return ramp(PAPER, clamp(t, 0, .999), x, y);
}
function leather(x, y, rim, seed) {
    let t = .45 + (fbm(x / 13, y / 13, seed) - .5) * .7 + (hash(x, y, seed) - .5) * .14;
    if (rim < 1) return rgb('0c0517');
    if (rim < 2) t += x < 200 && y < 128 ? .35 : y < 128 ? .28 : .05;
    if (hash(x >> 2, y >> 1, seed + 3) > .965) t += .28; // rubbed spots
    return ramp(LEATHER, clamp(t, 0, .999), x, y);
}
/** Signed distance inside the cover's outline, w/ worn corners and small nicks. */
function coverRim(x, y, x0, x1, sink) {
    const nick = (t, s) => hash(Math.floor(t / 7), 3, s) > .8 ? 1 : 0;
    const a = x - x0 - nick(y, 31), b = x1 - 1 - x - nick(y, 32), c = y + 6 - (sink ? dip(x) * .9 + 1.4 : 0) - nick(x, 33), d = 255 - y - (sink ? 3 * Math.exp(-Math.pow((x - 200) / 5, 2)) : 0) - nick(x, 34);
    return Math.min(a, b, c, d, (Math.min(a, b) + Math.min(c, d) - 7) * .75);
}
function spread(u, v) {
    const x = u - 6, y = v - 6, left = x < 200, rim = coverRim(x, y, -6, 406, true);
    if (rim < 0) return null;
    const spine = Math.abs(x - 199.5);
    const top = sheet(x, y, left, left ? 3 : 4, 0);
    if (top >= 0 && spine > 1) {
        if (top < 1) return rgb('9a7044');
        return parchment(x, y, top, spine - 1, left ? 3 : 4);
    }
    if (spine <= 1 && y > 9 && y < 240) return rgb(spine < 1 ? '2a1a18' : '4a3020');
    // the sheets underneath, each a little larger and darker
    for (let k = 1; k <= 3; k++) {
        const e = sheet(x, y, left, (left ? 3 : 4) + k * 40, k * 1.6);
        if (e >= 0) return e < 1 ? rgb(['7d5833', '6b4a2b', '553a24'][k - 1]) : ramp(PAPER, [.52, .42, .3][k - 1] + (hash(x, y, k) - .5) * .12, x, y);
    }
    const shade = sheet(x, y, left, 3, 6.5);
    const c = leather(x, y, rim, 11);
    return rim >= 1 && shade > 0 ? mix(c, rgb('0c0517'), .5) : c; // the block of pages throws a shadow on the cover
}
piece(0, 0, 412, 262, spread);

// ------------------------------------------------------------------ the closed cover (206x262)
piece(0, 262, 206, 250, (u, v) => {
    const x = u, y = v * 262 / 250 - 6, rim = Math.min(coverRim(x + 200, y, 180, 406, false), u);
    if (rim < 0) return null;
    let c = leather(x + 300, y, rim, 21);
    if (u < 13) c = mix(c, rgb('0c0517'), u === 12 ? .75 : u < 3 ? .5 : .18); // the hinge
    const inner = Math.min(u - 20, 197 - u, v - 10, 239 - v), cx = Math.abs(u - 108.5), cy = Math.abs(v - 124.5), gem = cx + cy;
    const cut = Math.min(u - 20, 197 - u) + Math.min(v - 10, 239 - v);
    const gold = q => ramp(['6b4a1c', '94692a', 'c29640', 'e6c86e'], clamp(q + (hash(u, v, 5) - .5) * .5), u, v);
    if (inner >= 0 && cut >= 9 && (inner < 1 || cut < 10)) return gold(.7);
    if (inner >= 3 && cut >= 14 && (inner < 4 || cut < 15)) return gold(.3);
    if (gem < 46 && gem >= 44) return gold(.8 - (v > 124 ? .4 : 0));
    if (gem < 40 && gem >= 39) return gold(.4);
    const eye = Math.hypot(cx / 24, cy / 12);
    if (gem < 39) c = mix(c, rgb('0c0517'), .35);
    if (eye < 1) c = eye > .9 ? gold(.8) : mix(rgb('1a0b30'), rgb('3b1c66'), 1 - eye);
    const r = Math.hypot(cx, cy);
    if (r < 9.5) c = r > 8.3 ? gold(.9) : r < 2.5 ? rgb('0c0517') : ramp(['4a1c86', '6e30b8', '9a55e6', 'c48dff', 'efdcff'], clamp(.85 - r / 12 - (u - 108 + v - 124) / 26), u, v);
    return c;
});

// ------------------------------------------------------------------ a loose page, for the turning animation (188x230)
piece(212, 270, 188, 230, (x, y) => {
    const e = Math.min(187 - x - torn(y, 71), y - torn(x, 72, .5), 229 - y - torn(x, 73, .6));
    return e < 0 ? null : e < 1 ? rgb('9a7044') : parchment(x, y, e, x + 3, 74);
});

// ------------------------------------------------------------------ plates
/** A plate with uneven corners: outline, light inner line, brushed fill. */
function plate(x0, y0, w, h, {line, inner, fill, brush = .5, seed = 1, cut = 2}) {
    piece(x0, y0, w, h, (x, y) => {
        const dx = Math.min(x, w - 1 - x), dy = Math.min(y, h - 1 - y), e = Math.min(dx, dy);
        if (dx + dy < cut) return null;
        const wear = hash(x >> 1, y >> 1, seed);
        if (e < 1 || dx + dy < cut + 1) return ramp(line, clamp(.55 + (wear - .5) * .9), x, y);
        if (e < 2 && inner) return ramp(inner, clamp(.5 + (y < h / 2 ? .3 : -.3) + (wear - .5) * .4), x, y);
        const t = .5 + (fbm(x / 22, y / 3, seed + 5) - .5) * brush * 2 + (hash(x, y, seed) - .5) * .12 + (.5 - y / h) * .3;
        return ramp(fill, clamp(t, 0, .999), x, y);
    });
}
const ROW = {line: ['a07c50', 'b48f60', 'c4a271'], inner: ['d9b984', 'f1dab2'], fill: ['dfc08e', 'e6c898', 'ebd0a3', 'efd7ad'], seed: 3};
const LILAC = {line: ['6637b8', '7a46d2', '8f5ce8'], inner: ['b596ea', 'e3d2fa'], fill: ['c6a9e4', 'cfb5ea', 'd8c1ef', 'e0cdf3'], seed: 5};
const ASH = {line: ['8d8883', '9b9690', 'a7a29b'], inner: ['bab5ad', 'd8d4cc'], fill: ['bfbab2', 'c8c3bb', 'd0cbc3', 'd6d1c9'], seed: 7};
const rows = [ROW, {...ROW, line: ['8a6640', '9c7850', 'ae8a5c'], fill: ['ebd0a2', 'f0d8ae', 'f4dfb8', 'f7e6c4']}, LILAC, ASH, {...ASH, line: ['6d6965', '7a7571', '86817c'], fill: ['d0cbc3', 'd8d4cc', 'dfdbd3', 'e5e1da']}];
rows.forEach((r, i) => plate(420, i * 28, 160, 27, r));                                            // list rows: plain, hover, chosen, grey, grey chosen
const PRESS = {...LILAC, line: ['5426a6', '6a38c4', '8450e0'], fill: ['d6bdf0', 'dfcbf5', 'e7d7f8', 'efe3fb']};
[LILAC, PRESS, {...LILAC, fill: ['dccbea', 'e4d5f0', 'eadef4', 'efe6f7']}, ASH, rows[4]].forEach((r, i) => plate(590, i * 22, 172, 20, r)); // action box: plain, hover, chosen, grey, grey chosen
// the strip over the list, brushed on with frayed ends
piece(420, 144, 168, 14, (x, y) => {
    const fray = value(y / 1.5, 0, 41) * 4, fray2 = value(y / 1.5, 0, 42) * 5, e = Math.min(x - fray, 167 - x - fray2, y + (value(x / 5, 0, 43) > .75 ? -1 : 0), 13 - y - (value(x / 6, 0, 44) > .75 ? 1 : 0));
    if (e < 0) return null;
    return ramp(['7d6353', '8c7160', '9a7f6c', 'a78c78', 'b39985'], clamp(.5 + (fbm(x / 26, y / 2, 45) - .5) * 1.1 + (e < 1 ? -.35 : 0)), x, y);
});
// title plates: purple, grey
[[VIOLET, ['8d63c8', 'a57fe0', 'bd9bf0'], 47], [GREYS, ['a5a09a', 'b4afa8', 'c3beb7'], 48]].forEach(([fill, line, seed], i) => piece(590, 112 + i * 20, 172, 18, (x, y) => {
    const dx = Math.min(x, 171 - x), dy = Math.min(y, 17 - y);
    if (dx + dy < 2) return null;
    if (dx < 1 || dy < 1 || dx + dy < 3) return hash(x >> 2, y >> 1, seed) > .86 ? rgb(fill[2]) : ramp(line, .5 + (hash(x >> 1, y, seed) - .5), x, y);
    const side = Math.max(0, 1 - dx / 14) * .35;
    return ramp(fill, clamp(.62 - y / 40 - side + (fbm(x / 30, y / 2.2, seed) - .5) * .8 + (dy < 2 ? -.2 : 0), 0, .999), x, y);
}));

// ------------------------------------------------------------------ the picture: backdrop (168x68) and frame (178x78)
[['0a0414', '14082a', '200d40', '30145c', '451d80', '5f2aa6', '7d3fca', '9f62e6'], ['262423', '302e2c', '3b3836', '474441', '53504c', '605c58', '6d6964', '7b7670']].forEach((c, i) => piece(420, 160 + i * 70, 168, 68, (x, y) => {
    const dx = (x - 84) / 78, dy = (y - 32) / 40, a = Math.atan2(dy, Math.abs(dx)) + (dx < 0 ? 40 : 0), d = Math.hypot(dx, dy);
    let t = .78 - d * .72 + (value(a * 5 + 20, d * 1.5, 51) - .5) * .34 * step(.2, .7, d) + (fbm(x / 20, y / 12, 52) - .5) * .32;
    const ground = 54 + value(x / 9, 0, 53) * 3;
    if (y > ground) t = .22 + .28 * Math.max(0, 1 - Math.abs(dx)) - (y - ground) / 60 + (hash(x >> 1, y, 54) - .5) * .1; // rock to stand on
    else if (y > ground - 1.2) t += .12;
    return ramp(c, clamp(t, 0, .999), x, y, .8);
}));
[['4a3022', '6b4a2f', 'b58d58', 'd8b67e'], ['4a4744', '66625e', '9b968f', 'bcb7af']].forEach((c, i) => piece(590, 160 + i * 80, 178, 78, (x, y) => {
    const dx = Math.min(x, 177 - x), dy = Math.min(y, 77 - y), e = Math.min(dx, dy), k = dx + dy;
    if (k < 4) return null;
    const worn = hash(x >> 2, y >> 2, 61) > .8 ? 1 : 0;
    if (e < 1 || k < 5) return rgb(c[0]);
    if (e < 3 || k < 8) return rgb(c[clamp((e < 2 && (y < 39) ? 3 : 2) - worn, 1, 3)]);
    if (e < 4 || k < 10) return rgb(c[1]);
    if (e < 5 || k < 12) return rgb('0d0716');
    return null;
}));

// ------------------------------------------------------------------ ribbons: a body cut to the title's length and a torn tail
[['231040', '2f1755', '3b1f69', '482880', '573396'], ['5b5855', '676460', '73706b', '807c77', '8c8882']].forEach((c, i) => {
    const paint = (x, y) => ramp(c, clamp(.55 + (fbm(x / 24, y / 2, 63) - .5) * 1.1 - (y > 10 ? .3 : y < 1 ? -.2 : 0), 0, .999), x, y);
    piece(780, i * 14, 130, 12, (x, y) => x === 0 && (y === 0 || y === 11) ? null : paint(x, y));
    piece(912, i * 14, 40, 12, (x, y) => { const reach = 38 - y * 2.1 - y * y * .13 + (value(y / 1.2, 3, 65) - .5) * 6; return x > reach ? null : paint(x + 130, y); });
    piece(780, 30 + i * 2, 172, 1, x => { const a = 200 * (1 - x / 185) * (hash(x >> 1, 1, 67) > .12 ? 1 : .2); return [...rgb(c[2]), Math.round(a)]; });
});

// ------------------------------------------------------------------ small pieces
// icon frame (25x25, open in the middle) and its backdrop, violet and grey
[['1a0d28', '3b2240', '6d4a58', '07030d', '12062a', '260f48', '431d78', '6431a8'], ['4a4744', '6b6763', '918c86', '2b2927', '34312f', '46433f', '5b5752', '706b66']].forEach((c, i) => {
    piece(780 + i * 54, 40, 25, 25, (x, y) => { const dx = Math.min(x, 24 - x), dy = Math.min(y, 24 - y), e = Math.min(dx, dy); return dx + dy < 1 ? null : e < 1 ? rgb(c[0]) : e < 2 ? rgb(c[y < 12 ? 2 : 1]) : dx + dy < 5 ? rgb(c[1]) : null; });
    piece(806 + i * 54, 40, 21, 21, (x, y) => ramp(c.slice(3), clamp(.95 - Math.hypot(x - 10, y - 9) / 13 + (hash(x, y, 81) - .5) * .15, 0, .999), x, y, .8));
});
// scroll bar: track and thumb, each 6 wide: 4 of cap, 8 of middle, 4 of cap
piece(780, 70, 6, 16, (x, y) => (x === 0 || x === 5) && (y === 0 || y === 15) ? null : x === 0 || x === 5 || y === 0 || y === 15 ? rgb('1c1020') : rgb(x === 1 ? '2a1a30' : '3a2742'));
piece(788, 70, 6, 16, (x, y) => (x === 0 || x === 5) && (y === 0 || y === 15) ? null : x === 0 || x === 5 || y === 0 || y === 15 ? rgb('2b1745') : rgb(y === 1 ? 'f3e8ff' : y === 14 ? '7a58ac' : ['', 'dcc8f6', 'c0a2ea', 'a583d8', '8562bd'][x]));
// text maps
const draw = (x0, y0, map, key) => map.forEach((row, y) => [...row].forEach((c, x) => { if (key[c]) set(x0 + x, y0 + y, rgb(key[c])); }));
const ARROW = ['.........oo.', '.......oolo.', '.....oollmo.', '...oollmmmo.', '..olllmmmmo.', '.olllmmmmdo.', 'ollmmmmmddo.', 'odmmmmmdddo.', '.odmmmmdddo.', '..oddmmdddo.', '...ooddddeo.', '.....oodeeo.', '.......ooeo.', '.........oo.'];
const flip = m => m.map(r => [...r].reverse().join(''));
const STONE = {o: '1f1c22', l: 'b9b6bf', m: '8b8791', d: '66626c', e: '4c4852'}, FADED = {o: 'b09470', l: 'dcc59c', m: 'd0b78d', d: 'c6ab80', e: 'bc9f75'}, LIT = {o: '2b1745', l: 'ecdcff', m: 'b48cf0', d: '8a5cd0', e: '6637a8'};
[STONE, LIT, FADED].forEach((k, i) => { draw(780, 90 + i * 16, ARROW, k); draw(794, 90 + i * 16, flip(ARROW), k); });
const GEM = ['.....o.....', '....oho....', '...ohlmo...', '..ohllmmo..', '.ohllmmmdo.', 'olllmmmdddo', '.odmmmddeo.', '..odmddeo..', '...oddeo...', '....oeo....', '.....o.....'];
draw(810, 90, GEM, {o: '2a1049', h: 'f0deff', l: 'c08cff', m: '8f45e0', d: '6a2bb4', e: '4b1a88'});
const BULLET = ['..o..', '.olo.', 'olmdo', '.odo.', '..o..'];
draw(824, 90, BULLET, {o: '43197a', l: 'd2a8ff', m: '9a50ea', d: '7230be'}); draw(832, 90, BULLET, {o: '6c6864', l: 'c2bdb6', m: '9c9791', d: '85807a'});
draw(810, 104, ['.ooooooooo.', 'ohhhhhhhhlo', 'ohggggggwlo', 'ohgggggwwgo', 'ohwgggwwggo', 'ohwwgwwgggo', 'ohgwwwggggo', 'ohggwgggggo', 'ohggggggddo', 'olddddddddo', '.ooooooooo.'], {o: '0f3a12', h: '5fd05a', l: '3da63c', g: '2b8a2c', d: '1e6b21', w: 'ffffff'});
draw(824, 104, ['...ooooo...', '..owwwwwo..', '.owwwkwwwo.', 'owwwwkwwwwo', 'owwwwkwwwwo', 'owwwwkkkwwo', 'owwwwwwwwwo', 'owwwwwwwwwo', '.owwwwwwwo.', '..owwwwwo..', '...ooooo...'], {o: '4c4947', w: 'dcd8d1', k: '4c4947'});
draw(838, 104, ['....o....', '...oyo...', '...oyo...', 'ooooyoooo', 'oyyyyyyyo', '.oyyyyyo.', '..oyyyo..', '.oyyoyyo.', '.ooo.ooo.'], {o: '43197a', y: 'c79bff'});
// bookmark tabs, 20 tall: 8 of left end, 8 of middle, 8 of right end; purple lit / dim, green lit / dim
[['3a1c62', '4a2580', '5a309a', '7244ba', '1a0b2e'], ['27133f', '321a52', '3d2165', '4b2c79', '130822'], ['23492a', '2d5c33', '39703d', '52905a', '0f2412'], ['18331d', '204126', '29502f', '38663f', '0a1a0d']].forEach((c, i) => piece(780 + i * 26, 140, 24, 20, (x, y) => {
    const dx = Math.min(x, 23 - x);
    if (dx + y < 2) return null;
    if (dx < 1 || y < 1 || dx + y < 3) return rgb(c[4]);
    if (y < 2) return rgb(c[3]);
    const bit = x >= 8 && x < 16 ? 0 : (hash(x, y, 91) - .5) * .4; // the middle is stretched: no speckles there
    return ramp(c.slice(0, 3), clamp(.85 - y / 20 + bit + (dx < 2 ? .2 : 0), 0, .999), 0, 0, 0);
}));
// the book beside the title (30x30), lying open side towards us
{
    const inside = (p, q) => p.every(([ax, ay], i) => { const [bx, by] = p[(i + 1) % p.length]; return (bx - ax) * (q[1] - ay) - (by - ay) * (q[0] - ax) >= 0; });
    const A = [2, 9], B = [18, 1], C = [28.5, 14], D = [12.5, 23], low = ([x, y]) => [x + .3, y + 6];
    const art = (x, y) => {
        const q = [x + .5, y + .5];
        if (inside([A, B, C, D], q)) {
            const u = ((q[0] - 2) * 14 + (q[1] - 9) * -10.5) / (16 * 14 + 8 * 10.5) , w = ((q[0] - 2) * 8 + (q[1] - 9) * 16) / (10.5 * 8 + 14 * 16);
            const e = Math.min(u, 1 - u, w, 1 - w), r = Math.hypot((u - .5) * 17, (w - .5) * 17);
            if (r < 2) return rgb(r < 1.2 && q[0] < 15 ? 'ffe6ff' : 'c25cf0');
            if (r < 3.2) return rgb('1a0b2e');
            if (r < 4.7) return rgb(q[1] < 12 ? 'f4ecff' : 'b9a4d8');
            if (e < .07) return rgb(w < .5 ? '8a5ccc' : '6a3fb0');
            if (e > .11 && e < .17) return rgb('351a5c');
            return ramp(['43217a', '4f2a8c', '5c339e'], clamp(.8 - w * .7 + (hash(x, y, 95) - .5) * .5, 0, .999), x, y);
        }
        if (inside([D, C, low(C), low(D)], q)) { const t = (q[1] - (23 + (q[0] - 12.5) * -.5625)) / 6; return t < .16 || t > .8 ? rgb('351a5c') : rgb(t < .35 ? 'b8935f' : Math.floor(t * 7) % 2 ? 'f3dcb5' : 'd2a974'); }
        if (inside([A, D, low(D), low(A)], q)) { const k = Math.floor(q[0]); return rgb(k === 4 || k === 10 ? '6a3fb0' : '2a1249'); }
        return null;
    };
    piece(810, 170, 30, 30, (x, y) => art(x, y) || ([[1, 0], [-1, 0], [0, 1], [0, -1]].some(([i, j]) => art(x + i, y + j)) ? rgb('0c0517') : null));
}
// the emblem the ability cards use (24x24)
draw(780, 170, ['', '', '...aaaaaaaaaaaaaaaaaa...', '...abbcdefghfeihchgda...', '...abbdjeklmmngjejdoa...', '...abbiccckioeefoklea...', '...abbgjeclghmokkmdda...', '...abbenofkofehcmeofa...', '...abbeegpppppppplfga...', '...abbfkpegqqqqjopgfa...', '...abbmkpdcqrrqcnpgja...', '...abbfkpenqrrqgcplea...', '...abbnipijqqqqffpgma...', '...abbofeppppppppgmja...', '...abbgohlodhkgncndha...', '...abboielonjdocldmfa...', '...abboeggdnfgeoefnda...', '...abbomkhhdnkdhkmhga...', '...abbfihheccgdjccnea...', '...aaaaaaaaaaaaaaaaaas..', '.....tttttttttttttttts..', '.....sssssssssssssssss..'],
    {a: '1e0c32', b: '3c1e5f', c: '5d3790', d: '59338c', e: '58328b', f: '613b94', g: '5b358e', h: '623c95', i: '633d96', j: '5e3891', k: '57318a', l: '603a93', m: '5f3992', n: '5c368f', o: '5a348d', p: 'e6c86e', q: 'f0d278', r: '280a3c', s: '96825a', t: 'ebdcb9'});

// ------------------------------------------------------------------ png
const crcTable = Array.from({length: 256}, (_, n) => { for (let k = 0; k < 8; k++) n = n & 1 ? 0xEDB88320 ^ n >>> 1 : n >>> 1; return n >>> 0; });
const crc = b => { let c = ~0; for (const v of b) c = crcTable[(c ^ v) & 255] ^ c >>> 8; return ~c >>> 0; };
const chunk = (type, data) => { const b = Buffer.alloc(12 + data.length); b.writeUInt32BE(data.length); b.write(type, 4, 'latin1'); data.copy(b, 8); b.writeUInt32BE(crc(b.subarray(4, 8 + data.length)), 8 + data.length); return b; };
const head = Buffer.alloc(13); head.writeUInt32BE(W); head.writeUInt32BE(H, 4); head.set([8, 6, 0, 0, 0], 8);
const raw = Buffer.alloc(H * (W * 4 + 1));
for (let y = 0; y < H; y++) px.copy(raw, y * (W * 4 + 1) + 1, y * W * 4, (y + 1) * W * 4);
fs.writeFileSync(process.argv[2] || OUT, Buffer.concat([Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]), chunk('IHDR', head), chunk('IDAT', zlib.deflateSync(raw, {level: 9})), chunk('IEND', Buffer.alloc(0))]));
