// Textures, models, drops and recipe of the Archive of the Offline (Sector VII): the keeper of silence, the tomes, the stars and the shelves.
// Run: node tools/archive-textures.cjs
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
const NIGHT = [0x060a18, 0x0c1530, 0x15244e, 0x1f3670, 0x2e4c96, 0x4a6cbc], GOLD = [0x7a4c04, 0xc08a12, 0xeebb30, 0xffdc70, 0xfff6cc], WOOD = [0x1e130b, 0x2c1c10, 0x3d2817, 0x4f361f], PAGE = [0xb9ab88, 0xd8cba6, 0xece2c4, 0xf8f2de];

// ---- the keeper of silence
const BOXES = {robe: [0, 32, 10, 20, 8], body: [0, 16, 9, 11, 5], mantle: [28, 16, 12, 4, 7], head: [0, 0, 8, 8, 8], hood: [32, 0, 8, 8, 8], arm: [36, 27, 4, 15, 4], candle: [52, 27, 2, 6, 2], flame: [52, 35, 1, 3, 1], book: [36, 48, 8, 2, 10]};
function faces([u, v, w, h, d]) { return {top: [u + d, v, w, d], bottom: [u + d + w, v, w, d], right: [u, v + d, d, h], front: [u + d, v + d, w, h], left: [u + d + w, v + d, d, h], back: [u + 2 * d + w, v + d, w, h]}; }
const RUNES = ['.#..', '###.', '.#.#', '..#.'];
function fire(part, face, x, y, w, h) {
    const side = face !== 'top' && face !== 'bottom';
    if (part === 'head' && side && (y === 3 || y === 4)) return face === 'front' && y === 4 && (x === 2 || x === 5) ? GOLD[4] : GOLD[y === 3 ? 2 : 1];   // the blindfold
    if (part === 'flame') return GOLD[side ? 4 - y : 4];
    if (part === 'robe' && side && y === h - 3) return GOLD[1];
    if (part === 'robe' && side && y > h - 9 && y < h - 4 && RUNES[y - h + 8][(x + (face === 'front' ? 1 : 0)) % 4] === '#' && x > 0 && x < w - 1 && Math.floor(x / 4) % 2 === 0) return GOLD[2];
    if (part === 'book' && face === 'top' && (x === 1 || x === w - 2 || y === 1 || y === h - 2) && x > 0 && x < w - 1 && y > 0 && y < h - 1) return GOLD[2];
    return null;
}
function cloth(part, face, x, y, w, h) {
    const side = face !== 'top' && face !== 'bottom', edge = Math.min(x, y, w - 1 - x, h - 1 - y), n = noise(x, y, 9);
    if (part === 'head') return face === 'front' && y > 4 ? [0x8d8778, 0xa49d8b, 0x766f62][noise(x, y, 3)] : NIGHT[0];
    if (part === 'hood') { if (face === 'front') return edge === 0 && y < 7 ? NIGHT[4] : null; if (face === 'bottom') return null; return NIGHT[(x % 3 === 1 ? 2 : 3) - (n === 0 ? 1 : 0)]; }
    if (part === 'candle') return PAGE[side ? noise(x, y, 2) + 2 : 3];
    if (part === 'book') return side ? (y === 0 || face === 'left' ? NIGHT[4] : PAGE[1]) : NIGHT[edge === 0 ? 3 : 4];
    if (part === 'mantle') return side && y === h - 1 ? GOLD[1] : NIGHT[(n < 2 ? 3 : 4)];
    if (part === 'arm') { if (y >= h - 2 && side) return y === h - 1 ? 0x766f62 : GOLD[1]; return NIGHT[x % 2 ? 2 : 3]; }
    if (part === 'body') return side && face === 'front' && x === 4 ? GOLD[0] : NIGHT[x % 3 === 1 ? 1 : 2];
    if (part === 'robe' && side && y === h - 1 && (x * 5 + face.length) % 3 === 0) return null;   // worn hem
    return NIGHT[(x % 3 === 1 ? 1 : 2) + (n === 0 ? 1 : 0)];
}
const cells = new Map();
for (const [part, box] of Object.entries(BOXES)) for (const [face, [u, v, w, h]] of Object.entries(faces(box))) for (let y = 0; y < h; y++) for (let x = 0; x < w; x++) {
    const key = (v + y) * 80 + u + x; if (cells.has(key) || u + x >= 80 || v + y >= 64) throw Error('Overlap: ' + part + ' ' + face); cells.set(key, [part, face, x, y, w, h]);
}
png('entity/silent_keeper', 80, 64, (x, y) => { const c = cells.get(y * 80 + x); return c ? fire(...c) ?? cloth(...c) : null; });
png('entity/silent_keeper_glow', 80, 64, (x, y) => { const c = cells.get(y * 80 + x); return c ? fire(...c) : null; });

