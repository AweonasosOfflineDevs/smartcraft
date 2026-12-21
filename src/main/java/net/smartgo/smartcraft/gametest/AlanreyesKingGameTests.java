package net.smartgo.smartcraft.gametest;

import java.util.UUID;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.block.ModBlocks;
import net.smartgo.smartcraft.entity.AlanreyesBalance;
import net.smartgo.smartcraft.entity.AlanreyesKing;
import net.smartgo.smartcraft.entity.AlanreyesThrone;
import net.smartgo.smartcraft.entity.ModEntities;
import net.smartgo.smartcraft.entity.SilkCocoon;
import net.smartgo.smartcraft.worldgen.SmartUndergroundDungeon;

/**
 * Alanreyes, rey de la Sapofuerte (throne boss): his charge and slime, his threads and their harder cocoon, his eggs
 * hatching Guneitors, his copies of the four characters, and the wall of the Ruins that opens the first time he falls.
 */
@GameTestHolder(SmartCraft.MOD_ID)
@PrefixGameTestTemplate(false)
public final class AlanreyesKingGameTests {
    private static final String TEMPLATE = "test/ritual_empty", BATCH = "alanreyes_rey";
    /** ServerPlayer.spawnInvulnerableTime (60) only counts down while the player is ticked in the level. */
    private static final int SPAWN_PROTECTION = 65;

