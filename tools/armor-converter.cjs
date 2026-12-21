// Shared Blockbench (modded entity, box UV) -> Java LayerDefinition converter for character armor.
// Used by tools/convert-cheemsfroger-armor.cjs and tools/convert-kannodi-armor.cjs.
// The .bbmodel files are the source of truth and are never modified; per-cube fit overrides live in the callers.
const fs = require('fs');
const path = require('path');

const anchors = {head:[0,0,0], hat:[0,0,0], body:[0,0,0], right_arm:[-5,2,0], left_arm:[5,2,0], right_leg:[-1.9,12,0], left_leg:[1.9,12,0]};
const convertPoint = v => [-v[0],24-v[1],v[2]];
const subtract = (a,b) => a.map((v,i)=>v-b[i]);
const f = n => `${Math.abs(n)<1e-8?0:Number(n.toFixed(7))}F`;
const floats = a => a.map(f).join(', ');
const radians = a => [-(a?.[0]||0),-(a?.[1]||0),a?.[2]||0].map(v=>v*Math.PI/180);

/**
 * @param o.source   folder with the .bbmodel files
 * @param o.output   folder for the extracted PNG textures
 * @param o.java     generated Java file
 * @param o.className generated class name
 * @param o.script   generator script, named in the Javadoc
 * @param o.pieces   [[bbmodel file, method name, png file], ...]
 * @param o.extraInflate optional {cubeName: extra inflate} to fit a shell over the skin/other pieces
 * @param o.texture  optional name of the texture to export when the project has several (others are references)
 * @param o.javaPackage optional package of the generated class (default net.smartgo.smartcraft.client.armor)
 * @param o.lift   optional {cubeName: pixels} moving cubes up (fit tweaks that keep the .bbmodel untouched)
 * @param o.rig      optional {rigGroupName: humanoid bone} for projects authored on a full-body rig
 *                   (hips/spine/chest/elbows/knees...): each group's own cubes are moved under that vanilla bone.
 *                   Only allowed when the rig is in its rest pose (no group rotations), so nothing moves.
 */
