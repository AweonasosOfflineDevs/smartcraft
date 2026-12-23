package net.smartgo.smartcraft.gametest;

import java.util.UUID;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.block.ModBlocks;
import net.smartgo.smartcraft.entity.Darkgo;
import net.smartgo.smartcraft.entity.DarkgoBalance;
import net.smartgo.smartcraft.entity.DarkgoGhost;
import net.smartgo.smartcraft.entity.DarkgoPhaseThreeEvents;
import net.smartgo.smartcraft.entity.ModEntities;

/**
 * Darkgo's phase 3, «Desconexión total»: the Rollback (broken copy: he hangs and takes hits whole; ignored: he rolls
 * back), the Copias corruptas, the Pantalla azul, the Kick, the Lag, the Apagado final and his death.
 */
@GameTestHolder(SmartCraft.MOD_ID)
@PrefixGameTestTemplate(false)
public final class DarkgoPhaseThreeGameTests {
    private static final String TEMPLATE = "test/ritual_empty";
    private static final int C = 24, HALF = 24, SPAWN_PROTECTION = 65;

    private static void arena(GameTestHelper helper) {
        var from = helper.absolutePos(new BlockPos(C - HALF - 8, -4, C - HALF - 8));
        var to = helper.absolutePos(new BlockPos(C + HALF + 8, 40, C + HALF + 8));
        var box = new AABB(from.getX(), from.getY(), from.getZ(), to.getX(), to.getY(), to.getZ());
        for (var e : helper.getLevel().getEntities((net.minecraft.world.entity.Entity)null, box,
                e -> e instanceof Darkgo || e instanceof DarkgoGhost || e instanceof ItemEntity || e.getPersistentData().hasUUID(Darkgo.SUMMON_CAST)
                        || e instanceof ServerPlayer p && p.getGameProfile().getName().startsWith("Darkgo"))) e.discard();
        for (int x = C - HALF; x <= C + HALF; x++) for (int z = C - HALF; z <= C + HALF; z++) {
            helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
            for (int y = 2; y < 12; y++) helper.setBlock(new BlockPos(x, y, z), Blocks.AIR);
        }
    }
    private static ServerPlayer fighter(GameTestHelper helper, int x, int z) {
        var level = helper.getLevel();
        var player = new ServerPlayer(level.getServer(), level, new GameProfile(UUID.randomUUID(), "Darkgo" + UUID.randomUUID().toString().substring(0, 8)));
        player.connection = new ServerGamePacketListenerImpl(level.getServer(), new Connection(PacketFlow.SERVERBOUND), player);
        var pos = helper.absolutePos(new BlockPos(x, 2, z));
        player.moveTo(pos.getX() + .5, pos.getY(), pos.getZ() + .5, 90, 0);
        level.addNewPlayer(player);
        player.setGameMode(GameType.SURVIVAL);
        player.getAttribute(Attributes.MAX_HEALTH).setBaseValue(200);
        player.setHealth(200);
        return player;
    }
    /** Darkgo in phase 3 proper (El Cubo over), choosing no move of his own. */
    private static Darkgo boss(GameTestHelper helper) {
        Darkgo boss = helper.spawn(ModEntities.DARKGO.get(), new BlockPos(C, 2, C));
        boss.enterPhaseThree();
        boss.holdAbilities(1_000_000);
        boss.passives(false);
        return boss;
    }
    private static void done(GameTestHelper helper, Darkgo boss, ServerPlayer... players) {
        boss.discard();
        for (ServerPlayer p : players) p.discard();
        helper.succeed();
    }

