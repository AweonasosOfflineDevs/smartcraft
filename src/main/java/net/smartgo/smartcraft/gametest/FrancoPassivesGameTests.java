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
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.entity.ProjectileImpactEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.ability.*;
import net.smartgo.smartcraft.item.ModItems;

/** Franco fast assassin: the four piece passives. */
@GameTestHolder(SmartCraft.MOD_ID)
@PrefixGameTestTemplate(false)
public final class FrancoPassivesGameTests {
    private static final String TEMPLATE = "test/ritual_empty", BATCH = "franco_passive";
    private static final int SPAWN_PROTECTION = 65;

    private static void floor(GameTestHelper helper) {
        for (int x = 0; x < 9; x++) for (int z = 0; z < 9; z++) {
            helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
            for (int y = 2; y < 6; y++) helper.setBlock(new BlockPos(x, y, z), Blocks.AIR);
        }
    }
    private static ServerPlayer live(GameTestHelper helper, int x, int z) {
        var level = helper.getLevel();
        var player = new ServerPlayer(level.getServer(), level, new GameProfile(UUID.randomUUID(), "Franco" + UUID.randomUUID().toString().substring(0, 8)));
        player.connection = new ServerGamePacketListenerImpl(level.getServer(), new Connection(PacketFlow.SERVERBOUND), player);
        var pos = helper.absolutePos(new BlockPos(x, 2, z));
        player.moveTo(pos.getX() + .5, pos.getY(), pos.getZ() + .5, 0, 0);
        level.addNewPlayer(player);
        return player;
    }
    private static void equip(ServerPlayer p, EquipmentSlot slot) {
        p.setItemSlot(slot, new ItemStack(switch (slot) {
            case HEAD -> ModItems.FRANCO_HEAD.get(); case CHEST -> ModItems.FRANCO_JERSEY.get();
            case LEGS -> ModItems.FRANCO_SHORTS.get(); default -> ModItems.FRANCO_CLEATS.get(); }));
    }
    private static Zombie zombie(GameTestHelper helper, int x, int z, boolean ai) {
        Zombie zombie = EntityType.ZOMBIE.create(helper.getLevel());
        var pos = helper.absolutePos(new BlockPos(x, 2, z));
        zombie.moveTo(pos.getX() + .5, pos.getY(), pos.getZ() + .5, 0, 0); zombie.setNoAi(!ai);
        zombie.getAttribute(Attributes.MAX_HEALTH).setBaseValue(500); zombie.setHealth(500);
        zombie.getAttribute(Attributes.ARMOR).setBaseValue(0);
        helper.getLevel().addFreshEntity(zombie); return zombie;
    }
    private static void face(LivingEntity e, float yaw) { e.setYRot(yaw); e.yBodyRot = yaw; e.setYHeadRot(yaw); }
    private static boolean near(double a, double b, double eps) { return Math.abs(a - b) < eps; }

