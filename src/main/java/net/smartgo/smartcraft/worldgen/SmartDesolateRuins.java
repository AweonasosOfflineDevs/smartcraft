package net.smartgo.smartcraft.worldgen;

import java.util.*;
import java.util.function.IntBinaryOperator;
import net.minecraft.core.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.*;
import net.smartgo.smartcraft.block.ModBlocks;

/** Reusable, bounded surface ruins. All coordinates resolve before chunk slicing. */
public final class SmartDesolateRuins {
    public static Map<BlockPos,BlockState> well(BlockPos center,long seed,IntBinaryOperator ground){
        var b=new Builder(center,seed,ground);int radius=6+Math.floorMod(seed,3),depth=6+Math.floorMod(seed/7,3);
        for(int x=-radius-2;x<=radius+2;x++)for(int z=-radius-2;z<=radius+2;z++){
            int r=Math.max(Math.abs(x),Math.abs(z));
            if(Math.abs(x)+Math.abs(z)>radius*2+1)continue;
            if(r>=radius-1&&(b.hash(x/2,z/2,0)%4==0||b.hash(x,z,0)%5==0))continue;
            if(r<3){
                b.put(x,-depth,z,ModBlocks.SMART_FRACTURED_STONE.get());
                for(int y=-depth+1;y<=2;y++)b.state(x,y,z,Blocks.AIR.defaultBlockState());
            }else{
                b.support(x,z,0);b.put(x,0,z,b.stone(x,z,0));
                if(r<=4){
                    for(int y=-depth;y<=0;y++)b.put(x,y,z,b.stone(x,z,y));
                    if(b.hash(x,z,1)%7!=0)b.state(x,1,z,ModBlocks.SMART_POLISHED_STONE_SLAB.get().defaultBlockState());
                }
            }
        }
        for(int side:new int[]{-1,1})for(int z:new int[]{-4,4}){
            int x=side*4,height=3+(int)(b.hash(x,z,2)%9);
            for(int y=1;y<=height;y++){
                b.put(x,y,z,ModBlocks.SMART_PILLAR.get());
                if(y<3)b.put(x+side,y,z,ModBlocks.SMART_ANCIENT_BRICKS.get());
            }
            b.state(x-side,height,z,ModBlocks.SMART_ANCIENT_STAIRS.get().defaultBlockState().setValue(StairBlock.HALF,Half.TOP)
                    .setValue(StairBlock.FACING,side<0?Direction.WEST:Direction.EAST));
            for(int t=1;t<=1+(int)(b.hash(x,z,4)%3);t++)b.put(x-side*t,height+1,z,ModBlocks.SMART_RUINED_METAL.get());
            if(side<0&&z<0){
                b.put(x,height-1,z+1,ModBlocks.SMART_POLISHED_STONE.get());
                b.state(x,height-2,z+1,Blocks.CHAIN.defaultBlockState());
                b.state(x,height-3,z+1,Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING,true));
            }
        }
        for(int t=-5;t<=5;t++)if(b.hash(t,6,9)%4!=0){
            int z=6+(t>1?1:0);b.pillar(t,b.ground(t,z),z,Direction.Axis.X);
        }
        b.rubble(radius+3,48);return b.finish();
    }
    public static Map<BlockPos,BlockState> lamp(BlockPos center,long seed,IntBinaryOperator ground){
        var b=new Builder(center,seed,ground);int height=8+Math.floorMod(seed,5),length=11+Math.floorMod(seed/5,6);
        for(int x=-4;x<=4;x++)for(int z=-4;z<=4;z++){
            if(Math.abs(x)+Math.abs(z)>7||Math.max(Math.abs(x),Math.abs(z))>1&&b.hash(x,z,0)%9==0)continue;
            b.support(x,z,0);b.put(x,0,z,b.stone(x,z,0));
            if(Math.abs(x)<=1&&Math.abs(z)<=1)b.put(x,1,z,ModBlocks.SMART_POLISHED_STONE.get());
        }
        for(int x:new int[]{-2,2})for(int z:new int[]{-2,2}){
            b.support(x,z,1);b.put(x,1,z,ModBlocks.SMART_PILLAR.get());
            b.state(x,2,z,ModBlocks.SMART_ANCIENT_STAIRS.get().defaultBlockState().setValue(StairBlock.FACING,x<0?Direction.WEST:Direction.EAST));
        }
        for(int y=2;y<=height;y++){
            b.put(0,y,0,y%4==0?ModBlocks.SMART_RUINED_METAL.get():ModBlocks.SMART_PILLAR.get());
            if(y<height-2&&y%3!=0)b.state(1,y,0,ModBlocks.SMART_ANCIENT_WALL.get().defaultBlockState());
        }
        int arm=2+(int)(b.hash(0,0,5)%3);
        for(int t=1;t<=arm;t++)b.put(-t,height,0,ModBlocks.SMART_RUINED_METAL.get());
        for(int t=1;t<=1+(int)(b.hash(1,0,5)%2);t++)b.put(t,height-1,0,ModBlocks.SMART_RUINED_METAL.get());
        b.state(-arm,height-1,0,Blocks.CHAIN.defaultBlockState());
        b.state(-arm,height-2,0,Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING,true));
        // The other half has collapsed onto the terrain, with a broken head at the far end.
        for(int t=3;t<=length;t++){
            int z=2+(t>length/2?1:0),y=b.ground(t,z);
            if(b.hash(t,z,2)%8!=0){
                if(t%3==0)b.put(t,y,z,ModBlocks.SMART_RUINED_METAL.get());
                else b.pillar(t,y,z,Direction.Axis.X);
            }
            if(t%4==0)b.state(t,b.ground(t,z+1),z+1,ModBlocks.SMART_ANCIENT_SLAB.get().defaultBlockState());
        }
        int y=b.ground(length,3);b.put(length,y,3,ModBlocks.SMART_RUINED_METAL.get());
        b.state(length,y+1,3,Blocks.LANTERN.defaultBlockState());
        b.rubble(9,40);return b.finish();
    }
    public static Map<BlockPos,BlockState> house(BlockPos center,long seed,IntBinaryOperator ground){
        var b=new Builder(center,seed,ground);int hx=5+Math.floorMod(seed,3),hz=5+Math.floorMod(seed/3,2);
        for(int x=-hx;x<=hx;x++)for(int z=-hz;z<=hz;z++){
            if(Math.abs(x)==hx||Math.abs(z)==hz||b.hash(x,z,0)%6!=0){b.support(x,z,0);b.put(x,0,z,b.stone(x,z,0));}
            boolean edge=Math.abs(x)==hx||Math.abs(z)==hz;
            if(!edge)continue;
            if(z==-hz&&Math.abs(x)<=1)continue;
            int breachX=(int)(b.hash(0,0,10)%(hx*2-3))-hx+2;
            int height=(int)(b.hash(x/3,z/3,1)%6);
            if(z==hz&&Math.abs(x-breachX)<=1)height=0;
            if(Math.abs(x)==hx&&Math.abs(z)==hz)height=5+(int)(b.hash(x,z,1)%3);
            for(int y=1;y<=height;y++){
                if(height>=4&&y>=2&&y<=3&&Math.abs(x)<hx&&Math.abs(x)%4==1&&Math.abs(z)==hz)continue;
                b.put(x,y,z,y==height&&b.hash(x,z,y)%3==0?ModBlocks.SMART_FRACTURED_STONE.get():b.stone(x,z,y));
            }
            if(height>0&&b.hash(x,z,11)%3!=0)b.state(x,height+1,z,ModBlocks.SMART_ANCIENT_SLAB.get().defaultBlockState());
        }
        for(int x:new int[]{-hx+1,hx-1}){
            b.support(x,hz-1,1);b.support(x,hz-2,1);
            b.state(x,1,hz-1,ModBlocks.SMART_ANCIENT_STAIRS.get().defaultBlockState());
            b.put(x,1,hz-2,ModBlocks.SMART_RUINED_METAL.get());
        }
        // Fallen roof beams and low partition remnants follow the ground.
        int beamZ=hz-3;
        for(int x=-hx+2;x<=hx-2;x++)if(b.hash(x,beamZ,13)%5!=0)
            b.pillar(x,b.ground(x,beamZ),beamZ,Direction.Axis.X);
        for(int z=-hz+3;z<=hz-3;z++)if(z!=0&&b.hash(1,z,14)%4!=0){
            b.support(1,z,0);b.put(1,0,z,b.stone(1,z,0));b.put(1,1,z,b.stone(1,z,1));
        }
        b.rubble(Math.max(hx,hz)+2,36);return b.finish();
    }
    /** Jagged collapse, unequal parapets and fallen masonry below the deck. */
    public static Map<BlockPos,BlockState> bridge(BlockPos center,long seed,IntBinaryOperator ground){
        var b=new Builder(center,seed,ground);
        int height=6+(int)(b.hash(0,0,20)%4),gap=-2+(int)(b.hash(0,0,21)%5);
        for(int side:new int[]{-1,1})for(int z:new int[]{-2,2}){
            int x=side*9;b.support(x,z,0);
            for(int y=0;y<height;y++){
                b.pillar(x,y,z,Direction.Axis.Y);
                if(y<2)b.put(x+side,y,z,b.stone(x,z,y));
            }
        }
        for(int x=-13;x<=13;x++)for(int z=-2;z<=2;z++){
            int edge=gap+(int)(b.hash(0,z,22)%3)-1;
            if(x>=edge-1&&x<=edge+2)continue;
            if(Math.abs(z)==2&&b.hash(x/2,z,23)%5==0&&Math.abs(x)!=9)continue;
            b.put(x,height,z,b.stone(x,z,height));
            if(Math.abs(x-edge)<6&&b.hash(x,z,24)%3==0)
                b.state(x,height-1,z,ModBlocks.SMART_ANCIENT_SLAB.get().defaultBlockState().setValue(SlabBlock.TYPE,SlabType.TOP));
            if(Math.abs(z)==2&&b.hash(x/2,z,25)%3!=0){
                b.put(x,height+1,z,ModBlocks.SMART_ANCIENT_WALL.get());
                if(Math.abs(x)==9)b.put(x,height+2,z,ModBlocks.SMART_RUINED_METAL.get());
            }
            if(Math.abs(z)==2&&Math.abs(Math.abs(x)-9)<=2)
                b.state(x,height-1,z,ModBlocks.SMART_ANCIENT_STAIRS.get().defaultBlockState()
                    .setValue(StairBlock.HALF,Half.TOP).setValue(StairBlock.FACING,x<0?Direction.WEST:Direction.EAST));
        }
        for(int t=0;t<16;t++){
            int x=gap-4+(int)(b.hash(t,0,26)%10),z=-3+(int)(b.hash(t,0,27)%7);
            b.state(x,b.ground(x,z),z,t%3==0?ModBlocks.SMART_RUINED_METAL.get().defaultBlockState():ModBlocks.SMART_ANCIENT_SLAB.get().defaultBlockState());
        }
        b.rubble(15,24);
        // Erosion can isolate a tooth of the broken deck: let unsupported pieces fall away.
        Set<BlockPos> remaining=new HashSet<>(b.blocks.keySet());
        while(!remaining.isEmpty()){
            var component=new ArrayList<BlockPos>();var queue=new ArrayDeque<BlockPos>();
            var first=remaining.iterator().next();remaining.remove(first);queue.add(first);boolean grounded=false;
            while(!queue.isEmpty()){
                var p=queue.removeFirst();component.add(p);
                grounded|=p.getY()<=ground.applyAsInt(p.getX(),p.getZ())+1;
                for(var direction:Direction.values()){
                    var next=p.relative(direction);if(remaining.remove(next))queue.add(next);
                }
            }
            if(!grounded)component.forEach(b.blocks::remove);
        }
        return b.finish();
    }
    public static Map<BlockPos,BlockState> fallenColumn(BlockPos center,long seed,IntBinaryOperator ground){
        var b=new Builder(center,seed,ground);int length=9+Math.floorMod(seed,7);
        for(int t=-length/2;t<=length/2;t++)for(int w=0;w<=1;w++){
            if(b.hash(t,w,1)%9==0)continue;
            int y=b.ground(w,t);b.pillar(w,y,t,Direction.Axis.Z);
            if(t%3==0)b.state(w,y+1,t,ModBlocks.SMART_POLISHED_STONE_SLAB.get().defaultBlockState());
        }
        b.rubble(8,12);return b.finish();
    }
    private static final class Builder {
        final BlockPos origin;final long seed;final IntBinaryOperator terrain;
        final Map<BlockPos,BlockState> blocks=new LinkedHashMap<>();
        final Rotation rotation;
        Builder(BlockPos origin,long seed,IntBinaryOperator terrain){this.origin=origin;this.seed=seed;this.terrain=terrain;rotation=Rotation.values()[Math.floorMod(seed,4)];}
        long hash(int x,int z,int y){long v=seed^x*73428767L^z*912931L^y*341873128712L;v^=v>>>33;v*=0xff51afd7ed558ccdL;return (v^(v>>>33))&Long.MAX_VALUE;}
        BlockPos at(int x,int y,int z){return new BlockPos(x,y,z).rotate(rotation).offset(origin);}
        int ground(int x,int z){var p=at(x,0,z);return terrain.applyAsInt(p.getX(),p.getZ())+1-origin.getY();}
        void put(int x,int y,int z,Block block){state(x,y,z,block.defaultBlockState());}
        void pillar(int x,int y,int z,Direction.Axis axis){
            var state=ModBlocks.SMART_PILLAR.get().defaultBlockState();
            if(state.hasProperty(RotatedPillarBlock.AXIS))state=state.setValue(RotatedPillarBlock.AXIS,axis);
            state(x,y,z,state);
        }
        void state(int x,int y,int z,BlockState state){blocks.put(at(x,y,z),state.rotate(rotation));}
        Block stone(int x,int z,int y){return hash(x,z,y)%7==0?ModBlocks.SMART_FRACTURED_STONE.get():hash(x,z,y)%5==0?ModBlocks.SMART_POLISHED_STONE.get():ModBlocks.SMART_ANCIENT_BRICKS.get();}
        void support(int x,int z,int top){for(int y=ground(x,z);y<top;y++)put(x,y,z,ModBlocks.SMART_FRACTURED_STONE.get());}
        void rubble(int radius,int attempts){for(int n=0;n<attempts;n++){
            int x=(int)(hash(n,0,7)%(radius*2+1))-radius,z=(int)(hash(n,1,8)%(radius*2+1))-radius;
            if(Math.abs(x)<4&&Math.abs(z)<4)continue;
            var p=at(x,ground(x,z),z);if(blocks.containsKey(p))continue;
            state(x,ground(x,z),z,n%3==0?ModBlocks.SMART_ANCIENT_WALL.get().defaultBlockState():ModBlocks.SMART_ANCIENT_SLAB.get().defaultBlockState());
        }}
        Map<BlockPos,BlockState> finish(){return Collections.unmodifiableMap(blocks);}
    }
}
