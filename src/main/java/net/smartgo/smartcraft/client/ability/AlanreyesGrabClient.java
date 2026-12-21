package net.smartgo.smartcraft.client.ability;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.MovementInputUpdateEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.entity.Alanreyes;
import net.smartgo.smartcraft.network.AbilityNetwork;
import org.lwjgl.glfw.GLFW;

/**
 * Alanreyes' grab, for the player he holds: they cannot move, jump or use their hands; space presses are counted and
 * sent every tick. The screen darkens from the edges the closer they are to fainting, with the struggle bar and the
 * space key in the middle. He grabs from behind, so the bar does not say who it is.
 */
@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID, value = Dist.CLIENT)
public final class AlanreyesGrabClient {
    private AlanreyesGrabClient() {}
    private static Alanreyes mine;
    private static int presses;
    private static long lastPress = -100;
    private static float shownGrip;
    /** Ticks left of the black-out after fainting (held black, then fading out over the last 40). */
    private static int faintFade;
    private static final int FAINT_FADE = 140;
    /** Piso 3, his true form on their face: ticks since he landed, the white flash and the camera shake left. */
    private static int stingTicks, flash, shake;
    private static boolean stinging() { return mine != null && mine.attack() == Alanreyes.STINGING; }

    /** 0 (wide awake) .. 1 (out cold) from the struggle: dark already a bit before the middle. */
    private static float sleepiness(float grip) { float k = Mth.clamp((.35F - grip) / 1.35F, 0, 1); return k * k * (3 - 2 * k); }

