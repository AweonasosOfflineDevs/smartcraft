package net.smartgo.smartcraft.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.smartgo.smartcraft.entity.Esocheems;
import net.smartgo.smartcraft.entity.ModEntities;
import net.smartgo.smartcraft.item.ModItems;
import net.smartgo.smartcraft.worldgen.SmartIslandEnergy;

/** TenkSit loot, the Esocheems eating what it is thrown, and the island rays stopping at the first block. */
@GameTestHolder("smartcraft_mobs")
@PrefixGameTestTemplate(false)
public final class SmartMobGameTests {
    /** Malla de Frog is a rare drop: only when a player kills it, 2.5% (+1% per Looting level). */
    @GameTest(template = "test/ritual_empty", timeoutTicks = 100)
    public static void tenksitRarelyDropsMallaDeFrog(GameTestHelper helper) {
        var level = helper.getLevel();
        var tenksit = helper.spawn(ModEntities.TENKSIT.get(), new BlockPos(2, 2, 2));
        var player = net.minecraftforge.common.util.FakePlayerFactory.getMinecraft(level);
        var table = level.getServer().getLootData().getLootTable(tenksit.getLootTable());
        int rolls = 4000;
        int byPlayer = 0;
        int byNobody = 0;
        for (int i = 0; i < rolls; i++) {
            var killed = new net.minecraft.world.level.storage.loot.LootParams.Builder(level)
                    .withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.THIS_ENTITY, tenksit)
                    .withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.ORIGIN, tenksit.position())
                    .withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.DAMAGE_SOURCE, level.damageSources().playerAttack(player))
                    .withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.KILLER_ENTITY, player)
                    .withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.LAST_DAMAGE_PLAYER, player)
                    .create(net.minecraft.world.level.storage.loot.parameters.LootContextParamSets.ENTITY);
            byPlayer += table.getRandomItems(killed).stream().filter(s -> s.is(ModItems.MALLA_FROG.get())).mapToInt(ItemStack::getCount).sum();
            var died = new net.minecraft.world.level.storage.loot.LootParams.Builder(level)
                    .withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.THIS_ENTITY, tenksit)
                    .withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.ORIGIN, tenksit.position())
                    .withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.DAMAGE_SOURCE, level.damageSources().generic())
                    .create(net.minecraft.world.level.storage.loot.parameters.LootContextParamSets.ENTITY);
            byNobody += table.getRandomItems(died).size();
        }
        tenksit.discard();
        // expected ~100 of 4000 (2.5%); a wide band so chance never fails the test
        helper.assertTrue(byPlayer >= 50 && byPlayer <= 170, "player kills dropped " + byPlayer + " Malla de Frog in " + rolls);
        helper.assertTrue(byNobody == 0, "deaths without a player dropped " + byNobody + " items");
        helper.succeed();
    }

    @GameTest(template = "test/ritual_empty", timeoutTicks = 400)
    public static void esocheemsEatsWhatPlayersThrow(GameTestHelper helper) {
        var cheems = helper.spawn(ModEntities.ESOCHEEMS.get(), new BlockPos(1, 2, 1));
        var at = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(4, 2, 4)));
        var item = new ItemEntity(helper.getLevel(), at.x, at.y, at.z, new ItemStack(Items.DIAMOND));
        item.setThrower(java.util.UUID.randomUUID()); // as when a player drops it
        helper.getLevel().addFreshEntity(item);
        boolean[] held = {false};
        helper.onEachTick(() -> { if (!cheems.held().isEmpty()) held[0] = true; });
        helper.succeedWhen(() -> {
            helper.assertTrue(held[0], "The Esocheems never picked the item up");
            helper.assertTrue(!item.isAlive(), "The thrown item is still on the ground");
            helper.assertTrue(cheems.held().isEmpty(), "Still chewing");
            helper.assertItemEntityNotPresent(Items.DIAMOND, new BlockPos(1, 2, 1), 8);
        });
    }

    /** The ray goes through blocks without collision and stops one block into the first solid one. */
    @GameTest(template = "test/ritual_empty", timeoutTicks = 40)
    public static void islandRayStopsOneBlockIntoTheFirstBlock(GameTestHelper helper) {
        var emitter = helper.absolutePos(new BlockPos(2, 12, 2));
        var ray = new SmartIslandEnergy.Ray(new Vec3(0.5, -0.03, 0.5), 72, 1, 2.5F, 0, -1, -1);
        helper.setBlock(new BlockPos(2, 8, 2), Blocks.COBWEB);
        helper.setBlock(new BlockPos(2, 5, 2), Blocks.STONE);
        float length = SmartIslandEnergy.reach(helper.getLevel(), emitter, ray);
        // The top of the stone is 5.97 blocks below the origin; one block further is 6.97.
        helper.assertTrue(Math.abs(length - 6.97F) < 1.0E-3F, "Ray length " + length + ", expected 6.97");
        helper.setBlock(new BlockPos(2, 5, 2), Blocks.WATER);
        helper.assertTrue(Math.abs(SmartIslandEnergy.reach(helper.getLevel(), emitter, ray) - 6.97F) < 1.0E-3F, "Fluids stop the ray too");
        helper.succeed();
    }

    /** Alanreyes wins the struggle: the player faints (blind, dizzy, slowed), loses one stack, and it ends up in a chest. */
    @GameTest(template = "test/ritual_empty", timeoutTicks = 40)
    public static void alanreyesFaintStealsAndHidesInAChest(GameTestHelper helper) {
        var chestPos = new BlockPos(1, 2, 1);
        helper.setBlock(chestPos, Blocks.CHEST);
        var player = net.minecraftforge.common.util.FakePlayerFactory.getMinecraft(helper.getLevel());
        var at = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(3, 2, 3)));
        player.moveTo(at.x, at.y, at.z, 0, 0);
        player.getInventory().clearContent();
        player.getInventory().setItem(4, new ItemStack(Items.EMERALD, 7));
        var alan = helper.spawn(ModEntities.ALANREYES.get(), new BlockPos(3, 2, 4));
        alan.faint(player);
        helper.assertTrue(player.hasEffect(net.minecraft.world.effect.MobEffects.BLINDNESS), "Not blinded");
        helper.assertTrue(player.hasEffect(net.minecraft.world.effect.MobEffects.CONFUSION), "Not dizzy");
        helper.assertTrue(player.hasEffect(net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN), "Not slowed");
        helper.assertTrue(player.getInventory().countItem(Items.EMERALD) == 0, "The emeralds were not stolen");
        helper.assertTrue(alan.mode() == net.smartgo.smartcraft.entity.Alanreyes.Mode.FLEE, "He should run after the theft");
        alan.vanish();
        var chest = (net.minecraft.world.level.block.entity.ChestBlockEntity) helper.getBlockEntity(chestPos);
        int found = 0;
        for (int i = 0; i < chest.getContainerSize(); i++) if (chest.getItem(i).is(Items.EMERALD)) found += chest.getItem(i).getCount();
        helper.assertTrue(found == 7, "The stolen stack is not in the chest: " + found);
        helper.succeed();
    }

    /** He fights like a player: sword damage, half again on a critical hit, and the sword's cooldown between blows. */
    @GameTest(template = "test/ritual_empty", timeoutTicks = 40)
    public static void alanreyesSwordCritLikeAPlayer(GameTestHelper helper) {
        var alan = helper.spawn(ModEntities.ALANREYES.get(), new BlockPos(1, 2, 1));
        alan.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, new ItemStack(Items.DIAMOND_SWORD));
        var pig = helper.spawn(net.minecraft.world.entity.EntityType.PIG, new BlockPos(3, 2, 1));
        helper.runAfterDelay(1, () -> {
            float before = pig.getHealth();
            alan.strike(pig, true);
            float dealt = before - pig.getHealth();
            // Diamond sword: 1 + 6 = 7, critical x1.5 = 10.5 (the pig has 10 health: it dies).
            helper.assertTrue(dealt >= 9.9F, "A critical sword hit should deal 10.5, dealt " + dealt);
            helper.assertTrue(alan.attackCooldown() == 13, "Sword cooldown should be 13 ticks, is " + alan.attackCooldown());
            helper.succeed();
        });
    }
}
