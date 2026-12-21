package net.smartgo.smartcraft.client.ability;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.ability.WorldSlowdown;
import net.smartgo.smartcraft.network.AbilityNetwork;

/**
 * Client half of {@link WorldSlowdown}. Mobs are slowed by the server alone (it skips their ticks). The local player
 * simulates its own movement, so when the server says we are slowed this class slows our falls and jumps
 * (gravity scaled by the factor, jump speed by its square root: same height, longer airtime), mining and item use,
 * and draws a faint "time is slow" vignette. Horizontal speed comes from the server's attribute modifier.
 */
@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID, value = Dist.CLIENT)
public final class SlowdownClient {
    private static final Map<Integer, Float> FACTORS = new HashMap<>();
    private static final Map<LivingEntity, Float> USE_BUDGET = new HashMap<>();
    private static double startVy;
    private static boolean jumped;
    private static float vignette;
    private SlowdownClient() {}

    public static void slow(AbilityNetwork.SlowVisual packet) {
        if (packet.factor() >= 1) FACTORS.remove(packet.entity()); else FACTORS.put(packet.entity(), packet.factor());
    }
    static void clear() { FACTORS.clear(); USE_BUDGET.clear(); }
    public static float factor(int entity) { return FACTORS.getOrDefault(entity, 1F); }
    /** Factor of the local player (1 = not slowed). */
    public static float local() { var p = Minecraft.getInstance().player; return p == null ? 1 : factor(p.getId()); }

    @SubscribeEvent public static void playerTick(TickEvent.PlayerTickEvent event) {
        var mc = Minecraft.getInstance();
        if (event.side != net.minecraftforge.fml.LogicalSide.CLIENT || event.player != mc.player) return;
        var player = event.player;
        float f = local();
        if (event.phase == TickEvent.Phase.START) { startVy = player.getDeltaMovement().y; jumped = false; return; }
        vignette = Mth.approach(vignette, f < 1 ? 1 : 0, .12F);
        if (f >= 1 || jumped || player.onGround() || player.isFallFlying() || player.isInWater() || player.isInLava()
                || player.getAbilities().flying || player.onClimbable() || player.isPassenger()) return;
        var v = player.getDeltaMovement();
        player.setDeltaMovement(v.x, startVy + (v.y - startVy) * f, v.z);
    }
    @SubscribeEvent public static void jump(LivingEvent.LivingJumpEvent event) {
        var mc = Minecraft.getInstance();
        if (event.getEntity() != mc.player) return;
        float f = local();
        if (f >= 1) return;
        var v = event.getEntity().getDeltaMovement();
        event.getEntity().setDeltaMovement(v.x, v.y * Math.sqrt(f), v.z);
        jumped = true;
    }
    @SubscribeEvent public static void breakSpeed(PlayerEvent.BreakSpeed event) {
        if (!event.getEntity().level().isClientSide || event.getEntity() != Minecraft.getInstance().player) return;
        float f = local();
        if (f < 1) event.setNewSpeed(event.getNewSpeed() * f);
    }
    @SubscribeEvent public static void useTick(LivingEntityUseItemEvent.Tick event) {
        if (!event.getEntity().level().isClientSide || event.getEntity() != Minecraft.getInstance().player) return;
        float f = local();
        if (f < 1 && !WorldSlowdown.runs(USE_BUDGET, event.getEntity(), f)) event.setDuration(event.getDuration() + 1);
    }

    /** Desaturated blue edges while our own time is slowed (Franco gets his own, stronger filter). */
    static void render(GuiGraphics g, float partial, int width, int height) {
        if (vignette <= .01F || Minecraft.getInstance().options.hideGui && vignette <= 0) return;
        int edge = Math.max(24, width / 9);
        int strong = ModerationUi.alpha(0x2A3550, .45F * vignette), clear = ModerationUi.alpha(0x2A3550, 0);
        g.fillGradient(0, 0, width, edge, strong, clear);
        g.fillGradient(0, height - edge, width, height, clear, strong);
        horizontalGradient(g, 0, 0, edge, height, strong, clear);
        horizontalGradient(g, width - edge, 0, width, height, clear, strong);
        g.fill(0, 0, width, height, ModerationUi.alpha(0x5A6E8C, .07F * vignette));
    }
    /** Left-to-right gradient by rotating a vertical one. */
    static void horizontalGradient(GuiGraphics g, int x0, int y0, int x1, int y1, int left, int right) {
        g.pose().pushPose();
        g.pose().translate(x0, y1, 0);
        g.pose().mulPose(com.mojang.math.Axis.ZP.rotationDegrees(-90));
        g.fillGradient(0, 0, y1 - y0, x1 - x0, left, right);
        g.pose().popPose();
    }
}
