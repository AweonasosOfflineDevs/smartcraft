package net.smartgo.smartcraft.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.LightLayer;
import net.smartgo.smartcraft.entity.SiegeWalker;
import net.smartgo.smartcraft.worldgen.SmartMonumentLaunch;

/** The siege walker, with the very blocks of the one that stood on the pad: its legs swing from the hip, its turret turns by itself and its body sinks when it kneels. */
public final class SiegeWalkerRenderer extends EntityRenderer<SiegeWalker> {
    private final SmartBlockShapes[] legs = new SmartBlockShapes[4];
    private final SmartBlockShapes body, turret;

    public SiegeWalkerRenderer(EntityRendererProvider.Context context) {
        super(context);
        var all = SmartMonumentLaunch.walker();
        for (int i = 0; i < 4; i++) { int front = i < 2 ? 1 : -1, side = i % 2 == 0 ? 1 : -1; legs[i] = new SmartBlockShapes(all.stream().filter(p -> SmartMonumentLaunch.leg(p) && p.x() * front > 0 && p.z() * side > 0).toList()); }
        body = new SmartBlockShapes(all.stream().filter(p -> !SmartMonumentLaunch.leg(p) && p.y() < 10).toList());
        turret = new SmartBlockShapes(all.stream().filter(p -> !SmartMonumentLaunch.leg(p) && p.y() >= 10).toList());
    }
    @Override public ResourceLocation getTextureLocation(SiegeWalker walker) { return TextureAtlas.LOCATION_BLOCKS; }
    @Override protected int getBlockLightLevel(SiegeWalker walker, BlockPos pos) { return Math.max(8, walker.level().getBrightness(LightLayer.BLOCK, pos)); }

    @Override public void render(SiegeWalker walker, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        int full = Math.max(light, LightTexture.pack(8, LightTexture.sky(light))), overlay = OverlayTexture.pack(OverlayTexture.u(0), OverlayTexture.v(walker.hurtTime > 0));
        float age = walker.tickCount + partialTick, low = walker.low(partialTick), lift = walker.lift(partialTick), stride = walker.stride(partialTick), face = walker.face(partialTick);
        float fall = walker.deathTime > 0 ? Math.min(1, (walker.deathTime + partialTick) / 40) : 0;
        pose.pushPose();
        if (walker.waking()) { pose.translate(Mth.sin(age * 2.9F) * 0.05, 0, Mth.sin(age * 3.7F) * 0.05); }
        pose.mulPose(Axis.YP.rotationDegrees(-face - 90));   // its blocks look towards +x
        pose.translate(0, -fall * 3, 0);
        for (int i = 0; i < 4; i++) {
            int front = i < 2 ? 1 : -1, side = i % 2 == 0 ? 1 : -1;
            float step = Mth.sin(stride + (front * side > 0 ? 0 : Mth.PI)), up = Math.max(0, step) * 0.8F + (front > 0 ? lift * 3.2F : 0);
            pose.pushPose();
            pose.translate(front * 6, 8, side * 6);
            pose.translate(0, up - low * 1.6, 0);
            pose.mulPose(Axis.ZP.rotationDegrees(Mth.cos(stride + (front * side > 0 ? 0 : Mth.PI)) * 5 + front * (low * 16 + fall * 30) + (front > 0 ? lift * 14 : 0)));
            pose.mulPose(Axis.XP.rotationDegrees(-side * (low * 14 + fall * 24)));
            pose.translate(-front * 6, -8, -side * 6);
            legs[i].draw(pose, buffers, full, overlay);
            pose.popPose();
        }
        pose.translate(0, -low * 3 + Mth.sin(age * 0.06F) * 0.08F + lift * 0.8F, 0);
        pose.pushPose();
        pose.mulPose(Axis.ZP.rotationDegrees(lift * 6));
        body.draw(pose, buffers, full, overlay);
        pose.popPose();
        pose.mulPose(Axis.YP.rotationDegrees(-Mth.wrapDegrees(walker.turret(partialTick) - face)));
        turret.draw(pose, buffers, full, overlay);
        pose.popPose();
        super.render(walker, yaw, partialTick, pose, buffers, light);
    }
}
