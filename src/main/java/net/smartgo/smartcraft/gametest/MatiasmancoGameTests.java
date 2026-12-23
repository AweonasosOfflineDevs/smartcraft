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
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.ability.CharacterAbilities;
import net.smartgo.smartcraft.ability.matias.*;
import net.smartgo.smartcraft.item.ModItems;

/** Matiasmanco's main loop, functional only: observe, steal with the book, use it, integrate, copy, dash. */
@GameTestHolder(SmartCraft.MOD_ID)
@PrefixGameTestTemplate(false)
public final class MatiasmancoGameTests {
    private static final String TEMPLATE = "test/ritual_empty";

    private static ServerPlayer matias(GameTestHelper helper, int x, int z) {
        var level = helper.getLevel();
        var p = new ServerPlayer(level.getServer(), level, new GameProfile(UUID.randomUUID(), "Mm" + UUID.randomUUID().toString().substring(0, 8)));
        p.connection = new ServerGamePacketListenerImpl(level.getServer(), new Connection(PacketFlow.SERVERBOUND), p);
        var pos = helper.absolutePos(new BlockPos(x, 2, z));
        p.moveTo(pos.getX() + .5, pos.getY(), pos.getZ() + .5, -90, 0);
        p.setYHeadRot(-90);
        level.addNewPlayer(p);
        p.setGameMode(GameType.SURVIVAL);
        p.setItemSlot(EquipmentSlot.HEAD, new ItemStack(ModItems.MATIAS_HEAD.get()));
        p.setItemSlot(EquipmentSlot.CHEST, new ItemStack(ModItems.MATIAS_COAT.get()));
        p.setItemSlot(EquipmentSlot.LEGS, new ItemStack(ModItems.MATIAS_PANTS.get()));
        p.setItemSlot(EquipmentSlot.FEET, new ItemStack(ModItems.MATIAS_BOOTS.get()));
        return p;
    }

