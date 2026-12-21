package net.smartgo.smartcraft.gametest;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.gametest.*;
import net.smartgo.smartcraft.block.ModBlocks;
import net.smartgo.smartcraft.worldgen.*;
import net.smartgo.smartcraft.worldgen.SmartUndergroundDungeon.*;

@GameTestHolder("smartcraft_dungeon")
@PrefixGameTestTemplate(false)
public final class SmartDungeonGameTests {
    @GameTest(template="test/ritual_empty",timeoutTicks=4800)
    public static void naturalChunksExcavateAndPersistTheDungeon(GameTestHelper helper) throws Exception {
        var level=helper.getLevel().getServer().getLevel(net.smartgo.smartcraft.dimension.SmartDimensionTravel.SMART);
        for(int gx=128;gx<192;gx++)for(int gz=128;gz<192;gz++){
            var selected=SmartDungeonGeneration.site(level,gx,gz);if(selected.isEmpty())continue;
            var site=selected.get();var expected=assemble(site);
            Set<ChunkPos> chunks=new HashSet<>();for(var p:expected.keySet())chunks.add(new ChunkPos(p));
            boolean fresh=true;
            for(var c:chunks)if(level.hasChunk(c.x,c.z)||level.getChunkSource().chunkMap.read(c).join().isPresent()){fresh=false;break;}
            if(!fresh)continue;
            for(var c:chunks)level.getChunk(c.x,c.z);
            Map<Block,Integer> found=new HashMap<>();BlockPos firstDifference=null;
            for(var e:expected.entrySet())if(!level.getBlockState(e.getKey()).equals(e.getValue())){
                found.merge(level.getBlockState(e.getKey()).getBlock(),1,Integer::sum);if(firstDifference==null)firstDifference=e.getKey();}
            helper.assertTrue(found.isEmpty(),"Natural geometry differs, first at "+firstDifference+" (expected "
                    +(firstDifference==null?null:expected.get(firstDifference))+"); blocks found instead: "+found);
            for(var t:site.layout().treasures()){
                var entity=level.getBlockEntity(site.world(t.local()));
                helper.assertTrue(entity instanceof net.minecraft.world.level.block.entity.ChestBlockEntity
                        &&entity.saveWithoutMetadata().getString("LootTable").equals(t.table().toString()),"Natural chest must retain deferred loot");
            }
            for(var e:site.layout().encounters())helper.assertTrue(level.getBlockEntity(site.world(e.local())) instanceof net.minecraft.world.level.block.entity.SpawnerBlockEntity,
                    "Natural encounter must have a spawner entity");
            for(var plaque:SmartUndergroundDungeon.RUINS_PLAQUES)
                helper.assertTrue(level.getBlockEntity(site.world(plaque.local())) instanceof net.minecraft.world.level.block.entity.SignBlockEntity sign
                        &&sign.getFrontText().getMessage(0,false).getString().equals(plaque.lines().get(0))&&sign.isWaxed(),"Natural Ruins sign must carry its lore: "+plaque.local());
            for(var local:SmartUndergroundDungeon.RUINS_LECTERNS)
                helper.assertTrue(level.getBlockEntity(site.world(local)) instanceof net.minecraft.world.level.block.entity.LecternBlockEntity lectern&&lectern.hasBook(),
                        "The chronicle must rest on its lectern");
            for(var t:site.layout().treasures()){
                var p=site.world(t.local());var before=level.getBlockEntity(p).saveWithoutMetadata();
                SmartDungeonGeneration.place(level,new ChunkPos(p).getWorldPosition());
                helper.assertTrue(before.equals(level.getBlockEntity(p).saveWithoutMetadata()),"Repeated generation changed an existing chest");
            }
            helper.succeed();return;
        }
        throw new IllegalStateException("No fresh naturally eligible dungeon in the bounded search area");
    }

