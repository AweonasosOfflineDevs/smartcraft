package net.smartgo.smartcraft.client.ability;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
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
import org.joml.Quaternionf;
import org.lwjgl.glfw.GLFW;

/**
 * Darkgo's Forcejeo on the client. For the grappled player: space presses are counted and sent every tick (space
 * does not jump, hands cannot attack), a tug-of-war bar with the space key under it, both arms reaching out in first
 * person. For everyone: the grappled player's pose (catching his fists, hands locked, staggered legs, leaning into
 * him, harder the more they are winning). Darkgo's own pose is in DarkgoRenderer.
 */
@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID, value = Dist.CLIENT)
public final class DarkgoGrappleClient {
    private DarkgoGrappleClient() {}
    /** Grappled player id -> the Darkgo holding them (rebuilt every tick). */
    private static final Map<Integer, Darkgo> HELD = new HashMap<>();
    /** The Darkgo grappling the local player (catch or lock), or null. */
    private static Darkgo mine;
    private static int presses;
    private static long lastPress = -100;

    private static boolean holding(Darkgo d) {
        Darkgo.State s = d.state();
        return s == Darkgo.State.GRAPPLE_CATCH || s == Darkgo.State.GRAPPLE_LOCK;
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        var mc = Minecraft.getInstance();
        HELD.clear();
        mine = null;
        if (mc.level == null || mc.player == null) { presses = 0; return; }
        for (Entity e : mc.level.entitiesForRendering())
            if (e instanceof Darkgo d && d.isAlive() && d.grappleTarget() >= 0 && holding(d)) HELD.put(d.grappleTarget(), d);
        mine = HELD.get(mc.player.getId());
        if (mine != null && mine.state() == Darkgo.State.GRAPPLE_LOCK && presses > 0)
            AbilityNetwork.CHANNEL.sendToServer(new AbilityNetwork.DarkgoGrip(mine.getId(), presses));
        presses = 0;
    }

