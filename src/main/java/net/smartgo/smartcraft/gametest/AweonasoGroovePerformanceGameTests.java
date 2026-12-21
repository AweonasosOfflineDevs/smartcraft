package net.smartgo.smartcraft.gametest;

import java.nio.file.*;
import java.util.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraftforge.gametest.*;
import net.smartgo.smartcraft.dimension.SmartDimensionTravel;
import net.smartgo.smartcraft.worldgen.*;

@GameTestHolder("smartcraft_decoration")
@PrefixGameTestTemplate(false)
public final class AweonasoGroovePerformanceGameTests {
    @GameTest(template = "test/ritual_empty", timeoutTicks = 400)
    public static void earlyCourseRejectionKeepsAllBanksAndBranches(GameTestHelper helper) {
        for (long seed = 0; seed < 12; seed++) {
            for (int gx = -1; gx <= 1; gx++) for (int gz = -1; gz <= 1; gz++) {
                var courses = SmartWaterwaysFeature.layout(seed, gx, gz, (x, z) -> 101);
                for (var course : courses) {
                    for (int x = gx * 72 - 40; x <= gx * 72 + 184; x += 3) {
                        for (int z = gz * 72 - 40; z <= gz * 72 + 184; z += 3) {
                            if (SmartWaterwaysFeature.column(course, x, z) == null) { continue; }
                            helper.assertTrue(SmartWaterwaysFeature.cellCanReachChunk(gx, gz, x & ~15, z & ~15),
                                    "Early rejection must preserve every sampled lake, river, brook and bank");
                        }
                    }
                }
            }
        }
        helper.succeed();
    }

    @GameTest(template = "test/ritual_empty", timeoutTicks = 1200)
    public static void forestIslandsRetainTheirTerrainCrystalsAndRuins(GameTestHelper helper) {
        SmartLandscapeGameTests.ruinsAndFloatingIslandsGenerateWithTheirOwnMaterials(helper);
    }
    @GameTest(template = "test/ritual_empty", timeoutTicks = 200)
    public static void forestCrystalsStayAwayFromWater(GameTestHelper helper) {
        SmartWaterGameTests.crystalPatchesAvoidWetShorelines(helper);
    }
    @GameTest(template = "test/ritual_empty", timeoutTicks = 200)
    public static void forestTreeCanopiesPreserveWaterfalls(GameTestHelper helper) {
        SmartWaterGameTests.treeCanopyCannotOccupyFallingWater(helper);
    }
    @GameTest(template = "test/ritual_empty", timeoutTicks = 1200)
    public static void clippedWaterPlanMatchesUnclippedColumns(GameTestHelper helper) throws Exception {
        var level = helper.getLevel().getServer().getLevel(SmartDimensionTravel.SMART);
        var courses = SmartWaterwaysFeature.class.getDeclaredMethod("courses", WorldGenLevel.class, int.class, int.class);
        var plan = SmartWaterwaysFeature.class.getDeclaredMethod("planChunk", WorldGenLevel.class, int.class, int.class);
        courses.setAccessible(true); plan.setAccessible(true);
        int minX = -16, minZ = -16;
        var reference = new SmartWaterwaysFeature.Column[256];
        for (int gx = Math.floorDiv(minX - 160, 72); gx <= Math.floorDiv(minX + 15 + 160, 72); gx++) {
            for (int gz = Math.floorDiv(minZ - 160, 72); gz <= Math.floorDiv(minZ + 15 + 160, 72); gz++) {
                @SuppressWarnings("unchecked")
                var candidates = (List<SmartWaterwaysFeature.Course>) courses.invoke(null, level, gx, gz);
                for (int x = minX; x < minX + 16; x++) for (int z = minZ; z < minZ + 16; z++) {
                    for (var candidate : candidates) {
                        var b = SmartWaterwaysFeature.column(candidate, x, z);
                        if (b == null) { continue; }
                        int index = x - minX + (z - minZ) * 16;
                        var a = reference[index];
                        reference[index] = a == null ? b : a.water() != b.water() ? (a.water() ? a : b)
                                : new SmartWaterwaysFeature.Column(Math.min(a.waterY(), b.waterY()), Math.max(a.depth(), b.depth()), a.water());
                    }
                }
            }
        }
        var optimized = (SmartWaterwaysFeature.Column[]) plan.invoke(null, level, minX, minZ);
        helper.assertTrue(Arrays.equals(reference, optimized), "Spatial clipping must preserve every water and bank column, including negative chunks");
        helper.succeed();
    }

