package net.smartgo.smartcraft.command;

import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.dimension.SmartDimensionTravel;
import net.smartgo.smartcraft.worldgen.SmartEnergyTestIsland;

@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID)
public final class SmartEnergyCommands {
    @SubscribeEvent public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("smartcraft").requires(source -> source.hasPermission(2))
                .then(Commands.literal("energy_island_test").executes(context -> {
                    var source = context.getSource();
                    var level = source.getLevel();
                    if (!level.dimension().equals(SmartDimensionTravel.SMART)) {
                        source.sendFailure(Component.literal("Entra primero en la Dimensi\u00f3n Smart.")); return 0;
                    }
                    var pos = net.minecraft.core.BlockPos.containing(source.getPosition()).offset(18, 0, 8);
                    int y = Math.max(pos.getY() + 18,
                            level.getHeight(Heightmap.Types.WORLD_SURFACE, pos.getX(), pos.getZ()) + 22);
                    var center = new net.minecraft.core.BlockPos(pos.getX(), y, pos.getZ());
                    if (!SmartEnergyTestIsland.generate(level, center)) {
                        source.sendFailure(Component.literal("No hay espacio libre para la isla de prueba; mu\u00e9vete a otra zona.")); return 0;
                    }
                    source.sendSuccess(() -> Component.literal("Isla de prueba con un haz central en "
                            + center.getX() + ", " + center.getY() + ", " + center.getZ()), true);
                    return 1;
                })));
    }
}
