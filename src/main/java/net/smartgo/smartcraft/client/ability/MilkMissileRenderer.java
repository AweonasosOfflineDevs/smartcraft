package net.smartgo.smartcraft.client.ability;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.entity.MilkMissile;
import org.joml.Matrix4f;

/**
 * A Lactosil "missile": a jar of milk with a red lid and a blue cow-print label, tumbling end over end through the
 * air with a milky trail behind it.
 */
public final class MilkMissileRenderer extends EntityRenderer<MilkMissile> {
    private static final float TAIL = 2.2F;
    public MilkMissileRenderer(EntityRendererProvider.Context context) { super(context); }

    @Override public void render(MilkMissile missile, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        Vec3 velocity = missile.getDeltaMovement();
        Vec3 centre = new Vec3(0, .2, 0);
        float time = missile.tickCount + partial;
        pose.pushPose();
        pose.translate(centre.x, centre.y, centre.z);
        if (velocity.lengthSqr() > 1.0E-6)
            pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees((float)Math.toDegrees(Math.atan2(velocity.x, velocity.z))));
        // A thrown jar: it tumbles end over end along its flight, with a lazy wobble to the side.
        pose.mulPose(com.mojang.math.Axis.XP.rotationDegrees(time * 22));
        pose.mulPose(com.mojang.math.Axis.ZP.rotationDegrees(Mth.sin(time * .35F) * 18));
        Matrix4f m = pose.last().pose();
        VertexConsumer solid = buffers.getBuffer(ModerationRenderType.SOLID);
        int milk = 0xF7F4EC, glass = 0xC4DCE2, spot = 0x1A1A1A, blue = 0x3B78C8, lid = 0xD8352A;
        // Body: two crossed boxes give the jar bevelled corners.
        box(solid, m, -.13F, -.2F, -.11F, .13F, .1F, .11F, milk);
        box(solid, m, -.11F, -.2F, -.13F, .11F, .1F, .13F, milk);
        box(solid, m, -.115F, -.22F, -.115F, .115F, -.2F, .115F, glass);   // glass base
        box(solid, m, -.1F, .1F, -.1F, .1F, .14F, .1F, 0xECEEEA);         // shoulder
        box(solid, m, -.07F, .14F, -.07F, .07F, .19F, .07F, glass);       // neck
        box(solid, m, -.085F, .19F, -.085F, .085F, .24F, .085F, lid);     // lid
        box(solid, m, -.03F, .24F, -.03F, .03F, .25F, .03F, 0xF2F2F2);
        // Label: two blue bands with cow spots between them.
        float o = .136F, i = .116F;
        box(solid, m, -o, -.11F, -i, o, -.08F, i, blue);
        box(solid, m, -i, -.11F, -o, i, -.08F, o, blue);
        box(solid, m, -o, .02F, -i, o, .05F, i, blue);
        box(solid, m, -i, .02F, -o, i, .05F, o, blue);
        box(solid, m, -o, -.06F, -.06F, -.125F, 0F, .02F, spot);
        box(solid, m, .125F, -.05F, -.01F, o, .01F, .07F, spot);
        box(solid, m, -.05F, -.07F, .125F, .03F, -.01F, o, spot);
        box(solid, m, 0F, -.04F, -o, .07F, .01F, -.125F, spot);
        pose.popPose();

        // A milky trail behind it (camera-facing ribbons in the entity's frame).
        if (velocity.lengthSqr() > 1.0E-4) {
            VertexConsumer glow = buffers.getBuffer(ModerationRenderType.GLOW);
            Vec3 back = velocity.normalize();
            Vec3 start = centre.subtract(back.scale(.2));
            Vec3 camera = entityRenderDispatcher.camera.getPosition().subtract(missile.getPosition(partial));
            Vec3 tail = back.scale(-TAIL);
            Matrix4f world = pose.last().pose();
            int segments = 6;
            for (int s = 0; s < segments; s++) {
                float k0 = s / (float)segments, k1 = (s + 1) / (float)segments;
                Vec3 a = start.add(tail.scale(k0)), b = start.add(tail.scale(k1));
                PulgaRenderer.ribbon(glow, world, a, b, camera, .2F * (1 - k0) + .04F, .2F * (1 - k1) + .04F, LactosilClient.MILK, .4F * (1 - k0), .4F * (1 - k1));
            }
        }
        super.render(missile, yaw, partial, pose, buffers, light);
    }
    private static void box(VertexConsumer out, Matrix4f m, float x0, float y0, float z0, float x1, float y1, float z1, int color) {
        int r = color >> 16 & 255, g = color >> 8 & 255, b = color & 255;
        float[][] v = {{x0, y0, z0}, {x1, y0, z0}, {x1, y1, z0}, {x0, y1, z0}, {x0, y0, z1}, {x1, y0, z1}, {x1, y1, z1}, {x0, y1, z1}};
        int[][] faces = {{0, 3, 2, 1}, {4, 5, 6, 7}, {0, 4, 7, 3}, {1, 2, 6, 5}, {3, 7, 6, 2}, {0, 1, 5, 4}};
        for (int[] f : faces) {
            // Cheap shading so the shape reads: top brighter, bottom darker.
            float shade = f == faces[4] ? 1F : f == faces[5] ? .62F : f[0] == 0 && f[1] == 4 || f[0] == 1 ? .8F : .9F;
            for (int i : f) out.vertex(m, v[i][0], v[i][1], v[i][2]).color((int)(r * shade), (int)(g * shade), (int)(b * shade), 255).endVertex();
        }
    }
    @Override public ResourceLocation getTextureLocation(MilkMissile missile) { return TextureAtlas.LOCATION_BLOCKS; }

    @Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class MilkMissileRendererRegistration {
        @SubscribeEvent public static void renderers(EntityRenderersEvent.RegisterRenderers event) {
            event.registerEntityRenderer(net.smartgo.smartcraft.entity.ModEntities.MILK_MISSILE.get(), MilkMissileRenderer::new);
        }
    }
}
