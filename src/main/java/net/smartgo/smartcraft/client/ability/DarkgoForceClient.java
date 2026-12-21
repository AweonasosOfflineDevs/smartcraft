package net.smartgo.smartcraft.client.ability;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.MovementInputUpdateEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.entity.Darkgo;
import net.smartgo.smartcraft.entity.DarkgoBalance;
import net.smartgo.smartcraft.network.AbilityNetwork;
import org.lwjgl.glfw.GLFW;

/**
 * Darkgo's Force grip (phase 3) on the client. For the held player: a bar with a green zone and a line sweeping back
 * and forth; space while the line is in the zone (each round the zone is narrower and the line faster, the same
 * numbers as the server: DarkgoBalance.forceZone/forceSpeed/forceZoneCentre); no moving, no jumping, no hitting; a red
 * vignette while choking. For everyone: the held player's hands at their throat and their legs kicking in the air.
 */
@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID, value = Dist.CLIENT)
public final class DarkgoForceClient {
    private DarkgoForceClient() {}
    /** Held player id -> the Darkgo holding them (rebuilt every tick). */
    private static final Map<Integer, Darkgo> HELD = new HashMap<>();
    private static Darkgo mine;
    private static int round = -1;
    /** Client ticks since the current round started (the line's clock). */
    private static int roundTicks;
    private static long lastPress = -100, flashAt = -100;
    private static boolean flashHit;

