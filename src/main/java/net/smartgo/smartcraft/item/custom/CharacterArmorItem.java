package net.smartgo.smartcraft.item.custom;

import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;

/**
 * Pieces carry their character identity, independently of the other equipment. Stats come from the character's
 * shared {@link CharacterArmorProfile} (defense, toughness, knockback resistance, durability, extra attributes).
 */
public class CharacterArmorItem extends ArmorItem {
    private final String character;
    private com.google.common.collect.Multimap<net.minecraft.world.entity.ai.attributes.Attribute,
            net.minecraft.world.entity.ai.attributes.AttributeModifier> modifiers;
    public CharacterArmorItem(String character, Type type) {
        super(CharacterArmorProfile.of(character).material(), type, new Item.Properties().fireResistant());
        this.character = character;
    }
    public CharacterArmorProfile profile() { return CharacterArmorProfile.of(character); }
    /** Vanilla armor modifiers plus the profile's extras for this piece (fixed UUID per character and slot: never stacks). */
    @Override public com.google.common.collect.Multimap<net.minecraft.world.entity.ai.attributes.Attribute,
            net.minecraft.world.entity.ai.attributes.AttributeModifier> getDefaultAttributeModifiers(net.minecraft.world.entity.EquipmentSlot slot) {
        if (slot != getEquipmentSlot()) return super.getDefaultAttributeModifiers(slot);
        if (modifiers == null) {
            var builder = com.google.common.collect.ImmutableMultimap.<net.minecraft.world.entity.ai.attributes.Attribute,
                    net.minecraft.world.entity.ai.attributes.AttributeModifier>builder();
            builder.putAll(super.getDefaultAttributeModifiers(slot));
            int index = 0;
            for (var extra : profile().extras().getOrDefault(getType(), java.util.List.of())) {
                java.util.UUID id = java.util.UUID.nameUUIDFromBytes(("smartcraft:" + character + ":" + getType().getName() + ":" + index++)
                        .getBytes(java.nio.charset.StandardCharsets.UTF_8));
                builder.put(extra.attribute(), new net.minecraft.world.entity.ai.attributes.AttributeModifier(id, extra.name(), extra.amount(), extra.operation()));
            }
            modifiers = builder.build();
        }
        return modifiers;
    }
    @Override public void initializeClient(java.util.function.Consumer<net.minecraftforge.client.extensions.common.IClientItemExtensions> consumer) {
        // Forge invokes this from Item's constructor, before character is initialized.
        consumer.accept(new net.smartgo.smartcraft.client.armor.CheemsFrogerArmorClient());
    }
    @Override public String getArmorTexture(ItemStack stack,net.minecraft.world.entity.Entity entity,
            net.minecraft.world.entity.EquipmentSlot slot,@Nullable String type) {
        // PNGs extracted from the .bbmodel files by tools/convert-*-armor.cjs.
        if (character.equals("kannodi")) {
            String name=switch(slot) {case HEAD->"helmet";case CHEST->"suit";case LEGS->"leggings";case FEET->"shoes";default->throw new IllegalArgumentException(slot.name());};
            return "smartcraft:textures/models/armor/kannodi_"+name+".png";
        }
        if (character.equals("franco"))
            return "smartcraft:textures/models/armor/franco_" + switch (slot) { case HEAD -> "head"; case CHEST -> "jersey"; case LEGS -> "skirt"; case FEET -> "cleats"; default -> throw new IllegalArgumentException(slot.name()); } + ".png";
        if (character.equals("exio")) {
            return "smartcraft:textures/models/armor/exio_" + switch (slot) { case HEAD -> "head"; case CHEST -> "coat"; case LEGS -> "skirt"; case FEET -> "boots"; default -> throw new IllegalArgumentException(slot.name()); } + ".png";
        }
        if (character.equals("matiasmanco"))
            return "smartcraft:textures/models/armor/matiasmanco_" + switch (slot) { case HEAD -> "head"; case CHEST -> "coat"; case LEGS -> "pants"; case FEET -> "boots"; default -> throw new IllegalArgumentException(slot.name()); } + ".png";
        if (!character.equals("cheemsfroger")) return null;
        String name=switch(slot) {case HEAD->"hat";case CHEST->"tunic";case LEGS->"leggings";case FEET->"boots";default->throw new IllegalArgumentException(slot.name());};
        return "smartcraft:textures/models/armor/cheemsfroger_"+name+".png";
    }
    public String character() { return character; }

    @Override public void appendHoverText(ItemStack stack, @Nullable Level level,
            List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("ability.smartcraft." + character + "." + getType().getName())
                .withStyle(ChatFormatting.GREEN));
        lines.add(Component.translatable("ability.smartcraft." + character + ".full_set").withStyle(ChatFormatting.GRAY));
    }
}
