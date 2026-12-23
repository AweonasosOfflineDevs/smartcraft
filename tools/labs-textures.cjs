// Textures and models of the Laboratories (Sector IV): the three samples, their racks and the synthesizer. Run: node tools/labs-textures.cjs
const fs = require('fs'), path = require('path'), zlib = require('zlib');
const ASSETS = path.join(__dirname, '../src/main/resources/assets/smartcraft');
const table = [...Array(256)].map((_, n) => { let c = n; for (let k = 0; k < 8; k++) c = c & 1 ? 0xedb88320 ^ (c >>> 1) : c >>> 1; return c >>> 0; });
const crc = b => { let c = ~0; for (const x of b) c = table[(c ^ x) & 255] ^ (c >>> 8); return ~c >>> 0; };
const chunk = (type, data) => { const body = Buffer.concat([Buffer.from(type), data]), out = Buffer.alloc(8 + data.length + 4); out.writeUInt32BE(data.length); body.copy(out, 4); out.writeUInt32BE(crc(body), 8 + data.length); return out; };
function png(name, pixel) {   // pixel gives a colour, or null for nothing
    const raw = Buffer.alloc(16 * 65), head = Buffer.alloc(13);
    for (let y = 0; y < 16; y++) for (let x = 0; x < 16; x++) { const c = pixel(x, y); if (c === null || c === undefined) continue; for (let i = 0; i < 3; i++) raw[y * 65 + 1 + x * 4 + i] = c >> (16 - i * 8) & 255; raw[y * 65 + 4 + x * 4] = 255; }
    head.writeUInt32BE(16); head.writeUInt32BE(16, 4); head[8] = 8; head[9] = 6;
    fs.writeFileSync(`${ASSETS}/textures/${name}.png`, Buffer.concat([Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]), chunk('IHDR', head), chunk('IDAT', zlib.deflateSync(raw)), chunk('IEND', Buffer.alloc(0))]));
}
const json = (file, value) => fs.writeFileSync(`${ASSETS}/${file}.json`, JSON.stringify(value) + '\n');
const noise = (x, y, n) => ((x * 73 ^ y * 151 ^ (x * y + 7) * 31) >>> 0) % n;
// Dark to light: Darkgocum nearly black with a violet gleam, gas yellow green, mutant pink.
const TONES = {gocum: [0x0d0a14, 0x1d1630, 0x3a2b5e, 0x8f78d8], gas: [0x37520c, 0x6d9a14, 0xa9dc2c, 0xeaffa0], mutant: [0x5e0f34, 0xa81f58, 0xe8508c, 0xffc0d8]};
const GLASS = [0x39505a, 0x8fb4bc, 0xe4fbff], CORK = [0x4a3040, 0x755066];
Object.entries(TONES).forEach(([name, tone], i) => {
    // An Erlenmeyer flask, each with something of its own in the liquid.
    png(`item/${name}_sample`, (x, y) => {
        const half = y < 2 ? 2 : y < 7 ? 1.5 : Math.min(6.5, 1.5 + (y - 6) * .72), d = Math.abs(x - 7.5);
        if (y === 0 || y > 14) return y > 14 && d < 6 ? GLASS[0] : null;
        if (y <= 2) return d < 2 ? CORK[y === 1 ? 1 : 0] : null;
        if (d > half + .6) return null;
        if (d > half - .5) return x < 8 ? GLASS[1] : GLASS[0];
        if (y < 8) return x === 7 ? GLASS[2] : GLASS[1];
        if (y === 8) return tone[3];
        const mark = [(x + y * 2) % 7 === 0, noise(x, y, 5) === 0, Math.hypot(x - 8, y - 11.5) < 1.6][i];
        return mark ? tone[3] : d > half - 2 && x > 8 ? tone[0] : noise(x, y, 4) === 0 ? tone[1] : tone[i === 0 ? 1 : 2];
    });
    png(`block/smart_sample_${name}`, (x, y) => noise(x, y, 9) === 0 ? tone[3] : noise(x, y, 4) === 0 ? tone[1] : y < 2 ? tone[3] : tone[i === 0 ? 1 : 2]);
});
const METAL = [0x1c1823, 0x2d2836, 0x443d50, 0x665c76];
png('block/smart_labs_metal', (x, y) => { const e = Math.min(x, y, 15 - x, 15 - y); return e === 0 ? METAL[3] : e === 1 ? METAL[0] : (x === 3 || x === 12) && (y === 3 || y === 12) ? METAL[3] : METAL[noise(x, y, 6) === 0 ? 1 : 2]; });
png('block/smart_labs_glass', (x, y) => { const e = Math.min(x, y, 15 - x, 15 - y); return e === 0 ? GLASS[1] : x + y === 9 || x + y === 10 || x + y === 21 ? GLASS[2] : null; });
png('block/smart_synthesizer_panel', (x, y) => { const e = Math.min(x, y, 15 - x, 15 - y); if (e === 0) return METAL[3]; if (e === 1) return METAL[0]; if (y < 8) return (y % 2 === 0 && x < 4 + noise(1, y, 9)) ? 0x83d81f : 0x10190c; return x % 4 === 3 && y % 3 === 1 ? [0x8f78d8, 0xa9dc2c, 0xe8508c][(x >> 2) % 3] : METAL[1]; });
png('block/smart_synthesizer_mix', (x, y) => { const n = noise(x, y, 7); return n === 0 ? 0xf2ffcc : n < 3 ? 0xb9f75a : n < 5 ? 0x83d81f : 0x4fa312; });

