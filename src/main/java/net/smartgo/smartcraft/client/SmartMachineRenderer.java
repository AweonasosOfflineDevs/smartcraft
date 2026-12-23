package net.smartgo.smartcraft.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.List;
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
import net.minecraft.world.level.block.Blocks;
import net.smartgo.smartcraft.entity.SmartMachine;
import net.smartgo.smartcraft.worldgen.SmartMonumentLaunch;

/** The crane's load, with its trolley and its chains, or the hangar's ship: of the very blocks they are made of in the ring. */
public final class SmartMachineRenderer extends EntityRenderer<SmartMachine> {
    private final SmartBlockShapes ship = new SmartBlockShapes(SmartMonumentLaunch.ship()), load = new SmartBlockShapes(SmartMonumentLaunch.load()), trolley = new SmartBlockShapes(SmartMonumentLaunch.trolley()), chain;

    public SmartMachineRenderer(EntityRendererProvider.Context context) {
        super(context);
        List<SmartMonumentLaunch.Piece> links = new ArrayList<>();
        for (double x : new double[]{-2.5, 2.5}) { for (int z : new int[]{-2, 2}) { links.add(new SmartMonumentLaunch.Piece(x, 0, z, Blocks.CHAIN.defaultBlockState())); } }
        chain = new SmartBlockShapes(links);
    }
    @Override public ResourceLocation getTextureLocation(SmartMachine machine) { return TextureAtlas.LOCATION_BLOCKS; }
    /** Its own middle is inside the hull: the light is that of the place just over it, and never quite dark. */
    @Override protected int getBlockLightLevel(SmartMachine machine, BlockPos pos) { return Math.max(9, machine.level().getBrightness(LightLayer.BLOCK, pos.above(10))); }

    @Override public void render(SmartMachine machine, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        int full = Math.max(light, LightTexture.pack(9, LightTexture.sky(light)));
        pose.pushPose();
        if (machine.ship()) {
            pose.translate(0, 4, 0);
            pose.mulPose(Axis.ZP.rotationDegrees(-Mth.lerp(partialTick, machine.xRotO, machine.getXRot())));
            pose.mulPose(Axis.XP.rotationDegrees(Mth.sin((machine.tickCount + partialTick) * 0.13F) * 1.6F));
            pose.translate(0, -4, 0);
            ship.draw(pose, buffers, full, OverlayTexture.NO_OVERLAY);
        } else {
            trolley.draw(pose, buffers, full, OverlayTexture.NO_OVERLAY);
            float drop = machine.drop(partialTick);
            pose.translate(0, -drop, 0);
            load.draw(pose, buffers, full, OverlayTexture.NO_OVERLAY);
            for (int i = 0; i < 8 + (int) Math.ceil(drop); i++) { pose.pushPose(); pose.translate(0, 6 + i - (i == 7 + (int) Math.ceil(drop) && drop > 0 ? Math.ceil(drop) - drop : 0), 0); chain.draw(pose, buffers, full, OverlayTexture.NO_OVERLAY); pose.popPose(); }
        }
        pose.popPose();
        super.render(machine, yaw, partialTick, pose, buffers, light);
    }
}
