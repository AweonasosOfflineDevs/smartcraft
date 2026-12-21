package net.smartgo.smartcraft.client.ability;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.api.distmarker.Dist;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.ability.LactoblastBalance;
import net.smartgo.smartcraft.ability.LactoblastGeometry;
import net.smartgo.smartcraft.client.armor.KannodiRig;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Milk jet visuals, recomputed every frame from the caster's interpolated camera direction.
 * Independent from damage (which the server computes every 0.5 s).
 *
 * <p>Two passes: the liquid itself (normal translucency, so it reads as creamy milk, not light), wobbling and
 * gulping along its length with globs racing down it; then a faint additive sheen/halo plus the power-up aura,
 * the release shockwave and the splash flare where the jets hit.
 */
@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID, value = Dist.CLIENT)
final class LactoblastRenderer {
    /** Jet layers: half widths in blocks. */
    private static final float SKIN = .17F, BODY = .1F, SHEEN = .03F, HALO = .32F;
    private static final int MILK = 0xFFFDF6, CREAM = 0xF1E9D6, SHADOW = 0xD9D1C2, WARM = 0xFFF3D8, GOLD = 0xFFC23A, ORANGE = 0xFF8A2A;
    /** Ticks for the jets to reach full length after the release, and for the opening "gush" width to settle. */
    private static final float REACH = 2.5F, GUSH = 7;
    /** Sample spacing along the jet, in blocks. */
    private static final double STEP = .25;
    private static final DustParticleOptions MILK_DUST = new DustParticleOptions(new Vector3f(1F, .99F, .95F), 1.3F);
    private static final DustParticleOptions GOLD_DUST = new DustParticleOptions(new Vector3f(1F, .82F, .3F), 1.1F);
    private static final BlockParticleOption SPLATTER = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.WHITE_CONCRETE.defaultBlockState());
    private static final BlockParticleOption DRIP = new BlockParticleOption(ParticleTypes.FALLING_DUST, Blocks.WHITE_CONCRETE.defaultBlockState());
    private LactoblastRenderer() {}

    private record Jet(KannodiClient.Cast cast, LivingEntity entity, float elapsed, KannodiRig.Pose pose, LactoblastGeometry.Beam[] beams) {}

    @SubscribeEvent public static void frame(TickEvent.RenderTickEvent event) { if (event.phase == TickEvent.Phase.START) KannodiRig.nextFrame(); }

    @SubscribeEvent public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || KannodiClient.CASTS.isEmpty()) return;
        var mc = Minecraft.getInstance(); if (mc.level == null) return;
        long now = AbilityClient.now(); float partial = event.getPartialTick();
        PoseStack pose = event.getPoseStack(); Vec3 camera = event.getCamera().getPosition();
        Quaternionf facing = event.getCamera().rotation();
        List<Jet> jets = new ArrayList<>();
        for (KannodiClient.Cast cast : KannodiClient.CASTS.values()) {
            if (!(mc.level.getEntity(cast.entity) instanceof LivingEntity entity)) continue;
            jets.add(new Jet(cast, entity, now - cast.start + partial, KannodiClient.pose(cast.entity, partial),
                    cast.firing(now) ? KannodiClient.beams(entity, partial) : null));
        }
        if (jets.isEmpty()) return;
        pose.pushPose(); pose.translate(-camera.x, -camera.y, -camera.z);
        var buffers = mc.renderBuffers().bufferSource();
        Matrix4f matrix = pose.last().pose();

        // ---- pass 1: the milk itself
        VertexConsumer milk = buffers.getBuffer(ModerationRenderType.SPECTRAL);
        for (Jet jet : jets) {
            if (jet.beams == null) continue;
            float since = jet.elapsed - LactoblastBalance.CHARGE_TICKS, reach = Mth.clamp(since / REACH, 0, 1);
            float gush = 1 + 1.2F * Math.max(0, 1 - since / GUSH);
            for (int i = 0; i < jet.beams.length; i++) {
                LactoblastGeometry.Beam beam = jet.beams[i];
                if (beam.length() < 1.0E-3) continue;
                Vec3 a = beam.start(), b = a.add(beam.end().subtract(a).scale(reach));
                stream(milk, matrix, a, b, camera, jet.elapsed, i, SKIN * gush, CREAM, .5F, .15F);
                stream(milk, matrix, a, b, camera, jet.elapsed, i, BODY * gush, MILK, .96F, .55F);
                globs(milk, pose, facing, a, b, jet.elapsed, i, gush);
                disc(milk, pose, facing, a, .13F * gush, MILK, .9F, .2F);
                if (beam.blocked() && reach >= 1) {
                    float slosh = .85F + .15F * Mth.sin(jet.elapsed * 2.7F + i);
                    disc(milk, pose, facing, b, .55F * slosh * gush, CREAM, .75F, 0);
                    disc(milk, pose, facing, b, .3F * slosh, MILK, .95F, .3F);
                }
            }
        }
        buffers.endBatch(ModerationRenderType.SPECTRAL);

        // ---- pass 2: additive sheen, aura and blasts
        VertexConsumer glow = buffers.getBuffer(ModerationRenderType.GLOW);
        for (Jet jet : jets) {
            Vec3 feet = jet.entity.getPosition(partial);
            float elapsed = jet.elapsed;
            if (jet.beams != null) {
                float since = elapsed - LactoblastBalance.CHARGE_TICKS, reach = Mth.clamp(since / REACH, 0, 1);
                float gush = 1 + 1.2F * Math.max(0, 1 - since / GUSH);
                // Looking down our own jets: keep the halo subtle so the screen is not washed out.
                boolean own = jet.entity == mc.player && mc.options.getCameraType().isFirstPerson();
                float halo = own ? .5F : 1;
                for (int i = 0; i < jet.beams.length; i++) {
                    LactoblastGeometry.Beam beam = jet.beams[i];
                    if (beam.length() < 1.0E-3) continue;
                    Vec3 a = beam.start(), b = a.add(beam.end().subtract(a).scale(reach));
                    stream(glow, matrix, a, b, camera, elapsed, i, HALO * gush, WARM, .12F * halo, 0);
                    stream(glow, matrix, a, b, camera, elapsed, i, SHEEN, 0xFFFFFF, .35F, 0);
                    if (beam.blocked() && reach >= 1) disc(glow, pose, facing, b, .9F * gush, WARM, .25F, 0);
                }
                // Release shockwave: a flash at the chest and a creamy ring racing out over the ground.
                if (since < 9) {
                    float k = since / 9F, fade = (1 - k) * (1 - k);
                    disc(glow, pose, facing, feet.add(0, 1.0, 0), 1.6F + 2.5F * k, WARM, .55F * fade, 0);
                    disc(glow, pose, facing, feet.add(0, 1.0, 0), .7F + k, 0xFFFFFF, .85F * fade, 0);
                    ring(glow, matrix, feet.add(0, .08, 0), .6F + 5.5F * k, .35F + .5F * k, WARM, .8F * fade);
                }
            } else if (!jet.cast.ended(AbilityClient.now())) {
                // Charging: the golden power-up aura, and four swelling drops of milk on the teats.
                float charge = jet.pose.emitterCharge(), flick = .85F + .15F * Mth.sin(elapsed * 3.7F);
                if (charge <= 0) continue;
                disc(glow, pose, facing, feet.add(0, .95, 0), (.9F + .7F * charge) * flick, GOLD, .22F * charge, 0);
                disc(glow, pose, facing, feet.add(0, .5, 0), (.7F + .6F * charge) * flick, ORANGE, .1F * charge, 0);
                float yaw = jet.entity.getViewYRot(partial);
                for (int i = 0; i < LactoblastBalance.LASERS; i++) {
                    Vec3 at = KannodiRig.emitter(jet.entity, i, feet, yaw);
                    float s = .18F * charge * (.85F + .15F * Mth.sin(elapsed * 2.6F + i));
                    disc(glow, pose, facing, at, s, WARM, .7F, 0); disc(glow, pose, facing, at, s * .45F, 0xFFFFFF, 1F, 0);
                }
            }
        }
        buffers.endBatch(ModerationRenderType.GLOW);
        pose.popPose();
    }

    // ------------------------------------------------------------------ shapes
    /** Perpendicular basis of a direction. */
    private static Vec3[] basis(Vec3 d) {
        Vec3 u = d.cross(Math.abs(d.y) > .95 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).normalize();
        return new Vec3[]{u, d.cross(u)};
    }
    /** Point on the jet's wobbling centre line at distance {@code s}. */
    private static Vec3 centre(Vec3 a, Vec3 d, Vec3[] uv, double s, double length, float time, int index) {
        double amp = .055 * Math.min(1, s / 1.5) * Math.min(1, (length - s) / .6 + .2);
        return a.add(d.scale(s)).add(uv[0].scale(Math.sin(s * 2.1 - time * 3.0 + index) * amp))
                .add(uv[1].scale(Math.cos(s * 1.7 - time * 2.6 + index * 2) * amp));
    }
    /** Liquid stream: thin at the teat, then gulping (width pulses travelling down it) and widening slightly with distance. */
    private static void stream(VertexConsumer out, Matrix4f m, Vec3 a, Vec3 b, Vec3 camera, float time, int index,
            float width, int color, float alpha, float edge) {
        Vec3 dir = b.subtract(a); double length = dir.length();
        if (length < 1.0E-4) return;
        Vec3 d = dir.scale(1 / length); Vec3[] uv = basis(d);
        Vec3 previous = a; float previousWidth = width * .35F;
        for (double s = Math.min(STEP, length); ; s = Math.min(s + STEP, length)) {
            Vec3 point = s >= length ? b : centre(a, d, uv, s, length, time, index);
            float w = width * (float)((.35 + .65 * Math.min(1, s / 1.0)) * (1 + .22 * Math.sin(s * 3.3 - time * 4.2 + index)) * (1 + s * .012));
            ribbon(out, m, previous, point, camera, previousWidth, w, color, alpha, edge);
            previous = point; previousWidth = w;
            if (s >= length) break;
        }
    }
    /** Globs of milk racing down the jet, slightly off its axis. */
    private static void globs(VertexConsumer out, PoseStack pose, Quaternionf facing, Vec3 a, Vec3 b, float time, int index, float gush) {
        Vec3 dir = b.subtract(a); double length = dir.length();
        if (length < 1.5) return;
        Vec3 d = dir.scale(1 / length); Vec3[] uv = basis(d);
        double spacing = 1.7, travel = time * .9 + index * .43;
        for (double k = 0; k < length / spacing; k++) {
            double s = (travel + k * spacing) % length;
            if (s < .8) continue;
            double angle = k * 2.399 + index;
            Vec3 at = centre(a, d, uv, s, length, time, index).add(uv[0].scale(Math.cos(angle) * .09)).add(uv[1].scale(Math.sin(angle) * .09));
            float r = (.07F + .05F * (float)((k * 7.13) % 1)) * gush;
            disc(out, pose, facing, at, r, MILK, .95F, .55F);
            disc(out, pose, facing, at.add(0, -r * .35, 0), r * 1.15F, SHADOW, .25F, 0);
        }
    }
    /** Camera-facing ribbon from a to b; {@code edge} is the alpha at the rims relative to the centre line. */
    private static void ribbon(VertexConsumer out, Matrix4f m, Vec3 a, Vec3 b, Vec3 camera, float wa, float wb, int color, float alpha, float edge) {
        Vec3 dir = b.subtract(a);
        Vec3 sa = side(dir, camera.subtract(a), wa), sb = side(dir, camera.subtract(b), wb);
        if (sa == null || sb == null) return;
        float rim = alpha * edge;
        vertex(out, m, a.add(sa), color, rim); vertex(out, m, a, color, alpha); vertex(out, m, b, color, alpha); vertex(out, m, b.add(sb), color, rim);
        vertex(out, m, a.subtract(sa), color, rim); vertex(out, m, a, color, alpha); vertex(out, m, b, color, alpha); vertex(out, m, b.subtract(sb), color, rim);
    }
    /** Round blob/glow facing the camera; {@code edge} is the rim alpha relative to the centre. */
    private static void disc(VertexConsumer out, PoseStack pose, Quaternionf facing, Vec3 at, float radius, int color, float alpha, float edge) {
        if (radius <= 0 || alpha <= 0) return;
        pose.pushPose(); pose.translate(at.x, at.y, at.z); pose.mulPose(facing);
        Matrix4f m = pose.last().pose();
        int segments = 14; float rim = alpha * edge;
        for (int i = 0; i < segments; i++) {
            float a0 = i * Mth.TWO_PI / segments, a1 = (i + 1) * Mth.TWO_PI / segments;
            vertex(out, m, Vec3.ZERO, color, alpha); vertex(out, m, Vec3.ZERO, color, alpha);
            vertex(out, m, new Vec3(Mth.cos(a0) * radius, Mth.sin(a0) * radius, 0), color, rim);
            vertex(out, m, new Vec3(Mth.cos(a1) * radius, Mth.sin(a1) * radius, 0), color, rim);
        }
        pose.popPose();
    }
    /** Flat shockwave ring on the ground: bright outer edge fading inwards. */
    private static void ring(VertexConsumer out, Matrix4f m, Vec3 centre, float radius, float thickness, int color, float alpha) {
        int segments = 40;
        for (int i = 0; i < segments; i++) {
            float a0 = i * Mth.TWO_PI / segments, a1 = (i + 1) * Mth.TWO_PI / segments;
            float r0 = Math.max(0, radius - thickness), r1 = radius;
            vertex(out, m, centre.add(Mth.cos(a0) * r0, 0, Mth.sin(a0) * r0), color, 0);
            vertex(out, m, centre.add(Mth.cos(a0) * r1, 0, Mth.sin(a0) * r1), color, alpha);
            vertex(out, m, centre.add(Mth.cos(a1) * r1, 0, Mth.sin(a1) * r1), color, alpha);
            vertex(out, m, centre.add(Mth.cos(a1) * r0, 0, Mth.sin(a1) * r0), color, 0);
        }
    }
    private static Vec3 side(Vec3 dir, Vec3 toCamera, float width) {
        Vec3 side = dir.cross(toCamera);
        double length = side.length();
        return length < 1.0E-6 ? null : side.scale(width / length);
    }
    private static void vertex(VertexConsumer out, Matrix4f m, Vec3 v, int color, float alpha) {
        out.vertex(m, (float)v.x, (float)v.y, (float)v.z).color((color >> 16 & 255) / 255F, (color >> 8 & 255) / 255F, (color & 255) / 255F, alpha).endVertex();
    }

    // ------------------------------------------------------------------ particles (client tick)
    /** Charge: power-up aura. Release: blast and a burst of milk. Firing: drips off the jets, splashes, soaked victims. */
    static void particles(LivingEntity entity, KannodiClient.Cast cast, long now) {
        var level = entity.level(); var random = level.random;
        long elapsed = now - cast.start;
        if (cast.ended(now)) return;
        Vec3 feet = entity.position();
        if (!cast.firing(now)) {
            if (elapsed < KannodiRig.CHARGE[0]) return;
            float yaw = entity.getYRot(), charge = Mth.clamp((elapsed - KannodiRig.CHARGE[0]) / (KannodiRig.CHARGE[1] - KannodiRig.CHARGE[0]), 0, 1);
            for (int i = 0; i < LactoblastBalance.LASERS; i++) {
                Vec3 at = KannodiRig.emitter(entity, i, feet, yaw);
                Vec3 offset = new Vec3(random.nextGaussian(), random.nextGaussian(), random.nextGaussian()).normalize().scale(.7);
                Vec3 from = at.add(offset), velocity = offset.scale(-.11);
                level.addParticle(ParticleTypes.END_ROD, from.x, from.y, from.z, velocity.x, velocity.y, velocity.z);
            }
            // Aura: sparks and gold rising around the body, more as the charge builds; the teats start to drip.
            for (int i = 0; i < 1 + (int)(charge * 3); i++) {
                double angle = random.nextDouble() * Math.PI * 2, r = .45 + random.nextDouble() * .35;
                double x = feet.x + Math.cos(angle) * r, y = feet.y + random.nextDouble() * 1.8, z = feet.z + Math.sin(angle) * r;
                level.addParticle(random.nextBoolean() ? ParticleTypes.ELECTRIC_SPARK : GOLD_DUST, x, y, z, 0, .06 + random.nextDouble() * .08, 0);
            }
            if (charge > .4F && random.nextFloat() < charge * .6F) {
                Vec3 at = KannodiRig.emitter(entity, random.nextInt(LactoblastBalance.LASERS), feet, yaw);
                level.addParticle(DRIP, at.x, at.y - .05, at.z, 0, 0, 0);
            }
            if (charge > .5F && random.nextInt(3) == 0)
                level.addParticle(ParticleTypes.CLOUD, feet.x + random.nextGaussian() * .5, feet.y + .05, feet.z + random.nextGaussian() * .5,
                        random.nextGaussian() * .08, .01, random.nextGaussian() * .08);
            return;
        }
        if (!cast.burst) {
            cast.burst = true;
            if (elapsed > LactoblastBalance.CHARGE_TICKS + 4) return; // joined late: no blast replay
            Vec3 chest = feet.add(0, 1, 0);
            level.addParticle(ParticleTypes.FLASH, chest.x, chest.y, chest.z, 0, 0, 0);
            for (int i = 0; i < 32; i++) {
                double angle = i * Math.PI * 2 / 32;
                level.addParticle(ParticleTypes.CLOUD, feet.x, feet.y + .1, feet.z, Math.cos(angle) * .45, .02, Math.sin(angle) * .45);
                Vec3 burst = new Vec3(random.nextGaussian(), random.nextGaussian() * .6 + .3, random.nextGaussian()).normalize().scale(.5);
                level.addParticle(i % 2 == 0 ? SPLATTER : MILK_DUST, chest.x, chest.y, chest.z, burst.x, burst.y, burst.z);
            }
            level.playLocalSound(feet.x, feet.y, feet.z, SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, .55F, 1.6F, false);
            level.playLocalSound(feet.x, feet.y, feet.z, SoundEvents.COW_AMBIENT, SoundSource.PLAYERS, 1.2F, .7F, false);
            level.playLocalSound(feet.x, feet.y, feet.z, SoundEvents.COW_MILK, SoundSource.PLAYERS, 1F, .8F, false);
        }
        LactoblastGeometry.Beam[] beams = KannodiClient.beams(entity, 1F);
        long phase = now + cast.entity;
        for (LactoblastGeometry.Beam beam : beams) {
            if (beam.length() < 1.0E-3) continue;
            // Drips falling off the jet.
            Vec3 along = beam.start().add(beam.end().subtract(beam.start()).scale(random.nextDouble()));
            level.addParticle(DRIP, along.x, along.y - .08, along.z, 0, 0, 0);
            if (phase % 2 == 0) level.addParticle(MILK_DUST, along.x, along.y, along.z, random.nextGaussian() * .02, -.02, random.nextGaussian() * .02);
            if (!beam.blocked()) continue;
            Vec3 end = beam.end();
            // Splash: milk spraying back off whatever it hits.
            for (int i = 0; i < 3; i++) level.addParticle(SPLATTER, end.x, end.y, end.z,
                    random.nextGaussian() * .15, .1 + random.nextDouble() * .2, random.nextGaussian() * .15);
            level.addParticle(MILK_DUST, end.x + random.nextGaussian() * .2, end.y + random.nextGaussian() * .2, end.z + random.nextGaussian() * .2, 0, 0, 0);
            if (phase % 3 == 0) level.addParticle(ParticleTypes.CLOUD, end.x, end.y, end.z, random.nextGaussian() * .05, .05, random.nextGaussian() * .05);
            if ((now - cast.start - LactoblastBalance.CHARGE_TICKS) % LactoblastBalance.DAMAGE_INTERVAL == 0)
                level.addParticle(ParticleTypes.POOF, end.x, end.y, end.z, 0, .05, 0);
        }
        // Whatever stands in the jets gets drenched and hurt.
        var box = LactoblastGeometry.bounds(beams);
        for (var victim : level.getEntitiesOfClass(LivingEntity.class, box, e -> e != entity && e.isAlive())) {
            if (LactoblastGeometry.hitMask(victim.getBoundingBox(), beams) == 0) continue;
            Vec3 at = victim.position().add(0, victim.getBbHeight() * .5, 0);
            for (int i = 0; i < 2; i++) level.addParticle(SPLATTER, at.x + random.nextGaussian() * .25, at.y + random.nextGaussian() * .3,
                    at.z + random.nextGaussian() * .25, random.nextGaussian() * .1, .15, random.nextGaussian() * .1);
            level.addParticle(DRIP, at.x + random.nextGaussian() * .3, at.y + victim.getBbHeight() * .4, at.z + random.nextGaussian() * .3, 0, 0, 0);
            level.addParticle(ParticleTypes.CRIT, at.x, at.y, at.z, random.nextGaussian() * .3, random.nextDouble() * .3, random.nextGaussian() * .3);
        }
    }
}
