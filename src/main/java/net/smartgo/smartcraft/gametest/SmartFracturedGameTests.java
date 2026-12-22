package net.smartgo.smartcraft.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.block.ModBlocks;
import net.smartgo.smartcraft.dimension.SmartDimensionTravel;
import net.smartgo.smartcraft.worldgen.*;

@GameTestHolder(SmartCraft.MOD_ID)
@PrefixGameTestTemplate(false)
public class SmartFracturedGameTests {
    @GameTest(template = "test/ritual_empty", batch = "smart_fractured", timeoutTicks = 100)
    public static void mountainBridgesCrossValleysAndRejectUnevenBanks(GameTestHelper helper) {
        for (boolean alongX : new boolean[] {true, false}) {
            java.util.function.IntBinaryOperator ground = (x, z) -> Math.abs(alongX ? x : z) >= 18 ? 78 : 44;
            var plan = SmartFracturedBridges.blueprint(BlockPos.ZERO, alongX, 18, 18, ground);
            helper.assertTrue(!plan.isEmpty(), "A deep valley with matching banks must receive a bridge");
            for (int t = -18; t <= 18; t++) {
                int deck = 78 + (int) Math.round(Math.sin((t + 18) / 36.0 * Math.PI) * 2);
                for (int w = -1; w <= 1; w++) {
                    var pos = new BlockPos(alongX ? t : w, deck, alongX ? w : t);
                    helper.assertTrue(plan.containsKey(pos), "Walking deck must be continuous across chunk borders");
                    helper.assertTrue(!plan.containsKey(pos.above()) && !plan.containsKey(pos.above(2)),
                            "Walking route must have clear headroom");
                }
            }
            helper.assertTrue(plan.keySet().stream().allMatch(p -> p.getY() > SmartFracturedTerrain.DARKGOCUM_LEVEL),
                    "Even the eroded underside must remain above Darkgocum");
            helper.assertTrue(plan.equals(SmartFracturedBridges.blueprint(BlockPos.ZERO, alongX, 18, 18, ground)),
                    "Chunk slices must share the same deterministic blueprint");
            helper.assertTrue(!plan.equals(SmartFracturedBridges.blueprint(BlockPos.ZERO, alongX, 18, 18, ground, 1234)),
                    "Different seeds must vary the silhouette and damage");
            var higher = SmartFracturedBridges.blueprint(BlockPos.ZERO, alongX, 18, 18,
                    (x, z) -> ground.applyAsInt(x, z) + 12);
            helper.assertTrue(higher.containsKey(new BlockPos(0, 92, 0)), "Higher mountains must raise the crossing");
        }
        helper.assertTrue(SmartFracturedBridges.blueprint(BlockPos.ZERO, true, 18, 18,
                (x, z) -> x <= -18 ? 100 : x >= 18 ? 74 : 44).isEmpty(), "Reject banks with an inaccessible height difference");
        helper.assertTrue(SmartFracturedBridges.blueprint(BlockPos.ZERO, true, 18, 18,
                (x, z) -> 78).isEmpty(), "Do not put valley bridges on flat land");
        helper.succeed();
    }

