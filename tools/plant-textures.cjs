// Textures of the Smart lamp and the Smart valve (Sector II of the Smart Monument). Run: node tools/plant-textures.cjs
const fs = require('fs'), path = require('path'), zlib = require('zlib');
const OUT = path.join(__dirname, '../src/main/resources/assets/smartcraft/textures/block');
const table = [...Array(256)].map((_, n) => { let c = n; for (let k = 0; k < 8; k++) c = c & 1 ? 0xedb88320 ^ (c >>> 1) : c >>> 1; return c >>> 0; });
const crc = b => { let c = ~0; for (const x of b) c = table[(c ^ x) & 255] ^ (c >>> 8); return ~c >>> 0; };
const chunk = (type, data) => { const body = Buffer.concat([Buffer.from(type), data]), out = Buffer.alloc(8 + data.length + 4); out.writeUInt32BE(data.length); body.copy(out, 4); out.writeUInt32BE(crc(body), 8 + data.length); return out; };
function png(name, pixel) {
    const raw = Buffer.alloc(16 * 65), head = Buffer.alloc(13);
    for (let y = 0; y < 16; y++) for (let x = 0; x < 16; x++) { const c = pixel(x, y); for (let i = 0; i < 3; i++) raw[y * 65 + 1 + x * 4 + i] = c >> (16 - i * 8) & 255; raw[y * 65 + 4 + x * 4] = 255; }
    head.writeUInt32BE(16); head.writeUInt32BE(16, 4); head[8] = 8; head[9] = 6;
    fs.writeFileSync(path.join(OUT, name + '.png'), Buffer.concat([Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]), chunk('IHDR', head), chunk('IDAT', zlib.deflateSync(raw)), chunk('IEND', Buffer.alloc(0))]));
}
const noise = (x, y, n) => ((x * 73 ^ y * 151 ^ (x * y + 7) * 31) >>> 0) % n;
// A stone frame with cut corners around four panes; dead they are nearly black, with a last ember in the middle.
const FRAME = [0x3a3044, 0x2c2436, 0x4b4058], DEAD = [0x1c0d16, 0x26101c, 0x32141f], ALIVE = [0xff4a5c, 0xff7280, 0xffb0b4];
const lamp = panes => (x, y) => {
    const edge = Math.min(x, y, 15 - x, 15 - y), cross = x === 7 || x === 8 || y === 7 || y === 8;
    if (edge === 0) return y === 0 || x === 0 ? FRAME[2] : FRAME[1];
    if (edge === 1) return FRAME[noise(x, y, 5) === 0 ? 1 : 0];
    if (edge === 2 && (x === 2 || x === 13) && (y === 2 || y === 13)) return FRAME[2];
    const d = Math.hypot(x - 7.5, y - 7.5);
    if (d < 1.6) return panes === ALIVE ? 0xfff0ea : 0x7a1c2c;
    if (cross) return panes === ALIVE ? ALIVE[0] : FRAME[1];
    return panes[d < 4 ? 2 : noise(x, y, 4) === 0 ? 0 : 1];
};
png('smart_lamp', lamp(DEAD));
png('smart_lamp_on', lamp(ALIVE));
// The wheel's rim: painted metal, worn; lit from within once open.
const rim = colours => (x, y) => { const n = noise(x, y, 11); return y % 8 === 0 ? colours[3] : n < 2 ? colours[2] : n < 6 ? colours[1] : colours[0]; };
png('smart_valve_rim', rim([0xa3202e, 0x8c1a28, 0x5e1420, 0xc9414a]));
png('smart_valve_rim_open', rim([0xff5a68, 0xff7480, 0xe83c50, 0xffc0c0]));
