package net.smartgo.smartcraft.worldgen;

import java.util.*;
import java.util.function.IntBinaryOperator;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.smartgo.smartcraft.block.ModBlocks;

/** Decorative abandoned settlements, without villagers, loot containers or ticking controllers. */
public final class SmartDesolateVillages {
    public static final int SPACING=384,HALF_SIZE=52;
    public static final float CANDIDATE_CHANCE=0.936F;
    public record Site(BlockPos center,long seed,Map<BlockPos,BlockState> blocks,SmartStructurePlan chunks,int houses) {}
    private static final com.google.common.cache.Cache<ServerLevel,com.google.common.cache.Cache<Long,Optional<Site>>> WORLDS=
            com.google.common.cache.CacheBuilder.newBuilder().weakKeys().build();
    public static Optional<Site> site(WorldGenLevel level,int gx,int gz){
        var cache=SmartWorldgenCache.get(WORLDS,level.getLevel(),()->SmartWorldgenCache.bounded(32));
        return SmartWorldgenCache.get(cache,ChunkPos.asLong(gx,gz),()->candidate(level,gx,gz));
    }
    private static Optional<Site> candidate(WorldGenLevel level,int gx,int gz){
        var random=RandomSource.create(level.getSeed()^gx*341873128712L^gz*132897987541L^0x56494c4c414745L);
        if(random.nextFloat()>=CANDIDATE_CHANCE)return Optional.empty();
        Map<Long,Integer> heights=new HashMap<>();
        IntBinaryOperator ground=(x,z)->heights.computeIfAbsent(ChunkPos.asLong(x,z),k->SmartFracturedTerrain.baseHeight(level,x,z));
        for(int attempt=0;attempt<10;attempt++){
            int x=gx*SPACING+192+random.nextInt(113)-56,z=gz*SPACING+192+random.nextInt(113)-56;
            boolean biome=true;
            for(int dx=-HALF_SIZE;dx<=HALF_SIZE;dx+=13)for(int dz=-HALF_SIZE;dz<=HALF_SIZE;dz+=13)
                if(!SmartFracturedTerrain.isFracturedBiome(level,x+dx,z+dz)){biome=false;break;}
            if(!biome)continue;
            var center=fit(new BlockPos(x,0,z),10,10,ground,8);if(center==null)continue;
            long seed=random.nextLong();var blocks=new LinkedHashMap<BlockPos,BlockState>();int houses=0;
            for(int dx:new int[]{-18,18})for(int dz:new int[]{-18,18}){
                var lot=fit(new BlockPos(x+dx,0,z+dz),9,9,ground,8);if(lot==null)continue;
                long houseSeed=seed^dx*73428767L^dz*912931L;
                blocks.putAll(SmartDesolateRuins.house(lot,houseSeed,ground));houses++;
                path(blocks,new BlockPos(x,0,z),dx,0,seed,ground);
                path(blocks,new BlockPos(x+dx,0,z),0,dz,seed+dx,ground);
            }
            if(houses<3)continue;
            if(Math.floorMod(seed,4)==0)blocks.putAll(SmartFracturedRuins.blueprint(center,SmartFracturedRuins.Kind.MONUMENT,seed,ground));
            else blocks.putAll(SmartDesolateRuins.well(center,seed,ground));
            for(int dz:new int[]{-34,34}){
                var lamp=fit(new BlockPos(x,0,z+dz),4,4,ground,8);
                if(lamp!=null){var fallen=SmartDesolateRuins.lamp(lamp,seed+dz,ground);if(dryFootprint(fallen,ground,12))blocks.putAll(fallen);}
                path(blocks,new BlockPos(x,0,z),0,dz,seed+dz,ground);
            }
            for(int dx:new int[]{-34,34}){
                var column=fit(new BlockPos(x+dx,0,z),8,8,ground,9);
                if(column!=null)blocks.putAll(SmartDesolateRuins.fallenColumn(column,seed+dx,ground));
            }
            var arch=SmartBrokenArch.onTerrain(new BlockPos(x,ground.applyAsInt(x,z-34)+1,z-34),seed^0x41524348L,ground);
            // The entry arch replaces the northern light only when their actual footprints are disjoint.
            if(!arch.isEmpty()&&arch.keySet().stream().noneMatch(p->blocks.containsKey(p)&&!blocks.get(p).isAir()))blocks.putAll(arch);
            if(SmartDungeonGeneration.conflictsWithEntrance(level,blocks.keySet()))continue;
            if(SmartFracturedIslands.conflictsWithSurfaceRuins(level,blocks))continue;
            var checked=new HashSet<Long>();boolean wholeBiome=true;
            for(var p:blocks.keySet())if(checked.add(ChunkPos.asLong(p.getX()>>2,p.getZ()>>2))
                    &&!SmartFracturedTerrain.isFracturedBiome(level,p.getX(),p.getZ())){wholeBiome=false;break;}
            if(!wholeBiome)continue;
            var immutable=Collections.unmodifiableMap(blocks);
            return Optional.of(new Site(center,seed,immutable,new SmartStructurePlan(immutable),houses));
        }
        return Optional.empty();
    }
    public static BlockPos fit(BlockPos center,int hx,int hz,IntBinaryOperator ground,int maxSlope){
        int low=Integer.MAX_VALUE,high=Integer.MIN_VALUE;
        for(int x=-hx;x<=hx;x+=2)for(int z=-hz;z<=hz;z+=2){int y=ground.applyAsInt(center.getX()+x,center.getZ()+z);low=Math.min(low,y);high=Math.max(high,y);}
        if(low<=SmartFracturedTerrain.DARKGOCUM_LEVEL||high-low>maxSlope)return null;
        return new BlockPos(center.getX(),high+1,center.getZ());
    }
    public static boolean dryFootprint(Map<BlockPos,BlockState> blocks,IntBinaryOperator ground,int maxSlope){
        int low=Integer.MAX_VALUE,high=Integer.MIN_VALUE;var checked=new HashSet<Long>();
        for(var p:blocks.keySet())if(checked.add(ChunkPos.asLong(p.getX(),p.getZ()))){int y=ground.applyAsInt(p.getX(),p.getZ());low=Math.min(low,y);high=Math.max(high,y);}
        return low>SmartFracturedTerrain.DARKGOCUM_LEVEL&&high-low<=maxSlope;
    }
    private static void path(Map<BlockPos,BlockState> blocks,BlockPos start,int dx,int dz,long seed,IntBinaryOperator ground){
        int length=Math.max(Math.abs(dx),Math.abs(dz));if(length==0)return;
        for(int t=0;t<=length;t++)for(int width=-2;width<=2;width++){
            int bend=(int)Math.round(Math.sin(t*0.19+(seed&7))*1.5);
            int x=start.getX()+Integer.signum(dx)*t+(dx==0?width+bend:0),z=start.getZ()+Integer.signum(dz)*t+(dx==0?0:width+bend);
            long hash=(seed^x*73428767L^z*912931L)&Long.MAX_VALUE;
            int y=ground.applyAsInt(x,z);if(y<=SmartFracturedTerrain.DARKGOCUM_LEVEL||hash%5==0||Math.abs(width)==2&&hash%3!=0)continue;
            var p=new BlockPos(x,y,z);
            if(!blocks.containsKey(p.above()))blocks.put(p,(hash%4==0?ModBlocks.SMART_BROKEN_PAVEMENT.get():ModBlocks.SMART_ANCIENT_PAVEMENT.get()).defaultBlockState());
        }
    }
    public static boolean reserved(WorldGenLevel level,int x,int z,int radius){
        for(int gx=Math.floorDiv(x-radius-304,SPACING);gx<=Math.floorDiv(x+radius+64,SPACING);gx++)
            for(int gz=Math.floorDiv(z-radius-304,SPACING);gz<=Math.floorDiv(z+radius+64,SPACING);gz++){
                var selected=site(level,gx,gz);if(selected.isEmpty())continue;var c=selected.get().center();
                if(Math.abs(x-c.getX())<=HALF_SIZE+radius&&Math.abs(z-c.getZ())<=HALF_SIZE+radius)return true;
            }
        return false;
    }
    public static boolean conflicts(WorldGenLevel level,Collection<BlockPos> positions){
        if(positions.isEmpty())return false;
        int minX=Integer.MAX_VALUE,maxX=Integer.MIN_VALUE,minZ=Integer.MAX_VALUE,maxZ=Integer.MIN_VALUE;
        for(var p:positions){minX=Math.min(minX,p.getX());maxX=Math.max(maxX,p.getX());minZ=Math.min(minZ,p.getZ());maxZ=Math.max(maxZ,p.getZ());}
        for(int gx=Math.floorDiv(minX-304,SPACING);gx<=Math.floorDiv(maxX+64,SPACING);gx++)
            for(int gz=Math.floorDiv(minZ-304,SPACING);gz<=Math.floorDiv(maxZ+64,SPACING);gz++){
                var s=site(level,gx,gz);if(s.isEmpty())continue;
                for(var p:positions)if(Math.abs(p.getX()-s.get().center().getX())<=HALF_SIZE
                        &&Math.abs(p.getZ()-s.get().center().getZ())<=HALF_SIZE
                        &&p.getY()<=s.get().center().getY()+32)return true;
            }
        return false;
    }
    public static boolean containsPlanned(WorldGenLevel level,BlockPos pos){
        for(int gx=Math.floorDiv(pos.getX()-304,SPACING);gx<=Math.floorDiv(pos.getX()+64,SPACING);gx++)
            for(int gz=Math.floorDiv(pos.getZ()-304,SPACING);gz<=Math.floorDiv(pos.getZ()+64,SPACING);gz++){
                var selected=site(level,gx,gz);if(selected.isPresent()&&selected.get().blocks().containsKey(pos))return true;
            }
        return false;
    }
    public static boolean place(WorldGenLevel level,BlockPos origin){
        var chunk=new ChunkPos(origin);boolean changed=false;
        for(int gx=Math.floorDiv(chunk.getMinBlockX()-304,SPACING);gx<=Math.floorDiv(chunk.getMaxBlockX()+64,SPACING);gx++)
            for(int gz=Math.floorDiv(chunk.getMinBlockZ()-304,SPACING);gz<=Math.floorDiv(chunk.getMaxBlockZ()+64,SPACING);gz++){
                var s=site(level,gx,gz);if(s.isEmpty())continue;
                for(var entry:s.get().chunks().slice(chunk.x,chunk.z)){
                    var p=entry.getKey();if(level.isOutsideBuildHeight(p))continue;var old=level.getBlockState(p);
                    if(level.getBlockEntity(p)!=null)continue;
                    if(old.isAir()||SmartFracturedTerrain.natural(old)||old.is(ModBlocks.SMART_CRYSTAL.get())||old.is(ModBlocks.SMART_FRACTURED_CRYSTAL.get())){
                        if(!old.equals(entry.getValue())){level.setBlock(p,entry.getValue(),2);changed=true;}
                    }
                }
            }
        return changed;
    }
    public static Optional<Site> findNearby(WorldGenLevel level,BlockPos origin){
        int cx=Math.floorDiv(origin.getX(),SPACING),cz=Math.floorDiv(origin.getZ(),SPACING);
        for(int r=0;r<=12;r++)for(int dx=-r;dx<=r;dx++)for(int dz=-r;dz<=r;dz++){
            if(Math.max(Math.abs(dx),Math.abs(dz))!=r)continue;
            var selected=site(level,cx+dx,cz+dz);if(selected.isPresent())return selected;
        }
        return Optional.empty();
    }
}