    // 1. Rollback, copy broken: he hangs («Sin respuesta»), taking every hit whole, then gets back to it.
    @GameTest(template = TEMPLATE, batch = "darkgo_p3_1", timeoutTicks = 260)
    public static void brokenCheckpointHangsHim(GameTestHelper helper) {
        arena(helper);
        var player = fighter(helper, C + 10, C);
        Darkgo boss = boss(helper);
        helper.runAtTickTime(5, () -> helper.assertTrue(boss.forceStart(Darkgo.Ability.ROLLBACK), "Rollback starts"));
        int placed = 5 + DarkgoBalance.CHECKPOINT_CAST + 3;
        helper.runAtTickTime(placed, () -> {
            DarkgoGhost ghost = boss.checkpointGhost();
            helper.assertTrue(ghost != null && ghost.hitsLeft() == DarkgoBalance.CHECKPOINT_HITS, "A checkpoint copy with its hits");
            helper.assertFalse(boss.forceStart(Darkgo.Ability.ROLLBACK) && boss.checkpointGhost() != ghost, "Only one checkpoint at a time");
            for (int i = 0; i < DarkgoBalance.CHECKPOINT_HITS; i++) ghost.hurt(helper.getLevel().damageSources().playerAttack(player), 1);
            helper.assertTrue(ghost.isRemoved() && boss.state() == Darkgo.State.HUNG, "Broken copy: he hangs, state " + boss.state());
            helper.assertTrue(boss.weakened(), "Weakened while hung");
            float h = boss.getHealth();
            boss.invulnerableTime = 0;
            boss.hurt(helper.getLevel().damageSources().magic(), 50);
            helper.assertTrue(Math.abs(h - boss.getHealth() - 50 * (1 - DarkgoBalance.WEAKENED_DAMAGE_REDUCTION)) < .01, "Weakened damage: " + (h - boss.getHealth()));
        });
        helper.runAtTickTime(placed + DarkgoBalance.HUNG_TICKS + 5, () -> {
            helper.assertTrue(boss.state() != Darkgo.State.HUNG, "Responding again");
            done(helper, boss, player);
        });
    }

    // 2. Rollback, copy left alone: back to it, with the health he had.
    @GameTest(template = TEMPLATE, batch = "darkgo_p3_2", timeoutTicks = 100)
    public static void ignoredCheckpointRollsHimBack(GameTestHelper helper) {
        arena(helper);
        var player = fighter(helper, C + 10, C);
        Darkgo boss = boss(helper);
        float[] saved = {0};
        net.minecraft.world.phys.Vec3[] spot = {null};
        helper.runAtTickTime(5, () -> boss.forceStart(Darkgo.Ability.ROLLBACK));
        int placed = 5 + DarkgoBalance.CHECKPOINT_CAST + 3;
        helper.runAtTickTime(placed, () -> {
            DarkgoGhost ghost = boss.checkpointGhost();
            helper.assertTrue(ghost != null, "Checkpoint placed");
            spot[0] = ghost.position();
            saved[0] = boss.getHealth();
            boss.setHealth(saved[0] - 200);
            var away = helper.absolutePos(new BlockPos(C - 8, 2, C + 6));
            boss.teleportTo(away.getX() + .5, away.getY(), away.getZ() + .5);
            boss.expireCheckpointNow();
        });
        helper.runAtTickTime(placed + 2, () -> {
            helper.assertTrue(boss.position().distanceTo(spot[0]) < .6, "Rolled back to the copy: " + boss.position() + " vs " + spot[0]);
            helper.assertTrue(Math.abs(boss.getHealth() - saved[0]) < .01, "Health back: " + boss.getHealth() + " vs " + saved[0]);
            helper.assertTrue(boss.checkpointGhost() == null, "The copy is gone");
            done(helper, boss, player);
        });
    }

    // 3. Copias corruptas: two copies (one hit breaks them) and him, the same combo; only his blows hurt.
    @GameTest(template = TEMPLATE, batch = "darkgo_p3_3", timeoutTicks = SPAWN_PROTECTION + 120)
    public static void corruptCopiesAndTheRealOne(GameTestHelper helper) {
        arena(helper);
        var player = fighter(helper, C + 4, C);
        Darkgo boss = boss(helper);
        helper.runAtTickTime(SPAWN_PROTECTION, () -> {
            player.setHealth(200);
            helper.assertTrue(boss.forceStart(Darkgo.Ability.SPLIT), "Split starts");
            var copies = boss.splitCopies();
            helper.assertTrue(copies.size() == DarkgoBalance.SPLIT_COPIES, "Two copies: " + copies.size());
            helper.assertTrue(copies.stream().allMatch(c -> c.kind() == DarkgoGhost.COPY), "They are copies");
            copies.get(0).hurt(helper.getLevel().damageSources().playerAttack(player), 1);
            helper.assertTrue(copies.get(0).isRemoved() && boss.splitCopies().size() == 1, "One hit breaks a copy");
        });
        helper.runAtTickTime(SPAWN_PROTECTION + DarkgoBalance.SPLIT_GATHER + DarkgoBalance.SPLIT_DASH + 50, () -> {
            helper.assertTrue(boss.state() != Darkgo.State.SPLIT && boss.splitCopies().isEmpty(), "Over, copies gone");
            helper.assertTrue(player.getHealth() < 200, "The real one's combo landed: " + player.getHealth());
            done(helper, boss, player);
        });
    }