    @GameTest(template = "test/ritual_empty", timeoutTicks = 1200)
    public static void measureForestPlanningWithoutChangingItsLayout(GameTestHelper helper) throws Exception {
        String label = System.getProperty("smartcraft.forestBenchmarkLabel", "check");
        if (label.equals("check")) { helper.succeed(); return; }
        var level = helper.getLevel().getServer().getLevel(SmartDimensionTravel.SMART);
        var result = new LinkedHashMap<String, Object>();
        result.put("seed", level.getSeed());
        var courses = SmartWaterwaysFeature.class.getDeclaredMethod("courses", WorldGenLevel.class, int.class, int.class);
        courses.setAccessible(true);
        long start = System.nanoTime(), layoutHash = 0;
        for (int i = 0; i < 3; i++) {
            var layout = courses.invoke(null, level, 57 + i, 57);
            layoutHash = layoutHash * 31 + layout.hashCode();
        }
        result.put("lakePlanningMs", (System.nanoTime() - start) / 1_000_000.0);
        result.put("layoutHash", Long.toString(layoutHash));
        var layouts = new ArrayList<SmartWaterwaysFeature.Course>();
        for (int gx = -2; gx <= 2; gx++) for (int gz = -2; gz <= 2; gz++) {
            layouts.addAll(SmartWaterwaysFeature.layout(12345, gx, gz, (x,z) -> 101));
        }
        long columnHash = 0;
        start = System.nanoTime();
        for (int repeat = 0; repeat < 3; repeat++) {
            for (int x = -8; x < 24; x++) for (int z = -8; z < 24; z++) {
                for (var course : layouts) {
                    var column = SmartWaterwaysFeature.column(course, x, z);
                    columnHash = columnHash * 31 + (column == null ? 0 : column.hashCode());
                }
            }
        }
        result.put("channelColumnsMs", (System.nanoTime() - start) / 1_000_000.0);
        result.put("columnHash", Long.toString(columnHash));
        Path dir = Path.of(System.getProperty("smartcraft.worldgenBenchmarkDir"));
        Path baseline = dir.resolve("forest-baseline.json");
        if (!label.equals("baseline") && Files.exists(baseline)) {
            var before = com.google.gson.JsonParser.parseString(Files.readString(baseline)).getAsJsonObject();
            for (var key : List.of("seed", "layoutHash", "columnHash")) {
                helper.assertTrue(before.get(key).getAsString().equals(result.get(key).toString()), "Forest generation must remain identical: " + key);
            }
        }
        Files.writeString(dir.resolve("forest-" + label + ".json"), new com.google.gson.GsonBuilder().setPrettyPrinting().create().toJson(result));
        helper.succeed();
    }

    @GameTest(template = "test/ritual_empty", timeoutTicks = 200)
    public static void forestTreesRetainTheirFiveConnectedCrowns(GameTestHelper helper) {
        AweonasoGrooveGameTests.crownVariantsStayConnectedAndHaveDifferentSilhouettes(helper);
    }
    @GameTest(template = "test/ritual_empty", timeoutTicks = 200)
    public static void forestLakesKeepSealedBedsAcrossChunks(GameTestHelper helper) {
        SmartWaterGameTests.irregularLagoonHasSealedBedAcrossChunkBorder(helper);
    }
    @GameTest(template = "test/ritual_empty", timeoutTicks = 200)
    public static void forestRiversStayConnected(GameTestHelper helper) {
        SmartWaterGameTests.neighboringLakesShareAContinuousRiver(helper);
    }
    @GameTest(template = "test/ritual_empty", timeoutTicks = 200)
    public static void forestBrooksKeepTheirBranches(GameTestHelper helper) {
        SmartWaterGameTests.shallowBrooksBranchAndCrossChunkBorders(helper);
    }
    @GameTest(template = "test/ritual_empty", timeoutTicks = 200)
    public static void forestPondsKeepTheirWaterfalls(GameTestHelper helper) {
        SmartWaterGameTests.islandPondFeedsNarrowFallAndLowerLagoon(helper);
    }
}
