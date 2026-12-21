package net.smartgo.smartcraft.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.network.AlanreyesKingNetwork;
import org.joml.Matrix4f;

/**
 * Client side of Alanreyes' throne fight: floor decals (slime that fades away, the 3x3 silk marks pulsing red, the
 * landing ring of his leap growing redder), the mouth beam, and the camera shake of his landing.
 */
@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID, value = Dist.CLIENT)
public final class AlanreyesKingClient {
    private AlanreyesKingClient() {}
    private static final ResourceLocation[] TEXTURES = {
            ResourceLocation.fromNamespaceAndPath("smartcraft", "textures/effect/alan_slime.png"),
            ResourceLocation.fromNamespaceAndPath("smartcraft", "textures/effect/alan_thread_target.png"),
            ResourceLocation.fromNamespaceAndPath("smartcraft", "textures/effect/alan_slam_ring.png")};

    private record Decal(byte kind, double x, double y, double z, float size, long start, long end, int fade, int turn) {}
    private static final List<Decal> DECALS = new ArrayList<>();
    private static final List<AlanreyesKingNetwork.Beam> BEAMS = new ArrayList<>();
    private static float shakeAmount;
    private static long shakeStart, shakeEnd;

    private static long now() { var mc = Minecraft.getInstance(); return mc.level == null ? 0 : mc.level.getGameTime(); }

    public static void decals(AlanreyesKingNetwork.Decals m) {
        long now = now();
        for (Vec3 v : m.at()) {
            // Each slime cell is turned at random (by position) so the trail does not look tiled.
            int turn = (int)(Math.floorMod(Mth.getSeed(Mth.floor(v.x), 0, Mth.floor(v.z)), 4L));
            DECALS.removeIf(d -> d.kind == m.kind() && m.kind() == AlanreyesKingNetwork.SLIME && d.x == v.x && d.z == v.z && Math.abs(d.y - v.y) < .5);
            DECALS.add(new Decal(m.kind(), v.x, v.y, v.z, m.size(), now, m.end(), m.fade(), turn));
        }
    }
    public static void beam(AlanreyesKingNetwork.Beam m) { BEAMS.add(m); }
    public static void shake(AlanreyesKingNetwork.Shake m) {
        long now = now();
        if (m.amount() >= currentShake(now)) { shakeAmount = m.amount(); shakeStart = now; shakeEnd = now + m.ticks(); }
    }
    private static float currentShake(double time) {
        if (time >= shakeEnd) return 0;
        return shakeAmount * (float)(1 - (time - shakeStart) / Math.max(1, shakeEnd - shakeStart));
    }

    @SubscribeEvent public static void loggedOut(ClientPlayerNetworkEvent.LoggingOut event) { DECALS.clear(); BEAMS.clear(); shakeEnd = 0; }

    @SubscribeEvent public static void camera(ViewportEvent.ComputeCameraAngles event) {
        double t = now() + event.getPartialTick();
        float a = currentShake(t);
        if (a <= 0) return;
        float s = (float)t;
        event.setPitch(event.getPitch() + Mth.sin(s * 7.1F) * a);
        event.setYaw(event.getYaw() + Mth.sin(s * 5.7F + 1) * a * .8F);
        event.setRoll(event.getRoll() + Mth.sin(s * 9.3F + 2) * a * .6F);
    }

