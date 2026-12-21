package net.smartgo.smartcraft.client.ability;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.smartgo.smartcraft.entity.Darkgo;
import net.smartgo.smartcraft.entity.DarkgoBalance;
import org.joml.Matrix4f;

/**
 * Darkgo's phase 2 aura, Super Saiyan style but black: tongues of dark flame rising around him from the feet to above
 * his head, flickering and streaming upwards; and, like a Super Saiyan 2, small red lightning arcs crackling over his
 * body. Pure client rendering (no entities, no packets): it follows the synched phase and state. During the phase
 * transition it starts faint while he kneels and flares up with the roar.
 */
public final class DarkgoAuraRenderer {
    private DarkgoAuraRenderer() {}
    private static final int TONGUES = 18;

    /** 0 = no aura; 1 = normal; more = flaring (the roar). */
    public static float strength(Darkgo e, float partial) {
        if (e.phase() < 2) return 0;
        // The Forcejeo: the aura dies down while they lock hands and comes back after.
        switch (e.state()) {
            case GRAPPLE_CATCH -> { return 1 - Mth.clamp(e.stateTime(partial) / 6, 0, 1); }
            case GRAPPLE_LOCK -> { return 0; }
            // Phase 3: quiet while his copies are out (they have none) and while he hangs.
            case SPLIT, HUNG -> { return 0; }
            case GRAPPLE_OPEN, GRAPPLE_SMASH -> { return Mth.clamp(e.stateTime(partial) / 15, 0, 1); }
            default -> {}
        }
        if (e.state() != Darkgo.State.TRANSITION) return 1;
        float t = e.stateTime(partial), roar = DarkgoBalance.TRANSITION_KNEEL_TICKS + DarkgoBalance.TRANSITION_ROAR_AT;
        if (t < roar) return .25F + .35F * Mth.clamp(t / roar, 0, 1) + .1F * Mth.sin(t * .9F);
        return 1 + .8F * (1 - Mth.clamp((t - roar) / 25, 0, 1));
    }

    public static void render(Darkgo e, float partial, PoseStack pose, MultiBufferSource buffers) {
        float s = strength(e, partial);
        if (s <= 0) return;
        float time = e.tickCount + partial, height = e.getBbHeight();
        pose.pushPose();
        Matrix4f m = pose.last().pose();
        // Two shells of dark flame: a denser inner one and a wider, fainter outer one.
        VertexConsumer dark = buffers.getBuffer(ModerationRenderType.SPECTRAL);
        flames(m, dark, time, height, .52F, 1.0F, .42F * Math.min(s, 1.4F), 0);
        flames(m, dark, time, height, .78F, 1.25F, .22F * Math.min(s, 1.4F), 7.3F);
        // A dim red glow at the edges of the flames and the red lightning (additive).
        VertexConsumer glow = buffers.getBuffer(ModerationRenderType.GLOW);
        rim(m, glow, time, height, .8F, .12F * Math.min(s, 1.5F));
        lightning(m, glow, e, time, height, s);
        pose.popPose();
    }