    // 4. Pantalla azul: whoever stands in a blue square is safe; the rest is hurt.
    @GameTest(template = TEMPLATE, batch = "darkgo_p3_4", timeoutTicks = SPAWN_PROTECTION + DarkgoBalance.BSOD_TICKS + 20)
    public static void blueScreenHurtsOutsideTheSquares(GameTestHelper helper) {
        arena(helper);
        var safe = fighter(helper, C + 6, C);
        var exposed = fighter(helper, C, C + 21);
        Darkgo boss = boss(helper);
        float[] hp = {0, 0};
        int start = SPAWN_PROTECTION;
        helper.runAtTickTime(start, () -> {
            helper.assertTrue(boss.forceStart(Darkgo.Ability.BSOD), "Blue screen starts");
            var zones = boss.safeZones();
            helper.assertTrue(zones.size() >= 2 && zones.size() <= 4, "Two to four squares: " + zones.size());
            var z = zones.get(0);
            safe.teleportTo(z.x, z.y, z.z);
        });
        helper.runAtTickTime(start + DarkgoBalance.BSOD_TICKS - 3, () -> { hp[0] = safe.getHealth(); hp[1] = exposed.getHealth(); });
        helper.runAtTickTime(start + DarkgoBalance.BSOD_TICKS + 3, () -> {
            helper.assertTrue(safe.getHealth() == hp[0], "Safe in the square: " + hp[0] + " -> " + safe.getHealth());
            helper.assertTrue(exposed.getHealth() < hp[1], "Hurt outside: " + hp[1] + " -> " + exposed.getHealth());
            done(helper, boss, safe, exposed);
        });
    }

    // 5. Kick: he holds a player up; three blows from anyone set them free and he staggers.
    @GameTest(template = TEMPLATE, batch = "darkgo_p3_5", timeoutTicks = SPAWN_PROTECTION + 40)
    public static void kickedPlayerFreedByBlows(GameTestHelper helper) {
        arena(helper);
        var a = fighter(helper, C + 5, C);
        var b = fighter(helper, C - 5, C);
        Darkgo boss = boss(helper);
        helper.runAtTickTime(SPAWN_PROTECTION, () -> helper.assertTrue(boss.forceStart(Darkgo.Ability.KICK), "Kick starts"));
        helper.runAtTickTime(SPAWN_PROTECTION + 5, () -> {
            var held = boss.kickTarget();
            helper.assertTrue(held != null && boss.state() == Darkgo.State.KICK_HOLD, "Holding someone");
            helper.assertTrue(held.getY() > boss.getY() + 1, "Held up in the air");
            var other = held == a ? b : a;
            for (int i = 0; i < DarkgoBalance.KICK_HITS; i++) { boss.invulnerableTime = 0; boss.hurt(helper.getLevel().damageSources().playerAttack(other), 1); }
        });
        helper.runAtTickTime(SPAWN_PROTECTION + 7, () -> {
            helper.assertTrue(boss.state() == Darkgo.State.KICK_STAGGER && boss.kickTarget() == null, "Freed; he staggers, state " + boss.state());
            done(helper, boss, a, b);
        });
    }

    // 6. Kick, nobody helps: thrown up; the landing hurts but never takes the last heart.
    @GameTest(template = TEMPLATE, batch = "darkgo_p3_6", timeoutTicks = SPAWN_PROTECTION + DarkgoBalance.KICK_HOLD + 20)
    public static void kickedPlayerThrownSurvives(GameTestHelper helper) {
        arena(helper);
        var p = fighter(helper, C + 5, C);
        Darkgo boss = boss(helper);
        helper.runAtTickTime(SPAWN_PROTECTION, () -> boss.forceStart(Darkgo.Ability.KICK));
        helper.runAtTickTime(SPAWN_PROTECTION + DarkgoBalance.KICK_HOLD + 3, () -> {
            helper.assertTrue(boss.state() != Darkgo.State.KICK_HOLD && DarkgoPhaseThreeEvents.isKicked(p), "Thrown");
            p.setHealth(5);
            p.invulnerableTime = 0;
            DarkgoPhaseThreeEvents.land(p);
            helper.assertTrue(p.isAlive() && Math.abs(p.getHealth() - 1) < .01, "Lands on his last heart: " + p.getHealth());
            helper.assertFalse(DarkgoPhaseThreeEvents.isKicked(p), "Only once");
            done(helper, boss, p);
        });
    }

