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
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.ForgeHooksClient;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;

/** Exio's Blockbench armor (geometry from {@link ExioArmorGeometry}): one baked model per slot, posed like the player. */
public final class ExioArmorClient {
    private static final Map<EquipmentSlot, Model> CACHE = new EnumMap<>(EquipmentSlot.class);
    private static ModelLayerLocation layer(String name) {
        return new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath(SmartCraft.MOD_ID, "exio_" + name), "armor");
    }
    public static final ModelLayerLocation HEAD = layer("head"), COAT = layer("coat"), SKIRT = layer("skirt"), BOOTS = layer("boots");
    private ExioArmorClient() {}

    /** Texture file suffix per slot (textures/models/armor/exio_*.png, extracted from the .bbmodel files). */
    public static String texture(EquipmentSlot slot) {
        return switch (slot) { case HEAD -> "head"; case CHEST -> "coat"; case LEGS -> "skirt"; case FEET -> "boots"; default -> throw new IllegalArgumentException(slot.name()); };
    }
    static HumanoidModel<?> armorModel(EquipmentSlot slot, HumanoidModel<?> original) {
        Model model = CACHE.computeIfAbsent(slot, key -> new Model(Minecraft.getInstance().getEntityModels().bakeLayer(
                switch (key) { case HEAD -> HEAD; case CHEST -> COAT; case LEGS -> SKIRT; case FEET -> BOOTS; default -> throw new IllegalArgumentException(key.name()); }), key));
        model.prepare(original);
        return model;
    }

    static final class Model extends HumanoidModel<LivingEntity> {
        private final EquipmentSlot slot;
        Model(ModelPart root, EquipmentSlot slot) { super(root); this.slot = slot; }
        void prepare(HumanoidModel<?> original) {
            ForgeHooksClient.copyModelProperties(original, this);
            setAllVisible(false);
            switch (slot) {
                case HEAD -> head.visible = true;                                         // hair, bow and clip
                case CHEST -> body.visible = rightArm.visible = leftArm.visible = true;   // coat, sleeves, choker and back bow
                case LEGS -> body.visible = true;                                         // the skirt hangs from the hips
                case FEET -> rightLeg.visible = leftLeg.visible = true;                   // boots
                default -> { }
            }
        }
    }

    // Unique simple name (Forge listener classes are named after it: see the Kannodi registration).
    @Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class ExioArmorRegistration {
        @SubscribeEvent public static void layers(EntityRenderersEvent.RegisterLayerDefinitions event) {
            event.registerLayerDefinition(HEAD, ExioArmorGeometry::head);
            event.registerLayerDefinition(COAT, ExioArmorGeometry::coat);
            event.registerLayerDefinition(SKIRT, ExioArmorGeometry::skirt);
            event.registerLayerDefinition(BOOTS, ExioArmorGeometry::boots);
        }
        @SubscribeEvent public static void reload(RegisterClientReloadListenersEvent event) {
            event.registerReloadListener((ResourceManagerReloadListener)resources -> Minecraft.getInstance().execute(CACHE::clear));
        }
    }
}
