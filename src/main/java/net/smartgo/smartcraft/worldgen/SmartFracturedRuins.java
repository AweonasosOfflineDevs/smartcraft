package net.smartgo.smartcraft.worldgen;

import java.util.*;
import java.util.function.IntBinaryOperator;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.smartgo.smartcraft.block.ModBlocks;

/** World-anchored architectural blueprints, sliced by the calling chunk during decoration. */
public final class SmartFracturedRuins {
    public enum Kind { ARCH, TOWER, BRIDGE, MONUMENT, WELL, LAMP }
    public static final int SPACING = 96;
    public static final int SELECTION_WEIGHT = 13248;
    // Two disjoint slots allow more than one decorative attempt per cell.
    public static final int CANDIDATE_SLOTS = 2;
    public static final float CANDIDATE_CHANCE = 0.88F * SELECTION_WEIGHT / 10000 / CANDIDATE_SLOTS;
    private record Planned(Map<BlockPos,BlockState> blocks,SmartStructurePlan chunks) {}
    private static final com.google.common.cache.Cache<ServerLevel, com.google.common.cache.Cache<Long, Planned>> CACHE =
            com.google.common.cache.CacheBuilder.newBuilder().weakKeys().build();

    public static boolean place(WorldGenLevel level, BlockPos origin) {
        int minX = origin.getX() & ~15, minZ = origin.getZ() & ~15;
        boolean placed = SmartDungeonGeneration.place(level, origin);
        placed |= SmartDesolateVillages.place(level,origin);
        for (int gx = Math.floorDiv(minX - 48, SPACING); gx <= Math.floorDiv(minX + 63, SPACING); gx++) {
            for (int gz = Math.floorDiv(minZ - 48, SPACING); gz <= Math.floorDiv(minZ + 63, SPACING); gz++) {
                final int gridX = gx, gridZ = gz;
                var plan = planned(level,gridX,gridZ);
                for (var entry : plan.chunks().slice(minX >> 4, minZ >> 4)) {
                    BlockPos pos = entry.getKey();
                    if (level.isOutsideBuildHeight(pos) || !level.getBiome(pos).is(SmartFracturedTerrain.BIOME)) { continue; }
                    var existing = level.getBlockState(pos);
                    if (level.getBlockEntity(pos)==null&&(existing.isAir() || SmartFracturedTerrain.natural(existing)
                            || existing.is(ModBlocks.SMART_CRYSTAL.get()) || existing.is(ModBlocks.SMART_FRACTURED_CRYSTAL.get()))) {
                        if (!existing.equals(entry.getValue())) { level.setBlock(pos, entry.getValue(), 2); }
                        placed = true;
                    }
                }
            }
        }
        return placed;
    }
    private static Planned planned(WorldGenLevel level,int gx,int gz){
        var cache=SmartWorldgenCache.get(CACHE,level.getLevel(),()->SmartWorldgenCache.bounded(192));
        return SmartWorldgenCache.get(cache,net.minecraft.world.level.ChunkPos.asLong(gx,gz),()->{
            var blocks=candidate(level,gx,gz);return new Planned(blocks,new SmartStructurePlan(blocks));
        });
    }
    public static Kind selection(int roll){
        return roll<2800?Kind.ARCH:roll<6544?Kind.BRIDGE:roll<7944?Kind.MONUMENT:roll<10440?Kind.WELL:Kind.LAMP;
    }
    public static boolean containsPlanned(WorldGenLevel level,BlockPos pos){
        return planned(level,Math.floorDiv(pos.getX(),SPACING),Math.floorDiv(pos.getZ(),SPACING)).blocks().containsKey(pos);
    }
    public static boolean conflicts(WorldGenLevel level,Collection<BlockPos> positions){
        if(positions.isEmpty())return false;
        int minX=Integer.MAX_VALUE,maxX=Integer.MIN_VALUE,minZ=Integer.MAX_VALUE,maxZ=Integer.MIN_VALUE;
        for(var p:positions){minX=Math.min(minX,p.getX());maxX=Math.max(maxX,p.getX());minZ=Math.min(minZ,p.getZ());maxZ=Math.max(maxZ,p.getZ());}
        for(int gx=Math.floorDiv(minX-96,SPACING);gx<=Math.floorDiv(maxX+32,SPACING);gx++)
            for(int gz=Math.floorDiv(minZ-96,SPACING);gz<=Math.floorDiv(maxZ+32,SPACING);gz++){
                var blocks=planned(level,gx,gz).blocks();
                for(var p:positions)if(blocks.containsKey(p))return true;
            }
        return false;
    }

