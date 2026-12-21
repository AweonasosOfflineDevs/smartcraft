package net.smartgo.smartcraft.client.ability;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

/**
 * The Tajo de la Realidad's cut, on the screen of every player it reaches:
 * <ol>
 * <li>the view freezes and a deformed streak of red light runs across the whole screen, crackling with lightning
 * (until BEAM_END);</li>
 * <li>the streak dies away and the picture is split along it: in the gap, a dark galaxy; cracks run out from it all
 * over the picture, and they are light, not lines: each glows, haloed, pulsing (until BREAK);</li>
 * <li>PUM, as if the glass were struck in the middle: a burst of light from there and the pieces fly out at you,
 * spinning, catching the light like glass, a red and a cyan ghost at their edges; the game shows through.</li>
 * </ol>
 * Everything that shines is drawn as light: full at its centre and fading to nothing at its edge, added onto the
 * picture. Client only; the server just says when.
 */
@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID, value = Dist.CLIENT)
public final class DarkgoShatterClient {
    private DarkgoShatterClient() {}
    /** Seconds. */
    private static final float BEAM_END = .95F, BREAK = 1.95F, END = 4.95F;

    /** A piece: outline on screen, centre, which side of the slash (-1 above, 1 below), how it flies. */
    private record Shard(float[] xs, float[] ys, float cx, float cy, int sideOf, float delay, float speed, float spin, float sheen,
                         float tint, float du, float dv, float flipAxis, float flipRate, float drift) {}
    /** A sliver of glass falling out of the screen. */
    private record Glint(float x, float y, float vx, float vy, float size, float spin, float delay) {}
    private static List<Glint> glints;
    /** A piece of glass falling down over the screen from above: outline round its centre, when and how it falls. */
    private record Falling(float[] ox, float[] oy, float x, float vy, float delay, float spin, float flipRate, float sway) {}
    private static List<Falling> falling;
    private record Star(float u, float v, float size, float rate, float phase, boolean red) {}

    private static long pendingSince, startMs;
    /** The frozen picture: a copy of the screen made on the graphics card (no read-back, no hitch); kept for reuse. */
    private static TextureTarget picture;
    private static List<Shard> shards;
    private static List<Star> stars;
    private static float[] topU, topV, bottomU, bottomV;
    private static float width, height, cx, cy, cos, sin, reach, band;
    private static long seed;
    private static boolean cracked, broke;

