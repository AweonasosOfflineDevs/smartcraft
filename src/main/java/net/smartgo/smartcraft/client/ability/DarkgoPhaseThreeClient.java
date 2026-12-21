package net.smartgo.smartcraft.client.ability;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.network.AbilityNetwork;
import org.joml.Matrix4f;

/**
 * Darkgo's phase 3 on the client: the Pantalla azul (a blue error screen over everything, with the safe squares drawn
 * on the floor), the Lag glitch on the marked player's screen, and the Apagado final darkening the world. Fed by the
 * DarkgoFx packets 21..24 (see DarkgoAttacks.FX_BSOD...).
 */
@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID, value = Dist.CLIENT)
public final class DarkgoPhaseThreeClient {
    private DarkgoPhaseThreeClient() {}
    private static final int BSOD = 21, SAFE = 22, LAG = 23, SHUTDOWN = 24;
    private record Square(double x, double y, double z, float half, long start, long end) {}
    private static final List<Square> SQUARES = new ArrayList<>();
    private static long bsodStart, bsodEnd, lagStart, lagEnd, downStart, downEnd;
    private static final RandomSource RANDOM = RandomSource.create();

    private static long now() { var mc = Minecraft.getInstance(); return mc.level == null ? 0 : mc.level.getGameTime(); }
    private static boolean near(AbilityNetwork.DarkgoFx m) {
        var p = Minecraft.getInstance().player;
        return p != null && p.position().distanceTo(new Vec3(m.x(), m.y(), m.z())) <= m.size();
    }

    public static void fx(AbilityNetwork.DarkgoFx m) {
        var mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        long now = now();
        switch (m.kind()) {
            case BSOD -> { if (near(m)) { bsodStart = now; bsodEnd = now + m.ticks(); mc.player.playSound(SoundEvents.BEACON_DEACTIVATE, 1, .5F); } }
            case SAFE -> SQUARES.add(new Square(m.x(), m.y(), m.z(), m.size(), now, now + m.ticks()));
            case LAG -> {
                if ((int)m.x2() == mc.player.getId()) { lagStart = now; lagEnd = now + m.ticks(); }
            }
            case SHUTDOWN -> { if (near(m)) { downStart = now; downEnd = now + m.ticks(); } }
            default -> {}
        }
    }

