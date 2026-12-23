// Draws the Darkgonita and Aweonanium tools (32x32) and the Smartsword (48x48, animated, 8 frames).
// Run: node tools/weapon-textures.cjs
// Every tool is drawn along the sprite's diagonal: a = distance from the bottom left corner (0..62), d = distance to
// the diagonal (negative = upper left side). Changing a shape or a colour here and running it again is all it takes.
const fs = require('fs'), path = require('path'), zlib = require('zlib');
const OUT = path.join(__dirname, '..', 'src/main/resources/assets/smartcraft/textures/item');
let N = 32;
const rgb = h => [0, 2, 4].map(i => parseInt(h.slice(i, i + 2), 16));
const pick = (ramp, t) => rgb(ramp[Math.max(0, Math.min(ramp.length - 1, Math.floor(t * ramp.length)))]);
const noise = (x, y, s) => { let h = Math.imul(x * 374761393 + y * 668265263 + s * 97, 1274126177); h ^= h >>> 13; return ((Math.imul(h, 1103515245) ^ h) >>> 0) / 4294967296; };

// ------------------------------------------------------------------ materials (dark to light)
const DARKGONITA = {outline: '0d0911', metal: ['1c1822', '2a2530', '3a3442', '50495a', '6d6578'],
    glow: ['5a12a8', '8a2be8', 'b75cff', 'e9c8ff'], grip: ['17131c', '2a2333', '41364f'], wrap: '8a2be8'};
const AWEONANIUM = {outline: '6a3f05', metal: ['b87808', 'd99a10', 'f2bd1c', 'ffd93b', 'fff3a0'],
    glow: ['fff3a0', 'fffbe0'], grip: ['1d242b', '333f49', '52616d'], wrap: 'c4161c'};
// Little upright faces that sit where head and handle meet.
const EMOJI = {map: ['.ooooo.', 'oyyyyyo', 'kkkykkk', 'ywkywky', 'oyyyyro', 'oyrrryo', '.ooooo.'],
    key: {o: 'a86a08', y: 'ffd93b', k: '14181d', w: '6d8492', r: 'c4161c'}};
const DARK_EYES = {map: ['.ooooo.', 'ommmmmo', 'opmmmpo', 'owpmpwo', 'ommmmmo', 'opppppo', '.ooooo.'],
    key: {o: '0d0911', m: '3a3442', p: 'a33bff', w: 'f0dcff'}};
const SMART = {map: ['.oooooooo.', 'okkkkkkkko', 'okkkhhkkko', 'orrrrrrrro', 'oRrrrrrrRo', 'ohhshhshho', 'ohsssssSho', 'osskssksso', 'ossssssSso', '.oooooooo.'],
    key: {o: '070507', k: '17130f', h: '3b2a1c', r: 'ff1a1a', R: 'b30a0a', s: 'f0b56e', S: 'd89a55'}};

