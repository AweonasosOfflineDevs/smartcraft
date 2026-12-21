package net.smartgo.smartcraft.gametest;

import java.nio.file.*;
import java.time.Duration;
import java.util.*;
import jdk.jfr.Recording;
import jdk.jfr.consumer.RecordingFile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraftforge.gametest.*;
import net.smartgo.smartcraft.dimension.SmartDimensionTravel;
import net.smartgo.smartcraft.worldgen.SmartFracturedTerrain;

/** Actual cold chunk requests, including features, lighting and FULL promotion; never runs in the client. */
@GameTestHolder("smartcraft_profile")
@PrefixGameTestTemplate(false)
public final class SmartChunkProfileGameTests {
    @GameTest(template = "test/ritual_empty", timeoutTicks = 12000)
    public static void profileFreshForestAndFracturedChunks(GameTestHelper helper) throws Exception {
        var level = helper.getLevel().getServer().getLevel(SmartDimensionTravel.SMART);
        String label = System.getProperty("smartcraft.chunkProfileLabel", "baseline");
        Path directory = Path.of(System.getProperty("smartcraft.chunkProfileDir"));
        var report = new LinkedHashMap<String, Object>();
        report.put("seed", level.getSeed());
        for (boolean fractured : new boolean[] {false, true}) {
            String name = fractured ? "fractured" : "forest";
            BlockPos origin = findInterior(level, fractured);
            var chunks = new ArrayList<ChunkPos>();
            for (int x = 0; x < 2; x++) for (int z = 0; z < 2; z++) {
                var pos = new ChunkPos((origin.getX() >> 4) + x, (origin.getZ() >> 4) + z);
                helper.assertTrue(!level.hasChunk(pos.x, pos.z)
                        && level.getChunkSource().chunkMap.read(pos).join().isEmpty(), "Profile must use unexplored chunks");
                chunks.add(pos);
            }
            var biome = new LinkedHashMap<String, Object>();
            biome.put("x", origin.getX()); biome.put("z", origin.getZ()); biome.put("requestedChunks", chunks.size());
            Path recordingPath = directory.resolve("chunks-" + label + "-" + name + ".jfr");
            var timings = new LinkedHashMap<String, Double>();
            try (var recording = new Recording()) {
                recording.enable("jdk.ExecutionSample").withPeriod(Duration.ofMillis(10)).withStackTrace();
                recording.enable("jdk.NativeMethodSample").withPeriod(Duration.ofMillis(10)).withStackTrace();
                recording.enable("jdk.GarbageCollection");
                recording.start();
                long totalStart = System.nanoTime();
                for (var status : List.of(ChunkStatus.SURFACE, ChunkStatus.FEATURES, ChunkStatus.LIGHT, ChunkStatus.FULL)) {
                    long start = System.nanoTime();
                    for (var chunk : chunks) { level.getChunkSource().getChunk(chunk.x, chunk.z, status, true); }
                    timings.put(status.toString(), (System.nanoTime() - start) / 1_000_000.0);
                }
                biome.put("totalMs", (System.nanoTime() - totalStart) / 1_000_000.0);
                recording.stop(); recording.dump(recordingPath);
            }
            biome.put("stagesMs", timings);
            biome.put("profile", summarize(recordingPath));
            long blockHash = 0, lightHash = 0, luminous = 0, fluids = 0, terrainHash = 0;
            int treeBlocks = 0;
            var cursor = new BlockPos.MutableBlockPos();
            for (var pos : chunks) {
                var chunk = level.getChunk(pos.x, pos.z);
                for (int y = level.getMinBuildHeight(); y < level.getMaxBuildHeight(); y++) {
                    for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) {
                        cursor.set(pos.getMinBlockX() + x, y, pos.getMinBlockZ() + z);
                        var state = chunk.getBlockState(cursor);
                        blockHash = blockHash * 31 + Block.getId(state);
                        boolean tree = state.is(net.smartgo.smartcraft.block.ModBlocks.SMART_CRIMSON_LOG.get())
                                || state.is(net.smartgo.smartcraft.block.ModBlocks.SMART_CRIMSON_LEAVES.get());
                        terrainHash = terrainHash * 31 + Block.getId(tree ? net.minecraft.world.level.block.Blocks.AIR.defaultBlockState() : state);
                        if (tree) { treeBlocks++; }
                        lightHash = lightHash * 31 + level.getBrightness(LightLayer.BLOCK, cursor);
                        if (state.getLightEmission(level, cursor) > 0) { luminous++; }
                        if (!state.getFluidState().isEmpty()) { fluids++; }
                    }
                }
            }
            biome.put("blockHash", Long.toUnsignedString(blockHash));
            biome.put("lightHash", Long.toUnsignedString(lightHash));
            biome.put("terrainHash", Long.toUnsignedString(terrainHash)); biome.put("treeBlocks", treeBlocks);
            biome.put("luminousBlocks", luminous); biome.put("fluidBlocks", fluids);
            report.put(name, biome);
            Files.writeString(directory.resolve("chunks-" + label + ".json"), new com.google.gson.GsonBuilder().setPrettyPrinting().create().toJson(report));
        }
        if (!label.equals("baseline") && !label.startsWith("reference")) {
            var baseline = com.google.gson.JsonParser.parseString(Files.readString(directory.resolve("chunks-reference.json"))).getAsJsonObject();
            var current = new com.google.gson.Gson().toJsonTree(report).getAsJsonObject();
            helper.assertTrue(baseline.get("seed").equals(current.get("seed")), "Profiles must use the same seed");
            for (String biome : List.of("forest", "fractured")) {
                // Cross-chunk trees already depend on neighboring feature execution order. Their
                // shapes/support are covered separately; compare all non-tree blocks exactly here.
                var keys = biome.equals("forest") ? List.of("x", "z", "terrainHash", "luminousBlocks", "fluidBlocks")
                        : List.of("x", "z", "blockHash", "lightHash", "luminousBlocks", "fluidBlocks");
                for (String key : keys) {
                    helper.assertTrue(baseline.getAsJsonObject(biome).get(key).equals(current.getAsJsonObject(biome).get(key)),
                            "Optimization must preserve the generated content and lighting: " + biome + "/" + key);
                }
            }
        }
        helper.succeed();
    }

    private static BlockPos findInterior(ServerLevel level, boolean fractured) {
        var source = level.getChunkSource().getGenerator().getBiomeSource();
        var sampler = level.getChunkSource().randomState().sampler();
        for (int gx = 0; gx < 32; gx++) for (int gz = 0; gz < 32; gz++) {
            int x = 65536 + gx * 256, z = -65536 + gz * 256;
            boolean matches = true;
            for (int dx : new int[] {-48, 16, 80}) for (int dz : new int[] {-48, 16, 80}) {
                matches &= source.getNoiseBiome((x + dx) >> 2, 16, (z + dz) >> 2, sampler).is(SmartFracturedTerrain.BIOME) == fractured;
            }
            if (matches) { return new BlockPos(x, 64, z); }
        }
        throw new IllegalStateException("No interior found for profiling");
    }

    private static Map<String, Object> summarize(Path path) throws Exception {
        var categories = new TreeMap<String, Integer>();
        var methods = new HashMap<String, Integer>();
        long gcMs = 0;
        try (var file = new RecordingFile(path)) {
            while (file.hasMoreEvents()) {
                var event = file.readEvent();
                if (event.getEventType().getName().equals("jdk.GarbageCollection")) { gcMs += event.getDuration().toMillis(); continue; }
                if (event.getStackTrace() == null) { continue; }
                var frames = event.getStackTrace().getFrames();
                var names = frames.stream().map(f -> f.getMethod().getType().getName() + "." + f.getMethod().getName()).toList();
                String category = names.stream().anyMatch(n -> n.contains(".lighting.") || n.contains("ThreadedLevelLightEngine")) ? "lighting"
                        : names.stream().anyMatch(n -> n.contains(".setBlock") || n.contains(".setBlockState")) ? "blockPlacement"
                        : names.stream().anyMatch(n -> n.contains(".getBaseHeight") || n.contains("NoiseBasedChunkGenerator") || n.contains("NoiseChunk")) ? "terrainNoise"
                        : names.stream().anyMatch(n -> n.contains("smartcraft.worldgen")) ? "customGeneration" : "other";
                categories.merge(category, 1, Integer::sum);
                names.stream().filter(n -> n.startsWith("net.minecraft.") || n.startsWith("net.smartgo."))
                        .findFirst().ifPresent(n -> methods.merge(n, 1, Integer::sum));
            }
        }
        var top = methods.entrySet().stream().sorted(Map.Entry.<String, Integer>comparingByValue().reversed()).limit(20).toList();
        return Map.of("sampleCategories", categories, "topMethods", top.stream().map(e -> e.getKey() + "=" + e.getValue()).toList(), "gcMs", gcMs);
    }
}
