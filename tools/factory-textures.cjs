// Textures and models of the Guardian Factory (Sector V): the Smart guardian, the breaker and the belt. Run: node tools/factory-textures.cjs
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
const METAL = [0x17131d, 0x2d2836, 0x443d50, 0x665c76, 0x8d829e], FIRE = [0x8a2404, 0xe0540a, 0xff8a24, 0xffc870, 0xfff0d0];

// ---- the guardian: each box of the model, its corner in the texture and its size
const BOXES = {head: [0, 0, 8, 7, 8], body: [0, 15, 12, 11, 7], plate: [32, 0, 6, 5, 1], chimney: [46, 0, 2, 7, 2], shoulder: [0, 33, 6, 5, 7], arm: [38, 15, 4, 11, 5], leg: [26, 35, 5, 10, 5]};
function faces([u, v, w, h, d]) { return {top: [u + d, v, w, d], bottom: [u + d + w, v, w, d], right: [u, v + d, d, h], front: [u + d, v + d, w, h], left: [u + d + w, v + d, d, h], back: [u + 2 * d + w, v + d, w, h]}; }
/** What is burning in a face, or null: visor, core, vents. */
function fire(part, face, x, y, w, h) {
    if (part === 'head' && face === 'front') return y === 3 && x > 0 && x < w - 1 ? FIRE[x === 3 || x === 4 ? 1 : 3] : y === 2 && (x === 2 || x === 5) ? FIRE[2] : null;
    if (part === 'plate' && face === 'front') { const d = Math.hypot(x - 2.5, y - 2); return d < .8 ? FIRE[4] : d < 1.6 ? FIRE[3] : d < 2.3 ? FIRE[2] : null; }
    if (part === 'chimney' && face === 'top') return FIRE[2];
    if (part === 'arm' && y === h - 4 && face !== 'top' && face !== 'bottom') return FIRE[1];
    if (part === 'body' && face === 'back') return y > 3 && y < 8 && y % 2 === 0 && x > 2 && x < w - 3 ? FIRE[1] : null;
    return null;
}
function plating(part, face, x, y, w, h, heavy) {
    const edge = Math.min(x, y, w - 1 - x, h - 1 - y), side = face === 'left' || face === 'right' || face === 'back' ? -1 : face === 'top' ? 1 : 0;
    const tone = n => METAL[Math.max(0, Math.min(4, n + (edge === 0 ? 0 : side)))];
    if (edge === 0) return y === 0 && face !== 'bottom' ? METAL[4] : METAL[heavy ? 3 : 1];
    if (part === 'shoulder' && (heavy || y > 2)) return (x + y) % 4 < 2 ? heavy ? 0xb0261c : 0xc8641a : METAL[0];   // hazard stripes
    if (part === 'leg' && (y === 4 || y === 5)) return METAL[0];
    if (part === 'arm' && y > h - 4) return METAL[y === h - 3 ? 4 : 3];
    if (part === 'head' && y === 4) return METAL[0];
    if ((x === 1 || x === w - 2) && (y === 1 || y === h - 2) && w > 4 && h > 4) return METAL[4];   // rivets
    if (part === 'body' && face === 'front' && y === h - 3) return METAL[0];
    return tone(heavy ? noise(x, y, 5) === 0 ? 3 : 2 : noise(x, y, 6) === 0 ? 1 : noise(x, y, 11) === 0 ? 3 : 2);
}
const cells = new Map();
for (const [part, box] of Object.entries(BOXES)) for (const [face, [u, v, w, h]] of Object.entries(faces(box))) for (let y = 0; y < h; y++) for (let x = 0; x < w; x++) {
    const key = (v + y) * 64 + u + x; if (cells.has(key)) throw Error('Overlap: ' + part + ' ' + face); cells.set(key, [part, face, x, y, w, h]);
}
const skin = heavy => (x, y) => { const c = cells.get(y * 64 + x); return c ? fire(...c) ?? plating(...c, heavy) : null; };
png('entity/smart_guardian', 64, 64, skin(false));
png('entity/smart_guardian_heavy', 64, 64, skin(true));
png('entity/smart_guardian_glow', 64, 64, (x, y) => { const c = cells.get(y * 64 + x); return c ? fire(...c) : null; });