    private static Map<BlockPos, BlockState> candidate(WorldGenLevel level, int gx, int gz) {
        return candidate(level, gx, gz, null);
    }

    /** Bounded search using the same seed, biome and slope checks as natural generation. */
    public static Map<BlockPos, BlockState> findNearby(WorldGenLevel level, BlockPos origin, Kind requested) {
        if (requested == Kind.TOWER) {
            var site = SmartDungeonGeneration.findNearby(level, origin);
            if (site.isEmpty()) { return Map.of(); }
            var local = new BlockPos(2, 30, 0);
            return Map.of(site.get().world(local), SmartDungeonEntrance.original().get(local).rotate(site.get().rotation()));
        }
        int cx = Math.floorDiv(origin.getX(), SPACING), cz = Math.floorDiv(origin.getZ(), SPACING);
        for (int radius = 0; radius <= 32; radius++) {
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != radius) { continue; }
                    var plan = candidate(level, cx + dx, cz + dz, requested);
                    if (!plan.isEmpty()) {
                        if(requested==Kind.WELL){
                            Map<Integer,Integer> floors=new HashMap<>();
                            for(var e:plan.entrySet())if(!e.getValue().isAir())floors.merge(e.getKey().getY(),1,Integer::sum);
                            int rim=floors.entrySet().stream().max(Map.Entry.comparingByValue()).orElseThrow().getKey();
                            Map<BlockPos,BlockState> arrival=new LinkedHashMap<>();
                            for(var e:plan.entrySet())if(e.getKey().getY()==rim)arrival.put(e.getKey(),e.getValue());
                            return arrival;
                        }
                        return plan;
                    }
                }
            }
        }
        return Map.of();
    }

    private static Map<BlockPos, BlockState> candidate(WorldGenLevel level, int gx, int gz, Kind requested) {
        Map<BlockPos,BlockState> combined=new LinkedHashMap<>();
        for(int slot=0;slot<CANDIDATE_SLOTS;slot++){
            var plan=candidate(level,gx,gz,requested,slot);
            if(requested!=null&&!plan.isEmpty())return plan;
            combined.putAll(plan);
        }
        return Collections.unmodifiableMap(combined);
    }

    private static Map<BlockPos, BlockState> candidate(WorldGenLevel level,int gx,int gz,Kind requested,int slot){
        var random = RandomSource.create(level.getSeed() ^ gx * 2349782341L ^ gz * 918273647L ^ 0x5255494E53L ^ slot * 0x5345434f4e44L);
        if (random.nextFloat() >= CANDIDATE_CHANCE) { return Map.of(); }
        int x = gx * SPACING + 24 + slot * 48 + random.nextInt(9) - 4, z = gz * SPACING + 48 + random.nextInt(25) - 12;
        // Check the biome from its noise sampler without asking for any neighboring chunks.
        for (int dx : new int[] {-16, 0, 16}) {
            for (int dz : new int[] {-16, 0, 16}) {
                if (!SmartFracturedTerrain.isFracturedBiome(level, x + dx, z + dz)) { return Map.of(); }
            }
        }
        int roll = random.nextInt(SELECTION_WEIGHT);
        Kind kind = selection(roll);
        if (requested != null && requested != kind) { return Map.of(); }
        if(SmartDesolateVillages.reserved(level,x,z,20))return Map.of();
        Map<Long, Integer> heights = new HashMap<>();
        IntBinaryOperator ground = (px, pz) -> heights.computeIfAbsent(net.minecraft.world.level.ChunkPos.asLong(px, pz),
                ignored -> SmartFracturedTerrain.baseHeight(level, px, pz));
        int y = ground.applyAsInt(x, z) + 1;
        if(ground.applyAsInt(x,z)<=SmartFracturedTerrain.DARKGOCUM_LEVEL)return Map.of();
        if(kind==Kind.WELL||kind==Kind.LAMP){
            var fitted=SmartDesolateVillages.fit(new BlockPos(x,0,z),kind==Kind.WELL?11:4,kind==Kind.WELL?11:4,ground,8);
            if(fitted==null)return Map.of();y=fitted.getY();
        }
        int low = y, high = y;
        for (int dx : new int[] {-6, 6}) {
            for (int dz : new int[] {-6, 6}) { int height = ground.applyAsInt(x + dx, z + dz); low = Math.min(low, height); high = Math.max(high, height); }
        }
        if (high - low > (kind == Kind.MONUMENT ? 9 : 16)) { return Map.of(); }
        long structureSeed = random.nextLong();
        var result=kind == Kind.ARCH ? SmartBrokenArch.onTerrain(new BlockPos(x, y, z), structureSeed, ground)
                : blueprint(new BlockPos(x, y, z), kind, structureSeed, ground);
        if(kind==Kind.LAMP&&!SmartDesolateVillages.dryFootprint(result,ground,12))return Map.of();
        if(SmartDungeonGeneration.conflictsWithEntrance(level,result.keySet()))return Map.of();
        if(SmartFracturedIslands.conflictsWithSurfaceRuins(level,result))return Map.of();
        var checked=new HashSet<Long>();
        for(var p:result.keySet())if(checked.add(net.minecraft.world.level.ChunkPos.asLong(p.getX()>>2,p.getZ()>>2))
                &&!SmartFracturedTerrain.isFracturedBiome(level,p.getX(),p.getZ()))return Map.of();
        return result;
    }

    public static Map<BlockPos, BlockState> blueprint(BlockPos origin, Kind kind, long seed, IntBinaryOperator ground) {
        var builder = new Builder(origin, ground);
        switch (kind) {
            case WELL -> builder.blocks.putAll(SmartDesolateRuins.well(origin,seed,ground));
            case LAMP -> builder.blocks.putAll(SmartDesolateRuins.lamp(origin,seed,ground));
            case ARCH -> builder.blocks.putAll(SmartBrokenArch.blueprint(origin, seed, ground));
            case TOWER -> {
                int height = 20 + Math.floorMod(seed, 9);
                for (int x : new int[] {-2, 2}) {
                    for (int z : new int[] {-2, 2}) {
                        builder.support(x, z, 0);
                        for (int y = 0; y < height - (x == 2 && z == 2 ? 5 : 0); y++) {
                            builder.put(x, y, z, y % 6 == 3 ? ModBlocks.SMART_RUNE_BRICKS.get() : ModBlocks.SMART_PILLAR.get());
                        }
                    }
                }
                for (int y = 0; y < height; y += 6) {
                    for (int x = -3; x <= 3; x++) {
                        for (int z = -3; z <= 3; z++) {
                            if (x == 0 && z == 0 || y > 12 && x > 0 && z > 0) { continue; }
                            builder.put(x, y, z, ModBlocks.SMART_POLISHED_STONE.get());
                        }
                    }
                }
                for (int y = 0; y < height - 3; y++) { builder.put(0, y, 0, y % 5 == 0 ? ModBlocks.SMART_RESONATOR.get() : ModBlocks.SMART_PILLAR.get()); }
                builder.support(0, 0, 0);
            }
            case BRIDGE -> {
                builder.blocks.putAll(SmartDesolateRuins.bridge(origin,seed,ground));
            }
            case MONUMENT -> {
                for (int x = -10; x <= 10; x++) {
                    for (int z = -10; z <= 10; z++) {
                        if (x * x + z * z > 118) { continue; }
                        builder.support(x, z, 0);
                        builder.put(x, 0, z, Math.abs(x) == Math.abs(z) ? ModBlocks.SMART_RUNE_BRICKS.get() : ModBlocks.SMART_ANCIENT_BRICKS.get());
                    }
                }
                for (int i = 0; i < 8; i++) {
                    int x = (int) Math.round(Math.cos(i * Math.PI / 4) * 8), z = (int) Math.round(Math.sin(i * Math.PI / 4) * 8);
                    int height = 17 + Math.floorMod(seed + i * 23, 10);
                    for (int dx = 0; dx <= 1; dx++) {
                        for (int dz = 0; dz <= 1; dz++) {
                            for (int y = 1; y <= height; y++) { builder.put(x + dx, y, z + dz, y % 7 == 0 ? ModBlocks.SMART_RUNE_BRICKS.get() : ModBlocks.SMART_PILLAR.get()); }
                        }
                    }
                }
            }
        }
        return Collections.unmodifiableMap(builder.blocks);
    }

    private static final class Builder {
        final BlockPos origin; final IntBinaryOperator ground;
        final Map<BlockPos, BlockState> blocks = new LinkedHashMap<>();
        Builder(BlockPos origin, IntBinaryOperator ground) { this.origin = origin; this.ground = ground; }
        void put(int x, int y, int z, Block block) { blocks.put(origin.offset(x, y, z), block.defaultBlockState()); }
        void support(int x, int z, int top) {
            int bottom = ground.applyAsInt(origin.getX() + x, origin.getZ() + z) + 1 - origin.getY();
            for (int y = bottom; y < top; y++) { put(x, y, z, ModBlocks.SMART_POLISHED_STONE.get()); }
        }
    }
}
