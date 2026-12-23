// Textures, models and drops of the Command Centre (Sector VIII): the commander, the sentinel drone, the terminals, the dials, the relays and the sockets.
// Run: node tools/command-textures.cjs
const fs = require('fs'), path = require('path'), zlib = require('zlib');
const RES = path.join(__dirname, '../src/main/resources'), ASSETS = RES + '/assets/smartcraft';
const table = [...Array(256)].map((_, n) => { let c = n; for (let k = 0; k < 8; k++) c = c & 1 ? 0xedb88320 ^ (c >>> 1) : c >>> 1; return c >>> 0; });
const crc = b => { let c = ~0; for (const x of b) c = table[(c ^ x) & 255] ^ (c >>> 8); return ~c >>> 0; };
const chunk = (type, data) => { const body = Buffer.concat([Buffer.from(type), data]), out = Buffer.alloc(8 + data.length + 4); out.writeUInt32BE(data.length); body.copy(out, 4); out.writeUInt32BE(crc(body), 8 + data.length); return out; };
function png(name, w, h, pixel) {   // pixel gives a colour, or null for nothing
    const row = w * 4 + 1, raw = Buffer.alloc(h * row), head = Buffer.alloc(13);
    for (let y = 0; y < h; y++) for (let x = 0; x < w; x++) { const c = pixel(x, y); if (c === null || c === undefined) continue; for (let i = 0; i < 3; i++) raw[y * row + 1 + x * 4 + i] = c >> (16 - i * 8) & 255; raw[y * row + 4 + x * 4] = 255; }
    head.writeUInt32BE(w); head.writeUInt32BE(h, 4); head[8] = 8; head[9] = 6;
    fs.writeFileSync(`${ASSETS}/textures/${name}.png`, Buffer.concat([Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]), chunk('IHDR', head), chunk('IDAT', zlib.deflateSync(raw)), chunk('IEND', Buffer.alloc(0))]));
}
const json = (file, value) => { fs.mkdirSync(path.dirname(`${RES}/${file}`), {recursive: true}); fs.writeFileSync(`${RES}/${file}.json`, JSON.stringify(value) + '\n'); };
const noise = (x, y, n) => ((x * 73 ^ y * 151 ^ (x * y + 7) * 31) >>> 0) % n;
const STEEL = [0x0c0c10, 0x17171d, 0x24242c, 0x34343e, 0x4a4a56, 0x6a6a78], RED = [0x3c0408, 0x6a0a10, 0xa8181f, 0xd22c30], FIRE = [0x8c0006, 0xd4000c, 0xff1c22, 0xff6a62, 0xffdcd4];
function faces([u, v, w, h, d]) { return {top: [u + d, v, w, d], bottom: [u + d + w, v, w, d], right: [u, v + d, d, h], front: [u + d, v + d, w, h], left: [u + d + w, v + d, d, h], back: [u + 2 * d + w, v + d, w, h]}; }
function skin(name, W, H, boxes, fire, cloth) {
    const cells = new Map();
    for (const [part, box] of Object.entries(boxes)) for (const [face, [u, v, w, h]] of Object.entries(faces(box))) for (let y = 0; y < h; y++) for (let x = 0; x < w; x++) {
        const key = (v + y) * W + u + x; if (cells.has(key) || u + x >= W || v + y >= H) throw Error('Overlap: ' + part + ' ' + face); cells.set(key, [part, face, x, y, w, h]);
    }
    png(`entity/${name}`, W, H, (x, y) => { const c = cells.get(y * W + x); return c ? fire(...c) ?? cloth(...c) : null; });
    png(`entity/${name}_glow`, W, H, (x, y) => { const c = cells.get(y * W + x); return c ? fire(...c) : null; });
}
/** A steel plate: lit from above, dark at the bottom, with a rivet in each corner. */
const plate = (x, y, w, h, base) => { const e = Math.min(x, y, w - 1 - x, h - 1 - y); return STEEL[Math.max(0, Math.min(5, base + (y === 0 || x === 0 ? 1 : y === h - 1 || x === w - 1 ? -1 : 0) + (e === 1 && (x === 1 || x === w - 2) && (y === 1 || y === h - 2) ? 1 : 0) - (noise(x, y, 11) === 0 ? 1 : 0)))]; };

