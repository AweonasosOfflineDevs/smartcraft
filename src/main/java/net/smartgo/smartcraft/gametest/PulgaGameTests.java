package net.smartgo.smartcraft.gametest;

import java.util.UUID;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.ability.*;
import net.smartgo.smartcraft.item.ModItems;

/** Franco + "100 FPS: La Pulga". One batch per test: the 40-block slow field must not reach another test. */
@GameTestHolder(SmartCraft.MOD_ID)
@PrefixGameTestTemplate(false)
public final class PulgaGameTests {
    private static final String TEMPLATE = "test/ritual_empty", BATCH = "pulga";

    private static void floor(GameTestHelper helper) {
        for (int x = 0; x < 9; x++) for (int z = 0; z < 12; z++) {
            helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
            for (int y = 2; y < 6; y++) helper.setBlock(new BlockPos(x, y, z), Blocks.AIR);
        }
    }
    private static ServerPlayer player(GameTestHelper helper, int x, int z, float yaw) {
        var level = helper.getLevel();
        var player = new ServerPlayer(level.getServer(), level, new GameProfile(UUID.randomUUID(), "Franco" + UUID.randomUUID().toString().substring(0, 8)));
        player.connection = new ServerGamePacketListenerImpl(level.getServer(), new Connection(PacketFlow.SERVERBOUND), player);
        var pos = helper.absolutePos(new BlockPos(x, 2, z));
        player.moveTo(pos.getX() + .5, pos.getY(), pos.getZ() + .5, yaw, 0);
        player.setYHeadRot(yaw);
        return player;
    }
    private static void equip(ServerPlayer p) {
        p.setItemSlot(EquipmentSlot.HEAD, new ItemStack(ModItems.FRANCO_HEAD.get()));
        p.setItemSlot(EquipmentSlot.CHEST, new ItemStack(ModItems.FRANCO_JERSEY.get()));
        p.setItemSlot(EquipmentSlot.LEGS, new ItemStack(ModItems.FRANCO_SHORTS.get()));
        p.setItemSlot(EquipmentSlot.FEET, new ItemStack(ModItems.FRANCO_CLEATS.get()));
    }
    private static ServerPlayer franco(GameTestHelper helper) { var p = player(helper, 2, 2, 0); equip(p); return p; }
    private static Zombie zombie(GameTestHelper helper, int x, int z, double health) {
        Zombie zombie = EntityType.ZOMBIE.create(helper.getLevel());
        var pos = helper.absolutePos(new BlockPos(x, 2, z));
        zombie.moveTo(pos.getX() + .5, pos.getY(), pos.getZ() + .5, 180, 0);
        zombie.setNoAi(true); zombie.setPersistenceRequired();
        zombie.getAttribute(Attributes.MAX_HEALTH).setBaseValue(health); zombie.setHealth((float)health);
        helper.getLevel().addFreshEntity(zombie); return zombie;
    }
    private static boolean activate(ServerPlayer p) {
        return CharacterAbilities.activate(p, CharacterAbilities.FRANCO, new CharacterAbilities.Selection(0, false));
    }
    private static boolean near(double a, double b, double eps) { return Math.abs(a - b) < eps; }
    /** A failed assertion must still end the play, or its 40-block slow field would leak into later tests. */
    private static void guard(Runnable body, ServerPlayer... players) {
        try { body.run(); } catch (RuntimeException e) { cleanup(players); throw e; }
    }
    private static void cleanup(ServerPlayer... players) {
        for (ServerPlayer p : players) { PulgaAbility.forceCancel(p); CharacterAbilities.startCooldown(p, CharacterAbilities.FRANCO, 0); }
    }

