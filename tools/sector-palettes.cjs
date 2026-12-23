// The coloured stones that line the rooms of the ring's sectors: for each colour, the Smart masonry (polished stone,
// bricks, pavement) and the resonator repainted. Writes textures, models, blockstates, drops and recipes.
// A new colour: add it here and in SectorColour.java, give its names in the lang files and add it to the pickaxe tag.
// Run: node tools/sector-palettes.cjs
const fs = require('fs'), path = require('path'), zlib = require('zlib');
const RES = path.join(__dirname, '..', 'src/main/resources'), ASSETS = RES + '/assets/smartcraft', DATA = RES + '/data/smartcraft';
const COLOURS = {
    amber: {dye: 'orange', stone: ['24140a', '3e2510', '5e3a14', '83531a', 'a87024', 'c98f38', 'e4b45c'], light: ['7a3c04', 'c46a08', 'f09a18', 'ffc548', 'fff0b0']},
    turquoise: {dye: 'cyan', stone: ['07181f', '0c2e3a', '12455e', '1a6084', '2580ac', '42a4cc', '7acae6'], light: ['04485c', '0a86a2', '18c0dc', '66e6f4', 'dafcff']},
    frost: {dye: 'light_blue', stone: ['1a1f30', '2a3450', '3f4d74', '596b9a', '788cba', '9cafd6', 'c9d6f0'], light: ['3a6484', '6a9cc4', '9ccdee', 'cdeaff', 'ffffff']},
    toxic: {dye: 'lime', stone: ['12190c', '22300f', '3a5219', '588024', '7cab32', 'a2d04e', 'cdee82'], light: ['2c6a08', '4fa312', '83d81f', 'b9f75a', 'f2ffcc']},
    // Fire: redder than the hangar's amber. Its dye would be amber's, so it is made with blaze powder.
    ember: {dye: 'orange', with: 'minecraft:blaze_powder', stone: ['1e0b07', '3a1509', '64220d', '953812', 'c25218', 'e4762c', 'f8a654'], light: ['7c1e02', 'c63c04', 'f2640c', 'ff9c3a', 'ffe4b8']},
    // The Rift's own light. Bluer than the masonry outside, which is a reddish purple.
    violet: {dye: 'purple', stone: ['0e0822', '1c1042', '301b6c', '4a2c9c', '6942cc', '8f68ee', 'bda2ff'], light: ['2c0a94', '5a18e4', '8c44ff', 'bb86ff', 'efe2ff']},
    // Night blue with golden light.
    night: {dye: 'blue', stone: ['060a18', '0c1530', '15244e', '1f3670', '2e4c96', '4a6cbc', '8aa6e0'], light: ['7a4c04', 'c08a12', 'eebb30', 'ffdc70', 'fff6cc']},
    // Pure red: brighter and cleaner than the ring's own.
    scarlet: {dye: 'red', stone: ['180406', '300609', '520a0f', '7c1016', 'a8181f', 'd22c30', 'f0686a'], light: ['8c0006', 'd4000c', 'ff1c22', 'ff6a62', 'ffdcd4']}};
// Each source texture's share of the ramp: the giant-block pixel art of the walls needs them clearly apart.
const STONES = {stone: ['smart_polished_stone', .12, .55], bricks: ['smart_ancient_bricks', .22, .72], pavement: ['smart_ancient_pavement', .38, .84]};