// ---- the commander
skin('smart_commander', 104, 88, {body: [0, 18, 10, 13, 6], chest: [32, 18, 11, 7, 1], belt: [32, 26, 11, 3, 7], head: [0, 0, 8, 8, 8], crest: [32, 0, 2, 5, 9], horn: [54, 0, 1, 6, 2], cape: [0, 64, 12, 22, 1], arm: [0, 38, 4, 14, 4], shoulder: [18, 38, 6, 5, 6], glove: [42, 38, 5, 5, 5],
    shaft: [68, 0, 1, 36, 1], blade: [74, 0, 3, 10, 1], guard: [74, 12, 5, 2, 2], leg: [64, 40, 4, 12, 4], boot: [80, 40, 5, 7, 5]}, (part, face, x, y, w, h) => {
    const side = face !== 'top' && face !== 'bottom';
    if (part === 'head' && face === 'front' && (y === 3 && x !== 0 && x !== 7 || y === 4 && (x === 1 || x === 2 || x === 5 || x === 6))) return FIRE[x === 2 || x === 5 ? 4 : 3];   // the visor
    if (part === 'head' && (face === 'left' || face === 'right') && y === 3 && (face === 'right' ? x > 4 : x < 3)) return FIRE[2];
    if (part === 'chest' && face === 'front') { const d = Math.abs(x - 5) + Math.abs(y - 3); if (d < 3) return FIRE[4 - d]; if (y === 3 && x > 0 && x < 10) return FIRE[1]; }
    if (part === 'blade' && side) return (face === 'front' || face === 'back') && x === 1 ? FIRE[4] : FIRE[y < 2 ? 3 : 2];
    if (part === 'blade') return FIRE[3];
    if (part === 'shaft' && side && y % 9 === 4) return FIRE[2];
    if (part === 'shoulder' && side && y === h - 1) return FIRE[2];
    if (part === 'boot' && face === 'front' && y === 1 && x > 0 && x < 4) return FIRE[2];
    if (part === 'crest' && face === 'front' && x === 0 && y > 0) return FIRE[1];
    if (part === 'cape' && (face === 'back' || face === 'front')) { const d = Math.abs(x - 5.5) + Math.abs(y - 9); if (d > 3 && d < 5 || d < 1.2) return FIRE[2]; }
    return null;
}, (part, face, x, y, w, h) => {
    const side = face !== 'top' && face !== 'bottom';
    if (part === 'cape') return y === h - 1 && side && x % 3 === 1 ? null : RED[y > h - 4 ? 0 : x % 4 === 1 ? 1 : noise(x, y, 7) === 0 ? 1 : 2];
    if (part === 'crest') return RED[noise(x, y, 3) === 0 ? 1 : y === 0 ? 3 : 2];
    if (part === 'shaft') return STEEL[3 + x % 2];
    if (part === 'belt') return side && y === 1 ? RED[2] : plate(x, y, w, h, 2);
    if (part === 'arm' || part === 'leg') return STEEL[(y % 3 === 2 ? 0 : 1) + (x === 0 ? 1 : 0)];
    if (part === 'head') return side && y > 5 ? STEEL[y === 6 && x % 2 ? 1 : 2] : plate(x, y, w, h, 3);
    if (part === 'body') return side && face === 'back' && x > 3 && x < 6 ? STEEL[y % 3 ? 1 : 4] : plate(x, y % 7, w, 7, 1);
    return plate(x, y, w, h, part === 'shoulder' || part === 'chest' || part === 'guard' || part === 'horn' ? 4 : 3);
});
// ---- the drone
skin('sentinel_drone', 64, 32, {body: [0, 0, 8, 8, 8], eye: [32, 0, 5, 5, 1], antenna: [44, 0, 1, 4, 1], base: [32, 6, 6, 2, 6], arm: [0, 16, 4, 2, 2], blade: [0, 20, 8, 1, 2], hub: [20, 20, 2, 2, 2]}, (part, face, x, y, w, h) => {
    if (part === 'eye' && face === 'front') { const d = Math.max(Math.abs(x - 2), Math.abs(y - 2)); return d === 2 ? null : FIRE[d === 0 ? 4 : 2]; }
    if (part === 'antenna' && (face === 'top' || y === 0)) return FIRE[3];
    if (part === 'body' && (face === 'left' || face === 'right') && y === 4 && x > 1 && x < 6) return FIRE[2];
    if (part === 'body' && face === 'back' && (y === 2 || y === 5) && x > 1 && x < 6) return FIRE[1];
    if (part === 'base' && face === 'bottom' && x > 1 && x < 4 && y > 1 && y < 4) return FIRE[2];
    return null;
}, (part, face, x, y, w, h) => part === 'blade' ? STEEL[x % 7 === 0 ? 5 : 2] : part === 'eye' ? STEEL[0] : part === 'body' && face === 'top' && (x === y || x === 7 - y) ? RED[2] : plate(x, y, w, h, part === 'body' ? 3 : 2));