    @GameTest(template = TEMPLATE, batch = BATCH + "_1", timeoutTicks = 40)
    public static void activationSpeedAndCooldown(GameTestHelper helper) {
        PulgaAbility.cancelAll(); // a play left over by an earlier failed test would slow this one
        var p = player(helper, 2, 2, 0);
        p.setItemSlot(EquipmentSlot.HEAD, new ItemStack(ModItems.FRANCO_HEAD.get()));
        p.setItemSlot(EquipmentSlot.CHEST, new ItemStack(ModItems.FRANCO_JERSEY.get()));
        p.setItemSlot(EquipmentSlot.LEGS, new ItemStack(ModItems.FRANCO_SHORTS.get()));
        helper.assertFalse(activate(p), "Three pieces must not activate La Pulga");
        equip(p);
        double base = p.getAttributeValue(Attributes.MOVEMENT_SPEED);
        helper.assertTrue(activate(p), "Full Franco set must activate");
        helper.assertTrue(PulgaAbility.phase(p) == PulgaAbility.Phase.RUNNING, "Activation must enter RUNNING");
        helper.assertTrue(near(p.getAttributeValue(Attributes.MOVEMENT_SPEED), base * (1 + PulgaBalance.SPEED_BONUS), 1.0E-4), "Franco must get the speed bonus");
        helper.assertTrue(CharacterAbilities.cooldown(p, CharacterAbilities.FRANCO) == 0, "Cooldown starts when the play ends, not before");
        helper.assertFalse(activate(p), "No second instance while running");
        PulgaAbility.forceCancel(p);
        helper.assertTrue(near(p.getAttributeValue(Attributes.MOVEMENT_SPEED), base, 1.0E-6), "Speed must be restored");
        helper.assertTrue(CharacterAbilities.cooldown(p, CharacterAbilities.FRANCO) == PulgaBalance.COOLDOWN_TICKS, "Ending must start the 90 s cooldown");
        helper.assertFalse(activate(p), "Activation during cooldown must be rejected");
        helper.assertFalse(WorldSlowdown.hasSources(), "Slow field must be gone");
        cleanup(p); helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH + "_2", timeoutTicks = 120)
    public static void worldSlowsAndRestores(GameTestHelper helper) {
        PulgaAbility.cancelAll(); // a play left over by an earlier failed test would slow this one
        floor(helper);
        var p = franco(helper);
        var rival = player(helper, 6, 6, 180); helper.getLevel().addNewPlayer(rival);
        var mob = zombie(helper, 5, 8, 20);
        double rivalBase = rival.getAttributeValue(Attributes.MOVEMENT_SPEED);
        helper.assertTrue(activate(p), "Activation");
        helper.assertTrue(near(WorldSlowdown.factor(mob), PulgaBalance.SLOW_FACTOR, 1.0E-6), "Mob inside the radius must be slowed");
        helper.assertTrue(near(WorldSlowdown.factor(rival), PulgaBalance.SLOW_FACTOR, 1.0E-6), "Rival player must be slowed");
        helper.assertTrue(near(WorldSlowdown.factor(p), 1, 1.0E-6), "Franco is never slowed by his own field");
        helper.assertTrue(near(rival.getAttributeValue(Attributes.MOVEMENT_SPEED), rivalBase * PulgaBalance.SLOW_FACTOR, 1.0E-4), "Rival walks at 40%");
        // tickCount advances even for skipped ticks, so count the living ticks that actually run.
        int[] ran = {0};
        java.util.function.Consumer<LivingEvent.LivingTickEvent> counter = e -> { if (e.getEntity() == mob) ran[0]++; };
        MinecraftForge.EVENT_BUS.addListener(EventPriority.LOWEST, false, LivingEvent.LivingTickEvent.class, counter);
        helper.runAfterDelay(50, () -> guard(() -> {
            int slowed = ran[0];
            int expected = Math.round(50 * PulgaBalance.SLOW_FACTOR);
            helper.assertTrue(Math.abs(slowed - expected) <= 2, "Mob must run SLOW_FACTOR of its ticks, expected " + expected + ", ran " + slowed + "/50");
            PulgaAbility.forceCancel(p);
            helper.assertTrue(near(WorldSlowdown.factor(mob), 1, 1.0E-6) && near(WorldSlowdown.factor(rival), 1, 1.0E-6), "Everything restored on end");
            helper.assertTrue(near(rival.getAttributeValue(Attributes.MOVEMENT_SPEED), rivalBase, 1.0E-6), "Rival speed restored");
            ran[0] = 0;
            helper.runAfterDelay(20, () -> guard(() -> {
                MinecraftForge.EVENT_BUS.unregister(counter);
                helper.assertTrue(ran[0] >= 19, "Mob runs at full rate again, ran " + ran[0] + "/20");
                cleanup(p, rival); mob.discard(); rival.discard(); helper.succeed();
            }, p, rival));
        }, p, rival));
    }

