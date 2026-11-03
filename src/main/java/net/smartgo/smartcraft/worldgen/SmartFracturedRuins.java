package net.smartgo.smartcraft.worldgen;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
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
    public enum Kind { ARCH, TOWER, BRIDGE, MONUMENT }
    private static final int SPACING = 112;
    private static final Map<ServerLevel, ConcurrentHashMap<Long, Map<BlockPos, BlockState>>> CACHE = new WeakHashMap<>();

    public static boolean place(WorldGenLevel level, BlockPos origin) {
        int minX = origin.getX() & ~15, minZ = origin.getZ() & ~15;
        boolean placed = false;
        ConcurrentHashMap<Long, Map<BlockPos, BlockState>> cache;
        synchronized (CACHE) { cache = CACHE.computeIfAbsent(level.getLevel(), ignored -> new ConcurrentHashMap<>()); }
        if (cache.size() > 512) { cache.clear(); }
        for (int gx = Math.floorDiv(minX - 48, SPACING); gx <= Math.floorDiv(minX + 63, SPACING); gx++) {
            for (int gz = Math.floorDiv(minZ - 48, SPACING); gz <= Math.floorDiv(minZ + 63, SPACING); gz++) {
                final int gridX = gx, gridZ = gz;
                var plan = cache.computeIfAbsent(net.minecraft.world.level.ChunkPos.asLong(gx, gz),
                        ignored -> candidate(level, gridX, gridZ));
                for (var entry : plan.entrySet()) {
                    BlockPos pos = entry.getKey();
                    if (pos.getX() < minX || pos.getX() >= minX + 16 || pos.getZ() < minZ || pos.getZ() >= minZ + 16
                            || level.isOutsideBuildHeight(pos) || !level.getBiome(pos).is(SmartFracturedTerrain.BIOME)) { continue; }
                    var existing = level.getBlockState(pos);
                    if (existing.isAir() || SmartFracturedTerrain.natural(existing) || existing.is(ModBlocks.SMART_CRYSTAL.get())) {
                        level.setBlock(pos, entry.getValue(), 2); placed = true;
                    }
                }
            }
        }
        return placed;
    }

    private static Map<BlockPos, BlockState> candidate(WorldGenLevel level, int gx, int gz) {
        var random = RandomSource.create(level.getSeed() ^ gx * 2349782341L ^ gz * 918273647L ^ 0x5255494E53L);
        if (random.nextFloat() > 0.55F) { return Map.of(); }
        int x = gx * SPACING + 56 + random.nextInt(33) - 16, z = gz * SPACING + 56 + random.nextInt(33) - 16;
        // Check the biome from its noise sampler without asking for any neighboring chunks.
        var server = level.getLevel();
        var source = server.getChunkSource().getGenerator().getBiomeSource();
        for (int dx : new int[] {-16, 0, 16}) {
            for (int dz : new int[] {-16, 0, 16}) {
                if (!source.getNoiseBiome((x + dx) >> 2, 16, (z + dz) >> 2,
                        server.getChunkSource().randomState().sampler()).is(SmartFracturedTerrain.BIOME)) { return Map.of(); }
            }
        }
        int roll = random.nextInt(100);
        // Suspended architecture is now owned by the separated compact-island generator.
        if (roll >= 86 && roll < 96) { return Map.of(); }
        Kind kind = roll < 38 ? Kind.ARCH : roll < 64 ? Kind.TOWER : roll < 86 ? Kind.BRIDGE
                : Kind.MONUMENT;
        Map<Long, Integer> heights = new HashMap<>();
        IntBinaryOperator ground = (px, pz) -> heights.computeIfAbsent(net.minecraft.world.level.ChunkPos.asLong(px, pz),
                ignored -> SmartFracturedTerrain.baseHeight(level, px, pz));
        int y = ground.applyAsInt(x, z) + 1;
        int low = y, high = y;
        for (int dx : new int[] {-6, 6}) {
            for (int dz : new int[] {-6, 6}) { int height = ground.applyAsInt(x + dx, z + dz); low = Math.min(low, height); high = Math.max(high, height); }
        }
        if (high - low > (kind == Kind.MONUMENT ? 9 : 16)) { return Map.of(); }
        return blueprint(new BlockPos(x, y, z), kind, random.nextLong(), ground);
    }

    public static Map<BlockPos, BlockState> blueprint(BlockPos origin, Kind kind, long seed, IntBinaryOperator ground) {
        var builder = new Builder(origin, ground);
        switch (kind) {
            case ARCH -> {
                for (int side : new int[] {-1, 1}) {
                    for (int x = -1; x <= 1; x++) {
                        for (int z = -1; z <= 1; z++) {
                            int px = side * 5 + x;
                            builder.support(px, z, 0);
                            for (int y = 0; y <= 7; y++) { builder.put(px, y, z, y == 3 ? ModBlocks.SMART_RUNE_BRICKS.get() : ModBlocks.SMART_ANCIENT_BRICKS.get()); }
                        }
                    }
                }
                for (int x = -5; x <= 5; x++) {
                    if (x == 0 || x == 1) { continue; } // Broken crown, with each half attached to its column.
                    int top = 12 - (int) Math.round(x * x * 4 / 25.0);
                    int previous = 12 - (int) Math.round((Math.abs(x) + 1) * (Math.abs(x) + 1) * 4 / 25.0);
                    for (int y = Math.max(8, previous); y <= top + 1; y++) {
                        for (int z = -1; z <= 1; z++) { builder.put(x, y, z, ModBlocks.SMART_ANCIENT_BRICKS.get()); }
                    }
                }
            }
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
                for (int x : new int[] {-9, 9}) {
                    for (int z : new int[] {-2, 2}) {
                        builder.support(x, z, 0);
                        for (int y = 0; y <= 8; y++) { builder.put(x, y, z, ModBlocks.SMART_PILLAR.get()); }
                    }
                }
                for (int x = -12; x <= 12; x++) {
                    if (Math.abs(x) <= 2) { continue; }
                    for (int z = -2; z <= 2; z++) { builder.put(x, 8, z, ModBlocks.SMART_ANCIENT_BRICKS.get()); }
                    for (int z : new int[] {-2, 2}) { builder.put(x, 9, z, Math.abs(x) == 9 ? ModBlocks.SMART_RUNE_BRICKS.get() : ModBlocks.SMART_POLISHED_STONE.get()); }
                }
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
