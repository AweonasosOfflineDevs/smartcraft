package net.smartgo.smartcraft.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.material.FogType;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.dimension.SmartDimensionTravel;
import net.smartgo.smartcraft.worldgen.SmartMonument;
import net.smartgo.smartcraft.worldgen.SmartMonumentPalette;
import org.joml.Vector3f;

/**
 * The air of the ring's sectors (docs/colores-sectores.md): a haze of the sector's colour, motes floating in it and a
 * low sound. It changes gently, so it blends from one sector to the next while crossing the tower between them. The
 * plant starts grey and gains its colour with each valve; the prison turns red on the way down its pit; the laboratories breathe green and their light sags;
 * the factory is full of sparks; in the containment the dust falls upwards; in the archive letters drift among golden dust, and nothing is heard;
 * the command centre glimmers red, and on its bridge there is no haze: the Cube has to be seen.
 */
@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID, value = Dist.CLIENT)
public final class SmartSectorAmbience {
    private SmartSectorAmbience() {}

    /** Where the haze starts and where it hides everything, in blocks, and its colour. */
    private record Air(float near, float far, float red, float green, float blue) {
        Air to(Air other, float k) { return new Air(Mth.lerp(k, near, other.near), Mth.lerp(k, far, other.far), Mth.lerp(k, red, other.red), Mth.lerp(k, green, other.green), Mth.lerp(k, blue, other.blue)); }
    }
    private static final Air HANGAR = new Air(10, 190, .36F, .22F, .08F), PLANT_DEAD = new Air(4, 105, .10F, .12F, .13F), PLANT = new Air(8, 165, .05F, .32F, .31F),
            PRISON = new Air(6, 125, .24F, .30F, .37F), PIT = new Air(5, 95, .24F, .04F, .05F), LABS = new Air(8, 150, .20F, .27F, .07F), FACTORY = new Air(8, 170, .33F, .13F, .04F), CONTAINMENT = new Air(7, 160, .17F, .07F, .30F), ARCHIVE = new Air(8, 160, .05F, .08F, .21F), COMMAND = new Air(9, 175, .26F, .03F, .045F);
    private static final ParticleOptions AMBER = dust(1, .68F, .25F, .7F), TURQUOISE = dust(.3F, .95F, .88F, .7F), GREY = dust(.45F, .48F, .5F, .6F), PALE = dust(.78F, .88F, .97F, .7F), SPORE = dust(.6F, .95F, .25F, .7F), EMBER = dust(1, .42F, .08F, .8F), VIOLET = dust(.68F, .38F, 1, .8F), GOLD = dust(1, .84F, .4F, .6F), SCARLET = dust(1, .1F, .12F, .7F);
    private static final float EASE = .025F;

    private static float amount, plant, sag;
    private static Air air = HANGAR;
    private static int sector;
    private static Loop loop;

    /** From the server: the share of the plant's circuits that run. */
    public static void plant(float open) { plant = open; }

