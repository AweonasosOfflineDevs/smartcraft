package net.smartgo.smartcraft.client.ability;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.smartgo.smartcraft.entity.Darkgo;
import net.smartgo.smartcraft.entity.DarkgoBalance;
import net.smartgo.smartcraft.entity.DarkgoCube;
import org.joml.Matrix4f;

/**
 * El Cubo over Darkgo's hand: black inside, as if it swallowed the light; its twelve edges burn red-white, with energy
 * running along them; rings of distortion spread from it now and then. Its four cores sit on the side faces: shielded
 * (dim, behind dark energy), exposed (white-hot, pulsing, a ring turning around it) or broken (a dark hole and cracks;
 * the edges burn less with every one). When it runs out of control its edges flicker, cracks of light spread over it
 * and energy leaks out; thrown, it falls on the arena. Drawn from the synched state and cube bits; client only.
 */
public final class DarkgoCubeRenderer {
    private DarkgoCubeRenderer() {}

    /** Edge length now, 0 when there is no cube. */
    private static float size(Darkgo e, float t) {
        return switch (e.state()) {
            case CUBE_RISE -> DarkgoBalance.CUBE_MIN_SIZE * Mth.clamp((t - 20) / 20, 0, 1);
            case CUBE_CHARGE -> DarkgoCube.size(t);
            case CUBE_LOST -> DarkgoCube.lostSize(e.cubeBits()) * (1 + .04F * Mth.sin(t * 2.3F) * t / DarkgoBalance.CUBE_LOST_TICKS);
            case CUBE_THROW -> t < DarkgoBalance.CUBE_IMPACT_AT ? DarkgoCube.throwSize(t) : 0;
            default -> 0;
        };
    }