    // 7. Lag: two seconds later, everyone is snapped back to where they were.
    @GameTest(template = TEMPLATE, batch = "darkgo_p3_7", timeoutTicks = SPAWN_PROTECTION + DarkgoBalance.LAG_DELAY + 20)
    public static void lagSnapsPlayersBack(GameTestHelper helper) {
        arena(helper);
        var p = fighter(helper, C + 10, C);
        Darkgo boss = boss(helper);
        net.minecraft.world.phys.Vec3[] was = {null};
        helper.runAtTickTime(SPAWN_PROTECTION, () -> {
            was[0] = p.position();
            helper.assertTrue(boss.forceStart(Darkgo.Ability.LAG), "Lag starts");
        });
        helper.runAtTickTime(SPAWN_PROTECTION + 3, () -> {
            var far = helper.absolutePos(new BlockPos(C + 10, 2, C + 12));
            p.teleportTo(far.getX() + .5, far.getY(), far.getZ() + .5);
        });
        helper.runAtTickTime(SPAWN_PROTECTION + DarkgoBalance.LAG_DELAY + 3, () -> {
            helper.assertTrue(p.position().distanceTo(was[0]) < 1.5, "Snapped back: " + p.position() + " vs " + was[0]);
            done(helper, boss, p);
        });
    }

    // 8. Apagado final at 10 %: hits land whole; not finished in time, everyone is left on 10 % and he heals.
    @GameTest(template = TEMPLATE, batch = "darkgo_p3_8", timeoutTicks = SPAWN_PROTECTION + DarkgoBalance.SHUTDOWN_TICKS + 20)
    public static void shutdownNotFinishedInTime(GameTestHelper helper) {
        arena(helper);
        var p = fighter(helper, C + 10, C);
        Darkgo boss = boss(helper);
        float[] hp = {0};
        helper.runAtTickTime(SPAWN_PROTECTION, () -> boss.setHealth(boss.getMaxHealth() * DarkgoBalance.SHUTDOWN_AT - 1));
        helper.runAtTickTime(SPAWN_PROTECTION + 2, () -> {
            helper.assertTrue(boss.state() == Darkgo.State.SHUTDOWN && boss.weakened(), "Shutting down, state " + boss.state());
            float h = boss.getHealth();
            boss.invulnerableTime = 0;
            boss.hurt(helper.getLevel().damageSources().magic(), 10);
            helper.assertTrue(Math.abs(h - boss.getHealth() - 10 * (1 - DarkgoBalance.WEAKENED_DAMAGE_REDUCTION)) < .01, "Weakened damage: " + (h - boss.getHealth()));
            hp[0] = boss.getHealth();
            p.setHealth(200);
        });
        helper.runAtTickTime(SPAWN_PROTECTION + 2 + DarkgoBalance.SHUTDOWN_TICKS + 3, () -> {
            helper.assertTrue(boss.state() != Darkgo.State.SHUTDOWN, "Over");
            helper.assertTrue(p.isAlive() && p.getHealth() <= 200 * DarkgoBalance.SHUTDOWN_LEFT + .01 && p.getHealth() >= 1, "Left on 10 %: " + p.getHealth());
            helper.assertTrue(boss.getHealth() >= hp[0] + boss.getMaxHealth() * DarkgoBalance.SHUTDOWN_HEAL - 1, "He healed: " + hp[0] + " -> " + boss.getHealth());
            done(helper, boss, p);
        });
    }