    /** The Ruins puzzle doors really work: decoy levers do nothing, the right lever opens its door and closes it again. */
    @GameTest(template="test/ritual_empty",timeoutTicks=300)
    public static void ruinsGatesOpenOnlyWithTheirLever(GameTestHelper helper){
        var site=new Site(BlockPos.ZERO,Rotation.NONE,SmartUndergroundDungeon.layout(5));
        var plan=assemble(site);
        var sequence=helper.startSequence();
        int offset=1;
        for(var gate:SmartUndergroundDungeon.RUINS_GATES){
            var d=gate.door();
            int z1=Math.min(d.getZ(),gate.lever().getZ()),z2=Math.max(d.getZ(),gate.lever().getZ());
            for(var decoy:gate.decoys()){z1=Math.min(z1,decoy.getZ());z2=Math.max(z2,decoy.getZ());}
            var min=new BlockPos(d.getX()-2,d.getY()-1,z1-1);var max=new BlockPos(d.getX()+2,d.getY()+4,z2+1);
            var shift=new BlockPos(offset,1,1).subtract(min);
            // Solid blocks first, then the door, then what hangs on them.
            for(int pass=0;pass<3;pass++)for(var p:BlockPos.betweenClosed(min,max)){
                var s=plan.get(p);if(s==null||s.isAir())continue;
                boolean full=s.isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE,BlockPos.ZERO),door=s.getBlock() instanceof DoorBlock;
                if(pass==0&&full||pass==1&&door||pass==2&&!full&&!door)helper.setBlock(p.offset(shift),s);
            }
            var doorAt=d.offset(shift);
            for(var decoy:gate.decoys())sequence.thenExecute(()->helper.pullLever(decoy.offset(shift)))
                    .thenExecuteAfter(4,()->helper.assertBlockProperty(doorAt,DoorBlock.OPEN,false));
            sequence.thenExecute(()->helper.assertBlockProperty(doorAt,DoorBlock.OPEN,false))
                    .thenExecute(()->helper.pullLever(gate.lever().offset(shift)))
                    .thenExecuteAfter(4,()->helper.assertBlockProperty(doorAt,DoorBlock.OPEN,true))
                    .thenExecute(()->helper.pullLever(gate.lever().offset(shift)))
                    .thenExecuteAfter(4,()->helper.assertBlockProperty(doorAt,DoorBlock.OPEN,false));
            offset+=7;
        }
        sequence.thenSucceed();
    }

    /** Ruins -> well -> three maze floors -> throne, every floor walkable, every well open, the exit one-way. */
    @GameTest(template="test/ritual_empty",timeoutTicks=2400)
    public static void floorsChainThroughWellsAndEveryRoomIsReachable(GameTestHelper helper){
        int[] descents={0,7,23,0,12,0};
        for(int variant=0;variant<6;variant++){
            var layout=SmartUndergroundDungeon.withDescent(SmartUndergroundDungeon.layout(variant*977L+5),descents[variant]);
            var site=new Site(new BlockPos(-17,100,31),Rotation.values()[variant%4],layout);
            var plan=assemble(site);
            helper.assertTrue(layout.levels()==5&&layout.mazes().size()==4&&layout.wells().size()==4,"Five fixed floors joined by four wells");
            // Floor 0: the calm Ruins, reached from the saved stair.
            var start=site.world(new BlockPos(0,0,5));
            var ruins=reachable(plan,start);
            // Puzzle gates: their levers are reachable before solving; behind them lie the bridge, the well and the vault.
            var solvedPlan=new HashMap<>(plan);
            for(var gate:SmartUndergroundDungeon.RUINS_GATES){
                helper.assertTrue(ruins.contains(site.world(new BlockPos(gate.lever().getX(),gate.door().getY(),gate.lever().getZ()))),"Gate lever must be reachable: "+gate);
                helper.assertTrue(plan.get(site.world(gate.door())).is(Blocks.IRON_DOOR),"Gate door: "+gate);
                solvedPlan.put(site.world(gate.door()),Blocks.AIR.defaultBlockState());
                solvedPlan.put(site.world(gate.door().above()),Blocks.AIR.defaultBlockState());
            }
            var solved=reachable(solvedPlan,start);
            for(var room:layout.rooms())if(room.level()==0){
                boolean gated=room.style()==SmartUndergroundDungeon.BRIDGE||room.style()==SmartUndergroundDungeon.WELL||room.style()==SmartUndergroundDungeon.VAULT;
                if(room.style()==SmartUndergroundDungeon.EXIT)helper.assertFalse(anyReached(site,solved,room),"The exit room must only open from inside: "+variant);
                else helper.assertTrue(anyReached(site,solved,room),"Blocked Ruins room: "+variant+", "+room);
                if(gated)helper.assertFalse(anyReached(site,ruins,room),"Puzzle gate must close the way to "+room);
            }
            for(var t:layout.treasures())if(t.local().getY()==layout.floor(0)+1){
                var pos=site.world(t.local());boolean accessible=false;
                for(var side:Direction.Plane.HORIZONTAL)accessible|=solved.contains(pos.relative(side));
                helper.assertTrue(accessible,"Chest inaccessible in the Ruins: "+variant+", "+t);
            }
            // The rune bridge reaches the far landing only along its glowing tiles.
            var well0=layout.wells().get(0);boolean wellRim=false;
            for(var p:solved){
                var w=site.world(new BlockPos(well0.x(),0,well0.z()));
                wellRim|=Math.abs(p.getX()-w.getX())<=3&&Math.abs(p.getZ()-w.getZ())<=3;
            }
            helper.assertTrue(wellRim,"The first well must be reachable across the bridge: "+variant);
            ruins=solved;
            helper.assertTrue(plan.get(site.world(new BlockPos(SmartUndergroundDungeon.EXIT_WALL_X,0,SmartUndergroundDungeon.EXIT_Z))).is(net.smartgo.smartcraft.block.ModBlocks.SMART_RUINED_METAL.get())
                    &&plan.get(site.world(new BlockPos(SmartUndergroundDungeon.EXIT_WALL_X,1,SmartUndergroundDungeon.EXIT_Z))).is(net.smartgo.smartcraft.block.ModBlocks.SMART_RUINED_METAL.get()),"Metal wall sealing the exit room until Alanreyes falls");
            for(int lvl=1;lvl<=4;lvl++){
                var well=layout.wells().get(lvl-1);
                helper.assertTrue(well.level()==lvl-1,"Wells ordered by floor");
                int top=layout.floor(lvl-1),f=layout.floor(lvl);
                // An open fall from the hole into Smart water, three blocks deep.
                for(int y=f+1;y<=top;y++)helper.assertTrue(plan.get(site.world(new BlockPos(well.x(),y,well.z()))).isAir(),
                        "Well "+lvl+" must be an open drop at y="+y+": "+variant);
                for(int y=f-2;y<=f;y++)helper.assertTrue(plan.get(site.world(new BlockPos(well.x(),y,well.z()))).is(ModBlocks.SMART_WATER.get()),"Landing pool of Smart water");
                // Climbing out of the pool: the first dry, standable edge beside it.
                Set<BlockPos> reached=Set.of();
                for(int[] side:new int[][]{{4,0},{-4,0},{0,4},{0,-4}}){
                    reached=reachable(plan,site.world(new BlockPos(well.x()+side[0],f+1,well.z()+side[1])));
                    if(!reached.isEmpty())break;
                }
                helper.assertTrue(!reached.isEmpty(),"Pool edge must be standable on floor "+lvl);
                for(var room:layout.rooms())if(room.level()==lvl)
                    helper.assertTrue(anyReached(site,reached,room),"Blocked room on floor "+lvl+": seed "+variant+", "+room);
                for(var t:layout.treasures()){
                    if(t.local().getY()!=f+1&&!(lvl==4&&t.local().getY()==SmartUndergroundDungeon.throneFloor(layout)+1))continue;
                    var pos=site.world(t.local());boolean accessible=false;
                    for(var side:Direction.Plane.HORIZONTAL)accessible|=reached.contains(pos.relative(side));
                    helper.assertTrue(accessible,"Chest inaccessible on floor "+lvl+": "+variant+", "+t);
                    helper.assertTrue(plan.get(pos.above()).isAir(),"Chest must open");
                }
                if(lvl<4){
                    var next=layout.wells().get(lvl);boolean rim=false;
                    for(var p:reached){
                        var local=site.world(new BlockPos(next.x(),0,next.z()));
                        rim|=Math.abs(p.getX()-local.getX())<=3&&Math.abs(p.getZ()-local.getZ())<=3&&p.getY()<=site.bottom().getY()+f+2;
                    }
                    helper.assertTrue(rim,"The next well must be reachable on floor "+lvl+": "+variant);
                    // Many corridors: a real maze with many blind ends.
                    var maze=layout.mazes().get(lvl-1);int deadEnds=0,corridors=0;
                    for(int i=0;i<maze.nx();i++)for(int j=0;j<maze.nz();j++){
                        int exits=maze.exits(i,j);if(exits>0)corridors++;if(exits==1)deadEnds++;
                    }
                    helper.assertTrue(deadEnds>=40&&corridors>=600,"Floor "+lvl+" needs a large maze: "+deadEnds+" dead ends, "+corridors+" cells");
                }else{
                    // The throne hall floor is reached by the grand stair, and the ladder climbs to the Ruins.
                    var throne=layout.throne().orElseThrow();
                    int bottom=SmartUndergroundDungeon.throneFloor(layout);
                    helper.assertTrue(reached.contains(site.world(new BlockPos(throne.x(),bottom+1,throne.z())))||reached.contains(site.world(new BlockPos(throne.x(),bottom+2,throne.z()))),"Throne hall centre must be walkable: "+variant);
                    for(int y=bottom+1;y<=layout.floor(0);y++)helper.assertTrue(plan.get(site.world(new BlockPos(SmartUndergroundDungeon.EXIT_X,y,SmartUndergroundDungeon.EXIT_Z))).is(Blocks.LADDER),
                            "Exit ladder must be continuous at y="+y);
                    helper.assertTrue(reached.contains(site.world(new BlockPos(SmartUndergroundDungeon.EXIT_X+1,bottom+1,SmartUndergroundDungeon.EXIT_Z))),
                            "The way to the exit ladder starts behind the throne");
                }
            }
            for(var e:SmartDungeonEntrance.original().entrySet())if(e.getValue().getBlock() instanceof StairBlock)
                helper.assertTrue(plan.get(site.world(e.getKey())).equals(e.getValue().rotate(site.rotation())),"Original stairs must never be rebuilt or changed");
            helper.assertTrue(ruins.stream().anyMatch(p->p.getY()>=site.bottom().getY()+30),"Existing spiral must connect all the way to the upper tower: "+variant);
            Set<Block> furniture=new HashSet<>();
            for(var s:plan.values())if(s.is(Blocks.BOOKSHELF)||s.is(Blocks.BARREL)||s.is(Blocks.CAULDRON)||s.is(Blocks.IRON_BARS)||s.is(Blocks.CAKE)
                    ||s.is(ModBlocks.SMART_PIPE.get())||s.is(ModBlocks.SMART_CRYSTAL.get())||s.is(ModBlocks.SMART_CRIMSON_LEAVES.get())||s.is(Blocks.LECTERN))furniture.add(s.getBlock());
            helper.assertTrue(furniture.size()>=7,"Rooms need many kinds of themed furnishing: "+furniture);
            helper.assertTrue(plan.values().stream().noneMatch(s->s.is(Blocks.CRACKED_DEEPSLATE_BRICKS)||s.is(Blocks.CHISELED_STONE_BRICKS)
                    ||s.is(Blocks.MOSSY_COBBLESTONE)||s.is(Blocks.POLISHED_BASALT)),"Dungeon masonry must use SmartCraft variants");
            helper.assertTrue(plan.size()<2_500_000,"Only excavated modules should be materialized: "+plan.size());
        }
        helper.succeed();
    }

    @GameTest(template="test/ritual_empty",timeoutTicks=1200)
    public static void deterministicRoomsDoNotOverlapAndChunkOrderIsIrrelevant(GameTestHelper helper) throws Exception {
        var create=SmartUndergroundDungeon.class.getDeclaredMethod("create",long.class,boolean.class);create.setAccessible(true);
        Set<Integer> styles=new HashSet<>();
        for(int variant=0;variant<32;variant++){
            var layout=SmartUndergroundDungeon.layout(variant);
            helper.assertTrue(layout.equals(create.invoke(null,(long)variant,false)),"Fresh generation with the same seed must preserve all markers and connections");
            helper.assertTrue(SmartUndergroundDungeon.layout(variant,true).equals(create.invoke(null,(long)variant,true)),"The renewed plan is just as deterministic");
            for(int lvl=1;lvl<=3;lvl++){int count=0;for(var r:layout.rooms())if(r.level()==lvl)count++;helper.assertTrue(count>=(lvl==1?22:7),"Maze floors need many rooms: floor "+lvl+", "+count);}
            helper.assertTrue(layout.throne().isPresent(),"Every Sapofuerte ends at the throne");
            for(var a:layout.rooms()){
                styles.add(a.style());
                helper.assertTrue(Math.abs(a.x())+a.width()/2<=SmartUndergroundDungeon.RADIUS&&Math.abs(a.z())+a.length()/2<=SmartUndergroundDungeon.RADIUS,"Room outside the reserved radius");
                for(var b:layout.rooms())if(a.level()==b.level()&&a.id()!=b.id())
                    helper.assertTrue(Math.abs(a.x()-b.x())>(a.width()+b.width())/2||Math.abs(a.z()-b.z())>(a.length()+b.length())/2,"Reserved rooms overlap");
            }
        }
        helper.assertTrue(styles.size()>=14,"Layouts need varied themed rooms: "+styles);
        helper.assertTrue(SmartDungeonGeneration.SPACING-28>2*SmartUndergroundDungeon.RADIUS,"Neighbouring complexes must have disjoint reservations after anchor jitter");
        var site=new Site(new BlockPos(-17,100,31),Rotation.CLOCKWISE_90,SmartUndergroundDungeon.layout(91));
        var first=assemble(site);var second=new HashMap<BlockPos,BlockState>();
        for(int x=8;x>=-8;x--)for(int z=8;z>=-8;z--){var chunk=new ChunkPos(new ChunkPos(site.bottom()).x+x,new ChunkPos(site.bottom()).z+z);var slice=SmartUndergroundDungeon.slice(site,chunk);
            for(var p:slice.keySet())helper.assertTrue(new ChunkPos(p).equals(chunk),"Chunk slice wrote across a boundary");second.putAll(slice);}
        helper.assertTrue(first.equals(second),"Reversed chunk generation must produce identical geometry");
        helper.succeed();
    }
    @GameTest(template="test/ritual_empty",timeoutTicks=400)
    public static void encountersAndLootUseRegisteredData(GameTestHelper helper){
        var site=new Site(new BlockPos(0,80,0),Rotation.NONE,SmartUndergroundDungeon.layout(42));
        var level=helper.getLevel();
        for(var t:site.layout().treasures()){
            var pos=helper.absolutePos(new BlockPos(1,2,1));level.setBlock(pos,Blocks.CHEST.defaultBlockState(),2);
            var translated=new Site(pos.subtract(t.local()),Rotation.NONE,site.layout());
            SmartDungeonGeneration.initialize(level,pos,translated);
            helper.assertTrue(level.getBlockEntity(pos).saveWithoutMetadata().getString("LootTable").equals(t.table().toString()),"Deferred loot must persist");
            helper.assertTrue(level.getServer().getLootData().getLootTable(t.table())!=net.minecraft.world.level.storage.loot.LootTable.EMPTY,"Loot table must exist");
            level.setBlock(pos,Blocks.AIR.defaultBlockState(),2);
        }
        for(var e:site.layout().encounters()){
            var pos=helper.absolutePos(new BlockPos(2,2,2));level.setBlock(pos,Blocks.SPAWNER.defaultBlockState(),2);
            var translated=new Site(pos.subtract(e.local()),Rotation.NONE,site.layout());
            SmartDungeonGeneration.initialize(level,pos,translated);
            var data=level.getBlockEntity(pos).saveWithoutMetadata();
            helper.assertTrue(data.getShort("SpawnRange")==1&&data.getShort("SpawnCount")==e.count(),"Spawner limits must persist");
            var spawn=net.minecraft.world.level.SpawnData.CODEC.parse(net.minecraft.nbt.NbtOps.INSTANCE,data.getCompound("SpawnData")).result().orElseThrow();
            helper.assertTrue(spawn.getCustomSpawnRules().isPresent(),"Decorative lighting must permit encounters");
            level.setBlock(pos,Blocks.AIR.defaultBlockState(),2);
        }
        helper.assertTrue(SmartDungeonEntrance.connection().outward()==Direction.SOUTH,"Saved bottom stair exit must match the connector");
        helper.succeed();
    }

    private static boolean anyReached(Site site,Set<BlockPos> reached,Room room){
        int bottom=room.style()==SmartUndergroundDungeon.THRONE?room.floor()-SmartUndergroundDungeon.THRONE_SINK:room.floor();
        for(int dx=-room.width()/2+1;dx<room.width()/2;dx++)for(int dz=-room.length()/2+1;dz<room.length()/2;dz++)
            for(int y=bottom+1;y<=room.floor()+2;y++)if(reached.contains(site.world(new BlockPos(room.x()+dx,y,room.z()+dz))))return true;
        return false;
    }
    private static Map<BlockPos,BlockState> assemble(Site site){
        Map<BlockPos,BlockState> plan=new HashMap<>();
        var center=new ChunkPos(site.bottom());
        for(int x=center.x-8;x<=center.x+8;x++)for(int z=center.z-8;z<=center.z+8;z++)plan.putAll(SmartUndergroundDungeon.slice(site,new ChunkPos(x,z)));
        return plan;
    }
    /** Planned positions a player passes through: no collision and no fluid. Unplanned positions are natural rock. */
    private static boolean open(Map<BlockPos,BlockState> plan,BlockPos p){
        var s=plan.get(p);
        return s!=null&&s.getFluidState().isEmpty()&&s.getCollisionShape(EmptyBlockGetter.INSTANCE,BlockPos.ZERO).isEmpty();
    }
    private static boolean standable(Map<BlockPos,BlockState> plan,BlockPos p){
        var floor=plan.get(p.below());
        return open(plan,p)&&open(plan,p.above())&&floor!=null&&!floor.getCollisionShape(EmptyBlockGetter.INSTANCE,BlockPos.ZERO).isEmpty()
                &&!(floor.getBlock() instanceof LanternBlock)&&!(floor.getBlock() instanceof ChainBlock)&&!(floor.getBlock() instanceof WallBlock)
                &&!(floor.getBlock() instanceof FenceBlock);
    }
    private static Set<BlockPos> reachable(Map<BlockPos,BlockState> plan,BlockPos start){
        Set<BlockPos> seen=new HashSet<>();Deque<BlockPos> queue=new ArrayDeque<>();
        if(standable(plan,start)){seen.add(start);queue.add(start);}
        while(!queue.isEmpty()){
            var p=queue.removeFirst();
            for(var side:Direction.Plane.HORIZONTAL)for(int dy:new int[]{0,-1,1}){
                var next=p.relative(side).above(dy);
                if(seen.contains(next)||dy==1&&!open(plan,p.above(2)))continue;
                if(standable(plan,next)){seen.add(next);queue.addLast(next);}
            }
        }
        return seen;
    }
}
