package net.smartgo.smartcraft.gametest;

import java.util.UUID;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.gametest.*;
import net.smartgo.smartcraft.ability.*;
import net.smartgo.smartcraft.item.ModItems;

@GameTestHolder("smartcraft_abilities")
@PrefixGameTestTemplate(false)
public final class CheemsFrogerGameTests {
    private static ServerPlayer caster(GameTestHelper helper) {
        var level = helper.getLevel();
        var player = new ServerPlayer(level.getServer(), level, new GameProfile(UUID.randomUUID(), "Ability" + UUID.randomUUID().toString().substring(0,8)));
        player.connection = new ServerGamePacketListenerImpl(level.getServer(), new Connection(PacketFlow.SERVERBOUND), player);
        var pos = helper.absolutePos(new BlockPos(2, 2, 2));
        player.moveTo(pos.getX() + .5, pos.getY(), pos.getZ() + .5, 0, 0);
        return player;
    }
    private static void equip(ServerPlayer player) {
        player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(ModItems.CHEEMSFROGER_HAT.get()));
        player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(ModItems.CHEEMSFROGER_ROBE.get()));
        player.setItemSlot(EquipmentSlot.LEGS, new ItemStack(ModItems.CHEEMSFROGER_TROUSERS.get()));
        player.setItemSlot(EquipmentSlot.FEET, new ItemStack(ModItems.CHEEMSFROGER_BOOTS.get()));
    }
    private static Zombie zombie(GameTestHelper helper, int x) {
        Zombie zombie = EntityType.ZOMBIE.create(helper.getLevel());
        var pos = helper.absolutePos(new BlockPos(x, 2, 4));
        zombie.moveTo(pos.getX() + .5, pos.getY(), pos.getZ() + .5, 0, 0);
        zombie.setNoAi(true); zombie.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.DIAMOND));
        helper.getLevel().addFreshEntity(zombie); return zombie;
    }
    @GameTest(template="test/ritual_empty", timeoutTicks=60)
    public static void individualPassivesAndNoStacking(GameTestHelper helper) {
        var player = caster(helper);
        player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(ModItems.CHEEMSFROGER_HAT.get()));
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 200));
        helper.assertTrue(player.getEffect(MobEffects.MOVEMENT_SPEED).getDuration() == 250, "Hat must extend incoming positive duration by 25%");
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 200));
        helper.assertTrue(player.getEffect(MobEffects.MOVEMENT_SPEED).getDuration() == 250, "Reapplication must not multiply an existing duration again");
        player.addEffect(new MobEffectInstance(MobEffects.POISON, 200));
        helper.assertTrue(player.getEffect(MobEffects.POISON).getDuration() == 200, "Hat alone must not reduce negative duration");
        player.removeAllEffects(); player.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
        player.setItemSlot(EquipmentSlot.LEGS, new ItemStack(ModItems.CHEEMSFROGER_TROUSERS.get()));
        player.addEffect(new MobEffectInstance(MobEffects.POISON, 200));
        helper.assertTrue(player.getEffect(MobEffects.POISON).getDuration() == 150, "Trousers must shorten harmful duration by 25%");
        player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, -1));
        helper.assertTrue(player.getEffect(MobEffects.NIGHT_VISION).isInfiniteDuration(), "Infinite duration must remain infinite");
        player.removeAllEffects();
        double speed = player.getAttributeValue(Attributes.MOVEMENT_SPEED);
        player.setItemSlot(EquipmentSlot.FEET, new ItemStack(ModItems.CHEEMSFROGER_BOOTS.get()));
        for(int i=0;i<20;i++) CheemsFrogerAbilities.updateSpeed(player);
        helper.assertTrue(Math.abs(player.getAttributeValue(Attributes.MOVEMENT_SPEED) - speed * 1.1) < .00001, "Boots must add exactly 10%, without stacking");
        player.setItemSlot(EquipmentSlot.FEET, ItemStack.EMPTY); CheemsFrogerAbilities.updateSpeed(player);
        helper.assertTrue(Math.abs(player.getAttributeValue(Attributes.MOVEMENT_SPEED) - speed) < .00001, "Removing boots must restore speed");
        helper.succeed();
    }
    @GameTest(template="test/ritual_empty", timeoutTicks=60)
    public static void magicProtectionDoesNotReducePhysicalDamage(GameTestHelper helper) {
        var player = caster(helper); player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(ModItems.CHEEMSFROGER_ROBE.get()));
        var magic = new LivingHurtEvent(player, player.damageSources().magic(), 10);
        MinecraftForge.EVENT_BUS.post(magic);
        helper.assertTrue(Math.abs(magic.getAmount() - 8) < .001, "Robe must reduce magic damage 20%");
        var physical = new LivingHurtEvent(player, player.damageSources().generic(), 10);
        MinecraftForge.EVENT_BUS.post(physical);
        helper.assertTrue(physical.getAmount() == 10, "Physical damage must not receive the magical reduction");
        helper.succeed();
    }
    @GameTest(template="test/ritual_empty", timeoutTicks=60)
    public static void cooldownSurvivesEquipmentAndSavedPlayerData(GameTestHelper helper) throws Exception {
        var player = caster(helper); equip(player);
        helper.assertTrue(CharacterAbilities.canUse(player, CharacterAbilities.CHEEMS), "Full set must unlock special");
        player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
        helper.assertTrue(!CharacterAbilities.canUse(player, CharacterAbilities.CHEEMS), "Mixed armor must not unlock this character special");
        equip(player); CharacterAbilities.startCooldown(player, CharacterAbilities.CHEEMS, AbilityBalance.COOLDOWN);
        player.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY); equip(player);
        helper.assertTrue(CharacterAbilities.cooldown(player, CharacterAbilities.CHEEMS) == 1200, "Unequipping must not reset cooldown");
        var restored = caster(helper); equip(restored);
        restored.getPersistentData().merge(player.getPersistentData().copy());
        helper.assertTrue(!CharacterAbilities.canUse(restored, CharacterAbilities.CHEEMS), "Saved player data must retain cooldown");
        int reset = helper.getLevel().getServer().getCommands().getDispatcher().execute("smartability reset",
                restored.createCommandSourceStack().withPermission(2));
        helper.assertTrue(reset == 1 && CharacterAbilities.cooldown(restored, CharacterAbilities.CHEEMS) == 0
                && CharacterAbilities.canUse(restored, CharacterAbilities.CHEEMS), "Reset command must immediately restore the caster's special");
        helper.assertTrue(CharacterAbilities.cooldown(player, CharacterAbilities.CHEEMS) == 1200,
                "Self reset must not reset another player's cooldown");
        helper.succeed();
    }
    @GameTest(template="test/ritual_empty", timeoutTicks=80)
    public static void areaTargetsRespectTeamsPvpAndEntityCategories(GameTestHelper helper) {
        var player=caster(helper);var center=zombie(helper,6);var mob=zombie(helper,7);var ally=zombie(helper,5);
        var boss=EntityType.WARDEN.create(helper.getLevel());boss.setNoAi(true);
        boss.moveTo(center.getX(),center.getY(),center.getZ()+2,0,0);helper.getLevel().addFreshEntity(boss);
        var enemy=caster(helper);enemy.moveTo(center.getX(),center.getY(),center.getZ()+1,0,0);helper.getLevel().addNewPlayer(enemy);
        var outside=zombie(helper,6);outside.moveTo(center.getX(),center.getY(),center.getZ()+7,0,0);
        player.moveTo(center.getX()-20,center.getY(),center.getZ(),0,0);
        var scoreboard=helper.getLevel().getScoreboard();var team=scoreboard.addPlayerTeam("ability_"+UUID.randomUUID().toString().substring(0,8));
        scoreboard.addPlayerToTeam(player.getScoreboardName(),team);scoreboard.addPlayerToTeam(ally.getScoreboardName(),team);
        boolean pvp=helper.getLevel().getServer().isPvpAllowed();helper.getLevel().getServer().setPvpAllowed(true);
        helper.assertTrue(AdministrativeEffects.resolve(player,center,AdministrativePermission.TIMEOUT),"Area must resolve at its selected center");
        helper.assertTrue(AdministrativeEffects.remaining(center,AdministrativePermission.TIMEOUT)==120
                && AdministrativeEffects.remaining(mob,AdministrativePermission.TIMEOUT)==120,"Normal mobs must receive six seconds");
        helper.assertTrue(AdministrativeEffects.remaining(enemy,AdministrativePermission.TIMEOUT)==60
                && AdministrativeEffects.remaining(boss,AdministrativePermission.TIMEOUT)==100,"Player and boss durations must be classified individually");
        helper.assertTrue(!center.canUpdate() && boss.canUpdate(),"Only normal mobs freeze their entire pose");
        helper.assertTrue(!AdministrativeEffects.active(ally,AdministrativePermission.TIMEOUT)
                && !AdministrativeEffects.active(outside,AdministrativePermission.TIMEOUT),"Allies and creatures outside the target-centered radius must be spared");
        helper.getLevel().getServer().setPvpAllowed(false);
        helper.assertTrue(!AbilityTargeting.valid(player,enemy,AdministrativePermission.BAN)
                && !AbilityTargeting.valid(player,enemy,AdministrativePermission.MUTE),"Disabled PvP must reject all offensive permissions on players");
        helper.getLevel().getServer().setPvpAllowed(pvp);scoreboard.removePlayerTeam(team);
        for(var entity:new LivingEntity[]{center,mob,ally,boss,enemy,outside})entity.discard();helper.succeed();
    }
    @GameTest(template="test/ritual_empty", timeoutTicks=100)
    public static void banHasCastTimeNormalLootAndPercentageBossPlayerDamage(GameTestHelper helper) {
        var player=caster(helper);equip(player);var mob=zombie(helper,3);
        mob.moveTo(player.getX(),player.getY(),player.getZ()+6,0,0);mob.setDropChance(EquipmentSlot.MAINHAND,1);
        helper.assertTrue(AbilityCasting.begin(player,AdministrativePermission.BAN,false),"Valid BAN must begin a cast");
        helper.assertTrue(mob.isAlive() && AbilityCasting.remaining(player)==AbilityBalance.CAST_POSE+30
                && CharacterAbilities.cooldown(player,CharacterAbilities.CHEEMS)==0,"BAN must not execute before its 1.5 second cast");
        helper.assertTrue(!AbilityCasting.begin(player,AdministrativePermission.MUTE,false),"Casting must lock competing requests");
        helper.runAfterDelay(35+AbilityBalance.CAST_POSE,()->{
            helper.assertTrue(!mob.isAlive(),"BAN must execute a common mob through normal combat damage");
            helper.assertTrue(CharacterAbilities.cooldown(player,CharacterAbilities.CHEEMS)>1100,"Successful release must start shared cooldown");
            var drops=helper.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,mob.getBoundingBox().inflate(3),e->e.getItem().is(Items.DIAMOND));
            helper.assertTrue(drops.stream().mapToInt(e->e.getItem().getCount()).sum()==1,"Execution must drop the held item exactly once");
            var boss=EntityType.WARDEN.create(helper.getLevel());boss.setNoAi(true);boss.moveTo(player.getX()+3,player.getY(),player.getZ(),0,0);helper.getLevel().addFreshEntity(boss);
            float bossHealth=boss.getHealth();helper.assertTrue(AdministrativeEffects.apply(player,boss,AdministrativePermission.BAN),"Boss BAN must apply damage");
            helper.assertTrue(Math.abs(boss.getHealth()-(bossHealth-boss.getMaxHealth()*.1F))<.01,"Boss BAN must deal 10% max-health base damage");
            var enemy=caster(helper);
            // A newly constructed server player has 60 ticks of vanilla spawn protection.
            net.minecraftforge.fml.util.ObfuscationReflectionHelper.setPrivateValue(ServerPlayer.class,enemy,0,"f_8921_");
            boolean pvp=helper.getLevel().getServer().isPvpAllowed();helper.getLevel().getServer().setPvpAllowed(true);
            float health=enemy.getHealth();helper.assertTrue(AdministrativeEffects.apply(player,enemy,AdministrativePermission.BAN),"PvP-enabled enemy BAN must apply");
            helper.assertTrue(Math.abs(enemy.getHealth()-(health-enemy.getMaxHealth()*.5F))<.01,"Player BAN must deal 50% max-health base damage");
            helper.getLevel().getServer().setPvpAllowed(pvp);boss.discard();mob.discard();helper.succeed();
        });
    }
    @GameTest(template="test/ritual_empty", timeoutTicks=100)
    public static void interruptionSupportAbsorptionAndOffensiveDebuffs(GameTestHelper helper) {
        var player=caster(helper);equip(player);
        helper.assertTrue(AbilityCasting.begin(player,AdministrativePermission.ADMIN,true),"ADMIN must support explicit self targeting");
        player.setItemSlot(EquipmentSlot.HEAD,ItemStack.EMPTY);AbilityCasting.tick();
        helper.assertTrue(!AbilityCasting.isCasting(player) && CharacterAbilities.cooldown(player,CharacterAbilities.CHEEMS)==0
                && !player.hasEffect(ModAbilityEffects.ADMINISTRATOR.get()),"Interrupted cast must spend no cooldown and apply nothing");
        double speed=player.getAttributeValue(Attributes.MOVEMENT_SPEED),attack=player.getAttributeValue(Attributes.ATTACK_DAMAGE);
        player.setAbsorptionAmount(4);
        helper.assertTrue(AdministrativeEffects.apply(player,player,AdministrativePermission.ADMIN),"Self support must apply");
        helper.assertTrue(Math.abs(player.getAttributeValue(Attributes.MOVEMENT_SPEED)-speed*1.2)<.00001
                && Math.abs(player.getAttributeValue(Attributes.ATTACK_DAMAGE)-attack*1.3)<.00001
                && player.getAbsorptionAmount()==16,"Administrator must add attributes, its four temporary hearts and Absorption I");
        helper.assertTrue(player.hasEffect(MobEffects.REGENERATION) && player.getEffect(MobEffects.REGENERATION).getAmplifier()==1
                && !player.hasEffect(MobEffects.DAMAGE_RESISTANCE) && !player.hasEffect(MobEffects.FIRE_RESISTANCE)
                && player.getEffect(MobEffects.ABSORPTION).getAmplifier()==0,"ADMIN must grant the normal golden apple effects");
        AdministrativeEffects.apply(player,player,AdministrativePermission.ADMIN);
        helper.assertTrue(player.getAbsorptionAmount()==16,"Refreshing ADMIN must not stack absorption");
        player.setAbsorptionAmount(14);player.removeEffect(ModAbilityEffects.ADMINISTRATOR.get());
        helper.assertTrue(player.getAbsorptionAmount()==8,"Removing a spent temporary shield must preserve other absorption hearts");
        player.removeEffect(MobEffects.ABSORPTION);player.removeEffect(MobEffects.REGENERATION);
        player.removeEffect(MobEffects.DAMAGE_RESISTANCE);player.removeEffect(MobEffects.FIRE_RESISTANCE);
        var mob=zombie(helper,6);var boss=EntityType.WARDEN.create(helper.getLevel());
        helper.assertTrue(!AbilityTargeting.valid(player,boss,AdministrativePermission.ADMIN),"Bosses cannot receive ADMIN");
        AdministrativeEffects.apply(player,mob,AdministrativePermission.STRIP);
        var outgoing=new LivingHurtEvent(player,player.damageSources().mobAttack(mob),10);MinecraftForge.EVENT_BUS.post(outgoing);
        helper.assertTrue(Math.abs(outgoing.getAmount()-5)<.001,"Mob STRIP must reduce outgoing damage by 50%");
        var incoming=new net.minecraftforge.event.entity.living.LivingDamageEvent(mob,mob.damageSources().generic(),6);MinecraftForge.EVENT_BUS.post(incoming);
        helper.assertTrue(Math.abs(incoming.getAmount()-10)<.001,"Mob STRIP must reduce effective defense by 40%");
        AdministrativeEffects.apply(player,mob,AdministrativePermission.MUTE);
        var hit=new net.minecraftforge.event.entity.living.LivingAttackEvent(player,player.damageSources().mobAttack(mob),1);MinecraftForge.EVENT_BUS.post(hit);
        helper.assertTrue(hit.isCanceled() && mob.canUpdate(),"MUTE must stop attacks without freezing movement");
        var arrow=new net.minecraft.world.entity.projectile.Arrow(helper.getLevel(),mob);
        var join=new net.minecraftforge.event.entity.EntityJoinLevelEvent(arrow,helper.getLevel());MinecraftForge.EVENT_BUS.post(join);
        helper.assertTrue(join.isCanceled(),"Muted entities must not spawn projectiles");
        AdministrativeEffects.apply(player,boss,AdministrativePermission.MUTE);
        var bossHit=new LivingHurtEvent(player,player.damageSources().mobAttack(boss),10);MinecraftForge.EVENT_BUS.post(bossHit);
        helper.assertTrue(Math.abs(bossHit.getAmount()-6)<.001,"Boss MUTE must weaken attacks by 40%, not disable them");
        mob.discard();helper.succeed();
    }
}
