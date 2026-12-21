// Inventory sprites (16x16) for the character armors, drawn after each piece's Blockbench model and coloured with
// the palettes of textures/models/armor/*.png. Run: node tools/armor-item-sprites.cjs
// Writes textures/item/<item>.png and points models/item/<item>.json at it.
const fs = require('fs');
const path = require('path');
const zlib = require('zlib');

const ROOT = path.join(__dirname, '..', 'src', 'main', 'resources', 'assets', 'smartcraft');

function png(file, rows, palette) {
    const W = 16, H = 16;
    if (rows.length !== H) throw new Error(file + ': ' + rows.length + ' rows');
    const raw = Buffer.alloc((W * 4 + 1) * H);
    rows.forEach((row, y) => {
        if (row.length !== W) throw new Error(file + ' row ' + y + ' is ' + row.length + ' wide: ' + row);
        raw[y * (W * 4 + 1)] = 0;
        [...row].forEach((ch, x) => {
            const o = y * (W * 4 + 1) + 1 + x * 4;
            if (ch === '.') return;
            const hex = palette[ch];
            if (!hex) throw new Error(file + ': no colour for ' + ch);
            raw[o] = parseInt(hex.slice(0, 2), 16); raw[o + 1] = parseInt(hex.slice(2, 4), 16);
            raw[o + 2] = parseInt(hex.slice(4, 6), 16); raw[o + 3] = 255;
        });
    });
    const crcTable = Array.from({ length: 256 }, (_, n) => { let c = n; for (let k = 0; k < 8; k++) c = c & 1 ? 0xedb88320 ^ (c >>> 1) : c >>> 1; return c >>> 0; });
    const crc = b => { let c = 0xffffffff; for (const x of b) c = crcTable[(c ^ x) & 255] ^ (c >>> 8); return (c ^ 0xffffffff) >>> 0; };
    const chunk = (type, data) => { const len = Buffer.alloc(4); len.writeUInt32BE(data.length); const td = Buffer.concat([Buffer.from(type), data]); const c = Buffer.alloc(4); c.writeUInt32BE(crc(td)); return Buffer.concat([len, td, c]); };
    const ihdr = Buffer.alloc(13); ihdr.writeUInt32BE(W, 0); ihdr.writeUInt32BE(H, 4); ihdr[8] = 8; ihdr[9] = 6;
    fs.writeFileSync(file, Buffer.concat([Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]), chunk('IHDR', ihdr), chunk('IDAT', zlib.deflateSync(raw)), chunk('IEND', Buffer.alloc(0))]));
}

// --- palettes -------------------------------------------------------------------------------------------------
const LIME = { o: '2c4a08', d: '487010', e: '609008', m: '88b818', l: 'b0d038', h: 'c8d858', w: 'e0ec80' };
const CHARCOAL = { k: '101818', a: '202830', b: '303038', c: '485060', g: '384048' };