    @GameTest(template = "test/ritual_empty", batch = "smart_fractured", timeoutTicks = 100)
    public static void exclusiveGroundIntermixesFourMaterialsBlockByBlock(GameTestHelper helper) {
        var materials = new java.util.HashSet<net.minecraft.world.level.block.Block>();
        int coherent = 0, samples = 0, soilCount = 0, brokenCount = 0, ancientCount = 0, metalCount = 0;
        for (int x = -128; x <= 128; x += 4) {
            for (int z = -128; z <= 128; z += 4) {
                var state = SmartFracturedTerrain.surface(12345, x, z);
                helper.assertTrue(SmartFracturedTerrain.isSurface(state), "Ground must use only its four dedicated materials");
                materials.add(state.getBlock()); samples++;
                if (state.is(ModBlocks.SMART_FRACTURED_SOIL.get())) { soilCount++; }
                if (state.is(ModBlocks.SMART_BROKEN_PAVEMENT.get())) { brokenCount++; }
                if (state.is(ModBlocks.SMART_ANCIENT_PAVEMENT.get())) { ancientCount++; }
                if (state.is(ModBlocks.SMART_RUINED_METAL.get())) { metalCount++; }
                helper.assertTrue(state.equals(SmartFracturedTerrain.surface(12345, x, z)), "The random-looking mix must be stable for the same seed and coordinates");
                if (state.equals(SmartFracturedTerrain.surface(12345, x + 1, z))) { coherent++; }
            }
        }
        helper.assertTrue(materials.equals(java.util.Set.of(ModBlocks.SMART_FRACTURED_SOIL.get(),
                        ModBlocks.SMART_ANCIENT_PAVEMENT.get(), ModBlocks.SMART_BROKEN_PAVEMENT.get(), ModBlocks.SMART_RUINED_METAL.get()))
                        && coherent > samples * 0.20 && coherent < samples * 0.50,
                "Neighboring blocks must frequently change material instead of forming large uniform patches");
        helper.assertTrue(Math.abs(soilCount / (double) samples - 0.40) < 0.03
                        && Math.abs(brokenCount / (double) samples - 0.30) < 0.03
                        && Math.abs(ancientCount / (double) samples - 0.20) < 0.03
                        && Math.abs(metalCount / (double) samples - 0.10) < 0.03,
                "The mixed ground must approximate 40% soil, 30% broken paving, 20% ancient paving and 10% ruined metal");
        for (int tile = -3; tile <= 3; tile++) {
            var local = new java.util.HashSet<net.minecraft.world.level.block.Block>();
            for (int x = 0; x < 8; x++) {
                for (int z = 0; z < 8; z++) { local.add(SmartFracturedTerrain.surface(12345, tile * 32 + x, tile * 17 + z).getBlock()); }
            }
            helper.assertTrue(local.size() == 4, "Small ground areas must contain all four intermingled materials");
        }
        helper.succeed();
    }
    @GameTest(template = "test/ritual_empty", batch = "smart_fractured", timeoutTicks = 100)
    public static void architecturalIslandsHaveCornicesCapitalsAndDifferentRuins(GameTestHelper helper) {
        var profiles = new java.util.HashSet<Integer>();
        for (int style = 0; style < 3; style++) {
            var island = new SmartFracturedIslands.Island(new BlockPos(0, 150, 0), 12, 10, style, 7, true, true, style);
            var plan = SmartFracturedIslands.blueprint(island);
            helper.assertTrue(plan.equals(SmartFracturedIslands.blueprint(island)), "Architecture must remain stable across chunk slices");
            int stairs = 0, slabs = 0, walls = 0, runes = 0, crystals = 0, high = 0, emitters = 0, floatingRock = 0;
            for (var entry : plan.entrySet()) {
                var state = entry.getValue();
                helper.assertTrue(!SmartFracturedTerrain.isSurface(state) && !state.is(ModBlocks.SMART_STONE.get())
                                && !state.is(ModBlocks.SMART_FRACTURED_STONE.get()),
                        "Island rock must use its own floating stone, never mainland ground or ordinary Smart rock");
                if (state.is(ModBlocks.SMART_FLOATING_STONE.get())) { floatingRock++; }
                if (state.is(ModBlocks.SMART_ANCIENT_STAIRS.get())) { stairs++; }
                if (state.is(ModBlocks.SMART_ANCIENT_SLAB.get())) { slabs++; }
                if (state.is(ModBlocks.SMART_ANCIENT_WALL.get())) { walls++; }
                if (state.is(ModBlocks.SMART_RUNE_BRICKS.get())) { runes++; }
                if (state.is(ModBlocks.SMART_FRACTURED_CRYSTAL.get())) { crystals++; }
                if (state.is(ModBlocks.SMART_ENERGY_EMITTER.get())) { emitters++; }
                high = Math.max(high, entry.getKey().getY());
            }
            profiles.add(plan.size());
            helper.assertTrue(stairs > 20 && slabs > 10 && walls > 3 && runes > 3 && crystals > 0 && high >= 161 && emitters == 1 && floatingRock > 200,
                    "Each architectural layout needs a cornice, broad capitals, walls, runes, crystals and one controller");
        }
        helper.assertTrue(profiles.size() == 3, "Complex court, tower and broken-arch variants must have different compositions");
        helper.succeed();
    }
    @GameTest(template = "test/ritual_empty", batch = "smart_fractured", timeoutTicks = 200)
    public static void compactIslandsStaySeparatedAndTaperBelow(GameTestHelper helper) {
        var islands = new java.util.ArrayList<SmartFracturedIslands.Island>();
        int energy = 0, ruins = 0, groups = 0;
        for (int x = -5; x <= 5; x++) {
            for (int z = -5; z <= 5; z++) {
                var group = SmartFracturedIslands.islands(12345, x, z);
                if (group.size() > 1) { groups++; }
                islands.addAll(group);
            }
        }
        // With this seed an island used to hang from the lake bed, its base drowned in the Darkgocum.
        var overLakes = new java.util.ArrayList<>(islands);
        overLakes.addAll(SmartFracturedIslands.islands(9168122364411707371L, 112, -121));
        helper.assertTrue(overLakes.size() > islands.size(), "The island that used to be drowned still exists");
        for (var island : overLakes) {
            helper.assertTrue(island.center().getY() + 3 - island.thickness() > SmartFracturedTerrain.DARKGOCUM_LEVEL,
                    "No island may touch the Darkgocum lakes: " + island);
        }
        for (var island : islands) {
            if (island.energy()) { energy++; }
            if (island.ruins()) { ruins++; }
            int low = 999, high = -999, deepArea = 0, surfaceArea = 0;
            var heights = new java.util.HashSet<Integer>();
            for (int x = -island.radius(); x <= island.radius(); x++) {
                for (int z = -island.radius(); z <= island.radius(); z++) {
                    var column = SmartFracturedIslands.column(island, x, z);
                    if (column == null) { continue; }
                    helper.assertTrue(column.top() - column.bottom() + 1 <= 15, "Rock columns must remain proportional to the wider islands");
                    low = Math.min(low, column.bottom()); high = Math.max(high, column.top());
                    heights.add(column.top()); surfaceArea++;
                    if (column.top() - column.bottom() + 1 >= island.thickness() - 1) { deepArea++; }
                }
            }
            helper.assertTrue(high - low + 1 == island.thickness() && heights.size() > 1 && deepArea < surfaceArea * 3 / 4,
                    "The crown must be uneven, thickness 7-15, and underside tapered: " + island
                            + "; height=" + (high - low + 1) + ", levels=" + heights.size() + ", deep=" + deepArea + "/" + surfaceArea);
            helper.assertTrue(island.radius() * 2 >= 16 && island.radius() * 2 <= (SmartMonumentalTower.isSelected(island) ? 40 : 32),
                    "Only rare tower islands may widen beyond the normal 16-32 block diameter");
            for (var other : islands) {
                if (other == island) { continue; }
                helper.assertTrue(Math.hypot(island.center().getX() - other.center().getX(),
                        island.center().getZ() - other.center().getZ()) > island.radius() + other.radius() + 5,
                        "Separate islands must have visible gaps, including across neighboring cells");
            }
        }
        helper.assertTrue(groups > 5 && ruins > islands.size() / 3 && energy == islands.size(),
                "The distribution must include small groups, architectural islands and energy on every island");
        helper.succeed();
    }