function read(file) {
    const b = fs.readFileSync(file), idat = []; let p = 8;
    while (p < b.length) { const l = b.readUInt32BE(p); if (b.toString('latin1', p + 4, p + 8) === 'IDAT') idat.push(b.subarray(p + 8, p + 8 + l)); p += 12 + l; }
    const w = b.readUInt32BE(16), h = b.readUInt32BE(20), n = b[25] === 6 ? 4 : b[25] === 2 ? 3 : 0;
    if (!n || b[24] !== 8) throw Error('Unsupported png: ' + file);
    const raw = zlib.inflateSync(Buffer.concat(idat)), s = w * n, o = Buffer.alloc(h * s);
    for (let y = 0; y < h; y++) for (let i = 0; i < s; i++) {
        const f = raw[y * (s + 1)], a = i >= n ? o[y * s + i - n] : 0, u = y ? o[(y - 1) * s + i] : 0, c = y && i >= n ? o[(y - 1) * s + i - n] : 0, e = a + u - c;
        const A = Math.abs(e - a), B = Math.abs(e - u), C = Math.abs(e - c);
        o[y * s + i] = raw[y * (s + 1) + 1 + i] + [0, a, u, (a + u) >> 1, A <= B && A <= C ? a : B <= C ? u : c][f];
    }
    return {w, h, at: (x, y) => [...o.subarray((y * w + x) * n, (y * w + x) * n + 3)]};
}
const table = Array.from({length: 256}, (_, n) => { for (let k = 0; k < 8; k++) n = n & 1 ? 0xEDB88320 ^ n >>> 1 : n >>> 1; return n >>> 0; });
const crc = b => { let c = ~0; for (const v of b) c = table[(c ^ v) & 255] ^ c >>> 8; return ~c >>> 0; };
const chunk = (type, data) => { const b = Buffer.alloc(12 + data.length); b.writeUInt32BE(data.length); b.write(type, 4, 'latin1'); data.copy(b, 8); b.writeUInt32BE(crc(b.subarray(4, 8 + data.length)), 8 + data.length); return b; };
function write(file, w, h, at) {
    const head = Buffer.alloc(13); head.writeUInt32BE(w); head.writeUInt32BE(h, 4); head.set([8, 2, 0, 0, 0], 8);
    const raw = Buffer.alloc(h * (w * 3 + 1));
    for (let y = 0; y < h; y++) for (let x = 0; x < w; x++) raw.set(at(x, y), y * (w * 3 + 1) + 1 + x * 3);
    fs.writeFileSync(file, Buffer.concat([Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]), chunk('IHDR', head), chunk('IDAT', zlib.deflateSync(raw, {level: 9})), chunk('IEND', Buffer.alloc(0))]));
}
const rgb = h => [0, 2, 4].map(i => parseInt(h.slice(i, i + 2), 16));
const luma = c => c[0] * .299 + c[1] * .587 + c[2] * .114;
const along = (ramp, t) => { const p = Math.max(0, Math.min(.9999, t)) * (ramp.length - 1), i = Math.floor(p), a = rgb(ramp[i]), b = rgb(ramp[i + 1]); return a.map((v, k) => Math.round(v + (b[k] - v) * (p - i))); };
const json = (file, value) => { fs.mkdirSync(path.dirname(file), {recursive: true}); fs.writeFileSync(file, JSON.stringify(value) + '\n'); };
const item = id => ({item: id});

for (const [name, colour] of Object.entries(COLOURS)) {
    for (const [kind, [source, low, high]] of Object.entries(STONES)) {
        const art = read(`${ASSETS}/textures/block/${source}.png`), all = [];
        for (let y = 0; y < art.h; y++) for (let x = 0; x < art.w; x++) all.push(luma(art.at(x, y)));
        const sorted = [...all].sort((a, b) => a - b), dark = sorted[Math.floor(all.length * .02)], bright = sorted[Math.floor(all.length * .98)];
        write(`${ASSETS}/textures/block/smart_${name}_${kind}.png`, art.w, art.h, (x, y) => along(colour.stone, low + (high - low) * Math.max(0, Math.min(1, (all[y * art.w + x] - dark) / (bright - dark)))));
        json(`${ASSETS}/models/block/smart_${name}_${kind}.json`, {parent: 'minecraft:block/cube_all', textures: {all: `smartcraft:block/smart_${name}_${kind}`}});
    }
    const red = read(`${ASSETS}/textures/block/relief/smart_resonator_red.png`);
    write(`${ASSETS}/textures/block/relief/smart_${name}_resonator.png`, red.w, red.h, (x, y) => { const c = red.at(x, y); return along(colour.light, .42 + (c[1] - 12) / 110 * .5); });
    json(`${ASSETS}/models/block/smart_${name}_resonator.json`, {parent: 'smartcraft:block/smart_resonator', textures: {t1: `smartcraft:block/relief/smart_${name}_resonator`}});
    const from = {stone: 'smart_polished_stone', bricks: 'smart_ancient_bricks', pavement: 'smart_ancient_pavement', resonator: 'smart_resonator'};
    for (const kind of Object.keys(from)) {
        const id = `smart_${name}_${kind}`;
        json(`${ASSETS}/blockstates/${id}.json`, {variants: {'': {model: `smartcraft:block/${id}`}}});
        json(`${ASSETS}/models/item/${id}.json`, {parent: `smartcraft:block/${id}`});
        json(`${DATA}/loot_tables/blocks/${id}.json`, {type: 'minecraft:block', pools: [{rolls: 1, entries: [{type: 'minecraft:item', name: `smartcraft:${id}`}], conditions: [{condition: 'minecraft:survives_explosion'}]}]});
        json(`${DATA}/recipes/${id}.json`, {type: 'minecraft:crafting_shaped', category: 'building', pattern: ['BBB', 'BDB', 'BBB'], key: {B: item(`smartcraft:${from[kind]}`), D: item(colour.with || `minecraft:${colour.dye}_dye`)}, result: {item: `smartcraft:${id}`, count: 8}});
    }
}
