package net.smartgo.smartcraft.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.SaplingBlock;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.block.ModBlocks;
import net.smartgo.smartcraft.block.custom.SmartCrimsonSaplingBlock;
import net.smartgo.smartcraft.dimension.SmartDimensionTravel;

@GameTestHolder(SmartCraft.MOD_ID)
@PrefixGameTestTemplate(false)
public final class SmartForestGameTests {
    @GameTest(template = "test/ritual_empty", batch = "smart_forest", timeoutTicks = 80)
    public static void crimsonSaplingGrowsIntoHarvestableTree(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos base = helper.absolutePos(new BlockPos(7, 0, 7)).east(768).atY(100);
        for (BlockPos pos : BlockPos.betweenClosed(base.offset(-10, 0, -10), base.offset(10, 22, 10))) {
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
        }
        level.setBlock(base.below(), ModBlocks.SMART_CRUST.get().defaultBlockState(), 3);
        var sapling = (SaplingBlock) ModBlocks.SMART_CRIMSON_SAPLING.get();
        var state = sapling.defaultBlockState().setValue(SaplingBlock.STAGE, 1);
        level.setBlock(base, state, 3);
        helper.assertTrue(state.canSurvive(level, base), "Crimson sapling must survive on Smart crust");
        sapling.performBonemeal(level, RandomSource.create(42), base, state);
        helper.assertTrue(level.getBlockState(base).is(ModBlocks.SMART_CRIMSON_LOG.get()),
                "Bone meal must replace the sapling with its custom trunk");
        for (int y = 0; y < 3; y++) {
            helper.assertTrue(level.getBlockState(base.above(y)).is(ModBlocks.SMART_CRIMSON_LOG.get()),
                    "Crimson tree must start with a connected trunk before bending");
        }
        int leaves = 0, attached = 0;
        for (BlockPos pos : BlockPos.betweenClosed(base.offset(-10, 0, -10), base.offset(10, 22, 10))) {
            var block = level.getBlockState(pos);
            if (block.is(ModBlocks.SMART_CRIMSON_LEAVES.get())) {
                helper.assertTrue(pos.getY() >= base.getY() + 3,
                        "Leaves must stay in the upper crown, leaving the lower trunk exposed");
                leaves++;
                if (block.getValue(LeavesBlock.DISTANCE) < 7) { attached++; }
                helper.assertTrue(!block.getValue(LeavesBlock.PERSISTENT), "Grown leaves must decay after harvesting");
            }
        }
        helper.assertTrue(leaves > 30 && attached > 0, "Tree must have a leafy crown connected to its logs");
        helper.assertTrue(level.registryAccess().registryOrThrow(Registries.CONFIGURED_FEATURE)
                .containsKey(SmartCrimsonSaplingBlock.TREE.location()), "Tree feature must be registered");
        helper.succeed();
    }