    @GameTest(template = "test/ritual_empty", batch = "smart_fractured", timeoutTicks = 400)
    public static void compactIslandBlueprintSurvivesRealChunkSeams(GameTestHelper helper) {
        ServerLevel level = helper.getLevel().getServer().getLevel(SmartDimensionTravel.SMART);
        var source = level.getChunkSource().getGenerator().getBiomeSource();
        var sampler = level.getChunkSource().randomState().sampler();
        BlockPos interior = findInterior(level, true);
        int gridX = Math.floorDiv(interior.getX(), SmartFracturedIslands.SPACING);
        int gridZ = Math.floorDiv(interior.getZ(), SmartFracturedIslands.SPACING);
        for (int cx = gridX - 8; cx <= gridX + 8; cx++) {
            for (int cz = gridZ - 8; cz <= gridZ + 8; cz++) {
                for (var island : SmartFracturedIslands.islands(level.getSeed(), cx, cz)) {
                    boolean fits = island.ruins() && island.energy();
                    for (int x = -16; x <= 16; x += 4) {
                        for (int z = -16; z <= 16; z += 4) {
                            int wx = island.center().getX() + x, wz = island.center().getZ() + z;
                            fits &= source.getNoiseBiome(wx >> 2, 16, wz >> 2, sampler).is(SmartFracturedTerrain.BIOME)
                                    && SmartFracturedTerrain.profile(level.getSeed(), wx, wz).height()
                                    <= island.center().getY() - island.thickness() - SmartFracturedIslands.MIN_TERRAIN_CLEARANCE;
                        }
                    }
                    if (!fits) { continue; }
                    var plan = SmartFracturedIslands.blueprint(island);
                    var chunks = new java.util.HashSet<net.minecraft.world.level.ChunkPos>();
                    for (var pos : plan.keySet()) { chunks.add(new net.minecraft.world.level.ChunkPos(pos)); }
                    if (chunks.size() < 2) { continue; }
                    // This test must generate NEW chunks, rather than inspect an island saved by an earlier build.
                    boolean explored = false;
                    for (var chunk : chunks) {
                        explored |= level.hasChunk(chunk.x, chunk.z)
                                || level.getChunkSource().chunkMap.read(chunk).join().isPresent();
                    }
                    if (explored) { continue; }
                    for (var chunk : chunks) { level.getChunk(chunk.x, chunk.z); }
                    int matches = 0, architecture = 0;
                    var mismatches = new java.util.HashMap<String, Integer>();
                    for (var entry : plan.entrySet()) {
                        var actual = level.getBlockState(entry.getKey());
                        if (actual.equals(entry.getValue())) { matches++; }
                        else { mismatches.merge(actual.toString(), 1, Integer::sum); }
                        if (actual.is(ModBlocks.SMART_ANCIENT_BRICKS.get()) || actual.is(ModBlocks.SMART_RUNE_BRICKS.get())) { architecture++; }
                    }
                    helper.assertTrue(matches > plan.size() * 0.97 && architecture > 10,
                            "Real chunk generation must preserve the seeded island and its ruins across seams: "
                                    + island.center() + "; matches=" + matches + "/" + plan.size()
                                    + ", architecture=" + architecture + ", other=" + mismatches);
                    int emitters = 0;
                    for (var entry : plan.entrySet()) {
                        if (!entry.getValue().is(ModBlocks.SMART_ENERGY_EMITTER.get())) { continue; }
                        emitters++;
                        helper.assertTrue(level.getBlockEntity(entry.getKey()) instanceof
                                        net.smartgo.smartcraft.block.entity.SmartEnergyEmitterBlockEntity controller
                                        && controller.rays().equals(SmartIslandEnergy.layout(island, entry.getKey(), false))
                                        && !controller.rays().isEmpty(),
                                "Natural protochunk generation must configure and retain the island's single beam controller");
                    }
                    helper.assertTrue(emitters == 1, "A naturally generated special island must have exactly one emitter");
                    var emitterPos = island.center().above(4);
                    level.setBlock(emitterPos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2);
                    helper.assertTrue(net.smartgo.smartcraft.dimension.SmartIslandEnergyRetrofit.restore(level, island)
                                    && level.getBlockEntity(emitterPos) instanceof
                                    net.smartgo.smartcraft.block.entity.SmartEnergyEmitterBlockEntity restored
                                    && restored.rays().size() == 1,
                            "Existing recognized compact islands must gain their missing central light");
                    helper.assertTrue(!net.smartgo.smartcraft.dimension.SmartIslandEnergyRetrofit.restore(level, island),
                            "Loading an island again must not duplicate its emitter");
                    helper.succeed(); return;
                }
            }
        }
        throw new IllegalStateException("No compact architectural island found for new-chunk verification");
    }

