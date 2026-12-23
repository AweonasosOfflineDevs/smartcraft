package net.smartgo.smartcraft.fluid;

import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;

/** Aguabendita gives players Regeneration II while they are in it (Darkgocum is its opposite: Wither). */
@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID)
public final class SmartWaterHealing {
    private SmartWaterHealing() {}
    /** Regeneration II heals every 25 ticks of its countdown, so it is renewed in whole steps: renewing it every tick would never heal. */
    private static final int LENGTH = 100, RENEW_AT = 50, AMPLIFIER = 1;

    @SubscribeEvent
    public static void tick(TickEvent.PlayerTickEvent event) {
        var player = event.player;
        if (event.phase != TickEvent.Phase.END || player.level().isClientSide || player.isSpectator()
                || !player.isInFluidType(ModFluids.SMART_WATER_TYPE.get())) return;
        var current = player.getEffect(MobEffects.REGENERATION);
        // A stronger one (golden apple) is left alone.
        if (current != null && (current.getAmplifier() > AMPLIFIER || current.getAmplifier() == AMPLIFIER && !current.endsWithin(RENEW_AT))) return;
        player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, LENGTH, AMPLIFIER, true, false, true));
    }
}
