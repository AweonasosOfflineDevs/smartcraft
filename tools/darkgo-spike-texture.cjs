// Generates textures/entity/darkgo_spike.png (16x32): Darkgo's ground spikes. v=0 is the tip, v=1 the base.
// Run: node tools/darkgo-spike-texture.cjs
const fs = require('fs'), zlib = require('zlib');
const W = 16, H = 32, out = 'src/main/resources/assets/smartcraft/textures/entity/darkgo_spike.png';
let seed = 7; const rnd = () => (seed = (seed * 1103515245 + 12345) & 0x7fffffff) / 0x7fffffff;
const mix = (a, b, k) => a.map((v, i) => Math.round(v + (b[i] - v) * k));
const BASE = [26, 15, 36], BODY = [59, 31, 82], VEIN = [176, 102, 255], HOT = [244, 232, 255];
const px = [];
for (let y = 0; y < H; y++) for (let x = 0; x < W; x++) {
    const v = y / (H - 1);
    let c = mix(BODY, BASE, v);                                 // darker towards the base
    c = mix(c, [0, 0, 0], rnd() * .25);                          // grain
    const vein = Math.abs(Math.sin(x * .9 + y * .35) + Math.sin(x * .4 - y * .6)) < .18;
    if (vein) c = mix(c, VEIN, .75 - v * .35);                   // glowing cracks
    if (x === 0 || x === W - 1) c = mix(c, VEIN, .35);           // lit edges
    if (v < .22) c = mix(c, HOT, (.22 - v) / .22);               // white-hot tip
    px.push(c);
}
const raw = Buffer.alloc((W * 4 + 1) * H);
for (let y = 0; y < H; y++) {
    raw[y * (W * 4 + 1)] = 0;
    for (let x = 0; x < W; x++) { const c = px[y * W + x], o = y * (W * 4 + 1) + 1 + x * 4; raw[o] = c[0]; raw[o + 1] = c[1]; raw[o + 2] = c[2]; raw[o + 3] = 255; }
}
const crcTable = Array.from({length: 256}, (_, n) => { let c = n; for (let k = 0; k < 8; k++) c = c & 1 ? 0xedb88320 ^ (c >>> 1) : c >>> 1; return c >>> 0; });
const crc = b => { let c = 0xffffffff; for (const x of b) c = crcTable[(c ^ x) & 255] ^ (c >>> 8); return (c ^ 0xffffffff) >>> 0; };
const chunk = (type, data) => { const l = Buffer.alloc(4); l.writeUInt32BE(data.length); const td = Buffer.concat([Buffer.from(type), data]); const c = Buffer.alloc(4); c.writeUInt32BE(crc(td)); return Buffer.concat([l, td, c]); };
const ihdr = Buffer.alloc(13); ihdr.writeUInt32BE(W, 0); ihdr.writeUInt32BE(H, 4); ihdr[8] = 8; ihdr[9] = 6;
fs.writeFileSync(out, Buffer.concat([Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]), chunk('IHDR', ihdr), chunk('IDAT', zlib.deflateSync(raw)), chunk('IEND', Buffer.alloc(0))]));
console.log('wrote ' + out);
