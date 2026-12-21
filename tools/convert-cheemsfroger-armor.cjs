// Rebuild faithful Java cube geometry and embedded PNGs from the supplied Blockbench projects.
// Run from the repository root: node tools/convert-cheemsfroger-armor.cjs
require('./armor-converter.cjs').convert({
    source: 'src/main/resources/assets/smartcraft/textures/models/cheemsfroger',
    output: 'src/main/resources/assets/smartcraft/textures/models/armor',
    java: 'src/main/java/net/smartgo/smartcraft/client/armor/CheemsFrogerArmorGeometry.java',
    className: 'CheemsFrogerArmorGeometry',
    script: 'tools/convert-cheemsfroger-armor.cjs',
    pieces: [['CheemsFrogerHat.bbmodel','hat','cheemsfroger_hat.png'],['CheemsFrogerTunic.bbmodel','tunic','cheemsfroger_tunic.png'],
             ['CheemsFrogerLeggings.bbmodel','leggings','cheemsfroger_leggings.png'],['CheemsFrogerBoots.bbmodel','boots','cheemsfroger_boots.png']],
});
