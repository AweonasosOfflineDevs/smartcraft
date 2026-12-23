package net.smartgo.smartcraft.client.ability;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.network.AbilityNetwork;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Darkgo's attack effects in the world: red warnings on the ground (a circle or a strip) that fill up as the blow
 * approaches and flash white just before it lands; purple-white lightning bolts; and the spikes of the Caída del
 * Servidor, which crack the ground, burst out (textures/entity/darkgo_spike.png) and sink back.
 */
@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID, value = Dist.CLIENT)
public final class DarkgoFxClient {
    private DarkgoFxClient() {}
    /** Same values as the server's DarkgoAttacks.FX_*. */
    private static final int WARN_CIRCLE = 0, WARN_LINE = 1, BOLT = 2, SPIKE = 3, WARN_SQUARE = 4, WARN_ARC = 5, SLASH = 6,
            COLUMN = 7, SHADOW = 8, CRACK = 9, RIFT = 10, DOME = 11, SHATTER = 12, SHADOW_END = 13, WAVE = 14, RIFT_END = 15,
            CUBE_ORB = 16, CUBE_BEAM = 17, CUBE_BOOM = 18, CORE_BREAK = 19, CUBE_NUKE = 20;
    private static final DustParticleOptions BLACK = new DustParticleOptions(new Vector3f(.04F, .02F, .05F), 1.6F);
    private static final DustParticleOptions RED = new DustParticleOptions(new Vector3f(.9F, .08F, .05F), 1.1F);
    private static final ResourceLocation DARKGO_TEXTURE = ResourceLocation.fromNamespaceAndPath(SmartCraft.MOD_ID, "textures/entity/darkgo.png");
    /** The model the shadows are drawn with (baked on first use). */
    private static net.smartgo.smartcraft.client.DarkgoRenderer.Model ghost;
    /** Warnings are slabs of light this tall, so snow layers, carpets or uneven floor cannot hide them. */
    private static final float WARN_HEIGHT = .32F;
    private static final ResourceLocation SPIKE_TEXTURE = ResourceLocation.fromNamespaceAndPath(SmartCraft.MOD_ID, "textures/entity/darkgo_spike.png");
    private static final DustParticleOptions DARK = new DustParticleOptions(new Vector3f(.3F, .05F, .35F), 1.2F);
    private static final int SPIKE_RISE = 3, SPIKE_HOLD = 12, SPIKE_SINK = 6;

    /** {kind, x, y, z, x2, z2, size, start, end, seed} */
    private record Fx(int kind, double x, double y, double z, double x2, double z2, float size, long start, long end, long seed) {}
    private static final List<Fx> WARNINGS = new ArrayList<>(), BOLTS = new ArrayList<>(), SPIKES = new ArrayList<>(),
            COLUMNS = new ArrayList<>(), SHADOWS = new ArrayList<>(), CRACKS = new ArrayList<>(),
            RIFTS = new ArrayList<>(), DOMES = new ArrayList<>(), WAVES = new ArrayList<>(), CUBE_FX = new ArrayList<>();
    /** A white-red flash over the whole screen (El Cubo's explosions): game time it started and how strong. */
    private static long flashStart = Long.MIN_VALUE;
    private static float flashStrength;
    /**
     * El Cubo thrown: it goes off like a nuclear bomb. When (game time) and where it went off, the reach of its kill
     * wave, and how hard it hits this player (white-out, quake): 1 close, 0 far away.
     */
    private static long nukeStart = Long.MIN_VALUE;
    private static Vec3 nukeAt = Vec3.ZERO;
    private static float nukeRange, nukeStrength;
    /** The blast wave seen on the ground: out to NUKE_WAVE_REACH × the kill range in NUKE_WAVE_TICKS; white-out timings. */
    private static final float NUKE_WAVE_REACH = 2.2F;
    private static final int NUKE_WAVE_TICKS = 55, NUKE_WHITE_HOLD = 30, NUKE_WHITE_FADE = 90, NUKE_QUAKE_TICKS = 110;
    /** The rift stays this long after the cut (the sword swings out, then it all closes). */
    private static final int RIFT_AFTER = 40;
    private static final RandomSource RANDOM = RandomSource.create();