    // 9. His death: he glitches apart for DEATH_TICKS, then is gone, leaving his head.
    @GameTest(template = TEMPLATE, batch = "darkgo_p3_9", timeoutTicks = DarkgoBalance.DEATH_TICKS + 30)
    public static void deathGlitchesApartAndDropsTheHead(GameTestHelper helper) {
        arena(helper);
        Darkgo boss = boss(helper);
        helper.runAtTickTime(3, boss::kill);
        helper.runAtTickTime(3 + DarkgoBalance.DEATH_TICKS - 10, () -> helper.assertFalse(boss.isRemoved(), "Still glitching apart"));
        helper.runAtTickTime(3 + DarkgoBalance.DEATH_TICKS + 5, () -> {
            helper.assertTrue(boss.isRemoved(), "Gone");
            var drops = helper.getLevel().getEntitiesOfClass(ItemEntity.class, boss.getBoundingBox().inflate(4));
            helper.assertTrue(drops.stream().anyMatch(i -> i.getItem().is(ModBlocks.DARKGO.get().asItem())), "His head dropped");
            helper.assertTrue(drops.stream().anyMatch(i -> i.getItem().is(net.smartgo.smartcraft.item.ModItems.DARKGONITA_LINGOTE.get())), "Darkgonita dropped");
            drops.forEach(ItemEntity::discard);
            helper.succeed();
        });
    }

    // 10. La Fuerza: pulled up in front of him; six presses in the green free them and he staggers, open.
    @GameTest(template = TEMPLATE, batch = "darkgo_p3_10", timeoutTicks = SPAWN_PROTECTION + DarkgoBalance.FORCE_PULL_TICKS + 40)
    public static void forceGripBrokenBySixGoodPresses(GameTestHelper helper) {
        arena(helper);
        var a = fighter(helper, C + 8, C);
        Darkgo boss = boss(helper);
        boss.holdCombos(1_000_000); // no combo of his own: he must be free when the move is started
        helper.runAtTickTime(SPAWN_PROTECTION, () -> helper.assertTrue(boss.forceStart(Darkgo.Ability.FORCE), "Force starts"));
        int choke = SPAWN_PROTECTION + DarkgoBalance.FORCE_PULL_TICKS + 3;
        helper.runAtTickTime(choke, () -> {
            helper.assertTrue(boss.state() == Darkgo.State.FORCE_CHOKE && boss.forceTarget() == a.getId(), "Choking him, state " + boss.state());
            helper.assertTrue(a.getY() > boss.getY() + 1 && a.distanceTo(boss) < DarkgoBalance.FORCE_HOLD + 2, "Floating in front of him");
            boss.forcePress(a, 3, true); // a stale round: ignored
            helper.assertTrue(boss.forceRound() == 0, "Wrong round ignored");
            boss.forcePress(a, 0, true);
        });
        for (int r = 1; r < DarkgoBalance.FORCE_HITS; r++) {
            int round = r;
            helper.runAtTickTime(choke + r * 2, () -> boss.forcePress(a, round, true));
        }
        helper.runAtTickTime(choke + DarkgoBalance.FORCE_HITS * 2 + 2, () -> {
            helper.assertTrue(boss.state() == Darkgo.State.FORCE_BROKEN && boss.forceResult() == 1, "Freed; he staggers, state " + boss.state());
            helper.assertTrue(boss.forceTarget() == -1, "Let go");
            done(helper, boss, a);
        });
    }

    // 11. La Fuerza, three misses: slammed down, hurt.
    @GameTest(template = TEMPLATE, batch = "darkgo_p3_11", timeoutTicks = SPAWN_PROTECTION + DarkgoBalance.FORCE_PULL_TICKS + 40)
    public static void forceGripMissesSlamYouDown(GameTestHelper helper) {
        arena(helper);
        var a = fighter(helper, C + 8, C);
        Darkgo boss = boss(helper);
        boss.holdCombos(1_000_000); // no combo of his own: he must be free when the move is started
        helper.runAtTickTime(SPAWN_PROTECTION, () -> helper.assertTrue(boss.forceStart(Darkgo.Ability.FORCE), "Force starts"));
        int choke = SPAWN_PROTECTION + DarkgoBalance.FORCE_PULL_TICKS + 3;
        for (int i = 0; i < DarkgoBalance.FORCE_MISSES; i++) {
            helper.runAtTickTime(choke + i * 2, () -> boss.forcePress(a, 0, false));
        }
        helper.runAtTickTime(choke + DarkgoBalance.FORCE_MISSES * 2 + 2, () -> {
            helper.assertTrue(boss.state() == Darkgo.State.IDLE && boss.forceResult() == -1, "Slammed; state " + boss.state());
            helper.assertTrue(a.getHealth() < 200 - DarkgoBalance.FORCE_SLAM_DAMAGE / 2, "Hurt: " + a.getHealth());
            done(helper, boss, a);
        });
    }