    @GameTest(template = TEMPLATE, batch = BATCH + "_3", timeoutTicks = 80 + PulgaBalance.INTRO_TICKS)
    public static void dribbleOpportunitiesAreManualAndSingleUse(GameTestHelper helper) {
        PulgaAbility.cancelAll(); // a play left over by an earlier failed test would slow this one
        floor(helper);
        var p = franco(helper);
        var cow = EntityType.COW.create(helper.getLevel());
        var cowPos = helper.absolutePos(new BlockPos(1, 2, 4));
        cow.moveTo(cowPos.getX() + .5, cowPos.getY(), cowPos.getZ() + .5); cow.setNoAi(true); helper.getLevel().addFreshEntity(cow);
        var mob = zombie(helper, 3, 4, 200);
        helper.assertTrue(activate(p), "Activation");
        helper.runAfterDelay(PulgaBalance.INTRO_TICKS + 3, () -> {
            int id = PulgaAbility.opportunity(p);
            helper.assertTrue(id != 0 && PulgaAbility.opportunityTarget(p) == mob, "The zombie (not the cow) must be offered");
            helper.assertTrue(PulgaAbility.combo(p) == 0, "Nothing is dribbled automatically");
            helper.assertFalse(PulgaAbility.dribble(p, id + 7), "A wrong (stale) opportunity id is rejected");
            helper.assertTrue(PulgaAbility.opportunity(p) == id, "...and does not close the current prompt");
            helper.assertTrue(PulgaAbility.combo(p) == 0, "No combo from a rejected click");
            helper.runAfterDelay(PulgaBalance.DRIBBLE_WINDOW + 2, () -> {
                helper.assertTrue(PulgaAbility.opportunity(p) == 0 && PulgaAbility.combo(p) == 0, "An ignored prompt expires: missed, no combo");
                helper.runAfterDelay(PulgaBalance.DRIBBLE_RETRY + 2, () -> {
                    int again = PulgaAbility.opportunity(p);
                    helper.assertTrue(again != 0 && again != id, "The missed enemy is offered again after the retry delay");
                    helper.assertTrue(PulgaAbility.dribble(p, again), "Correct click dribbles");
                    helper.assertTrue(PulgaAbility.combo(p) == 1 && near(PulgaAbility.storedDamage(p), 28, 1.0E-4), "Combo 1 = 28 HP");
                    helper.assertFalse(PulgaAbility.dribble(p, again), "An opportunity is consumed only once");
                    helper.runAfterDelay(10, () -> {
                        helper.assertTrue(PulgaAbility.opportunity(p) == 0, "A dribbled enemy is never offered again");
                        cleanup(p); mob.discard(); cow.discard(); helper.succeed();
                    });
                });
            });
        });
    }

