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

/** Franco's Blockbench armor (geometry from {@link FrancoArmorGeometry}): one baked model per slot, posed like the player. */
public final class FrancoArmorClient {
    private static final Map<EquipmentSlot, Model> CACHE = new EnumMap<>(EquipmentSlot.class);
    private static ModelLayerLocation layer(String name) {
        return new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath(SmartCraft.MOD_ID, "franco_" + name), "armor");
    }
    public static final ModelLayerLocation HEAD = layer("head"), JERSEY = layer("jersey"), SKIRT = layer("skirt"), CLEATS = layer("cleats");
    private FrancoArmorClient() {}

    /** Texture file suffix per slot (textures/models/armor/franco_*.png, extracted from the .bbmodel files). */
    public static String texture(EquipmentSlot slot) {
        return switch (slot) { case HEAD -> "head"; case CHEST -> "jersey"; case LEGS -> "skirt"; case FEET -> "cleats"; default -> throw new IllegalArgumentException(slot.name()); };
    }
    static HumanoidModel<?> armorModel(EquipmentSlot slot, HumanoidModel<?> original) {
        Model model = CACHE.computeIfAbsent(slot, key -> new Model(Minecraft.getInstance().getEntityModels().bakeLayer(
                switch (key) { case HEAD -> HEAD; case CHEST -> JERSEY; case LEGS -> SKIRT; case FEET -> CLEATS; default -> throw new IllegalArgumentException(key.name()); }), key));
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
                case HEAD -> head.visible = true;                                         // hair, bows and braid
                case CHEST -> body.visible = rightArm.visible = leftArm.visible = true;   // jersey, belt, sleeves, bracers
                case LEGS -> body.visible = true;                                         // the skirt hangs from the hips
                case FEET -> rightLeg.visible = leftLeg.visible = true;                   // socks and boots
                default -> { }
            }
        }
    }

    // Unique simple name (Forge listener classes are named after it: see the Kannodi registration).
    @Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class FrancoArmorRegistration {
        @SubscribeEvent public static void layers(EntityRenderersEvent.RegisterLayerDefinitions event) {
            event.registerLayerDefinition(HEAD, FrancoArmorGeometry::head);
            event.registerLayerDefinition(JERSEY, FrancoArmorGeometry::jersey);
            event.registerLayerDefinition(SKIRT, FrancoArmorGeometry::skirt);
            event.registerLayerDefinition(CLEATS, FrancoArmorGeometry::cleats);
        }
        @SubscribeEvent public static void reload(RegisterClientReloadListenersEvent event) {
            event.registerReloadListener((ResourceManagerReloadListener)resources -> Minecraft.getInstance().execute(CACHE::clear));
        }
    }
}
