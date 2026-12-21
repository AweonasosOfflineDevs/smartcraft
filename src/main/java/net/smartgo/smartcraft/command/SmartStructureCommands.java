package net.smartgo.smartcraft.command;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.dimension.SmartDimensionTravel;
import net.smartgo.smartcraft.worldgen.SmartFracturedRuins;

@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID)
public final class SmartStructureCommands {
    /** Most chunks a landing search may load or generate: each one blocks the server thread. */
    private static final int MAX_LANDING_CHUNKS = 16;

    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        var root = Commands.literal("smartcraft").requires(source -> source.hasPermission(2));
        for (String action : new String[] {"locate", "tp"}) {
            var branch = Commands.literal(action);
            add(branch, "monumento", SmartFracturedRuins.Kind.MONUMENT, action.equals("tp"));
            add(branch, "pozo", SmartFracturedRuins.Kind.WELL, action.equals("tp"));
            add(branch, "farol", SmartFracturedRuins.Kind.LAMP, action.equals("tp"));
            add(branch, "villa", null, action.equals("tp"));
            add(branch, "arco", SmartFracturedRuins.Kind.ARCH, action.equals("tp"));
            add(branch, "torre_antigua", SmartFracturedRuins.Kind.TOWER, action.equals("tp"));
            add(branch, "dungeon", SmartFracturedRuins.Kind.TOWER, action.equals("tp"));
            add(branch, "puente_ruinas", SmartFracturedRuins.Kind.BRIDGE, action.equals("tp"));
            add(branch, "torre_monumental", null, action.equals("tp"));
            root.then(branch);
        }
        event.getDispatcher().register(root);
    }

    private static void add(com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> branch,
                            String name, SmartFracturedRuins.Kind kind, boolean teleport) {
        branch.then(Commands.literal(name).executes(context -> {
            var source = context.getSource();
            var player = source.getPlayerOrException();
            var level = source.getLevel();
            if (!level.dimension().equals(SmartDimensionTravel.SMART)) {
                source.sendFailure(Component.literal("Entra primero en la Dimension Smart."));
                return 0;
            }
            var plan = name.equals("villa")
                    ? net.smartgo.smartcraft.worldgen.SmartDesolateVillages.findNearby(level,player.blockPosition())
                        .map(site -> site.blocks().entrySet().stream().filter(e -> e.getKey().getY()>=site.center().getY())
                                .collect(java.util.stream.Collectors.toMap(java.util.Map.Entry::getKey,java.util.Map.Entry::getValue)))
                        .orElseGet(java.util.HashMap::new)
                    : kind == null
                    ? net.smartgo.smartcraft.worldgen.SmartFracturedIslands.findMonumentalTower(level, player.blockPosition())
                    : SmartFracturedRuins.findNearby(level, player.blockPosition(), kind);
            if (plan.isEmpty()) {
                source.sendFailure(Component.literal("No se encontro " + name
                        + " en el radio de busqueda (" + (kind == null ? "4.600" : kind == SmartFracturedRuins.Kind.TOWER ? "5.400" : "3.100")
                        + " bloques aprox.). Acercate a Tierras Fracturadas y vuelve a intentar."));
                return 0;
            }
            double cx = plan.keySet().stream().mapToInt(BlockPos::getX).average().orElse(0);
            double cz = plan.keySet().stream().mapToInt(BlockPos::getZ).average().orElse(0);
            // Prefer the central floor; check actual generated blocks to avoid landing in water or ruins.
            var floors = plan.keySet().stream().sorted(java.util.Comparator.comparingDouble(
                    (BlockPos p) -> (p.getX() - cx) * (p.getX() - cx) + (p.getZ() - cz) * (p.getZ() - cz))
                    .thenComparingInt(BlockPos::getY)).toList();
            BlockPos landing = null;
            var chunks = new java.util.HashSet<Long>();
            for (BlockPos floor : floors) {
                chunks.add(net.minecraft.world.level.ChunkPos.asLong(floor));
                if (chunks.size() > MAX_LANDING_CHUNKS) { break; }
                level.getChunk(floor.getX() >> 4, floor.getZ() >> 4);
                var state = level.getBlockState(floor);
                if (!state.equals(plan.get(floor)) || !state.isCollisionShapeFullBlock(level, floor)) { continue; }
                BlockPos feet = floor.above();
                if (!level.getBlockState(feet).isAir() || !level.getBlockState(feet.above()).isAir()) { continue; }
                landing = feet;
                break;
            }
            if (landing == null) {
                source.sendFailure(Component.literal("La ubicacion prevista esta modificada u obstruida; no hay llegada segura."));
                return 0;
            }
            BlockPos destination = landing;
            if (teleport) {
                player.teleportTo(level, destination.getX() + 0.5, destination.getY(),
                        destination.getZ() + 0.5, player.getYRot(), player.getXRot());
                player.fallDistance = 0;
            }
            source.sendSuccess(() -> Component.literal(name + ": " + destination.getX() + " "
                    + destination.getY() + " " + destination.getZ()
                    + (teleport ? " (teletransportado)" : " | /smartcraft tp " + name)), false);
            return 1;
        }));
    }
}
