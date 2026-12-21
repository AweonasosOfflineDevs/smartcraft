package net.smartgo.smartcraft.client.ability;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.ability.matias.MatiasBalance;
import org.joml.Matrix4f;

/**
 * Darkgo's Tajo de la Realidad in miniature, for Matiasmanco's stolen ability: a square ring of red light opens behind
 * his shoulders, the Steve arm of dark energy comes out of it with the pixel sword (the very pieces of Darkgo's, from
 * {@link DarkgoFxClient}), raises it over the shoulder, holds it trembling and, PUM, sweeps it all the way round him
 * ({@link MatiasBalance#DARKGO_SWORD_HIT}, when the server deals the 20 damage in 10 blocks), leaving a ring of red light.
 */
@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID, value = Dist.CLIENT)
public final class MatiasSwordFx {
    private MatiasSwordFx() {}
    private record Cast(long start, float yaw) {}
    private static final Map<Integer, Cast> CASTS = new HashMap<>();
    private static final int HIT = MatiasBalance.DARKGO_SWORD_HIT, SWING = 6, END = HIT + 24;
    private static final float UPPER = 1.7F, LOWER = 1.7F, THICK = .85F, SWORD = 7.2F;

    public static void start(int entity, float yaw) {
        var mc = Minecraft.getInstance();
        if (mc.level != null) CASTS.put(entity, new Cast(mc.level.getGameTime(), yaw));
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || CASTS.isEmpty()) return;
        var mc = Minecraft.getInstance();
        if (mc.level == null) { CASTS.clear(); return; }
        float partial = event.getPartialTick();
        long now = mc.level.getGameTime();
        CASTS.entrySet().removeIf(e -> now - e.getValue().start() > END || mc.level.getEntity(e.getKey()) == null);
        if (CASTS.isEmpty()) return;
        Vec3 camera = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack();
        pose.pushPose();
        pose.translate(-camera.x, -camera.y, -camera.z);
        Matrix4f m = pose.last().pose();
        var buffers = mc.renderBuffers().bufferSource();
        VertexConsumer solid = buffers.getBuffer(ModerationRenderType.SOLID);
        for (var e : CASTS.entrySet()) draw(m, solid, e.getKey(), e.getValue(), now, partial, false);
        buffers.endBatch(ModerationRenderType.SOLID);
        VertexConsumer glow = buffers.getBuffer(ModerationRenderType.GLOW);
        for (var e : CASTS.entrySet()) draw(m, glow, e.getKey(), e.getValue(), now, partial, true);
        buffers.endBatch(ModerationRenderType.GLOW);
        pose.popPose();
    }

    private static float smooth(float k) { k = Mth.clamp(k, 0, 1); return k * k * (3 - 2 * k); }

    private static void draw(Matrix4f m, VertexConsumer out, int id, Cast c, long now, float partial, boolean glow) {
        var entity = Minecraft.getInstance().level.getEntity(id);
        if (entity == null) return;
        float age = now - c.start() + partial, time = now + partial;
        Vec3 pos = entity.getPosition(partial), up = new Vec3(0, 1, 0);
        float yaw = c.yaw() * Mth.DEG_TO_RAD;
        Vec3 f = new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw)), side = new Vec3(Mth.cos(yaw), 0, Mth.sin(yaw));
        float emerge = smooth(age / 10), raise = smooth((age - 8) / 14), hold = smooth((age - 22) / 8);
        float swing = age < HIT ? 0 : 1 - (float) Math.pow(1 - Mth.clamp((age - HIT) / SWING, 0, 1), 2.6);
        float follow = smooth((age - HIT - SWING) / 8);
        float fade = 1 - smooth((age - END + 8) / 8);
        if (fade <= 0) return;
        // Around him: the arm starts behind (phi = 180°) and sweeps once all the way round and a little more.
        double phi = Math.toRadians(180 + 390 * swing + 12 * follow);
        Vec3 radial = f.scale(Math.cos(phi)).add(side.scale(Math.sin(phi)));
        Vec3 tangent = f.scale(-Math.sin(phi)).add(side.scale(Math.cos(phi)));
        Vec3 centre = pos.add(0, 1.4, 0);
        Vec3 portal = pos.add(f.scale(-.9)).add(0, 2.5, 0);
        Vec3 shoulder = age < HIT ? portal.add(f.scale(-(1 - emerge) * 1.5)) : centre.add(radial.scale(.7)).add(0, 1.0 - .3 * swing, 0);
        float tremble = hold * (1 - swing) * .08F * Mth.sin(time * 2.7F);
        float reach = (age < HIT ? Mth.lerp(raise, 2.6F, 1.3F) : 2.9F) * Math.max(.15F, emerge);
        float height = age < HIT ? Mth.lerp(raise, .4F, 2.6F) + .3F * hold + tremble : Mth.lerp(swing, 2.6F, -.4F);
        Vec3 hand = shoulder.add(radial.scale(reach)).add(up.scale(height * emerge));
        // The sword: up, cocked back over the shoulder, then flat and outwards through the sweep.
        double beta = Math.toRadians(age < HIT ? Mth.lerp(raise, 10, -40) - 8 * hold : Mth.lerp(swing, -40, 95));
        Vec3 blade = up.scale(Math.cos(beta)).add(radial.scale(Math.sin(beta))).add(tangent.scale(-.35 * Math.sin(Math.PI * swing))).normalize();
        // Two bones, the elbow bending down and back.
        double dist = Math.min(hand.distanceTo(shoulder), UPPER + LOWER - .05);
        Vec3 toHand = hand.subtract(shoulder).normalize();
        hand = shoulder.add(toHand.scale(dist));
        Vec3 hint = up.scale(-.6).add(radial.scale(-.5));
        Vec3 bend = hint.subtract(toHand.scale(hint.dot(toHand)));
        bend = bend.lengthSqr() < 1.0E-4 ? up : bend.normalize();
        Vec3 elbow = shoulder.add(toHand.scale(dist / 2)).add(bend.scale(Math.sqrt(Math.max(0, UPPER * UPPER - dist * dist / 4))));
        Vec3 upperDir = elbow.subtract(shoulder).normalize(), lowerDir = hand.subtract(elbow).normalize();
        if (!glow) {
            DarkgoFxClient.box(m, out, shoulder.subtract(upperDir.scale(THICK / 2)), elbow.add(upperDir.scale(THICK / 2)), bend, THICK, .04F, .005F, .06F, .98F * fade);
            DarkgoFxClient.box(m, out, elbow.subtract(lowerDir.scale(THICK / 2)), hand, bend, THICK * .97F, .04F, .005F, .06F, .98F * fade);
        } else {
            float aura = (.22F + .05F * Mth.sin(time * .9F)) * fade;
            DarkgoFxClient.box(m, out, shoulder.subtract(upperDir.scale(THICK / 2)), elbow.add(upperDir.scale(THICK * .6F)), bend, THICK * 1.25F, 1, .1F, .08F, aura);
            DarkgoFxClient.box(m, out, elbow.subtract(lowerDir.scale(THICK * .6F)), hand, bend, THICK * 1.2F, 1, .1F, .08F, aura);
            DarkgoFxClient.boxEdges(m, out, shoulder.subtract(upperDir.scale(THICK / 2)), elbow.add(upperDir.scale(THICK / 2)), bend, THICK, .8F * fade);
            DarkgoFxClient.boxEdges(m, out, elbow.subtract(lowerDir.scale(THICK / 2)), hand, bend, THICK * .97F, .8F * fade);
            // The square of red light it came out of, while it is behind him.
            float ring = emerge * (1 - smooth((age - HIT) / 4)) * fade;
            if (ring > 0) {
                float s = 1.1F * emerge;
                Vec3[] sq = {portal.add(side.scale(s)).add(0, s, 0), portal.add(side.scale(-s)).add(0, s, 0), portal.add(side.scale(-s)).add(0, -s, 0), portal.add(side.scale(s)).add(0, -s, 0)};
                for (int i = 0; i < 4; i++) {
                    Vec3 p = sq[i], q = sq[(i + 1) % 4], across = f.cross(q.subtract(p)).normalize();
                    DarkgoFxClient.glowStrip(m, out, p, q, across, .45F, 1, .1F, .08F, .4F * ring);
                    DarkgoFxClient.glowStrip(m, out, p, q, across, .12F, 1, .8F, .75F, .95F * ring);
                }
            }
            // The cut: a ring of red light where the blade swept round him.
            if (age >= HIT) {
                float trail = Mth.clamp(1 - (age - HIT - SWING) / 16, 0, 1) * fade;
                int steps = 48;
                for (int i = 0; i < steps; i++) {
                    float k0 = i / (float) steps, k1 = (i + 1) / (float) steps;
                    if (k1 > swing) break;
                    Vec3 a0 = arc(centre, f, side, k0), a1 = arc(centre, f, side, k1);
                    Vec3 dir = a1.subtract(a0).normalize(), across = dir.cross(up).cross(dir).normalize();
                    float w = .5F + .3F * Mth.sin(k0 * 17 + 1) * Mth.sin(k0 * 7);
                    float al = trail * (.5F + .5F * k0);
                    DarkgoFxClient.glowStrip(m, out, a0, a1, across, w * 1.6F, 1, .1F, .08F, .3F * al);
                    DarkgoFxClient.glowStrip(m, out, a0, a1, across, w * .6F, 1, .3F, .25F, .85F * al);
                    DarkgoFxClient.glowStrip(m, out, a0, a1, across, w * .25F, 1, .95F, .9F, al);
                }
            }
        }
        Vec3 flat = blade.cross(up);
        if (flat.lengthSqr() < .05) flat = blade.cross(f);
        DarkgoFxClient.pixelSword(m, out, hand, blade, flat.normalize(), SWORD * Math.max(.2F, emerge), glow, fade, time);
    }
    /** A point of the cut's ring round him, a little wavy. */
    private static Vec3 arc(Vec3 centre, Vec3 f, Vec3 side, float k) {
        double phi = Math.toRadians(180 + 390 * k);
        double radius = MatiasBalance.DARKGO_SWORD_RADIUS - .8 + .4 * Math.sin(k * 11);
        return centre.add(f.scale(Math.cos(phi) * radius)).add(side.scale(Math.sin(phi) * radius)).add(0, .3 * Math.sin(k * 9 + 1) - .2, 0);
    }
}
