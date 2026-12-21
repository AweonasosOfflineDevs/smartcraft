// Generates the Sapofuerte chest loot tables (docs/procedural-underground-dungeon.md «Botín»):
//   node tools/sapofuerte-loot.cjs src/main/resources/data/smartcraft/loot_tables/chests/sapofuerte
const fs = require('fs');
const path = require('path');
const out = process.argv[2];
fs.mkdirSync(out, { recursive: true });

const count = (min, max) => (min === max ? [] : [{ function: 'minecraft:set_count', count: { type: 'minecraft:uniform', min, max } }]);
const item = (name, weight, min = 1, max = min, extra = []) => {
  const fns = [...count(min, max), ...extra];
  const e = { type: 'minecraft:item', name, weight };
  if (min === max && min > 1) fns.unshift({ function: 'minecraft:set_count', count: min });
  if (fns.length) e.functions = fns;
  return e;
};
const potion = (id, weight, splash = false) => item(splash ? 'minecraft:splash_potion' : 'minecraft:potion', weight, 1, 1, [{ function: 'minecraft:set_potion', id }]);
const enchanted = (name, weight, min, max, treasure = false) =>
  item(name, weight, 1, 1, [{ function: 'minecraft:enchant_with_levels', levels: { type: 'minecraft:uniform', min, max }, treasure }]);
const book = (weight, min, max, treasure = false) => enchanted('minecraft:book', weight, min, max, treasure);
const pool = (rolls, entries, chance) => {
  const p = { rolls: typeof rolls === 'number' ? rolls : { type: 'minecraft:uniform', min: rolls[0], max: rolls[1] }, entries };
  if (chance !== undefined && chance < 1) p.conditions = [{ condition: 'minecraft:random_chance', chance }];
  return p;
};
// The four character materials (Malla de Frog, Queso Blindado, Pelota 100 FPS, Nota Perfecta): rare, more so higher up.
const materials = (chance) => pool(1, ['malla_frog', 'queso_blindado', 'pelota_100fps', 'nota_perfecta'].map((m) => item('smartcraft:' + m, 1)), chance);
const gear = (names, min, max, chance, treasure = false) => pool(1, names.map(([n, w]) => enchanted(n, w, min, max, treasure)), chance);
const IRON = [['minecraft:iron_sword', 3], ['minecraft:iron_pickaxe', 2], ['minecraft:iron_axe', 2], ['minecraft:iron_helmet', 2],
  ['minecraft:iron_chestplate', 2], ['minecraft:iron_leggings', 2], ['minecraft:iron_boots', 2], ['minecraft:bow', 3], ['minecraft:crossbow', 2]];
const DIAMOND = [['minecraft:diamond_sword', 3], ['minecraft:diamond_pickaxe', 2], ['minecraft:diamond_axe', 2], ['minecraft:diamond_helmet', 2],
  ['minecraft:diamond_chestplate', 2], ['minecraft:diamond_leggings', 2], ['minecraft:diamond_boots', 2], ['minecraft:bow', 2], ['minecraft:crossbow', 2]];