const SPRITES = {
    // CheemsFroger: lime wizard hat leaning back, wide brim and band.
    cheemsfroger_hat: [{ ...LIME }, [
        '................',
        '..........oo....',
        '.........ohmo...',
        '........ohlmo...',
        '........ohlmo...',
        '.......ohllmo...',
        '.......ohllmmo..',
        '......ohlllmmo..',
        '......ohlllmmo..',
        '.....ohllllmmeo.',
        '....oddddddddddo',
        '....oeeeeeeeeeeo',
        '.oohllllllllmmmo',
        'ohhlllllllllmmmo',
        '.ooeeeeeeeeeeoo.',
        '...oooooooooo...',
    ]],
    // CheemsFroger: long lime robe, dark collar, sleeves and the hem flaps (faldones).
    cheemsfroger_robe: [{ ...LIME }, [
        '................',
        '..oooo....oooo..',
        '.ohllloddolllmo.',
        'ohllllleellllmmo',
        'ohlllllmllllllmo',
        'ohllolllmllllmmo',
        'oeeoohllmlllmooo',
        '.oo.ohllmlllmo..',
        '....ohllmlllmo..',
        '....odddddddeo..',
        '...ohllllmllllo.',
        '...ohllllmlllmo.',
        '..ohllllomlllmmo',
        '..ohlllloomllmmo',
        '..oeeeeo.oeeeeo.',
        '...oooo...oooo..',
    ]],
    // CheemsFroger: charcoal trousers with a dark lime waist.
    cheemsfroger_trousers: [{ ...CHARCOAL, o: '2c4a08', d: '487010', m: '88b818' }, [
        '................',
        '..kkkkkkkkkkkk..',
        '..kddmddddmddk..',
        '..kccbbbbbbbak..',
        '..kcbbbbbbbbak..',
        '..kcbbbkkbbbak..',
        '..kcbbbkkbbbak..',
        '..kcbbak.kcbak..',
        '..kcbbak.kcbak..',
        '..kcbbak.kcbak..',
        '..kcbbak.kcbak..',
        '..kcbbak.kcbak..',
        '..kcbbak.kcbak..',
        '..kgggak.kggak..',
        '..kkkkkk.kkkkk..',
        '................',
    ]],
    // CheemsFroger: charcoal boots with the lime band.
    cheemsfroger_boots: [{ ...CHARCOAL, d: '487010', m: '88b818', l: 'b0d038' }, [
        '................',
        '................',
        '................',
        '................',
        '.kkkkk...kkkkk..',
        '.kcbbk...kcbbk..',
        '.kcbbk...kcbbk..',
        '.kllmk...kllmk..',
        '.kddmk...kddmk..',
        '.kcbbkk..kcbbkk.',
        '.kcbbbak.kcbbbak',
        '.kcbbbak.kcbbbak',
        '.kggggak.kggggak',
        '.kkkkkkk.kkkkkkk',
        '................',
        '................',
    ]],

    // Kannodi: the cream cow head with pink snout, brown ear and yellow ear tag.
    kannodi_head: [{ o: '5a4636', c: 'e8e0d8', s: 'd8c8b0', t: 'c8b898', k: '101010', p: 'b87060', q: 'a86050', r: '7a4030', b: '907860', n: '6c5444', y: 'f0c028', z: 'b88818' }, [
        '................',
        '................',
        '.oooooooooooo...',
        '.occcccccccsoo..',
        '.occcccccccsobn.',
        'yocccccccccsobn.',
        'zokkccccckksoo..',
        'yokkccccckksoo..',
        '.occcccccccso...',
        '.ocppppppppso...',
        '.ocpqqppqqpso...',
        '.ocprqpprqpso...',
        '.osppppppppto...',
        '.ottqqqqqqtto...',
        '..oooooooooo....',
        '................',
    ]],
    // Kannodi: black suit, white shirt, yellow/black tie, white cuffs.
    kannodi_suit: [{ k: '0c0c10', a: '202028', b: '303038', c: '444450', w: 'f0f0e8', v: 'c8c8c0', y: 'f0c028', z: '181818' }, [
        '................',
        '..kkkk....kkkk..',
        '.kcbbbkwwkbbbak.',
        'kcbbbbkwyvkbbbak',
        'kcbbbbbkyzkbbbak',
        'kcbbkbbkzykbkbak',
        'kwwvkkcbkyzbkwwk',
        '.kkk.kcbkzybak..',
        '.....kcbbkkbak..',
        '.....kcbbcbbak..',
        '.....kcbbbbbak..',
        '.....kcbbcbbak..',
        '.....kcbbbbbak..',
        '.....kaaaaaaak..',
        '.....kkkkkkkkk..',
        '................',
    ].map(r => r.slice(0, 16))],
    // Kannodi: black dress trousers with the buttoned waistband.
    kannodi_trousers: [{ k: '0c0c10', a: '1a1a20', b: '282830', c: '3a3a44', g: '7a7a84' }, [
        '................',
        '..kkkkkkkkkkkk..',
        '..kaagaagagaak..',
        '..kcbbbbbbbbak..',
        '..kcbbbbbbbbak..',
        '..kcbbbkkbbbak..',
        '..kcbcak.kbcak..',
        '..kcbcak.kbcak..',
        '..kcbcak.kbcak..',
        '..kcbcak.kbcak..',
        '..kcbcak.kbcak..',
        '..kcbcak.kbcak..',
        '..kcbcak.kbcak..',
        '..kaaaak.kaaak..',
        '..kkkkkk.kkkkk..',
        '................',
    ]],
    // Kannodi: polished black shoes.
    kannodi_shoes: [{ k: '050505', a: '101010', b: '202020', c: '3a3a40', h: '8a8a94' }, [
        '................',
        '................',
        '................',
        '................',
        '................',
        '................',
        '.kkkk....kkkk...',
        '.kcbk....kcbk...',
        '.kcbkk...kcbkk..',
        '.kcbbbkk.kcbbbkk',
        '.khcbbak.khcbbak',
        '.kcbbbak.kcbbbak',
        '.kaaaaak.kaaaaak',
        '.kkkkkkk.kkkkkkk',
        '................',
        '................',
    ]],

    // Franco: pink hair with bangs, black bow and the long braid.
    franco_head: [{ o: '600850', d: 'a03080', m: 'c05898', l: 'd880a0', h: 'f0b0c8', k: '101010', g: '3a3a3a' }, [
        '..........kk.kk.',
        '....oooooookgkk.',
        '...ohhlllllmkk..',
        '..ohllllllllmo..',
        '..ohlllllllmmmo.',
        '..olllmlllmlmmo.',
        '..olmolmlmolmdo.',
        '..omo.omo.odmdo.',
        '..oo...o...odmo.',
        '...........olmo.',
        '..........omldo.',
        '..........olmdo.',
        '..........omldo.',
        '...........okk..',
        '..........kgkk..',
        '...........oo...',
    ]],
    // Franco: River Plate jersey, white with the red sash.
    franco_jersey: [{ k: '303038', w: 'f0f0f0', v: 'd8d8d8', s: 'a8a8b0', r: 'd02028', q: 'a01028', n: '6a0814' }, [
        '................',
        '..kkkk....kkkk..',
        '.kwwwwkrrkwvvsk.',
        'kwrrwwwkkwwwvvsk',
        'krrrwwwwwwwwwvsk',
        'kqrkrrwwwwwwkvsk',
        'kkkkqrrwwwwwkkkk',
        '....kqrrwwwwk...',
        '....kwqrrwwvk...',
        '....kwwqrrwvk...',
        '....kwwwqrrvk...',
        '....kwwwwqrrk...',
        '....kvvvvvqrk...',
        '....kssssssqk...',
        '....kkkkkkkkk...',
        '................',
    ]],
    // Franco: black pleated skirt.
    franco_shorts: [{ k: '08080c', a: '181820', b: '202028', c: '34343e', d: '101016' }, [
        '................',
        '................',
        '................',
        '...kkkkkkkkkk...',
        '...kccccccccak..',
        '...kkkkkkkkkkk..',
        '..kcbdcbdcbdak..',
        '..kcbdcbdcbdak..',
        '.kcbbdcbbdcbdak.',
        '.kcbbdcbbdcbdak.',
        '.kcbbdcbbdcbbdak',
        'kcbbdcbbdcbbdak.',
        'kcbbdcbbdcbbdak.',
        'kaaaaaaaaaaaaak.',
        'kkkkkkkkkkkkkkk.',
        '................',
    ]],
    // Franco: white football boots with black-striped socks and gold studs.
    franco_cleats: [{ k: '202028', o: '8a8a94', w: 'f0f0f0', v: 'd8d8e0', s: 'b8b8c0', b: '181820', y: 'f0c868', z: 'd09028' }, [
        '................',
        '.oooo....oooo...',
        '.owvo....owvo...',
        '.obbo....obbo...',
        '.owvo....owvo...',
        '.obbo....obbo...',
        '.owvo....owvo...',
        '.owvo....owvo...',
        '.owvoo...owvoo..',
        '.owwvvoo.owwvvoo',
        '.owwvvso.owwvvso',
        '.ovvvvso.ovvvvso',
        '.ossssso.ossssso',
        '.kykkykk.kykkykk',
        '..z..z....z..z..',
        '................',
    ]],

    // Exio: long teal hair with the navy bow.
    exio_hood: [{ o: '103868', d: '20a090', m: '38b8a0', l: '50c8a0', h: '80e0c0', k: '101030', n: '283878', b: '7888d0' }, [
        '........kk.kk...',
        '.....ooookbnkk..',
        '....ohhllkkkmo..',
        '...ohllllllllmo.',
        '..ohllllllllmmo.',
        '..ohlllllllmmmdo',
        '..olllmlllmlmmdo',
        '..olmolmlmolmmdo',
        '..olo.omo.olmddo',
        '..olo..o..olmdo.',
        '..olmo....olmdo.',
        '..olmo....omldo.',
        '..omldo...olmdo.',
        '..olmdo...omdo..',
        '...omo.....odo..',
        '....o.......o...',
    ]],
    // Exio: navy coat, light blue cuffs, skull brooch with cyan glow.
    exio_coat: [{ k: '080818', a: '181838', n: '283878', b: '3850a0', l: '7888d0', p: 'a8b0e8', w: 'e8e8f0', g: 'c0c0d0', c: '38e0f8', t: '188880' }, [
        '................',
        '..kkkk....kkkk..',
        '.kbnnnkwwknnnak.',
        'kbnnnnkwkwnnnnak',
        'kbnnnnkgwgknnnak',
        'kbnnknnkcknnknak',
        'kllpknbnkcnnkllk',
        '.kkk.kbnnknnak..',
        '.....kbnnnnnak..',
        '.....kbnnlnnak..',
        '.....kbnnnnnak..',
        '.....kbnnlnnak..',
        '.....kbnnnnnak..',
        '.....kllppplpk..',
        '.....kkkkkkkkk..',
        '................',
    ]],
    // Exio: navy skirt with the light hem and the two cyan eyes.
    exio_pants: [{ k: '080818', a: '181838', n: '283878', b: '3850a0', l: '7888d0', p: 'a8b0e8', c: '38e0f8', t: '188880' }, [
        '................',
        '................',
        '................',
        '...kkkkkkkkkk...',
        '...kbnnnnnnnak..',
        '...kbnnnnnnnak..',
        '..kbnctnnctnnak.',
        '..kbnttnnttnnak.',
        '.kbnnnnnnnnnnak.',
        '.kbnnnnnnnnnnnak',
        '.kbnnnnnnnnnnnak',
        'kllllllllllllllk',
        'kppppppppppppplk',
        'kkkkkkkkkkkkkkkk',
        '................',
        '................',
    ].map(r => r.slice(0, 16))],
    // Exio: navy boots with light blue sole and a cyan gem.
    exio_boots: [{ k: '080818', a: '101028', n: '202850', b: '283878', l: '7888d0', p: 'a8b0e8', c: '38e0f8' }, [
        '................',
        '................',
        '................',
        '.kkkkk...kkkkk..',
        '.kpllk...kpllk..',
        '.kbnnk...kbnnk..',
        '.kbnnk...kbnnk..',
        '.kbcnk...kbcnk..',
        '.kbnnk...kbnnk..',
        '.kbnnkk..kbnnkk.',
        '.kbnnnak.kbnnnak',
        '.kbnnnak.kbnnnak',
        '.kllllpk.kllllpk',
        '.kkkkkkk.kkkkkkk',
        '................',
        '................',
    ]],
};

for (const [item, [palette, rows]] of Object.entries(SPRITES)) {
    png(path.join(ROOT, 'textures', 'item', item + '.png'), rows, palette);
    fs.writeFileSync(path.join(ROOT, 'models', 'item', item + '.json'),
        JSON.stringify({ parent: 'minecraft:item/generated', textures: { layer0: 'smartcraft:item/' + item } }, null, 2) + '\n');
}
console.log('wrote ' + Object.keys(SPRITES).length + ' armor sprites');
