package net.smartgo.smartcraft.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.entity.ModEntities;
import net.smartgo.smartcraft.entity.SmartSkeleton;
import net.smartgo.smartcraft.item.ModItems;
import net.smartgo.smartcraft.item.custom.CuyChactadoItem;

/** Taming DavidSleepo (Hueso Sleepo + his cap), the tame one's health, death and loyalty, sitting; the cuy chactado plate. */
@GameTestHolder(SmartCraft.MOD_ID)
@PrefixGameTestTemplate(false)
public final class DavidSleepoTamingGameTests {
    private static SmartSkeleton sleepo(GameTestHelper helper, int x) {
        for (int dx = 0; dx < 15; dx++) for (int dz = 0; dz < 15; dz++) helper.setBlock(new BlockPos(dx, 0, dz), Blocks.STONE);
        var s = ModEntities.SMART_SKELETON.get().create(helper.getLevel());
        var pos = helper.absolutePos(new BlockPos(x, 1, 7));
        s.moveTo(pos.getX() + .5, pos.getY(), pos.getZ() + .5, 0, 0);
        s.finalizeSpawn(helper.getLevel(), helper.getLevel().getCurrentDifficultyAt(pos), MobSpawnType.SPAWNER, null, null);
        s.setPersistenceRequired();
        helper.getLevel().addFreshEntity(s);
        return s;
    }

