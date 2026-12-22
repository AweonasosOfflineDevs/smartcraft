package net.smartgo.smartcraft.client.ability;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.network.AbilityNetwork;

/** Darkgo's Duelo de Teclas on the client: opens the typing screen, and the crossed-forearms block of the target. */
@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID, value = Dist.CLIENT)
public final class DarkgoDuelClient {
    private DarkgoDuelClient() {}
    /** Entity id -> {start, end} game time of its block. */
    private static final Map<Integer, long[]> BLOCKS = new HashMap<>();

    @SubscribeEvent
    public static void loggedOut(ClientPlayerNetworkEvent.LoggingOut event) {
        BLOCKS.clear();
        lookAt = -1;
        lookUntil = 0;
    }

    public static void open(AbilityNetwork.DarkgoDuel m) {
        String[] words = m.words().isBlank() ? new String[0] : m.words().split(" ");
        Minecraft.getInstance().setScreen(new DarkgoDuelScreen(m.darkgo(), m.session(), words, m.ticks()));
    }
    public static void end(AbilityNetwork.DarkgoDuelEnd m) {
        if (Minecraft.getInstance().screen instanceof DarkgoDuelScreen screen && screen.session() == m.session()) screen.serverEnded();
    }
    // ---------------------------------------------------------------- the camera turns to Darkgo's face when he throws a blow
    private static int lookAt = -1;
    private static long lookUntil;
    public static void look(AbilityNetwork.DarkgoLook m) {
        var level = Minecraft.getInstance().level;
        if (level == null) return;
        lookAt = m.darkgo(); lookUntil = level.getGameTime() + m.ticks();
    }
    @SubscribeEvent
    public static void renderTick(TickEvent.RenderTickEvent event) {
        var mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.START || lookAt < 0 || mc.player == null || mc.level == null) return;
        if (mc.level.getGameTime() > lookUntil || !(mc.level.getEntity(lookAt) instanceof LivingEntity darkgo) || !darkgo.isAlive()) { lookAt = -1; return; }
        float partial = event.renderTickTime;
        Vec3 from = mc.player.getEyePosition(partial), to = darkgo.getEyePosition(partial).subtract(from);
        double flat = Math.sqrt(to.x * to.x + to.z * to.z);
        if (flat < .05) return;
        float yaw = (float)(Mth.atan2(to.z, to.x) * Mth.RAD_TO_DEG) - 90, pitch = (float)(-Mth.atan2(to.y, flat) * Mth.RAD_TO_DEG);
        // Fast but smooth, the same at any frame rate: most of the turn in about two ticks.
        float k = 1 - (float)Math.pow(.15, Math.min(1, mc.getDeltaFrameTime()));
        float dy = Mth.wrapDegrees(yaw - mc.player.getYRot()) * k, dp = (pitch - mc.player.getXRot()) * k;
        mc.player.setYRot(mc.player.getYRot() + dy); mc.player.yRotO += dy;
        mc.player.setXRot(Mth.clamp(mc.player.getXRot() + dp, -90, 90)); mc.player.xRotO += dp;
    }

    public static void block(AbilityNetwork.DarkgoBlock m) {
        var level = Minecraft.getInstance().level;
        if (level == null) return;
        long now = level.getGameTime();
        BLOCKS.put(m.entity(), new long[]{now, now + m.ticks()});
        BLOCKS.values().removeIf(b -> now > b[1] + 20);
    }
    /** 0..1: how far into the block pose {@code entity} is (snaps up in 1.5 ticks, holds, lowers in 3). */
    private static float weight(int entity, float partial) {
        long[] b = BLOCKS.get(entity);
        var level = Minecraft.getInstance().level;
        if (b == null || level == null) return 0;
        float t = level.getGameTime() + partial;
        if (t < b[0] || t > b[1] + 3) return 0;
        return Math.min(Mth.clamp((t - b[0]) / 1.5F, 0, 1), Mth.clamp((b[1] + 3 - t) / 3, 0, 1));
    }
    /** A jolt right after the blow lands on the guard. */
    private static float recoil(int entity, float partial) {
        long[] b = BLOCKS.get(entity);
        var level = Minecraft.getInstance().level;
        if (b == null || level == null) return 0;
        float t = level.getGameTime() + partial - b[0];
        return t < 0 || t > 4 ? 0 : Mth.sin(t / 4 * Mth.PI);
    }

    // ---------------------------------------------------------------- third person: forearms crossed in front of the face
    private static final HumanoidModel.ArmPose BLOCK = HumanoidModel.ArmPose.create("SMARTCRAFT_DARKGO_BLOCK", true, DarkgoDuelClient::limbs);
    /**
     * The duel roots the player (speed x0) and vanilla zooms in hard for a slowed player: take DUEL_ROOT_ZOOM_CUT of
     * that zoom away while the root lasts.
     */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void rootFov(net.minecraftforge.client.event.ComputeFovModifierEvent event) {
        var speed = event.getPlayer().getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED);
        if (speed == null || speed.getModifier(net.smartgo.smartcraft.entity.Darkgo.DUEL_ROOT) == null) return;
        float f = event.getNewFovModifier();
        if (f < 1) event.setNewFovModifier(1 - (1 - f) * (1 - net.smartgo.smartcraft.entity.DarkgoBalance.DUEL_ROOT_ZOOM_CUT));
    }
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void renderPlayer(RenderPlayerEvent.Pre event) {
        if (event.isCanceled() || weight(event.getEntity().getId(), event.getPartialTick()) <= 0) return;
        var model = event.getRenderer().getModel();
        model.rightArmPose = BLOCK; model.leftArmPose = BLOCK;
    }
    private static void limbs(HumanoidModel<?> model, LivingEntity entity, HumanoidArm arm) {
        float partial = Minecraft.getInstance().getFrameTime(), w = weight(entity.getId(), partial), jolt = recoil(entity.getId(), partial);
        float out = arm == HumanoidArm.RIGHT ? 1 : -1;
        var limb = arm == HumanoidArm.RIGHT ? model.rightArm : model.leftArm;
        limb.xRot = Mth.lerp(w, limb.xRot, -1.9F + .25F * jolt);
        limb.yRot = Mth.lerp(w, limb.yRot, -.75F * out);
        limb.zRot = Mth.lerp(w, limb.zRot, .2F * out);
        model.body.xRot = Mth.lerp(w, model.body.xRot, .12F * jolt);
    }

    // ---------------------------------------------------------------- first person: both forearms rise across the view
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void renderHand(RenderHandEvent event) {
        var mc = Minecraft.getInstance();
        AbstractClientPlayer player = mc.player;
        if (event.isCanceled() || player == null) return;
        float w = weight(player.getId(), event.getPartialTick());
        if (w <= 0) return;
        event.setCanceled(true);
        if (event.getHand() != InteractionHand.MAIN_HAND) return;
        float jolt = recoil(player.getId(), event.getPartialTick());
        float s = player.getMainArm() == HumanoidArm.RIGHT ? 1 : -1;
        PoseStack pose = event.getPoseStack();
        PlayerRenderer renderer = (PlayerRenderer)mc.getEntityRenderDispatcher().getRenderer(player);
        // {x, y, z, pitch, yaw, roll}: inwards, up, pushed back a little by the blow.
        float[] guard = {-.32F, .3F + -.05F * jolt, .12F * jolt, 20, -25, 55};
        ExioMoves.arm(pose, renderer, player, event.getMultiBufferSource(), event.getPackedLight(), s, 0, guard, w, (1 - w) * -.6F);
        ExioMoves.arm(pose, renderer, player, event.getMultiBufferSource(), event.getPackedLight(), -s, 0, guard, w, (1 - w) * -.6F);
    }
}