    // 10b. La Fuerza's pull: legs swept, then dragged along the ground towards him before being lifted.
    @GameTest(template = TEMPLATE, batch = "darkgo_p3_10b", timeoutTicks = SPAWN_PROTECTION + DarkgoBalance.FORCE_PULL_TICKS + 20)
    public static void forceDragsYouAlongTheGround(GameTestHelper helper) {
        arena(helper);
        var a = fighter(helper, C + 8, C);
        Darkgo boss = boss(helper);
        boss.holdCombos(1_000_000); // no combo of his own: he must be free when the move is started
        double[] start = new double[1];
        helper.runAtTickTime(SPAWN_PROTECTION, () -> {
            var off = boss.position().add(8, 0, 0); // he may have walked up to him meanwhile
            a.teleportTo(off.x, off.y, off.z);
            start[0] = a.distanceTo(boss);
            helper.assertTrue(boss.forceStart(Darkgo.Ability.FORCE), "Force starts");
        });
        int midDrag = SPAWN_PROTECTION + DarkgoBalance.FORCE_TRIP_TICKS + DarkgoBalance.FORCE_DRAG_TICKS / 2;
        helper.runAtTickTime(midDrag, () -> {
            helper.assertTrue(boss.state() == Darkgo.State.FORCE_PULL, "Still pulling, state " + boss.state());
            helper.assertTrue(Math.abs(a.getY() - boss.getY()) < .6, "On the ground: " + a.getY() + " vs " + boss.getY());
            helper.assertTrue(a.distanceTo(boss) < start[0] - 1, "Dragged closer: " + a.distanceTo(boss) + " from " + start[0]);
        });
        helper.runAtTickTime(SPAWN_PROTECTION + DarkgoBalance.FORCE_PULL_TICKS + 3, () -> {
            helper.assertTrue(boss.state() == Darkgo.State.FORCE_CHOKE, "Choking, state " + boss.state());
            helper.assertTrue(a.getY() > boss.getY() + 1, "Lifted into the air");
            done(helper, boss, a);
        });
    }

