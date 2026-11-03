package net.smartgo.smartcraft.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.entity.Cownnodi;
import net.smartgo.smartcraft.entity.ModEntities;

@GameTestHolder(SmartCraft.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CownnodiGameTests {
    private static Cownnodi cow(GameTestHelper helper, int x) {
        for (int dx = 0; dx < 15; dx++) {
            for (int dz = 0; dz < 15; dz++) { helper.setBlock(new BlockPos(dx, 0, dz), Blocks.STONE); }
        }
        var cow = ModEntities.COWNNODI.get().create(helper.getLevel());
        var pos = helper.absolutePos(new BlockPos(x, 1, 7));
        cow.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, -90, 0);
        helper.getLevel().addFreshEntity(cow);
        return cow;
    }
    @GameTest(template = "test/ritual_empty", batch = "cownnodi", timeoutTicks = 30)
    public static void wheatStartsDanceAndBreedsMiniCownnodi(GameTestHelper helper) {
        var first = cow(helper, 4); var second = cow(helper, 9);
        var player = helper.makeMockSurvivalPlayer();
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.WHEAT, 2));
        first.mobInteract(player, InteractionHand.MAIN_HAND);
        second.mobInteract(player, InteractionHand.MAIN_HAND);
        helper.assertTrue(player.getMainHandItem().isEmpty(), "Feeding must consume exactly one wheat per cow");
        helper.assertTrue(first.isDancing() && second.isDancing(), "Both cows must dance after eating wheat");
        helper.assertTrue(first.isInLove() && second.isInLove(), "Dancing must preserve normal wheat breeding");
        first.spawnChildFromBreeding(helper.getLevel(), second);
        var babies = helper.getLevel().getEntitiesOfClass(Cownnodi.class, first.getBoundingBox().inflate(8), Cownnodi::isBaby);
        helper.assertTrue(babies.size() == 1 && babies.get(0).getType() == ModEntities.COWNNODI.get(), "Breeding must create a mini Cownnodi, not a vanilla calf");
        first.discard(); second.discard(); babies.forEach(Cownnodi::discard);
        helper.succeed();
    }
    @GameTest(template = "test/ritual_empty", batch = "cownnodi", timeoutTicks = 30)
    public static void adultDropsExactlyTwoGoldenApples(GameTestHelper helper) {
        var cow = cow(helper, 7);
        var pos = cow.position();
        var player = helper.makeMockSurvivalPlayer();
        cow.hurt(helper.getLevel().damageSources().playerAttack(player), 100);
        var drops = helper.getLevel().getEntitiesOfClass(ItemEntity.class, new net.minecraft.world.phys.AABB(pos, pos).inflate(3));
        int apples = drops.stream().filter(item -> item.getItem().is(Items.GOLDEN_APPLE)).mapToInt(item -> item.getItem().getCount()).sum();
        helper.assertTrue(apples == 2, "Cownnodi must drop exactly two golden apples");
        helper.assertTrue(drops.stream().noneMatch(item -> item.getItem().is(Items.BEEF) || item.getItem().is(Items.LEATHER)), "Custom loot must replace vanilla cow loot");
        drops.forEach(ItemEntity::discard); cow.discard();
        helper.succeed();
    }
    @GameTest(template = "test/ritual_empty", batch = "cownnodi", timeoutTicks = 110)
    public static void shortDanceEndsWithoutLosingBreedingState(GameTestHelper helper) {
        var cow = cow(helper, 7);
        var player = helper.makeMockSurvivalPlayer();
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.WHEAT));
        cow.mobInteract(player, InteractionHand.MAIN_HAND);
        helper.runAfterDelay(45, () -> helper.assertTrue(cow.isDancing(), "Dance must continue smoothly into its second cycle"));
        helper.runAfterDelay(90, () -> {
            helper.assertTrue(!cow.isDancing(), "Short dance must release the cow after four seconds");
            helper.assertTrue(cow.isInLove(), "Ending the dance must not cancel wheat breeding");
            cow.discard(); helper.succeed();
        });
    }
    @GameTest(template = "test/ritual_empty", batch = "cownnodi", timeoutTicks = 80)
    public static void hitTriggersWindupThenRam(GameTestHelper helper) {
        var cow = cow(helper, 3);
        var player = helper.makeMockSurvivalPlayer();
        player.setPos(cow.getX() + 5, cow.getY(), cow.getZ());
        float health = player.getHealth();
        cow.hurt(helper.getLevel().damageSources().playerAttack(player), 1);
        helper.runAfterDelay(8, () -> helper.assertTrue(cow.ramPhase() == 1, "Hit cow must visibly prepare a ram"));
        helper.runAfterDelay(45, () -> {
            helper.assertTrue(player.getHealth() < health, "Ram must damage its attacker");
            helper.assertTrue(player.getDeltaMovement().horizontalDistanceSqr() > 0.1, "Ram must knock the attacker backwards");
            cow.discard(); helper.succeed();
        });
    }
}