    // ---------------------------------------------------------------- input: space pushes, nothing else
    @SubscribeEvent
    public static void key(InputEvent.Key event) {
        var mc = Minecraft.getInstance();
        if (mine == null || mc.screen != null || event.getAction() != GLFW.GLFW_PRESS || !mc.options.keyJump.matches(event.getKey(), event.getScanCode())) return;
        if (mine.state() != Darkgo.State.GRAPPLE_LOCK) return;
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

    // ---------------------------------------------------------------- shared timing
    private static float smooth(float k) { k = Mth.clamp(k, 0, 1); return k * k * (3 - 2 * k); }
    /** 0..1: the player's {left, right} hand up to catch his fist (left first: his right swing comes from that side). */
    private static float[] hands(Darkgo d, float partial) {
        if (d.state() == Darkgo.State.GRAPPLE_LOCK) return new float[]{1, 1};
        float t = d.stateTime(partial);
        return new float[]{smooth((t - DarkgoBalance.GRAPPLE_CATCH_FIRST + 3) / 3), smooth((t - DarkgoBalance.GRAPPLE_CATCH_SECOND + 3) / 3)};
    }
    /** How much the struggle is on: 0 before both hands are locked, 1 once locked. */
    private static float locked(Darkgo d, float partial) {
        if (d.state() == Darkgo.State.GRAPPLE_LOCK) return 1;
        return smooth((d.stateTime(partial) - DarkgoBalance.GRAPPLE_CATCH_SECOND) / 6);
    }
    /** The player's lean into him (degrees): more the more they are winning. */
    private static float lean(Darkgo d, float partial) { return locked(d, partial) * (9 + 15 * d.smoothGrip(partial)); }

    // ---------------------------------------------------------------- third person: the grappled player's pose
    private static final HumanoidModel.ArmPose GRAPPLE = HumanoidModel.ArmPose.create("SMARTCRAFT_DARKGO_GRAPPLE", true, DarkgoGrappleClient::limbs);
    private static final Set<Integer> LEANING = new HashSet<>();

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void renderPlayer(RenderPlayerEvent.Pre event) {
        if (event.isCanceled()) return;
        Darkgo d = HELD.get(event.getEntity().getId());
        if (d == null) return;
        var model = event.getRenderer().getModel();
        model.rightArmPose = GRAPPLE; model.leftArmPose = GRAPPLE;
        // The whole body leans towards him from the feet and slides with the struggle.
        float partial = event.getPartialTick();
        Vec3 to = d.getPosition(partial).subtract(event.getEntity().getPosition(partial));
        double flat = Math.sqrt(to.x * to.x + to.z * to.z);
        if (flat < 1.0E-3) return;
        float dx = (float)(to.x / flat), dz = (float)(to.z / flat);
        float slide = .18F * d.smoothGrip(partial) * locked(d, partial);
        float shake = locked(d, partial) * .6F * Mth.sin((event.getEntity().tickCount + partial) * 2.7F);
        PoseStack pose = event.getPoseStack();
        pose.pushPose();
        LEANING.add(event.getEntity().getId());
        pose.translate(dx * slide, 0, dz * slide);
        pose.mulPose(new Quaternionf().rotationAxis((lean(d, partial) + shake) * Mth.DEG_TO_RAD, dz, 0, -dx));
    }
    @SubscribeEvent
    public static void renderPlayerPost(RenderPlayerEvent.Post event) {
        if (LEANING.remove(event.getEntity().getId())) event.getPoseStack().popPose();
    }
    private static void limbs(HumanoidModel<?> model, LivingEntity entity, HumanoidArm arm) {
        Darkgo d = HELD.get(entity.getId());
        if (d == null) return;
        float partial = Minecraft.getInstance().getFrameTime();
        float[] up = hands(d, partial);
        float k = arm == HumanoidArm.LEFT ? up[0] : up[1], out = arm == HumanoidArm.RIGHT ? 1 : -1;
        float g = d.smoothGrip(partial) * locked(d, partial), leanRad = lean(d, partial) * Mth.DEG_TO_RAD;
        float tremble = locked(d, partial) * .04F * Mth.sin((entity.tickCount + partial) * 3.1F + out);
        // Straight out at his hands (level with the ground despite the lean); pushed up and back while losing.
        var limb = arm == HumanoidArm.RIGHT ? model.rightArm : model.leftArm;
        limb.xRot = Mth.lerp(k, limb.xRot, -1.57F - leanRad - .35F * Math.max(0, -g) + tremble);
        limb.yRot = Mth.lerp(k, limb.yRot, -.08F * out);
        limb.zRot = Mth.lerp(k, limb.zRot, 0);
        if (arm != HumanoidArm.RIGHT) return;
        // Feet: one forward, one dug in behind, set wider the harder they push.
        float l = locked(d, partial) * .7F + .3F * up[0];
        model.rightLeg.xRot = Mth.lerp(l, model.rightLeg.xRot, -.5F + leanRad * .5F);
        model.leftLeg.xRot = Mth.lerp(l, model.leftLeg.xRot, .55F + leanRad * .5F + .1F * Math.max(0, g));
        model.rightLeg.yRot = model.leftLeg.yRot = 0;
        model.rightLeg.zRot = Mth.lerp(l, model.rightLeg.zRot, .06F);
        model.leftLeg.zRot = Mth.lerp(l, model.leftLeg.zRot, -.06F);
        model.head.xRot = Mth.lerp(locked(d, partial), model.head.xRot, -leanRad * .6F);
    }

    // ---------------------------------------------------------------- first person: both arms reaching out at him
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void renderHand(RenderHandEvent event) {
        var mc = Minecraft.getInstance();
        AbstractClientPlayer player = mc.player;
        if (event.isCanceled() || player == null || mine == null) return;
        event.setCanceled(true);
        if (event.getHand() != InteractionHand.MAIN_HAND) return;
        float partial = event.getPartialTick();
        float[] up = hands(mine, partial);
        float g = mine.smoothGrip(partial) * locked(mine, partial);
        float age = player.tickCount + partial;
        float since = mc.level == null ? 99 : mc.level.getGameTime() - lastPress + partial;
        float push = since < 3 ? -.06F * (1 - since / 3) : 0;
        PoseStack pose = event.getPoseStack();
        PlayerRenderer renderer = (PlayerRenderer)mc.getEntityRenderDispatcher().getRenderer(player);
        for (int side = -1; side <= 1; side += 2) {
            float w = side < 0 ? up[0] : up[1];
            if (w <= 0) continue;
            float shake = locked(mine, partial) * .012F * Mth.sin(age * 3.3F + side);
            // {x, y, z, pitch, yaw, roll}: in towards the middle, up at his hands; forced back up and in while losing.
            float[] reach = {-.12F, .1F + shake + .08F * Math.max(0, -g), -.36F + push + .12F * Math.max(0, -g), 8 + 10 * Math.max(0, -g), -10, 0};
            ExioMoves.arm(pose, renderer, player, event.getMultiBufferSource(), event.getPackedLight(), side, 0, reach, w, (1 - w) * -.6F);
        }
    }

    // ---------------------------------------------------------------- the bar and the space key
    @SubscribeEvent
    public static void hud(RenderGuiEvent.Post event) {
        var mc = Minecraft.getInstance();
        if (mine == null || mc.options.hideGui || mc.level == null) return;
        GuiGraphics g = event.getGuiGraphics();
        float partial = event.getPartialTick();
        boolean lock = mine.state() == Darkgo.State.GRAPPLE_LOCK;
        int w = g.guiWidth(), h = g.guiHeight(), bw = 200, bh = 10, x0 = w / 2 - bw / 2, y0 = h - 96;
        float grip = lock ? mine.smoothGrip(partial) : 0;
        // He pushes from the left; winning pushes the line into his side.
        int mid = x0 + bw / 2 - Math.round(grip * bw / 2F);
        g.fill(x0 - 2, y0 - 2, x0 + bw + 2, y0 + bh + 2, 0xD0000000);
        g.fill(x0, y0, mid, y0 + bh, 0xFFB01818);
        g.fill(mid, y0, x0 + bw, y0 + bh, 0xFFE8B020);
        g.fill(x0, y0, x0 + bw, y0 + 2, 0x40FFFFFF);
        g.fill(x0 + bw / 2, y0 + bh + 2, x0 + bw / 2 + 1, y0 + bh + 5, 0xA0FFFFFF);
        g.fill(mid - 1, y0 - 4, mid + 2, y0 + bh + 4, 0xFFFFFFFF);
        var font = mc.font;
        g.drawString(font, "DARKGO", x0, y0 - 11, 0xFF5050, true);
        g.drawString(font, "TÚ", x0 + bw - font.width("TÚ"), y0 - 11, 0xFFD040, true);
        // The call to action, pulsing.
        float age = mc.level.getGameTime() + partial;
        String text = lock ? "¡MACHACA ESPACIO!" : "¡AGÁRRALO!";
        float scale = 1.8F + (lock ? .12F * Mth.sin(age * 1.3F) : 0);
        var pose = g.pose();
        pose.pushPose();
        pose.translate(w / 2F, y0 - 30, 0);
        pose.scale(scale, scale, 1);
        g.drawString(font, text, -font.width(text) / 2, -4, lock ? 0xFFE040 : 0xFFFFFF, true);
        pose.popPose();
        if (!lock) return;
        // The space bar: it goes down with each press.
        float since = mc.level.getGameTime() - lastPress + partial;
        boolean down = since < 2;
        int kw = 84, kh = 16, kx = w / 2 - kw / 2, ky = y0 + bh + 8 + (down ? 2 : 0);
        if (!down) g.fill(kx, ky + 2, kx + kw, ky + kh + 2, 0xFF303030);
        g.fill(kx, ky, kx + kw, ky + kh, down ? 0xFFB0B0B0 : 0xFFE8E8E8);
        g.fill(kx + 1, ky + 1, kx + kw - 1, ky + 3, 0x60FFFFFF);
        g.drawString(font, "ESPACIO", w / 2 - font.width("ESPACIO") / 2, ky + 4, 0x202020, false);
    }
}
