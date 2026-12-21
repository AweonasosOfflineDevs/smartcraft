package net.smartgo.smartcraft.client;

import com.mojang.blaze3d.vertex.PoseStack;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidArmorModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.resources.ResourceLocation;
import net.smartgo.smartcraft.entity.Alanreyes;

/**
 * Alanreyes in disguise: drawn exactly like the player he copies (their skin and arm width, armour, held items and
 * name tag). Undisguised he is himself: the grumpy caterpillar with a cigarette (textures/models/Alan_Reyes.bbmodel,
 * converted by tools/convert-mob.cjs), animated procedurally.
 */
public final class AlanreyesRenderer extends HumanoidMobRenderer<Alanreyes, PlayerModel<Alanreyes>> {
    public static final net.minecraft.client.model.geom.ModelLayerLocation LAYER =
            new net.minecraft.client.model.geom.ModelLayerLocation(ResourceLocation.fromNamespaceAndPath("smartcraft", "alanreyes"), "main");
    private final PlayerModel<Alanreyes> wide, slim;
    private final Caterpillar own;

    public AlanreyesRenderer(EntityRendererProvider.Context context) {
        super(context, new PlayerModel<>(context.bakeLayer(ModelLayers.PLAYER), false), 0.5F);
        wide = model;
        slim = new PlayerModel<>(context.bakeLayer(ModelLayers.PLAYER_SLIM), true);
        own = new Caterpillar(context);
        addLayer(new HumanoidArmorLayer<>(this, new HumanoidArmorModel<>(context.bakeLayer(ModelLayers.PLAYER_INNER_ARMOR)),
                new HumanoidArmorModel<>(context.bakeLayer(ModelLayers.PLAYER_OUTER_ARMOR)), context.getModelManager()));
    }

    @Nullable private static PlayerInfo info(Alanreyes alan) {
        var connection = Minecraft.getInstance().getConnection();
        return connection == null ? null : alan.disguise().map(connection::getPlayerInfo).orElse(null);
    }

    @Override public void render(Alanreyes alan, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        shadowRadius = alan.thing() != null ? 0 : 0.5F; // a round shadow under a chest would give him away
        var thing = alan.thing();
        if (thing != null) { renderThing(alan, thing, pose, buffers, light); return; }
        if (alan.disguise().isEmpty()) { own.render(alan, yaw, partialTick, pose, buffers, light); return; }
        var info = info(alan);
        boolean thin = info != null ? "slim".equals(info.getModelName())
                : "slim".equals(DefaultPlayerSkin.getSkinModelName(alan.disguise().orElse(alan.getUUID())));
        model = thin ? slim : wide;
        // Posed like a player: crouching, holding what he holds, or both arms locked around someone he grabbed.
        model.crouching = alan.isCrouching();
        var arm = alan.heldId() >= 0 ? HOLD : HumanoidModel.ArmPose.EMPTY;
        model.rightArmPose = alan.heldId() < 0 && !alan.getMainHandItem().isEmpty() ? HumanoidModel.ArmPose.ITEM : arm;
        model.leftArmPose = alan.heldId() < 0 && !alan.getOffhandItem().isEmpty() ? HumanoidModel.ArmPose.ITEM : arm;
        // Eating: the hand with the food goes up to the mouth.
        if (alan.isUsingItem() && alan.getUseItem().isEdible()) {
            if (alan.getUsedItemHand() == net.minecraft.world.InteractionHand.MAIN_HAND) model.rightArmPose = EAT; else model.leftArmPose = EAT;
        }
        super.render(alan, yaw, partialTick, pose, buffers, light);
    }

