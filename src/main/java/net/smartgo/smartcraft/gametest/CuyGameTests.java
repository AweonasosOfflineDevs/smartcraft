package net.smartgo.smartcraft.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.entity.Cuy;
import net.smartgo.smartcraft.entity.ModEntities;
import net.smartgo.smartcraft.item.ModItems;

/** The cuy: taming with seeds, sitting, petting, variants (saved and inherited), meat. */
@GameTestHolder(SmartCraft.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CuyGameTests {
    private static Cuy cuy(GameTestHelper helper, int x) {
        for (int dx = 0; dx < 15; dx++) for (int dz = 0; dz < 15; dz++) helper.setBlock(new BlockPos(dx, 0, dz), Blocks.GRASS_BLOCK);
        var cuy = ModEntities.CUY.get().create(helper.getLevel());
        var pos = helper.absolutePos(new BlockPos(x, 1, 7));
        cuy.moveTo(pos.getX() + .5, pos.getY(), pos.getZ() + .5, 0, 0);
        helper.getLevel().addFreshEntity(cuy);
        return cuy;
    }

    // Seeds tame it (one in three), any seeds; then it sits and stands on command and enjoys being petted.
    @GameTest(template = "test/ritual_empty", batch = "cuy", timeoutTicks = 40)
    public static void seedsTameItThenItSitsAndIsPetted(GameTestHelper helper) {
        var cuy = cuy(helper, 7);
        var player = helper.makeMockSurvivalPlayer();
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BEETROOT_SEEDS, 64));
        int fed = 0;
        while (!cuy.isTame() && fed < 60) { cuy.mobInteract(player, InteractionHand.MAIN_HAND); fed++; }
        helper.assertTrue(cuy.isTame() && player.getUUID().equals(cuy.getOwnerUUID()), "Tamed with seeds after " + fed);
        helper.assertTrue(player.getMainHandItem().getCount() == 64 - fed, "One seed per try");
        helper.assertTrue(cuy.action() == Cuy.Action.POPCORN, "Happy popcorn when tamed");

        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        cuy.mobInteract(player, InteractionHand.MAIN_HAND);
        helper.assertTrue(cuy.isOrderedToSit(), "Empty hand: sits");
        cuy.mobInteract(player, InteractionHand.MAIN_HAND);
        helper.assertFalse(cuy.isOrderedToSit(), "Again: stands up");
        player.setShiftKeyDown(true);
        cuy.startAction(Cuy.Action.NONE);
        cuy.mobInteract(player, InteractionHand.MAIN_HAND);
        helper.assertFalse(cuy.isOrderedToSit(), "Petting does not make it sit");
        helper.assertTrue(cuy.action() == Cuy.Action.POPCORN, "Petted: popcorn");
        cuy.discard();
        helper.succeed();
    }

    // Variants: saved with the cuy, passed on to the babies; breeding with seeds.
    @GameTest(template = "test/ritual_empty", batch = "cuy", timeoutTicks = 40)
    public static void variantsAreSavedAndInherited(GameTestHelper helper) {
        var a = cuy(helper, 4); var b = cuy(helper, 10);
        a.setVariant(Cuy.Variant.DORADO); b.setVariant(Cuy.Variant.DORADO);
        CompoundTag tag = new CompoundTag();
        a.saveWithoutId(tag);
        var copy = ModEntities.CUY.get().create(helper.getLevel());
        copy.load(tag);
        helper.assertTrue(copy.variant() == Cuy.Variant.DORADO, "Variant saved: " + copy.variant());
        helper.assertTrue(a.isFood(new ItemStack(Items.WHEAT_SEEDS)) && a.isFood(new ItemStack(Items.MELON_SEEDS)) && !a.isFood(new ItemStack(Items.WHEAT)), "Seeds are its food");
        a.spawnChildFromBreeding(helper.getLevel(), b);
        var babies = helper.getLevel().getEntitiesOfClass(Cuy.class, a.getBoundingBox().inflate(8), Cuy::isBaby);
        helper.assertTrue(babies.size() == 1 && babies.get(0).variant() == Cuy.Variant.DORADO, "A baby cuy with its parents' coat");
        a.discard(); b.discard(); babies.forEach(Cuy::discard);
        helper.succeed();
    }

    // Killed: cuy meat (cooked if it was on fire).
    @GameTest(template = "test/ritual_empty", batch = "cuy", timeoutTicks = 40)
    public static void dropsCuyMeat(GameTestHelper helper) {
        var cuy = cuy(helper, 7);
        var pos = cuy.position();
        var player = helper.makeMockSurvivalPlayer();
        cuy.hurt(helper.getLevel().damageSources().playerAttack(player), 100);
        var drops = helper.getLevel().getEntitiesOfClass(ItemEntity.class, new net.minecraft.world.phys.AABB(pos, pos).inflate(3));
        int meat = drops.stream().filter(i -> i.getItem().is(ModItems.CUY_MEAT.get())).mapToInt(i -> i.getItem().getCount()).sum();
        helper.assertTrue(meat >= 1 && meat <= 3, "Drops cuy meat: " + meat);
        drops.forEach(ItemEntity::discard);
        helper.succeed();
    }
}
