package net.smartgo.smartcraft.gametest;

import java.util.List;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.entity.AngelwdBomb;
import net.smartgo.smartcraft.entity.ModEntities;
import net.smartgo.smartcraft.entity.SmartCreeper;
import net.smartgo.smartcraft.item.ModItems;

/**
 * Guneitor (Netherite sword), AngelWD (walks up, throws bombs from range, his dropped bomb blows up when he dies) and
 * the rare character materials: DavidSleepo -> Nota Perfecta, Cownnodi -> Queso Blindado, AngelWD -> Pelota 100 FPS,
 * and all four (with the Malla Frog) in the mod's chests.
 */
@GameTestHolder(SmartCraft.MOD_ID)
@PrefixGameTestTemplate(false)
public final class SmartHostileGameTests {
    private static final String TEMPLATE = "test/ritual_empty", BATCH = "smart_hostiles";

    private static void floor(GameTestHelper helper) {
        for (int x = 0; x < 9; x++) for (int z = 0; z < 15; z++) {
            helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
            for (int y = 2; y < 7; y++) helper.setBlock(new BlockPos(x, y, z), Blocks.AIR);
        }
    }
    private static boolean floorIntact(GameTestHelper helper) {
        for (int x = 0; x < 9; x++) for (int z = 0; z < 15; z++)
            if (!helper.getBlockState(new BlockPos(x, 1, z)).is(Blocks.STONE)) return false;
        return true;
    }
    private static <T extends Mob> T still(T mob) {
        mob.setNoAi(true); mob.setPersistenceRequired();
        mob.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 20 * 60, 0, false, false));
        return mob;
    }

    // 1. Guneitor always spawns with a Netherite sword, which it rarely drops.
    @GameTest(template = TEMPLATE, batch = BATCH + "_1", timeoutTicks = 40)
    public static void guneitorCarriesANetheriteSword(GameTestHelper helper) {
        floor(helper);
        var level = helper.getLevel();
        Mob guneitor = ModEntities.SMART_ZOMBIE.get().create(level);
        var pos = helper.absolutePos(new BlockPos(4, 2, 4));
        guneitor.moveTo(pos.getX() + .5, pos.getY(), pos.getZ() + .5, 0, 0);
        guneitor.finalizeSpawn(level, level.getCurrentDifficultyAt(pos), MobSpawnType.NATURAL, null, null);
        helper.assertTrue(guneitor.getMainHandItem().is(Items.NETHERITE_SWORD), "Guneitor holds a Netherite sword: " + guneitor.getMainHandItem());
        helper.succeed();
    }

    // 2. Rare drops: each character material comes from its mob, only killed by a player, and seldom.
    @GameTest(template = TEMPLATE, batch = BATCH + "_2", timeoutTicks = 40)
    public static void charactersMaterialsAreRareMobDrops(GameTestHelper helper) {
        var level = helper.getLevel();
        Player killer = helper.makeMockPlayer();
        record Drop(EntityType<?> type, Item item) {}
        for (Drop d : List.of(new Drop(ModEntities.SMART_SKELETON.get(), ModItems.NOTA_PERFECTA.get()),
                new Drop(ModEntities.COWNNODI.get(), ModItems.QUESO_BLINDADO.get()),
                new Drop(ModEntities.SMART_CREEPER.get(), ModItems.PELOTA_100FPS.get()))) {
            var mob = (Mob)d.type().create(level);
            var pos = helper.absolutePos(new BlockPos(4, 2, 4));
            mob.moveTo(pos.getX() + .5, pos.getY(), pos.getZ() + .5, 0, 0);
            LootTable table = level.getServer().getLootData().getLootTable(mob.getLootTable());
            helper.assertTrue(table != LootTable.EMPTY, "Loot table loads: " + mob.getLootTable());
            Supplier<LootParams> byPlayer = () -> new LootParams.Builder(level).withParameter(LootContextParams.THIS_ENTITY, mob)
                    .withParameter(LootContextParams.ORIGIN, mob.position())
                    .withParameter(LootContextParams.DAMAGE_SOURCE, level.damageSources().playerAttack(killer))
                    .withOptionalParameter(LootContextParams.KILLER_ENTITY, killer).withOptionalParameter(LootContextParams.DIRECT_KILLER_ENTITY, killer)
                    .withParameter(LootContextParams.LAST_DAMAGE_PLAYER, killer).create(LootContextParamSets.ENTITY);
            int rolls = 4000, hits = 0;
            for (int i = 0; i < rolls; i++) for (ItemStack s : table.getRandomItems(byPlayer.get())) if (s.is(d.item())) hits++;
            double rate = hits / (double)rolls;
            helper.assertTrue(rate > .01 && rate < .05, d.item() + " drops rarely from " + mob.getType() + ": " + rate);
            // Not killed by a player: never.
            LootParams natural = new LootParams.Builder(level).withParameter(LootContextParams.THIS_ENTITY, mob)
                    .withParameter(LootContextParams.ORIGIN, mob.position())
                    .withParameter(LootContextParams.DAMAGE_SOURCE, level.damageSources().magic()).create(LootContextParamSets.ENTITY);
            for (int i = 0; i < 500; i++) for (ItemStack s : table.getRandomItems(natural))
                helper.assertFalse(s.is(d.item()), d.item() + " needs a player kill");
            // AngelWD drops his bombs (no gunpowder): about one per kill.
            if (mob instanceof SmartCreeper) {
                int bombs = 0;
                for (int i = 0; i < 500; i++) for (ItemStack s : table.getRandomItems(natural)) {
                    helper.assertFalse(s.is(Items.GUNPOWDER), "AngelWD drops bombs, not gunpowder");
                    if (s.is(ModItems.BOMBA_ANGELWD.get())) bombs += s.getCount();
                }
                helper.assertTrue(bombs > 300 && bombs < 700, "About one bomb per kill: " + bombs + " in 500");
            }
        }
        helper.succeed();
    }

    // 3. Chests: every character material, rarely (more often in the better chests).
    @GameTest(template = TEMPLATE, batch = BATCH + "_3", timeoutTicks = 40)
    public static void charactersMaterialsAreRareChestLoot(GameTestHelper helper) {
        var level = helper.getLevel();
        var materials = List.of(ModItems.MALLA_FROG.get(), ModItems.QUESO_BLINDADO.get(), ModItems.PELOTA_100FPS.get(), ModItems.NOTA_PERFECTA.get());
        double previous = 0;
        for (String chest : List.of("fractured_tower_common", "fractured_tower_improved", "fractured_tower_reward")) {
            LootTable table = level.getServer().getLootData().getLootTable(ResourceLocation.fromNamespaceAndPath(SmartCraft.MOD_ID, "chests/" + chest));
            helper.assertTrue(table != LootTable.EMPTY, "Chest table loads: " + chest);
            int rolls = 6000;
            int[] found = new int[materials.size()];
            LootParams params = new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(helper.absolutePos(BlockPos.ZERO)))
                    .create(LootContextParamSets.CHEST);
            for (int i = 0; i < rolls; i++) for (ItemStack s : table.getRandomItems(params))
                for (int m = 0; m < found.length; m++) if (s.is(materials.get(m))) found[m]++;
            int total = 0;
            for (int m = 0; m < found.length; m++) { helper.assertTrue(found[m] > 0, materials.get(m) + " can be found in " + chest); total += found[m]; }
            double rate = total / (double)rolls;
            helper.assertTrue(rate < .12 && rate > previous, chest + ": rare, and more often in better chests: " + rate);
            previous = rate;
        }
        // The Sapofuerte's own tables: all load and can hold every material; deeper floors more often.
        String[] all = {"piso_1", "piso_1_tesoro", "piso_2", "piso_2_tesoro", "piso_3", "piso_3_tesoro", "piso_4", "piso_4_tesoro", "gran_premio", "trono"};
        java.util.Map<String, Double> rates = new java.util.HashMap<>();
        for (String chest : all) {
            LootTable table = level.getServer().getLootData().getLootTable(ResourceLocation.fromNamespaceAndPath(SmartCraft.MOD_ID, "chests/sapofuerte/" + chest));
            helper.assertTrue(table != LootTable.EMPTY, "Sapofuerte table loads: " + chest);
            int rolls = 10000, total = 0;
            int[] found = new int[materials.size()];
            LootParams params = new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(helper.absolutePos(BlockPos.ZERO)))
                    .create(LootContextParamSets.CHEST);
            for (int i = 0; i < rolls; i++) {
                var items = table.getRandomItems(params);
                helper.assertTrue(items.size() >= 4, chest + " is never a near-empty chest: " + items.size());
                for (ItemStack s : items) for (int m = 0; m < found.length; m++) if (s.is(materials.get(m))) found[m]++;
            }
            for (int m = 0; m < found.length; m++) { helper.assertTrue(found[m] > 0, materials.get(m) + " can be found in " + chest); total += found[m]; }
            double rate = total / (double) rolls;
            helper.assertTrue(rate < .15, chest + ": still rare: " + rate);
            rates.put(chest, rate);
        }
        String[] deeper = {"piso_1", "piso_2", "piso_3", "piso_4", "piso_4_tesoro", "trono"};
        for (int i = 1; i < deeper.length; i++)
            helper.assertTrue(rates.get(deeper[i]) > rates.get(deeper[i - 1]), deeper[i] + " beats " + deeper[i - 1] + ": " + rates);
        helper.succeed();
    }

    // 4. AngelWD stops within range and throws a bomb; it explodes on its target without breaking blocks.
    @GameTest(template = TEMPLATE, batch = BATCH + "_4", timeoutTicks = 140)
    public static void angelwdThrowsBombsFromRange(GameTestHelper helper) {
        floor(helper);
        var angel = helper.spawn(ModEntities.SMART_CREEPER.get(), new BlockPos(4, 2, 2));
        angel.setPersistenceRequired();
        Zombie target = still(helper.spawn(EntityType.ZOMBIE, new BlockPos(4, 2, 10)));
        target.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(100);
        target.setHealth(100);
        helper.runAfterDelay(2, () -> angel.setTarget(target));
        helper.runAfterDelay(100, () -> {
            helper.assertTrue(target.getHealth() < 100, "His bomb hit the target: " + target.getHealth());
            helper.assertTrue(angel.distanceTo(target) > 3, "He threw from range: " + angel.distanceTo(target));
            helper.assertTrue(angel.getHealth() == angel.getMaxHealth(), "Never caught in his own blast");
            helper.assertTrue(floorIntact(helper), "His bombs break no blocks");
            angel.discard(); target.discard();
            helper.succeed();
        });
    }

    // 5. A bomb thrown by anyone explodes where it lands: it hurts what is around, breaks nothing, and is gone.
    @GameTest(template = TEMPLATE, batch = BATCH + "_5", timeoutTicks = 60)
    public static void thrownBombExplodesOnImpact(GameTestHelper helper) {
        floor(helper);
        Pig pig = still(helper.spawn(EntityType.PIG, new BlockPos(4, 2, 6)));
        var bomb = new AngelwdBomb(ModEntities.ANGELWD_BOMB.get(), helper.getLevel());
        var at = helper.absolutePos(new BlockPos(4, 5, 7));
        bomb.setPos(at.getX() + .5, at.getY(), at.getZ() + .5);
        bomb.setDeltaMovement(0, -.6, 0);
        helper.getLevel().addFreshEntity(bomb);
        helper.runAfterDelay(30, () -> {
            helper.assertTrue(bomb.isRemoved(), "The bomb is spent");
            helper.assertTrue(pig.getHealth() < pig.getMaxHealth(), "The blast hurt the pig beside it: " + pig.getHealth());
            helper.assertTrue(floorIntact(helper), "No block broken");
            pig.discard();
            helper.succeed();
        });
    }

    // 6. AngelWD dies: his bomb falls and blows up DEATH_FUSE ticks later, hurting everyone around alike; then he is gone.
    @GameTest(template = TEMPLATE, batch = BATCH + "_6", timeoutTicks = 100)
    public static void angelwdDeathBombHurtsEveryone(GameTestHelper helper) {
        floor(helper);
        var angel = helper.spawn(ModEntities.SMART_CREEPER.get(), new BlockPos(4, 2, 7));
        angel.setNoAi(true);
        Pig pig = still(helper.spawn(EntityType.PIG, new BlockPos(2, 2, 7)));
        Zombie zombie = still(helper.spawn(EntityType.ZOMBIE, new BlockPos(6, 2, 7)));
        var other = still(helper.spawn(ModEntities.SMART_CREEPER.get(), new BlockPos(4, 2, 9)));
        helper.runAfterDelay(2, () -> angel.hurt(helper.getLevel().damageSources().magic(), 1000));
        helper.runAfterDelay(2 + SmartCreeper.DEATH_FUSE - 3, () -> {
            helper.assertTrue(angel.isDeadOrDying() && !angel.isRemoved(), "Dying, the bomb still falling");
            helper.assertTrue(pig.getHealth() == pig.getMaxHealth() && zombie.getHealth() == zombie.getMaxHealth(), "Nothing hurt before the blast");
        });
        helper.runAfterDelay(2 + SmartCreeper.DEATH_FUSE + 3, () -> {
            helper.assertTrue(pig.getHealth() < pig.getMaxHealth(), "The blast hurt the pig: " + pig.getHealth());
            helper.assertTrue(zombie.getHealth() < zombie.getMaxHealth(), "The blast hurt the zombie: " + zombie.getHealth());
            helper.assertTrue(other.getHealth() < other.getMaxHealth() || other.isDeadOrDying(), "The blast hurt another AngelWD too");
            helper.assertTrue(floorIntact(helper), "No block broken");
        });
        helper.runAfterDelay(2 + SmartCreeper.DEATH_TICKS + 3, () -> {
            helper.assertTrue(angel.isRemoved(), "Gone once the death animation ends");
            pig.discard(); zombie.discard(); other.discard();
            helper.succeed();
        });
    }
}