    /** Piso 4: a chest, a barrel, a pot or a cauldron in the corridor, square to the walls. Nothing gives it away. */
    private static void renderThing(Alanreyes alan, net.minecraft.world.level.block.Block thing, PoseStack pose, MultiBufferSource buffers, int light) {
        var state = thing.defaultBlockState();
        if (thing == net.minecraft.world.level.block.Blocks.BARREL)
            state = state.setValue(net.minecraft.world.level.block.BarrelBlock.FACING, net.minecraft.core.Direction.UP);
        pose.pushPose();
        pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(180 - Math.round(alan.getYRot() / 90F) * 90F));
        pose.translate(-0.5, 0, -0.5);
        Minecraft.getInstance().getBlockRenderer().renderSingleBlock(state, pose, buffers, light, net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY);
        pose.popPose();
    }

    /** Players drop a little when they crouch. */
    @Override public net.minecraft.world.phys.Vec3 getRenderOffset(Alanreyes alan, float partialTick) {
        return alan.isCrouching() ? new net.minecraft.world.phys.Vec3(0, -0.125, 0) : super.getRenderOffset(alan, partialTick);
    }

    /** The grab from behind: both arms forward and in, around the player's chest. */
    private static final HumanoidModel.ArmPose HOLD = HumanoidModel.ArmPose.create("SMARTCRAFT_ALANREYES_HOLD", true, (model, entity, side) -> {
        var limb = side == net.minecraft.world.entity.HumanoidArm.RIGHT ? model.rightArm : model.leftArm;
        float out = side == net.minecraft.world.entity.HumanoidArm.RIGHT ? 1 : -1;
        float strain = entity instanceof Alanreyes a ? .05F * net.minecraft.util.Mth.sin(a.tickCount * 2.9F + out) : 0;
        limb.xRot = -1.25F + strain; limb.yRot = .45F * out; limb.zRot = 0;
    });

    /** Food to the mouth, bobbing with each bite. */
    private static final HumanoidModel.ArmPose EAT = HumanoidModel.ArmPose.create("SMARTCRAFT_ALANREYES_EAT", false, (model, entity, side) -> {
        var limb = side == net.minecraft.world.entity.HumanoidArm.RIGHT ? model.rightArm : model.leftArm;
        float out = side == net.minecraft.world.entity.HumanoidArm.RIGHT ? 1 : -1;
        float bite = .12F * Math.abs(net.minecraft.util.Mth.cos(entity.tickCount * 0.9F));
        limb.xRot = -1.35F + bite; limb.yRot = -.55F * out; limb.zRot = 0;
    });

    @Override public ResourceLocation getTextureLocation(Alanreyes alan) {
        var info = info(alan);
        return info != null ? info.getSkinLocation() : DefaultPlayerSkin.getDefaultSkin(alan.disguise().orElse(alan.getUUID()));
    }

    /** Alanreyes as himself; on Piso 3, when he attacks, with his stinger out. */
    private static final class Caterpillar extends net.minecraft.client.renderer.entity.MobRenderer<Alanreyes, CaterpillarModel> {
        private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath("smartcraft", "textures/mobs/alanreyes.png");
        Caterpillar(EntityRendererProvider.Context context) {
            super(context, new CaterpillarModel(context.bakeLayer(LAYER)), 0.5F);
            addLayer(new StingerLayer(this, context.bakeLayer(STINGER)));
        }
        @Override public ResourceLocation getTextureLocation(Alanreyes alan) { return TEXTURE; }
    }

    public static final net.minecraft.client.model.geom.ModelLayerLocation STINGER =
            new net.minecraft.client.model.geom.ModelLayerLocation(ResourceLocation.fromNamespaceAndPath("smartcraft", "alanreyes"), "stinger");
    /** The stinger: a thick amber base, a dark shaft and a black-green tip, pointing forward (-Z) from the mouth. */
    public static net.minecraft.client.model.geom.builders.LayerDefinition stinger() {
        var mesh = new net.minecraft.client.model.geom.builders.MeshDefinition();
        mesh.getRoot().addOrReplaceChild("stinger", net.minecraft.client.model.geom.builders.CubeListBuilder.create()
                .texOffs(0, 0).addBox(-1F, -1F, -3F, 2F, 2F, 3F)
                .texOffs(0, 8).addBox(-0.5F, -0.5F, -7F, 1F, 1F, 4F)
                .texOffs(0, 16).addBox(-0.5F, -0.5F, -9F, 1F, 1F, 2F, new net.minecraft.client.model.geom.builders.CubeDeformation(-0.2F)),
                net.minecraft.client.model.geom.PartPose.ZERO);
        return net.minecraft.client.model.geom.builders.LayerDefinition.create(mesh, 32, 32);
    }

    /** Drawn at his mouth while he leaps (half out) and while he is on someone's face (further out the closer he is to winning). */
    private static final class StingerLayer extends net.minecraft.client.renderer.entity.layers.RenderLayer<Alanreyes, CaterpillarModel> {
        private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath("smartcraft", "textures/mobs/alanreyes_stinger.png");
        private final net.minecraft.client.model.geom.ModelPart stinger;
        StingerLayer(net.minecraft.client.renderer.entity.RenderLayerParent<Alanreyes, CaterpillarModel> parent, net.minecraft.client.model.geom.ModelPart root) {
            super(parent);
            stinger = root.getChild("stinger");
        }
        @Override public void render(PoseStack pose, MultiBufferSource buffers, int light, Alanreyes alan, float swing, float amount,
                                     float partialTick, float age, float yaw, float pitch) {
            byte attack = alan.attack();
            if (attack != Alanreyes.LUNGING && attack != Alanreyes.STINGING) return;
            float out = attack == Alanreyes.LUNGING ? 0.45F
                    : 0.4F + 0.6F * net.minecraft.util.Mth.clamp((0.3F - alan.grip()) / 1.3F, 0, 1);
            pose.pushPose();
            getParentModel().toMouth(pose);
            // Twitching, as if it pushed against their lips.
            float twitch = attack == Alanreyes.STINGING ? 0.04F * net.minecraft.util.Mth.sin(age * 2.3F) : 0;
            pose.mulPose(com.mojang.math.Axis.YP.rotation(twitch));
            pose.scale(1, 1, out + twitch);
            stinger.render(pose, buffers.getBuffer(net.minecraft.client.renderer.RenderType.entityCutoutNoCull(TEXTURE)), light,
                    net.minecraft.client.renderer.entity.LivingEntityRenderer.getOverlayCoords(alan, 0));
            pose.popPose();
        }
    }

    /**
     * Upright caterpillar: the head looks, the six little legs paddle, the tail undulates, the brows frown. On Piso 3
     * when he attacks: rearing up, stretched out in the leap, and hunched over their face, legs clutching.
     */
    private static final class CaterpillarModel extends net.minecraft.client.model.HierarchicalModel<Alanreyes> {
        private final net.minecraft.client.model.geom.ModelPart mesh, root, base, body, mid, upper, neck, head, browR, browL;
        private final net.minecraft.client.model.geom.ModelPart[] legsR = new net.minecraft.client.model.geom.ModelPart[3],
                legsL = new net.minecraft.client.model.geom.ModelPart[3], tail = new net.minecraft.client.model.geom.ModelPart[4];
        CaterpillarModel(net.minecraft.client.model.geom.ModelPart mesh) {
            this.mesh = mesh;
            root = mesh.getChild("root");
            body = base = root.getChild("body_base");
            mid = body.getChild("body_mid"); upper = mid.getChild("body_upper"); neck = upper.getChild("neck"); head = neck.getChild("head");
            browR = head.getChild("brow_right"); browL = head.getChild("brow_left");
            legsR[0] = mid.getChild("leg_right_1"); legsL[0] = mid.getChild("leg_left_1");
            legsR[1] = upper.getChild("leg_right_2"); legsL[1] = upper.getChild("leg_left_2");
            legsR[2] = head.getChild("leg_right_3"); legsL[2] = head.getChild("leg_left_3");
            tail[0] = body.getChild("tail_1");
            for (int i = 1; i < 4; i++) tail[i] = tail[i - 1].getChild("tail_" + (i + 1));
        }
        @Override public net.minecraft.client.model.geom.ModelPart root() { return mesh; }
        /** Moves the pose to the middle of his mouth, facing forward. */
        void toMouth(PoseStack pose) {
            for (var part : new net.minecraft.client.model.geom.ModelPart[] {mesh, root, base, mid, upper, neck, head}) part.translateAndRotate(pose);
            pose.translate(0, -2 / 16F, -5.5F / 16F);
        }
        @Override public void setupAnim(Alanreyes alan, float swing, float amount, float age, float yaw, float pitch) {
            root().getAllParts().forEach(net.minecraft.client.model.geom.ModelPart::resetPose);
            float move = Math.min(amount, 1);
            head.yRot = net.minecraft.util.Mth.clamp(yaw, -50, 50) * net.minecraft.util.Mth.DEG_TO_RAD;
            head.xRot = net.minecraft.util.Mth.clamp(pitch, -30, 30) * net.minecraft.util.Mth.DEG_TO_RAD;
            // Crawling wave from the tail up; a lazy sway when still.
            for (int i = 0; i < 4; i++) tail[i].yRot = net.minecraft.util.Mth.sin(swing * 0.9F - i * 0.8F) * 0.35F * move
                    + net.minecraft.util.Mth.sin(age * 0.06F - i * 0.7F) * 0.08F;
            mid.zRot = net.minecraft.util.Mth.sin(swing * 0.9F) * 0.06F * move;
            upper.zRot = -net.minecraft.util.Mth.sin(swing * 0.9F - 0.8F) * 0.06F * move;
            upper.xRot = net.minecraft.util.Mth.sin(age * 0.05F) * 0.025F; // breathing slouch
            for (int i = 0; i < 3; i++) {
                float paddle = net.minecraft.util.Mth.sin(swing * 1.4F + i * 1.2F) * 0.6F * move + net.minecraft.util.Mth.sin(age * 0.1F + i) * 0.06F;
                legsR[i].xRot = paddle; legsL[i].xRot = -paddle;
            }
            // Always grumpy: the brows frown, more when he has a target.
            float frown = alan.isAggressive() ? 0.22F : 0.1F;
            byte attack = alan.attack();
            switch (attack) {
                case Alanreyes.REARING -> {
                    // Up and back, looking down at them, legs flailing.
                    mid.xRot = 0.15F; upper.xRot = 0.35F; head.xRot -= 0.45F;
                    for (int i = 0; i < 3; i++) {
                        float flail = net.minecraft.util.Mth.sin(age * 1.6F + i * 1.3F) * 0.5F;
                        legsR[i].xRot = -1.1F + flail; legsL[i].xRot = -1.1F - flail;
                    }
                    frown = 0.4F;
                }
                case Alanreyes.LUNGING -> {
                    // Stretched out forward, legs reaching, tail trailing straight.
                    mid.xRot = -0.55F; upper.xRot = -0.4F; head.xRot += 0.2F;
                    for (int i = 0; i < 3; i++) { legsR[i].xRot = -1.4F; legsL[i].xRot = -1.4F; legsR[i].zRot = -0.3F; legsL[i].zRot = 0.3F; }
                    for (int i = 0; i < 4; i++) tail[i].yRot *= 0.2F;
                    frown = 0.4F;
                }
                case Alanreyes.STINGING -> {
                    // Hunched over their face, shaking with the effort, legs clutching their head.
                    float shake = net.minecraft.util.Mth.sin(age * 2.7F) * 0.06F;
                    mid.xRot = -0.3F + shake; upper.xRot = -0.35F - shake; head.xRot = 0.25F + shake;
                    head.zRot = net.minecraft.util.Mth.sin(age * 1.9F) * 0.05F;
                    for (int i = 0; i < 3; i++) {
                        float grab = net.minecraft.util.Mth.sin(age * 2.2F + i) * 0.2F;
                        legsR[i].xRot = -1.5F + grab; legsL[i].xRot = -1.5F - grab; legsR[i].zRot = 0.35F; legsL[i].zRot = -0.35F;
                    }
                    frown = 0.45F;
                }
                default -> {}
            }
            browR.zRot = frown; browL.zRot = -frown;
        }
    }
}
