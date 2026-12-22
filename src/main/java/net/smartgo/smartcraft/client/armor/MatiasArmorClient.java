package net.smartgo.smartcraft.client.armor;

import java.util.EnumMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.ForgeHooksClient;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.client.matias.MatiasBookArm;

/** Matiasmanco's Blockbench armor (geometry from {@link MatiasArmorGeometry}): one baked model per slot, posed like the player. */
public final class MatiasArmorClient {
    private static final Map<EquipmentSlot, Model> CACHE = new EnumMap<>(EquipmentSlot.class);
    private static ModelLayerLocation layer(String name) {
        return new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath(SmartCraft.MOD_ID, "matiasmanco_" + name), "armor");
    }
    public static final ModelLayerLocation HEAD = layer("head"), COAT = layer("coat"), PANTS = layer("pants"), BOOTS = layer("boots");
    private MatiasArmorClient() {}

    /** Texture file suffix per slot (textures/models/armor/matiasmanco_*.png, extracted from the .bbmodel files). */
    public static String texture(EquipmentSlot slot) {
        return switch (slot) { case HEAD -> "head"; case CHEST -> "coat"; case LEGS -> "pants"; case FEET -> "boots"; default -> throw new IllegalArgumentException(slot.name()); };
    }
    static HumanoidModel<?> armorModel(EquipmentSlot slot, HumanoidModel<?> original) {
        Model model = CACHE.computeIfAbsent(slot, key -> new Model(Minecraft.getInstance().getEntityModels().bakeLayer(
                switch (key) { case HEAD -> HEAD; case CHEST -> COAT; case LEGS -> PANTS; case FEET -> BOOTS; default -> throw new IllegalArgumentException(key.name()); }), key));
        model.prepare(original);
        return model;
    }

    /** The coat's sleeve, for an arm drawn bent by {@link MatiasBookArm}; null if the coat was never worn. */
    public static ModelPart sleeve(HumanoidArm arm) {
        Model coat = CACHE.get(EquipmentSlot.CHEST);
        return coat == null ? null : arm == HumanoidArm.RIGHT ? coat.rightArm : coat.leftArm;
    }

    static final class Model extends HumanoidModel<LivingEntity> {
        private final EquipmentSlot slot;
        Model(ModelPart root, EquipmentSlot slot) { super(root); this.slot = slot; }
        void prepare(HumanoidModel<?> original) {
            ForgeHooksClient.copyModelProperties(original, this);
            setAllVisible(false);
            switch (slot) {
                case HEAD -> head.visible = true;                                         // hood and hair
                case CHEST -> {                                                           // coat and sleeves
                    body.visible = true;
                    rightArm.visible = !MatiasBookArm.bends(HumanoidArm.RIGHT);
                    leftArm.visible = !MatiasBookArm.bends(HumanoidArm.LEFT);
                }
                case LEGS -> body.visible = rightLeg.visible = leftLeg.visible = true;    // waist and trouser legs
                case FEET -> rightLeg.visible = leftLeg.visible = true;                   // boots
                default -> { }
            }
        }
    }

    // Unique simple name (Forge listener classes are named after it: see the Kannodi registration).
    @Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class MatiasArmorRegistration {
        @SubscribeEvent public static void layers(EntityRenderersEvent.RegisterLayerDefinitions event) {
            event.registerLayerDefinition(HEAD, MatiasArmorGeometry::head);
            event.registerLayerDefinition(COAT, MatiasArmorGeometry::coat);
            event.registerLayerDefinition(PANTS, MatiasArmorGeometry::pants);
            event.registerLayerDefinition(BOOTS, MatiasArmorGeometry::boots);
        }
        @SubscribeEvent public static void reload(RegisterClientReloadListenersEvent event) {
            event.registerReloadListener((ResourceManagerReloadListener)resources -> Minecraft.getInstance().execute(CACHE::clear));
        }
    }
}
