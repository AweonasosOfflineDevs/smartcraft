package net.smartgo.smartcraft.client.ability;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.MovementInputUpdateEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.entity.SilkCocoon;

/**
 * Wrapped in Alanreyes' cocoon: no walking, jumping or sneaking (the server also holds the player in place), and a pale
 * frame of silk around the screen. Hitting works as usual: the blows land on the cocoon.
 */
@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID, value = Dist.CLIENT)
public final class SilkCocoonClient {
    private SilkCocoonClient() {}
    private static SilkCocoon mine;

    /** Whether the local player is wrapped in a cocoon. */
    public static boolean wrapped() { return mine != null; }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        var mc = Minecraft.getInstance();
        mine = null;
        if (mc.level == null || mc.player == null) return;
        for (Entity e : mc.level.entitiesForRendering())
            if (e instanceof SilkCocoon c && c.isAlive() && c.occupantId() == mc.player.getId()) { mine = c; break; }
    }

    @SubscribeEvent
    public static void movement(MovementInputUpdateEvent event) {
        if (mine == null || event.getEntity() != Minecraft.getInstance().player) return;
        var input = event.getInput();
        input.jumping = false; input.shiftKeyDown = false;
        input.up = input.down = input.left = input.right = false;
        input.forwardImpulse = input.leftImpulse = 0;
    }

    @SubscribeEvent
    public static void frame(RenderGuiEvent.Pre event) {
        if (mine == null) return;
        var g = event.getGuiGraphics();
        int w = g.guiWidth(), h = g.guiHeight();
        // Thicker as long as the silk is whole; it thins out as it tears.
        float whole = 1 - mine.torn();
        int band = Math.round(Math.min(w, h) * (0.06F + 0.1F * whole));
        int steps = 8;
        for (int k = 0; k < steps; k++) {
            int inset = band * k / steps, alpha = Math.round(150 * whole * (1 - k / (float) steps)) + 20;
            int color = alpha << 24 | 0xF2EFE6;
            int t = Math.max(1, band / steps);
            g.fill(inset, inset, w - inset, inset + t, color);
            g.fill(inset, h - inset - t, w - inset, h - inset, color);
            g.fill(inset, inset + t, inset + t, h - inset - t, color);
            g.fill(w - inset - t, inset + t, w - inset, h - inset - t, color);
        }
    }
}
