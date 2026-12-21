package net.smartgo.smartcraft.client.ability;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.smartgo.smartcraft.entity.PulgaBall;
import org.joml.Matrix4f;

/** The kicked energy ball: a spinning football with a glowing comet tail along its flight. */
public final class PulgaBallRenderer extends EntityRenderer<PulgaBall> {
    private static final float RADIUS = .32F, TAIL = 4.5F;
    public PulgaBallRenderer(EntityRendererProvider.Context context) { super(context); }

    @Override public void render(PulgaBall ball, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        Matrix4f m = pose.last().pose();
        Vec3 centre = new Vec3(0, RADIUS, 0);
        Vec3 velocity = ball.getDeltaMovement();
        float heading = (float)Math.toDegrees(Math.atan2(-velocity.x, velocity.z));
        float spin = (ball.tickCount + partial) * 1.1F;
        VertexConsumer solid = buffers.getBuffer(ModerationRenderType.SOLID);
        PulgaRenderer.sphere(solid, m, centre, RADIUS, heading, spin);
        VertexConsumer glow = buffers.getBuffer(ModerationRenderType.GLOW);
        var facing = entityRenderDispatcher.cameraOrientation();
        PulgaRenderer.disc(glow, pose, facing, centre, RADIUS * 2.8F, PulgaClient.SKY, .55F);
        PulgaRenderer.disc(glow, pose, facing, centre, RADIUS * 1.5F, PulgaClient.WHITE, .5F);
        // Comet tail, pointing back along the flight (camera-facing ribbons need the camera in this local frame).
        if (velocity.lengthSqr() > 1.0E-4) {
            Vec3 camera = entityRenderDispatcher.camera.getPosition().subtract(ball.getPosition(partial));
            Vec3 back = velocity.normalize().scale(-TAIL);
            int segments = 8;
            for (int i = 0; i < segments; i++) {
                float k0 = i / (float)segments, k1 = (i + 1) / (float)segments;
                Vec3 a = centre.add(back.scale(k0)), b = centre.add(back.scale(k1));
                PulgaRenderer.ribbon(glow, m, a, b, camera, RADIUS * 1.6F * (1 - k0), RADIUS * 1.6F * (1 - k1), PulgaClient.SKY, .6F * (1 - k0), .6F * (1 - k1));
                PulgaRenderer.ribbon(glow, m, a, b, camera, RADIUS * .6F * (1 - k0), RADIUS * .6F * (1 - k1), PulgaClient.WHITE, .9F * (1 - k0), .9F * (1 - k1));
            }
        }
        super.render(ball, yaw, partial, pose, buffers, light);
    }
    @Override public ResourceLocation getTextureLocation(PulgaBall ball) { return TextureAtlas.LOCATION_BLOCKS; }
}
