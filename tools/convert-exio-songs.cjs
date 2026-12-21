// Cut and analyse Exio's challenge songs. Run from the repository root: node tools/convert-exio-songs.cjs
//
// Sources: audio-src/exio/*.ogg (Ogg Vorbis, full songs). No external programs: decoding uses Minecraft's own Vorbis
// decoder (LWJGL stb_vorbis from the Gradle cache, through tools/OggDecode.java) and cutting copies Ogg pages
// (no re-encoding, no quality loss). For each song:
//   1. finds its most intense CLIP-second stretch (the chorus / kiai): highest average loudness;
//   2. estimates the tempo (BPM) and the beat grid there from the onset envelope (energy rises);
//   3. cuts the clip from the first Ogg page after a beat and works out where the first beat falls in the clip;
//   4. writes assets/smartcraft/sounds/exio/exio_song_N.ogg;
// then writes the exio_song_* entries of sounds.json and regenerates ability/ExioSongs.java with the real values.
// The clip ends abruptly, but the game always fades the music out before (3 s challenge + 45 s duel + 2 s fade).
const fs = require('fs');
const os = require('os');
const path = require('path');
const {spawnSync} = require('child_process');

const CLIP = 54;                                     // seconds kept per song (3 s challenge + 45 s duel + fade, margin)
const HOP = 128, WIN = 512;                          // analysis frames (~11.6 ms at 11 kHz)
const SONGS = [                                      // [source file name fragment, name shown in the game]
    ['Imprinting', 'Imprinting'],
    ['My-Sweet-Maiden', 'My Sweet Maiden'],
    ['End-of-a-Dream', 'Re:End of a Dream'],
    ['DJ-MAG', "true DJ MAG top ranker's song"],
    ['BYE-BYE', 'Weekly Shonen BYE-BYE'],
];
const SOURCE = 'audio-src/exio';
const ASSETS = 'src/main/resources/assets/smartcraft';
const JAVA = 'src/main/java/net/smartgo/smartcraft/ability/ExioSongs.java';

// ------------------------------------------------------------------ decoding (Minecraft's stb_vorbis)
function lwjgl() {
    const base = path.join(os.homedir(), '.gradle/caches/modules-2/files-2.1/org.lwjgl');
    const find = (module, file) => {
        const dir = path.join(base, module, '3.3.1');
        for (const hash of fs.existsSync(dir) ? fs.readdirSync(dir) : []) if (fs.existsSync(path.join(dir, hash, file))) return path.join(dir, hash, file);
        throw Error('LWJGL 3.3.1 not found in the Gradle cache (build the mod once): ' + file);
    };
    return [find('lwjgl', 'lwjgl-3.3.1.jar'), find('lwjgl', 'lwjgl-3.3.1-natives-windows.jar'),
            find('lwjgl-stb', 'lwjgl-stb-3.3.1.jar'), find('lwjgl-stb', 'lwjgl-stb-3.3.1-natives-windows.jar')].join(path.delimiter);
}
function decode(file) {
    // Java on Windows mangles non-ASCII arguments: decode an ASCII-named copy.
    const copy = path.join(os.tmpdir(), 'exio-decode.ogg'); fs.copyFileSync(file, copy);
    const out = path.join(os.tmpdir(), 'exio-decode.f32');
    const java = process.env.JAVA_HOME ? path.join(process.env.JAVA_HOME, 'bin', 'java') : 'java';
    const r = spawnSync(java, ['-cp', lwjgl(), 'tools/OggDecode.java', copy, out], {encoding: 'utf8'});
    fs.unlinkSync(copy);
    if (r.status !== 0) throw Error('Decoding failed: ' + (r.stderr || r.error));
    const raw = fs.readFileSync(out); fs.unlinkSync(out);
    const pcm = new ArrayBuffer(raw.length); new Uint8Array(pcm).set(raw);
    return {pcm: new Float32Array(pcm), rate: parseFloat(r.stdout)};
}