    @GameTest(template = TEMPLATE, batch = BATCH + "_4", timeoutTicks = 20)
    public static void damageFormula(GameTestHelper helper) {
        PulgaAbility.cancelAll(); // a play left over by an earlier failed test would slow this one
        helper.assertTrue(near(PulgaBalance.damage(0), 20, 1.0E-4), "Base 20");
        helper.assertTrue(near(PulgaBalance.damage(1), 28, 1.0E-4) && near(PulgaBalance.damage(5), 60, 1.0E-4), "+8 per dribble");
        helper.assertTrue(near(PulgaBalance.damage(10), 100, 1.0E-4) && near(PulgaBalance.damage(40), 100, 1.0E-4), "Capped at 100");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH + "_5", timeoutTicks = 120 + PulgaBalance.INTRO_TICKS)
    public static void shotAndDischargeNeverHitTwice(GameTestHelper helper) {
        PulgaAbility.cancelAll(); // a play left over by an earlier failed test would slow this one
        floor(helper);
        var p = franco(helper);
        var aimed = zombie(helper, 2, 5, 500);
        var side = zombie(helper, 4, 4, 500);
        helper.assertTrue(activate(p), "Activation");
        boolean[] shot = {false}; int[] ticks = {0};
        helper.onEachTick(() -> {
            if (shot[0]) return;
            if (++ticks[0] > 90 + PulgaBalance.INTRO_TICKS) { cleanup(p); helper.fail("Two dribbles never happened: combo " + PulgaAbility.combo(p) + ", prompt " + PulgaAbility.opportunity(p)); }
            if (PulgaAbility.combo(p) >= 2) { shot[0] = true; shoot(helper, p, aimed, side); return; }
            int id = PulgaAbility.opportunity(p);
            if (id != 0) PulgaAbility.dribble(p, id);
        });
    }
    private static void shoot(GameTestHelper helper, ServerPlayer p, Zombie aimed, Zombie side) {
        helper.assertTrue(near(PulgaAbility.storedDamage(p), 36, 1.0E-4), "Two dribbles = 36 HP");
        helper.assertTrue(PulgaAbility.aimTarget(p) == aimed, "The enemy in front is the aim target");
        helper.assertTrue(PulgaAbility.shoot(p), "R during the run takes the shot");
        helper.assertTrue(PulgaAbility.phase(p) == PulgaAbility.Phase.SHOOTING, "SHOOTING");
        helper.assertFalse(PulgaAbility.shoot(p), "Cannot shoot twice");
        helper.runAfterDelay(PulgaBalance.SHOT_TICKS + 15, () -> {
            if (PulgaAbility.active(p)) cleanup(p);
            float lostAimed = 500 - aimed.getHealth(), lostSide = 500 - side.getHealth();
            helper.assertTrue(lostSide > 0, "The dribbled enemy must receive the discharge");
            helper.assertTrue(lostAimed > 0, "The ball must hit the aimed enemy");
            helper.assertTrue(near(lostAimed, lostSide, .5), "Aimed enemy hit once only (" + lostAimed + " vs " + lostSide + ")");
            helper.assertFalse(PulgaAbility.active(p), "Play over");
            helper.assertTrue(CharacterAbilities.cooldown(p, CharacterAbilities.FRANCO) > 0, "Cooldown started");
            helper.assertFalse(WorldSlowdown.hasSources(), "Slow field removed");
            cleanup(p); aimed.discard(); side.discard(); helper.succeed();
        });
    }

    @GameTest(template = TEMPLATE, batch = BATCH + "_6", timeoutTicks = PulgaBalance.INTRO_TICKS + PulgaBalance.RUN_TICKS + PulgaBalance.SHOT_TICKS + 40)
    public static void autoFinishAfterTenSeconds(GameTestHelper helper) {
        PulgaAbility.cancelAll(); // a play left over by an earlier failed test would slow this one
        floor(helper);
        var p = franco(helper);
        helper.assertTrue(activate(p), "Activation");
        helper.runAfterDelay(PulgaBalance.INTRO_TICKS + PulgaBalance.RUN_TICKS - 5, () ->
                helper.assertTrue(PulgaAbility.phase(p) == PulgaAbility.Phase.RUNNING, "The intro must not eat into the 10 s run"));
        helper.runAfterDelay(PulgaBalance.INTRO_TICKS + PulgaBalance.RUN_TICKS + 2, () ->
                helper.assertTrue(PulgaAbility.phase(p) == PulgaAbility.Phase.SHOOTING, "After 10 s the shot starts by itself"));
        helper.runAfterDelay(PulgaBalance.INTRO_TICKS + PulgaBalance.RUN_TICKS + PulgaBalance.SHOT_TICKS + 5, () -> {
            helper.assertTrue(PulgaAbility.phase(p) == PulgaAbility.Phase.COOLDOWN, "Then cooldown");
            helper.assertFalse(WorldSlowdown.hasSources(), "Slow field removed");
            cleanup(p); helper.succeed();
        });
    }

