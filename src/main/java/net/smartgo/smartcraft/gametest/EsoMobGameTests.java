package net.smartgo.smartcraft.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.entity.ModEntities;

@GameTestHolder(SmartCraft.MOD_ID)
@PrefixGameTestTemplate(false)
public final class EsoMobGameTests {
    @GameTest(template = "test/empty", timeoutTicks = 40)
    public static void esoMobsSpawnEatAndSurviveAHit(GameTestHelper helper) {
        var sheep = helper.spawn(ModEntities.ESOCRISTIAN.get(), new BlockPos(1, 2, 1));
        var hamster = helper.spawn(ModEntities.ESOCHEEMS.get(), new BlockPos(3, 2, 1));
        helper.assertTrue(sheep.getBbHeight() > 1.7F && sheep.getBbHeight() < 1.9F, "Esocristian must be about Steve's height");
        helper.assertTrue(hamster.getBbHeight() > 1.2F && hamster.getBbHeight() < 1.3F, "Esocheems must be about 1.25 blocks tall");
        Player player = helper.makeMockPlayer();
        player.setPos(helper.absoluteVec(new net.minecraft.world.phys.Vec3(2, 2, 2)));
        sheep.hurt(helper.getLevel().damageSources().playerAttack(player), 3);
        hamster.hurt(helper.getLevel().damageSources().playerAttack(player), 2);
        helper.assertTrue(sheep.isAlive() && sheep.getHealth() < sheep.getMaxHealth(), "Esocristian must take a hit and survive it");
        helper.assertTrue(hamster.isAlive() && hamster.getHealth() < hamster.getMaxHealth(), "Esocheems must take a hit and survive it");
        float sheepBefore = sheep.getHealth(), hamsterBefore = hamster.getHealth();
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.WHEAT, 2));
        sheep.mobInteract(player, InteractionHand.MAIN_HAND);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.WHEAT_SEEDS, 2));
        hamster.mobInteract(player, InteractionHand.MAIN_HAND);
        helper.assertTrue(sheep.getHealth() > sheepBefore && hamster.getHealth() > hamsterBefore, "Feeding must heal both mobs");
        helper.assertTrue(player.getMainHandItem().getCount() == 1 || player.getAbilities().instabuild, "Feeding consumes one item");
        sheep.discard(); hamster.discard();
        helper.succeed();
    }
}