// ------------------------------------------------------------------ analysis
/** Loudest CLIP-second window (1 s steps), skipping the first second. */
function loudest(pcm, rate) {
    const sec = [], n = Math.floor(rate);
    for (let s = 0; s + n <= pcm.length; s += n) {
        let e = 0; for (let i = s; i < s + n; i++) e += pcm[i] * pcm[i];
        sec.push(Math.sqrt(e / n));
    }
    let best = 1, bestScore = -1;
    for (let s = 1; s + CLIP <= sec.length; s++) {
        let sum = 0; for (let i = s; i < s + CLIP; i++) sum += sec[i];
        if (sum > bestScore) { bestScore = sum; best = s; }
    }
    return Math.max(0, Math.min(best, sec.length - CLIP));
}
/** Onset envelope: positive change of log energy, frame by frame (mean removed). */
function onsets(pcm, rate, from, seconds) {
    const start = Math.floor(from * rate), end = Math.min(pcm.length, start + Math.floor(seconds * rate));
    const out = [];
    let prev = 0;
    for (let s = start; s + WIN <= end; s += HOP) {
        let e = 1e-9; for (let i = s; i < s + WIN; i++) e += pcm[i] * pcm[i];
        const log = Math.log(e);
        out.push(Math.max(0, log - prev)); prev = log;
    }
    out[0] = 0;
    const mean = out.reduce((a, b) => a + b, 0) / out.length;
    return out.map(v => Math.max(0, v - mean));
}
/** Best phase (in frames) and its score for a beat period (in frames). */
function comb(env, period) {
    let best = 0, bestScore = -1;
    for (let p = 0; p < period; p++) {
        let score = 0, n = 0;
        for (let t = p; t < env.length - 1; t += period) {
            const i = Math.floor(t), f = t - i;
            score += env[i] * (1 - f) + env[i + 1] * f; n++;
        }
        score /= n;
        if (score > bestScore) { bestScore = score; best = p; }
    }
    return {phase: best, score: bestScore};
}
/** Tempo in 100..230 BPM (osu! range) and the time of the first beat (s) in the envelope. */
function tempo(env, rate) {
    const hop = HOP / rate;
    let bestBpm = 0, best = {score: -1};
    for (let bpm = 100; bpm < 210; bpm += .05) {
        const c = comb(env, 60 / bpm / hop);
        if (c.score > best.score) { best = c; bestBpm = bpm; }
    }
    // At half tempo every other beat also fits: if the double tempo fits nearly as well, it is the real one.
    if (bestBpm * 2 < 230) {
        const double = comb(env, 60 / (bestBpm * 2) / hop);
        if (double.score >= best.score * .8) { best = double; bestBpm *= 2; }
    }
    // An onset shows up in the frame that starts (WIN - HOP) samples before it: shift the grid back onto the beat.
    const period = 60 / bestBpm;
    return {bpm: Math.round(bestBpm * 100) / 100, first: (best.phase * hop + (WIN - HOP) / rate) % period};
}

// ------------------------------------------------------------------ cutting Ogg pages (no re-encoding)
const CRC = new Uint32Array(256).map((_, i) => { let r = i << 24; for (let k = 0; k < 8; k++) r = r & 0x80000000 ? (r << 1) ^ 0x04c11db7 : r << 1; return r >>> 0; });
function crc(buf) { let c = 0; for (const b of buf) c = ((c << 8) ^ CRC[((c >>> 24) ^ b) & 255]) >>> 0; return c; }
function pages(buf) {
    const out = [];
    for (let o = 0; o < buf.length;) {
        if (buf.toString('latin1', o, o + 4) !== 'OggS') throw Error('Broken Ogg page at ' + o);
        const segs = buf[o + 26], table = buf.subarray(o + 27, o + 27 + segs);
        const size = 27 + segs + table.reduce((a, b) => a + b, 0);
        out.push({flags: buf[o + 5], granule: buf.readBigInt64LE(o + 6), table, bytes: buf.subarray(o, o + size)});
        o += size;
    }
    return out;
}
function writePage(p, seq, granule, flags) {
    const b = Buffer.from(p.bytes);
    b[5] = flags; b.writeBigInt64LE(granule, 6); b.writeUInt32LE(seq, 18); b.writeUInt32LE(0, 22);
    b.writeUInt32LE(crc(b), 22);
    return b;
}
/**
 * Keeps the 3 Vorbis header packets and the audio pages from the first page starting at or after {@code from}
 * seconds, for {@code seconds}. Returns the file and the real start time of the kept audio.
 */
