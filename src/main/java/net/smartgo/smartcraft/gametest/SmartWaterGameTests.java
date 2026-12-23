package net.smartgo.smartcraft.gametest;

import java.util.HashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.block.ModBlocks;
import net.smartgo.smartcraft.dimension.SmartDimensionTravel;
import net.smartgo.smartcraft.fluid.ModFluids;
import net.smartgo.smartcraft.item.ModItems;
import net.smartgo.smartcraft.worldgen.SmartWaterfallFeature;
import net.smartgo.smartcraft.worldgen.SmartWaterwaysFeature;

@GameTestHolder(SmartCraft.MOD_ID)
@PrefixGameTestTemplate(false)
public final class SmartWaterGameTests {
    @GameTest(template = "test/ritual_empty", batch = "smart_water", timeoutTicks = 100)
    public static void islandPondFeedsNarrowFallAndLowerLagoon(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos anchor = helper.absolutePos(new BlockPos(7, 0, 7)).west(1792);
        BlockPos edge = new BlockPos((anchor.getX() & ~15) + 7, 150, (anchor.getZ() & ~15) + 7);
        for (BlockPos pos : BlockPos.betweenClosed(edge.offset(-7, -80, -7), edge.offset(8, 4, 8))) {
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
        }
        for (BlockPos pos : BlockPos.betweenClosed(edge.offset(-7, -10, -6), edge.offset(0, 0, 6))) {
            level.setBlock(pos, ModBlocks.SMART_STONE.get().defaultBlockState(), 2);
        }
        var chunk = level.getChunkAt(edge);
        chunk.setHeightmap(Heightmap.Types.WORLD_SURFACE_WG,
                chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.WORLD_SURFACE).getRawData());
        helper.assertTrue(!SmartWaterfallFeature.islandSpring(level, edge, Direction.EAST, 81)
                        && level.getBlockState(edge).is(ModBlocks.SMART_STONE.get()),
                "Island pond must not appear when its lower lagoon has no supporting terrain");
        for (BlockPos pos : BlockPos.betweenClosed(edge.offset(-7, -78, -7), edge.offset(8, -70, 8))) {
            level.setBlock(pos, ModBlocks.SMART_STONE.get().defaultBlockState(), 2);
        }
        chunk.setHeightmap(Heightmap.Types.WORLD_SURFACE_WG,
                chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.WORLD_SURFACE).getRawData());
        helper.assertTrue(SmartWaterfallFeature.islandSpring(level, edge, Direction.EAST, 81),
                "Floating pond, fall and lower lagoon must generate as one complete set");
        BlockPos upper = edge.west(3), lower = new BlockPos(edge.getX() + 1, 80, edge.getZ());
        for (int x = 0; x <= 3; x++) {
            helper.assertTrue(level.getFluidState(upper.east(x)).is(ModFluids.SMART_WATER.get()),
                    "The upper mini lagoon must have an open water channel to its outlet");
        }
        helper.assertTrue(level.getFluidState(upper.below()).isSource()
                        && level.getFluidState(upper.below(2)).isSource(), "Upper pond must have real depth");
        helper.assertTrue(level.getFluidState(lower).isSource() && level.getFluidState(lower.east(2)).isSource(),
                "The thin cascade must end inside a receiving lagoon");
        for (int y = 81; y <= 150; y++) {
            var fluid = level.getFluidState(new BlockPos(lower.getX(), y, lower.getZ()));
            helper.assertTrue(fluid.is(ModFluids.FLOWING_SMART_WATER.get()) && !fluid.isSource(),
                    "A continuous falling column must connect both lagoons");
        }
        helper.succeed();
    }

    @GameTest(template = "test/ritual_empty", batch = "smart_water", timeoutTicks = 100)
    public static void waterGradientFollowsTheShoreInsteadOfRepeatingPerBlock(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos center = helper.absolutePos(new BlockPos(7, 0, 7)).east(3072).atY(110);
        for (int x = -9; x <= 9; x++) {
            for (int z = -9; z <= 9; z++) {
                BlockPos pos = center.offset(x, 0, z);
                level.setBlock(pos.above(), Blocks.AIR.defaultBlockState(), 2);
                level.setBlock(pos.below(), ModBlocks.SMART_STONE.get().defaultBlockState(), 2);
                level.setBlock(pos, Math.abs(x) <= 8 && Math.abs(z) <= 8
                        ? ModBlocks.SMART_WATER.get().defaultBlockState() : ModBlocks.SMART_CRUST.get().defaultBlockState(), 2);
            }
        }
        int edge = net.smartgo.smartcraft.fluid.SmartWaterColor.color(level, center.east(8));
        int middle = net.smartgo.smartcraft.fluid.SmartWaterColor.corner(level, center.getX() + 8, center.getY(), center.getZ());
        int twoBlocks = net.smartgo.smartcraft.fluid.SmartWaterColor.color(level, center.east(7));
        int core = net.smartgo.smartcraft.fluid.SmartWaterColor.color(level, center);
        helper.assertTrue(edge == net.smartgo.smartcraft.fluid.SmartWaterColor.EDGE, "Shore water must be carmine red");
        helper.assertTrue(twoBlocks == net.smartgo.smartcraft.fluid.SmartWaterColor.CORE,
                "The shoreline transition must finish within two blocks");
        helper.assertTrue(core == net.smartgo.smartcraft.fluid.SmartWaterColor.CORE, "The lake interior must be pink-white");
        helper.assertTrue((edge >> 8 & 255) < (middle >> 8 & 255) && (middle >> 8 & 255) < (core >> 8 & 255),
                "The whole lake should brighten inward instead of giving every block its own white center");
        helper.succeed();
    }

    @GameTest(template = "test/ritual_empty", batch = "smart_water", timeoutTicks = 100)
    public static void forestLavaBecomesSmartWaterButFracturedLavaStays(GameTestHelper helper) {
        var level = helper.getLevel().getServer().getLevel(SmartDimensionTravel.SMART);
        BlockPos forest = findBiome(level, true), fractured = findBiome(level, false);
        BlockPos falling = forest.east(3);
        for (BlockPos center : java.util.List.of(forest, falling, fractured)) {
            for (BlockPos pos : BlockPos.betweenClosed(center.offset(-1, -1, -1), center.offset(1, 1, 1))) {
                level.setBlock(pos, ModBlocks.SMART_STONE.get().defaultBlockState(), 2);
            }
            level.setBlock(center, Blocks.LAVA.defaultBlockState(), 2);
        }
        level.setBlock(falling, Blocks.LAVA.defaultBlockState().setValue(LiquidBlock.LEVEL, 8), 2);
        var feature = net.smartgo.smartcraft.worldgen.ModWorldFeatures.GROOVE_WATER.get();
        var generator = level.getChunkSource().getGenerator();
        feature.place(net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration.INSTANCE,
                level, generator, net.minecraft.util.RandomSource.create(42), forest);
        feature.place(net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration.INSTANCE,
                level, generator, net.minecraft.util.RandomSource.create(42), fractured);
        helper.assertTrue(level.getFluidState(forest).is(ModFluids.SMART_WATER.get()),
                "Forest lava must generate as Smart water");
        helper.assertTrue(level.getBlockState(falling).is(ModBlocks.SMART_WATER.get())
                        && level.getBlockState(falling).getValue(LiquidBlock.LEVEL) == 8,
                "Converting lava falls must preserve their falling state");
        helper.assertTrue(level.getBlockState(fractured).is(Blocks.LAVA),
                "Do not replace lava outside the Aweonaso Groove");
        helper.succeed();
    }

    private static BlockPos findBiome(net.minecraft.server.level.ServerLevel level, boolean forest) {
        var source = level.getChunkSource().getGenerator().getBiomeSource();
        var sampler = level.getChunkSource().randomState().sampler();
        for (int x = -4; x <= 4; x++) {
            for (int z = -4; z <= 4; z++) {
                BlockPos pos = new BlockPos(6088 + x * 512, 352, 6088 + z * 512);
                if (source.getNoiseBiome(pos.getX() >> 2, pos.getY() >> 2, pos.getZ() >> 2, sampler)
                        .is(net.smartgo.smartcraft.worldgen.AweonasoGrooveWaterFeature.GROOVE) == forest
                        && level.getBiome(pos).is(net.smartgo.smartcraft.worldgen.AweonasoGrooveWaterFeature.GROOVE) == forest) { return pos; }
            }
        }
        throw new IllegalStateException("Expected both Smart biomes in the test seed");
    }

    @GameTest(template = "test/ritual_empty", batch = "smart_water", timeoutTicks = 100)
    public static void luminousWaterCanBePlacedAndCollectedInWarmDimension(GameTestHelper helper) {
        var smart = helper.getLevel().getServer().getLevel(SmartDimensionTravel.SMART);
        BlockPos pos = new BlockPos(2248, 350, 2248);
        smart.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
        smart.setBlock(pos.below(), ModBlocks.SMART_STONE.get().defaultBlockState(), 3);
        var bucket = (BucketItem) ModItems.SMART_WATER_BUCKET.get();
        helper.assertTrue(bucket.emptyContents(null, smart, pos, null, new net.minecraft.world.item.ItemStack(bucket)),
                "Custom bucket must work in the warm Smart dimension");
        helper.assertTrue(smart.getFluidState(pos).is(ModFluids.SMART_WATER.get()), "Bucket must place its own fluid");
        helper.assertTrue(smart.getBlockState(pos).getLightEmission(smart, pos) == 15
                        && ModFluids.SMART_WATER_TYPE.get().getLightLevel() == 15,
                "Water must illuminate its surroundings with ordinary block light");
        var collected = ((LiquidBlock) ModBlocks.SMART_WATER.get()).pickupBlock(smart, pos, smart.getBlockState(pos));
        helper.assertTrue(collected.is(ModItems.SMART_WATER_BUCKET.get()) && smart.isEmptyBlock(pos),
                "Source must be collectible with the correct bucket");
        helper.succeed();
    }

    @GameTest(template = "test/ritual_empty", batch = "smart_water", timeoutTicks = 100)
    public static void irregularLagoonHasSealedBedAcrossChunkBorder(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos center = helper.absolutePos(new BlockPos(7, 0, 7)).east(1280).atY(60);
        int seam = (center.getX() & ~15) + 16;
        var chunks = new HashSet<net.minecraft.world.level.chunk.LevelChunk>();
        for (int x = seam - 16; x <= seam + 16; x++) {
            for (int z = center.getZ() - 16; z <= center.getZ() + 16; z++) {
                for (int y = 44; y < level.getMaxBuildHeight(); y++) {
                    level.setBlock(new BlockPos(x, y, z), y <= 59 ? ModBlocks.SMART_CRUST.get().defaultBlockState()
                            : Blocks.AIR.defaultBlockState(), 2);
                }
                chunks.add(level.getChunkAt(new BlockPos(x, 59, z)));
            }
        }
        for (var chunk : chunks) { chunk.setHeightmap(Heightmap.Types.WORLD_SURFACE_WG,
                chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.WORLD_SURFACE).getRawData()); }
        var course = new SmartWaterwaysFeature.Course(java.util.List.of(
                new BlockPos(seam - 15, 59, center.getZ() - 4), new BlockPos(seam, 59, center.getZ())), 20, 42);
        int left = 0, right = 0;
        for (int x = seam - 16; x <= seam + 16; x++) {
            for (int z = center.getZ() - 16; z <= center.getZ() + 16; z++) {
                var column = SmartWaterwaysFeature.column(course, x, z);
                if (column == null || !SmartWaterwaysFeature.carveColumn(level, x, z, column)) { continue; }
                if (column.water()) {
                    BlockPos source = new BlockPos(x, 59, z);
                    helper.assertTrue(level.getFluidState(source).isSource(), "Basin must contain actual fluid sources");
                    helper.assertTrue(level.getBlockState(source.below(column.depth())).is(ModBlocks.SMART_STONE.get()),
                            "Lagoon bed must seal underlying cavities");
                    if (x < seam) { left++; } else { right++; }
                }
            }
        }
        helper.assertTrue(left > 30 && right > 30, "Water must continue through chunk borders: left=" + left + ", right=" + right);
        BlockPos lakeCenter = new BlockPos(seam, 59, center.getZ());
        int depth = 0;
        while (level.getFluidState(lakeCenter.below(depth)).is(ModFluids.SMART_WATER.get()) && depth < 20) { depth++; }
        helper.assertTrue(depth >= 8 && depth <= 12, "Large lakes must have deep water and a sealed floor: depth=" + depth);
        helper.succeed();
    }

    @GameTest(template = "test/ritual_empty", batch = "smart_water", timeoutTicks = 100)
    public static void neighboringLakesShareAContinuousRiver(GameTestHelper helper) {
        var first = SmartWaterwaysFeature.layout(42, 0, 0, (x, z) -> 60);
        var second = SmartWaterwaysFeature.layout(42, 1, 0, (x, z) -> 60);
        BlockPos a = first.get(0).points().get(0), b = second.get(0).points().get(0);
        var courses = new java.util.ArrayList<>(first); courses.addAll(second);
        var wet = new HashSet<BlockPos>();
        for (int x = Math.min(a.getX(), b.getX()) - 30; x <= Math.max(a.getX(), b.getX()) + 30; x++) {
            for (int z = Math.min(a.getZ(), b.getZ()) - 35; z <= Math.max(a.getZ(), b.getZ()) + 35; z++) {
                for (var course : courses) {
                    var column = SmartWaterwaysFeature.column(course, x, z);
                    if (column != null && column.water()) { wet.add(new BlockPos(x, column.waterY(), z)); }
                }
            }
        }
        var visited = new HashSet<BlockPos>();
        var queue = new java.util.ArrayDeque<BlockPos>(); queue.add(a); visited.add(a);
        while (!queue.isEmpty()) {
            var pos = queue.removeFirst();
            for (var direction : Direction.Plane.HORIZONTAL) {
                var neighbor = pos.relative(direction);
                if (wet.contains(neighbor) && visited.add(neighbor)) { queue.add(neighbor); }
            }
        }
        helper.assertTrue(visited.contains(b), "Neighboring lake basins must connect through an unbroken water channel");
        var profile = new SmartWaterwaysFeature.Course(java.util.List.of(new BlockPos(0, 59, 0), new BlockPos(40, 59, 0)), 0, 42);
        var middle = SmartWaterwaysFeature.column(profile, 20, 0);
        var bank = SmartWaterwaysFeature.column(profile, 20, 3);
        helper.assertTrue(middle != null && middle.water() && middle.depth() >= 5 && middle.depth() <= 7,
                "River centers should vary around six blocks of depth");
        helper.assertTrue(bank != null && bank.water() && bank.depth() >= 3 && bank.depth() <= 4 && bank.depth() < middle.depth(),
                "River banks should be shallower than the center");
        var exposed = SmartWaterwaysFeature.layout(42, 0, 0, (x, z) -> x < a.getX() ? 20 : 60);
        helper.assertTrue(exposed.isEmpty(), "Do not put a lake across an exposed cliff and create an accidental waterfall");
        helper.succeed();
    }

    @GameTest(template = "test/ritual_empty", batch = "smart_water", timeoutTicks = 100)
    public static void crystalPatchesAvoidWetShorelines(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos base = helper.absolutePos(new BlockPos(7, 0, 7)).east(1792).atY(100);
        var chunks = new HashSet<net.minecraft.world.level.chunk.LevelChunk>();
        for (int x = -9; x <= 9; x++) {
            for (int z = -9; z <= 9; z++) {
                for (int y = 99; y < level.getMaxBuildHeight(); y++) {
                    level.setBlock(new BlockPos(base.getX() + x, y, base.getZ() + z),
                            y == 99 ? (Math.floorMod(x, 4) == 0 ? ModBlocks.SMART_WATER.get() : ModBlocks.SMART_CRUST.get()).defaultBlockState()
                                    : Blocks.AIR.defaultBlockState(), 2);
                }
                chunks.add(level.getChunkAt(base.offset(x, 0, z)));
            }
        }
        for (var chunk : chunks) { chunk.setHeightmap(Heightmap.Types.WORLD_SURFACE_WG,
                chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.WORLD_SURFACE).getRawData()); }
        boolean placed = net.smartgo.smartcraft.worldgen.ModWorldFeatures.CRYSTALS.get().place(
                net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration.INSTANCE,
                level, level.getChunkSource().getGenerator(), net.minecraft.util.RandomSource.create(42), base);
        helper.assertTrue(!placed, "Crystal patches must not place crystals on wet banks or inside water");
        level.setBlock(base.east(24).below(), ModBlocks.SMART_CRUST.get().defaultBlockState(), 2);
        helper.assertTrue(SmartWaterwaysFeature.crystalSiteAllowed(level, base.east(24)),
                "Dry ground away from water must remain eligible for crystals");
        helper.succeed();
    }

    @GameTest(template = "test/ritual_empty", batch = "smart_water", timeoutTicks = 100)
    public static void waterfallUsesFallingWaterBelowItsSpring(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos anchor = helper.absolutePos(new BlockPos(7, 0, 7)).west(1280);
        BlockPos edge = new BlockPos((anchor.getX() & ~15) + 7, 110, (anchor.getZ() & ~15) + 7);
        for (BlockPos pos : BlockPos.betweenClosed(edge.offset(-7, -22, -7), edge.offset(8, 3, 8))) {
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
        }
        for (int x = -3; x <= 0; x++) {
            for (int z = -2; z <= 2; z++) {
                for (int y = -3; y <= 0; y++) {
                    level.setBlock(edge.offset(x, y, z), ModBlocks.SMART_STONE.get().defaultBlockState(), 2);
                }
            }
        }
        helper.assertTrue(!SmartWaterfallFeature.spring(level, edge, Direction.EAST, edge.getY() - 12),
                "A waterfall must not generate without terrain for its receiving lagoon");
        helper.assertTrue(level.getBlockState(edge).is(ModBlocks.SMART_STONE.get()),
                "Rejected waterfalls must leave the spring untouched");
        for (BlockPos pos : BlockPos.betweenClosed(edge.offset(-7, -20, -7), edge.offset(8, -13, 8))) {
            level.setBlock(pos, ModBlocks.SMART_STONE.get().defaultBlockState(), 2);
        }
        BlockPos pool = edge.east().below(13);
        level.setBlock(pool.below(), Blocks.CHEST.defaultBlockState(), 3);
        helper.assertTrue(!SmartWaterfallFeature.spring(level, edge, Direction.EAST, edge.getY() - 12)
                        && level.getBlockState(edge).is(ModBlocks.SMART_STONE.get()),
                "A blocked lagoon must cancel the whole waterfall without partial placement");
        level.setBlock(pool.below(), ModBlocks.SMART_STONE.get().defaultBlockState(), 3);
        BlockPos floatingCrystal = pool.east(2).above(3);
        level.setBlock(floatingCrystal.below(), ModBlocks.SMART_CRUST.get().defaultBlockState(), 2);
        level.setBlock(floatingCrystal, ModBlocks.SMART_CRYSTAL.get().defaultBlockState(), 2);
        helper.assertTrue(SmartWaterfallFeature.spring(level, edge, Direction.EAST, edge.getY() - 12),
                "Spring and receiving lagoon must generate together at a real cliff edge");
        helper.assertTrue(level.getFluidState(edge).isSource(), "Spring must have a source pool");
        for (int y = 0; y < 12; y++) {
            var water = level.getFluidState(edge.east().below(y));
            helper.assertTrue(water.is(ModFluids.FLOWING_SMART_WATER.get()) && !water.isSource(),
                    "Waterfall must use falling fluid, not stacked source blocks");
        }
        int depth = 0;
        while (level.getFluidState(pool.below(depth)).isSource() && depth < 10) { depth++; }
        helper.assertTrue(depth >= 5 && level.getFluidState(pool.east(2)).is(ModFluids.SMART_WATER.get()),
                "Every generated waterfall must end in a real lagoon with depth and width");
        helper.assertTrue(level.isEmptyBlock(floatingCrystal), "Lagoon excavation must not leave a crystal floating above it");
        helper.succeed();
    }

    @GameTest(template = "test/ritual_empty", batch = "smart_water", timeoutTicks = 100)
    public static void shallowBrooksBranchAndCrossChunkBorders(GameTestHelper helper) {
        var courses = SmartWaterwaysFeature.layout(42, 0, 0, (x, z) -> 60);
        int branches = 0;
        for (var brook : courses) {
            if (!brook.brook()) { continue; }
            var chunks = new HashSet<Long>();
            for (var point : brook.points()) {
                chunks.add(net.minecraft.world.level.ChunkPos.asLong(point.getX() >> 4, point.getZ() >> 4));
                var column = SmartWaterwaysFeature.column(brook, point.getX(), point.getZ());
                helper.assertTrue(column != null && column.water() && column.depth() >= 2 && column.depth() <= 3,
                        "Brook centerlines must remain shallow and continuous");
            }
            helper.assertTrue(chunks.size() >= 2, "Brooks must continue across chunks instead of resetting at the border");
            for (var river : courses) {
                if (river.brook() || river.lakeRadius() > 0) { continue; }
                if (river.points().contains(brook.points().get(0))
                        && river.points().contains(brook.points().get(brook.points().size() - 1))) { branches++; break; }
            }
        }
        helper.assertTrue(branches >= 2, "Main rivers must support two tributary arms that split off and reconnect");
        helper.succeed();
    }

    @GameTest(template = "test/ritual_empty", batch = "smart_water", timeoutTicks = 100)
    public static void unsupportedCrystalsRepairWithoutRemovingSupportedOnes(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(7, 0, 7)).east(2304).atY(120);
        level.setBlock(pos.below(), Blocks.AIR.defaultBlockState(), 2);
        var crystal = (net.smartgo.smartcraft.block.custom.SmartCrystalBlock) ModBlocks.SMART_CRYSTAL.get();
        var state = crystal.defaultBlockState();
        level.setBlock(pos, state, 2);
        crystal.randomTick(state, level, pos, net.minecraft.util.RandomSource.create(42));
        helper.assertTrue(level.isEmptyBlock(pos), "Old unsupported crystals must be removed");
        level.setBlock(pos.below(), ModBlocks.SMART_STONE.get().defaultBlockState(), 2);
        level.setBlock(pos, state, 2);
        crystal.randomTick(state, level, pos, net.minecraft.util.RandomSource.create(42));
        helper.assertTrue(level.getBlockState(pos).is(crystal), "Valid crystal supports must remain intact");
        helper.assertTrue(state.getLightEmission(level, pos) == 11,
                "Crystals should emit slightly stronger normal light without an additive overlay");
        helper.succeed();
    }

    @GameTest(template = "test/ritual_empty", batch = "smart_water", timeoutTicks = 300)
    public static void aguabenditaHealsPlayersInItWithRegenerationTwo(GameTestHelper helper) {
        var level = helper.getLevel();
        for (int x = 3; x <= 5; x++) for (int z = 3; z <= 5; z++) for (int y = 1; y <= 3; y++) {
            boolean pool = x == 4 && z == 4 && y > 1;
            helper.setBlock(new BlockPos(x, y, z), pool ? ModBlocks.SMART_WATER.get() : ModBlocks.SMART_STONE.get());
        }
        var p = new net.minecraft.server.level.ServerPlayer(level.getServer(), level, new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "Bath"));
        p.connection = new net.minecraft.server.network.ServerGamePacketListenerImpl(level.getServer(),
                new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND), p);
        var at = helper.absolutePos(new BlockPos(4, 2, 4));
        p.moveTo(at.getX() + .5, at.getY(), at.getZ() + .5, 0, 0);
        level.addNewPlayer(p);
        p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        p.getFoodData().setFoodLevel(10);   // too hungry to heal by himself
        p.setHealth(4);
        var regeneration = net.minecraft.world.effect.MobEffects.REGENERATION;
        // Fake players only do what the test does for them: tick them as their connection would.
        helper.onEachTick(() -> { if (!p.isRemoved()) p.doTick(); });
        helper.runAfterDelay(160, () -> {
            var effect = p.getEffect(regeneration);
            float health = p.getHealth();
            p.removeEffect(regeneration);
            var dry = helper.absolutePos(new BlockPos(8, 2, 8));
            p.moveTo(dry.getX() + .5, dry.getY(), dry.getZ() + .5, 0, 0);
            helper.runAfterDelay(5, () -> {
                boolean outside = p.hasEffect(regeneration);
                level.removePlayerImmediately(p, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
                helper.assertTrue(effect != null && effect.getAmplifier() == 1, "Regeneration II in the water: " + effect);
                helper.assertTrue(health >= 8 && health <= 11, "it really heals, one point every 25 ticks: " + health);
                helper.assertFalse(outside, "nothing out of the water");
                helper.succeed();
            });
        });
    }

    @GameTest(template = "test/ritual_empty", batch = "smart_water", timeoutTicks = 100)
    public static void treeCanopyCannotOccupyFallingWater(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos base = helper.absolutePos(new BlockPos(7, 0, 7)).east(2560).atY(100);
        for (BlockPos pos : BlockPos.betweenClosed(base.offset(-10, 0, -10), base.offset(10, 20, 10))) {
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
        }
        level.setBlock(base.below(), ModBlocks.SMART_CRUST.get().defaultBlockState(), 2);
        var random = net.minecraft.util.RandomSource.create(42);
        int variant = random.nextInt(net.smartgo.smartcraft.worldgen.SmartCrimsonTreeFeature.VARIANTS);
        var plan = net.smartgo.smartcraft.worldgen.SmartCrimsonTreeFeature.blueprint(base, random, variant);
        BlockPos falling = plan.entrySet().stream().filter(entry -> entry.getValue().is(ModBlocks.SMART_CRIMSON_LEAVES.get()))
                .map(java.util.Map.Entry::getKey).findFirst().orElseThrow();
        level.setBlock(falling, ModBlocks.SMART_WATER.get().defaultBlockState().setValue(LiquidBlock.LEVEL, 8), 2);
        boolean placed = net.smartgo.smartcraft.worldgen.ModWorldFeatures.CRIMSON_TREE.get().place(
                net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration.INSTANCE,
                level, level.getChunkSource().getGenerator(), net.minecraft.util.RandomSource.create(42), base);
        helper.assertTrue(!placed && level.isEmptyBlock(base), "Tree must be cancelled before its canopy obstructs a waterfall");
        helper.assertTrue(level.getBlockState(falling).is(ModBlocks.SMART_WATER.get()), "Water must take priority over foliage");
        helper.succeed();
    }
}
