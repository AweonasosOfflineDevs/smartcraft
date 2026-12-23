// Keeps the first seconds of an Ogg Vorbis song, from its very start. It copies the Ogg pages, so nothing is
// re-encoded and no quality is lost; the game fades the end. Run from the repository root:
//   node tools/cut-song.cjs <song.ogg> <seconds> <name under sounds/>
// La Pulga's: node tools/cut-song.cjs RIN.ogg 20 franco/rin
const fs = require('fs');
const path = require('path');
const [source, seconds, name] = process.argv.slice(2);
if (!name) throw Error('Usage: node tools/cut-song.cjs <song.ogg> <seconds> <name under sounds/>');
const song = fs.readFileSync(source), id = song.indexOf(Buffer.from('\x01vorbis', 'latin1'));
if (id < 0) throw Error('Not Ogg Vorbis (the game plays nothing else)');
const rate = song.readUInt32LE(id + 12);

const TABLE = Array.from({length: 256}, (_, n) => { let r = n << 24; for (let i = 0; i < 8; i++) r = r & 0x80000000 ? r << 1 ^ 0x04C11DB7 : r << 1; return r >>> 0; });
function crc(page) { let c = 0; for (const b of page) c = (c << 8 ^ TABLE[c >>> 24 ^ b]) >>> 0; return c; }

const kept = [];
let time = 0;
for (let at = 0; at < song.length && time < Number(seconds);) {
    if (song.toString('latin1', at, at + 4) !== 'OggS') throw Error('Broken Ogg page at ' + at);
    const segments = song[at + 26];
    let size = 27 + segments;
    for (let i = 0; i < segments; i++) size += song[at + 27 + i];
    kept.push(Buffer.from(song.subarray(at, at + size)));
    const samples = song.readBigInt64LE(at + 6);
    if (samples >= 0n) time = Number(samples) / rate;
    at += size;
}
// The last page kept is marked as the end of the stream.
const last = kept[kept.length - 1];
last[5] |= 4; last.writeUInt32LE(0, 22); last.writeUInt32LE(crc(last), 22);
const file = path.join('src/main/resources/assets/smartcraft/sounds', name + '.ogg');
fs.mkdirSync(path.dirname(file), {recursive: true});
fs.writeFileSync(file, Buffer.concat(kept));
console.log(`${file}: ${time.toFixed(2)} s, ${(fs.statSync(file).size / 1024).toFixed(0)} KB`);
