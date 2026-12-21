package net.smartgo.smartcraft.worldgen;

import java.util.*;
import java.util.function.IntBinaryOperator;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.smartgo.smartcraft.block.ModBlocks;

/** Complete mountain crossings, planned without loading neighbors and placed one chunk at a time. */
public final class SmartFracturedBridges {
    private static final int SPACING = 96;
    private static final com.google.common.cache.Cache<ServerLevel, com.google.common.cache.Cache<Long, SmartStructurePlan>> CACHE =
            com.google.common.cache.CacheBuilder.newBuilder().weakKeys().build();

    public static boolean place(WorldGenLevel level, BlockPos origin) {
        int minX = origin.getX() & ~15, minZ = origin.getZ() & ~15;
        var cache = SmartWorldgenCache.get(CACHE, level.getLevel(), () -> SmartWorldgenCache.bounded(192));
        boolean placed = false;
        for (int gx = Math.floorDiv(minX - 128, SPACING); gx <= Math.floorDiv(minX + 143, SPACING); gx++) {
            for (int gz = Math.floorDiv(minZ - 128, SPACING); gz <= Math.floorDiv(minZ + 143, SPACING); gz++) {
                final int gridX = gx, gridZ = gz;
                var plan = SmartWorldgenCache.get(cache, net.minecraft.world.level.ChunkPos.asLong(gx, gz),
                        () -> new SmartStructurePlan(candidate(level, gridX, gridZ)));
                for (var entry : plan.slice(minX >> 4, minZ >> 4)) {
                    BlockPos pos = entry.getKey();
                    if (level.isOutsideBuildHeight(pos)) { continue; }
                    var existing = level.getBlockState(pos);
                    if (existing.isAir() || SmartFracturedTerrain.natural(existing)) {
                        if (!existing.equals(entry.getValue())) { level.setBlock(pos, entry.getValue(), 2); }
                        placed = true;
                    }
                }
            }
        }
        return placed;
    }

    private static Map<BlockPos, BlockState> candidate(WorldGenLevel level, int gx, int gz) {
        var random = RandomSource.create(level.getSeed() ^ gx * 73428767L ^ gz * 912931L ^ 0x425249444745L);
        var heights = new HashMap<Long, Integer>();
        IntBinaryOperator ground = (x, z) -> heights.computeIfAbsent(net.minecraft.world.level.ChunkPos.asLong(x, z),
                key -> SmartFracturedTerrain.baseHeight(level, x, z));
        if (random.nextFloat() < 0.05F) { return Map.of(); }
        for (int attempt = 0; attempt < 40; attempt++) {
            int x = gx * SPACING + SPACING / 2 + random.nextInt(97) - 48;
            int z = gz * SPACING + SPACING / 2 + random.nextInt(97) - 48;
            boolean alongX = random.nextBoolean();
            if (ground.applyAsInt(x, z) > SmartFracturedTerrain.DARKGOCUM_LEVEL) { continue; }
            int left = 0, right = 0;
            int bankHeight = SmartFracturedTerrain.DARKGOCUM_LEVEL + 7 + random.nextInt(22);
            for (int d = 12; d <= 72; d++) {
                if (left == 0 && ground.applyAsInt(x - (alongX ? d : 0), z - (alongX ? 0 : d)) >= bankHeight) { left = d; }
                if (right == 0 && ground.applyAsInt(x + (alongX ? d : 0), z + (alongX ? 0 : d)) >= bankHeight) { right = d; }
                if (left != 0 && right != 0) { break; }
            }
            if (left == 0 || right == 0) { continue; }
            var plan = blueprint(new BlockPos(x, 0, z), alongX, left, right, ground, random.nextLong());
            boolean biomeSafe = !plan.isEmpty();
            var checkedBiomes = new HashSet<Long>();
            for (var pos : plan.keySet()) {
                if (!checkedBiomes.add(net.minecraft.world.level.ChunkPos.asLong(pos.getX() >> 2, pos.getZ() >> 2))) { continue; }
                if (!SmartFracturedTerrain.isFracturedBiome(level, pos.getX(), pos.getZ())) {
                    biomeSafe = false; break;
                }
            }
            if (biomeSafe && !SmartDungeonGeneration.conflictsWithEntrance(level,plan.keySet())
                    && !SmartDesolateVillages.conflicts(level,plan.keySet()) && !SmartFracturedRuins.conflicts(level,plan.keySet())) { return plan; }
        }
        return Map.of();
    }

