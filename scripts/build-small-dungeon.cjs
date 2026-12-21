const fs = require('fs');
const zlib = require('zlib');
const path = require('path');
function read(file) {
    const b = zlib.gunzipSync(fs.readFileSync(file)); let i = 0;
    const byte = () => b[i++];
    const str = () => { const n=b.readUInt16BE(i); i+=2; const s=b.toString('utf8',i,i+n); i+=n; return s; };
    function value(t) {
        let v,n;
        switch(t) {
            case 1: return b.readInt8(i++);
            case 2: v=b.readInt16BE(i);i+=2;return v;
            case 3: v=b.readInt32BE(i);i+=4;return v;
            case 4: v=b.readBigInt64BE(i);i+=8;return v;
            case 5: v=b.readFloatBE(i);i+=4;return v;
            case 6: v=b.readDoubleBE(i);i+=8;return v;
            case 7: n=value(3);v=b.subarray(i,i+n);i+=n;return v;
            case 8: return str();
            case 9: const type=byte();n=value(3);return {type,items:Array.from({length:n},()=>value(type))};
            case 10: v={};while((t=byte())!==0){const k=str();v[k]={t,v:value(t)};}return v;
            case 11: n=value(3);return Array.from({length:n},()=>value(3));
            case 12: n=value(3);return Array.from({length:n},()=>value(4));
            default: throw Error('NBT type '+t);
        }
    }
    const t=byte();str();return value(t);
}
const source = 'run/saves/New World (34)/generated/smartcraft/structures';
if(process.argv.includes('--inspect')) {
    for(const name of ['dungeon1','dungeon2']) {
        const a=read(path.join(source,name+'.nbt')),palette=a.palette.v.items;
        const blocks=new Map(a.blocks.v.items.map(e=>[e.pos.v.items.join(','),palette[e.state.v].Name.v]));
        console.log(name,a.size.v.items);
        for(let y=0;y<a.size.v.items[1];y++) {
            console.log('Y='+y);
            for(let z=0;z<9;z++) {let line='';for(let x=0;x<9;x++){let id=blocks.get([x,y,z].join(','))||'';line+=id==='minecraft:air'?' ':id.includes('stairs')?'S':id.includes('slab')?'_':id.includes('lantern')?'L':id.includes('chain')?'|':id?'#':'?';}console.log(line);}
        }
    }
    process.exit(0);
}

function encode(root) {
    const chunks=[];
    const number=(size,method,v)=>{let b=Buffer.alloc(size);b[method](v);chunks.push(b);};
    const str=s=>{const b=Buffer.from(s);number(2,'writeUInt16BE',b.length);chunks.push(b);};
    function value(t,v){switch(t){
        case 1:number(1,'writeInt8',v);break;
        case 2:number(2,'writeInt16BE',v);break;
        case 3:number(4,'writeInt32BE',v);break;
        case 4:number(8,'writeBigInt64BE',BigInt(v));break;
        case 5:number(4,'writeFloatBE',v);break;
        case 6:number(8,'writeDoubleBE',v);break;
        case 7:value(3,v.length);chunks.push(Buffer.from(v));break;
        case 8:str(v);break;
        case 9:value(1,v.type);value(3,v.items.length);for(const item of v.items)value(v.type,item);break;
        case 10:for(const [k,e]of Object.entries(v)){value(1,e.t);str(k);value(e.t,e.v);}value(1,0);break;
        case 11:case 12:value(3,v.length);for(const item of v)value(t===11?3:4,item);break;
        default:throw Error('NBT type '+t);
    }}
    value(1,10);str('');value(10,root);return zlib.gzipSync(Buffer.concat(chunks));
}
const tag=(t,v)=>({t,v}),int=v=>tag(3,v),string=v=>tag(8,v),list=(type,items)=>tag(9,{type,items});
const palette=[],paletteIds=new Map(),blocks=new Map();
function state(id,properties){return {Name:string(id),...(properties?{Properties:tag(10,Object.fromEntries(Object.entries(properties).map(([k,v])=>[k,string(v)])))}:{})};}
function put(x,y,z,s,nbt){const key=JSON.stringify(s);if(!paletteIds.has(key)){paletteIds.set(key,palette.length);palette.push(s);}blocks.set([x,y,z].join(','),{pos:list(3,[x,y,z]),state:int(paletteIds.get(key)),...(nbt?{nbt:tag(10,nbt)}:{})});}
const air=state('minecraft:air'),brick=state('smartcraft:smart_ancient_bricks'),polished=state('smartcraft:smart_polished_stone');
const rune=state('smartcraft:smart_rune_bricks'),pillar=state('smartcraft:smart_pillar',{axis:'y'});
function masonry(x,y,z){return (x*17+z*31+y*7)%19===0?state('minecraft:cracked_deepslate_bricks'):brick;}
function room(cx,cz,hx,hz){
    for(let x=cx-hx;x<=cx+hx;x++)for(let z=cz-hz;z<=cz+hz;z++)for(let y=1;y<=8;y++){
        const edge=x===cx-hx||x===cx+hx||z===cz-hz||z===cz+hz;
        put(x,y,z,y===1?((x+z)%5===0?polished:brick):y===8||edge?masonry(x,y,z):air);
    }
    for(const x of [cx-hx+1,cx+hx-1])for(const z of [cz-hz+1,cz+hz-1]){
        for(let y=2;y<=6;y++)put(x,y,z,pillar);
        put(x,7,z,polished);
    }
    for(const x of [cx-2,cx+2]){
        put(x,7,cz,state('minecraft:chain',{axis:'y',waterlogged:'false'}));
        put(x,6,cz,state('minecraft:lantern',{hanging:'true',waterlogged:'false'}));
    }
}
function hall(x1,z1,x2,z2){
    if(x1!==x2&&z1!==z2)throw Error('Hall must be straight');
    const alongX=z1===z2;
    for(let i=Math.min(alongX?x1:z1,alongX?x2:z2);i<=Math.max(alongX?x1:z1,alongX?x2:z2);i++){
        for(let w=-2;w<=2;w++)for(let y=1;y<=6;y++){
            const x=alongX?i:x1+w,z=alongX?z1+w:i;
            put(x,y,z,y===1?polished:y===6||Math.abs(w)===2?brick:air);
        }
    }
}
const rooms=[{name:'entrada',x:21,z:33,hx:5,hz:5},{name:'combate',x:8,z:33,hx:5,hz:5},
    {name:'cripta',x:34,z:33,hx:5,hz:5},{name:'almacen',x:8,z:17,hx:5,hz:5},
    {name:'recompensa',x:34,z:17,hx:5,hz:5},{name:'santuario',x:21,z:8,hx:5,hz:5}];