    // The bone alone does nothing; with his cap on, the bone tames him (and is used up). Saved with the owner.
    @GameTest(template = "test/ritual_empty", batch = "david_sleepo", timeoutTicks = 40)
    public static void boneAndCapTameHim(GameTestHelper helper) {
        var s = sleepo(helper, 7);
        var player = helper.makeMockSurvivalPlayer();
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.HUESO_SLEEPO.get(), 2));
        s.interact(player, InteractionHand.MAIN_HAND);
        helper.assertFalse(s.isTamed(), "Without his cap the bone does nothing");
        helper.assertTrue(player.getMainHandItem().getCount() == 2, "Bone kept");
        player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(ModItems.GORRA_SLEEPO.get()));
        s.interact(player, InteractionHand.MAIN_HAND);
        helper.assertTrue(s.isTamed() && s.isOwnedBy(player), "Tamed with the cap on");
        helper.assertTrue(player.getMainHandItem().getCount() == 1, "One bone used");
        helper.assertTrue(player.getItemBySlot(EquipmentSlot.HEAD).isEmpty(), "The cap he wore is taken");
        helper.assertTrue(s.getMaxHealth() == 100 && s.getHealth() == 100, "An iron golem's health: " + s.getMaxHealth());
        helper.assertTrue(s.getTarget() == null, "Stops fighting");

        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        s.interact(player, InteractionHand.MAIN_HAND);
        helper.assertTrue(s.isStaying(), "Right click: sits");
        var zombie = EntityType.ZOMBIE.create(helper.getLevel());
        s.setTarget(zombie);
        helper.assertTrue(!s.canAttack(zombie), "Seated he picks no fight");
        CompoundTag tag = new CompoundTag();
        s.saveWithoutId(tag);
        var copy = ModEntities.SMART_SKELETON.get().create(helper.getLevel());
        copy.load(tag);
        helper.assertTrue(copy.isTamed() && copy.isOwnedBy(player) && copy.isStaying() && copy.getMaxHealth() == 100, "Owner, sitting and health saved");
        s.interact(player, InteractionHand.MAIN_HAND);
        helper.assertFalse(s.isStaying(), "Again: follows");
        s.discard();
        helper.succeed();
    }

    // Tame: he can be hurt and die (then the cap drops, only once), and his hits never touch his owner.
    @GameTest(template = "test/ritual_empty", batch = "david_sleepo", timeoutTicks = 60)
    public static void tameOneCanDieAndDropsHisCap(GameTestHelper helper) {
        var s = sleepo(helper, 7);
        var owner = helper.makeMockSurvivalPlayer();
        var stranger = helper.makeMockSurvivalPlayer();
        s.tame(owner);
        // Not in the very first tick: the chunk may not show new entities (the cap) yet.
        helper.runAfterDelay(10, () -> {
        var sources = helper.getLevel().damageSources();
        float before = owner.getHealth();
        owner.hurt(sources.mobAttack(s), 5);
        helper.assertTrue(owner.getHealth() == before, "Never hurts his owner");
        var zombie = EntityType.ZOMBIE.create(helper.getLevel());
        helper.assertTrue(s.wantsToAttack(zombie, owner) && !s.wantsToAttack(owner, owner), "Fights mobs, not his owner");
        s.hurt(sources.playerAttack(stranger), 30);
        helper.assertTrue(s.isAlive() && s.getHealth() == 70, "Hurt like anyone: " + s.getHealth());
        s.invulnerableTime = 0;
        s.hurt(sources.playerAttack(stranger), 1000);
        helper.assertFalse(s.isAlive(), "He dies");
        var caps = helper.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, s.getBoundingBox().inflate(3),
                e -> e.getItem().is(ModItems.GORRA_SLEEPO.get()));
        helper.assertTrue(caps.size() == 1 && caps.get(0).getItem().getCount() == 1, "He drops his cap, once: " + caps.size());
        caps.forEach(net.minecraft.world.entity.Entity::discard);
        helper.succeed();
        });
    }

    // Whoever hurts the owner becomes his target, and so does any monster near him.
    @GameTest(template = "test/ritual_empty", batch = "david_sleepo", timeoutTicks = 400)
    public static void heDefendsHisOwner(GameTestHelper helper) {
        var s = sleepo(helper, 3);
        var owner = helper.makeMockSurvivalPlayer();
        var pos = helper.absolutePos(new BlockPos(5, 1, 7));
        owner.moveTo(pos.getX() + .5, pos.getY(), pos.getZ() + .5);
        s.tame(owner);
        Zombie zombie = EntityType.ZOMBIE.create(helper.getLevel());
        var zp = helper.absolutePos(new BlockPos(11, 1, 7));
        zombie.moveTo(zp.getX() + .5, zp.getY(), zp.getZ() + .5, 0, 0);
        zombie.setNoAi(true);
        zombie.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(1000); // outlives his arrows (an invulnerable one is no target)
        zombie.setHealth(1000);
        zombie.setItemSlot(EquipmentSlot.HEAD, new ItemStack(net.minecraft.world.item.Items.LEATHER_HELMET));
        zombie.setPersistenceRequired();
        helper.getLevel().addFreshEntity(zombie);
        owner.setLastHurtByMob(zombie);
        helper.runAfterDelay(20, () -> {
            helper.assertTrue(s.getTarget() == zombie, "Targets whoever hurt his owner: " + s.getTarget());
            s.setTarget(null);
            owner.setLastHurtByMob(null);
            // He looks around at random moments (1 in 10 every 2 ticks): wait for it instead of checking once.
            helper.succeedWhen(() -> {
                helper.assertTrue(s.getTarget() == zombie, "Guards his owner from nearby monsters: " + s.getTarget());
                s.discard(); zombie.discard();
            });
        });
    }

    // Bug report: a wild DavidSleepo fighting a tame one, then tamed too, kept shooting his new friend. Now neither does.
    @GameTest(template = "test/ritual_empty", batch = "david_sleepo_friends", timeoutTicks = 400)
    public static void twoTameOnesAreFriends(GameTestHelper helper) {
        var mine = sleepo(helper, 3);
        var other = sleepo(helper, 11);
        other.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(1000); // outlives the fight
        other.setHealth(1000);
        var owner = helper.makeMockSurvivalPlayer();
        var pos = helper.absolutePos(new BlockPos(5, 1, 7));
        owner.moveTo(pos.getX() + .5, pos.getY(), pos.getZ() + .5);
        mine.tame(owner);
        // When he picks him is random (1 in 10 every 2 ticks): wait for it.
        helper.startSequence().thenWaitUntil(() -> helper.assertTrue(mine.getTarget() == other, "Mine goes for the wild one: " + mine.getTarget()))
                .thenExecute(() -> other.tame(helper.makeMockSurvivalPlayer())).thenIdle(20).thenExecute(() -> {
            helper.assertTrue(mine.getTarget() != other, "Mine lets him be: " + mine.getTarget());
            helper.assertTrue(other.getTarget() != mine, "And he lets mine be: " + other.getTarget());
            helper.assertFalse(mine.canAttack(other) || other.canAttack(mine), "Friends");
            mine.discard(); other.discard();
        }).thenSucceed();
    }

    // Tame: no bow; he draws his M16 and shoots a monster near his owner dead.
    @GameTest(template = "test/ritual_empty", batch = "david_sleepo_gun", timeoutTicks = 200)
    public static void hisM16KillsMonsters(GameTestHelper helper) {
        var s = sleepo(helper, 3);
        var owner = helper.makeMockSurvivalPlayer();
        var pos = helper.absolutePos(new BlockPos(5, 1, 7));
        owner.moveTo(pos.getX() + .5, pos.getY(), pos.getZ() + .5);
        s.tame(owner);
        helper.assertTrue(s.getMainHandItem().isEmpty() && s.gunState() == SmartSkeleton.GUN_SLUNG, "Bow put away, M16 on his back");
        Zombie zombie = EntityType.ZOMBIE.create(helper.getLevel());
        var zp = helper.absolutePos(new BlockPos(12, 1, 7));
        zombie.moveTo(zp.getX() + .5, zp.getY(), zp.getZ() + .5, 0, 0);
        zombie.setNoAi(true);
        zombie.setPersistenceRequired();
        zombie.setItemSlot(EquipmentSlot.HEAD, new ItemStack(net.minecraft.world.item.Items.LEATHER_HELMET));
        helper.getLevel().addFreshEntity(zombie);
        boolean[] drew = {false};
        helper.onEachTick(() -> drew[0] |= s.gunState() != SmartSkeleton.GUN_SLUNG);
        helper.succeedWhen(() -> {
            helper.assertTrue(drew[0], "Drew his M16");
            helper.assertFalse(zombie.isAlive(), "Shot dead (health " + zombie.getHealth() + ")");
            s.discard();
        });
    }

    // Cooked cuy + a potato = a plate of cuy chactado: six portions, each half the hunger bar.
    @GameTest(template = "test/ritual_empty", batch = "david_sleepo", timeoutTicks = 40)
    public static void cuyChactadoHasSixPortions(GameTestHelper helper) {
        var level = helper.getLevel();
        helper.assertTrue(level.getRecipeManager().byKey(ResourceLocation.fromNamespaceAndPath(SmartCraft.MOD_ID, "cuy_chactado")).isPresent(), "Recipe loads");
        var player = helper.makeMockSurvivalPlayer();
        var plate = new ItemStack(ModItems.CUY_CHACTADO.get());
        for (int i = 1; i <= CuyChactadoItem.PORTIONS; i++) {
            player.getFoodData().setFoodLevel(0);
            plate = plate.finishUsingItem(level, player);
            helper.assertTrue(player.getFoodData().getFoodLevel() == 10, "Half the hunger bar: " + player.getFoodData().getFoodLevel());
            if (i < CuyChactadoItem.PORTIONS)
                helper.assertTrue(plate.is(ModItems.CUY_CHACTADO.get()) && CuyChactadoItem.portions(plate) == CuyChactadoItem.PORTIONS - i, "Portions left: " + CuyChactadoItem.portions(plate));
        }
        helper.assertTrue(plate.isEmpty(), "Gone after six portions");
        helper.succeed();
    }
}