/** Blockbench position of each humanoid anchor (inverse of convertPoint). */
const bbAnchor = name => [-anchors[name][0], 24-anchors[name][1], anchors[name][2]];
function remapRig(model, rig, file) {
    const groups=new Map(model.groups.map(g=>[g.uuid,g]));
    const perBone=new Map();
    let n=0;
    const walk=node=>{
        const group=groups.get(node.uuid);
        if(!group)return;
        if((group.rotation||[]).some(v=>v))throw Error(file+': rig group '+group.name+' is rotated; pose it at rest before converting');
        const cubes=(node.children||[]).filter(c=>typeof c==='string');
        if(cubes.length){
            const bone=rig[group.name];
            if(!bone)throw Error(file+': no humanoid bone for rig group '+group.name);
            if(!perBone.has(bone))perBone.set(bone,[]);
            perBone.get(bone).push({uuid:'rig-'+(n++),name:group.name,origin:group.origin,rotation:[0,0,0],cubes});
        }
        for(const child of node.children||[])if(typeof child!=='string')walk(child);
    };
    model.outliner.forEach(walk);
    const outliner=[];
    for(const [bone,parts] of perBone){
        const top={uuid:'rig-'+(n++),name:bone,origin:bbAnchor(bone),rotation:[0,0,0]};
        model.groups.push(top,...parts.map(p=>({uuid:p.uuid,name:p.name,origin:p.origin,rotation:p.rotation})));
        outliner.push({uuid:top.uuid,children:parts.map(p=>({uuid:p.uuid,children:p.cubes}))});
    }
    model.outliner=outliner;
    return model;
}
function convert(o) {
    fs.mkdirSync(o.output, {recursive:true});
    fs.mkdirSync(path.dirname(o.java), {recursive:true});
    const extra = o.extraInflate || {};
    const used = new Set();
    const methods = [];
    for (const [file, method, png] of o.pieces) {
        let model = JSON.parse(fs.readFileSync(`${o.source}/${file}`,'utf8'));
        for (const cube of model.elements) {
            const dy = (o.lift || {})[cube.name];
            if (!dy) continue;
            cube.from[1] += dy; cube.to[1] += dy;
            if (cube.origin) cube.origin[1] += dy;
        }
        if (o.rig && !model.outliner.every(node => anchors[model.groups.find(g=>g.uuid===node.uuid)?.name])) model = remapRig(model, o.rig, file);
        const texture=o.texture?model.textures.find(t=>t.name===o.texture):model.textures.length===1?model.textures[0]:null;
        if(model.meta.model_format!=='modded_entity' || !texture) throw Error(file+' must have one modded-entity texture (or name it with o.texture)');
        const bytes=Buffer.from(texture.source.split(',')[1],'base64');
        fs.writeFileSync(`${o.output}/${png}`,bytes);
        const groups=new Map(model.groups.map(g=>[g.uuid,g])), cubes=new Map(model.elements.map(e=>[e.uuid,e]));
        let counter=0, count=0;
        const lines=[`    public static LayerDefinition ${method}() {`, '        MeshDefinition mesh = skeleton();', '        var root = mesh.getRoot();'];
        function visit(node,parent,parentOrigin,top=false) {
            const group=groups.get(node.uuid);
            if(!group || group.export===false)return;
            const variable='group'+counter++;
            const position=subtract(convertPoint(group.origin),parentOrigin);
            lines.push(`        var ${variable} = ${parent}.addOrReplaceChild(${JSON.stringify(top?'imported':group.name)}, CubeListBuilder.create(), PartPose.offsetAndRotation(${floats(position)}, ${floats(radians(group.rotation))}));`);
            for(const child of node.children||[]) {
                if(typeof child!=='string') {visit(child,variable,convertPoint(group.origin));continue;}
                const cube=cubes.get(child);if(!cube || cube.export===false)continue;
                if(cube.type!=='cube' || !cube.box_uv)throw Error('Unsupported cube UV '+cube?.name);
                const uv=cube.uv_offset||[0,0];
                if(!uv.every(Number.isInteger))throw Error('Fractional UV origin needs explicit face geometry: '+cube.name);
                const origin=cube.rotation?.some(v=>v!==0)?cube.origin:group.origin;
                const position=[origin[0]-cube.to[0],origin[1]-cube.to[1],cube.from[2]-origin[2]];
                const size=subtract(cube.to,cube.from);
                const offset=subtract(convertPoint(origin),convertPoint(group.origin));
                const inflate=(cube.inflate||0)+(extra[cube.name]||0);
                if(cube.name in extra)used.add(cube.name);
                lines.push(`        ${variable}.addOrReplaceChild(${JSON.stringify(cube.name)}, CubeListBuilder.create().texOffs(${uv.join(', ')}).mirror(${!!cube.mirror_uv})`);
                lines.push(`                .addBox(${floats(position)}, ${floats(size)}, new CubeDeformation(${f(inflate)})),`);
                lines.push(`                PartPose.offsetAndRotation(${floats(offset)}, ${floats(radians(cube.rotation))}));`);
                count++;
            }
        }
        for(const node of model.outliner){const group=groups.get(node.uuid);if(!anchors[group.name])throw Error('Unknown humanoid bone '+group.name);visit(node,`root.getChild("${group.name}")`,anchors[group.name],true);}
        if(count!==model.elements.filter(e=>e.export!==false).length)throw Error('Unassigned geometry in '+file);
        lines.push(`        return LayerDefinition.create(mesh, ${model.resolution.width}, ${model.resolution.height});`, '    }');
        methods.push(lines.join('\n'));
        console.log(`${file}: ${count} cubes, ${model.groups.length} bones, ${bytes.length} embedded PNG bytes`);
    }
    const unused=Object.keys(extra).filter(n=>!used.has(n));
    if(unused.length)throw Error('Fit overrides for missing cubes: '+unused.join(', '));
    const skeleton=Object.entries(anchors).map(([name,pos])=>`        root.addOrReplaceChild("${name}", CubeListBuilder.create(), PartPose.offset(${floats(pos)}));`).join('\n');
    fs.writeFileSync(o.java,`package ${o.javaPackage||'net.smartgo.smartcraft.client.armor'};

import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.*;

/** Generated by ${o.script}. Keep .bbmodel files as the source of truth.
 * Blockbench to ModelPart: X=-X, Y=24-Y, Z=Z; rotations=(-X,-Y,Z).
 * Imported roots retain their authored pivots as children of the animated humanoid anchors. */
public final class ${o.className} {
    private ${o.className}() {}
    private static MeshDefinition skeleton() {
        MeshDefinition mesh = new MeshDefinition();
        var root = mesh.getRoot();
${skeleton}
        return mesh;
    }
${methods.join('\n\n')}
}
`);
}
module.exports = {convert};
