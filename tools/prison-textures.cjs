// Textures of the Prison (Sector III of the Smart Monument): bars, cell door, sealed metal, locks and keys. Run: node tools/prison-textures.cjs
const fs = require('fs'), path = require('path'), zlib = require('zlib');
const OUT = path.join(__dirname, '../src/main/resources/assets/smartcraft/textures');
const table = [...Array(256)].map((_, n) => { let c = n; for (let k = 0; k < 8; k++) c = c & 1 ? 0xedb88320 ^ (c >>> 1) : c >>> 1; return c >>> 0; });
const crc = b => { let c = ~0; for (const x of b) c = table[(c ^ x) & 255] ^ (c >>> 8); return ~c >>> 0; };
const chunk = (type, data) => { const body = Buffer.concat([Buffer.from(type), data]), out = Buffer.alloc(8 + data.length + 4); out.writeUInt32BE(data.length); body.copy(out, 4); out.writeUInt32BE(crc(body), 8 + data.length); return out; };
function png(name, pixel) {   // pixel: a colour, or null for a hole
    const raw = Buffer.alloc(16 * 65), head = Buffer.alloc(13);
    for (let y = 0; y < 16; y++) for (let x = 0; x < 16; x++) { const c = pixel(x, y); if (c == null) continue; for (let i = 0; i < 3; i++) raw[y * 65 + 1 + x * 4 + i] = c >> (16 - i * 8) & 255; raw[y * 65 + 4 + x * 4] = 255; }
    head.writeUInt32BE(16); head.writeUInt32BE(16, 4); head[8] = 8; head[9] = 6;
    fs.writeFileSync(path.join(OUT, name + '.png'), Buffer.concat([Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]), chunk('IHDR', head), chunk('IDAT', zlib.deflateSync(raw)), chunk('IEND', Buffer.alloc(0))]));
}
const noise = (x, y, n) => ((x * 73 ^ y * 151 ^ (x * y + 7) * 31) >>> 0) % n;
const METAL = [0x4a4754, 0x5b5866, 0x6f6b7a, 0x37343f], RUST = 0x5e3338, RED = [0x7a1a28, 0xb32a3a, 0xff5a68];
const metal = (x, y) => noise(x, y, 17) === 0 ? RUST : METAL[noise(x, y, 7) < 2 ? 0 : 1];
png('block/smart_bars', (x, y) => x % 4 === 1 ? METAL[2] : x % 4 === 2 ? METAL[3] : metal(x, y));
png('block/smart_sealed_bars', (x, y) => y % 8 === 3 ? RED[2] : x % 4 === 1 ? RED[1] : x % 4 === 2 ? 0x4d101b : RED[0]);
png('block/smart_sealed_metal', (x, y) => { const e = Math.min(x, y, 15 - x, 15 - y); return e === 0 ? METAL[3] : e === 1 ? METAL[2] : (x === 3 || x === 12) && (y === 3 || y === 12) ? METAL[2] : (x + y) % 8 < 2 && e > 4 ? RED[1] : metal(x, y); });
const door = top => (x, y) => {
    if (x === 0 || x === 15 || top && y <= 1 || !top && y >= 14) return x === 0 || top && y === 0 ? METAL[2] : METAL[0];
    if (!top && y >= 9 || top && y === 13) return (x === 3 || x === 12) && y === 11 ? METAL[2] : y === 9 || y === 13 ? METAL[3] : metal(x, y);
    if (!top && x >= 11 && x <= 13 && y >= 1 && y <= 5) return x === 12 && y === 3 ? RED[2] : METAL[2];
    return x % 4 === 2 ? METAL[2] : x % 4 === 3 ? METAL[3] : null;
};
png('block/smart_cell_door_top', door(true)); png('block/smart_cell_door_bottom', door(false));
png('item/smart_cell_door', (x, y) => { if (x < 4 || x > 11) return null; const e = x === 4 || x === 11 || y === 0 || y === 15 || y === 11; return e ? METAL[1] : y > 11 ? METAL[0] : x === 10 && y === 8 ? RED[2] : x % 2 === 1 ? METAL[2] : null; });
// A lock wears the sign of its key: a sun for the yard, rings for the Pit, an eye for isolation.
const KEYS = [['yard', [0xffb648, 0xc97a1f, 0x7a4510]], ['pit', [0xff5a68, 0xb32a3a, 0x64121f]], ['isolation', [0xb98cff, 0x7a4fd0, 0x43277c]]];
const sign = [(x, y) => { const d = Math.hypot(x, y); return d < 1.8 || d < 4.6 && (Math.abs(x) < 0.6 || Math.abs(y) < 0.6 || Math.abs(Math.abs(x) - Math.abs(y)) < 0.4) && d > 2.6; },
    (x, y) => { const d = Math.hypot(x, y); return d < 1 || d > 2 && d < 3 || d > 4 && d < 4.9; }, (x, y) => { const d = Math.hypot(x, y); return d < 1.3 || Math.abs(Math.abs(y) - 3 + Math.abs(x) * 0.55) < 0.6 && Math.abs(x) < 5; }];
KEYS.forEach(([name, tone], i) => {
    for (const open of [false, true]) png(`block/smart_lock_${i}${open ? '_open' : ''}`, (x, y) => {
        const e = Math.min(x, y, 15 - x, 15 - y);
        if (e === 0) return METAL[3]; if (e === 1) return METAL[2];
        if (x >= 7 && x <= 8 && y >= 11 && y <= 13) return open ? 0xfff0ea : 0x0c0a10;
        return sign[i](x - 7.5, y - 6.5) ? open ? tone[0] : tone[2] : open ? 0x2a2433 : 0x1c1823;
    });
    // The key, from the lower left to the upper right, its bow around the same colour.
    png(`item/${name}_key`, (x, y) => {
        const d = Math.hypot(x - 11, y - 4), a = x + y - 15, along = x - y;
        if (d < 4.4) return d < 1.6 ? 0xfff0ea : d < 2.6 ? tone[2] : d < 3.6 ? tone[0] : tone[1];
        if (Math.abs(a) <= 1 && x < 9 && x > 1) return a < 0 ? tone[0] : a === 0 ? tone[1] : tone[2];
        const teeth = [[4, 13], [5, 14], [3, 14], [6, 11], [7, 12], [4, 14]];
        return teeth.some(([tx, ty]) => tx === x && ty === y) && along < 0 ? tone[1] : null;
    });
});
