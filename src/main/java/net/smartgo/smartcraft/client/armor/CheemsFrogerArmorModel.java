package net.smartgo.smartcraft.client.armor;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.entity.*;
import net.minecraftforge.client.ForgeHooksClient;

/** A separate model per equipment slot; no player hair, face or body is added. */
public final class CheemsFrogerArmorModel extends HumanoidModel<LivingEntity> {
    private final EquipmentSlot slot;
    // Supplied boots are narrower than the supplied inflated leggings (3.96 vs 4.5 units).
    // Fit only their rendered X/Z shell around that inner layer; preserve authored UVs and inflate.
    private static final float BOOT_SHELL_FIT=1.16F;
    private static final float HAT_DROP=0F; // the reshaped hat already sits with the head inside its band
    private static final float SLEEVE_LIFT=2F;
    public CheemsFrogerArmorModel(ModelPart root,EquipmentSlot slot){super(root);this.slot=slot;}
    public void prepare(HumanoidModel<?> original) {
        ForgeHooksClient.copyModelProperties(original,this);
        setAllVisible(false);
        switch(slot) {
            case HEAD -> {
                head.visible=true;
                // Seat the hat around the upper head without moving the player's head/pivot.
                ModelPart imported=head.getChild("imported");
                imported.y=imported.getInitialPose().y+HAT_DROP;
            }
            case CHEST -> {
                body.visible=rightArm.visible=leftArm.visible=true;
                // The updated robe and its hem are entirely attached to body, not to the legs.
                // Authored sleeves end at BB Y=22; the actual arm shoulder is BB Y=24.
                for(ModelPart arm:new ModelPart[]{rightArm,leftArm}) {
                    ModelPart imported=arm.getChild("imported");
                    imported.y=imported.getInitialPose().y-SLEEVE_LIFT;
                }
            }
            case LEGS -> body.visible=rightLeg.visible=leftLeg.visible=true;
            case FEET -> rightLeg.visible=leftLeg.visible=true;
            default -> { }
        }
        if(slot==EquipmentSlot.FEET) {
            for(ModelPart leg:new ModelPart[]{rightLeg,leftLeg}) {
                ModelPart imported=leg.getChild("imported");imported.xScale=BOOT_SHELL_FIT;imported.zScale=BOOT_SHELL_FIT;
            }
        }
    }
}
