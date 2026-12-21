package net.smartgo.smartcraft.entity;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingFallEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;

/**
 * Darkgo's Kick: a thrown player's landing takes DarkgoBalance.KICK_DAMAGE instead of fall damage, and never their last
 * heart (an own top-level class: see the listener name collision note in the docs).
 */
@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID)
public final class DarkgoPhaseThreeEvents {
    private DarkgoPhaseThreeEvents() {}
    /** Thrown players and the game time their landing stops counting. */
    private static final Map<UUID, Long> KICKED = new HashMap<>();
    @SubscribeEvent public static void stopped(ServerStoppedEvent event) { KICKED.clear(); }

    static void kicked(Player player) { KICKED.put(player.getUUID(), player.level().getGameTime() + 20 * 20); }
    public static boolean isKicked(Player player) { return KICKED.containsKey(player.getUUID()); }

    /** The landing of a thrown player (also called by tests). */
    public static void land(Player player) {
        if (KICKED.remove(player.getUUID()) == null) return;
        float hit = Math.min(DarkgoBalance.KICK_DAMAGE, Math.max(0, player.getHealth() - 1));
        if (hit > 0) player.hurt(player.damageSources().magic(), hit);
        player.fallDistance = 0;
    }

    @SubscribeEvent public static void fall(LivingFallEvent event) {
        if (!(event.getEntity() instanceof Player player) || player.level().isClientSide || !isKicked(player)) return;
        event.setDistance(0);
        event.setDamageMultiplier(0);
        land(player);
    }

    @SubscribeEvent public static void expire(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.player.level().isClientSide) return;
        Long until = KICKED.get(event.player.getUUID());
        if (until != null && event.player.level().getGameTime() > until) KICKED.remove(event.player.getUUID());
    }
}