    private static boolean choking(Darkgo d) { return d.state() == Darkgo.State.FORCE_CHOKE; }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        var mc = Minecraft.getInstance();
        HELD.clear();
        Darkgo before = mine;
        mine = null;
        if (mc.level == null || mc.player == null) return;
        for (Entity e : mc.level.entitiesForRendering())
            if (e instanceof Darkgo d && d.isAlive() && d.forceTarget() >= 0) HELD.put(d.forceTarget(), d);
        mine = HELD.get(mc.player.getId());
        if (mine == null || !choking(mine)) { round = -1; return; }
        int now = mine.forceRound();
        if (now != round || before != mine) { round = now; roundTicks = 0; }
        else roundTicks++;
    }

    private static double line(float partial) { return DarkgoBalance.forceLine(Math.max(0, round), roundTicks + partial); }

    // ---------------------------------------------------------------- input: space only
    @SubscribeEvent
    public static void key(InputEvent.Key event) {
        var mc = Minecraft.getInstance();
        if (mine == null || !choking(mine) || mc.screen != null || mc.level == null || event.getAction() != GLFW.GLFW_PRESS
                || !mc.options.keyJump.matches(event.getKey(), event.getScanCode())) return;
        long t = mc.level.getGameTime();
        if (t - lastPress < DarkgoBalance.FORCE_PRESS_GAP) return;
        lastPress = t;
        double zone = DarkgoBalance.forceZone(round), centre = DarkgoBalance.forceZoneCentre(mine.getId(), round);
        boolean hit = Math.abs(line(mc.getFrameTime()) - centre) <= zone / 2;
        AbilityNetwork.CHANNEL.sendToServer(new AbilityNetwork.DarkgoForce(mine.getId(), round, hit));
        flashAt = t; flashHit = hit;
        if (mc.player != null) mc.player.playSound(hit ? SoundEvents.EXPERIENCE_ORB_PICKUP : SoundEvents.NOTE_BLOCK_BASS.get(), .6F, hit ? 1.4F : .5F);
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
    /** First person: the hands are at the throat, out of sight. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void renderHand(RenderHandEvent event) { if (mine != null) event.setCanceled(true); }

    // ---------------------------------------------------------------- third person: hands at the throat, legs kicking
    private static final HumanoidModel.ArmPose FORCE = HumanoidModel.ArmPose.create("SMARTCRAFT_DARKGO_FORCE", true, DarkgoForceClient::limbs);
    /** Players whose render this frame was tipped over (popped in Post). */
    private static final java.util.Set<Integer> TIPPED = new java.util.HashSet<>();

    /** How far the held player lies back (0 standing, 1 flat on their back) during the pull. */
    private static float lying(Darkgo d, float partial) {
        if (choking(d)) return 0;
        float t = d.stateTime(partial), k = DarkgoBalance.forceStageProgress(t);
        return switch (DarkgoBalance.forceStage(t)) {
            // Legs swept: a fast fall backwards with a small bounce on landing.
            case 0 -> k < .75F ? smooth(k / .75F) : 1 - .08F * Mth.sin((k - .75F) / .25F * Mth.PI);
            case 1 -> 1;
            default -> 1 - smooth(k);
        };
    }
    private static float smooth(float k) { k = Mth.clamp(k, 0, 1); return k * k * (3 - 2 * k); }
    /** Yaw (degrees) that faces from {@code from} to Darkgo. */
    private static float yawTo(Entity from, Darkgo d, float partial) {
        double dx = Mth.lerp(partial, d.xo, d.getX()) - Mth.lerp(partial, from.xo, from.getX());
        double dz = Mth.lerp(partial, d.zo, d.getZ()) - Mth.lerp(partial, from.zo, from.getZ());
        return (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void renderPlayer(RenderPlayerEvent.Pre event) {
        if (event.isCanceled() || !HELD.containsKey(event.getEntity().getId())) return;
        var model = event.getRenderer().getModel();
        model.rightArmPose = FORCE; model.leftArmPose = FORCE;
        Darkgo d = HELD.get(event.getEntity().getId());
        var player = event.getEntity();
        float partial = event.getPartialTick();
        // Turned to face him (body and head), whatever they were doing.
        float yaw = yawTo(player, d, partial);
        player.yBodyRot = player.yBodyRotO = yaw;
        player.yHeadRot = player.yHeadRotO = yaw;
        float lie = lying(d, partial);
        if (lie <= .001F) return;
        // Tipped back about the feet: head away from him, face up, feet towards him.
        var pose = event.getPoseStack();
        pose.pushPose();
        TIPPED.add(player.getId());
        float spin = 180 - yaw;
        pose.translate(0, .25F * lie, 0);
        pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(spin));
        pose.mulPose(com.mojang.math.Axis.XP.rotationDegrees(90 * lie));
        pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(-spin));
    }
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void renderPlayerPost(RenderPlayerEvent.Post event) {
        if (TIPPED.remove(event.getEntity().getId())) event.getPoseStack().popPose();
    }

    private static void limbs(HumanoidModel<?> model, LivingEntity entity, HumanoidArm arm) {
        Darkgo d = HELD.get(entity.getId());
        if (d == null) return;
        float partial = Minecraft.getInstance().getFrameTime();
        float age = entity.tickCount + partial;
        float side = arm == HumanoidArm.RIGHT ? 1 : -1, claw = .05F * Mth.sin(age * 2.3F + side);
        var limb = arm == HumanoidArm.RIGHT ? model.rightArm : model.leftArm;
        float t = d.stateTime(partial);
        int stage = choking(d) ? 3 : DarkgoBalance.forceStage(t);
        float p = DarkgoBalance.forceStageProgress(t);
        if (stage <= 1) {
            if (stage == 0) {
                // Legs whipped out forward, arms flung up as they go over.
                float k = smooth(p * 1.6F);
                limb.xRot = Mth.lerp(k, limb.xRot, -2.6F + .3F * side * Mth.sin(age * 1.5F));
                limb.zRot = Mth.lerp(k, limb.zRot, .5F * side);
                if (arm != HumanoidArm.RIGHT) return;
                model.rightLeg.xRot = Mth.lerp(k, model.rightLeg.xRot, -.9F);
                model.leftLeg.xRot = Mth.lerp(k, model.leftLeg.xRot, -.7F);
                model.head.xRot = Mth.lerp(k, model.head.xRot, .6F);
            } else {
                // Dragged: arms trailing over the head, clawing at the ground in turns; legs held together, straight
                // out towards him; the head lifted to look at him.
                float scrabble = Mth.sin(age * 1.1F + (side > 0 ? 0 : Mth.PI));
                limb.xRot = -2.85F + .35F * scrabble;
                limb.yRot = 0;
                limb.zRot = (.25F + .15F * Math.max(0, scrabble)) * side;
                if (arm != HumanoidArm.RIGHT) return;
                float strain = Mth.sin(age * 2.7F) * .06F;
                model.rightLeg.xRot = -.05F + strain; model.leftLeg.xRot = -.05F - strain;
                model.rightLeg.zRot = .02F; model.leftLeg.zRot = -.02F;
                model.head.xRot = .75F;
            }
            return;
        }
        // Lifted (stage 2) into the choke (stage 3): elbows out, hands clawing at the throat, legs kicking.
        float k = stage == 3 ? 1 : smooth(p * 1.4F);
        limb.xRot = Mth.lerp(k, -2.85F, -2.1F + claw);
        limb.yRot = Mth.lerp(k, 0, -.55F * side);
        limb.zRot = Mth.lerp(k, .25F * side, .35F * side);
        if (arm != HumanoidArm.RIGHT) return;
        float kick = Mth.sin(age * .9F) * .5F;
        model.rightLeg.xRot = Mth.lerp(k, -.05F, .15F + kick);
        model.leftLeg.xRot = Mth.lerp(k, -.05F, .15F - kick);
        model.rightLeg.zRot = Mth.lerp(k, model.rightLeg.zRot, .08F);
        model.leftLeg.zRot = Mth.lerp(k, model.leftLeg.zRot, -.08F);
        model.head.xRot = Mth.lerp(k, .75F, -.5F);
    }

    // ---------------------------------------------------------------- first person: made to face him
    /**
     * The held player's view is turned to Darkgo (the mouse can barely fight it): while the legs are swept the view
     * tips up to the sky and rolls with the fall, then it is wrenched round to look at him for the rest of the grip.
     */
    @SubscribeEvent
    public static void forceLook(TickEvent.RenderTickEvent event) {
        var mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.START || mine == null || mc.player == null || mc.level == null) return;
        var player = mc.player;
        float partial = event.renderTickTime;
        float t = mine.stateTime(partial);
        boolean tripping = !choking(mine) && DarkgoBalance.forceStage(t) == 0;
        double dx = Mth.lerp(partial, mine.xo, mine.getX()) - player.getX();
        double dz = Mth.lerp(partial, mine.zo, mine.getZ()) - player.getZ();
        double dy = Mth.lerp(partial, mine.yo, mine.getY()) + mine.getEyeHeight() - player.getEyeY();
        float yaw = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90;
        float pitch = tripping ? -55 : (float) -(Mth.atan2(dy, Math.sqrt(dx * dx + dz * dz)) * Mth.RAD_TO_DEG);
        // Frame-rate independent pull: most of the way in a few ticks.
        float frame = mc.getDeltaFrameTime(), pull = 1 - (float) Math.pow(tripping ? .8 : .6, frame);
        float newYaw = player.getYRot() + Mth.wrapDegrees(yaw - player.getYRot()) * pull;
        float newPitch = Mth.clamp(player.getXRot() + (pitch - player.getXRot()) * pull, -90, 90);
        player.setYRot(newYaw); player.yRotO = newYaw;
        player.setXRot(newPitch); player.xRotO = newPitch;
    }
    /** The fall: the view rolls as their legs go. */
    @SubscribeEvent
    public static void forceRoll(net.minecraftforge.client.event.ViewportEvent.ComputeCameraAngles event) {
        if (mine == null || choking(mine)) return;
        float t = mine.stateTime((float) event.getPartialTick());
        if (DarkgoBalance.forceStage(t) != 0) return;
        float k = DarkgoBalance.forceStageProgress(t);
        event.setRoll(event.getRoll() + Mth.sin(k * Mth.PI) * 14);
    }

    // ---------------------------------------------------------------- the bar
    @SubscribeEvent
    public static void hud(RenderGuiEvent.Post event) {
        var mc = Minecraft.getInstance();
        if (mine == null || mc.options.hideGui || mc.level == null) return;
        GuiGraphics g = event.getGuiGraphics();
        float partial = event.getPartialTick();
        int w = g.guiWidth(), h = g.guiHeight();
        long t = mc.level.getGameTime();
        // Choking: the edges of the screen go dark red, pulsing.
        float pulse = .35F + .15F * Mth.sin((t + partial) * .3F);
        int edge = ((int) (pulse * 255) << 24) | 0x400000;
        g.fillGradient(0, 0, w, h / 5, edge, 0x00400000);
        g.fillGradient(0, h - h / 5, w, h, 0x00400000, edge);
        var font = mc.font;
        if (!choking(mine)) {
            String text = "¡DARKGO TE ATRAPA CON LA FUERZA!";
            g.drawString(font, text, w / 2 - font.width(text) / 2, h / 2 - 40, 0xFF4040, true);
            return;
        }
        int bw = 220, bh = 12, x0 = w / 2 - bw / 2, y0 = h - 100;
        double zone = DarkgoBalance.forceZone(round), centre = DarkgoBalance.forceZoneCentre(mine.getId(), round);
        int z1 = x0 + (int) Math.round((centre - zone / 2) * bw), z2 = x0 + (int) Math.round((centre + zone / 2) * bw);
        boolean flash = t - flashAt < 6;
        g.fill(x0 - 2, y0 - 2, x0 + bw + 2, y0 + bh + 2, flash ? (flashHit ? 0xFF2E8B2E : 0xFF8B1A1A) : 0xD0000000);
        g.fill(x0, y0, x0 + bw, y0 + bh, 0xFF2A1414);
        g.fill(z1, y0, z2, y0 + bh, 0xFF38D838);
        g.fill(z1, y0, z2, y0 + 2, 0x80FFFFFF);
        int lx = x0 + (int) Math.round(line(partial) * bw);
        g.fill(lx - 1, y0 - 5, lx + 2, y0 + bh + 5, 0xFFFFFFFF);
        // Rounds won so far.
        for (int i = 0; i < DarkgoBalance.FORCE_HITS; i++) {
            int px = w / 2 - DarkgoBalance.FORCE_HITS * 7 + i * 14 + 2;
            g.fill(px, y0 + bh + 8, px + 10, y0 + bh + 18, i < round ? 0xFF38D838 : 0xFF404040);
        }
        String text = "¡LIBÉRATE! ESPACIO en lo verde";
        var pose = g.pose();
        pose.pushPose();
        pose.translate(w / 2F, y0 - 22, 0);
        float s = 1.5F;
        pose.scale(s, s, 1);
        g.drawString(font, text, -font.width(text) / 2, -4, 0xFFE040, true);
        pose.popPose();
    }
}