for(const r of rooms)room(r.x,r.z,r.hx,r.hz);
hall(8,33,34,33);hall(8,17,8,33);hall(34,17,34,33);
hall(8,8,8,17);hall(34,8,34,17);hall(8,8,34,8);hall(21,25,21,33);
// Paste original builds unchanged, aligned with the next step in their four-step spiral.
for(const [name,dy]of [['dungeon1',2],['dungeon2',35]]){
    const a=read(path.join(source,name+'.nbt'));
    for(const e of a.blocks.v.items){const [x,y,z]=e.pos.v.items,s=a.palette.v.items[e.state.v];
        if(s.Name.v!=='minecraft:structure_void')put(x+17,y+dy,z+17,s,e.nbt?.v);
    }
}
// Solid landing under the spiral; its south exit meets the dungeon entrance corridor.
for(let x=20;x<=22;x++)for(let z=20;z<=26;z++)put(x,1,z,polished);
for(let x=20;x<=22;x++)for(let z=23;z<=26;z++)for(let y=2;y<=4;y++)put(x,y,z,air);
for(const r of rooms){
    put(r.x,r.name==='santuario'?2:7,r.z-4,rune);
}
// Sarcophagi and storage stay off the central three-wide walking routes.
for(const x of [31,36])for(let z=31;z<=35;z++)put(x,2,z,state('smartcraft:smart_ancient_slab',{type:'bottom',waterlogged:'false'}));
for(const [x,z]of [[5,15],[5,19],[11,15],[11,19]])put(x,2,z,state('minecraft:barrel',{facing:'up',open:'false'}));
const chests=[{x:10,z:35,loot:'common'},{x:36,z:19,loot:'reward'},{x:23,z:6,loot:'improved'}];
for(const c of chests)put(c.x,2,c.z,state('minecraft:chest',{facing:'south',type:'single',waterlogged:'false'}),
    {id:string('minecraft:chest'),LootTable:string('smartcraft:chests/fractured_tower_'+c.loot)});
function spawner(x,z,id){put(x,2,z,state('minecraft:spawner'),{
    id:string('minecraft:mob_spawner'),Delay:tag(2,200),MinSpawnDelay:tag(2,400),MaxSpawnDelay:tag(2,800),
    SpawnCount:tag(2,2),MaxNearbyEntities:tag(2,3),RequiredPlayerRange:tag(2,12),SpawnRange:tag(2,1),
    SpawnData:tag(10,{entity:tag(10,{id:string('minecraft:'+id)}),custom_spawn_rules:tag(10,{
        block_light_limit:tag(10,{min_inclusive:int(0),max_inclusive:int(15)}),
        sky_light_limit:tag(10,{min_inclusive:int(0),max_inclusive:int(15)})})})});}
spawner(11,30,'zombie');spawner(37,30,'skeleton');
const output={DataVersion:int(3465),size:list(3,[43,54,43]),palette:list(10,palette),blocks:list(10,[...blocks.values()]),entities:list(10,[])};
// Check room access on a three-block-high walkable grid. Structures outside these cells remain untouched.
const at=(x,y,z)=>{let b=blocks.get([x,y,z].join(','));return b?palette[b.state.v].Name.v:'missing';};
const walk=(x,z)=>at(x,1,z)!=='missing'&&at(x,1,z)!=='minecraft:air'&&[2,3,4].every(y=>at(x,y,z)==='minecraft:air');
const visited=new Set(),queue=[[21,24]];
for(let i=0;i<queue.length;i++){let [x,z]=queue[i],key=[x,z].join(',');if(visited.has(key)||!walk(x,z))continue;visited.add(key);queue.push([x+1,z],[x-1,z],[x,z+1],[x,z-1]);}
for(const r of rooms)if(!visited.has([r.x,r.z].join(',')))throw Error('Unreachable room: '+r.name);
for(const c of chests)if(![[1,0],[-1,0],[0,1],[0,-1]].some(([dx,dz])=>visited.has([c.x+dx,c.z+dz].join(','))))throw Error('Unreachable chest');
for(const e of blocks.values())if(e.pos.v.items.some((v,i)=>v<0||v>=output.size.v.items[i]))throw Error('Out of bounds');
const dest='src/main/resources/data/smartcraft/structures/small_ruined_dungeon.nbt';
fs.mkdirSync(path.dirname(dest),{recursive:true});fs.writeFileSync(dest,encode(output));
const check=read(dest);
if(check.blocks.v.items.length!==blocks.size)throw Error('NBT roundtrip failed');
console.log(JSON.stringify({output:dest,size:output.size.v.items,blocks:blocks.size,rooms:rooms.length,chests:chests.length,spawners:2,reachableFloorCells:visited.size}));
