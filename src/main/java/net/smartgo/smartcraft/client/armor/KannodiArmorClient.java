package net.smartgo.smartcraft.client.armor;

import java.util.EnumMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.smartgo.smartcraft.SmartCraft;

/** Blockbench Kannodi armor plugged into {@link KannodiRig}: one baked model per slot, posed by the Lactoblast timeline. */
public final class KannodiArmorClient implements KannodiRig.Model {
    private static final Map<EquipmentSlot, KannodiArmorModel> CACHE = new EnumMap<>(EquipmentSlot.class);
    private static ModelLayerLocation layer(String name) {
        return new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath(SmartCraft.MOD_ID, "kannodi_" + name), "armor");
    }
    public static final ModelLayerLocation HELMET = layer("helmet"), SUIT = layer("suit"), LEGGINGS = layer("leggings"), SHOES = layer("shoes");

    /** Texture file suffix per slot, matching the extracted PNGs (textures/models/armor/kannodi_*.png). */
    public static String texture(EquipmentSlot slot) {
        return switch (slot) { case HEAD -> "helmet"; case CHEST -> "suit"; case LEGS -> "leggings"; case FEET -> "shoes"; default -> throw new IllegalArgumentException(slot.name()); };
    }

    @Override public HumanoidModel<?> armorModel(LivingEntity wearer, ItemStack stack, EquipmentSlot slot, HumanoidModel<?> original, KannodiRig.Pose pose) {
        KannodiArmorModel model = CACHE.computeIfAbsent(slot, key -> new KannodiArmorModel(Minecraft.getInstance().getEntityModels().bakeLayer(
                switch (key) { case HEAD -> HELMET; case CHEST -> SUIT; case LEGS -> LEGGINGS; case FEET -> SHOES; default -> throw new IllegalArgumentException(key.name()); }), key));
        model.prepare(original, wearer, pose);
        return model;
    }

    // Unique simple name: Forge names its generated listener classes package.__SimpleName_method_Event, so a second
    // "Registration" with the same methods in this package would silently reuse CheemsFroger's listeners.
    @Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class KannodiArmorRegistration {
        @SubscribeEvent public static void layers(EntityRenderersEvent.RegisterLayerDefinitions event) {
            event.registerLayerDefinition(HELMET, KannodiArmorGeometry::helmet);
            event.registerLayerDefinition(SUIT, KannodiArmorGeometry::suit);
            event.registerLayerDefinition(LEGGINGS, KannodiArmorGeometry::leggings);
            event.registerLayerDefinition(SHOES, KannodiArmorGeometry::shoes);
        }
        @SubscribeEvent public static void setup(FMLClientSetupEvent event) { KannodiRig.install(new KannodiArmorClient()); }
        @SubscribeEvent public static void reload(RegisterClientReloadListenersEvent event) {
            event.registerReloadListener((ResourceManagerReloadListener)resources -> Minecraft.getInstance().execute(CACHE::clear));
        }
    }
}
