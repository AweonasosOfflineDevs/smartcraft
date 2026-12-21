package net.smartgo.smartcraft.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.EnumMap;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.smartgo.smartcraft.entity.Cuy;
import net.smartgo.smartcraft.entity.CuyBalance;

/**
 * The cuy. Geometry from textures/models/cuy_variantes (tools/convert-cuy.cjs); each variant is its own PNG there. All
 * motion is procedural: quick little steps, ears that flick, a sniffing head; sitting (flattened, legs tucked);
 * popcorn (hops with a twist and a kick of the back legs), rolling over, zoomies (ears back) and nibbling.
 */
public final class CuyRenderer extends MobRenderer<Cuy, CuyRenderer.Model> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath("smartcraft", "cuy"), "main");
    private static final EnumMap<Cuy.Variant, ResourceLocation> TEXTURES = new EnumMap<>(Cuy.Variant.class);
    static {
        for (Cuy.Variant v : Cuy.Variant.values())
            TEXTURES.put(v, ResourceLocation.fromNamespaceAndPath("smartcraft", "textures/models/cuy_variantes/cuy_" + v.id() + ".png"));
    }

    public CuyRenderer(EntityRendererProvider.Context context) { super(context, new Model(context.bakeLayer(LAYER)), .22F); }
    @Override public ResourceLocation getTextureLocation(Cuy cuy) { return TEXTURES.get(cuy.variant()); }

    /** The model is drawn at MODEL_SCALE (babies at half of that): a small animal. */
    @Override protected void scale(Cuy cuy, PoseStack pose, float partial) {
        float s = CuyBalance.MODEL_SCALE * (cuy.isBaby() ? .55F : 1);
        pose.scale(s, s, s);
    }

    static float smooth(float k) { k = Mth.clamp(k, 0, 1); return k * k * (3 - 2 * k); }

    @Override protected void setupRotations(Cuy cuy, PoseStack pose, float age, float yaw, float partial) {
        super.setupRotations(cuy, pose, age, yaw, partial);
        float t = cuy.actionTime(partial);
        switch (cuy.action()) {
            case POPCORN -> {
                // Twists in the air, a different way each hop.
                float hop = (t % 7) / 7, twist = Mth.sin(hop * Mth.PI) * (t < 7 ? 25 : -25);
                pose.translate(0, .2F, 0);
                pose.mulPose(Axis.YP.rotationDegrees(twist));
                pose.mulPose(Axis.ZP.rotationDegrees(twist * .4F));
                pose.translate(0, -.2F, 0);
            }
            case ROLL -> {
                // Rolls over sideways onto its back and back up.
                float k = smooth(t / Cuy.Action.ROLL.ticks);
                pose.translate(0, .12F, 0);
                pose.mulPose(Axis.ZP.rotationDegrees(360 * k));
                pose.translate(0, -.12F, 0);
            }
            default -> {}
        }
    }

    public static final class Model extends HierarchicalModel<Cuy> {
        private final ModelPart root, body, head, earR, earL, legFR, legFL, legBR, legBL;
        public Model(ModelPart part) {
            root = part;
            body = part.getChild("root").getChild("body");
            head = body.getChild("head");
            earR = head.getChild("ear_right"); earL = head.getChild("ear_left");
            legFR = body.getChild("leg_front_right"); legFL = body.getChild("leg_front_left");
            legBR = body.getChild("leg_back_right"); legBL = body.getChild("leg_back_left");
        }
        @Override public ModelPart root() { return root; }

        @Override public void setupAnim(Cuy cuy, float limbSwing, float limbAmount, float age, float headYaw, float headPitch) {
            root.getAllParts().forEach(ModelPart::resetPose);
            float partial = age - cuy.tickCount, t = cuy.actionTime(partial);
            Cuy.Action action = cuy.action();
            // Little legs, fast steps.
            float step = limbSwing * 1.9F, swing = Math.min(limbAmount, 1) * 1.1F;
            legFR.xRot = Mth.cos(step) * swing; legBL.xRot = Mth.cos(step) * swing;
            legFL.xRot = Mth.cos(step + Mth.PI) * swing; legBR.xRot = Mth.cos(step + Mth.PI) * swing;
            body.y += -Math.abs(Mth.sin(step)) * .4F * Math.min(limbAmount, 1); // a bob with each step
            // Looking around, sniffing, ears flicking now and then.
            head.yRot = headYaw * Mth.DEG_TO_RAD * .7F;
            head.xRot = headPitch * Mth.DEG_TO_RAD * .7F;
            head.y += Mth.sin(age * .9F) * .08F;
            float flick = Mth.sin(age * .23F + cuy.getId()) > .93F ? Mth.sin(age * 2.2F) * .35F : 0;
            earR.zRot += flick; earL.zRot -= flick * .6F;

            if (cuy.isInSittingPose()) {
                // Flattened on the ground, legs tucked, ears relaxed.
                body.y += 1.6F;
                legFR.xRot = legFL.xRot = -1.3F;
                legBR.xRot = legBL.xRot = 1.3F;
                earR.zRot += .25F; earL.zRot -= .25F;
                head.y += .3F;
            }
            switch (action) {
                case POPCORN -> {
                    // A kick of the back legs at each hop, ears up.
                    float kick = Mth.sin((t % 7) / 7 * Mth.PI);
                    legBR.xRot = legBL.xRot = 1.2F * kick;
                    legFR.xRot = legFL.xRot = -.6F * kick;
                    earR.zRot -= .3F * kick; earL.zRot += .3F * kick;
                }
                case ROLL -> {
                    float k = Mth.sin(smooth(t / Cuy.Action.ROLL.ticks) * Mth.PI);
                    legFR.xRot = legFL.xRot = -1.1F * k;
                    legBR.xRot = legBL.xRot = 1.1F * k;
                    legFR.zRot = legBR.zRot = .5F * k; legFL.zRot = legBL.zRot = -.5F * k;
                }
                case ZOOMIES -> {
                    // Ears flat back, head low.
                    earR.xRot += .6F; earL.xRot += .6F;
                    head.xRot += .2F;
                }
                case NIBBLE -> {
                    // Head down, chewing.
                    float k = Math.min(smooth(t / 4), 1 - smooth((t - Cuy.Action.NIBBLE.ticks + 4) / 4));
                    head.xRot = Mth.lerp(k, head.xRot, .55F + Mth.sin(age * 1.6F) * .12F);
                    head.yRot *= 1 - k;
                }
                default -> {}
            }
        }
    }
}
