package net.smartgo.smartcraft.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.dimension.SmartDimensionTravel;
import net.smartgo.smartcraft.entity.DarkgoSummoning;
import net.smartgo.smartcraft.entity.DarkgoSummoning.Phase;
import net.smartgo.smartcraft.worldgen.SmartMonument;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

/**
 * Client side of Darkgo's arena summoning: everything is derived from the phase and its start time.
 * The beam climbs to the planet, the planet shakes and reddens, explodes into tumbling fragments, stays gone during
 * the fight and grows back afterwards. {@link SmartMonumentRenderer} asks this class how to draw the planet and its
 * fragments; {@link SmartCorePhysics} whether it is solid.
 */
@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID, value = Dist.CLIENT)
public final class DarkgoSummonClient {
    private DarkgoSummonClient() {}
    private static Phase phase = Phase.IDLE;
    private static long start;

    public static void receive(Phase newPhase, long newStart) { phase = newPhase; start = newStart; }
    @SubscribeEvent public static void loggedOut(ClientPlayerNetworkEvent.LoggingOut event) { phase = Phase.IDLE; }

    private static double since(double time) { return time - start; }

    /** 1 = whole planet, 0 = gone. */
    public static float coreScale(double time) {
        return switch (phase) {
            case IDLE -> 1;
            case RITUAL -> since(time) < DarkgoSummoning.EXPLODE_TICK ? 1 : 0;
            case FIGHT -> 0;
            case REFORM -> { float k = (float) Math.min(1, Math.max(0, since(time) / DarkgoSummoning.REFORM_TICKS)); yield k * k * (3 - 2 * k); }
        };
    }
    /** How red-hot the planet glows before it bursts (0..1). */
    public static float coreHeat(double time) {
        if (phase != Phase.RITUAL) return 0;
        double t = since(time);
        if (t < DarkgoSummoning.BEAM_TICKS) return 0;
        return (float) Math.min(1, (t - DarkgoSummoning.BEAM_TICKS) / (DarkgoSummoning.EXPLODE_TICK - DarkgoSummoning.BEAM_TICKS));
    }
    /** The shaking offset of the planet (grows until it explodes). */
    public static Vec3 coreShake(double time) {
        float heat = coreHeat(time);
        if (heat <= 0) return Vec3.ZERO;
        double a = heat * heat * 4;
        return new Vec3(Math.sin(time * 2.7) * a, Math.sin(time * 3.9 + 1) * a * .6, Math.cos(time * 3.1) * a);
    }
    /** Players can stand on the planet only while it is there. */
    public static boolean coreSolid(double time) { return coreScale(time) > .999F; }

    // ---------------------------------------------------------------- fragments
    public interface FragmentSink { void draw(Vec3 offset, Quaternionf rotation, float half, float alpha); }
    private static final int FRAGMENTS = 56;
    /** Calls {@code sink} for every flying piece of the planet (offsets from its centre). */
    public static void fragments(double time, FragmentSink sink) {
        if (phase != Phase.RITUAL && phase != Phase.FIGHT) return;
        double t = since(time) - DarkgoSummoning.EXPLODE_TICK;
        if (t < 0 || t > DarkgoSummoning.DEBRIS_TICKS) return;
        float fade = (float) Math.min(1, (DarkgoSummoning.DEBRIS_TICKS - t) / 40.0);
        for (int i = 0; i < FRAGMENTS; i++) {
            double h1 = hash(i, 1), h2 = hash(i, 2), h3 = hash(i, 3);
            // a direction on the sphere, a speed and a size per fragment
            double theta = h1 * Math.PI * 2, z = h2 * 2 - 1, r = Math.sqrt(1 - z * z);
            Vec3 dir = new Vec3(r * Math.cos(theta), z, r * Math.sin(theta));
            double speed = 4 + h3 * 7, dist = speed * 30 * (1 - Math.exp(-t / 30.0)) + 60 * h1;
            Vec3 offset = dir.scale(dist).add(0, -0.02 * t * t, 0);
            Quaternionf spin = new Quaternionf().rotateXYZ((float) (t * .05 * (h1 - .5)), (float) (t * .07 * (h2 - .5)), (float) (t * .04 * (h3 - .5)));
            sink.draw(offset, spin, (float) (6 + h2 * 16), fade);
        }
    }
    private static double hash(int i, int salt) {
        int h = i * 374761393 + salt * 668265263; h = (h ^ (h >>> 13)) * 1274126177;
        return ((h ^ (h >>> 16)) >>> 0 & 0x7fffffff) / (double) 0x7fffffff;
    }