    @GameTest(template = TEMPLATE, batch = BATCH + "_7", timeoutTicks = 40)
    public static void deathAndBrokenSetClean(GameTestHelper helper) {
        PulgaAbility.cancelAll(); // a play left over by an earlier failed test would slow this one
        floor(helper);
        var p = franco(helper);
        var mob = zombie(helper, 5, 5, 20);
        helper.assertTrue(activate(p), "Activation");
        helper.assertTrue(WorldSlowdown.factor(mob) < 1, "Mob slowed");
        MinecraftForge.EVENT_BUS.post(new LivingDeathEvent(p, p.damageSources().genericKill()));
        helper.assertFalse(PulgaAbility.active(p), "Death ends the play");
        helper.assertTrue(near(WorldSlowdown.factor(mob), 1, 1.0E-6), "Death restores the world");
        CharacterAbilities.startCooldown(p, CharacterAbilities.FRANCO, 0);
        helper.assertTrue(activate(p), "Re-activation");
        p.setItemSlot(EquipmentSlot.FEET, ItemStack.EMPTY);
        helper.runAfterDelay(2, () -> {
            helper.assertFalse(PulgaAbility.active(p), "Removing a piece ends the play");
            helper.assertTrue(near(WorldSlowdown.factor(mob), 1, 1.0E-6), "World restored");
            cleanup(p); mob.discard(); helper.succeed();
        });
    }

    @GameTest(template = TEMPLATE, batch = BATCH + "_8", timeoutTicks = 40 + PulgaBalance.INTRO_TICKS)
    public static void introHoldsFrancoThenRunsFullTime(GameTestHelper helper) {
        PulgaAbility.cancelAll();
        floor(helper);
        var p = franco(helper);
        var mob = zombie(helper, 2, 4, 200);
        var start = p.position();
        helper.assertTrue(activate(p), "Activation");
        helper.assertTrue(PulgaAbility.intro(p), "Activation starts with the intro");
        helper.assertTrue(WorldSlowdown.factor(mob) < 1, "The world is already slowed during the intro");
        helper.assertTrue(PulgaAbility.phaseRemaining(p) == PulgaBalance.RUN_TICKS, "The HUD shows the full 10 s");
        helper.runAfterDelay(PulgaBalance.INTRO_TICKS / 2, () -> guard(() -> {
            helper.assertTrue(PulgaAbility.intro(p) && PulgaAbility.opportunity(p) == 0, "No dribble prompt while posing");
            helper.assertFalse(PulgaAbility.shoot(p), "No shot while posing");
            float yaw = p.getYRot(), pitch = p.getXRot();
            p.setYRot(137); p.setXRot(12);
            p.setPos(start.x + 2, start.y, start.z);
            helper.runAfterDelay(1, () -> guard(() -> {
                helper.assertTrue(Math.abs(p.getX() - start.x) < 1.0E-3, "Franco is anchored during the intro");
                helper.assertTrue(p.getYRot() == 137 && p.getXRot() == 12, "Putting him back must not turn his view: " + p.getYRot() + " / " + p.getXRot());
                p.setYRot(yaw); p.setXRot(pitch);
                helper.runAfterDelay(PulgaBalance.INTRO_TICKS / 2 + 3, () -> guard(() -> {
                    helper.assertFalse(PulgaAbility.intro(p), "Intro over");
                    helper.assertTrue(PulgaAbility.phase(p) == PulgaAbility.Phase.RUNNING && PulgaAbility.opportunity(p) != 0, "Run starts and prompts open: phase=" + PulgaAbility.phase(p) + " opp=" + PulgaAbility.opportunity(p) + " dist=" + p.distanceTo(mob) + " mobAlive=" + mob.isAlive() + " stunned=" + net.smartgo.smartcraft.ability.FrancoPassives.stunned(mob));
                    helper.assertTrue(PulgaAbility.phaseRemaining(p) > PulgaBalance.RUN_TICKS - 5, "Full run time left");
                    cleanup(p); mob.discard(); helper.succeed();
                }, p));
            }, p));
        }, p));
    }
}