const tables = {
  // Piso 1, Las Ruinas: quiet, supplies for the way down.
  piso_1: [
    pool([4, 7], [
      item('minecraft:bread', 8, 2, 5), item('smartcraft:cooked_cuy', 5, 2, 4), item('minecraft:torch', 7, 6, 16),
      item('minecraft:arrow', 7, 6, 14), item('minecraft:coal', 6, 3, 8), item('minecraft:iron_ingot', 6, 2, 4),
      item('minecraft:gold_ingot', 3, 1, 3), item('minecraft:lapis_lazuli', 3, 4, 9), item('smartcraft:smartgorita_lingote', 4, 1, 3),
      item('minecraft:ender_pearl', 1, 1, 1), potion('minecraft:healing', 2),
    ]),
    gear(IRON, 5, 15, 0.35),
    materials(0.02),
  ],
  piso_1_tesoro: [
    pool([4, 6], [
      item('minecraft:iron_ingot', 6, 3, 6), item('minecraft:gold_ingot', 5, 2, 5), item('smartcraft:smartgorita_lingote', 6, 2, 5),
      item('minecraft:golden_apple', 3, 1, 1), item('minecraft:ender_pearl', 3, 1, 3), item('minecraft:diamond', 2, 1, 2),
      book(3, 10, 20), item('smartcraft:aweonanium', 1, 1, 1), potion('minecraft:healing', 3), potion('minecraft:regeneration', 2),
    ]),
    gear(IRON, 10, 20, 0.6),
    materials(0.035),
  ],
  // Piso 2: the first maze; Alanreyes starts hunting.
  piso_2: [
    pool([5, 8], [
      item('smartcraft:cooked_cuy', 6, 2, 5), item('minecraft:baked_potato', 5, 3, 6), item('minecraft:golden_carrot', 3, 2, 4),
      item('minecraft:torch', 5, 8, 16), item('minecraft:arrow', 6, 8, 16), item('minecraft:iron_ingot', 7, 3, 6),
      item('minecraft:gold_ingot', 5, 2, 5), item('minecraft:redstone', 3, 4, 10), item('minecraft:lapis_lazuli', 3, 4, 10),
      item('smartcraft:smartgorita_lingote', 6, 2, 4), item('minecraft:ender_pearl', 2, 1, 2), item('minecraft:diamond', 1, 1, 1),
      potion('minecraft:healing', 3), potion('minecraft:swiftness', 2),
    ]),
    gear(IRON, 10, 20, 0.5),
    materials(0.03),
  ],
  piso_2_tesoro: [
    pool([5, 7], [
      item('minecraft:diamond', 5, 1, 3), item('minecraft:golden_apple', 4, 1, 2), item('smartcraft:smartgorita_lingote', 6, 3, 6),
      item('minecraft:gold_ingot', 4, 3, 6), item('minecraft:ender_pearl', 3, 2, 4), item('smartcraft:aweonanium', 2, 1, 2),
      item('smartcraft:smartcore', 1, 1, 1), book(4, 15, 25), potion('minecraft:strong_healing', 3), potion('minecraft:long_regeneration', 2),
    ]),
    gear(DIAMOND, 10, 20, 0.5),
    materials(0.05),
  ],
  // Piso 3, Las Trampas: potions to survive them.
  piso_3: [
    pool([5, 8], [
      item('minecraft:golden_carrot', 5, 2, 5), item('smartcraft:cooked_cuy', 4, 3, 6), item('minecraft:spectral_arrow', 4, 6, 14),
      item('minecraft:iron_ingot', 6, 4, 8), item('minecraft:gold_ingot', 5, 3, 6), item('smartcraft:smartgorita_lingote', 6, 3, 5),
      item('minecraft:diamond', 3, 1, 2), item('minecraft:ender_pearl', 3, 2, 4), item('smartcraft:aweonanium', 1, 1, 1),
      item('minecraft:golden_apple', 2, 1, 1), potion('minecraft:strong_healing', 3), potion('minecraft:slow_falling', 3),
      potion('minecraft:fire_resistance', 2), potion('minecraft:strong_healing', 2, true),
    ]),
    gear(DIAMOND, 15, 25, 0.5),
    materials(0.04),
  ],
  piso_3_tesoro: [
    pool([5, 7], [
      item('minecraft:diamond', 6, 2, 4), item('minecraft:golden_apple', 4, 1, 2), item('minecraft:enchanted_golden_apple', 1, 1, 1),
      item('smartcraft:smartgorita_lingote', 5, 4, 7), item('smartcraft:aweonanium', 3, 1, 3), item('smartcraft:darkgonita_lingote', 2, 1, 2),
      item('smartcraft:smartcore', 2, 1, 1), book(4, 20, 30), item('minecraft:experience_bottle', 3, 4, 10),
      potion('minecraft:long_regeneration', 3), potion('minecraft:strong_strength', 2),
    ]),
    gear(DIAMOND, 20, 30, 0.8),
    materials(0.06),
  ],
  // Piso 4: Alanreyes' true form; richer, darker.
  piso_4: [
    pool([6, 9], [
      item('minecraft:golden_carrot', 5, 3, 6), item('minecraft:diamond', 5, 1, 3), item('minecraft:emerald', 3, 2, 5),
      item('smartcraft:smartgorita_lingote', 6, 4, 8), item('smartcraft:aweonanium', 3, 1, 2), item('smartcraft:darkgonita_bruto', 3, 1, 3),
      item('minecraft:ender_pearl', 3, 2, 4), item('minecraft:golden_apple', 3, 1, 2), book(3, 20, 30),
      item('minecraft:experience_bottle', 3, 5, 12), potion('minecraft:strong_healing', 3), potion('minecraft:long_regeneration', 2),
      potion('minecraft:strong_strength', 2),
    ]),
    gear(DIAMOND, 20, 30, 0.6),
    materials(0.06),
  ],
  piso_4_tesoro: [
    pool([6, 8], [
      item('minecraft:diamond', 6, 3, 6), item('minecraft:netherite_scrap', 2, 1, 2), item('minecraft:golden_apple', 4, 2, 3),
      item('minecraft:enchanted_golden_apple', 1, 1, 1), item('minecraft:totem_of_undying', 1, 1, 1),
      item('smartcraft:aweonanium', 4, 2, 4), item('smartcraft:darkgonita_lingote', 3, 2, 3), item('smartcraft:smartcore', 3, 1, 1),
      item('smartcraft:unstable_smartcore', 1, 1, 1), book(4, 25, 30, true), item('minecraft:experience_bottle', 3, 8, 16),
    ]),
    gear(DIAMOND, 25, 30, 1, true),
    materials(0.08),
  ],
  // Piso 3's puzzles, the Foso, the piston bridge and the pedestal lure.
  gran_premio: [
    pool([5, 7], [
      item('minecraft:diamond', 6, 3, 5), item('minecraft:netherite_scrap', 3, 1, 2), item('minecraft:enchanted_golden_apple', 1, 1, 1),
      item('minecraft:totem_of_undying', 1, 1, 1), item('minecraft:golden_apple', 4, 2, 3), item('smartcraft:aweonanium', 4, 2, 4),
      item('smartcraft:darkgonita_lingote', 3, 1, 3), item('smartcraft:smartcore', 3, 1, 1), item('smartcraft:unstable_smartcore', 1, 1, 1),
      book(3, 25, 30, true),
    ]),
    gear(DIAMOND, 25, 30, 1, true),
    materials(0.1),
  ],
  // The throne room, after (or before) Alanreyes, rey de la Sapofuerte.
  trono: [
    pool([6, 8], [
      item('minecraft:diamond', 6, 4, 8), item('minecraft:netherite_scrap', 4, 2, 4), item('minecraft:netherite_ingot', 1, 1, 1),
      item('minecraft:enchanted_golden_apple', 2, 1, 1), item('minecraft:totem_of_undying', 2, 1, 1),
      item('smartcraft:aweonanium', 5, 3, 6), item('smartcraft:darkgonita_lingote', 4, 2, 4), item('smartcraft:smartcore', 3, 1, 2),
      item('smartcraft:unstable_smartcore', 2, 1, 1), book(3, 30, 30, true),
    ]),
    gear(DIAMOND, 30, 30, 1, true),
    materials(0.11),
  ],
};

for (const [name, pools] of Object.entries(tables)) {
  fs.writeFileSync(path.join(out, name + '.json'), JSON.stringify({ type: 'minecraft:chest', pools }, null, 2) + '\n');
}
console.log(Object.keys(tables).join(' '));