// ---- shelves: two rows of books, blue with some gold; the secret one has a book all of gold
const BOOKS = [NIGHT[4], NIGHT[3], 0x3a2a6a, NIGHT[5], NIGHT[2], 0x27506e];
function books(secret) {
    return (x, y) => {
        const row = y < 8 ? 0 : 1, k = y % 8;
        if (k === 0) return WOOD[3]; if (x === 0 || x === 15) return k === 7 ? WOOD[1] : WOOD[2]; if (k === 7 && y === 15) return WOOD[2];
        const b = [[1, 1, 2, 3, 3, 4, 4, 5, 6, 6, 7, 8, 8, 9], [1, 2, 2, 3, 4, 4, 5, 5, 6, 7, 7, 8, 9, 9]][row][x - 1] + row * 11, first = x === 1 || [[1, 1, 2, 3, 3, 4, 4, 5, 6, 6, 7, 8, 8, 9], [1, 2, 2, 3, 4, 4, 5, 5, 6, 7, 7, 8, 9, 9]][row][x - 2] + row * 11 !== b;
        if (secret && row === 0 && (b === 4 || b === 5)) return k === 1 ? GOLD[4] : k === 4 ? GOLD[1] : first ? GOLD[2] : GOLD[3];
        const tall = 1 + noise(b, 3, 3) % 2;
        if (k < tall) return WOOD[0];
        const c = BOOKS[noise(b, 11, BOOKS.length)];
        if (k === tall + 1 && noise(b, 5, 2) === 0 || k === 6 && noise(b, 7, 3) === 0) return GOLD[1];
        return first ? c + 0x101010 : c;
    };
}
png('block/smart_archive_shelf', 16, 16, books(false));
png('block/smart_secret_shelf', 16, 16, books(true));
const B = 'smartcraft:block/', TOP = 'minecraft:block/dark_oak_planks';
for (const id of ['smart_archive_shelf', 'smart_secret_shelf']) json(`assets/smartcraft/models/block/${id}`, {parent: 'minecraft:block/cube_column', textures: {end: TOP, side: B + id}});
json('assets/smartcraft/blockstates/smart_archive_shelf', {variants: {'': {model: B + 'smart_archive_shelf'}}});
json('assets/smartcraft/blockstates/smart_sealed_shelf', {variants: {'': {model: B + 'smart_archive_shelf'}}});
json('assets/smartcraft/blockstates/smart_secret_shelf', {variants: {'open=false': {model: B + 'smart_secret_shelf'}, 'open=true': {model: B + 'smart_secret_shelf_open'}}});
json('assets/smartcraft/models/item/smart_archive_shelf', {parent: B + 'smart_archive_shelf'});
json('assets/smartcraft/models/item/smart_sealed_shelf', {parent: B + 'smart_archive_shelf'});
json('assets/smartcraft/models/item/smart_secret_shelf', {parent: B + 'smart_secret_shelf'});
json('data/smartcraft/loot_tables/blocks/smart_archive_shelf', {type: 'minecraft:block', pools: [{rolls: 1, entries: [{type: 'minecraft:item', name: B.replace('block/', '') + 'smart_archive_shelf'}], conditions: [{condition: 'minecraft:survives_explosion'}]}]});
json('data/smartcraft/recipes/smart_archive_shelf', {type: 'minecraft:crafting_shaped', category: 'building', pattern: ['BBB', 'BLB', 'BBB'], key: {B: {item: 'minecraft:bookshelf'}, L: {item: 'minecraft:lapis_lazuli'}}, result: {item: 'smartcraft:smart_archive_shelf', count: 8}});
json('data/minecraft/tags/blocks/enchantment_power_provider', {replace: false, values: ['smartcraft:smart_archive_shelf']});

