package net.smartgo.smartcraft.gametest;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.smartgo.smartcraft.dimension.SmartDimensionTravel;
import net.smartgo.smartcraft.worldgen.*;

/** Repeatable component timings; hashes compare the exact same seed and coordinates across revisions. */
@GameTestHolder("smartcraft_decoration")
@PrefixGameTestTemplate(false)
public final class SmartWorldgenPerformanceGameTests {
    @GameTest(template = "test/ritual_empty", timeoutTicks = 1200)
    public static void optimizedIslandsSurviveNaturalChunkGeneration(GameTestHelper helper) {
        SmartFracturedGameTests.compactIslandBlueprintSurvivesRealChunkSeams(helper);
    }

    @GameTest(template = "test/ritual_empty", timeoutTicks = 100)
    public static void optimizedBridgesKeepTheirWalkableRoute(GameTestHelper helper) {
        SmartFracturedGameTests.mountainBridgesCrossValleysAndRejectUnevenBanks(helper);
    }

    @GameTest(template = "test/ritual_empty", timeoutTicks = 400)
    public static void optimizedTerrainStillLeavesForestUntouched(GameTestHelper helper) {
        SmartFracturedGameTests.fracturedReliefDoesNotRewriteForest(helper);
    }

    @GameTest(template = "test/ritual_empty", timeoutTicks = 200)
    public static void chunkIndexPreservesBlocksAndOrderAcrossNegativeCoordinates(GameTestHelper helper) {
        var island = new SmartFracturedIslands.Island(new BlockPos(-16, 150, -1), 14, 10, 2, 7, true, true, 91823);
        var original = SmartFracturedIslands.blueprint(island);
        var indexed = new SmartStructurePlan(original);
        var merged = new HashMap<BlockPos, BlockState>();
        for (int cx = -4; cx <= 2; cx++) {
            for (int cz = -4; cz <= 2; cz++) {
                final int x = cx, z = cz;
                var expected = original.entrySet().stream()
                        .filter(e -> e.getKey().getX() >> 4 == x && e.getKey().getZ() >> 4 == z).toList();
                helper.assertTrue(expected.equals(indexed.slice(cx, cz)), "Chunk slice must preserve its original blocks and insertion order");
                for (var entry : indexed.slice(cx, cz)) {
                    helper.assertTrue(merged.put(entry.getKey(), entry.getValue()) == null, "No block may belong to two slices");
                }
            }
        }
        helper.assertTrue(merged.equals(original), "Reassembled chunk slices must reproduce the full island");
        helper.succeed();
    }

    @GameTest(template = "test/ritual_empty", timeoutTicks = 400)
    public static void cachedHeightsMatchGeneratorAtInteriorAndBoundarySamples(GameTestHelper helper) {
        for (var level : List.of(helper.getLevel(), helper.getLevel().getServer().getLevel(SmartDimensionTravel.SMART))) {
            var server = level.getChunkSource();
            for (int i = 0; i < 24; i++) {
                int x = -1024 + i * 113, z = 2048 - i * 71;
                int raw = server.getGenerator().getBaseHeight(x, z,
                        net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE_WG, level, server.randomState()) - 1;
                int expected = SmartFracturedTerrain.targetHeight(level, x, z, raw);
                helper.assertTrue(expected == SmartFracturedTerrain.baseHeight(level, x, z),
                        "Cached heights must preserve the original blend, including biome boundaries and dimensions");
            }
        }
        helper.succeed();
    }