    // Boots: running builds momentum through the four levels; speed and damage follow; standing still drains it after the grace time.
    @GameTest(template = TEMPLATE, batch = BATCH + "_1", timeoutTicks = 30)
    public static void bootsBuildMomentumAndDrainWhenStill(GameTestHelper helper) {
        floor(helper);
        var p = live(helper, 4, 4);
        equip(p, EquipmentSlot.FEET);
        double base = p.getAttributeValue(Attributes.MOVEMENT_SPEED);
        p.setSprinting(true);
        double sprint = p.getAttributeValue(Attributes.MOVEMENT_SPEED); // vanilla sprint already adds its own +30 %
        FrancoPassives.tickMomentum(p);
        // Run in circles (turning counts): 0.3 blocks per tick, changing direction every tick.
        for (int i = 0; i < 100; i++) {
            p.setSprinting(true);
            double a = i * .2;
            p.setPos(p.getX() + Math.cos(a) * .3, p.getY(), p.getZ() + Math.sin(a) * .3);
            FrancoPassives.tickMomentum(p);
            if (i == 20) helper.assertTrue(FrancoPassives.level(p) == 1, "Level 1 (Calentamiento) after ~1 s, got " + FrancoPassives.level(p));
            if (i == 40) helper.assertTrue(FrancoPassives.level(p) == 2 && near(p.getAttributeValue(Attributes.MOVEMENT_SPEED), sprint * 1.1, 1.0E-6), "Level 2: +10 % speed");
            if (i == 60) helper.assertTrue(FrancoPassives.level(p) == 3 && FrancoPassives.momentumDamage(p) == .15F, "Level 3: damage bonus");
        }
        helper.assertTrue(FrancoPassives.momentum(p) == 1 && FrancoPassives.level(p) == 4, "Full momentum: level 4 (100 FPS)");
        helper.assertTrue(near(p.getAttributeValue(Attributes.MOVEMENT_SPEED), sprint * 1.3, 1.0E-6), "Level 4: +30 % speed");
        // A hit or a jump-length pause keeps it.
        p.setSprinting(false);
        for (int i = 0; i < FrancoBalance.MOMENTUM_GRACE; i++) FrancoPassives.tickMomentum(p);
        helper.assertTrue(FrancoPassives.momentum(p) == 1, "Short stops keep the momentum");
        for (int i = 0; i < 60; i++) FrancoPassives.tickMomentum(p);
        helper.assertTrue(FrancoPassives.momentum(p) == 0 && near(p.getAttributeValue(Attributes.MOVEMENT_SPEED), base, 1.0E-6), "Standing still drains it and removes the speed");
        // Walking is not running.
        for (int i = 0; i < 40; i++) { p.setSprinting(false); p.setPos(p.getX() + .2, p.getY(), p.getZ()); FrancoPassives.tickMomentum(p); }
        helper.assertTrue(FrancoPassives.momentum(p) == 0, "Walking does not build momentum");
        // Taking the boots off clears everything.
        FrancoPassives.setMomentum(p, 1);
        p.setItemSlot(EquipmentSlot.FEET, ItemStack.EMPTY); FrancoPassives.tickMomentum(p);
        helper.assertTrue(FrancoPassives.momentum(p) == 0 && near(p.getAttributeValue(Attributes.MOVEMENT_SPEED), base, 1.0E-6), "No boots, no momentum");
        p.discard(); helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH + "_2", timeoutTicks = SPAWN_PROTECTION + 10)
    public static void acceleratedHitsDealMore(GameTestHelper helper) {
        floor(helper);
        var p = live(helper, 4, 1);
        equip(p, EquipmentSlot.FEET);
        var target = zombie(helper, 4, 4, false);
        face(target, 180); // facing Franco: no foul involved
        FrancoPassives.setMomentum(p, 1);
        target.hurt(p.damageSources().playerAttack(p), 10);
        helper.assertTrue(near(500 - target.getHealth(), 13, 1.0E-3), "Level 4: +30 % melee damage, dealt " + (500 - target.getHealth()));
        FrancoPassives.setMomentum(p, .3F); target.invulnerableTime = 0; float before = target.getHealth();
        target.hurt(p.damageSources().playerAttack(p), 10);
        helper.assertTrue(near(before - target.getHealth(), 10, 1.0E-3), "Level 2: no damage bonus");
        FrancoPassives.setMomentum(p, 0); target.discard(); p.discard(); helper.succeed();
    }

