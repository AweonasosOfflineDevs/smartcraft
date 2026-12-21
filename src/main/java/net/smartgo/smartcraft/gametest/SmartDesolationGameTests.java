package net.smartgo.smartcraft.gametest;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.gametest.*;
import net.smartgo.smartcraft.worldgen.*;

@GameTestHolder("smartcraft_dungeon")
@PrefixGameTestTemplate(false)
public final class SmartDesolationGameTests {
    @GameTest(template="test/ritual_empty",timeoutTicks=300)
    public static void largeWellsAndLampsHaveGroundedBrokenFragments(GameTestHelper helper){
        for(int seed=0;seed<16;seed++)for(var kind:List.of(SmartFracturedRuins.Kind.WELL,SmartFracturedRuins.Kind.LAMP,SmartFracturedRuins.Kind.BRIDGE)){
            var origin=new BlockPos(-7,85,11);
            java.util.function.IntBinaryOperator ground=(x,z)->84-Math.abs(x+7)/4;
            var plan=SmartFracturedRuins.blueprint(origin,kind,seed,ground);
            helper.assertTrue(plan.size()>100&&plan.size()<6000,"Decorations must be substantial and bounded: "+kind+", seed="+seed+", blocks="+plan.size());
            int spanX=plan.keySet().stream().mapToInt(BlockPos::getX).max().orElseThrow()-plan.keySet().stream().mapToInt(BlockPos::getX).min().orElseThrow();
            int spanZ=plan.keySet().stream().mapToInt(BlockPos::getZ).max().orElseThrow()-plan.keySet().stream().mapToInt(BlockPos::getZ).min().orElseThrow();
            helper.assertTrue(Math.max(spanX,spanZ)>=14,"Wells and fallen lights must read as large landmarks");
            Set<BlockPos> remaining=new HashSet<>();for(var e:plan.entrySet())if(!e.getValue().isAir())remaining.add(e.getKey());
            while(!remaining.isEmpty()){
                var queue=new ArrayDeque<BlockPos>();var start=remaining.iterator().next();remaining.remove(start);queue.add(start);boolean supported=false;
                while(!queue.isEmpty()){
                    var p=queue.removeFirst();supported|=p.getY()<=ground.applyAsInt(p.getX(),p.getZ())+1;
                    for(var side:Direction.values()){var next=p.relative(side);if(remaining.remove(next))queue.add(next);}
                }
                helper.assertTrue(supported,"Ruin component floats without a foundation: "+kind+", seed="+seed+", first="+start);
            }
            helper.assertTrue(plan.equals(SmartFracturedRuins.blueprint(origin,kind,seed,ground)),"Same seed must preserve wear and debris");
        }
        helper.succeed();
    }
    @GameTest(template="test/ritual_empty",timeoutTicks=100)
    public static void requestedRuinTypesHaveHigherBaseDensity(GameTestHelper helper){
        Map<SmartFracturedRuins.Kind,Integer> weights=new EnumMap<>(SmartFracturedRuins.Kind.class);
        for(int roll=0;roll<SmartFracturedRuins.SELECTION_WEIGHT;roll++)weights.merge(SmartFracturedRuins.selection(roll),1,Integer::sum);
        for(var entry:Map.of(SmartFracturedRuins.Kind.ARCH,0.209,SmartFracturedRuins.Kind.BRIDGE,0.121,SmartFracturedRuins.Kind.MONUMENT,0.022).entrySet()){
            double oldDensity=entry.getValue()/(112*112),newDensity=SmartFracturedRuins.CANDIDATE_SLOTS*SmartFracturedRuins.CANDIDATE_CHANCE*weights.get(entry.getKey())/(double)SmartFracturedRuins.SELECTION_WEIGHT/(SmartFracturedRuins.SPACING*SmartFracturedRuins.SPACING);
            helper.assertTrue(newDensity>oldDensity*1.5,"Requested landmark must be more frequent per surface area: "+entry.getKey());
        }
        for(var entry:Map.of(SmartFracturedRuins.Kind.BRIDGE,0.2112,SmartFracturedRuins.Kind.WELL,0.1408,SmartFracturedRuins.Kind.LAMP,0.1584).entrySet()){
            double probability=SmartFracturedRuins.CANDIDATE_SLOTS*SmartFracturedRuins.CANDIDATE_CHANCE*weights.get(entry.getKey())/SmartFracturedRuins.SELECTION_WEIGHT;
            helper.assertTrue(Math.abs(probability-entry.getValue()*1.2*1.3)<0.000001,"Decoration attempts must rise by a further 30%: "+entry.getKey());
        }
        helper.assertTrue(Math.abs(SmartDesolateVillages.CANDIDATE_CHANCE-0.60*1.2*1.3)<0.000001,"Village attempts must rise by another 30%");
        helper.assertTrue(weights.get(SmartFracturedRuins.Kind.WELL)>=15&&weights.get(SmartFracturedRuins.Kind.LAMP)>=15,"New decorations need a substantial share of locations");
        helper.succeed();
    }
    @GameTest(template="test/ritual_empty",timeoutTicks=200)
    public static void abandonedHouseWallsKeepTheirLintelsAndDebrisSupported(GameTestHelper helper){
        for(int seed=0;seed<32;seed++){
            java.util.function.IntBinaryOperator ground=(x,z)->84-Math.abs(x)/4;
            var plan=SmartDesolateRuins.house(new BlockPos(0,85,0),seed,ground);
            Set<BlockPos> remaining=new HashSet<>(plan.keySet());
            while(!remaining.isEmpty()){
                var queue=new ArrayDeque<BlockPos>();var first=remaining.iterator().next();remaining.remove(first);queue.add(first);boolean grounded=false;
                while(!queue.isEmpty()){
                    var p=queue.removeFirst();grounded|=p.getY()<=ground.applyAsInt(p.getX(),p.getZ())+1;
                    for(var direction:Direction.values()){var q=p.relative(direction);if(remaining.remove(q))queue.add(q);}
                }
                helper.assertTrue(grounded,"House lintel or furnishing floats: seed="+seed+", first="+first);
            }
        }
        helper.succeed();
    }
    @GameTest(template="test/ritual_empty",timeoutTicks=2400)
    public static void villageGroupsGenerateAsWholeChunkSlicesAndRespectDungeons(GameTestHelper helper) throws Exception {
        var level=helper.getLevel().getServer().getLevel(net.smartgo.smartcraft.dimension.SmartDimensionTravel.SMART);
        for(int gx=40;gx<80;gx++)for(int gz=40;gz<80;gz++){
            var selected=SmartDesolateVillages.site(level,gx,gz);if(selected.isEmpty())continue;var site=selected.get();
            Set<ChunkPos> chunks=new HashSet<>();for(var p:site.blocks().keySet())chunks.add(new ChunkPos(p));
            boolean fresh=true;for(var c:chunks)if(level.hasChunk(c.x,c.z)||level.getChunkSource().chunkMap.read(c).join().isPresent()){fresh=false;break;}
            if(!fresh)continue;
            helper.assertTrue(site.houses()>=3&&site.houses()<=4,"A settlement needs several buildings, not a lone ruin");
            helper.assertTrue(!SmartDungeonGeneration.conflictsWithEntrance(level,site.blocks().keySet()),"Settlements must reserve dungeon entrances");
            helper.assertTrue(!SmartFracturedIslands.conflictsWithSurfaceRuins(level,site.blocks()),"Settlements must not overwrite island architecture");
            Map<BlockPos,BlockState> reconstructed=new HashMap<>();
            for(var c:chunks)for(var e:site.chunks().slice(c.x,c.z)){
                helper.assertTrue(new ChunkPos(e.getKey()).equals(c),"Village write escaped its chunk");reconstructed.put(e.getKey(),e.getValue());
                helper.assertTrue(Math.abs(e.getKey().getX()-site.center().getX())<=SmartDesolateVillages.HALF_SIZE
                        &&Math.abs(e.getKey().getZ()-site.center().getZ())<=SmartDesolateVillages.HALF_SIZE,"Village exceeds its reserved footprint");
            }
            helper.assertTrue(reconstructed.equals(site.blocks()),"Chunk boundaries must preserve all structures and paths");
            for(var c:chunks)level.getChunk(c.x,c.z);
            for(var e:site.blocks().entrySet())helper.assertTrue(level.getBlockState(e.getKey()).equals(e.getValue()),
                    "Natural settlement geometry differs at "+e.getKey()+": "+e.getValue()+" vs "+level.getBlockState(e.getKey()));
            helper.succeed();return;
        }
        throw new IllegalStateException("No fresh suitable settlement in the bounded test region");
    }
}