    @GameTest(template = "test/ritual_empty", timeoutTicks = 1200)
    public static void benchmarkRepeatedChunkPlanning(GameTestHelper helper) throws Exception {
        String label = System.getProperty("smartcraft.worldgenBenchmarkLabel", "check");
        if (label.equals("check")) { helper.succeed(); return; }
        var level = helper.getLevel().getServer().getLevel(SmartDimensionTravel.SMART);
        helper.assertTrue(level != null, "Smart dimension must exist");
        var results = new LinkedHashMap<String, Object>();
        results.put("seed", level.getSeed());
        var islands = new ArrayList<SmartFracturedIslands.Island>();
        for (int x = 40; x < 46; x++) {
            for (int z = 40; z < 46 && islands.size() < 16; z++) {
                islands.addAll(SmartFracturedIslands.islands(level.getSeed(), x, z));
            }
        }
        islands = new ArrayList<>(islands.subList(0, 16));
        SmartFracturedIslands.blueprint(islands.get(0)); // class initialization outside the timing
        long start = System.nanoTime();
        for (int repeat = 0; repeat < 8; repeat++) {
            for (var island : islands) { SmartFracturedIslands.blueprint(island); }
        }
        results.put("islandPlanningMs", (System.nanoTime() - start) / 1_000_000.0);
        long islandHash = 0;
        for (var island : islands) { islandHash += hash(SmartFracturedIslands.blueprint(island)); }
        results.put("islandHash", Long.toUnsignedString(islandHash));

        // Find a fully fractured sample using the noise source, without loading chunks.
        var generator = level.getChunkSource().getGenerator();
        var sampler = level.getChunkSource().randomState().sampler();
        int bx = 0, bz = 0;
        boolean found = false;
        search: for (int x = 4096; x <= 12288; x += 256) {
            for (int z = 4096; z <= 12288; z += 256) {
                boolean interior = true;
                for (int dx : new int[] {-128, 0, 128}) {
                    for (int dz : new int[] {-128, 0, 128}) {
                        interior &= generator.getBiomeSource().getNoiseBiome((x + dx) >> 2, 16, (z + dz) >> 2, sampler)
                                .is(SmartFracturedTerrain.BIOME);
                    }
                }
                if (interior) { bx = x; bz = z; found = true; break search; }
            }
        }
        helper.assertTrue(found, "Need a fractured interior for repeatable planning measurements");
        results.put("sampleX", bx); results.put("sampleZ", bz);
        start = System.nanoTime();
        long heights = 0;
        for (int repeat = 0; repeat < 3; repeat++) {
            for (int i = 0; i < 96; i++) { heights = heights * 31 + SmartFracturedTerrain.baseHeight(level, bx + i % 12, bz + i / 12); }
        }
        results.put("heightPlanningMs", (System.nanoTime() - start) / 1_000_000.0);
        results.put("heightHash", Long.toUnsignedString(heights));
        var candidate = SmartFracturedBridges.class.getDeclaredMethod("candidate", WorldGenLevel.class, int.class, int.class);
        candidate.setAccessible(true);
        long bridgeHash = 0;
        start = System.nanoTime();
        for (int repeat = 0; repeat < 2; repeat++) {
            for (int i = 0; i < 2; i++) {
                @SuppressWarnings("unchecked")
                var plan = (Map<BlockPos, BlockState>) candidate.invoke(null, level, Math.floorDiv(bx, 96) + i, Math.floorDiv(bz, 96));
                bridgeHash += hash(plan);
            }
        }
        results.put("bridgePlanningMs", (System.nanoTime() - start) / 1_000_000.0);
        results.put("bridgeHash", Long.toUnsignedString(bridgeHash));
        Path directory = Path.of(System.getProperty("smartcraft.worldgenBenchmarkDir"));
        Files.createDirectories(directory);
        Path baseline = directory.resolve("worldgen-baseline.json");
        if (!label.equals("baseline") && Files.exists(baseline)) {
            var before = com.google.gson.JsonParser.parseString(Files.readString(baseline)).getAsJsonObject();
            for (String key : List.of("seed", "sampleX", "sampleZ", "islandHash", "heightHash", "bridgeHash")) {
                helper.assertTrue(before.get(key).getAsString().equals(results.get(key).toString()),
                        "Optimization must preserve seed, samples and generated blocks: " + key);
            }
        }
        Files.writeString(directory.resolve("worldgen-" + label + ".json"),
                new com.google.gson.GsonBuilder().setPrettyPrinting().create().toJson(results));
        helper.succeed();
    }

    private static long hash(Map<BlockPos, BlockState> plan) {
        long hash = 0;
        for (var entry : plan.entrySet()) {
            hash += Long.rotateLeft(entry.getKey().asLong(), 17) ^ entry.getValue().toString().hashCode();
        }
        return hash;
    }
}