    public static Map<BlockPos, BlockState> blueprint(BlockPos center, boolean alongX, int left, int right,
                                                     IntBinaryOperator ground) {
        return blueprint(center, alongX, left, right, ground, 0L);
    }

    public static Map<BlockPos, BlockState> blueprint(BlockPos center, boolean alongX, int left, int right,
                                                     IntBinaryOperator ground, long seed) {
        int start = ground.applyAsInt(center.getX() - (alongX ? left : 0), center.getZ() - (alongX ? 0 : left));
        int end = ground.applyAsInt(center.getX() + (alongX ? right : 0), center.getZ() + (alongX ? 0 : right));
        int water = SmartFracturedTerrain.DARKGOCUM_LEVEL;
        if (left < 8 || right < 8 || Math.min(start, end) < water + 5
                || Math.abs(start - end) > (left + right) / 3) { return Map.of(); }
        var plan = new LinkedHashMap<BlockPos, BlockState>();
        int deepest = 0;
        int baseWidth = 3 + (int) (SmartFracturedTerrain.unit(seed + 91, center.getX(), center.getZ()) * 3);
        for (int t = -left; t <= right; t++) {
            double progress = (t + left) / (double) (left + right);
            int deck = (int) Math.round(start + (end - start) * progress + Math.sin(progress * Math.PI) * 2);
            double wear = SmartFracturedTerrain.noise(seed + 47, t, 0, 6);
            int width = Math.max(3, baseWidth + (int) Math.round(wear * 2));
            for (int w = -width; w <= width; w++) {
                int x = center.getX() + (alongX ? t : w), z = center.getZ() + (alongX ? w : t);
                int floor = ground.applyAsInt(x, z);
                if (Math.abs(w) <= 1 && floor > deck) { return Map.of(); }
                deepest = Math.max(deepest, deck - floor);
                double roll = SmartFracturedTerrain.unit(seed + 13, x, z);
                // Preserve a walkable spine while eroding chunks from the broader shoulders.
                if (Math.abs(w) > 1 && (floor > deck || roll < 0.15 + Math.abs(w) * 0.035)) { continue; }
                var material = roll < 0.38 ? ModBlocks.SMART_BROKEN_PAVEMENT.get()
                        : roll < 0.62 ? ModBlocks.SMART_ANCIENT_BRICKS.get()
                        : roll < 0.78 ? ModBlocks.SMART_ASH.get()
                        : roll < 0.94 ? ModBlocks.SMART_RUINED_METAL.get() : ModBlocks.SMART_RUNE_BRICKS.get();
                plan.put(new BlockPos(x, deck, z), material.defaultBlockState());
                int depth = 2 + (int) Math.round((1 - Math.abs(w) / (double) (width + 1)) * (3 + wear * 2));
                int bankDistance = Math.min(t + left, right - t);
                int bottom = Math.max(water + 1, bankDistance < 5 ? floor + 1 : deck - depth);
                for (int y = bottom; y < deck; y++) {
                    var rock = SmartFracturedTerrain.unit(seed + y, x, z) < 0.20
                            ? ModBlocks.SMART_BROKEN_PAVEMENT.get() : ModBlocks.SMART_ASH.get();
                    plan.put(new BlockPos(x, y, z), rock.defaultBlockState());
                }
                // Broken parapets, corroded ribs and occasional dormant technology.
                if (Math.abs(w) == width && roll > 0.40) {
                    int height = roll > 0.88 ? 3 : 1;
                    for (int y = 1; y <= height; y++) {
                        var detail = y == 3 ? ModBlocks.SMART_RESONATOR.get()
                                : roll > 0.70 ? ModBlocks.SMART_RUINED_METAL.get() : ModBlocks.SMART_ANCIENT_WALL.get();
                        plan.put(new BlockPos(x, deck + y, z), detail.defaultBlockState());
                    }
                }
            }
        }
        return deepest >= 10 ? Collections.unmodifiableMap(plan) : Map.of();
    }
}
