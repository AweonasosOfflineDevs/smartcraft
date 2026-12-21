package net.smartgo.smartcraft.client.matias;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.BookModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;

/**
 * The Offlinepedia open in Matiasmanco's hands while his ultimate lasts: the enchanting table's 3D book, opening, its
 * pages turning; closing and going down when he puts it away. In first person in front of him; every other player sees
 * it in front of his chest (the server tells everyone near when it opens and closes).
 */
@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID, value = Dist.CLIENT)
public final class MatiasBookHeld {
    private MatiasBookHeld() {}
    private static final ResourceLocation TEXTURE = ResourceLocation.tryParse("textures/entity/enchanting_table_book.png");
    private static final int OPENING = 8, CLOSING = 6, AWAY = 6;
    /** Entity id -> client time it opened (positive) or closed (as {@code -time - 1}). */
    private static final Map<Integer, Long> STATE = new HashMap<>();
    private static BookModel model;

    public static void set(int entity, boolean open) {
        var mc = Minecraft.getInstance();
        if (mc.level == null) return;
        long now = mc.level.getGameTime();
        boolean was = STATE.containsKey(entity) && STATE.get(entity) >= 0;
        if (open && !was) STATE.put(entity, now);
        else if (!open && was) STATE.put(entity, -now - 1);
    }
    /** How open (0..1) and how far put away (0..1) this player's book is, or null if he has none. */
    private static float[] state(int entity, float partial) {
        var mc = Minecraft.getInstance();
        Long at = STATE.get(entity);
        if (at == null || mc.level == null) return null;
        float now = mc.level.getGameTime() + partial;
        // Opening: it comes up from below, then opens. Closing: it closes, then goes down.
        if (at >= 0) return new float[] {smooth((now - at - 3) / OPENING), 1 - smooth((now - at) / 5)};
        float since = now - (-at - 1);
        if (since > CLOSING + AWAY) { STATE.remove(entity); return null; }
        return new float[] {1 - smooth(since / CLOSING), smooth((since - CLOSING) / AWAY)};
    }
    private static float smooth(float k) { k = Mth.clamp(k, 0, 1); return k * k * (3 - 2 * k); }
    public static boolean showing(int entity) { return STATE.containsKey(entity); }
    @SubscribeEvent public static void loggedOut(ClientPlayerNetworkEvent.LoggingOut event) { STATE.clear(); }

    private static void book(PoseStack pose, MultiBufferSource buffers, int light, float open, float time) {
        if (model == null) model = new BookModel(Minecraft.getInstance().getEntityModels().bakeLayer(ModelLayers.BOOK));
        float flip = time * 0.025F;
        float right = Mth.clamp(Mth.frac(flip + 0.25F) * 1.6F - 0.3F, 0, 1), left = Mth.clamp(Mth.frac(flip + 0.75F) * 1.6F - 0.3F, 0, 1);
        model.setupAnim(time, open > .9F ? right : 0, open > .9F ? left : 0, 1.2F * open);
        model.renderToBuffer(pose, buffers.getBuffer(model.renderType(TEXTURE)), light, OverlayTexture.NO_OVERLAY, 1, 1, 1, 1);
    }

    /** First person: the book replaces his hands. */
    @SubscribeEvent
    public static void hand(RenderHandEvent event) {
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        float[] s = state(mc.player.getId(), event.getPartialTick());
        if (s == null) return;
        event.setCanceled(true);
        if (event.getHand() != net.minecraft.world.InteractionHand.MAIN_HAND) return;
        float time = mc.level.getGameTime() + event.getPartialTick();
        float lower = s[1];
        var pose = event.getPoseStack();
        pose.pushPose();
        // Small, in his right hand, at the lower right of the view.
        pose.translate(0.46F, -0.47F - lower * 0.5F + 0.008F * Mth.sin(time * 0.1F), -0.74F);
        pose.mulPose(Axis.XP.rotationDegrees(-38));
        pose.mulPose(Axis.YP.rotationDegrees(-100));
        pose.scale(0.5F, 0.5F, 0.5F);
        book(pose, event.getMultiBufferSource(), event.getPackedLight(), s[0], time);
        pose.popPose();
    }

    /** Third person: small, in his right hand, open towards him. */
    @SubscribeEvent
    public static void player(RenderPlayerEvent.Post event) {
        var p = event.getEntity();
        float[] s = state(p.getId(), event.getPartialTick());
        if (s == null || p.isInvisible()) return;
        float partial = event.getPartialTick();
        float body = Mth.rotLerp(partial, p.yBodyRotO, p.yBodyRot);
        float r = body * Mth.DEG_TO_RAD;
        var pose = event.getPoseStack();
        pose.pushPose();
        // forward (-sin, cos) and his right (-cos, -sin)
        float fx = -Mth.sin(r), fz = Mth.cos(r), rx = -Mth.cos(r), rz = -Mth.sin(r);
        pose.translate(fx * 0.32F + rx * 0.36F, (p.isCrouching() ? 0.62F : 0.8F) - s[1] * 0.3F, fz * 0.32F + rz * 0.36F);
        pose.mulPose(Axis.YP.rotationDegrees(90 - body));
        pose.mulPose(Axis.ZP.rotationDegrees(50));
        pose.scale(0.45F, 0.45F, 0.45F);
        book(pose, event.getMultiBufferSource(), event.getPackedLight(), s[0], p.tickCount + partial);
        pose.popPose();
    }
}
