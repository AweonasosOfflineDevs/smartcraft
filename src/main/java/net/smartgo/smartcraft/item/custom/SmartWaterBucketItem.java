package net.smartgo.smartcraft.item.custom;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.smartgo.smartcraft.fluid.ModFluids;

/** Bypass vanilla's unconditional water-tag evaporation in ultra-warm dimensions. */
public final class SmartWaterBucketItem extends BucketItem {
    public SmartWaterBucketItem() {
        super(ModFluids.SMART_WATER, new Properties().stacksTo(1).craftRemainder(Items.BUCKET));
    }

    @Override public boolean emptyContents(Player player, Level level, BlockPos pos, BlockHitResult hit, ItemStack container) {
        if (!level.dimensionType().ultraWarm()) { return super.emptyContents(player, level, pos, hit, container); }
        var state = level.getBlockState(pos);
        if (!state.isAir() && !state.canBeReplaced(ModFluids.SMART_WATER.get())) {
            return hit != null && emptyContents(player, level, hit.getBlockPos().relative(hit.getDirection()), null, container);
        }
        if (level.isOutsideBuildHeight(pos) || !level.getWorldBorder().isWithinBounds(pos)) { return false; }
        if (player != null && !level.mayInteract(player, pos)) { return false; }
        if (!level.isClientSide() && !state.isAir() && !state.liquid()) { level.destroyBlock(pos, true); }
        if (!level.setBlock(pos, ModFluids.SMART_WATER.get().defaultFluidState().createLegacyBlock(), 11)) { return false; }
        playEmptySound(player, level, pos);
        return true;
    }
}
