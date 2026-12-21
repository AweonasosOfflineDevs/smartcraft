package net.smartgo.smartcraft.client.armor;

import java.util.EnumMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.*;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.*;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;

public final class CheemsFrogerArmorClient implements IClientItemExtensions {
    private static final Map<EquipmentSlot,CheemsFrogerArmorModel> CACHE=new EnumMap<>(EquipmentSlot.class);
    private static ModelLayerLocation layer(String name) {
        return new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath(SmartCraft.MOD_ID,"cheemsfroger_"+name),"armor");
    }
    public static final ModelLayerLocation HAT=layer("hat"),TUNIC=layer("tunic"),LEGGINGS=layer("leggings"),BOOTS=layer("boots");
    @Override public HumanoidModel<?> getHumanoidArmorModel(LivingEntity wearer,ItemStack stack,EquipmentSlot slot,HumanoidModel<?> original) {
        if(!(stack.getItem() instanceof net.smartgo.smartcraft.item.custom.CharacterArmorItem item))return original;
        // CharacterArmorItem always installs this extension (Forge calls it before the character is known).
        if(item.character().equals(net.smartgo.smartcraft.ability.CharacterAbilities.KANNODI))
            return KannodiRig.armorModel(wearer,stack,slot,original);
        if(item.character().equals(net.smartgo.smartcraft.ability.CharacterAbilities.FRANCO))
            return FrancoArmorClient.armorModel(slot,original);
        if(item.character().equals(net.smartgo.smartcraft.ability.CharacterAbilities.EXIO))
            return ExioArmorClient.armorModel(slot,original);
        if(item.character().equals(net.smartgo.smartcraft.ability.CharacterAbilities.MATIAS))
            return MatiasArmorClient.armorModel(slot,original);
        if(!item.character().equals("cheemsfroger"))return original;
        CheemsFrogerArmorModel model=CACHE.computeIfAbsent(slot,key->new CheemsFrogerArmorModel(Minecraft.getInstance().getEntityModels().bakeLayer(
                switch(key){case HEAD->HAT;case CHEST->TUNIC;case LEGS->LEGGINGS;case FEET->BOOTS;default->throw new IllegalArgumentException(key.name());}),key));
        model.prepare(original);return model;
    }
    @Override public Model getGenericArmorModel(LivingEntity wearer,ItemStack stack,EquipmentSlot slot,HumanoidModel<?> original) {
        // Avoid the default Forge copy *after* our visibility setup, which would hide CHEST tails again.
        return getHumanoidArmorModel(wearer,stack,slot,original);
    }
    @Mod.EventBusSubscriber(modid=SmartCraft.MOD_ID,bus=Mod.EventBusSubscriber.Bus.MOD,value=Dist.CLIENT)
    public static final class Registration {
        @SubscribeEvent public static void layers(EntityRenderersEvent.RegisterLayerDefinitions event) {
            event.registerLayerDefinition(HAT,CheemsFrogerArmorGeometry::hat);
            event.registerLayerDefinition(TUNIC,CheemsFrogerArmorGeometry::tunic);
            event.registerLayerDefinition(LEGGINGS,CheemsFrogerArmorGeometry::leggings);
            event.registerLayerDefinition(BOOTS,CheemsFrogerArmorGeometry::boots);
        }
        @SubscribeEvent public static void reload(RegisterClientReloadListenersEvent event) {
            event.registerReloadListener((ResourceManagerReloadListener)resources->Minecraft.getInstance().execute(CACHE::clear));
        }
    }
}