// ---- the belt: ribs and an arrow that travel, in sixteen frames
const belt = (x, y, shift) => {
    if (x === 0 || x === 15) return METAL[y % 4 === 1 ? 4 : 3];
    if (x === 1 || x === 14) return METAL[0];
    const row = (y + shift) % 16, arrow = Math.abs(x - 7.5) + 2, at = Math.floor(arrow);
    if (row === at || row === at + 1) return x > 3 && x < 12 ? row === at ? FIRE[2] : FIRE[1] : METAL[1];
    return row % 4 === 3 ? 0x100d14 : noise(x, row, 7) === 0 ? 0x2a2430 : 0x201b26;
};
png('block/smart_conveyor_top', 16, 256, (x, y) => belt(x, y % 16, Math.floor(y / 16)));
fs.writeFileSync(`${ASSETS}/textures/block/smart_conveyor_top.png.mcmeta`, '{"animation":{"frametime":1}}\n');
png('block/smart_conveyor_still', 16, 16, (x, y) => { const c = belt(x, y, 0); return c === FIRE[2] ? 0x5a4a48 : c === FIRE[1] ? 0x443838 : c; });
png('block/smart_conveyor_side', 16, 16, (x, y) => { if (y < 3) return y === 0 ? 0x201b26 : y === 1 ? 0x100d14 : METAL[0]; const d = Math.hypot(x % 8 - 3.5, y - 7.5); return d < 1.2 ? FIRE[1] : d < 3.4 ? METAL[d < 2.6 ? 3 : 4] : y > 12 ? METAL[y === 13 ? 3 : 1] : METAL[1]; });

// ---- the breaker: a panel with a big handle, up or down
png('block/smart_breaker_panel', 16, 16, (x, y) => { const e = Math.min(x, y, 15 - x, 15 - y); return e === 0 ? METAL[4] : e === 1 ? METAL[0] : y > 11 ? (x + y) % 4 < 2 ? 0xe8a010 : METAL[0] : x > 5 && x < 10 ? METAL[0] : (x === 3 || x === 12) && (y === 3 || y === 9) ? METAL[4] : METAL[2]; });
png('block/smart_breaker_handle', 16, 16, (x, y) => x === 0 || y === 0 ? 0xff6a50 : x === 15 || y === 15 ? 0x7a1410 : noise(x, y, 6) === 0 ? 0xb8261c : 0xd8352a);
png('block/smart_breaker_on', 16, 16, (x, y) => FIRE[noise(x, y, 4) === 0 ? 4 : 3]);
png('block/smart_breaker_off', 16, 16, (x, y) => METAL[noise(x, y, 4) === 0 ? 1 : 0]);

const SIDES = ['north', 'east', 'south', 'west', 'up', 'down'];
const cube = (from, to, texture, sides = {}, more = {}) => ({from, to, faces: Object.fromEntries(SIDES.map(side => [side, {texture: '#' + (sides[side] || texture)}])), ...more});
const B = 'smartcraft:block/', TURN = {north: 0, east: 90, south: 180, west: 270};
for (const down of [false, true]) {
    // The arm turns about its foot, on the slope of the desk.
    const tilt = down ? {rotation: {origin: [8, 7, 9], axis: 'x', angle: -45}} : {rotation: {origin: [8, 7, 9], axis: 'x', angle: 22.5}};
    json(`models/block/smart_breaker${down ? '_down' : ''}`, {parent: 'minecraft:block/block', textures: {particle: 'smartcraft:block/smart_labs_metal', metal: 'smartcraft:block/smart_labs_metal', panel: B + 'smart_breaker_panel', handle: B + 'smart_breaker_handle', lamp: B + (down ? 'smart_breaker_off' : 'smart_breaker_on')},
        elements: [cube([1, 0, 2], [15, 7, 15], 'metal', {north: 'panel', up: 'panel'}), cube([2, 7, 12], [14, 14, 15], 'metal', {north: 'panel'}), cube([3, 14, 12.5], [5, 15, 14.5], 'lamp'), cube([11, 14, 12.5], [13, 15, 14.5], 'lamp'),
            cube([5, 7, 8], [6, 13, 10], 'metal', {}, tilt), cube([10, 7, 8], [11, 13, 10], 'metal', {}, tilt), cube([4, 12, 7.5], [12, 14.5, 10.5], 'handle', {}, tilt)]});
}
json('blockstates/smart_breaker', {variants: Object.fromEntries(Object.entries(TURN).flatMap(([facing, y]) => [false, true].map(open => [`facing=${facing},open=${open}`, {model: `${B}smart_breaker${open ? '_down' : ''}`, y}])))});
json('models/item/smart_breaker', {parent: B + 'smart_breaker'});
for (const [name, top] of [['smart_conveyor', 'smart_conveyor_top'], ['smart_conveyor_still', 'smart_conveyor_still']]) {
    json(`models/block/${name}`, {parent: 'minecraft:block/block', textures: {particle: B + 'smart_conveyor_side', side: B + 'smart_conveyor_side', top: B + top}, elements: [cube([0, 0, 0], [16, 16, 16], 'side', {up: 'top', down: 'side'})].map(e => { for (const s of SIDES) e.faces[s].cullface = s; return e; })});
}
json('blockstates/smart_conveyor', {variants: Object.fromEntries(Object.entries(TURN).flatMap(([facing, y]) => [true, false].map(run => [`facing=${facing},running=${run}`, {model: B + (run ? 'smart_conveyor' : 'smart_conveyor_still'), y}])))});
json('models/item/smart_conveyor', {parent: B + 'smart_conveyor'});
json('models/item/smart_guardian_spawn_egg', {parent: 'minecraft:item/template_spawn_egg'});
