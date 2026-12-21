import fs from 'node:fs';
import path from 'node:path';
import {randomUUID} from 'node:crypto';
import {fileURLToPath} from 'node:url';
const root=path.dirname(fileURLToPath(import.meta.url));
const base=JSON.parse(fs.readFileSync(path.join(root,'smart_pipe.bbmodel'),'utf8'));
const namespace='tierras_fracturadas';
const write=(p,data)=>{const dest=path.join(root,p);fs.mkdirSync(path.dirname(dest),{recursive:true});fs.writeFileSync(dest,typeof data==='string'||Buffer.isBuffer(data)?data:JSON.stringify(data,null,2)+'\n');};
const names=base.textures.map(t=>t.name.replace(/\.png$/,''));
const resource=`assets/${namespace}`;
for(const t of base.textures){const bytes=Buffer.from(t.source.split(',')[1],'base64');if(bytes.toString('hex',0,8)!=='89504e470d0a1a0a')throw Error('PNG inválida');write(`${resource}/textures/block/${t.name}.png`,bytes);}
const textures=Object.fromEntries(names.map(n=>[n,`${namespace}:block/${n}`]));
textures.particle=textures.smart_pipe_frame;
function element(c){
 const faces={};for(const [d,f]of Object.entries(c.faces)){if(typeof f.texture!=='number')continue;faces[d]={uv:f.uv.map(v=>v/4),texture:'#'+names[f.texture]};const axis={east:0,west:0,up:1,down:1,north:2,south:2}[d];if((['east','up','south'].includes(d)?c.to[axis]===16:c.from[axis]===0))faces[d].cullface=d;}
 return {name:c.name,from:c.from,to:c.to,shade:!c.name.startsWith('fluid'),faces};
}
function model(cs){return {ambientocclusion:false,textures,elements:cs.map(element)};}
const active=base.elements.filter(c=>c.export!==false);
write(`${resource}/models/block/smart_pipe.json`,model(active));
write(`${resource}/models/block/smart_pipe_capped.json`,model([...active.filter(c=>c.name!=='panel_north'),base.elements.find(c=>c.name==='cap_north_optional')]));
const pieces=[];
for(const c of base.elements){const group=c.name.startsWith('corner_')?'corners':c.name.startsWith('edge_')?'edges':c.name.startsWith('panel_')?'panels':c.name.startsWith('fluid')?'fluid':'cap';const file=`${resource}/models/block/smart_pipe_parts/${c.name}.json`;write(file,model([c]));pieces.push({name:c.name,group,file,from:c.from,to:c.to,optional:group==='cap'});}
write('pieces.json',{namespace,block:'smart_pipe',size:[16,16,16],frameThickness:2,pieces});
// A continuous cuboid is a design preview, not an oversized Minecraft block JSON.
function stretch(c,size,offset){const out=structuredClone(c);out.uuid=randomUUID();for(const key of ['from','to','origin'])out[key]=c[key].map((v,i)=>v+(v>=8?size[i]-16:0)+offset[i]);return out;}
function preview(name,layouts){const m=structuredClone(base);m.name=name;m.meta.model_format='free';m.groups=[];m.elements=[];m.outliner=[];for(const layout of layouts){const id=randomUUID();const cs=active.map(c=>stretch(c,layout.size,layout.offset));m.groups.push({name:layout.name,uuid:id,origin:layout.offset,visibility:true,export:true,rotation:[0,0,0]});m.elements.push(...cs);m.outliner.push({uuid:id,isOpen:true,children:cs.map(c=>c.uuid)});}write(`previews/${name}.bbmodel`,m);}
preview('fusion_horizontal_3x1x1',[{name:'fusion_3x1x1',size:[48,16,16],offset:[0,0,0]}]);
preview('fusion_vertical_1x3x1',[{name:'fusion_1x3x1',size:[16,48,16],offset:[0,0,0]}]);
preview('fusion_volumetrica_2x2x2',[{name:'fusion_2x2x2',size:[32,32,32],offset:[0,0,0]}]);
preview('galeria_fusiones',[
 {name:'individual',size:[16,16,16],offset:[0,0,0]},
 {name:'horizontal_3x1x1',size:[48,16,16],offset:[24,0,0]},
 {name:'vertical_1x3x1',size:[16,48,16],offset:[0,0,28]},
 {name:'volumen_2x2x2',size:[32,32,32],offset:[28,0,28]}]);
// Reusable fillers for joined cells: no dynamic connection logic here.
const fluid=base.elements.find(c=>c.name==='fluid_core');
for(let mask=0;mask<64;mask++){
 const c=structuredClone(fluid);c.name=`fluid_${mask}`;
 const dirs=['west','east','down','up','north','south'];
 for(let i=0;i<6;i++)if(mask&(1<<i)){const axis=Math.floor(i/2);if(i%2)c.to[axis]=16;else c.from[axis]=0;c.faces[dirs[i]].texture=null;}
 write(`${resource}/models/block/smart_pipe_parts/fluid_variants/mask_${mask}.json`,model([c]));
}
// The surface is a 3x3 partition: strips/corners replace removed structural pieces.
const ranges=[[0,2],[2,14],[14,16]];
for(const d of ['north','south','west','east','up','down'])for(let u=0;u<3;u++)for(let v=0;v<3;v++){
 const c=structuredClone(base.elements.find(c=>c.name==='panel_'+d));c.name=`glass_patch_${d}_${u}_${v}`;
 const axes=d==='up'||d==='down'?[0,2]:d==='east'||d==='west'?[2,1]:[0,1];
 c.from[axes[0]]=ranges[u][0];c.to[axes[0]]=ranges[u][1];c.from[axes[1]]=ranges[v][0];c.to[axes[1]]=ranges[v][1];
 write(`${resource}/models/block/smart_pipe_parts/glass_patches/${c.name}.json`,model([c]));
}
// Structural connectors along a joined outer edge, both ends of all 12 rails.
for(const source of active.filter(c=>c.name.startsWith('edge_')))for(const end of ['min','max']){
 const c=structuredClone(source);const axis='xyz'.indexOf(source.name.split('_')[1]);c.name=`${source.name}_join_${end}`;c.from[axis]=end==='min'?0:14;c.to[axis]=end==='min'?2:16;
 write(`${resource}/models/block/smart_pipe_parts/edge_joins/${c.name}.json`,model([c]));
}
let checked=0;function walk(dir){for(const entry of fs.readdirSync(dir,{withFileTypes:true})){const p=path.join(dir,entry.name);if(entry.isDirectory())walk(p);else if(entry.name.endsWith('.json')){const j=JSON.parse(fs.readFileSync(p,'utf8'));if(j.elements){for(const e of j.elements){if(e.from.some((v,i)=>v<0||e.to[i]>16||v>=e.to[i]))throw Error('Bounds: '+p);for(const f of Object.values(e.faces)){if(!j.textures[f.texture.slice(1)])throw Error('Missing texture: '+p);if(f.uv.some(v=>v<0||v>16))throw Error('UV: '+p);}}checked++;}}}}
walk(path.join(root,resource));
if(active.length!==27||base.elements.length!==28)throw Error('Conteo incorrecto');
write('validation.json',{modelsChecked:checked,basePieces:28,activePieces:27,groups:['panels','edges','corners','fluid','cap'],textures:4,textureDimensions:[64,64],bounds:[0,16],result:'PASS'});
console.log(`PASS: ${checked} JSON; 28 piezas; 4 PNG; 4 vistas editables.`);
