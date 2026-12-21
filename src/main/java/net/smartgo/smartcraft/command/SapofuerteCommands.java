package net.smartgo.smartcraft.command;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.entity.AlanreyesDirector;
import net.smartgo.smartcraft.entity.ModEntities;
import net.smartgo.smartcraft.worldgen.SapofuerteCocoonChamber;
import net.smartgo.smartcraft.worldgen.SapofuerteProtection;
import net.smartgo.smartcraft.worldgen.SapofuerteTracker;
import net.smartgo.smartcraft.worldgen.SapofuerteTraps;

/**
 * Test commands of the Sapofuerte:
 * <ul>
 *   <li>{@code /sapofuerte pisos}: every player inside a Sapofuerte and their floor (Piso 1-5).</li>
 *   <li>{@code /sapofuerte alanreyes}: Alanreyes appears now, hunting you (you must be on Piso 2-4).</li>
 *   <li>{@code /sapofuerte alanreyes copia <jugador>}: a still copy of that player in front of you, to check the
 *       disguise; it never vanishes on its own.</li>
 *   <li>{@code /sapofuerte alanreyes cofre}: the next chest you open alone on Piso 2-3 is a sure ambush.</li>
 *   <li>{@code /sapofuerte protegido}: whether the block you look at is protected.</li>
 *   <li>{@code /sapofuerte rey}: Alanreyes, rey de la Sapofuerte, rises now in this Sapofuerte's throne hall (no wait).</li>
 *   <li>{@code /sapofuerte muralla abrir|cerrar}: opens or closes the wall of the way out (as if he had or had not been defeated).</li>
 *   <li>{@code /sapofuerte trampas}: the traps and puzzles of Piso 3 in this Sapofuerte, with coordinates;
 *       {@code /sapofuerte trampas <fosa|puente|flechas|mimico|foso|runas|eco>} takes you to the first one of that kind.</li>
 *   <li>{@code /sapofuerte nueva}: takes you to the entrance of the nearest Sapofuerte with traps (the ones generated
 *       before them keep the old Piso 3).</li>
 *   <li>{@code /sapofuerte capullo}: you wake up in a cocoon in this Sapofuerte's Capullera (Piso 3), as if Alanreyes
 *       had won. Its mobs only come for players in survival or adventure.</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID)
public final class SapofuerteCommands {
    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("sapofuerte").requires(s -> s.hasPermission(2))
                .then(Commands.literal("pisos").executes(c -> floors(c.getSource())))
                .then(Commands.literal("protegido").executes(c -> protectedBlock(c.getSource())))
                .then(Commands.literal("capullo").executes(c -> cocoon(c.getSource())))
                .then(Commands.literal("nueva").executes(c -> newest(c.getSource())))
                .then(Commands.literal("trampas").executes(c -> traps(c.getSource(), null))
                        .then(Commands.literal("fosa").executes(c -> traps(c.getSource(), SapofuerteTraps.Kind.PIT)))
                        .then(Commands.literal("puente").executes(c -> traps(c.getSource(), SapofuerteTraps.Kind.BRIDGE)))
                        .then(Commands.literal("flechas").executes(c -> traps(c.getSource(), SapofuerteTraps.Kind.VOLLEY)))
                        .then(Commands.literal("mimico").executes(c -> traps(c.getSource(), SapofuerteTraps.Kind.MIMIC)))
                        .then(Commands.literal("foso").executes(c -> traps(c.getSource(), SapofuerteTraps.Kind.ARENA)))
                        .then(Commands.literal("runas").executes(c -> traps(c.getSource(), SapofuerteTraps.Kind.LOCK)))
                        .then(Commands.literal("eco").executes(c -> traps(c.getSource(), SapofuerteTraps.Kind.ECHO))))
                .then(Commands.literal("rey").executes(c -> king(c.getSource())))
                .then(Commands.literal("muralla")
                        .then(Commands.literal("abrir").executes(c -> wall(c.getSource(), true)))
                        .then(Commands.literal("cerrar").executes(c -> wall(c.getSource(), false))))
                .then(Commands.literal("alanreyes").executes(c -> hunt(c.getSource()))
                        .then(Commands.literal("cofre").executes(c -> chest(c.getSource())))
                        .then(Commands.literal("pasar").executes(c -> runBy(c.getSource())))
                        .then(Commands.literal("copia").then(Commands.argument("jugador", EntityArgument.player())
                                .executes(c -> copy(c.getSource(), EntityArgument.getPlayer(c, "jugador")))))));
    }

    private static int floors(CommandSourceStack source) {
        int count = 0;
        for (var player : source.getServer().getPlayerList().getPlayers()) {
            var where = SapofuerteTracker.update(player);
            if (where.isEmpty()) continue;
            var bottom = where.get().site().bottom();
            source.sendSuccess(() -> Component.literal(player.getName().getString() + ": Piso " + where.get().piso()
                    + " (Sapofuerte en " + bottom.getX() + ", " + bottom.getZ() + ")"), false);
            count++;
        }
        if (count == 0) source.sendSuccess(() -> Component.literal("Nadie está dentro de una Sapofuerte."), false);
        return count;
    }

    private static int hunt(CommandSourceStack source) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        var player = source.getPlayerOrException();
        var where = SapofuerteTracker.update(player);
        if (where.isEmpty()) { source.sendFailure(Component.literal("No estás dentro de una Sapofuerte.")); return 0; }
        var alan = AlanreyesDirector.appear(player.serverLevel(), where.get().site(), player);
        if (alan == null) {
            source.sendFailure(Component.literal("Alanreyes solo caza en los Pisos 2-4, y necesita un pasillo a 10-26 bloques que nadie esté viendo."));
            return 0;
        }
        source.sendSuccess(() -> Component.literal("Alanreyes apareció disfrazado de " + alan.getName().getString() + "."), false);
        return 1;
    }

    private static final java.util.Map<SapofuerteTraps.Kind, String> TRAP_NAMES = java.util.Map.of(
            SapofuerteTraps.Kind.PIT, "Fosa de Darkgocum", SapofuerteTraps.Kind.BRIDGE, "Puente de los Pistones",
            SapofuerteTraps.Kind.VOLLEY, "Pasillo de Flechas", SapofuerteTraps.Kind.MIMIC, "Cofre mímico",
            SapofuerteTraps.Kind.ARENA, "Foso de la Sapogang", SapofuerteTraps.Kind.LOCK, "Palanca de las Cuatro Runas",
            SapofuerteTraps.Kind.ECHO, "Sala del Eco");

    private static int traps(CommandSourceStack source, SapofuerteTraps.Kind kind) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        var player = source.getPlayerOrException();
        var site = SapofuerteProtection.siteAt(player.level(), player.blockPosition())
                .or(() -> net.smartgo.smartcraft.worldgen.SmartDungeonGeneration.siteNear(player.serverLevel(), player.blockPosition()));
        if (site.isEmpty()) { source.sendFailure(Component.literal("No estás en una Sapofuerte.")); return 0; }
        var plan = SapofuerteTraps.plan(site.get().layout());
        if (plan == null) {
            source.sendFailure(Component.literal("Esta Sapofuerte es anterior a las trampas (conserva el Piso 3 de antes). Usa /sapofuerte nueva."));
            return 0;
        }
        int count = 0;
        for (var spot : plan.spots()) {
            if (kind != null && spot.kind() != kind) continue;
            var at = SapofuerteTraps.world(site.get(), spot.rel());
            if (kind != null) {
                player.teleportTo(player.serverLevel(), at.getX() + 0.5, at.getY(), at.getZ() + 0.5, player.getYRot(), player.getXRot());
                source.sendSuccess(() -> Component.literal(TRAP_NAMES.get(spot.kind()) + " (" + at.getX() + ", " + at.getY() + ", " + at.getZ() + ")"), false);
                return 1;
            }
            source.sendSuccess(() -> Component.literal(TRAP_NAMES.get(spot.kind()) + ": " + at.getX() + ", " + at.getY() + ", " + at.getZ()), false);
            count++;
        }
        if (count == 0) source.sendFailure(Component.literal("No hay ninguna de esas en esta Sapofuerte."));
        return count;
    }

    private static int newest(CommandSourceStack source) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        var player = source.getPlayerOrException();
        var level = source.getServer().getLevel(net.smartgo.smartcraft.dimension.SmartDimensionTravel.SMART);
        if (level == null) return 0;
        var origin = player.level() == level ? player.blockPosition() : net.minecraft.core.BlockPos.ZERO;
        int cx = Math.floorDiv(origin.getX(), net.smartgo.smartcraft.worldgen.SmartDungeonGeneration.SPACING);
        int cz = Math.floorDiv(origin.getZ(), net.smartgo.smartcraft.worldgen.SmartDungeonGeneration.SPACING);
        for (int r = 0; r <= 24; r++) for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) {
            if (Math.max(Math.abs(dx), Math.abs(dz)) != r) continue;
            var site = net.smartgo.smartcraft.worldgen.SmartDungeonGeneration.site(level, cx + dx, cz + dz);
            if (site.isEmpty() || !site.get().layout().deep()) continue;
            var feet = site.get().entranceFeet();
            level.getChunk(feet.getX() >> 4, feet.getZ() >> 4);
            player.teleportTo(level, feet.getX() + 0.5, feet.getY(), feet.getZ() + 0.5, player.getYRot(), player.getXRot());
            source.sendSuccess(() -> Component.literal("Sapofuerte con trampas: " + feet.getX() + ", " + feet.getY() + ", " + feet.getZ()), false);
            return 1;
        }
        source.sendFailure(Component.literal("No se encontró ninguna Sapofuerte con trampas cerca."));
        return 0;
    }

    private static int king(CommandSourceStack source) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        var player = source.getPlayerOrException();
        var where = SapofuerteTracker.update(player);
        if (where.isEmpty()) { source.sendFailure(Component.literal("No estás dentro de una Sapofuerte.")); return 0; }
        net.smartgo.smartcraft.entity.AlanreyesThrone.ready(player.serverLevel(), where.get().key());
        var king = net.smartgo.smartcraft.entity.AlanreyesThrone.raise(player.serverLevel(), where.get().site());
        if (king == null) { source.sendFailure(Component.literal("Ya hay un Alanreyes rey vivo en esta Sapofuerte (o no tiene trono).")); return 0; }
        source.sendSuccess(() -> Component.literal("Alanreyes, rey de la Sapofuerte, se alza en el salón del trono."), false);
        return 1;
    }

    private static int wall(CommandSourceStack source, boolean open) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        var player = source.getPlayerOrException();
        var where = SapofuerteTracker.update(player);
        if (where.isEmpty()) { source.sendFailure(Component.literal("No estás dentro de una Sapofuerte.")); return 0; }
        if (open) net.smartgo.smartcraft.entity.AlanreyesThrone.open(player.serverLevel(), where.get().site());
        else net.smartgo.smartcraft.entity.AlanreyesThrone.close(player.serverLevel(), where.get().site());
        source.sendSuccess(() -> Component.literal(open ? "La muralla se abre." : "La muralla vuelve a cerrarse."), false);
        return 1;
    }

    private static int cocoon(CommandSourceStack source) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        var player = source.getPlayerOrException();
        var where = SapofuerteTracker.update(player);
        if (where.isEmpty()) { source.sendFailure(Component.literal("No estás dentro de una Sapofuerte.")); return 0; }
        if (!SapofuerteCocoonChamber.imprison(player.serverLevel(), where.get().site(), player)) {
            source.sendFailure(Component.literal("No se pudo preparar la Capullera (¿ya hay 5 capullos?)."));
            return 0;
        }
        return 1;
    }

    private static int chest(CommandSourceStack source) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        AlanreyesDirector.ambushNextChest(source.getPlayerOrException());
        source.sendSuccess(() -> Component.literal("El próximo cofre que abras estando solo (Pisos 2-4, en supervivencia) será una emboscada (en el Piso 4, cofre trampa)."), false);
        return 1;
    }

    private static int runBy(CommandSourceStack source) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        var player = source.getPlayerOrException();
        var where = net.smartgo.smartcraft.worldgen.SapofuerteTracker.of(player);
        if (where.isEmpty() || where.get().level() != 3) { source.sendFailure(Component.literal("Tienes que estar en el Piso 4.")); return 0; }
        var alan = AlanreyesDirector.runBy(player.serverLevel(), where.get().site(), player,
                net.smartgo.smartcraft.worldgen.SapofuerteTracker.playersIn(player.serverLevel(), where.get().key()));
        if (alan == null) { source.sendFailure(Component.literal("No hay un pasillo adelante para que pase; mira hacia otro lado e inténtalo.")); return 0; }
        source.sendSuccess(() -> Component.literal("Alanreyes va a pasar corriendo por delante."), false);
        return 1;
    }

    private static int copy(CommandSourceStack source, ServerPlayer face) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        var player = source.getPlayerOrException();
        var alan = ModEntities.ALANREYES.get().create(player.serverLevel());
        if (alan == null) return 0;
        var look = player.getLookAngle();
        alan.moveTo(player.getX() + look.x * 3, player.getY(), player.getZ() + look.z * 3, player.getYRot() + 180, 0);
        alan.finalizeSpawn(player.serverLevel(), player.serverLevel().getCurrentDifficultyAt(alan.blockPosition()), MobSpawnType.COMMAND, null, null);
        alan.disguiseAs(face);
        player.serverLevel().addFreshEntity(alan);
        return 1;
    }

    private static int protectedBlock(CommandSourceStack source) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        var player = source.getPlayerOrException();
        var hit = player.pick(8, 1, false);
        if (!(hit instanceof net.minecraft.world.phys.BlockHitResult block)) { source.sendFailure(Component.literal("Mira un bloque.")); return 0; }
        var pos = block.getBlockPos();
        boolean safe = SapofuerteProtection.isProtected(player.serverLevel(), pos, player.serverLevel().getBlockState(pos));
        source.sendSuccess(() -> Component.literal(safe ? "Protegido: es parte de la Sapofuerte." : "No protegido."), false);
        return safe ? 1 : 0;
    }
}