// ------------------------------------------------------------------ shapes: (a, d) -> [part, shade 0..1] or null
const handle = (a, d, to) => a >= 3 && a <= to && Math.abs(d) <= 1 ? ['grip', d < 0 ? .7 : d > 0 ? 0 : .45] : null;
const SHAPES = {
    sword(a, d) {
        const w = a > 54 ? (60 - a) / 2 + .5 : 3;
        if (a >= 21 && a <= 60 && Math.abs(d) <= w) return Math.abs(d) < 1 && a < 55 ? ['core', a / 60] : ['metal', d < 0 ? .85 : .3];
        if (a >= 17 && a <= 21 && Math.abs(d) <= 9) return ['metal', .75 - Math.abs(d) / 14];
        if (a <= 5 && a >= 2 && Math.abs(d) <= 3) return ['metal', .6 - d * .12];
        return handle(a, d, 17);
    },
    pickaxe(a, d) {
        const mid = 51 - d * d / 26, thick = 4.2 - Math.abs(d) * .15;
        if (Math.abs(d) <= 20 && Math.abs(a - mid) <= thick) return Math.abs(a - mid) < .9 ? ['core', .5] : ['metal', a > mid ? .85 : .3];
        return handle(a, d, 47);
    },
    axe(a, d) {
        // blade on the upper left, a short poll on the other side
        if (d <= 1 && d >= -13 && Math.abs(a - 40) <= 4 + Math.max(0, -d - 2) * .4) return d < -10 ? ['metal', 1] : d === -7 || d === -8 ? ['core', .5] : ['metal', .4 + (a - 38) / 22];
        if (d > 1 && d <= 6 && Math.abs(a - 40) <= 3) return ['metal', .25];
        return handle(a, d, 49);
    },
    shovel(a, d) {
        const r = Math.hypot((a - 49) / 10.5, d / 6.2);
        if (r <= 1) return Math.abs(d) < 1 && a > 42 && a < 56 ? ['core', .5] : ['metal', d < 0 ? .85 - r * .1 : .4 - r * .2];
        return handle(a, d, 41);
    },
    hoe(a, d) {
        const mid = 46 - Math.max(0, -d - 4) * .35;
        if (d <= 3 && d >= -15 && Math.abs(a - mid) <= 3) return Math.abs(a - mid) < .9 ? ['core', .5] : ['metal', a > mid ? .85 : .3];
        return handle(a, d, 46);
    }};
const FACE_AT = {sword: 19, pickaxe: 50, axe: 40, shovel: 38, hoe: 46};

// ------------------------------------------------------------------ painting
const blank = () => Array.from({length: N}, () => Array(N).fill(null));
function outline(img, color) {
    const c = rgb(color), out = img.map(r => [...r]);
    for (let y = 0; y < N; y++) for (let x = 0; x < N; x++) if (!img[y][x] && [[1, 0], [-1, 0], [0, 1], [0, -1]].some(([i, j]) => img[y + j]?.[x + i])) out[y][x] = c;
    return out;
}
function stamp(img, face, a) {
    const w = face.map[0].length, h = face.map.length, cx = a / 2, cy = N - 1 - a / 2;
    face.map.forEach((row, j) => [...row].forEach((ch, i) => {
        const x = Math.round(cx - w / 2 + .5) + i, y = Math.round(cy - h / 2 + .5) + j;
        if (ch !== '.' && x >= 0 && y >= 0 && x < N && y < N) img[y][x] = rgb(face.key[ch]);
    }));
}
function tool(kind, m, face, seed) {
    const img = blank();
    for (let y = 0; y < N; y++) for (let x = 0; x < N; x++) {
        const a = x + N - 1 - y, d = x - (N - 1 - y), hit = SHAPES[kind](a, d);
        if (!hit) continue;
        const [part, t] = hit, n = noise(x, y, seed);
        if (part === 'grip') img[y][x] = a % 8 < 2 ? rgb(m.wrap) : pick(m.grip, t);
        else if (part === 'core') img[y][x] = pick(m.glow, n * .6 + .3);
        else if (m === DARKGONITA && n > .88) img[y][x] = pick(m.glow, noise(y, x, seed));   // glowing cracks
        else img[y][x] = pick(m.metal, t + (n - .5) * .22);
    }
    const done = outline(img, m.outline);
    stamp(done, face, FACE_AT[kind]);
    return done;
}
/** Black greatsword: a red Smartcore burning down the blade, purple Darkgonita cracks, golden Aweonanium edges and Smart's own head as guard. */
function smartsword(frame, frames) {
    const metal = ['0e0b10', '1b171e', '2b2630', '423b48', '625a69'], red = ['7a0505', 'c20c0c', 'ff2020', 'ff6a4a', 'ffd9c4'],
        gold = ['a86a08', 'e0a214', 'ffd93b', 'fff3a0'], img = blank();
    for (let y = 0; y < N; y++) for (let x = 0; x < N; x++) {
        const a = x + N - 1 - y, d = x - (N - 1 - y), ad = Math.abs(d), n = noise(x, y, 7);
        // the blade widens in steps (teeth) and ends in a point
        const w = a > 80 ? (93 - a) * .5 : 5.2 + ((a - 32) % 14 < 4 ? 1.8 : 0);
        if (a >= 32 && a <= 92 && ad <= w) {
            const wave = .5 + .5 * Math.cos((a / 60 - frame / frames) * 2 * Math.PI);
            if (ad <= 1 && a < 86) img[y][x] = pick(red, (ad ? .12 : .4) + wave * .55);
            else if (ad > w - 1.4) img[y][x] = d < 0 ? pick(red, .35 + wave * .3) : rgb('8f0a0a');
            else img[y][x] = n > .86 ? rgb(wave > .5 ? 'b75cff' : '8a2be8') : pick(metal, (d < 0 ? .72 : .3) + (n - .5) * .3);
        } else if (ad >= 5 && ad <= 19 && Math.abs(a - 27 - (ad - 5) * .5) <= 3.4 - (ad - 5) * .14) {
            img[y][x] = ad >= 17 ? pick(red, .6) : pick(gold, (d < 0 ? .75 : .35) + (n - .5) * .2);   // golden wings of the guard, red tips
        } else if (a >= 6 && a <= 24 && ad <= 1) img[y][x] = a % 6 < 2 ? pick(red, .3) : pick(metal, d < 0 ? .7 : .2);
        else if (a >= 1 && a <= 7 && ad <= 3 - Math.abs(a - 4) / 3) img[y][x] = a >= 3 && a <= 5 && ad <= 1 ? pick(red, .6) : pick(gold, d < 0 ? .9 : .4);
    }
    const done = outline(img, '050305');
    stamp(done, SMART, 28);
    return done;
}