    private static void floor(GameTestHelper helper) {
        for (int x = 0; x < 15; x++) for (int z = 0; z < 15; z++) {
            helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
            for (int y = 2; y < 11; y++) helper.setBlock(new BlockPos(x, y, z), Blocks.AIR);
        }
    }
    private static ServerPlayer player(GameTestHelper helper, int x, int z) {
        var level = helper.getLevel();
        var player = new ServerPlayer(level.getServer(), level, new GameProfile(UUID.randomUUID(), "Rey" + UUID.randomUUID().toString().substring(0, 8)));
        player.connection = new ServerGamePacketListenerImpl(level.getServer(), new Connection(PacketFlow.SERVERBOUND), player);
        var pos = helper.absolutePos(new BlockPos(x, 2, z));
        player.moveTo(pos.getX() + .5, pos.getY(), pos.getZ() + .5, 90, 0);
        level.addNewPlayer(player);
        player.setGameMode(GameType.SURVIVAL);
        player.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100);
        player.setHealth(100);
        return player;
    }
    /** The king in the test area: arena centred on it, standing still (his moves are only the forced ones). */
    private static AlanreyesKing king(GameTestHelper helper, int x, int z) {
        var king = ModEntities.ALANREYES_KING.get().create(helper.getLevel());
        var pos = helper.absolutePos(new BlockPos(x, 2, z));
        king.moveTo(pos.getX() + .5, pos.getY(), pos.getZ() + .5, -90, 0);
        var centre = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(7, 2, 7)));
        king.setArena(centre, 6.5, Long.MIN_VALUE);
        king.setNoAi(true);
        king.holdMoves();
        helper.getLevel().addFreshEntity(king);
        return king;
    }

    // 1. Charge: he runs straight and leaves slime; standing in it slows and poisons.
    @GameTest(template = TEMPLATE, batch = BATCH + "_1", timeoutTicks = 140)
    public static void chargeLeavesSlimeThatSlowsAndPoisons(GameTestHelper helper) {
        floor(helper);
        var player = player(helper, 12, 7);
        var king = king(helper, 2, 7);
        double startX = king.getX();
        helper.runAfterDelay(2, king::forceCharge);
        helper.runAfterDelay(2 + AlanreyesBalance.CHARGE_PREP + 25, () -> {
            helper.assertTrue(king.getX() > startX + 4, "He ran: " + startX + " -> " + king.getX());
            helper.assertTrue(king.slimeSize() > 6, "Slime under his path: " + king.slimeSize());
            var slimed = helper.absolutePos(new BlockPos(4, 2, 7));
            helper.assertTrue(king.slimed(slimed), "Slime where he passed");
            player.teleportTo(slimed.getX() + .5, slimed.getY(), slimed.getZ() + .5);
            player.removeAllEffects();
        });
        helper.runAfterDelay(2 + AlanreyesBalance.CHARGE_PREP + 25 + 15, () -> {
            helper.assertTrue(player.hasEffect(MobEffects.MOVEMENT_SLOWDOWN) && player.hasEffect(MobEffects.POISON), "The slime slows and poisons");
            king.discard(); player.discard();
            helper.succeed();
        });
    }

    // 2. Threads: whoever stays on the marked spot is wrapped in a cocoon that takes more blows and knits back.
    @GameTest(template = TEMPLATE, batch = BATCH + "_2", timeoutTicks = 160)
    public static void threadsWrapInAHarderCocoon(GameTestHelper helper) {
        floor(helper);
        var player = player(helper, 11, 7);
        var king = king(helper, 3, 7);
        SilkCocoon[] cocoon = {null};
        helper.runAfterDelay(2, () -> {
            king.forceThreads();
            var marks = king.threadMarks();
            helper.assertTrue(marks.size() == AlanreyesBalance.THREADS, "Five 3x3 marks: " + marks.size());
            helper.assertTrue(marks.stream().anyMatch(m -> Math.abs(m.x - player.getX()) <= 1.5 && Math.abs(m.z - player.getZ()) <= 1.5), "One on the player");
        });
        helper.runAfterDelay(2 + AlanreyesBalance.THREAD_AIM + 3, () -> {
            helper.assertTrue(SilkCocoon.wrapped(player), "Caught in the silk");
            cocoon[0] = helper.getLevel().getEntitiesOfClass(SilkCocoon.class, player.getBoundingBox().inflate(1)).stream().findFirst().orElseThrow();
            cocoon[0].hurt(helper.getLevel().damageSources().playerAttack(player), 1);
            float one = cocoon[0].torn();
            helper.assertTrue(Math.abs(one - 1F / AlanreyesBalance.THREAD_COCOON_HITS) < 1e-4 && AlanreyesBalance.THREAD_COCOON_HITS > AlanreyesBalance.COCOON_HITS,
                    "One blow is 1/" + AlanreyesBalance.THREAD_COCOON_HITS + " (harder than the Capullera): " + one);
        });
        helper.runAfterDelay(2 + AlanreyesBalance.THREAD_AIM + 3 + AlanreyesBalance.COCOON_MEND_AFTER + 20, () -> {
            helper.assertTrue(cocoon[0].torn() < 1F / AlanreyesBalance.THREAD_COCOON_HITS, "Left alone, the silk knits back: " + cocoon[0].torn());
            cocoon[0].discard();
            helper.assertFalse(SilkCocoon.wrapped(player), "Free once it is gone");
            king.discard(); player.discard();
            helper.succeed();
        });
    }

    // 3. Eggs: they land around the players and hatch Guneitors with swords; they go when he does.
    @GameTest(template = TEMPLATE, batch = BATCH + "_3", timeoutTicks = 160)
    public static void eggsHatchGuneitors(GameTestHelper helper) {
        floor(helper);
        var player = player(helper, 11, 7);
        var king = king(helper, 3, 7);
        helper.runAfterDelay(2, king::forceEggs);
        helper.runAfterDelay(2 + 15 + AlanreyesBalance.EGG_FLIGHT + AlanreyesBalance.EGG_HATCH + 5, () -> {
            helper.assertTrue(king.broodAlive() == AlanreyesBalance.EGGS, "One Guneitor per egg: " + king.broodAlive());
            var brood = helper.getLevel().getEntitiesOfClass(net.smartgo.smartcraft.entity.SmartZombie.class, king.getBoundingBox().inflate(16),
                    z -> z.getPersistentData().hasUUID(AlanreyesKing.BROOD));
            helper.assertTrue(brood.stream().allMatch(z -> z.getMainHandItem().is(Items.NETHERITE_SWORD)), "Guneitors with their swords");
            king.discard();
            helper.assertTrue(brood.stream().allMatch(z -> z.isRemoved()), "His brood goes with him");
            player.discard();
            helper.succeed();
        });
    }

    // 4. Mimic: CheemsFroger's curses and Exio's vital points (a mob's hit also deals half of it as true damage).
    @GameTest(template = TEMPLATE, batch = BATCH + "_4", timeoutTicks = SPAWN_PROTECTION + 40)
    public static void mimicsCheemsAndExio(GameTestHelper helper) {
        floor(helper);
        var exposed = player(helper, 11, 5);
        // The control stands far above the hall while he casts, so it never gets the points.
        var control = player(helper, 11, 9);
        control.teleportTo(control.getX(), control.getY() + 40, control.getZ());
        var king = king(helper, 3, 7);
        helper.runAfterDelay(2, () -> {
            king.forceMimic(AlanreyesKing.Mimic.CHEEMS);
            long curses = exposed.getActiveEffects().stream().filter(e -> !e.getEffect().isBeneficial()).count();
            helper.assertTrue(curses >= 2, "Two curses at least: " + curses);
            exposed.removeAllEffects();
            king.forceMimic(AlanreyesKing.Mimic.EXIO);
            helper.assertTrue(AlanreyesKing.exposed(exposed), "Vital points on the players in the hall");
            helper.assertFalse(AlanreyesKing.exposed(control), "Not on someone outside the hall");
        });
        helper.runAfterDelay(SPAWN_PROTECTION, () -> {
            Zombie zombie = helper.spawn(EntityType.ZOMBIE, new BlockPos(13, 2, 13));
            zombie.setNoAi(true);
            control.teleportTo(exposed.getX(), exposed.getY(), exposed.getZ() + 4);
            exposed.invulnerableTime = 0; control.invulnerableTime = 0;
            float a = exposed.getHealth(), b = control.getHealth();
            exposed.hurt(helper.getLevel().damageSources().mobAttack(zombie), 8);
            control.hurt(helper.getLevel().damageSources().mobAttack(zombie), 8);
            float withPoints = a - exposed.getHealth(), without = b - control.getHealth();
            helper.assertTrue(without > 0 && Math.abs(withPoints - without * (1 + AlanreyesBalance.VITAL_TRUE_SHARE)) < .01,
                    "Exposed takes half again as true damage: " + withPoints + " vs " + without);
            zombie.discard(); king.discard(); exposed.discard(); control.discard();
            helper.succeed();
        });
    }

    // 5. Mimic: Franco's ball blows up on its target; Kannodi's milk missiles home in and hurt.
    @GameTest(template = TEMPLATE, batch = BATCH + "_5", timeoutTicks = SPAWN_PROTECTION + 140)
    public static void mimicsFrancoAndKannodi(GameTestHelper helper) {
        floor(helper);
        var player = player(helper, 12, 7);
        var king = king(helper, 3, 7);
        float[] hp = {0};
        helper.runAfterDelay(SPAWN_PROTECTION, () -> { hp[0] = player.getHealth(); king.forceMimic(AlanreyesKing.Mimic.FRANCO); });
        helper.runAfterDelay(SPAWN_PROTECTION + 40, () -> {
            helper.assertTrue(player.getHealth() < hp[0], "Franco's ball hit: " + hp[0] + " -> " + player.getHealth());
            player.setHealth(100); player.invulnerableTime = 0; hp[0] = player.getHealth();
            king.forceMimic(AlanreyesKing.Mimic.KANNODI);
        });
        helper.runAfterDelay(SPAWN_PROTECTION + 130, () -> {
            helper.assertTrue(player.getHealth() < hp[0], "Kannodi's milk hit: " + hp[0] + " -> " + player.getHealth());
            king.discard(); player.discard();
            helper.succeed();
        });
    }

    // 7. His weak moment: an arrow while he charges the beam knocks him out (whole damage) for 6 s; otherwise 60% off.
    @GameTest(template = TEMPLATE, batch = BATCH + "_7", timeoutTicks = SPAWN_PROTECTION + 40 + AlanreyesBalance.KNOCKOUT_TICKS + AlanreyesBalance.RISE_TICKS + 20)
    public static void arrowDuringBeamKnocksHimOut(GameTestHelper helper) {
        floor(helper);
        var player = player(helper, 12, 7);
        var king = king(helper, 3, 7);
        var magic = helper.getLevel().damageSources().magic();
        helper.runAfterDelay(SPAWN_PROTECTION, () -> {
            float a = king.getHealth();
            king.hurt(magic, 10);
            helper.assertTrue(Math.abs(a - king.getHealth() - 10 * (1 - AlanreyesBalance.KING_DAMAGE_REDUCTION)) < .01, "60% off normally: " + (a - king.getHealth()));
            king.invulnerableTime = 0;
            king.forceBeam();
        });
        helper.runAfterDelay(SPAWN_PROTECTION + 20, () -> {
            helper.assertTrue(king.pose() == AlanreyesKing.BEAMING, "Charging his beam");
            float a = king.getHealth();
            var arrow = new net.minecraft.world.entity.projectile.Arrow(helper.getLevel(), player);
            king.hurt(helper.getLevel().damageSources().arrow(arrow, player), 4);
            helper.assertTrue(king.knockedOut(), "Knocked out by the arrow");
            // (through his armor: 10 points, toughness 4)
            helper.assertTrue(a - king.getHealth() >= AlanreyesBalance.KNOCKOUT_HIT * .85F, "The arrow takes a chunk: " + (a - king.getHealth()));
            king.invulnerableTime = 0;
            a = king.getHealth();
            king.hurt(magic, 10);
            helper.assertTrue(Math.abs(a - king.getHealth() - 10) < .01, "Whole damage while out cold: " + (a - king.getHealth()));
            helper.assertTrue(player.getHealth() == 100, "No beam fired");
        });
        helper.runAfterDelay(SPAWN_PROTECTION + 20 + AlanreyesBalance.KNOCKOUT_TICKS + AlanreyesBalance.RISE_TICKS + 5, () -> {
            helper.assertFalse(king.knockedOut(), "Back on his feet after 6 s");
            king.discard(); player.discard();
            helper.succeed();
        });
    }

    // 8. The beam hits whoever is on its line if nobody stops him.
    @GameTest(template = TEMPLATE, batch = BATCH + "_8", timeoutTicks = SPAWN_PROTECTION + AlanreyesBalance.BEAM_CHARGE + 30)
    public static void beamHitsIfNotStopped(GameTestHelper helper) {
        floor(helper);
        var player = player(helper, 12, 7);
        var king = king(helper, 3, 7);
        helper.runAfterDelay(SPAWN_PROTECTION, king::forceBeam);
        helper.runAfterDelay(SPAWN_PROTECTION + AlanreyesBalance.BEAM_CHARGE + 5, () -> {
            // Mob damage to players scales with difficulty (the test server is on Easy: half + 1).
            helper.assertTrue(100 - player.getHealth() >= AlanreyesBalance.BEAM_DAMAGE / 2, "Beam hit: " + player.getHealth());
            king.discard(); player.discard();
            helper.succeed();
        });
    }

    // 9. Leap: he lands on his prey; within his body + 3 blocks they are hurt, farther away they are not.
    @GameTest(template = TEMPLATE, batch = BATCH + "_9", timeoutTicks = SPAWN_PROTECTION + AlanreyesBalance.SLAM_PREP + AlanreyesBalance.SLAM_FLIGHT + 30)
    public static void leapHurtsAroundTheLanding(GameTestHelper helper) {
        floor(helper);
        var prey = player(helper, 10, 7);
        var near = player(helper, 13, 7);
        var far = player(helper, 10, 1);
        var king = king(helper, 3, 7);
        helper.runAfterDelay(SPAWN_PROTECTION, king::forceSlam);
        helper.runAfterDelay(SPAWN_PROTECTION + AlanreyesBalance.SLAM_PREP + AlanreyesBalance.SLAM_FLIGHT + 6, () -> {
            helper.assertTrue(king.position().subtract(Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(10, 2, 7)))).horizontalDistance() < 1, "Landed on his prey");
            helper.assertTrue(prey.getHealth() < 100 && near.getHealth() < 100, "Hurt in range: " + prey.getHealth() + ", " + near.getHealth());
            helper.assertTrue(far.getHealth() == 100, "Out of range untouched: " + far.getHealth());
            king.discard(); prey.discard(); near.discard(); far.discard();
            helper.succeed();
        });
    }

    // 6. The way out: the wall replaces the old iron door, stays shut, and sinks when he is first defeated.
    @GameTest(template = TEMPLATE, batch = BATCH + "_6", timeoutTicks = 60)
    public static void wallOfTheRuinsOpensForGood(GameTestHelper helper) {
        floor(helper);
        var level = helper.getLevel();
        // A complex whose wall lands inside the test area: local (-9, floor+1..2, 16) -> test (3, 2..3, 6).
        var layout = SmartUndergroundDungeon.layout(7L);
        int f = layout.floor(0);
        var bottom = helper.absolutePos(new BlockPos(3 - SmartUndergroundDungeon.EXIT_WALL_X, 2 - (f + 1), 6 - SmartUndergroundDungeon.EXIT_Z));
        var site = new SmartUndergroundDungeon.Site(bottom, Rotation.NONE, layout);
        var wall = AlanreyesThrone.wall(site);
        helper.assertTrue(wall.get(0).equals(helper.absolutePos(new BlockPos(3, 2, 6))), "Wall where expected: " + wall.get(0));
        AlanreyesThrone.close(level, site);
        // An old world: the iron door and its button.
        var door = Blocks.IRON_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.WEST);
        level.setBlock(wall.get(0), door.setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER), 2 | 16);
        level.setBlock(wall.get(1), door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER), 2 | 16);
        AlanreyesThrone.seal(level, site);
        var metal = ModBlocks.SMART_RUINED_METAL.get();
        helper.assertTrue(wall.stream().allMatch(p -> level.getBlockState(p).is(metal)), "The old door became the wall");
        helper.assertFalse(AlanreyesThrone.opened(level, site.key()), "Shut until he falls");
        AlanreyesThrone.open(level, site);
        helper.runAfterDelay(20, () -> {
            helper.assertTrue(wall.stream().allMatch(p -> level.getBlockState(p).isAir()), "The wall sank");
            helper.assertTrue(AlanreyesThrone.opened(level, site.key()), "Open for good");
            AlanreyesThrone.seal(level, site);
            helper.assertTrue(wall.stream().allMatch(p -> level.getBlockState(p).isAir()), "Sealing does nothing once opened");
            AlanreyesThrone.close(level, site);
            for (var p : wall) level.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
            helper.succeed();
        });
    }
}