    /** The black-out after fainting, drawn even when no struggle is going on. */
    @SubscribeEvent
    public static void blackout(RenderGuiEvent.Pre event) {
        if (faintFade <= 0 || mine != null) return;
        float k = Mth.clamp((faintFade - event.getPartialTick()) / 40F, 0, 1);
        var g = event.getGuiGraphics();
        g.fill(0, 0, g.guiWidth(), g.guiHeight(), (int) (255 * .97F * k) << 24);
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        var mc = Minecraft.getInstance();
        mine = null;
        if (mc.level == null || mc.player == null) { presses = 0; faintFade = 0; return; }
        for (Entity e : mc.level.entitiesForRendering())
            if (e instanceof Alanreyes a && a.isAlive() && a.heldId() == mc.player.getId()) { mine = a; break; }
        if (mine == null) {
            // Just lost the struggle: everything goes black (like sleeping), then it slowly comes back.
            if (shownGrip < -.6F) faintFade = FAINT_FADE;
            else if (faintFade > 0) faintFade--;
            // Piso 3: no long black-out, they wake up in the cocoon with the mobs already coming.
            if (SilkCocoonClient.wrapped()) faintFade = Math.min(faintFade, 40);
            presses = 0; shownGrip = 0; stingTicks = 0; flash = 0; shake = 0; return;
        }
        faintFade = 0;
        if (stinging()) {
            if (stingTicks++ == 0) {
                // The jumpscare: a flash, a shriek right in their ears, the camera jolted.
                flash = 5; shake = 24;
                mc.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(SoundEvents.ENDERMAN_SCREAM, 0.6F, 1F));
            }
            // They cannot look away from him: the camera is pulled to his face.
            var face = mine.position().add(0, 1.15, 0).subtract(mc.player.getEyePosition());
            float yaw = (float) (Mth.atan2(face.z, face.x) * Mth.RAD_TO_DEG) - 90, pitch = (float) -(Mth.atan2(face.y, face.horizontalDistance()) * Mth.RAD_TO_DEG);
            mc.player.setYRot(Mth.rotLerp(0.6F, mc.player.getYRot(), yaw));
            mc.player.setXRot(Mth.lerp(0.6F, mc.player.getXRot(), pitch));
            mc.player.setYHeadRot(mc.player.getYRot());
        } else stingTicks = 0;
        if (flash > 0) flash--;
        if (shake > 0) shake--;
        if (presses > 0) AbilityNetwork.CHANNEL.sendToServer(new AbilityNetwork.AlanreyesGrip(mine.getId(), presses));
        presses = 0;
    }

    /** The jolt when he lands on their face, then a constant tremble while he holds on. */
    @SubscribeEvent
    public static void camera(net.minecraftforge.client.event.ViewportEvent.ComputeCameraAngles event) {
        if (!stinging()) return;
        float t = (float) (stingTicks + event.getPartialTick()), k = 0.6F + 3.5F * Math.max(0, shake - (float) event.getPartialTick()) / 24F;
        event.setYaw(event.getYaw() + k * Mth.sin(t * 3.1F));
        event.setPitch(event.getPitch() + k * Mth.sin(t * 2.3F + 1));
        event.setRoll(event.getRoll() + k * 1.5F * Mth.sin(t * 1.7F));
    }

    @SubscribeEvent
    public static void key(InputEvent.Key event) {
        var mc = Minecraft.getInstance();
        if (mine == null || mc.screen != null || event.getAction() != GLFW.GLFW_PRESS || !mc.options.keyJump.matches(event.getKey(), event.getScanCode())) return;
        presses++;
        lastPress = mc.level == null ? 0 : mc.level.getGameTime();
        if (mc.player != null) mc.player.playSound(SoundEvents.ARMOR_EQUIP_LEATHER, .35F, 1.4F + mc.player.getRandom().nextFloat() * .3F);
    }
    @SubscribeEvent
    public static void movement(MovementInputUpdateEvent event) {
        if (mine == null || event.getEntity() != Minecraft.getInstance().player) return;
        var input = event.getInput();
        input.jumping = false; input.shiftKeyDown = false;
        input.up = input.down = input.left = input.right = false;
        input.forwardImpulse = input.leftImpulse = 0;
    }
    @SubscribeEvent
    public static void interact(InputEvent.InteractionKeyMappingTriggered event) {
        if (mine == null) return;
        event.setSwingHand(false);
        event.setCanceled(true);
    }

    @SubscribeEvent
    public static void hud(RenderGuiEvent.Post event) {
        var mc = Minecraft.getInstance();
        if (mine == null || mc.level == null) return;
        GuiGraphics g = event.getGuiGraphics();
        float partial = event.getPartialTick(), age = mc.level.getGameTime() + partial;
        shownGrip = Mth.lerp(.35F, shownGrip, mine.grip());
        int w = g.guiWidth(), h = g.guiHeight();
        boolean sting = stinging();
        if (sting) {
            // His face fills the view: the venom only tints it (green-black), so they keep seeing him. Red edges throb.
            g.fill(0, 0, w, h, (int) (255 * .55F * sleepiness(shownGrip)) << 24 | 0x0A1A05);
            float beat = .5F + .5F * Mth.sin(age * .9F);
            int edge = (int) (90 + 80 * beat) << 24 | 0x8A0000, band = Math.max(8, w / 14);
            g.fillGradient(0, 0, w, band, edge, 0);
            g.fillGradient(0, h - band, w, h, 0, edge);
            for (int i = 0; i < band; i += 2) {
                int a = (int) (((edge >>> 24) & 0xFF) * (1 - i / (float) band)) << 24 | 0x8A0000;
                g.fill(i, 0, i + 2, h, a); g.fill(w - i - 2, 0, w - i, h, a);
            }
            if (flash > 0) g.fill(0, 0, w, h, (int) (230 * (flash - partial) / 5F) << 24 | 0xFFFFFF);
        }
        // Passing out, like falling asleep in a bed: the whole screen fades to black as he wins.
        else g.fill(0, 0, w, h, (int) (255 * .9F * sleepiness(shownGrip)) << 24);
        if (mc.options.hideGui) return;
        int bw = 200, bh = 10, x0 = w / 2 - bw / 2, y0 = h - 96;
        int mid = x0 + bw / 2 + Math.round(shownGrip * bw / 2F);
        g.fill(x0 - 2, y0 - 2, x0 + bw + 2, y0 + bh + 2, 0xD0000000);
        g.fill(x0, y0, mid, y0 + bh, 0xFFE8B020);
        g.fill(mid, y0, x0 + bw, y0 + bh, 0xFF3A2A40);
        g.fill(x0, y0, x0 + bw, y0 + 2, 0x40FFFFFF);
        g.fill(mid - 1, y0 - 4, mid + 2, y0 + bh + 4, 0xFFFFFFFF);
        var font = mc.font;
        String win = sting ? "QUITÁRTELO" : "SOLTARTE", lose = sting ? "HUEVOS" : "DESMAYO";
        g.drawString(font, win, x0, y0 - 11, 0xFFD040, true);
        g.drawString(font, lose, x0 + bw - font.width(lose), y0 - 11, sting ? 0x60E040 : 0xB090C0, true);
        String text = sting ? "¡QUÍTATELO DE LA CARA! ¡MACHACA ESPACIO!" : "¡TE AGARRARON! ¡MACHACA ESPACIO!";
        float scale = 1.5F + .1F * Mth.sin(age * 1.3F);
        var pose = g.pose();
        pose.pushPose();
        pose.translate(w / 2F, y0 - 30, 0);
        pose.scale(scale, scale, 1);
        g.drawString(font, text, -font.width(text) / 2, -4, 0xFFE040, true);
        pose.popPose();
        float since = mc.level.getGameTime() - lastPress + partial;
        boolean down = since < 2;
        int kw = 84, kh = 16, kx = w / 2 - kw / 2, ky = y0 + bh + 8 + (down ? 2 : 0);
        if (!down) g.fill(kx, ky + 2, kx + kw, ky + kh + 2, 0xFF303030);
        g.fill(kx, ky, kx + kw, ky + kh, down ? 0xFFB0B0B0 : 0xFFE8E8E8);
        g.fill(kx + 1, ky + 1, kx + kw - 1, ky + 3, 0x60FFFFFF);
        g.drawString(font, "ESPACIO", w / 2 - font.width("ESPACIO") / 2, ky + 4, 0x202020, false);
    }
}