    @SubscribeEvent public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        var mc = Minecraft.getInstance();
        if (mc.level == null || (DECALS.isEmpty() && BEAMS.isEmpty())) return;
        long now = mc.level.getGameTime();
        double time = now + event.getPartialTick();
        DECALS.removeIf(d -> d.end <= now);
        BEAMS.removeIf(b -> b.end() <= now);
        Vec3 cam = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack();
        pose.pushPose();
        pose.translate(-cam.x, -cam.y, -cam.z);
        Matrix4f m = pose.last().pose();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.depthMask(false);
        RenderSystem.enablePolygonOffset();
        RenderSystem.polygonOffset(-3, -3);
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        for (byte kind = 0; kind < 3; kind++) {
            final byte k = kind;
            if (DECALS.stream().noneMatch(d -> d.kind == k)) continue;
            RenderSystem.setShaderTexture(0, TEXTURES[kind]);
            BufferBuilder b = Tesselator.getInstance().getBuilder();
            b.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            for (Decal d : DECALS) {
                if (d.kind != kind) continue;
                float in = (float)Mth.clamp((time - d.start) / 4, 0, 1);
                float out = (float)Mth.clamp((d.end - time) / Math.max(1, d.fade), 0, 1);
                float alpha = in * out, r = 1, g = 1, bl = 1;
                if (kind == AlanreyesKingNetwork.THREAD) {
                    float pulse = .5F + .5F * Mth.sin((float)time * .6F);
                    g = bl = .45F + .4F * pulse; alpha *= .65F + .35F * pulse;
                } else if (kind == AlanreyesKingNetwork.SLAM) {
                    float grow = (float)Mth.clamp((time - d.start) / Math.max(1, d.end - d.start), 0, 1);
                    g = .55F - .4F * grow; bl = .35F - .3F * grow; alpha *= .5F + .5F * grow;
                }
                quad(b, m, d, alpha, r, g, bl);
            }
            Tesselator.getInstance().end();
        }
        RenderSystem.polygonOffset(0, 0);
        RenderSystem.disablePolygonOffset();
        if (!BEAMS.isEmpty()) {
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            RenderSystem.blendFunc(com.mojang.blaze3d.platform.GlStateManager.SourceFactor.SRC_ALPHA, com.mojang.blaze3d.platform.GlStateManager.DestFactor.ONE);
            BufferBuilder b = Tesselator.getInstance().getBuilder();
            b.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            for (var beam : BEAMS) {
                float left = (float)Mth.clamp((beam.end() - time) / 6, 0, 1);
                float wobble = .85F + .15F * Mth.sin((float)time * 2.3F);
                strip(b, m, beam.from(), beam.to(), .9F * wobble, .35F, 1F, .2F, .35F * left);
                strip(b, m, beam.from(), beam.to(), .35F * wobble, .85F, 1F, .7F, .9F * left);
            }
            Tesselator.getInstance().end();
            RenderSystem.defaultBlendFunc();
        }
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();
        pose.popPose();
    }

    private static void quad(BufferBuilder b, Matrix4f m, Decal d, float a, float r, float g, float bl) {
        float h = d.size / 2, y = (float)d.y + .02F;
        float[][] corners = {{-h, -h}, {h, -h}, {h, h}, {-h, h}};
        float[][] uv = {{0, 0}, {1, 0}, {1, 1}, {0, 1}};
        for (int i = 0; i < 4; i++) {
            float[] c = corners[i], t = uv[(i + d.turn) % 4];
            b.vertex(m, (float)d.x + c[0], y, (float)d.z + c[1]).uv(t[0], t[1]).color(r, g, bl, a).endVertex();
        }
    }
    /** Two crossed quads along the segment (a beam seen from any side). */
    private static void strip(BufferBuilder b, Matrix4f m, Vec3 from, Vec3 to, float width, float r, float g, float bl, float a) {
        Vec3 dir = to.subtract(from).normalize();
        Vec3 side = dir.cross(new Vec3(0, 1, 0));
        if (side.lengthSqr() < 1e-4) side = new Vec3(1, 0, 0);
        side = side.normalize();
        Vec3 up = side.cross(dir).normalize();
        for (Vec3 w : new Vec3[] {side.scale(width / 2), up.scale(width / 2)}) {
            b.vertex(m, (float)(from.x - w.x), (float)(from.y - w.y), (float)(from.z - w.z)).color(r, g, bl, a).endVertex();
            b.vertex(m, (float)(from.x + w.x), (float)(from.y + w.y), (float)(from.z + w.z)).color(r, g, bl, a).endVertex();
            b.vertex(m, (float)(to.x + w.x), (float)(to.y + w.y), (float)(to.z + w.z)).color(r, g, bl, a * .7F).endVertex();
            b.vertex(m, (float)(to.x - w.x), (float)(to.y - w.y), (float)(to.z - w.z)).color(r, g, bl, a * .7F).endVertex();
        }
    }
}
