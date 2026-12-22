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
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterials;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.ability.*;
import net.smartgo.smartcraft.item.ModItems;
import net.smartgo.smartcraft.item.custom.CharacterArmorItem;
import net.smartgo.smartcraft.item.custom.CharacterArmorProfile;

/** Kannodi tank bruiser: shared armor base, the four piece passives and the reserved second special. */
@GameTestHolder(SmartCraft.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KannodiPassivesGameTests {
    private static final String TEMPLATE = "test/ritual_empty", BATCH = "kannodi_passive";
    /** ServerPlayer.spawnInvulnerableTime (60) only counts down while the player is ticked in the level. */
    private static final int SPAWN_PROTECTION = 65;

    private static void floor(GameTestHelper helper) {
        for (int x = 0; x < 9; x++) for (int z = 0; z < 9; z++) {
            helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
            for (int y = 2; y < 6; y++) helper.setBlock(new BlockPos(x, y, z), Blocks.AIR);
        }
    }
    private static ServerPlayer player(GameTestHelper helper, int x, int z) {
        var level = helper.getLevel();
        var player = new ServerPlayer(level.getServer(), level, new GameProfile(UUID.randomUUID(), "Kannodi" + UUID.randomUUID().toString().substring(0, 8)));
        player.connection = new ServerGamePacketListenerImpl(level.getServer(), new Connection(PacketFlow.SERVERBOUND), player);
        var pos = helper.absolutePos(new BlockPos(x, 2, z));
        player.moveTo(pos.getX() + .5, pos.getY(), pos.getZ() + .5, 0, 0);
        player.setYHeadRot(0);
        return player;
    }
    private static ServerPlayer live(GameTestHelper helper) { var p = player(helper, 4, 4); helper.getLevel().addNewPlayer(p); return p; }
    private static void equip(ServerPlayer p, EquipmentSlot... slots) {
        for (EquipmentSlot slot : slots) p.setItemSlot(slot, new ItemStack(switch (slot) {
            case HEAD -> ModItems.KANNODI_HEAD.get(); case CHEST -> ModItems.KANNODI_SUIT.get();
            case LEGS -> ModItems.KANNODI_TROUSERS.get(); default -> ModItems.KANNODI_SHOES.get(); }));
    }
    private static Zombie zombie(GameTestHelper helper, int x, int z, double health) {
        Zombie zombie = EntityType.ZOMBIE.create(helper.getLevel());
        var pos = helper.absolutePos(new BlockPos(x, 2, z));
        zombie.moveTo(pos.getX() + .5, pos.getY(), pos.getZ() + .5, 0, 0); zombie.setNoAi(true);
        zombie.getAttribute(Attributes.MAX_HEALTH).setBaseValue(health); zombie.setHealth((float)health);
        helper.getLevel().addFreshEntity(zombie); return zombie;
    }
    private static boolean near(double a, double b, double eps) { return Math.abs(a - b) < eps; }
    private static void cleanup(ServerPlayer p) {
        KannodiPassives.endEuforia(p);
        CharacterAbilities.startCooldown(p, KannodiPassives.EUFORIA, 0); CharacterAbilities.startCooldown(p, KannodiPassives.NAILS, 0);
        p.discard();
    }

    // 1. Pieces equip; shared base above Netherite; Kannodi the most defensive profile.
    @GameTest(template = TEMPLATE, batch = BATCH + "_1", timeoutTicks = 20)
    public static void piecesEquipAndBeatNetherite(GameTestHelper helper) {
        var p = player(helper, 2, 2);
        equip(p, EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET);
        for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            helper.assertTrue(p.getItemBySlot(slot).getItem() instanceof CharacterArmorItem armor && armor.getEquipmentSlot() == slot,
                    "Kannodi piece must equip in " + slot);
        }
        helper.assertTrue(CharacterAbilities.fullSet(p, CharacterAbilities.KANNODI), "Four pieces = full set");
        for (var profile : new CharacterArmorProfile[]{CharacterArmorProfile.CHEEMSFROGER, CharacterArmorProfile.FRANCO, CharacterArmorProfile.KANNODI, CharacterArmorProfile.EXIO}) {
            var m = profile.material();
            for (ArmorItem.Type type : ArmorItem.Type.values()) {
                helper.assertTrue(m.getDefenseForType(type) > ArmorMaterials.NETHERITE.getDefenseForType(type), profile.character() + " defense " + type);
                helper.assertTrue(m.getDurabilityForType(type) > ArmorMaterials.NETHERITE.getDurabilityForType(type), profile.character() + " durability " + type);
            }
            // Knockback: the lightest sets (Franco, CheemsFroger) match Netherite's 0.1.
            helper.assertTrue(m.getToughness() > ArmorMaterials.NETHERITE.getToughness() && m.getKnockbackResistance() >= ArmorMaterials.NETHERITE.getKnockbackResistance(),
                    profile.character() + " toughness / knockback");
            if (profile != CharacterArmorProfile.KANNODI) helper.assertTrue(CharacterArmorProfile.KANNODI.totalDefense() > profile.totalDefense()
                    && CharacterArmorProfile.KANNODI.toughness() > profile.toughness(), "Kannodi must out-defend " + profile.character());
        }
        p.discard(); helper.succeed();
    }

    // 2. Suit: exactly +20 max health, never stacking, removed with the piece.
    @GameTest(template = TEMPLATE, batch = BATCH + "_2", timeoutTicks = 30)
    public static void suitGivesExactlyTwentyHealth(GameTestHelper helper) {
        floor(helper);
        var p = live(helper);
        double base = p.getMaxHealth();
        equip(p, EquipmentSlot.CHEST);
        // Fake players are not ticked by a connection: run the real player tick, where vanilla applies equipment attributes.
        p.doTick();
        helper.runAfterDelay(1, () -> {
            helper.assertTrue(near(p.getMaxHealth(), base + 20, 1.0E-6), "Suit must give exactly +20 max health, got " + (p.getMaxHealth() - base));
            equip(p, EquipmentSlot.CHEST); // re-equip a fresh suit
            p.doTick();
            helper.runAfterDelay(1, () -> {
                helper.assertTrue(near(p.getMaxHealth(), base + 20, 1.0E-6), "Re-equipping must not stack");
                p.setHealth(p.getMaxHealth());
                p.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
                p.doTick();
                helper.runAfterDelay(1, () -> {
                    helper.assertTrue(near(p.getMaxHealth(), base, 1.0E-6), "Removing the suit removes the bonus");
                    helper.assertTrue(p.getHealth() <= p.getMaxHealth(), "Health is clamped to the new maximum");
                    cleanup(p); helper.succeed();
                });
            });
        });
    }

    // 3. Boots: no fall damage from any height; the landing sound is still chosen.
    @GameTest(template = TEMPLATE, batch = BATCH + "_3", timeoutTicks = SPAWN_PROTECTION + 20)
    public static void bootsCancelFallDamageButKeepTheSound(GameTestHelper helper) {
        floor(helper);
        var p = live(helper);
        helper.runAfterDelay(SPAWN_PROTECTION, () -> {
            float full = p.getHealth();
            p.causeFallDamage(8, 1, p.damageSources().fall());
            helper.assertTrue(p.getHealth() < full, "Baseline: without the boots a fall hurts");
            p.setHealth(p.getMaxHealth()); p.invulnerableTime = 0;
            equip(p, EquipmentSlot.FEET);
            float before = p.getHealth();
            helper.assertFalse(p.causeFallDamage(300, 1, p.damageSources().fall()), "A 300-block fall must deal no damage");
            helper.assertTrue(p.getHealth() == before, "Health untouched after a huge fall");
            helper.assertTrue(KannodiPassives.fallSound(p, 300, 1) == p.getFallSounds().big(), "A big fall still plays the big landing sound");
            helper.assertTrue(KannodiPassives.fallSound(p, 5, 1) == p.getFallSounds().small(), "A small fall plays the small landing sound");
            helper.assertTrue(KannodiPassives.fallSound(p, 2, 1) == null, "A harmless hop plays no fall sound (as vanilla)");
            cleanup(p); helper.succeed();
        });
    }

    // 4, 5. Nails: only real damage from enemies charges, capped; manual release; 60 % to every enemy in range; 10 s cooldown.
    @GameTest(template = TEMPLATE, batch = BATCH + "_4", timeoutTicks = SPAWN_PROTECTION + 30)
    public static void nailsChargeReleaseAndCooldown(GameTestHelper helper) {
        floor(helper);
        var p = live(helper);
        equip(p, EquipmentSlot.LEGS);
        var attacker = zombie(helper, 4, 7, 500);
        var near = zombie(helper, 6, 4, 500);
        var far = zombie(helper, 4, 4, 500); far.moveTo(p.getX() + 8, p.getY(), p.getZ());
        Cow cow = EntityType.COW.create(helper.getLevel()); cow.moveTo(p.getX() - 2, p.getY(), p.getZ()); cow.setNoAi(true); helper.getLevel().addFreshEntity(cow);
        Wolf pet = EntityType.WOLF.create(helper.getLevel()); pet.moveTo(p.getX(), p.getY(), p.getZ() - 2); pet.setNoAi(true); pet.tame(p); helper.getLevel().addFreshEntity(pet);
        helper.runAfterDelay(SPAWN_PROTECTION, () -> {
            helper.assertTrue(KannodiPassives.charge(p) == 0, "Starts empty");
            p.hurt(p.damageSources().generic(), 4);
            helper.assertTrue(KannodiPassives.charge(p) == 0, "Damage without an enemy does not charge");
            p.invulnerableTime = 0;
            float before = p.getHealth();
            p.hurt(p.damageSources().mobAttack(attacker), 6);
            float taken = before - p.getHealth();
            helper.assertTrue(KannodiPassives.charge(p) > 0 && KannodiPassives.charge(p) >= taken - 1.0E-3,
                    "The whole hit charges the reserve, even what the armor absorbed: lost " + taken + ", charged " + KannodiPassives.charge(p));
            helper.assertFalse(KannodiPassives.releaseNails(p), "Cannot release before the reserve is full");
            KannodiPassives.addCharge(p, 1000);
            helper.assertTrue(KannodiPassives.charge(p) == KannodiBalance.NAILS_MAX_CHARGE && KannodiPassives.nailsReady(p), "The reserve caps at its maximum");
            p.setHealth(p.getMaxHealth());
            helper.assertTrue(KannodiPassives.releaseNails(p), "Full reserve: the release works");
            float expected = KannodiBalance.NAILS_MAX_CHARGE * .6F;
            helper.assertTrue(near(500 - near.getHealth(), expected, 1.0E-3), "Enemy in range takes 60 % of the reserve, took " + (500 - near.getHealth()));
            helper.assertTrue(near(500 - attacker.getHealth(), expected, 1.0E-3), "Every enemy in range is hit");
            helper.assertTrue(far.getHealth() == 500, "Enemies beyond the radius are untouched");
            helper.assertTrue(cow.getHealth() == cow.getMaxHealth() && pet.getHealth() == pet.getMaxHealth(), "Passive animals and pets are not enemies");
            helper.assertTrue(KannodiPassives.charge(p) == 0, "The reserve empties on release");
            helper.assertTrue(KannodiPassives.nailsCooldown(p) == KannodiBalance.NAILS_COOLDOWN_TICKS, "10 s cooldown starts on release");
            KannodiPassives.addCharge(p, 1000);
            helper.assertFalse(KannodiPassives.releaseNails(p), "No release during the cooldown, even when full again");
            helper.assertTrue(KannodiPassives.charge(p) == KannodiBalance.NAILS_MAX_CHARGE, "The reserve is kept while waiting");
            cleanup(p); attacker.discard(); near.discard(); far.discard(); cow.discard(); pet.discard(); helper.succeed();
        });
    }

    // 6, 7. Euforia: survives a lethal hit, buffs, protects, ends, respects its cooldown; /kill is not covered.
    @GameTest(template = TEMPLATE, batch = BATCH + "_5", timeoutTicks = SPAWN_PROTECTION + KannodiBalance.EUFORIA_TICKS + 40)
    public static void euforiaSavesBuffsEndsAndCoolsDown(GameTestHelper helper) {
        floor(helper);
        var p = live(helper);
        equip(p, EquipmentSlot.HEAD);
        var attacker = zombie(helper, 4, 7, 20);
        helper.runAfterDelay(SPAWN_PROTECTION, () -> {
            double attack = p.getAttributeValue(Attributes.ATTACK_DAMAGE);
            p.hurt(p.damageSources().mobAttack(attacker), 1000);
            helper.assertTrue(p.isAlive() && p.getHealth() == KannodiBalance.EUFORIA_SURVIVE_HEALTH, "A lethal hit leaves Kannodi alive at 2 hearts");
            helper.assertTrue(KannodiPassives.euforia(p), "EUFORIA starts");
            helper.assertTrue(near(p.getAttributeValue(Attributes.ATTACK_DAMAGE), attack * (1 + KannodiBalance.EUFORIA_DAMAGE_BONUS), 1.0E-4), "Attack damage +50 %");
            helper.assertTrue(near(KannodiPassives.critModifier(1.5F), 1.25F, 1.0E-4), "Critical bonus received is halved");
            helper.assertTrue(KannodiPassives.euforiaCooldown(p) == KannodiBalance.EUFORIA_COOLDOWN_TICKS, "180 s cooldown starts");
            p.invulnerableTime = 0;
            p.hurt(p.damageSources().mobAttack(attacker), 1000);
            helper.assertTrue(p.isAlive(), "No death while EUFORIA lasts");
            helper.runAfterDelay(KannodiBalance.EUFORIA_TICKS + 3, () -> {
                helper.assertFalse(KannodiPassives.euforia(p), "EUFORIA ends after 8 s");
                helper.assertTrue(near(p.getAttributeValue(Attributes.ATTACK_DAMAGE), attack, 1.0E-6), "The damage bonus is removed");
                helper.assertTrue(KannodiPassives.euforiaCooldown(p) > 0, "Still on cooldown");
                p.invulnerableTime = 0;
                p.hurt(p.damageSources().mobAttack(attacker), 1000);
                helper.assertTrue(p.isDeadOrDying(), "On cooldown, a lethal hit kills (no re-trigger)");
                CharacterAbilities.startCooldown(p, KannodiPassives.EUFORIA, 0);
                attacker.discard(); p.discard(); helper.succeed();
            });
        });
    }
    @GameTest(template = TEMPLATE, batch = BATCH + "_6", timeoutTicks = SPAWN_PROTECTION + 20)
    public static void euforiaIgnoresKillAndCleansOnHelmetRemoval(GameTestHelper helper) {
        floor(helper);
        var p = live(helper);
        equip(p, EquipmentSlot.HEAD);
        var attacker = zombie(helper, 4, 7, 20);
        helper.runAfterDelay(SPAWN_PROTECTION, () -> {
            double attack = p.getAttributeValue(Attributes.ATTACK_DAMAGE);
            p.hurt(p.damageSources().mobAttack(attacker), 1000);
            helper.assertTrue(KannodiPassives.euforia(p), "EUFORIA starts");
            p.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
            helper.runAfterDelay(2, () -> {
                helper.assertFalse(KannodiPassives.euforia(p), "Removing the helmet interrupts EUFORIA");
                helper.assertTrue(near(p.getAttributeValue(Attributes.ATTACK_DAMAGE), attack, 1.0E-6), "...and removes its modifier");
                equip(p, EquipmentSlot.HEAD);
                CharacterAbilities.startCooldown(p, KannodiPassives.EUFORIA, 0);
                p.kill();
                helper.assertTrue(p.isDeadOrDying() && !KannodiPassives.euforia(p), "/kill is not covered by EUFORIA");
                attacker.discard(); p.discard(); helper.succeed();
            });
        });
    }

    // Second special: reserved, nothing registered, nothing activates.
    @GameTest(template = TEMPLATE, batch = BATCH + "_7", timeoutTicks = 20)
    public static void secondSpecialIsReservedButEmpty(GameTestHelper helper) {
        var p = player(helper, 2, 2);
        equip(p, EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET);
        helper.assertTrue(CharacterAbilities.registered(CharacterAbilities.KANNODI, CharacterAbilities.Slot.PRIMARY), "Lactoblast is the primary special");
        helper.assertFalse(CharacterAbilities.registered(CharacterAbilities.KANNODI, CharacterAbilities.Slot.SECONDARY), "No secondary special until it is designed");
        helper.assertFalse(CharacterAbilities.activate(p, CharacterAbilities.KANNODI, CharacterAbilities.Slot.SECONDARY,
                new CharacterAbilities.Selection(0, false)), "Activating the empty slot does nothing");
        p.discard(); helper.succeed();
    }
}
