package net.smartgo.smartcraft.gametest;

import net.minecraft.gametest.framework.GameTestServer;
import net.minecraft.world.level.GameRules;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;

/** The game test server only: no wild mobs wandering into the tests, always night (the sun burns the test zombies). Its flat world is set up in build.gradle. */
@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID)
public final class GameTestWorld {
    private GameTestWorld() {}
    @SubscribeEvent
    public static void started(ServerStartedEvent event) {
        if (!(event.getServer() instanceof GameTestServer server)) return;
        server.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, server);
        server.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, server);
        server.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, server);
        server.overworld().setDayTime(14000);
    }
}
