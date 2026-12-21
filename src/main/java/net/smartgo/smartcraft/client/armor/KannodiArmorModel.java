package net.smartgo.smartcraft.client.armor;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.*;
import net.minecraftforge.client.ForgeHooksClient;

/**
 * Kannodi armor, one model per slot (geometry from {@link KannodiArmorGeometry}). Limb poses are copied from the
 * player model every frame (so the Lactoblast crouch/release pose drives the armor too); on top of that the suit
 * plays its own part of the animation: the jacket fronts swing open like doors, then the shirt rips open,
 * and both keep flapping in the blast while the beams fire.
 */
public final class KannodiArmorModel extends HumanoidModel<LivingEntity> {
    /** Max opening angles (radians) of the doors, hinged at their outer edges. */
    private static final float JACKET_OPEN = 1.45F, SHIRT_OPEN = 1.1F;
    /** The authored shirt sits under the skin's outer layer (z -2.1 vs -2.25): pull it out to stay visible. */
    private static final float SHIRT_OUT = .3F;
    /**
     * Pixels the helmet sits lower than authored. 1.6 (not 1.5) keeps the underside of skull_top off the plane of the
     * skin's hat layer (y 32.5) so they do not z-fight.
     */
    private static final float HELMET_DROP = 1.6F;
    private final EquipmentSlot slot;
    private final ModelPart jacketRight, jacketLeft, shirtRight, shirtLeft, shirtRightGroup, shirtLeftGroup;

    public KannodiArmorModel(ModelPart root, EquipmentSlot slot) {
        super(root); this.slot = slot;
        if (slot == EquipmentSlot.CHEST) {
            ModelPart suit = body.getChild("imported");
            jacketRight = suit.getChild("jacket_right").getChild("jacket_front_right");
            jacketLeft = suit.getChild("jacket_left").getChild("jacket_front_left");
            shirtRightGroup = suit.getChild("shirt_right"); shirtLeftGroup = suit.getChild("shirt_left");
            shirtRight = shirtRightGroup.getChild("shirt_panel_right"); shirtLeft = shirtLeftGroup.getChild("shirt_panel_left");
        } else jacketRight = jacketLeft = shirtRight = shirtLeft = shirtRightGroup = shirtLeftGroup = null;
    }

    public void prepare(HumanoidModel<?> original, LivingEntity wearer, KannodiRig.Pose pose) {
        ForgeHooksClient.copyModelProperties(original, this);
        setAllVisible(false);
        switch (slot) {
            case HEAD -> {
                head.visible = true;
                // Seat the helmet lower on the head (pivot untouched, so it still turns with the head).
                ModelPart helmet = head.getChild("imported");
                helmet.y = helmet.getInitialPose().y + HELMET_DROP;
            }
            case CHEST -> { body.visible = rightArm.visible = leftArm.visible = true; animateSuit(wearer, pose); }
            case LEGS -> body.visible = rightLeg.visible = leftLeg.visible = true;
            case FEET -> rightLeg.visible = leftLeg.visible = true;
            default -> { }
        }
    }

    private void animateSuit(LivingEntity wearer, KannodiRig.Pose pose) {
        shirtRightGroup.z = shirtRightGroup.getInitialPose().z - SHIRT_OUT;
        shirtLeftGroup.z = shirtLeftGroup.getInitialPose().z - SHIRT_OUT;
        float time = wearer.tickCount + net.minecraft.client.Minecraft.getInstance().getFrameTime();
        // Flapping in the blast while firing (and a nervous flutter while charging).
        float flap = pose.channel() * (.14F * Mth.sin(time * 1.9F) + .06F * Mth.sin(time * 5.3F))
                + pose.crouch() * pose.emitterCharge() * .03F * Mth.sin(time * 9F);
        float jacket = pose.jacketOpen() * JACKET_OPEN, shirt = pose.shirtOpen() * SHIRT_OPEN;
        // Hinge on the outer edge: +Y swings the right door's inner edge forward, -Y the left one.
        jacketRight.yRot = jacket + flap * pose.jacketOpen();
        jacketLeft.yRot = -jacket - flap * pose.jacketOpen() * .9F;
        shirtRight.yRot = shirt + flap * pose.shirtOpen() * .7F;
        shirtLeft.yRot = -shirt - flap * pose.shirtOpen() * .8F;
    }
}
