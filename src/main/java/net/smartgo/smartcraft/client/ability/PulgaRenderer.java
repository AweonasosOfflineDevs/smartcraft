package net.smartgo.smartcraft.client.ability;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.ability.PulgaAbility;
import net.smartgo.smartcraft.ability.PulgaBalance;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

/**
 * World-space visuals of La Pulga: the energy ball at Franco's feet (rolling while he runs, set in front of him
 * before the kick), sky-blue/white speed trails, the marker over the enemy that can be dribbled (Franco only),
 * and the rings, flashes and discharge streaks. The flying ball has its own {@link PulgaBallRenderer}.
 */
@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID, value = Dist.CLIENT)
public final class PulgaRenderer {
    static final float BALL = .3F;
    private PulgaRenderer() {}

    private record Ball(Vec3 centre, float yaw, double roll, float glow) {}

    @SubscribeEvent public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        if (PulgaClient.CASTS.isEmpty() && PulgaClient.EFFECTS.isEmpty() && !PulgaClient.promptOpen()) return;
        var mc = Minecraft.getInstance(); if (mc.level == null) return;
        long now = AbilityClient.now(); float partial = event.getPartialTick();
        PoseStack pose = event.getPoseStack(); Vec3 camera = event.getCamera().getPosition();
        Quaternionf facing = event.getCamera().rotation();
        pose.pushPose(); pose.translate(-camera.x, -camera.y, -camera.z);
        Matrix4f m = pose.last().pose();
        var buffers = mc.renderBuffers().bufferSource();

        List<Ball> balls = new ArrayList<>();
        for (PulgaClient.Cast cast : PulgaClient.CASTS.values()) {
            if (!(mc.level.getEntity(cast.entity) instanceof LivingEntity entity)) continue;
            Vec3 feet = entity.getPosition(partial);
            float body = Mth.rotLerp(partial, entity.yBodyRotO, entity.yBodyRot);
            if (cast.intro(partial)) {
                // Under the forward (off-side) foot of the Itoshi Sae lunge.
                Vec3 forward = Vec3.directionFromRotation(0, body), right = new Vec3(-forward.z, 0, forward.x);
                float off = entity.getMainArm() == net.minecraft.world.entity.HumanoidArm.RIGHT ? -1 : 1;
                float snap = Mth.clamp(PulgaClient.saeWeight(cast.introTime(partial)), 0, 1);
                balls.add(new Ball(feet.add(forward.scale(.25 + .4 * snap)).add(right.scale(.13 * off)).add(0, BALL, 0), body, cast.roll, .55F + .6F * snap));
            } else if (cast.running()) {
                Vec3 forward = Vec3.directionFromRotation(0, body);
                balls.add(new Ball(ballAt(cast, entity, partial), body, cast.roll, .55F));
            } else if (cast.shooting() && cast.since(partial) < PulgaBalance.SHOT_KICK_TICK) {
                float t = cast.since(partial);
                float charge = Mth.clamp((t - 4) / (PulgaBalance.SHOT_KICK_TICK - 4), 0, 1);
                Vec3 spot = PulgaAbility.ballSpot(entity);
                // The ball rolls into place in front of the foot during the wind-up.
                float settle = Mth.clamp(t / PulgaBalance.SHOT_PLACE_TICK, 0, 1);
                Vec3 from = feet.add(Vec3.directionFromRotation(0, body).scale(.4)).add(0, BALL, 0);
                balls.add(new Ball(from.lerp(spot.add(0, BALL - .3, 0), settle), body, cast.roll + t * .4, .5F + 1.2F * charge));
            }
        }

        // ---- pass 1: solid balls
        if (!balls.isEmpty()) {
            VertexConsumer solid = buffers.getBuffer(ModerationRenderType.SOLID);
            for (Ball b : balls) sphere(solid, m, b.centre, BALL, b.yaw, b.roll);
            buffers.endBatch(ModerationRenderType.SOLID);
        }