    @GameTest(template = "test/ritual_empty", batch = "smart_fractured", timeoutTicks = 200)
    public static void terrainHasMesasCanyonsAndCoherentSoil(GameTestHelper helper) {
        int low = 999, high = -999, cliffs = 0, gentle = 0, maximumSlope = 0;
        var depths = new java.util.HashSet<Integer>();
        for (int x = -256; x <= 256; x += 4) {
            for (int z = -256; z <= 256; z += 4) {
                var column = SmartFracturedTerrain.profile(12345, x, z);
                low = Math.min(low, column.height()); high = Math.max(high, column.height());
                depths.add(column.soilDepth());
                int delta = Math.abs(column.height() - SmartFracturedTerrain.profile(12345, x + 1, z).height());
                maximumSlope = Math.max(maximumSlope, delta);
                if (delta >= 8) { cliffs++; }
                if (delta <= 1) { gentle++; }
            }
        }
        helper.assertTrue(low <= 48 && high >= 95 && cliffs < 256 && maximumSlope <= 12 && gentle > 10000,
                "Relief must keep rocky valleys and broad uplands with smooth slopes instead of tall stair steps: "
                        + low + ".." + high + ", steep=" + cliffs + ", maxSlope=" + maximumSlope + ", gentle=" + gentle);
        helper.assertTrue(depths.equals(java.util.Set.of(1, 2, 3)), "Soil must have naturally varying 1-3 block depths");
        helper.succeed();
    }

