package net.smartgo.smartcraft.client.matias;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.ability.CharacterAbilities;
import net.smartgo.smartcraft.ability.matias.MatiasBalance;
import net.smartgo.smartcraft.client.ability.MatiasUltCinematic;
import net.smartgo.smartcraft.client.armor.MatiasArmorClient;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Third person, for everyone who sees him: while the ultimate lasts Matiasmanco holds the open Offlinepedia up in his
 * main hand, the arm half extended (upper arm forward, a soft elbow, forearm about level, the pages tilted to his face). A vanilla
 * arm is one rigid box, so the skin's arm and the coat's sleeve are hidden and drawn here cut in two at the elbow.
 * The book lies on that hand, so it follows walking, crouching, punches and any other animation that takes the arm.
 */
@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID, value = Dist.CLIENT)
public final class MatiasBookArm extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    /** Upper arm forward, elbow, and inwards (radians): the forearm ends 47 + 50 = 97° from hanging, about level. */
    private static final float UPPER = 47 * Mth.DEG_TO_RAD, ELBOW = 50 * Mth.DEG_TO_RAD, INWARDS = 0.3F;
    /** The elbow's height in the arm's own space (the coat's sleeve is also split here), in model pixels. */
    private static final float JOINT = 5;
    /** Both halves run this far (blocks) past the cut, so no line of skin shows through between them. */
    private static final float OVERLAP = 0.15F / 16;
    /** The book, and how much its far edge is lifted off the hand (degrees), so the pages still look at his face. */
    private static final float BOOK_SCALE = 0.6F, TILT = 28;
    private static final HumanoidModel.ArmPose HOLD = HumanoidModel.ArmPose.create("SMARTCRAFT_MATIAS_BOOK", false, (model, entity, arm) -> {
        if (arm == entity.getMainArm()) hold(model, entity);
    });

    /** Per arm (right, left), in the player render under way: drawn here cut at the elbow, how much it bends, and whether his skin's sleeve shows. */
    private static final boolean[] CUT = new boolean[2], SLEEVE = new boolean[2];
    private static final float[] BEND = new float[2];
    /** His hotbar slot while the item in his hand is not drawn (-1: untouched). */
    private static int slot = -1;

    private MatiasBookArm(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) { super(parent); }

    /** Before the other poses (LOW, LOWEST): a character ultimate he borrowed takes the arm over. */
    @SubscribeEvent
    public static void before(RenderPlayerEvent.Pre event) {
        var p = event.getEntity();
        if (p.isInvisible() || p.isSpectator() || MatiasBookHeld.state(p.getId(), event.getPartialTick()) == null) return;
        var model = event.getRenderer().getModel();
        if (p.getMainArm() == HumanoidArm.RIGHT) model.rightArmPose = HOLD; else model.leftArmPose = HOLD;
    }
    /** After the ultimate's aura (HIGH), which follows the bent arms. */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void after(RenderPlayerEvent.Post event) {
        for (int i = 0; i < 2; i++) { CUT[i] = false; BEND[i] = 0; }
        if (slot >= 0) { event.getEntity().getInventory().selected = slot; slot = -1; }
    }

    /** Runs inside the model's setupAnim, right before it is drawn: raises the arm and hides what is drawn bent. */
    public static void hold(HumanoidModel<?> model, LivingEntity entity) {
        float[] s = MatiasBookHeld.state(entity.getId(), Minecraft.getInstance().getFrameTime());
        if (s == null || !(entity instanceof Player p) || p.isInvisible() || !(model instanceof PlayerModel<?> skin)) return;
        // The book takes that hand: his item is not drawn in it (first person hides it too).
        if (slot < 0 && p.getInventory().selected >= 0) { slot = p.getInventory().selected; p.getInventory().selected = -1; }
        float raised = 1 - s[1];
        if (raised <= 0) return;
        boolean right = entity.getMainArm() == HumanoidArm.RIGHT;
        var arm = right ? skin.rightArm : skin.leftArm;
        // A little of the walking swing stays, so it does not look frozen.
        arm.xRot = Mth.lerp(raised, arm.xRot, -UPPER + arm.xRot * 0.12F);
        arm.yRot = Mth.lerp(raised, arm.yRot, right ? -INWARDS : INWARDS);
        arm.zRot = Mth.lerp(raised, arm.zRot, 0);
        arm.z -= raised;   // the shoulder reaches a little too
        BEND[index(entity.getMainArm())] = ELBOW * raised;
        cut(skin, p, entity.getMainArm());
    }
    /** From here to the end of this player's render the arm is hidden and drawn by this layer, bent. */
    public static void cut(PlayerModel<?> skin, Player p, HumanoidArm side) {
        int i = index(side);
        // Another armor's sleeve cannot be cut: the arm stays straight.
        if (CUT[i] || !p.getItemBySlot(EquipmentSlot.CHEST).isEmpty() && !coat(p)) return;
        var over = i == 0 ? skin.rightSleeve : skin.leftSleeve;
        CUT[i] = true;
        SLEEVE[i] = over.visible;
        (i == 0 ? skin.rightArm : skin.leftArm).visible = over.visible = false;
    }
    /** Turns an arm (and its elbow) from where it is towards another pose, by {@code weight}. */
    public static void blend(HumanoidModel<?> model, HumanoidArm side, Quaternionf to, float bend, float weight) {
        int i = index(side);
        var arm = i == 0 ? model.rightArm : model.leftArm;
        var m = new Matrix3f().rotation(new Quaternionf().rotationZYX(arm.zRot, arm.yRot, arm.xRot).slerp(to, weight));
        // Back to the angles a model part takes (Z, then Y, then X).
        arm.setRotation((float) Math.atan2(m.m12, m.m22), (float) Math.asin(Mth.clamp(-m.m02, -1, 1)), (float) Math.atan2(m.m01, m.m00));
        BEND[i] = Mth.lerp(weight, BEND[i], bend);
    }
    /** Moves {@code pose} from the model's space into the forearm's (y = 10/16 is the hand). */
    public static void toForearm(HumanoidModel<?> model, HumanoidArm side, PoseStack pose) {
        int i = index(side);
        (i == 0 ? model.rightArm : model.leftArm).translateAndRotate(pose);
        if (CUT[i]) turn(pose, BEND[i]);
    }
    private static void turn(PoseStack pose, float bend) {
        pose.translate(0, JOINT / 16, 0);
        pose.mulPose(Axis.XP.rotation(-bend));
        pose.translate(0, -JOINT / 16, 0);
    }
    private static int index(HumanoidArm arm) { return arm == HumanoidArm.RIGHT ? 0 : 1; }
    /** The coat's sleeve on this side is drawn here, bent, instead of with the rest of the coat. */
    public static boolean bends(HumanoidArm arm) { return CUT[index(arm)]; }
    private static boolean coat(Player p) { return CharacterAbilities.worn(p, EquipmentSlot.CHEST, MatiasBalance.CHARACTER); }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer p, float swing, float amount, float partial, float age, float headYaw, float headPitch) {
        if (p.isInvisible()) return;
        var model = getParentModel();
        for (HumanoidArm side : HumanoidArm.values()) {
            int i = index(side);
            if (!CUT[i]) continue;
            var arm = i == 0 ? model.rightArm : model.leftArm;
            int overlay = LivingEntityRenderer.getOverlayCoords(p, 0);
            var skin = model.renderType(p.getSkinTextureLocation());
            pose.pushPose();
            arm.translateAndRotate(pose);
            elbow(arm, BEND[i], pose, buffers.getBuffer(skin), light, overlay);
            if (SLEEVE[i]) elbow(i == 0 ? model.rightSleeve : model.leftSleeve, BEND[i], pose, buffers.getBuffer(skin), light, overlay);
            var cloth = coat(p) ? MatiasArmorClient.sleeve(side) : null;
            if (cloth != null) {
                elbow(cloth, BEND[i], pose, buffers.getBuffer(RenderType.armorCutoutNoCull(COAT)), light, OverlayTexture.NO_OVERLAY);
                if (p.getItemBySlot(EquipmentSlot.CHEST).hasFoil())
                    elbow(cloth, BEND[i], pose, buffers.getBuffer(RenderType.armorEntityGlint()), light, OverlayTexture.NO_OVERLAY);
            }
            pose.popPose();
        }
        MatiasUltCinematic.book(model, p, partial, pose, buffers, light);
        float[] s = MatiasBookHeld.state(p.getId(), partial);
        if (s == null) return;
        boolean right = p.getMainArm() == HumanoidArm.RIGHT;
        pose.pushPose();
        toForearm(model, p.getMainArm(), pose);
        float size = BOOK_SCALE * s[2];
        if (size > 0) {
            // On the palm (the side of the forearm that faces him), spine along the arm, pages up towards his face.
            pose.translate((right ? -1 : 1) / 16F, 10 / 16F, -4.2F / 16);
            pose.mulPose(Axis.XP.rotationDegrees(-TILT));
            pose.mulPose(Axis.YP.rotationDegrees(90));
            pose.scale(size, size, size);
            MatiasBookHeld.book(pose, buffers, light, s[0], p.tickCount + partial);
        }
        pose.popPose();
    }
    private static final ResourceLocation COAT = ResourceLocation.fromNamespaceAndPath(SmartCraft.MOD_ID, "textures/models/armor/matiasmanco_coat.png");

    // ---------------------------------------------------------------- the elbow
    /** Draws an arm part (its own place and rotation already in {@code pose}) cut at the elbow, the lower half turned. */
    private static void elbow(ModelPart part, float bend, PoseStack pose, VertexConsumer out, int light, int overlay) {
        // The part's faces in its own space.
        var at = part.storePose();
        boolean visible = part.visible;
        part.setPos(0, 0, 0); part.setRotation(0, 0, 0); part.visible = true;
        var faces = new Faces();
        part.render(new PoseStack(), faces, light, overlay);
        part.loadPose(at); part.visible = visible;

        // Both halves end on the plane halfway between them, so they meet without a gap and keep their texture.
        float joint = JOINT / 16, slope = (float) Math.tan(bend / 2);
        pose.pushPose();
        for (int i = 0; i + 3 < faces.list.size(); i += 4) emit(cut(faces.list.subList(i, i + 4), -1, slope, joint), pose.last(), out, light, overlay);
        turn(pose, bend);
        for (int i = 0; i + 3 < faces.list.size(); i += 4) emit(cut(faces.list.subList(i, i + 4), 1, slope, joint), pose.last(), out, light, overlay);
        pose.popPose();
    }
    /** The part of a face above (-1) or below (1) the joint's slanted plane. */
    private static List<Corner> cut(List<Corner> face, int side, float slope, float joint) {
        List<Corner> kept = new ArrayList<>(6);
        for (int i = 0; i < face.size(); i++) {
            Corner a = face.get(i), b = face.get((i + 1) % face.size());
            float da = side * (a.y - joint) + a.z * slope + OVERLAP, db = side * (b.y - joint) + b.z * slope + OVERLAP;
            if (da >= 0) kept.add(a);
            if (da >= 0 != db >= 0) kept.add(a.to(b, da / (da - db)));
        }
        return kept;
    }
    private static void emit(List<Corner> face, PoseStack.Pose pose, VertexConsumer out, int light, int overlay) {
        int last = face.size() - 1;
        for (int i = 1; i < last; i += 2) {
            corner(face.get(0), pose, out, light, overlay);
            corner(face.get(i), pose, out, light, overlay);
            corner(face.get(i + 1), pose, out, light, overlay);
            corner(face.get(Math.min(i + 2, last)), pose, out, light, overlay);
        }
    }
    private static void corner(Corner c, PoseStack.Pose pose, VertexConsumer out, int light, int overlay) {
        Matrix4f m = pose.pose();
        Matrix3f n = pose.normal();
        var v = m.transformPosition(new Vector3f(c.x, c.y, c.z));
        var normal = n.transform(new Vector3f(c.nx, c.ny, c.nz));
        out.vertex(v.x, v.y, v.z, 1, 1, 1, 1, c.u, c.v, overlay, light, normal.x, normal.y, normal.z);
    }
    private record Corner(float x, float y, float z, float u, float v, float nx, float ny, float nz) {
        Corner to(Corner o, float k) {
            return new Corner(Mth.lerp(k, x, o.x), Mth.lerp(k, y, o.y), Mth.lerp(k, z, o.z), Mth.lerp(k, u, o.u), Mth.lerp(k, v, o.v), nx, ny, nz);
        }
    }
    /** Collects the corners a model part draws. */
    private static final class Faces implements VertexConsumer {
        final List<Corner> list = new ArrayList<>();
        private float x, y, z, u, v, nx, ny, nz;
        @Override public VertexConsumer vertex(double x, double y, double z) { this.x = (float) x; this.y = (float) y; this.z = (float) z; return this; }
        @Override public VertexConsumer uv(float u, float v) { this.u = u; this.v = v; return this; }
        @Override public VertexConsumer normal(float x, float y, float z) { nx = x; ny = y; nz = z; return this; }
        @Override public void endVertex() { list.add(new Corner(x, y, z, u, v, nx, ny, nz)); }
        @Override public VertexConsumer color(int r, int g, int b, int a) { return this; }
        @Override public VertexConsumer overlayCoords(int u, int v) { return this; }
        @Override public VertexConsumer uv2(int u, int v) { return this; }
        @Override public void defaultColor(int r, int g, int b, int a) {}
        @Override public void unsetDefaultColor() {}
    }

    @Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class MatiasBookArmRegistration {
        @SubscribeEvent public static void layers(EntityRenderersEvent.AddLayers event) {
            for (String skin : event.getSkins())
                if (event.getPlayerSkin(skin) instanceof PlayerRenderer renderer) renderer.addLayer(new MatiasBookArm(renderer));
        }
    }
}
