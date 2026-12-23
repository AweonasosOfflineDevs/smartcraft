// Textures and models of the Fractured Containment (Sector VI): the Rift stalker, the Rift and the anchors. Run: node tools/containment-textures.cjs
const fs = require('fs'), path = require('path'), zlib = require('zlib');
const ASSETS = path.join(__dirname, '../src/main/resources/assets/smartcraft');
const table = [...Array(256)].map((_, n) => { let c = n; for (let k = 0; k < 8; k++) c = c & 1 ? 0xedb88320 ^ (c >>> 1) : c >>> 1; return c >>> 0; });
const crc = b => { let c = ~0; for (const x of b) c = table[(c ^ x) & 255] ^ (c >>> 8); return ~c >>> 0; };
const chunk = (type, data) => { const body = Buffer.concat([Buffer.from(type), data]), out = Buffer.alloc(8 + data.length + 4); out.writeUInt32BE(data.length); body.copy(out, 4); out.writeUInt32BE(crc(body), 8 + data.length); return out; };
function png(name, w, h, pixel) {   // pixel gives a colour, or null for nothing
    const row = w * 4 + 1, raw = Buffer.alloc(h * row), head = Buffer.alloc(13);
    for (let y = 0; y < h; y++) for (let x = 0; x < w; x++) { const c = pixel(x, y); if (c === null || c === undefined) continue; for (let i = 0; i < 3; i++) raw[y * row + 1 + x * 4 + i] = c >> (16 - i * 8) & 255; raw[y * row + 4 + x * 4] = 255; }
    head.writeUInt32BE(w); head.writeUInt32BE(h, 4); head[8] = 8; head[9] = 6;
    fs.writeFileSync(`${ASSETS}/textures/${name}.png`, Buffer.concat([Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]), chunk('IHDR', head), chunk('IDAT', zlib.deflateSync(raw)), chunk('IEND', Buffer.alloc(0))]));
}
const json = (file, value) => fs.writeFileSync(`${ASSETS}/${file}.json`, JSON.stringify(value) + '\n');
const noise = (x, y, n) => ((x * 73 ^ y * 151 ^ (x * y + 7) * 31) >>> 0) % n;
const DARK = [0x07040f, 0x110a22, 0x1c1236, 0x2b1d50, 0x40307a], GLOW = [0x4a1fc0, 0x8a4cff, 0xb98aff, 0xe6d4ff, 0xffffff];

// ---- the stalker
const BOXES = {head: [0, 0, 8, 8, 8], body: [0, 16, 8, 12, 5], arm: [28, 16, 3, 16, 3], skirt: [0, 33, 8, 9, 4], tail: [24, 35, 4, 9, 3], shard: [40, 16, 3, 6, 2], shoulder: [40, 24, 5, 3, 6]};
function faces([u, v, w, h, d]) { return {top: [u + d, v, w, d], bottom: [u + d + w, v, w, d], right: [u, v + d, d, h], front: [u + d, v + d, w, h], left: [u + d + w, v + d, d, h], back: [u + 2 * d + w, v + d, w, h]}; }
const FACE = ['........', '......#.', '#....##.', '##..##..', '.####...', '..##....', '.##.....', '.#......'], CHEST = ['........', '...#....', '...##...', '..##....', '...##...', '....#...', '...##...', '...#....', '..##....', '..#.....', '........', '........'];
function fire(part, face, x, y, w, h) {
    if (part === 'head' && face === 'front') return FACE[y][x] === '#' ? GLOW[y > 1 && y < 5 ? 3 : 2] : null;
    if (part === 'body' && (face === 'front' || face === 'back')) return CHEST[y][face === 'back' ? 7 - x : x] === '#' ? GLOW[y > 2 && y < 7 ? 2 : 1] : null;
    if (part === 'arm' && y >= h - 3 && face !== 'top') return x === 1 ? null : GLOW[y - h + 3];
    if (part === 'shard') return (x + y) % 4 === 0 ? GLOW[1] : null;
    if (part === 'tail' && y >= h - 2) return GLOW[y === h - 1 ? 1 : 0];
    return null;
}
function hide(part, face, x, y, w, h) {
    if (part === 'skirt' && y > 5 && (x * 5 + face.length) % 3 >= 9 - y) return null;   // ragged
    if (part === 'shard') return DARK[noise(x, y, 3) + 1];
    const edge = Math.min(x, y, w - 1 - x, h - 1 - y), n = noise(x, y, 7);
    if (part === 'head' && face === 'front') return edge === 0 ? DARK[3] : DARK[0];
    if (part === 'shoulder') return edge === 0 ? DARK[4] : DARK[2];
    return DARK[(face === 'top' ? 3 : x % 3 === 1 ? 1 : 2) + (n === 0 ? 1 : n === 1 ? -1 : 0)];
}
const cells = new Map();
for (const [part, box] of Object.entries(BOXES)) for (const [face, [u, v, w, h]] of Object.entries(faces(box))) for (let y = 0; y < h; y++) for (let x = 0; x < w; x++) {
    const key = (v + y) * 64 + u + x; if (cells.has(key)) throw Error('Overlap: ' + part + ' ' + face); cells.set(key, [part, face, x, y, w, h]);
}
png('entity/rift_stalker', 64, 64, (x, y) => { const c = cells.get(y * 64 + x); return c ? fire(...c) ?? hide(...c) : null; });
png('entity/rift_stalker_glow', 64, 64, (x, y) => { const c = cells.get(y * 64 + x); return c ? fire(...c) : null; });

