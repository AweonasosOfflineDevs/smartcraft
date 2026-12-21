// Rebuild Kannodi's armor geometry and embedded PNGs from the supplied Blockbench projects.
// Run from the repository root: node tools/convert-kannodi-armor.cjs
//
// Fit overrides (extra inflate, UVs untouched): several pieces were authored flush with the skin, which would
// z-fight with it or hide under the skin's outer layer (inflate 0.25). Layering from inside out:
// skin (0) < skin overlay (0.25) < sleeves/waistband/trousers (~0.3-0.45) < shoes (0.45+, over the trousers).
require('./armor-converter.cjs').convert({
    source: 'src/main/resources/assets/smartcraft/textures/models/kannodi',
    output: 'src/main/resources/assets/smartcraft/textures/models/armor',
    java: 'src/main/java/net/smartgo/smartcraft/client/armor/KannodiArmorGeometry.java',
    className: 'KannodiArmorGeometry',
    script: 'tools/convert-kannodi-armor.cjs',
    pieces: [['KannodiHelmet.bbmodel','helmet','kannodi_helmet.png'],['KannodiSuit.bbmodel','suit','kannodi_suit.png'],
             ['KannodiLeggings.bbmodel','leggings','kannodi_leggings.png'],['KannodiShoes.bbmodel','shoes','kannodi_shoes.png']],
    extraInflate: {
        sleeve_right: .15, sleeve_left: .15, white_cuff_right: .15, white_cuff_left: .15,
        waistband: .35, trousers_right: .3, trousers_left: .3,
        shoe_right: .45, shoe_left: .45, sole_right: .45, sole_left: .45,
    },
});