    /** How far down the prison's pit a height is: 0 at its first tier, 1 at the bottom. */
    private static float depth(double y) { return Mth.clamp((float) (SmartMonument.CENTER.getY() - 40 - y) / 65, 0, 1); }
    private static Air of(int sector, double y) {
        return switch (sector) { case 1 -> HANGAR; case 2 -> PLANT_DEAD.to(PLANT, plant); case 4 -> LABS; case 5 -> FACTORY; case 6 -> CONTAINMENT; case 7 -> ARCHIVE; case 8 -> COMMAND; default -> PRISON.to(PIT, depth(y)); };
    }

    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) { return; }
        var mc = Minecraft.getInstance();
        if (mc.level == null) { amount = 0; plant = 0; sector = 0; loop = null; return; }
        if (mc.isPaused()) { return; }
        var eye = mc.gameRenderer.getMainCamera().getPosition();
        sector = mc.level.dimension().equals(SmartDimensionTravel.SMART) ? SmartMonumentPalette.sectorAt(eye.x, eye.y, eye.z) : 0;
        if (sector > 0) {
            Air want = of(sector, eye.y);
            air = amount < .001F ? want : air.to(want, EASE * 2);
            motes(mc.level, BlockPos.containing(eye), eye.y);
        }
        // The power of the laboratories never came back whole: now and then it sags for a moment.
        sag = Mth.approach(sag, sector == 4 && mc.level.getGameTime() % 260 < 14 ? .35F : 0, .04F);
        boolean clear = sector == 8 && net.smartgo.smartcraft.worldgen.SmartMonumentSectorEight.aboard(eye.x, eye.y, eye.z);
        amount = Mth.approach(amount, sector > 0 && !clear ? 1 : 0, EASE);
        SoundEvent sound = switch (sector) { case 1 -> SoundEvents.AMBIENT_BASALT_DELTAS_LOOP.value(); case 2 -> plant > 0 ? SoundEvents.AMBIENT_WARPED_FOREST_LOOP.value() : null;
            case 3 -> SoundEvents.AMBIENT_SOUL_SAND_VALLEY_LOOP.value(); case 4 -> SoundEvents.AMBIENT_CRIMSON_FOREST_LOOP.value(); case 5 -> SoundEvents.AMBIENT_NETHER_WASTES_LOOP.value(); case 6 -> SoundEvents.AMBIENT_WARPED_FOREST_LOOP.value(); case 8 -> SoundEvents.AMBIENT_BASALT_DELTAS_LOOP.value(); default -> null; };
        if (loop != null && (loop.isStopped() || !loop.getLocation().equals(sound == null ? null : sound.getLocation()))) { loop.leaving = true; loop = null; }
        if (loop == null && sound != null) { loop = new Loop(sound); mc.getSoundManager().play(loop); }
    }

    /** A few motes a tick, in the free air around the camera. */
    private static void motes(ClientLevel level, BlockPos eye, double height) {
        RandomSource random = level.random;
        for (int i = 0; i < 3; i++) {
            BlockPos at = eye.offset(random.nextInt(25) - 12, random.nextInt(13) - 6, random.nextInt(25) - 12);
            if (!level.isLoaded(at) || !level.getBlockState(at).isAir()) { continue; }
            boolean floor = level.getBlockState(at.below()).isSolid();
            double x = at.getX() + random.nextDouble(), y = at.getY() + random.nextDouble(), z = at.getZ() + random.nextDouble();
            switch (sector) {
                case 1 -> level.addParticle(random.nextInt(40) == 0 ? ParticleTypes.ELECTRIC_SPARK : AMBER, x, y, z, 0, 0, 0);
                case 2 -> {
                    if (plant > 0 && floor && random.nextInt(6) == 0) { level.addParticle(ParticleTypes.CLOUD, x, at.getY() + .1, z, 0, .05, 0); }   // steam
                    else { level.addParticle(random.nextFloat() < plant ? TURQUOISE : GREY, x, y, z, 0, 0, 0); }
                }
                case 4 -> {
                    if (floor && random.nextInt(8) == 0) { level.addParticle(ParticleTypes.SNEEZE, x, at.getY() + .1, z, 0, .02, 0); }
                    else { level.addParticle(random.nextInt(5) == 0 ? ParticleTypes.WARPED_SPORE : SPORE, x, y, z, 0, 0, 0); }
                }
                case 5 -> {
                    int kind = random.nextInt(24);
                    if (kind == 0) { level.addParticle(ParticleTypes.SMALL_FLAME, x, y, z, 0, .02, 0); }
                    else { level.addParticle(kind < 9 ? ParticleTypes.ASH : EMBER, x, y, z, 0, .03, 0); }
                }
                case 6 -> {   // everything that is loose goes up
                    if (random.nextInt(4) == 0) { level.addParticle(ParticleTypes.REVERSE_PORTAL, x, y, z, 0, .06, 0); }
                    else { level.addParticle(VIOLET, x, y, z, 0, .05, 0); }
                }
                case 8 -> level.addParticle(random.nextInt(30) == 0 ? ParticleTypes.ELECTRIC_SPARK : SCARLET, x, y, z, 0, 0, 0);
                case 7 -> {
                    if (random.nextInt(3) == 0) { level.addParticle(ParticleTypes.ENCHANT, x, y, z, (random.nextDouble() - .5) * .6, -.4, (random.nextDouble() - .5) * .6); }
                    else { level.addParticle(GOLD, x, y, z, 0, -.02, 0); }
                }
                default -> {
                    if (random.nextFloat() < depth(height)) { level.addParticle(ParticleTypes.CRIMSON_SPORE, x, y, z, 0, 0, 0); }
                    else if (floor) { level.addParticle(random.nextInt(4) == 0 ? ParticleTypes.CLOUD : PALE, x, at.getY() + .15, z, (random.nextDouble() - .5) * .04, 0, (random.nextDouble() - .5) * .04); }   // low mist
                    else { level.addParticle(ParticleTypes.WHITE_ASH, x, y, z, 0, 0, 0); }
                }
            }
        }
    }
    private static DustParticleOptions dust(float red, float green, float blue, float size) { return new DustParticleOptions(new Vector3f(red, green, blue), size); }

    private static final class Loop extends AbstractTickableSoundInstance {
        boolean leaving;
        Loop(SoundEvent sound) {
            super(sound, SoundSource.AMBIENT, SoundInstance.createUnseededRandom());
            looping = true; delay = 0; volume = .01F; relative = true;
        }
        @Override public void tick() {
            volume = Mth.approach(volume, leaving || Minecraft.getInstance().level == null ? 0 : .45F, .01F);
            if (volume <= 0) { stop(); }
        }
    }

    private static boolean active(ViewportEvent event) { return amount > .001F && event.getCamera().getFluidInCamera() == FogType.NONE; }

    // The ring's own haze (SmartMonumentClouds) comes first and cancels the event, as this one does.
    @SubscribeEvent(priority = EventPriority.LOW, receiveCanceled = true) public static void fog(ViewportEvent.RenderFog event) {
        if (!active(event) || event.getMode() != FogRenderer.FogMode.FOG_TERRAIN) { return; }
        // Never lighter than what is already there (blindness, darkness, the render distance).
        float far = event.getFarPlaneDistance();
        event.setFarPlaneDistance(Math.min(far, Mth.lerp(amount, far, air.far)));
        event.setNearPlaneDistance(Math.min(Mth.lerp(amount, Math.max(0, event.getNearPlaneDistance()), air.near), event.getFarPlaneDistance() * .8F));
        event.setCanceled(true);
    }
    @SubscribeEvent(priority = EventPriority.LOW) public static void colour(ViewportEvent.ComputeFogColor event) {
        if (!active(event) || event.getCamera().getEntity() instanceof LivingEntity eye && (eye.hasEffect(MobEffects.BLINDNESS) || eye.hasEffect(MobEffects.DARKNESS))) { return; }
        event.setRed(Mth.lerp(amount, event.getRed(), air.red * (1 - sag)));
        event.setGreen(Mth.lerp(amount, event.getGreen(), air.green * (1 - sag)));
        event.setBlue(Mth.lerp(amount, event.getBlue(), air.blue * (1 - sag)));
    }
}