// ---- blocks
const B = 'smartcraft:block/', METAL = B + 'smart_anchor_metal', SIDES = ['north', 'east', 'south', 'west', 'up', 'down'];
const cube = (from, to, texture, extra = {}) => ({from, to, ...(extra.rotation ? {rotation: extra.rotation} : {}), faces: Object.fromEntries(SIDES.map(side => [side, {texture: '#' + (extra[side] || texture), ...(extra.uv && extra.uv[side] ? {uv: extra.uv[side]} : {})}]))});
const PIPS = {1: [[1, 1]], 2: [[0, 0], [2, 2]], 3: [[0, 0], [1, 1], [2, 2]], 4: [[0, 0], [2, 0], [0, 2], [2, 2]], 5: [[0, 0], [2, 0], [1, 1], [0, 2], [2, 2]], 6: [[0, 0], [0, 1], [0, 2], [2, 0], [2, 1], [2, 2]]};
const frame = (x, y) => { const e = Math.min(x, y, 15 - x, 15 - y); return e === 0 ? STEEL[x === 0 || y === 0 ? 4 : 1] : e === 1 ? STEEL[3] : null; };
for (const [n, pips] of Object.entries(PIPS)) {
    png('block/smart_dial_' + n, 16, 16, (x, y) => frame(x, y) ?? (pips.some(([a, b]) => x >= 3 + a * 4 && x < 5 + a * 4 && y >= 3 + b * 4 && y < 5 + b * 4) ? FIRE[4] : pips.some(([a, b]) => x >= 2 + a * 4 && x < 6 + a * 4 && y >= 2 + b * 4 && y < 6 + b * 4) ? FIRE[1] : STEEL[0]));
    json('assets/smartcraft/models/block/smart_dial_' + n, {parent: 'minecraft:block/cube_all', textures: {all: B + 'smart_dial_' + n}});
}
json('assets/smartcraft/blockstates/smart_dial', {variants: Object.fromEntries(Object.keys(PIPS).map(n => ['pips=' + n, {model: B + 'smart_dial_' + n}]))});
json('assets/smartcraft/models/item/smart_dial', {parent: B + 'smart_dial_5'});
for (const lit of [false, true]) {
    const id = 'smart_relay' + (lit ? '_lit' : '');
    png('block/' + id, 16, 16, (x, y) => { const f = frame(x, y); if (f !== null) return f; const d = Math.hypot(x - 7.5, y - 7.5); return d < 2 ? lit ? FIRE[4] : RED[1] : d < 4 ? lit ? FIRE[2] : RED[0] : d < 5.2 ? STEEL[lit ? 5 : 3] : (x === 3 || x === 12) && (y === 3 || y === 12) ? STEEL[4] : STEEL[1]; });
    json('assets/smartcraft/models/block/' + id, {parent: 'minecraft:block/cube_all', textures: {all: B + id}});
}
json('assets/smartcraft/blockstates/smart_relay', {variants: {'lit=false': {model: B + 'smart_relay'}, 'lit=true': {model: B + 'smart_relay_lit'}}});
json('assets/smartcraft/models/item/smart_relay', {parent: B + 'smart_relay_lit'});
// The terminal: a leaning screen, with a padlock on it while it is locked and a tick once it is not.
const LOCK = ['................', '................', '................', '......####......', '.....#....#.....', '.....#....#.....', '....########....', '....########....', '....###..###....', '....###..###....', '....########....', '....########....', '................', '................', '................', '................'],
    TICK = ['................', '................', '................', '................', '...........##...', '..........##....', '.........##.....', '..#.....##......', '..##...##.......', '...##.##........', '....###.........', '.....#..........', '................', '................', '................', '................'];
for (const lit of [false, true]) png('block/smart_terminal_' + (lit ? 'open' : 'locked'), 16, 16, (x, y) => { const f = frame(x, y); if (f !== null) return f; const art = lit ? TICK : LOCK; return art[y][x] === '#' ? lit ? 0xd8ffd8 : FIRE[4] : y % 2 ? lit ? 0x0c4a1c : RED[1] : lit ? 0x0a3a16 : RED[0]; });
png('block/smart_terminal_keys', 16, 16, (x, y) => frame(x, y) ?? (x % 3 === 1 || y % 3 === 1 ? STEEL[1] : noise(x / 3 | 0, y / 3 | 0, 5) === 0 ? FIRE[2] : STEEL[4]));
const whole = [0, 0, 16, 16], lean = {origin: [8, 8, 9], axis: 'x', angle: 22.5};
for (const lit of [false, true]) json('assets/smartcraft/models/block/smart_terminal' + (lit ? '_lit' : ''), {parent: 'minecraft:block/block', textures: {particle: METAL, metal: METAL, screen: B + 'smart_terminal_' + (lit ? 'open' : 'locked'), keys: B + 'smart_terminal_keys'},
    elements: [cube([3, 0, 4], [13, 2, 13], 'metal'), cube([6, 2, 7], [10, 6, 11], 'metal'), cube([2, 5, 2], [14, 6.5, 9], 'metal', {up: 'keys', uv: {up: whole}}), cube([2, 6, 9], [14, 15, 10.5], 'metal', {north: 'screen', uv: {north: whole}, rotation: lean})]});
