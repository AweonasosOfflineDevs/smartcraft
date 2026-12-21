package net.smartgo.smartcraft.worldgen;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.BlockState;

/** Dungeon ownership is a sparse 224-block grid. No chunk is requested by generation. */
public final class SmartDungeonGeneration {
    public static final int SPACING=224;
    public static Optional<SmartUndergroundDungeon.Site> site(WorldGenLevel level,int gx,int gz) {
        // Cache by world identity as well as seed: biome/data-pack settings can differ between servers.
        var cache=SmartWorldgenCache.get(WORLDS,level.getLevel(),()->SmartWorldgenCache.bounded(128));
        return SmartWorldgenCache.get(cache,ChunkPos.asLong(gx,gz),()->candidate(level,gx,gz));
    }
    private static final com.google.common.cache.Cache<net.minecraft.server.level.ServerLevel,
            com.google.common.cache.Cache<Long,Optional<SmartUndergroundDungeon.Site>>> WORLDS=
            com.google.common.cache.CacheBuilder.newBuilder().weakKeys().build();
    private static Optional<SmartUndergroundDungeon.Site> candidate(WorldGenLevel level,int gx,int gz) {
        // Same selection sequence as the old small ruin; only every second cell can own a complex.
        var random=RandomSource.create(level.getSeed()^(gx*2)*2349782341L^(gz*2)*918273647L^0x5255494E53L);
        if(random.nextFloat()>0.55F)return Optional.empty();
        // Clamp jitter so opposing 96-block wings retain at least three blocks between shells.
        int x=gx*SPACING+56+Math.max(-14,Math.min(14,random.nextInt(33)-16));
        int z=gz*SPACING+56+Math.max(-14,Math.min(14,random.nextInt(33)-16));
        int roll=random.nextInt(100);if(roll<38||roll>=64)return Optional.empty();
        if(!SmartFracturedTerrain.isFracturedBiome(level,x,z))return Optional.empty();
        int ground=SmartFracturedTerrain.baseHeight(level,x,z);
        if(ground<=SmartFracturedTerrain.DARKGOCUM_LEVEL+2)return Optional.empty();
        // The saved tower is tall. Reject sites whose entrance would intersect an island or its ruins.
        for(int ix=Math.floorDiv(x-64,96);ix<=Math.floorDiv(x+64,96);ix++)
            for(int iz=Math.floorDiv(z-64,96);iz<=Math.floorDiv(z+64,96);iz++)
                for(var island:SmartFracturedIslands.islands(level.getSeed(),ix,iz)){
                    if(Math.abs(island.center().getX()-x)<=island.radius()+6
                            &&Math.abs(island.center().getZ()-z)<=island.radius()+6
                            &&island.center().getY()-island.thickness()-14<=ground+29
                            &&island.center().getY()+45>=ground-24)return Optional.empty();
                }
        long seed=random.nextLong();
        var site=new SmartUndergroundDungeon.Site(new BlockPos(x,ground-24,z),Rotation.values()[Math.floorMod(seed,4)],SmartUndergroundDungeon.layout(seed));
        // Conservative full-footprint roof and biome reservation; uses noise only, never distant chunks.
        int minimumGround=Integer.MAX_VALUE;
        for(int dx=SmartUndergroundDungeon.MAZE_MIN_X;dx<=SmartUndergroundDungeon.MAZE_MIN_X+SmartUndergroundDungeon.MAZE_SPAN;dx+=12)
            for(int dz=SmartUndergroundDungeon.MAZE_MIN_Z;dz<=SmartUndergroundDungeon.MAZE_MIN_Z+SmartUndergroundDungeon.MAZE_SPAN;dz+=12){
                var p=site.world(new BlockPos(dx,0,dz));
                if(!SmartFracturedTerrain.isFracturedBiome(level,p.getX(),p.getZ()))return Optional.empty();
                minimumGround=Math.min(minimumGround,SmartFracturedTerrain.baseHeight(level,p.getX(),p.getZ()));
            }
        // The Ruins sit right at the foot of the tower stair: their roof must already be covered.
        for(int dx=-50;dx<=36;dx+=6)for(int dz=8;dz<=62;dz+=6){
            var p=site.world(new BlockPos(dx,0,dz));
            if(SmartFracturedTerrain.baseHeight(level,p.getX(),p.getZ())<site.bottom().getY()+12)return Optional.empty();
        }
        // Deeper floors drop further under valleys; only the first well grows longer.
        int descent=Math.max(0,site.bottom().getY()+3-minimumGround);
        var layout=site.layout();
        // Sapofuertes made since Piso 3 got its traps are deeper; the ones already (partly) generated keep the old plan.
        if(SapofuerteVersions.deep(level.getLevel(),site.key(),x,z)){
            // ...and the ones not begun yet since the second plan get more halls on Piso 4 and the new throne hall.
            if(SapofuerteVersions.renewed(level.getLevel(),site.key(),x,z))layout=SmartUndergroundDungeon.layout(seed,true);
            layout=SmartUndergroundDungeon.withDeep(layout);
        }
        site=new SmartUndergroundDungeon.Site(site.bottom(),site.rotation(),SmartUndergroundDungeon.withDescent(layout,descent));
        if(site.bottom().getY()+SmartUndergroundDungeon.throneFloor(site.layout())-1<=level.getMinBuildHeight()+4
                ||site.bottom().getY()+52>=level.getMaxBuildHeight())return Optional.empty();
        return Optional.of(site);
    }
    public static boolean place(WorldGenLevel level,BlockPos origin) {
        var chunk=new ChunkPos(origin);boolean changed=false;
        for(int gx=Math.floorDiv(chunk.getMinBlockX()-100,SPACING);gx<=Math.floorDiv(chunk.getMaxBlockX()+100,SPACING);gx++)
            for(int gz=Math.floorDiv(chunk.getMinBlockZ()-100,SPACING);gz<=Math.floorDiv(chunk.getMaxBlockZ()+100,SPACING);gz++){
                var selected=site(level,gx,gz);if(selected.isEmpty())continue;
                var site=selected.get();
                for(var entry:SmartUndergroundDungeon.slice(site,chunk).entrySet()){
                    var pos=entry.getKey();var old=level.getBlockState(pos);
                    // Preserve foreign builds/containers. New terrain, cave air and fluids may be excavated.
                    if(old.equals(entry.getValue())||level.getBlockEntity(pos)!=null)continue;
                    if(!replaceable(old))continue;
                    level.setBlock(pos,entry.getValue(),2);changed=true;
                    initialize(level,pos,site);
                }
            }
        return changed;
    }
    private static boolean replaceable(BlockState state){
        return state.isAir()||SmartFracturedTerrain.natural(state)||!state.getFluidState().isEmpty()
                ||state.is(net.smartgo.smartcraft.block.ModBlocks.SMARTGORITA_ORE.get())
                ||state.is(net.smartgo.smartcraft.block.ModBlocks.DARKGONITA_ORE.get())
                ||state.is(net.smartgo.smartcraft.block.ModBlocks.AWEONANIUM_ORE.get())
                ||state.is(Blocks.STONE)||state.is(Blocks.DEEPSLATE)||state.is(Blocks.DIRT)||state.is(Blocks.GRAVEL)
                ||state.is(net.minecraft.tags.BlockTags.BASE_STONE_OVERWORLD)||state.is(net.minecraft.tags.BlockTags.COAL_ORES)
                ||state.is(net.minecraft.tags.BlockTags.IRON_ORES)||state.is(net.minecraft.tags.BlockTags.COPPER_ORES)
                ||state.is(net.minecraft.tags.BlockTags.GOLD_ORES)||state.is(net.minecraft.tags.BlockTags.REDSTONE_ORES)
                ||state.is(net.minecraft.tags.BlockTags.LAPIS_ORES)||state.is(net.minecraft.tags.BlockTags.DIAMOND_ORES)
                ||state.is(net.minecraft.tags.BlockTags.EMERALD_ORES)||state.is(Blocks.TUFF)||state.is(Blocks.CALCITE);
    }
    public static void initialize(WorldGenLevel level,BlockPos pos,SmartUndergroundDungeon.Site site){
        if(level.getBlockEntity(pos) instanceof ChestBlockEntity chest){
            for(var point:site.layout().treasures())if(site.world(point.local()).equals(pos))
                chest.setLootTable(point.table(),site.layout().seed()^pos.asLong());
        }
        if(level.getBlockEntity(pos) instanceof SpawnerBlockEntity spawner){
            int chamber=SapofuerteCocoonChamber.spawnerIndex(site,pos);
            if(chamber>=0)SapofuerteCocoonChamber.configure(spawner,pos,chamber);
            for(var point:site.layout().encounters())if(site.world(point.local()).equals(pos)){
                var tag=new CompoundTag();tag.putShort("Delay",(short)200);tag.putShort("MinSpawnDelay",(short)400);tag.putShort("MaxSpawnDelay",(short)800);
                tag.putShort("SpawnCount",(short)point.count());tag.putShort("MaxNearbyEntities",(short)(point.count()+1));
                tag.putShort("RequiredPlayerRange",(short)12);tag.putShort("SpawnRange",(short)1);
                var entity=new CompoundTag();entity.putString("id",net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(point.type()).toString());
                var range=new CompoundTag();range.putInt("min_inclusive",0);range.putInt("max_inclusive",15);
                var rules=new CompoundTag();rules.put("block_light_limit",range.copy());rules.put("sky_light_limit",range.copy());
                var spawn=new CompoundTag();spawn.put("entity",entity);spawn.put("custom_spawn_rules",rules);tag.put("SpawnData",spawn);
                spawner.getSpawner().load(null,pos,tag);
            }
        }
        // Lore signs and the chronicle of the Ruins. NBT load works without a level (proto chunks have none).
        if(level.getBlockEntity(pos) instanceof SignBlockEntity sign){
            for(var plaque:SmartUndergroundDungeon.RUINS_PLAQUES)if(site.world(plaque.local()).equals(pos)){
                var text=new SignText().setColor(plaque.color()).setHasGlowingText(true);
                for(int i=0;i<plaque.lines().size()&&i<4;i++)text=text.setMessage(i,Component.literal(plaque.lines().get(i)));
                var tag=new CompoundTag();
                SignText.DIRECT_CODEC.encodeStart(NbtOps.INSTANCE,text).result().ifPresent(t->tag.put("front_text",t));
                tag.putBoolean("is_waxed",true);
                sign.load(tag);
            }
        }
        SapofuerteTraps.initialize(level,pos,site);
        if(level.getBlockEntity(pos) instanceof LecternBlockEntity lectern){
            for(var local:SmartUndergroundDungeon.RUINS_LECTERNS)if(site.world(local).equals(pos))lectern.setBook(SmartUndergroundDungeon.chronicle());
        }
    }
    /** The complex whose five floors (not the tower above them) contain a position, if any. */
    public static Optional<SmartUndergroundDungeon.Site> siteAt(WorldGenLevel level,BlockPos pos){
        for(int gx=Math.floorDiv(pos.getX()-100,SPACING);gx<=Math.floorDiv(pos.getX()+100,SPACING);gx++)
            for(int gz=Math.floorDiv(pos.getZ()-100,SPACING);gz<=Math.floorDiv(pos.getZ()+100,SPACING);gz++){
                var site=site(level,gx,gz);
                if(site.isPresent()&&SmartUndergroundDungeon.levelAt(site.get(),pos)>=0)return site;
            }
        return Optional.empty();
    }
    /** The complex whose planned blocks (tower included) can reach this column, if any. */
    public static Optional<SmartUndergroundDungeon.Site> siteNear(WorldGenLevel level,BlockPos pos){
        for(int gx=Math.floorDiv(pos.getX()-100,SPACING);gx<=Math.floorDiv(pos.getX()+100,SPACING);gx++)
            for(int gz=Math.floorDiv(pos.getZ()-100,SPACING);gz<=Math.floorDiv(pos.getZ()+100,SPACING);gz++){
                var site=site(level,gx,gz);if(site.isEmpty())continue;
                var b=site.get().bottom();
                if(Math.abs(pos.getX()-b.getX())<=SmartUndergroundDungeon.RADIUS+2&&Math.abs(pos.getZ()-b.getZ())<=SmartUndergroundDungeon.RADIUS+2)return site;
            }
        return Optional.empty();
    }
    public static Optional<SmartUndergroundDungeon.Site> findNearby(WorldGenLevel level,BlockPos origin){
        int cx=Math.floorDiv(origin.getX(),SPACING),cz=Math.floorDiv(origin.getZ(),SPACING);
        for(int r=0;r<=24;r++)for(int dx=-r;dx<=r;dx++)for(int dz=-r;dz<=r;dz++){
            if(Math.max(Math.abs(dx),Math.abs(dz))!=r)continue;
            var site=site(level,cx+dx,cz+dz);if(site.isPresent())return site;
        }
        return Optional.empty();
    }
    public static boolean conflictsWithEntrance(WorldGenLevel level,Collection<BlockPos> positions){
        if(positions.isEmpty())return false;
        int minX=Integer.MAX_VALUE,maxX=Integer.MIN_VALUE,minZ=Integer.MAX_VALUE,maxZ=Integer.MIN_VALUE;
        for(var p:positions){minX=Math.min(minX,p.getX());maxX=Math.max(maxX,p.getX());minZ=Math.min(minZ,p.getZ());maxZ=Math.max(maxZ,p.getZ());}
        for(int gx=Math.floorDiv(minX-80,SPACING);gx<=Math.floorDiv(maxX+16,SPACING);gx++)
            for(int gz=Math.floorDiv(minZ-80,SPACING);gz<=Math.floorDiv(maxZ+16,SPACING);gz++){
                var selected=site(level,gx,gz);if(selected.isEmpty())continue;
                var site=selected.get();
                for(var p:positions)if(Math.abs(p.getX()-site.bottom().getX())<=5&&Math.abs(p.getZ()-site.bottom().getZ())<=5
                        &&p.getY()>=site.bottom().getY()-1&&p.getY()<=site.bottom().getY()+53)return true;
            }
        return false;
    }
}
