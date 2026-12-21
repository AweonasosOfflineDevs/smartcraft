package net.smartgo.smartcraft.gametest;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Items;
import net.minecraftforge.gametest.*;
import net.smartgo.smartcraft.entity.*;
import net.smartgo.smartcraft.worldgen.*;

@GameTestHolder("smartcraft_dungeon")
@PrefixGameTestTemplate(false)
public final class SmartHostileMobGameTests {
    @GameTest(template="test/ritual_empty",timeoutTicks=100)
    public static void hostileCopiesHaveVanillaAttributesTheirEquipmentLootAndPersistTheirOwnIds(GameTestHelper helper) throws Exception {
        var level=helper.getLevel();
        List<EntityType<? extends Mob>> copies=List.of(ModEntities.SMART_ZOMBIE.get(),ModEntities.SMART_SKELETON.get(),ModEntities.SMART_CREEPER.get());
        List<EntityType<? extends Mob>> originals=List.of(EntityType.ZOMBIE,EntityType.SKELETON,EntityType.CREEPER);
        for(int i=0;i<copies.size();i++){
            Mob copy=copies.get(i).create(level),original=originals.get(i).create(level);
            helper.assertTrue(copy!=null&&copy.getType().getCategory()==MobCategory.MONSTER,"Factory must create a registered hostile entity");
            helper.assertTrue(copy.getAttributeValue(Attributes.MAX_HEALTH)==original.getAttributeValue(Attributes.MAX_HEALTH)
                    &&copy.getAttributeValue(Attributes.MOVEMENT_SPEED)==original.getAttributeValue(Attributes.MOVEMENT_SPEED),"Copies must inherit vanilla health and speed");
            var p=helper.absolutePos(new BlockPos(2,2,2));copy.moveTo(p.getX(),p.getY(),p.getZ(),0,0);
            copy.finalizeSpawn(level,level.getCurrentDifficultyAt(p),MobSpawnType.SPAWNER,null,null);
            if(copy instanceof SmartSkeleton)helper.assertTrue(copy.getMainHandItem().is(Items.BOW),"Custom skeleton must spawn with its vanilla bow");
            if(copy instanceof net.smartgo.smartcraft.entity.SmartZombie)helper.assertTrue(copy.getMainHandItem().is(Items.NETHERITE_SWORD),"Guneitor must spawn with a Netherite sword");
            var data=new CompoundTag();copy.save(data);
            var restored=EntityType.loadEntityRecursive(data,level,e->e);
            helper.assertTrue(restored!=null&&restored.getType()==copies.get(i)&&restored.getClass()==copy.getClass(),"Entity must reload with its own custom identifier");
            // Each has its own loot table (vanilla drops plus the rare character materials; AngelWD drops bombs).
            var id=net.minecraftforge.registries.ForgeRegistries.ENTITY_TYPES.getKey(copies.get(i));
            helper.assertTrue(copy.getLootTable().equals(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(id.getNamespace(),"entities/"+id.getPath())),"Custom entities use their own loot tables");
            helper.assertTrue(level.getServer().getLootData().getLootTable(copy.getLootTable())!=net.minecraft.world.level.storage.loot.LootTable.EMPTY,"Loot table must load: "+copy.getLootTable());
        }
        helper.succeed();
    }
    @GameTest(template="test/ritual_empty",timeoutTicks=100)
    public static void fracturedBiomeAndDungeonUseAllThreeCustomHostiles(GameTestHelper helper){
        var biome=helper.getLevel().registryAccess().registryOrThrow(Registries.BIOME).get(SmartFracturedTerrain.BIOME);
        var natural=biome.getMobSettings().getMobs(MobCategory.MONSTER).unwrap();
        Set<EntityType<?>> used=new HashSet<>();
        for(int seed=0;seed<32;seed++)for(var encounter:SmartUndergroundDungeon.layout(seed).encounters())used.add(encounter.type());
        for(var type:List.of(ModEntities.SMART_ZOMBIE.get(),ModEntities.SMART_SKELETON.get(),ModEntities.SMART_CREEPER.get())){
            helper.assertTrue(natural.stream().anyMatch(e->e.type==type),"Fractured biome must contain "+type);
            helper.assertTrue(used.contains(type),"Dungeon must contain encounters for "+type);
            helper.assertTrue(SpawnPlacements.getPlacementType(type)==SpawnPlacements.Type.ON_GROUND,"Natural spawn placement must be registered");
        }
        helper.assertTrue(used.stream().allMatch(type->type==ModEntities.SMART_ZOMBIE.get()||type==ModEntities.SMART_SKELETON.get()||type==ModEntities.SMART_CREEPER.get()),"New dungeon spawners must use mod entities");
        helper.succeed();
    }
}