json('assets/smartcraft/blockstates/smart_terminal', {variants: Object.fromEntries(['north', 'east', 'south', 'west'].flatMap((side, i) => [false, true].map(lit => [`facing=${side},lit=${lit}`, {model: B + 'smart_terminal' + (lit ? '_lit' : ''), ...(i ? {y: i * 90} : {})}])))});
json('assets/smartcraft/models/item/smart_terminal', {parent: B + 'smart_terminal'});
// The sockets: a claw of metal around a core in the colour of the sector.
const COLOURS = ['amber', 'turquoise', 'frost', 'toxic', 'ember', 'violet', 'night'], core = [5, 4, 5], variants = {};
png('block/smart_socket_empty', 16, 16, (x, y) => (x + y) % 5 === 0 ? STEEL[2] : STEEL[noise(x, y, 2)]);
COLOURS.forEach((name, i) => { for (const lit of [false, true]) {
    const id = `smart_socket_${i + 1}${lit ? '_lit' : ''}`;
    const claw = (x, z) => cube([x, 2, z], [x + 2, 11, z + 2], 'metal');
    json('assets/smartcraft/models/block/' + id, {parent: 'minecraft:block/block', textures: {particle: METAL, metal: METAL, stone: `${B}smart_${name}_stone`, core: lit ? `${B}relief/smart_${name}_resonator` : B + 'smart_socket_empty'},
        elements: [cube([2, 0, 2], [14, 2, 14], 'stone'), cube([4, 2, 4], [12, 3, 12], 'metal'), claw(3, 3), claw(11, 3), claw(3, 11), claw(11, 11), ...(lit ? [cube(core, [11, 11, 11], 'core', {rotation: {origin: [8, 8, 8], axis: 'y', angle: 45}})] : [cube([6, 3, 6], [10, 4, 10], 'core')])]});
    variants[`lit=${lit},sector=${i + 1}`] = {model: B + id};
} });
json('assets/smartcraft/blockstates/smart_socket', {variants});
json('assets/smartcraft/models/item/smart_socket', {parent: B + 'smart_socket_1_lit'});

// The clear glass: only a faint glint.
png('block/smart_clear_glass', 16, 16, (x, y) => x + y === 9 && x > 3 && x < 6 ? 0x8a2a30 : null);
json('assets/smartcraft/models/block/smart_clear_glass', {parent: 'minecraft:block/cube_all', render_type: 'minecraft:cutout', textures: {all: B + 'smart_clear_glass'}});
json('assets/smartcraft/blockstates/smart_clear_glass', {variants: {'': {model: B + 'smart_clear_glass'}}});
json('assets/smartcraft/models/item/smart_clear_glass', {parent: B + 'smart_clear_glass'});

// ---- eggs and drops
for (const id of ['sentinel_drone', 'smart_commander']) json(`assets/smartcraft/models/item/${id}_spawn_egg`, {parent: 'minecraft:item/template_spawn_egg'});
const drop = (name, min, max) => ({type: 'minecraft:item', name, functions: [{function: 'minecraft:set_count', count: {type: 'minecraft:uniform', min, max}}, {function: 'minecraft:looting_enchant', count: {min: 0, max: 1}}]});
json('data/smartcraft/loot_tables/entities/sentinel_drone', {type: 'minecraft:entity', pools: [{rolls: 1, entries: [drop('minecraft:redstone', 0, 2)]}, {rolls: 1, entries: [drop('minecraft:iron_nugget', 1, 4)]}]});
json('data/smartcraft/loot_tables/entities/smart_commander', {type: 'minecraft:entity', pools: [{rolls: 1, entries: [drop('smartcraft:darkgonita_lingote', 4, 8)]}, {rolls: 1, entries: [drop('minecraft:diamond', 3, 6)]}, {rolls: 1, entries: [drop('minecraft:netherite_scrap', 1, 2)], conditions: [{condition: 'minecraft:killed_by_player'}]}]});
