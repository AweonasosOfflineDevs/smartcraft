package net.smartgo.smartcraft.command;

import java.util.Comparator;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.entity.Darkgo;
import net.smartgo.smartcraft.entity.DarkgoBalance;

/**
 * Operators only, the nearest Darkgo within 96 blocks: /darkgo ulti casts the Tajo de la Realidad now; /darkgo cubo
 * takes him straight into phase 3's El Cubo; /darkgo forcejeo starts phase 2's Forcejeo; /darkgo fase3 skips El Cubo into
 * phase 3 proper, and /darkgo fase3 <rollback|lag|copias|pantalla|kick|apagado|fuerza> casts one of its moves now.
 */
@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID)
public final class DarkgoCommands {
    private static final double REACH = 96;

    private static Darkgo nearest(net.minecraft.commands.CommandSourceStack source) {
        var at = source.getPosition();
        return source.getLevel().getEntitiesOfClass(Darkgo.class, new net.minecraft.world.phys.AABB(at, at).inflate(REACH), Darkgo::isAlive)
                .stream().min(Comparator.comparingDouble(d -> d.distanceToSqr(at))).orElse(null);
    }
    /** /darkgo fase3 [move]: into phase 3 proper (El Cubo skipped), then the move if one is given. */
    private static int phaseThree(net.minecraft.commands.CommandSourceStack source, String move) {
        Darkgo boss = nearest(source);
        if (boss == null) { source.sendFailure(Component.literal("No hay ningún Darkgo a menos de 96 bloques.")); return 0; }
        if (boss.state() == Darkgo.State.TRANSITION) { source.sendFailure(Component.literal("Darkgo se está transformando; espera un momento.")); return 0; }
        if (boss.phase() < 3 || !boss.cubeIsDone()) boss.enterPhaseThree();
        if (move == null) { source.sendSuccess(() -> Component.literal("Darkgo pasa a la fase 3 (sin El Cubo)."), true); return 1; }
        if (move.equals("apagado")) {
            boss.cancelLegion();
            boss.setHealth(boss.getMaxHealth() * DarkgoBalance.SHUTDOWN_AT - 1);
            source.sendSuccess(() -> Component.literal("Darkgo empieza el Apagado final."), true);
            return 1;
        }
        Darkgo.Ability a = switch (move) {
            case "rollback" -> Darkgo.Ability.ROLLBACK; case "lag" -> Darkgo.Ability.LAG; case "copias" -> Darkgo.Ability.SPLIT;
            case "pantalla" -> Darkgo.Ability.BSOD; case "fuerza" -> Darkgo.Ability.FORCE; default -> Darkgo.Ability.KICK;
        };
        if (!boss.forceStart(a)) {
            source.sendFailure(Component.literal("Necesita un jugador en supervivencia o aventura cerca de él (y, para el rollback, que no haya otro punto de control)."));
            return 0;
        }
        source.sendSuccess(() -> Component.literal("Darkgo usa " + move + "."), true);
        return 1;
    }

