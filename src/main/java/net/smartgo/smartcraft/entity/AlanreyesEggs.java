package net.smartgo.smartcraft.entity;

import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import net.smartgo.smartcraft.SmartCraft;

/**
 * Alanreyes' eggs (Piso 4, losing the struggle): something eats them from the inside. The effect takes life every few
 * seconds and can kill; milk does not get rid of it. Whoever dies with it does not quite die: their head crawls away
 * on spider legs, a {@link HeadCrawler}.
 */
@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID)
public final class AlanreyesEggs {
    private AlanreyesEggs() {}
    private static final DeferredRegister<MobEffect> EFFECTS = DeferredRegister.create(ForgeRegistries.MOB_EFFECTS, SmartCraft.MOD_ID);
    public static final RegistryObject<MobEffect> EGGS = EFFECTS.register("alan_eggs", Eggs::new);
    public static final ResourceKey<DamageType> DAMAGE = ResourceKey.create(Registries.DAMAGE_TYPE,
            ResourceLocation.fromNamespaceAndPath(SmartCraft.MOD_ID, "alan_eggs"));
    public static void register(IEventBus bus) { EFFECTS.register(bus); }

    /** Lays the eggs. */
    public static void lay(ServerPlayer prey) {
        prey.addEffect(new MobEffectInstance(EGGS.get(), AlanreyesBalance.P4_EGG_TICKS, 0, false, true, true));
    }

    public static DamageSource source(ServerLevel level) {
        return new DamageSource(level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(DAMAGE));
    }

    /** Their head comes off and crawls away: a new head crawler where they died, wearing their face. */
    @Nullable public static HeadCrawler hatch(ServerPlayer player) {
        if (!(player.level() instanceof ServerLevel level)) return null;
        var crawler = ModEntities.HEAD_CRAWLER.get().create(level);
        if (crawler == null) return null;
        crawler.moveTo(player.getX(), player.getEyeY() - 0.25, player.getZ(), player.getYRot(), 0);
        crawler.finalizeSpawn(level, level.getCurrentDifficultyAt(player.blockPosition()), MobSpawnType.EVENT, null, null);
        crawler.wearFace(player.getGameProfile());
        crawler.setDeltaMovement(0, 0.35, 0);
        level.addFreshEntity(crawler);
        level.playSound(null, player.getX(), player.getEyeY(), player.getZ(), SoundEvents.SPIDER_AMBIENT, SoundSource.HOSTILE, 1.5F, 1.3F);
        level.playSound(null, player.getX(), player.getEyeY(), player.getZ(), SoundEvents.SLIME_SQUISH, SoundSource.HOSTILE, 1.5F, 0.6F);
        return crawler;
    }

    @SubscribeEvent
    public static void death(LivingDeathEvent event) {
        if (event.isCanceled()) return;
        if (event.getEntity() instanceof ServerPlayer player && player.hasEffect(EGGS.get())) hatch(player);
    }

    private static final class Eggs extends MobEffect {
        Eggs() { super(MobEffectCategory.HARMFUL, 0x9BC23A); }
        @Override public boolean isDurationEffectTick(int duration, int amplifier) {
            return duration % Math.max(5, AlanreyesBalance.P4_EGG_EVERY >> amplifier) == 0;
        }
        @Override public void applyEffectTick(LivingEntity entity, int amplifier) {
            if (!(entity.level() instanceof ServerLevel level)) return;
            entity.hurt(source(level), AlanreyesBalance.P4_EGG_DAMAGE);
            if (entity.getRandom().nextInt(3) == 0)
                level.playSound(null, entity.getX(), entity.getY(), entity.getZ(), SoundEvents.SILVERFISH_STEP, SoundSource.HOSTILE, 0.6F, 0.6F);
        }
        /** Milk does nothing for this. */
        @Override public List<ItemStack> getCurativeItems() { return new java.util.ArrayList<>(); }
    }
}
