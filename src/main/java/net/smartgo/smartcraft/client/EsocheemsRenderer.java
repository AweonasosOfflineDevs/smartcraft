package net.smartgo.smartcraft.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.smartgo.smartcraft.entity.Esocheems;

/** Hamster. Model converted from textures/models/esocheems.bbmodel; animations are procedural. */
public final class EsocheemsRenderer extends MobRenderer<Esocheems, EsocheemsRenderer.Model> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(
            ResourceLocation.fromNamespaceAndPath("smartcraft", "esocheems"), "main");
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath("smartcraft", "textures/mobs/esocheems.png");
    /** The Blockbench model is 19 px to the ear tips; this makes it about one block tall. */
    private static final float SCALE = 0.85F * 1.25F;   // 25 % bigger than the first version

    public EsocheemsRenderer(EntityRendererProvider.Context context) {
        super(context, new Model(context.bakeLayer(LAYER)), 0.44F);
        addLayer(new HeldLayer(this, context.getItemInHandRenderer()));
    }

    /** The item it is eating, held between both paws; it shrinks into the mouth just before it is swallowed. */
    private static final class HeldLayer extends net.minecraft.client.renderer.entity.layers.RenderLayer<Esocheems, Model> {
        private final net.minecraft.client.renderer.ItemInHandRenderer items;
        HeldLayer(net.minecraft.client.renderer.entity.RenderLayerParent<Esocheems, Model> parent, net.minecraft.client.renderer.ItemInHandRenderer items) {
            super(parent); this.items = items;
        }
        @Override public void render(PoseStack pose, net.minecraft.client.renderer.MultiBufferSource buffers, int light, Esocheems entity,
                                     float swing, float amount, float partial, float age, float yaw, float pitch) {
            var stack = entity.held();
            if (stack.isEmpty()) return;
            float ticks = entity.stuffProgress(partial) * Esocheems.STUFF_TICKS;
            float size = Mth.clamp((Esocheems.SWALLOW_TICK - ticks) / 12F, 0, 1);
            if (size <= 0) return;
            var model = getParentModel();
            pose.pushPose();
            model.mesh.translateAndRotate(pose); model.base.translateAndRotate(pose);
            model.body.translateAndRotate(pose); model.armRight.translateAndRotate(pose);
            // From the right paw to the middle between both paws, just in front of them.
            pose.translate(-4 / 16F, 1.5F / 16F, -3 / 16F);
            pose.mulPose(Axis.XP.rotationDegrees(180));
            float scale = 0.42F * size;
            pose.scale(scale, scale, scale);
            items.renderItem(entity, stack, net.minecraft.world.item.ItemDisplayContext.FIXED, false, pose, buffers, light);
            pose.popPose();
        }
    }

    public static LayerDefinition createBodyLayer() {
        var mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        PartDefinition p_root = root.addOrReplaceChild("root", CubeListBuilder.create(),
                PartPose.offset(0F, 24F, 0F));
        PartDefinition p_body = p_root.addOrReplaceChild("body", CubeListBuilder.create()
                .texOffs(29, 15).addBox(-4.5F, 3F, -3F, 9F, 2F, 7F) /* fur_rump */
                .texOffs(44, 0).addBox(-5F, 0F, -4F, 10F, 3F, 9F) /* fur_lower */
                .texOffs(0, 0).addBox(-5.6F, -4F, -4F, 11F, 4F, 9F) /* fur_middle */
                .texOffs(84, 0).addBox(-5F, -6F, -4F, 10F, 2F, 8F) /* fur_shoulders */
                .texOffs(61, 14).addBox(-4F, -7F, -4F, 8F, 1F, 8F, new CubeDeformation(0.05F)) /* fur_neck */
                .texOffs(102, 35).addBox(-3F, 2F, -4F, 6F, 2F, 1F, new CubeDeformation(0.03F)) /* cream_belly_low */
                .texOffs(0, 27).addBox(-4F, -3F, -5F, 8F, 5F, 1F) /* cream_belly_center */
                .texOffs(86, 27).addBox(-3F, -6F, -5F, 6F, 3F, 1F) /* cream_chest */,
                PartPose.offset(0F, -6F, 1F));
        PartDefinition p_head = p_body.addOrReplaceChild("head", CubeListBuilder.create()
                .texOffs(-1, 14).addBox(-4F, -4F, -3F, 8F, 4F, 7F) /* fur_skull */
                .texOffs(20, 27).addBox(-3F, -5F, -2F, 6F, 1F, 4F) /* fur_crown */
                .texOffs(0, 41).addBox(-4F, -4F, -4F, 8F, 2F, 1F) /* fur_forehead */
                .texOffs(101, 27).addBox(-2.5F, -0.4F, -5F, 5F, 2F, 2F, new CubeDeformation(0.05F)) /* cream_chin */
                .texOffs(20, 41).addBox(-2F, -0.2F, -5.9F, 4F, 1F, 2F) /* mouth_smile */
                .texOffs(0, 35).addBox(-3F, -2F, -6F, 6F, 2F, 2F) /* cream_muzzle */
                .texOffs(31, 36).addBox(-3.5F, -4F, -4.65F, 2F, 2F, 1F, new CubeDeformation(0.05F)) /* eye_white_left */
                .texOffs(64, 41).addBox(-2.5F, -4F, -5.15F, 1F, 2F, 1F) /* pupil_black_left */
                .texOffs(122, 41).addBox(-2.5F, -4F, -5.55F, 1F, 1F, 1F, new CubeDeformation(-0.3F)) /* eye_glint_left */
                .texOffs(73, 36).addBox(1.6F, -4F, -4.65F, 2F, 2F, 1F, new CubeDeformation(0.05F)) /* eye_white_right */
                .texOffs(98, 41).addBox(1.6F, -4F, -5.25F, 1F, 2F, 1F) /* pupil_black_right */
                .texOffs(0, 46).addBox(1.6F, -4F, -5.65F, 1F, 1F, 1F, new CubeDeformation(-0.3F)) /* eye_glint_right */,
                PartPose.offset(0F, -6F, -1F));
        PartDefinition p_ear_left = p_head.addOrReplaceChild("ear_left", CubeListBuilder.create()
                .texOffs(42, 27).addBox(-1F, -3F, -1F, 2F, 3F, 2F) /* ear_dark_left */
                .texOffs(70, 41).addBox(0F, -2F, -1.1F, 1F, 1F, 2F, new CubeDeformation(0.05F)) /* ear_inner_left */,
                PartPose.offset(-4F, -4F, 1F));
        PartDefinition p_ear_right = p_head.addOrReplaceChild("ear_right", CubeListBuilder.create()
                .texOffs(64, 27).addBox(-1F, -3F, -1F, 2F, 3F, 2F) /* ear_dark_right */
                .texOffs(104, 41).addBox(-1F, -2F, -1.1F, 1F, 1F, 2F, new CubeDeformation(0.05F)) /* ear_inner_right */,
                PartPose.offset(4F, -4F, 1F));
        PartDefinition p_cheek_left = p_head.addOrReplaceChild("cheek_left", CubeListBuilder.create()
                .texOffs(94, 15).addBox(-2F, -1.5F, -2.5F, 2F, 3F, 5F, new CubeDeformation(0.05F)) /* fur_cheek_left */
                .texOffs(18, 35).addBox(-1F, -1.5F, -3.5F, 2F, 2F, 2F, new CubeDeformation(0.1F)) /* cream_cheek_left */
                .texOffs(54, 41).addBox(-1F, 0.5F, -2.5F, 2F, 1F, 2F, new CubeDeformation(0.15F)) /* cream_cheek_lower_left */,
                PartPose.offset(-3F, -0.5F, -1.5F));
        PartDefinition p_cheek_right = p_head.addOrReplaceChild("cheek_right", CubeListBuilder.create()
                .texOffs(110, 15).addBox(0F, -1.5F, -2.5F, 2F, 3F, 5F, new CubeDeformation(0.05F)) /* fur_cheek_right */
                .texOffs(61, 35).addBox(-1F, -1.5F, -3.5F, 2F, 2F, 2F, new CubeDeformation(0.1F)) /* cream_cheek_right */
                .texOffs(88, 41).addBox(-1F, 0.5F, -2.5F, 2F, 1F, 2F, new CubeDeformation(0.15F)) /* cream_cheek_lower_right */,
                PartPose.offset(3F, -0.5F, -1.5F));
        PartDefinition p_nose = p_head.addOrReplaceChild("nose", CubeListBuilder.create()
                .texOffs(44, 41).addBox(-1F, -0.5F, -2F, 2F, 1F, 2F, new CubeDeformation(0.05F)) /* nose_dark */
                .texOffs(34, 41).addBox(-1F, -1.5F, 0F, 2F, 1F, 2F, new CubeDeformation(0.1F)) /* nose_bridge */,
                PartPose.offset(0F, -1.5F, -5F));
        PartDefinition p_arm_right = p_body.addOrReplaceChild("arm_right", CubeListBuilder.create()
                .texOffs(82, 35).addBox(-0.1F, -1F, -1F, 2F, 2F, 2F, new CubeDeformation(0.05F)) /* fur_arm_right */
                .texOffs(112, 41).addBox(-1F, 0F, -2F, 2F, 1F, 2F, new CubeDeformation(0.1F)) /* cream_wrist_right */
                .texOffs(92, 35).addBox(-2F, 0F, -3F, 2F, 2F, 2F) /* paw_brown_right */,
                PartPose.offset(4F, -3F, -4F));
        PartDefinition p_arm_left = p_body.addOrReplaceChild("arm_left", CubeListBuilder.create()
                .texOffs(40, 35).addBox(-1.7F, -1F, -1F, 2F, 2F, 2F, new CubeDeformation(0.05F)) /* fur_arm_left */
                .texOffs(78, 41).addBox(-1F, 0F, -2F, 2F, 1F, 2F, new CubeDeformation(0.1F)) /* cream_wrist_left */
                .texOffs(50, 35).addBox(0F, 0F, -3F, 2F, 2F, 2F) /* paw_brown_left */,
                PartPose.offset(-4F, -3F, -4F));
        PartDefinition p_foot_right = p_root.addOrReplaceChild("foot_right", CubeListBuilder.create()
                .texOffs(74, 27).addBox(-1F, -1F, -3F, 2F, 2F, 3F, new CubeDeformation(0.05F)) /* foot_brown_right */,
                PartPose.offset(3F, -1F, 0F));
        PartDefinition p_foot_left = p_root.addOrReplaceChild("foot_left", CubeListBuilder.create()
                .texOffs(52, 27).addBox(-1F, -1F, -3F, 2F, 2F, 3F, new CubeDeformation(0.05F)) /* foot_brown_left */,
                PartPose.offset(-3F, -1F, 0F));
        return LayerDefinition.create(mesh, 128, 128);
    }

    @Override public ResourceLocation getTextureLocation(Esocheems entity) { return TEXTURE; }
    @Override protected void scale(Esocheems entity, PoseStack pose, float partialTick) { pose.scale(SCALE, SCALE, SCALE); }

    @Override protected void setupRotations(Esocheems entity, PoseStack pose, float age, float yaw, float partialTick) {
        super.setupRotations(entity, pose, age, yaw, partialTick);
        if (entity.hurtTime > 0) {
            // Comic reaction: a startled hop with a full spin in the air.
            float hit = 1 - (entity.hurtTime - partialTick) / 10F;
            pose.translate(0, Mth.sin(hit * Mth.PI) * 0.45F, 0);
            pose.mulPose(Axis.YP.rotationDegrees(EsocristianRenderer.smooth(hit) * 360));
        }
    }

    static final class Model extends HierarchicalModel<Esocheems> {
        private final ModelPart mesh, base, body, head, earLeft, earRight, cheekLeft, cheekRight, nose,
                armLeft, armRight, footLeft, footRight;

        Model(ModelPart mesh) {
            this.mesh = mesh;
            base = mesh.getChild("root");
            body = base.getChild("body");
            head = body.getChild("head");
            earLeft = head.getChild("ear_left");
            earRight = head.getChild("ear_right");
            cheekLeft = head.getChild("cheek_left");
            cheekRight = head.getChild("cheek_right");
            nose = head.getChild("nose");
            armLeft = body.getChild("arm_left");
            armRight = body.getChild("arm_right");
            footLeft = base.getChild("foot_left");
            footRight = base.getChild("foot_right");
        }

        @Override public ModelPart root() { return mesh; }

        @Override public void setupAnim(Esocheems entity, float swing, float amount, float age, float yaw, float pitch) {
            mesh.getAllParts().forEach(part -> { part.resetPose(); part.xScale = part.yScale = part.zScale = 1; });
            float partial = Mth.clamp(age - entity.tickCount, 0, 1);
            float speed = Math.min(amount, 1);
            float run = EsocristianRenderer.smooth((speed - 0.4F) / 0.35F);   // panic scurry
            float walk = speed * (1 - run);
            // Short legs: many quick steps per block.
            float phase = swing * 1.25F;
            float step = Mth.cos(phase);
            float idle = 1 - EsocristianRenderer.smooth(speed / 0.12F);

            head.yRot = yaw * Mth.DEG_TO_RAD;
            head.xRot = pitch * Mth.DEG_TO_RAD * 0.7F;

            // Idle: breathing belly, sniffing nose, perked ears that swivel now and then.
            float breathe = Mth.sin(age * 0.18F);
            body.xScale = body.zScale = 1 + breathe * 0.025F * idle;
            float sniff = sniffing(age + entity.getId() * 7);
            nose.y += sniff * 0.35F;
            nose.xRot = sniff * 0.15F;
            float swivel = Mth.sin(age * 0.05F + entity.getId());
            earLeft.zRot = -0.1F + swivel * 0.12F * idle;
            earRight.zRot = 0.1F + swivel * 0.12F * idle;
            head.zRot = Mth.sin(age * 0.04F) * 0.1F * idle;

            // Walk: a round little waddle, rocking side to side with tiny hops.
            footRight.xRot = step * 1.1F * (walk + run);
            footLeft.xRot = -step * 1.1F * (walk + run);
            footRight.y -= Math.max(0, Mth.sin(phase)) * 1.2F * (walk + run);
            footLeft.y -= Math.max(0, -Mth.sin(phase)) * 1.2F * (walk + run);
            body.zRot += Mth.sin(phase) * 0.2F * walk;
            body.yRot += step * 0.08F * walk;
            base.y -= Math.abs(Mth.sin(phase)) * 0.9F * walk;
            head.zRot -= Mth.sin(phase) * 0.12F * walk;
            armRight.xRot = -step * 0.5F * walk;
            armLeft.xRot = step * 0.5F * walk;
            earLeft.zRot -= Math.abs(Mth.sin(phase)) * 0.2F * walk;
            earRight.zRot += Math.abs(Mth.sin(phase)) * 0.2F * walk;

            // Run: low and fast, bouncing, ears flat, paws pumping, cheeks jiggling.
            body.xRot += 0.4F * run;
            head.xRot -= 0.3F * run;
            base.y -= Math.abs(Mth.sin(phase)) * 2.0F * run;
            earLeft.xRot -= 0.7F * run;
            earRight.xRot -= 0.7F * run;
            armRight.xRot += Mth.sin(phase * 2) * 0.9F * run - 0.4F * run;
            armLeft.xRot += -Mth.sin(phase * 2) * 0.9F * run - 0.4F * run;
            float jiggle = 1 + Math.abs(Mth.sin(phase)) * 0.12F * run;
            cheekLeft.xScale = cheekRight.xScale = jiggle;

            // Nibble (ambient): paws to the mouth, fast chewing nods, cheeks puff a bit.
            float nibble = entity.nibbleProgress(partial);
            float stuff = entity.stuffProgress(partial);
            if (nibble > 0 || stuff > 0) {
                float blend = nibble > 0 ? Mth.sin(nibble * Mth.PI) : EsocristianRenderer.edge(stuff * Esocheems.STUFF_TICKS, Esocheems.STUFF_TICKS);
                float chew = Mth.sin(age * 2.2F);
                armRight.xRot = Mth.lerp(blend, armRight.xRot, -1.25F + chew * 0.08F);
                armLeft.xRot = Mth.lerp(blend, armLeft.xRot, -1.25F - chew * 0.08F);
                armRight.zRot = Mth.lerp(blend, armRight.zRot, 0.35F);
                armLeft.zRot = Mth.lerp(blend, armLeft.zRot, -0.35F);
                head.xRot = Mth.lerp(blend, head.xRot, 0.18F + chew * 0.07F);
                nose.y += chew * 0.25F * blend;
                // A feast (fed by hand) stuffs the cheeks absurdly; a nibble only a little.
                float puff = 1 + blend * (stuff > 0 ? 0.55F + 0.45F * EsocristianRenderer.smooth(stuff * 3) : 0.25F);
                cheekLeft.xScale = cheekRight.xScale = Math.max(cheekLeft.xScale, puff);
                cheekLeft.yScale = cheekRight.yScale = 1 + (puff - 1) * 0.6F;
                cheekLeft.zScale = cheekRight.zScale = 1 + (puff - 1) * 0.4F;
                body.zRot += Mth.sin(age * 0.3F) * 0.05F * blend;
            }

            // Hit reaction: squash and stretch, everything flails (the renderer adds the hop and spin).
            if (entity.hurtTime > 0) {
                float hit = (entity.hurtTime - partial) / 10F;
                float wobble = Mth.sin(hit * Mth.PI * 3);
                body.yScale = 1 + wobble * 0.18F * hit;
                body.xScale = body.zScale = 1 - wobble * 0.1F * hit;
                armRight.zRot -= 1.4F * hit;
                armLeft.zRot += 1.4F * hit;
                armRight.xRot -= 1.0F * hit;
                armLeft.xRot -= 1.0F * hit;
                earLeft.zRot += 0.8F * hit;
                earRight.zRot -= 0.8F * hit;
                footRight.xRot -= 0.9F * hit;
                footLeft.xRot += 0.9F * hit;
            }
        }

        /** Bursts of quick sniffs a few times a minute. */
        private static float sniffing(float age) {
            float cycle = age % 70;
            return cycle < 16 ? Mth.sin(cycle * 1.9F) : 0;
        }
    }
}