    @SubscribeEvent public static void register(RegisterCommandsEvent event) {
        var fase3 = Commands.literal("fase3").executes(context -> phaseThree(context.getSource(), null));
        for (String move : new String[]{"rollback", "lag", "copias", "pantalla", "kick", "apagado", "fuerza"})
            fase3.then(Commands.literal(move).executes(context -> phaseThree(context.getSource(), move)));
        event.getDispatcher().register(Commands.literal("darkgo").requires(source -> source.hasPermission(2))
                .then(fase3)
                // Arena summoning (DarkgoSummoning): start it from anywhere, or put the planet back.
                .then(Commands.literal("invocar").executes(context -> {
                    var source = context.getSource();
                    var smart = source.getServer().getLevel(net.smartgo.smartcraft.dimension.SmartDimensionTravel.SMART);
                    if (smart == null || !net.smartgo.smartcraft.entity.DarkgoSummoning.start(smart)) {
                        source.sendFailure(Component.literal("Ya hay una invocación en curso (o el planeta se está rearmando). Usa /darkgo planeta para reiniciarla."));
                        return 0;
                    }
                    source.sendSuccess(() -> Component.literal("Invocación de Darkgo iniciada en la arena del monumento (1280 1273 -1792)."), true);
                    return 1;
                }))
                .then(Commands.literal("planeta").executes(context -> {
                    var source = context.getSource();
                    var smart = source.getServer().getLevel(net.smartgo.smartcraft.dimension.SmartDimensionTravel.SMART);
                    if (smart == null) return 0;
                    net.smartgo.smartcraft.entity.DarkgoSummoning.reset(smart);
                    source.sendSuccess(() -> Component.literal("El planeta vuelve a estar entero; se puede invocar a Darkgo otra vez."), true);
                    return 1;
                }))
                .then(Commands.literal("ulti").executes(context -> {
                    var source = context.getSource();
                    var at = source.getPosition();
                    var boss = source.getLevel().getEntitiesOfClass(Darkgo.class, new net.minecraft.world.phys.AABB(at, at).inflate(REACH), Darkgo::isAlive)
                            .stream().min(Comparator.comparingDouble(d -> d.distanceToSqr(at))).orElse(null);
                    if (boss == null) { source.sendFailure(Component.literal("No hay ning\u00fan Darkgo a menos de 96 bloques.")); return 0; }
                    if (boss.state() == Darkgo.State.TRANSITION) { source.sendFailure(Component.literal("Darkgo se est\u00e1 transformando; espera un momento.")); return 0; }
                    if (!boss.forceStart(Darkgo.Ability.RIFT)) {
                        source.sendFailure(Component.literal("Necesita un jugador en supervivencia o aventura a menos de "
                                + (int)DarkgoBalance.RIFT_RANGE + " bloques de \u00e9l."));
                        return 0;
                    }
                    source.sendSuccess(() -> Component.literal("Darkgo lanza el Tajo de la Realidad."), true);
                    return 1;
                }))
                .then(Commands.literal("forcejeo").executes(context -> {
                    var source = context.getSource();
                    var at = source.getPosition();
                    var boss = source.getLevel().getEntitiesOfClass(Darkgo.class, new net.minecraft.world.phys.AABB(at, at).inflate(REACH), Darkgo::isAlive)
                            .stream().min(Comparator.comparingDouble(d -> d.distanceToSqr(at))).orElse(null);
                    if (boss == null) { source.sendFailure(Component.literal("No hay ningún Darkgo a menos de 96 bloques.")); return 0; }
                    if (boss.state() == Darkgo.State.TRANSITION) { source.sendFailure(Component.literal("Darkgo se está transformando; espera un momento.")); return 0; }
                    if (!boss.forceStart(Darkgo.Ability.GRAPPLE)) {
                        source.sendFailure(Component.literal("Necesita un jugador en supervivencia o aventura a menos de "
                                + (int)DarkgoBalance.GRAPPLE_RANGE + " bloques de él."));
                        return 0;
                    }
                    source.sendSuccess(() -> Component.literal("Darkgo empieza el Forcejeo."), true);
                    return 1;
                }))
                .then(Commands.literal("cubo").executes(context -> {
                    var source = context.getSource();
                    var at = source.getPosition();
                    var boss = source.getLevel().getEntitiesOfClass(Darkgo.class, new net.minecraft.world.phys.AABB(at, at).inflate(REACH), Darkgo::isAlive)
                            .stream().min(Comparator.comparingDouble(d -> d.distanceToSqr(at))).orElse(null);
                    if (boss == null) { source.sendFailure(Component.literal("No hay ning\u00fan Darkgo a menos de 96 bloques.")); return 0; }
                    if (!boss.forceCube()) {
                        source.sendFailure(Component.literal("Necesita un jugador en supervivencia o aventura a menos de "
                                + (int)DarkgoBalance.CUBE_RANGE + " bloques de \u00e9l (y que no se est\u00e9 transformando)."));
                        return 0;
                    }
                    source.sendSuccess(() -> Component.literal("Darkgo empieza a cargar El Cubo (fase 3)."), true);
                    return 1;
                })));
    }
}