    // 10c. Running from the arena: a shadow punches you back to the ground near him, without killing you.
    @GameTest(template = TEMPLATE, batch = "darkgo_p3_10c",
            timeoutTicks = SPAWN_PROTECTION + DarkgoBalance.ESCAPE_GRACE_TICKS + DarkgoBalance.SHADOW_WINDUP_TICKS + DarkgoBalance.SHADOW_FLIGHT_MAX + 30)
    public static void fleeingTheArenaGetsYouPunchedBack(GameTestHelper helper) {
        arena(helper);
        var a = fighter(helper, C + 8, C);
        var still = fighter(helper, C - 8, C); // also out, but standing still: not fleeing
        Darkgo boss = boss(helper);
        boss.holdCombos(1_000_000); // no combo of his own: he must be free when the move is started
        // He leaps after the runner; fake players load no chunks, so out of the test's own he would freeze mid-chase.
        var home = boss.position();
        helper.onEachTick(() -> {
            if (!boss.isRemoved() && boss.position().subtract(home).horizontalDistance() > 6) boss.teleportTo(home.x, home.y, home.z);
        });
        // He has been in the fight; now he runs off, away from Darkgo (fake players do not fall).
        boolean[] seen = new boolean[1];
        helper.runAtTickTime(SPAWN_PROTECTION, () -> {
            var out = boss.position().add(DarkgoBalance.ARENA_RADIUS + 2, 0, 0);
            a.teleportTo(out.x, out.y, out.z);
            var off = boss.position().add(-DarkgoBalance.ARENA_RADIUS - 6, 0, 0);
            still.teleportTo(off.x, off.y, off.z);
        });
        helper.onEachTick(() -> {
            if (helper.getTick() <= SPAWN_PROTECTION || seen[0]) return;
            if (boss.arenaChasing(a)) { seen[0] = true; return; }
            var away = new net.minecraft.world.phys.Vec3(a.getX() - boss.getX(), 0, a.getZ() - boss.getZ()).normalize().scale(.6);
            a.teleportTo(a.getX() + away.x, a.getY(), a.getZ() + away.z);
        });
        int caught = SPAWN_PROTECTION + DarkgoBalance.ESCAPE_GRACE_TICKS + 3;
        helper.runAtTickTime(caught, () -> {
            helper.assertTrue(boss.arenaChasing(a), "A shadow is after him");
            boolean shadow = !helper.getLevel().getEntitiesOfClass(DarkgoGhost.class, a.getBoundingBox().inflate(4),
                    g -> g.kind() == DarkgoGhost.SHADOW).isEmpty();
            helper.assertTrue(shadow, "The shadow is right behind him");
            helper.assertTrue(!boss.arenaChasing(still), "Standing still outside is not running away");
        });
        // The centre of the battle is Darkgo himself: the landing follows him even if he moves during the flight.
        helper.runAtTickTime(caught + DarkgoBalance.SHADOW_WINDUP_TICKS + DarkgoBalance.SHADOW_FLIGHT_MAX + 4, () -> {
            helper.assertTrue(!boss.arenaChasing(a), "Back");
            double dx = a.getX() - boss.getX(), dz = a.getZ() - boss.getZ();
            helper.assertTrue(Math.sqrt(dx * dx + dz * dz) <= DarkgoBalance.SHADOW_LAND_SPREAD + 2, "Landed near him: " + Math.sqrt(dx * dx + dz * dz));
            var under = a.blockPosition().below();
            helper.assertTrue(helper.getLevel().getBlockState(under).isFaceSturdy(helper.getLevel(), under, net.minecraft.core.Direction.UP), "Standing on solid ground at " + a.position());
            helper.assertTrue(Math.abs(a.getY() - boss.getY()) < 12, "Not on some surface far above or below him: " + a.getY() + " vs " + boss.getY());
            helper.assertTrue(a.getHealth() < 200 && a.getHealth() >= 200 - DarkgoBalance.SHADOW_DAMAGE - .01, "Punched, not killed: " + a.getHealth());
            done(helper, boss, a, still);
        });
    }

    // 12. Passive attacks: warned bolts near every player, mobs along the ring around the arena.
    @GameTest(template = TEMPLATE, batch = "darkgo_p3_12", timeoutTicks = SPAWN_PROTECTION + DarkgoBalance.PASSIVE_BOLT_WARN + 20)
    public static void passiveBoltsAndRingMobs(GameTestHelper helper) {
        arena(helper);
        var a = fighter(helper, C + 6, C);
        var b = fighter(helper, C - 6, C + 4);
        Darkgo boss = boss(helper);
        helper.runAtTickTime(SPAWN_PROTECTION, boss::passiveNow);
        helper.runAtTickTime(SPAWN_PROTECTION + 2, () -> {
            helper.assertTrue(boss.pendingPassiveBolts() == 2, "One warned bolt per player: " + boss.pendingPassiveBolts());
            helper.assertTrue(boss.passiveMobCount() >= 3, "Ring mobs: " + boss.passiveMobCount());
            // The ring is around the arena, not around him: he has walked meanwhile.
            var centre = net.minecraft.world.phys.Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(C, 2, C)));
            for (var m : helper.getLevel().getEntitiesOfClass(net.minecraft.world.entity.Mob.class, boss.getBoundingBox().inflate(30),
                    m -> m.getPersistentData().hasUUID(Darkgo.SUMMON_CAST))) {
                double d = Math.hypot(m.getX() - centre.x, m.getZ() - centre.z);
                helper.assertTrue(Math.abs(d - DarkgoBalance.PASSIVE_RING) < 5, "On the ring: " + d);
            }
        });
        helper.runAtTickTime(SPAWN_PROTECTION + DarkgoBalance.PASSIVE_BOLT_WARN + 5, () -> {
            helper.assertTrue(boss.pendingPassiveBolts() == 0, "Bolts landed");
            for (var m : helper.getLevel().getEntitiesOfClass(net.minecraft.world.entity.Mob.class, boss.getBoundingBox().inflate(30),
                    m -> m.getPersistentData().hasUUID(Darkgo.SUMMON_CAST))) m.discard();
            done(helper, boss, a, b);
        });
    }
}