function cut(buf, sampleRate, from, seconds) {
    const all = pages(buf);
    let packets = 0, headerPages = 0;
    for (const p of all) { headerPages++; packets += p.table.filter(l => l < 255).length; if (packets >= 3) break; }
    const audio = all.slice(headerPages);
    const startSample = BigInt(Math.round(from * sampleRate)), lengthSamples = BigInt(Math.round(seconds * sampleRate));
    let first = -1;
    for (let i = 1; i < audio.length; i++) {
        // A page starts where the previous one ended; it must begin with a whole packet.
        if (audio[i - 1].granule >= startSample && !(audio[i].flags & 1)) { first = i; break; }
    }
    if (first < 0) throw Error('Song too short for the clip');
    const base = audio[first - 1].granule;
    const out = all.slice(0, headerPages).map((p, i) => writePage(p, i, p.granule, p.flags));
    let seq = headerPages;
    for (let i = first; i < audio.length; i++) {
        const p = audio[i], g = p.granule < 0n ? -1n : p.granule - base;
        const last = i === audio.length - 1 || g >= lengthSamples;
        out.push(writePage(p, seq++, g, (p.flags & ~6) | (last ? 4 : 0)));
        if (last) break;
    }
    return {file: Buffer.concat(out), start: Number(base) / sampleRate};
}
function vorbisRate(buf) {
    const i = buf.indexOf(Buffer.from('\x01vorbis', 'latin1'));
    if (i < 0) throw Error('Not Ogg Vorbis (Opus is not supported by Minecraft)');
    return buf.readUInt32LE(i + 12);
}

// ------------------------------------------------------------------ run
fs.mkdirSync(`${ASSETS}/sounds/exio`, {recursive: true});
const results = [];
SONGS.forEach(([fragment, name], index) => {
    const source = fs.readdirSync(SOURCE).find(n => n.includes(fragment) && n.toLowerCase().endsWith('.ogg'));
    if (!source) throw Error(`Missing ${SOURCE}/*${fragment}*.ogg`);
    const id = `exio_song_${index + 1}`, buf = fs.readFileSync(path.join(SOURCE, source));
    const {pcm, rate} = decode(path.join(SOURCE, source));
    const window = loudest(pcm, rate);
    const {bpm, first} = tempo(onsets(pcm, rate, window, CLIP), rate);
    const clip = cut(buf, vorbisRate(buf), window + first, CLIP);
    fs.writeFileSync(`${ASSETS}/sounds/exio/${id}.ogg`, clip.file);
    // First beat inside the clip: the beat grid continued past the (page-aligned) start.
    const period = 60 / bpm, firstBeat = Math.round((((window + first - clip.start) % period) + period) % period * 1000) / 1000;
    results.push({id, name, bpm, firstBeat});
    console.log(`${id}: ${name} | chorus at ${clip.start.toFixed(2)} s | ${bpm} BPM | first beat ${firstBeat} s | ${(clip.file.length / 1024).toFixed(0)} KB`);
});

const soundsFile = `${ASSETS}/sounds.json`;
const sounds = fs.existsSync(soundsFile) ? JSON.parse(fs.readFileSync(soundsFile, 'utf8')) : {};
for (const r of results) sounds[r.id] = {sounds: [{name: `smartcraft:exio/${r.id}`, stream: true}]};
fs.writeFileSync(soundsFile, JSON.stringify(sounds, null, 2) + '\n');

const entries = results.map((r, i) => `            new Song(${JSON.stringify(r.name)}, () -> ModSounds.EXIO_SONGS.get(${i}).get(), ${r.bpm}, ${r.firstBeat})`).join(',\n');
fs.writeFileSync(JAVA, `package net.smartgo.smartcraft.ability;

import java.util.List;
import java.util.function.Supplier;
import net.minecraft.sounds.SoundEvent;
import net.smartgo.smartcraft.sound.ModSounds;

/**
 * Songs of Exio's osu! challenge. Generated by tools/convert-exio-songs.cjs from audio-src/exio: each clip is the
 * song's most intense ${CLIP} s (its chorus); bpm and firstBeat (seconds into the clip) drive the challenge's notes.
 * To change a song: replace its .ogg in audio-src/exio and run the script again.
 */
public final class ExioSongs {
    public record Song(String name, Supplier<SoundEvent> sound, double bpm, double firstBeat) {
        public double beat() { return 60 / bpm; }
    }
    public static final List<Song> ALL = List.of(
${entries});
    private ExioSongs() {}
    public static Song get(int index) { return ALL.get(Math.floorMod(index, ALL.size())); }
}
`);
console.log('Wrote sounds.json and ' + JAVA);