    /** The fake player leaves the world (left behind, the next batches' mobs would find him where they stand). */
    private static void leave(GameTestHelper helper, ServerPlayer p) {
        if (!p.isRemoved()) helper.getLevel().removePlayerImmediately(p, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
    }
    private static void done(GameTestHelper helper, ServerPlayer p) { leave(helper, p); helper.succeed(); }

    @GameTest(template = TEMPLATE, timeoutTicks = 260, batch = "matias_steal")
    public static void observeStealAndUseTheBlazesAbility(GameTestHelper helper) {
        var p = matias(helper, 2, 4);
        var blaze = helper.spawn(EntityType.BLAZE, new BlockPos(9, 2, 4));
        blaze.setNoAi(true);
        blaze.setPersistenceRequired();
        helper.assertTrue(CharacterAbilities.fullSet(p, CharacterAbilities.MATIAS), "full set worn");
        helper.runAfterDelay(70, () -> {   // past the fake player's spawn protection
        // the blaze hits him: observed, half damage, and the chest integrates it (fire immunity)
        p.invulnerableTime = 0;
        p.hurt(p.damageSources().mobAttack(blaze), 10);
        long now = CharacterAbilities.now(p);
        helper.assertTrue(MatiasData.observing(p, "minecraft:blaze", now), "blaze observed");
        helper.assertTrue(MatiasCopies.kit(p, MatiasCopies.INTEGRATION) != null, "blaze integrated by the chest");
        // choose the temporary ability in the Offlinepedia, then throw the book at it (tap J): 8 damage and the steal
        MatiasActions.handle(p, new MatiasNetwork.Action(MatiasNetwork.Kind.SELECT, "minecraft:blaze", -1));
        p.setXRot(10);
        float blazeHealth = blaze.getHealth();
        MatiasActions.handle(p, new MatiasNetwork.Action(MatiasNetwork.Kind.THROW, "", -1));
        MatiasActions.handle(p, new MatiasNetwork.Action(MatiasNetwork.Kind.THROW, "", -1));
        helper.assertTrue(helper.getLevel().getEntities(net.smartgo.smartcraft.entity.ModEntities.MATIAS_BOOK.get(), e -> true).size() == 1, "one book in the air at a time");
        helper.succeedWhen(() -> {
            helper.assertTrue(MatiasData.hasStolen(p, "minecraft:blaze"), "blaze ability stolen");
            helper.assertTrue(blaze.getHealth() <= blazeHealth - 7, "book hurts: " + blaze.getHealth());
            helper.assertTrue("minecraft:blaze".equals(MatiasData.selected(p)), "first stolen ability chosen");
            // hold J: the book opens with it for 3 minutes; tap J uses it; his hands are busy
            if (!MatiasData.bookOpen(p)) MatiasActions.handle(p, new MatiasNetwork.Action(MatiasNetwork.Kind.HOLD, "", -1));
            helper.assertTrue(MatiasData.bookOpen(p), "book open");
            net.smartgo.smartcraft.ability.matias.MatiasOpening.end(p);   // not waiting for the film
            helper.assertTrue(MatiasCopies.kit(p, MatiasCopies.INTEGRATION) == null, "the book replaces the integration");
            helper.assertTrue(MatiasCopies.kit(p, MatiasCopies.ULTIMATE) != null && MatiasData.strings(MatiasCopies.kit(p, MatiasCopies.ULTIMATE).getList("flags", 8)).contains(MatiasCopies.FIRE), "the chest takes the blaze from the book");
            p.invulnerableTime = 0;
            p.hurt(p.damageSources().mobAttack(blaze), 2);
            helper.assertTrue(MatiasCopies.kit(p, MatiasCopies.INTEGRATION) == null, "nobody else is integrated while the book is open");
            MatiasActions.handle(p, new MatiasNetwork.Action(MatiasNetwork.Kind.USE, "", -1));
            helper.assertTrue(MatiasData.recharge(p).getLong("minecraft:blaze") > CharacterAbilities.now(p), "stolen ability used");
            // hold again: closed early, 30 s recharge
            MatiasActions.handle(p, new MatiasNetwork.Action(MatiasNetwork.Kind.HOLD, "", -1));
            helper.assertFalse(MatiasData.bookOpen(p), "book closed early");
            helper.assertTrue(MatiasCopies.kit(p, MatiasCopies.ULTIMATE) == null, "book stats gone when it closes");
            helper.assertTrue(MatiasData.ultReady(p) > CharacterAbilities.now(p), "ultimate recharging");
            // /smartability reset: ready at once, and so are the abilities in the book
            try {
                helper.getLevel().getServer().getCommands().getDispatcher().execute("smartability reset", p.createCommandSourceStack().withPermission(2));
            } catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) { helper.fail("reset: " + e.getMessage()); }
            helper.assertTrue(MatiasData.ultReady(p) == 0 && MatiasData.recharge(p).isEmpty(), "smartability reset clears the ultimate and the book's abilities");
            MatiasActions.handle(p, new MatiasNetwork.Action(MatiasNetwork.Kind.HOLD, "", -1));
            helper.assertTrue(MatiasData.bookOpen(p), "the book opens again right after the reset");
            leave(helper, p);
        });
        });
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 260, batch = "matias_steal")
    public static void openingFilmHoldsHimStillAndUnhurt(GameTestHelper helper) {
        var p = matias(helper, 2, 4);
        var golem = helper.spawn(EntityType.IRON_GOLEM, new BlockPos(8, 2, 4));
        golem.setNoAi(true);
        golem.setPersistenceRequired();
        helper.runAfterDelay(70, () -> {
            MatiasData.addStolen(p, MatiasAbilities.get("minecraft:rabbit", helper.getLevel()));
            MatiasActions.handle(p, new MatiasNetwork.Action(MatiasNetwork.Kind.SELECT, "minecraft:rabbit", -1));
            MatiasActions.handle(p, new MatiasNetwork.Action(MatiasNetwork.Kind.HOLD, "", -1));
            helper.assertTrue(MatiasData.bookOpen(p), "book open");
            var at = p.position();
            float health = p.getHealth();
            p.invulnerableTime = 0;
            helper.assertFalse(p.hurt(p.damageSources().mobAttack(golem), 6), "a hit during the film does nothing");
            p.knockback(2, 1, 0);
            helper.assertTrue(p.getHealth() == health && p.getDeltaMovement().horizontalDistance() < 1.0E-4, "neither hurt nor pushed");
            MatiasActions.handle(p, new MatiasNetwork.Action(MatiasNetwork.Kind.DASH, "", -1));
            MatiasActions.handle(p, new MatiasNetwork.Action(MatiasNetwork.Kind.USE, "", -1));
            MatiasActions.handle(p, new MatiasNetwork.Action(MatiasNetwork.Kind.HOLD, "", -1));
            helper.assertTrue(p.getDeltaMovement().horizontalDistance() < 1.0E-4 && MatiasData.recharge(p).isEmpty() && MatiasData.bookOpen(p), "his keys do nothing");
            p.setPos(at.add(1, 0, 0));
            helper.runAfterDelay(3, () -> helper.assertTrue(p.position().distanceTo(at) < .01, "put back where he opened it: " + p.position() + " / " + at));
            helper.runAfterDelay(MatiasBalance.ULT_FILM_TICKS - 5, () -> {
                p.invulnerableTime = 0;
                helper.assertFalse(p.hurt(p.damageSources().mobAttack(golem), 6), "still unhurt at the end of the film");
            });
            helper.runAfterDelay(MatiasBalance.ULT_FILM_TICKS + 3, () -> {
                p.invulnerableTime = 0;
                helper.assertTrue(p.hurt(p.damageSources().mobAttack(golem), 6), "hurt again after the film");
                helper.assertTrue(MatiasData.bookOpen(p), "the book is still open");
                MatiasActions.handle(p, new MatiasNetwork.Action(MatiasNetwork.Kind.DASH, "", -1));
                helper.assertTrue(p.getDeltaMovement().x < -0.3, "he moves again");
                done(helper, p);
            });
        });
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 120, batch = "matias_copy")
    public static void ultimateCopiesAndRestores(GameTestHelper helper) {
        var p = matias(helper, 2, 4);
        var golem = helper.spawn(EntityType.IRON_GOLEM, new BlockPos(5, 2, 4));
        golem.setNoAi(true);
        golem.setPersistenceRequired();
        double health = p.getMaxHealth();
        helper.runAfterDelay(70, () -> {
        p.invulnerableTime = 0;
        p.hurt(p.damageSources().mobAttack(golem), 10);
        var kit = MatiasCopies.kit(p, MatiasCopies.INTEGRATION);
        helper.assertTrue(kit != null, "golem integrated");
        helper.assertTrue(p.getMaxHealth() > health, "golem health copied: " + p.getMaxHealth());
        helper.assertTrue(p.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE) > 0, "knockback resistance copied");
        MatiasCopies.clear(p, MatiasCopies.INTEGRATION);
        helper.assertTrue(p.getMaxHealth() == health, "health restored: " + p.getMaxHealth());
        // Paso fantasma: backwards (he looks to +x, yaw -90)
        MatiasActions.handle(p, new MatiasNetwork.Action(MatiasNetwork.Kind.DASH, "", -1));
        helper.assertTrue(p.getDeltaMovement().x < -0.3, "dash goes back: " + p.getDeltaMovement());
        done(helper, p);
        });
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 100, batch = "matias_borrow")
    public static void borrowedExioUltimateRunsWithHisArmor(GameTestHelper helper) {
        var p = matias(helper, 2, 4);
        helper.runAfterDelay(70, () -> {
            var exio = MatiasAbilities.get("player:exio", helper.getLevel());
            MatiasData.addStolen(p, exio);
            MatiasActions.handle(p, new MatiasNetwork.Action(MatiasNetwork.Kind.SELECT, "player:exio", -1));
            MatiasActions.handle(p, new MatiasNetwork.Action(MatiasNetwork.Kind.HOLD, "", -1));
            helper.assertTrue(MatiasData.bookOpen(p), "book open with Exio");
            net.smartgo.smartcraft.ability.matias.MatiasOpening.end(p);
            helper.assertTrue(CharacterAbilities.fullSet(p, CharacterAbilities.EXIO), "Exio set borrowed while the book is open");
            helper.assertTrue(CharacterAbilities.wears(p, EquipmentSlot.CHEST, CharacterAbilities.EXIO), "Exio chest passive borrowed");
            MatiasActions.handle(p, new MatiasNetwork.Action(MatiasNetwork.Kind.USE, "", -1));
            helper.assertTrue(net.smartgo.smartcraft.ability.ExioUltimate.active(p), "Exio's own ultimate started");
            net.smartgo.smartcraft.ability.ExioUltimate.endNow(p);
            MatiasActions.handle(p, new MatiasNetwork.Action(MatiasNetwork.Kind.HOLD, "", -1));
            helper.assertFalse(CharacterAbilities.fullSet(p, CharacterAbilities.EXIO), "borrowed armor gone when the book closes");
            // a temporary (observed) ability can be chosen too
            var zombie = MatiasAbilities.get("minecraft:zombie", helper.getLevel());
            MatiasData.observe(p, zombie, CharacterAbilities.now(p) + 1200);
            MatiasActions.handle(p, new MatiasNetwork.Action(MatiasNetwork.Kind.SELECT, "minecraft:zombie", -1));
            helper.assertTrue("minecraft:zombie".equals(MatiasData.selected(p)), "temporary ability chosen");
            done(helper, p);
        });
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 160, batch = "matias_borrow")
    public static void darkgoMiniSwordCutsAround(GameTestHelper helper) {
        var p = matias(helper, 4, 4);
        var near = helper.spawn(EntityType.IRON_GOLEM, new BlockPos(10, 2, 4));
        var far = helper.spawn(EntityType.IRON_GOLEM, new BlockPos(4, 2, 4).offset(0, 0, 0));
        near.setNoAi(true); far.setNoAi(true); near.setPersistenceRequired(); far.setPersistenceRequired();
        far.teleportTo(p.getX() + 14, p.getY(), p.getZ() + 14);
        helper.runAfterDelay(70, () -> {
            var darkgo = MatiasAbilities.get("smartcraft:darkgo", helper.getLevel());
            MatiasData.addStolen(p, darkgo);
            MatiasActions.handle(p, new MatiasNetwork.Action(MatiasNetwork.Kind.SELECT, "smartcraft:darkgo", -1));
            MatiasActions.handle(p, new MatiasNetwork.Action(MatiasNetwork.Kind.HOLD, "", -1));
            net.smartgo.smartcraft.ability.matias.MatiasOpening.end(p);
            MatiasActions.handle(p, new MatiasNetwork.Action(MatiasNetwork.Kind.USE, "", -1));
            helper.assertTrue(MatiasData.recharge(p).getLong("smartcraft:darkgo") - CharacterAbilities.now(p) >= 990, "50 s recharge");
            float hp = near.getHealth(), farHp = far.getHealth();
            // Book still open: turn it to another stolen ability, ready although Darkgo's recharges.
            MatiasData.addStolen(p, MatiasAbilities.get("minecraft:rabbit", helper.getLevel()));
            MatiasActions.handle(p, new MatiasNetwork.Action(MatiasNetwork.Kind.SELECT, "minecraft:rabbit", -1));
            helper.assertTrue("minecraft:rabbit".equals(MatiasData.ultId(p)) && MatiasData.bookOpen(p), "the open book turned to the rabbit");
            MatiasActions.handle(p, new MatiasNetwork.Action(MatiasNetwork.Kind.USE, "", -1));
            helper.assertTrue(MatiasData.recharge(p).getLong("minecraft:rabbit") > CharacterAbilities.now(p), "second ability used at once");
            helper.assertTrue(MatiasData.recharge(p).getLong("smartcraft:darkgo") - CharacterAbilities.now(p) > 900, "the first keeps its own recharge");
            helper.runAfterDelay(MatiasBalance.DARKGO_SWORD_HIT + 4, () -> {
                // The far golem stands outside the test's structure: always taken away, or it would stay in the world.
                try {
                    helper.assertTrue(near.getHealth() <= hp - 19, "20 damage within 10 blocks: " + near.getHealth());
                    helper.assertTrue(far.getHealth() == farHp, "nothing past 10 blocks");
                } finally { far.discard(); near.discard(); }
                done(helper, p);
            });
        });
    }

    /** The hits of a modpack creature's ability follow its real attack: direct, capped, delayed and by projectile. */
    @GameTest(template = TEMPLATE, timeoutTicks = 200, batch = "matias_borrow")
    public static void modpackAbilitiesHitLikeTheRealCreature(GameTestHelper helper) {
        helper.assertTrue(MatiasAbilities.boostFor(3) == 1 && MatiasAbilities.boostFor(14) == 1.4F, "weak creatures never lower the damage");
        var p = matias(helper, 2, 4);
        var golem = helper.spawn(EntityType.IRON_GOLEM, new BlockPos(5, 2, 4));
        golem.setNoAi(true);
        golem.setPersistenceRequired();
        var level = helper.getLevel();
        helper.runAfterDelay(70, () -> {
            var axe = MatiasAbilities.get("minecraft:vindicator", level).cast();
            axe.run(p);
            near(helper, golem, 20, "unboosted axe");
            MatiasAbilities.boosted(1.4F, () -> axe.run(p));
            near(helper, golem, 28, "axe of a creature with 14 attack");
            MatiasAbilities.boosted(5, () -> axe.run(p));
            near(helper, golem, 30, "capped");
            MatiasAbilities.boosted(2, () -> MatiasAbilities.get("minecraft:guardian", level).cast().run(p));
            helper.runAfterDelay(25, () -> {
                near(helper, golem, 28, "the laser remembers it when it fires");
                golem.invulnerableTime = 0;
                p.setXRot(5);
                MatiasAbilities.boosted(3, () -> MatiasAbilities.get("minecraft:pillager", level).cast().run(p));
                helper.runAfterDelay(15, () -> {
                    float lost = golem.getMaxHealth() - golem.getHealth();
                    helper.assertTrue(lost > 14 && lost <= 30.01F, "the bolts carry it: " + lost);
                    done(helper, p);
                });
            });
        });
    }
    /** The golem lost this much since it was last full, and is healed. */
    private static void near(GameTestHelper helper, net.minecraft.world.entity.LivingEntity golem, float expected, String what) {
        float lost = golem.getMaxHealth() - golem.getHealth();
        golem.setHealth(golem.getMaxHealth());
        helper.assertTrue(Math.abs(lost - expected) < .6F, what + ": " + lost + " instead of " + expected);
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 20, batch = "matias_borrow")
    public static void modpackCreaturesHaveAbilities(GameTestHelper helper) {
        var level = helper.getLevel();
        var ignis = MatiasAbilities.get("cataclysm:ignis", level);
        helper.assertTrue(ignis != null && ignis.name().getString().equals("Llamas del alma ígneo"), "Ignis, a boss of his own");
        var ender = MatiasAbilities.get("endermanoverhaul:warped_forest_enderman", level);
        helper.assertTrue(ender != null && ender.name().getString().equals("Teletransporte del vacío") && ender.id().equals("endermanoverhaul:warped_forest_enderman"), "enderman variants teleport");
        var guardian = MatiasAbilities.get("somemod:ancient_guardian", level);
        helper.assertTrue(guardian != null && guardian.name().getString().startsWith("Rayo láser"), "a guardian is not a vindicator");
        var desert = MatiasAbilities.get("endermanoverhaul:desert_enderman", level);
        helper.assertTrue(desert != null && desert.name().getString().equals("Teletransporte de arena"), "a desert enderman steals differently: " + (desert == null ? null : desert.name().getString()));
        helper.succeed();
    }
}