// ------------------------------------------------------------------ png
const T = Array.from({length: 256}, (_, n) => { let c = n; for (let k = 0; k < 8; k++) c = c & 1 ? 0xedb88320 ^ (c >>> 1) : c >>> 1; return c >>> 0; });
const crc = b => { let c = 0xffffffff; for (const x of b) c = T[(c ^ x) & 255] ^ (c >>> 8); return (c ^ 0xffffffff) >>> 0; };
const chunk = (t, d) => { const l = Buffer.alloc(4), td = Buffer.concat([Buffer.from(t), d]), c = Buffer.alloc(4); l.writeUInt32BE(d.length); c.writeUInt32BE(crc(td)); return Buffer.concat([l, td, c]); };
function write(name, frames) {
    const rows = frames.flat(), raw = Buffer.alloc((N * 4 + 1) * rows.length), head = Buffer.alloc(13);
    rows.forEach((r, y) => r.forEach((c, x) => { if (c) raw.set([...c, 255], y * (N * 4 + 1) + 1 + x * 4); }));
    head.writeUInt32BE(N, 0); head.writeUInt32BE(rows.length, 4); head[8] = 8; head[9] = 6;
    fs.writeFileSync(path.join(OUT, name + '.png'), Buffer.concat([Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]), chunk('IHDR', head), chunk('IDAT', zlib.deflateSync(raw)), chunk('IEND', Buffer.alloc(0))]));
}
Object.keys(SHAPES).forEach((kind, i) => {
    write('darkgonita_' + kind, [tool(kind, DARKGONITA, DARK_EYES, 11 + i)]);
    write('aweonanium_' + kind, [tool(kind, AWEONANIUM, EMOJI, 31 + i)]);
});
N = 48;
write('smartsword', Array.from({length: 8}, (_, f) => smartsword(f, 8)));
fs.writeFileSync(path.join(OUT, 'smartsword.png.mcmeta'), JSON.stringify({animation: {frametime: 3, interpolate: true}}, null, 2) + '\n');
console.log('wrote 11 textures');