    public static void fx(AbilityNetwork.DarkgoFx m) {
        var mc = Minecraft.getInstance();
        if (mc.level == null) return;
        long now = mc.level.getGameTime();
        switch (m.kind()) {
            case SLASH -> BOLTS.add(new Fx(SLASH, m.x(), m.y(), m.z(), m.x2(), m.z2(), m.size(), now, now + Math.max(1, m.ticks()), 0));
            case WARN_CIRCLE, WARN_LINE, WARN_SQUARE, WARN_ARC -> WARNINGS.add(new Fx(m.kind(), m.x(), m.y(), m.z(), m.x2(), m.z2(), m.size(), now, now + Math.max(1, m.ticks()), 0));
            case BOLT -> {
                BOLTS.add(new Fx(BOLT, m.x(), m.y(), m.z(), 0, 0, m.size(), now, now + Math.max(1, m.ticks()), RANDOM.nextLong()));
                mc.level.playLocalSound(m.x(), m.y(), m.z(), SoundEvents.LIGHTNING_BOLT_IMPACT, SoundSource.HOSTILE, 1.4F, .8F + RANDOM.nextFloat() * .4F, false);
                if (RANDOM.nextInt(4) == 0) mc.level.playLocalSound(m.x(), m.y(), m.z(), SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.HOSTILE, .35F, 1.4F, false);
                for (int i = 0; i < 12; i++)
                    mc.level.addParticle(ParticleTypes.ELECTRIC_SPARK, m.x(), m.y() + .1, m.z(), RANDOM.nextGaussian() * .3, RANDOM.nextDouble() * .4, RANDOM.nextGaussian() * .3);
                mc.level.addParticle(ParticleTypes.FLASH, m.x(), m.y() + .5, m.z(), 0, 0, 0);
            }
            // Spikes: start = when it bursts out.
            case SPIKE -> SPIKES.add(new Fx(SPIKE, m.x(), m.y(), m.z(), now, 0, m.size(), now + m.ticks(), now + m.ticks() + SPIKE_RISE + SPIKE_HOLD + SPIKE_SINK, RANDOM.nextLong()));
            // Phase 2: a column of dark energy (it rises now), a shadow of Darkgo (x2 = facing, z2 = ticks of its stance), cracks.
            case COLUMN -> {
                COLUMNS.add(new Fx(COLUMN, m.x(), m.y(), m.z(), 0, 0, m.size(), now, now + Math.max(4, m.ticks()), RANDOM.nextLong()));
                for (int i = 0; i < 10; i++) {
                    mc.level.addParticle(BLACK, m.x() + RANDOM.nextGaussian() * .4, m.y() + RANDOM.nextDouble() * 4, m.z() + RANDOM.nextGaussian() * .4, 0, .15, 0);
                    mc.level.addParticle(RED, m.x() + RANDOM.nextGaussian() * .3, m.y() + RANDOM.nextDouble() * 3, m.z() + RANDOM.nextGaussian() * .3, 0, .1, 0);
                }
                mc.level.playLocalSound(m.x(), m.y(), m.z(), SoundEvents.EVOKER_FANGS_ATTACK, SoundSource.HOSTILE, .9F, .5F + RANDOM.nextFloat() * .2F, false);
            }
            case SHADOW -> SHADOWS.add(new Fx(SHADOW, m.x(), m.y(), m.z(), m.x2(), m.z2(), m.size(), now, now + Math.max(1, m.ticks()), RANDOM.nextLong()));
            case CRACK -> CRACKS.add(new Fx(CRACK, m.x(), m.y(), m.z(), 0, 0, m.size(), now, now + Math.max(1, m.ticks()), RANDOM.nextLong()));
            // Tajo de la Realidad: the tear behind him (x2 = his facing; z2 = ticks until the cut), the domes, the rings.
            case RIFT -> RIFTS.add(new Fx(RIFT, m.x(), m.y(), m.z(), m.x2(), m.ticks(), m.size(), now, now + m.ticks() + RIFT_AFTER, RANDOM.nextLong()));
            case DOME -> {
                DOMES.add(new Fx(DOME, m.x(), m.y(), m.z(), 0, 0, m.size(), now, now + Math.max(1, m.ticks()), RANDOM.nextLong()));
                mc.level.playLocalSound(m.x(), m.y(), m.z(), SoundEvents.BEACON_ACTIVATE, SoundSource.HOSTILE, 1.2F, 1.6F, false);
            }
            case WAVE -> WAVES.add(new Fx(WAVE, m.x(), m.y(), m.z(), 0, 0, m.size(), now, now + Math.max(1, m.ticks()), RANDOM.nextLong()));
            case SHADOW_END -> {
                SHADOWS.removeIf(s -> Math.abs(s.x - m.x()) < .7 && Math.abs(s.z - m.z()) < .7 && Math.abs(s.y - m.y()) < 1.5);
                for (int i = 0; i < 24; i++)
                    mc.level.addParticle(BLACK, m.x() + RANDOM.nextGaussian() * .3, m.y() + RANDOM.nextDouble() * 2, m.z() + RANDOM.nextGaussian() * .3,
                            RANDOM.nextGaussian() * .08, .05, RANDOM.nextGaussian() * .08);
            }
            // The guards all fell: the portal collapses into black smoke, no arm, no cut; the domes go.
            case RIFT_END -> {
                for (Fx r : RIFTS) {
                    Tear t = tear(r, now - r.start);
                    for (int i = 0; i < t.top().length; i++) for (Vec3 p : new Vec3[]{t.top()[i], t.mid()[i], t.bottom()[i]})
                        mc.level.addAlwaysVisibleParticle(i % 2 == 0 ? ParticleTypes.SQUID_INK : BLACK, true, p.x, p.y, p.z,
                                RANDOM.nextGaussian() * .2, RANDOM.nextGaussian() * .2, RANDOM.nextGaussian() * .2);
                    mc.level.playLocalSound(r.x, r.y, r.z, SoundEvents.GLASS_BREAK, SoundSource.HOSTILE, 3, .4F, false);
                }
                RIFTS.clear();
                DOMES.clear();
                WAVES.clear();
            }
            // El Cubo: an orb (from the cube to x2, size = landing y, z2), a beam (cube to the strip x,size,z - x2,size,z2),
            // an explosion (size = radius), a core breaking.
            case CUBE_ORB, CUBE_BEAM -> {
                CUBE_FX.add(new Fx(m.kind(), m.x(), m.y(), m.z(), m.x2(), m.z2(), m.size(), now, now + Math.max(1, m.ticks()), RANDOM.nextLong()));
                if (m.kind() == CUBE_BEAM) for (int i = 0; i < 20; i++) {
                    double k = RANDOM.nextDouble();
                    mc.level.addParticle(ParticleTypes.ELECTRIC_SPARK, Mth.lerp(k, m.x(), m.x2()), m.size() + .2, Mth.lerp(k, m.z(), m.z2()), 0, .2, 0);
                }
            }
            case CUBE_BOOM -> {
                CUBE_FX.add(new Fx(CUBE_BOOM, m.x(), m.y(), m.z(), 0, 0, m.size(), now, now + Math.max(1, m.ticks()), RANDOM.nextLong()));
                for (int i = 0; i < 80; i++) {
                    Vec3 dir = new Vec3(RANDOM.nextGaussian(), RANDOM.nextGaussian(), RANDOM.nextGaussian()).normalize().scale(.5 + RANDOM.nextDouble() * m.size() * .08);
                    mc.level.addAlwaysVisibleParticle(i % 2 == 0 ? BLACK : RED, true, m.x(), m.y(), m.z(), dir.x, dir.y, dir.z);
                }
                var player = mc.player;
                if (player != null) {
                    double dist = player.position().distanceTo(new Vec3(m.x(), m.y(), m.z()));
                    float k = (float)Mth.clamp(1 - dist / (m.size() * 4), 0, 1);
                    if (k > 0) { flashStart = now; flashStrength = .4F + .6F * k; }
                }
                mc.level.playLocalSound(m.x(), m.y(), m.z(), SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.HOSTILE, 6, .5F, false);
            }
            case CUBE_NUKE -> {
                CUBE_FX.add(new Fx(CUBE_NUKE, m.x(), m.y(), m.z(), 0, 0, m.size(), now, now + Math.max(1, m.ticks()), RANDOM.nextLong()));
                nukeStart = now;
                nukeAt = new Vec3(m.x(), m.y(), m.z());
                nukeRange = m.size();
                var player = mc.player;
                double dist = player == null ? 0 : player.position().distanceTo(nukeAt);
                nukeStrength = (float)Mth.clamp(1 - (dist - m.size() * 2) / (m.size() * 4), 0, 1);
                for (int i = 0; i < 300; i++) {
                    Vec3 dir = new Vec3(RANDOM.nextGaussian(), Math.abs(RANDOM.nextGaussian()), RANDOM.nextGaussian()).normalize().scale(1 + RANDOM.nextDouble() * 4);
                    mc.level.addAlwaysVisibleParticle(i % 3 == 0 ? ParticleTypes.END_ROD : i % 3 == 1 ? RED : BLACK, true, m.x(), m.y() + 2, m.z(), dir.x, dir.y, dir.z);
                }
                for (int i = 0; i < 40; i++)
                    mc.level.addAlwaysVisibleParticle(ParticleTypes.EXPLOSION_EMITTER, true, m.x() + RANDOM.nextGaussian() * 12, m.y() + 1 + RANDOM.nextDouble() * 20, m.z() + RANDOM.nextGaussian() * 12, 0, 0, 0);
                if (player != null) {
                    // The flash comes first, in silence but for a crack; the roar arrives with the blast wave (see tick).
                    Vec3 ear = player.getEyePosition();
                    mc.level.playLocalSound(ear.x, ear.y, ear.z, SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.HOSTILE, 4, .5F, false);
                    mc.level.playLocalSound(ear.x, ear.y, ear.z, SoundEvents.BEACON_DEACTIVATE, SoundSource.HOSTILE, 4, .5F, false);
                }
            }
            case CORE_BREAK -> {
                for (int i = 0; i < 40; i++)
                    mc.level.addAlwaysVisibleParticle(i % 3 == 0 ? ParticleTypes.END_ROD : RED, true, m.x(), m.y(), m.z(),
                            RANDOM.nextGaussian() * .35, RANDOM.nextGaussian() * .35, RANDOM.nextGaussian() * .35);
                mc.level.addParticle(ParticleTypes.FLASH, m.x(), m.y(), m.z(), 0, 0, 0);
            }
            case 21, 22, 23, 24 -> DarkgoPhaseThreeClient.fx(m);
            case SHATTER -> {
                var player = mc.player;
                if (player != null && player.isAlive() && !player.isSpectator() && player.position().distanceTo(new Vec3(m.x(), m.y(), m.z())) <= m.size())
                    DarkgoShatterClient.trigger(net.smartgo.smartcraft.entity.DarkgoBalance.RIFT_FREEZE_DELAY_TICKS * 50L);
            }
            default -> {}
        }
    }

    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        var level = Minecraft.getInstance().level;
        if (level == null) { nukeStart = Long.MIN_VALUE; WARNINGS.clear(); BOLTS.clear(); SPIKES.clear(); COLUMNS.clear(); SHADOWS.clear(); CRACKS.clear(); RIFTS.clear(); DOMES.clear(); WAVES.clear(); CUBE_FX.clear(); return; }
        long now = level.getGameTime();
        for (Fx f : CUBE_FX) if (f.kind == CUBE_ORB && now == f.end) {
            // The orb lands: it bursts.
            for (int i = 0; i < 16; i++)
                level.addParticle(i % 2 == 0 ? BLACK : RED, f.x2, f.size + .5, f.z2, RANDOM.nextGaussian() * .3, RANDOM.nextDouble() * .4, RANDOM.nextGaussian() * .3);
            level.addParticle(ParticleTypes.FLASH, f.x2, f.size + .5, f.z2, 0, 0, 0);
        }
        nukeTick(level, now);
        CUBE_FX.removeIf(f -> now > f.end || now < f.start - 200);
        RIFTS.removeIf(r -> now > r.end || now < r.start - 200);
        DOMES.removeIf(r -> now > r.end || now < r.start - 200);
        WAVES.removeIf(r -> now > r.end || now < r.start - 200);
        for (Fx r : RIFTS) {
            float age = now - r.start;
            // Reality shatters: glass breaking across the sky, a deep boom.
            if (now - r.start == (long)RIFT_OPEN_AT) {
                level.playLocalSound(r.x, r.y, r.z, SoundEvents.GLASS_BREAK, SoundSource.HOSTILE, 6, .5F, false);
                level.playLocalSound(r.x, r.y, r.z, SoundEvents.GENERIC_EXPLODE, SoundSource.HOSTILE, 5, .45F, false);
                level.playLocalSound(r.x, r.y, r.z, SoundEvents.AMETHYST_BLOCK_BREAK, SoundSource.HOSTILE, 6, .6F, false);
            }
            if (now - r.start == (long)RIFT_CRACK_AT)
                level.playLocalSound(r.x, r.y, r.z, SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.HOSTILE, 5, .5F, false);
            Tear t = tear(r, age);
            if (t.open() <= 0 || t.close() <= 0) continue;
            // Dense black smoke boiling off the portal's edges.
            if (Minecraft.getInstance().options.particles().get() == net.minecraft.client.ParticleStatus.MINIMAL) continue;
            for (int i = 0; i < 2; i++) {
                int k = RANDOM.nextInt(t.top().length);
                boolean upper = RANDOM.nextBoolean();
                Vec3 p = upper ? t.top()[k] : t.bottom()[k], away = t.across().scale(upper ? .015 : -.015);
                level.addAlwaysVisibleParticle(BLACK, true, p.x + RANDOM.nextGaussian() * .12, p.y + RANDOM.nextGaussian() * .12,
                        p.z + RANDOM.nextGaussian() * .12, away.x, away.y + .005, away.z);
            }
        }
        for (Fx w : WAVES) {
            float r = w.size * (now - w.start) / Math.max(1F, w.end - w.start);
            for (int i = 0; i < 3; i++) {
                double a = RANDOM.nextDouble() * Math.PI * 2;
                level.addParticle(ParticleTypes.ELECTRIC_SPARK, w.x + Math.cos(a) * r, w.y + .2, w.z + Math.sin(a) * r, 0, .1, 0);
            }
        }
        COLUMNS.removeIf(c -> now > c.end || now < c.start - 200);
        CRACKS.removeIf(c -> now > c.end || now < c.start - 200);
        SHADOWS.removeIf(s -> now > s.end || now < s.start - 200);
        for (Fx s : SHADOWS) if ((now + s.seed) % 3 == 0) {
            // Where it stands: at the start until its dash, at the end of its line after.
            boolean moved = now - s.start > s.size;
            double sx = moved ? s.x2 : s.x, sz = moved ? s.z2 : s.z;
            level.addParticle(BLACK, sx + RANDOM.nextGaussian() * .3, s.y + RANDOM.nextDouble() * 2, sz + RANDOM.nextGaussian() * .3, 0, .04, 0);
        }
        for (Fx c : CRACKS) if ((now + c.seed) % 4 == 0 && now < c.end - 6) {
            double a = RANDOM.nextDouble() * Math.PI * 2, r = RANDOM.nextDouble() * c.size;
            level.addParticle(RED, c.x + Math.cos(a) * r, c.y + .1, c.z + Math.sin(a) * r, 0, .03, 0);
        }
        WARNINGS.removeIf(w -> now > w.end + 2 || now < w.start - 200);
        BOLTS.removeIf(b -> now > b.end || now < b.start - 200);
        SPIKES.removeIf(s -> now > s.end || now < s.x2 - 200);
        for (Fx s : SPIKES) {
            var ground = level.getBlockState(BlockPos.containing(s.x, s.y - .5, s.z));
            if (now < s.start) {
                // The ground cracks where it will come out.
                if ((now + s.seed) % 2 == 0) {
                    level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, ground), s.x + RANDOM.nextGaussian() * .2, s.y + .05, s.z + RANDOM.nextGaussian() * .2, 0, .05, 0);
                    level.addParticle(DARK, s.x + RANDOM.nextGaussian() * .15, s.y + .1, s.z + RANDOM.nextGaussian() * .15, 0, .02, 0);
                }
            } else if (now == s.start) {
                level.playLocalSound(s.x, s.y, s.z, SoundEvents.EVOKER_FANGS_ATTACK, SoundSource.HOSTILE, .7F, .6F + RANDOM.nextFloat() * .3F, false);
                for (int i = 0; i < 8; i++)
                    level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, ground), s.x, s.y + .2, s.z, RANDOM.nextGaussian() * .2, .3 + RANDOM.nextDouble() * .3, RANDOM.nextGaussian() * .2);
            }
        }
    }

    @SubscribeEvent public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        if (WARNINGS.isEmpty() && BOLTS.isEmpty() && SPIKES.isEmpty() && COLUMNS.isEmpty() && SHADOWS.isEmpty() && CRACKS.isEmpty()
                && RIFTS.isEmpty() && DOMES.isEmpty() && WAVES.isEmpty() && CUBE_FX.isEmpty()) return;
        var mc = Minecraft.getInstance();
        if (mc.level == null) return;
        float time = mc.level.getGameTime() + event.getPartialTick();
        Vec3 camera = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack();
        pose.pushPose();
        pose.translate(-camera.x, -camera.y, -camera.z);
        var buffers = mc.renderBuffers().bufferSource();
        if (!SPIKES.isEmpty()) {
            VertexConsumer out = buffers.getBuffer(RenderType.entityCutoutNoCull(SPIKE_TEXTURE));
            for (Fx s : SPIKES) spike(pose, out, s, time);
            buffers.endBatch(RenderType.entityCutoutNoCull(SPIKE_TEXTURE));
        }
        if (!SHADOWS.isEmpty()) shadows(pose, buffers, time, mc);
        if (!RIFTS.isEmpty() || !DOMES.isEmpty() || !WAVES.isEmpty() || !CUBE_FX.isEmpty()) {
            Matrix4f m = pose.last().pose();
            if (!RIFTS.isEmpty()) {
                // The sky goes dark crimson while it is open (drawn first: everything else covers it).
                VertexConsumer sky = buffers.getBuffer(ModerationRenderType.SPECTRAL);
                skyDome(m, sky, camera, riftAmbience(time));
                buffers.endBatch(ModerationRenderType.SPECTRAL);
                // The depths of the portal are opaque and write depth: nothing behind it (sky, clouds) shows through.
                VertexConsumer solid = buffers.getBuffer(ModerationRenderType.SOLID);
                for (Fx r : RIFTS) {
                    riftDepths(m, solid, r, time); riftSpikes(m, solid, r, time);
                    float age = time - r.start;
                    if (age >= 0 && age <= r.end - r.start) {
                        fragmentsSolid(m, solid, r, tear(r, age), age, time);
                        // The arm and its sword, opaque and writing depth: the clouds (drawn after) never show through.
                        if (armFade(age, (float)r.z2) >= 1) arm(m, solid, tear(r, age), age, (float)r.z2, time, false);
                    }
                }
                buffers.endBatch(ModerationRenderType.SOLID);
            }
            VertexConsumer dark = buffers.getBuffer(ModerationRenderType.SPECTRAL);
            for (Fx f : CUBE_FX) cubeFx(m, dark, f, time, false);
            for (Fx d : DOMES) dome(m, dark, d, time, false);
            for (Fx w : WAVES) wave(m, dark, w, time, false);
            buffers.endBatch(ModerationRenderType.SPECTRAL);
            if (!RIFTS.isEmpty()) {
                VertexConsumer black = buffers.getBuffer(ModerationRenderType.BLACK_UNSORTED);
                for (Fx r : RIFTS) rift(m, black, r, time, false);
                buffers.endBatch(ModerationRenderType.BLACK_UNSORTED);
                VertexConsumer fading = buffers.getBuffer(ModerationRenderType.SPECTRAL);
                for (Fx r : RIFTS) {
                    float age = time - r.start;
                    if (age >= 0 && age <= r.end - r.start && armFade(age, (float)r.z2) < 1) arm(m, fading, tear(r, age), age, (float)r.z2, time, false);
                }
                buffers.endBatch(ModerationRenderType.SPECTRAL);
            }
            VertexConsumer glow = buffers.getBuffer(ModerationRenderType.GLOW_UNSORTED);
            for (Fx f : CUBE_FX) cubeFx(m, glow, f, time, true);
            for (Fx r : RIFTS) rift(m, glow, r, time, true);
            for (Fx d : DOMES) dome(m, glow, d, time, true);
            for (Fx w : WAVES) wave(m, glow, w, time, true);
            buffers.endBatch(ModerationRenderType.GLOW_UNSORTED);
        }
        if (!CRACKS.isEmpty() || !COLUMNS.isEmpty()) {
            VertexConsumer dark = buffers.getBuffer(ModerationRenderType.SPECTRAL);
            for (Fx c : CRACKS) crack(pose.last().pose(), dark, c, time, false);
            for (Fx c : COLUMNS) column(pose.last().pose(), dark, c, time, false);
            buffers.endBatch(ModerationRenderType.SPECTRAL);
            VertexConsumer glow = buffers.getBuffer(ModerationRenderType.GLOW);
            for (Fx c : CRACKS) crack(pose.last().pose(), glow, c, time, true);
            for (Fx c : COLUMNS) column(pose.last().pose(), glow, c, time, true);
            buffers.endBatch(ModerationRenderType.GLOW);
        }
        if (!WARNINGS.isEmpty()) {
            VertexConsumer fill = buffers.getBuffer(ModerationRenderType.SPECTRAL);
            for (Fx w : WARNINGS) warning(pose.last().pose(), fill, w, time, false);
            buffers.endBatch(ModerationRenderType.SPECTRAL);
            VertexConsumer glow = buffers.getBuffer(ModerationRenderType.GLOW);
            for (Fx w : WARNINGS) warning(pose.last().pose(), glow, w, time, true);
            buffers.endBatch(ModerationRenderType.GLOW);
        }
        if (!BOLTS.isEmpty()) {
            VertexConsumer glow = buffers.getBuffer(ModerationRenderType.GLOW);
            for (Fx b : BOLTS) if (b.kind == SLASH) slash(pose.last().pose(), glow, b, time); else bolt(pose.last().pose(), glow, b, time);
            buffers.endBatch(ModerationRenderType.GLOW);
        }
        pose.popPose();
    }

    // ---------------------------------------------------------------- warnings
    /**
     * A warning is a slab of red light over its area: see-through walls fading upwards, a dim top, and on the top the
     * "charged" part growing as the blow approaches; the glow pass draws its bright rim. White flash at the end.
     */
    private static void warning(Matrix4f m, VertexConsumer out, Fx w, float time, boolean glowPass) {
        if (time > w.end + 2) return;
        float k = Mth.clamp((time - w.start) / (w.end - w.start), 0, 1);
        boolean flash = w.end - time < 4;
        float pulse = .5F + .5F * Mth.sin(time * .8F);
        float r = 1, g = flash ? 1 : .12F, b = flash ? 1 : .12F;
        float y0 = (float)w.y - .02F, y1 = (float)w.y + WARN_HEIGHT;
        Vec3 origin = origin(w);
        List<Vec3> full = outline(w, 1);
        if (glowPass) {
            walls(m, out, full, y1 - .05F, y1, r, g, b, .55F + .4F * pulse, .55F + .4F * pulse);
            walls(m, out, full, y0, y0 + .05F, r, g, b, .35F, .35F);
            return;
        }
        walls(m, out, full, y0, y1, r, g, b, .32F + .1F * pulse, .04F);
        fan(m, out, origin, full, y1, r, g, b, .1F + .06F * pulse);
        fan(m, out, origin, outline(w, Math.max(.02F, k)), y1 + .004F, r, g, b, .2F + (flash ? .35F : 0));
    }
    /** The point the area fills from (and fans out from: every shape here is convex). */
    private static Vec3 origin(Fx w) { return new Vec3(w.x, 0, w.z); }
    /** The area's edge, scaled by {@code k} from its origin (a strip grows along its length instead). */
    private static List<Vec3> outline(Fx w, float k) {
        List<Vec3> pts = new ArrayList<>();
        switch (w.kind) {
            case WARN_CIRCLE -> { for (int i = 0; i < 32; i++) { float a = Mth.TWO_PI * i / 32; pts.add(new Vec3(w.x + Mth.cos(a) * w.size * k, 0, w.z + Mth.sin(a) * w.size * k)); } }
            case WARN_SQUARE -> {
                double h = w.size * k;
                pts.add(new Vec3(w.x - h, 0, w.z - h)); pts.add(new Vec3(w.x + h, 0, w.z - h));
                pts.add(new Vec3(w.x + h, 0, w.z + h)); pts.add(new Vec3(w.x - h, 0, w.z + h));
            }
            case WARN_LINE -> {
                Vec3 a = new Vec3(w.x, 0, w.z), c = new Vec3(w.x2, 0, w.z2), dir = c.subtract(a);
                if (dir.lengthSqr() < 1.0E-4) dir = new Vec3(.01, 0, 0);
                Vec3 side = new Vec3(-dir.z, 0, dir.x).normalize().scale(w.size / 2), end = a.add(dir.scale(k));
                pts.add(a.add(side)); pts.add(end.add(side)); pts.add(end.subtract(side)); pts.add(a.subtract(side));
            }
            case WARN_ARC -> {
                double facing = Math.atan2(w.z2 - w.z, w.x2 - w.x);
                pts.add(new Vec3(w.x, 0, w.z));
                for (int i = 0; i <= 16; i++) {
                    double a = facing - Math.PI / 2 + Math.PI * i / 16;
                    pts.add(new Vec3(w.x + Math.cos(a) * w.size * k, 0, w.z + Math.sin(a) * w.size * k));
                }
            }
            default -> {}
        }
        return pts;
    }
    private static void walls(Matrix4f m, VertexConsumer out, List<Vec3> pts, float y0, float y1, float r, float g, float b, float a0, float a1) {
        for (int i = 0; i < pts.size(); i++) {
            Vec3 p = pts.get(i), q = pts.get((i + 1) % pts.size());
            out.vertex(m, (float)p.x, y0, (float)p.z).color(r, g, b, a0).endVertex();
            out.vertex(m, (float)q.x, y0, (float)q.z).color(r, g, b, a0).endVertex();
            out.vertex(m, (float)q.x, y1, (float)q.z).color(r, g, b, a1).endVertex();
            out.vertex(m, (float)p.x, y1, (float)p.z).color(r, g, b, a1).endVertex();
        }
    }
    private static void fan(Matrix4f m, VertexConsumer out, Vec3 o, List<Vec3> pts, float y, float r, float g, float b, float a) {
        for (int i = 0; i < pts.size(); i++) {
            Vec3 p = pts.get(i), q = pts.get((i + 1) % pts.size());
            out.vertex(m, (float)o.x, y, (float)o.z).color(r, g, b, a).endVertex();
            out.vertex(m, (float)o.x, y, (float)o.z).color(r, g, b, a).endVertex();
            out.vertex(m, (float)q.x, y, (float)q.z).color(r, g, b, a).endVertex();
            out.vertex(m, (float)p.x, y, (float)p.z).color(r, g, b, a).endVertex();
        }
    }
    /** The big cut: a white and violet crescent sweeping across the half circle in front of him. */
    private static void slash(Matrix4f m, VertexConsumer out, Fx s, float time) {
        float age = time - s.start, life = s.end - s.start;
        if (age < 0 || age > life) return;
        float sweep = BodyMath.smooth(age / 3), fade = 1 - Mth.clamp((age - 2) / (life - 2), 0, 1);
        double facing = Math.atan2(s.z2 - s.z, s.x2 - s.x);
        int n = 24;
        float y = (float)s.y;
        for (int i = 0; i < n; i++) {
            float f0 = i / (float)n, f1 = (i + 1) / (float)n;
            if (f1 > sweep) break;
            // Thickest in the middle of the arc, fading at both ends and towards the trailing part.
            float th0 = Mth.sin(f0 * Mth.PI) * .9F + .05F, th1 = Mth.sin(f1 * Mth.PI) * .9F + .05F;
            float tail = Mth.clamp(1 - (sweep - f1) * 1.6F, .15F, 1);
            double a0 = facing + Math.PI / 2 - Math.PI * f0, a1 = facing + Math.PI / 2 - Math.PI * f1;
            float rOut = s.size, rIn0 = s.size - th0 * 1.4F, rIn1 = s.size - th1 * 1.4F;
            for (int layer = 0; layer < 2; layer++) {
                float cr = layer == 0 ? .6F : 1, cg = layer == 0 ? .35F : .95F, cb = 1, ca = (layer == 0 ? .5F : .8F) * fade * tail;
                float shrink = layer == 0 ? 0 : .35F;
                out.vertex(m, (float)(s.x + Math.cos(a0) * (rIn0 + shrink)), y, (float)(s.z + Math.sin(a0) * (rIn0 + shrink))).color(cr, cg, cb, ca).endVertex();
                out.vertex(m, (float)(s.x + Math.cos(a1) * (rIn1 + shrink)), y, (float)(s.z + Math.sin(a1) * (rIn1 + shrink))).color(cr, cg, cb, ca).endVertex();
                out.vertex(m, (float)(s.x + Math.cos(a1) * (rOut - shrink * .3F)), y + .05F, (float)(s.z + Math.sin(a1) * (rOut - shrink * .3F))).color(cr, cg, cb, ca).endVertex();
                out.vertex(m, (float)(s.x + Math.cos(a0) * (rOut - shrink * .3F)), y + .05F, (float)(s.z + Math.sin(a0) * (rOut - shrink * .3F))).color(cr, cg, cb, ca).endVertex();
            }
        }
    }
    private static void disc(Matrix4f m, VertexConsumer out, float x, float y, float z, float radius, float r, float g, float b, float a) {
        int n = 32;
        for (int i = 0; i < n; i++) {
            float a0 = Mth.TWO_PI * i / n, a1 = Mth.TWO_PI * (i + 1) / n;
            out.vertex(m, x, y, z).color(r, g, b, a).endVertex();
            out.vertex(m, x, y, z).color(r, g, b, a).endVertex();
            out.vertex(m, x + Mth.cos(a1) * radius, y, z + Mth.sin(a1) * radius).color(r, g, b, a).endVertex();
            out.vertex(m, x + Mth.cos(a0) * radius, y, z + Mth.sin(a0) * radius).color(r, g, b, a).endVertex();
        }
    }
    private static void quad(Matrix4f m, VertexConsumer out, Vec3 p0, Vec3 p1, Vec3 p2, Vec3 p3, float r, float g, float b, float a) {
        out.vertex(m, (float)p0.x, (float)p0.y, (float)p0.z).color(r, g, b, a).endVertex();
        out.vertex(m, (float)p1.x, (float)p1.y, (float)p1.z).color(r, g, b, a).endVertex();
        out.vertex(m, (float)p2.x, (float)p2.y, (float)p2.z).color(r, g, b, a).endVertex();
        out.vertex(m, (float)p3.x, (float)p3.y, (float)p3.z).color(r, g, b, a).endVertex();
    }

    // ---------------------------------------------------------------- bolts
    private static void bolt(Matrix4f m, VertexConsumer out, Fx b, float time) {
        float age = time - b.start, life = b.end - b.start;
        if (age < 0 || age > life) return;
        float fade = 1 - age / life, flicker = ((int)age % 2 == 0) ? 1 : .6F;
        RandomSource random = RandomSource.create(b.seed + (int)(age / 2));
        double x = b.x, z = b.z, top = b.y + 26;
        int steps = 13;
        double px = x, pz = z, py = top;
        for (int i = 1; i <= steps; i++) {
            double ny = Mth.lerp(i / (double)steps, top, b.y);
            double nx = i == steps ? x : x + random.nextGaussian() * .7, nz = i == steps ? z : z + random.nextGaussian() * .7;
            segment(m, out, px, py, pz, nx, ny, nz, .45F, .55F, .25F, .9F, .45F * fade * flicker);
            segment(m, out, px, py, pz, nx, ny, nz, .12F, 1, .95F, 1, .9F * fade * flicker);
            px = nx; py = ny; pz = nz;
        }
        // Flash on the ground.
        disc(m, out, (float)b.x, (float)b.y + .05F, (float)b.z, 1.8F * (1 - fade * .3F), .8F, .7F, 1, .5F * fade);
    }
    /** Two crossed ribbons, so it reads from any side. */
    private static void segment(Matrix4f m, VertexConsumer out, double x0, double y0, double z0, double x1, double y1, double z1,
                                float w, float r, float g, float b, float a) {
        float h = w / 2;
        quad(m, out, new Vec3(x0 - h, y0, z0), new Vec3(x0 + h, y0, z0), new Vec3(x1 + h, y1, z1), new Vec3(x1 - h, y1, z1), r, g, b, a);
        quad(m, out, new Vec3(x0, y0, z0 - h), new Vec3(x0, y0, z0 + h), new Vec3(x1, y1, z1 + h), new Vec3(x1, y1, z1 - h), r, g, b, a);
    }

    // ---------------------------------------------------------------- Tajo de la Realidad
    /**
     * Ticks: a thin line runs across the sky (LINE); cracks of light spread from it (from CRACK_AT); at OPEN_AT reality
     * shatters: shards of light fly out, rays burst from the line, and under the flash the portal is torn open in OPEN
     * ticks (it never visibly grows). The shards fly and fade over SHARD_LIFE.
     */
    private static final float RIFT_LINE = 10, RIFT_CRACK_AT = 10, RIFT_OPEN_AT = 22, RIFT_OPEN = 6, RIFT_BURST_AT = RIFT_OPEN_AT - 1,
            RIFT_SHARD_LIFE = 60, RIFT_LENGTH = 160, RIFT_HALF = 27;

    /** Shape of the tear: axes, the jagged outline at this moment. */
    private record Tear(Vec3 c, Vec3 f, Vec3 side, Vec3 along, Vec3 across, float length, float half, float line, float burst, float open, float close,
                        Vec3[] top, Vec3[] bottom, Vec3[] mid, float[] shape) {}
    private static Fx cachedFx;
    private static float cachedAge = Float.NaN;
    private static Tear cachedTear;
    private static boolean cachedBack;
    private static Tear tear(Fx r, float age) {
        boolean back = seenFromBehind(r);
        if (r == cachedFx && age == cachedAge && back == cachedBack) return cachedTear;
        cachedTear = buildTear(r, age, back);
        cachedFx = r; cachedAge = age; cachedBack = back;
        return cachedTear;
    }
    /**
     * The portal has no back: whoever looks at it from behind sees its front (the galaxy, the black border, the spikes,
     * the arm coming out at them), turned half round for them; every layer stacked towards the watcher.
     */
    private static boolean seenFromBehind(Fx r) {
        Vec3 f = Vec3.directionFromRotation(0, (float)r.x2);
        Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        return (cam.x - r.x) * f.x + (cam.z - r.z) * f.z < 0;
    }
    /** Less to draw on Fast graphics. */
    private static float detail() {
        return Minecraft.getInstance().options.graphicsMode().get() == net.minecraft.client.GraphicsStatus.FAST ? .5F : 1;
    }
    private static Tear buildTear(Fx r, float age, boolean back) {
        float cut = (float)r.z2;
        Vec3 f = Vec3.directionFromRotation(0, (float)r.x2);
        if (back) f = f.scale(-1);
        Vec3 side = new Vec3(f.z, 0, -f.x), up = new Vec3(0, 1, 0);
        float tilt = -.05F;
        Vec3 along = side.scale(Mth.cos(tilt)).add(up.scale(Mth.sin(tilt))), across = up.scale(Mth.cos(tilt)).subtract(side.scale(Mth.sin(tilt)));
        float grow = BodyMath.smooth(age / RIFT_LINE), open = BodyMath.smooth((age - RIFT_OPEN_AT) / RIFT_OPEN);
        float close = 1 - BodyMath.smooth((age - cut - 15) / 25);
        // The line burns brighter as it cracks, and is gone in the shatter.
        float line = grow * (1 + .6F * Mth.clamp((age - RIFT_CRACK_AT) / (RIFT_OPEN_AT - RIFT_CRACK_AT), 0, 1)) * (1 - BodyMath.smooth((age - RIFT_OPEN_AT) / 3));
        // The flash of the shatter: up in two ticks, then dying away.
        float since = age - RIFT_OPEN_AT;
        float burst = since < -2 ? 0 : since < 0 ? (since + 2) / 2 : (float)Math.pow(Math.max(0, 1 - since / 18), 2);
        float length = RIFT_LENGTH * grow, half = (.05F + RIFT_HALF * open) * close;
        Vec3 c = new Vec3(r.x, r.y, r.z);
        RandomSource random = RandomSource.create(r.seed);
        int n = 64;
        Vec3[] top = new Vec3[n + 1], bottom = new Vec3[n + 1], mid = new Vec3[n + 1];
        float[] shape = new float[n + 1];
        for (int i = 0; i <= n; i++) {
            float u = -1 + 2F * i / n;
            // A lens: tall in the middle, sharp at both ends.
            shape[i] = (float)Math.pow(Math.max(0, 1 - u * u), 1.05);
            // Straight down the middle; only the edges are a little ragged.
            mid[i] = c.add(along.scale(u * length / 2));
            // Ragged while it rips open, settling into the lens.
            float j0 = random.nextFloat(), j1 = random.nextFloat();
            top[i] = mid[i].add(across.scale(half * shape[i] * Mth.lerp(open, .35F + .65F * j0, .93F + .07F * j0) + .03F));
            bottom[i] = mid[i].add(across.scale(-(half * shape[i] * Mth.lerp(open, .35F + .65F * j1, .93F + .07F * j1) + .03F)));
        }
        return new Tear(c, f, side, along, across, length, half, line, burst, open, close, top, bottom, mid, shape);
    }

    /**
     * The Tajo de la Realidad in the sky behind Darkgo (cut = ticks until the cut):
     * <ol>
     * <li>a thin, straight line of light runs across the sky, 160 blocks;</li>
     * <li>light bursts out of it, rays shooting up and down, fragments of reality flung out;</li>
     * <li>it tears open: black jagged spikes off its edges, like wings, a little smoke; inside a dark galaxy with stars;
     * fragments floating around it;</li>
     * <li>a Steve arm (square, elbow that bends) comes out with ribbons of light swirling around it, holding a Minecraft
     * sword of energy; it winds up, lightning bolts crash all over the sky;</li>
     * <li>PUM: the cut, in three ticks, leaves a deformed streak of red light; then it all fades and the tear closes.</li>
     * </ol>
     * (The players' screens break in DarkgoShatterClient.)
     */
    private static void rift(Matrix4f m, VertexConsumer out, Fx r, float time, boolean glow) {
        float age = time - r.start, cut = (float)r.z2;
        if (age < 0 || age > r.end - r.start) return;
        Tear t = tear(r, age);
        int n = t.top.length - 1;
        float life = t.close;
        if (life > .01F && t.length > .1F) {
            if (!glow) {
                riftShatter(m, out, r, t, age, time, false);
                if (t.open > 0) {
                    // A thin smoke off both edges (the black spikes are drawn last, over the red haze: riftSpikes).
                    for (int i = 0; i < n; i++) for (int s = -1; s <= 1; s += 2) {
                        Vec3[] edge = s > 0 ? t.top : t.bottom;
                        float w0 = smoke(time, i, 0) * t.open, w1 = smoke(time, i + 1, 0) * t.open;
                        float rim0 = rimOut(t, i) * t.open, rim1 = rimOut(t, i + 1) * t.open;
                        // From the thick solid rim outwards: a soft black that thins out, boiling like smoke, in two layers.
                        Vec3 ac = t.across.scale(s), front = t.f.scale(.38);
                        // And inwards: the rim fades softly into the galaxy instead of ending in a hard line.
                        float in0 = rimIn(t, i) * t.open, in1 = rimIn(t, i + 1) * t.open;
                        Vec3 q0 = edge[i].subtract(ac.scale(in0)).add(front), q1 = edge[i + 1].subtract(ac.scale(in1)).add(front);
                        fade(m, out, q0, q1, ac.scale(-1), Math.min(6, t.half * t.shape[i] * .35F), Math.min(6, t.half * t.shape[i + 1] * .35F), 0, 0, 0, .9F * life);
                        // Outwards it is cloud, not a smooth band: lumps in layers, dense black against the rim, then
                        // see-through black, then fainter and bigger, each lump boiling and drifting slowly.
                        float size = (.45F + .55F * t.shape[i]) * t.open;
                        for (int layer = 0; layer < 4; layer++) {
                            if (detail() < 1 && layer >= 2 && i % 2 == 1) continue;
                            int key = (int)r.seed * 31 + i * 8 + layer * 2 + (s > 0 ? 1 : 0);
                            float h1 = hash(key), h2 = hash(key + 7919), h3 = hash(key + 104729);
                            float dist = rim0 * .55F + (layer * 2.3F + h1 * 1.5F + Mth.sin(time * .025F + i * .9F + layer) * .6F) * size;
                            float rad = (2.2F + layer * 1.7F + h2 * 1.5F) * size * (1 + .15F * Mth.sin(time * .05F + i * 1.7F + layer * 2.3F));
                            float al = new float[]{.9F, .6F, .33F, .16F}[layer] * life * t.open;
                            Vec3 at = edge[i].lerp(edge[i + 1], h3).add(ac.scale(dist)).add(t.along.scale((h2 - .5F) * 2 * size)).add(front);
                            puff(m, out, at, t.along, t.across, rad * (1.2F + .4F * h1), rad, 0, 0, 0, al);
                        }
                    }
                    // The spikes are wisps of black mist: soft puffs streaming out along each one, big and dense at the
                    // base, thinning and spreading towards the tip, drifting outwards and swaying all the time.
                    boolean fewer = detail() < 1;
                    int sk = 0;
                    Vec3 front = t.f.scale(.38);
                    for (Vec3[] sp : spikes(r, t, time)) {
                        sk++;
                        Vec3 mid = sp[0].add(sp[1]).scale(.5), dir = sp[2].subtract(mid);
                        double len = dir.length();
                        if (len < .2) continue;
                        dir = dir.scale(1 / len);
                        Vec3 side = t.f.cross(dir).normalize();
                        float width = (float)sp[0].distanceTo(sp[1]) * .5F, k = t.open * life;
                        int puffs = fewer ? 2 : 4;
                        for (int p = 0; p < puffs; p++) {
                            float ph = ((p / (float)puffs + time * .005F + sk * .37F) % 1 + 1) % 1;
                            float sway = Mth.sin(time * .045F + sk * 1.3F + p * 2.2F) * (.4F + 1.6F * ph);
                            Vec3 at = mid.add(dir.scale(len * ph * 1.05F)).add(side.scale(sway)).add(front);
                            float rad = width * (1.1F - .55F * ph) + .6F, fadeIn = Mth.clamp(ph * 6, 0, 1);
                            puff(m, out, at, dir, side, rad * (1.4F + .8F * ph), rad, 0, 0, 0, .75F * (float)Math.pow(1 - ph, 1.3) * fadeIn * k);
                        }
                        // The base of each, always there, so the border stays dense.
                        puff(m, out, mid.add(dir.scale(len * .12F)).add(front), dir, side, width * 1.5F + 1, width * 1.2F + .6F, 0, 0, 0, .8F * k);
                    }
                    // Mist curling in over the edge of the galaxy, drifting inwards and fading.
                    for (int i = 1; i < n; i += fewer ? 4 : 2) for (int s = -1; s <= 1; s += 2) {
                        Vec3[] edge = s > 0 ? t.top : t.bottom;
                        float room = t.half * t.shape[i];
                        if (room < 1.5F) continue;
                        float ph = ((time * .004F + i * .618F + (s > 0 ? 0 : .5F)) % 1 + 1) % 1;
                        Vec3 at = edge[i].subtract(t.across.scale(s * (rimIn(t, i) * t.open + ph * Math.min(5, room * .3F))))
                                .add(t.along.scale(Mth.sin(time * .03F + i) * 1.5F)).add(front);
                        float rad = Math.min(room * .35F, 2 + 3 * ph);
                        puff(m, out, at, t.along, t.across, rad * 1.8F, rad, 0, 0, 0, .55F * Mth.sin(Mth.PI * ph) * t.open * life);
                    }
                    RandomSource random = RandomSource.create(r.seed * 7);
                    for (int b = 0; b < 14; b++) crackBranch(m, out, t, random, 1.4F * t.open, false, 0, 0, 0, .7F * t.open * life);
                }
            } else {
                // The line: thin and straight, a soft halo.
                if (t.line > 0) {
                    float flicker = .85F + .15F * Mth.sin(time * 3.1F);
                    for (int i = 0; i < n; i++) {
                        glowStrip(m, out, t.mid[i], t.mid[i + 1], t.across, 2.5F, 1, .12F, .08F, .4F * t.line * flicker);
                        glowStrip(m, out, t.mid[i], t.mid[i + 1], t.across, .55F, 1, .45F, .4F, .85F * t.line * flicker);
                        glowStrip(m, out, t.mid[i], t.mid[i + 1], t.across, .14F, 1, .97F, .95F, t.line);
                    }
                }
                // Reality cracking, then shattering: shards and rays of light, the flash over the line.
                riftShatter(m, out, r, t, age, time, true);
                // The galaxy: a deep nebula and stars.
                if (t.open > 0) {
                    float ax = (float)t.along.x, ay = (float)t.along.y, az = (float)t.along.z, cx = (float)t.across.x, cy = (float)t.across.y, cz = (float)t.across.z;
                    // (The red mist round the spikes is off for now.)
                    galaxyGlow(m, out, r, t, age, cut, time, life);
                }
                riftAura(m, out, r, t, age, time, life);
                // Lightning crashing all over the sky while the sword is raised, new bolts every 3 ticks.
                float storm = BodyMath.smooth((age - (cut - 45)) / 10) * (1 - Mth.clamp((age - cut - 6) / 8, 0, 1));
                if (storm > 0) {
                    RandomSource bolts = RandomSource.create(r.seed + (long)(time / 3) * 7919);
                    for (int b = 0; b < 7; b++) {
                        int i = 4 + bolts.nextInt(n - 8);
                        float s = bolts.nextBoolean() ? 1 : -1;
                        Vec3 start = (s > 0 ? t.top : t.bottom)[i];
                        Vec3 dir = t.across.scale(s * .8F).add(t.along.scale(bolts.nextFloat() - .5F)).add(0, -.5, 0).normalize();
                        skyBolt(m, out, t, start, dir, bolts, 7 + bolts.nextInt(5), 3.5F, 1, storm * (.6F + .4F * bolts.nextFloat()) * life);
                    }
                }
            }
            // Fragments of reality (black voxel cubes, drawn in the opaque pass): their red edges.
            if (glow) fragmentsGlow(m, out, r, t, age, time, life);
        }
        // (Its dark body is drawn opaque with the depths, or sorted on its own while it fades away: see render.)
        if (glow) arm(m, out, t, age, cut, time, true);
    }
    private static float armFade(float age, float cut) {
        return 1 - Mth.clamp((age - cut - net.smartgo.smartcraft.entity.DarkgoBalance.RIFT_SWING_TICKS - 8) / 20, 0, 1);
    }
    // ---------------------------------------------------------------- the galaxy inside the rift, and the sky around it
    /**
     * A whole universe behind the tear: a spiral galaxy seen at an angle, two dark red arms winding round a dim core, thousands of stars, crimson nebulae and dust, currents of dark red energy flowing in towards
     * the core. Inner parts turn faster than outer ones (and the background stars slowest), so it has depth and moves;
     * it spins up as the cut approaches. Only black and reds: no blue, no violet. Worked out once per rift (tables).
     */
    private static Fx galaxyFor;
    /** Stars: R (0..1.35 of the galaxy radius), angle, size, brightness, kind (0 arm, 1 background, 2 dust), twinkle rate, phase. */
    private static float[] galaxyStars;
    /** Clouds: R, angle, radius (blocks), alpha, kind (0 crimson nebula, 1 bright knot). */
    private static float[] galaxyClouds;
    private static final int G_STARS = 2800, G_CLOUDS = 200;
    /** Seen at an angle (squash across), tilted a little, how tightly the arms wind. */
    private static final float G_INCL = .44F, G_TILT = -.14F, G_WIND = 2.3F, G_CORE = 3.2F;
    private static void galaxyTables(Fx r) {
        if (r == galaxyFor) return;
        RandomSource rnd = RandomSource.create(r.seed * 131);
        float[] st = new float[G_STARS * 7];
        for (int k = 0; k < G_STARS; k++) {
            float roll = rnd.nextFloat(), kind = roll < .62F ? 0 : roll < .85F ? 1 : 2;
            float rr, th;
            if (kind == 1) { rr = 1.35F * Mth.sqrt(rnd.nextFloat()); th = rnd.nextFloat() * Mth.TWO_PI; }
            else {
                rr = .05F + .95F * (float)Math.pow(rnd.nextFloat(), kind == 2 ? .7 : .85);
                th = rnd.nextInt(2) * Mth.PI + G_WIND * (float)Math.log(1 + rr * 12) + (float)rnd.nextGaussian() * (.16F + .3F * rr);
            }
            st[k * 7] = rr; st[k * 7 + 1] = th;
            st[k * 7 + 2] = kind == 2 ? .15F + .25F * rnd.nextFloat() : .08F + .34F * (float)Math.pow(rnd.nextFloat(), 3);
            st[k * 7 + 3] = .4F + .6F * rnd.nextFloat();
            st[k * 7 + 4] = kind;
            st[k * 7 + 5] = .1F + rnd.nextFloat() * .3F; st[k * 7 + 6] = rnd.nextFloat() * Mth.TWO_PI;
        }
        float[] cl = new float[G_CLOUDS * 5];
        for (int k = 0; k < G_CLOUDS; k++) {
            boolean knot = rnd.nextFloat() < .2F;
            float rr = .08F + .92F * (float)Math.pow(rnd.nextFloat(), .8);
            cl[k * 5] = rr;
            cl[k * 5 + 1] = rnd.nextInt(2) * Mth.PI + G_WIND * (float)Math.log(1 + rr * 12) + (float)rnd.nextGaussian() * .22F;
            cl[k * 5 + 2] = knot ? 1 + 1.5F * rnd.nextFloat() : 3 + 6 * rnd.nextFloat() * (.5F + rr);
            cl[k * 5 + 3] = knot ? .3F + .3F * rnd.nextFloat() : .07F + .1F * rnd.nextFloat();
            cl[k * 5 + 4] = knot ? 1 : 0;
        }
        galaxyFor = r; galaxyStars = st; galaxyClouds = cl;
    }
    /** The galaxy's radius in blocks: most of the tear's length. */
    private static float galaxyRadius(Tear t) { return t.length * .38F; }
    /** How far round the galaxy has turned at R: the core faster, the rim slower, spinning up before the cut. */
    private static float galaxySpin(float rr, float time, float age, float cut) {
        float rush = Math.max(0, age - (cut - 70));
        return time * (.001F + .009F / (1 + rr * 7)) + rush * rush * .00025F / (1 + rr * 3);
    }
    /** In-plane coordinates {along, across} (blocks from the centre) of the point at R, angle. */
    private static float galA(float rr, float th, float radius) {
        float gx = rr * radius * Mth.cos(th), gy = rr * radius * Mth.sin(th) * G_INCL;
        return gx * Mth.cos(G_TILT) - gy * Mth.sin(G_TILT);
    }
    private static float galB(float rr, float th, float radius) {
        float gx = rr * radius * Mth.cos(th), gy = rr * radius * Mth.sin(th) * G_INCL;
        return gx * Mth.sin(G_TILT) + gy * Mth.cos(G_TILT);
    }
    /** Room left inside the tear at (a, b), in blocks (negative: outside). */
    private static float room(Tear t, float a, float b) {
        float u = a / Math.max(.01F, t.length / 2);
        if (Math.abs(u) >= 1) return -1;
        int n = t.shape.length - 1, i = Mth.clamp(Math.round((u + 1) / 2 * n), 0, n);
        return t.half * t.shape[i] * .95F - Math.abs(b);
    }
    /**
     * Reality breaking. Before OPEN_AT: jagged cracks of light run out of the line, more and longer each tick. At
     * OPEN_AT: a flash along the line, a starburst of rays, and shards of reality (glass: a faint red fill, bright
     * edges; some dark) fly out from it fast, some towards the players, tumbling, slowing and fading.
     */
    private static void riftShatter(Matrix4f m, VertexConsumer out, Fx r, Tear t, float age, float time, boolean glow) {
        int n = t.mid.length - 1;
        // The cracks.
        if (glow && age >= RIFT_CRACK_AT && age < RIFT_OPEN_AT + 2) {
            float k = Mth.clamp((age - RIFT_CRACK_AT) / (RIFT_OPEN_AT - RIFT_CRACK_AT), 0, 1), flick = .75F + .25F * Mth.sin(time * 4.3F);
            RandomSource cr = RandomSource.create(r.seed * 97);
            for (int c = 0; c < 34; c++) {
                float when = cr.nextFloat(), side = cr.nextBoolean() ? 1 : -1;
                int i = 2 + cr.nextInt(n - 3);
                Vec3 p = t.mid[i], dir = t.across.scale(side).add(t.along.scale(cr.nextFloat() * 1.4F - .7F)).normalize();
                float grown = Mth.clamp((k - when * .8F) / .25F, 0, 1);
                for (int step = 0; step < 6; step++) {
                    dir = dir.add(t.along.scale((cr.nextFloat() - .5F) * 1.1F)).add(t.across.scale(side * .3F)).normalize();
                    float len = (1.2F + cr.nextFloat() * 2.6F) * (.5F + k);
                    if (grown <= step / 6F) continue;
                    Vec3 q = p.add(dir.scale(len));
                    Vec3 across = t.f.cross(dir).normalize();
                    float w = 1 - step / 7F;
                    glowStrip(m, out, p, q, across, 1.1F * w, 1, .12F, .08F, .45F * flick);
                    glowStrip(m, out, p, q, across, .22F * w, 1, .9F, .85F, flick);
                    p = q;
                }
            }
        }
        float since = age - RIFT_OPEN_AT;
        if (since < 0 || since > RIFT_SHARD_LIFE) return;
        // The flash along the line and the rays.
        if (glow && t.burst > 0) {
            for (int i = 0; i < n; i++) {
                float h = (2 + 10 * t.shape[i]) * t.burst;
                glowStrip(m, out, t.mid[i], t.mid[i + 1], t.across, h * 1.8F, 1, .15F, .1F, .5F * t.burst);
                glowStrip(m, out, t.mid[i], t.mid[i + 1], t.across, h * .5F, 1, .85F, .8F, .9F * t.burst);
            }
            float reach = BodyMath.smooth(since / 3);
            RandomSource rays = RandomSource.create(r.seed * 71);
            for (int k = 0; k < 90; k++) {
                float u = rays.nextFloat() * 1.8F - .9F, side = rays.nextBoolean() ? 1 : -1;
                Vec3 foot = t.c.add(t.along.scale(u * t.length / 2)).add(t.f.scale(.5));
                Vec3 dir = t.across.scale(side).add(t.along.scale((rays.nextFloat() - .5F) * 1.8F + u * .6F)).normalize();
                float len = (10 + rays.nextFloat() * 42) * (1 - Math.abs(u) * .5F) * reach, w = .5F + rays.nextFloat() * 1.6F;
                ray(m, out, foot, dir, t.f, len, w * 3, 1, .12F, .08F, .45F * t.burst);
                ray(m, out, foot, dir, t.f, len * .85F, w, 1, .9F, .85F, t.burst);
            }
        }
        // The shards.
        float fadeOut = (float)Math.pow(1 - since / RIFT_SHARD_LIFE, 1.5), travel = 1 - (float)Math.exp(-since / 8);
        RandomSource rnd = RandomSource.create(r.seed * 89);
        boolean fast = detail() < 1;
        for (int k = 0; k < 140; k++) {
            float u = rnd.nextFloat() * 1.9F - .95F, side = rnd.nextBoolean() ? 1 : -1;
            float out1 = 6 + rnd.nextFloat() * 30, slide = (rnd.nextFloat() - .5F) * 16, toward = rnd.nextFloat();
            float size = 1 + rnd.nextFloat() * 4.5F, spin = (rnd.nextFloat() - .5F) * .25F, tumble = (rnd.nextFloat() - .5F) * .2F, ang0 = rnd.nextFloat() * Mth.TWO_PI;
            boolean dark = rnd.nextFloat() < .35F;
            float[] radii = {.55F + .45F * rnd.nextFloat(), .55F + .45F * rnd.nextFloat(), .55F + .45F * rnd.nextFloat(), .55F + .45F * rnd.nextFloat()};
            float[] jit = {rnd.nextFloat() * .7F, rnd.nextFloat() * .7F, rnd.nextFloat() * .7F, rnd.nextFloat() * .7F};
            if (fast && k % 2 == 1) continue;
            if (!glow && !dark) continue; // the dark pass only fills the dark ones
            Vec3 origin = t.c.add(t.along.scale(u * t.length / 2));
            Vec3 p = origin.add(t.across.scale(side * out1 * travel)).add(t.along.scale(slide * travel)).add(t.f.scale(toward * toward * 26 * travel + 1))
                    .add(0, -since * since * .004F, 0);
            float a = ang0 + spin * since, tb = tumble * since;
            Vec3 ax1 = t.along.scale(Mth.cos(a)).add(t.across.scale(Mth.sin(a)));
            Vec3 ax2 = t.across.scale(Mth.cos(a)).subtract(t.along.scale(Mth.sin(a))).scale(Mth.cos(tb)).add(t.f.scale(Mth.sin(tb)));
            Vec3[] v = new Vec3[4];
            for (int i = 0; i < 4; i++) {
                float th = i * Mth.HALF_PI + jit[i];
                v[i] = p.add(ax1.scale(Mth.cos(th) * size * radii[i])).add(ax2.scale(Mth.sin(th) * size * radii[i]));
            }
            if (!glow) { quad(m, out, v[0], v[1], v[2], v[3], .02F, 0, .01F, .9F * fadeOut); continue; }
            if (!dark) quad(m, out, v[0], v[1], v[2], v[3], 1, .35F, .3F, .22F * fadeOut);
            Vec3 normal = ax1.cross(ax2);
            for (int i = 0; i < 4; i++) {
                Vec3 e0 = v[i], e1 = v[(i + 1) % 4], across = normal.cross(e1.subtract(e0));
                if (across.lengthSqr() < 1.0E-6) continue;
                across = across.normalize();
                glowStrip(m, out, e0, e1, across, .7F, 1, .12F, .08F, .3F * fadeOut);
                glowStrip(m, out, e0, e1, across, .14F, 1, dark ? .4F : .9F, dark ? .3F : .85F, fadeOut);
            }
        }
    }
    /** How far the solid black rim reaches out of the tear, and into it, at segment i (blocks, fully open). */
    private static float rimOut(Tear t, int i) { return 1.3F + 2.4F * t.shape[i]; }
    private static float rimIn(Tear t, int i) { return Math.min(t.half * t.shape[i] * .5F, 1.2F + 3.4F * t.shape[i]); }
    /** A triangle (a, b at the base, tip) in the translucent pass, alpha from the base to the tip: a soft spike. */
    private static void gradient(Matrix4f m, VertexConsumer out, Vec3 a, Vec3 b, Vec3 tip, float baseAlpha, float tipAlpha) {
        out.vertex(m, (float)a.x, (float)a.y, (float)a.z).color(0, 0, 0, baseAlpha).endVertex();
        out.vertex(m, (float)b.x, (float)b.y, (float)b.z).color(0, 0, 0, baseAlpha).endVertex();
        out.vertex(m, (float)tip.x, (float)tip.y, (float)tip.z).color(0, 0, 0, tipAlpha).endVertex();
        out.vertex(m, (float)tip.x, (float)tip.y, (float)tip.z).color(0, 0, 0, tipAlpha).endVertex();
    }
    /** A soft ellipse of light round c on axes u, v: full in the middle, nothing at the rim. */
    private static void puff(Matrix4f m, VertexConsumer out, Vec3 c, Vec3 u, Vec3 v, float ru, float rv, float red, float g, float bl, float al) {
        if (al <= 0) return;
        fan(m, out, (float)c.x, (float)c.y, (float)c.z, (float)u.x * ru, (float)u.y * ru, (float)u.z * ru, (float)v.x * rv, (float)v.y * rv, (float)v.z * rv, red, g, bl, al);
    }
    private static final int FAN = 12;
    private static final float[] FAN_COS = new float[FAN + 1], FAN_SIN = new float[FAN + 1];
    static { for (int s = 0; s <= FAN; s++) { FAN_COS[s] = Mth.cos(Mth.TWO_PI * s / FAN); FAN_SIN[s] = Mth.sin(Mth.TWO_PI * s / FAN); } }
    /** Twelve triangles round a centre, two to a quad (centre, rim, rim, rim: it splits into exactly those two). */
    private static void fan(Matrix4f m, VertexConsumer out, float x, float y, float z, float ux, float uy, float uz, float vx, float vy, float vz,
                            float red, float g, float bl, float al) {
        for (int s = 0; s < FAN; s += 2) {
            out.vertex(m, x, y, z).color(red, g, bl, al).endVertex();
            for (int k = s; k <= s + 2; k++) {
                float cos = FAN_COS[k], sin = FAN_SIN[k];
                out.vertex(m, x + ux * cos + vx * sin, y + uy * cos + vy * sin, z + uz * cos + vz * sin).color(red, g, bl, 0).endVertex();
            }
        }
    }
    /** A soft ellipse of light in the portal's plane: full in the middle, nothing at the rim. */
    private static void blob(Matrix4f m, VertexConsumer out, Tear t, float a, float b, float front, float ra, float rb, float red, float g, float bl, float al) {
        if (al <= 0) return;
        float ax = (float)t.along.x, ay = (float)t.along.y, az = (float)t.along.z, cx = (float)t.across.x, cy = (float)t.across.y, cz = (float)t.across.z;
        float x = (float)(t.c.x + t.f.x * front) + ax * a + cx * b, y = (float)(t.c.y + t.f.y * front) + ay * a + cy * b, z = (float)(t.c.z + t.f.z * front) + az * a + cz * b;
        fan(m, out, x, y, z, ax * ra, ay * ra, az * ra, cx * rb, cy * rb, cz * rb, red, g, bl, al);
    }
    /** Light pass: the dim bulge, nebulae, currents, stars and dust. */
    private static void galaxyGlow(Matrix4f m, VertexConsumer out, Fx r, Tear t, float age, float cut, float time, float life) {
        galaxyTables(r);
        float k = t.open * life, radius = galaxyRadius(t), detail = detail();
        if (k <= 0 || radius < 1) return;
        float ax = (float)t.along.x, ay = (float)t.along.y, az = (float)t.along.z, cx = (float)t.across.x, cy = (float)t.across.y, cz = (float)t.across.z;
        float build = BodyMath.smooth((age - (cut - 40)) / 40), pulse = 1 + .08F * Mth.sin(age * .2F) + .25F * build;
        // The bulge round the core: a deep red glow, hotter towards the middle.
        blob(m, out, t, 0, 0, .1F, radius * .32F, radius * .32F * G_INCL * 1.3F, .55F, .08F, .07F, .3F * k);
        blob(m, out, t, 0, 0, .12F, radius * .14F, radius * .14F * G_INCL * 1.4F, .8F, .5F, .42F, .35F * k * pulse);
        // Nebulae along the arms: crimson clouds and a few bright knots.
        float[] cl = galaxyClouds;
        for (int i = 0, count = (int)(G_CLOUDS * detail); i < count; i++) {
            float rr = cl[i * 5], th = cl[i * 5 + 1] + galaxySpin(rr, time, age, cut), size = cl[i * 5 + 2];
            float a = galA(rr, th, radius), b = galB(rr, th, radius), space = room(t, a, b);
            if (space <= .3F) continue;
            float rad = Math.min(size, space), knot = cl[i * 5 + 4];
            if (knot > 0) blob(m, out, t, a, b, .14F, rad, rad * .7F, .85F, .55F, .52F, .7F * cl[i * 5 + 3] * k);
            else blob(m, out, t, a, b, .1F, rad * 1.3F, rad * .7F, .5F, .06F, .06F, .6F * cl[i * 5 + 3] * k);
        }
        // Currents of dark red energy spiralling in towards the core, pulses running down them.
        for (int c = 0; c < 6; c++) {
            float base = c * Mth.TWO_PI / 6 + .4F;
            Vec3 prev = null;
            for (int s = 0; s <= 28; s++) {
                float rr = 1.05F - s / 28F * (1.05F - G_CORE * 1.3F / radius);
                float th = base + G_WIND * (float)Math.log(1 + rr * 12) + galaxySpin(rr, time, age, cut);
                float a = galA(rr, th, radius), b = galB(rr, th, radius);
                Vec3 p = room(t, a, b) > .2F ? t.c.add(t.f.scale(.16)).add(t.along.scale(a)).add(t.across.scale(b)) : null;
                if (prev != null && p != null) {
                    float wave = ((s / 28F - time * .012F - c * .17F) % 1 + 1) % 1, glowK = .25F + .75F * (float)Math.pow(1 - wave, 6);
                    glowStrip(m, out, prev, p, t.f.cross(p.subtract(prev)).normalize(), .45F, .5F, .03F, .03F, .3F * glowK * k);
                }
                prev = p;
            }
        }
        // Stars: the arms', the background's (turning slowest, further away), and dust (dim, red-brown).
        float[] st = galaxyStars;
        for (int i = 0, count = (int)(G_STARS * detail); i < count; i++) {
            float rr = st[i * 7], kind = st[i * 7 + 4];
            float th = st[i * 7 + 1] + galaxySpin(rr, time, age, cut) * (kind == 1 ? .25F : 1);
            float a = galA(rr, th, radius), b = galB(rr, th, radius);
            if (room(t, a, b) <= .2F) continue;
            float size = st[i * 7 + 2], tw = .55F + .45F * Mth.sin(time * st[i * 7 + 5] + st[i * 7 + 6]), al = st[i * 7 + 3] * tw * k;
            float red, g, bl;
            if (kind == 2) { red = .35F; g = .08F; bl = .07F; al *= .4F; }
            else if (kind == 1) { red = 1; g = .86F; bl = .82F; al *= .7F; }
            else if (rr < .2F) { red = .95F; g = .8F; bl = .72F; al *= .8F; }
            else { boolean hot = i % 3 == 0; red = .9F; g = hot ? .78F : .4F; bl = hot ? .74F : .36F; al *= .8F; }
            float x = (float)(t.c.x + t.f.x * .2F) + ax * a + cx * b, y = (float)(t.c.y + t.f.y * .2F) + ay * a + cy * b, z = (float)(t.c.z + t.f.z * .2F) + az * a + cz * b;
            out.vertex(m, x - ax * size, y - ay * size, z - az * size).color(red, g, bl, al).endVertex();
            out.vertex(m, x - cx * size, y - cy * size, z - cz * size).color(red, g, bl, al).endVertex();
            out.vertex(m, x + ax * size, y + ay * size, z + az * size).color(red, g, bl, al).endVertex();
            out.vertex(m, x + cx * size, y + cy * size, z + cz * size).color(red, g, bl, al).endVertex();
            // The brightest get a little cross of glare.
            if (i % 23 == 0 && kind == 0) {
                float gl = size * 4;
                out.vertex(m, x - ax * gl, y - ay * gl, z - az * gl).color(red, g, bl, 0).endVertex();
                out.vertex(m, x - cx * size * .3F, y - cy * size * .3F, z - cz * size * .3F).color(red, g, bl, al * .7F).endVertex();
                out.vertex(m, x + ax * gl, y + ay * gl, z + az * gl).color(red, g, bl, 0).endVertex();
                out.vertex(m, x + cx * size * .3F, y + cy * size * .3F, z + cz * size * .3F).color(red, g, bl, al * .7F).endVertex();
            }
        }
    }

    /** How strong the rift's darkening of the sky is now (0..1), over every rift. */
    private static float riftAmbience(float time) {
        float best = 0;
        for (Fx r : RIFTS) {
            float age = time - r.start, cut = (float)r.z2;
            if (age < 0 || age > r.end - r.start) continue;
            float k = BodyMath.smooth((age - RIFT_BURST_AT) / 30) * (1 - BodyMath.smooth((age - cut - 15) / 25));
            best = Math.max(best, k);
        }
        return best;
    }
    /** The sky goes dark crimson round the camera (behind everything: terrain and the portal cover it). */
    private static void skyDome(Matrix4f m, VertexConsumer out, Vec3 cam, float k) {
        if (k <= 0) return;
        float radius = 240;
        int rings = 10, segs = 24;
        for (int i = 0; i < rings; i++) {
            float p0 = -.25F + (Mth.HALF_PI + .25F) * i / rings, p1 = -.25F + (Mth.HALF_PI + .25F) * (i + 1) / rings;
            float a0 = k * (.32F + .38F * Math.max(0, Mth.sin(p0))), a1 = k * (.32F + .38F * Math.max(0, Mth.sin(p1)));
            for (int j = 0; j < segs; j++) {
                float y0 = Mth.TWO_PI * j / segs, y1 = Mth.TWO_PI * (j + 1) / segs;
                domeV(m, out, cam, radius, p0, y0, a0); domeV(m, out, cam, radius, p0, y1, a0);
                domeV(m, out, cam, radius, p1, y1, a1); domeV(m, out, cam, radius, p1, y0, a1);
            }
        }
    }
    private static void domeV(Matrix4f m, VertexConsumer out, Vec3 cam, float radius, float pitch, float yaw, float a) {
        float c = Mth.cos(pitch);
        out.vertex(m, (float)cam.x + c * Mth.cos(yaw) * radius, (float)cam.y + Mth.sin(pitch) * radius, (float)cam.z + c * Mth.sin(yaw) * radius)
                .color(.14F, .005F, .025F, a).endVertex();
    }
    /** 0..1, the same for the same key. */
    private static float hash(int key) {
        int x = key; x ^= x >>> 16; x *= 0x7feb352d; x ^= x >>> 15; x *= 0x846ca68b; x ^= x >>> 16;
        return (x >>> 8) / 16777216F;
    }
    /** The fog (the horizon) turns dark crimson with it. */
    @SubscribeEvent public static void riftFog(net.minecraftforge.client.event.ViewportEvent.ComputeFogColor event) {
        var level = Minecraft.getInstance().level;
        if (level == null || RIFTS.isEmpty()) return;
        float k = .75F * riftAmbience(level.getGameTime() + (float)event.getPartialTick());
        if (k <= 0) return;
        event.setRed(Mth.lerp(k, event.getRed(), .12F));
        event.setGreen(Mth.lerp(k, event.getGreen(), .01F));
        event.setBlue(Mth.lerp(k, event.getBlue(), .025F));
    }
    /**
     * Around the tear: rings of red energy orbiting it in its plane, a shock ring when it tears open, and red cracks
     * running out across the sky from beyond the spikes.
     */
    private static void riftAura(Matrix4f m, VertexConsumer out, Fx r, Tear t, float age, float time, float life) {
        float k = Math.max(t.open, t.burst * .5F) * life;
        if (k <= 0) return;
        Vec3 c = t.c.subtract(t.f.scale(.5));
        // The shock ring as it tears open.
        float shock = Mth.clamp((age - RIFT_OPEN_AT) / 25, 0, 1);
        if (shock > 0 && shock < 1) ellipse(m, out, t, c, t.length / 2 * (1 + 1.4F * shock), (t.half + 6) * (1 + 2.2F * shock), 0, 0, Mth.TWO_PI, 2.5F, (1 - shock) * life);
        // Orbiting rings: broken arcs, each turning its own way.
        RandomSource rnd = RandomSource.create(r.seed * 53);
        for (int i = 0; i < 5; i++) {
            float sa = t.length / 2 * (1.12F + .22F * i), sb = (t.half + 8) * (1.25F + .4F * i), spin = (rnd.nextBoolean() ? 1 : -1) * (.004F + .004F * rnd.nextFloat());
            float off = rnd.nextFloat() * Mth.TWO_PI, tilt = (rnd.nextFloat() - .5F) * .25F;
            int arcs = 2 + rnd.nextInt(2);
            for (int j = 0; j < arcs; j++) {
                float from = off + time * spin + j * Mth.TWO_PI / arcs, len = .8F + rnd.nextFloat() * 1.2F;
                ellipse(m, out, t, c, sa, sb, tilt, from, from + len, 1.2F, (.55F - .07F * i) * k);
            }
        }
        // Cracks of red light across the sky, flickering.
        RandomSource cracks = RandomSource.create(r.seed * 61);
        int n = t.top.length - 1;
        for (int i = 0; i < 12; i++) {
            float s = cracks.nextBoolean() ? 1 : -1;
            int at = 6 + cracks.nextInt(n - 12);
            Vec3 p = (s > 0 ? t.top : t.bottom)[at].add(t.across.scale(s * (5 + cracks.nextFloat() * 6))).subtract(t.f.scale(.6));
            Vec3 dir = t.across.scale(s).add(t.along.scale(cracks.nextFloat() * 2 - 1)).normalize();
            float flick = .7F + .3F * Mth.sin(time * (.5F + cracks.nextFloat()) + i);
            int steps = 7;
            for (int step = 0; step < steps && step < steps * t.open; step++) {
                dir = dir.add(t.along.scale((cracks.nextFloat() - .5F) * .9F)).add(t.across.scale(s * .2F)).normalize();
                Vec3 q = p.add(dir.scale(2.5F + cracks.nextFloat() * 3));
                Vec3 across = t.f.cross(dir).normalize();
                float w = 1 - step / (float)steps;
                glowStrip(m, out, p, q, across, 1.4F * w, 1, .08F, .05F, .35F * flick * k);
                glowStrip(m, out, p, q, across, .3F * w, 1, .55F, .4F, .9F * flick * k);
                p = q;
            }
        }
    }
    /** An arc of an ellipse (radii sa along, sb across, turned by tilt) round c in the portal's plane. */
    private static void ellipse(Matrix4f m, VertexConsumer out, Tear t, Vec3 c, float sa, float sb, float tilt, float from, float to, float width, float a) {
        if (a <= 0) return;
        Vec3 u = t.along.scale(Mth.cos(tilt)).add(t.across.scale(Mth.sin(tilt))), v = t.across.scale(Mth.cos(tilt)).subtract(t.along.scale(Mth.sin(tilt)));
        int seg = Math.max(4, (int)((to - from) / Mth.TWO_PI * 64));
        Vec3 prev = null;
        for (int s = 0; s <= seg; s++) {
            float ang = from + (to - from) * s / seg, fadeEnds = Mth.sin(Mth.PI * s / seg);
            Vec3 p = c.add(u.scale(Mth.cos(ang) * sa)).add(v.scale(Mth.sin(ang) * sb));
            if (prev != null) {
                Vec3 across = t.f.cross(p.subtract(prev)).normalize();
                glowStrip(m, out, prev, p, across, width * 2.5F, 1, .07F, .04F, .35F * a * fadeEnds);
                glowStrip(m, out, prev, p, across, width * .3F, 1, .4F, .3F, a * fadeEnds);
            }
            prev = p;
        }
    }
    /**
     * Fragments of reality: black voxel cubes flung out by the burst, drifting and tumbling around the tear and down
     * towards the players. {centre, half-axis x, y, z} for each; solid in the opaque pass, red edges in the light pass.
     */
    private static List<Vec3[]> fragments(Fx r, Tear t, float age, float time) {
        float shown = Math.max(t.open, t.burst);
        List<Vec3[]> list = new ArrayList<>();
        if (shown <= 0 || t.close <= .01F) return list;
        RandomSource bits = RandomSource.create(r.seed * 17);
        float out0 = BodyMath.smooth((age - RIFT_BURST_AT) / 25);
        for (int k = 0; k < 110; k++) {
            float u = (bits.nextFloat() * 2 - 1) * 1.15F, v = (float)bits.nextGaussian() * .9F, toward = bits.nextFloat();
            float size = (.35F + bits.nextFloat() * 1.1F) * t.close, spin = (bits.nextFloat() - .5F) * .06F;
            float rx = bits.nextFloat() - .5F, ry = bits.nextFloat() - .5F, rz = bits.nextFloat() - .5F, start = bits.nextFloat() * 6;
            Vec3 p = t.c.add(t.along.scale(u * t.length * .55F)).add(t.across.scale(v * (t.half + 14) * out0))
                    .add(t.f.scale(toward * toward * 30 * out0)).add(0, Mth.sin(time * .03F + k) * .8F - toward * toward * 10 * out0, 0);
            var q = new org.joml.Quaternionf().rotationAxis(start + time * spin, rx, ry, rz + .01F);
            Vector3f ex = q.transform(new Vector3f(size, 0, 0)), ey = q.transform(new Vector3f(0, size, 0)), ez = q.transform(new Vector3f(0, 0, size));
            list.add(new Vec3[]{p, new Vec3(ex.x, ex.y, ex.z), new Vec3(ey.x, ey.y, ey.z), new Vec3(ez.x, ez.y, ez.z)});
        }
        return list;
    }
    private static Vec3 corner(Vec3[] f, int i) {
        return f[0].add(f[1].scale((i & 1) == 0 ? -1 : 1)).add(f[2].scale((i & 2) == 0 ? -1 : 1)).add(f[3].scale((i & 4) == 0 ? -1 : 1));
    }
    private static final int[][] CUBE_FACES = {{0, 1, 3, 2}, {4, 5, 7, 6}, {0, 1, 5, 4}, {2, 3, 7, 6}, {0, 2, 6, 4}, {1, 3, 7, 5}};
    private static final int[][] CUBE_EDGES = {{0, 1}, {2, 3}, {4, 5}, {6, 7}, {0, 2}, {1, 3}, {4, 6}, {5, 7}, {0, 4}, {1, 5}, {2, 6}, {3, 7}};
    /** Opaque pass: the cubes, black with a hint of red on some faces (voxel shading). */
    private static void fragmentsSolid(Matrix4f m, VertexConsumer out, Fx r, Tear t, float age, float time) {
        for (Vec3[] f : fragments(r, t, age, time))
            for (int s = 0; s < 6; s++) {
                float tone = s < 2 ? .07F : s < 4 ? .04F : .02F;
                int[] q = CUBE_FACES[s];
                quad(m, out, corner(f, q[0]), corner(f, q[1]), corner(f, q[2]), corner(f, q[3]), tone, tone * .05F, tone * .15F, 1);
            }
    }
    /** Light pass: thin red edges on the cubes, lit by the portal. */
    private static void fragmentsGlow(Matrix4f m, VertexConsumer out, Fx r, Tear t, float age, float time, float life) {
        float k = Math.max(t.open, t.burst) * life;
        int i = 0;
        for (Vec3[] f : fragments(r, t, age, time)) {
            float a = (.25F + .2F * Mth.sin(time * .3F + i++)) * k;
            for (int[] e : CUBE_EDGES) {
                Vec3 p = corner(f, e[0]), q = corner(f, e[1]), across = t.f.cross(q.subtract(p));
                if (across.lengthSqr() < 1.0E-6) across = f[1].cross(q.subtract(p));
                glowStrip(m, out, p, q, across.normalize(), .14F, 1, .15F, .08F, a);
            }
        }
    }
    /**
     * Black jagged spikes off both edges, fanning outwards towards the ends (wings): pure black, opaque, writing depth
     * and a little in front of the portal (towards the players), so the red haze behind them outlines them without
     * lighting them, while the arm, nearer still, is drawn over them.
     */
    private static void riftSpikes(Matrix4f m, VertexConsumer out, Fx r, float time) {
        float age = time - r.start;
        if (age < 0 || age > r.end - r.start) return;
        Tear t = tear(r, age);
        if (t.close <= .01F || t.length <= .1F || t.open <= 0) return;
        int n = t.top.length - 1;
        Vec3 front = t.f.scale(.4);
        // A thick solid black rim along the tear: out into the sky and a little in over the galaxy's edge, so no light
        // slips between the galaxy and the spikes (the soft black spreading from it, both ways, is translucent: rift()).
        for (int i = 0; i < n; i++) for (int s = -1; s <= 1; s += 2) {
            Vec3[] edge = s > 0 ? t.top : t.bottom;
            float k = t.open * t.close, w0 = rimOut(t, i) * k, w1 = rimOut(t, i + 1) * k, in0 = rimIn(t, i) * k, in1 = rimIn(t, i + 1) * k;
            Vec3 ac = t.across.scale(s);
            quad(m, out, edge[i].add(ac.scale(-in0)).add(front), edge[i + 1].add(ac.scale(-in1)).add(front),
                    edge[i + 1].add(ac.scale(w1)).add(front), edge[i].add(ac.scale(w0)).add(front), 0, 0, 0, 1);
        }
    }
    /**
     * The black spikes off both edges, fanning outwards towards the ends (wings): {base a, base b, tip} in the portal's
     * plane, the same for the black pass and the red light. Two rows: the big ones on every segment and smaller ones
     * between them, so the border is dense. Opaque: they shrink away as the portal closes instead of fading.
     */
    private static List<Vec3[]> spikes(Fx r, Tear t, float time) {
        int n = t.top.length - 1;
        RandomSource random = RandomSource.create(r.seed * 3);
        List<Vec3[]> list = new ArrayList<>(n * 4);
        for (int i = 0; i < n; i++) for (int s = -1; s <= 1; s += 2) {
            Vec3[] edge = s > 0 ? t.top : t.bottom;
            float u = -1 + 2F * (i + .5F) / n;
            for (int row = 0; row < 2; row++) {
                float k = random.nextFloat(), spread = (random.nextFloat() - .5F) * .6F;
                float len = (row == 0 ? .5F + 8 * k * k : .4F + 3.5F * k) * (.4F + t.shape[i]) * t.open + .2F * Mth.sin(time * .2F + i + row * 2.1F);
                Vec3 dir = t.across.scale(s).add(t.along.scale(u * 1.4F + spread)).normalize();
                Vec3 a = edge[i], b = edge[i + 1];
                if (row == 1) { a = edge[i].lerp(edge[i + 1], .5); b = edge[i + 1].lerp(edge[Math.min(n, i + 2)], .5); }
                list.add(new Vec3[]{a, b, a.add(b).scale(.5).add(dir.scale(len * t.close))});
            }
        }
        return list;
    }
    /** The depths behind the galaxy: solid black with a hint of red, filling the tear. */
    private static void riftDepths(Matrix4f m, VertexConsumer out, Fx r, float time) {
        float age = time - r.start;
        if (age < 0 || age > r.end - r.start) return;
        Tear t = tear(r, age);
        if (t.close <= .01F || t.length <= .1F || t.open <= 0) return;
        for (int i = 0; i < t.top.length - 1; i++) quad(m, out, t.top[i], t.top[i + 1], t.bottom[i + 1], t.bottom[i], .07F, .008F, .015F, 1);
    }
    /** A ray of light from p along dir: full at its foot, fading to nothing at its tip. */
    private static void ray(Matrix4f m, VertexConsumer out, Vec3 p, Vec3 dir, Vec3 normal, float length, float width, float r, float g, float b, float a) {
        Vec3 w = normal.cross(dir).normalize().scale(width / 2), tip = p.add(dir.scale(length));
        Vec3 p0 = p.subtract(w), p1 = p.add(w);
        out.vertex(m, (float)p0.x, (float)p0.y, (float)p0.z).color(r, g, b, a).endVertex();
        out.vertex(m, (float)p1.x, (float)p1.y, (float)p1.z).color(r, g, b, a).endVertex();
        out.vertex(m, (float)tip.x, (float)tip.y, (float)tip.z).color(r, g, b, 0).endVertex();
        out.vertex(m, (float)tip.x, (float)tip.y, (float)tip.z).color(r, g, b, 0).endVertex();
    }
    /** A jagged lightning bolt through the sky, branching once. */
    private static void skyBolt(Matrix4f m, VertexConsumer out, Tear t, Vec3 p, Vec3 dir, RandomSource random, int steps, float stepLength, float width, float a) {
        for (int s = 0; s < steps; s++) {
            Vec3 jag = dir.add(t.along.scale((random.nextFloat() - .5F) * 1.2F)).add(0, (random.nextFloat() - .5F) * .8F, 0).normalize();
            Vec3 q = p.add(jag.scale(stepLength * (.6F + random.nextFloat() * .8F)));
            Vec3 across = t.f.cross(jag).normalize();
            float k = a * (1 - s / (float)steps * .5F);
            glowStrip(m, out, p, q, across, width * 2.2F, 1, .12F, .08F, .35F * k);
            glowStrip(m, out, p, q, across, width * .5F, 1, .5F, .45F, .8F * k);
            glowStrip(m, out, p, q, across, width * .15F, 1, .97F, .95F, k);
            if (s == steps / 2 && steps > 4) skyBolt(m, out, t, q, dir.add(t.along.scale(random.nextBoolean() ? .8 : -.8)).normalize(), random, steps / 2, stepLength * .7F, width * .6F, a * .7F);
            p = q;
        }
    }
    // ---------------------------------------------------------------- El Cubo's attacks
    private static void cubeFx(Matrix4f m, VertexConsumer out, Fx f, float time, boolean glow) {
        float k = Mth.clamp((time - f.start) / Math.max(1F, f.end - f.start), 0, 1);
        Vec3 from = new Vec3(f.x, f.y, f.z);
        switch (f.kind) {
            case CUBE_ORB -> {
                // A ball of black energy arcing down from the cube, a red glow round it and a trail.
                Vec3 to = new Vec3(f.x2, f.size + .6, f.z2), at = from.lerp(to, k).add(0, Math.sin(k * Math.PI) * 4, 0);
                float r = .7F;
                if (!glow) octahedron(m, out, at, r, .02F, 0, .02F, .95F);
                else {
                    octahedron(m, out, at, r * 1.8F, 1, .1F, .07F, .35F);
                    octahedron(m, out, at, r * 1.15F, 1, .5F, .45F, .5F);
                    Vec3 back = from.lerp(to, Math.max(0, k - .12F)).add(0, Math.sin(Math.max(0, k - .12F) * Math.PI) * 4, 0);
                    Vec3 dir = at.subtract(back);
                    if (dir.lengthSqr() > 1.0E-4) {
                        Vec3 across = dir.cross(new Vec3(0, 1, 0));
                        if (across.lengthSqr() < 1.0E-4) across = new Vec3(1, 0, 0);
                        glowStrip(m, out, back, at, across.normalize(), r, 1, .2F, .15F, .5F);
                        glowStrip(m, out, back, at, new Vec3(0, 1, 0), r, 1, .2F, .15F, .5F);
                    }
                }
            }
            case CUBE_BEAM -> {
                // A blade of light from the cube down onto the strip, fading.
                if (!glow) return;
                float a = 1 - k;
                Vec3 g0 = new Vec3(f.x, f.size + .1, f.z), g1 = new Vec3(f.x2, f.size + .1, f.z2);
                for (Vec3[] tri : new Vec3[][]{{from, g0, g1}}) {
                    out.vertex(m, (float)tri[0].x, (float)tri[0].y, (float)tri[0].z).color(1, .9F, .85F, .8F * a).endVertex();
                    out.vertex(m, (float)tri[1].x, (float)tri[1].y, (float)tri[1].z).color(1, .2F, .15F, .5F * a).endVertex();
                    out.vertex(m, (float)tri[2].x, (float)tri[2].y, (float)tri[2].z).color(1, .2F, .15F, .2F * a).endVertex();
                    out.vertex(m, (float)tri[2].x, (float)tri[2].y, (float)tri[2].z).color(1, .2F, .15F, .2F * a).endVertex();
                }
                Vec3 along = g1.subtract(g0).normalize(), side = along.cross(new Vec3(0, 1, 0)).normalize();
                glowStrip(m, out, g0, g1, side, (float)net.smartgo.smartcraft.entity.DarkgoBalance.CUBE_BEAM_WIDTH * 1.6F, 1, .15F, .1F, .6F * a);
                glowStrip(m, out, g0, g1, side, .3F, 1, .95F, .9F, a);
                glowStrip(m, out, from, g1, side, .8F, 1, .5F, .45F, .8F * a);
            }
            case CUBE_BOOM -> {
                // Shells of black, red and white light blowing out.
                float r = f.size * BodyMath.smooth(Math.min(1, k * 2.2F)), fade = 1 - k;
                if (!glow) sphere(m, out, from, r * .75F, .02F, 0, .02F, .85F * fade * fade);
                else {
                    sphere(m, out, from, r, 1, .12F, .08F, .35F * fade);
                    sphere(m, out, from, r * .5F, 1, .85F, .8F, Math.max(0, 1 - k * 2.5F));
                    RandomSource rays = RandomSource.create(f.seed);
                    for (int i = 0; i < 30; i++) {
                        Vec3 dir = new Vec3(rays.nextGaussian(), rays.nextGaussian(), rays.nextGaussian()).normalize();
                        Vec3 tip = from.add(dir.scale(r * (1.1F + .6F * rays.nextFloat())));
                        Vec3 across = dir.cross(new Vec3(0, 1, 0));
                        if (across.lengthSqr() < 1.0E-4) across = new Vec3(1, 0, 0);
                        glowStrip(m, out, from, tip, across.normalize(), f.size * .05F, 1, .6F, .55F, .7F * fade);
                    }
                }
            }
            case CUBE_NUKE -> nuke(m, out, f, time, glow);
            default -> {}
        }
    }
    // ---------------------------------------------------------------- El Cubo thrown: the nuclear blast
    /** The rising fireball (which spreads into the mushroom's cap) at age a: centre height over the ground, radius. */
    private static float nukeCapHeight(float a, float range) { return Mth.lerp(BodyMath.smooth(a / 90), range * .2F, range * 1.15F); }
    private static float nukeFireRadius(float a, float range) {
        return range * .34F * BodyMath.smooth(a / 6) + range * .12F * BodyMath.smooth(a / 90);
    }
    private static float nukeWave(float a, float range) { return range * NUKE_WAVE_REACH * Mth.clamp(a / NUKE_WAVE_TICKS, 0, 1); }
    /**
     * A blinding white fireball that swells on the arena, turns red and rises on a column of black smoke into a
     * mushroom cloud, a ring of light and a dome of air racing out over the ground, and rays of light at the start.
     */
    private static void nuke(Matrix4f m, VertexConsumer out, Fx f, float time, boolean glow) {
        float a = time - f.start, range = f.size, life = f.end - f.start;
        if (a < 0) return;
        float fade = 1 - BodyMath.smooth((a - (life - 80)) / 80);
        Vec3 ground = new Vec3(f.x, f.y, f.z);
        float capY = nukeCapHeight(a, range), fire = nukeFireRadius(a, range);
        float spread = BodyMath.smooth((a - 15) / 70);
        float capX = fire * (1 + .75F * spread), capH = fire * (1 - .45F * spread);
        Vec3 cap = ground.add(0, capY, 0);
        float stemR = range * .1F * BodyMath.smooth((a - 6) / 35), heat = Mth.clamp(a / 45, 0, 1);
        float wave = nukeWave(a, range), waveK = Mth.clamp(a / NUKE_WAVE_TICKS, 0, 1);
        if (!glow) {
            // Smoke: the stem, the cap and the skirt of dust round the foot, black with a red tinge.
            float smoke = fade * BodyMath.smooth((a - 10) / 30);
            if (smoke > 0) {
                cylinder(m, out, ground, capY - capH * .5F, stemR, stemR * .55F, .05F, .01F, .015F, .85F * smoke);
                ellipsoid(m, out, cap, capX * 1.08F, capH * 1.08F, .06F, .01F, .02F, .8F * smoke * BodyMath.smooth((a - 25) / 50));
                ellipsoid(m, out, cap.add(0, -capH * .45F, 0), capX * .95F, capH * .4F, .08F, .02F, .02F, .7F * smoke);
                ellipsoid(m, out, ground, range * .55F * BodyMath.smooth(a / 40), range * .12F, .07F, .02F, .02F, .75F * smoke);
            }
            return;
        }
        // The fireball: white hot at first, then burning red and dimming as the cap spreads.
        float g = Mth.lerp(heat, .97F, .2F), b = Mth.lerp(heat, .95F, .12F), burn = fade * (1 - .55F * BodyMath.smooth((a - 60) / 100));
        ellipsoid(m, out, cap, capX * 1.3F, capH * 1.3F, 1, g * .5F, b * .4F, .4F * burn);
        ellipsoid(m, out, cap, capX, capH, 1, g, b, .75F * burn);
        ellipsoid(m, out, cap, capX * .6F, capH * .6F, 1, Math.min(1, g + .3F), Math.min(1, b + .3F), .9F * burn * (1 - .6F * heat));
        // Glowing veins up the stem.
        if (stemR > 0) cylinder(m, out, ground, capY - capH * .5F, stemR * .55F, stemR * .3F, 1, .25F, .12F, .45F * burn);
        // The first instants: blinding light everywhere.
        if (a < 14) {
            float k = 1 - a / 14;
            sphere(m, out, ground, range * 1.4F * BodyMath.smooth(a / 4), 1, 1, 1, k);
            RandomSource rays = RandomSource.create(f.seed);
            for (int i = 0; i < 48; i++) {
                Vec3 dir = new Vec3(rays.nextGaussian(), Math.abs(rays.nextGaussian()) + .1, rays.nextGaussian()).normalize();
                Vec3 tip = ground.add(dir.scale(range * (2 + 2 * rays.nextFloat()) * BodyMath.smooth(a / 5)));
                Vec3 across = dir.cross(new Vec3(0, 1, 0));
                if (across.lengthSqr() < 1.0E-4) across = new Vec3(1, 0, 0);
                glowStrip(m, out, ground, tip, across.normalize(), range * .06F, 1, .9F, .85F, k);
            }
        }
        // The blast wave: a ring of light racing over the ground and a dome of shimmering air over it.
        if (waveK < 1) {
            float wk = 1 - waveK;
            ring(m, out, ground.add(0, .3, 0), wave, Math.max(2, wave * .08F), 1, .85F, .8F, .9F * wk);
            ring(m, out, ground.add(0, .3, 0), wave * .97F, Math.max(5, wave * .25F), 1, .2F, .1F, .45F * wk);
            ellipsoid(m, out, ground, wave, wave * .45F, 1, .75F, .7F, .22F * wk);
        }
        // A second, fainter ring of fire on the ground that lingers.
        float ember = fade * (1 - BodyMath.smooth((a - 40) / 120));
        if (ember > 0) ring(m, out, ground.add(0, .2, 0), range * .6F * BodyMath.smooth(a / 30), range * .25F, 1, .25F, .08F, .5F * ember);
    }
    /** An ellipsoid (rx across, ry up). */
    private static void ellipsoid(Matrix4f m, VertexConsumer out, Vec3 c, float rx, float ry, float red, float g, float b, float a) {
        if (rx <= .01F || ry <= .01F || a <= 0) return;
        int lat = 12, lon = 24;
        for (int i = 0; i < lat; i++) for (int j = 0; j < lon; j++) {
            float t0 = Mth.PI * i / lat - Mth.HALF_PI, t1 = Mth.PI * (i + 1) / lat - Mth.HALF_PI, p0 = Mth.TWO_PI * j / lon, p1 = Mth.TWO_PI * (j + 1) / lon;
            quad(m, out, epoint(c, rx, ry, t0, p0), epoint(c, rx, ry, t0, p1), epoint(c, rx, ry, t1, p1), epoint(c, rx, ry, t1, p0), red, g, b, a);
        }
    }
    private static Vec3 epoint(Vec3 c, float rx, float ry, float lat, float lon) {
        return c.add(Mth.cos(lat) * Mth.cos(lon) * rx, Mth.sin(lat) * ry, Mth.cos(lat) * Mth.sin(lon) * rx);
    }
    /** A column from the ground up to {@code height}, radius r0 at the foot and r1 at the top. */
    private static void cylinder(Matrix4f m, VertexConsumer out, Vec3 foot, float height, float r0, float r1, float red, float g, float b, float a) {
        if (height <= 0 || r0 <= .01F || a <= 0) return;
        int n = 20;
        for (int j = 0; j < n; j++) {
            float p0 = Mth.TWO_PI * j / n, p1 = Mth.TWO_PI * (j + 1) / n;
            quad(m, out, foot.add(Mth.cos(p0) * r0, 0, Mth.sin(p0) * r0), foot.add(Mth.cos(p1) * r0, 0, Mth.sin(p1) * r0),
                    foot.add(Mth.cos(p1) * r1, height, Mth.sin(p1) * r1), foot.add(Mth.cos(p0) * r1, height, Mth.sin(p0) * r1), red, g, b, a);
        }
    }
    /** A flat band on the ground, outer radius r, this wide. */
    private static void ring(Matrix4f m, VertexConsumer out, Vec3 c, float r, float width, float red, float g, float b, float a) {
        if (r <= .01F || a <= 0) return;
        float in = Math.max(0, r - width);
        int n = 48;
        for (int j = 0; j < n; j++) {
            float p0 = Mth.TWO_PI * j / n, p1 = Mth.TWO_PI * (j + 1) / n;
            quad(m, out, c.add(Mth.cos(p0) * in, 0, Mth.sin(p0) * in), c.add(Mth.cos(p1) * in, 0, Mth.sin(p1) * in),
                    c.add(Mth.cos(p1) * r, 0, Mth.sin(p1) * r), c.add(Mth.cos(p0) * r, 0, Mth.sin(p0) * r), red, g, b, a);
        }
    }
    /** Smoke, fire and sound while the blast plays out: the roar and the quake reach this player with the blast wave. */
    private static void nukeTick(net.minecraft.client.multiplayer.ClientLevel level, long now) {
        if (nukeStart == Long.MIN_VALUE) return;
        long a = now - nukeStart;
        if (a < 0 || a > net.smartgo.smartcraft.entity.DarkgoBalance.CUBE_NUKE_TICKS) { nukeStart = Long.MIN_VALUE; return; }
        float range = nukeRange;
        // Fire and dust thrown up all round the blast wave.
        if (a <= NUKE_WAVE_TICKS) {
            float r = nukeWave(a, range);
            for (int i = 0; i < 16; i++) {
                float p = RANDOM.nextFloat() * Mth.TWO_PI;
                double x = nukeAt.x + Mth.cos(p) * r, z = nukeAt.z + Mth.sin(p) * r;
                level.addAlwaysVisibleParticle(i % 4 == 0 ? ParticleTypes.EXPLOSION : ParticleTypes.LARGE_SMOKE, true, x, nukeAt.y + 1, z,
                        Mth.cos(p) * .6, .15, Mth.sin(p) * .6);
                if (i % 2 == 0) level.addAlwaysVisibleParticle(RED, true, x, nukeAt.y + .5, z, Mth.cos(p) * .8, .3, Mth.sin(p) * .8);
            }
        }
        // Smoke rolling up the stem into the cap.
        if (a < 200) {
            float capY = nukeCapHeight(a, range), stem = range * .1F;
            for (int i = 0; i < 6; i++) {
                float p = RANDOM.nextFloat() * Mth.TWO_PI, h = RANDOM.nextFloat() * capY;
                level.addAlwaysVisibleParticle(ParticleTypes.CAMPFIRE_SIGNAL_SMOKE, true, nukeAt.x + Mth.cos(p) * stem, nukeAt.y + h, nukeAt.z + Mth.sin(p) * stem, 0, .25, 0);
            }
            float fire = nukeFireRadius(a, range);
            for (int i = 0; i < 4; i++) {
                Vec3 dir = new Vec3(RANDOM.nextGaussian(), RANDOM.nextGaussian() * .5, RANDOM.nextGaussian()).normalize().scale(fire * 1.2);
                level.addAlwaysVisibleParticle(i % 2 == 0 ? ParticleTypes.FLAME : ParticleTypes.LARGE_SMOKE, true, nukeAt.x + dir.x, nukeAt.y + capY + dir.y, nukeAt.z + dir.z, 0, .05, 0);
            }
        }
        // The roar arrives with the wave, then the ground keeps rumbling.
        var player = Minecraft.getInstance().player;
        if (player == null || nukeStrength <= 0) return;
        long arrive = nukeArrival(player.position());
        Vec3 ear = player.getEyePosition();
        float loud = .5F + 1.5F * nukeStrength;
        if (a == arrive) {
            level.playLocalSound(ear.x, ear.y, ear.z, SoundEvents.GENERIC_EXPLODE, SoundSource.HOSTILE, 4 * loud, .5F, false);
            level.playLocalSound(ear.x, ear.y, ear.z, SoundEvents.DRAGON_FIREBALL_EXPLODE, SoundSource.HOSTILE, 4 * loud, .5F, false);
            level.playLocalSound(ear.x, ear.y, ear.z, SoundEvents.WARDEN_SONIC_BOOM, SoundSource.HOSTILE, 4 * loud, .5F, false);
            level.playLocalSound(ear.x, ear.y, ear.z, SoundEvents.ENDER_DRAGON_DEATH, SoundSource.HOSTILE, 2 * loud, .5F, false);
        } else if (a > arrive && a < arrive + 120 && (a - arrive) % 7 == 0) {
            float k = 1 - (a - arrive) / 120F;
            level.playLocalSound(ear.x, ear.y, ear.z, SoundEvents.GENERIC_EXPLODE, SoundSource.HOSTILE, 2 * loud * k, .5F + RANDOM.nextFloat() * .1F, false);
        }
    }
    /** Ticks after the blast until its wave reaches this spot (horizontally). */
    private static long nukeArrival(Vec3 at) {
        double dx = at.x - nukeAt.x, dz = at.z - nukeAt.z;
        double speed = nukeRange * NUKE_WAVE_REACH / NUKE_WAVE_TICKS;
        return (long)Math.ceil(Math.sqrt(dx * dx + dz * dz) / Math.max(.1, speed));
    }
    /** Ticks since the blast (with partial), or -1 when there is none. */
    private static float nukeAge(float partial) {
        var level = Minecraft.getInstance().level;
        if (level == null || nukeStart == Long.MIN_VALUE) return -1;
        float a = level.getGameTime() + partial - nukeStart;
        return a < 0 ? -1 : a;
    }
    /** The screen goes white, holds, then fades through orange-red back to the world (over the death screen too). */
    private static void nukeWhiteOut(net.minecraft.client.gui.GuiGraphics g, int width, int height, float partial) {
        float a = nukeAge(partial);
        if (a < 0 || nukeStrength <= 0) return;
        float fadeK = Mth.clamp((a - NUKE_WHITE_HOLD) / NUKE_WHITE_FADE, 0, 1);
        float alpha = nukeStrength * (1 - fadeK * fadeK) * Math.min(1, a / 1.5F + .6F);
        if (alpha <= 0) return;
        int r = 255, gr = (int)Mth.lerp(fadeK, 255, 120), b = (int)Mth.lerp(fadeK, 252, 70);
        g.fill(0, 0, width, height, (int)(alpha * 255) << 24 | r << 16 | gr << 8 | b);
    }
    @SubscribeEvent public static void nukeOverlay(net.minecraftforge.client.event.RenderGuiEvent.Post event) {
        if (Minecraft.getInstance().screen != null) return; // drawn over the screen instead
        nukeWhiteOut(event.getGuiGraphics(), event.getWindow().getGuiScaledWidth(), event.getWindow().getGuiScaledHeight(), event.getPartialTick());
    }
    @SubscribeEvent public static void nukeOverScreen(net.minecraftforge.client.event.ScreenEvent.Render.Post event) {
        nukeWhiteOut(event.getGuiGraphics(), event.getScreen().width, event.getScreen().height, event.getPartialTick());
    }
    /** The ground quakes: a jolt when the blast wave hits, then a long fading tremor. */
    @SubscribeEvent public static void nukeQuake(net.minecraftforge.client.event.ViewportEvent.ComputeCameraAngles event) {
        float partial = (float)event.getPartialTick(), a = nukeAge(partial);
        var player = Minecraft.getInstance().player;
        if (a < 0 || player == null || nukeStrength <= 0) return;
        float since = a - nukeArrival(player.position());
        float amount = since < 0 ? .4F : (1.2F + 5 * Math.max(0, 1 - since / 12)) * (1 - Mth.clamp(since / NUKE_QUAKE_TICKS, 0, 1));
        amount *= nukeStrength;
        if (amount <= 0) return;
        event.setPitch(event.getPitch() + Mth.sin(a * 7.3F) * amount);
        event.setYaw(event.getYaw() + Mth.sin(a * 5.9F + 1) * amount * .8F);
        event.setRoll(event.getRoll() + Mth.sin(a * 9.7F + 2) * amount * .6F);
    }
    private static void octahedron(Matrix4f m, VertexConsumer out, Vec3 c, float r, float red, float g, float b, float a) {
        Vec3[] v = {c.add(r, 0, 0), c.add(0, 0, r), c.add(-r, 0, 0), c.add(0, 0, -r)};
        Vec3 top = c.add(0, r, 0), bottom = c.add(0, -r, 0);
        for (int i = 0; i < 4; i++) {
            quad(m, out, top, v[i], v[(i + 1) % 4], top, red, g, b, a);
            quad(m, out, bottom, v[(i + 1) % 4], v[i], bottom, red, g, b, a);
        }
    }
    private static void sphere(Matrix4f m, VertexConsumer out, Vec3 c, float r, float red, float g, float b, float a) {
        if (r <= .01F || a <= 0) return;
        int lat = 8, lon = 14;
        for (int i = 0; i < lat; i++) for (int j = 0; j < lon; j++) {
            float t0 = Mth.PI * i / lat - Mth.HALF_PI, t1 = Mth.PI * (i + 1) / lat - Mth.HALF_PI, p0 = Mth.TWO_PI * j / lon, p1 = Mth.TWO_PI * (j + 1) / lon;
            quad(m, out, point(c, r, t0, p0), point(c, r, t0, p1), point(c, r, t1, p1), point(c, r, t1, p0), red, g, b, a);
        }
    }
    private static Vec3 point(Vec3 c, float r, float lat, float lon) {
        return c.add(Mth.cos(lat) * Mth.cos(lon) * r, Mth.sin(lat) * r, Mth.cos(lat) * Mth.sin(lon) * r);
    }
    /** The flash over the screen after El Cubo blows up. */
    @SubscribeEvent public static void flash(net.minecraftforge.client.event.RenderGuiEvent.Post event) {
        var level = Minecraft.getInstance().level;
        if (level == null || flashStart == Long.MIN_VALUE) return;
        float t = level.getGameTime() + event.getPartialTick() - flashStart;
        float a = flashStrength * (1 - Mth.clamp(t / 25, 0, 1));
        if (t < 0 || a <= 0) return;
        int white = (int)(a * 255) << 24 | 0xFFF0EE, red = (int)(a * .6F * 255) << 24 | 0xFF2010;
        var g = event.getGuiGraphics();
        g.fill(0, 0, event.getWindow().getGuiScaledWidth(), event.getWindow().getGuiScaledHeight(), t < 6 ? white : red);
    }

    /** How far the smoke reaches off the edge at segment i: it boils (a few layers, each its own rhythm). */
    private static float smoke(float time, int i, int layer) {
        return .6F + layer * .45F + .25F * Mth.sin(time * (.11F + layer * .04F) + i * (1.3F + layer * .7F)) + .15F * Mth.sin(time * .23F + i * 2.9F + layer);
    }
    /** A crack branching off the tear's edge into the sky: a soft-light arc, or a dark crack. */
    private static void crackBranch(Matrix4f m, VertexConsumer out, Tear t, RandomSource random, float width, boolean light, float r, float g, float b, float a) {
        int n = t.top.length - 1, i = 2 + random.nextInt(n - 3);
        boolean upper = random.nextBoolean();
        Vec3 p = light ? t.mid[i] : upper ? t.top[i] : t.bottom[i], away = t.across.scale(upper ? 1 : -1);
        Vec3 dir = away.add(t.along.scale(random.nextFloat() * 1.6F - .8F)).normalize();
        int steps = 4 + random.nextInt(3);
        for (int step = 0; step < steps; step++) {
            dir = dir.add(t.along.scale((random.nextFloat() - .5F) * .9F)).add(away.scale(.25F)).normalize();
            Vec3 q = p.add(dir.scale(1 + random.nextFloat() * 2.2F));
            Vec3 across = t.f.cross(dir).normalize();
            float w = width * (1 - step * .13F);
            if (light) {
                glowStrip(m, out, p, q, across, w * .9F, r, g * .4F, b * .4F, a * .35F);
                glowStrip(m, out, p, q, across, w * .25F, 1, .9F, .85F, a);
            } else fade(m, out, p, q, across, w * .2F, w * .12F, 0, 0, .01F, a);
            p = q;
        }
    }

    /**
     * The arm out of the portal: a Steve arm (square; upper arm and forearm, the elbow bends) of dark energy with a red
     * aura, a sword of energy in its fist. It pushes out of the galaxy, raises the sword, winds up to one side and, PUM,
     * sweeps it across (RIFT_SWING_TICKS: fast, PUM); a deformed streak of red light is left where it cut.
     * Nothing of it shows behind the portal: it really comes out of it, through a ring of red light.
     */
    private static void arm(Matrix4f m, VertexConsumer out, Tear t, float age, float cut, float time, boolean glow) {
        float reachOut = BodyMath.smooth((age - (cut - 110)) / 50);
        if (reachOut <= 0) return;
        float fade = armFade(age, cut);
        if (fade <= 0) return;
        Vec3 f = t.f, side = t.side, up = new Vec3(0, 1, 0);
        // It always comes out on the watcher's side of the tear (seen from behind the portal it would be coming out of
        // its back): turned half round for them.
        Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        if (cam.subtract(t.c).dot(f) < 0) { f = f.scale(-1); side = side.scale(-1); }
        // Everything of the arm is cut at the portal's plane: only what has come out shows.
        clipC = t.c; clipN = f;
        try { armBody(m, out, t, age, cut, time, glow, reachOut, fade, f, side, up); } finally { clipN = null; }
    }
    /** The portal's plane while drawing the arm (null = no clipping): point and outward normal. */
    private static Vec3 clipC, clipN;
    private static boolean behind(Vec3 p) { return clipN != null && p.subtract(clipC).dot(clipN) < 0; }
    private static void armBody(Matrix4f m, VertexConsumer out, Tear t, float age, float cut, float time, boolean glow, float reachOut, float fade,
                                Vec3 f, Vec3 side, Vec3 up) {
        float upper = 17, lower = 17, thick = 9.5F;
        float swingTicks = net.smartgo.smartcraft.entity.DarkgoBalance.RIFT_SWING_TICKS;
        // One continuous motion, never a jump: the fist pushes out of the galaxy first and the arm follows, straight out;
        // it rises and draws the sword up and back over the shoulder, holds it there trembling, and PUM: sweeps across
        // and follows through. The hand moves on an arc (angle, reach, height), the sword turns with it.
        float emerge = 1 - (float)Math.pow(1 - Mth.clamp((age - (cut - 110)) / 45, 0, 1), 3);
        float raise = BodyMath.smooth((age - (cut - 72)) / 48);
        float hold = BodyMath.smooth((age - (cut - 20)) / 16);
        float swing = age < cut ? 0 : 1 - (float)Math.pow(1 - Mth.clamp((age - cut) / swingTicks, 0, 1), 2.8); // PUM, easing out
        float follow = BodyMath.smooth((age - cut - swingTicks) / 10);
        Vec3 shoulder = t.c.add(f.scale(Mth.lerp(emerge, -(upper + lower) * .95F, -2)));
        float tremble = hold * (1 - swing) * .35F * Mth.sin(time * 2.7F);
        double phi = Math.toRadians(Mth.lerp(raise, 0, -62) - 6 * hold + 140 * swing + 10 * follow);
        float reach = Mth.lerp(raise, 31, 26) - 2 * hold + 7 * swing;
        float height = Mth.lerp(raise, 4, 17) + 2 * hold - 24 * swing - 2 * follow + tremble;
        Vec3 radial = f.scale(Math.cos(phi)).add(side.scale(Math.sin(phi)));
        Vec3 tangent = f.scale(-Math.sin(phi)).add(side.scale(Math.cos(phi)));
        Vec3 hand = shoulder.add(radial.scale(reach)).add(up.scale(height));
        // The sword: from up towards the reach (negative: cocked back over the shoulder), lagging behind in the swing.
        double beta = Math.toRadians(Mth.lerp(raise, 10, -40) - 8 * hold + 138 * swing + 8 * follow);
        Vec3 blade = up.scale(Math.cos(beta)).add(radial.scale(Math.sin(beta))).add(tangent.scale(-.45 * Math.sin(Math.PI * swing))).normalize();
        // The elbow always bends the same way (down and back): no flip.
        Vec3 bendHint = up.scale(-.6).add(f.scale(-.5));
        // Two bones: the elbow bends towards the hint.
        double dist = Math.min(hand.distanceTo(shoulder), upper + lower - .05);
        Vec3 toHand = hand.subtract(shoulder).normalize();
        hand = shoulder.add(toHand.scale(dist));
        Vec3 bend = bendHint.subtract(toHand.scale(bendHint.dot(toHand)));
        bend = bend.lengthSqr() < 1.0E-4 ? up : bend.normalize();
        Vec3 elbow = shoulder.add(toHand.scale(dist / 2)).add(bend.scale(Math.sqrt(Math.max(0, upper * upper - dist * dist / 4))));
        Vec3 upperDir = elbow.subtract(shoulder).normalize(), lowerDir = hand.subtract(elbow).normalize();
        // Where it crosses the portal: a square ring of red light around the arm.
        if (glow) {
            Vec3 cross = null, crossDir = null;
            Vec3[][] bones = {{shoulder, elbow}, {elbow, hand}};
            for (Vec3[] b : bones) {
                double da = b[0].subtract(clipC).dot(f), db = b[1].subtract(clipC).dot(f);
                if (da < 0 && db >= 0) { cross = b[0].lerp(b[1], da / (da - db)); crossDir = b[1].subtract(b[0]).normalize(); break; }
            }
            if (cross != null) {
                Vec3 u = side.scale(thick * .75), v = up.scale(thick * .75);
                Vec3[] sq = {cross.add(u).add(v), cross.subtract(u).add(v), cross.subtract(u).subtract(v), cross.add(u).subtract(v)};
                float al = fade * (.7F + .3F * Mth.sin(time * .8F));
                Vec3 lift = f.scale(.2);
                for (int i = 0; i < 4; i++) {
                    Vec3 p = sq[i].add(lift), q = sq[(i + 1) % 4].add(lift), across = f.cross(q.subtract(p)).normalize();
                    glowStrip(m, out, p, q, across, 2.2F, 1, .1F, .08F, .35F * al);
                    glowStrip(m, out, p, q, across, .5F, 1, .8F, .75F, .9F * al);
                }
            }
        }
        // Square bones, the same roll for both; each one runs half its width past the elbow, as on Steve.
        if (!glow) {
            box(m, out, shoulder.subtract(upperDir.scale(thick / 2)), elbow.add(upperDir.scale(thick / 2)), bend, thick, .04F, .005F, .06F, .98F * fade);
            box(m, out, elbow.subtract(lowerDir.scale(thick / 2)), hand, bend, thick * .97F, .04F, .005F, .06F, .98F * fade);
        } else {
            float aura = (.2F + .05F * Mth.sin(time * .9F)) * fade;
            box(m, out, shoulder.subtract(upperDir.scale(thick / 2)), elbow.add(upperDir.scale(thick * .6F)), bend, thick * 1.18F, 1, .1F, .08F, aura);
            box(m, out, elbow.subtract(lowerDir.scale(thick * .6F)), hand.add(lowerDir.scale(.3)), bend, thick * 1.15F, 1, .1F, .08F, aura);
            boxEdges(m, out, shoulder.subtract(upperDir.scale(thick / 2)), elbow.add(upperDir.scale(thick / 2)), bend, thick, .85F * fade);
            boxEdges(m, out, elbow.subtract(lowerDir.scale(thick / 2)), hand, bend, thick * .97F, .85F * fade);
        }
        // Ribbons of light swirling around the arm while it comes out and winds up.
        float ribbons = reachOut * (age < cut ? 1 : 1 - swing) * fade;
        if (glow && ribbons > 0) {
            Vec3 axis = hand.subtract(shoulder).normalize(), u0 = axis.cross(up);
            if (u0.lengthSqr() < 1.0E-4) u0 = axis.cross(f);
            u0 = u0.normalize();
            Vec3 v0 = axis.cross(u0).normalize();
            for (int k = 0; k < 4; k++) {
                float radius = 12 + k * 3.2F, spin = time * (.12F + k * .03F) * (k % 2 == 0 ? 1 : -1) + k * 1.7F;
                Vec3 centre = shoulder.add(hand.subtract(shoulder).scale(.3 + .15 * k));
                Vec3 prev = null;
                for (int j = 0; j <= 18; j++) {
                    float ang = spin + j * .17F;
                    Vec3 q = centre.add(u0.scale(Mth.cos(ang) * radius)).add(v0.scale(Mth.sin(ang) * radius)).add(axis.scale((j - 9) * .5F));
                    if (prev != null && !behind(prev) && !behind(q)) {
                        float al = ribbons * Mth.sin(j / 18F * Mth.PI) * .3F;
                        glowStrip(m, out, prev, q, axis, 1.2F, 1, .25F, .2F, al);
                        glowStrip(m, out, prev, q, axis, .25F, 1, .85F, .8F, al * 1.5F);
                    }
                    prev = q;
                }
            }
        }
        // The sword of energy in its fist (perpendicular to the forearm's end, the way Steve holds one).
        blade = blade.subtract(lowerDir.scale(blade.dot(lowerDir) * .5)).normalize();
        Vec3 flat = blade.cross(up);
        if (flat.lengthSqr() < .05) flat = blade.cross(f);
        flat = flat.normalize();
        pixelSword(m, out, hand, blade, flat, 62, glow, fade, time);
        // The cut: a deformed streak of red light where the blade swept.
        if (glow && age >= cut) {
            float trail = Mth.clamp(1 - (age - cut - swingTicksOf()) / 24, 0, 1) * fade;
            Vec3 centre = shoulder.add(up.scale(-1));
            int steps = 40;
            for (int i = 0; i < steps; i++) {
                float k0 = i / (float)steps, k1 = (i + 1) / (float)steps;
                if (k1 > swing) break;
                Vec3 a0 = streak(centre, f, side, k0, time), a1 = streak(centre, f, side, k1, time);
                Vec3 dir = a1.subtract(a0).normalize(), across = dir.cross(up).cross(dir).normalize();
                float w0 = 2.6F + 2.2F * Mth.sin(k0 * 17 + 1) * Mth.sin(k0 * 7), w1 = 2.6F + 2.2F * Mth.sin(k1 * 17 + 1) * Mth.sin(k1 * 7);
                float al = trail * Mth.sin(k0 * Mth.PI) * 1.2F;
                glowStrip(m, out, a0, a1, across, Math.max(.4F, w0) * 1.6F, 1, .1F, .08F, .3F * al);
                glowStrip(m, out, a0, a1, across, Math.max(.3F, w0) * .6F, 1, .3F, .25F, .85F * al);
                glowStrip(m, out, a0, a1, across, Math.max(.15F, w1) * .25F, 1, .95F, .9F, al);
            }
        }
    }
    /** A point of the cut's streak: an arc in front of the portal, deformed. */
    private static Vec3 streak(Vec3 centre, Vec3 f, Vec3 side, float k, float time) {
        double phi = Math.toRadians(-68 + 140 * k);
        double radius = 50 + 4 * Math.sin(k * 11) + 2 * Math.sin(k * 29 + 2);
        return centre.add(f.scale(Math.cos(phi) * radius)).add(side.scale(Math.sin(phi) * radius)).add(0, 2.2 * Math.sin(k * 9 + 1) + Math.sin(k * 23), 0);
    }
    /** A square bone from a to b, {@code thick} wide, its faces turned by {@code roll}. */
    static void box(Matrix4f m, VertexConsumer out, Vec3 a, Vec3 b, Vec3 roll, float thick, float r, float g, float bl, float al) {
        Vec3[] c = corners(a, b, roll, thick);
        if (c == null) return;
        int[][] faces = {{0, 1, 2, 3}, {4, 5, 6, 7}, {0, 1, 5, 4}, {1, 2, 6, 5}, {2, 3, 7, 6}, {3, 0, 4, 7}};
        for (int[] face : faces) quad(m, out, c[face[0]], c[face[1]], c[face[2]], c[face[3]], r, g, bl, al);
    }
    /** The bone's twelve edges as soft red light. */
    static void boxEdges(Matrix4f m, VertexConsumer out, Vec3 a, Vec3 b, Vec3 roll, float thick, float al) {
        Vec3[] c = corners(a, b, roll, thick);
        if (c == null) return;
        Vec3 axis = b.subtract(a).normalize();
        int[][] edges = {{0, 1}, {1, 2}, {2, 3}, {3, 0}, {4, 5}, {5, 6}, {6, 7}, {7, 4}, {0, 4}, {1, 5}, {2, 6}, {3, 7}};
        for (int[] e : edges) {
            Vec3 p = c[e[0]], q = c[e[1]], dir = q.subtract(p).normalize();
            Vec3 across = dir.cross(Math.abs(dir.dot(axis)) > .9 ? c[(e[0] + 1) % 4].subtract(c[e[0] % 4]).normalize() : axis).normalize();
            glowStrip(m, out, p, q, across, .8F, 1, .15F, .1F, al);
        }
    }
    private static float swingTicksOf() { return net.smartgo.smartcraft.entity.DarkgoBalance.RIFT_SWING_TICKS; }
    private static Vec3[] corners(Vec3 a, Vec3 b, Vec3 roll, float thick) {
        // The arm and its sword are cut at the portal's plane.
        if (clipN != null) {
            double da = a.subtract(clipC).dot(clipN), db = b.subtract(clipC).dot(clipN);
            if (da < 0 && db < 0) return null;
            if (da < 0) a = a.lerp(b, da / (da - db));
            else if (db < 0) b = b.lerp(a, db / (db - da));
        }
        Vec3 axis = b.subtract(a);
        if (axis.lengthSqr() < 1.0E-6) return null;
        axis = axis.normalize();
        Vec3 u = roll.subtract(axis.scale(roll.dot(axis)));
        if (u.lengthSqr() < 1.0E-6) u = axis.cross(new Vec3(0, 1, 0));
        if (u.lengthSqr() < 1.0E-6) u = axis.cross(new Vec3(1, 0, 0));
        u = u.normalize().scale(thick / 2);
        Vec3 v = axis.cross(u.normalize()).scale(thick / 2);
        Vec3[] c = new Vec3[8];
        Vec3[] ends = {a, b};
        for (int e = 0; e < 2; e++) {
            c[e * 4] = ends[e].add(u).add(v); c[e * 4 + 1] = ends[e].subtract(u).add(v);
            c[e * 4 + 2] = ends[e].subtract(u).subtract(v); c[e * 4 + 3] = ends[e].add(u).subtract(v);
        }
        return c;
    }
    /**
     * Minecraft's sword, pixel by pixel, straightened along its length: row 0 the pommel, then the grip, the guard and the
     * blade up to its stepped point; 7 columns across. d = hilt (dark), e = blade edge (red light), c = blade core (white).
     */
    private static final String[] SWORD = {
            "..ddd..", "...d...", "...d...", "...d...", "ddddddd", ".ddedd.",
            "..ece..", "..ece..", "..ece..", "..ece..", "..ece..", "..ece..", "..ece..", "..ece..", "..ece..", "..ece..",
            "...e..."
    };
    /** The sword of energy as pixel cubes, its grip in the fist: the hilt dark, the blade light. */
    static void pixelSword(Matrix4f m, VertexConsumer out, Vec3 hand, Vec3 axis, Vec3 side, float length, boolean glow, float fade, float time) {
        float px = length / SWORD.length, hum = .85F + .15F * Mth.sin(time * 1.7F);
        Vec3 base = hand.subtract(axis.scale(px * 2.5F));
        for (int u = 0; u < SWORD.length; u++) for (int v = 0; v < 7; v++) {
            char c = SWORD[u].charAt(v);
            if (c == '.') continue;
            Vec3 centre = base.add(axis.scale((u + .5F) * px)).add(side.scale((v - 3) * px));
            Vec3 a = centre.subtract(axis.scale(px / 2)), b = centre.add(axis.scale(px / 2));
            if (!glow) {
                if (c == 'd') box(m, out, a, b, side, px, .05F, 0, .04F, .95F * fade);
                else box(m, out, a, b, side, px * .98F, .3F, 0, .03F, .9F * fade);
            } else if (c == 'd') box(m, out, a, b, side, px * 1.08F, 1, .1F, .08F, .18F * fade);
            else if (c == 'e') box(m, out, a, b, side, px, 1, .22F, .15F, .85F * hum * fade);
            else box(m, out, a, b, side, px, 1, .85F, .8F, .95F * hum * fade);
        }
        if (glow) {
            // Light pouring off the blade, all around it.
            Vec3 from = base.add(axis.scale(6 * px)), tip = base.add(axis.scale(SWORD.length * px));
            if (clipN != null) {
                double da = from.subtract(clipC).dot(clipN), db = tip.subtract(clipC).dot(clipN);
                if (da < 0 && db < 0) return;
                if (da < 0) from = from.lerp(tip, da / (da - db));
                else if (db < 0) tip = tip.lerp(from, db / (db - da));
            }
            glowStrip(m, out, from, tip, side, px * 4, 1, .1F, .08F, .3F * hum * fade);
            glowStrip(m, out, from, tip, axis.cross(side).normalize(), px * 3, 1, .1F, .08F, .22F * hum * fade);
        }
    }
    /** Light from the line p-q out to {@code width} on the {@code across} side: full at the line, nothing at its edge. */
    static void glowStrip(Matrix4f m, VertexConsumer out, Vec3 p, Vec3 q, Vec3 across, float width, float r, float g, float b, float a) {
        if (a <= 0) return;
        float px = (float)p.x, py = (float)p.y, pz = (float)p.z, qx = (float)q.x, qy = (float)q.y, qz = (float)q.z;
        float wx = (float)across.x * width, wy = (float)across.y * width, wz = (float)across.z * width;
        out.vertex(m, px, py, pz).color(r, g, b, a).endVertex();
        out.vertex(m, px + wx, py + wy, pz + wz).color(r, g, b, 0).endVertex();
        out.vertex(m, qx + wx, qy + wy, qz + wz).color(r, g, b, 0).endVertex();
        out.vertex(m, qx, qy, qz).color(r, g, b, a).endVertex();
        out.vertex(m, px, py, pz).color(r, g, b, a).endVertex();
        out.vertex(m, px - wx, py - wy, pz - wz).color(r, g, b, 0).endVertex();
        out.vertex(m, qx - wx, qy - wy, qz - wz).color(r, g, b, 0).endVertex();
        out.vertex(m, qx, qy, qz).color(r, g, b, a).endVertex();
    }
    /** A band off the line p-q, out to w0 (at p) and w1 (at q) on the {@code across} side, fading out to nothing. */
    private static void fade(Matrix4f m, VertexConsumer out, Vec3 p, Vec3 q, Vec3 across, float w0, float w1, float r, float g, float b, float a) {
        if (a <= 0) return;
        double len = across.length();
        if (len < 1.0E-6) return;
        float dx = (float)(across.x / len), dy = (float)(across.y / len), dz = (float)(across.z / len);
        out.vertex(m, (float)p.x, (float)p.y, (float)p.z).color(r, g, b, a).endVertex();
        out.vertex(m, (float)p.x + dx * w0, (float)p.y + dy * w0, (float)p.z + dz * w0).color(r, g, b, 0).endVertex();
        out.vertex(m, (float)q.x + dx * w1, (float)q.y + dy * w1, (float)q.z + dz * w1).color(r, g, b, 0).endVertex();
        out.vertex(m, (float)q.x, (float)q.y, (float)q.z).color(r, g, b, a).endVertex();
    }
    /** A strip from p to q, {@code width} wide out to {@code across}. */
    private static void edge(Matrix4f m, VertexConsumer out, Vec3 p, Vec3 q, Vec3 across, float width, float r, float g, float b, float a) {
        Vec3 w = across.scale(width);
        quad(m, out, p, p.add(w), q.add(w), q, r, g, b, a);
    }
    /** The dome a killed guard leaves: a pale shield of light, safe from the cut. */
    private static void dome(Matrix4f m, VertexConsumer out, Fx d, float time, boolean glow) {
        float age = time - d.start, life = d.end - d.start;
        if (age < 0 || age > life) return;
        float k = Math.min(BodyMath.smooth(age / 8), Mth.clamp((life - age) / 10, 0, 1)), radius = d.size * (.85F + .15F * BodyMath.smooth(age / 8));
        int lat = 8, lon = 28;
        float pulse = .8F + .2F * Mth.sin(time * .3F);
        for (int i = 0; i < lat; i++) {
            float p0 = Mth.HALF_PI * i / lat, p1 = Mth.HALF_PI * (i + 1) / lat;
            for (int j = 0; j < lon; j++) {
                float t0 = Mth.TWO_PI * j / lon, t1 = Mth.TWO_PI * (j + 1) / lon;
                Vec3 a = point(d, radius, p0, t0), b = point(d, radius, p0, t1), c = point(d, radius, p1, t1), e = point(d, radius, p1, t0);
                if (!glow) quad(m, out, a, b, c, e, .75F, .82F, 1, .16F * k);
                else if (i == 0 || (j % 4 == 0)) {
                    // The rim at the ground and a few meridians, shimmering.
                    float al = (i == 0 ? .7F : .25F) * k * pulse;
                    if (i == 0) quad(m, out, a, b, point(d, radius, p0 + .12F, t1), point(d, radius, p0 + .12F, t0), .55F, .7F, 1, al);
                    else quad(m, out, a, point(d, radius, p0, t0 + .04F), point(d, radius, p1, t0 + .04F), e, .55F, .7F, 1, al);
                }
            }
        }
    }
    private static Vec3 point(Fx d, float radius, float pitch, float yaw) {
        return new Vec3(d.x + Mth.cos(yaw) * Mth.cos(pitch) * radius, d.y + Mth.sin(pitch) * radius, d.z + Mth.sin(yaw) * Mth.cos(pitch) * radius);
    }
    /** A guard's ring of dark electricity running along the ground: a black band with red lightning crackling on it. */
    private static void wave(Matrix4f m, VertexConsumer out, Fx w, float time, boolean glow) {
        float age = time - w.start, life = w.end - w.start;
        if (age < 0 || age > life) return;
        float r = w.size * age / life, fade = Mth.clamp((life - age) / 6, 0, 1);
        int n = Math.max(24, (int)(r * 6));
        RandomSource random = RandomSource.create(w.seed + (long)(time / 2));
        float y = (float)w.y + .05F;
        for (int i = 0; i < n; i++) {
            float a0 = Mth.TWO_PI * i / n, a1 = Mth.TWO_PI * (i + 1) / n;
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0), c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            if (!glow) {
                // Flat on the ground, then a low wall.
                float in = Math.max(0, r - .55F), outR = r + .55F;
                out.vertex(m, (float)w.x + c0 * in, y, (float)w.z + s0 * in).color(.02F, 0, .03F, .7F * fade).endVertex();
                out.vertex(m, (float)w.x + c0 * outR, y, (float)w.z + s0 * outR).color(.02F, 0, .03F, .7F * fade).endVertex();
                out.vertex(m, (float)w.x + c1 * outR, y, (float)w.z + s1 * outR).color(.02F, 0, .03F, .7F * fade).endVertex();
                out.vertex(m, (float)w.x + c1 * in, y, (float)w.z + s1 * in).color(.02F, 0, .03F, .7F * fade).endVertex();
                out.vertex(m, (float)w.x + c0 * r, y, (float)w.z + s0 * r).color(.04F, 0, .05F, .6F * fade).endVertex();
                out.vertex(m, (float)w.x + c1 * r, y, (float)w.z + s1 * r).color(.04F, 0, .05F, .6F * fade).endVertex();
                out.vertex(m, (float)w.x + c1 * r, y + .5F, (float)w.z + s1 * r).color(.04F, 0, .05F, 0).endVertex();
                out.vertex(m, (float)w.x + c0 * r, y + .5F, (float)w.z + s0 * r).color(.04F, 0, .05F, 0).endVertex();
            } else {
                // Zigzag lightning along the ring, redrawn every couple of ticks.
                float h0 = .1F + random.nextFloat() * .55F, h1 = .1F + random.nextFloat() * .55F;
                Vec3 p = new Vec3(w.x + c0 * r, y + h0, w.z + s0 * r), q = new Vec3(w.x + c1 * r, y + h1, w.z + s1 * r);
                edge(m, out, p, q, new Vec3(0, 1, 0), .07F, 1, .12F, .1F, .9F * fade);
                edge(m, out, p, q, new Vec3(0, 1, 0), .025F, 1, .7F, .9F, .9F * fade);
            }
        }
    }

    // ---------------------------------------------------------------- phase 2: shadows, cracks, columns
    /**
     * The shadows of the Danza de las Sombras: Darkgo's own model, nearly black and see-through, with a blade of shadow.
     * Each holds shadow_stance where it appeared (x, y, z) until its dash (size = ticks until then), crosses to the end of
     * its line (x2, z2) at the phase 1 dash speed with shadow_slash landing as it arrives, leaving after-images, then
     * keeps the stance there while it shoots. It fades in and, at the end, fades out.
     */
    private static void shadows(PoseStack pose, net.minecraft.client.renderer.MultiBufferSource.BufferSource buffers, float time, Minecraft mc) {
        if (ghost == null) ghost = new net.smartgo.smartcraft.client.DarkgoRenderer.Model(mc.getEntityModels().bakeLayer(net.smartgo.smartcraft.client.DarkgoRenderer.LAYER));
        for (Fx s : SHADOWS) {
            float age = time - s.start, life = s.end - s.start;
            if (age < 0 || age > life) continue;
            float alpha = .82F * Math.min(Mth.clamp(age / 6, 0, 1), Mth.clamp((life - age) / 10, 0, 1));
            double dx = s.x2 - s.x, dz = s.z2 - s.z, length = Math.sqrt(dx * dx + dz * dz);
            float yaw = length < 1.0E-3 ? 0 : (float)(Mth.atan2(-dx, dz) * Mth.RAD_TO_DEG);
            float wait = s.size, travel = Math.max(1, Mth.ceil(length / net.smartgo.smartcraft.entity.DarkgoBalance.SLASH_SPEED));
            // After-images while it dashes: two fainter copies a little behind.
            boolean dashing = age >= wait && age < wait + travel;
            if (dashing) for (int k = 2; k >= 1; k--)
                shadow(pose, buffers, mc, s, age - k * .6F, wait, travel, yaw, alpha * (k == 2 ? .2F : .38F), false);
            shadow(pose, buffers, mc, s, age, wait, travel, yaw, alpha, true);
        }
    }
    private static void shadow(PoseStack pose, net.minecraft.client.renderer.MultiBufferSource.BufferSource buffers, Minecraft mc, Fx s,
                               float age, float wait, float travel, float yaw, float alpha, boolean blade) {
        float k = Mth.clamp((age - wait) / travel, 0, 1);
        double x = Mth.lerp(k, s.x, s.x2), z = Mth.lerp(k, s.z, s.z2);
        // shadow_slash timed to cut as it arrives; shadow_stance otherwise.
        float slashFrom = wait + travel - net.smartgo.smartcraft.entity.DarkgoBalance.DANCE_SLASH_IMPACT;
        var anim = net.smartgo.smartcraft.entity.DarkgoAnim.SHADOW_STANCE;
        float seconds = Math.max(0, age) / 20 % anim.seconds;
        if (age >= slashFrom && age < slashFrom + net.smartgo.smartcraft.entity.DarkgoBalance.DANCE_SLASH_TICKS) {
            anim = net.smartgo.smartcraft.entity.DarkgoAnim.SHADOW_SLASH; seconds = (age - slashFrom) / 20;
        }
        ghost.ghostPose(anim, seconds);
        int light = LevelRenderer.getLightColor(mc.level, BlockPos.containing(x, s.y + 1, z));
        RenderType type = RenderType.entityTranslucent(DARKGO_TEXTURE);
        pose.pushPose();
        pose.translate(x, s.y, z);
        pose.mulPose(Axis.YP.rotationDegrees(180 - yaw));
        pose.scale(-1, -1, 1);
        pose.translate(0, -1.501F, 0);
        ghost.renderToBuffer(pose, buffers.getBuffer(type), light, OverlayTexture.NO_OVERLAY, .07F, .03F, .1F, alpha);
        buffers.endBatch(type);
        if (blade && alpha > .05F) {
            pose.pushPose();
            ghost.translateToHand(net.minecraft.world.entity.HumanoidArm.RIGHT, pose);
            // Where a held sword sits (ItemInHandLayer, then a sword's third person display transform).
            pose.mulPose(Axis.XP.rotationDegrees(-90));
            pose.mulPose(Axis.YP.rotationDegrees(180));
            pose.translate(1 / 16F, .125F, -.625F);
            pose.translate(0, 4 / 16F, .5F / 16);
            pose.mulPose(new org.joml.Quaternionf().rotationXYZ(0, -90 * Mth.DEG_TO_RAD, 55 * Mth.DEG_TO_RAD));
            pose.scale(.85F, .85F, .85F);
            pose.translate(-.5F, -.5F, -.5F);
            Matrix4f m = pose.last().pose();
            VertexConsumer dark = buffers.getBuffer(ModerationRenderType.SPECTRAL);
            shadowBlade(m, dark, 1.6F, .03F, .01F, .05F, alpha * .35F);
            shadowBlade(m, dark, 1, .02F, .0F, .03F, Math.min(1, alpha * 1.15F));
            buffers.endBatch(ModerationRenderType.SPECTRAL);
            VertexConsumer glow = buffers.getBuffer(ModerationRenderType.GLOW);
            shadowBlade(m, glow, .3F, .9F, .08F, .05F, alpha * .7F);
            buffers.endBatch(ModerationRenderType.GLOW);
            pose.popPose();
        }
        pose.popPose();
    }
    /**
     * A sword of shadow in item space (the diagonal of a sword's sprite: pommel low left, tip high right), flat in the
     * middle plane; w scales its width (a wide faint smoke, the dark blade, a thin red core).
     */
    private static void shadowBlade(Matrix4f m, VertexConsumer out, float w, float r, float g, float b, float a) {
        float nx = -.7071F, ny = .7071F, z = .5F;
        // Grip.
        flat(m, out, .1F, .1F, .3F, .3F, .03F * w, .03F * w, z, nx, ny, r, g, b, a);
        // Guard: across the blade.
        float gx = .32F, gy = .32F, half = .16F * Math.max(.6F, w * .8F);
        flat(m, out, gx - nx * half, gy - ny * half, gx + nx * half, gy + ny * half, .035F * w, .035F * w, z, .7071F, .7071F, r, g, b, a);
        // Blade: wide at the guard, a point at the tip.
        flat(m, out, .32F, .32F, .97F, .97F, .075F * w, .004F, z, nx, ny, r, g, b, a);
    }
    /** A flat strip from (x0, y0) to (x1, y1) in the plane z: half width w0 at the start, w1 at the end, across (nx, ny). */
    private static void flat(Matrix4f m, VertexConsumer out, float x0, float y0, float x1, float y1, float w0, float w1, float z,
                             float nx, float ny, float r, float g, float b, float a) {
        out.vertex(m, x0 - nx * w0, y0 - ny * w0, z).color(r, g, b, a).endVertex();
        out.vertex(m, x0 + nx * w0, y0 + ny * w0, z).color(r, g, b, a).endVertex();
        out.vertex(m, x1 + nx * w1, y1 + ny * w1, z).color(r, g, b, a).endVertex();
        out.vertex(m, x1 - nx * w1, y1 - ny * w1, z).color(r, g, b, a).endVertex();
    }
    /** Red and black cracks branching out on the ground: they spread, glow, then fade. Purely visual. */
    private static void crack(Matrix4f m, VertexConsumer out, Fx c, float time, boolean glow) {
        float age = time - c.start, life = c.end - c.start;
        if (age < 0 || age > life) return;
        float grow = BodyMath.smooth(age / Math.max(4, life * .35F)), fade = Mth.clamp((life - age) / Math.max(4, life * .3F), 0, 1);
        RandomSource random = RandomSource.create(c.seed);
        int branches = 6 + random.nextInt(4);
        float y = (float)c.y + .03F, pulse = .75F + .25F * Mth.sin(time * .5F + c.seed % 7);
        for (int b = 0; b < branches; b++) {
            double a = Math.PI * 2 * b / branches + random.nextGaussian() * .3;
            double px = c.x, pz = c.z;
            int steps = 4 + random.nextInt(3);
            double len = c.size * (.6 + random.nextDouble() * .4) * grow, step = len / steps;
            for (int i = 0; i < steps; i++) {
                a += random.nextGaussian() * .45;
                double nx = px + Math.cos(a) * step, nz = pz + Math.sin(a) * step;
                float w = (glow ? .07F : .16F) * (1 - i / (float)steps * .6F);
                double tx = -Math.sin(a) * w, tz = Math.cos(a) * w;
                float r = glow ? 1 : .02F, g = glow ? .1F : .01F, bl = glow ? .05F : .02F, al = (glow ? .9F * pulse : .75F) * fade;
                out.vertex(m, (float)(px - tx), y, (float)(pz - tz)).color(r, g, bl, al).endVertex();
                out.vertex(m, (float)(px + tx), y, (float)(pz + tz)).color(r, g, bl, al).endVertex();
                out.vertex(m, (float)(nx + tx), y, (float)(nz + tz)).color(r, g, bl, al).endVertex();
                out.vertex(m, (float)(nx - tx), y, (float)(nz - tz)).color(r, g, bl, al).endVertex();
                px = nx; pz = nz;
            }
        }
    }
    /** A column of dark energy bursting out of the ground: a black shell around a red glowing core. Purely visual. */
    private static void column(Matrix4f m, VertexConsumer out, Fx c, float time, boolean glow) {
        float age = time - c.start, life = c.end - c.start;
        if (age < 0 || age > life) return;
        float rise = BodyMath.smooth(age / 2), fade = Mth.clamp((life - age) / 5, 0, 1);
        float height = 5.5F * rise, radius = c.size * (glow ? .35F : .85F) * (.7F + .3F * fade);
        float flicker = .8F + .2F * Mth.sin(time * 2.3F + c.seed % 11);
        float r = glow ? 1 : .03F, g = glow ? .12F : .01F, b = glow ? .06F : .04F, a = (glow ? .8F * flicker : .7F) * fade;
        int n = 10;
        float y0 = (float)c.y;
        for (int i = 0; i < n; i++) {
            float a0 = Mth.TWO_PI * i / n, a1 = Mth.TWO_PI * (i + 1) / n;
            // Slightly wider at the foot, swirling.
            float sw = time * .2F;
            out.vertex(m, (float)c.x + Mth.cos(a0) * radius * 1.2F, y0, (float)c.z + Mth.sin(a0) * radius * 1.2F).color(r, g, b, a).endVertex();
            out.vertex(m, (float)c.x + Mth.cos(a1) * radius * 1.2F, y0, (float)c.z + Mth.sin(a1) * radius * 1.2F).color(r, g, b, a).endVertex();
            out.vertex(m, (float)c.x + Mth.cos(a1 + sw) * radius, y0 + height, (float)c.z + Mth.sin(a1 + sw) * radius).color(r, g, b, a * .2F).endVertex();
            out.vertex(m, (float)c.x + Mth.cos(a0 + sw) * radius, y0 + height, (float)c.z + Mth.sin(a0 + sw) * radius).color(r, g, b, a * .2F).endVertex();
        }
    }

    // ---------------------------------------------------------------- spikes
    private static void spike(PoseStack pose, VertexConsumer out, Fx s, float time) {
        float e = time - s.start;
        if (e < 0) return;
        float h;
        if (e < SPIKE_RISE) h = BodyMath.smooth(e / SPIKE_RISE) * 1.15F;
        else if (e < SPIKE_RISE + 2) h = Mth.lerp((e - SPIKE_RISE) / 2, 1.15F, 1);
        else if (e < SPIKE_RISE + SPIKE_HOLD) h = 1;
        else h = 1 - BodyMath.smooth((e - SPIKE_RISE - SPIKE_HOLD) / SPIKE_SINK);
        if (h <= 0) return;
        var level = Minecraft.getInstance().level;
        int light = LevelRenderer.getLightColor(level, BlockPos.containing(s.x, s.y + .5, s.z));
        float scale = s.size, height = 1.8F * scale;
        RandomSource random = RandomSource.create(s.seed);
        pose.pushPose();
        pose.translate(s.x, s.y - (1 - h) * height, s.z);
        pose.mulPose(Axis.YP.rotationDegrees(random.nextFloat() * 360));
        pyramid(pose, out, .3F * scale, height, Mth.randomBetween(random, -8, 8), light);
        pose.pushPose(); pose.translate(.3F * scale, 0, .1F * scale);
        pyramid(pose, out, .17F * scale, height * .55F, 24, light);
        pose.popPose();
        pose.pushPose(); pose.translate(-.24F * scale, 0, -.2F * scale);
        pyramid(pose, out, .15F * scale, height * .45F, -22, light);
        pose.popPose();
        pose.popPose();
    }
    /** A four-sided spike: base half-width {@code w} at y=0, tip at {@code h}, leaning {@code tilt} degrees. */
    private static void pyramid(PoseStack pose, VertexConsumer out, float w, float h, float tilt, int light) {
        pose.pushPose();
        pose.mulPose(Axis.XP.rotationDegrees(tilt));
        Matrix4f m = pose.last().pose(); Matrix3f n = pose.last().normal();
        float[][] base = {{-w, -w}, {w, -w}, {w, w}, {-w, w}};
        for (int i = 0; i < 4; i++) {
            float[] a = base[i], b = base[(i + 1) % 4];
            float nx = (a[0] + b[0]) / 2, nz = (a[1] + b[1]) / 2, len = Mth.sqrt(nx * nx + nz * nz + w * w * .1F);
            float fx = nx / len, fz = nz / len, fy = w / h;
            v(out, m, n, a[0], -.6F, a[1], 0, 1, fx, fy, fz, light);
            v(out, m, n, b[0], -.6F, b[1], 1, 1, fx, fy, fz, light);
            v(out, m, n, 0, h, 0, .5F, 0, fx, fy, fz, light);
            v(out, m, n, 0, h, 0, .5F, 0, fx, fy, fz, light);
        }
        pose.popPose();
    }
    private static void v(VertexConsumer out, Matrix4f m, Matrix3f n, float x, float y, float z, float u, float vv, float nx, float ny, float nz, int light) {
        out.vertex(m, x, y, z).color(1F, 1F, 1F, 1F).uv(u, vv).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, nx, ny, nz).endVertex();
    }
    /** Shared easing. */
    static final class BodyMath { static float smooth(float k) { k = Mth.clamp(k, 0, 1); return k * k * (3 - 2 * k); } }
}