    /** The cut reached this player: the picture is taken at the start of the next frame's HUD (the world, no HUD). */
    public static void trigger() { trigger(0); }
    /** The same, {@code delayMs} from now (the view freezes once the cut has been seen). */
    public static void trigger(long delayMs) { pendingSince = Util.getMillis() + delayMs; }

    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        // No HUD drawn (F1): no picture was taken; forget it.
        if (pendingSince != 0 && Util.getMillis() - pendingSince > 1500) pendingSince = 0;
        if (Minecraft.getInstance().level == null) release();
    }

    @SubscribeEvent public static void before(RenderGuiEvent.Pre event) {
        if (pendingSince == 0 || Util.getMillis() < pendingSince) return;
        pendingSince = 0;
        var mc = Minecraft.getInstance();
        release();
        var main = mc.getMainRenderTarget();
        if (picture == null || picture.width != main.width || picture.height != main.height) {
            if (picture != null) picture.destroyBuffers();
            picture = new TextureTarget(main.width, main.height, false, Minecraft.ON_OSX);
        }
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, main.frameBufferId);
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, picture.frameBufferId);
        GlStateManager._glBlitFrameBuffer(0, 0, main.width, main.height, 0, 0, main.width, main.height, GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST);
        // Fully opaque, like a screenshot: the game below must not show through the picture.
        picture.bindWrite(false);
        RenderSystem.colorMask(false, false, false, true);
        RenderSystem.clearColor(0, 0, 0, 1);
        RenderSystem.clear(GL11.GL_COLOR_BUFFER_BIT, Minecraft.ON_OSX);
        RenderSystem.colorMask(true, true, true, true);
        main.bindWrite(true);
        width = event.getWindow().getGuiScaledWidth();
        height = event.getWindow().getGuiScaledHeight();
        seed = mc.level != null ? mc.level.getGameTime() : 0;
        build(RandomSource.create());
        startMs = Util.getMillis();
        mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.PLAYER_ATTACK_SWEEP, .5F, 1));
        mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.LIGHTNING_BOLT_IMPACT, .7F, 1));
    }

    @SubscribeEvent public static void after(RenderGuiEvent.Post event) {
        if (shards == null) return;
        float t = (Util.getMillis() - startMs) / 1000F;
        if (t > END) { release(); return; }
        var sounds = Minecraft.getInstance().getSoundManager();
        if (t > BEAM_END && !cracked) {
            cracked = true;
            sounds.play(SimpleSoundInstance.forUI(SoundEvents.AMETHYST_BLOCK_BREAK, .8F, 1));
            sounds.play(SimpleSoundInstance.forUI(SoundEvents.GLASS_BREAK, .5F, .8F));
        }
        if (t > BREAK && !broke) {
            broke = true;
            sounds.play(SimpleSoundInstance.forUI(SoundEvents.GLASS_BREAK, .7F, 1.2F));
            sounds.play(SimpleSoundInstance.forUI(SoundEvents.GLASS_BREAK, .5F, 1));
            sounds.play(SimpleSoundInstance.forUI(SoundEvents.GENERIC_EXPLODE, .6F, .3F));
        }
        draw(event.getGuiGraphics(), t);
    }

    private static void release() {
        shards = null; stars = null; glints = null; falling = null; cracked = false; broke = false;
    }

    // ---------------------------------------------------------------- the pieces
    /** Screen point of (u along the slash, v across it, positive downwards). */
    private static float sx(float u, float v) { return cx + u * cos - v * sin; }
    private static float sy(float u, float v) { return cy + u * sin + v * cos; }
    private static float vOf(float x, float y) { return -(x - cx) * sin + (y - cy) * cos; }
    /** The streak's middle line: straight. */
    private static float wave(float u) { return 0; }

    /** Rows of pieces above and below the slash, small near it and bigger away from it, corners jittered. */
    private static void build(RandomSource random) {
        float angle = -.14F + random.nextFloat() * .2F;
        cos = Mth.cos(angle); sin = Mth.sin(angle);
        cx = width * (.46F + .08F * random.nextFloat()); cy = height * (.45F + .08F * random.nextFloat());
        reach = Mth.sqrt(width * width + height * height) * .62F;
        band = height * .05F;
        int cols = 12;
        float step = reach * 2 / cols;
        float[] us = new float[cols + 1];
        for (int i = 0; i <= cols; i++) us[i] = -reach + step * i;
        shards = new ArrayList<>();
        topU = new float[cols + 1]; topV = new float[cols + 1]; bottomU = new float[cols + 1]; bottomV = new float[cols + 1];
        for (int i = 0; i <= cols; i++) {
            float jitter = i == 0 || i == cols ? 0 : (random.nextFloat() - .5F) * step * .5F;
            topU[i] = us[i] + jitter;
            bottomU[i] = us[i] + (i == 0 || i == cols ? 0 : (random.nextFloat() - .5F) * step * .5F);
            // A clean, straight gap.
            topV[i] = -band;
            bottomV[i] = band;
        }
        for (int sideOf : new int[]{-1, 1}) {
            float[] prevU = sideOf < 0 ? topU : bottomU, prevV = sideOf < 0 ? topV : bottomV;
            float v = sideOf * band, row = height * .06F;
            while (Math.abs(v) < reach) {
                v += sideOf * row;
                row *= 1.4F;
                float[] nu = new float[cols + 1], nv = new float[cols + 1];
                for (int i = 0; i <= cols; i++) {
                    nu[i] = us[i] + (i == 0 || i == cols ? 0 : (random.nextFloat() - .5F) * step * .8F);
                    nv[i] = v + (random.nextFloat() - .5F) * row * .65F;
                }
                for (int i = 0; i < cols; i++) {
                    float[] qu = {prevU[i], prevU[i + 1], nu[i + 1], nu[i]}, qv = {prevV[i], prevV[i + 1], nv[i + 1], nv[i]};
                    if (random.nextFloat() < .6F) {
                        int[][] tris = random.nextBoolean() ? new int[][]{{0, 1, 2}, {0, 2, 3}} : new int[][]{{0, 1, 3}, {1, 2, 3}};
                        for (int[] tri : tris) add(random, sideOf, new float[]{qu[tri[0]], qu[tri[1]], qu[tri[2]]}, new float[]{qv[tri[0]], qv[tri[1]], qv[tri[2]]});
                    } else add(random, sideOf, qu, qv);
                }
                prevU = nu; prevV = nv;
            }
        }
        glints = new ArrayList<>();
        for (int k = 0; k < 160; k++) {
            float a = random.nextFloat() * Mth.TWO_PI, d = (float)Math.sqrt(random.nextFloat()) * reach * .7F, sp = 150 + random.nextFloat() * 650;
            glints.add(new Glint(cx + Mth.cos(a) * d, cy + Mth.sin(a) * d, Mth.cos(a) * sp, Mth.sin(a) * sp - 250 * random.nextFloat(),
                    1.5F + random.nextFloat() * 5, (random.nextFloat() - .5F) * 30, random.nextFloat() * .15F));
        }
        // After the blow, what is left of the glass along the top of the screen keeps breaking off: a piece at a time,
        // for about two seconds, each one shaking loose and then falling down over the screen.
        falling = new ArrayList<>();
        for (int k = 0; k < 13; k++) {
            int corners = 3 + random.nextInt(3);
            float size = height * (.03F + .12F * (float)Math.pow(random.nextFloat(), 2));
            float[] ox = new float[corners], oy = new float[corners];
            float a0 = random.nextFloat() * Mth.TWO_PI;
            for (int c = 0; c < corners; c++) {
                float a = a0 + Mth.TWO_PI * c / corners + (random.nextFloat() - .5F) * 1.2F, r = size * (.5F + random.nextFloat() * .7F);
                // Long slivers as well as chunks.
                ox[c] = Mth.cos(a) * r * (k % 3 == 0 ? .35F : 1); oy[c] = Mth.sin(a) * r;
            }
            falling.add(new Falling(ox, oy, ((k * 7) % 13 + .2F + random.nextFloat() * .6F) / 13 * width /* spread out, not left to right */, random.nextFloat() * 60, BREAK + .25F + 2F * k / 13 + random.nextFloat() * .12F,
                    (random.nextFloat() - .5F) * 8, (random.nextBoolean() ? 1 : -1) * (2 + random.nextFloat() * 6), (random.nextFloat() - .5F) * 120));
        }
        stars = new ArrayList<>();
        for (int k = 0; k < 220; k++)
            stars.add(new Star(-reach + random.nextFloat() * reach * 2, (random.nextFloat() * 2 - 1) * band * 1.4F, .4F + 1.9F * (float)Math.pow(random.nextFloat(), 3),
                    4 + random.nextFloat() * 8, random.nextFloat() * 6.28F, random.nextFloat() < .25F));
    }
    private static void add(RandomSource random, int sideOf, float[] us, float[] vs) {
        float[] xs = new float[us.length], ys = new float[us.length];
        for (int i = 0; i < us.length; i++) { xs[i] = sx(us[i], vs[i]); ys[i] = sy(us[i], vs[i]); }
        float[][] clipped = clip(xs, ys);
        if (clipped == null) return;
        float mx = 0, my = 0;
        for (int i = 0; i < clipped[0].length; i++) { mx += clipped[0][i]; my += clipped[1][i]; }
        mx /= clipped[0].length; my /= clipped[0].length;
        float away = Mth.sqrt((mx - cx) * (mx - cx) + (my - cy) * (my - cy)) / reach;
        // Some come away at once, some hang on a moment and then drop.
        float delay = BREAK + away * .1F + random.nextFloat() * (random.nextFloat() < .3F ? .3F : .06F);
        float speed = (180 + random.nextFloat() * 260) * (.5F + away);
        float spin = (random.nextBoolean() ? 1 : -1) * (1.5F + random.nextFloat() * 4);
        // Some pieces go cloudy when the crack reaches them: darker, smoky glass, the picture in them a little shifted.
        boolean cloudy = random.nextFloat() < .4F;
        float tint = cloudy ? .35F + random.nextFloat() * .4F : 0;
        float du = cloudy ? (random.nextFloat() - .5F) * 8 : 0, dv = cloudy ? (random.nextFloat() - .5F) * 8 : 0;
        shards.add(new Shard(clipped[0], clipped[1], mx, my, sideOf, delay, speed, spin, random.nextFloat() * 6.28F, tint, du, dv,
                random.nextFloat() * Mth.TWO_PI, (random.nextBoolean() ? 1 : -1) * (3 + random.nextFloat() * 7), (random.nextFloat() - .5F) * 260));
    }
    /** Sutherland–Hodgman against the screen rectangle; null if nothing is left. */
    private static float[][] clip(float[] xs, float[] ys) {
        List<float[]> poly = new ArrayList<>();
        for (int i = 0; i < xs.length; i++) poly.add(new float[]{xs[i], ys[i]});
        for (int edge = 0; edge < 4; edge++) {
            List<float[]> next = new ArrayList<>();
            for (int i = 0; i < poly.size(); i++) {
                float[] p = poly.get(i), q = poly.get((i + 1) % poly.size());
                float dp = inside(edge, p), dq = inside(edge, q);
                if (dp >= 0) next.add(p);
                if ((dp >= 0) != (dq >= 0)) {
                    float k = dp / (dp - dq);
                    next.add(new float[]{p[0] + (q[0] - p[0]) * k, p[1] + (q[1] - p[1]) * k});
                }
            }
            poly = next;
            if (poly.size() < 3) return null;
        }
        float[][] out = new float[2][poly.size()];
        for (int i = 0; i < poly.size(); i++) { out[0][i] = poly.get(i)[0]; out[1][i] = poly.get(i)[1]; }
        return out;
    }
    /** Signed distance inside the screen edge: left, right, top, bottom. */
    private static float inside(int edge, float[] p) {
        return switch (edge) { case 0 -> p[0]; case 1 -> width - p[0]; case 2 -> p[1]; default -> height - p[1]; };
    }

    // ---------------------------------------------------------------- drawing
    private static void draw(GuiGraphics graphics, float t) {
        graphics.flush();
        Matrix4f m = graphics.pose().last().pose();
        BufferBuilder buffer = Tesselator.getInstance().getBuilder();
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        boolean beam = t < BEAM_END + .2F;
        // The gap opens under the bar of light, which then squeezes flat and shows it.
        float open = DarkgoFxClient.BodyMath.smooth((t - BEAM_END + .3F) / .15F);
        float gone = Mth.clamp((t - BREAK) / .35F, 0, 1);
        float[] x = new float[16], y = new float[16];
        // The crack front: it runs out from the slash across the glass in a fifth of a second, fast then slowing.
        float runK = Mth.clamp((t - BEAM_END + .05F) / .22F, 0, 1);
        float spread = (1 - (1 - runK) * (1 - runK)) * reach * 2.6F; // x front(): every crack is through by the end

        // 1. The galaxy in the gap (only once the streak has died away).
        if (open > 0 && gone < 1) {
            RenderSystem.defaultBlendFunc();
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            buffer.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
            float a = (1 - gone) * open;
            for (int i = 0; i + 1 < topU.length; i++)
                quad(buffer, m, sx(topU[i], topV[i] - band * .4F), sy(topU[i], topV[i] - band * .4F), sx(topU[i + 1], topV[i + 1] - band * .4F), sy(topU[i + 1], topV[i + 1] - band * .4F),
                        sx(bottomU[i + 1], bottomV[i + 1] + band * .4F), sy(bottomU[i + 1], bottomV[i + 1] + band * .4F), sx(bottomU[i], bottomV[i] + band * .4F), sy(bottomU[i], bottomV[i] + band * .4F),
                        .02F, 0, .05F, a);
            BufferUploader.drawWithShader(buffer.end());
            RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
            buffer.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
            for (int i = 0; i + 1 < topU.length; i += 1) {
                float u0 = topU[i], u1 = topU[i + 1];
                glow(buffer, m, sx(u0, wave(u0)), sy(u0, wave(u0)), sx(u1, wave(u1)), sy(u1, wave(u1)), band * .9F, .45F, .06F, .4F, .3F * a);
            }
            for (Star s : stars) {
                float twinkle = .45F + .55F * Mth.sin(t * s.rate + s.phase), sa = twinkle * a;
                float px = sx(s.u, wave(s.u) + s.v * .8F), py = sy(s.u, wave(s.u) + s.v * .8F), z = s.size;
                quad(buffer, m, px - z, py, px, py - z, px + z, py, px, py + z, 1, s.red ? .55F : .9F, s.red ? .55F : 1, sa);
                if (z > 1.2F) glow(buffer, m, px - z * 3, py, px + z * 3, py, z * .6F, 1, .9F, 1, .5F * sa);
            }
            BufferUploader.drawWithShader(buffer.end());
        }

        // 2. The picture: whole while the streak runs, then in pieces (parted along the slash, then flying out).
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, picture.getColorTextureId());
        buffer.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_TEX_COLOR);
        if (open <= 0) {
            // (The copy is bottom-up, as the graphics card keeps it.)
            buffer.vertex(m, 0, 0, 0).uv(0, 1).color(1, 1, 1, 1F).endVertex();
            buffer.vertex(m, width, 0, 0).uv(1, 1).color(1, 1, 1, 1F).endVertex();
            buffer.vertex(m, width, height, 0).uv(1, 0).color(1, 1, 1, 1F).endVertex();
            buffer.vertex(m, 0, 0, 0).uv(0, 1).color(1, 1, 1, 1F).endVertex();
            buffer.vertex(m, width, height, 0).uv(1, 0).color(1, 1, 1, 1F).endVertex();
            buffer.vertex(m, 0, height, 0).uv(0, 0).color(1, 1, 1, 1F).endVertex();
        } else for (Shard s : shards) {
            float alpha = place(s, t, open, x, y, 0);
            if (alpha <= 0) continue;
            // Clouded once the crack has gone past it.
            float reached = s.tint > 0 ? Mth.clamp((spread * front(uOf(s.cx, s.cy)) - Math.abs(vOf(s.cx, s.cy))) / (band * 3), 0, 1) : 0;
            float d = s.tint * reached;
            pieces(buffer, m, s, x, y, 1 - d, (1 - d) * .78F, (1 - d) * .82F, alpha, s.du * reached, s.dv * reached);
        }
        BufferUploader.drawWithShader(buffer.end());
        if (broke) {
            // A red and a cyan ghost of each flying piece.
            RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
            buffer.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_TEX_COLOR);
            for (Shard s : shards) {
                if (t <= s.delay) continue;
                float alpha = place(s, t, open, x, y, 8);
                if (alpha > 0) pieces(buffer, m, s, x, y, 1, .1F, .2F, .4F * alpha, 0, 0);
                alpha = place(s, t, open, x, y, -8);
                if (alpha > 0) pieces(buffer, m, s, x, y, .1F, .85F, 1, .35F * alpha, 0, 0);
            }
            BufferUploader.drawWithShader(buffer.end());
        }

        // 3. Light: the glass's sheen, the cracks, the rims of the gap, the streak, the burst.
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        buffer.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        if (open > 0) {
            float pulse = .75F + .25F * Mth.sin(t * 20);
            for (Shard s : shards) {
                float alpha = place(s, t, open, x, y, 0);
                if (alpha <= 0) continue;
                int n = s.xs.length;
                // Glass: a sheen across the piece that moves as it turns.
                float turn = s.spin * Math.max(0, t - s.delay) + s.sheen;
                for (int i = 1; i < n - 1; i++) {
                    int[] tri = {0, i, i + 1};
                    for (int v : tri) {
                        float ang = (float)Math.atan2(s.ys[v] - s.cy, s.xs[v] - s.cx);
                        float shine = Math.max(0, Mth.cos(ang - turn)) * (broke ? .45F : .08F) * alpha;
                        buffer.vertex(m, x[v], y[v], 0).color(1, .92F, .95F, shine).endVertex();
                    }
                }
                for (int i = 0; i < n; i++) {
                    int j = (i + 1) % n;
                    if (onScreenEdge(s.xs[i], s.ys[i], s.xs[j], s.ys[j])) continue;
                    // Like glass: each crack runs along its path, from its end nearer the slash to the far one, and the
                    // front is uneven (some run ahead), a white-hot spark at its tip while it runs.
                    float v0 = Math.abs(vOf(s.xs[i], s.ys[i])), v1 = Math.abs(vOf(s.xs[j], s.ys[j]));
                    int a0 = v0 <= v1 ? i : j, a1 = a0 == i ? j : i;
                    float near = Math.min(v0, v1), far = Math.max(v0, v1);
                    float reachHere = spread * front(uOf((s.xs[i] + s.xs[j]) / 2, (s.ys[i] + s.ys[j]) / 2)) + band;
                    if (reachHere <= near) continue;
                    float k = far - near < 1 ? 1 : Mth.clamp((reachHere - near) / (far - near), 0, 1);
                    float ex = x[a0] + (x[a1] - x[a0]) * k, ey = y[a0] + (y[a1] - y[a0]) * k;
                    float light = alpha * (broke ? 1 - gone * .6F : pulse);
                    jagged(buffer, m, s.xs[a0], s.ys[a0], s.xs[a1], s.ys[a1], x[a0], y[a0], x[a1], y[a1], k, light);
                    if (k < 1) {
                        float dx = x[a1] - x[a0], dy = y[a1] - y[a0], len = Math.max(1, Mth.sqrt(dx * dx + dy * dy));
                        glow(buffer, m, ex - dx / len * 6, ey - dy / len * 6, ex, ey, 5, 1, 1, 1, .9F * alpha);
                    }
                }
            }
            // The rims of the gap burn brightest.
            float a = (1 - gone) * open;
            for (float[][] rim : new float[][][]{{topU, topV}, {bottomU, bottomV}}) for (int i = 0; i + 1 < rim[0].length; i++) {
                float shift = band * (1 - open) * (rim[1] == topV ? 1 : -1);
                float x0 = sx(rim[0][i], rim[1][i] + shift), y0 = sy(rim[0][i], rim[1][i] + shift), x1 = sx(rim[0][i + 1], rim[1][i + 1] + shift), y1 = sy(rim[0][i + 1], rim[1][i + 1] + shift);
                glow(buffer, m, x0, y0, x1, y1, 14, 1, .12F, .1F, .35F * a);
                glow(buffer, m, x0, y0, x1, y1, 4, 1, .4F, .35F, .9F * a);
                glow(buffer, m, x0, y0, x1, y1, 1.4F, 1, 1, 1, a);
            }
        }
        if (beam) streak(buffer, m, t);
        if (broke) { burst(buffer, m, t - BREAK); glints(buffer, m, t - BREAK); rain(buffer, m, t); }
        BufferUploader.drawWithShader(buffer.end());
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();
    }

    /** The deformed streak of red light across the screen, with lightning jumping off it; it dies away at BEAM_END. */
    private static void streak(BufferBuilder b, Matrix4f m, float t) {
        // A thick, straight bar of light; then it squeezes flat (an old TV switching off) and is gone, showing the galaxy.
        float run = DarkgoFxClient.BodyMath.smooth(t / .09F);
        float squash = 1 - DarkgoFxClient.BodyMath.smooth((t - BEAM_END + .1F) / .25F);
        float dying = 1 - Mth.clamp((t - BEAM_END - .1F) / .1F, 0, 1);
        if (dying <= 0) return;
        float head = -reach + 2 * reach * run, h = band * 1.1F * squash + .5F;
        float hum = .95F + .05F * Mth.sin(t * 40);
        // Halo, bright red body, white-hot core.
        glow(b, m, sx(-reach, -h), sy(-reach, -h), sx(head, -h), sy(head, -h), band * 1.2F * squash + 2, 1, .12F, .1F, .5F * dying);
        glow(b, m, sx(-reach, h), sy(-reach, h), sx(head, h), sy(head, h), band * 1.2F * squash + 2, 1, .12F, .1F, .5F * dying);
        bar(b, m, head, h, 1, .3F, .25F, .9F * dying * hum);
        bar(b, m, head, h * .6F, 1, .85F, .8F, .9F * dying * hum);
        bar(b, m, head, h * .3F, 1, 1, 1, dying);
        // The flash as it strikes, and a red cast over everything while it burns.
        float flash = .7F * (1 - Mth.clamp(t / .18F, 0, 1)) + .1F * dying;
        quad(b, m, 0, 0, width, 0, width, height, 0, height, 1, .3F, .25F, flash);
    }
    /** A straight bar along the slash, from the left end to {@code head}, {@code h} each side of the middle. */
    private static void bar(BufferBuilder b, Matrix4f m, float head, float h, float r, float g, float bl, float a) {
        quad(b, m, sx(-reach, -h), sy(-reach, -h), sx(head, -h), sy(head, -h), sx(head, h), sy(head, h), sx(-reach, h), sy(-reach, h), r, g, bl, a);
    }
    /** Lightning jumping off the slash line up to {@code head} along it, new every 50 ms; {@code size} scales its reach. */
    private static void bolts(BufferBuilder b, Matrix4f m, float t, int count, float head, float size, float alpha) {
        RandomSource random = RandomSource.create(seed + (long)(t * 20) * 977);
        for (int k = 0; k < count; k++) {
            float u = -reach + random.nextFloat() * 2 * reach;
            if (u > head) continue;
            float vSide = random.nextBoolean() ? -1 : 1, pu = u, pv = wave(u);
            int steps = 4 + random.nextInt(4);
            for (int s = 0; s < steps; s++) {
                float nu = pu + (random.nextFloat() - .5F) * band * 3 * size, nv = pv + vSide * band * size * (.8F + random.nextFloat() * 1.6F);
                float a = alpha * (1 - s / (float)steps) * (.6F + .4F * random.nextFloat());
                glow(b, m, sx(pu, pv), sy(pu, pv), sx(nu, nv), sy(nu, nv), 5, 1, .2F, .15F, .35F * a);
                glow(b, m, sx(pu, pv), sy(pu, pv), sx(nu, nv), sy(nu, nv), 1.2F, 1, .9F, .85F, a);
                pu = nu; pv = nv;
            }
        }
    }
    /** The glass raining down over the screen: clear pieces, a sheen across them and bright, red-haloed edges. */
    private static void rain(BufferBuilder b, Matrix4f m, float t) {
        if (falling == null) return;
        for (Falling p : falling) {
            float u = t - p.delay;
            if (u <= 0) continue;
            // It hangs at the top a moment, shaking loose, then drops.
            float hang = .18F, fall = Math.max(0, u - hang);
            float shake = u < hang ? Mth.sin(u * 90) * 1.5F : 0;
            float py = height * .04F + p.vy * fall + 1.1F * height * fall * fall, px = p.x + shake + p.sway * fall;
            int n = p.ox.length;
            float extent = 0;
            for (int c = 0; c < n; c++) extent = Math.max(extent, Math.abs(p.oy[c]) + Math.abs(p.ox[c]));
            if (py - extent > height) continue;
            float ang = p.spin * fall, cs = Mth.cos(ang), sn = Mth.sin(ang), flip = Mth.cos(p.flipRate * fall), flat = Math.max(.1F, Math.abs(flip));
            float[] x = new float[n], y = new float[n];
            for (int c = 0; c < n; c++) {
                float lx = p.ox[c] * flat, ly = p.oy[c];
                x[c] = px + lx * cs - ly * sn; y[c] = py + lx * sn + ly * cs;
            }
            // Glass: nearly clear, catching the light as it turns face on.
            float shine = .06F + .3F * (float)Math.pow(Math.abs(flip), 6);
            for (int c = 1; c < n - 1; c++) {
                b.vertex(m, x[0], y[0], 0).color(1, .9F, .92F, shine).endVertex();
                b.vertex(m, x[c], y[c], 0).color(1, .85F, .88F, shine * .4F).endVertex();
                b.vertex(m, x[c + 1], y[c + 1], 0).color(1, .85F, .88F, shine * .4F).endVertex();
            }
            for (int c = 0; c < n; c++) {
                int d = (c + 1) % n;
                glow(b, m, x[c], y[c], x[d], y[d], 4, 1, .15F, .12F, .3F);
                glow(b, m, x[c], y[c], x[d], y[d], 1.1F, 1, .95F, .95F, .45F + .5F * Math.abs(flip));
            }
        }
    }
    /** Slivers and dust of glass bursting out and falling, glinting as they turn. */
    private static void glints(BufferBuilder b, Matrix4f m, float u0) {
        if (glints == null) return;
        for (Glint g : glints) {
            float u = u0 - g.delay;
            if (u <= 0) continue;
            float a = 1 - Mth.clamp((u - .5F) / .6F, 0, 1);
            if (a <= 0) continue;
            float px = g.x + g.vx * u, py = g.y + g.vy * u + 1.8F * height * u * u, z = g.size * (1 + 2 * u);
            float ang = g.spin * u, c = Mth.cos(ang) * z, sn = Mth.sin(ang) * z, shine = .35F + .65F * Math.abs(Mth.sin(g.spin * u * 1.7F));
            b.vertex(m, px + c, py + sn, 0).color(1, .95F, .95F, a * shine).endVertex();
            b.vertex(m, px - sn * .4F, py + c * .4F, 0).color(1, .4F, .35F, a * shine * .6F).endVertex();
            b.vertex(m, px - c, py - sn, 0).color(1, .95F, .95F, a * shine).endVertex();
        }
    }
    /** PUM: a burst of light from the middle, rays shooting out. */
    private static void burst(BufferBuilder b, Matrix4f m, float u) {
        float k = Mth.clamp(u / .45F, 0, 1), fadeOut = 1 - k;
        if (fadeOut <= 0) return;
        RandomSource random = RandomSource.create(seed * 31);
        float length = reach * 2.2F * DarkgoFxClient.BodyMath.smooth(u / .12F);
        for (int i = 0; i < 22; i++) {
            float a = random.nextFloat() * Mth.TWO_PI, w = 6 + random.nextFloat() * 22, l = length * (.5F + random.nextFloat() * .5F);
            float ex = cx + Mth.cos(a) * l, ey = cy + Mth.sin(a) * l, nx = -Mth.sin(a) * w, ny = Mth.cos(a) * w;
            b.vertex(m, cx, cy, 0).color(1, .9F, .9F, .8F * fadeOut).endVertex();
            b.vertex(m, ex + nx, ey + ny, 0).color(1, .2F, .15F, 0).endVertex();
            b.vertex(m, ex - nx, ey - ny, 0).color(1, .2F, .15F, 0).endVertex();
        }
        // The core of the blow, and the flash over the whole screen.
        float r = reach * (.15F + .6F * k);
        int n = 24;
        for (int i = 0; i < n; i++) {
            float a0 = Mth.TWO_PI * i / n, a1 = Mth.TWO_PI * (i + 1) / n;
            b.vertex(m, cx, cy, 0).color(1, 1, 1, fadeOut).endVertex();
            b.vertex(m, cx + Mth.cos(a0) * r, cy + Mth.sin(a0) * r, 0).color(1, .3F, .25F, 0).endVertex();
            b.vertex(m, cx + Mth.cos(a1) * r, cy + Mth.sin(a1) * r, 0).color(1, .3F, .25F, 0).endVertex();
        }
        quad(b, m, 0, 0, width, 0, width, height, 0, height, 1, .5F, .45F, .55F * (1 - Mth.clamp(u / .2F, 0, 1)));
    }
    private static void pieces(BufferBuilder b, Matrix4f m, Shard s, float[] x, float[] y, float r, float g, float bl, float a, float du, float dv) {
        for (int i = 1; i < s.xs.length - 1; i++) for (int v : new int[]{0, i, i + 1})
            b.vertex(m, x[v], y[v], 0).uv((s.xs[v] + du) / width, 1 - (s.ys[v] + dv) / height).color(r, g, bl, a).endVertex();
    }
    /**
     * A crack as glass really breaks: not straight but zigzagging, kinked at random, with little side cracks splitting
     * off it; drawn from a towards b up to k. The shape comes from the crack's place on the screen (o = original
     * corners), so both pieces sharing it draw the same one; it rides along with the pieces (a, b = where they are).
     */
    private static void jagged(BufferBuilder buffer, Matrix4f m, float oax, float oay, float obx, float oby,
                               float ax, float ay, float bx, float by, float k, float light) {
        float dx = bx - ax, dy = by - ay, len = Mth.sqrt(dx * dx + dy * dy);
        if (len < 1) return;
        float nx = -dy / len, ny = dx / len;
        // The same seed whichever way round the crack is met.
        boolean swap = oax > obx || (oax == obx && oay > oby);
        int key = Math.round(swap ? obx : oax) * 73856093 ^ Math.round(swap ? oby : oay) * 19349663
                ^ Math.round(swap ? oax : obx) * 83492791 ^ Math.round(swap ? oay : oby) * 2654435 ^ (int)seed;
        RandomSource random = RandomSource.create(key);
        int steps = Math.max(2, Math.min(5, (int)(len / 26)));
        float[] off = new float[steps + 1];
        for (int i = 1; i < steps; i++) off[i] = (random.nextFloat() - .5F) * Math.min(7, len * .07F);
        if (swap) { float[] r = new float[steps + 1]; for (int i = 0; i <= steps; i++) r[i] = -off[steps - i]; off = r; }
        float px = ax, py = ay;
        for (int i = 1; i <= steps; i++) {
            float f0 = (i - 1) / (float)steps, f1 = i / (float)steps;
            if (f0 >= k) break;
            float f = Math.min(f1, k), w = f1 > k ? (k - f0) / (f1 - f0) : 1;
            float qx = ax + dx * f + nx * Mth.lerp(w, off[i - 1], off[i]), qy = ay + dy * f + ny * Mth.lerp(w, off[i - 1], off[i]);
            float width = .85F + random.nextFloat() * .3F;
            glow(buffer, m, px, py, qx, qy, 9 * width, 1, .12F, .1F, .3F * light);
            glow(buffer, m, px, py, qx, qy, 3.2F * width, 1, .3F, .25F, .85F * light);
            glow(buffer, m, px, py, qx, qy, 1.5F * width, 1, .97F, .95F, light);
            // A small side crack now and then, splitting off and dying out.
            if (random.nextFloat() < .1F && f1 <= k) {
                float side = random.nextBoolean() ? 1 : -1, l = 6 + random.nextFloat() * 12;
                float ang = (random.nextFloat() - .5F) * 1.2F;
                float sx0 = dx / len * Mth.cos(ang) + nx * side * Mth.sin(1.1F + ang), sy0 = dy / len * Mth.cos(ang) + ny * side * Mth.sin(1.1F + ang);
                float sl = Mth.sqrt(sx0 * sx0 + sy0 * sy0);
                float ex = qx + sx0 / sl * l, ey = qy + sy0 / sl * l;
                glow(buffer, m, qx, qy, ex, ey, 2.2F, 1, .3F, .25F, .55F * light);
                glow(buffer, m, qx, qy, ex, ey, .8F, 1, .95F, .9F, .7F * light);
            }
            px = qx; py = qy;
        }
    }
    /** Along the slash. */
    private static float uOf(float x, float y) { return (x - cx) * cos + (y - cy) * sin; }
    /** How far ahead the crack front runs at u along the slash: uneven, the same for the whole break. */
    private static float front(float u) {
        float p = (seed % 97) * .37F;
        return .8F + .2F * Mth.sin(u * .023F + p) + .12F * Mth.sin(u * .071F + p * 2.3F) + .08F * Mth.sin(u * .19F + p * .7F);
    }
    /**
     * Where the piece's corners are at {@code t} (into x, y), shifted {@code shift} pixels sideways; its alpha. While
     * cracked the two sides part along the slash; at the blow each piece flies straight out from the middle, turning
     * and growing as it comes at you.
     */
    private static float place(Shard s, float t, float open, float[] x, float[] y, float shift) {
        float closeGap = band * (1 - open) * -s.sideOf;
        float ox = -sin * closeGap + shift, oy = cos * closeGap;
        float u = Math.max(0, t - s.delay);
        float alpha = 1 - Mth.clamp((u - .7F) / .5F, 0, 1);
        // Broken outwards, out of the screen into the room: each piece pops towards you (growing fast), tumbles over
        // and over (squashed flat as it turns edge on), then drops out of the bottom of the screen.
        float angle = s.spin * u * .6F, c = Mth.cos(angle), sn = Mth.sin(angle), scale = 1 + 1.6F * u + 5.5F * u * u;
        float flip = u > 0 ? Mth.cos(s.flipRate * u) : 1, fa = Mth.cos(s.flipAxis), fb = Mth.sin(s.flipAxis);
        float flat = Math.max(.08F, Math.abs(flip));
        float dx0 = s.cx - cx, dy0 = s.cy - cy, len = Math.max(1, Mth.sqrt(dx0 * dx0 + dy0 * dy0));
        ox += dx0 / len * s.speed * u + s.drift * u;
        oy += dy0 / len * s.speed * u - 220 * u + 1.6F * height * u * u;
        for (int i = 0; i < s.xs.length; i++) {
            float dx = (s.xs[i] - s.cx) * scale, dy = (s.ys[i] - s.cy) * scale;
            // The tumble: squeeze along the flip axis.
            float along = dx * fa + dy * fb, across = -dx * fb + dy * fa;
            along *= flat;
            dx = along * fa - across * fb; dy = along * fb + across * fa;
            x[i] = s.cx + dx * c - dy * sn + ox;
            y[i] = s.cy + dx * sn + dy * c + oy;
        }
        return alpha;
    }
    /** Edges along the border of the screen are cuts of the clipping, not cracks. */
    private static boolean onScreenEdge(float x0, float y0, float x1, float y1) {
        return (x0 < .5F && x1 < .5F) || (y0 < .5F && y1 < .5F) || (x0 > width - .5F && x1 > width - .5F) || (y0 > height - .5F && y1 > height - .5F);
    }
    /** Light along a line: full at the line, fading to nothing {@code w} away on either side. */
    private static void glow(BufferBuilder b, Matrix4f m, float x0, float y0, float x1, float y1, float w, float r, float g, float bl, float a) {
        float dx = x1 - x0, dy = y1 - y0, len = Mth.sqrt(dx * dx + dy * dy);
        if (len < 1.0E-3 || a <= 0) return;
        float nx = -dy / len * w, ny = dx / len * w;
        for (int side = -1; side <= 1; side += 2) {
            float ex = nx * side, ey = ny * side;
            b.vertex(m, x0, y0, 0).color(r, g, bl, a).endVertex();
            b.vertex(m, x1, y1, 0).color(r, g, bl, a).endVertex();
            b.vertex(m, x1 + ex, y1 + ey, 0).color(r, g, bl, 0).endVertex();
            b.vertex(m, x0, y0, 0).color(r, g, bl, a).endVertex();
            b.vertex(m, x1 + ex, y1 + ey, 0).color(r, g, bl, 0).endVertex();
            b.vertex(m, x0 + ex, y0 + ey, 0).color(r, g, bl, 0).endVertex();
        }
    }
    /** Any four corners, as two triangles. */
    private static void quad(BufferBuilder b, Matrix4f m, float x0, float y0, float x1, float y1, float x2, float y2, float x3, float y3,
                             float r, float g, float bl, float a) {
        b.vertex(m, x0, y0, 0).color(r, g, bl, a).endVertex();
        b.vertex(m, x1, y1, 0).color(r, g, bl, a).endVertex();
        b.vertex(m, x2, y2, 0).color(r, g, bl, a).endVertex();
        b.vertex(m, x0, y0, 0).color(r, g, bl, a).endVertex();
        b.vertex(m, x2, y2, 0).color(r, g, bl, a).endVertex();
        b.vertex(m, x3, y3, 0).color(r, g, bl, a).endVertex();
    }
}