    public static void render(Darkgo e, float partial, PoseStack pose, MultiBufferSource buffers) {
        if (!e.cubeState()) return;
        float t = e.stateTime(partial), time = e.tickCount + partial, s = size(e, t);
        if (s <= .01F) return;
        float half = s / 2, height = e.getBbHeight();
        double cy = DarkgoCube.lift(height, s);
        // Thrown: it drops on the arena, faster and faster.
        if (e.state() == Darkgo.State.CUBE_THROW && t > DarkgoBalance.CUBE_RELEASE_AT) {
            float k = Mth.clamp((t - DarkgoBalance.CUBE_RELEASE_AT) / (DarkgoBalance.CUBE_IMPACT_AT - DarkgoBalance.CUBE_RELEASE_AT), 0, 1);
            cy = Mth.lerp(k * k, cy, -DarkgoBalance.CUBE_HEIGHT + half);
        }
        // It shakes harder the more it holds (and wildly out of control).
        float shake = switch (e.state()) {
            case CUBE_CHARGE -> .02F + .08F * t / DarkgoBalance.CUBE_CHARGE_TICKS;
            case CUBE_LOST -> .1F + .5F * t / DarkgoBalance.CUBE_LOST_TICKS;
            case CUBE_THROW -> t < DarkgoBalance.CUBE_RELEASE_AT ? .05F + .06F * t / DarkgoBalance.CUBE_RELEASE_AT : .03F;
            default -> .03F;
        } * Math.max(1, s * .3F);
        Vec3 c = new Vec3(Mth.sin(time * 3.7F) * shake, cy + Mth.sin(time * 4.3F + 1) * shake, Mth.sin(time * 5.1F + 2) * shake);
        int bits = e.cubeBits(), destroyed = bits & 15, exposed = bits >> 4 & 7;
        boolean lost = e.state() == Darkgo.State.CUBE_LOST;
        float lostK = lost ? t / DarkgoBalance.CUBE_LOST_TICKS : 0;

        pose.pushPose();
        Matrix4f m = pose.last().pose();
        VertexConsumer dark = buffers.getBuffer(ModerationRenderType.SPECTRAL);
        // Black, swallowing the light.
        Vec3[] corners = corners(c, half);
        int[][] faces = {{0, 1, 2, 3}, {4, 5, 6, 7}, {0, 1, 5, 4}, {1, 2, 6, 5}, {2, 3, 7, 6}, {3, 0, 4, 7}};
        // Fully opaque, with depth: nothing (not even the sky) shows through it.
        VertexConsumer solid = buffers.getBuffer(ModerationRenderType.SOLID);
        for (int[] f : faces) quad(m, solid, corners[f[0]], corners[f[1]], corners[f[2]], corners[f[3]], .01F, 0, .015F, 1);
        dark = buffers.getBuffer(ModerationRenderType.SPECTRAL);
        // The cores' shields: dark energy over the shut ones.
        for (int i = 0; i < 4; i++) {
            if ((destroyed & 1 << i) != 0 || i == exposed) continue;
            Vec3 n = DarkgoCube.face(i), at = c.add(n.scale(half + .05)), u = new Vec3(-n.z, 0, n.x), v = new Vec3(0, 1, 0);
            float r = s * .2F;
            quad(m, dark, at.add(u.scale(r)), at.add(v.scale(r)), at.subtract(u.scale(r)), at.subtract(v.scale(r)), .12F, .02F, .1F, .8F);
        }

        VertexConsumer glow = buffers.getBuffer(ModerationRenderType.GLOW);
        float burn = 1 - .15F * Integer.bitCount(destroyed);
        int[][] edges = {{0, 1}, {1, 2}, {2, 3}, {3, 0}, {4, 5}, {5, 6}, {6, 7}, {7, 4}, {0, 4}, {1, 5}, {2, 6}, {3, 7}};
        RandomSource flicker = RandomSource.create((long)(time * 2) * 131);
        float w = .12F + s * .05F;
        for (int k = 0; k < edges.length; k++) {
            Vec3 p = corners[edges[k][0]], q = corners[edges[k][1]], dir = q.subtract(p).normalize();
            if (lost && flicker.nextFloat() < .2F + .5F * lostK) continue; // out of control: the edges flicker
            Vec3 a1 = perpendicular(dir), a2 = dir.cross(a1).normalize();
            for (Vec3 across : new Vec3[]{a1, a2}) {
                strip(m, glow, p, q, across, w * 3.5F, 1, .1F, .07F, .35F * burn);
                strip(m, glow, p, q, across, w, 1, .35F, .3F, .85F * burn);
                strip(m, glow, p, q, across, w * .3F, 1, .95F, .92F, burn);
            }
            // Energy running along it.
            for (int j = 0; j < 2; j++) {
                float f = ((time * .04F + k * .37F + j * .5F) % 1 + 1) % 1;
                Vec3 at = p.add(q.subtract(p).scale(f)), d0 = dir.scale(s * .06F);
                for (Vec3 across : new Vec3[]{a1, a2}) strip(m, glow, at.subtract(d0), at.add(d0), across, w * 1.6F, 1, .9F, .85F, .9F * burn);
            }
        }
        // The cores.
        for (int i = 0; i < 4; i++) {
            Vec3 n = DarkgoCube.face(i), at = c.add(n.scale(half + .06)), u = new Vec3(-n.z, 0, n.x), v = new Vec3(0, 1, 0);
            float r = s * .14F;
            if ((destroyed & 1 << i) != 0) {
                // Broken: cracks of red light from a dark hole.
                RandomSource cracks = RandomSource.create(i * 7919L + 17);
                for (int b = 0; b < 7; b++) crack(m, glow, at, u, v, n, cracks, r * .6F, half * .9F, 1, .25F, .2F, .7F);
            } else if (i == exposed) {
                float pulse = .75F + .25F * Mth.sin(time * .9F);
                quad(m, glow, at.add(u.scale(r * 1.8F)), at.add(v.scale(r * 1.8F)), at.subtract(u.scale(r * 1.8F)), at.subtract(v.scale(r * 1.8F)), 1, .2F, .15F, .4F * pulse);
                quad(m, glow, at.add(u.scale(r)), at.add(v.scale(r)), at.subtract(u.scale(r)), at.subtract(v.scale(r)), 1, .9F, .85F, pulse);
                // A ring turning around it.
                int seg = 20;
                float ring = r * 2.6F, spin = time * .15F;
                for (int k = 0; k < seg; k += 2) {
                    float a0 = spin + Mth.TWO_PI * k / seg, a1 = spin + Mth.TWO_PI * (k + 1) / seg;
                    Vec3 p0 = at.add(u.scale(Mth.cos(a0) * ring)).add(v.scale(Mth.sin(a0) * ring)), p1 = at.add(u.scale(Mth.cos(a1) * ring)).add(v.scale(Mth.sin(a1) * ring));
                    strip(m, glow, p0, p1, n, w * 1.2F, 1, .6F, .5F, .8F * pulse);
                    strip(m, glow, p0, p1, p1.subtract(at).normalize(), w * .8F, 1, .6F, .5F, .8F * pulse);
                }
            } else {
                quad(m, glow, at.add(u.scale(r * .5F)), at.add(v.scale(r * .5F)), at.subtract(u.scale(r * .5F)), at.subtract(v.scale(r * .5F)), .6F, .05F, .05F, .35F);
            }
        }
        // Rings of distortion spreading from it.
        if (e.state() == Darkgo.State.CUBE_CHARGE || lost) {
            float period = lost ? 12 : 40, k = (time % period) / period;
            ring(m, glow, c, s * (.75F + 1.6F * k), w * 2, .5F * (1 - k));
        }
        // Out of control: cracks of light spreading over it, energy leaking out.
        if (lost) {
            RandomSource cracks = RandomSource.create(99);
            for (int i = 0; i < 4; i++) {
                Vec3 n = DarkgoCube.face(i), at = c.add(n.scale(half + .07)), u = new Vec3(-n.z, 0, n.x), v = new Vec3(0, 1, 0);
                for (int b = 0; b < 6; b++) crack(m, glow, at.add(u.scale((cracks.nextFloat() - .5F) * s * .7F)).add(v.scale((cracks.nextFloat() - .5F) * s * .7F)),
                        u, v, n, cracks, 0, half * lostK, 1, .6F, .55F, .9F);
            }
            RandomSource leaks = RandomSource.create((long)(time / 2) * 37);
            for (int k = 0; k < (int)(6 + 20 * lostK); k++) {
                Vec3 dir = new Vec3(leaks.nextGaussian(), leaks.nextGaussian(), leaks.nextGaussian()).normalize();
                Vec3 from = c.add(dir.scale(half)), to = c.add(dir.scale(half + s * (.3F + lostK) * leaks.nextFloat()));
                strip(m, glow, from, to, perpendicular(dir), w * 2, 1, .4F, .35F, .7F);
            }
        }
        pose.popPose();
    }