    /** Tongues of flame on a ring of radius r: from the feet up past the head, each flickering and streaming up. */
    private static void flames(Matrix4f m, VertexConsumer out, float time, float height, float r, float reach, float alpha, float seed) {
        for (int i = 0; i < TONGUES; i++) {
            float a = Mth.TWO_PI * i / TONGUES + seed;
            float flick = .5F + .5F * Mth.sin(time * .9F + i * 2.1F + seed) * Mth.sin(time * .37F + i * 1.3F);
            float top = height * (reach + .25F * flick);
            float w = .32F + .1F * Mth.sin(time * .5F + i);
            // Each tongue bulges out a little at the waist and narrows to a point that leans with the "wind" upwards.
            float sway = .12F * Mth.sin(time * .6F + i * .8F);
            float cx = Mth.cos(a), cz = Mth.sin(a), tx = -cz, tz = cx;
            int segs = 4;
            for (int k = 0; k < segs; k++) {
                float f0 = k / (float)segs, f1 = (k + 1) / (float)segs;
                float y0 = -.05F + top * f0, y1 = -.05F + top * f1;
                float rr0 = r * (1 + .25F * Mth.sin(f0 * Mth.PI)), rr1 = r * (1 + .25F * Mth.sin(f1 * Mth.PI));
                float w0 = w * (1 - f0 * .85F), w1 = w * (1 - f1 * .85F);
                float s0 = sway * f0 * f0, s1 = sway * f1 * f1;
                float a0 = alpha * (1 - f0 * .7F), a1 = alpha * (1 - f1) * (1 - f1 * .3F);
                float x0 = cx * rr0 + tx * s0, z0 = cz * rr0 + tz * s0, x1 = cx * rr1 + tx * s1, z1 = cz * rr1 + tz * s1;
                v(out, m, x0 - tx * w0, y0, z0 - tz * w0, .02F, .01F, .03F, a0);
                v(out, m, x0 + tx * w0, y0, z0 + tz * w0, .02F, .01F, .03F, a0);
                v(out, m, x1 + tx * w1, y1, z1 + tz * w1, .04F, .01F, .05F, a1);
                v(out, m, x1 - tx * w1, y1, z1 - tz * w1, .04F, .01F, .05F, a1);
            }
        }
    }
    /** A faint red rim low around the feet, pulsing. */
    private static void rim(Matrix4f m, VertexConsumer out, float time, float height, float r, float alpha) {
        int n = 28;
        float pulse = .7F + .3F * Mth.sin(time * .4F);
        for (int i = 0; i < n; i++) {
            float a0 = Mth.TWO_PI * i / n, a1 = Mth.TWO_PI * (i + 1) / n;
            float h0 = height * (.35F + .25F * Mth.abs(Mth.sin(time * .5F + i * 1.7F))), h1 = height * (.35F + .25F * Mth.abs(Mth.sin(time * .5F + (i + 1) * 1.7F)));
            v(out, m, Mth.cos(a0) * r, 0, Mth.sin(a0) * r, .7F, .05F, .03F, alpha * pulse);
            v(out, m, Mth.cos(a1) * r, 0, Mth.sin(a1) * r, .7F, .05F, .03F, alpha * pulse);
            v(out, m, Mth.cos(a1) * r * 1.1F, h1, Mth.sin(a1) * r * 1.1F, .7F, .05F, .03F, 0);
            v(out, m, Mth.cos(a0) * r * 1.1F, h0, Mth.sin(a0) * r * 1.1F, .7F, .05F, .03F, 0);
        }
    }
    /** SSJ2 sparks: 2 or 3 jagged red arcs over the body, a new set every couple of ticks, now and then none. */
    private static void lightning(Matrix4f m, VertexConsumer out, Darkgo e, float time, float height, float s) {
        int frame = (int)(time / 2);
        RandomSource random = RandomSource.create(e.getId() * 31L + frame);
        if (random.nextFloat() > .55F + .3F * Math.min(1, s - 1 + .3F)) return;
        int arcs = 2 + random.nextInt(s > 1.2F ? 3 : 2);
        for (int arc = 0; arc < arcs; arc++) {
            float a = random.nextFloat() * Mth.TWO_PI, y = height * (.15F + random.nextFloat() * .8F), r = .35F + random.nextFloat() * .25F;
            float px = Mth.cos(a) * r, py = y, pz = Mth.sin(a) * r;
            int steps = 4 + random.nextInt(3);
            for (int i = 0; i < steps; i++) {
                a += (random.nextFloat() - .5F) * .9F;
                r = Mth.clamp(r + (random.nextFloat() - .5F) * .2F, .3F, .7F);
                float nx = Mth.cos(a) * r, ny = py + (random.nextFloat() - .45F) * .35F, nz = Mth.sin(a) * r;
                bolt(m, out, px, py, pz, nx, ny, nz, .07F, 1, .12F, .08F, .85F);
                bolt(m, out, px, py, pz, nx, ny, nz, .025F, 1, .75F, .7F, .9F);
                px = nx; py = ny; pz = nz;
            }
        }
    }
    private static void bolt(Matrix4f m, VertexConsumer out, float x0, float y0, float z0, float x1, float y1, float z1, float w, float r, float g, float b, float a) {
        float h = w / 2;
        v(out, m, x0 - h, y0, z0, r, g, b, a); v(out, m, x0 + h, y0, z0, r, g, b, a); v(out, m, x1 + h, y1, z1, r, g, b, a); v(out, m, x1 - h, y1, z1, r, g, b, a);
        v(out, m, x0, y0 - h, z0, r, g, b, a); v(out, m, x0, y0 + h, z0, r, g, b, a); v(out, m, x1, y1 + h, z1, r, g, b, a); v(out, m, x1, y1 - h, z1, r, g, b, a);
        v(out, m, x0, y0, z0 - h, r, g, b, a); v(out, m, x0, y0, z0 + h, r, g, b, a); v(out, m, x1, y1, z1 + h, r, g, b, a); v(out, m, x1, y1, z1 - h, r, g, b, a);
    }
    private static void v(VertexConsumer out, Matrix4f m, float x, float y, float z, float r, float g, float b, float a) {
        out.vertex(m, x, y, z).color(r, g, b, a).endVertex();
    }
}