// ---- the Rift: light that folds over itself; it tiles, and its sixteen frames close
const wave = (x, y, t) => { const a = Math.PI / 8, p = t * Math.PI / 8; return Math.sin(x * a + p + 1.6 * Math.sin(y * a + p)) + Math.sin(y * a * 2 - p + 1.2 * Math.sin(x * a - p)); };
png('block/smart_rift', 16, 256, (x, y) => { const n = wave(x, y % 16, Math.floor(y / 16)); return n > 1.55 ? GLOW[3] : n > 1.05 ? GLOW[2] : n > .45 ? GLOW[1] : n > -.2 ? GLOW[0] : n > -.9 ? 0x2a0f78 : 0x130640; });
fs.writeFileSync(`${ASSETS}/textures/block/smart_rift.png.mcmeta`, '{"animation":{"frametime":3,"interpolate":true}}\n');

// ---- the anchor: four claws around a crystal
const METAL = [0x17131d, 0x2d2836, 0x443d50, 0x665c76, 0x8d829e];
png('block/smart_anchor_metal', 16, 16, (x, y) => { const e = Math.min(x, y, 15 - x, 15 - y); return e === 0 ? METAL[4] : e === 1 ? METAL[0] : (x === 3 || x === 12) && (y === 3 || y === 12) ? METAL[4] : noise(x, y, 6) === 0 ? METAL[3] : METAL[2]; });
png('block/smart_anchor_on', 16, 16, (x, y) => { const d = Math.abs(x - y) % 7; return d === 0 ? GLOW[4] : d < 3 ? GLOW[3] : noise(x, y, 4) === 0 ? GLOW[1] : GLOW[2]; });
png('block/smart_anchor_off', 16, 16, (x, y) => { const d = Math.abs(x - y) % 7; return d === 0 ? 0x5a4a86 : d < 3 ? 0x3c2f60 : noise(x, y, 4) === 0 ? 0x1c1236 : 0x2b2148; });
const SIDES = ['north', 'east', 'south', 'west', 'up', 'down'], B = 'smartcraft:block/';
const cube = (from, to, texture, rotation) => ({from, to, ...(rotation ? {rotation} : {}), faces: Object.fromEntries(SIDES.map(side => [side, {texture: '#' + texture}]))});
const spin = {origin: [8, 8, 8], axis: 'y', angle: 45};
for (const lit of [false, true]) json(`models/block/smart_anchor${lit ? '_lit' : ''}`, {parent: 'minecraft:block/block', textures: {particle: B + 'smart_anchor_metal', metal: B + 'smart_anchor_metal', crystal: B + (lit ? 'smart_anchor_on' : 'smart_anchor_off')},
    elements: [cube([1, 0, 1], [15, 2, 15], 'metal'), cube([3, 2, 3], [13, 3, 13], 'crystal'),
        ...[[1, 1], [12, 1], [1, 12], [12, 12]].flatMap(([x, z]) => [cube([x, 2, z], [x + 3, 9, z + 3], 'metal'), cube([x === 1 ? 2 : 11, 9, z === 1 ? 2 : 11], [x === 1 ? 5 : 14, 12, z === 1 ? 5 : 14], 'metal')]),
        cube([6.5, 4, 6.5], [9.5, 16, 9.5], 'crystal', spin), cube([5, 6.5, 5], [11, 13.5, 11], 'crystal', spin)]});
json('blockstates/smart_anchor', {variants: {'lit=false': {model: B + 'smart_anchor'}, 'lit=true': {model: B + 'smart_anchor_lit'}}});
json('models/item/smart_anchor', {parent: B + 'smart_anchor_lit'});
json('models/block/smart_rift', {parent: 'minecraft:block/cube_all', ambientocclusion: false, textures: {all: B + 'smart_rift'}});
json('blockstates/smart_rift', {variants: {'': {model: B + 'smart_rift'}}});
json('models/item/smart_rift', {parent: B + 'smart_rift'});
json('models/item/rift_stalker_spawn_egg', {parent: 'minecraft:item/template_spawn_egg'});
