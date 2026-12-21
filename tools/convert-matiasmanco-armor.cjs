// Rebuild Matiasmanco's armor geometry and embedded PNGs from the supplied Blockbench projects.
// Run from the repository root: node tools/convert-matiasmanco-armor.cjs
//
// Same full-body rig as Exio's and Franco's, in its rest pose; `rig` moves every group's cubes under the vanilla bone
// that animates it. Hair follows the head; the pants' waist hangs from the body, lifted 2.5 px so the trousers
// reach the waist instead of stopping at the hips (it still meets the trouser legs, which end at the hips).
const side = s => ({[`shoulder_${s}`]:`${s}_arm`, [`arm_upper_${s}`]:`${s}_arm`, [`arm_lower_${s}`]:`${s}_arm`, [`hand_${s}`]:`${s}_arm`,
    [`leg_upper_${s}`]:`${s}_leg`, [`leg_lower_${s}`]:`${s}_leg`, [`foot_${s}`]:`${s}_leg`});
require('./armor-converter.cjs').convert({
    source: 'src/main/resources/assets/smartcraft/textures/models/matiasmanco',
    output: 'src/main/resources/assets/smartcraft/textures/models/armor',
    java: 'src/main/java/net/smartgo/smartcraft/client/armor/MatiasArmorGeometry.java',
    className: 'MatiasArmorGeometry',
    script: 'tools/convert-matiasmanco-armor.cjs',
    pieces: [['MatiasManco_Cabeza.bbmodel','head','matiasmanco_head.png'],['MatiasManco_Pechera.bbmodel','coat','matiasmanco_coat.png'],
             ['MatiasManco_Pantalon.bbmodel','pants','matiasmanco_pants.png'],['MatiasManco_Calzado.bbmodel','boots','matiasmanco_boots.png']],
    lift: {pants_waist: 2.5, belt: 2.5, belt_buckle: 2.5, belt_loop_r: 2.5, belt_loop_l: 2.5},
    rig: {root:'body', hips:'body', spine:'body', chest:'body', waist:'body', neck:'head', head:'head', hair:'head', ...side('right'), ...side('left')},
});