    // ---------------------------------------------------------------- the beam
    /**
     * Drawn after the planet (which renders at AFTER_TRANSLUCENT_BLOCKS), so the planet can never paint over the part of
     * the beam in front of it. The beam ends where it enters the tilted cube, not at its centre: when the planet is the
     * distant sky copy (no depth in the world), a beam up to the centre would be drawn flat across its face. An opaque,
     * face-shaded core writes depth and gives it volume; the additive glow wraps it.
     */
    @SubscribeEvent public static void renderBeam(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || phase != Phase.RITUAL) return;
        var mc = Minecraft.getInstance();
        if (mc.level == null || !mc.level.dimension().equals(SmartDimensionTravel.SMART)) return;
        double time = mc.level.getGameTime() + event.getPartialTick(), t = since(time);
        if (t < 0 || t > DarkgoSummoning.EXPLODE_TICK + 6) return;
        Vec3 head = Vec3.atCenterOf(DarkgoSummoning.HEAD);
        double climb = Math.min(1, t / DarkgoSummoning.BEAM_TICKS);
        climb = 1 - Math.pow(1 - climb, 3);
        double top = head.y + (planetEntry(head, time) - head.y) * climb;
        float pulse = (float) (0.75 + 0.25 * Math.sin(time * 0.8));
        float heat = coreHeat(time), flare = t > DarkgoSummoning.EXPLODE_TICK ? (float) Math.max(0, 1 - (t - DarkgoSummoning.EXPLODE_TICK) / 6) : 1;
        Vec3 cam = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack();
        pose.pushPose();
        pose.translate(head.x - cam.x, 0, head.z - cam.z);
        pose.mulPose(com.mojang.math.Axis.YP.rotation((float) (time * 0.05)));
        Matrix4f m = pose.last().pose();
        float y0 = (float) (head.y - cam.y - .2), y1 = (float) (top - cam.y);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.enableDepthTest();
        BufferBuilder b = Tesselator.getInstance().getBuilder();
        // Opaque core: real depth, per-face shading, closed ends. It shrinks (instead of fading) after the burst.
        float coreHalf = (.18F + heat * .25F) * (.85F + .15F * pulse) * flare;
        if (coreHalf > .01F) {
            RenderSystem.disableBlend();
            RenderSystem.depthMask(true);
            RenderSystem.enableCull();
            b.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            solidColumn(b, m, y0, y1, coreHalf, 1F, .93F - heat * .25F, .88F - heat * .3F);
            Tesselator.getInstance().end();
        }
        // Additive glow around it: does not write depth, so the layers never hide each other.
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(com.mojang.blaze3d.platform.GlStateManager.SourceFactor.SRC_ALPHA, com.mojang.blaze3d.platform.GlStateManager.DestFactor.ONE);
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        b.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        // outer dark-red glow, then the hot halo; both thicken as the planet heats up
        column(b, m, y0, y1, (.9F + heat * 1.6F) * pulse, .55F, .02F, .04F, .35F * flare);
        column(b, m, y0, y1, (.35F + heat * .5F) * pulse, 1F, .35F, .3F, .6F * flare);
        Tesselator.getInstance().end();
        RenderSystem.depthMask(true);
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        RenderSystem.enableCull();
        pose.popPose();
    }

    /** World Y where a vertical line up from {@code from} enters the (tilted, spinning) planet, plus one block inside. */
    private static double planetEntry(Vec3 from, double time) {
        Vec3 c = Vec3.atCenterOf(SmartMonument.CENTER).add(coreShake(time));
        Quaternionf inverse = net.smartgo.smartcraft.dimension.SmartCore.rotation(time).conjugate();
        org.joml.Vector3f o = inverse.transform(new org.joml.Vector3f((float) (from.x - c.x), (float) (from.y - c.y), (float) (from.z - c.z)));
        org.joml.Vector3f d = inverse.transform(new org.joml.Vector3f(0, 1, 0));
        float half = SmartMonument.CORE_HALF_SIZE, enter = 0, exit = Float.MAX_VALUE;
        float[] os = {o.x, o.y, o.z}, ds = {d.x, d.y, d.z};
        for (int axis = 0; axis < 3; axis++) {
            if (Math.abs(ds[axis]) < 1.0E-6F) { if (Math.abs(os[axis]) > half) return c.y; continue; }
            float a = (-half - os[axis]) / ds[axis], z = (half - os[axis]) / ds[axis];
            enter = Math.max(enter, Math.min(a, z)); exit = Math.min(exit, Math.max(a, z));
        }
        return enter <= exit ? from.y + enter + 1 : c.y;
    }

    private static void column(BufferBuilder b, Matrix4f m, float y0, float y1, float half, float r, float g, float bl, float a) {
        float[][] c = {{-half, -half}, {half, -half}, {half, half}, {-half, half}};
        for (int i = 0; i < 4; i++) {
            float[] p = c[i], q = c[(i + 1) % 4];
            b.vertex(m, p[0], y0, p[1]).color(r, g, bl, a).endVertex();
            b.vertex(m, q[0], y0, q[1]).color(r, g, bl, a).endVertex();
            b.vertex(m, q[0], y1, q[1]).color(r, g, bl, a * .6F).endVertex();
            b.vertex(m, p[0], y1, p[1]).color(r, g, bl, a * .6F).endVertex();
        }
    }

    /** Closed square prism, outward faces (counter-clockwise from outside), each side slightly differently lit. */
    private static void solidColumn(BufferBuilder b, Matrix4f m, float y0, float y1, float half, float r, float g, float bl) {
        float[][] c = {{-half, -half}, {-half, half}, {half, half}, {half, -half}};
        float[] shade = {.82F, .94F, .78F, 1F};
        for (int i = 0; i < 4; i++) {
            float[] p = c[i], q = c[(i + 1) % 4];
            float s = shade[i];
            b.vertex(m, p[0], y0, p[1]).color(r * s, g * s, bl * s, 1).endVertex();
            b.vertex(m, q[0], y0, q[1]).color(r * s, g * s, bl * s, 1).endVertex();
            b.vertex(m, q[0], y1, q[1]).color(r * s, g * s, bl * s, 1).endVertex();
            b.vertex(m, p[0], y1, p[1]).color(r * s, g * s, bl * s, 1).endVertex();
        }
        for (float[] p : c) { b.vertex(m, p[0], y1, p[1]).color(r, g, bl, 1).endVertex(); }
        for (int i = 3; i >= 0; i--) { b.vertex(m, c[i][0], y0, c[i][1]).color(r * .7F, g * .7F, bl * .7F, 1).endVertex(); }
    }
}