    // ---------------------------------------------------------------- the safe squares on the floor
    @SubscribeEvent public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        var mc = Minecraft.getInstance();
        if (mc.level == null) { SQUARES.clear(); return; }
        long now = mc.level.getGameTime();
        SQUARES.removeIf(s -> s.end <= now || s.start > now + 200);
        if (SQUARES.isEmpty()) return;
        float time = now + event.getPartialTick();
        Vec3 cam = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack();
        pose.pushPose();
        pose.translate(-cam.x, -cam.y, -cam.z);
        Matrix4f m = pose.last().pose();
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(com.mojang.blaze3d.platform.GlStateManager.SourceFactor.SRC_ALPHA, com.mojang.blaze3d.platform.GlStateManager.DestFactor.ONE);
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder b = Tesselator.getInstance().getBuilder();
        b.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (Square s : SQUARES) {
            float in = Mth.clamp((time - s.start) / 6, 0, 1), pulse = .6F + .4F * Mth.sin(time * .5F);
            float flash = s.end - time < 10 ? .5F + .5F * Mth.sin(time * 2.5F) : 0;
            float h = s.half, y = (float)s.y + .03F;
            float x0 = (float)s.x - h, x1 = (float)s.x + h, z0 = (float)s.z - h, z1 = (float)s.z + h;
            float r = .25F + .6F * flash, g = .6F + .3F * flash, bl = 1F, a = (.22F + .1F * pulse) * in;
            // Floor, then glowing walls a block high.
            b.vertex(m, x0, y, z0).color(r, g, bl, a).endVertex(); b.vertex(m, x1, y, z0).color(r, g, bl, a).endVertex();
            b.vertex(m, x1, y, z1).color(r, g, bl, a).endVertex(); b.vertex(m, x0, y, z1).color(r, g, bl, a).endVertex();
            float wa = (.5F + .3F * pulse) * in, top = y + 1.2F;
            float[][] edge = {{x0, z0, x1, z0}, {x1, z0, x1, z1}, {x1, z1, x0, z1}, {x0, z1, x0, z0}};
            for (float[] e : edge) {
                b.vertex(m, e[0], y, e[1]).color(r, g, bl, wa).endVertex();
                b.vertex(m, e[2], y, e[3]).color(r, g, bl, wa).endVertex();
                b.vertex(m, e[2], top, e[3]).color(r, g, bl, 0).endVertex();
                b.vertex(m, e[0], top, e[1]).color(r, g, bl, 0).endVertex();
            }
        }
        Tesselator.getInstance().end();
        RenderSystem.defaultBlendFunc();
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
        pose.popPose();
    }

    // ---------------------------------------------------------------- screen overlays
    @SubscribeEvent public static void overlay(RenderGuiEvent.Post event) {
        var mc = Minecraft.getInstance();
        if (mc.level == null) return;
        float time = mc.level.getGameTime() + event.getPartialTick();
        GuiGraphics g = event.getGuiGraphics();
        int w = g.guiWidth(), h = g.guiHeight();
        if (time < downEnd && time >= downStart) shutdown(g, w, h, time);
        if (time < bsodEnd + 6 && time >= bsodStart) bsod(g, w, h, time, mc);
        if (time < lagEnd && time >= lagStart) lag(g, w, h, time);
    }
    private static int argb(float a, int rgb) { return ((int)(Mth.clamp(a, 0, 1) * 255) << 24) | (rgb & 0xFFFFFF); }

    private static void bsod(GuiGraphics g, int w, int h, float time, Minecraft mc) {
        float life = bsodEnd - bsodStart, t = time - bsodStart;
        float in = Mth.clamp(t / 8, 0, 1), out = Mth.clamp((bsodEnd + 6 - time) / 6, 0, 1);
        // Semi-transparent so the safe squares can still be found.
        g.fill(0, 0, w, h, argb(.55F * in * out, 0x0A3DA8));
        if (time > bsodEnd) { g.fill(0, 0, w, h, argb(out * .8F, 0xFFFFFF)); return; }
        int x = w / 8, y = h / 5;
        var font = mc.font;
        int white = argb(in, 0xFFFFFF);
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(4, 4, 1);
        g.drawString(font, ":(", 0, 0, white, false);
        g.pose().popPose();
        y += 48;
        g.drawString(font, "Tu servidor tuvo un problema y Darkgo lo va a reiniciar.", x, y, white, false);
        g.drawString(font, "Busca un cuadro azul en el suelo para no perder tus datos.", x, y + 12, white, false);
        int pct = (int)Mth.clamp(t / life * 100, 0, 100);
        g.drawString(font, pct + "% completado", x, y + 32, white, false);
        g.drawString(font, "Código de detención: DARKGO_SERVER_EXCEPTION", x, y + 56, argb(in * .85F, 0xDDE6FF), false);
    }
    private static void lag(GuiGraphics g, int w, int h, float time) {
        // Torn horizontal bands in red and cyan, jumping every couple of frames; a fake ping counter.
        float t = time - lagStart;
        RANDOM.setSeed((long)(time / 2) * 7919L);
        int bands = 4 + RANDOM.nextInt(4);
        for (int i = 0; i < bands; i++) {
            int y = RANDOM.nextInt(Math.max(1, h)), bh = 2 + RANDOM.nextInt(10), off = RANDOM.nextInt(30) - 15;
            g.fill(Math.max(0, off), y, Math.min(w, w + off), y + bh, argb(.28F, RANDOM.nextBoolean() ? 0xFF2030 : 0x20E0FF));
        }
        var font = Minecraft.getInstance().font;
        int ping = 600 + (int)(t * 230) + RANDOM.nextInt(200);
        g.drawString(font, "ping: " + ping + " ms  ▮▯▯▯", w - 120, 8, argb(.9F, 0xFF4040), true);
    }
    private static void shutdown(GuiGraphics g, int w, int h, float time) {
        float k = Mth.clamp((time - downStart) / (downEnd - downStart), 0, 1), pulse = .5F + .5F * Mth.sin(time * (.3F + k * .6F));
        g.fill(0, 0, w, h, argb(.15F + .4F * k, 0x000000));
        int edge = 10 + (int)(18 * k);
        int red = argb((.25F + .35F * k) * pulse, 0xB00010);
        g.fill(0, 0, w, edge, red); g.fill(0, h - edge, w, h, red);
        g.fill(0, edge, edge, h - edge, red); g.fill(w - edge, edge, w, h - edge, red);
    }
}