const faces = (texture, sides = {}) => Object.fromEntries(['north', 'east', 'south', 'west', 'up', 'down'].map(side => [side, {texture: '#' + (sides[side] || texture)}]));
const cube = (from, to, texture, sides) => ({from, to, faces: faces(texture, sides)});
Object.keys(TONES).forEach(name => json(`models/block/smart_sample_rack_${name}`, {parent: 'minecraft:block/block', render_type: 'minecraft:cutout', textures: {particle: 'smartcraft:block/smart_labs_metal', metal: 'smartcraft:block/smart_labs_metal', glass: 'smartcraft:block/smart_labs_glass', mix: `smartcraft:block/smart_sample_${name}`},
    elements: [cube([2, 0, 2], [14, 3, 14], 'metal'), cube([3, 3, 3], [13, 13, 13], 'glass'), cube([2, 13, 2], [14, 15, 14], 'metal'),
        ...[[4.5, 4.5], [8.5, 4.5], [4.5, 8.5], [8.5, 8.5]].map(([x, z], i) => cube([x, 3, z], [x + 3, 9 + i % 2 * 2, z + 3], 'mix'))]}));
json('blockstates/smart_sample_rack', {variants: Object.fromEntries(Object.keys(TONES).map((name, i) => [`sample=${i}`, {model: `smartcraft:block/smart_sample_rack_${name}`}]))});
json('models/item/smart_sample_rack', {parent: 'smartcraft:block/smart_sample_rack_gas'});
for (let n = 0; n <= 3; n++) json(`models/block/smart_synthesizer_${n}`, {parent: 'minecraft:block/block', render_type: 'minecraft:cutout', textures: {particle: 'smartcraft:block/smart_labs_metal', metal: 'smartcraft:block/smart_labs_metal', panel: 'smartcraft:block/smart_synthesizer_panel', glass: 'smartcraft:block/smart_labs_glass', mix: 'smartcraft:block/smart_synthesizer_mix'},
    elements: [cube([1, 0, 1], [15, 6, 15], 'metal', {north: 'panel'}), cube([3, 6, 3], [13, 14, 13], 'glass'), cube([2, 14, 2], [14, 16, 14], 'metal'), ...(n ? [cube([4, 6, 4], [12, 6 + n * 2.5, 12], 'mix')] : [])]});
const TURN = {north: 0, east: 90, south: 180, west: 270}, variants = {};
for (const [facing, y] of Object.entries(TURN)) for (let n = 0; n <= 3; n++) variants[`facing=${facing},filled=${n}`] = {model: `smartcraft:block/smart_synthesizer_${n}`, y};
json('blockstates/smart_synthesizer', {variants});
json('models/item/smart_synthesizer', {parent: 'smartcraft:block/smart_synthesizer_2'});
for (const name of Object.keys(TONES)) json(`models/item/${name}_sample`, {parent: 'minecraft:item/generated', textures: {layer0: `smartcraft:item/${name}_sample`}});
