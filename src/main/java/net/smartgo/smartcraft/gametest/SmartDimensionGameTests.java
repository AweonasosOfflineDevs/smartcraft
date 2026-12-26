package net.smartgo.smartcraft.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.block.entity.SmartRingLayout;
import net.smartgo.smartcraft.block.entity.SmartRingStructure;
import net.smartgo.smartcraft.dimension.SmartArrivalData;
import net.smartgo.smartcraft.dimension.SmartDimensionTravel;

@GameTestHolder(SmartCraft.MOD_ID)
@PrefixGameTestTemplate(false)
public class SmartDimensionGameTests {
    private record TestSession(ServerPlayer player, io.netty.channel.embedded.EmbeddedChannel channel) {
        void close() {
            player.serverLevel().getServer().getPlayerList().remove(player);
            channel.finishAndReleaseAll();
        }
    }

    private static TestSession player(GameTestHelper helper, String name) {
        var connection = new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
        var channel = new io.netty.channel.embedded.EmbeddedChannel();
        channel.pipeline().addLast("discard_packets", new io.netty.channel.ChannelOutboundHandlerAdapter() {
            @Override public void write(io.netty.channel.ChannelHandlerContext context, Object message,
                                        io.netty.channel.ChannelPromise promise) {
                io.netty.util.ReferenceCountUtil.release(message);
                promise.setSuccess();
            }
        });
        channel.pipeline().addLast("packet_handler", connection);
        channel.pipeline().fireChannelActive();
        channel.attr(io.netty.util.AttributeKey.<String>valueOf("fml:netversion"))
                .set(net.minecraftforge.network.NetworkConstants.NETVERSION);
        connection.setProtocol(net.minecraft.network.ConnectionProtocol.PLAY);
        var player = new ServerPlayer(helper.getLevel().getServer(), helper.getLevel(),
                new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), name));
        try {
            helper.getLevel().getServer().getPlayerList().placeNewPlayer(connection, player);
        } catch (RuntimeException failure) {
            com.mojang.logging.LogUtils.getLogger().error("Unable to connect the dimension test player", failure);
            channel.finishAndReleaseAll();
            throw failure;
        }
        return new TestSession(player, channel);
    }
    private static void sourceRing(GameTestHelper helper, BlockPos origin, Direction facing) {
        for (int x = -7; x <= 7; x++) {
            for (int y = 0; y <= 10; y++) {
                for (int z = -7; z <= 7; z++) {
                    helper.getLevel().setBlock(origin.offset(x, y, z), Blocks.AIR.defaultBlockState(), 3);
                }
            }
        }
        SmartRingStructure structure = new SmartRingStructure(helper.getLevel());
        structure.generate(origin, facing);
        helper.assertTrue(structure.activate(origin, facing), "Source ring must activate");
    }

    @GameTest(template = "test/ritual_empty", batch = "smart_dimension", timeoutTicks = 240)
    public static void twoPlayersTravelAndReturnToTheirOwnPortals(GameTestHelper helper) {
        var dimension = helper.getLevel().getServer().getLevel(SmartDimensionTravel.SMART);
        helper.assertTrue(dimension != null, "Smart dimension must load from its data files");
        helper.assertTrue(dimension.dimensionType().effectsLocation().equals(
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(SmartCraft.MOD_ID, "smart")),
                "Smart dimension must select its custom sky effects instead of the Overworld sky");
        BlockPos firstOrigin = helper.absolutePos(new BlockPos(7, 0, 7));
        BlockPos secondOrigin = firstOrigin.east(48);
        sourceRing(helper, firstOrigin, Direction.NORTH);
        sourceRing(helper, secondOrigin, Direction.EAST);
        TestSession firstSession = player(helper, "SmartTest1");
        TestSession secondSession = player(helper, "SmartTest2");
        ServerPlayer first = firstSession.player();
        ServerPlayer second = secondSession.player();
        BlockPos firstPortal = SmartRingLayout.at(firstOrigin, Direction.NORTH, 0, 3, 0);
        BlockPos secondPortal = SmartRingLayout.at(secondOrigin, Direction.EAST, 0, 3, 0);
        // Existing terrain is deliberately below the generator/sea-level estimate.
        CompoundTag legacyHub = new CompoundTag();
        legacyHub.putLong("Origin", new BlockPos(0, 100, 0).asLong());
        legacyHub.putBoolean("GroundPrepared", true);
        dimension.getDataStorage().set("smartcraft_arrival", SmartArrivalData.load(legacyHub));
        int expectedFloor = 40;
        // Older test-world chunks can contain Overworld oceans; isolate the dry Smart terrain fixture.
        for (int x = -7; x <= 7; x++) {
            for (int z = -4; z <= 4; z++) {
                if (Math.abs(x) != 7 && Math.abs(z) != 4) { continue; }
                for (int y = 20; y <= 100; y++) {
                    dimension.setBlock(new BlockPos(x, y, z), net.smartgo.smartcraft.block.ModBlocks.SMART_STONE.get().defaultBlockState(), 3);
                }
            }
        }
        for (int x = -6; x <= 6; x++) {
            for (int z = -3; z <= 3; z++) {
                int surface = expectedFloor + Math.floorMod(x + z, 5);
                for (int y = 20; y <= 100; y++) {
                    var block = y == surface || y == 100 ? net.smartgo.smartcraft.block.ModBlocks.SMART_CRUST.get()
                            : y < surface || x == 0 && z == 0 ? net.smartgo.smartcraft.block.ModBlocks.SMART_STONE.get() : Blocks.AIR;
                    dimension.setBlock(new BlockPos(x, y, z), block.defaultBlockState(), 3);
                }
            }
        }
        // A shallow cave and one bare-stone column used to reject the entire central hub.
        dimension.setBlock(new BlockPos(3, 35, 2), Blocks.AIR.defaultBlockState(), 3);
        dimension.setBlock(new BlockPos(-3, 44, 2), net.smartgo.smartcraft.block.ModBlocks.SMART_STONE.get().defaultBlockState(), 3);
        BlockPos lavaBorder = new BlockPos(7, expectedFloor + 1, 3);
        dimension.setBlock(lavaBorder, Blocks.LAVA.defaultBlockState(), 3);
        BlockPos cutProbe = new BlockPos(6, expectedFloor + 20, 3);
        BlockPos craterObstacle = new BlockPos(5, expectedFloor + 4, 3);
        dimension.setBlock(craterObstacle, Blocks.CHEST.defaultBlockState(), 3);
        BlockPos previousMachine = new BlockPos(0, 101, -2);
        dimension.setBlock(previousMachine, net.smartgo.smartcraft.block.ModBlocks.SMARTIZADOR.get().defaultBlockState()
                .setValue(net.smartgo.smartcraft.block.custom.SmartizadorBlock.FACING, Direction.NORTH), 3);
        ((net.smartgo.smartcraft.block.entity.SmartizadorBlockEntity) dimension.getBlockEntity(previousMachine)).inventory
                .setStackInSlot(0, new net.minecraft.world.item.ItemStack(net.smartgo.smartcraft.block.ModBlocks.SMART.get(), 12));
        BlockPos outsideProbe = cutProbe.east(10);
        dimension.setBlock(cutProbe, net.smartgo.smartcraft.block.ModBlocks.SMART_STONE.get().defaultBlockState(), 3);
        var outsideOriginal = dimension.getBlockState(outsideProbe);
        dimension.setBlock(outsideProbe, Blocks.GOLD_BLOCK.defaultBlockState(), 3);
        java.util.Map<BlockPos, net.minecraft.world.level.block.state.BlockState> subsoil = new java.util.HashMap<>();
        for (int x = -6; x <= 6; x++) {
            for (int z = -3; z <= 3; z++) {
                BlockPos pos = new BlockPos(x, expectedFloor - 1, z);
                subsoil.put(pos, dimension.getBlockState(pos));
            }
        }
        try {
            helper.assertTrue(!SmartDimensionTravel.prepareArrival(dimension) && SmartArrivalData.get(dimension).preparing(),
                    "First arrival must start a progressive crater instead of deleting columns instantly");
            var pending = SmartArrivalData.get(dimension);
            int before = pending.remaining();
            int batchSize = net.smartgo.smartcraft.dimension.SmartArrivalTerrain.batchSize(pending);
            helper.assertTrue(before > batchSize, "Crater fixture must contain a meaningful excavation");
            net.smartgo.smartcraft.dimension.SmartArrivalTerrain.advance(dimension);
            int processed = before - pending.remaining();
            helper.assertTrue(processed >= 64 && processed <= batchSize, "Excavation must progress faster while staying within its per-tick limit");
            CompoundTag partial = pending.save(new CompoundTag());
            var restored = SmartArrivalData.load(partial);
            helper.assertTrue(restored.preparing() && restored.remaining() == pending.remaining(), "Crater progress must survive saving");
            dimension.getDataStorage().set("smartcraft_arrival", restored);
            for (int batch = 0; batch < 20000 && restored.preparing(); batch++) {
                net.smartgo.smartcraft.dimension.SmartArrivalTerrain.advance(dimension);
            }
            helper.assertTrue(restored.groundPrepared(), "Crater must finish with an active arrival gate");
            BlockPos debris = new BlockPos(12, expectedFloor + 30, 0);
            dimension.setBlock(debris.below(), Blocks.AIR.defaultBlockState(), 3);
            dimension.setBlock(debris, net.smartgo.smartcraft.block.ModBlocks.SMART_CRUST.get().defaultBlockState(), 3);
            BlockPos supportedCrust = debris.south();
            dimension.setBlock(supportedCrust.below(), net.smartgo.smartcraft.block.ModBlocks.SMART_STONE.get().defaultBlockState(), 3);
            dimension.setBlock(supportedCrust, net.smartgo.smartcraft.block.ModBlocks.SMART_CRUST.get().defaultBlockState(), 3);
            net.smartgo.smartcraft.dimension.SmartArrivalTerrain.removeFloatingCrust(dimension, restored.origin());
            helper.assertTrue(dimension.isEmptyBlock(debris), "Portal preparation must remove floating meteor-like crust debris");
            helper.assertTrue(dimension.getBlockState(supportedCrust).is(net.smartgo.smartcraft.block.ModBlocks.SMART_CRUST.get()),
                    "Debris cleanup must preserve supported terrain and island surfaces");
            helper.assertTrue(dimension.isEmptyBlock(craterObstacle), "A container in the crater must be cleared instead of rejecting every arrival");
            var movedMachine = (net.smartgo.smartcraft.block.entity.SmartizadorBlockEntity) dimension.getBlockEntity(
                    SmartRingLayout.machinePosition(restored.origin(), Direction.NORTH));
            helper.assertTrue(movedMachine.inventory.getStackInSlot(0).getCount() == 12,
                    "Crater migration must preserve the original Smartizador inventory across saving");
            first.teleportTo(helper.getLevel(), firstPortal.getX() + 0.5, firstPortal.getY(), firstPortal.getZ() + 0.5, 0, 0);
            second.teleportTo(helper.getLevel(), secondPortal.getX() + 0.5, secondPortal.getY(), secondPortal.getZ() + 0.5, 0, 0);
            helper.assertTrue(SmartDimensionTravel.tryTravel(first, firstPortal), "First player must enter Smart dimension");
            helper.assertTrue(SmartDimensionTravel.tryTravel(second, secondPortal), "Second player must enter Smart dimension");
            helper.assertTrue(first.serverLevel() == dimension && second.serverLevel() == dimension, "Both players must arrive in the custom world");
            helper.assertTrue(first.blockPosition().equals(new BlockPos(0, expectedFloor + 1, 3)),
                    "Arrival must use its dedicated clear landing outside the portal frame");
            helper.assertTrue(dimension.getFluidState(lavaBorder).isEmpty(), "Lava beside the fixed hub must be sealed before it can flood the arrival");
            BlockPos hub = SmartArrivalData.get(dimension).origin();
            helper.assertTrue(hub != null && new SmartRingStructure(dimension).hasAllPortal(hub, Direction.NORTH), "A complete return ring must be generated automatically");
            helper.assertTrue(hub.getX() == 0 && hub.getZ() == 0, "Every source portal must use the shared X=0 Z=0 hub");
            helper.assertTrue(hub.getY() == expectedFloor, "Arrival must cut into the lowest terrain level instead of sitting on the highest column");
            helper.assertTrue(dimension.isEmptyBlock(cutProbe) && dimension.getBlockState(outsideProbe).is(Blocks.GOLD_BLOCK),
                    "Crater clearing must remain inside the four chunks around the origin");
            for (var entry : subsoil.entrySet()) {
                helper.assertTrue(dimension.getBlockState(entry.getKey()).equals(entry.getValue()), "Arrival must not build support pillars below the ground plane");
                BlockPos surface = entry.getKey().above();
                helper.assertTrue(!dimension.isEmptyBlock(surface), "Every column in the 13 by 7 area must have a ground block");
            }
            helper.assertTrue(first.blockPosition().distSqr(second.blockPosition()) < 16, "Different source coordinates must lead to the same arrival point");
            var generator = dimension.getChunkSource().getGenerator();
            helper.assertTrue(generator instanceof net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator
                    && ((net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator) generator).generatorSettings().value().defaultBlock()
                    .is(net.smartgo.smartcraft.block.ModBlocks.SMART_STONE.get()), "Smart terrain must use its own rock, not vanilla Overworld stone");
            helper.assertTrue(!((net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator) generator)
                    .generatorSettings().value().oreVeinsEnabled(),
                    "Smart terrain must not generate Overworld copper/granite or iron/tuff veins");
            dimension.getChunk(100, 100);
            boolean foundRock = false;
            for (int y = -48; y < 144; y += 8) {
                if (dimension.getBlockState(new BlockPos(1608, y, 1608)).is(net.smartgo.smartcraft.block.ModBlocks.SMART_STONE.get())) { foundRock = true; break; }
            }
            helper.assertTrue(foundRock, "New chunks must contain the new Smart terrain");
            CompoundTag saved = SmartArrivalData.get(dimension).save(new CompoundTag());
            helper.assertTrue(SmartArrivalData.load(saved).origin().equals(hub), "Arrival location must survive saving");
            helper.assertTrue(SmartArrivalData.load(saved).groundPrepared(), "Prepared terrain must be persisted so it is not cleared on every visit");
            String biome = dimension.getBiome(first.blockPosition()).unwrapKey().orElseThrow().location().getPath();
            helper.assertTrue(biome.equals("aweonaso_groove") || biome.equals("smart_fractured_lands"),
                    "Custom terrain must use one of the two Smart biomes");
            helper.assertTrue(!first.isInWall() && !second.isInWall(), "Arrival must have room for players");
            BlockPos protectedHead = SmartRingLayout.at(hub, Direction.NORTH, 0, 9, -1);
            var survivalBreak = new net.minecraftforge.event.level.BlockEvent.BreakEvent(dimension, protectedHead,
                    dimension.getBlockState(protectedHead), first);
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(survivalBreak);
            helper.assertTrue(survivalBreak.isCanceled(), "Shared return portal must reject survival breaking");
            first.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
            var creativeBreak = new net.minecraftforge.event.level.BlockEvent.BreakEvent(dimension, protectedHead,
                    dimension.getBlockState(protectedHead), first);
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(creativeBreak);
            helper.assertTrue(creativeBreak.isCanceled(), "Shared return portal must also reject creative breaking");
            first.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
            helper.assertTrue(!net.smartgo.smartcraft.dimension.SmartHubProtection.protects(helper.getLevel(), firstPortal),
                    "Overworld portals must remain destructible");
            dimension.explode(null, protectedHead.getX() + 0.5, protectedHead.getY() + 0.5,
                    protectedHead.getZ() + 0.5, 2, net.minecraft.world.level.Level.ExplosionInteraction.TNT);
            helper.assertTrue(new SmartRingStructure(dimension).isIntact(hub, Direction.NORTH),
                    "Explosion must preserve every structural block of the central gate");
            // Commands bypass break events: the protected gate must repair that too.
            dimension.setBlock(protectedHead, Blocks.AIR.defaultBlockState(), 3);
            helper.runAfterDelay(25, () -> helper.assertTrue(dimension.getBlockState(protectedHead)
                    .is(net.smartgo.smartcraft.block.entity.SmartRitual.HEADS), "Protected gate must restore damage that bypasses break events"));
            BlockPos hubPortal = SmartRingLayout.at(hub, Direction.NORTH, 0, 3, 0);
            helper.assertTrue(!SmartDimensionTravel.tryTravel(first, hubPortal), "Cooldown must prevent immediate portal bouncing");
            helper.runAfterDelay(90, () -> {
                try {
                    helper.assertTrue(first.serverLevel() == dimension && second.serverLevel() == dimension, "Arrival must remain outside the portal film");
                    helper.assertTrue(new SmartRingStructure(dimension).isIntact(hub, Direction.NORTH), "Ground-level arrival frame must remain intact after world ticks");
                    helper.assertTrue(new SmartRingStructure(dimension).hasAllPortal(hub, Direction.NORTH), "Ground-level arrival film must remain active after world ticks");
                    helper.assertTrue(SmartDimensionTravel.tryTravel(first, hubPortal), "First player must return");
                    helper.assertTrue(SmartDimensionTravel.tryTravel(second, hubPortal), "Second player must return");
                    helper.assertTrue(first.serverLevel() == helper.getLevel() && second.serverLevel() == helper.getLevel(), "Both players must return to their source dimension");
                    Vec3 firstHome = Vec3.atBottomCenterOf(SmartRingLayout.at(firstOrigin, Direction.NORTH, 0, 1, 1));
                    Vec3 secondHome = Vec3.atBottomCenterOf(SmartRingLayout.at(secondOrigin, Direction.EAST, 0, 1, 1));
                    helper.assertTrue(first.position().distanceToSqr(firstHome) < 16 && second.position().distanceToSqr(secondHome) < 16, "Each player must return to their own portal, not another player's");
                    helper.assertTrue(!first.isInWall() && !second.isInWall(), "Return must be outside solid blocks");
                    helper.succeed();
                } finally {
                    firstSession.close();
                    secondSession.close();
                }
            });
        } catch (RuntimeException | AssertionError failure) {
            firstSession.close();
            secondSession.close();
            throw failure;
        } finally {
            dimension.setBlock(outsideProbe, outsideOriginal, 3);
        }
    }

    /** A portal block of the Smart dimension to leave through, away from the shared hub. */
    private static BlockPos exit(net.minecraft.server.level.ServerLevel smart) {
        BlockPos exit = new BlockPos(200, 200, 200);
        smart.setBlock(exit, net.smartgo.smartcraft.block.ModBlocks.SMART_PORTAL.get().defaultBlockState(), 2);
        return exit;
    }

    @GameTest(template = "test/ritual_empty", batch = "smart_dimension_return")
    public static void whoeverArrivesWithoutThePortalGoesBackWhereTheyWere(GameTestHelper helper) {
        var smart = helper.getLevel().getServer().getLevel(SmartDimensionTravel.SMART);
        BlockPos home = helper.absolutePos(new BlockPos(7, 1, 7));
        helper.getLevel().setBlock(home.below(), Blocks.STONE.defaultBlockState(), 3);
        BlockPos exit = exit(smart);
        TestSession session = player(helper, "SmartTpa");
        try {
            ServerPlayer player = session.player();
            player.teleportTo(helper.getLevel(), home.getX() + 0.5, home.getY(), home.getZ() + 0.5, 0, 0);
            // What /tp, /tpa and other mods do: no portal involved.
            player.teleportTo(smart, 200.5, 200, 202.5, 0, 0);
            helper.assertTrue(SmartDimensionTravel.tryTravel(player, exit), "The portal must let them out");
            helper.assertTrue(player.serverLevel() == helper.getLevel(), "They must leave the Smart dimension");
            helper.assertTrue(player.blockPosition().closerThan(home, 4), "They must return where they were, not to " + player.blockPosition());
            helper.succeed();
        } finally {
            session.close();
            smart.setBlock(exit, Blocks.AIR.defaultBlockState(), 2);
        }
    }

    /** Sends a player with no way back out of the Smart dimension, with the world's spawn at the given place. */
    private static void returnWithoutOrigin(GameTestHelper helper, String name, BlockPos spawnAt,
                                            java.util.function.Consumer<ServerPlayer> check) {
        var level = helper.getLevel();
        var smart = level.getServer().getLevel(SmartDimensionTravel.SMART);
        // Daylight takes a few ticks to settle in what was just built.
        helper.runAfterDelay(20, () -> {
            BlockPos spawn = level.getSharedSpawnPos();
            float angle = level.getSharedSpawnAngle();
            BlockPos exit = exit(smart);
            TestSession session = player(helper, name);
            try {
                ServerPlayer player = session.player();
                level.setDefaultSpawnPos(spawnAt, 0);
                player.teleportTo(smart, 200.5, 200, 202.5, 0, 0);
                player.getPersistentData().getCompound(net.minecraft.world.entity.player.Player.PERSISTED_NBT_TAG).remove("SmartDimensionTravel");
                helper.assertTrue(SmartDimensionTravel.tryTravel(player, exit), "The portal must let them out");
                helper.assertTrue(player.serverLevel() == level, "They must leave the Smart dimension");
                check.accept(player);
                helper.succeed();
            } finally {
                session.close();
                level.setDefaultSpawnPos(spawn, angle);
                smart.setBlock(exit, Blocks.AIR.defaultBlockState(), 2);
            }
        });
    }

    @GameTest(template = "test/ritual_empty", batch = "smart_dimension_spawn")
    public static void withoutAnOriginTheReturnIsOnTheSurfaceNotInACave(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos cave = helper.absolutePos(new BlockPos(7, 4, 7));
        for (BlockPos pos : BlockPos.betweenClosed(cave.offset(-2, -4, -2), cave.offset(2, 8, 2))) {
            level.setBlock(pos, Blocks.STONE.defaultBlockState(), 3);
        }
        level.setBlock(cave, Blocks.AIR.defaultBlockState(), 3);
        level.setBlock(cave.above(), Blocks.AIR.defaultBlockState(), 3);
        // In modded terrain the spawn's height can be deep under the surface.
        returnWithoutOrigin(helper, "SmartLost", cave, player -> helper.assertTrue(player.getY() > cave.getY() + 2,
                "They must come out on the surface, not in the cave at " + player.blockPosition()));
    }

    @GameTest(template = "test/ritual_empty", batch = "smart_dimension_return")
    public static void withoutAnOriginTheReturnIsAtTheSpawnNotOnTheRoofAboveIt(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos spawn = helper.absolutePos(new BlockPos(7, 2, 7));
        for (BlockPos pos : BlockPos.betweenClosed(spawn.offset(-2, -1, -2), spawn.offset(2, -1, 2))) {
            level.setBlock(pos, Blocks.STONE.defaultBlockState(), 3);
        }
        // A server's spawn hub: open at the sides, with a roof high above.
        for (BlockPos pos : BlockPos.betweenClosed(spawn.offset(-3, 30, -3), spawn.offset(3, 30, 3))) {
            level.setBlock(pos, Blocks.STONE.defaultBlockState(), 3);
        }
        returnWithoutOrigin(helper, "SmartHub", spawn, player -> {
            try {
                helper.assertTrue(Math.abs(player.getY() - spawn.getY()) < 3,
                        "They must come out at the spawn, not on the roof at " + player.blockPosition());
            } finally {
                for (BlockPos pos : BlockPos.betweenClosed(spawn.offset(-3, 30, -3), spawn.offset(3, 30, 3))) {
                    level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
                }
            }
        });
    }
}