    private static Vec3[] corners(Vec3 c, float h) {
        return new Vec3[]{c.add(-h, -h, -h), c.add(h, -h, -h), c.add(h, -h, h), c.add(-h, -h, h),
                c.add(-h, h, -h), c.add(h, h, -h), c.add(h, h, h), c.add(-h, h, h)};
    }
    private static Vec3 perpendicular(Vec3 dir) {
        Vec3 p = dir.cross(new Vec3(0, 1, 0));
        if (p.lengthSqr() < 1.0E-4) p = dir.cross(new Vec3(1, 0, 0));
        return p.normalize();
    }
    /** A jagged crack of light on the face (u, v), from {@code from} (offset by {@code start}) out to {@code reach}. */
    private static void crack(Matrix4f m, VertexConsumer out, Vec3 centre, Vec3 u, Vec3 v, Vec3 n, RandomSource random, float start, float reach,
                              float r, float g, float b, float a) {
        float ang = random.nextFloat() * Mth.TWO_PI;
        Vec3 dir = u.scale(Mth.cos(ang)).add(v.scale(Mth.sin(ang)));
        Vec3 p = centre.add(dir.scale(start));
        int steps = 4;
        for (int i = 0; i < steps; i++) {
            ang += (random.nextFloat() - .5F) * 1.2F;
            dir = u.scale(Mth.cos(ang)).add(v.scale(Mth.sin(ang)));
            Vec3 q = p.add(dir.scale(Math.max(0, reach - start) / steps));
            Vec3 across = n.cross(dir).normalize();
            strip(m, out, p, q, across, .35F, r, g * .3F, b * .3F, a * .4F);
            strip(m, out, p, q, across, .09F, r, g, b, a);
            p = q;
        }
    }
    private static void ring(Matrix4f m, VertexConsumer out, Vec3 c, float radius, float w, float a) {
        int seg = 40;
        for (int i = 0; i < seg; i++) {
            float a0 = Mth.TWO_PI * i / seg, a1 = Mth.TWO_PI * (i + 1) / seg;
            Vec3 p = c.add(Mth.cos(a0) * radius, 0, Mth.sin(a0) * radius), q = c.add(Mth.cos(a1) * radius, 0, Mth.sin(a1) * radius);
            strip(m, out, p, q, p.subtract(c).normalize(), w, 1, .2F, .15F, a);
            strip(m, out, p, q, new Vec3(0, 1, 0), w * .5F, 1, .2F, .15F, a * .6F);
        }
    }
    /** Light along p-q: full on the line, nothing {@code width} away on either side ({@code across}). */
    static void strip(Matrix4f m, VertexConsumer out, Vec3 p, Vec3 q, Vec3 across, float width, float r, float g, float b, float a) {
        Vec3 w = across.scale(width);
        for (int side = -1; side <= 1; side += 2) {
            Vec3 pw = p.add(w.scale(side)), qw = q.add(w.scale(side));
            out.vertex(m, (float)p.x, (float)p.y, (float)p.z).color(r, g, b, a).endVertex();
            out.vertex(m, (float)pw.x, (float)pw.y, (float)pw.z).color(r, g, b, 0).endVertex();
            out.vertex(m, (float)qw.x, (float)qw.y, (float)qw.z).color(r, g, b, 0).endVertex();
            out.vertex(m, (float)q.x, (float)q.y, (float)q.z).color(r, g, b, a).endVertex();
        }
    }
    private static void quad(Matrix4f m, VertexConsumer out, Vec3 a, Vec3 b, Vec3 c, Vec3 d, float r, float g, float bl, float al) {
        for (Vec3 p : new Vec3[]{a, b, c, d}) out.vertex(m, (float)p.x, (float)p.y, (float)p.z).color(r, g, bl, al).endVertex();
    }
}
