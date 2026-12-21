package net.smartgo.smartcraft.gametest;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.block.ModBlocks;
import net.smartgo.smartcraft.block.custom.SapofuerteSnareBlock;
import net.smartgo.smartcraft.entity.AlanreyesBalance;
import net.smartgo.smartcraft.entity.AlanreyesKing;
import net.smartgo.smartcraft.entity.ModEntities;
import net.smartgo.smartcraft.worldgen.SmartUndergroundDungeon;

/**
 * Piso 4 and the throne after the 2026-12-20 update: the renewed plan (more halls on Piso 4, the throne hall entered
 * only from the east), the silk snares that grow back, the ember tiles, and the king who waits small before the
 * throne and grows when someone comes close.
 */
@GameTestHolder(SmartCraft.MOD_ID)
@PrefixGameTestTemplate(false)
public final class SapofuerteFloorFourGameTests {
    private static final String TEMPLATE = "test/ritual_empty";

    private static void floor(GameTestHelper helper) {
        for (int x = 0; x < 15; x++) for (int z = 0; z < 15; z++) {
            helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
            for (int y = 2; y < 11; y++) helper.setBlock(new BlockPos(x, y, z), Blocks.AIR);
        }
    }
    private static ServerPlayer player(GameTestHelper helper, int x, int z) {
        var level = helper.getLevel();
        var player = new ServerPlayer(level.getServer(), level, new GameProfile(UUID.randomUUID(), "P4" + UUID.randomUUID().toString().substring(0, 8)));
        player.connection = new ServerGamePacketListenerImpl(level.getServer(), new Connection(PacketFlow.SERVERBOUND), player);
        var pos = helper.absolutePos(new BlockPos(x, 2, z));
        player.moveTo(pos.getX() + .5, pos.getY(), pos.getZ() + .5, 90, 0);
        level.addNewPlayer(player);
        player.setGameMode(GameType.SURVIVAL);
        return player;
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 20)
    public static void renewedThroneHallIsEnteredFromTheEast(GameTestHelper helper) {
        int oldHalls = 0, newHalls = 0;
        for (long seed = 1; seed <= 12; seed++) {
            var layout = SmartUndergroundDungeon.layout(seed * 7919L, true);
            helper.assertTrue(layout.renewed(), "Renewed plan");
            var room = layout.throne().orElseThrow();
            var maze = layout.mazes().stream().filter(m -> m.level() == SmartUndergroundDungeon.THRONE_LEVEL).findFirst().orElseThrow();
            int p = maze.pitch(), doors = 0;
            for (int i = 0; i < maze.nx(); i++) for (int j = 0; j < maze.nz(); j++) {
                int x = maze.x0() + i * p + p / 2, z = maze.z0() + j * p + p / 2;
                if (!room.contains(x, z)) continue;
                for (int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                    int ox = x + d[0] * p, oz = z + d[1] * p;
                    if (!maze.inside(i + d[0], j + d[1]) || room.contains(ox, oz) || !maze.open(i, j, d[0], d[1])) continue;
                    helper.assertTrue(d[0] == 1, "Seed " + seed + ": a door of the throne hall is not on the east wall");
                    helper.assertTrue(Math.abs(z - room.z()) <= p, "Seed " + seed + ": the door is in front of the stair (" + (z - room.z()) + ")");
                    doors++;
                }
            }
            helper.assertTrue(doors >= 1, "Seed " + seed + ": the throne hall has a way in");
            oldHalls += (int) SmartUndergroundDungeon.layout(seed * 7919L).rooms().stream().filter(r -> r.level() == 3).count();
            newHalls += (int) layout.rooms().stream().filter(r -> r.level() == 3).count();
        }
        helper.assertTrue(newHalls > oldHalls + 12, "More halls on Piso 4: " + oldHalls + " -> " + newHalls);
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 40)
    public static void silkSnareBreaksAndGrowsBack(GameTestHelper helper) {
        floor(helper);
        var rel = new BlockPos(7, 2, 7);
        helper.setBlock(rel, ModBlocks.SAPOFUERTE_SNARE.get());
        var player = player(helper, 3, 3);
        var pos = helper.absolutePos(rel);
        helper.runAfterDelay(1, () -> {
            helper.assertTrue(player.gameMode.destroyBlock(pos), "Broken by hand");
            var state = helper.getLevel().getBlockState(pos);
            helper.assertTrue(state.is(ModBlocks.SAPOFUERTE_SNARE.get()) && !state.getValue(SapofuerteSnareBlock.ARMED), "Only dormant: " + state);
            helper.assertTrue(helper.getLevel().getBlockTicks().hasScheduledTick(pos, ModBlocks.SAPOFUERTE_SNARE.get()), "Grows back later");
            state.tick(helper.getLevel(), pos, helper.getLevel().random);
            helper.assertTrue(helper.getLevel().getBlockState(pos).getValue(SapofuerteSnareBlock.ARMED), "Woven back");
            player.discard();
            helper.succeed();
        });
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 40)
    public static void emberTileBurnsUnlessYouSneak(GameTestHelper helper) {
        floor(helper);
        var rel = new BlockPos(7, 1, 7);
        helper.setBlock(rel, ModBlocks.SAPOFUERTE_EMBER.get());
        var player = player(helper, 7, 7);
        var pos = helper.absolutePos(rel);
        helper.runAfterDelay(1, () -> {
            var state = helper.getLevel().getBlockState(pos);
            player.setShiftKeyDown(true);
            state.getBlock().stepOn(helper.getLevel(), pos, state, player);
            helper.assertFalse(player.isOnFire(), "Sneaking over it is safe");
            player.setShiftKeyDown(false);
            state.getBlock().stepOn(helper.getLevel(), pos, state, player);
            helper.assertTrue(player.getRemainingFireTicks() > 60, "A careless step sets you on fire: " + player.getRemainingFireTicks());
            player.discard();
            helper.succeed();
        });
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 200)
    public static void kingWaitsSmallAndGrowsWhenYouComeClose(GameTestHelper helper) {
        floor(helper);
        var king = ModEntities.ALANREYES_KING.get().create(helper.getLevel());
        var at = helper.absolutePos(new BlockPos(0, 2, 0));
        king.moveTo(at.getX() + .5, at.getY(), at.getZ() + .5, 0, 0);
        king.setArena(Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(7, 2, 7))), 12, Long.MIN_VALUE);
        king.setPersistenceRequired();
        king.holdMoves();
        king.await();
        helper.getLevel().addFreshEntity(king);
        var player = player(helper, 14, 14);
        helper.runAfterDelay(5, () -> {
            helper.assertTrue(king.waiting(), "Still waiting while nobody is close");
            helper.assertTrue(king.getBbHeight() < 2.5F, "Small while he waits: " + king.getBbHeight());
            float health = king.getHealth();
            king.hurt(helper.getLevel().damageSources().generic(), 50);
            helper.assertTrue(king.getHealth() == health, "No harm while waiting");
            var near = helper.absolutePos(new BlockPos(6, 2, 6));
            player.teleportTo(near.getX() + .5, near.getY(), near.getZ() + .5);
        });
        helper.runAfterDelay(8, () -> helper.assertTrue(king.pose() == AlanreyesKing.INTRO, "He wakes when someone comes close: " + king.pose()));
        helper.runAfterDelay(10 + AlanreyesBalance.KING_GROW, () -> {
            helper.assertTrue(king.getBbHeight() > 1.8F * AlanreyesBalance.KING_SCALE - .1F, "Full size: " + king.getBbHeight());
            king.discard(); player.discard();
            helper.succeed();
        });
    }
}