    @GameTest(template = "test/ritual_empty", batch = "smart_forest", timeoutTicks = 80)
    public static void crownVariantsStayConnectedAndHaveDifferentSilhouettes(GameTestHelper helper) {
        var silhouettes = new java.util.HashSet<java.util.Set<BlockPos>>();
        var preview = new java.util.ArrayList<java.util.List<int[]>>();
        for (int variant = 0; variant < net.smartgo.smartcraft.worldgen.SmartCrimsonTreeFeature.VARIANTS; variant++) {
            var plan = net.smartgo.smartcraft.worldgen.SmartCrimsonTreeFeature.blueprint(
                    BlockPos.ZERO, RandomSource.create(42), variant);
            var visited = new java.util.HashSet<BlockPos>();
            var queue = new java.util.ArrayDeque<BlockPos>();
            visited.add(BlockPos.ZERO); queue.add(BlockPos.ZERO);
            while (!queue.isEmpty()) {
                var pos = queue.removeFirst();
                for (var direction : net.minecraft.core.Direction.values()) {
                    var neighbor = pos.relative(direction);
                    if (plan.containsKey(neighbor) && visited.add(neighbor)) { queue.add(neighbor); }
                }
            }
            helper.assertTrue(visited.size() == plan.size(), "Branches and foliage must connect to the trunk");
            int leaves = 0;
            for (var entry : plan.entrySet()) {
                if (entry.getValue().is(ModBlocks.SMART_CRIMSON_LEAVES.get())) {
                    leaves++;
                    helper.assertTrue(entry.getValue().getValue(LeavesBlock.DISTANCE) < 7,
                            "Large crowns must stay supported instead of immediately decaying");
                    helper.assertTrue(entry.getKey().getY() >= 3, "Keep the lower trunk visible");
                }
            }
            int width = plan.keySet().stream().mapToInt(BlockPos::getX).max().orElseThrow()
                    - plan.keySet().stream().mapToInt(BlockPos::getX).min().orElseThrow();
            int depth = plan.keySet().stream().mapToInt(BlockPos::getZ).max().orElseThrow()
                    - plan.keySet().stream().mapToInt(BlockPos::getZ).min().orElseThrow();
            helper.assertTrue(leaves > 60 && Math.max(width, depth) >= 7,
                    "Compact trees must have broad crowns rather than tall narrow pillars");
            int top = plan.keySet().stream().mapToInt(BlockPos::getY).max().orElseThrow();
            helper.assertTrue(top <= 12, "Trees should have compact proportions, not towering pillars");
            helper.assertTrue(plan.entrySet().stream().anyMatch(entry -> entry.getValue().is(ModBlocks.SMART_CRIMSON_LOG.get())
                    && entry.getKey().getY() >= 3 && (entry.getKey().getX() != 0 || entry.getKey().getZ() != 0)),
                    "Trunk and branches should bend away from a straight pole");
            silhouettes.add(java.util.Set.copyOf(plan.keySet()));
            preview.add(plan.entrySet().stream().map(entry -> new int[] {entry.getKey().getX(), entry.getKey().getY(),
                    entry.getKey().getZ(), entry.getValue().is(ModBlocks.SMART_CRIMSON_LEAVES.get()) ? 1 : 0}).toList());
        }
        helper.assertTrue(silhouettes.size() == 5, "All five tree silhouettes must differ");
        // Optional developer artifact: inspect the actual generated geometry outside the game.
        if ("1".equals(System.getenv("SMARTCRAFT_TREE_PREVIEW"))) {
            try {
                java.nio.file.Files.writeString(java.nio.file.Path.of("../build/tree-variants-preview.json"),
                        new com.google.gson.Gson().toJson(preview));
            } catch (java.io.IOException exception) { throw new java.io.UncheckedIOException(exception); }
        }
        helper.succeed();
    }

    @GameTest(template = "test/ritual_empty", batch = "smart_forest", timeoutTicks = 80)
    public static void smartBiomesHaveDifferentTreeGeneration(GameTestHelper helper) {
        var smart = helper.getLevel().getServer().getLevel(SmartDimensionTravel.SMART);
        helper.assertTrue(smart != null, "Smart dimension must load");
        var biomes = smart.getChunkSource().getGenerator().getBiomeSource().possibleBiomes();
        helper.assertTrue(biomes.size() == 2, "Smart dimension must generate both biomes");
        var registry = smart.registryAccess().registryOrThrow(Registries.BIOME);
        var forest = registry.getOrThrow(ResourceKey.create(Registries.BIOME,
                ResourceLocation.fromNamespaceAndPath(SmartCraft.MOD_ID, "smart_forest")));
        var fractured = registry.getOrThrow(ResourceKey.create(Registries.BIOME,
                ResourceLocation.fromNamespaceAndPath(SmartCraft.MOD_ID, "smart_fractured_lands")));
        var trees = smart.registryAccess().registryOrThrow(Registries.PLACED_FEATURE).getHolderOrThrow(
                ResourceKey.create(Registries.PLACED_FEATURE,
                        ResourceLocation.fromNamespaceAndPath(SmartCraft.MOD_ID, "smart_crimson_trees")));
        helper.assertTrue(forest.getGenerationSettings().features().get(9).contains(trees), "Forest must contain trees");
        helper.assertTrue(!fractured.getGenerationSettings().features().get(9).contains(trees),
                "Fractured lands must remain treeless");
        helper.succeed();
    }
}