    // Legs: about half the melee hits and projectiles miss; a projectile decides once.
    @GameTest(template = TEMPLATE, batch = BATCH + "_3", timeoutTicks = SPAWN_PROTECTION + 10)
    public static void legsDodgeAboutHalf(GameTestHelper helper) {
        floor(helper);
        var p = live(helper, 4, 4);
        equip(p, EquipmentSlot.LEGS);
        var attacker = zombie(helper, 4, 7, false);
        helper.runAfterDelay(SPAWN_PROTECTION, () -> {
            int dodged = 0, tries = 300;
            for (int i = 0; i < tries; i++) {
                p.setHealth(p.getMaxHealth()); p.invulnerableTime = 0;
                p.hurt(p.damageSources().mobAttack(attacker), 1);
                if (p.getHealth() == p.getMaxHealth()) dodged++;
            }
            helper.assertTrue(dodged > tries * .38 && dodged < tries * .62, "Melee dodge near 50 %: " + dodged + "/" + tries);
            int skipped = 0;
            for (int i = 0; i < tries; i++) {
                Arrow arrow = new Arrow(helper.getLevel(), attacker);
                var result = ForgeEventFactory.onProjectileImpactResult(arrow, new EntityHitResult(p));
                boolean skip = result == ProjectileImpactEvent.ImpactResult.SKIP_ENTITY;
                if (skip) skipped++;
                helper.assertTrue((ForgeEventFactory.onProjectileImpactResult(arrow, new EntityHitResult(p)) == ProjectileImpactEvent.ImpactResult.SKIP_ENTITY) == skip,
                        "A projectile decides once (it does not re-roll every tick)");
            }
            helper.assertTrue(skipped > tries * .38 && skipped < tries * .62, "Projectile dodge near 50 %: " + skipped + "/" + tries);
            p.setItemSlot(EquipmentSlot.LEGS, ItemStack.EMPTY);
            p.setHealth(p.getMaxHealth()); p.invulnerableTime = 0;
            p.hurt(p.damageSources().mobAttack(attacker), 1);
            helper.assertTrue(p.getHealth() < p.getMaxHealth(), "Without the shorts every hit lands");
            attacker.discard(); p.discard(); helper.succeed();
        });
    }

    // Chest: a hit from behind fouls (shove, knock-down, stun, no attacks); from the front it does not; per-target cooldown.
    @GameTest(template = TEMPLATE, batch = BATCH + "_4", timeoutTicks = SPAWN_PROTECTION + FrancoBalance.FOUL_STUN_TICKS + 30)
    public static void chestFoulsFromBehindOnly(GameTestHelper helper) {
        floor(helper);
        var p = live(helper, 4, 1);
        equip(p, EquipmentSlot.CHEST);
        var back = zombie(helper, 4, 3, true);
        var front = zombie(helper, 2, 3, true);
        helper.runAfterDelay(SPAWN_PROTECTION, () -> {
            // Their AI walked during the wait: put them back in place right before each hit.
            front.moveTo(p.getX() - 1, p.getY(), p.getZ() + 2, 180, 0); face(front, 180); // looking at Franco (-Z)
            front.hurt(p.damageSources().playerAttack(p), 1);
            helper.assertFalse(FrancoPassives.stunned(front), "A hit from the front is not a foul");
            back.moveTo(p.getX(), p.getY(), p.getZ() + 2, 0, 0); face(back, 0); // back turned to Franco (looking +Z)
            double z = back.getZ();
            back.hurt(p.damageSources().playerAttack(p), 1);
            helper.assertTrue(FrancoPassives.stunned(back), "A hit from behind knocks it down");
            helper.assertTrue(back.getAttributeValue(Attributes.MOVEMENT_SPEED) == 0, "Stunned: it cannot walk");
            float health = p.getHealth(); p.invulnerableTime = 0;
            p.hurt(p.damageSources().mobAttack(back), 3);
            helper.assertTrue(p.getHealth() == health, "Stunned mobs cannot hit");
            helper.runAfterDelay(4, () -> {
                helper.assertTrue(back.getZ() - z > .5, "Shoved forward, moved " + (back.getZ() - z));
                helper.runAfterDelay(FrancoBalance.FOUL_STUN_TICKS, () -> {
                    helper.assertFalse(FrancoPassives.stunned(back), "It gets up after the stun");
                    helper.assertTrue(back.getAttributeValue(Attributes.MOVEMENT_SPEED) > 0, "...and walks again");
                    face(back, 0); back.moveTo(p.getX(), p.getY(), p.getZ() + 2, 0, 0); face(back, 0); back.invulnerableTime = 0;
                    back.hurt(p.damageSources().playerAttack(p), 1);
                    helper.assertFalse(FrancoPassives.stunned(back), "Per-target cooldown: no second foul right away");
                    helper.assertTrue(FrancoPassives.boss(EntityType.WITHER.create(helper.getLevel())) && !FrancoPassives.boss(back), "Bosses are recognised (reduced stun, no fall)");
                    back.discard(); front.discard(); p.discard(); helper.succeed();
                });
            });
        });
    }
}
