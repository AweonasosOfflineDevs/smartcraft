package net.smartgo.smartcraft.client.ability;

import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.MovementInputUpdateEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.entity.HeadCrawler;
import net.smartgo.smartcraft.network.AbilityNetwork;
import org.lwjgl.glfw.GLFW;

/**
 * A head crawler on your face: space no longer jumps, it tears at it (presses sent to the server every tick), with a
 * bar of how far off it is. The edges of the screen throb red with each bite. You can still walk.
 */
@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID, value = Dist.CLIENT)
public final class HeadCrawlerClient {
    private HeadCrawlerClient() {}
    private static HeadCrawler mine;
    private static int presses, onFace;
    private static long lastPress = -100;
    private static float shown;

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        var mc = Minecraft.getInstance();
        mine = null;
        if (mc.player != null) for (var passenger : mc.player.getPassengers()) if (passenger instanceof HeadCrawler c) { mine = c; break; }
        if (mine == null) { presses = 0; onFace = 0; shown = 0; return; }
        // It lands on your face: a shriek right in your ears.
        if (onFace++ == 0) mc.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(SoundEvents.SPIDER_HURT, 0.7F, 1F));
        if (presses > 0) AbilityNetwork.CHANNEL.sendToServer(new AbilityNetwork.AlanreyesGrip(mine.getId(), presses));
        presses = 0;
    }

    @SubscribeEvent
    public static void key(InputEvent.Key event) {
        var mc = Minecraft.getInstance();
        if (mine == null || mc.screen != null || event.getAction() != GLFW.GLFW_PRESS || !mc.options.keyJump.matches(event.getKey(), event.getScanCode())) return;
        presses++;
        lastPress = mc.level == null ? 0 : mc.level.getGameTime();
    }
    @SubscribeEvent
    public static void movement(MovementInputUpdateEvent event) {
        if (mine != null && event.getEntity() == Minecraft.getInstance().player) event.getInput().jumping = false;
    }

    @SubscribeEvent
    public static void hud(RenderGuiEvent.Post event) {
        var mc = Minecraft.getInstance();
        if (mine == null || mc.level == null) return;
        var g = event.getGuiGraphics();
        float partial = event.getPartialTick(), age = mc.level.getGameTime() + partial;
        shown = Mth.lerp(.35F, shown, mine.tear());
        int w = g.guiWidth(), h = g.guiHeight();
        float beat = .5F + .5F * Mth.sin(age * .7F);
        int edge = (int) (70 + 90 * beat) << 24 | 0x900000, band = Math.max(8, w / 12);
        g.fillGradient(0, 0, w, band, edge, 0);
        g.fillGradient(0, h - band, w, h, 0, edge);
        for (int i = 0; i < band; i += 2) {
            int a = (int) (((edge >>> 24) & 0xFF) * (1 - i / (float) band)) << 24 | 0x900000;
            g.fill(i, 0, i + 2, h, a); g.fill(w - i - 2, 0, w - i, h, a);
        }
        if (onFace < 4) g.fill(0, 0, w, h, (int) (200 * (4 - onFace - partial) / 4F) << 24 | 0xFFFFFF);
        if (mc.options.hideGui) return;
        int bw = 160, bh = 8, x0 = w / 2 - bw / 2, y0 = h - 96;
        g.fill(x0 - 2, y0 - 2, x0 + bw + 2, y0 + bh + 2, 0xD0000000);
        g.fill(x0, y0, x0 + Math.round(shown * bw), y0 + bh, 0xFFE8B020);
        var font = mc.font;
        String text = "¡TIENES UNA CABEZA EN LA CARA! ¡MACHACA ESPACIO!";
        var pose = g.pose();
        pose.pushPose();
        pose.translate(w / 2F, y0 - 16, 0);
        float scale = 1.25F + .08F * Mth.sin(age * 1.3F);
        pose.scale(scale, scale, 1);
        g.drawString(font, text, -font.width(text) / 2, -4, 0xFF5040, true);
        pose.popPose();
        boolean down = mc.level.getGameTime() - lastPress + partial < 2;
        int kw = 84, kh = 16, kx = w / 2 - kw / 2, ky = y0 + bh + 8 + (down ? 2 : 0);
        if (!down) g.fill(kx, ky + 2, kx + kw, ky + kh + 2, 0xFF303030);
        g.fill(kx, ky, kx + kw, ky + kh, down ? 0xFFB0B0B0 : 0xFFE8E8E8);
        g.drawString(font, "ESPACIO", w / 2 - font.width("ESPACIO") / 2, ky + 4, 0x202020, false);
    }
}
