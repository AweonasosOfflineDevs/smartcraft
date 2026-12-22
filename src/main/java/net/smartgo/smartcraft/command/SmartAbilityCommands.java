package net.smartgo.smartcraft.command;

import java.util.Collection;
import java.util.List;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.ability.CharacterAbilities;
import net.smartgo.smartcraft.ability.LactoblastAbility;
import net.smartgo.smartcraft.ability.PulgaAbility;
import net.smartgo.smartcraft.network.AbilityNetwork;

/** Operator-only testing tools; do not remove equipment or administrative effects. */
@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID)
public final class SmartAbilityCommands {
    private SmartAbilityCommands() {}

    @SubscribeEvent public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("smartability")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("reset")
                        .executes(context -> reset(context.getSource(), List.of(context.getSource().getPlayerOrException())))
                        .then(Commands.argument("players", EntityArgument.players())
                                .executes(context -> reset(context.getSource(), EntityArgument.getPlayers(context, "players")))))
                .then(Commands.literal("cancel")
                        .executes(context -> cancel(context.getSource(), List.of(context.getSource().getPlayerOrException())))
                        .then(Commands.argument("players", EntityArgument.players())
                                .executes(context -> cancel(context.getSource(), EntityArgument.getPlayers(context, "players"))))));
    }

    private static int reset(CommandSourceStack source, Collection<ServerPlayer> players) {
        for (ServerPlayer player : players) {
            CharacterAbilities.startCooldown(player, CharacterAbilities.CHEEMS, 0);
            CharacterAbilities.startCooldown(player, CharacterAbilities.KANNODI, 0);
            CharacterAbilities.startCooldown(player, CharacterAbilities.FRANCO, 0);
            CharacterAbilities.startCooldown(player, CharacterAbilities.EXIO, 0);
            net.smartgo.smartcraft.ability.matias.MatiasActions.resetRecharges(player);
            AbilityNetwork.syncPlayer(player);
        }
        source.sendSuccess(() -> Component.literal("Recargas de habilidades especiales reiniciadas: " + players.size()
                + (players.size() == 1 ? " jugador." : " jugadores.")), true);
        return players.size();
    }

    /** Forced cancellation of a running Lactoblast MK-IV or La Pulga (the cooldown is kept). */
    private static int cancel(CommandSourceStack source, Collection<ServerPlayer> players) {
        int cancelled = 0;
        for (ServerPlayer player : players) {
            boolean lactoblast = LactoblastAbility.forceCancel(player), pulga = PulgaAbility.forceCancel(player),
                    exio = net.smartgo.smartcraft.ability.ExioUltimate.forceCancel(player);
            if (lactoblast || pulga || exio) cancelled++;
        }
        int count = cancelled;
        source.sendSuccess(() -> Component.literal("Habilidades especiales canceladas: " + count
                + (count == 1 ? " jugador." : " jugadores.")), true);
        return cancelled;
    }
}