// ---- the tome on its stand, and the star
png('block/smart_tome_cover', 16, 16, (x, y) => { const e = Math.min(x, y, 15 - x, 15 - y), d = Math.abs(x - 7.5) + Math.abs(y - 7.5); return e === 0 ? GOLD[1] : e === 1 ? NIGHT[2] : d < 2 ? GOLD[3] : d < 5 && d > 3 ? GOLD[2] : noise(x, y, 6) === 0 ? NIGHT[4] : NIGHT[3]; });
const line = (x, y) => y > 1 && y < 14 && y % 2 === 0 && x > 1 && x < 14 && x < 9 + noise(y, 3, 6) && noise(x, y, 6) > 0;
png('block/smart_tome_page', 16, 16, (x, y) => line(x, y) ? GOLD[noise(x, y, 3) ? 1 : 2] : PAGE[noise(x, y, 5) === 0 ? 2 : 3]);
png('block/smart_tome_edge', 16, 16, (x, y) => PAGE[y % 2 + 1]);
png('block/smart_star_on', 16, 16, (x, y) => { const d = Math.abs(x - y) % 7; return d === 0 ? GOLD[4] : d < 3 ? GOLD[3] : GOLD[2]; });
png('block/smart_star_off', 16, 16, (x, y) => { const d = Math.abs(x - y) % 7; return d === 0 ? 0xd2e0ff : d < 3 ? 0x8aa6e0 : NIGHT[5]; });
const SIDES = ['north', 'east', 'south', 'west', 'up', 'down'], METAL = B + 'smart_anchor_metal';
const cube = (from, to, texture, extra) => ({from, to, ...(extra && extra.rotation ? {rotation: extra.rotation} : {}), faces: Object.fromEntries(SIDES.map(side => [side, {texture: '#' + (extra && extra[side] || texture), ...(extra && extra.uv && extra.uv[side] ? {uv: extra.uv[side]} : {})}]))});
const stand = [cube([3, 0, 3], [13, 2, 13], 'metal'), cube([6, 2, 6], [10, 8, 10], 'wood'), cube([2, 8, 3], [14, 9, 13], 'wood')];
const textures = {particle: B + 'smart_tome_cover', metal: METAL, wood: TOP, cover: B + 'smart_tome_cover', page: B + 'smart_tome_page', edge: B + 'smart_tome_edge'}, whole = {up: [0, 0, 16, 16], down: [0, 0, 16, 16]};
json('assets/smartcraft/models/block/smart_tome', {parent: 'minecraft:block/block', textures, elements: [...stand, cube([4, 9, 3.5], [12, 9.8, 12.5], 'cover'), cube([4.4, 9.8, 4], [11.7, 11.6, 12], 'edge'), cube([4, 11.6, 3.5], [12, 12.4, 12.5], 'cover', {uv: whole}), cube([4, 9.8, 3.5], [4.5, 11.6, 12.5], 'cover')]});
json('assets/smartcraft/models/block/smart_tome_open', {parent: 'minecraft:block/block', textures, elements: [...stand, cube([1, 9, 3], [15, 9.8, 13], 'cover'), cube([1.6, 9.8, 3.6], [8, 11, 12.4], 'edge', {up: 'page', uv: whole}), cube([8, 9.8, 3.6], [14.4, 11, 12.4], 'edge', {up: 'page', uv: whole}),
    cube([4, 11, 3.6], [8, 11.7, 12.4], 'edge', {up: 'page', uv: whole}), cube([8, 11, 3.6], [12, 11.7, 12.4], 'edge', {up: 'page', uv: whole})]});
json('assets/smartcraft/blockstates/smart_tome', {variants: {'open=false': {model: B + 'smart_tome'}, 'open=true': {model: B + 'smart_tome_open'}}});
json('assets/smartcraft/models/item/smart_tome', {parent: B + 'smart_tome'});
const turn = (axis, angle) => ({rotation: {origin: [8, 9, 8], axis, angle}});
for (const lit of [false, true]) json(`assets/smartcraft/models/block/smart_star${lit ? '_lit' : ''}`, {parent: 'minecraft:block/block', textures: {particle: METAL, metal: METAL, star: B + (lit ? 'smart_star_on' : 'smart_star_off')},
    elements: [cube([3, 0, 3], [13, 2, 13], 'metal'), cube([6, 2, 6], [10, 3, 10], 'star'), cube([5.5, 6.5, 5.5], [10.5, 11.5, 10.5], 'star', turn('y', 45)), cube([5.5, 6.5, 5.5], [10.5, 11.5, 10.5], 'star', turn('x', 45)), cube([5.5, 6.5, 5.5], [10.5, 11.5, 10.5], 'star', turn('z', 45)),
        cube([7.25, 3.5, 7.25], [8.75, 14.5, 8.75], 'star'), cube([2.5, 8.25, 7.25], [13.5, 9.75, 8.75], 'star'), cube([7.25, 8.25, 2.5], [8.75, 9.75, 13.5], 'star')]});
json('assets/smartcraft/blockstates/smart_star', {variants: {'lit=false': {model: B + 'smart_star'}, 'lit=true': {model: B + 'smart_star_lit'}}});
json('assets/smartcraft/models/item/smart_star', {parent: B + 'smart_star_lit'});
const post = (x, z) => cube([x, 0, z], [x + 1, 16, z + 1], 'wood');
json('assets/smartcraft/models/block/smart_secret_shelf_open', {parent: 'minecraft:block/block', textures: {particle: TOP, wood: TOP}, elements: [post(0, 0), post(15, 0), post(0, 15), post(15, 15)]});
json('assets/smartcraft/models/item/silent_keeper_spawn_egg', {parent: 'minecraft:item/template_spawn_egg'});
json('data/smartcraft/loot_tables/entities/silent_keeper', {type: 'minecraft:entity', pools: [{rolls: 1, entries: [{type: 'minecraft:item', name: 'minecraft:book', functions: [{function: 'minecraft:set_count', count: {type: 'minecraft:uniform', min: 0, max: 2}}, {function: 'minecraft:looting_enchant', count: {type: 'minecraft:uniform', min: 0, max: 1}}]}]},
    {rolls: 1, entries: [{type: 'minecraft:item', name: 'minecraft:echo_shard'}], conditions: [{condition: 'minecraft:killed_by_player'}, {condition: 'minecraft:random_chance_with_looting', chance: 0.2, looting_multiplier: 0.05}]}]});