        // ---- pass 2: additive light
        VertexConsumer glow = buffers.getBuffer(ModerationRenderType.GLOW);
        for (Ball b : balls) { disc(glow, pose, facing, b.centre, BALL * 2.2F * b.glow, PulgaClient.SKY, .4F); disc(glow, pose, facing, b.centre, BALL * 1.2F, PulgaClient.WHITE, .25F * b.glow); }
        for (PulgaClient.Cast cast : PulgaClient.CASTS.values()) {
            if (!cast.running() || !(mc.level.getEntity(cast.entity) instanceof LivingEntity entity)) continue;
            trails(glow, m, camera, entity.getPosition(partial), cast);
        }
        marker(glow, m, pose, facing, now, partial);
        effects(glow, m, pose, facing, camera, now, partial);
        buffers.endBatch(ModerationRenderType.GLOW);
        pose.popPose();
    }

    /** Ball centre while running: at his feet, or wherever the current dribble move has sent it. */
    static Vec3 ballAt(PulgaClient.Cast cast, LivingEntity entity, float partial) {
        Vec3 feet = entity.getPosition(partial);
        float body = Mth.rotLerp(partial, entity.yBodyRotO, entity.yBodyRot);
        Vec3 atFeet = feet.add(Vec3.directionFromRotation(0, body).scale(.7)).add(0, BALL, 0);
        float k = cast.dribble(partial);
        if (k < 0) return atFeet;
        float spin = 360 * PulgaMoves.smooth(k / .85F);
        return cast.move.ball(k, atFeet, feet, body, cast.dribbleFrom, cast.dribbleTargetPos, cast.dribbleSide, BALL, spin);
    }

    // ------------------------------------------------------------------ pieces
    /** Speed trails at three heights through Franco's last positions, fading with age. */
    private static void trails(VertexConsumer out, Matrix4f m, Vec3 camera, Vec3 now, PulgaClient.Cast cast) {
        // trail[0] is the end-of-tick position, already AHEAD of the interpolated body being drawn: skip it, and start
        // the ribbons a little behind him so they never run over the body or the ball in front of his feet.
        List<Vec3> points = new ArrayList<>();
        Vec3 back = cast.trail.size() > 1 ? now.subtract(cast.trail.stream().skip(1).findFirst().get()) : Vec3.ZERO;
        back = new Vec3(back.x, 0, back.z);
        points.add(back.lengthSqr() > 1.0E-4 ? now.subtract(back.normalize().scale(.35)) : now);
        cast.trail.stream().skip(1).forEach(points::add);
        if (points.size() < 3 || points.get(0).distanceTo(points.get(points.size() - 1)) < .4) return;
        float[] heights = {.2F, .9F, 1.5F}; int[] colors = {PulgaClient.SKY, PulgaClient.WHITE, PulgaClient.SKY};
        for (int h = 0; h < heights.length; h++) {
            for (int i = 0; i + 1 < points.size(); i++) {
                float a0 = 1 - i / (float)(points.size() - 1), a1 = 1 - (i + 1) / (float)(points.size() - 1);
                Vec3 p = points.get(i).add(0, heights[h], 0), q = points.get(i + 1).add(0, heights[h], 0);
                if (p.distanceToSqr(q) < 1.0E-4) continue;
                ribbon(out, m, p, q, camera, .09F * a0, .09F * a1, colors[h], .55F * a0, .55F * a1);
            }
        }
    }
    /** Marker over the enemy offered for a dribble: spinning ring + chevron, sky blue turning red as time runs out. */
    private static void marker(VertexConsumer out, Matrix4f m, PoseStack pose, Quaternionf facing, long now, float partial) {
        var mc = Minecraft.getInstance();
        if (!PulgaClient.running() || PulgaClient.opportunity == 0 || PulgaClient.opportunityRemaining <= 0
                || !(mc.level.getEntity(PulgaClient.opportunityTarget) instanceof LivingEntity target)) return;
        float left = Mth.clamp((PulgaClient.opportunityRemaining - partial) / PulgaBalance.DRIBBLE_WINDOW, 0, 1);
        boolean open = PulgaClient.promptOpen();
        int color = !open ? 0x9FB4C8 : left > .5F ? PulgaClient.SKY : left > .25F ? 0xF8D86C : 0xFF6979;
        Vec3 base = target.getPosition(partial);
        Vec3 top = base.add(0, target.getBbHeight() + .55 + .08 * Mth.sin((now + partial) * .6F), 0);
        float spin = (now + partial) * .25F;
        ring(out, m, base.add(0, .06, 0), target.getBbWidth() * .9F + .25F, .14F, spin, color, .8F);
        ring(out, m, top, .32F, .07F, -spin * 1.6F, color, .9F);
        // Chevron pointing down at the enemy.
        pose.pushPose(); pose.translate(top.x, top.y + .3, top.z); pose.mulPose(facing);
        Matrix4f c = pose.last().pose();
        float s = .2F * (open ? 1 + .15F * Mth.sin((now + partial) * 1.3F) : 1);
        quad(out, c, new Vec3(-s, s, 0), new Vec3(-s * .55, s, 0), new Vec3(0, -s * .2, 0), new Vec3(0, -s * .75, 0), color, .95F);
        quad(out, c, new Vec3(s * .55, s, 0), new Vec3(s, s, 0), new Vec3(0, -s * .75, 0), new Vec3(0, -s * .2, 0), color, .95F);
        pose.popPose();
    }
    private static void effects(VertexConsumer out, Matrix4f m, PoseStack pose, Quaternionf facing, Vec3 camera, long now, float partial) {
        var mc = Minecraft.getInstance();
        for (PulgaClient.Effect e : PulgaClient.EFFECTS) {
            float age = now - e.start() + partial;
            switch (e.kind()) {
                case PulgaClient.RING -> {
                    float k = Mth.clamp(age / 12F, 0, 1), fade = (1 - k) * (1 - k);
                    ring(out, m, e.at().add(0, .06, 0), .4F + e.size() * k, .35F + .3F * k, 0, PulgaClient.SKY, .85F * fade);
                    ring(out, m, e.at().add(0, .07, 0), .2F + e.size() * .7F * k, .18F, 0, PulgaClient.WHITE, .7F * fade);
                }
                case PulgaClient.FLASH -> {
                    float k = Mth.clamp(age / 8F, 0, 1), fade = (1 - k) * (1 - k);
                    disc(out, pose, facing, e.at(), e.size() * (1 + 1.5F * k), PulgaClient.SKY, .7F * fade);
                    disc(out, pose, facing, e.at(), e.size() * .6F * (1 + k), PulgaClient.WHITE, .95F * fade);
                }
                case PulgaClient.STREAK -> {
                    if (age > 10 || !(mc.level.getEntity(e.from()) instanceof LivingEntity caster)) continue;
                    float fade = 1 - age / 10;
                    Vec3 from = caster.getPosition(partial).add(0, 1, 0);
                    bolt(out, m, camera, from, e.at(), e.from() * 31L + (long)(e.at().x * 7), (long)(age / 2), fade);
                    disc(out, pose, facing, e.at(), .7F * fade, PulgaClient.WHITE, .8F * fade);
                }
                default -> { }
            }
        }
    }
    /** Jagged Flash-style discharge from Franco to a dribbled enemy. */
    private static void bolt(VertexConsumer out, Matrix4f m, Vec3 camera, Vec3 a, Vec3 b, long seed, long frame, float fade) {
        RandomSource r = RandomSource.create(seed * 341873128712L + frame * 132897987541L);
        Vec3 d = b.subtract(a); double length = d.length();
        if (length < .5) return;
        int segments = Math.max(4, (int)(length / .8));
        Vec3 prev = a;
        for (int i = 1; i <= segments; i++) {
            Vec3 p = i == segments ? b : a.add(d.scale(i / (double)segments)).add(r.nextGaussian() * .25, r.nextGaussian() * .25, r.nextGaussian() * .25);
            ribbon(out, m, prev, p, camera, .09F, .09F, PulgaClient.SKY, .6F * fade, .6F * fade);
            ribbon(out, m, prev, p, camera, .035F, .035F, PulgaClient.WHITE, fade, fade);
            prev = p;
        }
    }

    // ------------------------------------------------------------------ primitives (shared with PulgaBallRenderer)
    /** Pentagon centres of a classic football (the 12 vertices of an icosahedron). */
    private static final Vec3[] PATCHES;
    static {
        float g = (1 + Mth.sqrt(5)) / 2; List<Vec3> v = new ArrayList<>();
        for (int a = -1; a <= 1; a += 2) for (int b = -1; b <= 1; b += 2) {
            v.add(new Vec3(0, a, b * g).normalize()); v.add(new Vec3(a, b * g, 0).normalize()); v.add(new Vec3(b * g, 0, a).normalize());
        }
        PATCHES = v.toArray(Vec3[]::new);
    }
    /** Black pentagon, thin grey seam around it, white elsewhere. */
    private static int football(Vec3 n) {
        double best = -1; for (Vec3 p : PATCHES) best = Math.max(best, n.dot(p));
        return best > .935 ? 0x1C1C1F : best > .918 ? 0x8A8A90 : 0xF4F4F2;
    }
    /** Classic black-and-white football, rolling forward around its side axis, lit from above. */
    static void sphere(VertexConsumer out, Matrix4f m, Vec3 centre, float radius, float yaw, double roll) {
        int lat = 18, lon = 32;
        Quaternionf q = new Quaternionf().rotationY((float)Math.toRadians(-yaw)).rotateX((float)roll);
        Quaternionf none = new Quaternionf();
        for (int i = 0; i < lat; i++) {
            float t0 = Mth.PI * i / lat, t1 = Mth.PI * (i + 1) / lat;
            for (int j = 0; j < lon; j++) {
                float p0 = Mth.TWO_PI * j / lon, p1 = Mth.TWO_PI * (j + 1) / lon;
                int color = football(point(none, (t0 + t1) / 2, (p0 + p1) / 2));
                Vec3 a = point(q, t0, p0), b = point(q, t1, p0), c = point(q, t1, p1), d = point(q, t0, p1);
                float light = .72F + .28F * (float)Math.max(0, (a.y + c.y) * .5);
                int shaded = shade(color, light);
                vertex(out, m, centre.add(a.scale(radius)), shaded, 1); vertex(out, m, centre.add(b.scale(radius)), shaded, 1);
                vertex(out, m, centre.add(c.scale(radius)), shaded, 1); vertex(out, m, centre.add(d.scale(radius)), shaded, 1);
            }
        }
    }
    private static Vec3 point(Quaternionf q, float theta, float phi) {
        org.joml.Vector3f v = new org.joml.Vector3f(Mth.sin(theta) * Mth.cos(phi), Mth.cos(theta), Mth.sin(theta) * Mth.sin(phi));
        q.transform(v);
        return new Vec3(v.x, v.y, v.z);
    }
    private static int shade(int color, float k) {
        int r = (int)Math.min(255, (color >> 16 & 255) * k), g = (int)Math.min(255, (color >> 8 & 255) * k), b = (int)Math.min(255, (color & 255) * k);
        return r << 16 | g << 8 | b;
    }
    static void ribbon(VertexConsumer out, Matrix4f m, Vec3 a, Vec3 b, Vec3 camera, float wa, float wb, int color, float alphaA, float alphaB) {
        Vec3 dir = b.subtract(a);
        Vec3 sa = side(dir, camera.subtract(a), wa), sb = side(dir, camera.subtract(b), wb);
        if (sa == null || sb == null) return;
        vertex(out, m, a.add(sa), color, 0); vertex(out, m, a, color, alphaA); vertex(out, m, b, color, alphaB); vertex(out, m, b.add(sb), color, 0);
        vertex(out, m, a.subtract(sa), color, 0); vertex(out, m, a, color, alphaA); vertex(out, m, b, color, alphaB); vertex(out, m, b.subtract(sb), color, 0);
    }
    private static Vec3 side(Vec3 dir, Vec3 toCamera, float width) {
        Vec3 s = dir.cross(toCamera); double l = s.length();
        return l < 1.0E-6 ? null : s.scale(width / l);
    }
    static void disc(VertexConsumer out, PoseStack pose, Quaternionf facing, Vec3 at, float radius, int color, float alpha) {
        if (radius <= 0 || alpha <= 0) return;
        pose.pushPose(); pose.translate(at.x, at.y, at.z); pose.mulPose(facing);
        Matrix4f m = pose.last().pose();
        int n = 14;
        for (int i = 0; i < n; i++) {
            float a0 = i * Mth.TWO_PI / n, a1 = (i + 1) * Mth.TWO_PI / n;
            vertex(out, m, Vec3.ZERO, color, alpha); vertex(out, m, Vec3.ZERO, color, alpha);
            vertex(out, m, new Vec3(Mth.cos(a0) * radius, Mth.sin(a0) * radius, 0), color, 0);
            vertex(out, m, new Vec3(Mth.cos(a1) * radius, Mth.sin(a1) * radius, 0), color, 0);
        }
        pose.popPose();
    }
    /** Flat ring; {@code spin} rotates its dashes. Bright outer edge fading inwards. */
    static void ring(VertexConsumer out, Matrix4f m, Vec3 centre, float radius, float thickness, float spin, int color, float alpha) {
        if (alpha <= 0) return;
        int n = 36;
        for (int i = 0; i < n; i++) {
            float a0 = spin + i * Mth.TWO_PI / n, a1 = spin + (i + 1) * Mth.TWO_PI / n;
            float k = spin != 0 && i % 6 >= 4 ? .25F : 1;
            float r0 = Math.max(0, radius - thickness), r1 = radius;
            vertex(out, m, centre.add(Mth.cos(a0) * r0, 0, Mth.sin(a0) * r0), color, 0);
            vertex(out, m, centre.add(Mth.cos(a0) * r1, 0, Mth.sin(a0) * r1), color, alpha * k);
            vertex(out, m, centre.add(Mth.cos(a1) * r1, 0, Mth.sin(a1) * r1), color, alpha * k);
            vertex(out, m, centre.add(Mth.cos(a1) * r0, 0, Mth.sin(a1) * r0), color, 0);
        }
    }
    private static void quad(VertexConsumer out, Matrix4f m, Vec3 a, Vec3 b, Vec3 c, Vec3 d, int color, float alpha) {
        vertex(out, m, a, color, alpha); vertex(out, m, b, color, alpha); vertex(out, m, c, color, alpha); vertex(out, m, d, color, alpha);
    }
    static void vertex(VertexConsumer out, Matrix4f m, Vec3 v, int color, float alpha) {
        out.vertex(m, (float)v.x, (float)v.y, (float)v.z).color((color >> 16 & 255) / 255F, (color >> 8 & 255) / 255F, (color & 255) / 255F, alpha).endVertex();
    }
}
