package net.smartgo.smartcraft.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.material.FogType;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.dimension.SmartDimensionTravel;
import net.smartgo.smartcraft.worldgen.SapofuerteTracker;

/**
 * Mist in the Sapofuerte: the far end of every corridor fades into it, and it thickens floor by floor (a light haze in
 * the Ruins, the far wall barely visible on Piso 4, a reddish murk round the throne). It changes gently when you drop
 * to the next floor. Runs after the fractured biome's fog and never clears a darker one (blindness, darkness).
 */
@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID, value = Dist.CLIENT)
public final class SapofuerteFog {
    private SapofuerteFog() {}

    /** Per code level (Piso 1..5): where the mist starts and where it hides everything, in blocks. */
    private static final float[] NEAR = {22, 10, 5, 1, 2}, FAR = {78, 50, 34, 23, 28};
    /** Its colour per floor: dusty in the Ruins, darker and colder below, a dim red by the throne. */
    private static final float[][] COLOUR = {
            {0.22F, 0.19F, 0.21F}, {0.15F, 0.15F, 0.17F}, {0.11F, 0.12F, 0.12F}, {0.07F, 0.07F, 0.08F}, {0.10F, 0.04F, 0.05F}};
    /** How quickly it follows a change of floor (per tick). */
    private static final float EASE = 0.04F;

    /** 0 outside, 1 fully inside; and the current (eased) values. */
    private static float amount, near = NEAR[0], far = FAR[0], red = COLOUR[0][0], green = COLOUR[0][1], blue = COLOUR[0][2];

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        var mc = Minecraft.getInstance();
        int level = mc.level != null && mc.level.dimension().equals(SmartDimensionTravel.SMART) ? SapofuerteTracker.clientLevel() : -1;
        amount = Mth.approach(amount, level >= 0 ? 1 : 0, EASE);
        if (level < 0) return;
        int k = Math.min(level, NEAR.length - 1);
        near = Mth.lerp(EASE * 2, near, NEAR[k]);
        far = Mth.lerp(EASE * 2, far, FAR[k]);
        red = Mth.lerp(EASE * 2, red, COLOUR[k][0]);
        green = Mth.lerp(EASE * 2, green, COLOUR[k][1]);
        blue = Mth.lerp(EASE * 2, blue, COLOUR[k][2]);
    }

    private static boolean active(ViewportEvent event) {
        return amount > 0.001F && event.getCamera().getFluidInCamera() == FogType.NONE;
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void fog(ViewportEvent.RenderFog event) {
        if (!active(event) || event.getMode() != FogRenderer.FogMode.FOG_TERRAIN) return;
        float vanillaFar = event.getFarPlaneDistance();
        float wantNear = Mth.lerp(amount, Math.max(0, event.getNearPlaneDistance()), near);
        float wantFar = Mth.lerp(amount, vanillaFar, far);
        // Never lighter than what is already there (blindness, darkness, the render distance).
        event.setFarPlaneDistance(Math.min(vanillaFar, wantFar));
        event.setNearPlaneDistance(Math.min(wantNear, event.getFarPlaneDistance() * 0.8F));
        event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void colour(ViewportEvent.ComputeFogColor event) {
        if (!active(event)) return;
        // Blind or in darkness the fog must stay black.
        if (event.getCamera().getEntity() instanceof net.minecraft.world.entity.LivingEntity eye
                && (eye.hasEffect(net.minecraft.world.effect.MobEffects.BLINDNESS) || eye.hasEffect(net.minecraft.world.effect.MobEffects.DARKNESS))) return;
        event.setRed(Mth.lerp(amount, event.getRed(), red));
        event.setGreen(Mth.lerp(amount, event.getGreen(), green));
        event.setBlue(Mth.lerp(amount, event.getBlue(), blue));
    }
}
