package net.smartgo.smartcraft.client.armor;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.ForgeHooksClient;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;

/**
 * The Gorra de DavidSleepo on a player's head: the cap cubes of DavidSleepo's own model (crown, band, brim, top and
 * button, same UVs, see DavidSleepoGeometry cube3/4/5/9/10) on his texture. His skull sits 0.5 px further back than a
 * player's head, so the cap moves forward by that much.
 */
public final class GorraSleepoClient implements IClientItemExtensions {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath(SmartCraft.MOD_ID, "gorra_sleepo"), "armor");
    private static HumanoidModel<LivingEntity> model;

    @Override public HumanoidModel<?> getHumanoidArmorModel(LivingEntity wearer, ItemStack stack, EquipmentSlot slot, HumanoidModel<?> original) {
        if (slot != EquipmentSlot.HEAD) return original;
        if (model == null) model = new HumanoidModel<>(Minecraft.getInstance().getEntityModels().bakeLayer(LAYER));
        ForgeHooksClient.copyModelProperties(original, model);
        model.setAllVisible(false);
        model.head.visible = true;
        return model;
    }
    @Override public Model getGenericArmorModel(LivingEntity wearer, ItemStack stack, EquipmentSlot slot, HumanoidModel<?> original) {
        return getHumanoidArmorModel(wearer, stack, slot, original);
    }

    public static LayerDefinition cap() {
        MeshDefinition mesh = new MeshDefinition();
        var root = mesh.getRoot();
        for (String part : new String[]{"hat", "body", "right_arm", "left_arm", "right_leg", "left_leg"})
            root.addOrReplaceChild(part, CubeListBuilder.create(), PartPose.ZERO);
        var head = root.addOrReplaceChild("head", CubeListBuilder.create(), PartPose.ZERO);
        var cap = head.addOrReplaceChild("cap", CubeListBuilder.create(), PartPose.offset(0, 0, .5F));
        cap.addOrReplaceChild("crown", CubeListBuilder.create().texOffs(0, 16).addBox(-4.5F, -9F, -5F, 9F, 2.5F, 9F), PartPose.ZERO);
        cap.addOrReplaceChild("brim", CubeListBuilder.create().texOffs(0, 63).addBox(-4.5F, -7.5F, -8F, 9F, 1F, 3.4F, new CubeDeformation(-.1F)), PartPose.ZERO);
        cap.addOrReplaceChild("button", CubeListBuilder.create().texOffs(23, 68).addBox(-.5F, -9.8F, -1F, 1F, 1F, 1F, new CubeDeformation(-.2F)), PartPose.ZERO);
        cap.addOrReplaceChild("band", CubeListBuilder.create().texOffs(0, 72).addBox(-4.5F, -7.5F, -5F, 9F, 1F, 9F, new CubeDeformation(.12F)), PartPose.ZERO);
        cap.addOrReplaceChild("top", CubeListBuilder.create().texOffs(0, 83).addBox(-4F, -10F, -4.5F, 8F, 1F, 8F, new CubeDeformation(-.2F)), PartPose.ZERO);
        return LayerDefinition.create(mesh, 64, 128);
    }

    // Unique simple name (Forge listener classes are named after it).
    @Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class GorraSleepoRegistration {
        @SubscribeEvent public static void layers(EntityRenderersEvent.RegisterLayerDefinitions event) {
            event.registerLayerDefinition(LAYER, GorraSleepoClient::cap);
        }
        @SubscribeEvent public static void reload(RegisterClientReloadListenersEvent event) {
            event.registerReloadListener((ResourceManagerReloadListener)resources -> Minecraft.getInstance().execute(() -> model = null));
        }
    }
}
