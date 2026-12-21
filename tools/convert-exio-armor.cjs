// Rebuild Exio's armor geometry and embedded PNGs from the supplied Blockbench projects.
// Run from the repository root: node tools/convert-exio-armor.cjs
//
// Same full-body rig as Franco's (hips/spine/chest/shoulders/elbows/knees/feet) in its rest pose; `rig` moves every
// group's cubes under the vanilla bone that animates it. Hair, its bow and clip follow the head; choker and back bow the body.
const side = s => ({[`shoulder_${s}`]:`${s}_arm`, [`arm_upper_${s}`]:`${s}_arm`, [`arm_lower_${s}`]:`${s}_arm`, [`hand_${s}`]:`${s}_arm`,
    [`leg_upper_${s}`]:`${s}_leg`, [`leg_lower_${s}`]:`${s}_leg`, [`foot_${s}`]:`${s}_leg`});
require('./armor-converter.cjs').convert({
    source: 'src/main/resources/assets/smartcraft/textures/models/exio',
    output: 'src/main/resources/assets/smartcraft/textures/models/armor',
    java: 'src/main/java/net/smartgo/smartcraft/client/armor/ExioArmorGeometry.java',
    className: 'ExioArmorGeometry',
    script: 'tools/convert-exio-armor.cjs',
    pieces: [['Exio_Cabeza.bbmodel','head','exio_head.png'],['Exio_Pechera.bbmodel','coat','exio_coat.png'],
             ['Exio_Falda.bbmodel','skirt','exio_skirt.png'],['Exio_Calzado.bbmodel','boots','exio_boots.png']],
    rig: {root:'body', hips:'body', spine:'body', chest:'body', skirt:'body', back_bow:'body', choker:'body',
          neck:'head', head:'head', hair:'head', bow_right:'head', skull_clip:'head', ...side('right'), ...side('left')},
});
