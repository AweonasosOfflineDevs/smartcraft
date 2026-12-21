package net.smartgo.smartcraft.entity;

import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;

/**
 * Guneitor, the SmartCraft zombie (entity id smart_zombie): the user's model (textures/models/Guneitor.bbmodel, client
 * GuneitorRenderer). A zombie that always carries a Netherite sword, the way a wither skeleton carries its stone sword,
 * and rarely drops it (SWORD_DROP_CHANCE). Loot: data/smartcraft/loot_tables/entities/smart_zombie.json.
 */
public class SmartZombie extends Zombie {
    public static final float SWORD_DROP_CHANCE = 0.02F;
    public SmartZombie(EntityType<? extends Zombie> type, Level level) { super(type, level); }

    @Override protected void populateDefaultEquipmentSlots(RandomSource random, DifficultyInstance difficulty) {
        super.populateDefaultEquipmentSlots(random, difficulty);
        setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.NETHERITE_SWORD));
        setDropChance(EquipmentSlot.MAINHAND, SWORD_DROP_CHANCE);
    }
}
