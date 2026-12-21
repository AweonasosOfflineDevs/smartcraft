// Generates textures/item/malla_frog.png (16x16): the Malla de Frog, a knitted swatch of the same lime cloth as
// CheemsFroger's tunic (palette sampled from textures/models/armor/cheemsfroger_tunic.png), woven as a diamond mesh,
// with one corner folded over and a frayed lower edge. Run: node tools/malla-frog-texture.cjs
const fs = require('fs'), zlib = require('zlib');
const W = 16, H = 16, out = 'src/main/resources/assets/smartcraft/textures/item/malla_frog.png';
const hex = h => [parseInt(h.slice(0, 2), 16), parseInt(h.slice(2, 4), 16), parseInt(h.slice(4, 6), 16), 255];
const BASE = hex('bcdb46'), LIGHT = hex('d2e06b'), PALE = hex('ccdf5b'), RIB = hex('a1ca2a'), MESH = hex('8ebf1a'),
    KNOT = hex('79ac13'), DARK = hex('597d16'), BACK = hex('b3d43a'), CLEAR = [0, 0, 0, 0];
// Hand-drawn map. o outline, k knot/thread (dark mesh), m mesh, b cloth, p sheen, r rib shadow, f flap (back of the
// cloth), l flap light, d fold edge, s shadow under the flap, . clear.
const MAP = [
    '................',
    '..ooooooooo.....',
    '.olpplpplpldo...',
    '.ob mbbmbbmlfdo.',
    '.obkbmkbmkbslfdo',
    '.obmbbmbbmbsffdo',
    '.okbmkbmkbmbssdo',
    '.obmbbmbbmbbmbo.',
    '.obkbmkbmkbmkbo.',
    '.obmbbmbbmbbmbo.',
    '.okbmkbmkbmkbko.',
    '.orbrbrbbrbrbro.',
    '.okokkokkokkooo.',
    '..o.ok..o.k..k..',
    '....k.......k...',
    '................'];
const KEY = {o: DARK, k: KNOT, m: MESH, b: BASE, p: PALE, r: RIB, f: BACK, l: LIGHT, d: DARK, s: hex('8ebf1a'), ' ': BASE, '.': CLEAR};
const outline = MAP.map(row => [...row].map(ch => { if (!(ch in KEY)) throw Error('bad pixel ' + ch); return KEY[ch]; }));
const raw = Buffer.alloc((W * 4 + 1) * H);
for (let y = 0; y < H; y++) for (let x = 0; x < W; x++) outline[y][x].forEach((v, i) => raw[y * (W * 4 + 1) + 1 + x * 4 + i] = v);
const T = Array.from({length: 256}, (_, n) => { let c = n; for (let k = 0; k < 8; k++) c = c & 1 ? 0xedb88320 ^ (c >>> 1) : c >>> 1; return c >>> 0; });
const crc = b => { let c = 0xffffffff; for (const x of b) c = T[(c ^ x) & 255] ^ (c >>> 8); return (c ^ 0xffffffff) >>> 0; };
const chunk = (t, d) => { const l = Buffer.alloc(4); l.writeUInt32BE(d.length); const td = Buffer.concat([Buffer.from(t), d]); const c = Buffer.alloc(4); c.writeUInt32BE(crc(td)); return Buffer.concat([l, td, c]); };
const ihdr = Buffer.alloc(13); ihdr.writeUInt32BE(W, 0); ihdr.writeUInt32BE(H, 4); ihdr[8] = 8; ihdr[9] = 6;
fs.writeFileSync(out, Buffer.concat([Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]), chunk('IHDR', ihdr), chunk('IDAT', zlib.deflateSync(raw)), chunk('IEND', Buffer.alloc(0))]));
console.log('wrote ' + out);
