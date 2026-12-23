// Textures, models and drops of the hangar's mission (Sector I): the pressure gauge, the turning wires and the siege walker's drops.
// Run: node tools/launch-textures.cjs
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
const frame = (x, y) => { const e = Math.min(x, y, 15 - x, 15 - y); return e === 0 ? STEEL[x === 0 || y === 0 ? 4 : 1] : e === 1 ? STEEL[3] : null; };
const B = 'smartcraft:block/', AMBER = [0x2a1604, 0x5a2e08, 0xc86a10, 0xffa62a, 0xffe6b0], GREEN = [0x06200c, 0x0e4a1c, 0x1f9a3a, 0x4cf070, 0xd8ffe0];

// The gauge: a tall mark, green where the needle has to be stopped.
const variants = {};
for (const good of [false, true]) for (const lit of [false, true]) {
    const id = 'smart_gauge' + (good ? '_good' : '') + (lit ? '_lit' : ''), ramp = good ? GREEN : AMBER;
    png('block/' + id, 16, 16, (x, y) => frame(x, y) ?? (x > 4 && x < 11 && y > 2 && y < 13 ? ramp[lit ? x > 6 && x < 9 && y > 4 && y < 11 ? 4 : 3 : x === 5 || y === 3 ? 1 : 2] : x > 3 && x < 12 && y > 1 && y < 14 && lit ? ramp[2] : STEEL[y % 4 === 1 ? 2 : noise(x, y, 4) === 0 ? 0 : 1]));
    json('assets/smartcraft/models/block/' + id, {parent: 'minecraft:block/cube_all', textures: {all: B + id}});
    variants[`good=${good},lit=${lit}`] = {model: B + id};
}
json('assets/smartcraft/blockstates/smart_gauge', {variants});
json('assets/smartcraft/models/item/smart_gauge', {parent: B + 'smart_gauge_good_lit'});

// The wires: seen from the front; the straight one from left to right, the corner from the top to the right.
const wires = {};
for (const corner of [false, true]) for (const lit of [false, true]) {
    const id = `smart_wire_${corner ? 'corner' : 'straight'}${lit ? '_lit' : ''}`;
    png('block/' + id, 16, 16, (x, y) => {
        const off = !corner ? Math.abs(y - 7.5) : x > 7 && y < 8 ? Math.min(Math.abs(Math.hypot(x - 15.5, y + 0.5) - 8), 9) : 9;   // how far from the middle of the wire
        if (off < 1.1) return AMBER[lit ? 4 : 1];
        if (off < 2.2) return lit ? AMBER[3] : AMBER[0];
        if (off < 3.3) return STEEL[5];
        return frame(x, y) ?? STEEL[noise(x, y, 5) === 0 ? 0 : (x + y) % 8 === 0 ? 2 : 1];
    });
    for (let turn = 0; turn < 4; turn++) {
        const name = id + '_' + turn, face = {texture: '#front', uv: [0, 0, 16, 16], ...(turn ? {rotation: turn * 90} : {})}, side = {texture: '#side'};
        json('assets/smartcraft/models/block/' + name, {parent: 'minecraft:block/block', textures: {particle: B + 'smart_anchor_metal', front: B + id, side: B + 'smart_anchor_metal'}, elements: [{from: [0, 0, 0], to: [16, 16, 16], faces: {north: face, east: side, south: side, west: side, up: side, down: side}}]});
        ['north', 'east', 'south', 'west'].forEach((facing, i) => { wires[`corner=${corner},facing=${facing},lit=${lit},turn=${turn}`] = {model: B + name, ...(i ? {y: i * 90} : {})}; });
    }
}
json('assets/smartcraft/blockstates/smart_wire', {variants: wires});
json('assets/smartcraft/models/item/smart_wire', {parent: B + 'smart_wire_corner_lit_0'});

// ---- egg and drops
json('assets/smartcraft/models/item/siege_walker_spawn_egg', {parent: 'minecraft:item/template_spawn_egg'});
const drop = (name, min, max) => ({type: 'minecraft:item', name, functions: [{function: 'minecraft:set_count', count: {type: 'minecraft:uniform', min, max}}, {function: 'minecraft:looting_enchant', count: {min: 0, max: 1}}]});
json('data/smartcraft/loot_tables/entities/siege_walker', {type: 'minecraft:entity', pools: [{rolls: 1, entries: [drop('minecraft:iron_block', 3, 6)]}, {rolls: 1, entries: [drop('smartcraft:darkgonita_lingote', 3, 6)]}, {rolls: 1, entries: [drop('minecraft:diamond', 2, 4)]}]});