    @GameTest(template = "test/ritual_empty", batch = "smart_fractured", timeoutTicks = 200)
    public static void groundedArchitectureHasSupportedFragments(GameTestHelper helper) {
        BlockPos origin = new BlockPos(0, 61, 0);
        for (var kind : SmartFracturedRuins.Kind.values()) {
            var plan = SmartFracturedRuins.blueprint(origin, kind, 12345, (x, z) -> 60 - Math.abs(x) / 3);
            helper.assertTrue(plan.size() > 100, "Each ruin must contain a substantial architectural layout: " + kind);
            // Each connected component of a grounded ruin must reach its terrain, including the broken bridge halves.
            var remaining = new java.util.HashSet<>(plan.keySet());
            while (!remaining.isEmpty()) {
                var queue = new java.util.ArrayDeque<BlockPos>();
                BlockPos first = remaining.iterator().next(); queue.add(first); remaining.remove(first);
                boolean supported = false;
                while (!queue.isEmpty()) {
                    BlockPos pos = queue.removeFirst();
                    supported |= pos.getY() <= 61 - Math.abs(pos.getX()) / 3;
                    for (var direction : net.minecraft.core.Direction.values()) {
                        BlockPos neighbor = pos.relative(direction);
                        if (remaining.remove(neighbor)) { queue.addLast(neighbor); }
                    }
                }
                helper.assertTrue(supported,
                        "Every grounded ruin fragment must connect to a foundation: " + kind);
            }
        }
        helper.succeed();
    }

    @GameTest(template = "test/ritual_empty", batch = "smart_fractured", timeoutTicks = 400)
    public static void freshFracturedChunksUseTheirOwnSoil(GameTestHelper helper) {
        ServerLevel level = helper.getLevel().getServer().getLevel(SmartDimensionTravel.SMART);
        helper.assertTrue(level != null, "Smart dimension must load with the new data resources");
        BlockPos pos = findInterior(level, true, true);
        var chunk = level.getChunkAt(pos);
        int soil = 0, stone = 0;
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                for (int y = 25; y <= 180; y++) {
                    var state = chunk.getBlockState(new BlockPos((pos.getX() & ~15) + x, y, (pos.getZ() & ~15) + z));
                    if (SmartFracturedTerrain.isSurface(state)) { soil++; }
                    if (state.is(ModBlocks.SMART_STONE.get())) { stone++; }
                }
            }
        }
        helper.assertTrue(soil > 40 && stone > 500, "A fresh fractured chunk must contain its own surface over Smart rock");
        helper.succeed();
    }

    @GameTest(template = "test/ritual_empty", batch = "smart_fractured", timeoutTicks = 400)
    public static void fracturedReliefDoesNotRewriteForest(GameTestHelper helper) {
        ServerLevel level = helper.getLevel().getServer().getLevel(SmartDimensionTravel.SMART);
        BlockPos pos = findInterior(level, false);
        level.getChunkAt(pos);
        long before = snapshot(level, pos);
        boolean changed = ModWorldFeatures.FRACTURED_TERRAIN.get().place(NoneFeatureConfiguration.INSTANCE, level,
                level.getChunkSource().getGenerator(), RandomSource.create(42), pos);
        helper.assertTrue(!changed && before == snapshot(level, pos), "Fractured terrain must leave forest columns unchanged");
        helper.succeed();
    }

    private static BlockPos findInterior(ServerLevel level, boolean fractured) {
        return findInterior(level, fractured, false);
    }

    private static BlockPos findInterior(ServerLevel level, boolean fractured, boolean fresh) {
        var source = level.getChunkSource().getGenerator().getBiomeSource();
        var sampler = level.getChunkSource().randomState().sampler();
        for (int radius = 0; radius <= 12; radius++) {
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != radius) { continue; }
                    int x = 12288 + dx * 256, z = -12288 + dz * 256;
                    boolean matches = true;
                    for (int px = -8; px <= 24; px += 4) {
                        for (int pz = -8; pz <= 24; pz += 4) {
                            if (source.getNoiseBiome((x + px) >> 2, 16, (z + pz) >> 2, sampler)
                                    .is(SmartFracturedTerrain.BIOME) != fractured) { matches = false; }
                        }
                    }
                    if (matches) {
                        var chunkPos = new net.minecraft.world.level.ChunkPos(x >> 4, z >> 4);
                        if (fresh && (level.hasChunk(chunkPos.x, chunkPos.z)
                                || level.getChunkSource().chunkMap.read(chunkPos).join().isPresent())) { continue; }
                        return new BlockPos(x, 64, z);
                    }
                }
            }
        }
        throw new IllegalStateException("No biome interior found for worldgen verification");
    }

    private static long snapshot(ServerLevel level, BlockPos origin) {
        long hash = 1;
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                for (int y = 20; y <= 190; y++) {
                    hash = hash * 31 + net.minecraft.world.level.block.Block.getId(level.getBlockState(
                            new BlockPos(origin.getX() + x, y, origin.getZ() + z)));
                }
            }
        }
        return hash;
    }
}
