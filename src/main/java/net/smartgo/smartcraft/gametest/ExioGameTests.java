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
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.ability.*;
import net.smartgo.smartcraft.item.ModItems;

/** Exio's piece passives and the reworked duel. */
@GameTestHolder(SmartCraft.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ExioGameTests {
    private static final String TEMPLATE = "test/ritual_empty", BATCH = "exio";
    /** ServerPlayer.spawnInvulnerableTime (60) only counts down while the player is ticked in the level. */
    private static final int SPAWN_PROTECTION = 65;

    private static void floor(GameTestHelper helper) {
        for (int x = 0; x < 9; x++) for (int z = 0; z < 9; z++) {
            helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
            for (int y = 2; y < 8; y++) helper.setBlock(new BlockPos(x, y, z), Blocks.AIR);
        }
    }
    private static ServerPlayer live(GameTestHelper helper, int x, int y, int z) {
        var level = helper.getLevel();
        var player = new ServerPlayer(level.getServer(), level, new GameProfile(UUID.randomUUID(), "Exio" + UUID.randomUUID().toString().substring(0, 8)));
        player.connection = new ServerGamePacketListenerImpl(level.getServer(), new Connection(PacketFlow.SERVERBOUND), player);
        var pos = helper.absolutePos(new BlockPos(x, y, z));
        player.moveTo(pos.getX() + .5, pos.getY(), pos.getZ() + .5, 0, 0);
        player.setYHeadRot(0);
        level.addNewPlayer(player);
        return player;
    }
    private static void equip(ServerPlayer p, EquipmentSlot... slots) {
        for (EquipmentSlot slot : slots) p.setItemSlot(slot, new ItemStack(switch (slot) {
            case HEAD -> ModItems.EXIO_HEAD.get(); case CHEST -> ModItems.EXIO_COAT.get();
            case LEGS -> ModItems.EXIO_PANTS.get(); default -> ModItems.EXIO_BOOTS.get(); }));
    }
    private static Zombie zombie(GameTestHelper helper, int x, int z, double health) {
        Zombie zombie = EntityType.ZOMBIE.create(helper.getLevel());
        var pos = helper.absolutePos(new BlockPos(x, 2, z));
        zombie.moveTo(pos.getX() + .5, pos.getY(), pos.getZ() + .5, 180, 0); zombie.setNoAi(true);
        zombie.getAttribute(Attributes.MAX_HEALTH).setBaseValue(health); zombie.setHealth((float)health);
        zombie.getAttribute(Attributes.ARMOR).setBaseValue(0);
        helper.getLevel().addFreshEntity(zombie); return zombie;
    }
    private static boolean near(double a, double b, double eps) { return Math.abs(a - b) < eps; }
    private static void cleanup(ServerPlayer p) {
        ExioUltimate.endNow(p);
        CharacterAbilities.startCooldown(p, CharacterAbilities.EXIO, 0);
        CharacterAbilities.startCooldown(p, ExioPassives.FLIP, 0);
        p.discard();
    }

    private static void faceZone(LivingEntity target, ServerPlayer player, int mask) {
        int zone = Integer.numberOfTrailingZeros(mask);
        float yawToPlayer = (float) Math.toDegrees(Math.atan2(-(player.getX() - target.getX()), player.getZ() - target.getZ()));
        float offset = switch (zone) { case ExioUltimate.BACK -> 180F; case ExioUltimate.LEFT -> 90F; case ExioUltimate.RIGHT -> -90F; default -> 0F; };
        target.yBodyRot = yawToPlayer + offset;
    }
    // 1. Helmet alone: one point per enemy; the crit is the blow x1.5 + true damage, no heal; then 7 s without a point.
    @GameTest(template = TEMPLATE, batch = BATCH + "_1", timeoutTicks = 40)
    public static void helmetGivesOnePoint(GameTestHelper helper) {
        floor(helper);
        var p = live(helper, 4, 2, 3);
        equip(p, EquipmentSlot.HEAD);
        var z = zombie(helper, 4, 5, 200);
        ExioUltimate.scanNow(p);
        Integer mask = ExioUltimate.points(p).get(z.getUUID());
        helper.assertTrue(mask != null && Integer.bitCount(mask) == 1, "Helmet: one vital point, got " + mask);
        helper.assertTrue(ExioUltimate.mode(p) == ExioUltimate.Mode.HELMET, "Mode helmet");
        p.setHealth(10);
        faceZone(z, p, mask);
        float before = z.getHealth();
        helper.assertTrue(ExioUltimate.strike(p, z.getId()), "Strike on the point lands");
        float blow = (float)p.getAttributeValue(Attributes.ATTACK_DAMAGE) * ExioBalance.HELMET_MULTIPLIER;
        float expected = blow + ExioBalance.trueDamage(z);
        helper.assertTrue(near(before - z.getHealth(), expected, .6), "Crit = blow x1.5 + true: expected " + expected + ", dealt " + (before - z.getHealth()));
        helper.assertTrue(near(p.getHealth(), 10, .01), "Helmet crit does not heal: " + p.getHealth());
        helper.assertTrue(p.hasEffect(MobEffects.MOVEMENT_SPEED), "Helmet crit gives speed");
        ExioUltimate.scanNow(p);
        helper.assertTrue(!ExioUltimate.points(p).containsKey(z.getUUID()), "That enemy waits 7 s for a new point");
        p.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
        ExioUltimate.scanNow(p);
        helper.assertTrue(ExioUltimate.mode(p) == ExioUltimate.Mode.NONE && ExioUltimate.points(p).isEmpty(), "No helmet, no points");
        cleanup(p); z.discard();
        helper.succeed();
    }

    // 2. Duel: four points each; the first kill drops everyone to one point, 1.5 s cooldowns and the blessing.
    @GameTest(template = TEMPLATE, batch = BATCH + "_2", timeoutTicks = 60)
    public static void firstKillBlesses(GameTestHelper helper) {
        floor(helper);
        var p = live(helper, 4, 2, 3);
        equip(p, EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET);
        var a = zombie(helper, 4, 5, 300);
        var b = zombie(helper, 7, 7, 4);
        var ally = live(helper, 2, 2, 3);
        var stranger = live(helper, 6, 2, 3);
        var board = helper.getLevel().getScoreboard();
        String teamName = "exio" + UUID.randomUUID().toString().substring(0, 6);
        var team = board.addPlayerTeam(teamName);
        board.addPlayerToTeam(p.getScoreboardName(), team); board.addPlayerToTeam(ally.getScoreboardName(), team);
        ExioUltimate.duelNow(p);
        helper.assertTrue(ExioUltimate.mode(p) == ExioUltimate.Mode.FOUR, "Duel before a kill: four points");
        helper.assertTrue(ExioUltimate.points(p).getOrDefault(a.getUUID(), 0) == 15, "Every enemy has its four points");
        p.setHealth(10);
        helper.assertTrue(ExioUltimate.strike(p, a.getId()), "Duel strike lands");
        helper.assertTrue(Integer.bitCount(ExioUltimate.points(p).getOrDefault(a.getUUID(), 0)) == 3, "One of the four used, three left");
        helper.assertTrue(p.getHealth() > 10, "Duel crit heals");
        b.hurt(p.damageSources().playerAttack(p), 100);
        helper.assertTrue(!b.isAlive(), "Second zombie dies");
        helper.assertTrue(ExioUltimate.blessed(p), "First kill: blessing");
        helper.runAfterDelay(25, () -> {
            helper.assertTrue(ExioUltimate.mode(p) == ExioUltimate.Mode.ONE, "After the kill: one point mode");
            Integer mask = ExioUltimate.points(p).get(a.getUUID());
            helper.assertTrue(mask != null && Integer.bitCount(mask) == 1, "After the kill: one point per enemy, got " + mask);
            var regen = p.getEffect(MobEffects.REGENERATION);
            helper.assertTrue(regen != null && regen.getAmplifier() == ExioBalance.BLESSING_AMPLIFIER, "Exio has Regeneration III");
            var allyRegen = ally.getEffect(MobEffects.REGENERATION);
            helper.assertTrue(allyRegen != null && allyRegen.getAmplifier() == ExioBalance.BLESSING_AMPLIFIER, "The ally within 4 has Regeneration III");
            helper.assertTrue(!stranger.hasEffect(MobEffects.REGENERATION), "A player who is not an ally gets nothing");
            // Next crit: 1.5 s later the enemy has a new point.
            faceZone(a, p, mask);
            helper.assertTrue(ExioUltimate.strike(p, a.getId()), "Strike in one-point mode");
            ExioUltimate.scanNow(p);
            helper.assertTrue(!ExioUltimate.points(p).containsKey(a.getUUID()), "Short cooldown running");
            helper.runAfterDelay(ExioBalance.ULT_POINT_COOLDOWN_TICKS + 2, () -> {
                ExioUltimate.scanNow(p);
                helper.assertTrue(ExioUltimate.points(p).containsKey(a.getUUID()), "New point after 1.5 s");
                cleanup(p); ally.discard(); stranger.discard(); a.discard(); board.removePlayerTeam(team);
                helper.succeed();
            });
        });
    }

    // 3. Chest: the reserve fills with damage taken; V guards; the blow is blocked and half goes back; the reserve empties.
    @GameTest(template = TEMPLATE, batch = BATCH + "_3", timeoutTicks = SPAWN_PROTECTION + 40)
    public static void parryReflects(GameTestHelper helper) {
        floor(helper);
        var p = live(helper, 4, 2, 3);
        equip(p, EquipmentSlot.CHEST);
        p.getAttribute(Attributes.MAX_HEALTH).setBaseValue(200); p.setHealth(200);
        var z = zombie(helper, 4, 5, 100);
        helper.runAfterDelay(SPAWN_PROTECTION, () -> {
            helper.assertTrue(!ExioPassives.guard(p), "No guard without the reserve");
            // Mob damage to players is scaled by difficulty: hit until the reserve is full (it counts what really arrives).
            for (int i = 0; i < 12 && !ExioPassives.parryReady(p); i++) { p.invulnerableTime = 0; p.hurt(p.damageSources().mobAttack(z), 8); }
            helper.assertTrue(ExioPassives.parryReady(p), "Damage taken fills the reserve: " + ExioPassives.parryCharge(p));
            helper.assertTrue(ExioPassives.guard(p), "V: on guard");
            helper.assertTrue(ExioPassives.parryCharge(p) == 0, "The reserve empties");
            float hp = p.getHealth(), zHp = z.getHealth();
            p.invulnerableTime = 0;
            helper.assertTrue(!p.hurt(p.damageSources().mobAttack(z), 12), "The blow is parried");
            helper.assertTrue(near(p.getHealth(), hp, .01), "No damage taken");
            helper.assertTrue(near(zHp - z.getHealth(), 6, .3), "Half goes back: " + (zHp - z.getHealth()));
            p.invulnerableTime = 0;
            helper.assertTrue(p.hurt(p.damageSources().mobAttack(z), 4), "Only one blow per guard");
            cleanup(p); z.discard();
            helper.succeed();
        });
    }

    // 4. Legs: +5 % per hit landed up to +30 %, kept across targets, gone after 3 s.
    @GameTest(template = TEMPLATE, batch = BATCH + "_4", timeoutTicks = 120)
    public static void comboGrows(GameTestHelper helper) {
        floor(helper);
        var p = live(helper, 4, 2, 3);
        equip(p, EquipmentSlot.LEGS);
        var a = zombie(helper, 3, 5, 500);
        var b = zombie(helper, 5, 5, 500);
        for (int i = 0; i < 8; i++) {
            var z = i % 2 == 0 ? a : b; // changing target keeps the combo
            float before = z.getHealth();
            z.invulnerableTime = 0;
            z.hurt(p.damageSources().playerAttack(p), 10);
            float expected = 10 * (1 + ExioBalance.COMBO_BONUS * Math.min(i, ExioBalance.COMBO_MAX_STACKS));
            helper.assertTrue(near(before - z.getHealth(), expected, .05), "Hit " + (i + 1) + ": expected " + expected + ", dealt " + (before - z.getHealth()));
        }
        helper.runAfterDelay(ExioBalance.COMBO_RESET_TICKS + 5, () -> {
            helper.assertTrue(ExioPassives.comboStacks(p) == 0, "Combo lost after 3 s");
            float before = a.getHealth();
            a.invulnerableTime = 0;
            a.hurt(p.damageSources().playerAttack(p), 10);
            helper.assertTrue(near(before - a.getHealth(), 10, .05), "Back to normal damage");
            cleanup(p); a.discard(); b.discard();
            helper.succeed();
        });
    }

    // 5. Boots: second jump in the air = flip forward, dodges blows for a moment, no fall damage, once per jump, 3 s cooldown.
    @GameTest(template = TEMPLATE, batch = BATCH + "_5", timeoutTicks = SPAWN_PROTECTION + 60)
    public static void flipDodgesAndLands(GameTestHelper helper) {
        floor(helper);
        var p = live(helper, 4, 2, 2);
        equip(p, EquipmentSlot.FEET);
        var z = zombie(helper, 1, 7, 50);
        helper.runAfterDelay(SPAWN_PROTECTION, () -> {
            p.setOnGround(true);
            helper.assertTrue(!ExioPassives.flip(p), "No flip on the ground");
            var pos = helper.absolutePos(new BlockPos(4, 5, 2));
            p.teleportTo(pos.getX() + .5, pos.getY(), pos.getZ() + .5);
            p.setOnGround(false);
            p.fallDistance = 6;
            helper.assertTrue(ExioPassives.flip(p), "Second jump in the air: flip");
            helper.assertTrue(p.getDeltaMovement().z > .5 && p.getDeltaMovement().y > .55, "A double jump, up and forward: " + p.getDeltaMovement());
            helper.assertTrue(ExioPassives.flipCooldown(p) > 0, "Cooldown started");
            CharacterAbilities.startCooldown(p, ExioPassives.FLIP, 0);
            helper.assertTrue(!ExioPassives.flip(p), "Once per jump");
            float hp = p.getHealth();
            p.invulnerableTime = 0;
            helper.assertTrue(!p.hurt(p.damageSources().mobAttack(z), 6), "Mid-flip blows miss");
            helper.assertTrue(near(p.getHealth(), hp, .01), "No damage mid-flip");
            p.causeFallDamage(12, 1, p.damageSources().fall());
            helper.assertTrue(near(p.getHealth(), hp, .01), "No fall damage from the flip: " + p.getHealth());
            helper.runAfterDelay(ExioBalance.FLIP_DODGE_TICKS + 4, () -> {
                // That fall was the landing: the next one hurts again.
                p.invulnerableTime = 0;
                p.causeFallDamage(12, 1, p.damageSources().fall());
                helper.assertTrue(p.getHealth() < hp, "After landing, falls hurt again");
                cleanup(p); z.discard();
                helper.succeed();
            });
        });
    }

    // Nerf of 2026-12-20: on bosses the true damage is 5 % of their health (not 6 %), capped at 20 (not 24).
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void trueDamageIsLowerOnBosses(GameTestHelper helper) {
        var darkgo = net.smartgo.smartcraft.entity.ModEntities.DARKGO.get().create(helper.getLevel());
        var zombie = EntityType.ZOMBIE.create(helper.getLevel());
        helper.assertTrue(near(ExioBalance.trueDamage(darkgo), 20, .01), "Darkgo: 20, got " + ExioBalance.trueDamage(darkgo));
        helper.assertTrue(near(ExioBalance.trueDamage(zombie), 20 * .06F, .01), "A zombie: still 6 %, got " + ExioBalance.trueDamage(zombie));
        helper.succeed();
    }
}
