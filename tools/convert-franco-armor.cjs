// Rebuild Franco's armor geometry and embedded PNGs from the supplied Blockbench projects.
// Run from the repository root: node tools/convert-franco-armor.cjs
//
// The jersey, skirt and boots were authored on a full-body rig (hips/spine/chest/shoulders/elbows/knees/feet) in its
// rest pose; `rig` moves every group's cubes under the vanilla bone that animates it. The hair is already head-rooted.
const side = s => ({[`shoulder_${s}`]:`${s}_arm`, [`arm_upper_${s}`]:`${s}_arm`, [`arm_lower_${s}`]:`${s}_arm`, [`hand_${s}`]:`${s}_arm`,
    [`leg_upper_${s}`]:`${s}_leg`, [`leg_lower_${s}`]:`${s}_leg`, [`foot_${s}`]:`${s}_leg`});
require('./armor-converter.cjs').convert({
    source: 'src/main/resources/assets/smartcraft/textures/models/franco',
    output: 'src/main/resources/assets/smartcraft/textures/models/armor',
    java: 'src/main/java/net/smartgo/smartcraft/client/armor/FrancoArmorGeometry.java',
    className: 'FrancoArmorGeometry',
    script: 'tools/convert-franco-armor.cjs',
    pieces: [['Franco100FPS_Cabeza.bbmodel','head','franco_head.png'],['Franco100FPS_Pechera_River.bbmodel','jersey','franco_jersey.png'],
             ['Franco100FPS_Falda.bbmodel','skirt','franco_skirt.png'],['Franco100FPS_Calzado.bbmodel','cleats','franco_cleats.png']],
    rig: {root:'body', hips:'body', spine:'body', chest:'body', skirt:'body', neck:'head', head:'head', ...side('right'), ...side('left')},
});
